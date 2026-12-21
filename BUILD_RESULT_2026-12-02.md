# Build result — independent comments preview

Built from `current_work` using the Android 33 SDK/build-tools supplied in `usedtools.zip`.

## Outputs
- `YouTube_Vanced15_CommentsPreview_Independent.apk`
- `YoutubeLocalProxy-comments-preview-independent.apk`

## Changes
- Collapsed comments preview has independent top and avatar/text spacing (4dp top, 8dp avatar-to-text gap) in the native 15.33.34 client layout.
- Reply indentation resources remain unchanged at 32dp and 72dp.
- Proxy count extraction supports multiple Innertube comments-header renderer/count field shapes before serializing the native protobuf count field 11.
- The collapsed preview remains in `commentsHeaderRenderer` field 2; the full comments/replies panel remains separate and protobuf-native.

## Verification
- Client and proxy APK signatures verified with apksigner v1/v2/v3.
- Both APKs zipaligned.
- `resources.arsc` is stored (uncompressed) in both APKs.
- Proxy package: `net.truehosting.ytproxy`, version 0.5, minSdk 9, targetSdk 33.
- Client package: `com.vanced.android.youtube`, version 15.33.34, minSdk 21, targetSdk 29.
- Static checks only; no connected-device install or visual test was available.
