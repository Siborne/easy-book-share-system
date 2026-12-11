<#
.SYNOPSIS
    逾期兜底扫描联调：验证定时任务能把过期的借阅记录置为逾期且不重复通知。
.DESCRIPTION
    覆盖 T-713 的定时兜底分支。需要应用、MySQL、Redis 已由 compose 启动，
    并通过 BORROW_OVERDUE_SCAN_CRON 把扫描频率临时调到分钟级。
    会新增一本测试图书与一条借阅记录，结束时清理。
.PARAMETER BaseUrl
    应用地址，默认 http://localhost:8080。
.PARAMETER WaitSeconds
    等待扫描执行的秒数，默认 90。
.EXAMPLE
    pwsh -File scripts\verify-overdue-scan.ps1
#>
param(
    [string]$BaseUrl = 'http://localhost:8080',
    [int]$WaitSeconds = 90
)

$ErrorActionPreference = 'Stop'
$work = Join-Path $env:TEMP ("book-share-overdue-" + (Get-Date -Format 'HHmmss'))
New-Item -ItemType Directory -Force -Path $work | Out-Null
$script:failures = 0

function Assert-That {
    param([string]$Name, [bool]$Condition, [string]$Detail = '')
    if ($Condition) {
        Write-Output "PASS  $Name"
    } else {
        $script:failures++
        Write-Output "FAIL  $Name  $Detail"
    }
}

function Invoke-Sql {
    param([string]$Sql)
    $sqlFile = Join-Path $work ("q-{0}.sql" -f [guid]::NewGuid().ToString('N'))
    [System.IO.File]::WriteAllText($sqlFile, $Sql, (New-Object System.Text.UTF8Encoding($false)))
    $outFile = Join-Path $work ("o-{0}.tmp" -f [guid]::NewGuid().ToString('N'))
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    Get-Content -LiteralPath $sqlFile -Raw -Encoding UTF8 |
        & docker exec -i bookshare-mysql mysql --default-character-set=utf8mb4 -uroot -p123456 -N 2>$null |
        Out-File -LiteralPath $outFile -Encoding UTF8
    $ErrorActionPreference = $previous
    $value = Get-Content -LiteralPath $outFile -Raw -Encoding UTF8
    if ($null -eq $value) {
        return ''
    }
    return $value.Trim()
}

function Restart-App {
    param([string]$ComposeFile)
    # docker compose 把进度写到 stderr；Stop 模式下会被当成终止错误，这里局部放宽。
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        docker compose -p book-share -f $ComposeFile up -d app 2>&1 | Out-Null
    } finally {
        $ErrorActionPreference = $previous
    }
}

# 默认 cron 是每日 02:00，脚本把扫描频率临时调到每 10 秒，结束时恢复并重建容器。
$composeFile = Join-Path $PSScriptRoot '..\docker\docker-compose.yml'
$previousCron = $env:BORROW_OVERDUE_SCAN_CRON
$env:BORROW_OVERDUE_SCAN_CRON = '*/10 * * * * *'
Restart-App $composeFile
$curl = Join-Path $env:SystemRoot 'System32\curl.exe'
for ($i = 0; $i -lt 24; $i++) {
    Start-Sleep -Seconds 5
    if ((& $curl --noproxy '*' -s -o NUL -w '%{http_code}' "$BaseUrl/") -eq '200') {
        break
    }
}

$stamp = Get-Date -Format 'HHmmss'
$ownerId = Invoke-Sql "use book_share; select id from sys_user where username='reader';"
$borrowerId = Invoke-Sql "use book_share; select id from sys_user where username='admin';"
Assert-That "取到测试用户 (owner=$ownerId borrower=$borrowerId)" (
    -not [string]::IsNullOrWhiteSpace($ownerId) -and -not [string]::IsNullOrWhiteSpace($borrowerId))

Invoke-Sql ("use book_share; insert into book(owner_id,category_id,title,author,mode,status,borrow_days) " +
    "values($ownerId,1,'逾期扫描图书$stamp','扫描作者',1,2,3);") | Out-Null
$bookId = Invoke-Sql "use book_share; select id from book where title='逾期扫描图书$stamp';"
Invoke-Sql ("use book_share; insert into borrow_record(book_id,owner_id,borrower_id,mode,status," +
    "apply_time,approve_time,due_time,overdue_flag) values($bookId,$ownerId,$borrowerId,1,1," +
    "date_sub(now(), interval 5 day),date_sub(now(), interval 4 day)," +
    "date_sub(now(), interval 1 day),0);") | Out-Null
$recordId = Invoke-Sql "use book_share; select id from borrow_record where book_id=$bookId;"
Assert-That "已构造过期借阅记录 (record=$recordId)" (-not [string]::IsNullOrWhiteSpace($recordId))

$waited = 0
do {
    Start-Sleep -Seconds 10
    $waited += 10
    $status = Invoke-Sql "use book_share; select concat(status,',',overdue_flag) from borrow_record where id=$recordId;"
} while ($status -ne '6,1' -and $waited -lt $WaitSeconds)
Assert-That "扫描后置为逾期 (status=$status, waited=${waited}s)" ($status -eq '6,1')

$firstCount = Invoke-Sql "use book_share; select count(*) from message_log where biz_id=$recordId and type='OVERDUE';"
Assert-That "逾期通知双方各一条 (count=$firstCount)" ($firstCount -eq '2')

Start-Sleep -Seconds 70
$statusAfter = Invoke-Sql "use book_share; select concat(status,',',overdue_flag) from borrow_record where id=$recordId;"
$secondCount = Invoke-Sql "use book_share; select count(*) from message_log where biz_id=$recordId and type='OVERDUE';"
Assert-That "重复扫描状态不变 (status=$statusAfter)" ($statusAfter -eq '6,1')
Assert-That "重复扫描不重复通知 (count=$secondCount)" ($secondCount -eq '2')

Invoke-Sql ("use book_share; delete from message_log where biz_id=$recordId; " +
    "delete from borrow_record where id=$recordId; delete from book where id=$bookId;") | Out-Null

$env:BORROW_OVERDUE_SCAN_CRON = $previousCron
Restart-App $composeFile

Write-Output ''
if ($script:failures -eq 0) {
    Write-Output 'ALL PASSED'
} else {
    Write-Output "FAILED: $($script:failures) 项"
    exit 1
}
