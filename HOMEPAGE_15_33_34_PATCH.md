# YouTube 15.33.34 Home feed proxy patch

This patch changes the proxy response for `FEwhat_to_watch`; it does not patch the YouTube/Vanced client APK.

## Changes

- Requests YouTube's real `FEwhat_to_watch` browse feed for signed-in and anonymous sessions.
- Preserves the recommendation order returned by YouTube instead of using the regional most-popular chart as the normal anonymous Home feed.
- Keeps the local taste-profile feed and regional popular feed only as fallbacks when YouTube returns no usable Home video cards.
- Preserves the thumbnail URL carried by the Home response before trying `maxresdefault` and `hqdefault` fallbacks.
- Uses a new Home cache-key suffix so stale chart-based Home responses are not reused.

The 15.33.34 client still owns the visual layout and rendering of its Home cards, toolbar, and bottom navigation. This patch changes the data supplied to that native UI.

## Build verification

- Java source compilation completed with Java 8 bytecode target.
- DEX build completed with 806 classes, including the NanoHTTPD and Conscrypt dependency classes.
- APK signature verified; certificate matches the previous proxy APK.
- `resources.arsc` is stored uncompressed and ZIP alignment passes.
- Not installed or visually tested on a physical Android device in this environment.
