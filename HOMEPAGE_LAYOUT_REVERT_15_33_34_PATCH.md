# YouTube 15.33.34 Home layout revert

This revision reverts the unsuccessful Home thumbnail edge-to-edge experiment to the earlier Home feed layout.

- Each Home video is again emitted in its own `ItemSectionRenderer` rather than grouping all feed cards into one continuous section.
- Thumbnail selection is restored to the original source-first sequence, followed by the known YouTube fallback sizes.
- The personalized `FEwhat_to_watch` Home feed, recommendation ordering, and country-local popular-feed configuration are retained.
- The country setting in the shipped config remains `"gl": ""`; country resolution remains request country, then Android device country, then saved config, then `US` fallback.

The proxy was recompiled, DEXed, aligned, and signed. APK signature and alignment checks passed. Device rendering and live country-specific responses have not been tested here.
