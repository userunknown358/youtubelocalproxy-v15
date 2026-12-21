# Build result - Subscriptions channel icons made by the proxy (2026-12-16)

Output: `YoutubeLocalProxy-channel-avatars-proxy.apk` (net.truehosting.ytproxy, versionCode 8 / 0.5, launcher com.viitube.proxy.MainActivity).

Recipe (tools from `usedtools.zip`: android.jar, build-tools r33.0.2, nanohttpd-2.3.1.jar, conscrypt-android-2.5.2.aar): aapt2 compile + link with a manifest copy at package `com.viitube.proxy` and `--rename-manifest-package net.truehosting.ytproxy` (so `R` lands in com.viitube.proxy), `--java gen`; javac via `java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -g:none` against android.jar + nanohttpd + conscrypt classes.jar (all 79 sources + R, no errors, 478 classes); `\x00\x10MethodParameters` renamed to `XethodParameters` in 8 class files; d8 --min-api 9 (only the two usual conscrypt desugaring warnings); conscrypt `jni/<abi>` .so added as `lib/<abi>` (4 ABIs); resources.arsc and the png stored; zipalign -p 4; apksigner with `debug.keystore` (v1/v2/v3 verify; certificate SHA-256 d2266b12...f527, same as the earlier proxy builds).

Checks run: compile of the new `ChannelAvatarEndpoint`, dex checksum, signature verify, zipalign, badging (package, sdk 9, launcher).
NOT run: install, on-screen test, any request to /proxy/avatar/. Whether the 15.33.34 client draws the bar icons larger is unverified.

## Second build (same day): `YoutubeLocalProxy-subs-channel-shelf.apk`
Same recipe, script `build.sh` logic as above (compile clean, d8, v1/v2/v3 signature verified, zipalign ok, same debug certificate). Adds the channel shelf and the `subs_channel_shelf` setting. NOT installed or run.

## Correction
Both builds above lacked `-A app/src/main/assets` in `aapt2 link` (no assets in the APK, videos did not play). Third build `YoutubeLocalProxy-assets-fix.apk` has all 11 assets; same key, v1/v2/v3 verified, zipalign ok. Not installed or run.

## Fourth build: `YoutubeLocalProxy-subs-grid.apk`
Built with `aapt2 link -A app/src/main/assets` (11 assets verified), same key, v1/v2/v3 ok, zipalign ok. Channel grid for Subscriptions (see HANDOFF). Not installed or run.

## Fifth build: `YoutubeLocalProxy-subs-larger-bar.apk`
Assets verified (11), same key, signature and zipalign ok. Subscriptions bar style raw 3 (60dp, names under). Not installed or run.

## Sixth build: `YoutubeLocalProxy-channel-cogwheel.apk`
Assets verified (11), same key, signature and zipalign ok. Adds the 15.x own-channel cogwheel (header field 39). Not installed or run.

## Seventh build: `YoutubeLocalProxy-cogwheel-link.apk`
Assets verified (11), same key, signature and zipalign ok. Own-channel cogwheel as a header link item (field 15). Not installed or run.

## Eighth build: `YoutubeLocalProxy-own-channel-gear.apk`
Clean compile, assets verified (11), same key, signature and zipalign ok. Modern header + built-in gear for the own channel on 15.x. Not installed or run.
