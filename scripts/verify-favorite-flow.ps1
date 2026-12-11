<#
.SYNOPSIS
    收藏链路联调：切换幂等、计数一致、我的收藏分页与取消。
.DESCRIPTION
    覆盖 T-801、T-802。需要应用已启动，docker 容器 bookshare-mysql / bookshare-redis 可访问。
.PARAMETER BaseUrl
    应用地址，默认 http://localhost:8080。
.EXAMPLE
    pwsh -File scripts\verify-favorite-flow.ps1
#>
param(
    [string]$BaseUrl = 'http://localhost:8080'
)

$ErrorActionPreference = 'Stop'
$curl = Join-Path $env:SystemRoot 'System32\curl.exe'
$work = Join-Path $env:TEMP ("book-share-favorite-" + (Get-Date -Format 'HHmmssfff'))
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
    return "$($result.Status)|$($result.Redirect)"
}

function Get-Token {
    param([string]$CookieJar, [string]$Path)
    $page = Invoke-Curl @('-b', $CookieJar, "$BaseUrl$Path")
    return [regex]::Match($page.Body, 'name="_csrf"[^>]*content="([^"]+)"').Groups[1].Value
}

$readerJar = Join-Path $work 'reader.cookies'
Assert-That 'reader 登录' ((Login-As 'reader' $readerJar) -eq '302|/')

$bookId = Invoke-Sql "use book_share; select id from book where status=1 and deleted=0 order by id desc limit 1;"
Assert-That "取到可收藏图书 (id=$bookId)" ($bookId -match '^\d+$')

$detail = Invoke-Curl @('-b', $readerJar, "$BaseUrl/book/detail/$bookId")
Assert-That '详情页可访问' ($detail.Status -eq '200')
$token = [regex]::Match($detail.Body, 'name="_csrf"[^>]*content="([^"]+)"').Groups[1].Value

$before = [int](Invoke-Sql "use book_share; select favorite_count from book where id=$bookId;")
$toggle = Invoke-Curl @('-b', $readerJar, '-X', 'POST', "$BaseUrl/user/favorites/toggle/$bookId",
    '--data-urlencode', "_csrf=$token")
$row = Invoke-Sql "use book_share; select count(*), min(favorite_count) from favorite f join book b on b.id=f.book_id where f.book_id=$bookId and f.user_id=2;"
Assert-That "收藏落库且计数 +1 (rows,count=$row)" ($row -eq "1`t$($before + 1)")

$toggleAgain = Invoke-Curl @('-b', $readerJar, '-X', 'POST', "$BaseUrl/user/favorites/toggle/$bookId",
    '--data-urlencode', "_csrf=$token")
$rowsAfterCancel = Invoke-Sql "use book_share; select count(*) from favorite where book_id=$bookId and user_id=2;"
$countAfterCancel = Invoke-Sql "use book_share; select favorite_count from book where id=$bookId;"
Assert-That "再次切换取消收藏且计数 -1 (rows=$rowsAfterCancel,count=$countAfterCancel)" `
    ($rowsAfterCancel -eq '0' -and $countAfterCancel -eq "$before")

# 连续切换 5 次，最终应回到未收藏且只有 0 行
1..5 | ForEach-Object {
    Invoke-Curl @('-b', $readerJar, '-X', 'POST', "$BaseUrl/user/favorites/toggle/$bookId",
        '--data-urlencode', "_csrf=$token") | Out-Null
}
$afterFive = Invoke-Sql "use book_share; select count(*), min(favorite_count) from favorite f join book b on b.id=f.book_id where f.book_id=$bookId and f.user_id=2;"
Assert-That "连点 5 次后无重复行 (rows,count=$afterFive)" ($afterFive -eq "1`t$($before + 1)")

# 收藏后进入我的收藏
$favPage = Invoke-Curl @('-b', $readerJar, "$BaseUrl/user/favorites")
Assert-That '我的收藏页可访问' ($favPage.Status -eq '200')
$favBookId = Invoke-Sql "use book_share; select book_id from favorite where user_id=2 order by id desc limit 1;"
Assert-That "我的收藏包含该书 (bookId=$favBookId)" ($favPage.Body -match "detail/$favBookId")

# 分页：size=1 时出现下一页入口
$paged = Invoke-Curl @('-b', $readerJar, "$BaseUrl/user/favorites?size=1")
$favTotal = [int](Invoke-Sql "use book_share; select count(*) from favorite where user_id=2;")
Assert-That "分页总数与库一致 (total=$favTotal)" `
    ($paged.Body -match ('共\s*(<[^>]+>)*\s*' + $favTotal + '\s*(</[^>]+>)*\s*本'))
Assert-That '分页出现下一页' ($favTotal -le 1 -or $paged.Body -match '下一页')

# 取消后列表即时移除
$cancel = Invoke-Curl @('-b', $readerJar, '-X', 'POST', "$BaseUrl/user/favorites/toggle/$favBookId",
    '--data-urlencode', "_csrf=$token")
$favAfter = Invoke-Curl @('-b', $readerJar, "$BaseUrl/user/favorites")
$stillThere = Invoke-Sql "use book_share; select count(*) from favorite where user_id=2 and book_id=$favBookId;"
Assert-That "取消后列表移除 (count=$stillThere)" ($stillThere -eq '0' -and -not ($favAfter.Body -match "detail/$favBookId"))

Write-Output ''
if ($script:failures -eq 0) {
    Write-Output "ALL PASSED"
} else {
    Write-Output "FAILED: $($script:failures) 项"
    exit 1
}
