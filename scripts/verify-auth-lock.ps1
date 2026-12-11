<#
.SYNOPSIS
    认证专项联调：记住我、退出登录、登录失败计数与锁定。
.DESCRIPTION
    覆盖 T-406、T-407。需要应用、MySQL、Redis 已由 compose 启动。
    会新建一个临时用户并在结束时删除，不影响既有账号。
.PARAMETER BaseUrl
    应用地址，默认 http://localhost:8080。
.EXAMPLE
    pwsh -File scripts\verify-auth-lock.ps1
#>
param(
    [string]$BaseUrl = 'http://localhost:8080'
)

$ErrorActionPreference = 'Stop'
$curl = Join-Path $env:SystemRoot 'System32\curl.exe'
$stamp = Get-Date -Format 'HHmmss'
$work = Join-Path $env:TEMP ("book-share-auth-" + $stamp)
New-Item -ItemType Directory -Force -Path $work | Out-Null
$script:failures = 0
$username = "lock$stamp"
$password = '123456'
$passwordHash = '$2a$10$hxDatVrm27lehq/SYnbfD.h.JNUAXKbr0CFdqLZ8kk.NyEc6COGBK'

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
    $value = Get-Content -LiteralPath $outFile -Raw -Encoding UTF8
    if ($null -eq $value) {
        return ''
    }
    return $value.Trim()
}

function Get-Redis {
    param([string[]]$RedisArgs)
    return (& docker exec bookshare-redis redis-cli @RedisArgs | Out-String).Trim()
}

function New-Session {
    param([string]$Name)
    $cookieJar = Join-Path $work "$Name.cookies"
    if (Test-Path -LiteralPath $cookieJar) {
        Remove-Item -LiteralPath $cookieJar -Force
    }
    return $cookieJar
}

function Open-LoginPage {
    param([string]$CookieJar)
    $page = Invoke-Curl @('-b', $CookieJar, '-c', $CookieJar, "$BaseUrl/login")
    $csrf = [regex]::Match($page.Body, 'name="_csrf"[^>]*content="([^"]+)"').Groups[1].Value
    $uuid = [regex]::Match($page.Body, 'name="uuid"[^>]*value="([^"]+)"').Groups[1].Value
    return @{ Csrf = $csrf; Uuid = $uuid }
}

function Get-CaptchaCode {
    param([string]$Uuid)
    return (Get-Redis @('get', "captcha:$Uuid"))
}

function Invoke-Login {
    param(
        [string]$CookieJar,
        [string]$LoginName,
        [string]$LoginPassword,
        [switch]$RememberMe
    )
    $login = Open-LoginPage $CookieJar
    Invoke-Curl @('-o', 'NUL', "$BaseUrl/captcha?uuid=$($login.Uuid)") | Out-Null
    $code = Get-CaptchaCode $login.Uuid
    $form = @('-b', $CookieJar, '-c', $CookieJar, '-X', 'POST', "$BaseUrl/doLogin",
        '--data-urlencode', "_csrf=$($login.Csrf)",
        '--data-urlencode', "uuid=$($login.Uuid)",
        '--data-urlencode', "username=$LoginName",
        '--data-urlencode', "password=$LoginPassword",
        '--data-urlencode', "captcha=$code")
    if ($RememberMe) {
        $form += @('--data-urlencode', 'remember-me=on')
    }
    return Invoke-Curl $form
}

# ---------- 准备临时用户 ----------
Invoke-Sql ("use book_share; delete from sys_user_role where user_id in " +
    "(select id from sys_user where username='$username'); " +
    "delete from sys_user where username='$username'; " +
    "insert into sys_user(username,password,nickname,status) " +
    "values('$username','$passwordHash','锁定测试',1); " +
    "insert into sys_user_role(user_id,role_id) " +
    "select id,1 from sys_user where username='$username';") | Out-Null
$userId = Invoke-Sql "use book_share; select id from sys_user where username='$username';"
Assert-That "临时用户已创建 (id=$userId)" (-not [string]::IsNullOrWhiteSpace($userId))

# ---------- T-406 记住我 ----------
$rememberJar = New-Session 'remember'
$rememberLogin = Invoke-Login $rememberJar $username $password -RememberMe
Assert-That "勾选记住我后登录成功 ($($rememberLogin.Status) $($rememberLogin.Redirect))" (
    $rememberLogin.Redirect -eq '/')
$rememberCookie = Get-Content -LiteralPath $rememberJar -Encoding UTF8 |
    Where-Object { $_ -match 'remember-me' }
Assert-That '响应写入 remember-me Cookie' ([bool]$rememberCookie)

$cookieJar = New-Session 'cookie-only'
    # curl 只识别带 Netscape 头的 cookie 文件，裸 Cookie 行会被当成无效格式而丢弃。
    Set-Content -LiteralPath $cookieJar -Encoding UTF8 -Value @(
        '# Netscape HTTP Cookie File', '', $rememberCookie)
$byCookie = Invoke-Curl @('-b', $cookieJar, "$BaseUrl/user/books")
Assert-That "仅凭 remember-me Cookie 可访问 (http=$($byCookie.Status))" ($byCookie.Status -eq '200')

$logoutToken = [regex]::Match(
    (Invoke-Curl @('-b', $rememberJar, "$BaseUrl/")).Body,
    'name="_csrf"[^>]*value="([^"]+)"').Groups[1].Value
$logout = Invoke-Curl @('-b', $rememberJar, '-c', $rememberJar, '-X', 'POST', "$BaseUrl/logout",
    '--data-urlencode', "_csrf=$logoutToken")
Assert-That "退出后跳转首页 ($($logout.Status) $($logout.Redirect))" (
    $logout.Status -eq '302' -and $logout.Redirect -eq '/')
$afterLogout = Invoke-Curl @('-b', $rememberJar, "$BaseUrl/user/books")
Assert-That "退出后访问受保护页被重定向 (http=$($afterLogout.Status))" (
    $afterLogout.Status -eq '302' -and $afterLogout.Redirect -match '^/login')

# ---------- T-407 连续失败锁定 ----------
$failJar = New-Session 'fail'
for ($i = 1; $i -le 5; $i++) {
    $attempt = Invoke-Login $failJar $username 'wrong-password'
    Assert-That "第 $i 次密码错误被拒 (http=$($attempt.Status))" (
        $attempt.Status -eq '302' -and $attempt.Redirect -match '^/login\?error=')
}
$failCount = Get-Redis @('get', "login:fail:$username")
$lockExists = Get-Redis @('exists', "login:lock:$username")
$lockTtl = [int](Get-Redis @('ttl', "login:lock:$username"))
Assert-That "失败计数为 5 (count=$failCount)" ($failCount -eq '5')
Assert-That "锁定键已写入 (exists=$lockExists)" ($lockExists -eq '1')
Assert-That "锁定 TTL 约 15 分钟 (ttl=$lockTtl)" ($lockTtl -gt 840 -and $lockTtl -le 900)

$lockedJar = New-Session 'locked'
$sixth = Invoke-Login $lockedJar $username $password
$decoded = [System.Uri]::UnescapeDataString($sixth.Redirect)
Assert-That "第 6 次正确密码仍被锁 (to=$decoded)" (
    $sixth.Status -eq '302' -and $decoded -match '账号已锁定')
$lockedPage = Invoke-Curl @('-b', $lockedJar, "$BaseUrl/user/books")
Assert-That '锁定期间未建立登录会话' (
    $lockedPage.Status -eq '302' -and $lockedPage.Redirect -match '^/login')

Get-Redis @('del', "login:fail:$username", "login:lock:$username") | Out-Null
$recovered = Invoke-Login (New-Session 'recovered') $username $password
$countAfter = Get-Redis @('exists', "login:fail:$username")
$lockAfter = Get-Redis @('exists', "login:lock:$username")
Assert-That "解锁后可正常登录 (to=$($recovered.Redirect))" ($recovered.Redirect -eq '/')
Assert-That "登录成功清零计数 (fail=$countAfter lock=$lockAfter)" (
    $countAfter -eq '0' -and $lockAfter -eq '0')

# ---------- 清理 ----------
Invoke-Sql ("use book_share; delete from sys_user_role where user_id=$userId; " +
    "delete from sys_user where id=$userId;") | Out-Null
Get-Redis @('del', "login:fail:$username", "login:lock:$username") | Out-Null

Write-Output ''
if ($script:failures -eq 0) {
    Write-Output 'ALL PASSED'
} else {
    Write-Output "FAILED: $($script:failures) 项"
    exit 1
}
