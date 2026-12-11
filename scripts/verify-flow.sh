#!/usr/bin/env bash
# 回归基线：对运行中的实例执行一组固定请求，输出 KEY=VALUE，便于重构前后 diff。
BASE=${BASE:-http://localhost:8080}
R=${REDIS_CLI:-D:/Siborne/redis/redis-cli.exe}
T=$(mktemp -d)
CSRF_RE='name="_csrf"[^>]*value="\K[^"]+'
UUID_RE='name="uuid"[^>]*value="\K[^"]+'

code() { curl -s -o /dev/null -w '%{http_code}' "$@"; }
redir() { curl -s -o /dev/null -w '%{http_code}|%{redirect_url}' "$@"; }
csrf_of() { curl -s -b "$1" "$BASE$2" | grep -oP "$CSRF_RE" | head -1; }
login() {
  rm -f "$2"
  curl -s -c "$2" "$BASE/login" -o "$T/lp"
  local c u k
  c=$(grep -oP "$CSRF_RE" "$T/lp" | head -1)
  u=$(grep -oP "$UUID_RE" "$T/lp" | head -1)
  curl -s -o /dev/null "$BASE/captcha?uuid=$u"
  k=$("$R" get "captcha:$u")
  redir -b "$2" -c "$2" -X POST "$BASE/doLogin" \
    --data-urlencode "username=$1" --data-urlencode "password=123456" \
    --data-urlencode "captcha=$k" --data-urlencode "uuid=$u" --data-urlencode "_csrf=$c"
}

echo "01_home=$(code "$BASE/")"
echo "02_list=$(code "$BASE/book/list")"
echo "03_detail=$(code "$BASE/book/detail/1")"
echo "04_login_page=$(code "$BASE/login")"
echo "05_admin_anon=$(redir "$BASE/admin/books")"
echo "06_user_anon=$(redir "$BASE/user/books")"
echo "07_user_anon_ajax=$(curl -s -o "$T/b" -w '%{http_code}' -H 'X-Requested-With: XMLHttpRequest' "$BASE/user/books")|$(cat "$T/b")"
echo "08_unknown_anon=$(redir "$BASE/no-such-page")"

J="$T/a.jar"; rm -f "$J"
curl -s -c "$J" "$BASE/login" -o "$T/lp"
CSRF=$(grep -oP "$CSRF_RE" "$T/lp" | head -1)
UUID=$(grep -oP "$UUID_RE" "$T/lp" | head -1)
echo "09_post_no_csrf=$(code -b "$J" -X POST "$BASE/doLogin" --data 'username=admin&password=123456')"
echo "10_post_missing_captcha=$(redir -b "$J" -X POST "$BASE/doLogin" --data-urlencode "_csrf=$CSRF" --data 'username=admin&password=123456')"
curl -s -o /dev/null "$BASE/captcha?uuid=$UUID"
CODE=$("$R" get "captcha:$UUID")
echo "11_captcha_len=${#CODE}"
echo "12_post_wrong_captcha=$(redir -b "$J" -X POST "$BASE/doLogin" --data-urlencode "_csrf=$CSRF" --data 'username=admin&password=123456&captcha=zzzz' --data-urlencode "uuid=$UUID")"
echo "13_captcha_key_after_fail=$("$R" exists "captcha:$UUID")"
echo "14_post_reuse_captcha=$(redir -b "$J" -X POST "$BASE/doLogin" --data-urlencode "_csrf=$CSRF" --data 'username=admin&password=123456' --data-urlencode "captcha=$CODE" --data-urlencode "uuid=$UUID")"

echo "15_login_admin=$(login admin "$T/adm.jar")"
echo "16_home_nick=$(curl -s -b "$T/adm.jar" "$BASE/" | grep -o '你好，[^<]*' | head -1)"
echo "17_admin_nav=$(curl -s -b "$T/adm.jar" "$BASE/admin/books" | sed -n '/admin-nav-inner/,/<\/div>/p' | grep -oE '>[^<>]+</a>' | sed 's/^>//;s|</a>$//' | tr '\n' ',')"
echo "18_admin_books=$(code -b "$T/adm.jar" "$BASE/admin/books")"
echo "19_admin_category=$(code -b "$T/adm.jar" "$BASE/admin/category")"
echo "20_my_books=$(code -b "$T/adm.jar" "$BASE/user/books")"

echo "21_login_reader=$(login reader "$T/rd.jar")"
echo "22_reader_admin=$(redir -b "$T/rd.jar" "$BASE/admin/books")"
echo "23_reader_admin_ajax=$(curl -s -b "$T/rd.jar" -o "$T/b" -w '%{http_code}' -H 'X-Requested-With: XMLHttpRequest' "$BASE/admin/books")|$(cat "$T/b")"
echo "24_reader_my_books=$(code -b "$T/rd.jar" "$BASE/user/books")"

A=$(csrf_of "$T/adm.jar" "/book/publish")
printf 'not an image' > "$T/bad.txt"
echo "25_rest_bad_upload=$(curl -s -b "$T/adm.jar" -o "$T/b" -w '%{http_code}' -X POST "$BASE/upload/book" -F "_csrf=$A" -F "file=@$T/bad.txt")|$(cat "$T/b")"
echo "26_detail_missing=$(curl -s -o "$T/b" -w '%{http_code}' "$BASE/book/detail/999999")|$(grep -c '图书不存在' "$T/b")"
echo "27_logout=$(redir -b "$T/adm.jar" -c "$T/adm.jar" -X POST "$BASE/logout" -d "_csrf=$A")"
echo "28_after_logout=$(redir -b "$T/adm.jar" "$BASE/user/books")"

rm -rf "$T"
