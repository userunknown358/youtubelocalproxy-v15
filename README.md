# YouTube Proxy for Android

An Android HTTP proxy that provides legacy YouTube Data API-style Atom feeds and
redirects supported playback requests to YouTube's media servers. It is designed
to run on-device, including older phones. Video data is streamed directly from
YouTube; the app does not download or transcode video. Playback comes from YouTube's own
servers by default; Invidious instances are optional and only a fallback (see
[How playback works](#how-playback-works)).

## Features

- Innertube-backed search (with the filter dialog of the 15.x-17.x apps), channel profiles,
  uploads, playlists, related videos, and comments.
- Playlist queues and playing the next video by itself, for the protobuf API.
- YouTube Data API v3-backed popular feeds and optional upload metadata.
- Playback: one 360p file straight from YouTube, 1080p video only, audio only, or 720p/1080p
  with audio put together (muxed) on the phone; extra handling for Android below 6.0 (relayed links,
  HLS for long videos). See [How playback works](#how-playback-works).
- Signing in to a YouTube account (Google's own sign-in page in a WebView) for the account's
  feeds, likes, subscriptions and posting comments, see [Signing in](#signing-in).
- Support for YouTube Leanback (YouTube TV) 1.3.11, see below.
- A second API for the YouTube Android apps from about version 10 to 17.x: the protobuf
  Innertube API (`/youtubei/v1/...`), see below.
- Local HTTP server on port `8080`, with an optional rooted-device redirect
  from port `80`.
- English app interface.

Some legacy endpoints are placeholders. YouTube can change or restrict Innertube
responses, and playback may not work when a format requires a signature that
cannot be resolved by this app.

## Requirements

- Android 2.3 (API 9) or newer.
- JDK 11 or 17.
- Android SDK with Android SDK Platform 33 and Build Tools installed.
- Internet access to download Gradle and Maven dependencies on the first build.

The Gradle Wrapper pins Gradle 7.5. The Android Gradle Plugin is 7.4.2.

## Build a release APK

On macOS or Linux:

```sh
./gradlew :app:assembleRelease
```

The build runs on Gradle 7.5, which reads the build files with the JDK it is
started with and understands JDK 17 at the newest. On a machine whose default
`java` is newer than that, the build stops at "Unsupported class file major
version"; point it at an older JDK for that run:

```sh
JAVA_HOME=/path/to/jdk-11 ./gradlew :app:assembleRelease
```

On Windows:

```bat
gradlew.bat :app:assembleRelease
```

Its dexer (D8 4.0.52) fails with a `NullPointerException` on an **anonymous inner class that
holds on to the instance around it** - a listener written as `new View.OnClickListener() { ... }`
inside an activity. Write those as named `static` classes that take what they need in their
constructor; the error names the class (`MainActivity$2.class: D8: java.lang.NullPointerException`)
and whether it shows at all depends on the JDK the build runs on, so it can pass here and fail on
the next machine. Lambdas are fine: they do not become classes of their own.

The unsigned APK is written to:

```text
app/build/outputs/apk/release/app-release-unsigned.apk
```

The generated release APK is **not signed**. Sign it with your own private
release keystore before distributing it. Never commit the keystore or its
passwords to this repository. For local testing, build the debug variant with
`./gradlew :app:assembleDebug`.

To install a signed APK using Android Debug Bridge:

```sh
adb install path/to/signed.apk
```

## Run the proxy

Install and launch the app, then leave **Proxy enabled** turned on. By default,
the HTTP server listens on port `8080`.

On a rooted device, the service can try to redirect local port `80` to `8080`.
Root is only used to add or remove this iptables rule; the HTTP server itself
does not require root. If root access is unavailable, the redirect is skipped
and the proxy remains available on port `8080`; configure the client to use
`http://127.0.0.1:8080`. The server accepts connections from this device only;
other devices on the network cannot reach it.

For HTTP 500 errors, inspect the proxy's server-side exception with:

```sh
adb logcat -s ProxyServer
```

After an app crash, the next launch offers to send a report. Nothing is uploaded
unless **Send logs** is selected. A report includes the crash stack, bounded
YouTube HTTP request/response logs, app version, device model, and Android
version. API keys, visitor data, and request signatures are redacted. Reports
are stored locally until upload succeeds; selecting **Not now** keeps them on
the device. The HTTPS host can see the sender's IP address while handling an
upload.

## How playback works

The proxy never downloads or transcodes a video. It answers the app's requests with the address
of a stream and lets the phone read the stream from YouTube directly. The exceptions are the
muxer below, which stitches two streams together on the phone while the video plays, and the relayed
links and HLS playlists used on old Android versions (see
[Playback on older Android](#playback-on-older-android-below-60)).

```
 YouTube app                        this proxy (port 8080)                     YouTube / instance
 -----------                        ----------------------                     ------------------
 POST /youtubei/v1/player  ───────► YoutubeiEndpoint("player")
 (2015+ protobuf apps)               └─ PlayerLookup: ask Innertube as ANDROID, ───► /youtubei/v1/player
                                        IOS, MWEB ... (or Invidious, if set)  ◄───  streamingData + links
                                     └─ pick formats, add the audio-only stream
                                     └─ answer in protobuf  ◄────────────────────  (links point at googlevideo.com,
 GET  <stream link>  ◄────────────── or at this proxy for muxed qualities)           or at /get_video?video_id=...&q=720
 GET /get_video?video_id=...  ─────► VideoRedirectEndpoint
 (legacy 2012-2014 apps, Atom feeds)  └─ plain format: 302 redirect ───────────────► googlevideo.com (phone <-> Google)
                                     └─ 720p/1080p: Mp4Mux serves one MP4 ───────► video-only + audio streams,
                                        two streams, with Range support              read with Range requests
```

**1. The app asks for the video.** Two families of apps are served. The protobuf apps (2015 and
newer) call `POST /youtubei/v1/player`. The legacy apps read an Atom entry from
`/feeds/api/videos/ID` whose `media:content` points at `/get_video?video_id=ID`
(`VideoInfoEndpoint`, `VideoRedirectEndpoint`).

**2. The proxy gets YouTube's player answer** (`PlayerLookup`). It sends a player request
as one of several clients (`ANDROID`, `IOS`, `MWEB`, `WEB_EMBEDDED_PLAYER`, `TVHTML5`;
`IOS_PRODUCER` is tried first for video and audio streams, and the muxer also tries older
`ANDROID_VR` versions). A client the server refuses with HTTP 400 or 404 is left
alone for 30 minutes. If an **Invidious instance** is enabled, the answer can come
from `/api/v1/videos/ID?local=true` instead, and those links keep working past the first minute.
Player answers are kept in a bounded in-memory cache, not on disk.

**3. Stream links are made playable.** Browser-style links carry a scrambled `n` parameter
and sometimes a signature cipher. `NDecoder` solves both by running YouTube's player script in a
hidden WebView with the yt-dlp/ejs solver (Android 6 and newer). A stream link is tied to the client that
asked for it, so the proxy fetches it with that client's user agent (`streamUserAgent`), not the one
Android's media player sends.

**4. The answer is shaped for the app.** For the protobuf apps the proxy writes the player answer
itself: the formats the setting allows (360p by default), each with the sort key the app orders its quality
menu by, and always the audio-only stream (itag 139/140) in the adaptive list, without which the apps
stop at the lock screen or in the background.

**5. The phone plays the stream.**
- *Plain formats* (360p with sound, video-only up to 1080p, audio only): the proxy answers with a
  `302` redirect to the `googlevideo.com` link, with `Cache-Control: no-store`, and the player reads it directly.
- *720p, 1080p and other muxed qualities*: YouTube gives these as separate video and audio streams, so
  `/get_video?...&q=720` is answered by `Mp4Mux`. It reads the stream headers (`moov`, `sidx`) and fragment
  headers, builds the layout of one MP4 with both tracks interleaved, and serves it with an exact
  `Content-Length` and `Range` support, fetching the real bytes from YouTube as the player asks for them.
  Plans are kept for an hour (the last eight videos in memory, and on disk up to 24 MB). Videos of up to
  3000 fragments become a classic MP4; longer ones a fragmented MP4, which needs a player that reads
  those (Android 6 and newer). Videos over 22 minutes are not muxed for the protobuf apps: they get the
  direct 360p file (below Android 6.0, an HLS playlist when one is available).

**6. The first-minute limit.** Without a proof-of-origin token YouTube serves most adaptive
links only for about the first minute and then answers HTTP 403. Before muxing, the proxy probes the
last kilobyte of each stream (`endReachable`). If no client gets complete streams, the video
plays in 360p instead of stopping. Two ways around the limit: set an Invidious instance, or let the
phone mint a token (`PoTokenMinter`, experimental below Android 6; see
[The proof-of-origin token](#the-proof-of-origin-token)).

**Fallback order for a video above 360p:** YouTube's own streams (with a proof-of-origin token where the
phone can mint one, checked for a complete file) → enabled Invidious instances → the 360p file with
sound. The option *Play from YouTube's own servers* is on by default; with it off, enabled instances come
first. If muxing fails at any point, the 360p stream is used.

### Playback on older Android (below 6.0)

Phones on Android 5.1 and older cannot mint a proof-of-origin token and often cannot open
YouTube's or an instance's links themselves, so the proxy does more of the work for them. These
changes (source v98 to v110) were built from logs of Android 4.4 phones; the changelog marks them
*built, not device-tested*, so treat the list as the design, not a guarantee.

- **Links are relayed, not redirected.** The phone's player is sent to the proxy, which fetches
  the stream and passes it on (`VideoRedirectEndpoint.relay`). This covers instance links too, which old
  phones often cannot open. If YouTube answers `401` or `403` partway through, the link is looked up
  again and the download carries on, and the stored plan and lookups for that video are dropped.
- **Links are tested before use.** A video or audio link is checked at its end before muxing. A refused
  link moves on to another instance or client instead of failing in the middle of the video.
- **YouTube's own servers first.** The option *Play from YouTube's own servers* is on by default.
  The `IOS_PRODUCER` client is tried first for video and audio streams. Enabled instances are only a fallback
  (turn the option off to try the instances first).
- **Optional third-party instances.** Android below 6.0 can use Invidious instances from a JSON list
  (*Use third-party Invidious instances*, off by default), with the proxy's own lookups as the fallback. A
  self-hosted instance is a separate option, also off by default, with a Reset instance button.
- **Muxing is sized for small phones.** A classic MP4 now covers up to 3000 fragments on every device
  (small heaps were limited to 500, about 28 minutes), fragment headers are read 12 at a time instead of 32,
  and plans stored by older builds are not reused.
- **No direct 360p link.** When no client gives a 360p file, the proxy muxes one from the separate
  streams before giving up.
- **Long videos use HLS.** A video longer than the muxing limit cannot be muxed in the time the
  app waits (it freezes on the spinner, then shows black). Below Android 6.0 such a video is played
  from YouTube's own HLS playlist (up to 360p) through `/hls/VIDEO/index.m3u8` (`HlsEndpoint`), which
  the proxy relays segment by segment, so nothing is muxed first. If no client offers a playlist, or the video is
  the account's own private one, the direct 360p file is used.
- **Less stutter in playlists.** `NowPlaying` remembers which video the player is reading. While one is
  playing, no muxed file or background sound is prepared for another video, and the timer that cleared every
  cache every 7 seconds is gone (the Clear cache button stays).

Useful when something does not play: `adb logcat -s Mp4Mux VideoRedirect Hls`.

## Video search

Video search (`/feeds/api/videos?q=`) supports `start-index` and `max-results`
(default 20, up to 50) and links the next page; while one page is shown, the
next page and its metadata are loaded in the background. Loaded search pages,
playlist pages and uploads are kept in memory for 10-30 minutes, so later pages
continue where the previous request stopped. Finished feeds are cached on disk:
search 30 minutes, uploads and activity 10 minutes, playlists 15 minutes,
channel playlists 30 minutes.

Example endpoints:

```text
/feeds/api/videos?q=search+terms
/feeds/api/users/UC_CHANNEL_ID
/feeds/api/users/UC_CHANNEL_ID/uploads
/feeds/api/users/UC_CHANNEL_ID/playlists
/feeds/api/users/UC_CHANNEL_ID/playlists/PLAYLIST_ID
/feeds/api/playlists/PLAYLIST_ID
/feeds/api/videos/VIDEO_ID/related
/feeds/api/videos/VIDEO_ID/comments
/feeds/api/standardfeeds/US/most_popular
/feeds/api/standardfeeds/US/most_popular?category=10
/feeds/api/videoCategories
/feeds/api/channels?q=music
/feeds/api/users/UC_CHANNEL_ID/activity
/feeds/api/events?author=UC_CHANNEL_ID
/video/VIDEO_ID
```

Popular-video feeds can be filtered by a YouTube video category ID or category
name, for example `category=10` or `category=Music`. With a YouTube Data API v3
key, the proxy requests `videos.list` with `chart=mostPopular` and
`videoCategoryId` (cached for a day). Without a key, or when the Data API fails,
the feed comes from Innertube (cached for an hour); YouTube's Trending page no
longer exists, so the proxy lists the most viewed videos uploaded this week and
adds a music video from the region's "Trending 20" chart (YouTube Music) as
every fifth entry. The Music category uses
the region's "Top 100 Music Videos" chart, and other categories list the most
viewed videos of this month matching the category name. Live streams and Shorts
are left out. Legacy chart names (`top_rated`, `most_viewed`,
`recently_featured`, ...) and paths without a region return the same feed. When
YouTube cannot be reached, the last feed is served, or an empty feed if there is
none. The proxy also accepts legacy category
paths such as `/feeds/api/standardfeeds/PL/most_popular_Autos`. The category
catalog is available at `/feeds/api/videoCategories`. Channel search accepts
`q`, channel activity (`/feeds/api/events?author=`, as requested by the legacy
apps' channel Activity tab, or `/feeds/api/users/ID/activity`) returns the seven
newest uploads as `video_uploaded` events with an embedded video entry, and
`/feeds/api/charts/live/events/live_now` returns live videos.

Channel upload feeds are read from the channel's `UU` uploads playlist, so they
include Shorts and past live streams in upload order; the Videos tab is used as a
fallback. Playlist feeds follow yt2009's layout: channel playlist entries link to
`/feeds/api/users/ID/playlists/PLAYLIST_ID`, and playlist feeds start with the
playlist title, author, video count and thumbnail, followed by video entries with
`yt:position`. Both playlist routes support `start-index` and `max-results`.
Usernames and handles are resolved to channel IDs. Channel search results are cached for
30 minutes and include the subscriber count, avatar and uploads/playlists links,
so clients do not need to load every profile; profiles
(`/feeds/api/users/ID`, also `/feeds/api/channels/ID`) are cached for an hour.
Activity entries show the channel name, not its ID.

The **Playback format** setting (Settings, Playback) controls all video redirect endpoints and takes
effect on the next video. It defaults to *360p video with audio*. The other options are *1080p video only*
(the best H.264 video-only stream), *Audio only* (the highest-bitrate AAC stream of the original audio
track), *720p video with audio* and *1080p video with audio when the video has it* (both muxed on the phone,
below), and *Select in app* (every quality in the app's own quality menu; available while an Invidious instance
is enabled or the phone mints a proof-of-origin token). When the selected format is unavailable, the 360p
stream is used.

**720p and 1080p with audio (muxed).** YouTube offers these only as separate video and
audio streams. In these modes the proxy muxes the H.264 video-only stream and
the AAC audio stream on the phone while the video plays, without transcoding.
Both streams are fragmented MP4: as in the DASH manifest Invidious builds from
the player's `adaptiveFormats`, the `initRange` and `indexRange` fields give the
stream header (`moov`) and its fragment index (`sidx`). For videos with up to 3000
fragments, the proxy first reads every fragment header
(about 2 KB each, 12 at a time) and writes a classic MP4: one `moov` with complete
sample tables (`stts`, `ctts`, `stss`, `stsc`, `stsz`, `stco`) followed by the
raw samples of both tracks, interleaved every half second like YouTube's own
progressive MP4s (Samsung's Android 4.x player cannot buffer files with
5-10 second chunks). This plays on any Android version that
can decode the video and seeks by index. Longer videos are sent as fragmented
MP4 (both headers merged into one file with two tracks, fragments in time order
with rewritten track and sequence numbers), which needs a player with fragmented
MP4 support. The file size is known up front, so the response has an exact
`Content-Length` and supports `Range` requests; a few chunks are downloaded
ahead. If muxing fails, the 360p stream is used.

Limitation: without a PO token, YouTube serves most adaptive stream URLs
only for about the first minute and answers HTTP 403 beyond that. The phone itself can
mint a token (see [The proof-of-origin token](#the-proof-of-origin-token)); otherwise, or when that
fails, an Invidious instance is the other way around the limit. Before muxing,
the proxy checks that the end of both streams is reachable, trying
several clients (older ANDROID_VR versions sometimes get complete files, but
YouTube often answers them with a bot check). When no client gets complete
streams, the video plays in 360p instead of stopping after a minute. Diagnostics are logged under
the `Mp4Mux` tag (`adb logcat -s Mp4Mux VideoRedirect`). Redirects use `302` with
`Cache-Control: no-store` so players do not reuse a previous format's stream. Player responses
are kept in a bounded in-memory cache and cleared when the app task is removed
or the proxy service stops; they are not written to disk (muxing plans are, see above).

Work that does not belong on the answer path is kept off it: the request log of the crash
reporter and the disk copies of the protobuf answers are written by background threads (logging
a response used to hold up every YouTube call under one lock), the home feed looks up the most
viewed videos and the region's music chart at the same time instead of one after the other, and
the page after the one just answered is loaded in the background once a list has been scrolled.
Answers already built are kept in memory (96 of them), so scrolling back costs nothing.

Feeds wait at most two seconds for extra metadata (full descriptions, publish
dates, categories, like counts). Lookups still running after that finish in the
background and are cached (feed metadata for 24 hours, without stream URLs), so
the next request for the same videos is answered with complete data at once.
HTTPS connections are kept alive and responses are gzip-compressed. All dates
are written as UTC timestamps with milliseconds (`2024-05-01T15:00:00.000Z`),
the form legacy clients parse.

## Protobuf Innertube API (YouTube apps 10 to 17.x)

YouTube apps from about version 10 onwards no longer use the GData feeds; they
send protobuf requests to `/youtubei/v1/...`. The proxy answers these on the same
port, with the same data as the GData feeds:

| Request | Answer |
| --- | --- |
| `POST /youtubei/v1/browse` `FEwhat_to_watch` | Home. Apps from version 12 get one Home tab and navigate with the bottom bar (below); version 11 gets Home, Trending and Account tabs above the feed, older apps Home and Music. |
| `browse` `FEtrending`, `FEexplore`, `FEmusic` | The popular chart and the region's music chart. `FEexplore` is the same chart for 15.33, whose bottom bar has Explore where the older apps have Trending. |
| `browse` `FEsubscriptions`, `FElibrary`, `FEaccount`, `FEhistory` | The pages behind the bottom bar's other items. Signed in, they show the account's own subscriptions, library, history and playlists; signed out, links to the feeds this proxy serves. |
| `browse` `UC...` (or `@handle`) | Channel header (avatar, banner, subscribers), latest uploads, Videos, Community (apps from version 11) and Playlists tabs. |
| `browse` `VL...` | Playlist header and up to 100 videos. |
| `POST /youtubei/v1/next` | Watch page: title, views, date, likes, description, channel with avatar and subscribers, related videos, the queue of the playlist the video is played from and what to play when it ends. |
| `POST /youtubei/v1/player` | Video details and the streams for the chosen playback format: the 360p MP4 (direct googlevideo.com URL), plus, depending on the setting, the stream muxed by the proxy (itag 22 for 720p) or every quality there is, and always the audio-only stream. See [How playback works](#how-playback-works). |
| `POST /youtubei/v1/search` | 20 results per page, with the channels and playlists YouTube found first; `SearchRequestParams.index` selects a page and a continuation token the next one. |
| `POST /youtubei/v1/guide`, `navigation/resolve_url` | Side menu; links to videos, channels, handles, playlists and searches. Apps from version 12 also get the bottom bar from the guide answer. |
| `GET /api/timedtext` | Subtitles: `type=list&v=ID` is the list of tracks, `v=ID&lang=xx` one track as the plain transcript XML. |
| `GET /feeds/api/videos/ID/captions` | The same tracks as the caption feed of the GData API, for the apps that ask for that. |
| `config`, `deviceregistration/v1/devices`, `c2dm/register3`, `device_204` | Start-up stubs. |

### The 2017 apps (version 12 and newer)

These apps ignore two of the messages the 2015-2016 apps used, so they are answered differently:

- **The bottom bar.** YouTube 12 navigates with the classic bar at the bottom of the screen
  (Home, Trending, Subscriptions, Library), not with tabs above the feed. The app takes it from
  the `guide` answer: an item with a `pivotBarRenderer` (field `117866661`), whose entries
  (`pivotBarItemRenderer`, `117501096`) each carry an identifier, a browse endpoint, a title and
  an icon - the app reads the icon without checking for null, so every entry has one
  (`PIVOT_HOME` 406, `PIVOT_TRENDING` 407, `PIVOT_SUBSCRIPTIONS` 408, `PIVOT_LIBRARY` 410).
  Only the `IconType` values this version has a drawable for are usable: the enum is in
  `ajlr.smali` and the drawables it maps to in `gsu.smali`, and an icon that is missing there is
  drawn as an empty image (`PIVOT_ACCOUNT` 411 is one of them, so the Account page uses
  `TAB_ACCOUNT` 69). The home
  answer then has a single tab, because the app only puts a tab strip above the feed when a
  browse answer has more than one tab. The app keeps the guide answer on disk, so the bar
  appears the next time the app starts.
- **The feed cards.** Home and Trending use `videoWithContextRenderer` (`89018663`, presenter
  `hzx`, layout `video_feed_entry`): a wide thumbnail with the duration over it, the title under
  it (field 1) and one line of "Channel - views - age" (field 2), with the watch endpoint in
  field 7 and the video id in field 14. The 2015-2016 apps keep the compact renderer, whose card
  is a small thumbnail next to the title.
- **The watch page.** Version 12 parses `videoMetadataRenderer` but has no view for it, which is
  why its watch page showed nothing but the related videos. Versions 12 through 15.33 display
  `slimVideoMetadataRenderer` (`119167901`) instead: title, the collapsed subtitle ("1.2M
  views"), the expanded subtitle (full view count and publish date), the buttons under the video
  (like with its count, dislike, share, add to), the channel row (`slimOwnerRenderer`, `119170535`, with avatar, name, subscriber
  count and subscribe button) and the description, which the app shows once the panel is
  expanded with the arrow next to the title.
- **16.01+ watch page (like / dislike / share row, channel row, description).** The proxy sends one
  `slimVideoMetadataSectionRenderer` as its own entry of the section list (field `216561405` of the
  entry, next to the item sections and the shelf). It holds one renderer container per part, in this
  order: video information (`218178449`), action bar (`217811633`), channel row (`119170535`) and
  description (`217570036`); its field 2 is the video id and field `239610506` is `true`. This is
  the shape the 16.02.35 app builds itself for its loading placeholder and for offline videos
  (`plh.b`, `jxx.e`, `kba.b`), so the client has a view for it. The same renderers placed inside an
  item section's contents (the previous build) are dropped, because that message has no field for
  them. 15.33.34 reads the same section field but keeps the older, working item-section
  `slimVideoMetadataRenderer` (`119167901`); both apps carry both views.

Older apps keep the previous messages; the version comes from the request context, with the
`x-youtube-client-version` header as a fallback.

The message layouts come from the gdatav2innertube server. Its `.proto` files are
in `app/src/main/proto/`, and `tools/protoc_java.py` compiles them to plain Java
classes in `com.viitube.proxy.proto` (no protobuf library, so they run on Android
2.3). The encoding matches google-protobuf's: fields in declaration order, proto3
defaults omitted, `optional` fields written when set. Generate changed schemas in
a scratch copy and merge the output into the checked-in Java, preserving its hand
edits; do not overwrite generated Java directly.

Answers are cached for 10 minutes (watch pages) to an hour (home and charts).
Liking, subscribing and posting comments work when signed in (see [Signing in](#signing-in)); without
an account they are not available.

#### YouTube 15.33.34

The app version comes from `context.client.clientVersion` (the `x-youtube-client-version` header
when that is missing) and is kept per request as `AppVersion` (major.minor). From **15.33** on:

- the bottom bar, the drawer and the Library/Subscriptions/Account links show **Explore**
  (`FEexplore`, icon `TAB_EXPLORE` 292) instead of Trending; the page behind it is the chart;
- the watch page is 14.38's, but the Download button is the app's own offline button: the slim
  button carries field 12 = true and the player answer carries `playabilityStatus` field 10
  (the button's text and icon);
- signing in uses the same `accounts_list`, identity token (`selectActiveIdentityEndpoint`) and
  top bar (`mobileTopbarRenderer` in the guide) answers as 12.45. Their field numbers were
  checked against the 15.33.34 DEX; 14.38 has no binary here and follows the `>= 12` path.

- the signed-in Library is laid out like the app's own: a **Recent** shelf of watched videos (the
  red progress bar is painted into the thumbnail by `WatchedThumbEndpoint`), the **History**, **Your
  videos**, **Purchases** and **Watch later** rows, then **Playlists** with its "Recently added" /
  "A-Z" sort (browse params `vtplib:added` / `vtplib:az` on `FElibrary`). History is served from
  `FEhistory`.

All of this was read from the APK and **has not been run on a device**. The Download button's
tap is the app's own offline action, which the proxy cannot serve.

The generated Java in `proto/` carries hand edits, so `tools/protoc_java.py` must not be run over
the whole directory (it deletes `ChannelBarProto`, `LikeProto` and `SortMenuProto` and rewrites
`AndroidFullNextProto` and `VideoListProto`); generate in a scratch copy and merge only the
intended schema changes.

### YouTube Leanback (YouTube TV 1.3.11)

The proxy also answers the Android TV app **YouTube Leanback 1.3.11** (package `youtube.tv`). The
proxy treats a client as the TV app when its user agent contains `youtube.tv` or its major version is `1`
(`AppVersion`). The field numbers were read from that APK. The code is in `TvResponses`,
`TvDeviceKey` and the TV branches of `YoutubeiEndpoint`.

| Part of the app | What the proxy does |
|---|---|
| Device sign-in (`/deviceregistration/v1/devices`) | The TV app does not accept a plain device key: it decrypts the `key` field with its own project key and fails with "Project key signature does not match." (then "Giving up device auth after 5 tries") when the value was made for another app. `TvDeviceKey` builds the value the app expects: a random device key, AES-128-CTR encrypted, with the app's SHA-1 key check and HMAC-SHA1 trailer. |
| Config (`/youtubei/v1/config`) | The TV app parses this as protobuf, so the phone apps' JSON config is invalid for it. The proxy answers an empty message and the app keeps its built-in defaults. |
| Sidebar (`/youtubei/v1/guide`) | `TvResponses.guide()` sends Home, Subscriptions, History, Watch Later, Popular on YouTube, Music and Settings. |
| Pages (`/youtubei/v1/browse`) | The TV browse screen draws only `sectionListRenderer` (not the phone's tabs), and its horizontal lists take `gridVideoRenderer`, so each page is a list of shelves of grid videos (`TvResponses.shelf`, 15 videos per shelf). Home shows Recommended (the account's feed when signed in), Popular on YouTube and Music; Popular and Music have pages of their own; Subscriptions, History and Watch Later show the signed-in account's feed; a channel page shows its uploads. |
| Playback | Uses the same player path as the other apps (see [How playback works](#how-playback-works)). |

**HTTPS.** The app targets SDK 23 or lower, so it trusts certificates installed as a user CA. The
proxy serves its certificate at `http://PHONE-IP:8080/proxy/ca.crt` (`CertificateEndpoint`). The
system-store route for rooted devices is described under
[HTTPS on rooted devices](#https-on-rooted-devices).

Status: written from the app's code; check the sections you use on your own device. Browse
pages other than the ones above fall back to the common code, which is built for the phone apps.

### Endless lists

Search results, a channel's uploads and the related videos under a video are loaded in pages
while scrolling: when the last entry of a list is on screen, the app sends the continuation token
of that list back and appends what comes in. The token travels in the browse request's field 7,
the search request's field 8 and the `next` request's field 8; the answer is a
`continuationContents.sectionListContinuation` (renderer id `49399797`) in field 10 of a browse
answer, field 7 of a search answer and field 8 of a `next` answer, holding the next entries and,
unless the list ends there, the token after them.

The tokens are written by the proxy, not by YouTube: `vtp1|s|40|cats` means "the search for cats
from result 40 on", with `u` for a channel's uploads and `r` for related videos. Nothing is kept
per token, so they survive a restart of the proxy, and a token this proxy did not write is
answered with an empty message, which ends the list in the app. Lists stop after 1000 entries.
Search pages come from the search cache (the next page is already being loaded while one is
shown), uploads from the channel's uploads playlist, and related videos by following YouTube's
own continuations. The popular feeds (home, Trending, Music) are a fixed chart and are not paged.

## HTTPS on rooted devices

Newer YouTube apps refuse plain HTTP, so the proxy can also serve HTTPS on the
loopback interface. This only happens on a rooted device; without root nothing
is attempted and nothing on the device changes (the plain HTTP server runs as
before).

When `https_enabled` is set and root is available, on start the proxy:

- generates a self-signed certificate for `localhost` (SAN `localhost` and
  `127.0.0.1`) on first run, kept in the app's private storage. The key pair is
  created on the device, is never shipped in the APK, and never leaves the phone;
- runs an HTTPS server on `https_port` (default `8443`) using that certificate;
- redirects port `443` to `https_port` with `iptables`, so patched apps can reach
  `https://localhost`;
- copies the certificate into the system trust store as
  `/system/etc/security/cacerts/<hash>.0` so the app trusts the local server.

On stop it removes the `iptables` rule, stops the HTTPS server, and deletes the
certificate from the system trust store. Every install and removal is logged
under the `SystemCertStore` tag (`adb logcat -s SystemCertStore ProxyService`).
Start the proxy before opening YouTube so the app picks up the certificate.

Security notes: the certificate is a trust anchor while it is installed, so it is
removed again when the proxy stops rather than left on the device. The private
key stays in app-private storage; keep the device's root access trusted. On
Android 10+ the `/system` partition may be read-only even with root, so the
install can fail; the proxy then logs the failure and serves plain HTTP only.

## Configuration

The app's main screen has the switch that runs the proxy and **Settings**. Settings
opens a list of categories - Playback, Watch page, Data, Layout, Mod Menu, Blocked, Hidden countries, Date filter, Storage - and each of
them is a page of its own, with its options and a line under each saying what it does. Settings are written to `files/config.json`, so they can also be pushed with
`adb push config.json /data/data/net.truehosting.ytproxy/files/config.json`.

**Invidious instances** are optional. By default the streams come from YouTube's own servers
(*Play from YouTube's own servers*, on); enabled instances are then only a fallback, and with the option off
they come first. Two kinds can be enabled in Settings, Playback: *Use third-party Invidious instances* (Android
below 6.0 only; a JSON list, off by default) and *Use a self-hosted instance* (an address of your own, off by
default; *Reset instance* clears it). The proxy asks an instance for `/api/v1/videos/{id}?local=true`, which
answers with links the instance serves itself. 720p is muxed here from the instance's 720p H.264 stream and
its AAC audio, the same way as from YouTube's own streams, and the instance's links keep working past the
first minute. The single file the instance does have (usually 360p) is the fallback and is what the app
gets as the small format. The answer is used for both the video redirects and the protobuf player answer,
and is kept for ten minutes. Public instances often refuse requests from outside their own network, so an
instance of your own is the reliable choice.

**Select in app** (a *Playback format* option) is available while an Invidious instance is enabled
**or** the phone mints a proof-of-origin token (experimental below Android 6), because both are ways to read a stream
above 360p to its end. The player answer then lists every quality there is (360p straight from YouTube, the
higher ones muxed by this proxy out of the instance's or YouTube's own streams), so the choice is made in the
app's own quality menu. A link this proxy
writes carries the quality in `?q=720`; the legacy clients can ask with `fmt=22` instead. The
itags and quality names are YouTube's own for each height (17, 36, 18, 59, 22, 37). The formats
are listed from 144p upwards and carry the sort key (field 31) the apps order them by: they sort
the list and then drop every entry whose quality is lower than the one before it, so a list that
falls leaves a single item and no menu at all. With a fixed format in the settings only that one
format is sent, so the app cannot land on anything else.

Every player answer also carries the sound of the video on its own, because without it the apps
stop at the lock screen. They keep two lists of formats and read a different one for each case:
playing on screen uses the plain list (`streamingData` field 2), playing in the background the
adaptive list (field 3), where only itag 139 or 140 is accepted - with an audio file in the plain
list alone the log says `Audio not supported/available. supportedAudioItags=[139, 140]
formatStreams=[]`. So the answer names it in both: in the adaptive list with the ranges of its
header and of its index and with its length (fields 9, 10 and 12), which is what the background
player reads the file with. The stream is the instance's when an instance is set, otherwise
YouTube's own audio stream; if neither has one, the 360p file is named instead, which plays even
though it brings its video along. The audio is always the original track - an answer lists one
stream per dubbed language and only the link says which is which (`xtags=acont=original` against
`acont=dubbed:lang=pl`), so a Polish video is no longer played with its English AI dub.

**Show comments** in the app puts them under the video for apps from version 12, and is on by
default. They are fetched next to the watch page and waited for at most four seconds, so a video
with slow comments still opens at once.

**Comments** come after the related videos, under a `shelfHeaderRenderer` of their own that says
"Comments", and they are the end of the watch page: the one continuation token of the section
list goes to them instead of to the related videos, so the related list stays at the page it was
sent with and scrolling to the bottom carries on through the comments. The answer to that token
is a `sectionListContinuation` holding an item section of `commentThreadRenderer` (`62285833`),
each with a `commentRenderer` (`62285947`) whose author is field 1, the picture field 2, the
author's channel field 3, the text field 4 and the time field 28 - the numbers come from the
app's own presenter. Twenty comments per page, with the token for the next ones, and the list
goes on for as long as YouTube has more: what has been read is kept with YouTube's token for the
comments behind it, so a page is one request instead of reading every page from the first one
again - which is what made the phone stutter the moment the list reached the comments. The page
after the one on screen is read ahead on the prefetch pool, and whether the list ends is asked of
YouTube rather than guessed from the page just sent. The data is the same lookup the GData
comment feed uses, which today means YouTube's comment entities rather than the old renderers. With comments switched off the token stays with the related videos and
that list is the endless one again.

Every section is its own entry of the section list. The app reads an entry as a single renderer
and merges what arrives inside one of them, so sections written into the same entry become one
section and two headers become a single header.

**Playing on by itself** works through the two things the apps build their playback queue from,
both next to the results of the watch page:

- The **queue of a playlist** (`playlistPanelRenderer`, `50631000`, in field 2 of
  `singleColumnWatchNextResults`): its title is field 1, the entries field 2, the entry playing
  field 3, the playlist field 5 and how long it is field 6; the name also goes in field 7 as a
  formatted string and "N videos - channel" in fields 16 and 17, which is what the later apps
  draw under it. Each entry is a `playlistPanelVideoRenderer` (`51779701`)
  with the title in field 1, the thumbnail in 3, the channel in 4, "this one is playing" in 6,
  its watch endpoint in 7, the length in 9 and the video in 10. The app turns those entries into
  its own queue (`ups`, `gwf`) and walks down it, so the next video of a playlist starts when one
  ends, and tapping an entry jumps to it. The watch endpoints carry the playlist and the place in
  it, which is what the apps send back in fields 4 and 7 of the next `/next` request, so the
  queue survives every move; the proxy reads the place from there and falls back to looking the
  video up in the playlist when a playlist changed in between. Mixes (`RD...`) are left out:
  YouTube makes them up for one video and they cannot be read as a playlist.
- The **autoplay set** (`autoplayRenderer`, `46659098`, field 3): the app reads the set whose
  mode is 1 and takes the endpoint in field 2 for AUTOPLAY, field 3 for the next button, field 4
  for the previous one and the `111631903` renderer in field 5 for AUTONAV - the move it makes by
  itself. A video on its own is sent fields 2 and 5 only, and deliberately not 3 and 4: the app
  draws the buttons that step forwards and backwards beside the play button as soon as it has
  those endpoints, and outside a list there is nothing to step to. Inside a playlist all four
  are sent, which is where those buttons belong.

The **Autoplay switch** is the app's own, and the apps from version 11 get it. "Up next" with
the switch on its right is the header of a `shelfRenderer` (`51845067`) that carries the related
videos themselves: its title is field 1, its contents field 5 (`57988071`, the same shelf the
channel pages use) and the `toggleButtonRenderer` (`79971800`) field 30. The videos have to be
inside it - the app's section-list model (`tqx`) reads a shelf of that list only through its
contents and drops a shelf that carries none, which is why a header sent on its own never
appeared. The app draws the toggle as a `Switch` and both reads and writes its own autonav
setting with it (`hvu`, `fso`), so only the name of the switch is sent and the state belongs to
the app - which is why there is no autoplay setting in the proxy. Older apps get the plain
section of related videos they have always had.

The **Community tab** of a channel is served to the apps from version 11 on. The posts come
from the channel's Posts tab (`browse` with `params` `EgVwb3N0c_IGBAoCSgA=`), where each one is a
`backstagePostThreadRenderer` with the text, who wrote it, when, the likes and what is attached.
The apps have no renderer of their own for a post, so they are sent as the renderer those apps
draw a comment with - `commentThreadRenderer` (`62285833`) around a `commentRenderer`
(`62285947`) - which is what the 2017 app does itself: its presenter (`rai`) draws both with the
`backstage_post` layout and reads the picture of a post out of the attachment in field 24
(`backstageImageRenderer`, `120744665`). Twenty posts, loaded next to the header, the uploads and
the playlists; a channel without posts simply has no such tab.

**Subtitles** are served to every app, and **Offer subtitles** in the settings turns them off.
The player answer carries the tracks of the video
(`playerCaptionsTracklistRenderer`, `51621377`, in field 10): the link is field 1, the name field
2, the vssId field 3 and the language field 4 - the app fetches that link exactly as it is
(`abaq` of YouTube 12.45.56 builds the request straight from it), so it points back at this proxy
at `/api/timedtext`. YouTube answers with `<timedtext format="3"><p t="1360" d="1680">` today,
and the apps read `<transcript><text start="1.36" dur="1.68">` (`/transcript/text` of their
parser, class `abar`), so the cues are turned around here, the words an automatic track splits
into `<s>` pieces are put back into one line, and the result is kept on the phone for a day. The
same tracks are also served as the GData caption feed for the older apps. The tracks go with
the audio track they belong to (field 2 of the tracklist, with the places of the subtitle tracks
in it): the app reads the subtitles of a video out of that one, and a tracklist without it is a
`NullPointerException` in `abco.b()` the moment a video starts.

The row under a video is Like, Dislike, Share and Save, and from **version 14** a **Download**
button between Share and Save (icon `147`, one the app has a drawable for). The older apps do
not get it, because their row has no place for a fifth button.

The **Share** button under a video opens the system share sheet: its endpoint (`106983893`) is an
ACTION_SEND intent spelled out as a message - the extras, the type and the chooser title - which
the app puts together itself.

**Clear cache** in the app empties everything the proxy keeps: the feeds, search results,
playlists, channel profiles, player answers and protobuf answers in memory, and the files under
the app's cache directory. Settings and a crash report waiting to be sent are kept, so the next
request simply asks YouTube again. Use it when a feed shows outdated or broken data.

The app copies `app/src/main/assets/config.json` into its private app storage on
first launch. The generated private `config.json` can be edited on a rooted or
debuggable device to change the listening port or Innertube settings.

The optional YouTube Data API v3 key can be entered in the app. It is stored
locally and can be used for popular feeds and batched titles, full descriptions,
view counts, and like counts. Without a valid key, video feeds request full
metadata from Innertube in parallel and load like counts from the public Return
YouTube Dislike API, with local caching and a short wait limit to keep responses
suitable for older devices. Channel upload feeds also preserve the channel name
provided by the video when an uploads response omits channel metadata. YouTube
may still omit metadata or reject a request, in which case unavailable fields
remain blank or use the values present in the channel feed.

Malformed feed results are skipped: video IDs must be 11 valid YouTube ID
characters, and each entry must have a title and channel identity. A standard
thumbnail URL is used when the response omits a thumbnail. Video descriptions
and counts may legitimately be empty or zero.

Do not put personal API keys, signing keys, or other secrets into source files
or commit them to GitHub.

## Signing in

Settings, Data has a **Sign in to YouTube** button (`LoginActivity`). It opens Google's own sign-in page in a WebView, the way
a browser does; no password passes through the app. Once the sign-in has finished, `YouTubeAuth` takes over the
session cookies that youtube.com leaves behind and keeps them in the app's private preferences (not in
`config.json`, so they do not end up in a crash report or a copied config). Requests to YouTube are then signed
like youtube.com signs its own: the cookies plus an `Authorization: SAPISIDHASH` header.

Signed in, the proxy serves the account's own feeds (home recommendations, subscriptions, history, Watch
later, library and playlists), makes the calls the apps send for **liking**, **subscribing** and **posting
comments and replies** (`AccountActions`), and shows the channel's own page with the edit buttons in the 16.x
and 17.x apps. The apps send a stand-in token of the proxy's own, never a real one.
**Settings, Data** can export the sign-in data and the settings to one file and import them again
(`DataExport`); the file holds the login cookies, so keep it private. Signed out, the proxy builds the home
feed from what this phone searched for (next section).

Also kept on the phone only: **Blocked** (Settings, Blocked) lists the videos and channels you chose not to
see ("Not interested", "Don't recommend channel", "Block channel"), and feeds, search and Up next are filtered
as they are read (`BlockList`).

## Date filter

**Settings, Date filter** turns the apps into a view of YouTube as it was on a day you choose. With a cutoff
date (`yyyy-MM-dd`, UTC, 2006-01-01 or later) and the switch on, everything made **after** that day is left
out: videos uploaded after it, channels created after it, and comments and Community posts written after it.
The cutoff day itself is kept. The keys are `date_filter_on` and `date_filter_date`. Your own channel is
exempt. A date before 2006-01-01 can be saved (with a warning), but then the proxy answers every request
with HTTP 400 until the filter is switched off or the date is changed (`DateFilter.MINIMUM_MS`).
(`DateFilter`, `BlockList.filter`, `ChannelEndpoint`, `InnertubeEndpoint`)

**How a date is read.** YouTube often gives only a label such as "3 years ago". `DateFilter.parse` turns
exact dates ("Mar 5, 2015", ISO dates, with "Joined " or "Published on ") into exact times, and relative labels
into the middle of their range (a month is 30 days, a year 365; "N years ago" counts as N + 0.5 years).
Labels near the cutoff are *borderline*: the proxy then looks up the exact upload date from the video's
metadata (up to 40 videos per list, six at a time, kept in a memory cache) so they are judged exactly. An item
whose time cannot be read at all is kept, because hiding everything undatable would empty most feeds. A
channel's creation date is the "Joined" line of its About page; search results and the channel page look it up,
while feeds only use dates already learned and kept on the phone.

**Where it applies.** Home and its chips, Search, Related, Popular and Shorts feeds; a channel's uploads, its
Home shelves and its Community posts; comments (including replies); History, Watch later and other playlists;
the Subscriptions channel list; and the channel page itself (a channel created after the cutoff answers 400,
like a blocked channel). A video opened by a direct link still plays.

**What is shown as of the cutoff.** Ages are counted from the cutoff day instead of today: a video that is
"10 years ago" with a cutoff three years back reads "7 years ago" in lists, on the watch page, in comments and
in the feeds of the old (GData) apps. Your own channel looks six months old at the cutoff (`OWN_MONTHS`).

**Filling the gaps.** Because a filtered feed is often thin, the proxy tops it up:
- **Search** is built from a text search around the cutoff (the query alone plus ` <year>`, ` <month> <year>`
  and ` <year-1>`), everything after the cutoff dropped, ordered by how close the upload is to it. YouTube has no
  date-range search, so this is a heuristic: it finds videos that mention the year or happen to be from then, not
  every video from that period.
- **Home, Subscriptions, Popular and Related** are topped up from the same kind of pool, after the videos YouTube
  sent (Home chips are only filtered).
- **Subscriptions** is built from the newest uploads of up to 40 subscribed channels, merged newest first,
  and cached for ten minutes.
- A channel's Videos tab scans further back than the normal page until enough old videos are found.

An optional *Months shown before the date* window (off by default) limits the view to
`[cutoff - N months, cutoff]`. Changing the date or the window clears the affected caches. The costs are more
requests on a first load (a busy feed can take several seconds longer) and approximate results near the cutoff,
especially for comments and Community posts, which only have labels.

## Hidden countries

**Settings, Hidden countries** takes a comma-separated list of country names ("United States") or two-letter
codes ("US", turned into English names with `Locale`). Channels whose About page names one of them are hidden,
with their videos and comments; a channel that names no country is never hidden, and your own channel is
exempt (`CountryFilter`). Because the country costs a request per channel, lists look up the channels they
show (up to 40 new ones per list, six at a time) and remember the answers on the phone; comments only use
countries already known, and the Community posts and channel Home shelves are not country-filtered (the
channel page itself is blocked). *Forget learned channel countries* clears what was learned.

## Explore, History and the Recent shelf

- **Explore (15.33+).** `FEexplore` is a page of category tiles: Trending, Music, Gaming, News, Movies & Shows
  and Fashion & Beauty as two-card shelves, then "Trending videos". The client has no tile grid and no tile
  pictures, so the proxy draws each tile (`IconEndpoint`, `explore_KEY.png`: a rounded gradient with a label and
  a white icon taken from the client's own drawables) and sends it as a card with a browse endpoint. A tile
  opens that category's chart (`vtpcat:NAME`) with its chip row; the chip "All" returns to the tiles.
- **History** (`FEhistory`) is sent as compact rows: a small thumbnail, the title, the channel, "age - views" and
  the duration.
- **Recent** shelf (Library, 14.x and newer) is built from the watch history, with the red progress bar painted
  into the thumbnail by `WatchedThumbEndpoint`; if nothing in the history passes the checks (a valid id, a title
  and a channel), Watch later is listed instead.
- The "Custom feed" chip YouTube adds to Home and Related is dropped.
- **Report pages**, for finding out why something is missing: `http://127.0.0.1:8080/proxy/recent` lists the
  videos the last Library answer offered the Recent shelf and why some were skipped, and
  `http://127.0.0.1:8080/proxy/names` lists the last comment-name lookups and their errors.

## A home feed of someone's own

The apps of today fill their home screen from the account that is signed in. There is no account
here, so the proxy keeps what this phone searched for and which videos it opened - in
`files/taste.json`, and nowhere else - and once there have been three searches the home feed is
built out of them: the three newest searches are asked for again, the video last opened brings
its related videos along, and the chart fills the rest. The sources take turns, so the feed is
not one search followed by another, and it is kept for fifteen minutes under a key that changes
with every new search. **Clear cache** forgets it and the feed goes back to the plain chart.

## The proof-of-origin token

YouTube serves the first minute of a video to a client it cannot place, and the whole of it to
one that proves itself. The proof is made by a program of YouTube's own that only runs in a
browser, so the proxy runs it in a hidden WebView. On Android 6 and newer `PoTokenMinter` loads
`assets/po_token.html` with `www.youtube.com` as its address, so the page's requests are
same-origin, and the page then does what the published protocol says - `POST /api/jnn/v1/Create`
with the request key, a challenge that comes back as one scrambled string (every byte moved
along by 97, and what comes out is `[messageId, script, url, hash, program, globalName, ...]`),
the script run so the program registers itself under that name, its snapshot handed to
`POST /api/jnn/v1/GenerateIT`, and the integrity token that answers used to mint a token bound to
one identifier. Two are used, as the protocol wants: one bound to the **visitor** of this session, which goes
into the player request as `serviceIntegrityDimensions.poToken`, travels on every stream link as
`pot=`, and makes the requests carry that same visitor id in `X-Goog-Visitor-Id`; and one bound
to the **video**. With a token in hand the
browser-like clients are tried first for the muxer, because a token belongs to a browser session
and it is their links it opens.
Tokens are kept for six hours. **Mint a proof-of-origin token** in the settings turns it off, and
it is on by default.

Below Android 6 (experimental, not device-tested) `assets/po_token_legacy.html` is loaded instead:
ES5 with small stand-ins for `Promise`, `TextEncoder`, `Function.bind` and typed arrays, the two
requests made by `HttpClient` (Conscrypt TLS) and the page talking back through `prompt()`, not
`addJavascriptInterface`, which is unsafe before Android 4.2. A call waits 10 s, and after a
failure the phone is left alone for 10 minutes. The n-signature solver (`NDecoder`) still needs
Android 6.

## Memory on an old phone

A YouTube answer is a megabyte of JSON and holding one costs several times that while it is
parsed, so what decides whether a phone of 2013 runs out of memory is how many lookups run at
once and how many answers are kept. `MemoryBudget` reads the heap the phone actually gives the
app (`Runtime.maxMemory()`) and halves the pools and quarters the caches below 112 MB; the
lookups a request fans out run in a pool with a queue in front of it, while reading the next page
of a list ahead has a small pool of its own that throws work away rather than make a request wait
for it. `android:largeHeap` asks for the bigger heap where there is one, Android's low-memory
callbacks let go of everything held in memory (the files stay), and the protobuf answers are kept
on disk as the bytes they are instead of base64 text, which used to cost a third more room and
turn every read into a string twice the size of the answer.

## Project layout

- `app/src/main/java/` — Android app and proxy implementation.
- `app/src/main/assets/` — default configuration and XML feed templates.
- `app/src/main/proto/` — protobuf messages of the Innertube API.
- `app/src/main/java/com/viitube/proxy/proto/` — Java code generated from them.
- `tools/protoc_java.py` — the generator; the other scripts in `tools/` are analysis and patch helpers
  (`tools/build_nogradle.sh` builds without Gradle).
- `gradle/wrapper/` — pinned Gradle Wrapper.
- `CHANGELOG.md` and `HANDOFF.md` — what changed in each version and what is known about the current state;
  many entries are marked *built, not device-tested*.

# To do (may not be updated so it may be done):
- Add YouTube Gaming support
- Add YouTube Music support

I am considering not using AI to continue this project

## Developing by hand

See [DEVELOPING.md](DEVELOPING.md): how features reach the app, how to find what it accepts, and how to test and debug.

## License

This project is licensed under the MIT License - see the LICENCE.MD file for details.

## Usage
You are free to reuse the project to add features, use it in your own innertube backend, or use it as a Cydia/PLE/Any other tweak. Just follow the link: https://github.com/Basket5125/ProjectLegacy#for-developers
