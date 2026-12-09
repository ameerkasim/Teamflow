@echo off
setlocal enabledelayedexpansion

echo ======================================================================
echo   ISSAC TEAM TASK MANAGEMENT (ISSAC TTM) - PRODUCTION RELEASE BUILD
echo   Package ID:   com.aistudio.teamflow.kxmpzq
echo   Version Code: 10
echo   Version Name: 1.0.7
echo ======================================================================
echo.

rem Determine keystore path
if "%KEYSTORE_PATH%"=="" (
    set "KEYSTORE_PATH=%~dp0my-upload-key.jks"
)

if not exist "!KEYSTORE_PATH!" (
    echo [ERROR] Keystore file not found at:
    echo         !KEYSTORE_PATH!
    echo.
    echo Please place your production 'my-upload-key.jks' in this directory:
    echo         %~dp0
    echo Or set the KEYSTORE_PATH environment variable:
    echo         set "KEYSTORE_PATH=C:\path\to\my-upload-key.jks"
    echo.
    exit /b 1
)

echo [OK] Located upload keystore: !KEYSTORE_PATH!
echo.

rem Prompt for keystore password if not already set
if "%STORE_PASSWORD%"=="" (
    set /p "STORE_PASSWORD=Enter Keystore Password (STORE_PASSWORD): "
    echo.
)

rem Prompt for key password if not already set
if "%KEY_PASSWORD%"=="" (
    set /p "KEY_PASSWORD=Enter Key Password (KEY_PASSWORD) [Press Enter if same as Keystore]: "
    if "!KEY_PASSWORD!"=="" (
        set "KEY_PASSWORD=!STORE_PASSWORD!"
    )
    echo.
)

echo Starting production release build...
echo Running: gradlew.bat :app:assembleRelease
echo.

call "%~dp0gradlew.bat" :app:assembleRelease

if errorlevel 1 (
    echo.
    echo [ERROR] Build failed. Please verify that:
    echo   1. The keystore password and key password are correct.
    echo   2. The key alias in your keystore is 'upload'.
    echo   3. Android SDK / Java 17+ is installed and accessible.
    exit /b %errorlevel%
)

echo.
echo ======================================================================
echo   BUILD SUCCESSFUL!
echo ======================================================================
set "OUT_APK=%~dp0app\build\outputs\apk\release\app-release.apk"

if exist "!OUT_APK!" (
    echo [SUCCESS] Signed release APK created at:
    echo           !OUT_APK!
    echo.
    echo You can now upload this APK to GitHub Releases (Tag v1.0.7) or Google Play.
) else (
    echo [WARNING] Build completed but APK was not found at standard path:
    echo           !OUT_APK!
)

endlocal
