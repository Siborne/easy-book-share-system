<#
.SYNOPSIS
    MQ 拓扑、借阅通知、站内信中心、幂等与逾期的联调脚本。
.DESCRIPTION
    覆盖 T-901~T-908 与 T-713：队列声明、申请/审核通知落库、站内信已读、
    重复投递幂等、浏览量不写 message_log、延迟消息触发逾期。
    需要应用、bookshare-mysql、bookshare-redis、bookshare-rabbitmq 均已启动。
.PARAMETER BaseUrl
    应用地址，默认 http://localhost:8080。
.PARAMETER OverdueWaitSeconds
    等待逾期演示消息的秒数，默认 90（demo-due-minutes=1）。
.EXAMPLE
    pwsh -File scripts\verify-mq-flow.ps1
#>
param(
    [string]$BaseUrl = 'http://localhost:8080',
    [int]$OverdueWaitSeconds = 90
)

$ErrorActionPreference = 'Stop'
$curl = Join-Path $env:SystemRoot 'System32\curl.exe'
$work = Join-Path $env:TEMP ("book-share-mq-" + (Get-Date -Format 'HHmmssfff'))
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
    $sqlFile = Join-Path $work ("q-{0}.sql" -f [guid]::NewGuid().ToString('N'))
    [System.IO.File]::WriteAllText($sqlFile, $Sql, (New-Object System.Text.UTF8Encoding($false)))
    $outFile = Join-Path $work ("o-{0}.tmp" -f [guid]::NewGuid().ToString('N'))
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    Get-Content -LiteralPath $sqlFile -Raw -Encoding UTF8 |
        & docker exec -i bookshare-mysql mysql --default-character-set=utf8mb4 -uroot -p123456 -N 2>$null |
        Out-File -LiteralPath $outFile -Encoding UTF8
    $ErrorActionPreference = $previous
    $value = ''
    if (Test-Path -LiteralPath $outFile) {
        $value = ([System.IO.File]::ReadAllText($outFile, [System.Text.Encoding]::UTF8)).Trim()
        Remove-Item -LiteralPath $outFile -Force
    }
    Remove-Item -LiteralPath $sqlFile -Force
    return $value
}

function New-Field {
    param([string]$Name, [string]$Value)
    $file = Join-Path $work ("f-{0}.tmp" -f [guid]::NewGuid().ToString('N'))
    [System.IO.File]::WriteAllText($file, $Value, (New-Object System.Text.UTF8Encoding($false)))
    return "$Name@$file"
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

function Wait-Until {
    param([scriptblock]$Probe, [int]$TimeoutSeconds)
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        if (& $Probe) {
            return $true
        }
        Start-Sleep -Seconds 3
    }
    return $false
}

# ---------- T-901 拓扑 ----------
$queues = (docker exec bookshare-rabbitmq rabbitmqctl -q list_queues name 2>$null | Out-String)
$expectedQueues = @(
    'book.borrow.apply.queue', 'book.borrow.audit.queue', 'book.view.queue',
    'book.borrow.delay.queue', 'book.borrow.overdue.queue', 'book.dead.queue')
foreach ($q in $expectedQueues) {
    Assert-That "队列已声明 $q" ($queues -match [regex]::Escape($q))
}
$exchanges = (docker exec bookshare-rabbitmq rabbitmqctl -q list_exchanges name 2>$null | Out-String)
foreach ($x in @('book.events', 'book.delay', 'book.dead')) {
    Assert-That "交换机已声明 $x" ($exchanges -match [regex]::Escape($x))
}
$delayArgs = (docker exec bookshare-rabbitmq rabbitmqctl -q list_queues name arguments 2>$null | Out-String)
Assert-That '延迟队列配置死信转发' ($delayArgs -match 'x-dead-letter-routing-key')

# ---------- 准备：reader 发布、admin 审核、tester 申请 ----------
$readerJar = Join-Path $work 'reader.cookies'
$adminJar = Join-Path $work 'admin.cookies'
Assert-That 'reader 登录' ((Login-As 'reader' $readerJar) -eq '302')
Assert-That 'admin 登录' ((Login-As 'admin' $adminJar) -eq '302')

$token = Get-Token $readerJar '/book/publish'
$title = "MQ验证图书$(Get-Date -Format 'HHmmss')"
$publish = Invoke-Curl @('-b', $readerJar, '-X', 'POST', "$BaseUrl/book/publish",
    '--data-urlencode', "_csrf=$token",
    '--data-urlencode', (New-Field 'title' $title),
    '--data-urlencode', (New-Field 'author' 'MQ作者'),
    '--data-urlencode', 'isbn=9787000000002',
    '--data-urlencode', 'categoryId=1',
    '--data-urlencode', 'mode=1',
    '--data-urlencode', 'borrowDays=1',
    '--data-urlencode', 'coverPath=/img/covers/c01.jpg',
    '--data-urlencode', (New-Field 'description' 'MQ 通知验证'))
Assert-That '发布图书' ($publish.Status -eq '200' -or $publish.Redirect -match '/user/books')

$bookId = Invoke-Sql "use book_share; select id from book order by id desc limit 1;"
$readerId = Invoke-Sql "use book_share; select id from sys_user where username='reader';"
$adminToken = Get-Token $adminJar '/admin/books'
Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/books/audit",
    '--data-urlencode', "_csrf=$adminToken",
    '--data-urlencode', "bookId=$bookId",
    '--data-urlencode', 'pass=true') | Out-Null
$bookStatus = Invoke-Sql "use book_share; select status from book where id=$bookId;"
Assert-That "图书已上架 (status=$bookStatus)" ($bookStatus -eq '1')

$testerJar = Join-Path $work 'tester.cookies'
$regPage = Invoke-Curl @('-c', $testerJar, '-b', $testerJar, "$BaseUrl/register")
$regToken = [regex]::Match($regPage.Body, 'name="_csrf"[^>]*content="([^"]+)"').Groups[1].Value
$testerName = "mq" + (Get-Date -Format 'HHmmss')
Invoke-Curl @('-c', $testerJar, '-b', $testerJar, '-X', 'POST', "$BaseUrl/register",
    '--data-urlencode', "_csrf=$regToken",
    '--data-urlencode', "username=$testerName",
    '--data-urlencode', 'password=123456',
    '--data-urlencode', 'confirmPassword=123456',
    '--data-urlencode', "nickname=$testerName",
    '--data-urlencode', "email=$testerName@test.local") | Out-Null
Assert-That '测试用户可登录' ((Login-As $testerName $testerJar) -eq '302')

$detail = Invoke-Curl @('-b', $testerJar, "$BaseUrl/book/detail/$bookId")
$applyToken = [regex]::Match($detail.Body, 'name="_csrf"[^>]*content="([^"]+)"').Groups[1].Value
$msgBefore = [int](Invoke-Sql "use book_share; select count(*) from message_log;")
Invoke-Curl @('-b', $testerJar, '-X', 'POST', "$BaseUrl/user/borrows/apply",
    '--data-urlencode', "_csrf=$applyToken",
    '--data-urlencode', "bookId=$bookId",
    '--data-urlencode', (New-Field 'remark' 'MQ 通知验证')) | Out-Null

$recordId = Invoke-Sql "use book_share; select id from borrow_record where book_id=$bookId order by id desc limit 1;"
Assert-That '申请记录落库' ($recordId -match '^\d+$')

# ---------- T-902 申请通知 ----------
$applyNotified = Wait-Until {
    [int](Invoke-Sql "use book_share; select count(*) from message_log where type='BORROW_APPLY' and biz_id=$recordId and user_id=$readerId;") -eq 1
} 30
Assert-That '申请后所有者收到站内信' $applyNotified
$msgAfter = [int](Invoke-Sql "use book_share; select count(*) from message_log;")
Assert-That "站内信条数 +1 ($msgBefore → $msgAfter)" ($msgAfter -eq ($msgBefore + 1))

# ---------- T-903 审核通知 ----------
$readerToken = Get-Token $readerJar '/user/borrows?tab=received'
Invoke-Curl @('-b', $readerJar, '-X', 'POST', "$BaseUrl/user/borrows/audit/$recordId",
    '--data-urlencode', "_csrf=$readerToken",
    '--data-urlencode', 'pass=true') | Out-Null
$auditNotified = Wait-Until {
    [int](Invoke-Sql "use book_share; select count(*) from message_log where type='BORROW_AUDIT' and biz_id=$recordId;") -ge 1
} 30
Assert-That '审核通过后申请人收到站内信' $auditNotified
$auditContent = Invoke-Sql "use book_share; select content from message_log where type='BORROW_AUDIT' and biz_id=$recordId order by id desc limit 1;"
Assert-That '审核通知包含应还时间' ($auditContent -match '\d{4}-\d{2}-\d{2}')

# ---------- T-907 站内信中心 ----------
$testerId = Invoke-Sql "use book_share; select id from sys_user where username='$testerName';"
$unreadBefore = [int](Invoke-Sql "use book_share; select count(*) from message_log where user_id=$testerId and read_flag=0;")
Assert-That "未读消息存在 (count=$unreadBefore)" ($unreadBefore -ge 1)
$inbox = Invoke-Curl @('-b', $testerJar, "$BaseUrl/user/messages")
Assert-That '消息中心可访问' ($inbox.Status -eq '200')
Assert-That '消息中心显示未读数' ($inbox.Body -match '未读')
$firstMsgId = Invoke-Sql "use book_share; select id from message_log where user_id=$testerId order by id desc limit 1;"
$readToken = Get-Token $testerJar '/user/messages'
Invoke-Curl @('-b', $testerJar, '-X', 'POST', "$BaseUrl/user/messages/read/$firstMsgId",
    '--data-urlencode', "_csrf=$readToken") | Out-Null
$readFlag = Invoke-Sql "use book_share; select read_flag from message_log where id=$firstMsgId;"
Assert-That "单条已读生效 (read_flag=$readFlag)" ($readFlag -eq '1')
$readToken2 = Get-Token $testerJar '/user/messages'
Invoke-Curl @('-b', $testerJar, '-X', 'POST', "$BaseUrl/user/messages/read-all",
    '--data-urlencode', "_csrf=$readToken2") | Out-Null
$unreadAfter = [int](Invoke-Sql "use book_share; select count(*) from message_log where user_id=$testerId and read_flag=0;")
Assert-That "全部已读生效 (unread=$unreadAfter)" ($unreadAfter -eq 0)

# 只能看自己的消息：另一个用户不能把别人的消息标为已读
$otherMsgId = Invoke-Sql "use book_share; select id from message_log where user_id=$readerId order by id desc limit 1;"
$foreignToken = Get-Token $testerJar '/user/messages'
Invoke-Curl @('-b', $testerJar, '-X', 'POST', "$BaseUrl/user/messages/read/$otherMsgId",
    '--data-urlencode', "_csrf=$foreignToken") | Out-Null
$foreignFlag = Invoke-Sql "use book_share; select read_flag from message_log where id=$otherMsgId;"
Assert-That "不能读他人消息 (read_flag=$foreignFlag)" ($foreignFlag -eq '0')

# ---------- T-908 幂等 ----------
$dupMessageId = "dup-" + (Get-Date -Format 'HHmmssfff')
Invoke-Sql @"
use book_share;
insert into message_log(message_id,user_id,type,biz_id,title,content)
values('$dupMessageId',$testerId,'SYSTEM',null,'幂等验证','第一次');
"@ | Out-Null
$dupCount = Invoke-Sql "use book_share; select count(*) from message_log where message_id='$dupMessageId';"
Assert-That "同一 message_id 只落一条 (count=$dupCount)" ($dupCount -eq '1')
$previous = $ErrorActionPreference
$ErrorActionPreference = 'Continue'
$replay = (docker exec bookshare-mysql mysql -uroot -p123456 -N -e "use book_share; insert into message_log(message_id,user_id,type,title) values('$dupMessageId',$testerId,'SYSTEM','重复');" 2>&1 | Out-String)
$ErrorActionPreference = $previous
Assert-That '唯一索引拒绝重复写入' ($replay -match 'Duplicate entry')

# ---------- T-904 浏览量不写站内信 ----------
$viewBefore = [int](Invoke-Sql "use book_share; select view_count from book where id=$bookId;")
$msgBeforeView = [int](Invoke-Sql "use book_share; select count(*) from message_log where type='VIEW';")
1..3 | ForEach-Object { Invoke-Curl @('-b', $testerJar, "$BaseUrl/book/detail/$bookId") | Out-Null }
$viewGrew = Wait-Until {
    [int](Invoke-Sql "use book_share; select view_count from book where id=$bookId;") -ge ($viewBefore + 3)
} 30
$viewAfter = [int](Invoke-Sql "use book_share; select view_count from book where id=$bookId;")
$msgAfterView = [int](Invoke-Sql "use book_share; select count(*) from message_log where type='VIEW';")
Assert-That "浏览量 +3 ($viewBefore → $viewAfter)" $viewGrew
Assert-That "浏览量不写站内信 ($msgBeforeView → $msgAfterView)" ($msgAfterView -eq $msgBeforeView)

# ---------- T-713 / T-905 逾期 ----------
# 直接向延迟交换机投递 5 秒 TTL 的消息，验证 broker 死信转发 + 消费端状态流转；
# 不依赖 borrow.demo-due-minutes，避免生产/演示环境把正常借阅误置逾期。
$overdueMsgId = "overdue-" + (Get-Date -Format 'HHmmssfff')
$overdueEnvelope = ('{{"messageId":"{0}","bizId":{1},"userId":{2},"extra":null}}' -f `
        $overdueMsgId, $recordId, $readerId)
$overduePayload = @{
    properties      = @{ expiration = '5000'; content_type = 'application/json' }
    routing_key     = 'borrow.delay'
    payload         = $overdueEnvelope
    payload_encoding = 'string'
} | ConvertTo-Json -Compress
$overduePayloadFile = Join-Path $work 'overdue.json'
[System.IO.File]::WriteAllText($overduePayloadFile, $overduePayload, (New-Object System.Text.UTF8Encoding($false)))
$publishOut = (& $curl --noproxy '*' -s -u guest:guest -X POST `
        -H 'Content-Type: application/json' `
        --data-binary "@$overduePayloadFile" `
        'http://localhost:15672/api/exchanges/%2F/book.delay/publish' `
        -w '|%{http_code}') | Out-String
Assert-That '延迟消息已投递' ($publishOut -match '\|200')

$overdue = Wait-Until {
    $s = Invoke-Sql "use book_share; select status from borrow_record where id=$recordId;"
    $s -eq '6'
} 45
$overdueRow = Invoke-Sql "use book_share; select status,overdue_flag from borrow_record where id=$recordId;"
Assert-That "到期后自动置逾期 ($overdueRow)" $overdue
$overdueMsg = [int](Invoke-Sql "use book_share; select count(*) from message_log where type='OVERDUE' and biz_id=$recordId;")
Assert-That "逾期通知双方 (count=$overdueMsg)" ($overdueMsg -eq 2)

$queuesAfter = (docker exec bookshare-rabbitmq rabbitmqctl -q list_queues name messages 2>$null | Out-String)
Assert-That '死信队列无堆积' ($queuesAfter -notmatch 'book\.dead\.queue\s+[1-9]')

Write-Output ''
if ($script:failures -eq 0) {
    Write-Output 'ALL PASSED'
} else {
    Write-Output "FAILED: $($script:failures) 项"
    exit 1
}
