> **Correction (2026-12-03):** this document's independence claim was not true at runtime: the preview still used the reply avatar mode (field 12 = 2) and so read `reply_avatar_size` / `reply_layout_margin_left`. See `COMMENTS_PREVIEW_OWN_MODE.md` for the real separation.

# YouTube 15.33.34 comments preview — independent layout revision

This revision changes only the native watch-page comments section and its comments panel.

## Collapsed preview
- Uses the native protobuf `commentsHeaderRenderer` extension `105977417`.
- Header title and count occupy their native fields 10 and 11; the count is emitted when parsed from the Innertube comments header.
- Field 2 contains the compact `commentSimpleboxRenderer` preview with a 24dp avatar, a single-line comment preview, and a protobuf `showEngagementPanelEndpoint`.
- The preview remains a native protobuf renderer; no HTML, WebView, or JavaScript UI is added.
- Client `comments_header.xml` keeps the preview avatar aligned on its own 16dp left inset. Its avatar-to-text gap is 8dp and its top margin is 4dp. Title and preview text use Body2; the count retains its native style.

## Replies are independent
- The proxy's full comments and replies remain native comment-thread renderers in the separate comments panel.
- The client patch does not change `reply_layout_margin_left` (32dp) or `reply_layout_indented_margin_left` (72dp).
- It also does not change the generic `comment_layout_margin_left` used by other comment surfaces.
- Only the comments-header simplebox spacing is changed. The replies renderer is not used as a positioning parent for the collapsed preview.

## Count handling
- The comments continuation response is checked for `commentsHeaderRenderer`, `commentsEntryPointHeaderRenderer`, and `engagementPanelTitleHeaderRenderer` count fields.
- `commentsCount`, `countText`, and `commentsCountText` text shapes are supported, including `runs`, `simpleText`, and nested `text` objects.
- No synthetic count is shown when Innertube provides no count; the proxy does not substitute the number of comments loaded on the current page for the total.

## Build verification
- Client: `YouTube_Vanced15_CommentsPreview_Independent.apk`
- Proxy: `YoutubeLocalProxy-comments-preview-independent.apk`
- Both APKs are zipaligned and pass apksigner v1/v2/v3 verification.
- Both `resources.arsc` entries are stored uncompressed.
- Proxy uses minSdk 9 (Android 2.3) and targetSdk 33; Conscrypt native libraries are included for armeabi-v7a, arm64-v8a, x86, and x86_64.
- Static verification only. The APKs have not been installed or visually tested on a device, so final on-screen alignment and count availability still need device testing.
