# YouTube Proxy Build & Device Deployment Configuration

This document outlines the build configurations, environment setup, and automated scripts for compiling and installing the YouTube Proxy application (`net.truehosting.ytproxy`) directly onto your Android device.

---

## 1. Prerequisites

- **Android SDK**: Installed at `C:\Users\sayem\AppData\Local\Android\Sdk` (API Level 33 / Build Tools 33.0.2).
- **JDK Version**: Java 17 (located at `C:\Program Files\Java\jdk-17` or `C:\Program Files\Android\Android Studio\jbr`).
- **ADB**: Enabled on your device via USB Debugging.

---

## 2. Fast One-Click Build & Install

Automated scripts are included in the repository root:

### Option A: PowerShell Script (`build_and_install.ps1`)
Open PowerShell in the project root and run:
```powershell
.\build_and_install.ps1
```

### Option B: Command Prompt Batch File (`build_and_install.bat`)
Double-click or run from CMD:
```cmd
build_and_install.bat
```

---

## 3. Manual Build Commands

### Step 1: Unset Preferences Root & Set JDK
```powershell
$env:ANDROID_PREFS_ROOT = $null
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
```

### Step 2: Compile Debug APK
```powershell
.\gradlew.bat assembleDebug
```
Output path: `app/build/outputs/apk/debug/app-debug.apk`

### Step 3: Install & Launch on Device
```powershell
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n net.truehosting.ytproxy/com.viitube.proxy.MainActivity
```

---

## 4. Android Studio IDE Configuration

If building directly inside Android Studio:
1. Go to **File -> Settings -> Build, Execution, Deployment -> Build Tools -> Gradle**.
2. Set **Gradle JDK** to **Java 17** (`jdk-17` or `Embedded JDK / jbr`).
3. Select `:app` in the run configurations dropdown.
4. Click **Run** (`Shift + F10`) or **Debug** (`Shift + F9`) to compile and deploy to your connected device.
