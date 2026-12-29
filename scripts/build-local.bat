@echo off
where gradle >nul 2>nul
if errorlevel 1 (
  echo Gradle 9.9.3 is required. Install Gradle and add it to PATH.
  exit /b 1
)
gradle --version
if errorlevel 1 exit /b 1
gradle --no-daemon :app:assembleDebug
if errorlevel 1 exit /b 1
echo APK: app\build\outputs\apk\debug\app-debug.apk
