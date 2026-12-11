@echo off
setlocal
set "SCRIPT_DIR=%~dp0"
call "%SCRIPT_DIR%00-env.bat"

echo ============================================
echo   ENVIRONMENT CHECK
echo ============================================
echo.
echo [1] JDK  ^(expected: 11^)
"%JAVA_HOME%\bin\java" -version
echo     JAVA_HOME = %JAVA_HOME%
echo.
echo [2] Maven
call mvn -v
echo.
echo [3] MySQL
"%MYSQL_BIN%\mysql.exe" -u%MYSQL_USER% -p%MYSQL_PWD% -N -e "SELECT CONCAT('MySQL ', VERSION());"
echo.
echo [4] Redis  ^(PONG means OK^)
"%REDIS_HOME%\redis-cli.exe" -p %REDIS_PORT% ping
echo.
echo [5] Listening ports
netstat -ano | findstr ":%REDIS_PORT%"
netstat -ano | findstr ":8080"
echo     ^(empty above means free^)
echo.
echo [6] Upload dir
if exist "%UPLOAD_DIR%" echo     OK      %UPLOAD_DIR%
if not exist "%UPLOAD_DIR%" echo     MISSING %UPLOAD_DIR%
echo.
echo [7] RabbitMQ  ^(not required in current phase^)
netstat -ano | findstr ":5672"
echo     ^(empty above means not running, as expected^)
echo.
echo ============================================
endlocal
