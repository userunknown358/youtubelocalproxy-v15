# Saved country setting priority

The proxy now treats the saved `gl` value in its private `files/config.json` as authoritative for Explore/popular feeds and Home's regional fallback. A country supplied by the Vanced request or the Android device locale is used only when the saved setting is blank or invalid. This prevents an incoming `gl=IN` from overriding a saved `gl=PL`.

The packaged default remains unchanged (`gl` is blank); this patch does not rewrite an existing installation's saved config. Set `gl` in the proxy's saved config to the desired two-letter ISO country code (for example `PL`). Personalized Home recommendations remain sourced from `FEwhat_to_watch`.
