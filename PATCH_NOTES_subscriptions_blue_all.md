# Subscriptions bar: larger source thumbnails and blue ALL entry

This is a proxy-side update for the Subscriptions channel bar. It does not modify the Vanced client APK.

## Changes

- Requests 192x192 channel thumbnail sources instead of 128x128.
- Appends `ALL` after the account's real subscribed channels.
- Colors the `ALL` title blue using the InnerTube TextRun `textColor` field.
- Routes the `ALL` item to the same `FEchannels` browse destination as the former trailing ALL endpoint.
- Omits the separate `allBrowseId` field so the native arrow control is not requested.
- Supplies a transparent placeholder thumbnail for the text-only `ALL` item.

## Important display-size limitation

The 192x192 value raises the source-image resolution. The actual avatar diameter is a fixed dimension in YouTube 15.33.34's client layout; a proxy response alone cannot force that view to a larger dp size. A larger on-screen diameter would require a separate client resource patch. This package intentionally leaves the client APK untouched.

## Build verification

The proxy source compiled and D8 produced a single DEX with 805 class definitions, including NanoHTTPD and Conscrypt. The APK was aligned, signed, and verified with the same certificate fingerprint as the previous proxy APK. Device installation and visual rendering were not tested here.
