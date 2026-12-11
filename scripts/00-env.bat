@echo off
rem ============================================================
rem Shared environment variables.
rem No setlocal: caller scripts inherit these values.
rem Change ONLY this file when moving to another machine.
rem ============================================================

set "SCRIPT_DIR=%~dp0"

set "JAVA_HOME=C:\Program Files\Java\jdk-11"
set "PATH=%JAVA_HOME%\bin;%PATH%"

set "MYSQL_BIN=C:\Program Files\MySQL\MySQL Server 8.0\bin"
set "MYSQL_USER=root"
set "MYSQL_PWD=123456"
set "MYSQL_DB=book_share"

set "REDIS_HOME=D:\Siborne\redis"
set "REDIS_PORT=6379"

set "BOOKSHARE_HOME=D:\Siborne\book-drifting-sharing-system"
set "UPLOAD_DIR=D:\Siborne\upload\book"

if /i "%~1"=="show" (
  echo JAVA_HOME      = %JAVA_HOME%
  echo MYSQL_BIN      = %MYSQL_BIN%
  echo MYSQL_USER     = %MYSQL_USER%
  echo MYSQL_DB       = %MYSQL_DB%
  echo REDIS_HOME     = %REDIS_HOME%
  echo REDIS_PORT     = %REDIS_PORT%
  echo BOOKSHARE_HOME = %BOOKSHARE_HOME%
  echo UPLOAD_DIR     = %UPLOAD_DIR%
)
