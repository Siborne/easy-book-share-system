@echo off
setlocal
set "SCRIPT_DIR=%~dp0"
call "%SCRIPT_DIR%00-env.bat"

cd /d "%BOOKSHARE_HOME%"
echo [BUILD] mvn clean package -DskipTests
call mvn -B clean package -DskipTests
if errorlevel 1 (
  echo [ERROR] build failed
  exit /b 1
)
echo [OK] jar: %BOOKSHARE_HOME%\target\book-share-1.0.0.jar
endlocal
