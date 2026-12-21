# Build result - comments container without separators (2026-12-10)

Output: `YoutubeLocalProxy-comments-container-no-lines.apk` (net.truehosting.ytproxy, versionCode 8, versionName 0.5, minSdk 9, target 33).
Built without Gradle from `usedtools.zip` with the recipe of `BUILD_RESULT_2026-12-03.md` (aapt2 compile/link with manifest copy at com.viitube.proxy + `--rename-manifest-package`,
javac via `java -m jdk.compiler` `-g:none -parameters -source 8 -target 8` + core-lambda-stubs, `MethodParameters` renamed, d8 `--min-api 9`, conscrypt jni libs as `lib/<abi>`, arsc/png stored, zipalign -p 4, apksigner with `debug.keystore`).
Checks run: compile, d8, zipalign -c, apksigner v1/v2/v3 verify, aapt2 badging. NOT run: install or on-screen test.
