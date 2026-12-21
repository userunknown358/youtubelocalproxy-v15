# Country-local popular feeds patch

This patch makes the Explore/popular feed use the country in the incoming YouTube Innertube client context (`gl`) whenever YouTube supplies it. If the request omits a valid country code, the proxy uses the Android device's configured locale country. The old static `PL` setting is now only a last-resort fallback for devices without a country configured.

Home remains personalized:
- Signed-in Home recommendations still come from `FEwhat_to_watch` for the account.
- Anonymous Home still requests YouTube's `FEwhat_to_watch` recommendation feed first, preserving YouTube's ordering and visitor personalization.
- Only the local taste-profile and regional popular chart are fallbacks when YouTube returns no usable Home recommendations.
- The selected country is passed into Home recommendation requests and included in the signed-in Home cache key, preventing one country's cached feed from being reused for another.

Explore, category charts, Music charts, and Home's popular fallback all use the same resolved country code. The default config no longer hard-codes Poland.

Build verification: Java sources compiled, DEX generated with NanoHTTPD and Conscrypt included, APK signed with the same debug certificate as the preceding proxy build, APK signature verified, ZIP integrity checked, and ZIP alignment verified. Device-side visual/network testing has not been performed.
