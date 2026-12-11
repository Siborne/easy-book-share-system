<#
.SYNOPSIS
    借阅主链路联调：发布 → 审核 → 申请 → 通过 → 归还 → 确认归还，并校验越权与重复提交。
.DESCRIPTION
    需要应用已启动，且 docker 容器 bookshare-redis 可访问（用于读取验证码）。
    使用 admin 与 reader 两个内置账号，会新增一本图书和一条借阅记录。
.PARAMETER BaseUrl
    应用地址，默认 http://localhost:8080。
.EXAMPLE
    pwsh -File scripts\verify-borrow-flow.ps1
#>
param(
    [string]$BaseUrl = 'http://localhost:8080'
)

$ErrorActionPreference = 'Stop'
$curl = Join-Path $env:SystemRoot 'System32\curl.exe'
$work = Join-Path $env:TEMP ("book-share-borrow-" + (Get-Date -Format 'HHmmssfff'))
New-Item -ItemType Directory -Force -Path $work | Out-Null
$script:failures = 0

function Invoke-Curl {
    param([string[]]$CurlArgs)
    $bodyFile = Join-Path $work ("body-{0}.tmp" -f [guid]::NewGuid().ToString('N'))
    $meta = & $curl --noproxy '*' -s -o $bodyFile -w '%{http_code}|%{redirect_url}' @CurlArgs
    $parts = ($meta | Out-String).Trim() -split '\|'
    $body = ''
    if (Test-Path -LiteralPath $bodyFile) {
        $body = [System.IO.File]::ReadAllText($bodyFile, [System.Text.Encoding]::UTF8)
        Remove-Item -LiteralPath $bodyFile -Force
    }
    return [pscustomobject]@{
        Status   = $parts[0]
        Redirect = ($parts[1] -replace [regex]::Escape($BaseUrl), '')
        Body     = $body
    }
}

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
    # 把 SQL 写成 .sql 文件再灌给容器，避开命令行引号与中文编码问题
    $sqlFile = Join-Path $work ("query-{0}.sql" -f [guid]::NewGuid().ToString('N'))
    [System.IO.File]::WriteAllText($sqlFile, $Sql, (New-Object System.Text.UTF8Encoding($false)))
    $outFile = Join-Path $work ("sql-{0}.tmp" -f [guid]::NewGuid().ToString('N'))
    # MySQL 的口令警告走 stderr；临时放宽错误策略，避免 PowerShell 5.1 把它当成终止性错误
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    Get-Content -LiteralPath $sqlFile -Raw -Encoding UTF8 |
        & docker exec -i bookshare-mysql mysql -uroot -p123456 -N 2>$null |
        Out-File -LiteralPath $outFile -Encoding UTF8
    $ErrorActionPreference = $previous
    Remove-Item -LiteralPath $sqlFile -Force
    $value = ''
    if (Test-Path -LiteralPath $outFile) {
        $value = ([System.IO.File]::ReadAllText($outFile, [System.Text.Encoding]::UTF8)).Trim()
        Remove-Item -LiteralPath $outFile -Force
    }
    return $value
}

function Login-As {
    param([string]$Username, [string]$CookieJar)
    $page = Invoke-Curl @('-c', $CookieJar, '-b', $CookieJar, "$BaseUrl/login")
    $csrf = [regex]::Match($page.Body, 'name="_csrf"[^>]*content="([^"]+)"').Groups[1].Value
    $uuid = [regex]::Match($page.Body, 'name="uuid"[^>]*value="([^"]+)"').Groups[1].Value
    Invoke-Curl @("$BaseUrl/captcha?uuid=$uuid") | Out-Null
    $code = ((docker exec bookshare-redis redis-cli get "captcha:$uuid") | Out-String).Trim()
    $result = Invoke-Curl @('-c', $CookieJar, '-b', $CookieJar, '-X', 'POST', "$BaseUrl/doLogin",
        '--data-urlencode', "_csrf=$csrf",
        '--data-urlencode', "uuid=$uuid",
        '--data-urlencode', "username=$Username",
        '--data-urlencode', 'password=123456',
        '--data-urlencode', "captcha=$code")
    return $result.Status
}

function Get-Token {
    param([string]$CookieJar, [string]$Path)
    $page = Invoke-Curl @('-b', $CookieJar, "$BaseUrl$Path")
    return [regex]::Match($page.Body, 'name="_csrf"[^>]*content="([^"]+)"').Groups[1].Value
}

function New-FormField {
    param([string]$Name, [string]$Value)
    # 把值写成 UTF-8 文件，用 --data-urlencode name@file 提交，避开 PowerShell 5.1 的 GBK 编码
    $file = Join-Path $work ("field-{0}.tmp" -f [guid]::NewGuid().ToString('N'))
    [System.IO.File]::WriteAllText($file, $Value, (New-Object System.Text.UTF8Encoding($false)))
    return "$Name@$file"
}

# 登录
$adminJar = Join-Path $work 'admin.cookies'
$readerJar = Join-Path $work 'reader.cookies'
Assert-That 'admin 登录' ((Login-As 'admin' $adminJar) -eq '302')
Assert-That 'reader 登录' ((Login-As 'reader' $readerJar) -eq '302')

# reader 发布图书（借阅模式，3 天）
$token = Get-Token $readerJar '/book/publish'
$title = "回归测试图书$(Get-Date -Format 'HHmmss')"
$titleField = New-FormField 'title' $title
$authorField = New-FormField 'author' '测试作者'
$descField = New-FormField 'description' '借阅链路联调用'
$publish = Invoke-Curl @('-b', $readerJar, '-X', 'POST', "$BaseUrl/book/publish",
    '--data-urlencode', "_csrf=$token",
    '--data-urlencode', $titleField,
    '--data-urlencode', $authorField,
    '--data-urlencode', 'isbn=9787000000001',
    '--data-urlencode', 'categoryId=1',
    '--data-urlencode', 'mode=1',
    '--data-urlencode', 'borrowDays=3',
    '--data-urlencode', 'coverPath=/img/covers/c01.jpg',
    '--data-urlencode', $descField)
Assert-That "发布图书 ($title)" ($publish.Status -eq '200' -or $publish.Redirect -match '/user/books')

$bookId = Invoke-Sql "use book_share; select id from book order by id desc limit 1;"
Assert-That '图书落库' ($bookId -match '^\d+$') "bookId=[$bookId]"

# admin 审核通过
$adminToken = Get-Token $adminJar '/admin/books'
$audit = Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/books/audit",
    '--data-urlencode', "_csrf=$adminToken",
    '--data-urlencode', "bookId=$bookId",
    '--data-urlencode', 'pass=true')
$bookStatus = Invoke-Sql "use book_share; select status from book where id=$bookId;"
Assert-That "审核后图书可借 (status=$bookStatus)" ($bookStatus -eq '1')

# reader 申请自己的书 → 应被拒
$detail = Invoke-Curl @('-b', $readerJar, "$BaseUrl/book/detail/$bookId")
$applyToken = [regex]::Match($detail.Body, 'name="_csrf"[^>]*content="([^"]+)"').Groups[1].Value
$selfRemark = New-FormField 'remark' '自己申请自己的书'
$selfApply = Invoke-Curl @('-b', $readerJar, '-X', 'POST', "$BaseUrl/user/borrows/apply",
    '--data-urlencode', "_csrf=$applyToken",
    '--data-urlencode', "bookId=$bookId",
    '--data-urlencode', $selfRemark)
Assert-That '拒绝申请自己的图书' ($selfApply.Body -match '不能申请自己发布的图书')

# admin 申请 reader 的书 → 应被拒（Q-05）
$adminRemark = New-FormField 'remark' '管理员申请'
$adminApply = Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/user/borrows/apply",
    '--data-urlencode', "_csrf=$applyToken",
    '--data-urlencode', "bookId=$bookId",
    '--data-urlencode', $adminRemark)
$recordCount = Invoke-Sql "use book_share; select count(*) from borrow_record where book_id=$bookId;"
Assert-That "管理员申请被拒且无落库 (count=$recordCount)" ($recordCount -eq '0')

# 需要第二个普通用户来申请：注册 tester02
$testerJar = Join-Path $work 'tester.cookies'
$regPage = Invoke-Curl @('-c', $testerJar, '-b', $testerJar, "$BaseUrl/register")
$regToken = [regex]::Match($regPage.Body, 'name="_csrf"[^>]*content="([^"]+)"').Groups[1].Value
$testerName = "tester" + (Get-Date -Format 'HHmmss')
$reg = Invoke-Curl @('-c', $testerJar, '-b', $testerJar, '-X', 'POST', "$BaseUrl/register",
    '--data-urlencode', "_csrf=$regToken",
    '--data-urlencode', "username=$testerName",
    '--data-urlencode', 'password=123456',
    '--data-urlencode', 'confirmPassword=123456',
    '--data-urlencode', "nickname=$testerName",
    '--data-urlencode', "email=$testerName@test.local")
$testerLogin = Login-As $testerName $testerJar
Assert-That "注册并登录测试用户 $testerName" ($testerLogin -eq '302') "register=$($reg.Status) login=$testerLogin"

# tester 申请借阅
$testerDetail = Invoke-Curl @('-b', $testerJar, "$BaseUrl/book/detail/$bookId")
$testerApplyToken = [regex]::Match($testerDetail.Body, 'name="_csrf"[^>]*content="([^"]+)"').Groups[1].Value
$applyRemark = New-FormField 'remark' '想读这本书'
$apply = Invoke-Curl @('-b', $testerJar, '-X', 'POST', "$BaseUrl/user/borrows/apply",
    '--data-urlencode', "_csrf=$testerApplyToken",
    '--data-urlencode', "bookId=$bookId",
    '--data-urlencode', $applyRemark)
$testerId = Invoke-Sql "use book_share; select id from sys_user where username='$testerName';"
$lockTtl = ((docker exec bookshare-redis redis-cli ttl "borrow:lock:${bookId}:${testerId}") | Out-String).Trim()
$recordAfterApply = Invoke-Sql "use book_share; select count(*), min(status) from borrow_record where book_id=$bookId;"
Assert-That "申请落库 (count,status=$recordAfterApply)" ($recordAfterApply -match '^1\t0$')
Assert-That "防重锁存在 (ttl=$lockTtl)" ([int]$lockTtl -gt 0 -and [int]$lockTtl -le 10)

# 10 秒内重复提交 → 应被拒
$dup = Invoke-Curl @('-b', $testerJar, '-X', 'POST', "$BaseUrl/user/borrows/apply",
    '--data-urlencode', "_csrf=$testerApplyToken",
    '--data-urlencode', "bookId=$bookId",
    '--data-urlencode', 'remark=重复提交')
$countAfterDup = Invoke-Sql "use book_share; select count(*) from borrow_record where book_id=$bookId;"
Assert-That "重复提交被拒且无新增 (count=$countAfterDup)" ($countAfterDup -eq '1')
# 页面请求的业务异常由 GlobalExceptionHandler 渲染 error.html；用错误页结构判断，
# 避免脚本字面量的中文在 PowerShell 5.1 下被按 GBK 解析
$dupMessage = [regex]::Match($dup.Body, '<p class="muted">([^<]+)</p>').Groups[1].Value
Assert-That "重复提交提示 [$dupMessage]" ($dup.Body -match 'state-code')

# reader（所有者）在“收到的申请”里通过
$receivedPage = Invoke-Curl @('-b', $readerJar, "$BaseUrl/user/borrows?tab=received")
Assert-That '收到申请页可见' ($receivedPage.Status -eq '200' -and $receivedPage.Body -match $testerName)
$recordId = Invoke-Sql "use book_share; select id from borrow_record where book_id=$bookId limit 1;"
$readerToken2 = Get-Token $readerJar '/user/borrows?tab=received'
$pass = Invoke-Curl @('-b', $readerJar, '-X', 'POST', "$BaseUrl/user/borrows/audit/$recordId",
    '--data-urlencode', "_csrf=$readerToken2",
    '--data-urlencode', 'pass=true')
$afterPass = Invoke-Sql "use book_share; select r.status, b.status, r.due_time is not null, timestampdiff(day, r.approve_time, r.due_time) from borrow_record r join book b on b.id=r.book_id where r.id=$recordId;"
Assert-That "审核通过：记录=1 图书=2 有应还日期 (实际: $afterPass)" ($afterPass -match '^1\t2\t1\t3$')

# tester 提交归还
$testerToken = Get-Token $testerJar '/user/borrows?tab=mine'
$ret = Invoke-Curl @('-b', $testerJar, '-X', 'POST', "$BaseUrl/user/borrows/return/$recordId",
    '--data-urlencode', "_csrf=$testerToken")
$afterReturn = Invoke-Sql "use book_share; select r.status, b.status from borrow_record r join book b on b.id=r.book_id where r.id=$recordId;"
Assert-That "提交归还：记录=2 图书仍=2 (实际: $afterReturn)" ($afterReturn -match '^2\t2$')

# 非所有者确认归还 → 应被拒
$confirmByOther = Invoke-Curl @('-b', $testerJar, '-X', 'POST', "$BaseUrl/user/borrows/confirm-return/$recordId",
    '--data-urlencode', "_csrf=$testerToken")
Assert-That '非所有者确认归还被拒' ($confirmByOther.Body -match '无权操作')

# reader 确认归还
$readerToken3 = Get-Token $readerJar '/user/borrows?tab=received'
$confirm = Invoke-Curl @('-b', $readerJar, '-X', 'POST', "$BaseUrl/user/borrows/confirm-return/$recordId",
    '--data-urlencode', "_csrf=$readerToken3")
$afterConfirm = Invoke-Sql "use book_share; select r.status, b.status, r.return_time is not null from borrow_record r join book b on b.id=r.book_id where r.id=$recordId;"
Assert-That "确认归还：记录=3 图书=1 有归还时间 (实际: $afterConfirm)" ($afterConfirm -match '^3\t1\t1$')

# 归还后他人可再次申请：同一用户对同一本书的防重锁为 10 秒，需等锁过期后再验证
Start-Sleep -Seconds 11
$testerToken2 = Get-Token $testerJar '/book/list'
$reApply = Invoke-Curl @('-b', $testerJar, '-X', 'POST', "$BaseUrl/user/borrows/apply",
    '--data-urlencode', "_csrf=$testerToken2",
    '--data-urlencode', "bookId=$bookId")
$reApplyCount = Invoke-Sql "use book_share; select count(*) from borrow_record where book_id=$bookId and status=0;"
Assert-That "归还后图书可再次被申请 (待审核记录=$reApplyCount)" ($reApplyCount -eq '1')

Write-Output ''
# ---------- 漂流链路 ----------
$driftTitle = "漂流测试图书$(Get-Date -Format 'HHmmss')"
$driftTitleField = New-FormField 'title' $driftTitle
$driftAuthorField = New-FormField 'author' '漂流作者'
$driftToken = Get-Token $readerJar '/book/publish'
$driftPublish = Invoke-Curl @('-b', $readerJar, '-X', 'POST', "$BaseUrl/book/publish",
    '--data-urlencode', "_csrf=$driftToken",
    '--data-urlencode', $driftTitleField,
    '--data-urlencode', $driftAuthorField,
    '--data-urlencode', 'isbn=9787000000002',
    '--data-urlencode', 'categoryId=2',
    '--data-urlencode', 'mode=2',
    '--data-urlencode', 'borrowDays=30',
    '--data-urlencode', 'coverPath=/img/covers/c01.jpg',
    '--data-urlencode', 'description=drift-test')
$driftBookId = Invoke-Sql "use book_share; select id from book order by id desc limit 1;"
$driftBook = Invoke-Sql "use book_share; select id, mode from book order by id desc limit 1;"
Assert-That "发布漂流图书 (id,mode=$driftBook)" ($driftBook -match '^\d+\t2$')
$driftBookId = ($driftBook -split "`t")[0]

$adminToken2 = Get-Token $adminJar '/admin/books'
Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/books/audit",
    '--data-urlencode', "_csrf=$adminToken2",
    '--data-urlencode', "bookId=$driftBookId",
    '--data-urlencode', 'pass=true') | Out-Null
$driftBookStatus = Invoke-Sql "use book_share; select status, mode from book where id=$driftBookId;"
Assert-That "漂流书审核通过 (status,mode=$driftBookStatus)" ($driftBookStatus -match '^1\t2$')

Start-Sleep -Seconds 11
$testerToken3 = Get-Token $testerJar '/book/list'
$driftApply = Invoke-Curl @('-b', $testerJar, '-X', 'POST', "$BaseUrl/user/borrows/apply",
    '--data-urlencode', "_csrf=$testerToken3",
    '--data-urlencode', "bookId=$driftBookId")
$driftRecord = Invoke-Sql "use book_share; select id, mode, status, due_time is null, overdue_flag from borrow_record where book_id=$driftBookId limit 1;"
Assert-That "漂流申请落库：mode=2 status=0 due_time 为空 (实际: $driftRecord)" ($driftRecord -match '^\d+\t2\t0\t1\t0$')
$driftRecordId = ($driftRecord -split "`t")[0]

$readerToken5 = Get-Token $readerJar '/user/borrows?tab=received'
Invoke-Curl @('-b', $readerJar, '-X', 'POST', "$BaseUrl/user/borrows/audit/$driftRecordId",
    '--data-urlencode', "_csrf=$readerToken5",
    '--data-urlencode', 'pass=true') | Out-Null
$afterDriftPass = Invoke-Sql "use book_share; select r.status, r.due_time is null, b.status from borrow_record r join book b on b.id=r.book_id where r.id=$driftRecordId;"
Assert-That "漂流审核通过：记录=1 无应还日期 图书=2 (实际: $afterDriftPass)" ($afterDriftPass -match '^1\t1\t2$')

$testerToken4 = Get-Token $testerJar '/user/borrows?tab=mine'
Invoke-Curl @('-b', $testerJar, '-X', 'POST', "$BaseUrl/user/borrows/drift-confirm/$driftRecordId",
    '--data-urlencode', "_csrf=$testerToken4") | Out-Null
$afterDriftConfirm = Invoke-Sql "use book_share; select r.status, r.due_time is null, b.status from borrow_record r join book b on b.id=r.book_id where r.id=$driftRecordId;"
Assert-That "确认收到：记录=3 无应还日期 图书=1 (实际: $afterDriftConfirm)" ($afterDriftConfirm -match '^3\t1\t1$')

# ---------- 审核拒绝与强制关闭 ----------
$rejectTitle = "拒绝测试图书$(Get-Date -Format 'HHmmss')"
$rejectTitleField = New-FormField 'title' $rejectTitle
$rejectToken = Get-Token $readerJar '/book/publish'
Invoke-Curl @('-b', $readerJar, '-X', 'POST', "$BaseUrl/book/publish",
    '--data-urlencode', "_csrf=$rejectToken",
    '--data-urlencode', $rejectTitleField,
    '--data-urlencode', 'author=reject',
    '--data-urlencode', 'categoryId=3',
    '--data-urlencode', 'mode=1',
    '--data-urlencode', 'borrowDays=5',
    '--data-urlencode', 'coverPath=/img/covers/c01.jpg') | Out-Null
$rejectBookId = Invoke-Sql "use book_share; select id from book order by id desc limit 1;"
$adminToken3 = Get-Token $adminJar '/admin/books'
Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/books/audit",
    '--data-urlencode', "_csrf=$adminToken3",
    '--data-urlencode', "bookId=$rejectBookId",
    '--data-urlencode', 'pass=true') | Out-Null
Start-Sleep -Seconds 11
$testerToken5 = Get-Token $testerJar '/book/list'
Invoke-Curl @('-b', $testerJar, '-X', 'POST', "$BaseUrl/user/borrows/apply",
    '--data-urlencode', "_csrf=$testerToken5",
    '--data-urlencode', "bookId=$rejectBookId") | Out-Null
$rejectRecordId = Invoke-Sql "use book_share; select id from borrow_record where book_id=$rejectBookId;"
$readerToken6 = Get-Token $readerJar '/user/borrows?tab=received'
$rejectRemark = New-FormField 'remark' '暂时不方便出借'
Invoke-Curl @('-b', $readerJar, '-X', 'POST', "$BaseUrl/user/borrows/audit/$rejectRecordId",
    '--data-urlencode', "_csrf=$readerToken6",
    '--data-urlencode', 'pass=false',
    '--data-urlencode', $rejectRemark) | Out-Null
$afterReject = Invoke-Sql "use book_share; select r.status, r.audit_remark is not null, b.status from borrow_record r join book b on b.id=r.book_id where r.id=$rejectRecordId;"
Assert-That "审核拒绝：记录=4 有意见 图书仍可借 (实际: $afterReject)" ($afterReject -match '^4\t1\t1$')

# 强制关闭：先造一条进行中的记录
Start-Sleep -Seconds 11
$testerToken6 = Get-Token $testerJar '/book/list'
Invoke-Curl @('-b', $testerJar, '-X', 'POST', "$BaseUrl/user/borrows/apply",
    '--data-urlencode', "_csrf=$testerToken6",
    '--data-urlencode', "bookId=$rejectBookId") | Out-Null
$closeRecordId = Invoke-Sql "use book_share; select id from borrow_record where book_id=$rejectBookId and status=0;"
$readerToken7 = Get-Token $readerJar '/user/borrows?tab=received'
Invoke-Curl @('-b', $readerJar, '-X', 'POST', "$BaseUrl/user/borrows/audit/$closeRecordId",
    '--data-urlencode', "_csrf=$readerToken7",
    '--data-urlencode', 'pass=true') | Out-Null
$adminBorrowPage = Invoke-Curl @('-b', $adminJar, "$BaseUrl/admin/borrow")
Assert-That '后台借阅监管页可访问' ($adminBorrowPage.Status -eq '200')
$adminBorrowToken = Get-Token $adminJar '/admin/borrow'
$closeRemark = New-FormField 'remark' '异常记录强制关闭'
$forceClose = Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/borrow/force-close/$closeRecordId",
    '--data-urlencode', "_csrf=$adminBorrowToken",
    '--data-urlencode', $closeRemark)
$afterClose = Invoke-Sql "use book_share; select r.status, b.status from borrow_record r join book b on b.id=r.book_id where r.id=$closeRecordId;"
Assert-That "强制关闭：记录=3 图书=1 (实际: $afterClose)" ($afterClose -match '^3\t1$')

Write-Output ''
if ($script:failures -eq 0) {
    Write-Output "ALL PASSED"
} else {
    Write-Output "FAILED: $($script:failures) 项"
    exit 1
}
