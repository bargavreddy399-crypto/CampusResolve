@echo off
setlocal
REM Convenience launcher for the separate Streamlit Online Analysis Demo (local preview)

set "BASE_DIR=%~dp0"
if "%BASE_DIR:~-1%"=="\" set "BASE_DIR=%BASE_DIR:~0,-1%"
cd /d "%BASE_DIR%"

echo Starting CampusResolve Streamlit Online Analysis Demo...
python -m streamlit run streamlit_app\app.py
