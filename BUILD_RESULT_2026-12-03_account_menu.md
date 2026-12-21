# Build result - account menu (2026-12-03)

Output: `YoutubeLocalProxy-account-menu.apk` (proxy only; client APK unchanged).
Source change: `YoutubeiEndpoint.java` (15.33 account menu order, YouTube Studio with secondary icon, Your data in YouTube, no Get YouTube Premium).
Recipe: aapt2 compile/link (package renamed to net.truehosting.ytproxy, versionCode 8, versionName 0.5), javac via `java -m jdk.compiler` (-source 8 -target 8 -parameters), d8 --min-api 9, conscrypt jni libs for 4 ABIs (stored), resources.arsc stored, zipalign -p 4, apksigner with debug.keystore.
Checks run: full source compiles; apksigner v1/v2/v3 verify; zipalign check; aapt badging (package, versions, minSdk 9); new URL strings present in the dex.
NOT run: install or on-screen test (no device/emulator). The menu order, the Studio icon and the secondary icon are unverified on screen.
