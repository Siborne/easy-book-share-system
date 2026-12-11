<#
.SYNOPSIS
    公告、分类缓存与后台账号体系联调。
.DESCRIPTION
    覆盖 T-503 分类缓存、T-504/505/506 公告、T-412/413/414 用户/角色/菜单。
    需要应用已启动，docker 容器 bookshare-redis / bookshare-mysql 可访问。
.PARAMETER BaseUrl
    应用地址，默认 http://localhost:8080。
.EXAMPLE
    pwsh -File scripts\verify-admin-flow.ps1
#>
param(
    [string]$BaseUrl = 'http://localhost:8080'
)

$ErrorActionPreference = 'Stop'
$curl = Join-Path $env:SystemRoot 'System32\curl.exe'
$work = Join-Path $env:TEMP ("book-share-admin-" + (Get-Date -Format 'HHmmssfff'))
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
    param([string]$Username, [string]$CookieJar, [string]$Password = '123456')
    $page = Invoke-Curl @('-c', $CookieJar, '-b', $CookieJar, "$BaseUrl/login")
    $csrf = [regex]::Match($page.Body, 'name="_csrf"[^>]*content="([^"]+)"').Groups[1].Value
    $uuid = [regex]::Match($page.Body, 'name="uuid"[^>]*value="([^"]+)"').Groups[1].Value
    Invoke-Curl @("$BaseUrl/captcha?uuid=$uuid") | Out-Null
    $code = ((docker exec bookshare-redis redis-cli get "captcha:$uuid") | Out-String).Trim()
    $result = Invoke-Curl @('-c', $CookieJar, '-b', $CookieJar, '-X', 'POST', "$BaseUrl/doLogin",
        '--data-urlencode', "_csrf=$csrf",
        '--data-urlencode', "uuid=$uuid",
        '--data-urlencode', "username=$Username",
        '--data-urlencode', "password=$Password",
        '--data-urlencode', "captcha=$code")
    return "$($result.Status)|$($result.Redirect)"
}

function Get-Token {
    param([string]$CookieJar, [string]$Path)
    $page = Invoke-Curl @('-b', $CookieJar, "$BaseUrl$Path")
    return [regex]::Match($page.Body, 'name="_csrf"[^>]*content="([^"]+)"').Groups[1].Value
}

$adminJar = Join-Path $work 'admin.cookies'
Assert-That 'admin 登录' ((Login-As 'admin' $adminJar) -eq '302|/')

# ---------- 分类缓存 ----------
$before = ((docker exec bookshare-redis redis-cli get 'category:all') | Out-String).Trim()
Invoke-Curl @('-b', $adminJar, "$BaseUrl/book/publish") | Out-Null
$after = ((docker exec bookshare-redis redis-cli get 'category:all') | Out-String).Trim()
Assert-That "分类缓存写入 (len=$($after.Length))" ($after.Length -gt 0 -and $after -match '文学小说')
$catTtl = ((docker exec bookshare-redis redis-cli ttl 'category:all') | Out-String).Trim()
Assert-That "分类缓存 TTL 约 30 分钟 (ttl=$catTtl)" ([int]$catTtl -gt 1700 -and [int]$catTtl -le 1800)

$catToken = Get-Token $adminJar '/admin/category'
$newCatName = "缓存测试分类$(Get-Date -Format 'HHmmss')"
$catNameField = New-Field 'name' $newCatName
Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/category/save",
    '--data-urlencode', "_csrf=$catToken",
    '--data-urlencode', $catNameField,
    '--data-urlencode', 'sort=99',
    '--data-urlencode', 'status=1') | Out-Null
$afterSave = ((docker exec bookshare-redis redis-cli exists 'category:all') | Out-String).Trim()
Assert-That "新增分类后缓存被清除 (exists=$afterSave)" ($afterSave -eq '0')
$catId = Invoke-Sql "use book_share; select id from book_category where sort=99 order by id desc limit 1;"
Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/category/delete/$catId",
    '--data-urlencode', "_csrf=$catToken") | Out-Null

# ---------- 公告 ----------
$noticeTitle = "联调公告$(Get-Date -Format 'HHmmss')"
$noticeTitleField = New-Field 'title' $noticeTitle
$noticeContent = New-Field 'content' "第一行`n第二行 <script>alert(1)</script>"
$noticeToken = Get-Token $adminJar '/admin/notice'
Assert-That '公告管理页可访问' ($noticeToken.Length -gt 0)
$noticeIdBefore = [int](Invoke-Sql "use book_share; select coalesce(max(id),0) from notice;")
$saveNotice = Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/notice/save",
    '--data-urlencode', "_csrf=$noticeToken",
    '--data-urlencode', $noticeTitleField,
    '--data-urlencode', $noticeContent,
    '--data-urlencode', 'topFlag=1',
    '--data-urlencode', 'status=1')
$noticeId = Invoke-Sql "use book_share; select max(id) from notice;"
Assert-That "公告落库 (id=$noticeId, http=$($saveNotice.Status), to=$($saveNotice.Redirect))" ($noticeId -match '^\d+$')
Assert-That "公告为本次新增 (before=$noticeIdBefore)" ([int]$noticeId -gt $noticeIdBefore)

$homePage = Invoke-Curl @("$BaseUrl/")
Assert-That '首页展示该公告' ($homePage.Body -match $noticeTitle)
$detailPage = Invoke-Curl @("$BaseUrl/notice/$noticeId")
Assert-That '公告详情可访问' ($detailPage.Status -eq '200' -and $detailPage.Body -match '第二行')
Assert-That '公告正文已转义（无 script 标签执行）' (-not ($detailPage.Body -match '<script>alert\(1\)</script>'))
Assert-That '公告正文保留原始脚本文本' ($detailPage.Body -match '&lt;script&gt;alert\(1\)&lt;/script&gt;')

# 超长正文被拒
$longContent = New-Field 'content' ('x' * 5001)
$longTitle = New-Field 'title' '超长正文测试'
$longToken = Get-Token $adminJar '/admin/notice'
$longSave = Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/notice/save",
    '--data-urlencode', "_csrf=$longToken",
    '--data-urlencode', $longTitle,
    '--data-urlencode', $longContent,
    '--data-urlencode', 'status=1')
$longCount = Invoke-Sql "use book_share; select count(*) from notice where title='超长正文测试';"
Assert-That "超长正文被拒 (count=$longCount)" ($longCount -eq '0')

# 下线后前台不可见
$offToken = Get-Token $adminJar '/admin/notice'
Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/notice/status/$noticeId",
    '--data-urlencode', "_csrf=$offToken",
    '--data-urlencode', 'status=0') | Out-Null
$homeAfter = Invoke-Curl @("$BaseUrl/")
Assert-That '下线后首页不再展示' (-not ($homeAfter.Body -match $noticeTitle))
$detailAfter = Invoke-Curl @("$BaseUrl/notice/$noticeId")
Assert-That '下线后详情不可见' (-not ($detailAfter.Body -match '第二行'))

# 逻辑删除
$delToken = Get-Token $adminJar '/admin/notice'
Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/notice/delete/$noticeId",
    '--data-urlencode', "_csrf=$delToken") | Out-Null
$deleted = Invoke-Sql "use book_share; select deleted from notice where id=$noticeId;"
Assert-That "公告为逻辑删除 (deleted=$deleted)" ($deleted -eq '1')

# ---------- 用户管理 ----------
$userName = "u" + (Get-Date -Format 'HHmmss')
$userToken = Get-Token $adminJar '/admin/user'
Assert-That '用户管理页可访问' ($userToken.Length -gt 0)
$uNameField = New-Field 'username' $userName
$uNickField = New-Field 'nickname' '联调用户'
$createUser = Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/user/save",
    '--data-urlencode', "_csrf=$userToken",
    '--data-urlencode', $uNameField,
    '--data-urlencode', 'password=abc123',
    '--data-urlencode', $uNickField,
    '--data-urlencode', 'status=1',
    '--data-urlencode', 'roleIds=1')
$newUserId = Invoke-Sql "use book_share; select id from sys_user where username='$userName';"
Assert-That "创建用户 (id=$newUserId)" ($newUserId -match '^\d+$')
$pwdHashed = Invoke-Sql "use book_share; select password like '`$2a`$%' from sys_user where id=$newUserId;"
Assert-That "密码以 BCrypt 存储 (hashed=$pwdHashed)" ($pwdHashed -eq '1')
$roleBound = Invoke-Sql "use book_share; select count(*) from sys_user_role where user_id=$newUserId;"
Assert-That "角色已绑定 (count=$roleBound)" ([int]$roleBound -ge 1)

# 新用户可登录
$newJar = Join-Path $work 'new.cookies'
$newLogin = Login-As $userName $newJar 'abc123'
Assert-That "新用户可登录 (result=$newLogin)" ($newLogin -eq '302|/')

# 禁用后不可登录
$disToken = Get-Token $adminJar '/admin/user'
Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/user/status/$newUserId",
    '--data-urlencode', "_csrf=$disToken",
    '--data-urlencode', 'status=0') | Out-Null
$disabledJar = Join-Path $work 'disabled.cookies'
$disabledLogin = Login-As $userName $disabledJar 'abc123'
Assert-That "禁用后登录失败 (result=$disabledLogin)" ($disabledLogin -like '302|/login*')

# 启用后恢复
$enToken = Get-Token $adminJar '/admin/user'
Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/user/status/$newUserId",
    '--data-urlencode', "_csrf=$enToken",
    '--data-urlencode', 'status=1') | Out-Null
$enabledJar = Join-Path $work 'enabled.cookies'
$enabledLogin = Login-As $userName $enabledJar 'abc123'
Assert-That "启用后可登录 (result=$enabledLogin)" ($enabledLogin -eq '302|/')

# 管理员不可删除
$adminId = Invoke-Sql "use book_share; select id from sys_user where username='admin';"
$delUserToken = Get-Token $adminJar '/admin/user'
$delAdmin = Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/user/delete/$adminId",
    '--data-urlencode', "_csrf=$delUserToken")
$adminAlive = Invoke-Sql "use book_share; select deleted from sys_user where id=$adminId;"
Assert-That "管理员不可删除 (deleted=$adminAlive)" ($adminAlive -eq '0')

# ---------- 角色管理 ----------
$roleCode = "ROLE_T" + (Get-Date -Format 'HHmmss')
$roleName = "测试角色$(Get-Date -Format 'HHmmss')"
$roleToken = Get-Token $adminJar '/admin/role'
Assert-That '角色管理页可访问' ($roleToken.Length -gt 0)
$rNameField = New-Field 'roleName' $roleName
$rCodeField = New-Field 'roleCode' $roleCode
Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/role/save",
    '--data-urlencode', "_csrf=$roleToken",
    '--data-urlencode', $rNameField,
    '--data-urlencode', $rCodeField,
    '--data-urlencode', 'status=1') | Out-Null
$newRoleId = Invoke-Sql "use book_share; select id from sys_role where role_code='$roleCode';"
Assert-That "创建角色 (id=$newRoleId)" ($newRoleId -match '^\d+$')

$bindToken = Get-Token $adminJar '/admin/role'
Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/role/menus/$newRoleId",
    '--data-urlencode', "_csrf=$bindToken",
    '--data-urlencode', 'menuIds=2',
    '--data-urlencode', 'menuIds=3') | Out-Null
$bindCount = Invoke-Sql "use book_share; select count(*) from sys_role_menu where role_id=$newRoleId;"
Assert-That "角色菜单绑定 (count=$bindCount)" ($bindCount -eq '2')

# 有用户引用的角色不可删
$usedRoleId = Invoke-Sql "use book_share; select id from sys_role where role_code='ROLE_USER';"
$delRoleToken = Get-Token $adminJar '/admin/role'
$delUsedRole = Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/role/delete/$usedRoleId",
    '--data-urlencode', "_csrf=$delRoleToken")
$userRoleAlive = Invoke-Sql "use book_share; select count(*) from sys_role where id=$usedRoleId;"
Assert-That "被引用角色不可删除 (alive=$userRoleAlive)" ($userRoleAlive -eq '1')

# ---------- 菜单管理 ----------
$menuToken = Get-Token $adminJar '/admin/menu'
Assert-That '菜单管理页可访问' ($menuToken.Length -gt 0)
$menuName = "测试按钮$(Get-Date -Format 'HHmmss')"
$mNameField = New-Field 'menuName' $menuName
Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/menu/save",
    '--data-urlencode', "_csrf=$menuToken",
    '--data-urlencode', 'parentId=0',
    '--data-urlencode', $mNameField,
    '--data-urlencode', 'perms=test:demo',
    '--data-urlencode', 'type=2',
    '--data-urlencode', 'sort=200',
    '--data-urlencode', 'status=1') | Out-Null
$newMenuId = Invoke-Sql "use book_share; select id from sys_menu where sort=200 order by id desc limit 1;"
Assert-That "创建按钮菜单 (id=$newMenuId)" ($newMenuId -match '^\d+$')

# 按钮菜单不进导航（type=2 过滤）
$adminHome = Invoke-Curl @('-b', $adminJar, "$BaseUrl/")
Assert-That '按钮菜单不出现在导航' (-not ($adminHome.Body -match $menuName))

# 菜单可删除（无引用）
$delMenuToken = Get-Token $adminJar '/admin/menu'
Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/menu/delete/$newMenuId",
    '--data-urlencode', "_csrf=$delMenuToken") | Out-Null
$menuGone = Invoke-Sql "use book_share; select count(*) from sys_menu where id=$newMenuId;"
Assert-That "菜单已删除 (count=$menuGone)" ($menuGone -eq '0')

Write-Output ''
if ($script:failures -eq 0) {
    Write-Output "ALL PASSED"
} else {
    Write-Output "FAILED: $($script:failures) 项"
    exit 1
}
