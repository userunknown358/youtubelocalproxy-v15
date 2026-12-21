# Build result - comments preview own mode (2026-12-03)

Outputs: `YouTube_Vanced15_CommentsPreview_OwnMode_v8.apk` (client), `YoutubeLocalProxy-comments-preview-own-mode.apk` (proxy).

Client: input `YouTube_Vanced15_CommentsPreview_LeftEdge_Chevron_v7.apk`, `tools/patch_comments_preview_own_mode.py`, zipalign -p 4, apksigner
with the project debug key. Checks run: dex checksum verified (`dexdump -c`); the mode-4 branch disassembles to the new dimens and the reply
branch is byte-identical; `aapt2 dump resources` shows `simplebox_av_size` 24dp and `simplebox_av_left` 16dp; `resources.arsc` stored; zipalign passes;
apksigner v1/v2/v3 verify; signer certificate equals the v7 APK's (SHA-256 d2266b12...f527); package com.vanced.android.youtube 15.33.34.

Proxy: aapt2 compile/link (package renamed to net.truehosting.ytproxy, versionCode 8, versionName 0.5), javac via `java -m jdk.compiler`
(`-source 8 -target 8 -parameters`, android.jar + nanohttpd 2.3.1 + conscrypt classes.jar), d8 --min-api 9 (only the usual conscrypt desugaring
warnings), conscrypt jni libs for 4 ABIs, zipalign, apksigner. Checks run: v1/v2/v3 verify with the same debug certificate, zipalign, `resources.arsc` stored,
launcher resolves to com.viitube.proxy.MainActivity, built dex writes style 3 in commentsPreviewSimpleboxPayload.

NOT run: install or on-screen test of either APK (no device/emulator here). The preview's look and tap behaviour are unverified.
