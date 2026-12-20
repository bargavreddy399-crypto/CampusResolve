@echo off
setlocal
REM Secure local utility to generate a one-time production ADMIN or MAINTENANCE_STAFF SQL file
REM Passwords are entered privately (hidden) and never printed to stdout.

set "BASE_DIR=%~dp0"
if "%BASE_DIR:~-1%"=="\" set "BASE_DIR=%BASE_DIR:~0,-1%"
cd /d "%BASE_DIR%"

python python\provision_user.py
pause
