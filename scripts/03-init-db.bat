@echo off
setlocal
set "SCRIPT_DIR=%~dp0"
call "%SCRIPT_DIR%00-env.bat"

set "MYSQL=%MYSQL_BIN%\mysql.exe"
if not exist "%MYSQL%" (
  echo [ERROR] mysql.exe not found. Check MYSQL_BIN in 00-env.bat
  exit /b 1
)

echo [1/3] Running schema.sql  ^(DESTRUCTIVE: drops and recreates tables^)
"%MYSQL%" -u%MYSQL_USER% -p%MYSQL_PWD% --default-character-set=utf8mb4 < "%BOOKSHARE_HOME%\sql\schema.sql"
if errorlevel 1 (
  echo [ERROR] schema.sql failed
  exit /b 1
)

echo [2/3] Running data.sql  ^(idempotent^)
"%MYSQL%" -u%MYSQL_USER% -p%MYSQL_PWD% --default-character-set=utf8mb4 < "%BOOKSHARE_HOME%\sql\data.sql"
if errorlevel 1 (
  echo [ERROR] data.sql failed
  exit /b 1
)

echo [3/3] Verifying
"%MYSQL%" -u%MYSQL_USER% -p%MYSQL_PWD% --default-character-set=utf8mb4 -e "USE %MYSQL_DB%; SELECT COUNT(*) AS tables_count FROM information_schema.tables WHERE table_schema='%MYSQL_DB%'; SELECT COUNT(*) AS users FROM sys_user; SELECT COUNT(*) AS menus FROM sys_menu;"

echo [OK] Database %MYSQL_DB% is ready
endlocal
