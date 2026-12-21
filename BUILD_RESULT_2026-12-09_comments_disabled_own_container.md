# Build result - comments disabled own container (2026-12-09)

Output: `YoutubeLocalProxy-comments-disabled-own-container.apk` (net.truehosting.ytproxy, versionCode 8, versionName 0.5, minSdk 9, target 33).

Built without Gradle from `usedtools.zip` (android.jar, build-tools r33.0.2, conscrypt 2.5.2 AAR, nanohttpd 2.3.1) with the recipe of `BUILD_RESULT_2026-12-03.md`:
aapt2 compile/link (manifest copy at com.viitube.proxy + `--rename-manifest-package`, `-A` assets), javac `-g:none -parameters -source 8 -target 8` with
`core-lambda-stubs.jar` on the bootclasspath, `MethodParameters` renamed to `XethodParameters` in the .class files, d8 `--min-api 9`, conscrypt jni libs added as
`lib/<abi>`, resources.arsc and png stored, zipalign -p 4, apksigner with `debug.keystore`.

Checks run: javac and d8 succeed (only the usual conscrypt desugaring warnings), zipalign passes, apksigner v1/v2/v3 verify, aapt2 badging shows the package/version.
NOT run: install or on-screen test. How the disabled row looks (size, grey background, divider, link colour) is unverified.
