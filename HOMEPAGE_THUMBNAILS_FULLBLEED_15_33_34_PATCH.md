# YouTube 15.33.34 Home: edge-to-edge thumbnails

This revision changes the Home feed thumbnail presentation only.

- Home feed cards remain `VideoWithContextRenderer` entries in one continuous feed section so the image can use the full available screen width.
- Each video keeps its own title, channel avatar, channel/byline and duration metadata in that same card, beneath/alongside its thumbnail according to the native 15.33.34 renderer.
- Thumbnail selection prefers a wide 16:9 source. Legacy 4:3 `hqdefault`/`default` URLs are demoted behind max-resolution and 16:9 medium-wide fallbacks.
- Recommendation source, ordering, and other tabs are unchanged.

The proxy APK was compiled, DEXed, aligned, and signed with the same debug certificate as the previous proxy build. Device rendering has not been tested in this environment.
