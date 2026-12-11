@echo off
setlocal
set "SCRIPT_DIR=%~dp0"
call "%SCRIPT_DIR%00-env.bat"

cd /d "%BOOKSHARE_HOME%"
echo [APP] starting book-share on http://localhost:8080
echo [APP] press Ctrl+C to stop
call mvn -q -DskipTests spring-boot:run
endlocal
