<#
.SYNOPSIS
    收藏、书评与留言联调：前置条件、唯一性、平均分、分页、修改时限与后台治理。
.DESCRIPTION
    覆盖 T-801 ~ T-806。需要应用已启动，docker 容器 bookshare-mysql / bookshare-redis 可访问。
    脚本会注册三名临时读者、发布两本图书并走完借阅闭环，不依赖库中已有业务数据。
.PARAMETER BaseUrl
    应用地址，默认 http://localhost:8080。
.EXAMPLE
    pwsh -File scripts\verify-review-flow.ps1
#>
param(
    [string]$BaseUrl = 'http://localhost:8080'
)

$ErrorActionPreference = 'Stop'
$curl = Join-Path $env:SystemRoot 'System32\curl.exe'
$stamp = Get-Date -Format 'HHmmss'
$work = Join-Path $env:TEMP ("book-share-review-" + $stamp)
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
        Write-Host "PASS  $Name"
    } else {
        $script:failures++
        Write-Host "FAIL  $Name  $Detail"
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

function Register-User {
    param([string]$Prefix, [string]$Nickname)
    $name = "$Prefix$stamp"
    $jar = Join-Path $work "$name.cookies"
    $page = Invoke-Curl @('-c', $jar, '-b', $jar, "$BaseUrl/register")
    $csrf = [regex]::Match($page.Body, 'name="_csrf"[^>]*content="([^"]+)"').Groups[1].Value
    $nickField = New-Field 'nickname' $Nickname
    $reg = Invoke-Curl @('-c', $jar, '-b', $jar, '-X', 'POST', "$BaseUrl/register",
        '--data-urlencode', "_csrf=$csrf",
        '--data-urlencode', "username=$name",
        '--data-urlencode', 'password=123456',
        '--data-urlencode', 'confirmPassword=123456',
        '--data-urlencode', $nickField,
        '--data-urlencode', "email=$name@test.local")
    $login = Login-As $name $jar
    $id = Invoke-Sql "use book_share; select id from sys_user where username='$name';"
    Assert-That "注册并登录 $name (http=$($reg.Status), login=$login)" `
        ($login -like '302|*' -and $id -match '^\d+$')
    return @{ Name = $name; Jar = $jar; Id = $id }
}

function Publish-Book {
    param([string]$CookieJar, [string]$Title)
    $token = Get-Token $CookieJar '/book/publish'
    $titleField = New-Field 'title' $Title
    $authorField = New-Field 'author' '互动测试作者'
    $descField = New-Field 'description' '书评与留言联调'
    $result = Invoke-Curl @('-b', $CookieJar, '-X', 'POST', "$BaseUrl/book/publish",
        '--data-urlencode', "_csrf=$token",
        '--data-urlencode', $titleField,
        '--data-urlencode', $authorField,
        '--data-urlencode', 'categoryId=1',
        '--data-urlencode', 'mode=1',
        '--data-urlencode', 'borrowDays=3',
    '--data-urlencode', 'coverPath=/img/covers/c01.jpg',
        '--data-urlencode', $descField)
    $bookId = Invoke-Sql "use book_share; select max(id) from book;"
    Assert-That "发布图书 $Title (id=$bookId, http=$($result.Status))" ($bookId -match '^\d+$')
    return $bookId
}

function Approve-Book {
    param([string]$AdminJar, [string]$BookId)
    $token = Get-Token $AdminJar '/admin/books'
    Invoke-Curl @('-b', $AdminJar, '-X', 'POST', "$BaseUrl/admin/books/audit",
        '--data-urlencode', "_csrf=$token",
        '--data-urlencode', "bookId=$BookId",
        '--data-urlencode', 'pass=true') | Out-Null
    $status = Invoke-Sql "use book_share; select status from book where id=$BookId;"
    Assert-That "图书审核通过 (bookId=$BookId, status=$status)" ($status -eq '1')
}

function Complete-Borrow {
    param([string]$BorrowerJar, [string]$OwnerJar, [string]$BookId)
    # 防重锁按“图书+用户”计 10 秒，同一读者连续借还同一本书时需等锁过期
    Start-Sleep -Seconds 11
    $detail = Invoke-Curl @('-b', $BorrowerJar, "$BaseUrl/book/detail/$BookId")
    $applyToken = [regex]::Match($detail.Body, 'name="_csrf"[^>]*content="([^"]+)"').Groups[1].Value
    Invoke-Curl @('-b', $BorrowerJar, '-X', 'POST', "$BaseUrl/user/borrows/apply",
        '--data-urlencode', "_csrf=$applyToken",
        '--data-urlencode', "bookId=$BookId") | Out-Null
    $recordId = Invoke-Sql "use book_share; select id from borrow_record where book_id=$BookId and status=0 order by id desc limit 1;"

    $ownerToken = Get-Token $OwnerJar '/user/borrows?tab=received'
    Invoke-Curl @('-b', $OwnerJar, '-X', 'POST', "$BaseUrl/user/borrows/audit/$recordId",
        '--data-urlencode', "_csrf=$ownerToken",
        '--data-urlencode', 'pass=true') | Out-Null

    $borrowerToken = Get-Token $BorrowerJar '/user/borrows?tab=mine'
    Invoke-Curl @('-b', $BorrowerJar, '-X', 'POST', "$BaseUrl/user/borrows/return/$recordId",
        '--data-urlencode', "_csrf=$borrowerToken") | Out-Null

    $ownerToken = Get-Token $OwnerJar '/user/borrows?tab=received'
    Invoke-Curl @('-b', $OwnerJar, '-X', 'POST', "$BaseUrl/user/borrows/confirm-return/$recordId",
        '--data-urlencode', "_csrf=$ownerToken") | Out-Null

    $status = Invoke-Sql "use book_share; select status from borrow_record where id=$recordId;"
    Assert-That "借阅闭环完成 (recordId=$recordId, status=$status)" ($status -eq '3')
    return $recordId
}

function Add-Review {
    param([string]$CookieJar, [string]$RecordId, [string]$BookId, [int]$Rating, [string]$Content)
    $token = Get-Token $CookieJar "/book/detail/$BookId"
    $contentField = New-Field 'content' $Content
    return Invoke-Curl @('-b', $CookieJar, '-X', 'POST', "$BaseUrl/review/add",
        '--data-urlencode', "_csrf=$token",
        '--data-urlencode', "recordId=$RecordId",
        '--data-urlencode', "bookId=$BookId",
        '--data-urlencode', "rating=$Rating",
        '--data-urlencode', $contentField)
}

function Add-Message {
    param([string]$CookieJar, [string]$BookId, [string]$Content)
    $token = Get-Token $CookieJar "/book/detail/$BookId"
    $contentField = New-Field 'content' $Content
    return Invoke-Curl @('-b', $CookieJar, '-X', 'POST', "$BaseUrl/review/message",
        '--data-urlencode', "_csrf=$token",
        '--data-urlencode', "bookId=$BookId",
        '--data-urlencode', $contentField)
}

# ---------- 会话与数据准备 ----------
$adminJar = Join-Path $work 'admin.cookies'
$ownerJar = Join-Path $work 'owner.cookies'
Assert-That 'admin 登录' ((Login-As 'admin' $adminJar) -like '302|*')
Assert-That 'reader 登录' ((Login-As 'reader' $ownerJar) -like '302|*')

$u1 = Register-User 'rv1' "书评读者一$stamp"
$u2 = Register-User 'rv2' "书评读者二$stamp"
$u3 = Register-User 'rv3' "书评读者三$stamp"

$bookId = Publish-Book $ownerJar "互动测试图书$stamp"
Approve-Book $adminJar $bookId

$r1 = Complete-Borrow $u1.Jar $ownerJar $bookId
$r2 = Complete-Borrow $u2.Jar $ownerJar $bookId
$r3 = Complete-Borrow $u3.Jar $ownerJar $bookId

# ---------- T-803 发表书评 ----------
$review1 = Add-Review $u1.Jar $r1 $bookId 5 "五星书评-$stamp"
$review1Row = Invoke-Sql "use book_share; select id, rating from book_review where borrow_record_id=$r1;"
Assert-That "完成借阅后可评价 (id,rating=$review1Row)" ($review1Row -match "^\d+\t5$")
$review1Id = ($review1Row -split "`t")[0]

$duplicate = Add-Review $u1.Jar $r1 $bookId 4 "重复评价-$stamp"
$dupCount = Invoke-Sql "use book_share; select count(*) from book_review where borrow_record_id=$r1;"
Assert-That "同一记录重复评价被拒 (count=$dupCount)" `
    ($dupCount -eq '1' -and $duplicate.Body -match '该借阅已评价')

$otherUser = Add-Review $u2.Jar $r1 $bookId 4 "越权评价-$stamp"
$otherCount = Invoke-Sql "use book_share; select count(*) from book_review where borrow_record_id=$r1;"
Assert-That "非借阅人评价被拒 (count=$otherCount)" `
    ($otherCount -eq '1' -and $otherUser.Body -match '无权评价该借阅')

$tooLong = Add-Review $u1.Jar $r1 $bookId 5 ('x' * 501)
$longCount = Invoke-Sql "use book_share; select count(*) from book_review where borrow_record_id=$r1;"
Assert-That "书评超过 500 字被拒 (count=$longCount, http=$($tooLong.Status))" ($longCount -eq '1')

# ---------- T-804 展示、平均分、分页 ----------
$review2 = Add-Review $u2.Jar $r2 $bookId 4 ('y' * 500)
$review2Len = Invoke-Sql "use book_share; select char_length(content) from book_review where borrow_record_id=$r2;"
Assert-That "500 字书评可保存 (len=$review2Len)" ($review2Len -eq '500')

$review3 = Add-Review $u3.Jar $r3 $bookId 3 "三星书评-$stamp"
$review3Row = Invoke-Sql "use book_share; select id, rating from book_review where borrow_record_id=$r3;"
Assert-That "第三条书评落库 (id,rating=$review3Row)" ($review3Row -match "^\d+\t3$")
$review3Id = ($review3Row -split "`t")[0]

$detail = Invoke-Curl @('-b', $u1.Jar, "$BaseUrl/book/detail/$bookId")
Assert-That '平均分四舍五入为 4.0' ($detail.Body -match '平均 4\.0 分')
Assert-That '详情页展示昵称' ($detail.Body -match "书评读者一$stamp")
Assert-That '书评按时间倒序' `
    ($detail.Body.IndexOf("三星书评-$stamp") -lt $detail.Body.IndexOf("五星书评-$stamp"))

$avatar = Invoke-Sql "use book_share; update sys_user set avatar_path='/upload/book/avatar-test.png' where id=$($u1.Id); select row_count();"
$detailAvatar = Invoke-Curl @('-b', $u1.Jar, "$BaseUrl/book/detail/$bookId")
Assert-That "书评展示头像 (row=$avatar)" `
    ($detailAvatar.Body -match 'class="avatar-sm"' -and $detailAvatar.Body -match 'avatar-test\.png')
Invoke-Sql "use book_share; update sys_user set avatar_path=null where id=$($u1.Id);" | Out-Null

$paged = Invoke-Curl @('-b', $u1.Jar, "$BaseUrl/book/detail/${bookId}?size=1")
$page2 = Invoke-Curl @('-b', $u1.Jar, "$BaseUrl/book/detail/${bookId}?size=1&page=2")
$publicReviews = [int](Invoke-Sql "use book_share; select count(*) from book_review where book_id=$bookId and status=1 and deleted=0;")
$pagerInfo1 = [regex]::Match($paged.Body, 'pager-info">([^<]+)').Groups[1].Value.Trim()
$pagerInfo2 = [regex]::Match($page2.Body, 'pager-info">([^<]+)').Groups[1].Value.Trim()
Assert-That "书评分页可用 (public=$publicReviews, p1=$pagerInfo1, p2=$pagerInfo2)" `
    ($publicReviews -ge 2 -and $pagerInfo1 -eq "1 / $publicReviews" `
        -and $paged.Body -match 'page=2' -and $pagerInfo2 -eq "2 / $publicReviews")

# ---------- T-805 修改与删除 ----------
$adminToken = Get-Token $adminJar '/admin/review'
Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/review/status/$review3Id",
    '--data-urlencode', "_csrf=$adminToken",
    '--data-urlencode', 'status=0') | Out-Null
$hidden = Invoke-Curl @('-b', $u1.Jar, "$BaseUrl/book/detail/$bookId")
$hiddenStatus = Invoke-Sql "use book_share; select status from book_review where id=$review3Id;"
Assert-That "隐藏后详情页不展示 (status=$hiddenStatus)" `
    ($hiddenStatus -eq '0' -and -not ($hidden.Body -match "三星书评-$stamp") -and $hidden.Body -match '平均 4\.5 分')

$adminToken = Get-Token $adminJar '/admin/review'
Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/review/status/$review3Id",
    '--data-urlencode', "_csrf=$adminToken",
    '--data-urlencode', 'status=1') | Out-Null
$restored = Invoke-Curl @('-b', $u1.Jar, "$BaseUrl/book/detail/$bookId")
Assert-That '恢复后重新展示且平均分回到 4.0' `
    ($restored.Body -match "三星书评-$stamp" -and $restored.Body -match '平均 4\.0 分')

$adminToken = Get-Token $adminJar '/admin/review'
Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/review/delete/$review3Id",
    '--data-urlencode', "_csrf=$adminToken") | Out-Null
$deleted = Invoke-Sql "use book_share; select deleted from book_review where id=$review3Id;"
$afterDelete = Invoke-Curl @('-b', $u1.Jar, "$BaseUrl/book/detail/$bookId")
Assert-That "管理员软删除后详情页不展示 (deleted=$deleted)" `
    ($deleted -eq '1' -and -not ($afterDelete.Body -match "三星书评-$stamp") -and $afterDelete.Body -match '平均 4\.5 分')

$updateToken = Get-Token $u1.Jar '/user/borrows?tab=mine'
$updateContent = New-Field 'content' "修改后的书评-$stamp"
Invoke-Curl @('-b', $u1.Jar, '-X', 'POST', "$BaseUrl/review/update",
    '--data-urlencode', "_csrf=$updateToken",
    '--data-urlencode', "id=$review1Id",
    '--data-urlencode', "recordId=$r1",
    '--data-urlencode', "bookId=$bookId",
    '--data-urlencode', 'rating=4',
    '--data-urlencode', $updateContent) | Out-Null
$updated = Invoke-Sql "use book_share; select rating, content from book_review where id=$review1Id;"
Assert-That "24 小时内可修改 (rating,content=$updated)" ($updated -match "^4\t修改后的书评-$stamp$")

Invoke-Sql "use book_share; update book_review set create_time=date_sub(now(), interval 2 day) where id=$review1Id;" | Out-Null
$lateToken = Get-Token $u1.Jar '/user/borrows?tab=mine'
$lateContent = New-Field 'content' "超时修改-$stamp"
$late = Invoke-Curl @('-b', $u1.Jar, '-X', 'POST', "$BaseUrl/review/update",
    '--data-urlencode', "_csrf=$lateToken",
    '--data-urlencode', "id=$review1Id",
    '--data-urlencode', "recordId=$r1",
    '--data-urlencode', "bookId=$bookId",
    '--data-urlencode', 'rating=3',
    '--data-urlencode', $lateContent)
$lateRating = Invoke-Sql "use book_share; select rating from book_review where id=$review1Id;"
Assert-That "超过 24 小时修改被拒 (rating=$lateRating)" `
    ($lateRating -eq '4' -and $late.Body -match '已超过可修改时间')

# ---------- T-806 留言 ----------
$guestJar = Join-Path $work 'guest.cookies'
$guestDetail = Invoke-Curl @('-c', $guestJar, '-b', $guestJar, "$BaseUrl/book/detail/$bookId")
$guestToken = [regex]::Match($guestDetail.Body, 'name="_csrf"[^>]*content="([^"]+)"').Groups[1].Value
$guestMessage = Invoke-Curl @('-b', $guestJar, '-X', 'POST', "$BaseUrl/review/message",
    '--data-urlencode', "_csrf=$guestToken",
    '--data-urlencode', "bookId=$bookId",
    '--data-urlencode', 'content=guest-message')
Assert-That "游客留言跳登录 (http=$($guestMessage.Status), to=$($guestMessage.Redirect))" `
    ($guestMessage.Status -eq '302' -and $guestMessage.Redirect -match '/login')

$msgPrefix = "msg-$stamp-"
$okMessage = Add-Message $u1.Jar $bookId ($msgPrefix + ('a' * (200 - $msgPrefix.Length)))
$msgCount = Invoke-Sql "use book_share; select count(*) from book_message where book_id=$bookId and content like '$msgPrefix%';"
Assert-That "200 字留言可保存 (count=$msgCount, http=$($okMessage.Status))" ($msgCount -eq '1')

$tooLongMessage = Add-Message $u1.Jar $bookId ($msgPrefix + ('b' * (201 - $msgPrefix.Length)))
$msgCountAfterLong = Invoke-Sql "use book_share; select count(*) from book_message where book_id=$bookId and content like '$msgPrefix%';"
Assert-That "201 字留言被拒 (count=$msgCountAfterLong)" ($msgCountAfterLong -eq '1')

$messageId = Invoke-Sql "use book_share; select id from book_message where book_id=$bookId and content like '$msgPrefix%' order by id desc limit 1;"
$detailMessage = Invoke-Curl @('-b', $u1.Jar, "$BaseUrl/book/detail/$bookId")
Assert-That '留言在详情页展示' ($detailMessage.Body -match [regex]::Escape($msgPrefix))

$adminToken = Get-Token $adminJar '/admin/review?tab=message'
Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/review/message/status/$messageId",
    '--data-urlencode', "_csrf=$adminToken",
    '--data-urlencode', 'status=0') | Out-Null
$messageHidden = Invoke-Curl @('-b', $u1.Jar, "$BaseUrl/book/detail/$bookId")
$messageStatus = Invoke-Sql "use book_share; select status from book_message where id=$messageId;"
Assert-That "管理员隐藏留言后不展示 (status=$messageStatus)" `
    ($messageStatus -eq '0' -and -not ($messageHidden.Body -match [regex]::Escape($msgPrefix)))

$adminToken = Get-Token $adminJar '/admin/review?tab=message'
Invoke-Curl @('-b', $adminJar, '-X', 'POST', "$BaseUrl/admin/review/message/delete/$messageId",
    '--data-urlencode', "_csrf=$adminToken") | Out-Null
$messageDeleted = Invoke-Sql "use book_share; select deleted from book_message where id=$messageId;"
$messageAfterDelete = Invoke-Curl @('-b', $u1.Jar, "$BaseUrl/book/detail/$bookId")
Assert-That "管理员软删除留言后不展示 (deleted=$messageDeleted)" `
    ($messageDeleted -eq '1' -and -not ($messageAfterDelete.Body -match [regex]::Escape($msgPrefix)))

# ---------- 前置条件：未完成借阅不能评价 ----------
$book2 = Publish-Book $ownerJar "互动前置图书$stamp"
Approve-Book $adminJar $book2
Start-Sleep -Seconds 11
$detail2 = Invoke-Curl @('-b', $u1.Jar, "$BaseUrl/book/detail/$book2")
$applyToken2 = [regex]::Match($detail2.Body, 'name="_csrf"[^>]*content="([^"]+)"').Groups[1].Value
Invoke-Curl @('-b', $u1.Jar, '-X', 'POST', "$BaseUrl/user/borrows/apply",
    '--data-urlencode', "_csrf=$applyToken2",
    '--data-urlencode', "bookId=$book2") | Out-Null
$r4 = Invoke-Sql "use book_share; select id from borrow_record where book_id=$book2 and status=0 order by id desc limit 1;"
$ownerToken = Get-Token $ownerJar '/user/borrows?tab=received'
Invoke-Curl @('-b', $ownerJar, '-X', 'POST', "$BaseUrl/user/borrows/audit/$r4",
    '--data-urlencode', "_csrf=$ownerToken",
    '--data-urlencode', 'pass=true') | Out-Null
$unfinished = Add-Review $u1.Jar $r4 $book2 5 "未完成借阅评价-$stamp"
$unfinishedCount = Invoke-Sql "use book_share; select count(*) from book_review where borrow_record_id=$r4;"
Assert-That "未完成借阅不能评价 (count=$unfinishedCount)" `
    ($unfinishedCount -eq '0' -and $unfinished.Body -match '借阅完成后才能评价')

Write-Output ''
if ($script:failures -eq 0) {
    Write-Output "ALL PASSED"
} else {
    Write-Output "FAILED: $($script:failures) 项"
    exit 1
}
