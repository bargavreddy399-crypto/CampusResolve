@echo off
setlocal EnableDelayedExpansion

REM CampusResolve Maven Wrapper Launcher (Windows)
REM Uses local mvn if installed, cached Maven in %USERPROFILE%\.m2\wrapper\dists, or downloads Maven 3.9.9.

set "BASE_DIR=%~dp0"
if "%BASE_DIR:~-1%"=="\" set "BASE_DIR=%BASE_DIR:~0,-1%"

REM Prefer explicit JAVA_HOME if set; otherwise avoid Oracle javapath shim hangs by locating JDK directly.
if not defined JAVA_HOME (
    for /d %%D in ("C:\Program Files\Java\jdk*") do set "JAVA_HOME=%%~fD"
)
if defined JAVA_HOME set "PATH=%JAVA_HOME%\bin;%PATH%"

where mvn >nul 2>nul
if %ERRORLEVEL%==0 (
    mvn -f "%BASE_DIR%\pom.xml" %*
    exit /b %ERRORLEVEL%
)

REM Search cached Maven distributions in user .m2 wrapper cache
set "MVN_BIN="
for /f "delims=" %%F in ('dir /b /s "%USERPROFILE%\.m2\wrapper\dists\mvn.cmd" 2^>nul') do (
    set "MVN_BIN=%%~fF"
)

if defined MVN_BIN (
    call "%MVN_BIN%" -f "%BASE_DIR%\pom.xml" %*
    exit /b !ERRORLEVEL!
)

REM Auto-download Maven 3.9.9 into user wrapper cache if none exists
set "MVN_VERSION=3.9.9"
set "MVN_DIST_DIR=%USERPROFILE%\.m2\wrapper\dists\apache-maven-%MVN_VERSION%"
set "MVN_ZIP=%MVN_DIST_DIR%\apache-maven-%MVN_VERSION%-bin.zip"
set "MVN_URL=https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/%MVN_VERSION%/apache-maven-%MVN_VERSION%-bin.zip"

if not exist "%MVN_DIST_DIR%" mkdir "%MVN_DIST_DIR%"
echo Downloading Apache Maven %MVN_VERSION%...
powershell -NoProfile -Command "[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12; Invoke-WebRequest -Uri '%MVN_URL%' -OutFile '%MVN_ZIP%'; Expand-Archive -Path '%MVN_ZIP%' -DestinationPath '%MVN_DIST_DIR%' -Force"
if errorlevel 1 (
    echo Failed to download Maven %MVN_VERSION%. Please install Maven manually or check internet access.
    exit /b 1
)

call "%MVN_DIST_DIR%\apache-maven-%MVN_VERSION%\bin\mvn.cmd" -f "%BASE_DIR%\pom.xml" %*
exit /b %ERRORLEVEL%
