# Proxy startup manifest fix — 2026-12-02

The independent-preview proxy APK had a startup-breaking manifest mismatch.

- The installed package/application ID is `net.truehosting.ytproxy`.
- The Java classes are compiled in `com.viitube.proxy`.
- Relative component names such as `.MainActivity` were resolved by Android as `net.truehosting.ytproxy.MainActivity`, which does not exist in the DEX.
- The application class and launcher activity therefore could not be instantiated, causing the proxy to crash at launch.

The manifest now uses fully qualified names for `CrashApplication`, `MainActivity`, `SettingsActivity`, and `ProxyService` under `com.viitube.proxy`. The package ID, versionCode 8, versionName 0.5, minSdk 9, targetSdk 33, permissions, DEX, and native libraries are preserved.

The APK was repackaged, zipaligned, and signed with the existing project debug key. `aapt dump badging` confirms the launcher activity resolves to `com.viitube.proxy.MainActivity`; `apksigner verify` passes v1/v2/v3; `resources.arsc` remains uncompressed. No physical-device runtime test was available.
