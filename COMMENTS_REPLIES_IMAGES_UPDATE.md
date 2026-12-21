# Comments header and replies-page update — 2026-12-01

## Client APK

- Kept the native `arrows_expand` sort/chevron icon.
- Reduced only the `Comments` title appearance from `textAppearanceSubhead` to `textAppearanceBody2`; the comment count retains its original style.
- Changed `simplebox_margin_top` from 8dp to 4dp. This moves the channel avatar and “Add a public comment” composer group closer to the Comments title without changing the 16dp reply indentation.

## Proxy behavior

- The guide toolbar now falls back to the guest 15.33+ toolbar when a request has an authorization header but no resolved signed-in proxy session. The fallback contains the Search icon/action.
- Only the parent comment at the top of the replies page sets `CommentThreadRenderer` hide-bottom-divider field 10. Normal comment and reply rows keep their dividers.
- On client 15.33.34+, native comment-image renderers are always emitted; an old `render_comment_images=false` preference no longer suppresses them.
- Every available `image.sources[]` URL/size variant is encoded in the native comment-image field 24. The comment image presenter remains the stock client presenter, which is designed to open the native full-screen image viewer.
- Replies are fetched one upstream page (20 comments) per native continuation request, rather than collecting an entire thread in one large response. This bounds per-response memory use and allows the list to append later pages as the user scrolls. Repeated upstream tokens are rejected; a single thread is capped at 250 pages (up to 5,000 replies) as a runaway guard. The comment-view-model/entity join limit is 5,000 per response.

## Crash investigation

Static inspection of the previous proxy APK found that its DEX referenced `fi.iki.elonen.NanoHTTPD` and `org.conscrypt.Conscrypt` but did not define those classes. The proxy's server and HTTP client depend on them. The rebuilt DEX now bundles NanoHTTPD and Conscrypt class definitions. This fixes a concrete runtime packaging defect in the previous APK; without a device crash log, it cannot prove that this was the only cause of the reported crash.

## Verification

- All Java source files compiled against Android 33, NanoHTTPD 2.3.1 and Conscrypt 2.5.2.
- D8 generated a single DEX with both required dependency class families included.
- The replies protobuf probe passed: the parent-only divider flag is present, the initial page has a native continuation, both initial and later reply pages retain multiple image source variants, and the opaque continuation token round-trips.
- APK package metadata, zip alignment and signing verification passed.

## Device-test limitation

No Android device/emulator is connected. The Search toolbar appearance, 4dp spacing/title size, divider visibility, proxy startup on-device, and image tap transition still need device confirmation. The image viewer uses the client's native comment-image branch, but the tap transition itself has not been visually tested here.
