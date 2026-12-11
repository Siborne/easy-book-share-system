@echo off
setlocal enabledelayedexpansion
set "FOUND=0"

for /f "tokens=5" %%p in ('netstat -ano ^| findstr ":8080" ^| findstr LISTENING') do (
  echo [APP] killing PID %%p
  taskkill /F /PID %%p >nul 2>&1
  set "FOUND=1"
)

if "!FOUND!"=="0" (
  echo [SKIP] nothing is listening on 8080
) else (
  echo [OK] port 8080 released
)
endlocal
