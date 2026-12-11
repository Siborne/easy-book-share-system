@echo off
setlocal
set "SCRIPT_DIR=%~dp0"
set "BACKROOT=%SCRIPT_DIR%_backup"

for /f %%i in ('powershell -NoProfile -Command "Get-Date -Format yyyyMMdd-HHmm"') do set "STAMP=%%i"
set "DST=%BACKROOT%\%STAMP%"

echo [BACKUP] %SCRIPT_DIR%
echo      to  %DST%

if not exist "%BACKROOT%" mkdir "%BACKROOT%"
robocopy "%SCRIPT_DIR%." "%DST%" /E /XD "_backup" /NFL /NDL /NJH /NJS /NP >nul
if errorlevel 8 (
  echo [ERROR] backup failed, robocopy code %errorlevel%
  exit /b 1
)

echo Backup time : %DATE% %TIME%> "%DST%\MANIFEST.txt"
echo Source      : %SCRIPT_DIR%>> "%DST%\MANIFEST.txt"
echo.>> "%DST%\MANIFEST.txt"
echo File list:>> "%DST%\MANIFEST.txt"
dir /b /s "%DST%\*" | findstr /v "MANIFEST.txt" >> "%DST%\MANIFEST.txt"

echo [OK] backup done. Manifest: %DST%\MANIFEST.txt
endlocal
