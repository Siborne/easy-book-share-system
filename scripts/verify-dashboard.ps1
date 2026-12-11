<#
.SYNOPSIS
    数据看板联调：5 个图表接口与库表统计对账、页面渲染与权限。
.DESCRIPTION
    覆盖 T-1007、T-1008。需要应用已启动，bookshare-mysql / bookshare-redis 可访问。
.PARAMETER BaseUrl
    应用地址，默认 http://localhost:8080。
.EXAMPLE
    pwsh -File scripts\verify-dashboard.ps1
#>
param(
    [string]$BaseUrl = 'http://localhost:8080'
)

$ErrorActionPreference = 'Stop'
$curl = Join-Path $env:SystemRoot 'System32\curl.exe'
$work = Join-Path $env:TEMP ("book-share-dashboard-" + (Get-Date -Format 'HHmmssfff'))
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
    return $result.Status
}

function Get-Chart {
    param([string]$CookieJar, [string]$Path)
    $resp = Invoke-Curl @('-b', $CookieJar, '-H', 'X-Requested-With: XMLHttpRequest', "$BaseUrl$Path")
    return [pscustomobject]@{
        Status = $resp.Status
        Json   = ($resp.Body | ConvertFrom-Json)
    }
}

function Sum-Values {
    param($Items)
    $total = 0
    foreach ($item in $Items) { $total += [int]$item.value }
    return $total
}

# ---------- 权限 ----------
$anon = Invoke-Curl @('-H', 'X-Requested-With: XMLHttpRequest', "$BaseUrl/admin/chart/category")
Assert-That '匿名访问图表接口被拒' ($anon.Status -eq '401')

$adminJar = Join-Path $work 'admin.cookies'
$readerJar = Join-Path $work 'reader.cookies'
Assert-That 'admin 登录' ((Login-As 'admin' $adminJar) -eq '302')
Assert-That 'reader 登录' ((Login-As 'reader' $readerJar) -eq '302')

$readerChart = Invoke-Curl @('-b', $readerJar, '-H', 'X-Requested-With: XMLHttpRequest',
    "$BaseUrl/admin/chart/category")
Assert-That 'reader 访问图表接口返回 403' ($readerChart.Status -eq '403')
Assert-That 'reader 访问看板页被拒' (
    (Invoke-Curl @('-b', $readerJar, "$BaseUrl/admin/dashboard")).Redirect -match '/403')

# ---------- 页面 ----------
$page = Invoke-Curl @('-b', $adminJar, "$BaseUrl/admin/dashboard")
Assert-That '看板页可访问' ($page.Status -eq '200')
foreach ($id in @('chartCategory', 'chartMonthly', 'chartHot', 'chartBookStatus', 'chartBorrowStatus')) {
    Assert-That "看板包含 $id" ($page.Body -match "id=`"$id`"")
}
Assert-That '看板加载 ECharts' ($page.Body -match '/js/echarts\.min\.js')
Assert-That '看板加载 dashboard.js' ($page.Body -match '/js/dashboard\.js')

# ---------- T-1007 五个接口 ----------
$category = Get-Chart $adminJar '/admin/chart/category'
Assert-That '分类占比接口 200' ($category.Status -eq '200' -and $category.Json.code -eq 200)
$categorySql = [int](Invoke-Sql "use book_share; select count(*) from book where deleted=0 and status=1;")
Assert-That "分类占比合计与库一致 ($(Sum-Values $category.Json.data) vs $categorySql)" (
    (Sum-Values $category.Json.data) -eq $categorySql)

$monthly = Get-Chart $adminJar '/admin/chart/monthly'
Assert-That '月度趋势接口 200' ($monthly.Status -eq '200' -and $monthly.Json.code -eq 200)
$monthlySql = [int](Invoke-Sql ("use book_share; select count(*) from book where deleted=0 " +
        "and create_time >= date_sub(curdate(), interval 6 month);"))
Assert-That "月度趋势合计与库一致 ($(Sum-Values $monthly.Json.data) vs $monthlySql)" (
    (Sum-Values $monthly.Json.data) -eq $monthlySql)
Assert-That '月度趋势按月份升序' (
    (@($monthly.Json.data | ForEach-Object { $_.name }) -join ',') -eq
    (@($monthly.Json.data | ForEach-Object { $_.name } | Sort-Object) -join ','))

$hot = Get-Chart $adminJar '/admin/chart/hot'
Assert-That '热门 Top10 接口 200' ($hot.Status -eq '200' -and $hot.Json.code -eq 200)
Assert-That '热门榜不超过 10 条' (@($hot.Json.data).Count -le 10)
$hotSql = Invoke-Sql ("use book_share; select view_count from book where deleted=0 and status=1 " +
        "order by view_count desc, id desc limit 1;")
if (@($hot.Json.data).Count -gt 0) {
    Assert-That "热门榜首位浏览量与库一致 ($($hot.Json.data[0].value) vs $hotSql)" (
        [int]$hot.Json.data[0].value -eq [int]$hotSql)
}

$bookStatus = Get-Chart $adminJar '/admin/chart/book-status'
Assert-That '图书状态接口 200' ($bookStatus.Status -eq '200' -and $bookStatus.Json.code -eq 200)
$bookStatusSql = [int](Invoke-Sql "use book_share; select count(*) from book where deleted=0;")
Assert-That "图书状态合计与库一致 ($(Sum-Values $bookStatus.Json.data) vs $bookStatusSql)" (
    (Sum-Values $bookStatus.Json.data) -eq $bookStatusSql)

$borrowStatus = Get-Chart $adminJar '/admin/chart/borrow-status'
Assert-That '借阅状态接口 200' ($borrowStatus.Status -eq '200' -and $borrowStatus.Json.code -eq 200)
$borrowStatusSql = [int](Invoke-Sql "use book_share; select count(*) from borrow_record where deleted=0;")
Assert-That "借阅状态合计与库一致 ($(Sum-Values $borrowStatus.Json.data) vs $borrowStatusSql)" (
    (Sum-Values $borrowStatus.Json.data) -eq $borrowStatusSql)

Write-Output ''
if ($script:failures -eq 0) {
    Write-Output 'ALL PASSED'
} else {
    Write-Output "FAILED: $($script:failures) 项"
    exit 1
}
