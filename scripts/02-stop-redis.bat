@echo off
setlocal
set "SCRIPT_DIR=%~dp0"
call "%SCRIPT_DIR%00-env.bat"

"%REDIS_HOME%\redis-cli.exe" -p %REDIS_PORT% ping >nul 2>&1
if errorlevel 1 (
  echo [SKIP] Redis is not running
  exit /b 0
)

rem Demo environment: skip snapshot on shutdown. Use "shutdown" instead of "shutdown nosave" in production.
"%REDIS_HOME%\redis-cli.exe" -p %REDIS_PORT% shutdown nosave
echo [OK] Redis stopped
endlocal
