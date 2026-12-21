@echo off
setlocal

echo === YouTube Proxy Build ^& Install ===

rem Unset ANDROID_PREFS_ROOT to prevent AGP conflicts
set ANDROID_PREFS_ROOT=

rem Set JAVA_HOME to JDK 17 or Android Studio JBR if available
if exist "C:\Program Files\Java\jdk-17" (
    set "JAVA_HOME=C:\Program Files\Java\jdk-17"
) else if exist "C:\Program Files\Android\Android Studio\jbr" (
    set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
)

echo Using JAVA_HOME: %JAVA_HOME%

echo Building Debug APK with Gradle...
call gradlew.bat assembleDebug
if %ERRORLEVEL% neq 0 (
    echo Build failed with error code %ERRORLEVEL%
    exit /b %ERRORLEVEL%
)

echo Checking connected ADB devices...
adb devices

echo Installing APK onto device...
adb install -r app\build\outputs\apk\debug\app-debug.apk
if %ERRORLEVEL% neq 0 (
    echo Installation failed with error code %ERRORLEVEL%
    exit /b %ERRORLEVEL%
)

echo Launching YouTube Proxy app...
adb shell am start -n net.truehosting.ytproxy/com.viitube.proxy.MainActivity

echo === Build and Installation Complete ===
endlocal
