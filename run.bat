@echo off
setlocal EnableDelayedExpansion

REM CampusResolve Windows Desktop Launcher
REM Checks Java, locates the packaged shaded JAR (building it if needed), and starts the app.

set "BASE_DIR=%~dp0"
if "%BASE_DIR:~-1%"=="\" set "BASE_DIR=%BASE_DIR:~0,-1%"
cd /d "%BASE_DIR%"

REM Avoid Oracle javapath shim issues by preferring JAVA_HOME or direct JDK install
if not defined JAVA_HOME (
    for /d %%D in ("C:\Program Files\Java\jdk*") do set "JAVA_HOME=%%~fD"
)
if defined JAVA_HOME (
    set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
) else (
    set "JAVA_EXE=java"
)

set "JAR_PATH=%BASE_DIR%\target\campus-resolve-1.0.0-shaded.jar"

if not exist "%JAR_PATH%" (
    echo Packaged JAR not found at %JAR_PATH%.
    echo Building CampusResolve with Maven Wrapper...
    call "%BASE_DIR%\mvnw.cmd" clean package -DskipTests
    if errorlevel 1 (
        echo Build failed. Please review the error above.
        pause
        exit /b 1
    )
)

echo Starting CampusResolve Desktop Application...
"%JAVA_EXE%" -jar "%JAR_PATH%"
if errorlevel 1 (
    echo CampusResolve exited with an error.
    pause
    exit /b 1
)
