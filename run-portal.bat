@echo off
setlocal
REM Convenience launcher for the Connected Mobile-Friendly Student Portal (requires Spring Boot API running)

set "BASE_DIR=%~dp0"
if "%BASE_DIR:~-1%"=="\" set "BASE_DIR=%BASE_DIR:~0,-1%"
cd /d "%BASE_DIR%"

echo Starting CampusResolve Connected Student Portal (http://localhost:8502)...
python -m streamlit run streamlit_app\portal_app.py --server.port 8502
