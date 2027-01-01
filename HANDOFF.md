## Source v140: comments missing/moving with the date filter (`YoutubeLocalProxy-v185.apk`, built, NOT device-tested)

- "Newest" re-sorted the whole list on every page while pages are cut by position: now only newly arrived comments are sorted.
- A page that found only too-new comments ended the list: it now reads up to 25 s, and keeps a continuation at the same offset if still empty. Reply pages skip empty pages (10 s).
- Comment answer cache key includes the cutoff.
- Open: comment dates are coarse ("N years ago"), so those within half a unit of the cutoff can be wrongly hidden or shown. Videos with very many newer comments take long to reach the date under Newest.
- versionCode 185 / 0.5.177.

## Source v139: search predictions follow the date (`YoutubeLocalProxy-v184.apk`, built, NOT device-tested)

- `/complete/search` with the date filter on answers titles from `DateFilter.around(query, 5)` instead of today's search. Apps that ask Google for predictions directly are not affected (not checked which do).
- versionCode 184 / 0.5.176.

## Source v138: date filter faster (`YoutubeLocalProxy-v183.apk`, built, NOT device-tested, timings NOT measured)

- Home on app 12+ no longer reads the subscriptions feed (up to 40 channels) with the filter on. Home seeds use the unfiltered subscription list (no join-date lookups).
- 12 date lookups at once (was 6), 8 s limit (was 25 s), answers cached on disk. A lookup that misses the limit leaves the label's estimate.
- Home searches 3 seeds at once; Home, watch and search find the next batch ahead. Watch page opens with 3+ of YouTube's own related without searching.
- No Shorts shelf fetch when the date is before Sept 2020.
- versionCode 183 / 0.5.175.

## Source v137: date filter loads 5 at a time (`YoutubeLocalProxy-v182.apk`, built, NOT device-tested)

- Date filter on: Home, Search and the list under a video answer `DateFilter.BATCH` (5) videos and load more on scroll. Dates are checked 8 at a time, only as needed.
- Home now has continuations (token kind `h`, `datedHome`/`homePage`), and is not cached while the filter is on.
- Watch, app 12+: the list token goes to related videos even with comments on (comments have their own). Older apps with comments on: the one token stays with comments, so related stops at 5.
- NOT verified: that each app version requests Home/related continuations with only 5 items.
- versionCode 182 / 0.5.174. Signed with the repo's debug.keystore.

## Source v136: date filter keeps looking, personalised Home (`YoutubeLocalProxy-v181.apk`, built, NOT device-tested)

- `DateFilter.around(query, need)`: a growing, append-only pool per query. Searches `before:` the day after the cutoff, then year/month wording, then half-year `after:/before:` windows back to 2005; reads further only when a page needs it (15 s per request). Results are still date-checked.
- Search: pages come from that pool.
- Watch (new and old apps): `DateFilter.related` = YouTube's own related that pass the filter, then more from the video's title, channel and first title words. Continuations carry on from the same list.
- Home: `DateFilter.home` = recommendations that pass, then videos found for searches, watched titles/channels (`TasteProfile.rememberWatched`), account history, subscriptions and current recommendations; 60 videos. General seeds only if that gives under 20. Home has no endless scroll.
- Not changed: Trending/Explore (general), Home category chips (filtered only).
- NOT verified against live YouTube: that Innertube search honours `before:`/`after:` (the other searches and the date check apply either way).
- versionCode 181 / 0.5.173. Built by hand as in v117.

## Source v131: minimum date 2006-01-01 (`YoutubeLocalProxy-v176.apk`, built, NOT device-tested)

- With the date filter on and the set date before January 1st 2006 (`DateFilter.MINIMUM_MS` = 1136073600000, UTC), `ProxyServer.serve` answers EVERY request with HTTP 400 ("400: date filter date is before January 1st 2006") before routing, so all pages and the signed-in channel's page fail (nothing is exempt, not even own-channel or settings-less endpoints). Saving such a date in Settings > Date filter is allowed but shows a warning toast; the field label and hint say 2006-01-01 or later. Switching the filter off or setting a date from 2006-01-01 on restores normal service (the check reads the config on each request).
- versionCode 176 / 0.5.168. Built by hand as in v117. NOT run on a device.

## Source v130: comments no longer stall behind too-new ones (`YoutubeLocalProxy-v175.apk`, built, NOT device-tested)

- Suspected cause (from the code, not reproduced): `InnertubeEndpoint.comments` pages until `limit` comments pass the filter. On a video whose comments are mostly after the cutoff that is hundreds of pages in ONE request (no page cap by design), so the app could time out and show none - and the comments nearest the date are the last ones reached.
- Fix: with the date filter on the loop stops after 12 s with what it has; the continuation chain is kept (`loaded.continuation`, `hasMoreComments` stays true) so the next call reads on. Without the filter nothing changed.
- Unchanged and still approximate: a comment's label ("N years ago") is +-half a unit; comments are placed at the label's middle.
- If comments near the date are still missing, the likely other cause is the label parse of the comment time in this app version's comment shape (`parseComment` -> `DateFilter.parse`); check `comment.dateKnown` on a real response.
- versionCode 175 / 0.5.167. Built by hand as in v117. NOT run on a device.

## Source v129: Hidden countries (Settings > Hidden countries) (`YoutubeLocalProxy-v174.apk`, built, NOT device-tested)

- New setting `hidden_countries` (names like "United States" or two-letter codes like "US", comma-separated; codes are turned into English country names with `Locale`). Channels whose About page names one of them are hidden, with their videos and comments. Own channel exempt; a channel that names no country is never hidden. New class `CountryFilter` (channel id -> country, persisted in SharedPreferences "countryfilter", filled by `ChannelEndpoint.fetchChannelInfo` from `ChannelInfo.country`, which was already parsed from the About panel).
- Where: `BlockList.filter` (Home, chips, Search, Related, Popular, Shorts: countries of the list's channels are looked up first, up to 40 new channels, six at a time via `DateFilter.LOOKUPS`), search channel results and the channel page (`YoutubeiEndpoint.browse`, 400 like a blocked channel) look the country up; `subscribedChannels` (channel list/bar; subscriptions feed source), History (`watchHistory`) and playlists (`PlaylistEndpoint.fetchPlaylist`) filter too; comments (`addComments`) use only countries already known (no request per author). `CountryFilter.changed()` stales caches and comment/history/community caches on save. "Forget learned channel countries" button.
- Caveats: the country is whatever the channel owner chose on YouTube (many give none, they stay visible); first load of a list with many unseen channels is slower; failed lookups keep the channel and retry next time; Community posts and channel Home shelves are not country-filtered (the channel page itself is blocked).
- versionCode 174 / 0.5.166. Built by hand as in v117. NOT run on a device.

## Source v128: videos a few months after the cutoff no longer slip through (`YoutubeLocalProxy-v173.apk`, built, NOT device-tested)

- Cause (inferred): since v125 a "N years ago" label counts as N+0.5 years, so up to half a year of error remains either way; the exact-date lookup for such borderline videos was capped at 12 per list and missing on several paths, so videos 6-7 months after the cutoff could pass as "before".
- Fix: `DateFilter.resolveBorderline` now covers unknown AND borderline dates everywhere: cap 40 in `BlockList.filter` and channel uploads (`dropTooNew`), 60 per round in playlists (`PlaylistEndpoint.visible`), History/own lists (`filterResolving`, via `resolveDates`), and the around-search pool (`aroundSearch` resolves the raw results before dropping too-new ones). Lookups run 6 at a time and are cached (`DATES`), so a first load of a busy feed can take several seconds longer.
- Still approximate: comments and Community posts near the cutoff (labels only, up to +-half a unit; "N years ago" = +-6 months), videos past the cap, and videos whose lookup failed (the midpoint is used).
- versionCode 173 / 0.5.165. Built by hand as in v117. NOT run on a device.

## Source v127: ages on the watch page and in old-app feeds counted from the cutoff (`YoutubeLocalProxy-v172.apk`, built, NOT device-tested)

- Cause (inferred from the code): the watch page used YouTube's own date text ("3 years ago", "Mar 5, 2015") unchanged whenever the video had no machine-readable date, so a video opened from Subscriptions showed today's age. Now `YoutubeiResponses.relativeOr` counts that text from the cutoff (`slimMetadata`, Shorts-style header, `publishedOnOf` fallback), like the list cards.
- Old (GData/Atom) apps compute "N years ago" against the phone's clock: with the filter on, `DateFilter.shiftAtom` moves a date at or before the cutoff forward by (now - cutoff) in the video feeds (`InnertubeEndpoint` entries, `ChannelEndpoint` uploads feed) and the comments feed, so they read as they did at the cutoff (this reverses the v118 "not changed" note for those feeds). Videos with no readable date keep today's.
- Not changed: exact calendar dates ("Published on Mar 5, 2015") stay the real date; the channel entry's fixed 2005 date.
- versionCode 172 / 0.5.164. Built by hand as in v117. NOT run on a device.

## Source v126: subscribed channels created after the cutoff are hidden (`YoutubeLocalProxy-v171.apk`, built, NOT device-tested)

- `InnertubeEndpoint.subscribedChannels` (Subscriptions channel bar/list, Subscriptions feed source, Home channel strips) now returns `DateFilter.filterChannels(...)` when the filter is on: channels whose "Joined" date is after the cutoff are dropped, your own channel never. Creation dates of up to 60 not-yet-known channels are looked up per call (6 threads, 40 s, remembered on the phone); a channel whose date cannot be read is kept (and tried again next time). The raw list stays available as `subscribedChannelsAll` (used by `AccountActions` for subscribe/unsubscribe state).
- versionCode 171 / 0.5.163. Built by hand as in v117. NOT run on a device.

## Source v125: fewer videos wrongly hidden near the cutoff (`YoutubeLocalProxy-v170.apk`, built, NOT device-tested)

- Cause (inferred, not seen on a device): a label "N years/months/weeks/days ago" was read as exactly N units, i.e. the newest the video could be; the real age is between N and N+1 units, so videos up to a unit before the cutoff were judged "after" it and hidden (a year of error for "years ago"). `DateFilter.parse` now takes the middle (N + 0.5 units) for day-and-longer units; seconds/minutes/hours unchanged. Same for comments (`comment.published` is made from that middle while the filter is on) and Community posts. Ages shown as of the cutoff use the same value.
- Exact date for the unclear ones: `DateFilter.borderline(label)` = the label's possible range (half a unit either way) holds the cutoff (or the window start). `BlockList.filter` and `ChannelEndpoint.dropTooNew` call `DateFilter.resolveBorderline` (up to 12 videos per list, 6 threads, metadata publishDate, cached in `DATES`) which writes the exact date into `video.published`, so those videos are judged exactly. Costs a few requests per list; a failed lookup keeps the midpoint.
- Still approximate: comments and Community posts near the cutoff (no exact date available), and anything past the 12-per-list cap.
- versionCode 170 / 0.5.162. Built by hand as in v117. NOT run on a device.

## Source v124: shown window off by default (`YoutubeLocalProxy-v169.apk`, built, NOT device-tested)

- The "Months shown before the date" window of v123 is now OFF by default (`DEFAULT_MONTHS` 0; key renamed to `date_filter_window_months` so a stored 6 from v123 is dropped): the filter shows everything up to the cutoff day again - videos, comments, Community posts, History, playlists - with no lower limit. The window stays available as an option (a number > 0). Subscriptions at the cutoff then show each channel's newest uploads up to the date.
- versionCode 169 / 0.5.161. Built by hand as in v117. NOT run on a device.

## Source v123: Subscriptions as of the cutoff, and a shown window before the date (`YoutubeLocalProxy-v168.apk`, built, NOT device-tested)

- New setting "Months shown before the date" (`date_filter_months`, default 6, 0 = no lower limit). With it the filter shows only the window [cutoff - N months, cutoff] instead of "the date and everything before": `DateFilter.lowerBound()`, `outside(time)` used by `videoTooNew`, `commentTooNew` and `labelTooNew` (Community posts). Channels are NOT hidden for being old; items with no readable date are still kept; own channel still exempt. `ChannelEndpoint.loadUploads` stops scanning a channel's newest-first uploads once the last readable date is before the window (`DateFilter.beyondWindow`), so it does not read 1500 uploads of a channel with nothing in the window.
- Subscriptions (`accountFeed("FEsubscriptions")`, all callers): with the filter on it is built by `DateFilter.subscriptionsAround`: up to 40 subscribed channels (`subscribedChannels`), six at a time, each `ChannelEndpoint.loadUploads(id, 6)` (already window-filtered), merged, newest first, block list applied, cut to `limit`, kept 10 min (`SUBS`, cleared by `changed()`). If it ends up empty the normal feed (filtered/backfilled) is used. Cost: up to 40 channel reads on a cold load; channels known to be created after the cutoff are skipped.
- The around-search/backfill pools also respect the window (they use `videoTooNew`), so they hold fewer videos than in v122.
- The own-channel "6 months ago" display (v121) is unchanged and independent of the new window setting.
- versionCode 168 / 0.5.160. Built by hand as in v117. NOT run on a device.

## Source v122: date filter on History and playlists, and videos from around the cutoff (`YoutubeLocalProxy-v167.apk`, built, NOT device-tested)

- History (`watchHistory`, and `accountFeed` for FEhistory/other own lists) and playlists (`PlaylistEndpoint.fetchPlaylist`, incl. Watch later) are filtered. Their cards carry no upload date, so `DateFilter.resolveDates` looks it up (`PlayerLookup.fetchUploadMetadata`, microformat publishDate; 6 threads, cap 40 per history call / 60 per playlist round, 25 s timeout, results kept in an in-memory LRU `DATES`, also written into `video.published`). A video whose date cannot be had is kept. `fetchPlaylist` now pages until enough videos survive the filter (still capped by MAX_PAGES); a channel's own "UU" uploads list is not filtered there (own channel exempt). History reads only YouTube's first page (about 20-30 videos) - not paged.
- Videos from around the cutoff: `DateFilter.aroundSearch(query)` = the query alone + " <year>", " <Month> <year>", " <year-1>" (40 results each via new `InnertubeEndpoint.searchRaw`), de-duplicated, everything after the cutoff dropped, ordered by closeness of upload to the cutoff (no readable date = last); cached 10 min. YouTube has no date-range search, so this is a text heuristic: it finds videos that mention the year or happen to be from then, not every video from that period.
  - Search (`searchPage`): with the filter on, the result list IS the around-search pool, paged by index (channels/playlists cards still come from the normal first page).
  - Home, Subscriptions, Popular and the watch page's Related: after the normal filtering `DateFilter.backfill` tops the list up from around-search pools: Home/Subscriptions/Popular seeds "popular, music, gaming, news, funny, trailer" (Popular with a category uses the category), Related uses the video's title. Backfilled videos come after the ones YouTube sent. Chip feeds (Home chips) are only filtered, not backfilled.
  - Cost: a backfilled feed makes up to 4 searches per seed (first load, then cached 10 min).
- `DateFilter.changed()` also clears the around cache and the history cache.
- Not done / unverified: nothing run on a device or against YouTube; the metadata field names are those the existing code already reads. Channel Home shelves and Shorts feeds are filtered only. Direct video links still play.
- versionCode 167 / 0.5.159. Built by hand as in v117.

## Source v121: own channel looks 6 months old under the date filter (`YoutubeLocalProxy-v166.apk`, built, NOT device-tested)

- With the date filter on, the signed-in account's own channel (`BlockList.own`) is shown as made 6 months before the cutoff day (`DateFilter.OWN_MONTHS`, `ownTime`): its videos read "6 months ago" (`YoutubeiResponses.ageOf`) and "Published on <cutoff - 6 months>" on the watch page (`publishedOnOf`), its comments "6 months ago" (`commentAge`), and the channel About line reads "Joined <cutoff - 6 months>" (`DateFilter.ownJoined`). Interpretation: "6 months" is counted back from the cutoff (consistent with the other ages), not from today; the value is a constant, not a setting. Own items are still never hidden.
- Not changed: feed timestamps for the old (GData) apps. Community posts of the own channel still use the cutoff-shifted real label.
- versionCode 166 / 0.5.158. Built by hand as in v117. NOT run on a device.

## Source v120: channel Videos section no longer vanishes with the date filter (`YoutubeLocalProxy-v165.apk`, built, NOT device-tested)

- Cause (inferred from the code, not reproduced on a device): `loadUploads`/`loadSortedUploads` asked YouTube for the newest `limit` uploads and only then dropped those after the cutoff; on a channel whose newest uploads were all after it the list came out empty and the Videos section was left out although older videos exist.
- Fix: both are now wrappers around `loadUploadsRaw`/`loadSortedUploadsRaw`; with the filter on they ask for 3x more (at least +100, up to `FILTER_SCAN_MAX` 1500) until `limit` videos survive or the channel has no more. Cost: a channel with a long run of new uploads makes more requests (the UU playlist is paged incrementally; the Videos-tab fallback re-reads from the start each round).
- Still hidden on purpose: a channel created after the cutoff (the whole page answers 400, like a blocked channel) and channels whose every video is after it. Home-tab shelves that end up empty are dropped.
- versionCode 165 / 0.5.157. Built by hand as in v117. NOT run on a device.

## Source v119: date filter on Community posts (`YoutubeLocalProxy-v164.apk`, built, NOT device-tested)

- `ChannelEndpoint.communityPage` drops posts whose label ("2 years ago") is after the cutoff (`DateFilter.labelTooNew`); a page of only dropped posts no longer ends the list (`dropped` counter). Post ages are shown as of the cutoff day (`YoutubeiResponses.postAge`, keeps "(edited)"). `DateFilter.changed()` also clears the post cache (`ChannelEndpoint.dropCommunity`). Posts with an unreadable label are kept. Same 365-day approximation as before.
- versionCode 164 / 0.5.156. Built by hand as in v117. NOT run on a device; the post label format is taken from existing code.

## Source v118: ages shown as of the cutoff date (`YoutubeLocalProxy-v163.apk`, built, NOT device-tested)

- With the date filter on, `YoutubeiResponses.relativeTime` counts a video's/comment's age from the cutoff day instead of today: a video that is "10 years ago" with a cutoff 3 years back now reads "7 years ago". Relative labels YouTube sends ("10 years ago") are parsed by `DateFilter.parse` for this (before, only ISO/compact labels were converted; the others passed through). Items with an unreadable label, or dated after the cutoff (own channel), keep the normal text.
- Not changed: absolute dates ("Published on Oct 3, 2024"), the Atom timestamps the old (GData) apps get in feeds (those apps compute the age against the phone's clock), the channel "Joined" line. Same approximation as v117 for relative labels (year = 365 days), so "7 years ago" can be off by a unit.
- Built by hand as in v117. versionCode 163 / 0.5.155. NOT run on a device.

## Source v117: Date filter (Settings > Date filter) (`YoutubeLocalProxy-v162.apk`, built, NOT device-tested)

- New setting: a cutoff date (yyyy-MM-dd, UTC) and a switch. When on, everything made AFTER the cutoff day is left out: videos uploaded after it, channels created after it, comments written after it. The cutoff day itself is kept. Config keys `date_filter_on`, `date_filter_date`. Settings page `DATEFILTER` in `SettingsActivity` (`dateFilter()`, saved in `apply()`; a bad date switches the filter off and shows a toast). Changing it calls `DateFilter.changed()` = `BlockList.touch()` (stales the answer caches) + `InnertubeEndpoint.dropCommentLists()`.
- New class `DateFilter`: `parse(label, now)` reads ISO dates, "Mar 5, 2015" (also with "Joined "/"Published on "), and relative labels ("3 years ago", "Streamed 2 weeks ago", "1d ago"; month = 30 days, year = 365 days, same as `toAtomDate`). Unreadable text = unknown = item KEPT (never hide what cannot be dated). Own channel is exempt, like the block list.
- Videos: `BlockList.filter` (Home, chips, Search, Related, Popular, Shorts feeds) also calls `DateFilter.videoTooNew`; channel uploads lists (`ChannelEndpoint.loadUploads`, `loadSortedUploads` via `dropTooNew`) and the channel Home shelves (`readShelf`) filter too.
- Channels: creation date = "Joined ..." of the About panel, remembered by `ChannelEndpoint.fetchChannelInfo` -> `DateFilter.rememberJoined` (persisted, SharedPreferences "datefilter"). Search channel results (`searchPage`) and the channel page (`YoutubeiEndpoint.browse`, answers 400 like a blocked channel) look the date up (one request, cached 1 h by `fetchChannelInfo`); feeds and comments use only dates already learned (no extra requests). A video/comment whose channel is known to be too new is hidden even if its own label is fuzzy.
- Comments: `InnertubeEndpoint.addComments` drops comments after the cutoff before they enter the loaded list, so offsets, "more" and sorting stay consistent; `LoadedComments.filtered` counts them so a page of only filtered comments does not end the continuation chain (top-level and replies). New `Comment.dateKnown` (false when YouTube gave no time; `toAtomDate` would otherwise turn "" into "now").
- Precision: relative labels are approximate. "3 years ago" = 3 x 365 days before now, the real date is up to a year older, so items near the cutoff may be hidden although they were just before it (the filter errs toward hiding).
- NOT covered: playlists (`PlaylistEndpoint`, including Watch later/History), the watch page of a video opened directly (a too-new video opened by link still plays; only lists are filtered), Community posts, the Subscriptions channel list. Live streams that are on now have no label and are kept.
- Verified: whole tree compiles with javac (--release 8) against tools/android.jar + nanohttpd + conscrypt (generated `R` stubbed; the only errors without the stub are the usual missing R); `DateFilter.parse`/`normalizeDay`/`parseDay` run on a plain JVM with the sample labels above. APK built by hand (no Gradle here): aapt2 compile/link (`--custom-package com.viitube.proxy`, manifest versionCode/versionName patched to 162/0.5.154), javac -source 8 -target 8 -parameters, d8 --min-api 9 (nanohttpd + conscrypt classes), conscrypt jni libs for 4 ABIs, zipalign -p 4, apksigner with debug.keystore; v1/v2/v3 verify and zipalign pass. NOT run: Gradle build, any device, any real YouTube answer (the shape of "Joined ..." text and the comment labels is taken from existing code, not seen live).
- versionCode 162 / 0.5.154.

### v158 (source v89): v157 reverted (`YoutubeLocalProxy-v158.apk`, built, NOT device-tested)
- Screenshot 85790 (v157): text first, name/time under it, icons spread to the edges = the `backstage_post` layout. I misread the branch in `Lrav.d`: the loop tests `v4 == 1` -> flag X + `ac` (backstage_post) and `v4 == 5` -> flag Y + `aa` (comment_infoline_above); so raw 5 was right for 17.03.38 and v157's "raw 1" was wrong. The v157 entry's cause text is wrong; ignore it.
- `infolineAboveStyle()` returns 5 again. Cache key comments_v8_. versionCode 128 / 0.5.120.
- Still open (target 85768): icons level and the reply icon without count. In 85788 (v156 look) the dislike and reply icons sit about 3-4 dp lower than like; the target's like is the filled (selected) icon. Untested idea: the icon enums (LIKE 160, DISLIKE 51, COMMENT 243) map to drawables with different padding; compare them in the dex (icon enum -> drawable switch) and pick the ones that line up.

### v157 (source v88): 17.x comment layout value corrected, icons level (`YoutubeLocalProxy-v157.apk`, built, NOT device-tested)
- Screenshot 85788: like/dislike/reply icons not level and "5 REPLIES" below. User: YouTube's own 17.03 drew the row level (as 85768).
- Cause (17.03.38 dex, `Lrav.d`): commentRenderer field 59 {enum}: raw 1 -> `comment_infoline_above` (0x7f0e00ff), raw 5 -> `backstage_post` (0x7f0e007f, the community post layout with postv21 toolbar sizes), none -> `comment_infoline_below`. The proxy sent 5 (right for 15.33/16.40, wrong for 17.x). Now `infolineAboveStyle()`: 1 for 17.0+, 5 below.
- Other toolbar-style field: `Lafbk` field 58 `Lafbn` {1: enum}; enum 6 switches to `comment_action_toolbar_with_labels`. Not used.
- Cache key comments_v7_ (use Clear cache). versionCode 127 / 0.5.119. If 17.x still shows a different row than 85768, the next suspects are the remaining fields of the layout (reply count is still sent; the overflow menu position is the client's).

### v156 (source v87): creator heart on comments, 17.x (`YoutubeLocalProxy-v156.apk`, built, NOT device-tested, never run against YouTube)
- Request: comment row like screenshot 85768 (like 2, dislike, reply icon, then the creator's picture with a heart). The proxy did not send the heart.
- Read from the user's `YouTube_Vanced.apk` = 17.03.38 (read only, not modified): `Lrav.lG` binds a comment; `Lrbk.a` draws the heart from `Lkxa.g(id, Laezz, Z)` -> `Lafjs`. Action buttons `Laezz` (extension 66744747) field 15 = `Lafjt` {128905810: `Lafjs`}. `Lafjs`: field 1 = creator picture (same Thumbnails message as the author picture, `Lakpa`), field 5 = hearted (bool). Field 16 (enum that dims the badge) is not sent. Field numbers come from the lite-proto info strings (`tools/pbdec3.py Lafjs`), not from a captured real message.
- Data: YouTube's `engagementToolbarStateEntityPayload.heartState` (\*_HEARTED) and `commentEntityPayload.toolbar.creatorThumbnailUrl`. Key names are from memory of the web answer, not checked against a live answer; if no heart shows, check these two first (`InnertubeEndpoint.attachToolbars`, `walkCommentEntities`).
- Only sent for client 17.0+ (decoded from 17.03.38; 16.40.36 not checked). New setting Settings > Layout > "Creator heart on comments (17.x)" (`comments_creator_heart`, default ON). Turn it off if comments stop loading. Comment cache key is now `comments_v6_`; use Clear cache once.
- Not done: "Read more" under long comments (client behaviour, not looked for), the reply icon without its count (the count is still sent), liking/unliking the heart (creator action).
- The uploaded 20.02.40 captures (`watch2.zip`) are element-based comments (`comment_thread.eml-ja`, controllers in client code); they cannot be replayed on 16.x/17.x, so they were not used.
- Build: `bash tools/build_nogradle.sh` (output v156; versionCode 126 / 0.5.118; no Gradle).

### v155 note (source v86): the client patch was withdrawn
- The user does not want the client APK modified. `YouTube-16.40.36-topmenu.apk` and its patch script are removed; ignore the client patch in the v155 entry below. The v155 proxy APK is unchanged and works with the original client: compact row, overflow menu at the bottom right.
- Open (proxy only): top-right menu with the compact row. In 16.40.36 the native renderer's field 53 ties the top menu to the labelled toolbar. Untested route: a server-sent elementRenderer comment, which needs a captured real one.

### v155 (source v85): field 53 removed; top menu done by a client patch (`YoutubeLocalProxy-v155.apk`, built, NOT device-tested)
- Field 53 (v154) moved the menu but switched to the labelled toolbar (screenshot 85767: spread icons, count below). Removed.
- Client: `YouTube-16.40.36-topmenu.apk`: in classes4.dex, `Lxyt.o(Laqfu;...)` offset 0x21 `if-eqz v1` -> two nops, so `top_action_menu_anchor` is always used and the compact toolbar stays. Signed with the AOSP testkey, as the uploaded APK was. NOT device-tested.
- Cache key comments_v5_. versionCode 125 / 0.5.117.

### v154 (source v84): comment overflow menu at the top right (`YoutubeLocalProxy-v154.apk`, built, NOT device-tested)
- Channel names confirmed working by the user (screenshot 85765).
- 16.01+: commentRenderer field 53 = {1: 6} on comments that have actions. Read from the 16.40.36 dex: `Lxyt.e` sets `m`; `Lxyt.o` then shows `top_action_menu_anchor`; `Lxyt.oD` binds `action_toolbar_with_labels` from field 10 (like field 1, dislike 7, reply 2). Like count comes from the toggle's UpdateCommentVoteAction text, already sent. Other client versions not checked.
- Creator heart not sent: the toolbar reads it from commentActionButtons field 15; the proxy does not parse hearts yet.
- Cache key comments_v4_. versionCode 124 / 0.5.116.

### v153 (source v83): comment loaders keep the app version (`YoutubeLocalProxy-v153.apk`, built, NOT device-tested)
- User's v152 report: three lookups "skipped: app version 6.0", two request-thread lookups left no handle. `CommentsTask` and `CommentsPrefetch` run on worker threads without the request's `AppVersion`; they now carry it.
- The report also lists the first 5 author names sent. Inference, not confirmed: the handle seen on screen came from an answer built by a worker thread. versionCode 123 / 0.5.115.

### v152 (source v82): comment name report, handle answers not cached (`YoutubeLocalProxy-v152.apk`, built, NOT device-tested)
- v151: user reports no change. Cause still unknown. The user's 16.40.36 APK was checked for local addresses (localhost:8080 present; which string is the API host was not traced in code).
- New page http://127.0.0.1:8080/proxy/names shows lookups and errors. Comment cache key is now comments_v3_; an answer with a handle left in it is not cached.
- If the page shows no lookup after opening comments, the answer did not come through `comments()` in this build. versionCode 122 / 0.5.114.

### v151 (source v81): comment names, second attempt (`YoutubeLocalProxy-v151.apk`, built, NOT device-tested, never run against YouTube)
- v150 on device (screenshot 85759): handle still shown ("(edited)" appeared, so v150 was running). Cause not known; inferred: the lookup failed or timed out (RSS unreliable, 3 s browse limit).
- Browse first with 5/8 s limits, RSS second; an answer waits up to 9 s. Logs under tag `AuthorNames` (`adb logcat -s AuthorNames`).
- Open: the overflow menu is bottom right, the target (85757) has it top right; creator heart not sent. versionCode 121 / 0.5.113.

### v150 (source v80): comment authors by channel name on 16.01+ (`YoutubeLocalProxy-v150.apk`, built, NOT device-tested, never run against YouTube)
- Request: comments like screenshot 85757, with the user name instead of the "@handle" and no white box behind it.
- New `AuthorNames`: handle -> channel title from the channel RSS feed, else InnerTube browse; cached in memory; an answer waits at most 4 s, later names appear on the next load. Applied to comment lists and reply pages, not the old GData feed.
- "(edited)" is kept after the age. 16.01 now also gets the "name - time above text" layout (was 16.02+).
- No white box: the proxy sends no channel-owner badge. Not done: the creator heart (field not known; needs the 16.x client dex).
- versionCode 120 / 0.5.112. Use the Clear cache button after installing.

### v149 (source v79): empty state switched off (`YoutubeLocalProxy-v149.apk`, built, NOT device-tested)
- `ZERO_STATE_ENABLED = false` in `YoutubeiResponses` (gates `hasZeroState()`, used by `next()` and the comments continuation in `YoutubeiEndpoint`). Open problem to resume: after the empty panel is opened, the comments box redraws stacked/centred (tried: new names v144/v145, template ids v146, entity key + decimal id v147, header ids v148; none confirmed). Comments answers already cached on disk may still carry the old empty state; use the Clear cache button. versionCode 119 / 0.5.111.

### v148 (source v78): empty state header identity changed (`YoutubeLocalProxy-v148.apk`, built, NOT device-tested)
- v147 (entity key + decimal template id) did not fix the box turning stacked after the empty panel was opened, closed, and the page scrolled away and back.
- Element header field 5 `{1: 13, 2: 6075, 3: 1, 4: {1: <64-bit id>, 2/3: fixed32}}` is identical in box and empty state and absent from the template; v148 changes 2 -> 6076 and the id's first byte in the empty state only (script `tools/make_comments_box_assets.py`). Risk: if the client validates this header against something, the empty state itself may stop drawing. Remaining shared things: the two fixed32 values in the header, the template's node ids/slot table, and the structure itself. Fallback idea: send the empty state as a native message instead of an element. versionCode 118 / 0.5.110.

### v147 (source v77): empty state element identifiers made unique (`YoutubeLocalProxy-v147.apk`, built, NOT device-tested)
- v146 still failed after: empty comments panel opened, closed, scroll away and back. The grey element's tail holds two entity mutations (key `EgtWRHVrZVBaaTdTOCB9KAE%3D` = b64 of 12 0b <videoId VDukePZi7S8> 20 7d 28 01, type 3; theme `theme|...`) and a template entity {name|hash, decimal string `1797111150785374152`}. Box and grey had the same key and decimal; the template store is likely keyed by one of them (inference).
- `tools/make_comments_box_assets.py` rewrites both in the grey element only (video id letter V -> X in the key, decimal ...152 -> ...153). Box assets byte-identical to v143. If it still happens: the header ids {1: 13, 2: 6075} (element field 5) are the last identifiers shared; change 6075 in the grey element next. versionCode 117 / 0.5.109.

### v146 (source v76): empty state template ids separated (`YoutubeLocalProxy-v146.apk`, built, NOT device-tested)
- v145 symptom: box correct on first bind, stacked/centred after scrolling away and back. Inference: first bind uses the template in the answer, a re-bind resolves component ids (`id.ui.comment_zero_state`, `id.ui.comment_zero_state_secondary_text`, found only in the templates) through a registry shared with the empty-state template.
- The empty state template now has `id.ui.comment_zero_stat2*` (same length, `tools/make_comments_box_assets.py`). Box assets byte-identical to v143. If it still happens, other shared ids/headers remain (element header {1: 13, 2: 6075}); force-stop the client after installing. versionCode 116 / 0.5.108.

### v145 (source v75): empty state separated from the comments box (`YoutubeLocalProxy-v145.apk`, built, NOT device-tested)
- v144 broke the container (85749: centred, count below). Only `zero_state_grey*.bin` had changed, so the client must share template state between elements with the same base name `comment_zero_state.eml-fe` (inference: v143 showed the empty state in the box's row layout, v144 the box in the empty state's column layout; the loser looks like whichever template the client registered first or with the higher hash).
- Now the empty state has base name `comment_zero_stat2.eml-fe` + hash `eda2fd6389653c71` (script `tools/make_comments_box_assets.py`); the comments box assets are unchanged. The template still has node ids `id.ui.comment_zero_state` / `..._secondary_text` shared with the box template; if the two still interact, rename those (template only; not found in the element).
- Install note: the client may keep the wrong template in memory; force-stop it once after installing. Unverified on a device. versionCode 115 / 0.5.107.

### v144 (source v74): "No comments yet" layout (`YoutubeLocalProxy-v144.apk`, built, NOT device-tested)
- Screenshots 85744 (wrong: row, left) / 85745 (target: stacked, centred). Template offset 218 = 3 (column) was already in the grey template, so the likely cause is the client's name-keyed cache holding an older trial under `...3739`. Inference only; the client was not inspected.
- Changed only `zero_state_grey*.bin`: new template name `eda2fd6389653c71`, new theme `theme|6bb7a6b847edc9e1` (via the script). Comments box assets verified byte-identical before/after. RULE as before: change the name whenever the bytes change.
- Unverified: on a device. If it still draws a row, the cache theory is wrong and the template itself (218 = 3 / 232 = 4) needs decoding against 17.03.38. versionCode 114 / 0.5.106.

### v143 (source v73): Recent cards show the duration, not LIVE (`YoutubeLocalProxy-v143.apk`, built, NOT device-tested)
- Screenshot 85743 (17.03.38): all Recent cards showed LIVE. Cause (inferred from the proxy code, client dex not read for this): the card's thumbnailOverlayTimeStatusRenderer (115279480) was {2: style 1, 4: text}; the working `VideoWithContextRenderer.Overlays.TimeStatus` is {1: text} with field 2 non-zero = live.
- `VideoCardProto.setDurationAsText(true)` (set in `YoutubeiResponses.recentCards` when `AppVersion.atLeast(17, 0)`) writes {1: text} only. Older clients keep the 15.33.34 layout, untested either way.
- Unverified: on a device. If it still shows LIVE or no badge, read the 17.03.38 time status message (`Lagir` -> videoCard overlay list, field 12) in the dex. Also open: live streams in History would now show their text-less badge; no LIVE style is sent. versionCode 113 / 0.5.105.

### v142 (source v72): watch-page chips start below the comments box (`YoutubeLocalProxy-v142.apk`, built, NOT device-tested)
- Bug: chips showed while the comments container was visible. Chosen fix: server only, no client patch (the client's pin-on-scroll code was not read).
- `YoutubeiResponses` watch page, 15.33+ with related chips: the first 2 related videos (`CHIP_LEAD_VIDEOS`) go in a `relatedSection` before the chip shelf; the shelf holds the rest. With 2 or fewer related videos the old layout is kept.
- Unverified: on a device. The chips are not pinned; they appear at their natural position, after 2 cards. A chip tap / "All" replaces only the shelf list, so the 2 lead videos stay above. Built with tools/build_nogradle.sh (aapt2, javac, d8, apksigner with debug.keystore; no Gradle run).
- Open: if real pin-on-scroll is wanted, read the 15.33+ client dex (`Lota`, `Lndg`, `Lgsh`, `Lgsf`). versionCode 112 / 0.5.104.

### v135 (source v65): comments row no longer uses the channel avatar (`YoutubeLocalProxy-v135.apk`, built, NOT device-tested)
- The user does NOT want the channel row's picture there (v131/v134 misread it). Preview = the shown commenter's avatar; "Add a comment..." = the account picture. Full size, as v134. The one-line rule stays.
- versionCode 105 / 0.5.97. Build: `bash tools/build_nogradle.sh` (output v135).

### v134 (source v64): comments row uses the channel picture; one-line comments only (`YoutubeLocalProxy-v134.apk`, built, NOT device-tested)
- The avatar is the channel row's (`page.ownerAvatar`, else `video.channelAvatar`) on every video, also beside another person's comment text (user's request).
- Preview text = first loaded comment with no line break and `previewWidth` <= 40 (`oneLineComment`); none: "Add a comment...". The width is an estimate (the proxy cannot measure text), so a comment near the limit may still wrap or a fitting one be skipped.
- Avatar/text spacing left as is (user: ignore for now).
- versionCode 104 / 0.5.96. Build: `bash tools/build_nogradle.sh` (output v134).

### v133 (source v63): comments avatar back at the far left (`YoutubeLocalProxy-v133.apk`, built, NOT device-tested)
- Screenshot 85723: v132's right-aligned inset moved the avatar. The inset is removed (v131/v132 entries about it no longer apply): the avatar fills the app's slot again (left edge as the channel row, gap to the text small), still the sharp 192 px copy (`sharpUrl`).
- So it is larger than the channel row's avatar (139 vs 111 px on 85718). Same size + same left edge + tight gap needs a client patch.
- 85723 confirms the light grey title and one-line preview colour work on the device.
- versionCode 103 / 0.5.95. Build: `bash tools/build_nogradle.sh` (output v133).

### v132 (source v62): light grey comments text, avatar next to the text (`YoutubeLocalProxy-v132.apk`, built, NOT device-tested)
- New setting `comments_light_text` (Layout, default ON): title uses `comments_box_light.bin` (E1E1E1, built by `tools/make_comments_box_assets.py`), preview run colour E1E1E1. It no longer follows `dark_theme`. Light theme users must turn it off.
- Unverified: that the client honours the run colour in the one-line row (never confirmed).
- Inset avatar is now against the RIGHT of its slot (`.inset2.png`): the gap matches the channel row, but the avatar's left edge is about 28 px right of the channel avatar's. The text position is the client's.
- versionCode 102 / 0.5.94. Build: `bash tools/build_nogradle.sh` (output v132).

### v131 (source v61): comments row avatar matches the channel row (`YoutubeLocalProxy-v131.apk`, built, NOT device-tested)
- Screenshot 85718: comments avatar 139 px and blurry, channel avatar 111 px.
- The one-line row (`previewBox`) now serves `/proxy/avatar/<source>.inset.png`: 192 px, circle shrunk to 111/139, left aligned. "Add a comment..." on the account's own video uses `page.ownerAvatar`; other videos keep the account picture.
- Not changed: the two-line `previewThread` row and pre-15.33 boxes. The text does not move, so the gap after the circle is wider than in the channel row.
- The ratio comes from one screenshot (one screen density). Unverified on device.
- versionCode 101 / 0.5.93. Build: `bash tools/build_nogradle.sh` (output v131).

### v130 (source v60): reachable from this device only (`YoutubeLocalProxy-v130.apk`, built, NOT device-tested)
- `ProxyServer` binds 127.0.0.1 (HTTP and HTTPS). Use from another device over the LAN no longer works (README updated). This closes the "listens on all interfaces" note under v129.
- A client must use 127.0.0.1 or a name resolving to it; `::1` is not listened on.
- Other apps on the same device can still connect.
- versionCode 100 / 0.5.92. Build: `bash tools/build_nogradle.sh` (output v130).

### v129 (source v59): own private videos, second attempt (`YoutubeLocalProxy-v129.apk`, built, NOT device-tested, never run against YouTube)
- The first attempt (see "Own private videos" below) asked only signed WEB/MWEB. Now `PlayerLookup.fetchPlaybackPlayer` asks a signed TV client first (`SIGNED_TV_PROFILE`, TVHTML5 5.20260707, values from yt-dlp 2026.12.12 `tv_downgraded`), then signed WEB. `InnertubeEndpoint.post` signs TVHTML5 only when the version starts "5.".
- TV links and ciphers are solved with `player_ias_tcl` and its own signature timestamp (`tvSignatureTimestamp`, `NDecoder` accepts hash + path). The solver needs Android 6+.
- `YouTubeAuth.sign` sends `X-Goog-PageId` for a second (brand) channel. This changes EVERY signed request on such a channel (likes, comments, feeds), not only playback. Channel switcher also reads `datasyncIdToken.datasyncIdToken` (spelling from memory, unverified).
- Player cache keys carry a hash of the DATASYNC_ID, so one channel's refusal is not reused for another.
- Videos YouTube marks `isPrivate` are offered as 360p only, are not looked up on Invidious (except a mux request made before any player lookup) and their metadata is not cached.
- Open: 720p/1080p and background audio for private videos; whether lists show private uploads; if YouTube answers TV with "The page needs to be reloaded" (yt-dlp issue 17389) only the WEB attempt remains.
- Debug: `adb logcat -s PlayerLookup NDecoder VideoRedirect`.
- Not changed, but note: `ProxyServer` listens on all interfaces, so other devices on the network can reach the signed-in proxy.
- versionCode 99 / 0.5.91. Build: `bash tools/build_nogradle.sh` (output v129).

### v128 (source v58): comments count back, light grey preview on the dark theme (`YoutubeLocalProxy-v128.apk`, built, NOT device-tested)
- Screenshot 85701 (dark): title read \"Comments\" with no count although comments exist, and the preview text was dark grey.
- Count: `InnertubeEndpoint.commentsCount` only used the count read from the comment pages (`LoadedComments.count`, set once from the first continuation answer, \"\" when that answer has no header). It now falls back to the count the watch page's `commentsEntryPointHeaderRenderer` carries (`page.commentCount`), kept per video id in `PAGE_COMMENT_COUNT` (LRU of 64). A zero is still hidden (`hideZero`). Unverified that the watch answer carries the count for every video; if both are empty the title still has no count.
- Preview colour: the single-line row (`previewBox`, text run field 8) and the two-line row (`previewThread`) send 0xFFE1E1E1 when Settings > \"Dark theme icon colors\" (`dark_theme`) is on; otherwise no colour, as v51 (the app's theme colour, readable on light). The request carries no theme, so the setting is the switch. If the user has that setting off, the preview stays the app's grey.
- Unverified: that the client honours the run colour in the one-line row (v98 sent the same colour for the old row; it was never confirmed).
- versionCode 98 / 0.5.90. Build: `bash tools/build_nogradle.sh` (output v128).

### v127 (source v57): Recent carousel above the old History row (`YoutubeLocalProxy-v127.apk`, built, NOT device-tested)
- Screenshots 85687 (target), 85696, 85699 (v127 first build, 17.03.38): title \"Recent\" and the divider drew, the cards did not. User: remove the History VIEW row, restore the old History, fix Recent.
- History: `historyOwnerRow` (v126 slimOwner + VIEW) is deleted. History is the icon row in the links group again (History / My videos / Purchases / Watch later) on every version, as before v125.
- Recent, 17.01+ (`YoutubeiResponses.recentSection`): itemSectionRenderer { 1: IcsContents{88962895: carousel of videoCards}, 5: title header, 9: \"library-recent\" }. Read from the 17.03.38 dex (YouTube_Vanced.apk): `Lahok` (section entry union) field 88962895 = `Lagip`, whose field 1 is a list of `Lagir`; `Lagir` is the union that holds videoCardRenderer (120168182). The first build used 51431404 (`Lagiu`, horizontalListRenderer), whose items union `Lagiv` has NO videoCard, so only the title drew. Identifier field 9 = `Lahoh.i`; `Lirc` makes the Recent controller (`Liqt`/`Lipr`) for \"library-recent\". Older than 17.01: bare shelfRenderer as before. `VideoListProto.IcsContents.setHorizontalList` now writes 88962895 in this message (the shelf's own 51431404 is unchanged).
- Only for accounts with watched videos (watchHistory empty: no section). Divider: the item section's own separator (it drew in the first build).
- Unverified: that the cards draw (Lagip's other fields, e.g. 2/3/4, were not read), the card size, and that the \"library-recent\" controller does not replace our cards with the client's own history.
- versionCode 97 / 0.5.89. Build: `bash tools/build_nogradle.sh` (output v127; unpack usedtools.zip to /home/claude/tools, `android-13` = build-tools 33.0.2, `aar/` = unzipped conscrypt aar).

### v126 (source v56): History row at the far left, two lines, blue VIEW (`YoutubeLocalProxy-v126.apk`, built, NOT device-tested)
- Screenshot 85680. 17.01+ History is now a slimOwnerRenderer in a slimVideoMetadataSection on the browse page (historyOwnerRow); VIEW is its subscribe button.
- Unverified, all of it: that a browse list draws this section (if not, the row is missing; go back to v125), the button label and colour, what tapping VIEW does (the action is a browse of FEhistory; the client may also show a subscribe toast or an unsubscribe prompt).
- versionCode 96 / 0.5.88.

### v125 (source v55): History block at the top of the Library, 17.01+ (`YoutubeLocalProxy-v125.apk`, built, NOT device-tested)
- Screenshot 85670. Signed in: History row first (subtitle "This list has no videos." when empty), then the watched videos without the "Recent" title; no second History row below.
- Open: the right-hand VIEW button. compactLinkRenderer has no slot for it; needs the header renderer read from a 17.x APK.
- Unverified: that the carousel draws without a header. A failed history fetch also shows the empty line. versionCode 95 / 0.5.87.

### v124 (source v54): one close button on the Description header (`YoutubeLocalProxy-v124.apk`, built, NOT device-tested)
- Screenshot 85676: two X. The proxy's close button is now sent only below 16 (was: all but 16).
- Assumes every client from 16 up draws its own. versionCode 94 / 0.5.86.

### v123 (source v53): no "0 Comments"; "No comments yet" readable on light theme (`YoutubeLocalProxy-v123.apk`, built, NOT device-tested)
- A zero count is no longer sent (InnertubeEndpoint.hideZero): panel header, comments box, Shorts button.
- Empty state now uses zero_state_grey*.bin (made by tools/make_comments_box_assets.py): grey 858585.
- versionCode 93 / 0.5.85. Counts are cached up to 15 minutes, as before.

### v122 (source v52): "Comments" title near-white on light theme (`YoutubeLocalProxy-v122.apk`, built, NOT device-tested)
- versionCode 92 / 0.5.84. Built with tools/build_nogradle.sh (JDK 21, build-tools 33.0.2).
- v51 changed only the inline colours (tag 0x18). The element's own theme colour table (tag 0x10) still had F1F1F1 / AAAAAA.
- Both are now 858585; new theme name ...bf44 and template hash ...373a (tools/make_comments_box_assets.py).
- Unverified: that the client takes the title colour from this table (inferred from the v51 asset and the screenshot).
- The grey is fixed; it does not invert with the theme. zero_state.bin still has F1F1F1 text.

### Source v51: comments box readable on light theme (source only, APK NOT built, NOT device-tested)
- Screenshot 85561 (light): "Comments" (element colour F1F1F1) and the preview (run colour FFFFFFFF) were invisible.
- Preview row (one and two line) and "Comments are disabled" send no text colour now: the app's theme colour applies.
- Title element: title and count are grey 858585 (tools/make_comments_box_assets.py, new template hash ...373b); the element gets no theme colour.
- Not changed: zero_state.bin (videos with no comments) still has F1F1F1 text.

### v103 (source v32): post overflow menu at the top right (2026-12-22; `YoutubeLocalProxy-v103.apk`, NOT device-tested)
- v102 device screenshot 85495: name/time moved above the text, but the menu stayed bottom right (v102 assumed the layout alone would move it).
- 14+: `communityPost` also sends commentRenderer field 53 = {1: 6}. Read from 17.03.38 (`Lrav.d/o/lG`, schema of `Lafbk`/`Lafbn`). This style also inflates `action_toolbar_with_labels` (kept hidden without legacy data) and skips `Lrav.n` (creator heart binding). Other versions not checked.
- versionCode 73 / 0.5.65.

### v102 (source v31): community posts show name above the text (2026-12-22; `YoutubeLocalProxy-v102.apk`, NOT device-tested)
- 14+: `communityPost` sends commentRenderer field 59 = {1: 5} (`comment_infoline_above`). Checked in 17.03.38 (`Lrav`: 5 -> infoline_above, 1 -> backstage_post, absent -> infoline_below). 14.x not checked (no APK).
- Differs from the target: name and time share one line, text is beside the avatar, no share arrow. `comment_share_button` exists only in `backstage_post`'s toolbar and no 17.03.38 code references it, so an arrow or an exact layout needs a client patch.
- versionCode 72 / 0.5.64.

### Source zip naming restarts at v30 (2026-12-22; same code as v101, APK/versionCode unchanged)
- Only the source zip's name uses this numbering (v101 source = v30). No client patching.
- One-line centring, from the 17.03.38 layouts: avatar 40dp, text top = avatar top; ~12dp push wanted. "Above" layout (field 59) always adds ~18dp (timestamp TextView stays visible, 14dp + 4dp). Pinned badge adds 6dp but draws the pin image. Text runs carry no size field. Keeping v100's placement (~6dp low).

### v101: preview cut to about two lines (2026-12-22; `YoutubeLocalProxy-v101.apk`, NOT device-tested)
- Row text capped at 90 code points, cut at a word (was 110, gave three lines).
- Open: screenshot 85486 shows the v100 one-line text ~21 px below the avatar's middle (wanted: middle). The blank info line's height is the client's; reading the 17.03.38 comment layouts needs the APK.

### v100: centre one-line preview (2026-12-22; `YoutubeLocalProxy-v100.apk`, NOT device-tested)
- Screenshot 85482: one-line comment sat at the top of the avatar. Comments of <= 48 code points now send field 59 = 5 + a blank field 5 line above the text. Longer ones unchanged. Unverified: the client's blank line height (and that it draws nothing else there).

### v99: the comment row is the only 15.33+ comments box (2026-12-22; `YoutubeLocalProxy-v99.apk`, NOT device-tested)
- User picked v98 as the closest so far (not fully accurate yet). Removed the v96 box, the carousel branch and both settings. Older than 15.33 unchanged. No comments loaded: same row with account picture + "Add a comment...".

### v98: grey text, tighter title (2026-12-22; `YoutubeLocalProxy-v98.apk`, NOT device-tested)
- v97 row draws on device (screenshot 85480: avatar + 3 wrapped lines). Wanted: text almost-white grey, row higher (85387).
- Text run colour 0xFFE1E1E1 (unverified the comment view honours it). Title is now the comments_box.bin element in its own slimVideoMetadataSection (threadRowTitle), not a comments_header section header.

### v97: preview as a native comment row (2026-12-22; `YoutubeLocalProxy-v97.apk`, NOT device-tested)
- 15.33+: comments_header title/count + one commentThreadRenderer (avatar, text capped at 110, tap = field 32 openPanel).
- Setting `comments_thread_row` (default on); off = v96 box. The carousel trial still takes priority.
- Unverified: whether the client hides the empty author line and toolbar, wrapping, tap. An 2026-12-01 attempt at a minimal row was noted as drawing author/time and replies UI.

### v96: white comment preview (2026-12-22; `YoutubeLocalProxy-v96.apk`, NOT device-tested)
- Screenshot 85038 (target): title + count ~14 sp, preview white and smaller (~12 sp), avatar left, two lines.
- Done: the preview run in `commentsContainer` (owner-row name slot) is white (0xFFFFFFFF), was grey 717171. The count in the heading (non-element path) stays grey.
- Checked, no change needed: `comments_box.bin` is the 92% table made by `tools/make_comments_box_assets.py`: every sans style is 14.5 sp (20/24/16 -> 18.5/22/14.5), so title + count already match ~14 sp. A first attempt to scale the style table again (x14/16) was removed.
- Findings from the 17.03.38 client (YouTube_Vanced.apk): the Elements engine is native (`libelements.so`); `Lamxb`/`Lamxw` (attributed string and runs) are FlatBuffers wrappers, not protobuf-lite (so `pbinfo` cannot give their wire numbers); each run has a float size in sp (`Lamxw.aw()`, applied in `Lnev.c` as AbsoluteSizeSpan x scaledDensity). Server-sent sizes: the element data style table `267389848.1.2` (entries keyed by style id: 1 font name, 2 size float32, 3 colour, 4 family, 5 weight, 7 line height) - proven earlier on a device by the scaled-text settings.
- NOT done: preview size. The preview is the slim owner row's name slot (Subhead 16 sp from the layout); no server field changes it. Options: client patch `slim_owner_autotagging` title appearance (owner field 18 = 2; touches only that layout), or move the preview into an element (no avatar).
- versionCode 66 / 0.5.58.

### v95: longer comment preview (2026-12-22; `YoutubeLocalProxy-v95.apk`, NOT device-tested)
- `YoutubeiResponses.COMMENT_PREVIEW_MAX_CODE_POINTS` 44 -> 78 so the collapsed preview no longer cuts off halfway across the screen. Word-boundary cut-off (at least half the limit) unchanged.
- Not done: preview text colour and vertical centering (named in the request, no details given). Carousel trial status unchanged (see v94). versionCode 65 / 0.5.57.

### v94: carousel keeps the captured entity key (2026-12-22; `YoutubeLocalProxy-v94.apk`, NOT device-tested) - READ THIS FIRST
- v93 (zero-state-shaped wrapper) did not help: the container was still hidden. The wrapper change is reverted (`rewrapLikeZeroState` removed).
- New guess: element field 6 (`metadata-carousel-index-entity-<id>`) and field 24 (`EgtqTlFYQUM5SVZSdyD8AygB`, base64 of the captured video id) key records in `comments_templates.bin` (777.1 record `3 {508 {2: video_metadata_carousel_collection}}`). v92/v93 rewrote field 6 to the current video id and left 24 and the records on the captured id. v94 leaves field 6 as captured too.
- If still hidden: the likely missing piece is entity data sent by the real server (entityBatchUpdate under frameworkUpdates, key = field 6), not in any asset; or 17.03.38 does not run 21.04 templates. Next step needs a device log of the watch page (logcat) or a decrypted capture of a client that draws this layout.
- versionCode 64 / 0.5.56. Build as before.

### v93: carousel element rewrapped (2026-12-22; `YoutubeLocalProxy-v93.apk`, NOT device-tested) - READ THIS FIRST
- Report: with "Comments box: carousel (trial)" on, v92 removed the whole comments container (same as the 17 December trial).
- Checked: `comments_templates.bin` does contain `video_metadata_carousel.eml-fe|1e1303693905182c` and the carousel_content template, so a missing template is not the cause.
- Change (`YoutubeiResponses.carouselElement` -> `rewrapLikeZeroState`): the captured carousel keeps its content in 172660663.1; the zero-state element (the one layout known to draw on 16.40) keeps it in 172660663.3.1 behind an empty 172660663.1 {160982084}. The carousel element is now moved into that shape. A guess at the cause, unverified.
- Other open causes: 17.03.38 may not run 21.04 templates; the element may need entity data (`metadata-carousel-index-entity-<id>`) that is not sent; header `5 {1: 357, 2: 6075}` ids (zero state uses 13) may need to match the template pool.
- If it still hides the box: need a device log from 17.03.38 or a decrypted capture of a client that draws the layout. Turning the setting off restores the usual box.
- Build: `bash tools/build_nogradle.sh` (now versionCode 63 / 0.5.55, output v93; needs tools unpacked to /home/claude/tools: build-tools android-13, android.jar, nanohttpd, aar/ = unzipped conscrypt aar). versionCode 63 / 0.5.55 also in app/build.gradle.

### v92: opt-in carousel comments box trial (2026-12-22; source only, APK NOT built, NOT device-tested) - READ THIS FIRST
- Target: screenshot 85388 (avatar beside a two-line comment; title and text smaller than the channel name). User chose proxy-only; test client 17.03.38.
- Settings > Watch > "Comments box: carousel (trial)", key `comments_carousel`, default OFF. 16.40+ and only when a top comment exists; otherwise the usual box.
- `YoutubeiResponses.carouselElement` fills `assets/comments_element.bin` (21.04 `video_metadata_carousel`): title, count, avatar, comment, author, index-entity key, tap = our open-panel endpoint. The answer carries `assets/comments_templates.bin` (carousel + carousel_content definitions) instead of the box templates.
- Removed the unused leftover helpers of the 17 December carousel (CAROUSEL_ITEM string, path(String,String), old replaceAt).
- Not done: text size and spacing are unchanged from the captured templates.
- Open: the 17 December trial hid the whole box. Causes not established: 17.03 may not run 21.04 templates, or the element may need entity data (`metadata-carousel-index-entity-<id>`) that is not sent. Captured tokens inside the element still name the captured video.
- Checked: element rewrite on the asset (offline); javac against android-23 shows no errors in the edited files (remaining errors: conscrypt, R and newer Notification API, absent here).
- versionCode 62 / 0.5.54.

### TODO: comments preview container (2026-12-22, screenshot 85388) - NOT DONE
Wanted on the watch page: keep the "Comments 1.2K" title, chevron and the comment text; show the preview as
avatar on the left, top-aligned with the text, and the comment wrapping to two lines. The container needs to be done.
- Current preview (`simpleboxRow`, commentSimpleboxRenderer 93764576) is a native one-line row, so the proxy
  cannot reliably give this layout with it.
- Likely proxy-side route: an element template like `comments_box.bin` that holds title, count, avatar and text.
  No captured template of this layout is in the assets. A client layout patch is the other route (not explored).
- Waiting for: a decrypted capture (pcap with TLS keys, or HAR) from an app that shows this layout: the
  `/youtubei/v1/next` request and response, taken after clearing app data so the element templates are sent.

## v86: Shorts chip on Subscriptions, Search and the watch page (2026-12-22; `YoutubeLocalProxy-v86.apk`, NOT device-tested)
- Subscriptions (15.33+ wide-card clients): chip row All / Shorts above the list (`YoutubeiResponses.EXTRA_CHIP_ROW`, read by the 8-arg `videoList`; `subscriptionsChipRow`). Shorts = browse params `vtpshorts` (`InnertubeEndpoint.SHORTS_BROWSE_PARAMS`); the handler keeps the feed videos of at most 60 s (`InnertubeEndpoint.onlyShorts`, `SHORTS_MAX_SECONDS`).
- Search (15.33+ wide-card clients, first page only): chip row All / Shorts as a list entry 90823135 (chipCloudRenderer) before the results (`AndroidSearchProto...SearchResultsContents.setChipCloud`, `SEARCH_CHIP_ROW`, `searchChipRow`). Chip tap = searchEndpoint (48687709) {1 query, 2 params}; Shorts params = base64 "vtshorts" (`SHORTS_SEARCH_PARAMS`), found by scanning the request body like the History search marker. Shorts search = results of `query + " #shorts"` filtered to <= 60 s, no channels/playlists; the continuation token carries the filter as query prefix `vtshorts:`. Cache keys have `_shorts` / `_chips`.
- Watch page (15.33+): the related chip header is now always drawn (it needed YouTube chips before) and has a Shorts chip last. Token `vtprc:shorts:<videoId>`; `next()` answers with that video's related list reduced to <= 60 s, else the recent Shorts. `relatedChipHeader(chips, videoId)`.
- Unverified: on a device. Open risks: (1) whether the search results list draws a chipCloud entry and sends the chip's searchEndpoint params as for History (the History marker route is the only precedent); (2) the 60 s limit hides Shorts of 1-3 min; (3) few Subscriptions videos may pass the filter; (4) the always-on related header changes the watch page layout on 15.33+ even without YouTube chips.
- versionCode 56 / 0.5.48.

### v85: default Home chips when YouTube gives none (2026-12-22; `YoutubeLocalProxy-v85.apk`, NOT device-tested)
- Request: instead of the test chip "No topics from YouTube", show YouTube's typical default chips.
- `YoutubeiResponses.homeChipCloud`: when `InnertubeEndpoint.homeChips()` is empty, after "All" it adds Music, Gaming, News, Sports, Live, Comedy, Entertainment (`DEFAULT_HOME_CHIPS`, labels through `tr`). Tap params = `vtpchip:cat:<Name>` (`InnertubeEndpoint.CATEGORY_CHIP`).
- `YoutubeiEndpoint` (Home chip tap): a token starting `cat:` loads `popular(gl, <Name>, 30)` (the category's popular videos, same source as the Explore categories) instead of a YouTube continuation; the chip row stays and that chip is selected (`ACTIVE_CHIP` = `cat:<Name>`).
- Not done: "Explore / New to you" and subscription-derived chips (the other chips in the request) - no data source for them without YouTube's own chips. Real YouTube chips still win when present.
- Unverified: on a device; that "Live"/"Sports" give sensible results as search terms in `popularVideos`.
- versionCode 55 / 0.5.47. Build: `bash tools/build_nogradle.sh`.

### v84: comments on a Short no longer close it (2026-12-22; `YoutubeLocalProxy-v84.apk`, NOT device-tested)
- Cause (device log 22_12-12-33-33_950.log + 17.03.38 dex): `ReelWatchActivity` runs its commands through `Lfoz` ("Command not supported when delegating to WWA"), which for a fixed set of command classes (`Ldwb.yn`, 343 classes) starts `WatchWhileActivity` with `Leek.d` = MAIN/LAUNCHER, flags 0x14000000 (NEW_TASK|CLEAR_TOP) and extra `navigation_endpoint`. CLEAR_TOP finishes the Shorts activity. The set contains `showEngagementPanelEndpoint` (138681778, what v76+ sent for Comments) and `shareEndpoint` (85383280) / `shareEntityEndpoint`.
- Fix (`YoutubeiResponses.reelCommentsCommand`): the Comments button (buttonRenderer field 19) now sends `showReelsCommentsOverlayCommand` (206635851) instead. Layout read from the dex info string and the handler `Lgjo`: oneof field 1 = `Lajst` (empty renderer container) carrying extension `sectionListRenderer` (49399797); the handler reads it and shows it in the in-Shorts comments overlay (`REEL_COMMENT_VIEW_TAG`). Contents = the same section list as before (comments header + comment threads).
- Unverified: on a device. The overlay may draw its own title/count header or ignore the section header; no comment paging; field 2 of the command (also `Lajst`) is unused.
- STILL OPEN: Share. `shareEndpoint` is in the delegate set, so Share still hands off to `WatchWhileActivity` and closes the Short. No in-Shorts share command found yet; a proxy-only fix may not exist (alternative: client patch, which is off limits for this work).
- versionCode 54 / 0.5.46. Built with `tools/build_nogradle.sh` (run with bash, not sh; script now sets versionCode 54 / 0.5.46 and output v84); apksigner v1-v3 verify ok, zipalign ok, 14 assets entries.

### v83: red Subscribe button on Shorts (2026-12-22; `YoutubeLocalProxy-v83.apk`, NOT device-tested)
- Cause (17.03.38 `Lgqw.h`): the Shorts button's background comes from renderer field 35 (`Lakia`); absent = `ReelPlayerSubscribeButtonTheme` (white 30%, grey).
- Fix (`YoutubeiResponses.addModernReelFields`): field 35 {1 {3: 53}} = `Treatment1B` (#CC0000) while not subscribed; subscribed stays grey. Includes v82 (tap to pause).
- Unverified: on a device; 16.x clients (numbers read from 17.03.38).

### v82: tap on a Short pauses instead of skipping (2026-12-22; `YoutubeLocalProxy-v82.apk`, NOT device-tested)
- Cause (17.03.38 dex): `grs.onTouchEvent` / `Lgqy.c`: a tap is previous/next video unless hot config `Lagix.u.i` is set AND the overlay style is 5/7/9/12 (we send 12) or `Lgrs.o`. The proxy sent an empty hot config.
- Fix (`YoutubeiEndpoint`): hot config = Lagix {210561608: {23: true}}, hot hash `shorts-tap-pause-1`, for major >= 16; in `/config` and appended as responseContext.globalConfigGroup (16: {1 cold, 3 hot, 4 hot hash, 5 cold hash}) to the `guide` and `reel/reel_item_watch` answers. Change the hash whenever the hot config changes.
- Unverified: on a device; that the client applies the config from these answers; field numbers on 16.x (read from 17.03.38 only). With TalkBack on, the client ignores the tap.
- The source received was labelled v81 but its docs and versionCode (51) stop at v77.

### v77: Shorts shelf on Home, 16.01+ (2026-12-21; `YoutubeLocalProxy-v77.apk`, NOT device-tested)
Screenshot 85030. Setting: Layout -> "Shorts shelf on Home" (`shorts_shelf`, default on).
- reelShelfRenderer (187049775, inferred from the 17.03.38 renderer union, anchored on buttonRenderer) in its own item section after the first video; items reelItemRenderer (158884182), style 11 (reel_item_shorts_style_video), with the video menu; icon 773, "beta".
- Videos: recentShorts (cached 30 min). Not added to filtered chip feeds. Home cache key has `_shelf`.
- Unverified on a device: the shelf field number and the card style. v76 changes are included and also still untested.

### v76: Shorts buttons on 16.01+ (2026-12-21; `YoutubeLocalProxy-v76.apk`, NOT device-tested)
Screenshot 85026 (v75); target 84932. Field numbers read from the 17.03.38 dex.
- Subscribe missing: wrong extension number (55027417; SubscribeButtonRendererOuterClass is 55419609). Still hidden by the client when already subscribed, and not sent for the own channel.
- Like/dislike greyed: likeButtonRenderer had no likesAllowed (13); also sends serviceEndpoints (15).
- Share did nothing: no endpoint; now ShareIntent in fields 7 and 9 (the tap reads 9).
- Comments did nothing: tap reads buttonRenderer field 19; now a showEngagementPanelEndpoint with 20 comments (one extra request per Short). Unverified that the Shorts player opens the panel; no comment paging there.
- "..." missing: overlay field 4 (menu: Save to playlist, Share) and field 6 (empty; the tap handler requires it).

### v75: Shorts 16.01+ layout style (2026-12-21; `YoutubeLocalProxy-v75.apk`, NOT device-tested)
- Screenshot 85023: v74 gave the old bottom bar (like/dislike/comments/share in a row). Cause: overlay field 12 (`Lajri.r`, layout style enum) was not sent; `Lgqw.o` then returns 10, and `Lgqw.D` (style 6/8/10/11) builds the bottom bar. `Lgqw.o` returns enum+1 (`Laddw.bz`), and style 12 is the one that takes the `reel_player_right_header` + `reel_right_dyn_bar` column branch in `Lgqw.f`/`Lgqw.r`. So field 12 = 11 is now sent on 16.01+. This replaces the "layout style not sent" note in v74.
- Comment count still shows the word "Comments" in the screenshot: the `commentsEntryPointHeaderRenderer` lookup found nothing for that Short (live streams may have none). Still open. versionCode 49 / 0.5.41.

### v74: Shorts screen on 16.01+ matches screenshot 84932 (2026-12-21; `YoutubeLocalProxy-v74.apk`, NOT device-tested)
- Request: "update youtube 16.00+ shorts page to match the image" (back arrow top left, camera top right, "..." on top of the right column, like with count, Dislike, comment count, Share, title, channel avatar + name + SUBSCRIBE, sound thumbnail bottom right). Proxy only; the client APK is untouched. The upload `YouTube_Vanced.apk` is 17.03.38; all field numbers below were read from its dex, NOT from a 16.x client.
- `YoutubeiResponses.reelOverlay` now branches on `AppVersion.hasShortsPivot()` (16.01+; 16.00 does not exist as a release, so this is the "16.00+" gate) into `addModernReelFields`. 15.x keeps the old fields 8/9 (comments/share) - on 16+ those are other renderers (`Lajri.n/o`), so they are no longer sent there.
- Overlay message = `Lajri` (classes.dex, protobuf-lite info decoded with `tools/pbinfo2.py`; binders `Lgqw.f/r/v`, `Lgzw.m`, `Lgyl.*`). What is sent now (16.01+):
  - 1 like (unchanged), 2 title, 3 header (title 1, date 2, channel 4, avatar 5; unchanged).
  - 11 `subscribeButtonRenderer` (ext 55027417 = 0x34da2d9) in a wrapper: the footer Subscribe button (`reel_footer_subscribe_button`, bound in `Lgqw.v` via `Lgzw.m`). Same message as the 15.x `SubContents`, built by `nextSubscribeButton(channelId, "", true)`; `plainLabels` = no red text colour (the Shorts button is a red box). Not sent for the signed-in account's own channel.
  - 13 comments `buttonRenderer` (text = comment count, icon COMMENT) - `Lgqw.k`. 19 share `buttonRenderer` (text "Share") - `Lgqw.j`.
  - 18 = 3: `Laddw.bB(3) == 4` makes the client draw the dislike button (label "Dislike" is the app's own string `reel_footer_dislike`; it reuses the like renderer).
  - 22 `pivotButtonRenderer` (ext 309756362 = 0x127681ca): field 1 = channel avatar thumbnail, field 3 tracking. The sound thumbnail at the bottom right.
  - 23 `{1: 1}`: `Laddw.bC(1) == 2` = style with the "..." menu (`reel_player_right_cell_menu_A`) on TOP of the column and the pivot button at the bottom, as in the screenshot. Absent = old style (pivot on top, menu at the bottom).
  - 25 `buttonRenderer` (empty apart from tracking): oneof case 25 = camera button (`reel_header_camera_button`). Case 32 would be the search button instead (`Lgqw.i` / `Lgqw.B`, `Lgqw.f` 0x018c: camera view if case 25 is set, else search view).
- `InnertubeEndpoint.WatchPage.commentCount`: read from `commentsEntryPointHeaderRenderer.commentCount` of the /next answer. If YouTube's answer has no such renderer the button shows the word "Comments" instead of the number.
- Unverified / open (all of it needs a device with a 16.x or 17.x client):
  - Whether a 16.01-16.x client reads the same field numbers; the style field 23 may not exist before 17.x (then it is ignored and the "..." stays at the bottom).
  - The camera button has no endpoint, the comments/share buttons have no action (as before), "..." has no menu content, the Subscribe tap is not wired to the proxy (the renderer carries the same actions as the 15.x one).
  - Pivot oneof 7 (icon type) is not sent, so the small waveform badge over the sound thumbnail may be missing. Layout style `Lajri.r` (field 12) is not sent (default footer `reel_player_dyn_footer_vert`).
  - The comment count lookup against YouTube's real /next answer for a Short.
- Build: `tools/build_nogradle.sh` (version 48 / 0.5.40, output `YoutubeLocalProxy-v74.apk`; paths in the script are /home/claude/tools and /home/claude/src). New helper `tools/pbinfo2.py` decodes the protobuf-lite message info of a class in a dex (`python3 pbinfo2.py classesN.dex 'Lajri;'`).

### v73: answer upload/create (2026-12-21; `YoutubeLocalProxy-v73.apk`, NOT device-tested)
- v72 log 21_12-20-36-51: Scotty upload works; `upload/create` unanswered gave "CreateDraftVideoTask UploadFeedbackItem not populated". Now answered (`createDraftAnswer`) with a placeholder video id. Still nothing sent to YouTube.
- Next: whatever `upload/*` or metadata request follows (title and privacy are not in upload/create). versionCode 47 / 0.5.39.


### v72: upload stage 1 fix (2026-12-21; `YoutubeLocalProxy-v72.apk`, NOT device-tested)
- v71 log 21_12-20-34-47: the file (779163 bytes) arrived, the app kept querying and never sent `upload/createvideo`. Likely cause: the Scotty start reply lacked `X-Goog-Upload-Header-Scotty-Resource-Id` (read by `Laqye`). Now sent.
- Uploads are kept for a day. Client APK is unchanged from v71. versionCode 46 / 0.5.38.


### v71: video upload, stage 1 (2026-12-21; `YoutubeLocalProxy-v71.apk` + `YouTube_Vanced_upload.apk`, NOT device-tested)
- Client 15.33.34: Scotty URL (class `Ladrz`) changed to `http://localhost:8080/upload/youtubei`. Upload error 33 = SCOTTY_ERROR_RESPONSE_CODE (the fake token sent to Google).
- `UploadEndpoint` receives the file into the app's external files dir `uploads/`. Nothing reaches YouTube.
- `upload/*` youtubei requests are logged as hex under tag `Upload`.
- Next: answer `upload/createvideo` (request Lbaja: 1 context, 2 resource id, 3 frontendUploadId, 6 metadata), find title/privacy in the logs, then upload with the saved web session. versionCode 45 / 0.5.37.


### v70: Library icons sometimes black (2026-12-21; `YoutubeLocalProxy-v70.apk`, NOT device-tested)
- `tintIcon` now sets compactLinkRenderer field 17 on all versions, not only 16.01+. Cause is inferred from the earlier 16.40 finding; the user's client version for screenshot 85005 is unknown and 15.x handling of field 17 is unchecked.
- Noticed, not changed: the Downloads row subtitle is the fixed text "4 videos". versionCode 44 / 0.5.36.


### v69: edge-to-edge search cards, 15.33+ (2026-12-21; `YoutubeLocalProxy-v69.apk`, NOT device-tested)
- Search video and playlist cards now send videoWithContextRenderer field 26 = 5, as Home does. 14.38-15.32 keep the inset layout (no full-bleed selector there). versionCode 43 / 0.5.35.


### v68: search playlist cards match the video cards, 14.38+ (2026-12-21; `YoutubeLocalProxy-v68.apk`, NOT device-tested)
- Search playlists are sent as the wide video card (`widePlaylistCard`), field 7 = browse VL<id>. The count/icon side panel is painted into the image by the new `PlaylistThumbEndpoint` (`/proxy/playlist_thumb`).
- Older than 14.38 keeps `playlistRenderer`. Channel/Library playlist rows are unchanged.
- Open: card look and tap on a device; no 3-dot menu on these cards. versionCode 42 / 0.5.34.


### v59: + did nothing (2026-12-21; `YoutubeLocalProxy-v59.apk`, NOT device-tested)

### v66: watch-page related chips (2026-12-21; `YoutubeLocalProxy-v66.apk`, NOT device-tested)
- 15.33+, when YouTube gives chips: related list is a shelf (header field 36 = relatedChipCloudRenderer 188360221, content 57988071) so the app's own chip bar is used. Chip tap = relatedChipCommand 189079648; new list answered as continuationContents 196516197. Read from the dex (`Lota`, `Lndg`, `Lgsh`, `Lgsf`).
- Open: whether the bar draws and sticks, the reload answer, avatar/layout changes from the shelf. versionCode 40 / 0.5.32.


### v65: chips are part of the list, not the header (2026-12-21; `YoutubeLocalProxy-v65.apk`, NOT device-tested)
- Home and Explore/Trending (15.33+) send section entry 90823135 (chipCloudRenderer; 1 = chips, 5 = single row) first in the list. Read from the 15.33.34 dex: `Lbfcm.aq`, `Laeah.a`, `Lmdr`, `Lmta`. Nothing is sent in header field 6 any more. versionCode 39 / 0.5.31.


### v64: Explore categories as text chips (2026-12-21; `YoutubeLocalProxy-v64.apk`, NOT device-tested)
- 15.33+: Explore/Trending send All / Music / Gaming / News / Movies in section header field 6 instead of the round-icon subMenu bar. Older apps unchanged. versionCode 38 / 0.5.30.


### v63: Home chip bar header unwrapped (2026-12-21; `YoutubeLocalProxy-v63.apk`, NOT device-tested)
- 15.33.34 dex (`Lmho;->b(Laeag;)`): only FEsubscriptions reads the header through 256220752; Home needs `feedFilterChipBarRenderer` 213380311 directly in field 6.
- Home cache keys renamed so old answers are not reused. versionCode 37 / 0.5.29.


### v62: chip bar test build (2026-12-21; `YoutubeLocalProxy-v62.apk`, NOT device-tested)
- v61 user screenshot: no bar at all. The bar is now sent even with zero chips ("All" + "No topics from YouTube").
- No bar on device = the app is rejecting the v61 structure (field 6 path) or not receiving it. Placeholder chip = YouTube's answer had no `chipCloudChipRenderer` with a continuation token. Remove the placeholder afterwards.
- versionCode 36 / 0.5.28.


### v61: personalised chips on Home, 15.33+ (2026-12-21; `YoutubeLocalProxy-v61.apk`, NOT device-tested)
- Chips are the ones in YouTube's own FEwhat_to_watch answer (`InnertubeEndpoint.rememberChips`), replacing the fixed list. No chips from YouTube = no bar.
- They are now sent in sectionListRenderer field 6 -> 256220752 -> field 2 -> 213380311 (read from the 15.33.34 dex, classes mho/mhr). Before, the bar went in field 5 (subMenu).
- A tap sends params `vtpchip:<continuation token>`; the proxy answers with that feed. Explore button and divider dropped.
- Unverified: whether the bar draws, whether a tap sends those params, whether the signed-in request returns chips. Chip feeds have no further pages.
- versionCode 35 / 0.5.27.


### v60: Community posts always have the like/dislike/comment row (2026-12-21; `YoutubeLocalProxy-v60.apk`, NOT device-tested)
- `communityPost` now always sends commentRenderer fields 10 and 28. Before, posts without vote tokens (signed out) got a text line "time · N likes · 0 dislikes · N comments".
- Signed out, the toggles carry no endpoint; what a tap does is unverified.
- Open: the text and picture placement under the header is the app's `backstage_post` layout, not changed (would need an APK patch).
- versionCode 34 / 0.5.26.

- v58 user report: the button still did nothing. Cause: pivotBarIconOnlyItemRenderer (17.03.38 `Lajbl`) takes its endpoint in field 3 (`e`); field 2 is a string. The proxy wrote it to field 2. Now field 3.
- If it still does nothing: check the guide was reloaded, and that the client counts as signed in (`Lfnc.lC` shows the sheet only then).
- versionCode 33 / 0.5.25.

### v58: + on the bottom bar opens the Create sheet on 16+ (2026-12-21; `YoutubeLocalProxy-v58.apk`, NOT device-tested)
- `hasCreationSheet()` is now 15.33 and up, so the pivot + (both renderers) and the header camera open `creationEntryEndpoint`. Layout read from the 17.03.38 dex (Lfnc, Linz): same as 15.33.
- 16+ items: Create a Short (shortsCreationEndpoint 307460408), Upload a video (uploadEndpoint 63555155), Go live (web link). 15.x list unchanged.
- Open: what each item does when tapped (empty endpoints); no "Beta" badge is sent. The `create_dest` setting is unused from 15.33.
- Build: versionCode 32 / 0.5.24.

### v57: overlay crash fixed (2026-12-21; `YoutubeLocalProxy-v57.apk`, NOT device-tested)
- grs.q NPE: overlay buttons (8, 9) need trackingParams = buttonRenderer field 13.

### v56: fuller Shorts overlay (2026-12-21; `YoutubeLocalProxy-v56.apk`, NOT device-tested)
- YoutubeiResponses.reelOverlay: like, header (title, date, channel, avatar), comments, share. No sound thumbnail (pivotButton); comments/share have no action. User: 16-17 should get a different layout later.

### v55: recent Shorts (2026-12-21; `YoutubeLocalProxy-v55.apk`, NOT device-tested)
- InnertubeEndpoint.recentShorts: this week, then this month; used by the swipe list, guide and FEshorts.

### v54: Shorts sequence (2026-12-21; `YoutubeLocalProxy-v54.apk`, NOT device-tested)
- Swiping needs reel_watch_sequence: endpoint fields 12=2, 13=params (item response 13 and guide). Entries = response field 2 {1 command} (read from the dex).

### v53: crash on tapping a Short (2026-12-21; `YoutubeLocalProxy-v53.apk`, NOT device-tested)
- NPE in ysf.<init>: reel playerResponse now carries playbackTracking (field 9).

### v52: Shorts swiping (2026-12-21; `YoutubeLocalProxy-v52.apk`, NOT device-tested)
- reel_item_watch response 5 = next, 6 = previous reelWatchEndpoint; no reel_watch_sequence.

### v51: reel/reel_item_watch answered (2026-12-21; `YoutubeLocalProxy-v51.apk`, NOT device-tested)
- Video plus title only. Response: Lagvy 3 {139970731 {2 title}}, 4 playerResponse, 7 status=1.
- Open: like/dislike (overlay 1), comments (8), share (9), channel row, reel/reel_watch_sequence (swiping).

### v50: comment preview beside the avatar (2026-12-21; `YoutubeLocalProxy-v50.apk`, built and signed, NOT device-tested) - READ THIS FIRST
- Screenshot 82865. The box's owner row now carries the top comment in its name field (grey) with that commenter's avatar, 15.33+. The old 15-17 "Add a comment..." override now applies only below 15.33.
- The client picks the name's font size. No chevron (not asked). versionCode 24 / 0.5.16.

### v49: element comments box from 15.33 (2026-12-21; `YoutubeLocalProxy-v49.apk`, built and signed, NOT device-tested) - READ THIS FIRST
- User: the comments box should apply to v15. Container and element gates lowered to 15.33 (was 16.19 / 16.40), so 16.19-16.39 get the element too. Below 15.33 unchanged.
- Risk: the element runtime drew zero_state on 15.33.34 (screenshot 84778), but this side-by-side template has not been seen there. versionCode 23 / 0.5.15.

### v48: "Up next" card needs its buttons (2026-12-21; `YoutubeLocalProxy-v48.apk`, built and signed, NOT device-tested) - READ THIS FIRST
- v47 did not show the card (user). 17.03.38 `Lxrd.y` stores the card only when BOTH fields 9 (cancel) and 10 (play) hold a button; v47 sent neither. Both are sent now (buttonRenderer with field 5 label).
- Further gates in `Lxrd.z`: WillAutonavInformer says autonav will happen (Autoplay on), unless card field 18 is set; player in state 2 or 3. If it still does not show, check these.
- versionCode 22 / 0.5.14.

### v47: "Up next" countdown card when a video ends (2026-12-21; `YoutubeLocalProxy-v47.apk`, built and signed, NOT device-tested) - READ THIS FIRST
- Screenshot 84888. playerOverlaysRenderer field 4 now carries playerOverlayAutoplayRenderer (92155347). Field numbers read from the 17.03.38 dex (binder of Lajfp). Buttons (fields 9, 10) are not sent; assumption: the layout draws Cancel / Play now itself. Check both buttons on the device.
- The card depends on the app's Autoplay switch being on. 16.x/17.x get no "Up next" shelf toggle from the proxy.
- versionCode 21 / 0.5.13.

### v46: signed-out Library folder (2026-12-21; `YoutubeLocalProxy-v46.apk`, built and signed, NOT device-tested) - READ THIS FIRST
- The hand-drawn folder is replaced by the client's own `ic_logged_out_library_light` (from 17.03.38), stored as `assets/library_folder.png`, served as `/proxy/icon/library_v2.png`. The bottom-bar Library icon is unchanged. versionCode 20 / 0.5.12.

### v45: transparent play triangle (2026-12-21; `YoutubeLocalProxy-v45.apk`, built and signed, NOT device-tested) - READ THIS FIRST
- Signed-out Subscriptions picture: the triangle is cut out (PorterDuff CLEAR) instead of white. Renamed to `subscriptions_v2.png` so the client does not reuse a cached picture. versionCode 19 / 0.5.11. The v44 notes on what the merge lost still apply.

### v44: signed-out header icon, Subscriptions and Library restored (2026-12-21; `YoutubeLocalProxy-v44.apk`, built and signed, NOT device-tested) - READ THIS FIRST
- The 2026-12-20 merge dropped the v3/v4/v5 changes (YoutubeiEndpoint and IconEndpoint came from the account-page v8 tree). Restored from the notes: guest header = search + ACCOUNT_CIRCLE button (239) opening the picker; signed out 13+, FEsubscriptions/FElibrary answer the zero states; `/proxy/icon/library.png`.
- STILL MISSING from the same merge, not restored: `SafeNet.java` (DoH fallback) and its call sites, `SelfTestEndpoint` (/proxy/selftest); check the v6 Explore colour tiles too. Audit other v1-v9 entries before relying on them.
- versionCode 18 / 0.5.10.

### v43: 17.x bell and one empty Notifications page (2026-12-21; `YoutubeLocalProxy-v43.apk`, built and signed, NOT device-tested) - READ THIS FIRST
- Header bell: 16.x AND later send icon 269 (outline); 17.03.38's icon table has the same mapping as 16.40.36 (264 = filled grey).
- Empty Notifications page: every version now gets the 15.x messageRenderer with the big bell. 17.03.38 has the renderer (Laiim) with fields 1, 2, 6, 7; drawing it was not tested.
- versionCode 17 / 0.5.9.

### v42: comments box is the element again (2026-12-21; `YoutubeLocalProxy-v42.apk`, built and signed, NOT device-tested) - READ THIS FIRST
- v41 drew the wrong container (owner-row header, small text). Screenshot 84847 is the former `elements5s92g1` box: 16.40+ now sends an element ("Comments" + grey count beside it) and an avatar-only owner row. 16.19-16.39 keep the v41 row; older versions are unchanged.
- The element code removed in v39 was not in the v41 source, so it was rebuilt from the notes below: `tools/make_comments_box_assets.py` generates `assets/comments_box.bin` and `comments_box_templates.bin` (rerun it after editing, and change the template hash).
- Text sizes follow v38 (all below 16 sp raised to 16, then 92%). v39/v40 reported a missing or small count with this box; check the count on the device first.
- versionCode 16 / 0.5.8.

### v41: comments box is now `titleAvatarTight` (2026-12-21; `YoutubeLocalProxy-v41.apk`, built and signed, NOT device-tested) - READ THIS FIRST
- v39/v40 used the wrong layout (`elements5s92g1`). The user's screenshot 84847 is the wanted box; 84863 showed v40 (count smaller and higher).
- 84847 is matched to the former `titleAvatarTight` style by text size, grey colour and spacing (inferred from the screenshot): one slim owner row, header line "Comments" + grey 717171 count, avatar below.
- 16.19+ always uses `commentsContainer()`; older versions keep the default comments_header preview. The Elements template code is removed.
- versionCode 15 / 0.5.7. The v39/v40 sections below about the box layout are history; the build notes in v39 still apply.

### v40: count missing in v39 (2026-12-21; `YoutubeLocalProxy-v40.apk`, built and signed, NOT device-tested) - READ THIS FIRST
- User: the counts went missing in v39. v39's box bytes came from the v38 code, which had never been tested on a device.
- Likely cause (unproven): v38's `sameSize()` raised every 10/12/14 sp style to 16 sp. Restored the v36 behaviour (only the grey 12 sp entry -> 14 sp). Known from v36: the count shows but is a bit smaller than the title.
- New template name (`BOX_TEMPLATE_VARIANT` 0x39). versionCode 14 / 0.5.6. Everything else is as in v39 below.

### v39: one comments box, no picker (2026-12-21; `YoutubeLocalProxy-v39.apk`, built and signed, NOT device-tested) - READ THIS FIRST
- Request: remove all comments box options from the proxy settings; the box is the former "Elements 92%: title with grey count beside it, avatar" (`elements5s92g1`).
- `SettingsActivity`: the "Comments box (16.02+)" radio group is gone. "Show comments under the video", the comment images box and the other Watch settings stay. A saved `comments_box_style` value is no longer read.
- `YoutubeiResponses`: on 16.40+ (`hasZeroState()`) `commentsEntryPoint` always returns `commentsContainer()` (zero-state element + tight avatar row), with `BOX_TEMPLATE_VARIANT` 0x38 (same as v38) and text scale 0.92. Older versions get the former default comments_header preview. All other styles and trials, and the helpers only they used, were removed. Sections below that describe them are history.
- Bump `BOX_TEMPLATE_VARIANT` whenever any byte of the template or zero_state.bin changes (the client caches templates by name). It replaces `TEMPLATE_REV`.
- versionCode 13 / 0.5.5.
- Build: `tools/build_nogradle.sh` was rewritten (aapt2 with `-A assets`, javac, d8, zipalign, apksigner); it expects android.jar, build-tools 33.0.2 (`android-13`), nanohttpd and the unpacked conscrypt aar (`aar/`) in `/home/claude/tools`, and the source in `/home/claude/src`. Gradle was not run.
- Open: nothing was run on a device. Whether the count's size/baseline is right since v38 is still unconfirmed.

### MERGE 2026-12-20: full source = account-page v8 + overlay v38 (`YoutubeLocalProxy-v142.apk`, built, NOT device-tested) - READ THIS FIRST
- The v32b, v36 and v38 overlays only held HANDOFF.md, SettingsActivity.java and YoutubeiResponses.java; v38 contains the v32b and v36 changes. Those three files from v38 were put over the account-page-v8 tree (all other files are v8's). `app/build.gradle` was set to versionCode 12 / versionName 0.5.4 (what the v38 notes say; the overlays did not ship build.gradle). PLS_READ.md has a new rule: always deliver the full source, never a patch or overlay.
- Check when building: that the merged tree compiles (not run here), and `unzip -l <apk> | grep assets/` (see the BUILD FIX note below).

### v38: count size, second attempt (2026-12-20; `YoutubeLocalProxy-count-beside-v38.apk`, NOT device-tested)
- "Nothing changed" after v37: the count's pixel width in 84838 (v34, grey style 12 -> 11 sp) and 84843 (v36, grey style 14 -> 13 sp) is identical (78 px), so the grey table entry 1 is NOT what the count is drawn with (its cap height, ~35 px at 1440 px, is ~14 sp at 92% = 13 sp: one of the 14 sp entries). `sameSize()` now sets EVERY text style entry smaller than 16 sp (10, 12, 14) to 16.0 in the g1 copy of zero_state.bin (the 16 sp title entry 12 and the larger ones stay); the element only shows the title and the count. TEMPLATE_REV 8, versionCode 12 / 0.5.4.
- Lesson: the style ids in the template (70 title, 72 count, 108 shared) do not map to table indexes; measure before assuming which entry a text uses. If the size still does not change, the size is NOT in this table for the count (look for the 0x3d / other floats, or the template's text-style slot).

### v37: count the same size as the title (2026-12-20; `YoutubeLocalProxy-count-beside-v37.apk`, NOT device-tested)
- Screenshot 84843 (v36, new name took effect): count beside the title, top-aligned, but smaller than the title and its baseline ~7 px above. Cause: the title uses the 16 sp text style (table entry 12 at zero_state.bin ~1661), not the 14 sp entry 0, so `sameSize` (grey 12 -> 14) left the count smaller. Now `sameSize` sets the grey style to 16.0 (byte 0x80), i.e. the title's size at every scale. `TEMPLATE_REV` 7 (new template name: data changed). versionCode 11 / 0.5.3 in the build manifest copy.
- Text style table (zero_state.bin, 14 entries): 0: 14 white, 1: 12 grey AAAAAA (the count/preview), 2: 14 white, 3: 14 medium, 4: 20, 5: 12, 6: 14 medium, 7: 14, 8: 12 medium, 9: 24, 10: 10, 11: 14, 12: 16 white (the title), 13: 20 medium. Same size + same top spacing (12 dp) should give the same baseline. Gap title -> count is 2 thin spaces (~21 px at 1440 px in v36; widen with a third `\u2009` in the `countBeside` text if wanted).

### v36: new template name for the beside-title layout (2026-12-20; `YoutubeLocalProxy-count-beside-v36.apk`, NOT device-tested)
- Screenshot (re-sent 84838): v35 looked exactly like the v34 trial although size, spacing and indent had changed. Cause (very likely): the client keeps templates/elements BY NAME, and v35 reused the v34 name (variant 11 -> "...b") with different contents. `renamed()` now writes two hash digits for variant >= 16; `g1` uses variant 0x30 + `TEMPLATE_REV` (6 -> "...36"). RULE: bump `TEMPLATE_REV` (or use a new variant) every time ANY byte of a template or of zero_state.bin changes for a style, even a one-byte spacing change. Also bumped versionCode 10 / versionName 0.5.2 in the build command (the repo's build files were not touched).
- Contents are exactly v35: same size for both texts (`sameSize`), count top spacing 12 dp (byte 1519), two thin spaces, root property 11 = 1.

### v35: count beside the title works (2026-12-20; `YoutubeLocalProxy-count-beside-v35.apk`, NOT device-tested)
- Screenshot 84838: trial `elements5s92g1` (template offset 218 = 1) puts the count (2nd text, grey) BESIDE "Comments". Root property 11 is the layout direction (1 = row). Problems seen: count ~5 dp too high (smaller font + top spacing 8 vs the title's 12) and a ~59 px gap.
- Fixes (only for `g1`, now the Settings entry "Elements 92%: title with grey count beside it, avatar"): the other trials (g0/2/4/5) are removed; `sameSize()` sets the grey style to the title's 14 sp (before the 92% scale) so both texts are the same size; the count node's top spacing (float at 1517, 8.0) -> 12.0 as the title's (byte 1519 = 0x40); indent = two thin spaces instead of em + thin space. Unverified: exact baseline alignment (same font size and top spacing should do it), gap (~30 px aimed), whether the row clips a long count (e.g. "10K" is fine).
- `elements5s92g` alone (count under the title, v33) is unchanged.

### v34: layout-file trials for "count next to the title" (2026-12-20; `YoutubeLocalProxy-layout-trials-v34.apk`, NOT device-tested)
- User: edit the layout file (`zero_state_templates.bin`) so the grey count (the element's 2nd text) sits beside "Comments". Findings from decoding it (partly inferred): the blob is header (name `comment_zero_state.eml-fe|eda2fd638965373e` + a slot->type table at ~60-120) + a list of component nodes; node B (component 168772996, offset ~190-250) is the root box with enum properties at offsets 218 (key 11, value 3) and 232 (key 12, value 4) and a float 1.0 (key 13); node C holds the three guarded cases: [case1: component 158796345 + box 200x200, slot 2 = enum key 23 = 2, unused], [case2 = text 1: ternary padding at floats 1053 (then) / 1066 (else)], [case3 = text 2 (grey), padding 8]. The `11{1=N ...}` nodes inside are an expression operator, not a container; the stacking direction was NOT found. Keys 11, 12 and 23 are the enum-typed properties (slot table), so one of them is probably the direction/justify/align. Trials 10 and 20 earlier (variants 2-4: 218=1, 232=1) are recorded only as "232=1 moved the text right".
- New styles `elements5s92g0/1/2/4/5` = `elements5s92g` (count in the element's 2nd text under the title) with offset 218 (3 by default) set to that digit; each has its own template name (variants 10, 11, 12, 13, 15 = a, b, c, d, f). Unverified; low odds. If one puts the count beside the title, hardcode it into the `g` style and drop the others; if none does, the count stays under the title (v33).
- `elements5s92g` alone is unchanged (v33).

### v33: count under the title (2026-12-20; `YoutubeLocalProxy-count-under-v33.apk`, NOT device-tested)
- Screenshot 84833: the `elements5s92c*` styles (second grey count element) never showed the count, not even the no-pull test: the comments box apparently draws only ONE element renderer (or ignores the second). Those entries are removed from Settings (the code path stays in `YoutubeiResponses`, unused). The empty second line of the title element is exactly the ~90 px gap between title and avatar (1053 is not the bottom spacing; changing it 16 -> 4 barely moved the avatar).
- New style `elements5s92g`: same layout as `elements5s92t`, but the element's second text (the grey style, 717171) holds the count (em space + thin space indent) so the count sits in that line under the title, in grey and separate. Not inline with the title: an element lays its two texts in a column, the title is one string in one colour, and a second element is not drawn. Unverified: the count's left alignment with the title (indent estimated from the 14/12 style sizes).
- Alternatives still in Settings: `titleAvatarTight` (14 sp header line, inline grey count) and the native 16 sp row (`titleAvatar`).

### v32: grey count, two separate options (2026-12-20; `YoutubeLocalProxy-count-options-v32.apk`, NOT device-tested)
- User: the count must be darker and separate from the title text (84753), as two separate options.
- Option 2 = existing `titleAvatarTight` (owner-row header line: 14 sp, grey 717171 count run, tight avatar), label "Small title (14 sp) + grey count + tight avatar (16.19+)"; gate lowered from 17.0 to 16.19 (unverified on 16.x: owner field 15 / sponsorship layout were only read in 17.03.38).
- Option 3 = styles `elements5s92c18/22/26` (trial): the title element (text 92%, `...t` layout) holds only "Comments"; the count is a SECOND element in the same slim section (child order: title, count, avatar). Count element = zero_state.bin with the near-white text colour (varint F1F1F1) replaced by 717171 (`greyed`), its own template copy (name digit a = variant 10) whose top spacing (float at 1066) is -18/-22/-26 dp so it is drawn over the title's line, text = blank space as wide as indent + "Comments" + gap (em/en/thin spaces from `textWidth`*0.56) + count. All of it unverified: whether the client accepts a negative spacing (if the count stays below the title, it does not), the vertical alignment (pull = line height + the title's 4 dp bottom space; try 18/22/26), the horizontal start of the count. Template spacing floats: 1066 = space above, 1053 = space below (inferred).

### v31c: tighter rows for the `...t` styles (2026-12-20; `YoutubeLocalProxy-elements-92t-tighter-v31c.apk`, NOT device-tested)
- User: tighten the rows a bit more (84824 gap title -> avatar ~90 px). `variant()` returns 9 for any style ending in `t`: own template name (digit 9), `zero_state_templates.bin` floats at 1066 (space above the title) 16 -> 12 dp (as the v30 header margin) and at 1053 16 -> 4 dp. Inference, not verified: 1053 is the space UNDER the title (text starts ~17 dp from the edge, so it is not the left padding; 1066 is the top, confirmed by 84824). If the avatar did not move up, 1053 is another side: try changing 1066 or the owner row instead. Values: 12.0 = bytes 00 00 40 41, 4.0 = 00 00 80 40 (little-endian floats).

### v31b: tight avatar style at text 92% (2026-12-20; `YoutubeLocalProxy-elements-92t-v31b.apk`, NOT device-tested)
- Screenshot 84824 (v31 `elements5t`, scale 1.0): title/count looked as large as the channel name; user wants it smaller than the channel name, reusing the proxy's text 92% scale. Settings entry is now `elements5s92t` ("Elements, text 92% + tight avatar row (16.x/17.x)"): same `...t` branch (element title only, empty second line, em-space indent, tight sponsorship-layout avatar row), `textScale` = 0.92. `elements5t` (1.0) is still accepted by the regexes but no longer listed. Gap title -> avatar was ~90 px in 84824 (v30 header: ~60 px): if it should be tighter, trim the template bottom spacing (variantTemplates), not the client.

### v31: element title (16 sp) + tight avatar row, style `elements5t` (2026-12-20; source overlay only, NOT built, NOT device-tested)
- User: on 16.x/17.x the "Comments <count>" line must be larger (like 15.33 stock, 84753) without the avatar moving down, and the client must NOT be modified. The v30 header line (owner row field 15) is a fixed 14 sp TextView and the text runs have no size field, so the title now comes from the proxy's scaled Elements template (`zero_state.bin`, scale 1.0 = the 16 sp look; `scaleTextStyles` leaves it unchanged at 1.0).
- New style `elements5t` (Settings > Comments box, "Elements 16 sp title + tight avatar row (16.x/17.x, trial)"): same branch as `elements5s92a` (element with title only, empty second text, em-space indent, then the avatar-only owner row, field 19 = 0) plus owner field 6 = blank buttonRenderer wrapper (sponsorship layout, 2 dp padding) as in `titleAvatarTight`, and no header field 15. Regexes in `variant()` / `textScale()` now accept a trailing `t`.
- Known trade-off: the element's title is ONE string in one colour, so the count is white, not grey (as v26). Unverified: the gap between the element and the avatar (template bottom spacing + empty second line), the avatar position vs v30, the em-space indent vs the avatar's 16 dp. If the gap is too big, trim the template spacing (variantTemplates offsets) rather than the client. Needs the zero_state assets in the full project (not in this overlay).

### v30: header line fixes (2026-12-20; `YoutubeLocalProxy-overlay-v30.apk`, NOT device-tested)
- Screenshot 84819 (v29): gap now ~60 px (good), colours work, but the count showed "1..." (the header is single-line; the trailing "\n nbsp" made the line ellipsize) and the title started at x=108 vs avatar 56 (the header has ~14 dp of its own left inset). Removed the trailing line; indent is now one hair space (U+200A).

### Title as the owner row's own header line (2026-12-20; `YoutubeLocalProxy-overlay-v29.apk`, NOT device-tested)
- Screenshot 84816 (v28 `titleAvatarTight`): the sponsorship layout WAS selected (field 6 mapping confirmed: row got taller by ~7 dp, blank button not visible) but the title->avatar gap did not shrink (120 px vs 110). Binder `Ljjg;->d` (classes3.dex): header TextView `0x7f0b06e5` (14 sp, marginTop 12 dp, NO side margin) is shown with `Lakec;->e` (proto field 15, has-bit 4; formatted string, same as TextRuns) and GONE otherwise; sponsor button `Laeoh` from field 6 wrapper (`Laihk`, case 65153809 = buttonRenderer). `slim_video_description` has no bottom padding; the gap came from the owner row padding + line spacing.
- Change: `titleAvatarTight` is now ONE owner row (119170535): field 1 avatar, 2 blank, 3 open panel, 6 blank button wrapper, 15 heading (em-space indent + white "Comments" + grey count + trailing "\n nbsp" line for the gap), 19 = 0. No description row. Expect: title 14 sp (smaller than the native 16 sp row), gap ~ one blank line + 2 dp. Unverified: whether field 15's runs keep colours (zbj.b), the indent vs the avatar, the trailing line height. Tapping the title text itself probably does nothing (header has no click handler); the avatar row still opens the panel. Remove the trailing line in the code for a tighter gap.

### Tighter gap title -> avatar (2026-12-20; `YoutubeLocalProxy-overlay-v28.apk`, NOT device-tested)
- User: gap between "Comments <count>" and the avatar should be like 84753; client APK must NOT be modified. Read YouTube_Vanced.apk (17.03.38, package com.local.android.vance): `slim_video_description` has only the 16 dp TOP margin (no bottom padding); the gap is the avatar row's own padding: `slim_owner_default` FrameLayout paddingTop/Bottom 12 dp around a 32 dp avatar. Layout choice is in `Ljmx;->b()` (classes3.dex): owner renderer `Lakec` field m (= proto field 6, a wrapper whose type is 65153809 = buttonRenderer) -> `slim_owner_with_sponsorship` (LinearLayout, 2 dp padding top/bottom, avatar frame wrap_content with 32 dp avatar); else field n (proto field 18?) == 3 and flag -> `slim_owner_autotagging` (fixed 48 dp row, 24 dp avatar, no gain); else default. Field mapping derived from the lite message-info string (fields 1,2,3,4,5(list),6,7,8,9,10,13,15,18,19,20,21,24,25,26 <-> b(bitfield),c,d,j,k,f,m,...): m = field 6 is an inference, not verified.
- New style `titleAvatarTight`: same as `titleAvatar`, plus owner field 6 = buttonRenderer wrapper (blank nbsp text button, style 0, via HeaderButtonProto) to select the sponsorship layout. Unverified: that field 6 is right, that an empty button is invisible (a small blank chip may show at the right), the avatar position/size in that layout, the saved height (expected ~6-10 dp).

### Grey count: native title row + avatar (2026-12-20; `YoutubeLocalProxy-overlay-v27.apk`, NOT device-tested)
- User (after v26): count must be darker, a separate colour, on the same line (not under the text). The element's title is one string, so a new style `titleAvatar` ("Title with grey count + avatar row (15.33+)"): native description row (white "Comments" + grey 0xFF717171 count run + tappable blank tail, field 7 = 1 so no separator) then the avatar-only owner row (draws the divider). No preview. Native size (not 92%). `elements5s92a` is unchanged (v26 empty second text). If the grey is too dark/light change the colour in the `titleAvatar` branch.

### Gap under the comments title (2026-12-20; `YoutubeLocalProxy-overlay-v26.apk`, NOT device-tested)
- Screenshot 84811 (v25): works on 17.03 (title "Comments  10K" above the avatar) but a ~130 px gap sits between the title and the avatar (the blank preview line). Change: style `elements5s92a` now sends an EMPTY second text (was one nbsp) so the preview line should collapse. Unverified: whether the template's own bottom padding still leaves a gap. NOT done: darker count. The element's title is ONE plain string (text 1 of `zero_state.bin`, field path 172660663/3/1/168777401/5/267389848/1), drawn in one style from the template, so the count cannot get its own colour inside the element (the text-style table has no per-run colour; the template's layout is not decoded). Only a native description row can colour the count (two runs, grey count) but it is not scaled to 92%.

### Comments title + count above the avatar row, no preview (2026-12-20; `YoutubeLocalProxy-overlay-v25.apk`, NOT device-tested)
- Request (screenshot 84809): use the Elements text 92% look, put "Comments <count>" above the avatar row, no preview yet. Change: style `elements5s92a` (Settings label now "Elements, text 92% + avatar row (no preview)"): the element's second text is a single nbsp instead of the preview (and the old "\n\u00a0" bottom line is gone), so it is title + count (92% scaled element), then the avatar-only owner row with the divider. `elements5s92o` and `elements5s92` are unchanged (still with preview). Unverified: the blank second line may still cost one line of height between the title and the avatar; the count shows only when the proxy has it (v23 screenshot showed none). Build: aapt2 + build_nogradle.sh, debug cert d2266b12...f527.

### Avatar beside text trial (2026-12-20; `YoutubeLocalProxy-overlay-v24.apk`, NOT device-tested)
- Screenshot 84805 (v23): works on 17.03, stacked; count missing (probably not loaded). New style `elements5s92o`: avatar-only owner row FIRST, then the scaled element (title + preview, both indented 4 em) with the template top spacing at 1066 set to -48.0 (`overlayTop`) so it is pulled up beside the avatar. Title is beside the avatar too (one element). If the client ignores a negative spacing it stacks like v23.

### Elements 92% + avatar row (2026-12-20; `YoutubeLocalProxy-avatar-row-v23.apk`, NOT device-tested)
- User confirmed the scaled element styles work on 17.03. Compared 15.33.34 and 17.03.38 element plumbing (dex): both merge the Element blob under field 172660663 into the ElementRenderer (`Laouj.a` / `Lzch.b`, "Failed to compose Element extension"); 17.03's ElementRenderer has fields 3, 4, 5 (bytes), 9, 15.33's also a repeated field 2; elementRenderer, commentSection, slim owner/description are extensions of the same generic renderer type in both (`Lbewl` / `Lajst`), so the container is not the difference (unlike the like/dislike fix). Carousel blob starts `1 = 357`, zero_state `1 = 13` (meaning unknown). Carousel still hidden on 17.03, reason unknown.
- User chose "A": avatar and text stay separate renderers. New style `elements5s92a` ("Elements, text 92% + avatar row"): one slimVideoMetadataSection with the scaled element (title + preview) as child 1 and a slim OWNER row as child 2 (avatar only: blank transparent nbsp text, field 19 = 0 so it draws its bottom_separator = the divider). The avatar therefore sits BELOW the preview, stacked, not beside it. Unverified on 17.03: elementRenderer as a child of the slim section (it did draw there on 15.33.34 in the v12 era), the avatar size, the divider position. Idea if it works: overlay the element onto the avatar row's right side with a negative top spacing in the template (variantTemplates data[1066] etc.), not tried.

### Elements text 92% (2026-12-20; `YoutubeLocalProxy-text-92-v22.apk`, NOT device-tested)
- Screenshot 84799 (the 85% style): the scaled element text works (sizes shrank, ~0.83x of the stock row). User: scale up a bit, and add avatar + up/down chevron. Added only the settings entry "Elements, text 92%" (`elements5s92`, same `scaleTextStyles`). Avatar/chevron NOT done: the zero_state element is text only. The captured carousel (`comments_element.bin`, drawn by `comments_templates.bin`, 521 KB library with avatar.eml-fe) has the avatar, but its text sizes are not in an editable table: no "regular/-medium" size table exists in comments_templates.bin, so it cannot be scaled like zero_state.bin. Remaining ways: try the existing "Native carousel" style on 17.03 (YouTube's own look, fixed size) or a client patch.

### Bypassing the client's fixed font size: element text-style table (2026-12-20; `YoutubeLocalProxy-text-scale-v21.apk`, NOT device-tested)
- Findings (17.03.38 dex, YouTube_Vanced_1.apk): `comments_header` title/count/preview TextViews use theme text appearances (?0x7f04074a, ?0x7f04072a), no per-row size. The text-run proto the header uses (`TextRun`: 1 text, 2 bold, 5 nav, 8 colour) has no size field the proxy knows. The Elements AttributedString (`Lamxb`, runs `Lamxw`) DOES carry a float font size (slot 10, becomes an AbsoluteSizeSpan in `Lnev.c`), but its proto field number is not decoded and the elements here take their sizes from a style table instead. That table is in `zero_state.bin` at ~1000-2100: per style a name ("regular", "-medium", "emiBold", "ns-Bold"), size = fixed32 field 2 (tag 0x15), line height = fixed32 field 7 (tag 0x3d): plain floats (14.0, 12.0, 20.0 ...). A second table of sizes sits at ~25357-30500 (likely dimensions/spacing, untouched).
- Change: new settings "Elements, text 85%" (`elements5s85`) and "Elements, text 70%" (`elements5s70`): elements5 (title + preview both in the element, variant 5) with every size/line height of that table scaled by `scaleTextStyles` (to 0.5 sp, min 8). Gate as before: 16.40+ (`hasZeroState`). NOT done / unknown: which style the box uses (all are scaled), whether the client caches the template/data per name (the variants rename the template, scaled copies share the name of elements5, so a stale cached style is possible), no avatar and no chevron icon in an element, so this is title/count/preview size only.

### 17.x: title indented to match the small avatar (2026-12-20; `YoutubeLocalProxy-indent-title-v21.apk`, NOT device-tested)
- Screenshot 84793 (v20): the 17.03.38 reply-mode avatar row has a built-in left margin (avatar ~54 px from the edge, title at the edge); the proxy cannot change it. User chose: small avatar, and indent the title to match. `commentsPreviewHeaderRenderer`: on major >= 17 with the small avatar (stock header) the title gets one U+2003 em space in front (fields 1 and 10); the count follows the title. Unverified: that the client keeps the leading space and that one em equals the margin (if short/long, add/remove a space or use U+2002 en spaces: 0.5 em).

### 17.x: small avatar again (2026-12-20; `YoutubeLocalProxy-small-avatar-v20.apk`, NOT device-tested)
- User (after v19): keep the smaller "Add a comment..." preview text, but the avatar and the "Comments" title + count should be smaller too. Change: the composer-mode override (`smallAvatarWanted = false`, v8) now applies to major 15-16 only; on 17.x the default style uses the reply-mode simplebox (raw field 12 = 2, 24 px avatar). NOT done: the title and count size. They come from the client's comments_header layout; the header proto has no size field (fields 1/10 title, 11 count are plain formatted text), so only a client patch (or a different row type, with the problems seen with `custom`/`descRow`) changes it. Unverified: the avatar size and the preview text size in reply mode on 17.03.38.

### 17.x: no sort menu in the collapsed comments header (2026-12-20; `YoutubeLocalProxy-no-sliders-v19.apk`, NOT device-tested)
- Screenshots 84788/84789: with v18 ("Current") the unmodified 17.03.38 client still draws the sliders icon. Icon table read from YouTube_Vanced_1.apk (17.03.38): class `Lagjk` = IconType enum (890), map `Lfgk.c` IconType -> drawable: 662 EXPAND_ALL -> `yt_outline_chevron_expand_black_24` (double chevron), 530 TUNE -> `quantum_ic_tune_grey600_24` (sliders), 563/562 ARROW_DROP_DOWN/UP, 221/431 CHEVRON_RIGHT, 19 EXPAND; 775 / 844 / 859 have NO drawable in that map (so the earlier defaults were dead ids on 17.03). Sending 662 in the sort menu (field 3 of 76818770) changed nothing: the header shows sliders for any sort menu. Change: `commentsPreviewHeaderRenderer` omits field 3 when `AppVersion.major >= 17`. Expected: no sliders, probably no chevron either (an earlier note says the client shows the top-right anchor only when the menu has an item). Not verified. A chevron on 17.x then needs another way (the 17.03 header's icon is not read from the menu, field unknown; a client patch).

### Default comments box on 15-17 = stock header + REAL double-chevron icon (2026-12-20; `YoutubeLocalProxy-header-icon-v18.apk`, NOT device-tested)
- User: the chevron must be an icon, bigger, not a text glyph (every text stand-in U+FE40 / U+2195 failed). The stock comments_header (105977417) has an icon slot: field 3 = sortFilterSubMenuRenderer (76818770) with an icon (`cosmeticCommentsChevronMenu`, `chevronIcon`): 775 EXPAND_MORE, 662 EXPAND_ALL (double chevron), 844 outline chevron expand. Change: default style (box style "Current") on major 15-17 now sends icon 662 (was 775; other versions keep 775), with the composer-mode avatar row (v8/v9, no preview) and the stock section's own divider/spacing. The 16.19+ "custom" style (text chevron) is no longer the default, only selectable. `elements8` ("Title + preview row with divider") stays as the text-arrow variant. Unverified: that 662 draws the double chevron on 15.33.34 and 16.x/17.x (84758 shows the stock double chevron on 15.33.34 with 775 or no icon; the sliders icon showed on 16.x when no icon was sent), its size, and the gap.

### elements8 is now two description rows (2026-12-20; `YoutubeLocalProxy-elements8-rows-v17.apk`, NOT device-tested)
- User: divider without the large gap. Finding (84782): the zero_state element's preview text is the same size as a normal row, so it gave no benefit. elements8 no longer uses the element: section = title description row (field 7 = 1, no separator, chevron U+2195 as before) + one preview description row (grey, 4 em indent for a later avatar, field 7 unset so it draws its own bottom_separator, blank tappable tail opens the panel). No extra divider row, no templates. Settings label: "Title + preview row with divider (15.33+)". `zeroStateTrial()` is now unused by this branch (kept). Unverified: gap size, divider, indent.

### elements8: divider restored (2026-12-20; `YoutubeLocalProxy-elements8-divider-v16.apk`, NOT device-tested)
- Screenshot 84783 (v15): an EMPTY description row (no runs) makes the client drop the row with its bottom_separator, so the divider vanished. Reverted to the v14 row with one transparent nbsp line. KNOWN: that row costs ~145 px of height (gap preview -> divider ~200 px). A shorter gap needs either an element bottom-padding trim (offset in `zero_state_templates.bin` unknown, see `variantTemplates`) or a different, shorter row type with a bottom separator; neither tried.

### elements8: smaller gap under the box (2026-12-20; `YoutubeLocalProxy-elements8-gap-v15.apk`, NOT device-tested)
- Screenshot 84782: the v14 divider row draws, but preview -> divider was ~200 px (v13 without the row: ~55 px): the row's nbsp text line plus the description layout's padding. Change: the divider row now has an EMPTY TextRuns (no nbsp), hoping the client hides the empty description and keeps only padding + bottom_separator. Risk: the client may drop an empty row incl. its separator (then the divider disappears: put the nbsp line back, or use the owner row). The chevron is still U+2195: the real double-chevron icon cannot be a text run; needs a client patch (drawable) or an icon slot row.

### elements8: divider + chevron glyph (2026-12-20; `YoutubeLocalProxy-elements8-divider-v14.apk`, NOT device-tested)
- Screenshot 84780: no divider between the comments box and "Up next", and the chevron (U+FE40) looked wrong/stretched (a CJK-fallback glyph). Changes in the elements8 branch: (1) a third row after the element: description renderer with a transparent nbsp and NO field 7, so its own bottom_separator is drawn (as the owner row's is in the other styles); the element's old blank second line ("\n\u00a0") was removed, this row now gives the space under the preview. (2) Chevron U+FE40 -> U+2195 (up-down arrow, in Roboto). It is an arrow, not the double-chevron ICON of the stock header; that icon cannot be a text run. For the real icon: a compact link row with a secondary icon (`compact_link_secondary_icon` layout exists in the client) or a client patch. Unverified: that the separator draws and where, the new spacing, the arrow's position.

### elements8: chevron on the title line (2026-12-20; `YoutubeLocalProxy-elements8-chevron-v13.apk`, NOT device-tested)
- Screenshot 84778: elements8 DOES draw on 15.33.34 (title "Comments", preview "Add a comment..." with a 4 em-space left indent), but no chevron, no avatar and no count (count empty for that video, or not loaded). Change: the 10 blank em-spaces after the title are now `22 - textWidth*0.56` spaces (tappable) plus a U+FE40 chevron run, as in `commentsCustomBox`. Avatar NOT done: `zero_state.bin` is text only, and the section rows stack, so nothing can overlay the indent. Options: the `owner` row (avatar, but 16sp text, = custom style), or try the native carousel element (`comments_element.bin`, has avatar) now that elements are known to run on 15.33.34.

### "Native title + Elements preview" (elements8) selectable on 15.33-16.39 (2026-12-20; `YoutubeLocalProxy-elements8-trial-v12.apk`, NOT device-tested)
- Request: use that style as the starting point for the comments box. It was gated by `hasZeroState()` (16.40+). New `zeroStateTrial()` (15.33+) lets only an explicitly chosen "elements8" through; the other elements styles and the defaults are untouched. Native title line (grey count, tappable blank run) + the `zero_state.bin` element with the preview text (forced to "Add a comment..." on 15-17). Unknown: whether the 15.33.34 element runtime draws the template at all (the old note says it was only proven on 16.40); the template is text only, so no avatar. The "adjustment" of the preview the user wants is not specified yet.

### INNERTUBE_RENDERERS.pdf (2026-12-20; documentation only, no code change)
- Root of the source zip. Lists the innertube renderer / view model / endpoint / command classes of the 15.33.34 client (YouTube_Vanced.apk) with their protobuf extension ids, taken from each class's `<clinit>` (androguard over classes*.dex); "Proxy" = id appears in the proxy source. It is not a list of every InnerTube renderer: only what that build contains. Field layouts are not included. Regenerate by repeating the dex scan (class prefix `Lcom/google/protos/youtube/api/innertube/`).

### Custom comments title no longer wraps (2026-12-20; `YoutubeLocalProxy-comments-custom-v11.apk`, NOT device-tested)
- Screenshot 84763: with `commentsCustomBox` the title wrapped ("Comments" / "10K" + chevron at ~78% width): the em-space gap + chevron + trailing space were wider than the line. Gap constant 25 -> 22 (`22 - textWidth*0.56`) and the trailing tappable em-space after the chevron removed (the gap run before the chevron is still the tap target). Still an estimate: tune the constant if the chevron is not at the right edge or the line wraps again.

### New 16.19-17.x comments container, style "custom" (2026-12-20; `YoutubeLocalProxy-comments-custom-v10.apk`, NOT device-tested)
- Request (screenshot 84761: sliders icon from the header row, avatar row without a box): abandon the comments_header row and build a container of its own. `YoutubeiResponses.commentsCustomBox`: one slimVideoMetadataSection with the description title "Comments  <count>" (grey count, em-space gap run + chevron run, tappable, as `descRow`) and the owner row (avatar at the left, grey "Add a comment...", field 19 = 0 as `commentsOwnerBox`). Default for 16.19 to 17.x when the box style is "Current"; also selectable as "custom" (Settings). 15.x is unchanged (no owner layout there; keeps the comments_header row of v9). 16.02-16.18 keep the header row.
- Why not "custom elements": the Litho templates in assets (`zero_state.bin` text only, `comments_element.bin` carousel) are captured blobs; none draws an avatar plus a black rounded box, and a new template cannot be written or checked without a device. The black input box is therefore NOT done. The chevron is the character U+FE40 placed by an em-space estimate, so its position is unverified.

### Comments row (no preview + composer avatar mode) extended to 16.x-17.x (2026-12-20; `YoutubeLocalProxy-comments-v16-17-v9.apk`, NOT device-tested)
- Both 15.x changes below (no comment preview; default simplebox avatar mode) now apply for `major` 15 to 17 (were `== 15`), in `commentsEntryPoint`, default box style only. Other styles (Settings > Comments box) are unchanged. Unverified on 16.x/17.x: whether those clients draw the black box / far-left avatar in this slot (no client patch for them in this zip), and the chevron.

### 15.x comments row uses the composer's avatar mode, not the reply one (2026-12-20; `YoutubeLocalProxy-comments-composer-v8.apk`, NOT device-tested)
- Request (screenshot 84758): the row drew a small indented avatar (reply mode, raw 2) without the black box. Change: `commentsEntryPoint`, major == 15 with the default box style: `smallAvatarWanted = false`, so `commentsPreviewSimpleboxPayload` (stock) sends no field 12 (default simplebox mode, 48 px picture), the same mode as the panel's "Add a public comment..." composer (`simpleboxPayload`). Chevron unchanged (`chevronWanted` still true). Unverified: that the header slot gives this mode the black rounded box and far-left avatar; if not, that needs the client patch (`patch_comments_chevron_v7.py` handles margins only).

### 15.x comments box without the comment preview (2026-12-20; `YoutubeLocalProxy-comments-nopreview-v7.apk`, NOT device-tested)
- Request (screenshot 84753): v15 comments container = "Comments  <count>" header, chevron far right, below it the account avatar far left and a black "Add a comment..." box; no comment preview for now. Change: `YoutubeiResponses.commentsEntryPoint`, for `AppVersion.major == 15`, always uses the account photo and "Add a comment..." instead of the top comment's avatar/text (the panel endpoint is unchanged, so a tap still opens the comments). Avatar far left and chevron far right come from the CLIENT patch (`COMMENTS_PREVIEW_LEFT_EDGE_CHEVRON_V7.md`, `tools/patch_comments_chevron_v7.py`), not from the proxy: the client must be that patched build. 16.x+ untouched. Unverified: on a device; signed out the avatar is the default picture.

### Explore page approximation for 15.33+ (2026-12-20; source only, compiled except generated R, APK `YoutubeLocalProxy-explore-tiles-v6.apk` built, NOT device-tested)
- Request (screenshot 84746.jpg, first phone): V15's Explore should look like colored category tiles + "Trending videos". Finding in YouTube_Vanced.apk (15.33.34): the client has NO two-column colored-tile renderer. Nearest layouts: `tile_button` (white card: icon + title + subtitle, presenter `Lngl`) and `compact_link` (full-width row). So a pixel-faithful page needs a client patch (not done; user chose the proxy-only approximation).
- Change: `YoutubeiEndpoint` FEexplore (no category param, `hasExplore()` and wide cards) -> new `YoutubeiResponses.explorePage`: part 1 = 7 link rows (Trending, Music, Gaming, News, Movies & shows, Fashion & beauty, Learning) via `pictureRow` with a proxy-drawn rounded colour tile + white sign (`IconEndpoint` `/proxy/icon/explore_<Name>.png`, new `exploreTile`/`drawCategory`, colours in `exploreColor`; flame/gem/cap glyphs new, the other four reuse the old category glyphs); part 2 = the popular feed with a "Trending videos" header. Each row browses FEexplore with `vtpcat:<Name>`, answered with the old category list (new `EXPLORE_CATEGORIES`; "Trending" = whole chart). Cache key suffix `_tiles`.
- NOT done / unverified: that the client draws picture rows with a 96px image at this size, the colours vs the screenshot, the missing 2-column grid and the "Pat's channel" creator shelf (needs signed-in data / client patch). Build: aapt2 compile/link (custom-package com.viitube.proxy, rename to net.truehosting.ytproxy, -A assets: 11 entries), tools/build_nogradle.sh with paths adjusted, 0 compile errors, signed with debug.keystore (cert d2266b12...f527), zipalign ok.

### Signed-out Library zero state (2026-12-20; `YoutubeLocalProxy-signedout-library-v5.apk`, NOT device-tested)
- Request (screenshot 84744.jpg): signed-out Library shows a grey folder, "Enjoy your favorite videos", "Sign in to access videos that you've liked or saved" and a blue Sign in button, not the Explore/Music links. Change: `YoutubeiEndpoint.browse` FElibrary branch (signed out, 13+) -> `YoutubeiResponses.libraryZeroState()`, same backgroundPromo mechanism as Subscriptions (`zeroStatePromo` refactored out of `subscriptionsPromo`); new proxy icon `/proxy/icon/library.png` (`IconEndpoint.drawFolder`). Unverified: that the signed-out state is detected, the folder drawing vs the reference, button/text layout and that the client renders the promo on the Library tab.

### Signed-out Subscriptions shows the zero state (2026-12-20; `YoutubeLocalProxy-safenet-myvideos-switcher-subs-v4.apk`, NOT device-tested)
- Request (screenshot 84743.png showed a video feed signed out): the Subscriptions tab must open the page with "Don't miss new videos" and the blue SIGN IN button. Cause: `YoutubeiResponses.subscriptions(false)` (backgroundPromo, ported earlier) was never called from `YoutubeiEndpoint.browse`; the `FEsubscriptions` branch fell back to recommendations/popular. Fix: new branch before it: `!YouTubeAuth.signedIn() && atLeast(13,0)` -> `subscriptions(false)`. Unverified on device: that the signed-out state is detected for the user's session, the layout, and that SIGN IN opens the picker (endpoint 49706687).

### Signed-out account icon opens the account switcher (2026-12-20; `YoutubeLocalProxy-safenet-myvideos-switcher-v3.apk`, NOT device-tested)
- Request (screenshot 84740.png = the Accounts dialog with +): signed out, tapping the header account icon must open the account switcher, not the account menu. Finding (15.33.34 client, YouTube_Vanced.apk): the topbar avatar renderer (`Lbcpf`, ext 120823052) takes a menu oneof in field 3 (only multiPageMenu ext 120770929 is read); `guestTopbar` put the sign-in endpoint there, which the client ignores, so it used its own account menu. Change: `guestTopbar` now sends search + a plain `TOPBAR_BUTTON` with icon ACCOUNT_CIRCLE (IconType 239, from enum `aypn`; the client has `quantum_ic_account_circle_grey600_24`) and endpoint `SIGN_IN_ENDPOINT` (49706687, the picker that 'Switch account' uses). Unverified: icon colour/size vs the old grey silhouette, that the button endpoint opens the picker signed out. Fallback if the icon is blank: IconType 611 (AVATAR_LOGGED_OUT).

### Library "My videos" opens the My videos list, not the channel (2026-12-20; `YoutubeLocalProxy-safenet-myvideos-v2.apk`, NOT device-tested)
- Request (screenshot 84739.png): on 15.33-style clients the Library row must open the "My videos" list (back arrow, cast/search/overflow, rows with thumbnail+duration, title, channel, age - views). Change: `YoutubeiResponses.library(..., ownChannel, sortAz)` now uses `browseNavigation("FEmy_videos", null, null)` for the row (was the channel browse). `YoutubeiEndpoint` already answered FEmy_videos with `videoList` of `ChannelEndpoint.loadUploads(ownChannel, 30)`. Unverified: that the list matches the screenshot (row layout, header icons) on a device. Build recipe unchanged (SafeNet entry above).

### Outbound DNS no longer trusts the system resolver: SafeNet ported into the account-page v9 base (2026-12-20; `YoutubeLocalProxy-safenet-v1.apk`, built and signed with this zip's debug.keystore, NOT device-tested) - READ THIS FIRST for networking
- Request: resolve YouTube/Google hosts independently of the system resolver (DoH), reject loopback answers, connect by IP with the original hostname for TLS, like `SafeNet` in YoutubeLocalProxy-source-channel-switch-v15.zip. Brand accounts are broken in that v15 zip and the user does NOT want them fixed yet: only `SafeNet.java` and its call sites were taken, none of the v15 account-switcher code (`AccountStore`, the `YoutubeiEndpoint` account-switcher call, etc.).
- Changes: new `SafeNet.java` (identical to v15): system answer all loopback/any-local or lookup failure -> DoH by IP literal (https://1.1.1.1/dns-query, then https://8.8.8.8/resolve; type 1 answers, 127.* and 0.* rejected), 5 min cache per host, connect to the IP with `Host` header, SNI = real host and a HostnameVerifier for the real host. Normal phones take the unchanged path. No hardcoded IP fallback (if both DoH servers fail the system resolver is used). `SafeNet.open` replaces `openConnection()` in HttpClient (6), NDecoder, VideoRedirectEndpoint, GpmStream, GpmEndpoint, LoginActivity (ListAccounts), SelfTestEndpoint. `CrashReporter` left alone. Logcat tag `SafeNet`.
- Build: aapt2 compile/link (manifest copy at com.viitube.proxy + `--rename-manifest-package net.truehosting.ytproxy`, `-A app/src/main/assets`, 11 asset entries verified), javac via `java -m jdk.compiler` -source 8 with core-lambda-stubs (compiled clean, 0 errors), MethodParameters rename, d8 --min-api 9, conscrypt jni libs as lib/<abi>, zipalign -p 4, apksigner v1/v2/v3 (cert d2266b12...f527). versionCode 9 / 0.5.1 unchanged.
- NOT verified: install and run on a device, behaviour on a phone with hijacked hosts (127.80.0.x), DoH reachability. Open: optional hardcoded IP fallback.

### Android 4.4: Home/Subscriptions/Trending give "[500]", sign-in falls back to a placeholder account (2026-12-19, v9; built with assets, NOT device-tested) - READ THIS FIRST for 4.4
- Symptom (user, photo of the 11.01 client): "There was a problem with the network [500]" on every feed tab, and sign-in ends as the placeholder account (empty email -> `me@youtube.local` / the client's `youtube.user@proxy.local`). Works on newer Android with the same APKs.
- What was checked (no device log was available): the whole source was compiled against the real API 19 android.jar (Sable/android-platforms): the ONLY real incompatibility is `HttpURLConnection.getContentLengthLong()` (API 24) in `VideoRedirectEndpoint` (video relay, not the feeds); everything else flagged is version-gated (`Build.VERSION_CODES.M/O`, notification channel, generated `R`). Regex/date patterns were scanned too (no named groups, no `X`/`u` date letters). So no missing-API explanation for the feeds.
- Reading of the code: network failures in the feed code (`popular`, `homeRecommendations`, `accountFeed`, `chartVideos`) are swallowed into EMPTY lists, so a 500 must come from an exception AFTER that (response building) or from an Error. Leading hypothesis (UNPROVEN): outbound HTTPS from the proxy fails on 4.4 (Conscrypt/trust store/clock), which would also explain the empty email (`account/account_menu` and ListAccounts in `LoginActivity.AccountLoader` fail -> `YouTubeAuth.saveAccount("", "", "")`). Earlier log (sign.txt) showed ListAccounts HTTP 404, i.e. TLS did work on that device, so this is not certain.
- Changes: (1) NEW `SelfTestEndpoint`, `GET /proxy/selftest` (loopback only; open `http://127.0.0.1:8080/proxy/selftest` in the phone's browser): Android/ABI/date, signed-in state, TLS providers + default SSLSocketFactory, HTTPS test to youtube.com and accounts.google.com, one Innertube browse, and the last 500's full stack. (2) `ProxyServer.serve` now catches `Throwable` (was `Exception`), logs the stack (`ProxyServer` tag) and remembers it for the self-test. (3) `getContentLengthLong()` replaced by parsing the Content-Length header.
- NEXT STEP: install `YoutubeLocalProxy-v9-selftest.apk` (same debug key, installs over the old one), start the proxy, open the self-test URL, press Home in the client once, reload the page, and send the text. Fix the cause from that; do not guess.
- Build used (no Gradle): `aapt2 compile/link --custom-package com.viitube.proxy -A app/src/main/assets`, javac -source 8 with the `MethodParameters`->`XethodParameters` rename (d8 crashes otherwise), d8 --min-api 9, conscrypt jni libs, zipalign -p 4, apksigner. 11 asset entries verified with `unzip -l`.

### 11.01 upload crash: AccountStateTokenModel null in accounts_list (2026-12-19, v8; built with assets, NOT device-tested)
- Crash (logcat): `AccountItem.hasChannel` -> NPE, `ChannelController$1.onResponse`, when the upload FAB is tapped. 11.01's `AccountItem.hasChannel()` = `activeIdentity.getAccountStateToken().hasChannel()`, the token comes from the select-active-identity endpoint's `supportedTokens` entry `accountStateToken` (ActiveIdentitySupportedTokens ext **86274336**, message {1 hasChannel, 2 isMerged, 3 channelCreationFormEndpointForComment, 4 obfuscatedGaiaId}). `accountsList()` did not send it. Now one extra supportedTokens entry with {1: ch.hasChannel, 2: false}.
- Also fixed for major < 12: the proxy wrote the account item's booleans with the 12.45 numbers. 11.01 `AccountItemRenderer`: 4 accountName, 5 accountBylineData, 6 accountPhoto, 7 isSelected, **8 isDisabled, 10 hasChannel**, 11 externalId, 12 serviceEndpoint, 13 accountByline, 14 unlimitedStatus (12.45 is the other way round). Before, isDisabled was true and hasChannel false for 11.01. Other ids 11.01 knows: offlineCacheKeyToken 77196997 (the externalId, must be non-empty), pageIdToken 77197073, androidAccountToken 77208462.

### 11.01 upload FAB "Unknown ServiceData encountered" fixed (2026-12-19, v7; built with assets, NOT device-tested)
- Cause: 11.01 `HeaderFabRenderer` is 1 icon, **2 serviceEndpoint, 3 navigationEndpoint**, 4 accessibility, 6 trackingParams (read from its computeSerializedSize; the 12.45 playlist `adjm` has the endpoint in 2, do not copy that). `v11AccountHeader()` wrote the upload (navigation) endpoint into 2, so the client parsed it as a ServiceEndpoint. Now field 3. `uploadFabEndpoint()` returns `uploadEndpoint` (63555155) for major < 12; 11.01's NavigationEndpoint knows uploadEndpoint 63555155 and cameraEndpoint 98957793 (extracted from its computeSerializedSize). If the upload endpoint still does nothing, try cameraEndpoint.

### 11.01 Account tab lists the account's playlists (2026-12-19, v6; built with assets, NOT device-tested)
- `v11AccountParts`: under "Liked videos" (section 2, the "Library (A-Z)" section) come the playlists from `InnertubeEndpoint.accountPlaylists` (FEplaylist_aggregation, cached `ACCOUNT_LISTS_TTL`), minus WL/LL, sorted A-Z with `TitleOrder`, rows via `libraryRow(playlist, title, 0)` (thumbnail + title + video count, opens VL<id>). Applies to the inline tab and the 11.x FEaccount page. The home answer is itself cached by the proxy, so a new playlist can take until that cache expires to show. No "New playlist" row.

### 11.01 Account header: banner, avatar, name, upload FAB (2026-12-19, v5; built with assets, NOT device-tested) - READ THIS FIRST for the account header
- Found in the 11.01 client dex: `InnerTubeApi$TabRenderer` has `header` = field 7 (tags decoded from the mergeFrom sparse-switch: 1 endpoint, 2 title, 3 selected, 4 content, 6 icon, 7 header, 8 footer, 9 presentationStyle, 11 tabIdentifier), type `TabHeaderSupportedRenderers` whose member is `activeAccountHeaderRenderer` (77195710), drawn by `ActiveAccountHeaderPresenter` (layout active_account_header: account_banner, account_thumbnail, account_name, header_fab_position_placeholder).
- `ActiveAccountHeaderRenderer` fields (mergeFrom): 1 accountName (FormattedString), 2 accountPhoto, 3 channelArt (banner, ThumbnailDetails), 4 settingsEndpoint, 5 channelEndpoint, 6 fab = `ActiveAccountHeaderFabSupportedRenderers` {95228729: HeaderFabRenderer {1 icon, 2 navigationEndpoint, 3 serviceEndpoint, 4 accessibility, 6 tracking}}, 7 unlimitedStatus (repeated FormattedString: the status text). The old header sent the email in 7/9 and the sign-in endpoint in 6; both were wrong (6 is the fab).
- New `YoutubeiResponses.v11AccountHeader()`: name, photo, banner of the own channel (`YouTubeAuth.ownChannel()` + `ChannelEndpoint.fetchChannelInfo`, cached 1h; no banner -> the client draws its default art), channelEndpoint = own channel browse, fab icon 141 (quantum_ic_videocam_white_24; 140 = ic_fab_upload) with `YoutubeiEndpoint.uploadFabEndpoint()` (same choice as the toolbar camera). Attached to the Account tab (`attachParts`, `TabRenderer.addRawField(7, ...)`, new raw field support in VideoListProto.TabRenderer). `account()` on 11.x no longer sends the root header (would double).
- Unverified: that the client shows a tab header for an inline-content tab, the chevron next to the name, and the fab placement. The name click opens the client's own account switcher. If the header does not show, try the lazyTab path (tab without content so FEaccount is fetched) and look at logcat.

### 11.x Back navigation lost the tab bar (2026-12-19, v4; built with assets, NOT device-tested) - READ THIS FIRST
- Symptom (user, existing since before this session): open something, press Back, the previous page returns without its tabs.
- Hypothesis (no browse log of the failing case yet): on Back the 11.01 client re-requests the browse id of the tab that was open (FEtrending / FEsubscriptions / FEaccount); the proxy answered those with single-page responses that have no tab bar. Fix: `YoutubeiEndpoint.browse`, for 11 <= version < PIVOT_BAR_VERSION, empty params and exactly those ids, answers with the full tabbed home (`YoutubeiResponses.home(..., selectedTab)` marks that tab selected); cache keys get a `_sel<id>` suffix so selections do not share cached answers. Home (FEwhat_to_watch) is unchanged; v12+ untouched (version gate).
- If it is not fixed, capture logcat while pressing Back: the proxy logs `browse <id> (app 11, ...)` for every browse and `browse X -> tabbed home, tab selected` when this path fires. Risk: if the client also fetches these ids when a tab is tapped, they now return the whole home.

### BUILD FIX 2026-12-19 (v3): assets were missing from the proxy APK - READ THIS FIRST for builds
- v1/v2 of the account-page APKs were linked without `-A app/src/main/assets`: the APK had 0 `assets/` entries. Log (19_12-12-31-47_699.log) showed `YoutubeiResponses: asset zero_state_templates.bin: FileNotFoundException` on every /next, and the watch page hung then errored (player/next need zero_state*, comments_templates, config.json, ejs_core/ejs_lib/n_solver for the n-sig, po_token.html). Fix: `aapt2 link ... -A app/src/main/assets ...` (v3 has 11 asset entries; checked with `unzip -l`). ALWAYS check `unzip -l <apk> | grep assets/`.
- Source code is unchanged since v2 (account page v2 changes stay). Not device-tested; the log only proves the missing assets, whether anything else breaks the watch page is unknown.

### YouTube 11.01 Account page v2 - icons, sections, v15 isolation (2026-12-19; `YoutubeLocalProxy-v11-account-page-v2.apk`, built/signed, NOT device-tested) - READ THIS FIRST for the Account page
- From the user's screenshot of v1: History drew a tag, My videos and Get YouTube Red had no icon, "(A-Z)" was missing, all rows were one list under a "Library" header at the top, no account header.
- Icons: read from the 11.01 client dex (`InnerTubeIcons.<init>`): 2 = ic_drawer_watch_history, 3 watch later, **4 = purchases (the tag)**, 10 = uploads (My videos), 16 likes, 117 = ic_video_youtube_grey (play-in-box, Get YouTube Red); **34 has no drawable on this client** (blank). Now History 2, My videos 10, Red 117.
- Sections: several sections inside one `ContentActualData` collapse into one list on the client. Each section is now its own part (`v11AccountParts`, `attachParts`, `onePart`), the extra parts attached with `ContentData.addC`, exactly as `library()` does. Heading is now "Library (A-Z)" (the client draws only the heading + arrow, never the sort menu's title).
- v15 isolation: the inline tab (`v11AccountTab`) exists only in the v11 branch of `home` (clientMajorVersion < 12). `account()` uses the new layout only for `AppVersion.current().major < 12`; for >= 12 the original body is restored unchanged (diffed against the delivered zip: only the version branch and the tab call differ). Nothing else in the project changed.
- Not done: account header (avatar/name/banner) on the inline tab (the active-account header is a root-level header of the FEaccount response, not a tab part; the tab has no header slot found), red camera FAB, banner. Need `adb logcat` / a dump to place them. Not verified on a device.

### YouTube 11.01 Account page to the 2016 reference layout (2026-12-19; `YoutubeLocalProxy-v11-account-page.apk`, built and signed with this zip's debug.keystore, NOT device-tested) - READ THIS FIRST for the Account page
- Reference: screenshot "History / My videos / Watch Later | Library (A-Z) v + Liked videos | Get YouTube Red" (red toolbar, 4 tabs, dark banner header with avatar + name + chevron, red camera FAB).
- Change (`YoutubeiResponses.addV11AccountSections`, used by both `v11AccountContent()` (the inline Account tab of the home browse) and `account()` (FEaccount)): section 1 History (icon 4, FEhistory), My videos (34, FEmy_videos), Watch Later (3, VLWL); section 2 a `SortMenuProto` header (heading "Library", menu title "(A-Z)", one item "A-Z", `withoutIcon()` so only the arrow shows) + Liked videos (16, VLLL); section 3 Get YouTube Red (icon 34 = play-in-box, the id My videos already uses on this client; urlEndpoint https://www.youtube.com/red). Removed: Notifications row, "Available offline" section/"Offline videos" row. `account()` still appends Switch account / Sign out / Settings (not in the reference; the inline tab has none).
- Not done / unverified: the dark patterned banner behind the avatar (needs a client layout patch or an unidentified `activeAccountHeaderRenderer` banner field), the red camera FAB (client), the red toolbar/tab colours (client theme, not proxy data). Not verified on a device: that the sort header draws "Library (A-Z) v" as in the picture (heading/menu title split is a guess; if it shows "Library" + "(A-Z)" with a gap or no arrow, switch to a plain TitleHeader "Library (A-Z)"), that icon 34 looks right for Red, and the cached home answer may need the proxy's data cleared. Polish keeps "Watch later" via `tr`.
- Build: aapt2 link with `--custom-package com.viitube.proxy` (R must live in com.viitube.proxy), javac -source 8, d8 --min-api 9, conscrypt jni libs, zipalign -p 4, apksigner v1-v3 verify ok.

### YouTube 11.01 Initial Tab Pre-Population & Navigation Fix (2026-12-19; built and installed)
- **Problem**: On initial launch, Tab 2 (Subscriptions) was initialized with empty/zero-state content because `subs` and `channelBar` were passed as `null` during initial `FEwhat_to_watch` browse creation. The full Subscriptions layout only rendered after navigating away and back.
- **Fix**: Updated `YoutubeiEndpoint.java` and `YoutubeiResponses.java` so initial home browse (`FEwhat_to_watch`) pre-populates Tab 2 (Subscriptions) with `subsBar` (`ChannelBarProto` subscribed channel avatars + `Videos only` filter header + video cards) right on startup. Tapping the Subscriptions tab immediately displays the complete layout without requiring navigation.

### YouTube 11.01 Subscriptions tab icon + content (2026-12-19; `YoutubeLocalProxy-v11-subs-tab.apk`, built and signed with this zip's debug.keystore, NOT device-tested) - READ THIS FIRST
- **Correction**: the 11.01.70 client's icon table (`cmc` ctor, drawables in `rkg`) maps tab IconType 65 home, **66 subscriptions**, 67 trending, **68 library**, 69 account, 111 share. The previous note (68 = subscriptions) was wrong: 68 draws the library icon.
- Change: `YoutubeiResponses.home(..., subs)` (new overload; old one delegates with null) uses icon 66 and `v11SubscriptionsContent(subs, now)`; `YoutubeiEndpoint` passes `accountFeed("FEsubscriptions", 40)` when signed in on 11.x. The Trending tab (67) still shows the home feed copy (unchanged).
- Not verified: on-screen icon, that the tab's inline content is shown without a separate FEsubscriptions request, the cached home answer key (`home_account_*_v11_country`) may serve an old answer until the cache expires (clear the proxy's data or wait POPULAR_MAX_AGE_MS).
- Not done: the account header banner image and the "Playlists (A-Z)" sort arrow from the reference screenshot (the proxy sends name+photo only; banner field of `activeAccountHeaderRenderer` not identified).
- Build used (no Gradle): aapt2 compile/link (rename package to net.truehosting.ytproxy), javac via `java -m jdk.compiler`, d8 --min-api 9, conscrypt jni libs, zipalign -p 4, apksigner.

### YouTube 11.01 Account page & Subscriptions Icon Fixes (2026-12-18; built and installed)
- **Subscriptions Tab Icon**: Fixed tab icon ID in `YoutubeiResponses.home()` to `ICON_PIVOT_SUBSCRIPTIONS` (408).
- **Active Account Header Format**: Updated `activeAccountHeader` protobuf serializer in `YoutubeiResponses.java` to use `formattedString` and `thumbnail` payloads, matching the client's `activeAccountHeaderRenderer` (77195710) expected schema.
- **Section Layout**:
  - Section 1: Active account header + History (`FEhistory`), My videos (`FEmy_videos`), Notifications (`FEnotifications_inbox`), Watch later (`VLWL`).
  - Section 2: Header "Available offline" + Offline videos ("0 videos", icon 147).
  - Section 3: Header "Playlists (A-Z)" + Liked videos (`VLLL`).
  - Section 4: Switch account, Sign out, Settings.

### Sign-in 11.01.70: why the first test "did not work" (log sign.txt, 2026-12-18) - READ THIS FIRST
The log shows `Package com.yotob.eleven signatures do not match the previously installed version; ignoring!`: the patched client was never installed (signed with this zip's debug.keystore; the installed client has another cert, A40DA80A...). The old unpatched client kept running (real GMS `GetToken ... UNREGISTERED_ON_API_CONSOLE` loops, no `/proxy/*` use, no account screen). FIX: `adb uninstall com.yotob.eleven`, then install `YouTube_11.01.70_ProxySignIn.apk`. Rebuilt the same day with logcat tag `ProxyAuth` (accounts()/token()/startLogin() results) and `accounts()` returns EMPTY (not the phone's real Google accounts) when the proxy is unreachable. Still NOT device-tested. Also seen in that log: the proxy's own login reached `m.youtube.com/ytscframe` but `ListAccounts` returned 404 (`Login: ListAccounts failed`), so the account e-mail may be empty (the client then uses `youtube.user@proxy.local`); the proxy's login page logs a harmless JS error on this old WebView.

### Sign-in for YouTube 11.01.70 - the real fix is in the CLIENT (2026-12-18; `YouTube_11.01.70_ProxySignIn.apk` built, signed, NOT device-tested) - READ THIS FIRST
**CORRECTION of the entry below**: lowering `SIGN_IN_VERSION` to 11 only changed what the proxy answers. `11_01.apk` (package `com.yotob.eleven`, host patched to localhost:8080 / 127.0.0.1:8787 in `mhs`) had NO sign-in hooks: its auth layer still asked Google Play services (microG/GMS) for an account and a token, so "Sign in" could never succeed no matter what the proxy sent. That is why sign-in did not work after the earlier change.
- **Client patch** (`tools/client_11_01_signin/`: `ProxyAuth.java` + `patch_client_11_01_signin.py`). The 11.01.70 auth layer is the interface `gmn` (impl `gmr`, subclass `gmu`; `ent` = embedded GoogleAuthUtil). Hooks, all calling `proxyhook.ProxyAuth` (new class in classes2.dex, own thread per call so the main thread is safe, 3 s connect / 6 s total):
  - `gmr.a(String,String)` token -> `GET http://127.0.0.1:8080/proxy/token` (`proxy-youtube-token`, empty = signed out -> original code runs);
  - `gmr.a(String)V` (clear token) -> no-op once the proxy token was handed out;
  - `gmr.b(String)` and `gmu.b(String)` (accounts of type `com.google`) -> `GET /proxy/account` -> one `Account(email, "com.google")`; empty array when the proxy is signed out; `null` (original code) when the proxy is unreachable; if signed in but the e-mail is empty the name `youtube.user@proxy.local` is used (`/proxy/signedin`);
  - `hka.g()V` ("add account") -> starts `net.truehosting.ytproxy/com.viitube.proxy.LoginActivity` (the proxy's Google WebView login) instead of the system add-account dialog.
- **Proxy source change**: `LoginActivity` is now `android:exported="true"` in the manifest (needed so the client can start it). Rebuild and reinstall the proxy for this.
- **Signing**: the delivered client is signed with this zip's `debug.keystore` (cert SHA-256 D2266B12...F527). The `11_01.apk` you uploaded carries a different debug cert (A40DA80A...F5DC), so Android will refuse to update over it: uninstall the old client first (app data is lost) or re-sign with your own key.
- **Verified**: apktool rebuild OK, zipalign -c OK, apksigner v1/v2/v3 verify OK, `dexdump` shows the 5 hook call sites in classes.dex and `proxyhook/ProxyAuth` in classes2.dex.
- **NOT verified (no device)**: that the proxy answers the app's `accounts_list` / `get_account_menu` / guide after the account appears (that proxy code exists for `major >= 11` but was only read, never run with 11.01.70); that returning to the app after the proxy's login screen refreshes the account list (expect to press back and tap Sign in again, or restart the app); that nothing else in 11.01.70 reads accounts directly (only `gmr/gmu/ent/hka/heh/hkf` use `AccountManager`; `slh/slj` are Chromium's negotiate auth and unrelated).
- **To test**: install the proxy, open it, sign in (its LoginActivity), then start the client and tap Sign in. If it fails, get `adb logcat` filtered on `ProxyAuth`, `GoogleAuthUtil`, `YoutubeLocalProxy`/the proxy's own log lines `req <mode> ...` and tell me what the Account page shows.

### (proxy-side only, did NOT make sign-in work) Sign-in support added for YouTube 11.01.70 (`11.01.apk`, 2026-12-18; built and installed)
- **Problem**: `YoutubeiEndpoint.SIGN_IN_VERSION` was set to 12, causing version 11 apps (`11.01.70`) to be treated as legacy anonymous clients without sign-in support. `FEaccount` displayed "Signing in is not available".
- **Solution**:
  1. Updated `SIGN_IN_VERSION` in `YoutubeiEndpoint.java` from 12 to 11.
  2. Made `SIGN_IN_ENDPOINT`, `SIGN_OUT_ENDPOINT`, `SETTINGS_ENDPOINT`, and `bytesField` package-private so `YoutubeiResponses` can construct interactive endpoints for legacy `FEaccount` tab links.
  3. Updated `YoutubeiResponses.account()` (`FEaccount` page for 11.x) to attach `SIGN_IN_ENDPOINT` (49706687) when signed out ("Sign in" button) and "Switch account", "Sign out", and "Settings" endpoints when signed in.
  4. Verified via DEX inspection of `11.01.apk` that all protobuf renderer extension IDs for `account/accounts_list` (`ACCOUNT_SECTION_LIST_RENDERER` 77108254, `ACCOUNT_ITEM_RENDERER` 63434476, `ACCOUNT_ITEM` 62381864, `SELECT_ACTIVE_IDENTITY_ENDPOINT` 77196420, `DATASYNC_ID_TOKEN` 77196997, `ACCOUNT_NAME_TOKEN` 77208462) are fully supported and match version 12+.

### Empty notifications page on 15.x FIXED (2026-12-18; `YoutubeLocalProxy-notifications-message.apk`, NOT device-tested) - READ THIS FIRST for notifications
The previous empty page used iconMessageRenderer (228344821), which 15.33.34 does not have in its page contents, so nothing drew. Now messageRenderer 58508690 (icon 264 filled grey bell, title, separate grey subtext) below 16.01. Details in CHANGELOG. New debug key: uninstall the old proxy first.

### Empty notifications page (2026-12-18; `YoutubeLocalProxy-notifications-empty.apk`, NOT device-tested) - READ THIS FIRST for notifications
Target = screenshot 84600. See CHANGELOG (icon 264, copy, chips All/Comments/Mentions with filtering).

### Carousel default REVERTED (2026-12-17; `YoutubeLocalProxy-comments-default-reverted.apk`) - READ THIS FIRST
The carousel hid the comments container on the user's client; default is the small-avatar header row again, carousel is opt-in only. See CHANGELOG.

### (superseded) Native carousel is now the default comments container on 16.40+ (2026-12-17; `YoutubeLocalProxy-comments-carousel-default.apk`, NOT device-tested) - READ THIS FIRST
See CHANGELOG. Fallbacks: no comments / below 16.40 = small-avatar header row. The user's phrase "comments container" was read as the comments box on the watch page (the container of the preview), not the client patch.

### Experimental `carousel` comments box (2026-12-17; `YoutubeLocalProxy-comment-preview-carousel.apk`, NOT device-tested) - READ THIS FIRST
See CHANGELOG. If it blanks the comments, the template is not registered by 16.40.36 or the element needs entity data from the capture; go back to style "". The elements_* zero-state styles already proved a Litho element draws on 16.40.

### Default preview now the small-avatar header row (2026-12-17; `YoutubeLocalProxy-comment-preview-small.apk`, NOT device-tested) - READ THIS FIRST
See CHANGELOG. Styles: "" = small avatar + chevron header row (raw 2), `owner` = slim owner row (16sp), `reply` = header row raw 3 (own mode for the patched client), `box` = description lines.

### Comment preview: card dropped, slim owner row with the card's formatting (2026-12-17; `YoutubeLocalProxy-comment-preview-row.apk`, NOT device-tested) - READ THIS FIRST
The card build drew an empty 16:9 thumbnail area (user screenshot 84585), so `commentCard` was removed. `commentsOwnerBox` (see CHANGELOG) is the default on 16.19+; older clients get the reply-input comments_header row. Exact card geometry (36dp avatar at 12dp, text at 60dp) needs the client patch.

### (superseded) Comment preview as the feed video card row (2026-12-17; built as `YoutubeLocalProxy-comment-preview-card.apk`, NOT device-tested) - READ THIS FIRST for the preview
User (screenshot 84582, Home card: avatar left, bold white title, grey byline): the preview should reuse that, only the font colour changes (grey) and it must not be bold. `YoutubeiResponses.commentCard` + the `card`/default branch in `commentsEntryPoint` (see CHANGELOG). Styles in Settings > Watch > Comments box: Current (card), Slim box (`box`), Reply-input row (`reply`, the earlier comments_header simplebox row), others unchanged. Open: thumbnail space (none sent), whether a card is drawn inside the comments section, tap endpoint in field 7, avatar position (left margin is the card's own, ~12dp; the far-left client patch applies only to the simplebox row).

### Preview avatar far left (2026-12-17; client patch script edited, NOT run)
The screenshot (84581) is a STOCK client (40dp avatar at 16dp, sliders icon), so the proxy cannot move the avatar: no avatar mode has a 0dp start margin. `tools/patch_comments_preview_own_mode.py` has `PREVIEW_LEFT_DP` (0); run it on the 15.33.34 client APK (needs the client APK, not in the zip), then align/sign. The reply input is not affected.

### Comment preview reuses the reply input's row, separately (2026-12-17; proxy source only, built as `YoutubeLocalProxy-comment-preview-reply-row.apk`, NOT device-tested) - READ THIS FIRST for the 15.33 preview row
Request: the collapsed comment preview should reuse the reply input, but as its own thing (not the reply input's mode/avatar).
- Change (`YoutubeiResponses.java`): one builder `simpleboxRow(picture, text, style, button, tapEndpoint)` writes a commentSimpleboxRenderer row (field 12 mode if >= 0, 3 avatar, 4 text, 1 optional submit button, 5 optional tap endpoint). `replyBoxPayload` uses it with `REPLY_SIMPLEBOX_STYLE` (2) and the createCommentReply button; `commentsPreviewSimpleboxPayload` uses it with `PREVIEW_SIMPLEBOX_STYLE` (3) and the open-panel endpoint. Both now send the reply input's 24 px avatar picture (`REPLY_ROW_AVATAR_PX`); before, the preview sent 48 px. Stock default mode (no style) still sends 48 px.
- Separation: mode 3 stays the preview's own mode, so a client patched with `tools/patch_comments_preview_own_mode.py` still sizes it from `simplebox_av_size` / `simplebox_av_left` / `simplebox_margin_*`, never from `reply_*`. The reply box (raw 2) is untouched on the wire.
- NOT done / open: (1) the client geometry. To make the preview look exactly like the reply input the preview dimens must be set to the reply composer's values (24dp avatar, 14sp text via `COMPOSER_SP`, 12dp vertical band, left offset `REPLY_COMPOSER_LEFT_DP`); that is a client patch (`patch_comments_composer_separate.py` / `patch_comments_preview_own_mode.py` constants) and needs the 15.33.34 client APK, which was not in this zip, so it was not touched or run. (2) Built with `tools/build_nogradle.sh` (needs `aapt2 link -A` assets, `/home/claude/build/base.apk`, `usedtools.zip` unpacked); the old `debug.keystore` was missing so a new debug key signs this APK (uninstall the old proxy first). Not installed or run on a device. Compile check: javac on all sources only fails on the missing Conscrypt jar and generated `R` (unrelated). (3) UPDATE: the 16.02+ slim box is no longer the default; it is now the box style `box`. The default is the comments_header reply-row preview from 15.33 on (the first build kept the slim box on 16.02+, so nothing visible changed).

### 15.x account menu rows (2026-12-17; source only, NOT compiled or device-tested)
TV row replaced by Get YouTube Premium (IconType 117); "Help and feedback". Stacked header (avatar above name) is not possible proxy-only: `active_account_header.xml` has a horizontal `account_container`, fixed margins/sizes, and `Lzau` never changes orientation. Chevron is shown by the client from account state (`Lyqe.b`).

### 15.x own-channel gear via the modern header (2026-12-17; `YoutubeLocalProxy-own-channel-gear.apk`, NOT device-tested) - supersedes the two cogwheel entries below
Cause of the invisible gear: v1 header layout = match_parent GridLayout; the match_parent title fills the row and the gear column lands off screen (row still grows 48dp = the gap seen). The text link gear was too small and not at the right (user: must be an icon, far right). Chosen route (user): modern header with the app's real gear. Mechanism (client 15.33.34): `Lmqs.a` -> `Lavrb.c == 55` (oneof, class Lbewl) = `channel_header_v2_layout` + `channel_header_info_v2`; Lbewl holds extension 0xddd4110 = `ChannelReelAvatarRenderer` {1: Lbgjz avatar, 2: endpoint (avatar tap, unused)}. The proxy sends that instead of field 9 for the own channel on < 16 apps, plus field 39. `build.sh` lesson: a javac error did not stop the build and an incomplete APK was signed once; the script now aborts on compile errors (keep that check). A far-right gear needs a client layout patch (title width) - not done.

### 15.x own-channel cogwheel, second attempt (2026-12-16; `YoutubeLocalProxy-cogwheel-link.apk`, NOT device-tested) - supersedes the "15.x own-channel cogwheel" entry below
Result of the first attempt (field 39): the client DID take it (header got 48dp taller; field 39 = `Lavrb.q`, mask 2 on `Lavrb.b`, verified), but nothing was painted and taps did nothing; screenshot pixels in the area were exactly the panel colour. Cause not found (bitmap, tint `ytIcon1` = #909090 in all themes and the code were all fine). The user wants a separate button unrelated to the header block, so it now uses the header link row instead (see CHANGELOG). Other facts found: the `Lavrb` entries' names must be assigned after skipping `oneofCount*2 + hasbitCount` objects; oneof message entries take only the class, repeated message entries take name + class. Verified mapping: 6 e(String name), 15 k(links Lavqv), 18 m(subscribe Lavrd), 25 g(banner Lbgjz), 39 q(endpoint).

### 15.x own-channel cogwheel (2026-12-16; `YoutubeLocalProxy-channel-cogwheel.apk`, NOT device-tested)
Request: a cogwheel on the signed-in channel when viewing it (screenshot 84468: the empty spot at the right of the header). The client already draws one: `channel_header_info*` layouts contain `profile_editor_icon` (ic_settings_grey, 48dp, content description "channel settings"), shown by `Lmqs.a` iff `Lavrb` (c4 header) has an endpoint (`Lawhw`) in the field with presence bit 33 = FIELD 39 (derived from the protobuf-lite info string, unverified on a device). We send field 39 = browseEndpoint `FEchannel_settings` (same target as the 16.x cogwheel; it answers HTTP 400 on purpose, see YoutubeiEndpoint.browse). If no icon appears, field 39 is wrong: re-decode `Lavrb` (`tools/pbdec3.py Lavrb`; note the names list starts after oneofCount*2 + hasbitCount entries) and look at the entry with hasbit index 33. Also: the 15.x branch writes raw field 22 for MANAGE VIDEOS although field 22 is also the subscriber-count text; not touched.

### Subscriptions bar sizing is controllable from the proxy (2026-12-16; `YoutubeLocalProxy-subs-larger-bar.apk`, NOT device-tested) - READ THIS FIRST, supersedes the grid notes below
Target = screenshot 84466 (one scrolling row, big round pictures, names under, blue ALL). The earlier belief "the avatar size is fixed by the client layout" was wrong: `Lmsi.a(Lapgy,Object)` sets the avatar size per item from the bar style. The proxy's `channelListSubMenuRenderer` style (field 2, message {1: enum}) is copied by `Lmst` into each avatar item. Raw enum -> size: 0/1 = 36dp small, 2 = 40dp (names hidden), 3 = 60dp "larger" with the name under the picture (container 72dp). Change: `ChannelBarProto.withLargerTitles()` (raw 3) used for the Subscriptions bar on 15.33+; Trending keeps raw 2. Everything shown (pictures, names, order, ALL) still comes from the proxy; the client only lays it out. Grid (`subs_channel_shelf`) is now default OFF and can be deleted later. If 60dp is too big/small, only a client dimen patch can change it (`channel_list_sub_menu_larger_avatar_size`).

### Client 15.33.34 findings for the Subscriptions channel strip (2026-12-16, from YouTube_Vanced.apk; built as `YoutubeLocalProxy-subs-grid.apk`, NOT device-tested) - READ THIS FIRST
Goal (screenshot 84441): one scrolling row of round channel pictures with names under them and a blue ALL at the right, WITHOUT the client's own channel bar (`channelListSubMenuRenderer`, class Lavxx). Result of the dex analysis (tools: `dexdis.py`, `scan.py`, `arsc.py`, `axml.py`, plus `pbdec3.py` written for this, decoding protobuf-lite info strings):
- `shelfRenderer` + `horizontalListRenderer` (51431404, Layor) is NOT horizontal in this client: `Lapnw`/`Lapqm.a(Layor)` make it a collapsible vertical shelf, default 3 visible rows + expand chevron (this is what screenshot 84443 showed). The Library "Recent" carousel is horizontal but is bound to the item-section identifier `library-recent` and the watch-history model (`Lmcw`), so it cannot hold channels.
- `videoCardRenderer` can only open a watch page (nav field 7), so it cannot open a channel.
- Renderer union `Layot` (shelf/list items) and grid item union `Laykx` (field numbers decoded): channelRenderer 50794305 (row layout), gridChannelRenderer 60373547 (`Layjp`, layout `grid_channel_item`: circle `channel_avatar_size` 48dp, name centred under it, 16dp margins). Shelf content union `Lbfkq`: horizontalList 51431404, gridRenderer 51805506 (`Laykr`, vertical grid, columns from `grid_shelf_num_columns` = 2..5 by screen), verticalList 57988071.
- Resource sizes: `channel_list_sub_menu_small_avatar_size` 36dp (used by the native bar), `..._larger_avatar_size` 60dp (exists, unused), `channel_avatar_size` 48dp.
So no proxy-only way to get one scrolling row exists except the native bar; the grid is the closest non-native look. Native bar bigger icons would need the client resource patch (`tools/patch_subscriptions_avatar_size.py`), which the user declined.
Implementation: `YoutubeiResponses.videoListWithChannelShelf` (GridChannels / GridChannelCard classes), `VideoListProto.ShelfRenderer.Contents.setGrid`, `ChannelAvatarEndpoint` for the pictures. Unverified: whether the grid shows all rows or collapses, spacing, and whether the blue ALL card looks right.

### BUILD WARNING (2026-12-16) - READ BEFORE BUILDING: package the assets
The no-Gradle recipe MUST call `aapt2 link ... -A app/src/main/assets ...` (BUILD_RESULT_2026-12-03.md does not say so). Two APKs built without it had no po_token.html, ejs_*.js, n_solver.js, zero_state*.bin: the proxy then waited ~13 s for the PoToken page, the client timed out after 15 s (`Problem fetching player response`) and NO video played. Verify every build with `unzip -l <apk> | grep assets` (expect 11 files). Fixed build: `YoutubeLocalProxy-assets-fix.apk`. The Subscriptions channel shelf (`subs_channel_shelf`) now defaults OFF: 15.33.34 draws channelRenderer items in a shelf as vertical rows with an expand arrow, so the horizontal strip needs the client APK (renderer/layout lookup) - open.

### Subscriptions channel strip as a proxy shelf, no client channel bar (2026-12-16; built as `YoutubeLocalProxy-subs-channel-shelf.apk`, NOT device-tested) - READ THIS FIRST for the Subscriptions strip (supersedes the entry below for 15.33+)
Request (screenshot 84441, target = round pictures ~50dp with the name under each, blue ALL at the right; answer to "what is native": do not use the client's built-in channel bar at all). The shown screenshot is YouTube's own response (Bulgarian "ВСИЧКИ" / "Видеоклипове и публикации"; the proxy sends English), i.e. the target look, not our output. The pivot bar in it is from a spoofed client (16.x+), ignore it.

**Built.** `YoutubeiEndpoint` (FEsubscriptions) passes `channelShelf = atLeast(15,33) && subs_channel_shelf (default true)` to `YoutubeiResponses.videoList(..., channelBar, channelShelf)`. `videoListWithChannelShelf` sends no `subMenu`: part 0 of the tab is a `shelfRenderer` with a `horizontalListRenderer` of `channelRenderer` items (picture = `/proxy/avatar/...png` 192 px circle from `ChannelAvatarEndpoint`, name fields 3 and 9, navigation = channel browse endpoint), followed by the video section whose first section header is the "Videos only" dropdown. `ALL` = last item, name coloured `IconEndpoint.BLUE` (new `ChannelRenderer.setRawName`), picture `/proxy/icon/transparent.png`, opens `FEchannels`. Setting added in Layout (SettingsActivity); turn it off to get the old client bar.

**Why not cards.** `videoCardRenderer` (the Library Recent card, `VideoCardProto`) only has a watch navigation (field 7 navId), so it cannot open a channel; a channelRenderer has a browse endpoint.

**Unverified (no client APK in this container).** Nothing was run. How 15.33.34 / 16.x draw a channelRenderer inside a horizontal list is unknown: it may be a row-style card (picture left, name right), a different size, or fail to show; the shelf has no header (none is sent). Next step: install, open Subscriptions, and report what it draws. If the layout is wrong there is no proxy-side way to get "name under a round picture" except the client's own bar (setting off); the other route would be a client layout patch.

### Subscriptions bar: channel icons made by the proxy (2026-12-16; compiled and built as `YoutubeLocalProxy-channel-avatars-proxy.apk`, NOT installed or device-tested) - READ THIS FIRST for the Subscriptions channel bar
Request: on 15.33+ the Subscriptions page should use larger channel icons like the Trending page, done fully by the proxy, not the client.

**What Trending does.** `YoutubeiEndpoint.categoryBar` points each bar entry at `http://127.0.0.1:8080/proxy/icon/category_<Name>.png`, a 176 px circle that `IconEndpoint` draws and serves. The Subscriptions bar (`YoutubeiResponses.videoList(..., channelBar)`) instead passed YouTube's own avatar address from the guide (usually `=s48`/`=s88`) and `ChannelBarProto` only *declared* 192x192, so the client received a small picture whatever the declaration said (PATCH_NOTES_subscriptions_blue_all.md claimed 192 px sources; the URL was never changed).

**Change.**
- New `ChannelAvatarEndpoint` (registered `/proxy/avatar/*` in `ProxyServer`). Path = URL-safe Base64 (no padding) of the avatar URL + `.png`; `ChannelAvatarEndpoint.proxyUrl(url)` builds it. It fetches `s240` (falls back to the original URL), centre-crops square, scales to 192x192, masks to a circle that fills the picture, serves PNG, caches in `DiskCache` area `avatars` (16 MB). Failure -> uncached grey circle. Only https hosts ggpht.com, *.googleusercontent.com, *.ytimg.com, youtube.com are fetched (rejects `user@host` tricks).
- `YoutubeiResponses.videoList` (channel-bar overload): `AppVersion.current().atLeast(15, 33)` -> every channel avatar goes through `proxyUrl`. The blue `ALL` entry keeps `/proxy/icon/transparent.png`. Below 15.33 nothing changes.
- `ChannelBarProto` still declares 192x192 (shared with the Trending bar, left alone); only its comment changed.

**Not done / unverified.**
- Build: done with `usedtools.zip`, recipe and checks in `BUILD_RESULT_2026-12-16_channel_avatars.md` (compiles cleanly, signed with the project debug key, v1/v2/v3 verified). Same key as earlier proxy builds, so it installs over them.
- Not run on a device. The PNG is now a real 192 px circle, which fixes the "small source" problem, but the on-screen diameter is still decided by the 15.33.34 client layout (`channel_list_sub_menu_avatar`, dimens `channel_list_sub_menu_larger/small_avatar_size`, both 36dp per `tools/patch_subscriptions_avatar_size.py`). If the icons look the same size as before, the proxy cannot enlarge the view and the only route is that client resource patch (the user asked not to use it, so it is not applied). The client APK was not in this zip, so the layout was not inspected.
- The `FEchannels` ("ALL") list page and watch/feed avatars are unchanged.

### Home + watch page thumbnails edge-to-edge on 16.x (2026-12-09) - READ THIS FIRST for the video card layout
Status: proxy source changed and APK built (`YoutubeLocalProxy-home-watch-fullbleed-style.apk`); NOT installed or tested on a device.

**Request.** Thumbnails on Home (and the watch page's Up next list) must touch the screen sides like the target screenshot (82847); 82849 showed a 16dp gap. The user said the layout should be decided by the server from 16.01 on, not by the client.

**Result in one line.** `videoWithContextRenderer` (ext 89018663) has a **field 26**, a message `{ 1: style enum }`. Style **5** makes the 16.x client use layout `video_with_context_full_bleed_isolated`; without it the client uses `video_with_context`, whose thumbnail has 16dp margin/padding. `wideCard(..., fullBleed)` now writes `d2 01 02 08 05` (field 26, length 2, field 1 = 5).

**What was wrong before.** `wideCard` wrote varint fields 20 and 22 ("full-bleed style"). They were guesses with no source in the project. In the real schema field 20 is a text message (`u`, Larfj) and 22 does not exist, so they did nothing. They are removed. The earlier experiments (one continuous section, HOMEPAGE_FULLBLEED_*, HOMEPAGE_LAYOUT_REVERT_*) never touched the real cause.

**How it was found (reproducible, input = `com_google_android_youtube_local_16_40_36.apk`, scripts in `tools/apk16_analysis/`, disassembler `tools/dexdis.py`).**
1. Unzip `classes*.dex` and `resources.arsc`. `arsc.py` -> resource names/ids. Searching the names showed six card layouts: `video_with_context` (0x7f0e069f), `_compact_row` (0x7f0e06a0), `_full_bleed_isolated` (0x7f0e06a2), `_half_bleed` (0x7f0e06a4), `_linear_feed_tablet` (0x7f0e06a5), plus `video_feed_entry_full_bleed` (0x7f0e068a, other use). So the client can do full bleed; the question was what selects it.
2. Searching the dex for those ids as `const` found six tiny factory methods in `Lekp;` (classes3.dex): `cP`/`cQ` -> compact_row, `cR` -> full_bleed_isolated, `cS` -> half_bleed, `cT` -> linear_feed_tablet, `cU` -> video_with_context. Each returns a view holder (`Lnga`, made by `Lnxy.b(layoutId)`).
3. Those are reached through Dagger providers. `Leko.a()` registers marker classes: `Lnfx`->aK, `Lnfy`->aL, `Lnfs`->aM, `Lnfr`->aN, `Lnft`->aO, `Lnfu`->aP, `Lnfv`->aQ, `Lnfw`->aR. The ids assigned in `Lekp` (101..108) and the packed-switch in `Leko.get()` map them to factories: Lnfx(101)->cT tablet, **Lnfy(102)->cU video_with_context (default)**, Lnfs(103)->cN, Lnfr(104)->cM, Lnft(105)->cP compact, Lnfu(106)->cQ compact, **Lnfv(107)->cR full_bleed_isolated**, Lnfw(108)->cS half_bleed.
4. Who picks the marker class: `Lngd.oD` (classes4.dex) binds `Lawig` (searching `Lawig;->` by method showed it as the only big user). Lawig is videoWithContextRenderer. In portrait (`Lngd.g()` != 2, 2 = landscape tablet path), if hasbit 0x2000000 of `Lawig.b` is set, it reads `Lawig.x` (`Lawih`), takes `Lawih.b` (int enum), runs it through `Lanhn.bp(I)` and subtracts 1 (0 stays 0): bp maps raw 0->1, 1->2, 5->6, 6->7, 7->8, 8->9, 9->10, other raws -> 0. The result is compared: **5 -> Lnfv**, 6 -> Lnfu, 7 -> Lnft, 9 -> Lnfw, anything else -> Lnfy. With the bit unset: tablet check, else Lnfy. So raw value 5 gives full_bleed_isolated (raw 5 -> bp 6 -> style 5).
5. Field numbers: the protobuf-lite info string in `Lawig.dynamicMethod` (classes2.dex) was decoded by hand (header: flags 1, 27 fields, 1 hasbit int, field numbers 1..32; entries are `[fieldNumber, type, hasbitIndex]` and consume the object names in order). Result: the field `x` (Lawih) has hasbit 25 = 0x2000000 and **field number 26**; `Lawih` has one enum field, number 1. Other fields matched the proxy's existing proto (1 title, 3 thumbnail, 13 trackingParams `q`, 14 videoId `r`, 16 `g` avatar), which confirmed the decoding.
6. Layout check: `axml.py` on `res/layout/video_with_context.xml` shows the thumbnail `<include>` with `layout_marginTop` 16dp and `paddingStart/End` 16dp (the gap in 82849). `video_with_context_full_bleed_isolated.xml` has no such margin/padding.
7. Serialization checked with a throwaway probe (VideoWithContextRenderer + `addRawField(26, {08 05})` -> `... d2 01 02 08 05`). APK built with the recipe of BUILD_RESULT_2026-12-03.md; dexdump shows the new `wideCard(...ZZ)` signature.

**Where it is applied (`YoutubeiResponses.java`).** `wideCard(video, avatar, now, sep, withAvatar, fullBleed)` writes field 26 when `fullBleed && AppVersion.current().hasModernLayoutFamily()`. fullBleed = true for `browseFeedVideo` (Home feed and the spotlight card), `relatedShelf` and `relatedSection` (watch page Up next/related). false for search results (`search()`), which keep the inset layout; flip the last argument of `wideCardBytes` there to change that.

**Not verified / next steps if it looks wrong.**
- Nothing was run on a device; only 16.40.36 was read. 16.01-16.39 and 17.x may map the enum differently (check `Lanhn.bp` and `Lngd.oD` in that dex the same way).
- How the full-bleed layout draws avatar, title, byline, 3-dot menu with the proxy's data (Lnfv also gets a title typeface, see `instance-of Lnfs/Lnfv` in `oD`). If wrong, try raw 9 (half bleed) or 7/6 (compact rows) and compare.
- Landscape/tablet (`g()` == 2) ignores the style and uses its own layouts.
- Attribute decoding in `axml.py` covers only common attributes (others print as attr ids).

### Comments box (16.02+, proxy only): top-comment preview row (2026-12-10; built as YoutubeLocalProxy-comments-top-preview.apk, NOT device-tested) - READ THIS FIRST
User (screenshot 82865.png): make the 16.02+ server-side-only comments container look like the image (dark box, "Comments 18K", chevron at right, commenter avatar + grey one-line preview).
- Changed `YoutubeiResponses.commentsEntryPoint` / `commentsBoxSection`: the avatar row now shows the first comment's author avatar and `commentPreview(text)` (colour 0xFF909090, regular weight) instead of the own avatar + "Add a comment..."; with no comments it still falls back to the own avatar + "Add a comment...". Row tap = same showEngagementPanel as before.
- NOT done (no server field known, see the 16.x analysis section below): the dark box fill, the up/down chevron at the right, the 12sp text size (owner title is 16sp), the 24dp avatar. Run colour on the owner title is unverified.
- Built with usedtools.zip (aapt2, javac via `java -m jdk.compiler`, d8 --min-api 9, zipalign, apksigner debug key; verified v1/v2/v3, package net.truehosting.ytproxy 0.5). Not run: install, on-screen test. Text size (16sp vs 12sp) still open: needs the 16.40.36 client APK to look for a smaller owner/row layout.

### Comments "Client side container" OFF: separators removed, font size NOT done (2026-12-10; built, NOT device-tested) - READ THIS FIRST for the proxy-only comments box
User (screenshots 82881 now, 82865 target): remove the line between "Comments" and "Add a comment...", and make "Add a comment..." as small as the preview text of the client-side container.
- **Lines (done, `YoutubeiResponses.commentsBoxSection`)**: description renderer field 7 = 1 hides the layout's `bottom_separator` (`Lnrm.h`, `Lanhn.cn`); owner field 19 = 0 removes the owner background's top separator (`Lnee.d` builds a LayerDrawable from enum fields 19 top / 20,21 bottom; `Lanhn.cm`: raw 0->1, 1->2, 2->3, 3->4, 4->5, only 3 draws the top line, 3 or 4 the bottom). Field numbers come from the protobuf-lite info strings of `Lavdh` (owner: hasbit 7/8/9 = fields 19/20/21) and `Lavdp` (field 7, hasbit 3), decoded by hand like the Lawig one. The bottom line under the owner row stays. Spacing is unchanged (the hidden separator keeps its 16dp margin).
- **Font size (NOT done)**: the preview text is `textAppearanceCaption` 12sp grey (`comments_header` simplebox); the owner title is `textAppearanceSubhead` 16sp white in `slim_owner_default`, `_with_sponsorship` and `_autotagging` alike, and the title runs have no size. The only 12sp text in the owner layouts is the subscriber-count line (`channel_subscribers`, 12sp secondary), which is only filled from a subscribe-button message (`Lavdj` ext 55419609 -> `Lavgy` fields 20/23); `Lned.run` then also makes the Subscribe button visible, so it was not used. Options that remain: (a) accept 16sp; (b) use the autotagging owner layout (owner field 18 = 2 -> `Lanhn.cl` 3 -> `slim_owner_autotagging`: 24dp avatar at 20dp, 48dp row, no background separators) and patch only that layout's title appearance in the client (`slim_owner_autotagging.xml`, 4-byte attr change) - this needs a client patch, which the user asked to avoid for this container.
- Build: `YoutubeLocalProxy-comments-container-no-lines.apk` (recipe of `BUILD_RESULT_2026-12-03.md`; `javac` via `java -m jdk.compiler`).

### Comments: "Client side container" setting + proxy-only container (2026-12-10; compiled, built, NOT device-tested) - READ THIS FIRST for comments
User: reuse the comments-disabled elements, put the signed-in channel avatar and "Add a comment" on the right, with a darker box behind it, no client patch; keep the current client-side container as an option. Done as Settings > Layout > "Client side container (comments)" (`client_comments_container`, default true = old behaviour). When off (16.19+): `YoutubeiResponses.commentsBoxSection` = one slimVideoMetadataSectionRenderer (216561405; description renderer 217570036 as the "Comments  18K" line, slim owner 119170535 as the avatar + "Add a comment..." row; field 3 of the owner = the same showEngagementPanel endpoint bytes as the preview; bools 8 and 239610506 true as in the disabled row). Why this renderer: layouts read from the 16.40.36 APK (`axml.py`): `slim_owner_default` = 32dp avatar at 16dp start + title (Subhead, primary text colour) + optional subscribe column, background attr `topAndBottomSeparator`; `slim_video_description` = Body2a secondary-colour text. Neither has a darker fill, so the requested darker box is NOT produced; no server-driven field for a box colour was found. Other things unverified: spacing, the title line placement, and that the owner row click opens the panel (field 3 on slimOwner may only accept a browse endpoint). If the row is wrong, the fallback is the ON setting.

### Comments container: what the server can and cannot control on 16.x (2026-12-09; analysis only, no proxy change)
User wants the look of screenshot 82865 ("Comments 18K", chevron at the right, 24dp avatar at 16dp left, grey one-line preview) from the proxy alone, not from `patch_comments_container_16_40.py`. Read from `com_google_android_youtube_local_16_40_36.apk` (note: this APK already has that client patch applied: the dex case for style 3 in `Lxxz.i` uses `comment_avatar_size_compact` 0x7f070293 and `-4dp` 0x7f0705ef, and `simplebox_margin_top` is 4dp). Presenter `Lxyc.oD` binds the header message `Laqgg`: field d = title text, e = count text, f = sort menu (ext 76818770 -> `Lavdw`), c = simplebox (`Laqgy` -> `Laqha`: e avatar thumbnail `Lavny`, d style enum via `Lanhn.co`, f preview text `Larfj`). That is everything the server sends. `Lxxz.i` picks avatar size and margins from the style enum only, from client dimens: default (raw 0/1) = 40dp avatar, 16dp left, top 8dp, bottom 8dp (stock); reply (raw 2) = 24dp avatar, 32dp left; style 3 = 40dp avatar with 16dp top/bottom in stock (24dp, -4dp/8dp only with the client patch). The sort anchor `Lxth.a` only shows/hides the view and sets a content description; its icon (tune in stock, chevron after the patch), the title/count text appearance and the preview text size are fixed in `res/layout/comments_header.xml`. Therefore a stock client cannot show the chevron icon, the Body2 title/count or a 24dp avatar at 16dp left from server data; no mode gives 24dp at 16dp. Possible server-only partial: send style 0/1 (40dp avatar at 16dp left, 8dp spacing). Untested idea: the proxy serves a composited avatar image (24dp circle on a transparent 40dp canvas) through a local URL; text would still start 8dp further right than the target.
UPDATE (user: on 16.40.36 the real server sent a self-contained compiled UI blueprint in the /next response): the client does have that path. `elementRenderer` is extension 153515154 (0x9267492), message `Laqyh` (classes2.dex; protobuf-lite info decoded: field 3 message `d`, field 4 message `g`, field 5 bytes `e` = trackingParams-like bytes read by `Lxqe.f`, field 9 message `c`). In the comments section the item union `Larte` (field 0x9267492 next to commentThread 0x3b66809, handled in `Lxqe.f`, `Lxsq.f/h`, `Lxts.a`) accepts it and renders it through `Lajkd.a(Laqyh)` (Litho). What is NOT known: the contents of Laqyh fields 3/4/9 (component type/template bytes compiled by YouTube's server) and which components the 16.40.36 client registers. The proxy has no code for it and the project holds no captured sample. Needed to build it: a real 16.40.36-client /next response that contains the comments elementRenderer (Mod Menu -> Protobuf dump support / Force dump), or a pass-through of the real server element. Not attempted blind: a wrong template only crashes or blanks the section.
UPDATE 2: user supplied `sample.json` (hand-written guess, web-style JSON: engagementPanels/elementRenderer.newElement.type.componentType.model.commentThreadModel/properties.layoutProperties + frameworkUpdates.entityBatchUpdate) and asked to build from it if the client can render it, with a temporary "Client side container" option keeping the current container. Checked against the 16.40.36 dex: the wire schema of the element does not match that JSON. `Laqyh` (elementRenderer): 3 = `Laqyi` {4 message (required), 6 bool, 10 bool, 13 string, 15 string, 17 message, 18 bool, 19 message}, 4 = unknown message, 5 = bytes, 9 = `Laqyj` {1 bool, 2/3/4 uint32}. It is rendered by Litho (`Lajkh.e` -> `Lsth.b`); there is no field that obviously holds componentType/model/properties/entity keys, and the names are stripped so none of the sample's names can be confirmed. Decision: no proxy code, no toggle added yet (an OFF path with no valid blueprint would only blank the comments section). When a real dump exists: add a Mod Menu switch "Client side container" (default ON = current behaviour) and build the OFF path from the dump.

### Library Downloads row tap (2026-12-09; built, NOT device-tested)
User: Downloads on the Library page cannot be clicked. Cause: the row had no navigation. Now `offlineEndpoint` (51958981, empty) is sent via `setRawNavigation` (AccountTabLink field 4). UPDATE: offlineEndpoint works on 16.40/17.03 (user) but crashed 15.33.34; the 15.33.34 dex shows its own Downloads link is `downloadsPageEndpoint` 167315449 (empty `Laxjp`), now sent for major < 16 (fix built, not device-tested; crash site inferred from the dex, no logcat). Unverified (original note): that the client opens its Downloads screen from an empty offlineEndpoint; if a tap still does nothing, the endpoint probably needs fields (read `Laiui` in the client dex) or the row needs a browse endpoint such as FEdownloads. The "4 videos" subtitle is still a placeholder.

### Comments disabled, fourth iteration: own container, no avatar slot (2026-12-09; proxy source change, NOT compiled, NOT device-tested) - READ THIS FIRST; supersedes the third iteration below
User: remove the avatar space at the far left of "Comments are disabled. Learn more"; comments-enabled must not change. Cause: the third iteration used the comments_header simplebox, and the 16.40.36 client reserves an invisible avatar slot there (text ~72dp in); that cannot be removed from the proxy while the simplebox is used. Now the comments-off branch of `YoutubeiResponses` sends a header-only section whose header is a plain `itemSectionHeaderRenderer` (61393757) with the same runs as title (white "Comments are disabled. " + blue tappable "Learn more"). Unverified: text size (likely the title style, larger than the 12sp caption), grey header background, whether a divider is drawn under a header-only section (earlier notes say it is not), and whether the 16.40.36 client keeps the run colour and navigation in a plain section title. Fallback if it looks wrong: restore the simplebox row from the third iteration, or ship a client patch that collapses the avatar slot when the picture is missing (needs the 16.40.36 APK, not in this zip). Built 2026-12-09 as `YoutubeLocalProxy-comments-disabled-own-container.apk` (see `BUILD_RESULT_2026-12-09_comments_disabled_own_container.md`; tools from `usedtools.zip`). Not run: install, on-screen test. UPDATE (screenshot 82842): the bold flag did not thin the title, so on 16.19+ the row is now a description renderer inside an expanded slimVideoMetadataSection (same container the Description panel uses; regular weight, left aligned); the plain section title remains for older clients. Unverified: padding, size, background, divider, tap on Learn more. Both runs are still sent with bold = 0 (user: text must not be bold; whether the client's title style still bolds it is unverified). Known gap: a plain section title has no text-size field in the proxy's TextRun, so the old row's 12sp size and grey header background cannot be matched server side.


Android app (NanoHTTPD, port 8080) that answers the InnerTube API for old YouTube Android apps and
fills it from other sources. Source: `app/src/main/java/com/viitube/proxy/`; hand-written protobuf
classes in `proto/` (never regenerate the whole directory with `tools/protoc_java.py`).
Per-change history: `CHANGELOG.md`. App/APK analysis: `tools/apk_check/`.

### Comments disabled, third iteration: header simplebox row (2026-12-09; built, NOT device-tested) - READ THIS FIRST; supersedes the two sections below
User: smaller text, no black box, white text with blue "Learn more", fully server side. The message-item approach had no background (black box) and 16sp text. Now `YoutubeiResponses` (comments-off branch) sends a header-only section: comments_header (105977417) with only field 2 (simplebox 93764576: field 4 = runs white "Comments are disabled. " + blue "Learn more", field 5 = URL endpoint of the Learn more page). `Lxxz.i` shows the row (12sp caption, header grey background, divider `0f4e` directly under it); empty title and count hide the 48dp title row (`Lxxz.e`). Style field 12 unset. Known trade-offs: text starts ~72dp from the left (invisible avatar slot), tap on the whole row opens the URL. Alternative: field 12 = 3 gives a 56dp indent but 16dp above / 28dp below. Output `YoutubeLocalProxy-comments-disabled-row.apk`; build recipe as in the sections below. Unverified: field 5 URL endpoint type, spacing, indent.

### Comments disabled, second iteration: header-less, fully server side (2026-12-09; built, NOT device-tested) - supersedes the banner approach of the section below
Request: divider close to the text, same distance as above, no client reliance. The title row of comments_header has a native 48dp min height, so the header is gone now: the comments-off branch of `YoutubeiResponses` sends a body-only section with one message (58508690): text = field 1 (runs "Comments are disabled. " + blue tappable "Learn more"), style field 8 = {1: 4} = `message_item_horizontal` (16dp padding all around; `Lfyk.d`: raw 2 banner, raw 4 horizontal, else default). Text is centred by the client (no left alignment possible from the proxy). Unverified: divider under a header-less section, actual spacing, horizontal-layout text offset. Fallback styles: {1: 2} banner (8dp margins; the banner has a background attr, may draw a box with text), {1: 0} default. Output `YoutubeLocalProxy-comments-disabled-server-side.apk`; build recipe as in the section below.

### Comments disabled: gap under the text (2026-12-09; proxy source change, built, NOT device-tested) - READ THIS FIRST for the "Comments are disabled." line
Request (screenshot 82830.png): remove the large gap between the "Comments are disabled. Learn more" text and the divider under it, **without modifying the comments container** (no client patch of `comments_header.xml` or its dimens; the normal preview must stay as it is).
- **Where the line is built**: `YoutubeiResponses` watch page, branch `commentEntry == null && sortable`. The text is the comments_header title (fields 1/10, runs "Comments are disabled. " + blue tappable "Learn more"); a header-only section draws no divider, so the section also holds one body message (ext 58508690).
- **Cause of the gap (client 16.40.36, read from the dex with `tools/dexdis.py`)**: the header title row `0x7f0b03b2` has `minHeight` = `comment_section_title_min_height` 48dp (native, left alone). The body message is bound by `Lfye.d(Lajuz;, Lfyj;)`: text view shown only if message field 1 is present (hasbit), so the earlier "empty text" still kept one line; the default layout `message_item_default` adds paddingTop 8dp + paddingBottom 16dp. Together about 46dp. `Lxxz` (comments_header binder) shows the simplebox row (`i()`: container min 40dp text height, divider `0x7f0b0f4e`) only for a preview, which is the same height, so it is no way out.
- **Change**: the body message now has no text and message field 8 (`Latkr.g`, the style message) = {1: 2}. `Lfyk.d` maps the style raw value (`Lamac.bz` = raw+1, minus 1) to the layout: 2 = `message_item_banner` (`Lfyg`, `Lekp.dl`; margins 8dp top and bottom, wrap_content, children gone), 4 = horizontal (`Lfyi`, padding 16dp), others = default (`Lfyh`). Expected extra height now 16dp (was about 46dp). Schema numbers come from the protobuf-lite info strings of `Latkr` (1 text, 2/7 oneof icon/image, 6 subtext, 8 style) and `Latks` (1 enum); the info-string reading is hand-decoded, so the field numbers are the first thing to check if the layout does not change.
- **Not done / unverified**: nothing run on a device. Not checked: that the banner message really draws no background box with zero content height, that the divider still appears under it, and the final distance on screen. If the divider disappears, go back to the default style (remove field 8) and accept the 24dp padding (text absent) or find another body item. The remaining 48dp title row cannot be shrunk from the proxy.
- **Build**: the no-Gradle recipe of `BUILD_RESULT_2026-12-03.md` worked in this container (aapt2 compile/link with the manifest copy at `com.viitube.proxy` + `--rename-manifest-package`, `--java gen`; javac with `-g:none`; `\x00\x10MethodParameters` renamed to `XethodParameters` in the .class files; d8 `--min-api 9`; conscrypt `jni/<abi>` libs added as `lib/<abi>`; `resources.arsc` and png stored; zipalign -p 4; apksigner with `debug.keystore`, v1/v2/v3 verified). Output `YoutubeLocalProxy-comments-disabled-compact.apk`.

### 16.40.36 panel drag handle (2026-12-07; source change only, NOT compiled, NOT device-tested) - READ THIS FIRST for panel dragging
User: the Comments/Description panel header on 16.40.36 is no longer draggable (no handle, flat white header; before: rounded top, handle, bold title). Cause found in the client dex: `Lnzv.a` calls `Loao.c(Lnyu.v(), true, header_container)`; `Loao.c` rounds the top corners and shows `arrow_drag_handle` only if the first flag (`Lnxb.v()`) is true. `Lnxb.v()` reads the panel message `Larav` (axte in the proxy): false if field 4 (`Laras`) is present with enum value 2; otherwise, with the experiment flag off (default), true only when **field 13 enum == 1**; with the flag on, true unless it is 2. The proxy never wrote field 13. Fix: `YoutubeiResponses.panel` writes field 13 = 1 for major 16. The bold "Description" title of the old screenshot is the `new_engagement_panel_title_header` layout (`Loam.u`), not touched here. Tools used: `tools/dexdis.py` (mini dex disassembler written this session, no apktool in the container). Rebuild the proxy APK with the recipe in `BUILD_RESULT_2026-12-03.md`, then check on 16.40.36 that the handle shows and the header drags; if the handle shows but dragging does nothing, the next place to look is `Loeu`/`Lofl` (drag controller, `Loem.c()` decides handle visibility there).

## STATE AT THIS HANDOFF (merge of the 7z tree and the own-channel zip)
Base = `YoutubeLocalProxy-main.7z` (new description behaviours, 17.03 library page). Merged in from
`YoutubeLocalProxy-source-own-channel-buttons.zip`: own-channel buttons and import/export. Then crash
fixes found from device logs. Nothing below was run on a device by this worker: **all of it is untested**.

### What was merged / changed (also in CHANGELOG.md)
1. **Own channel buttons (16.x/17.x)**: EDIT CHANNEL / MANAGE VIDEOS under the subscriber count, c4 header
   field 48 (repeated, each holds buttonRenderer ext 65153809, label field 5). New
   `proto/HeaderButtonProto.java`, `VideoListProto.C4Header.addButton`, used in `YoutubeiResponses.channel`.
   Apps older than 16 keep the 7z's old fields 21/22 (`channelHeaderButton`). Blue outline: style is
   written to **field 1** of the buttonRenderer (field 2 is the *size* enum 0..5; writing the style there drops the
   outline) via `HeaderButtonProto.BLUE_OUTLINE_STYLE = 20` (found on a device). Each button also carries a
   navigationEndpoint (field 9, urlEndpoint ext 49679253) opening YouTube Studio (edit channel / videos).
2. **Import/export of sign-in data + settings**: `DataExport.java` (system file picker on 4.4+, path dialog
   below), Settings -> Data buttons (replaced the 7z's Downloads-only buttons), `Config.replaceAll`,
   `YouTubeAuth.reload`, `WRITE_EXTERNAL_STORAGE` (maxSdk 18). `CrashApplication`'s automatic sign-in
   backup (`YouTubeAuth.exportData`) from the 7z is kept.
3. **Client version detection** (`YoutubeiEndpoint`, client version helper): the user-agent fallback now only
   matches `youtube/<ver>` (it used to take the first number in any UA, e.g. "Mozilla/5.0"). Requests with
   no version reuse the last real version seen (`lastClientVersion`), else 17.03. Made while chasing a
   pivot-bar crash that turned out **not** to be the cause; harmless, kept.
4. **Account menu icons (17.x branch, "as 17.03 draws it")**: restored the zip's ids because the 7z's ids
   crashed the app with `Resources$NotFoundException #0x7f04085a` when tapping the header account icon:
   Premium 456, Purchases 4, Time watched 655, Help 513, YouTube Music 879, YouTube Kids 880
   (7z had 537/150/574/80/439/438). The 15.33 branch keeps the 7z ids. Not known which single icon was
   the bad one. Ids all exist in `tools/apk_check/yt17_03_38_icons.json`.
5. **Panel close buttons**: `YoutubeiResponses.panel` sends the close button (header field 6,
   `ICON_CLOSE`) for the Description panel. It deliberately omits that button for `COMMENTS_PANEL_ID`
   (`comment-item-section`), because the 15.33.34 client already supplies its own comments-panel close
   affordance; sending the proxy button there created an extra white X. The Description panel close remains.


6. **Create (+) pivot tab with test dropdowns**: see CHANGELOG. `createPivotItem` in `YoutubeiResponses`, three Spinners in
   Settings -> Layout (`SettingsActivity.dropdown`). They exist to test the user's assumptions
   (`assumptions.txt`): same tab type with empty/hidden label; large icon fills the tab; centered in the freed
   space; empty title required non-null on 16.02. Assumption 3 (centering) is app-side drawing and cannot be set by the proxy: it
   shows as the result of the label + icon choices. Reference data: `youtube_21_04_223_layout_only.zip` (21.04.223 guide: Home, Shorts, Create
   [FEuploads, pivot-creation], Subscriptions, You). This replaces the earlier note that the 7z never added the (+).
   Hides when `header_create` is on or signed out. **Untested**; record which combination looks right here.

7. **Request dump + Client Patcher**: proxy Settings -> Mod Menu "Protobuf dump support" / "Force dump" (see CHANGELOG; `/proxy/dump` lets the patcher switch them on). The clients are patched by a separate
   app, `YoutubeClientPatcher` (own source zip and HANDOFF): it rewrites the youtubei host strings in the client's dex to this proxy,
   re-signs and installs. Untested; see its HANDOFF for the dex string-order and cleartext risks.

### 14.43.55 client host patch, and what was NOT done (2026-12-04; built, not device-tested) - READ THIS FIRST for 14.43.55 / 12.45.56
Request: (1) "the proxy ended support for the endpoints 12.45.56 used, add them back", (2) point 14.43.55 at the proxy (it uses 14.38.53's protobufs), (3) sign-in for 14.43.55. Inputs: `Proxy_Latest.zip`, `12_45_56.apk`, `14_43_55.apk`. The container had no apktool/smali/dexdump/apksigner/android.jar, so no proxy APK was built and no client smali was edited.
- **14.43.55 host (done, `tools/patch_client_host_14_43.py`)**: see CHANGELOG. In the client, `zrl` is the host enum: `a` = `https://youtubei.googleapis.com` (PRODUCTION), `b` = green-youtubei STAGING, ..., `h` = `http://127.0.0.1:8787`. The connectivity URL `.../generate_204` is a default added to a proto list (`aplk.g`). `youtubei.googleapis.com` is also in an array of hosts next to `yt3.ggpht.com`, `www.gstatic.com`, `csi.gstatic.com` (probably the allow-list that gives a host the app's headers/auth; same job as `rlx.ao(Uri)` in 17.03 - not confirmed). Patched output is unsigned: run zipalign check + `apksigner` with `debug.keystore`. Package is stock `com.google.android.youtube`, so it cannot install over a Google-signed YouTube. Unverified: that 14.43.55 needs nothing more than these strings (17.03 also needed `rix.m` and a URL check hooked), that the app sends its requests over cleartext Cronet to 127.0.0.1, that startup/connectivity works.
- **Proxy side for 14.43.55**: nothing to add. `AppVersion` gates are "14.38+" or `major >= 12`; 14.43 uses the 14.38 family (`_v14` cache keys, native Library, guest avatar, `SIGN_IN_VERSION` 12).
- **Sign-in on 14.43.55 (NOT done)**: the proxy side exists (`/proxy/account`, `/proxy/token`, `accounts_list`, identity token, top bar; all `>= 12`). The client has no hooks. 14.43.55 is stock (no `com.mgoogle` rename, unlike `12_45_56.apk`, which carries `com.mgoogle` account/auth classes and expects a companion auth service). Needed: the same two hooks as 17.03 (an account provider returning `Account(email, "com.mgoogle"-style type)` from `GET http://127.0.0.1:8080/proxy/account` and a token provider returning `proxy-youtube-token` from `/proxy/token`, both off the main thread - see "Sign-in on 17.03" below for the thread problem) in the 14.43.55 classes. They are smali edits of obfuscated classes; do them with apktool/baksmali on `14_43_55.apk`, or upload `usedtools.zip` + the decoded smali.
- **12.45.56 endpoints (NOT done - nothing found to restore)**: the build in `12_45_56.apk` already points at `http://localhost:8080` (`/youtubei/v1/...`, `generate_204`; no `youtubei.googleapis.com` string left). In this zip every route 12.45.56 uses is still registered in `ProxyServer` (`/youtubei/v1/*` and `/*/*`, `deviceregistration/v1/devices`, `c2dm/register3`, `device_204`, `generate_204`, `/api/timedtext`), and the version path for 12.45 is intact (`major >= 12` gates; `PIVOT_BAR_VERSION` 12). Of the 129 `/youtubei/v1` paths strings in 12.45.56 the proxy answers by name only: like/like|dislike|removelike, subscription/subscribe|unsubscribe, comment/create_comment|create_comment_reply|perform_comment_action, browse/edit_playlist, playlist/create|get_add_to_playlist, navigation/resolve_url, plus browse/next/player/search/guide/config/account/accounts_list; the rest (history/*, notification/get_notifications, mdx/get_notifications, datasync/get, share/*, comment/get_comments, dismissal/dismiss, offline/*, ...) fall to `YoutubeiEndpoint("unknown")` which returns an empty protobuf and logs `No answer for <uri>`. I could not tell which of these the user means. To fix it I need the proxy log lines `No answer for ...` (or the request dump from Mod Menu -> Protobuf dump support) from a failing 12.45.56 screen. Also `clientVersion` falls back to the last seen version (default 17.03) for requests that carry no version, so a 12.45.56 call without a context can be answered as 17.03 - harmless so far but check if a 12.45.56 screen looks like a newer layout.

### Library playlist section reordered (proxy, 2026-12-03; built, not device-tested) - READ THIS FIRST for the Library page
Target (user screenshots 2/3 of 15.33.34 Library): top group History, Downloads, Your videos, Purchases, Watch later; then "Playlists" header (sort "Recently added"), New playlist, Liked videos, playlists. Code: `YoutubeiResponses.library(List, List, String, boolean)` - Watch later moved from the Playlists section into the `links` section, Purchases added (picture row `purchases.png`, URL endpoint to `PURCHASES_URL`), "Your movies" removed, Liked videos left where it was. Build: recipe of `BUILD_RESULT_2026-12-03.md`; note aapt2 link must be run with a manifest copy at package `com.viitube.proxy` (plus `--rename-manifest-package net.truehosting.ytproxy`, `--java gen`) BEFORE javac, or `R` is missing. **Packaging gotcha (caused a startup crash once): Conscrypt natives come out of the AAR as `jni/<abi>/libconscrypt_jni.so` but must be added to the APK as `lib/<abi>/libconscrypt_jni.so` (stored).** Output `YoutubeLocalProxy-library-layout.apk`, v1/v2/v3 verified, zipalign ok. **Not run on a device.** Open: Downloads subtitle placeholder ("20 recommendations") vs reference "3 videos" + blue check; row order/dividers on screen unchecked. Client APK unchanged (v21).

### Comment photo / GIF tap opens the image viewer (client v21 + proxy, 2026-12-03; built, not device-tested) - READ THIS FIRST for comment images
Target (screenshot 82391): tapping a photo/GIF in a comment or reply opens the stock `ImageViewerActivity` page: close X at the top left, the image centred, then the comment text, `author - age (edited)`, like / dislike and the reply count.
- **Root cause**: the image drew (CommentRenderer field 24) but nothing was tappable. `Laaui` (comment presenter, classes.dex) sets the image FrameLayout's click listener `Laatw` (starts `ImageViewerActivity`; extras `commentRenderer`, `imageUrl`, `timestamp`, `authorText`, `likeCount`, `isInDetailView`, `shouldAnimate`) only when `Lawkh.G` is true (`0326`/`0328`). `Lawkh.G` is the only reader; it is CommentRenderer **field 54**, bool. Derived from the awkh schema string (classes2.dex string@0908): bool entries in order = fields 27,40,50,54,79,90 = `m,D,H,G,M,O`. The earlier notes claiming "no client patch needed" were wrong: the proxy had to send field 54 or the client had to skip the check.
- **Proxy**: `YoutubeiResponses.commentRenderer` adds `addVarintField(54, 1)` right after the field-24 image union (only when an image is attached).
- **Client**: `tools/patch_comment_image_click.py in.apk out.apk` (then zipalign -p 4 + apksigner with `debug.keystore`). Replaces `3801 3100` (if-eqz) with two nops inside the 12-byte run `55f1 4179 | 3801 3100 | 5461 8406`, searched not fixed-offset, idempotent, fixes the dex header checksums. Input = the v20 APK (any 15.33.34 APK with the stock gate). Either change alone is enough; both are shipped.
- **Viewer needs nothing else from the proxy**: `ImageViewerActivity.onCreate` reads the extras above, parses `commentRenderer` (null-safe), loads `imageUrl` into a PhotoView. The like/dislike/reply-count row comes from the same CommentRenderer (fields 10/28 already sent).
- Build: client v21 = v20 + this patch. Proxy rebuilt without Gradle (see `BUILD_RESULT_2026-12-03.md`; note the shell is `sh`, so no `{a,b}` brace expansion; javac needs `core-lambda-stubs.jar` on the bootclasspath for lambdas; conscrypt `jni/<abi>` libs are inside the AAR; aapt2 `-A app/src/main/assets`). Package net.truehosting.ytproxy, versionCode 8 / 0.5 unchanged.
- Test: `tools/tests/CommentImageFlagProbe.java` dumps a replies page; decode the wire format and look for fields 24 and 54 inside the image comment's CommentRenderer. On a plain JVM `android.util.Base64` is a stub, so put a shim class ahead of android.jar.
- **Open / unverified**: nothing run on a device. Not checked on screen: that the tap opens the viewer, the viewer layout against the screenshot, GIF animation in the viewer, behaviour for comments with several images (only the best source of the first image union is passed as `imageUrl`).

### Composer separated from preview (client v20, 2026-12-03; built, not device-tested) - READ THIS FIRST for the comment/reply box
`tools/patch_comments_composer_separate.py in.apk out.apk` on the v17 APK (then zipalign + sign). Preview text 12sp, composer text 14sp, own avatar/left dimens for the comment and reply boxes. Tuning constants are at the top of the script. See `COMMENTS_COMPOSER_SEPARATION.md`. The v8/v9 own-mode notes below still describe the preview avatar mode; note v17's dimens are 32dp/12dp, not 24dp/16dp.

### Preview row centring (client v17, built; not device-tested)
Row `0x7f0b0deb` margins: top 0dp, bottom 15dp (literals). Geometry reasoning in CHANGELOG. Chain: ... v16 (row up) -> v17 (bottom 15dp). Output `YouTube_Vanced15_CommentsPreviewCentered_v17.apk`. The avatar size at runtime comes from the binder, not this layout's 40dp width, so the 24dp used above is an assumption from the earlier notes.

### Preview row position (client v16, built; not device-tested)
Preview row `0x7f0b0deb`: margin top 0dp, bottom 12dp as literals (was dimen refs 4dp/8dp). Chain: v12 -> v13 divider -> v14 title/count Body1 -> v15 preview Caption -> v16 row up 4dp. Output `YouTube_Vanced15_CommentsPreviewUp_v16.apk`.

### Preview line size (client v15, built; not device-tested)
Preview text `0x7f0b0de9` is now Caption 12sp (was Body1 14sp); avatar/margins/title/count unchanged. Client chain: v12 -> v13 (divider) -> v14 (title+count Body1) -> v15 (preview Caption). Output `YouTube_Vanced15_CommentsPreviewSmaller_v15.apk`.

### Comments text sizes (client v14, built; not device-tested)
`comments_header.xml`: title (`0x7f0b0f9b`) and count (`0x7f0b036a`) were Subhead 16sp = the channel name's size (`slim_owner_default` `0x7f0b02bf`, Subhead). Now Body1 14sp. Preview text (`0x7f0b0de9`) was already Body1. Sizes from AppCompat: Subhead 16sp, Body1 14sp, Body2 14sp medium, Caption 12sp. If the title should look bolder use Body2 (`0x7f0405a6`). Client chain: v12 Container -> v13 (header divider 0dp) -> v14 (this). Output `YouTube_Vanced15_CommentsFontSmaller_v14.apk`. Unverified on screen: whether 14sp matches the reference proportions.

### Latest (2026-12-03, later; built, not device-tested) - READ THIS FIRST for the comments chevron and the account header divider
- **Comments preview chevron**: the client shows the comments_header sort anchor (`AppCompatImageView 0x7f0b0e0f`, `arrows_expand`, aligned end) only when the header's sort menu (field 3, ext 76818770) has at least one item. `cosmeticCommentsChevronMenu` used to send no items, so the chevron was missing. It now sends one selected, endpoint-less item ("Top comments"). Do not give it the reload token: `commentSortMenu`'s reload would replace the collapsed preview with the full comments. Open: tapping the chevron probably opens a one-item popup; if that is unwanted, a client patch (or an item endpoint that opens the panel, field unknown) is needed. Output `YoutubeLocalProxy-comments-chevron-v11.apk`.
- **Account header divider (client)**: `active_account_header.xml` ends with a 1dp divider `View` (`0x7f0b0d7d`) below the all-caps label view (`0x7f0b0e78`, 36dp, the "YOUTUBE PREMIUM" slot). Patched to 0dp in place (`YouTube_Vanced15_AccountHeader_NoDivider_v13.apk`, from the v12 Container APK, re-zipped with the original compression, zipalign -p 4, signed with `debug.keystore`; cert SHA-256 unchanged d2266b12...f527). No script was saved for this; it is one 4-byte write at file offset 0xb94+16 of that layout (assert data == 0x101 first). Untested on device.

### Account menu (15.33/15.34 branch) now follows the reference screenshot (2026-12-03; built, not device-tested) - READ THIS FIRST for the account menu
Target: Your channel, YouTube Studio (external-link icon at the right), Time watched, Get YouTube TV, Paid memberships, Switch account, Turn on Incognito, Your data in YouTube | Settings, Help & feedback; header with name above email and the blue "Manage your Google Account"; Privacy Policy / Terms footer. Code: `YoutubeiEndpoint.topbar`, the `else` branch of `hasNewPivotIcons()`; new helper `menuLinkSecondary`. The 16.x/17.x branch and the guest menu are unchanged. "Get YouTube Premium" is no longer sent on 15.33.
- Client schema facts (read from `YouTube_Vanced15_CommentsPreview_Container_v12.apk` dex, `Lawph` = compactLinkRenderer): 1 icon, 3 title, 4 endpoint, **7 secondary icon** (drawn by the `compact_link_secondary_icon` ViewStub), 8 text. Menu section `Lbcot`: 1 = items, 2 = `Laudk` (no title field). Fragment `Lman` registers renderers for `Laugf` (header), `Lawph`, `Lavhf`, `Lndh` (divider) only.
- Icon numbers used (15.33.34 table, checked against drawables): Studio 34, secondary 240 (12dp grey; fallback 177 = white 36dp), Your data 631. IconType name/number/drawable table rebuilt in this session (aypn clinit + gdo map); reproduce with the method in "Library icons" below.
- **Open / unverified**: (a) the all-caps "YOUTUBE PREMIUM" label in the screenshot is not produced - no renderer for it in this client's menu (the `account_item_section_header` layout is the account-list header, renderer `Laufp`); a client patch or a Premium-state header field would be needed. (b) The TV row keeps `ic_youtube_u`; no IconType yields the grey monitor. (c) Nothing here was run on a device.
- Build (this session, same recipe as `BUILD_RESULT_2026-12-03.md`, plus: `jar` is missing here, so classes.jar was zipped with Python; the shell is `sh`, not bash). Output `YoutubeLocalProxy-account-menu.apk` (net.truehosting.ytproxy, versionCode 8, versionName 0.5), v1/v2/v3 verified, zipalign ok, 4 conscrypt ABIs. The client APK is unchanged.

### Comments preview has its own avatar mode (2026-12-03; built, not device-tested) - READ THIS FIRST for the preview
The collapsed preview used simplebox style raw 2 = reply mode, so the client positioned it from `reply_avatar_size` /
`reply_layout_margin_left` at bind time (`Laatm.a(Lbgjz;I;CharSequence;OnClickListener)V`, `classes.dex`, reached from `Laatp.b`; raw -> mode map is
`Lbfow.a`: 0->1, 1->2, 2->3, 3->4). That runtime code overrides the layout XML, so v7's literal 0dp avatar margins and the older
"preview-only" resource tweaks never took effect on their own. Full table and reasoning: `COMMENTS_PREVIEW_OWN_MODE.md`.
- Proxy: `YoutubeiResponses.PREVIEW_SIMPLEBOX_STYLE = 3`, used only by `commentsPreviewSimpleboxPayload`. `replyBoxPayload` keeps 2.
- Client: `tools/patch_comments_preview_own_mode.py in.apk out.apk` (then zipalign + sign). Patches the mode-4 branch of that method (80-byte unique
  pattern, searched not fixed-offset; fixes the dex SHA-1/Adler-32) and turns placeholders `APKTOOL_DUMMY_e06` / `_e19` into `simplebox_av_size` 24dp and
  `simplebox_av_left` 16dp. Idempotent. Input must be the v7 APK (or any 15.33.34 APK with the stock mode-4 branch).
- Nothing else changes: layout XML, visibility, reply mode, reply dimens, comment rows, composer. Look should match v7 (24dp / 16dp / 4dp top / 8dp bottom).
- Pair v8 client + v8 proxy for the compact 15.33.34 preview. Stock 16.x/17.x clients use raw 3 with their native backstage dimensions and do not need the 15.33.34 client patch.
- v9: the same script also restores `reply_layout_margin_left` 16dp -> stock 32dp (screenshots 82354 vs 82356: reply box + replies avatars should sit 32dp in, text at 72dp under the
  parent's text). Safe now because the preview no longer reads it. Output `YouTube_Vanced15_CommentsPreview_OwnMode_v9.apk`; proxy APK unchanged.
- Unverified: everything on a device (preview avatar size/left edge, tap to open the panel, thumbnail drawing, the reply indentation).
- The older sections below that describe `tools/patch_comments_chevron.py` setting `reply_layout_margin_left` or the XML-only left-edge fix describe superseded mechanics.
- Build recipe used (no Gradle): aapt2 compile/link with a manifest copy at package com.viitube.proxy + `--rename-manifest-package net.truehosting.ytproxy` (versionCode 8,
  versionName 0.5), `java -m jdk.compiler/com.sun.tools.javac.Main -nowarn -g:none -parameters -source 8 -target 8 -bootclasspath android.jar:nanohttpd:conscrypt classes.jar:core-lambda-stubs.jar`,
  `d8 --min-api 9`, add conscrypt `jni/<abi>/libconscrypt_jni.so` stored, resources.arsc stored, zipalign -p 4, apksigner with `debug.keystore`. Results: `BUILD_RESULT_2026-12-03.md`.

### Latest comments/header follow-up (2026-12-01; built, not device-tested)

- `guide` now sends the guest topbar when a 15.33+ request is not resolved as an active signed-in account,
  even if the request still carries an authorization header. The toolbar includes the existing Search button
  (IconType 60, endpoint `48687709`); signed-in sessions continue using the signed-in topbar.
- The parent thread at the top of `repliesPage` gets `CommentThreadRenderer` field 10 = true. The 15.33.34
  client model maps this to `Lawml.i`; `Laauo` uses it to set `comment_divider` GONE. It is scoped to that
  parent thread only. Normal watch-page comments and reply rows do not carry the flag.
- The old comment-image setting gate is bypassed for 15.33.34+. All available `image.sources[]` URLs and
  dimensions are kept in the native comment image union. Reply pagination follows continuation tokens with
  token-cycle detection with no arbitrary page-count cutoff, removing the former first-60-replies cutoff. Image joins
  operate on each page and use a 5000-view-model scan ceiling per response.
- A protobuf response probe passed: the replies parent carries field 10 = true; an image-bearing reply has
  `CommentRenderer` field 24 and retains its image URL. The stock client image click listener is preserved.

Updated proxy deliverable: `YoutubeLocalProxy-comments-full-replies.apk`. Its package, v1/v2/v3 signatures,
zip alignment and signing certificate were checked. No Android device/emulator was connected, so the visual
header icon, divider removal and actual image-viewer transition remain to be confirmed in the app.

### 15.33.34+ comment images and native image viewer (built; not device-tested)

The image attachment is on a *separate* entity from the text of a comment. For each `commentViewModel`, use
`commentSurfaceKey` to join `frameworkUpdates.entityBatchUpdate.mutations[].entityKey`; the matching mutation
contains `commentSurfaceEntityPayload.imageAttachmentViewModel.commentImageAttachmentViewModel.image.sources[]`.
`attachToolbars` performs that join and keeps every available URL/width/height variant on the normalized
comment. For 15.33.34+, image rendering is now always enabled: a stale `render_comment_images=false` setting
must not suppress photos/GIFs in a comment or reply. Every available `image.sources[]` variant is encoded
into the native field-24 image union. Original upload filenames are not consistently provided by InnerTube,
so the proxy only uses a generic label if a response has no usable image source.

The replies loader follows the upstream continuation chain (until YouTube ends the continuation chain, with token-cycle detection) rather than stopping after the first 60 replies. It joins comment surface/view-model mutations
for each page, so later image-bearing replies are included. The click listener remains the Vanced client's
native comment-image handler and opens its full-screen `ImageViewerActivity`; no WebView, browser, or proxy
image page is involved.

For 15.33.34+, `YoutubeiResponses.commentRenderer` populates `Lawkh.z`, **CommentRenderer protobuf field 24**,
with the `Lavkf` image union. The photo/GIF branch is tag `120744665` (`Lavie`), whose field 1 is `Bgjz`; its
repeated field 1 contains `Bgjy` entries (field 1 URL, field 2 width, field 3 height). This mapping was checked
against the supplied `YouTube_Vanced15.apk` schema and presenter. `Laatj` reads `Lavie.a` (`Bgjz`) to render the
inline preview, and the client's own image click listener launches
`com.google.android.libraries.youtube.comment.image.ImageViewerActivity` with `commentRenderer` and the
selected image URL. No client APK patch is needed: the proxy only needs to provide the image union correctly.
Do **not** move this data to field 81; field 81 in the supplied APK is a different member.

Build completed from the saved source using the bundled Android 33 `android.jar`, NanoHTTPD 2.3.1,
Conscrypt 2.5.2, AAPT2/D8, and the project debug keystore. APK zip alignment and v1/v2/v3 signature checks
passed, and the signing certificate matches the previous proxy APK. The app was not installed or tested on a
device; confirm both image drawing and the native viewer tap on a 15.33.34+ client. Gradle itself could not
run here because its wrapper distribution was not cached and network access was unavailable, so the manual
AAPT2/javac/D8 packaging route above was used.

### Own-comment deletion and comments-section reload (built; not device-tested)
The 15.33.34 comments renderer's ⋮ menu keeps **Share** for all comments and adds **Delete** only when all of
these are true: the proxy has an active YouTube sign-in, the comment has a real server-issued comment ID, and
its parsed author channel ID equals `YouTubeAuth.ownChannel()`. Missing author IDs, local/fallback IDs, channel
IDs masquerading as comment IDs, and other people's comments get no Delete menu item.

The menu action is a `PerformCommentActionEndpoint` carrying the raw Base64 protobuf
`PerformCommentActionParams` `{1: 6, 2: 2, 3: commentId, 5: videoId}`. `InnertubeEndpoint.deleteCommentAction`
registers the exact action string with its video/comment/author tuple; `AccountActions.performCommentAction`
only forwards that registered token and checks the active account again. It invalidates the comments only after
the upstream YouTube call succeeds. Do not URL-encode the Base64 action inside the JSON `actions` array.

Successful top-level posts, replies and deletes invalidate the in-memory comments data plus the disk/memory
`youtubei_v2` answers for that video's comments and watch page. `commentsContinuation` notices the per-video
reload epoch, fetches offset zero, bypasses old cache data and, on major 15, returns
`YoutubeiResponses.commentsPanelReload` (a full section-list replacement with the comments header and sort UI,
not just an appended item-section page). After a successful top-level post, the item returned by YouTube is
also seeded at the front of the in-memory list only when it has a real server-issued ID; it is de-duplicated
against the subsequent fetched first page.

**Refresh boundary that remains unverified:** the proxy is a server and cannot itself push a fresh HTTP request
into an already-open Vanced panel. This implementation ensures that the *next* comments continuation after a
successful write is a full page-zero reload. Whether Vanced 15.33.34 automatically issues that continuation
immediately after posting/deleting has not been confirmed on-device. If it keeps displaying its old rows without
requesting comments again, the missing piece is a client-side refresh trigger (or closing/reopening the panel).
Do not describe automatic in-place refresh as device-confirmed until that is tested.

Build verification for this delivery: all Java sources compile against Android 33, NanoHTTPD 2.3.1 and
Conscrypt 2.5.2; D8 emits the app dex (with the existing JDK 21 `MethodParameters` attribute-name workaround);
the APK is zipaligned and signed with the bundled debug key, and `apksigner` verifies v1/v2/v3. The APK has not
been installed or tested on a device.

### Comments panel duplicate close button (built; not device-tested)
`YoutubeiResponses.panel` now adds header field 6 (`buttonRenderer` with `ICON_CLOSE`) only when the
panel id is not `COMMENTS_PANEL_ID` (`comment-item-section`). The comments panel therefore no longer
gets the proxy's extra white X; the Description panel retains its close button.

The full Java source compiled against the supplied Android 33 `android.jar`, NanoHTTPD 2.3.1 and
Conscrypt 2.5.2. D8 required the existing JDK 21 workaround: rename the class-file attribute name
`MethodParameters` to the same-length `XethodParameters` before dexing. The APK was assembled with
the Conscrypt JNI libraries, zipaligned, and verified by `apksigner` (v1/v2/v3 signatures) using the
project's bundled debug keystore (alias `androiddebugkey`, password `android`). Output:
`YouTubeLocalProxy-comments-close-fix-debug.apk` (application id `net.truehosting.ytproxy`,
version 0.5 / code 8). **Not installed or tested on a device.** The bundled `aapt` reported a
lookup warning for the existing manifest reference `@android:drawable/ic_menu_info_details` when
dumping badging, although it still reported the package/version metadata; this tool warning was
not resolved as part of the comments-header change.

### Library icons (latest change, untested)
15.33-15.49 Library: Downloads remains IconType OFFLINE (8). New playlist uses the blue `/proxy/icon/add.png` thumbnail instead of
ADD_SMALL (560), which the client displayed grey and at only 18dp. `IconEndpoint.drawPlus` is theme-independent and matches the blue row title.
The thumbnail path is used by newer versions too. The updated proxy was built, installed, and confirmed in a Pixel 7 Pro Library screenshot.
Method for reading the 15.33 icon table (no androguard): `dexdump -d` each classes*.dex; class `gdo.<init>` = EnumMap `aypn` field ->
drawable id (`const ... // #7f0xxxxx` after each `sget-object aypn.X`); `aypn.<clinit>` pairs each field with its name string and the number
(second int = the proto value); `aapt2 dump resources` names the drawable.

### New comment appears first (latest change, untested)
After `comment/create_comment` succeeds the comment is put at the top of the cached lists (`InnertubeEndpoint.addPostedComment`, see CHANGELOG). Build recipe note: this worker's JDK 21 has no javac binary or `--release 8`; used `java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8` with `core-lambda-stubs.jar` on the bootclasspath.

### Channel Videos sort menu (latest change, untested)
Target (user screenshot 82035.png): sort icon + "Sort by" + arrow, far left over the Videos list. The first attempt (item-section header, retitled)
changed nothing on the user's client, so for client major >= 14 (`YoutubeiResponses.SORT_SUBMENU_VERSION`, a guess) the menu is now the section
list subMenu (`ContentData.setSubMenu`, field 5) and the header is not sent; older clients keep the header with "Uploads". **Unverified**: that
the user's client draws a subMenu on a channel tab (12.45 notes say it ignores it), the 14 threshold, and the three items' behaviour (browse
`vtpsort:N`). If still absent, try sending both forms or read the client with `tools/apk_check`. `build.sh` (outside the tree) holds the recipe.

### Own-channel cogwheel (16.x/17.x) - **HTTP 400 is DELIBERATE for now**
The signed-in account's own channel header gets a third entry in c4 header field 48 after EDIT CHANNEL /
MANAGE VIDEOS: an icon-only buttonRenderer (`HeaderButtonProto.icon`, icon 44 SETTINGS, navigationEndpoint
= browseEndpoint `FEchannel_settings`). `YoutubeiEndpoint.browse` answers that browse id with
**HTTP 400 on purpose** (placeholder until channel settings are built); do not "fix" the 400 or treat it as
a bug. Remove the branch (search `CHANNEL_SETTINGS_BROWSE_ID`) and build the real page when asked.
**Untested / placement unverified**: the target is the far right of the name / subscriber-count row, but the
button goes through field 48, which on 17.03 draws the outlined buttons under the name. If the gear shows
up there (or not at all) the correct c4 header field must be read from the 17.03.38 APK with `tools/apk_check`.

### Grey parent comment in the replies panel (latest change, untested)
`commentRenderer` field 31 = 2 on the parent (`STYLE_PANEL_PARENT`), see CHANGELOG for the APK evidence (attr cmtBgStyleGrey). If the colour is wrong or absent, field 31 is the first suspect; the awkh field map is: 9 commentId (string), 19 clickTrackingParams (bytes), 30 reply look, 31 background style, 32 tap command A, 38 tap command B.

### Tap a comment opens its replies (latest change, untested)
`commentRenderer` field 32 (awkh.A, the comment view's tap command) = `repliesCommand`, top-level comments only. How the field was found (schema decode of `awkh`, `aatr.onClick`, hasbit-index rule: third number of each schema triple = presence bit index; word `a` = bits 0-31, `b` = 32-63) is in CHANGELOG, so the same method can map other awkh fields. Unverified on a device: whether tapping the text area triggers it (child views with their own listeners, like the avatar and the buttons, keep theirs), and that field 32 is right (if tapping does nothing, try field 38 = awkh.B). To decode another message: dex string index is in the `const-string ... string@NNNN` line inside its `dynamicMethod`; the string is UTF-16 chars [flags, fieldCount, oneofCount, hasbitWords, minField, maxField, entries, maps, repeated, checkInit] then triples. Build: /home/claude/build.sh style recipe, as above.

### Reply box placement (latest change, untested)
`repliesPage` = two item sections: parent comment; replies with the reply box as the section header (commentsHeaderRenderer 105977417 field 2). Reason and APK evidence in CHANGELOG (82024: box missing when sent as a list item). If it is still missing, next suspects: the app needs the header section to have contents (see emptyToken), or the box is drawn only in `aato` mode, which needs the thread commentRenderer's field z (avkf) == 4 on the thread mutator (see `aatp.b` in d.txt, offset 2dddb0). `tools/apk_check/ext.py` only works on 15.33 after replacing `Ladpf;` with `Latxa;` (extension helper class there). Build script used: /home/claude/build.sh recipe = the one in this file.

### Reply to any comment (latest change, untested)
The reply icon on every 15.33.34 comment opens the replies panel, including comments with zero replies (`YoutubeiResponses.commentRenderer`, the `repliesCommand` condition no longer requires replyCount > 0). Panel with no replies = parent + "Add a public reply..." box. Build verified only as compile + sign (recipe in this file, worker used `java -m jdk.compiler/...`, output `YoutubeLocalProxy-0.5-debug.apk`); not run on a device. Open risk: a comment cached out of `COMMENTS` shows the panel without its parent (`findComment` null), and `createReplyParams` is still a guess.

### Replies panel - posting a reply (latest change, untested)
The "Add a public reply..." box now posts a reply (`replyBoxPayload`, ext 66712070, `createReplyParams`; see CHANGELOG). Unverified: (a) the `createReplyParams` bytes (built by `InnertubeEndpoint.createReplyParams`; if YouTube rejects them, capture the real value from a signed `next` replies response - `captureCommentExtras` only captures new-comment params today); (b) the request body the app sends to `comment/create_comment_reply` (assumed params f2, text f3 like create_comment; the proxy logs all top-level strings on mismatch: `adb logcat | grep create_comment_reply`); (c) the posted reply is not added to the proxy's cached replies, so it shows after the panel is reloaded.
**Replies look (changed, untested)**: replies panel comments use commentRenderer field 59 {1:5} (info line above; 1 is WRONG, see CHANGELOG) and replies field 30 = 2 (reply avatar + indent); see CHANGELOG. Field numbers are inferred from the `awkh` schema, not device-verified. The reply box shows only when the proxy is signed in (`YouTubeAuth.signedIn()`); in 82016.png it is absent. Earlier note follows.
**(superseded) indentation of replies**: screenshot 82002.png shows replies indented with a small avatar. The app has `reply_avatar_size`, `reply_layout_indented_margin_left` and `reply_layout_margin_left` dimens and `comment_replies` (container id 0x7f0b0354) inside `comment_thread`, so indentation is most likely applied when replies are nested in the parent thread's commentRepliesRenderer (acez, thread field 2 / union 65060753), not when sent as flat threads as `repliesPage` does now. The field that holds the nested comments in that renderer was not found (acez is the Java wrapper; the proto class name is obfuscated). Next step: decode it with `tools/apk_check` (dexdump) or androguard, then nest replies and keep the box between parent and replies.

### Replies panel (earlier change, untested)
See CHANGELOG. Vanced 15.33.34 header layout `engagement_panel_title_header` has a hidden back arrow (shown by the app, not the proxy), info button (header field 4) and close button (field 6). The replies panel class is `och`; its response is read via `adzy.e()` = contents -> singleColumnBrowseResults -> tabRenderer. Fixed after device test: the token arrives as the browse id (field 2), not field 7. Not verified: that the back arrow shows, and the look vs screenshot 82002.png. Check logcat for `browse` requests with a `cr` token if it stays empty.

### Known gaps / next work
- **Description window layout on 17.03 is only partly matched.** Target (user screenshot): header
  "Description" + X; big bold title; three columns (number over grey label: Likes / Views / date); hashtag
  chips; description text. The proxy sends title, one stats line, description. The columns and chips use a
  renderer that is **not in the 17.03.38 extension table** (`yt17_03_38_extensions.tsv` only has
  slimVideoDescriptionRenderer 217570036). `YouTube_Vanced.apk` (17.03.38) was uploaded for this and
  **has not been analysed yet**: use `tools/apk_check/dec2.py` to find the real field layout, then build it.
- The pivot-bar crash ("item is null" in `PivotBar.b`, seen in older logs) was **not diagnosed**. The
  user says the zip does not have it. Differences in the 7z's pivot code: (+) item handling is now `createPivotItem` (item 6 above), added back from the zip; empty-title pivot item support. If it returns, diff
  `pivotBar` against the zip's version.
- Settings strings, the crash `fi.razerman.youtube.XSettingActivity` "non-zero containerViewId" is in the
  YouTube app, not the proxy.

### Build (this worker's recipe, no Gradle available)
Tools came from the user's `tools-gradle_1.zip` (android.jar, build-tools r33.0.2 in `android-13/`,
nanohttpd-2.3.1.jar, conscrypt-android-2.5.2.aar). Steps: `aapt2 compile --dir res`; `aapt2 link` with a
manifest copy that gets `package=com.viitube.proxy`, versionCode 8, versionName 0.5, uses-sdk 9/33,
`-A assets`, `--java gen`, `--rename-manifest-package net.truehosting.ytproxy` (the real applicationId);
`javac -g:none --release 8` over `src/main/java` + generated `R.java`; rename the `MethodParameters`
attribute name to a same-length dummy in every class (JDK 21 emits it on bridge methods and the old d8
crashes); `d8 --min-api 9` with android.jar as lib, adding nanohttpd and the aar's `classes.jar`; zip
`classes.dex` + `lib/<abi>/libconscrypt_jni.so` (from the aar `jni/`) into the linked apk; `zipalign -f 4`;
`apksigner` with `debug.keystore` (alias androiddebugkey, password android). Conscrypt desugaring warnings
are normal. Output: `YoutubeLocalProxy-0.5-debug.apk`.
Note: the source tree still has the user's Windows paths (`local.properties`, scripts) and the debug signing
config; `.idea` and `app/build` are not shipped.

### Activity page layout (latest change, untested)
The 15.33.34 bottom pivot remains labelled **Activity**, but the destination page header/title is **Notifications** (the same notification-screen title used by newer clients). This is deliberately separate from `notificationsLabel()` so the tab label cannot leak into the page heading.
Notifications are grouped into "Latest comments" / "More notifications" (see CHANGELOG). Still open: the
All/Mentions chip row (probably `feedFilterChipBarRenderer` 213380311 / `chipCloudRenderer` 90823135 with
`chipCloudChipRenderer` 91394224; field layout unread for 15.33). Empty inboxes now use
`iconMessageRenderer` 228344821 with `NOTIFICATIONS_NONE` (269) and English/Spanish copy; the existing
root `HeaderRender` is retained. The response probe covers the renderer and header, but on-device visual
verification is still needed.

### Invidious instance etiquette (latest change, untested)
`InvidiousLookup`: instance order is a fresh random shuffle per lookup (manual instance first, recently
failed instances last, 5 min cooldown), `RACE_WIDTH` 2, and `COMMUNITY_USER_AGENT` for notPipe.json,
`/api/v1/videos` and reads of non-YouTube stream hosts (`Mp4Mux.read`, `AudioWarmup`). `lastGood` was
removed. Still open from the report (not done): DASH is being phased out by YouTube, so a fallback
(yt2009/TypeType muxing, SABR), PO-token playback that removes the instance dependency, a GitHub
release check, and a Google login are the owner's roadmap items.

### Own private videos (latest change, untested)
Goal: the signed-in account can watch its own videos set to private. Changes: `PlayerLookup`
(`SIGNED_WEB_PROFILE`, `authTag()` on all player cache keys, extra signed WEB attempt in
`fetchPlaybackPlayer` when no usual client gave a stream), `InnertubeEndpoint.post` (signed web requests
send `X-YouTube-Bootstrap-Logged-In: true`), `PlaylistEndpoint.fetchPlaylist` and the `ChannelEndpoint`
uploads feed cache (keys carry sign-in state). The watch page (`next`), metadata and `UU` uploads playlist
already used the signed WEB context. **Risks, none verified**: (1) the WEB/MWEB answers may carry only
`signatureCipher` formats (the proxy cannot decipher `s=`) or throttled `n` links, in which case the
private video still has no 360p URL; check `adb logcat` for "No 360p stream" and the playability
reason. (2) Whether the 15.33/17.03 channel and Library lists show the private uploads depends on YouTube
returning them in `VLUU...` to the owner. (3) The app must be signed in (not `ANONYMOUS`) and the proxy
session must be that of the uploading channel (account switcher / `DATASYNC_ID`).

### 15.33.34 bottom bar (latest change, untested)
`pivotBar` returns `classicPivotBar()` for 15.33-15.49 (`AppVersion.hasClassicPivotBar()`): Home /
Explore / Subscriptions / Activity / Library, ids 406/292/408/355/410, fixed regardless of settings or
sign-in. Cause of the earlier launch crash: the 15.33.34 icon table (class `gdo`, 309 IconTypes, read
with androguard from `YouTube_Vanced15.apk`) has no drawable for 769 (SHORTS_OUTLINE, not even in its
enum) or 740 (CAMERA_REMIX); the app resolves a missing id to 0 and `getDrawable(0)` throws in `mpc.c`.
The client APK (`YouTube_Vanced15_fixed.apk`) also carries a guard + `VancedIconGuard` logcat lines (raw
icon id per tab, and "no drawable" warnings). If it still crashes, `adb logcat -s VancedIconGuard`
names the id. Not verified: which request originally carried the bad id (version misdetection, the swap
setting, or a Create dropdown icon were the candidates). "Own protobufs" was implemented as a separate
builder using the existing `AndroidGuideProto` classes; no new .proto/message classes were added.
Client patch for the settings crash ("non-zero containerViewId"): not in the proxy; fixed in the
client APKs by passing `com.google.android.youtube` to `Resources.getIdentifier`.

## Supported clients (see `AppVersion.java`)
- 12.45, 14.38, 15.33 to 15.49 (same protobuf). 16.01 through 17.39 use the 17.03 protobuf family:
  every gate is "this version or later" (`hasExplore`/`hasNativeDownload` 15.33, `hasShortsPivot`
  16.01, `hasAddPivot`/`hasNewPivotIcons`). The 16.02.35 and 17.03.38 apps were inspected; 16.01
  and 17.04 to 17.39 are assumed to match. Versions above 17.39 are outside the supported range.
- Bottom bar: 15.33 Home/Explore/Subscriptions/(Notifications)/Library; 16.x/17.x Home/Shorts/+/
  Subscriptions/Library (the + only when signed in; id 734 CREATION_TAB_LARGE).

## Findings from the 16.01 and 17.03 apps (checked this round)
- **Watch metadata**: the old `slimVideoMetadataRenderer` (119167901) is gone in 16.x/17.x. The app reads
  a slimVideoMetadataSectionRenderer as its own section-list entry (field 216561405; 111078448 also
  exists in the item-section union but is not what the proxy uses). Entries each carry one renderer:
  information 218178449 (fields 1-3 title/collapsed/expanded subtitle), action bar 217811633
  (field 1 = buttons), owner 119170535, description 217570036 (f1 date line, f2 text). Section
  field 2 = video id. Implemented in `YoutubeiResponses` (slim section branch).
- **Pivot-bar icons**: 17.03 maps PIVOT_HOME 406, PIVOT_SUBSCRIPTIONS 408, PIVOT_LIBRARY 410,
  YOUTUBE_SHORTS_OUTLINE_24 769 and CREATION_TAB_LARGE 734 to outlined drawables unconditionally.
  16.01 draws the outlined versions (also Share 100, Create 405/740, Library-add 470) only when a
  client flag is on: field 590 (bool) of the message at field 131749530 of the stored cold config.
  The proxy now sends it as `coldConfigData` in `/youtubei/v1/config` (16.01+). **Unverified**: the
  user still saw filled icons; test with cleared app data and two launches, else get a first-launch log.
- The "+" size cannot be set by the proxy (icon id only).
- Obfuscated names differ per build; 17.03.38 extension table is in `tools/apk_check/`.

## Sign-in on 17.03 - NOT working (state at handoff)
The client patch (see below) asks the proxy for the account and a token:
`GET http://127.0.0.1:8080/proxy/account` (email, empty when signed out) and `/proxy/token`
(constant `proxy-youtube-token`), served by `ProxyLoginEndpoint` from `YouTubeAuth`'s cookie session.
Client side: `ldb.proxyAccounts()` builds an `Account(email, "com.mgoogle")`, `pep.a()` returns it,
`ldb.b(...)` returns a TokenData from `proxyToken`. Claimed working by the previous worker; it does
not. Likely causes, in order:
1. These helpers open an HTTP connection on whichever thread the app calls them from; on the main
   thread that throws NetworkOnMainThreadException, which the helper swallows, so the app sees no
   account. A fixed `classes3.dex` (StrictMode permitAll at the start of both helpers) is delivered
   with this handoff - **untested**.
2. The app may need more than an account and token (identity/gaia id, `account/accounts_list`,
   `get_account_menu`, guide with the account header). Nothing was logged to confirm; get
   `adb logcat` after tapping Sign in and look for `NetworkOnMainThread`, `Account`, `auth`, and the
   requests the proxy sees (its own log).
3. The proxy must be running and signed in (cookie session) before the client asks; the answers are
   not retried.

## Client patches (user signs APKs themselves)
- 17.03.38 (`com.vanced.android.youtube`): `spj` PRODUCTION host and `rlx` generate_204 -> localhost:8080,
  `rlx.ao(Uri)` true, `rix.m` no-op, `ldb.b` token hook, `pep.a` account hook. Manifest already
  allows cleartext to localhost. Files in earlier deliveries: dex patch zip, smali zip, `mod_youtube_for_proxy.bat`
  (Windows modder; detects the same methods by signature; never run on Windows).
- `YouTube_Vanced.apk` (17.03.38) uses the HTTP variant of the hooks above (classes3.dex/classes4.dex).
  `patch_apk.py`, `patch_1601.py`, `patch_inplace.py` in the repo are another worker's scripts (hard-coded
  Windows paths; 17.34.35 uses 127.0.0.1:8787 - not the 8080 the proxy listens on).

## Build recipe used in the latest delivery (no Gradle, JRE-only container)
No `javac` binary: `java -m jdk.compiler/com.sun.tools.javac.Main -g:none -source 8 -target 8
-bootclasspath android.jar:build-tools/core-lambda-stubs.jar` (`--release 8` is unavailable without
ct.sym; the lambda stubs are needed for `LambdaMetafactory`). Rest as in the recipe below / above.

## Build recipe used here (no Gradle)
Compile all app Java sources and generated `R.java` with `javac -parameters -source 8 -target 8`, using
Android API 33 `android.jar`, NanoHTTPD 2.3.1 and Conscrypt `classes.jar`; run D8 with `--min-api 9`;
replace `classes.dex` in a clean copy of the prebuilt unsigned APK while preserving the original entry
compression; then run zipalign and apksigner. `-parameters` avoids null synthetic-parameter names that
cause the bundled D8 version to fail. Gradle build: see README.

## Open items
- **Automatic comments-panel refresh after post/delete:** server-side invalidation and full first-page replacement are implemented. Check Vanced 15.33.34's request log after a successful post and delete. If it does not request a comments continuation immediately, add/identify a client-side trigger using the app's comments-panel reload command; until then, close/reopen is the fallback.
- 17.x/16.02 watch page: confirm the slim section renders (title, like/dislike row, channel, description).
- Outlined icons on 16.x (config flag above); watch-row Save/Create ids.
- Sign-in on 17.03 (above); notifications page; 17.04+ and 18.x untested.
- Upload (+) endpoint behaviour on 17.03.
- **Create button**: Configurable via proxy Settings -> Layout (`"Enable create button on header"`). When disabled (default), the `(+)` create button (`yt_outline_add_circle_black_36.png`, ID 734) sits on the bottom pivot bar. When enabled, it is removed from the pivot bar and re-added to the top header bar with the video camera icon (ID 141).
- **Library playlists header**: Configured in `SortMenuProto.MenuHeader` (`88941025`) with heading `"Playlists"` on field 4 (far left) and sort menu `"Recently added"` on field 3 (far right).

### 15.33.34+ collapsed watch-page comments preview — renderer visibility correction

The collapsed watch-page comments entry is proxy-composed as one standard `itemSectionRenderer`:

- `itemSectionHeaderRenderer`: `Comments` and the count, with a small gap before the count.
- One `commentThreadRenderer` (`62285833`) containing a minimal `commentRenderer` (`62285947`). The comment renderer carries only the author thumbnail (field 2), comment text (field 4), optional comment id (field 9), and a tap command (field 32) that opens the proxy-built `comment-item-section` engagement panel. It deliberately does not carry author name, timestamp, toolbar actions or the thread's replies renderer, so the preview contains only avatar + comment text.

**Root cause of the previous invisible preview:** `commentSimpleboxRenderer` (`93764576`) is not a general item-section row in 15.33.34. The APK's `comments_header` presenter consumes it only through its special comments-header content slot. Sending it directly as an ordinary item-section content renderer made the client silently drop the row. The latest implementation uses `commentThreadRenderer`, which is already supported in the watch-page item-section content list and is also used for the full comment list.

The proxy controls the collapsed section hierarchy and the renderer payload; the APK still paints the standard comment row using its native renderer. This avoids the special `comments_header.xml` container while using a renderer the watch page actually displays. The full panel retains its existing composer, sort menu, threads, replies, continuation, post/delete handling and cache invalidation. **Compiled, aligned and signature-verified; the avatar/text rendering and panel tap still need on-device confirmation in YouTube 15.33.34+.**

## Offline APK build — 2026-12-01 avatar and spacing correction

Recompiled the updated Java sources with `javac -parameters -source 8 -target 8`, converted with bundled D8 (`--min-api 9`), inserted the new `classes.dex` into the previous clean unsigned APK, zipaligned and signed with the project's debug keystore. `apksigner verify`, `zipalign -c 4`, and `aapt dump badging` passed. Package `net.truehosting.ytproxy`, version `0.5` / code 8, min SDK 9, target SDK 33. The signing certificate matches the previous delivery. Debug/test signature, not a release key. Not installed or tested on a device.


## Comments preview avatar sizing (2026-12-01)

The latest source requests a 64×64 px author-thumbnail for the compact watch-page teaser. It intentionally does not set the reply-style enum: the YouTube 15.33.34 client uses that style with a 32 dp leading indent. The proxy response does not provide separate avatar Y-offset or comment-text baseline controls; pixel-perfect vertical alignment requires a client APK layout change.

## Compact comments preview avatar — 2026-12-01

The latest build requests a 64×64 px author-thumbnail (previously 72×72 px), leaving the default non-reply renderer mode in place. Inspection of the 15.33.34 client shows reply mode uses a 24 dp avatar but also adds a 32 dp left indent, so it was not used. The proxy renderer schema does not expose independent avatar Y-offset or comment text baseline values. To make those two pixel-level adjustments independently, patch the native client `comment_infoline` layout/resources as a separate client APK change.


## Current comments-preview implementation (2026-12-01)

The 15.33.34 collapsed watch-page preview is now emitted as the actual `comments_header` section-header protobuf extension (105977417), rather than a separate `itemSectionHeaderRenderer` plus `commentThreadRenderer`. Its `contentRenderer` slot contains `commentSimpleboxRenderer` (93764576), with compact mode field 12 = 2, first-comment avatar, one-line text, and a tap endpoint opening the proxy-generated comments engagement panel. The expanded panel continues to use the existing comments protobuf threads, sort options, replies, posting and deletion paths.

The companion client patch is `tools/patch_comments_chevron.py`. It operates directly on the supplied 15.33.34 APK, replacing the `comments_header.xml` tune drawable with `arrows_expand`, setting `simplebox_margin_top` to 0 dp and `reply_layout_margin_left` to 16 dp. The proxy response stays protobuf; there is no HTML, WebView or JavaScript interface. The patch is applied to the app APK only because those exact geometry and icon resources are owned by the client.

Build artifacts from this delivery:
- Client APK: `YouTube_Vanced15_CommentsPreview_Patched.apk` (package `com.vanced.android.youtube`, version 15.33.34).
- Proxy APK: `YoutubeLocalProxy-comments-header-preview.apk` (package `net.truehosting.ytproxy`).
- Full source archive includes the proxy project, client patch script and build notes.

Both APKs were signature-verified and aligned. The client patch is signed with the same certificate as the supplied input Vanced APK and previous proxy builds. Visual rendering and tap navigation remain unverified on a physical device.


### 15.33.34 comments composer top spacing correction (2026-12-01)

The previous client patch set `simplebox_margin_top` (`0x7f070e05`) to 0 dp. In `res/layout/comments_header.xml`, that margin belongs to the composer content row containing the channel avatar and “Add a public comment” text. With zero margin, the avatar sat directly against the header/divider. The current patch script restores it to 8 dp (the stock value), while retaining the `arrows_expand` sort icon and `reply_layout_margin_left = 16 dp`. The script accepts either stock or previously patched values, so it repairs the prior client APK as well as a clean input.

Latest client output: `YouTube_Vanced15_CommentsPreview_SpacingFixed.apk`, package `com.vanced.android.youtube`, version 15.33.34. `aapt` confirms 8 dp top margin and 16 dp left inset; `zipalign -c 4` and `apksigner verify` (v1/v2/v3) pass. The signer certificate matches the earlier client APK. The proxy is unchanged. **Not visually tested on a connected device.**

## Latest comments/replies build (2026-12-01)

Current deliverables: `YouTube_Vanced15_CommentsHeader_Compact.apk` and `YoutubeLocalProxy-comments-replies-paged.apk`. Client changes are documented in `COMMENTS_PREVIEW_CLIENT_PATCH.md`; proxy behavior, crash investigation, and verification are in `COMMENTS_REPLIES_IMAGES_UPDATE.md`. The probe is `tools/tests/RepliesPatchProbe.java`; it validates the parent-only divider flag, paged reply continuation, multiple image source variants, and continuation-token roundtrip. No device/emulator test has been performed.

## Header camera endpoint (latest)
`YoutubeiEndpoint.topbar()` uses `CAMERA_ENDPOINT` (98957793) for 14.38+ and `UPLOAD_ENDPOINT` (63555155) below. Reason: the user's screenshot of the expected 15.33.34 screen ("Start the show / ALLOW ACCESS") is the native create flow. Unverified: whether 15.33.34 maps 98957793 to that screen (only the other project's 14.38.53 notes say so); needs a device check. Open: if it does nothing on 15.33.34, read the endpoint map (cdv) in YouTube_Vanced15.apk for the handler that shows this screen. Build not run.
Built APK YoutubeLocalProxy-camera-create-flow.apk from this source (no-Gradle recipe, debug.keystore; apksigner v1/v2/v3 ok, zipalign ok). Not installed.

## Signed-out Subscriptions zero state (latest)
Ported from `YoutubeLocalProxy-Improved-Release_4` (`subscriptionsPromo()` etc.). Files: `YoutubeiResponses.subscriptions(boolean)`, `YoutubeiEndpoint` (passes `YouTubeAuth.signedIn()`), `proto/VideoListProto.IcsContents` (field 94317419), `IconEndpoint` (`subscriptions.png`). Gate: `AppVersion.atLeast(13, 0)`. Unverified: that 15.33.34 renders the promo (their check was on 14.38.53), the button colours and the picture size. Fallback if it renders blank: restore the old link page for 15.x. Built APK `YoutubeLocalProxy-subs-promo.apk` (includes the camera endpoint change); compile, d8, zipalign and apksigner v1/v2/v3 passed, not installed.

## Library playlist rows (latest)
`YoutubeiResponses.libraryRow` returns a compact list item (`setCompactList`, proto field 48602820) for playlist rows when `AppVersion.atLeast(13, 0)`; icon rows (Watch later, Liked videos) are unchanged on purpose to keep the tint and the layout from the 15.33.34 screenshots. Unverified: look of the rows next to the icon rows on 15.33.34 (spacing, thumbnail crop). To revert, drop the `if (icon == 0 && ...)` block in `libraryRow`. Built APK `YoutubeLocalProxy-library-rows.apk` (includes camera endpoint and signed-out Subscriptions promo); compile, d8, zipalign and apksigner v1/v2/v3 passed, not installed.

## Expanded subtitle upload date (latest)
`YoutubeiResponses.slimMetadata`: expanded subtitle = full views + " · " + upload date (`publishedOn`, prefix stripped), fallback relative age; collapsed subtitle unchanged. Unverified: that `video.published` / `page.dateText` is filled for every video (otherwise it falls back to the age), and the date format ("Dec 3, 2026", UTC). Other paths (line ~2618 description box, 12.x `publishDate`) untouched. Built APK `YoutubeLocalProxy-expanded-date.apk`; compile, d8, zipalign, apksigner v1/v2/v3 passed, not installed.
