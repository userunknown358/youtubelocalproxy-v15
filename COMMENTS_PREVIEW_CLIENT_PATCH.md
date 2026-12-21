# YouTube Vanced 15.33.34 comments-header client patch

The current client patch is `tools/patch_comments_header_compact.py`.

- Preserves the `arrows_expand` icon in `res/layout/comments_header.xml`.
- Changes only the first `textAppearanceSubhead` reference (the `Comments` title) to `textAppearanceBody2`; the comment count remains unchanged.
- Changes `simplebox_margin_top` from 8dp to 4dp so the channel avatar and “Add a public comment” text sit a little higher and closer to the title.
- Preserves the 16dp `reply_layout_margin_left` value from the earlier comments alignment patch.

The resulting APK is `YouTube_Vanced15_CommentsHeader_Compact.apk`, package `com.vanced.android.youtube`, version 15.33.34. It is aligned and signed with the same project certificate as the proxy APK.

To reproduce the resource patch:

```bash
python3 tools/patch_comments_header_compact.py input.apk output-unsigned.apk
zipalign -f -p 4 output-unsigned.apk output-aligned.apk
apksigner sign --ks debug.keystore --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android --out output-signed.apk output-aligned.apk
```

The visual result still needs confirmation on an Android device.
