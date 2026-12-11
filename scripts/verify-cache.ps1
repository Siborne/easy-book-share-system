<#
.SYNOPSIS
    缓存与统计联调：详情、列表、首页、失效、降级、浏览量回写、热门榜与未读数。
.DESCRIPTION
    覆盖 T-1001~T-1006。需要应用、MySQL、Redis、RabbitMQ 已由 compose 启动。
    会新增一本测试图书并修改其状态，不影响其他数据。
.PARAMETER BaseUrl
    应用地址，默认 http://localhost:8080。
.EXAMPLE
    pwsh -File scripts\verify-cache.ps1
#>
param(
    [string]$BaseUrl = 'http://localhost:8080'
)

$ErrorActionPreference = 'Stop'
$curl = Join-Path $env:SystemRoot 'System32\curl.exe'
$work = Join-Path $env:TEMP ("book-share-cache-" + (Get-Date -Format 'HHmmssfff'))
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

function Invoke-Redis {
    param([string[]]$RedisArgs)
    return ((& docker exec bookshare-redis redis-cli @RedisArgs | Out-String).Trim())
}

function Get-LogLine {
    return [int]((docker logs bookshare-app 2>&1 | Measure-Object -Line).Lines)
}

function Get-NewLog {
    param([int]$From)
    return (docker logs bookshare-app 2>&1 | Select-Object -Skip $From)
}

function Count-DetailSql {
    param([int]$From)
    return (@(Get-NewLog $From | Select-String -Pattern 'WHERE b\.id = \? AND b\.deleted = 0').Count)
}

function Login-As {
    param([string]$Username, [string]$CookieJar)
    $page = Invoke-Curl @('-c', $CookieJar, '-b', $CookieJar, "$BaseUrl/login")
    $csrf = [regex]::Match($page.Body, 'name="_csrf"[^>]*content="([^"]+)"').Groups[1].Value
    $uuid = [regex]::Match($page.Body, 'name="uuid"[^>]*value="([^"]+)"').Groups[1].Value
    Invoke-Curl @("$BaseUrl/captcha?uuid=$uuid") | Out-Null
    $code = Invoke-Redis @('get', "captcha:$uuid")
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
    $file = Join-Path $work ("field-{0}.tmp" -f [guid]::NewGuid().ToString('N'))
    [System.IO.File]::WriteAllText($file, $Value, (New-Object System.Text.UTF8Encoding($false)))
    return "$Name@$file"
}

function Clear-BookCache {
    param([long]$BookId)
    Invoke-Redis @('del', "book:detail:$BookId", 'home:index', 'notice:front:5', 'category:all') | Out-Null
    $keys = Invoke-Redis @('--scan', '--pattern', 'book:list:*')
    foreach ($key in ($keys -split "`n" | Where-Object { $_ })) {
        Invoke-Redis @('del', $key) | Out-Null
    }
}

# ---------- 登录 ----------
$adminJar = Join-Path $work 'admin.cookies'
$readerJar = Join-Path $work 'reader.cookies'
Assert-That 'admin 登录' ((Login-As 'admin' $adminJar) -eq '302')
Assert-That 'reader 登录' ((Login-As 'reader' $readerJar) -eq '302')

# ---------- 准备一本已上架图书 ----------
$title = "缓存验证图书$(Get-Date -Format 'HHmmss')"
$token = Get-Token $readerJar '/book/publish'
$publish = Invoke-Curl @('-b', $readerJar, '-X', 'POST', "$BaseUrl/book/publish",
    '--data-urlencode', "_csrf=$token",
    '--data-urlencode', (New-FormField 'title' $title),
    '--data-urlencode', (New-FormField 'author' '缓存作者'),
    '--data-urlencode', 'categoryId=1',
    '--data-urlencode', 'mode=1',
    '--data-urlencode', 'borrowDays=7',
    '--data-urlencode', 'coverPath=/img/covers/c01.jpg',
    '--data-urlencode', (New-FormField 'description' '缓存验证用'))
$bookId = [long](Invoke-Sql "use book_share; select id from book order by id desc limit 1;")
Assert-That "测试图书已发布 (id=$bookId)" (
    ($publish.Status -eq '200' -or $publish.Redirect -match '/user/books') -and $bookId -gt 0)

$adminToken = Get-Token $adminJar '/admin/books'
Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/books/audit",
    '--data-urlencode', "_csrf=$adminToken",
    '--data-urlencode', "bookId=$bookId",
    '--data-urlencode', 'pass=true') | Out-Null
$status = Invoke-Sql "use book_share; select status from book where id=$bookId;"
Assert-That "审核通过 (status=$status)" ($status -eq '1')
Clear-BookCache $bookId

# ---------- T-1001 详情缓存 ----------
$start = Get-LogLine
$first = Invoke-Curl @("$BaseUrl/book/detail/$bookId")
Start-Sleep -Milliseconds 400
$second = Invoke-Curl @("$BaseUrl/book/detail/$bookId")
Start-Sleep -Milliseconds 400
$detailSql = Count-DetailSql $start
$ttl = [int](Invoke-Redis @('ttl', "book:detail:$bookId"))
Assert-That '详情页两次访问均 200' ($first.Status -eq '200' -and $second.Status -eq '200')
Assert-That "详情缓存命中后不再查库 (SQL=$detailSql)" ($detailSql -eq 1)
Assert-That "详情缓存 TTL 约 10 分钟 (ttl=$ttl)" ($ttl -gt 500 -and $ttl -le 600)

$missing = Invoke-Curl @("$BaseUrl/book/detail/99999999")
$nullMark = Invoke-Redis @('get', 'book:detail:99999999')
$nullTtl = [int](Invoke-Redis @('ttl', 'book:detail:99999999'))
Assert-That '不存在的图书返回错误页' ($missing.Body -match 'state-code')
Assert-That "空值缓存已写入 (ttl=$nullTtl)" ($nullMark -match '__NULL__' -and $nullTtl -gt 0 -and $nullTtl -le 60)

# ---------- T-1002 失效与延迟双删 ----------
$editToken = Get-Token $readerJar "/book/edit/$bookId"
$newTitle = "$title-已改"
Invoke-Curl @('-b', $readerJar, '-X', 'POST', "$BaseUrl/book/edit/$bookId",
    '--data-urlencode', "_csrf=$editToken",
    '--data-urlencode', (New-FormField 'title' $newTitle),
    '--data-urlencode', (New-FormField 'author' '缓存作者'),
    '--data-urlencode', 'categoryId=1',
    '--data-urlencode', 'mode=1',
    '--data-urlencode', 'borrowDays=7',
    '--data-urlencode', 'coverPath=/img/covers/c01.jpg') | Out-Null
$afterEdit = Invoke-Curl @("$BaseUrl/book/detail/$bookId")
Assert-That '编辑后详情立即显示新标题' ($afterEdit.Body -match [regex]::Escape($newTitle))
Start-Sleep -Seconds 11
$keyAfterDelay = Invoke-Redis @('exists', "book:detail:$bookId")
Assert-That "延迟双删后详情键不存在 (exists=$keyAfterDelay)" ($keyAfterDelay -eq '0')

# 审核是另一条写路径：重新提交审核后通过，详情应立即可借
$editToken2 = Get-Token $readerJar "/book/edit/$bookId"
Invoke-Curl @('-b', $readerJar, '-X', 'POST', "$BaseUrl/book/edit/$bookId",
    '--data-urlencode', "_csrf=$editToken2",
    '--data-urlencode', (New-FormField 'title' $newTitle),
    '--data-urlencode', (New-FormField 'author' '缓存作者'),
    '--data-urlencode', 'categoryId=1',
    '--data-urlencode', 'mode=2',
    '--data-urlencode', 'borrowDays=7',
    '--data-urlencode', 'coverPath=/img/covers/c01.jpg') | Out-Null
$pending = Invoke-Sql "use book_share; select status from book where id=$bookId;"
$adminToken2 = Get-Token $adminJar '/admin/books'
Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/books/audit",
    '--data-urlencode', "_csrf=$adminToken2",
    '--data-urlencode', "bookId=$bookId",
    '--data-urlencode', 'pass=true') | Out-Null
$afterAudit = Invoke-Curl @("$BaseUrl/book/detail/$bookId")
Assert-That "改模式触发重审 (status=$pending)" ($pending -eq '0')
Assert-That '审核后详情立即显示可借' ($afterAudit.Body -match 'tag-s1')

# ---------- T-1003 列表缓存 ----------
Clear-BookCache $bookId
$start = Get-LogLine
1..4 | ForEach-Object { Invoke-Curl @("$BaseUrl/book/list?page=$_&size=5") | Out-Null }
Start-Sleep -Milliseconds 500
$listFirstSql = @(Get-NewLog $start | Select-String -Pattern 'Preparing: SELECT b\.id').Count
Clear-BookCache $bookId
$start = Get-LogLine
1..4 | ForEach-Object { Invoke-Curl @("$BaseUrl/book/list?page=$_&size=5") | Out-Null }
Start-Sleep -Milliseconds 500
$listSecondSql = @(Get-NewLog $start | Select-String -Pattern 'Preparing: SELECT b\.id').Count
$page4Key = Invoke-Redis @('--scan', '--pattern', 'book:list:*p4-*')
Assert-That "列表首次回源 4 次 (SQL=$listFirstSql)" ($listFirstSql -eq 4)
Assert-That "列表二次仅第 4 页回源 (SQL=$listSecondSql)" ($listSecondSql -eq 1)
Assert-That '第 4 页不写缓存' ([string]::IsNullOrWhiteSpace($page4Key))

$versionBefore = Invoke-Redis @('get', 'book:list:ver')
if ([string]::IsNullOrWhiteSpace($versionBefore)) { $versionBefore = '0' }
$offlineToken = Get-Token $readerJar '/user/books'
Invoke-Curl @('-b', $readerJar, '-X', 'POST', "$BaseUrl/book/offline/$bookId",
    '--data-urlencode', "_csrf=$offlineToken") | Out-Null
$versionAfter = [int](Invoke-Redis @('get', 'book:list:ver'))
Assert-That "写操作递增列表版本 ($versionBefore -> $versionAfter)" ($versionAfter -eq ([int]$versionBefore + 1))
$listAfter = Invoke-Curl @("$BaseUrl/book/list?page=1&size=50")
Assert-That '下架后列表不再展示该书' (-not ($listAfter.Body -match [regex]::Escape($newTitle)))

# 恢复上架，供后续浏览与首页验证
$adminToken3 = Get-Token $adminJar '/admin/books'
Invoke-Sql "use book_share; update book set status=1 where id=$bookId;" | Out-Null
Clear-BookCache $bookId

# ---------- T-1004 首页聚合 ----------
Clear-BookCache $bookId
$start = Get-LogLine
$home1 = Invoke-Curl @("$BaseUrl/")
Start-Sleep -Milliseconds 400
$home2 = Invoke-Curl @("$BaseUrl/")
Start-Sleep -Milliseconds 400
$homeSql = @(Get-NewLog $start | Select-String -Pattern 'Preparing: SELECT b\.id').Count
$homeTtl = [int](Invoke-Redis @('ttl', 'home:index'))
Assert-That '首页两次访问均 200' ($home1.Status -eq '200' -and $home2.Status -eq '200')
Assert-That "首页聚合回源一次，二次命中 (SQL=$homeSql)" ($homeSql -eq 2)
Assert-That "首页缓存 TTL 约 5 分钟 (ttl=$homeTtl)" ($homeTtl -gt 200 -and $homeTtl -le 300)

$noticeTitle = "缓存公告$(Get-Date -Format 'HHmmss')"
$noticeToken = Get-Token $adminJar '/admin/notice'
Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/notice/save",
    '--data-urlencode', "_csrf=$noticeToken",
    '--data-urlencode', (New-FormField 'title' $noticeTitle),
    '--data-urlencode', (New-FormField 'content' '公告缓存失效验证'),
    '--data-urlencode', 'topFlag=0',
    '--data-urlencode', 'status=1') | Out-Null
$homeAfterNotice = Invoke-Curl @("$BaseUrl/")
Assert-That '发布公告后首页立即展示' ($homeAfterNotice.Body -match [regex]::Escape($noticeTitle))

# ---------- T-1005 浏览量回写与热门榜 ----------
$beforeView = [long](Invoke-Sql "use book_share; select view_count from book where id=$bookId;")
Invoke-Redis @('del', "book:view:$bookId") | Out-Null
1..5 | ForEach-Object { Invoke-Curl @("$BaseUrl/book/detail/$bookId") | Out-Null }
Start-Sleep -Seconds 2
$afterView = [long](Invoke-Sql "use book_share; select view_count from book where id=$bookId;")
$viewDelta = $afterView - $beforeView
Assert-That "浏览 5 次库中 +5 (delta=$viewDelta)" ($viewDelta -eq 5)
Assert-That '浏览量不写站内信' (
    (Invoke-Sql "use book_share; select count(*) from message_log where type='VIEW';") -eq '0')

$hotScore = Invoke-Redis @('zscore', 'book:hot:rank', "$bookId")
Assert-That "热门榜累计浏览权重 (score=$hotScore)" (-not [string]::IsNullOrWhiteSpace($hotScore))

Invoke-Redis @('set', "book:view:$bookId", '7') | Out-Null
Assert-That "热门榜含测试图书 (score=$hotScore)" (-not [string]::IsNullOrWhiteSpace($hotScore))

# ---------- T-1006 未读数缓存 ----------
$readerId = Invoke-Sql "use book_share; select id from sys_user where username='reader';"
Invoke-Redis @('del', "user:unread:$readerId") | Out-Null
$messages = Invoke-Curl @('-b', $readerJar, "$BaseUrl/user/messages")
$dbUnread = [int](Invoke-Sql "use book_share; select count(*) from message_log where user_id=$readerId and read_flag=0;")
$cachedUnread = [int](Invoke-Redis @('get', "user:unread:$readerId"))
Assert-That '消息中心可访问' ($messages.Status -eq '200')
Assert-That "缓存缺失时从库重建 (cache=$cachedUnread db=$dbUnread)" ($cachedUnread -eq $dbUnread)
$badge = [regex]::Match($messages.Body, 'nav-badge[^>]*>(\d+)<').Groups[1].Value
Assert-That "导航红点与未读数一致 (badge=$badge)" (
    [string]::IsNullOrEmpty($badge) -or [int]$badge -eq $dbUnread)

# ---------- 清理测试数据 ----------
Invoke-Sql ("use book_share; delete from notice where title='$noticeTitle'; " +
    "delete from borrow_record where book_id=$bookId; delete from book where id=$bookId;") | Out-Null
Clear-BookCache $bookId

Write-Output ''
if ($script:failures -eq 0) {
    Write-Output 'ALL PASSED'
} else {
    Write-Output "FAILED: $($script:failures) 项"
    exit 1
}
