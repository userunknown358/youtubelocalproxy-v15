# PowerShell Build and Install Script for YouTube Proxy

$ErrorActionPreference = "Stop"

Write-Host "=== YouTube Proxy Build & Install ===" -ForegroundColor Cyan

# 1. Environment configuration
$env:ANDROID_PREFS_ROOT = $null

# Auto-detect Java 17
if (Test-Path "C:\Program Files\Java\jdk-17") {
    $env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
} elseif (Test-Path "C:\Program Files\Android\Android Studio\jbr") {
    $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
} else {
    Write-Host "Using default JAVA_HOME: $env:JAVA_HOME"
}

Write-Host "Using JAVA_HOME: $env:JAVA_HOME" -ForegroundColor Green

# 2. Build Debug APK with Gradle
Write-Host "Building APK with Gradle..." -ForegroundColor Yellow
& .\gradlew.bat assembleDebug

$apkPath = "app/build/outputs/apk/debug/app-debug.apk"
if (-not (Test-Path $apkPath)) {
    Write-Error "Build failed: $apkPath not found."
    exit 1
}

Write-Host "APK built successfully: $apkPath" -ForegroundColor Green

# 3. Check ADB devices
Write-Host "Checking connected devices..." -ForegroundColor Yellow
$adbOutput = adb devices
$adbOutput | Write-Host
$connectedDevices = $adbOutput | Select-String -Pattern "\tdevice\b"

if ($connectedDevices.Count -eq 0) {
    Write-Error "No connected ADB device found. Please connect your Android device with USB debugging enabled."
    exit 1
}

# 4. Install APK onto device
Write-Host "Installing APK onto connected device..." -ForegroundColor Yellow
adb install -r $apkPath

# 5. Launch Proxy App
Write-Host "Launching YouTube Proxy app..." -ForegroundColor Yellow
adb shell am start -n net.truehosting.ytproxy/com.viitube.proxy.MainActivity

Write-Host "=== Build and Installation Complete ===" -ForegroundColor Green
