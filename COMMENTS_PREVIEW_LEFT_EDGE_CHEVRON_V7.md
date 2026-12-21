# Comments preview client correction v7

Client patch based on the Library's original `YouTube_Vanced15.apk` (15.33.34):

- Replaces the comments-header tune drawable with `@drawable/arrows_expand`.
- Sets `simplebox_margin_top` to 4dp so the lower avatar/comment row sits 4dp closer to the Comments heading.
- Sets only the compact comments-header avatar's left/start margins to 0dp, moving the avatar/text row to the left edge without changing reply indentation.
- Leaves the rest of the client APK payload unchanged.

The collapsed-preview protobuf source now uses an empty `sortFilterSubMenuRenderer` with no selectable sort endpoints. The chevron is intended to be decorative; sorting remains available in the expanded comments panel. This proxy source change is included but was not compiled into a new proxy APK because the Gradle 7.5 distribution is not present locally and network access was unavailable.

Client APK checks: package/version 15.33.34; signature verifies; zipalign passes; `resources.arsc` is stored uncompressed. No on-device visual test has been performed.
