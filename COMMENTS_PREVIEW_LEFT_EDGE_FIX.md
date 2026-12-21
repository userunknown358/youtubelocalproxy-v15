# Comments preview left-edge correction

This is a client-only geometry correction for YouTube 15.33.34.

- The collapsed comments preview avatar (`CircularImageView`, id `0x7f0b0dea`) previously inherited a 16dp left/start margin from `comment_layout_margin_left`.
- Only that avatar's `android:layout_marginLeft` and `android:layout_marginStart` attributes in `res/layout/comments_header.xml` are now literal `0dp`.
- The text remains immediately beside the avatar using the existing `simplebox_avatar_margin_right` / end margin.
- No other view, dimension resource, comment row, reply indentation, top/bottom spacing, title/count, protobuf payload, or proxy code is changed.
- This avoids changing the shared `comment_layout_margin_left` resource, which would affect other comment surfaces.

Build: `YouTube_Vanced15_CommentsPreview_LeftEdge.apk`.

Static verification: AAPT confirms both avatar left/start margins are `0dp`; APK signature verifies with the same debug certificate as the previous client build; zipalign passes; `resources.arsc` remains uncompressed. Device visual testing is still required to confirm the actual screen position.
