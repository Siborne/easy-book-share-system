@echo off
setlocal
set "SCRIPT_DIR=%~dp0"
call "%SCRIPT_DIR%00-env.bat"

echo [Redis] starting from %REDIS_HOME%
if not exist "%REDIS_HOME%\redis-server.exe" (
  echo [ERROR] redis-server.exe not found. Check REDIS_HOME in 00-env.bat
  exit /b 1
)

start "Redis %REDIS_PORT%" /D "%REDIS_HOME%" "%REDIS_HOME%\redis-server.exe" "%REDIS_HOME%\redis.windows.conf"
timeout /t 2 >nul

"%REDIS_HOME%\redis-cli.exe" -p %REDIS_PORT% ping
if errorlevel 1 (
  echo [ERROR] Redis failed to start. See %REDIS_HOME%\server_log.txt
  exit /b 1
)
echo [OK] Redis is up on port %REDIS_PORT%
endlocal
