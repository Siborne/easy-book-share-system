<#
.SYNOPSIS
    重构回归脚本：采集运行实例的过滤器链顺序与一组 HTTP 冒烟结果。
.DESCRIPTION
    过滤器链顺序直接取自应用启动日志（Spring Security 打印的 DefaultSecurityFilterChain）。
    HTTP 冒烟用 curl.exe 逐条执行：响应体先落临时文件再按 UTF-8 读取，避开管道按系统代码页解码。
    重构前后各跑一次，两次输出一致即说明请求处理流程、filter 顺序与 handler 行为未变。
.PARAMETER BaseUrl
    应用地址，默认 http://localhost:8080。
.PARAMETER ContainerName
    应用容器名，用于读取启动日志，默认 bookshare-app。
.PARAMETER OutFile
    结果写入的文件；不指定则只打印。
.EXAMPLE
    pwsh -File scripts\verify-regression.ps1 -OutFile before.txt
#>
param(
    [string]$BaseUrl = 'http://localhost:8080',
    [string]$ContainerName = 'bookshare-app',
    [string]$OutFile
)

$ErrorActionPreference = 'Stop'
$curl = Join-Path $env:SystemRoot 'System32\curl.exe'
$stamp = Get-Date -Format 'HHmmssfff'
$work = Join-Path $env:TEMP "book-share-regression-$stamp"
New-Item -ItemType Directory -Force -Path $work | Out-Null
$results = New-Object System.Collections.Generic.List[string]

function Add-Result {
    param([string]$Name, [string]$Value)
    $results.Add("$Name=$Value")
}

function Invoke-Curl {
    param([string[]]$CurlArgs)
    $bodyFile = Join-Path $work ("body-{0}.tmp" -f [guid]::NewGuid().ToString('N'))
    $meta = & $curl --noproxy '*' -s -o $bodyFile -w '%{http_code}|%{redirect_url}|%{content_type}' @CurlArgs
    $parts = ($meta | Out-String).Trim() -split '\|'
    $body = ''
    if (Test-Path -LiteralPath $bodyFile) {
        $body = [System.IO.File]::ReadAllText($bodyFile, [System.Text.Encoding]::UTF8)
        Remove-Item -LiteralPath $bodyFile -Force
    }
    return [pscustomobject]@{
        Status     = $parts[0]
        Redirect   = ($parts[1] -replace [regex]::Escape($BaseUrl), '')
        ContentType = $parts[2]
        Body       = $body
    }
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
    return ((docker exec bookshare-redis redis-cli get "captcha:$Uuid") | Out-String).Trim()
}

function Login-As {
    param([string]$Username, [string]$CookieJar)
    $login = Open-LoginPage $CookieJar
    Invoke-Curl @('-o', 'NUL', "$BaseUrl/captcha?uuid=$($login.Uuid)") | Out-Null
    $code = Get-CaptchaCode $login.Uuid
    $result = Invoke-Curl @('-b', $CookieJar, '-c', $CookieJar, '-X', 'POST', "$BaseUrl/doLogin",
        '--data-urlencode', "_csrf=$($login.Csrf)",
        '--data-urlencode', "uuid=$($login.Uuid)",
        '--data-urlencode', "username=$Username",
        '--data-urlencode', 'password=123456',
        '--data-urlencode', "captcha=$code")
    return "$($result.Status) $($result.Redirect)"
}

# ---- A. 过滤器链顺序（启动日志）----
$chainLine = docker logs $ContainerName 2>&1 |
    Select-String -Pattern 'Will secure any request with' |
    Select-Object -Last 1
$filters = @()
if ($chainLine) {
    $filters = [regex]::Matches($chainLine.Line, '([a-zA-Z0-9_.]+\.[A-Za-z0-9_]+)@[0-9a-f]+') |
        ForEach-Object { $_.Groups[1].Value }
    $index = 0
    foreach ($filter in $filters) {
        $index++
        Add-Result ("chain_{0:D2}" -f $index) $filter
    }
}
Add-Result 'chain_count' $filters.Count

# ---- B. 公开页面 ----
foreach ($pair in @(
        @('home', "$BaseUrl/"),
        @('book_list', "$BaseUrl/book/list"),
        @('login_page', "$BaseUrl/login"),
        @('register_page', "$BaseUrl/register"),
        @('css', "$BaseUrl/css/app.css"))) {
    Add-Result "http_$($pair[0])" (Invoke-Curl @($pair[1])).Status
}

# ---- C. 匿名访问受保护资源 ----
$anonJar = New-Session 'anon'
$anonAdmin = Invoke-Curl @('-b', $anonJar, "$BaseUrl/admin/books")
Add-Result 'anon_admin_redirect' "$($anonAdmin.Status) $($anonAdmin.Redirect)"
$anonUser = Invoke-Curl @('-b', $anonJar, "$BaseUrl/user/books")
Add-Result 'anon_user_redirect' "$($anonUser.Status) $($anonUser.Redirect)"
$anonAjax = Invoke-Curl @('-H', 'X-Requested-With: XMLHttpRequest', "$BaseUrl/user/books")
Add-Result 'anon_ajax_status' $anonAjax.Status
Add-Result 'anon_ajax_body' $anonAjax.Body

# ---- D. 登录与验证码 ----
$guestJar = New-Session 'guest'
$guest = Open-LoginPage $guestJar
Add-Result 'login_csrf_present' ([bool]$guest.Csrf)
Add-Result 'login_uuid_present' ([bool]$guest.Uuid)
$captcha = Invoke-Curl @("$BaseUrl/captcha?uuid=$($guest.Uuid)")
Add-Result 'captcha_content_type' $captcha.ContentType
Add-Result 'captcha_stored_in_redis' ([bool](Get-CaptchaCode $guest.Uuid))

$noCsrf = Invoke-Curl @('-b', $guestJar, '-X', 'POST', "$BaseUrl/doLogin",
    '--data-urlencode', 'username=admin', '--data-urlencode', 'password=123456')
Add-Result 'login_without_csrf' "$($noCsrf.Status) $($noCsrf.Redirect)"

$wrongCaptcha = Invoke-Curl @('-b', $guestJar, '-X', 'POST', "$BaseUrl/doLogin",
    '--data-urlencode', "_csrf=$($guest.Csrf)",
    '--data-urlencode', "uuid=$($guest.Uuid)",
    '--data-urlencode', 'username=admin',
    '--data-urlencode', 'password=123456',
    '--data-urlencode', 'captcha=0000')
Add-Result 'login_wrong_captcha' "$($wrongCaptcha.Status) $($wrongCaptcha.Redirect)"
Add-Result 'captcha_consumed_after_wrong' (-not [bool](Get-CaptchaCode $guest.Uuid))

$missingCaptcha = Invoke-Curl @('-b', $guestJar, '-X', 'POST', "$BaseUrl/doLogin",
    '--data-urlencode', "_csrf=$($guest.Csrf)",
    '--data-urlencode', 'username=admin',
    '--data-urlencode', 'password=123456')
Add-Result 'login_missing_captcha' "$($missingCaptcha.Status) $($missingCaptcha.Redirect)"

# ---- E. 管理员会话 ----
$adminJar = New-Session 'admin'
Add-Result 'admin_login' (Login-As 'admin' $adminJar)
$adminPage = Invoke-Curl @('-b', $adminJar, "$BaseUrl/admin/books")
Add-Result 'admin_books_status' $adminPage.Status
Add-Result 'admin_nav_category' ($adminPage.Body -match '分类管理')
Add-Result 'admin_nav_dashboard' ($adminPage.Body -match '数据看板')
Add-Result 'admin_placeholder_route_status' (Invoke-Curl @('-b', $adminJar, "$BaseUrl/admin/dashboard")).Status
$categoryPage = Invoke-Curl @('-b', $adminJar, "$BaseUrl/admin/category")
Add-Result 'admin_category_status' $categoryPage.Status
Add-Result 'admin_category_has_table' ($categoryPage.Body -match '<table')

# ---- F. 普通用户越权 ----
$readerJar = New-Session 'reader'
Add-Result 'reader_login' (Login-As 'reader' $readerJar)
Add-Result 'reader_admin_denied' "$(Invoke-Curl @('-b', $readerJar, "$BaseUrl/admin/books") |
    ForEach-Object { "$($_.Status) $($_.Redirect)" })"
$readerAjax = Invoke-Curl @('-b', $readerJar, '-H', 'X-Requested-With: XMLHttpRequest', "$BaseUrl/admin/books")
Add-Result 'reader_ajax_denied_status' $readerAjax.Status
Add-Result 'reader_ajax_denied_body' $readerAjax.Body
$readerPage = Invoke-Curl @('-b', $readerJar, "$BaseUrl/user/books")
Add-Result 'reader_user_books_status' $readerPage.Status
Add-Result 'reader_page_has_publish_entry' ($readerPage.Body -match '/book/publish')
Add-Result 'reader_page_has_status_tab_rejected' ($readerPage.Body -match 'status=4')
Add-Result 'reader_admin_placeholder_denied_status' (Invoke-Curl @('-b', $readerJar, "$BaseUrl/admin/dashboard")).Status

# ---- G. 登出 ----
$homePage = Invoke-Curl @('-b', $adminJar, "$BaseUrl/")
$logoutToken = [regex]::Match($homePage.Body, 'name="_csrf"[^>]*content="([^"]+)"').Groups[1].Value
$logout = Invoke-Curl @('-b', $adminJar, '-c', $adminJar, '-X', 'POST',
    '-H', "X-CSRF-TOKEN: $logoutToken", "$BaseUrl/logout")
Add-Result 'logout' "$($logout.Status) $($logout.Redirect)"
$afterLogout = Invoke-Curl @('-b', $adminJar, "$BaseUrl/admin/books")
Add-Result 'after_logout_admin_redirect' "$($afterLogout.Status) $($afterLogout.Redirect)"

# ---- H. 上传校验（登录后 Ajax）----
$uploadJar = New-Session 'upload'
Login-As 'admin' $uploadJar | Out-Null
$publishPage = Invoke-Curl @('-b', $uploadJar, "$BaseUrl/book/publish")
$uploadToken = [regex]::Match($publishPage.Body, 'name="_csrf"[^>]*content="([^"]+)"').Groups[1].Value
$fakeTxt = Join-Path $work 'fake.txt'
Set-Content -Path $fakeTxt -Value 'not an image' -Encoding ascii
$uploadBad = Invoke-Curl @('-b', $uploadJar, '-H', "X-CSRF-TOKEN: $uploadToken",
    '-F', "file=@$fakeTxt", "$BaseUrl/upload/book")
Add-Result 'upload_txt_rejected_status' $uploadBad.Status
Add-Result 'upload_txt_rejected_body' $uploadBad.Body
$uploadEmpty = Invoke-Curl @('-b', $uploadJar, '-H', "X-CSRF-TOKEN: $uploadToken",
    '-X', 'POST', "$BaseUrl/upload/book")
Add-Result 'upload_empty_status' $uploadEmpty.Status
Add-Result 'upload_empty_body' $uploadEmpty.Body
$uploadNoCsrf = Invoke-Curl @('-b', $uploadJar, '-X', 'POST', "$BaseUrl/upload/book")
Add-Result 'upload_without_csrf_status' $uploadNoCsrf.Status

$report = $results -join "`r`n"
if ($OutFile) {
    Set-Content -Path $OutFile -Value $report -Encoding UTF8
}
Write-Output $report
