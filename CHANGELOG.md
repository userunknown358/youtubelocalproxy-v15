## Source v135: "Proxy Continued by" opens GitHub (`YoutubeLocalProxy-v180.apk`, built, NOT device-tested; signed with a NEW debug.keystore)

- The About row now carries a `urlEndpoint` (command field 4) for https://github.com/userunknown358.
- versionCode 180 / 0.5.172.

## Source v134: proof-of-origin token below Android 6 (NOT device-tested)

- `PoTokenMinter` no longer requires Android 6. Older releases load the new `assets/po_token_legacy.html` (ES5, polyfills, HTTP through `HttpClient`, `prompt()` bridge). Android 6+ still loads `po_token.html` through the same bridge as before.
- Settings checkbox is enabled on every version.
- Below Android 6: 10 s wait per call, 10 minute pause after a failure.
- `NDecoder` is unchanged (still Android 6).
- versionCode 179 / 0.5.171.

## Source v133: About category id fixed (`YoutubeLocalProxy-v178.apk`, built, NOT device-tested)

- The About page was empty on 15.33.34 even though the rows were well formed. `AboutPrefsFragment` asks `SettingsActivity.a(10009)` for its category; that compares `bfgp.a(wireValue)` with 10009, and `bfgp.a` maps wire N to N+1 (read from the dex: 10008 -> 10009, 10009 -> 10010). The proxy sent 10009 on the wire, so the client looked for a different category and found nothing.
- Fix: `aboutSettings()` writes 10008. Rows unchanged (`bffh` = bfen field 76886494: title 1, summary 3, command 4; the popup is a `confirmDialogEndpoint`, which `apzu` runs through the command executor).
- 17.03.38 not read: its `bfgp` may differ.
- versionCode 178 / 0.5.170. Built by hand as in v117, signed with `debug.keystore` from YoutubeLocalProxy-source-v116.zip.

## Source v132: "About the proxy" main-list entry removed (`YoutubeLocalProxy-v177.apk`, built, NOT device-tested)

- Tapping the main Settings list entry "About the proxy" (server entry 173548507) closed Settings. Read from 15.33.34: `SettingsActivity`'s tap handler (key `subscription_product_setting_key`) copies the entry's command into a `navigation_endpoint` extra and starts the main activity, so Settings always closes for this entry type (log 31_12-01-53-59_668: `WatchWhileActivity` LAUNCH_SINGLE_TASK from `SettingsActivity`). 17.03.38 was not read, only the log.
- Fix: `aboutProxyEntry()` and its `out.writeBytes(6, ...)` are gone; the About category (10009, rows "Proxy Continued by" and the "Project information" popup) in `aboutSettings()` is the only About entry. Nothing else changed.
- versionCode 177 / 0.5.169. Built by hand as in v117 and signed with the project's `debug.keystore` (from YoutubeLocalProxy-source-v116.zip), so it installs over earlier builds.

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

## Source v116: Explore page with category tiles (`YoutubeLocalProxy-v116.apk`, built, NOT device-tested)

- Screenshots 89370/89371. The 15.33.34 client (YouTube_Vanced15.apk) has no tile grid and no tile pictures (the art in the screenshots is sent by YouTube's servers), so: FEexplore (15.33+, no category param) = three two-card shelves (Trending | Music, Gaming | News, Movies & Shows | Fashion & Beauty), then "Trending videos". `YoutubeiResponses.explorePage`, `exploreTileRow`; cards are `VideoCardProto` with a browse endpoint (new `setEndpoint`) and only a picture.
- Tile pictures: `IconEndpoint` explore_KEY.png, 480x270, rounded, colour gradient, label, white icon. Icons are the client's own drawables, converted to white PNGs in assets (`explore_ic_trending/music/gaming/news/movies.png`: quantum_gm_ic_youtube_trending_grey600_24, quantum_ic_music_note_white_24, ic_gamepad_black_24dp, quantum_ic_breaking_news_alt_1_black_24, quantum_ic_local_movies_grey600_24). No Fashion icon in the client: the hanger is drawn.
- A tile browses FEexplore with `vtpcat:NAME` (existing category list with the chip row); Fashion added to `TRENDING_CATEGORIES`; Trending opens the whole chart. The chip "All" on those pages returns to the tiles. Cache key exploretiles_GL_v1.
- Unverified: that the carousel cards draw without a title, their width (two per row only if the card width allows it) and the picture's aspect in the card. Not done: the "Artist/Creator on the Rise" feature (server-side data).
- versionCode 161 / 0.5.153.

## Source v115: "Custom feed" chip removed (`YoutubeLocalProxy-v115.apk`, built, NOT device-tested)

- Chips YouTube sends (Home and the related list on the watch page) are read in `InnertubeEndpoint.collectChips`; a chip labelled "Custom feed" is dropped there. The proxy has no such chip of its own, so if it still shows, it is drawn by the client.
- versionCode 160 / 0.5.152.

## Source v114: Recent shelf, second attempt + report page (`YoutubeLocalProxy-v114.apk`, built, NOT device-tested)

- v113 did not bring the shelf back. Cause still unknown. The history cards are now identical to the Watch later cards that are known to draw: plain thumbnail, no progress overlay, no painted bar.
- History entries go through the same test as Watch later (valid id, title, channel); if none passes, Watch later is listed.
- New page http://127.0.0.1:8080/proxy/recent: the app version, every history entry the last Library answer saw (ok/skip, channel, duration, watched %) and how many videos the shelf got. Open the Library, then this page.
- versionCode 159 / 0.5.151.

## Source v113: Recent shelf with a real history, History list as compact rows (`YoutubeLocalProxy-v113.apk`, built, NOT device-tested)

- Screenshot 89364 (target): History videos as compact rows (small thumbnail left, title, channel, "age - views", 3-dot menu, duration badge). `FEhistory` is now always sent as compact rows (was the wide feed cards on 14.38+).
- Recent shelf vanished when the account had a real watch history, but drew with Watch later videos. The only differences: history videos have progress > 0 (the card then carried the resume-playback overlay 110282477) and may have no channel. Inferred cause, not confirmed on a device: the resume overlay. It is no longer sent; the progress bar is painted into the thumbnail (`/proxy/thumb/ID_PERCENT.jpg`) on every client. Entries without a channel are skipped.
- versionCode 158 / 0.5.150.

## v158 (source v89): v157 reverted (`YoutubeLocalProxy-v158.apk`, built, NOT device-tested)
- Screenshot 85790 (v157): text first, name/time under it, icons spread to the edges = the `backstage_post` layout. I misread the branch in `Lrav.d`: the loop tests `v4 == 1` -> flag X + `ac` (backstage_post) and `v4 == 5` -> flag Y + `aa` (comment_infoline_above); so raw 5 was right for 17.03.38 and v157's "raw 1" was wrong. The v157 entry's cause text is wrong; ignore it.
- `infolineAboveStyle()` returns 5 again. Cache key comments_v8_. versionCode 128 / 0.5.120.
- Still open (target 85768): icons level and the reply icon without count. In 85788 (v156 look) the dislike and reply icons sit about 3-4 dp lower than like; the target's like is the filled (selected) icon. Untested idea: the icon enums (LIKE 160, DISLIKE 51, COMMENT 243) map to drawables with different padding; compare them in the dex (icon enum -> drawable switch) and pick the ones that line up.

## Source v112: larger channel pictures on Subscriptions (built, not device-tested)

- 13.0 to 15.32 get the same large channel bar as 15.33.

## Source v111: no header bell on 13.0 to 15.19 (built, not device-tested)

- Those versions keep Notifications in the bottom bar only.

## Source v110: videos with no direct 360p link (built, not device-tested)

- When no client gives a 360p file, the video is muxed from the separate streams before giving up.

## Source v109: stutter in playlists (built, not device-tested)

- While one video is being played, no muxed file or background sound is prepared for another.

## Source v108: HLS experiment for long videos (built, not device-tested)

- Android below 6.0, videos over 22 minutes: YouTube's HLS playlist (up to 360p) relayed by the proxy when a client offers one; otherwise as before.

## Source v107: 401 partway through long videos (built, not device-tested)

- A refused media link is looked up again and the download carries on (preparing and playing).
- Fragment headers are read 12 at a time instead of 32.

## Source v106: long videos on small-heap phones (built, not device-tested)

- Classic MP4 up to 3000 fragments on every device (small heaps were limited to 500, about 28 minutes).
- Stored mux plans from older builds are not reused.

## Source v105: YouTube's own servers first (built, not device-tested)

- New option, on by default: streams come from YouTube; enabled instances are only a fallback.

## Source v104: 13.0 to 15.19 (built, not device-tested)

- Recent shelf sent as the item-section card carousel (library-recent); replaces the v99 compact cards.
- Notifications tab added to the bottom bar.

## Source v103: 403s and stutter from a 4.4 log (built, not device-tested)

- IOS_PRODUCER client (from the main branch) is tried first for video and audio streams.
- Removed the timer that cleared every cache every 7 seconds; the Clear cache button stays.

## Source v102: refused links on Android 4.4 (built, not device-tested)

- Looked-up video/audio links are tested at their end before muxing; refused ones fall through to another instance or client.
- Below Android 6 instance links are relayed by the proxy. A 403 during playback drops the cached plan and lookups.

## Source v100: Recent falls back to Watch later (built, not device-tested)

- With an empty watch history the Library's Recent shelf lists Watch later videos (read only, title unchanged).

## Source v99: Recent shelf on 14.x (built, not device-tested)

- 14.x gets the Recent shelf with compact cards (14.38+ used the 15.33 vertical card), also when the account has no playlists. Signed in only.

## Source v98: Invidious instance options (compiled only, not device-tested)

- Android below 6.0: optional third-party instances from a JSON list (off by default), with the proxy's own lookups as fallback.
- Self-hosted instance is now an option (off by default) with a Reset instance button. An address saved earlier is ignored until the option is ticked.

## v157 (source v88): 17.x comment layout value corrected, icons level (`YoutubeLocalProxy-v157.apk`, built, NOT device-tested)
- Screenshot 85788: like/dislike/reply icons not level and "5 REPLIES" below. User: YouTube's own 17.03 drew the row level (as 85768).
- Cause (17.03.38 dex, `Lrav.d`): commentRenderer field 59 {enum}: raw 1 -> `comment_infoline_above` (0x7f0e00ff), raw 5 -> `backstage_post` (0x7f0e007f, the community post layout with postv21 toolbar sizes), none -> `comment_infoline_below`. The proxy sent 5 (right for 15.33/16.40, wrong for 17.x). Now `infolineAboveStyle()`: 1 for 17.0+, 5 below.
- Other toolbar-style field: `Lafbk` field 58 `Lafbn` {1: enum}; enum 6 switches to `comment_action_toolbar_with_labels`. Not used.
- Cache key comments_v7_ (use Clear cache). versionCode 127 / 0.5.119. If 17.x still shows a different row than 85768, the next suspects are the remaining fields of the layout (reply count is still sent; the overflow menu position is the client's).

## v156 (source v87): creator heart on comments, 17.x (`YoutubeLocalProxy-v156.apk`, built, NOT device-tested, never run against YouTube)
- Request: comment row like screenshot 85768 (like 2, dislike, reply icon, then the creator's picture with a heart). The proxy did not send the heart.
- Read from the user's `YouTube_Vanced.apk` = 17.03.38 (read only, not modified): `Lrav.lG` binds a comment; `Lrbk.a` draws the heart from `Lkxa.g(id, Laezz, Z)` -> `Lafjs`. Action buttons `Laezz` (extension 66744747) field 15 = `Lafjt` {128905810: `Lafjs`}. `Lafjs`: field 1 = creator picture (same Thumbnails message as the author picture, `Lakpa`), field 5 = hearted (bool). Field 16 (enum that dims the badge) is not sent. Field numbers come from the lite-proto info strings (`tools/pbdec3.py Lafjs`), not from a captured real message.
- Data: YouTube's `engagementToolbarStateEntityPayload.heartState` (\*_HEARTED) and `commentEntityPayload.toolbar.creatorThumbnailUrl`. Key names are from memory of the web answer, not checked against a live answer; if no heart shows, check these two first (`InnertubeEndpoint.attachToolbars`, `walkCommentEntities`).
- Only sent for client 17.0+ (decoded from 17.03.38; 16.40.36 not checked). New setting Settings > Layout > "Creator heart on comments (17.x)" (`comments_creator_heart`, default ON). Turn it off if comments stop loading. Comment cache key is now `comments_v6_`; use Clear cache once.
- Not done: "Read more" under long comments (client behaviour, not looked for), the reply icon without its count (the count is still sent), liking/unliking the heart (creator action).
- The uploaded 20.02.40 captures (`watch2.zip`) are element-based comments (`comment_thread.eml-ja`, controllers in client code); they cannot be replayed on 16.x/17.x, so they were not used.
- Build: `bash tools/build_nogradle.sh` (output v156; versionCode 126 / 0.5.118; no Gradle).

## v155 note (source v86): the client patch was withdrawn
- The user does not want the client APK modified. `YouTube-16.40.36-topmenu.apk` and its patch script are removed; ignore the client patch in the v155 entry below. The v155 proxy APK is unchanged and works with the original client: compact row, overflow menu at the bottom right.
- Open (proxy only): top-right menu with the compact row. In 16.40.36 the native renderer's field 53 ties the top menu to the labelled toolbar. Untested route: a server-sent elementRenderer comment, which needs a captured real one.

## v155 (source v85): field 53 removed; top menu done by a client patch (`YoutubeLocalProxy-v155.apk`, built, NOT device-tested)
- Field 53 (v154) moved the menu but switched to the labelled toolbar (screenshot 85767: spread icons, count below). Removed.
- Client: `YouTube-16.40.36-topmenu.apk`: in classes4.dex, `Lxyt.o(Laqfu;...)` offset 0x21 `if-eqz v1` -> two nops, so `top_action_menu_anchor` is always used and the compact toolbar stays. Signed with the AOSP testkey, as the uploaded APK was. NOT device-tested.
- Cache key comments_v5_. versionCode 125 / 0.5.117.

## v154 (source v84): comment overflow menu at the top right (`YoutubeLocalProxy-v154.apk`, built, NOT device-tested)
- Channel names confirmed working by the user (screenshot 85765).
- 16.01+: commentRenderer field 53 = {1: 6} on comments that have actions. Read from the 16.40.36 dex: `Lxyt.e` sets `m`; `Lxyt.o` then shows `top_action_menu_anchor`; `Lxyt.oD` binds `action_toolbar_with_labels` from field 10 (like field 1, dislike 7, reply 2). Like count comes from the toggle's UpdateCommentVoteAction text, already sent. Other client versions not checked.
- Creator heart not sent: the toolbar reads it from commentActionButtons field 15; the proxy does not parse hearts yet.
- Cache key comments_v4_. versionCode 124 / 0.5.116.

## v153 (source v83): comment loaders keep the app version (`YoutubeLocalProxy-v153.apk`, built, NOT device-tested)
- User's v152 report: three lookups "skipped: app version 6.0", two request-thread lookups left no handle. `CommentsTask` and `CommentsPrefetch` run on worker threads without the request's `AppVersion`; they now carry it.
- The report also lists the first 5 author names sent. Inference, not confirmed: the handle seen on screen came from an answer built by a worker thread. versionCode 123 / 0.5.115.

## v152 (source v82): comment name report, handle answers not cached (`YoutubeLocalProxy-v152.apk`, built, NOT device-tested)
- v151: user reports no change. Cause still unknown. The user's 16.40.36 APK was checked for local addresses (localhost:8080 present; which string is the API host was not traced in code).
- New page http://127.0.0.1:8080/proxy/names shows lookups and errors. Comment cache key is now comments_v3_; an answer with a handle left in it is not cached.
- If the page shows no lookup after opening comments, the answer did not come through `comments()` in this build. versionCode 122 / 0.5.114.

## v151 (source v81): comment names, second attempt (`YoutubeLocalProxy-v151.apk`, built, NOT device-tested, never run against YouTube)
- v150 on device (screenshot 85759): handle still shown ("(edited)" appeared, so v150 was running). Cause not known; inferred: the lookup failed or timed out (RSS unreliable, 3 s browse limit).
- Browse first with 5/8 s limits, RSS second; an answer waits up to 9 s. Logs under tag `AuthorNames` (`adb logcat -s AuthorNames`).
- Open: the overflow menu is bottom right, the target (85757) has it top right; creator heart not sent. versionCode 121 / 0.5.113.

## v150 (source v80): comment authors by channel name on 16.01+ (`YoutubeLocalProxy-v150.apk`, built, NOT device-tested, never run against YouTube)
- Request: comments like screenshot 85757, with the user name instead of the "@handle" and no white box behind it.
- New `AuthorNames`: handle -> channel title from the channel RSS feed, else InnerTube browse; cached in memory; an answer waits at most 4 s, later names appear on the next load. Applied to comment lists and reply pages, not the old GData feed.
- "(edited)" is kept after the age. 16.01 now also gets the "name - time above text" layout (was 16.02+).
- No white box: the proxy sends no channel-owner badge. Not done: the creator heart (field not known; needs the 16.x client dex).
- versionCode 120 / 0.5.112. Use the Clear cache button after installing.

## v149 (source v79) - "No comments yet" removed, temporarily (built, NOT device-tested)
- User request. `YoutubeiResponses.ZERO_STATE_ENABLED = false` makes `hasZeroState()` false: no empty-state element or its templates are sent, on the watch page or in the comments panel (the panel answers as for any empty page). Set it to true to bring it back; the v144-v148 asset changes stay in the tree.

## v148 (source v78) - empty state element gets its own header identity (built, NOT device-tested)
- v147 still redrew the box stacked after: empty comments panel, close, scroll away and back.
- `zero_state_grey.bin` header field 5 changed (instance number 6075 -> 6076, 64-bit id first byte 0xea -> 0xeb). These are the last element identifiers shared with the box and are not in the template. Box assets unchanged.

## v147 (source v77) - empty state no longer shares its entity key / template id with the box (built, NOT device-tested)
- Report on v146: open a video's empty comments panel, close it, scroll away and back: the box is centred / stacked again.
- The empty-state element (`zero_state_grey.bin`) carried the same entity key (base64 `EgtWRHVrZVBaaTdTOCB9KAE`) and decimal template id (`1797111150785374152`) as the comments box. It now has its own (`EgtYRHVr...`, `...153`). Box assets unchanged.

## v146 (source v76) - comments box no longer redrawn from the empty state's template (built, NOT device-tested)
- Screenshot 85751 (v145): the box is right at first, then centred with the count below after scrolling away and back (the client rebuilds the view).
- Fix: the empty state's template (`zero_state_grey_templates.bin`) has its own component ids (`id.ui.comment_zero_stat2`, `..._secondary_text`); they were shared with the box template. Box assets unchanged.

## v145 (source v75) - empty state gets its own template base name; box layout back (built, NOT device-tested)
- Screenshot 85749 (v144): the comments container drew \"Comments\" centred with the count under it. v144 changed only the empty state's assets, so the client shares template state between the two (same base name `comment_zero_state.eml-fe`).
- Fix: `zero_state_grey*.bin` use base name `comment_zero_stat2.eml-fe` (+ hash `...3c71`, theme `...c9e1`). The comments box assets are byte-identical to v143 and v144.

## v144 (source v74) - "No comments yet" stacked and centred again (built, NOT device-tested)
- Screenshot 85744: title and subtitle side by side, left aligned; wanted stacked and centred (85745). The empty state's template was already the captured stacked layout, but its names (template `...3739`, theme `...bf45`) were also names of earlier trial layouts that the client caches by name.
- Fix: `zero_state_grey.bin` / `zero_state_grey_templates.bin` now use fresh names (template `eda2fd6389653c71`, theme `...edc9e1`), set in `tools/make_comments_box_assets.py`. Every other asset (comments box, light box, zero_state.bin) is byte-identical to v143.

## v143 (source v73) - Recent cards show the real duration, not LIVE (built, NOT device-tested)
- Bug (screenshot 85743, 17.03.38): every Recent card badge read LIVE. `VideoCardProto` wrote the time status as style=1 (field 2) + text in field 4 (read from 15.33.34); the 17.x client treats a non-zero field 2 as LIVE.
- Fix: on 17.0+ the card writes the same time status the video_with_context cards use: text in field 1, no style (`VideoCardProto.setDurationAsText`). 15.33 to 16.x keep the old layout.

## v142 (source v72) - watch-page chips start below the comments box (built, NOT device-tested)
- Bug: the related chip row (All / From <channel> / Related / For you) was visible while the comments container was still on screen. It is the header of the related shelf, which came right after the comments.
- Fix (server only, 15.33+ with chips): the first 2 related videos (`CHIP_LEAD_VIDEOS`) are a plain section above the shelf; the chip row follows them. A chip tap replaces only the shelf's list.

## v141 (source v71) - old comments title back (built, not device-tested)
- v140 reverted: the icon header is off by default again (key comments_title_icon).

## v140 (source v70) - chevron icon at the top right (built, not device-tested)
- "Comments title with icon" is now on by default (new key comments_title_chevron). It replaces the title row with a comments_header; stock 17.x may draw sliders.

## v139 (source v69) - old preview back, avatar at channel size (built, not device-tested)
- v137/v138 (owner-row preview) reverted. The avatar is drawn at the channel row's size and left edge (the v131 method); the text does not move.

## v138 (source v68) - channel-style comment avatar on 15.33 too (built, not device-tested)
- 15.33+ now uses slimOwnerRenderer for the comments preview row. Unverified on 15.33: that the section draws the row, and the tap.

## v137 (source v67) - comment avatar drawn like the channel avatar (built, not device-tested)
- 16.01+: the comments preview row uses the channel row's renderer (slimOwnerRenderer). Unverified: that a tap opens the comments panel.

## v136 (source v66) - darker comments count (built, not device-tested)
- Dark theme: the comments count is grey (858585) beside the light grey "Comments" (E1E1E1).

## v135 (source v65) - comments avatar (built, not device-tested)
- The comments row shows the commenter's picture, or yours on "Add a comment...", not the channel's.

## v134 (source v64) - comments preview (built, not device-tested)
- The comments row shows the channel's picture.
- Only one-line comments are previewed; otherwise "Add a comment...".

## v133 (source v63) - comments avatar position (built, not device-tested)
- The comments avatar is back at the far left, at the app's full size.

## v132 (source v62) - comments text and spacing (built, not device-tested)
- Comments title and preview light grey (new switch "Light comments text", on by default).
- The comments avatar sits closer to the text.

## v131 (source v61) - comments avatar (built, not device-tested)
- The "Add a comment..." avatar is sharper, the same size as the channel row's, and on your own videos is the same picture.

## v130 (source v60) - this device only (built, not device-tested)
- The proxy listens on 127.0.0.1 only; other devices on the network can no longer connect.

## v129 (source v59) - private videos (built, not device-tested)
- Own private videos: signed TV client added ahead of the signed browser client, with the TV player script for its links.
- Second (brand) channels are now identified on signed requests (`X-Goog-PageId`).
- Player cache is separated per channel; private videos stay at 360p and are not sent to Invidious instances.

## v128 (source v58): comments count back, light grey preview on the dark theme (`YoutubeLocalProxy-v128.apk`, built, NOT device-tested)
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

### v122 (source v52): comments title on light theme (built, NOT device-tested)
- The comments box theme colour table is grey 858585 too; new theme name and template hash.

### v121 (source v50): Purchases row tap (`YoutubeLocalProxy-v121.apk`, built, NOT device-tested)
- urlEndpoint was sent as 49548181, which is not in the 17.03.38 dex; it is 49679253 (as HeaderButtonProto already used). Fixed everywhere: Library Purchases, account menu links, create button link. versionCode 91 / 0.5.83.

### v120 (source v49): no made-up count on the Library Downloads row (`YoutubeLocalProxy-v120.apk`, built, NOT device-tested)
- Removed the fixed "4 videos" subtitle. The downloads live in the YouTube app; the proxy does not get the list. A real count needs a client-filled row, if the client has one (unchecked, needs the APK). versionCode 90 / 0.5.82.

### v119 (source v48): a blocked video does not play (`YoutubeLocalProxy-v119.apk`, built, NOT device-tested)
- player (Shorts too) answers UNPLAYABLE "This video is unavailable" for a blocked video id. versionCode 89 / 0.5.81.

### v118 (source v47): own channel exempt from blocking (`YoutubeLocalProxy-v118.apk`, built, NOT device-tested)
- The signed-in channel is never blocked or filtered, and its videos get no block menu items. Removed the guess in channel() that saved the first channel visited as the account's own; the id now comes from YoutubeiEndpoint.ownChannel(config). versionCode 88 / 0.5.80.

### v117 (source v46): a blocked channel's page answers 400 (`YoutubeLocalProxy-v117.apk`, built, NOT device-tested)
- Browse of a blocked UC id (and the VTPBLOCK_ button) returns HTTP 400. Unblock: Settings > Blocked. versionCode 87 / 0.5.79.
- TODO: "Block channel" in the channel page's toolbar ⋮ menu (screenshot 85543). Needs the client APK to find which field, if any, fills that menu.

### v116 (source v45): block videos and channels (`YoutubeLocalProxy-v116.apk`, built, NOT device-tested)
- Video ⋮ menu: "Not interested" and "Don't recommend channel" send `vtpblock|…` tokens to comment/perform_comment_action (BlockList.java). Channel header: BLOCK / UNBLOCK CHANNEL button (browse `VTP(UN)BLOCK_<id>`; 15.x uses c4 field 21, unverified).
- Filtered: Home, Trending, chips, Subscriptions, Shorts, search (videos, channels), Up next. Not filtered: channel pages, playlists, history. Entries without a channel id match by name; without either, not at all.
- Remove in the proxy: Settings > Blocked. Not part of the data export. versionCode 86 / 0.5.78.

### v115 (source v44): full-width post tidy-up (`YoutubeLocalProxy-v115.apk`, built, NOT device-tested)
- v114 on device: full width works. Body runs white, no blank lines after the age, footer sends no content. Dividers come from the app's row layouts. versionCode 85 / 0.5.77.

### v114 (source v43): full-width post text, trial setting (`YoutubeLocalProxy-v114.apk`, built, NOT device-tested)
- `posts_full_width` (off): post row (header), AboutRenderer (text), post row (picture, buttons). Channel response is cached, so restart the proxy after switching. versionCode 84 / 0.5.76.

### v113 (source v42): post action row as in v110 (`YoutubeLocalProxy-v113.apk`, built, NOT device-tested)
- v112 on device: header right, counts still under the icons. Back to v110's {1: 1} without field 53; header stays in the text. Menu expected bottom right. versionCode 83 / 0.5.75.

### v112 (source v41): post header in the text, default action row (`YoutubeLocalProxy-v112.apk`, built, NOT device-tested)
- {1: 5} moved the counts under the icons. No field 59 now; author and age are the first lines of the text; menu field 53 kept (unverified with this layout). versionCode 82 / 0.5.74.

### v111 (source v40): community post age under the name, sent by the proxy (`YoutubeLocalProxy-v111.apk`, built, NOT device-tested)
- v110 showed comment_infoline_below on device. Back to {1: 5} + menu field 53; the age is a grey first line of the text, so the body stays indented beside the avatar column. versionCode 81 / 0.5.73.

### v110 (source v39): community posts use backstage_post again (`YoutubeLocalProxy-v110.apk`, built, NOT device-tested)
- `communityPost` field 59 = {1: 1} (was {1: 5}); field 53 (menu position, added for the v102 layout) no longer sent. Icons unchanged. versionCode 80 / 0.5.72.

### v109 (source v38): previous comments title is the default again (`YoutubeLocalProxy-v109.apk`, built, NOT device-tested)
- The v108 header title is now the setting "Comments title with icon" (`comments_title_icon`, off). versionCode 79 / 0.5.71.

### v108 (source v37): comments title in its own header with an image slot (`YoutubeLocalProxy-v108.apk`, built, NOT device-tested)
- Title/count is a title-only comments_header with a cosmetic sort menu (icon 662), separate from the preview. The icon drawn depends on the client; a divider or different spacing between the two blocks is possible. versionCode 78 / 0.5.70.

### v107 (source v36): two-line comments preview (`YoutubeLocalProxy-v107.apk`, built, NOT device-tested)
- One line: input-style row (centred). Two lines: commentThreadRenderer row (text at the top), second line cut with an ellipsis. A short spill stays on one line. versionCode 77 / 0.5.69.

### v106 (source v35): white comments preview text (`YoutubeLocalProxy-v106.apk`, built, NOT device-tested)
- Preview run sends colour (field 8); the comment/reply inputs are unchanged. Not checked whether the client applies it in the simplebox. versionCode 76 / 0.5.68.

### v105 (source v34): comments preview cut to one line (`YoutubeLocalProxy-v105.apk`, built, NOT device-tested)
- `previewRowText` estimates text width and adds an ellipsis before the row would wrap. versionCode 75 / 0.5.67.

### v104 (source v33): comments preview uses the input row (`YoutubeLocalProxy-v104.apk`, built, NOT device-tested)
- 15.33+: the preview is now comments_header {2: commentSimpleboxRenderer}, the same as "Add a public comment...", instead of a commentThreadRenderer, so the text should be centred by the app's own layout. Removes the blank-line spacing workaround. Text colour now comes from the client layout (likely grey).
- versionCode 74 / 0.5.66.

### v103 (source v32): post overflow menu at the top right (2026-12-22; `YoutubeLocalProxy-v103.apk`, NOT device-tested)
- v102 device screenshot 85495: name/time moved above the text, but the menu stayed bottom right (v102 assumed the layout alone would move it).
- 14+: `communityPost` also sends commentRenderer field 53 = {1: 6}. Read from 17.03.38 (`Lrav.d/o/lG`, schema of `Lafbk`/`Lafbn`). This style also inflates `action_toolbar_with_labels` (kept hidden without legacy data) and skips `Lrav.n` (creator heart binding). Other versions not checked.
- versionCode 73 / 0.5.65.

### v102 (source v31): community posts show name above the text (2026-12-22; `YoutubeLocalProxy-v102.apk`, NOT device-tested)
- 14+: `communityPost` sends commentRenderer field 59 = {1: 5} (`comment_infoline_above`). Checked in 17.03.38 (`Lrav`: 5 -> infoline_above, 1 -> backstage_post, absent -> infoline_below). 14.x not checked (no APK).
- Differs from the target: name and time share one line, text is beside the avatar, no share arrow. `comment_share_button` exists only in `backstage_post`'s toolbar and no 17.03.38 code references it, so an arrow or an exact layout needs a client patch.
- versionCode 72 / 0.5.64.

## v96 (2026-12-22)
- Comment preview text white (was grey). Untested. versionCode 66 / 0.5.58.

## v95 (2026-12-22)
- Comment preview limit 44 -> 78 code points. Untested. versionCode 65 / 0.5.57.

## v94 (2026-12-22)
- Carousel trial: reverted the v93 rewrap; element key (field 6) kept as captured. Untested. versionCode 64 / 0.5.56.

## v93 (2026-12-22)
- Carousel comments trial: element content moved to the zero-state wrapper shape (172660663.3.1) to stop the comments box disappearing. Untested on a device. versionCode 63 / 0.5.55.

### v91: dislike count on the Shorts player (2026-12-22; `YoutubeLocalProxy-v91.apk`, NOT device-tested)
- 2026-12-22 v92 (source only, NOT built or device-tested): opt-in carousel comments box trial (setting `comments_carousel`, default off); see HANDOFF.md.
- likeButtonRenderer now sends the dislike texts (fields 7-10, read from the 17.03.38 dex) and the like texts for state changes (5, 6). Count comes from Return YouTube Dislike, so that setting must be on; otherwise "Dislike". versionCode 61 / 0.5.53.

### v90: view counts on the Subscriptions, Search and watch Shorts shelves (2026-12-22; `YoutubeLocalProxy-v90.apk`, NOT device-tested)
- Shorts lists are requested in English so the count text can be read; spoken label as a second source; Shorts still without a count are looked up (2 s budget, a late one shows on the next refresh). versionCode 60 / 0.5.52.

### v89: each Shorts shelf relates to its page (2026-12-22; `YoutubeLocalProxy-v89.apk`, NOT device-tested)
- Search: Shorts found for the query. Subscriptions: newest Shorts of up to 12 subscribed channels (signed in only). Watch: related Shorts, then Shorts found for the video title. No generic recent Shorts on these pages; Home unchanged.
- Unverified: the shortsLockupViewModel parsing and the channel Shorts tab params (no network at build time). versionCode 59 / 0.5.51.

### v88: search filter icon and dialog (2026-12-22; `YoutubeLocalProxy-v88.apk`, NOT device-tested)
- Cause: the app shows the filter icon only when the search response has a filter header (field 13); the proxy sent none. Layout read from the 17.03.38 dex (see `SearchFilters.java`).
- Chosen filters (request field 20) become YouTube search `params`; kept across result pages. No Shorts shelf on a filtered search. "Upload date" sorting and "Last hour" are left out (I believe YouTube dropped them; not checked).
- Unverified: on a device; client versions other than 17.03.38. versionCode 58 / 0.5.50.

### v87: Shorts shelf inside Subscriptions, Search and the watch page (2026-12-22; `YoutubeLocalProxy-v87.apk`, NOT device-tested)
- Replaces the v86 Shorts chips (screenshot 85379: user wants the shelf in the page itself).
- Subscriptions: first video, reel shelf (feed Shorts, else recent), rest. Search (first page): shelf under the first result, from `query #shorts`. Watch: above the related chip bar if there are chips, else after the second related video.
- Setting `shorts_shelf` now covers all four pages; 16.01+ only.
- Unverified: whether the search and watch lists draw reelShelfRenderer. versionCode 57 / 0.5.49.

### v86: Shorts chip on Subscriptions, Search and the watch page (2026-12-22; `YoutubeLocalProxy-v86.apk`, NOT device-tested)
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

## 2026-12-20 - Merge: account-page v8 + overlay v38
- 2026-12-21 (v50, built, NOT device-tested): the comments box shows the top comment beside the avatar.
- 2026-12-21 (v49, built, NOT device-tested): the element comments box applies from 15.33.
- 2026-12-21 (v48, built, NOT device-tested): the "Up next" card carries its Cancel and Play now buttons, without which the app ignored it.
- 2026-12-21 (v47, built, NOT device-tested): the player gets the "Up next" countdown card for the end of a video.
- 2026-12-21 (v46, built, NOT device-tested): signed-out Library picture is the client's own rounded folder.
- 2026-12-21 (v45, built, NOT device-tested): signed-out Subscriptions picture has a transparent play triangle.
- 2026-12-21 (v44, built, NOT device-tested): restored the signed-out account icon, Subscriptions page and Library page lost in the 2026-12-20 merge.
- 2026-12-21 (v43, built, NOT device-tested): 17.x header bell is the outline bell; the 15.x empty Notifications page is used on all versions.
- 2026-12-21 (v42, built, NOT device-tested): 16.40+ comments box is the element layout of screenshot 84847 (replaces the v41 owner-row header). versionCode 16 / 0.5.8.
- 2026-12-21 (v41, built, NOT device-tested): comments box changed to the layout in screenshot 84847 (14 sp title, grey count, avatar), 16.19+. versionCode 15 / 0.5.7.
- 2026-12-21 (v40, built, NOT device-tested): count missing in v39; text sizing restored to v36, new template name. versionCode 14 / 0.5.6.
- 2026-12-21 (v39, built, NOT device-tested): removed the "Comments box" setting. 16.40+ always uses the title + grey count beside it + avatar box (text 92%); older versions keep the previous default. Unused styles removed. versionCode 13 / 0.5.5.
- Combined the v8 full source with the v32b/v36/v38 overlays (v38 newest; it contains v32b and v36). Took v38's HANDOFF.md, SettingsActivity.java, YoutubeiResponses.java; app/build.gradle set to versionCode 12 / 0.5.4 to match the v38 handoff. PLS_READ.md: new rule, never deliver a patch/overlay, always the full source. Not built, not device-tested.

## 2026-12-19 (8) - accounts_list: accountStateToken + 11.01 flag numbers

## 2026-12-19 (7) - upload FAB endpoint field fix (11.01)

## 2026-12-19 (6) - account playlists on the 11.01 Account tab

## 2026-12-19 (5) - 11.01 Account header
- Tab header (field 7): banner, avatar, name, red camera FAB. Not device-tested.

## 2026-12-19 (4) - 11.x Back keeps the tab bar
- Tab browse ids (FEtrending/FEsubscriptions/FEaccount) answer with the tabbed home on 11.x.

## 2026-12-19 (3) - build fix
- Include assets/ in the APK (missing since the account-page builds; broke watch page).

## 2026-12-19 (2) - 11.01 Account page v2
- Correct 11.01 icon ids (2, 10, 117), one part per section, heading "Library (A-Z)", new layout restricted to major < 12 (v12+/v15 code path identical to before).

## 2026-12-19 - 11.01 Account page matches 2016 reference
- Account tab/FEaccount: History, My videos, Watch Later | Library (A-Z) + Liked videos | Get YouTube Red; Notifications and Available offline removed. Not device-tested.

# Unreleased
- 2026-12-19 (built as `app-debug.apk` and installed on device): Fix for pre-populated Subscriptions and Account tab content on initial launch.
  - `YoutubeiEndpoint.java`: Subscriptions feed (`FEsubscriptions`) and `subscribedChannels` (`channelBar`) are now fetched when building initial home browse (`FEwhat_to_watch`).
  - `YoutubeiResponses.java`: `home(...)` populates Tab 2 (Subscriptions) with `subsBar` (`ChannelBarProto` horizontal channel avatar strip + `Videos only` filter header + videos list) right on app startup, so selecting the tab immediately displays the complete layout without needing a page refresh or back navigation.
- 2026-12-18 (built as `app-debug.apk` and installed on device): YouTube 11.01 icon and protobuf payload format fixes for `activeAccountHeaderRenderer`.
  - Subscriptions tab icon in `YoutubeiResponses.home()` updated to `68` (`ic_tab_subscriptions` in YouTube 11.01 tab icon table).
  - Attached `activeAccountHeaderRenderer` (77195710) as browse page header (`root.addHeader(...)`) with formattedString and thumbnail payloads.
  - Section headers and layout updated for History (`FEhistory`), My videos (`FEmy_videos`), Notifications (`FEnotifications_inbox`), Watch later (`VLWL`), Available offline (`OFFLINE_ENDPOINT` 51958981), and Playlists (A-Z).
- 2026-12-18 (client rebuilt, NOT device-tested): `ProxyAuth` logs to logcat tag `ProxyAuth`; `accounts()` returns an empty list instead of the phone's real Google accounts when the proxy is unreachable. The user's log showed the previous patched APK was refused by Android (signature mismatch), so it never ran: uninstall `com.yotob.eleven` first.
- 2026-12-18 (client rebuilt, NOT device-tested): `ProxyAuth` logs to logcat tag `ProxyAuth`; `accounts()` returns an empty list instead of the phone's real Google accounts when the proxy is unreachable. The user's log showed the previous patched APK was refused by Android (signature mismatch), so it never ran: uninstall `com.yotob.eleven` first.
- 2026-12-18 (client `YouTube_11.01.70_ProxySignIn.apk` built and signed, NOT device-tested): sign-in hooks for the 11.01.70 client. The earlier proxy-only change (SIGN_IN_VERSION 11) was not enough because the client still used Google Play services for account and token. `tools/client_11_01_signin/` (`ProxyAuth.java`, `patch_client_11_01_signin.py`): `gmr.a(String,String)` token from `/proxy/token`, `gmr.a(String)V` no-op, `gmr.b`/`gmu.b` accounts from `/proxy/account`, `hka.g` add account opens the proxy `LoginActivity`. Proxy: `LoginActivity` exported in the manifest (rebuild the proxy). New client cert (zip `debug.keystore`) differs from the uploaded `11_01.apk`: uninstall the old client first.
- 2026-12-18 (built as `app-debug.apk` and installed on device): Sign-in support added for YouTube 11.01.70 (`11.01.apk`).
  - `YoutubeiEndpoint.SIGN_IN_VERSION` lowered from 12 to 11 so 11.x apps trigger sign-in authentication state handling rather than forcing anonymous mode.
  - `YoutubeiResponses.account()` (`FEaccount` tab used by 11.x) now outputs interactive "Sign in", "Switch account", "Sign out", and "Settings" endpoints using `SIGN_IN_ENDPOINT` (49706687), `SIGN_OUT_ENDPOINT` (54240896), and `SETTINGS_ENDPOINT` (50078082).
  - Verified `11.01.apk` DEX contains the same `account/accounts_list` protobuf extension tag numbers (`ACCOUNT_SECTION_LIST_RENDERER` 77108254, `ACCOUNT_ITEM_RENDERER` 63434476, `ACCOUNT_ITEM` 62381864, `SELECT_ACTIVE_IDENTITY_ENDPOINT` 77196420, `DATASYNC_ID_TOKEN` 77196997, `ACCOUNT_NAME_TOKEN` 77208462) as version 12+.
- 2026-12-18 (built as `YoutubeLocalProxy-no-create-button.apk`, NOT device-tested): the watch page's Create button (last of the Like/Dislike/Share/Download/Save row, screenshot 84635) is no longer sent; `ICON_CREATE` is still used elsewhere.
- 2026-12-18 (built as `YoutubeLocalProxy-card-menu-15.apk`, NOT device-tested): three-dot menu on the feed cards of 15.33.34. The proxy wrote the menu wrapper at videoWithContextRenderer field 11 (16.x); the 15.33.34 card class `Lbhtm` has no field 11 (its fields: ...10, 12, ...), the menu is `Lbhtm.m` = `Lbcff {66439850: Lbcfb}` = field 9 (field 7 `k` = the tap endpoint, which matches the proxy's field 7), bound in `Lnid.b` to the `contextual_menu_anchor` (right end of the info row, present in `video_with_context_full_bleed_isolated`). So below 16.01 the menu goes to field 9. Unverified: field 9 from name/field alignment of the protobuf-lite info (field 7 = endpoint matched, so the alignment is trusted).
- 2026-12-18 (built as `YoutubeLocalProxy-fullbleed-15.apk`, NOT device-tested): Home/watch/feed video cards edge-to-edge on 15.33.34 like v17. The 15.33.34 card binder (`Lnid.b`, renderer `Lbhtm`) has the same style selector as 16.40: field 26 `{1: style}` (hasbit 0x2000000); `Lbhtp.a` maps raw 5 -> 6, the binder subtracts 1 and 5 picks marker `Lnhu` (6 `Lnht`, 7 `Lnhs`, 9 `Lnhv`, else the inset `Lnhx`), same layout set as 16.40 (`video_with_context_full_bleed_isolated` exists in 15.33.34). Previously the field was only sent from 16.01 (`hasModernLayoutFamily`); now `atLeast(15, 33)`. Unverified: that `Lnhu` is the full-bleed marker here (inferred from the identical 16.40 structure; the Dagger id table `Ldsg` was not traced).
- 2026-12-18 (built as `YoutubeLocalProxy-subs-pinned-all.apk`, NOT device-tested; target screenshot 84625): Subscriptions bar ALL is now the client's PINNED button instead of the last list item (which scrolled away). 15.33.34 layout `channel_list_sub_menu` has `channels_navigation_layout` outside the RecyclerView; `Lmst.a(Lapgy,Object)` shows the `show_channels` arrow for subMenu oneof case 3 and binds `channels_button` with Lavpt.b (buttonRenderer Lavpo) for case 6. `ChannelBarProto.withPinnedButton(label, browseId)` writes bar field 6 = {65153809: {5: text run coloured 0xFF3EA6FF, 9: browse FEchannels}}; the in-list "ALL" item and the old `withAll` (which wrongly wrote field 3 twice) are no longer used for this bar. Unverified: that the button presenter keeps the run colour (if it draws default colour, set the button style enum) and the text/height alignment against the avatars.
- 2026-12-18 (built as `YoutubeLocalProxy-notifications-count.apk`, NOT device-tested): real unseen-notification count. `InnertubeEndpoint.unseenNotificationCount` calls the account's `notification/get_unseen_count` (unseenCount, 30 s cache, 0 when signed out); `AccountActions` answers the app's `notification/get_unseen_count` with it (was a fixed 0); opening the inbox resets the cache. FINDING: the 15.33.34 client has NO header badge UI: its top bar item union (`Lbcly`) is only buttonRenderer 65153809, avatar 120823052 and 322055134, there is no notificationTopbarButtonRenderer and no count/badge view in the layouts, so a number on the bell cannot be drawn on 15.33.34 from the proxy. The count only reaches clients that poll get_unseen_count. Idea if wanted: swap the bell icon (quantum_ic_notifications_active_grey600_24, resource 0x7f0807d4) when the count is above 0.
- 2026-12-18 (built as `YoutubeLocalProxy-notifications-bigbell.apk`, NOT device-tested): 15.x empty Notifications page: bell larger and the group lower/centred. The message's icon slot is a fixed 24 dp, so the bell is now the message THUMBNAIL (Lbcfx field 7 = Lbcgj {123268268: Lbcgh {1: pictures, 2: width dp, 3: height dp}}), a proxy-drawn PNG (`/proxy/icon/notifications_empty.png`, `IconEndpoint.notificationsEmptyBell`): 120 dp box (bell ~80 dp wide as in screenshot 84600), 190 dp transparent above and 40 dp below, so the bell sits near mid-page and the title/body follow. Centring is fixed-offset (the list does not centre messages), tuned for ~560 dp of content height; adjust the 190/40 dp in IconEndpoint if it looks high/low.
- 2026-12-18 (built as `YoutubeLocalProxy-notifications-message.apk`, NOT device-tested): FIX for the empty Notifications page on 15.x (target screenshot 84600). Cause found in YouTube_Vanced.apk (15.33.34): the page contents class (`Lbaxn`, holds notification 65099882 and videoWithContext 89018663) has NO iconMessageRenderer (228344821), so the previous empty page was an unknown field and drew nothing. It does have messageRenderer 58508690 (class `Lbcfx`, presenter `Lfkj`, layout `message_item_default`: grey-tinted icon, title in medium font/primary colour, separate subtext in small font/secondary colour, centred). Lbcfx fields (decoded from its protobuf-lite info string): 1 = title text, 2 = icon {1: iconType}, 6 = subtext {101425885: {1: text}}, 7 = thumbnail. `YoutubeiResponses.notificationMessageRenderer()` sends title "Your notifications live here" (not bold), icon 264 and the body as the subtext (no \\n hack); used when `!hasModernLayoutFamily()` (below 16.01); 16.01+ keeps the iconMessageRenderer path. Icon 264 = NOTIFICATIONS maps to `quantum_ic_notifications_grey600_24` (filled bell) in the 15.33.34 icon table (`Lgdo.<init>`, enum Laypn.dn); 269 = outline. New `IcsContents.addMessage` / `MESSAGE_RENDERER_FIELD`. Signed with a NEW debug key (SHA-256 09a40aba...e775): uninstall the old proxy first. Unverified: spacing vs the screenshot, 16.x/17.x still on the iconMessage path.
- 2026-12-18 (built as `YoutubeLocalProxy-notifications-empty.apk`, NOT device-tested): empty Notifications page per screenshot 84600 (all clients that get this page, 15.33+): `notificationEmptyRenderer` = filled grey bell (icon 264 NOTIFICATIONS, not 269), regular-weight title "Your notifications live here" and body "Subscribe to your favorite channels to receive notifications about their latest videos." (en-GB request: "favourite", `isBritish()`; Spanish updated). Chip row is now All / Comments / Mentions (`FEnotifications_inbox` / `_comments` / `_mentions`); Comments and Mentions show the matching part of the inbox (comment id present / message contains "mention"; the selected chip follows the page id), cache key bumped to `_v7`. Unverified: whether 264 draws the filled grey600 bell on the 15.33.34 icon table (it does on 16.40.36), whether the icon message draws the title/body spacing of the screenshot, the Mentions matching text. The toolbar (back arrow, Cast, search, overflow) is the client's.
- 2026-12-17 (built as `YoutubeLocalProxy-comments-default-reverted.apk`, NOT device-tested): user: the native carousel as default HIDES the comments container entirely on his client. Default reverted to the comments_header small-avatar + chevron row (the earlier working default); `carousel` is opt-in again (Settings label "Native carousel (experimental, hides the box on some clients)"). Likely causes, unverified: the client does not register `video_metadata_carousel.eml-fe|1e13...` (21.04 template), or the element needs the entity data (`metadata-carousel-index-entity-...`, frameworkUpdates) that the bare element does not carry. Next step would need a log of the client or a capture that includes the entity batch.
- 2026-12-17 (built as `YoutubeLocalProxy-comments-carousel-default.apk`, NOT device-tested): the native carousel comments entry (see the entry below) is now the DEFAULT comments container on 16.40+ (`carouselWanted(style)`: style empty or `carousel`, asset present; used in `commentsEntryPoint` when the video has comments, and in `next()` to attach `comments_templates.bin`). Videos without comments and clients below 16.40 keep the earlier default (comments_header, small avatar, chevron). Other styles (owner, box, reply, header*, elements*) are unchanged and still selectable. Settings label: "Current (native carousel 16.40+, else small avatar header)"; the separate "Native carousel" list entry was removed (value `carousel` still works). If the section goes blank, pick another style.
- 2026-12-17 (experimental; built as `YoutubeLocalProxy-comment-preview-carousel.apk`, NOT device-tested): new comments box style `carousel` (Settings > Watch > Comments box > "Native carousel (16.40+, experimental)"). Uses the previously unused captured 21.04 element `assets/comments_element.bin` (`video_metadata_carousel.eml`: title, count, avatar, one-line preview, author; the tap opens panel id `comment-item-section`, same as COMMENTS_PANEL_ID) so the avatar and text are drawn by the template (Litho) and have no client-fixed text size. `carouselElement` replaces, by field path with fixed lengths (`replaceAt`, path-checked in Python against the asset): avatar URL (...1178/1/437811886/1/1/1), preview text (1178/2/1), author (1178/12/1 and /7), count (408379376/1/1/2). The template travels with the answer: `withTemplates(answer, comments_templates.bin)` (521 KB, contains `video_metadata_carousel.eml-fe|1e1303693905182c`). Only for 16.40+ and when the video has comments. Unverified: whether 16.40.36 registers this component, whether it draws (a wrong template blanks the section), and its tap. Not the default.
- 2026-12-17 (built as `YoutubeLocalProxy-comment-preview-small.apk`, NOT device-tested): screenshot 84587 (slim owner row) had 16sp text and sat low; target 82865 has small text, 24dp avatar, chevron. The owner row cannot change its text size from the proxy, so the default (`comments_box_style` empty) is now the comments_header preview in the small-avatar style (raw 2 = 24dp avatar, the header row's own 14sp text, chevron icon 775), i.e. what `headerSmallAvatar` was. The owner row stays as `owner`. On a stock client the avatar starts at 32dp (reply mode) and text is 14sp, not 12sp; exact 12sp/16dp/24dp needs the client patches (raw 3 own mode, `PREVIEW_SP`), which also need the preview sent as raw 3 (style `reply`).
- 2026-12-17 (replaces the video-card preview of the entry below; built as `YoutubeLocalProxy-comment-preview-row.apk`, NOT device-tested): screenshot 84585 showed the full feed card (empty 16:9 thumbnail area) in the comments section, so the card is gone. Only its formatting is reused: `commentsOwnerBox` (16.19+, default) = "Comments  <count>" description line + one slim owner row (ext 119170535) with the commenter's avatar at the left and the comment text as the row title, bold 0, grey 0xFF909090; owner field 3 = open-comments-panel endpoint, field 19 = 0, description field 7 = 1 (no separators). Below 16.19 the default is the reply-input row (comments_header). Limits (proxy only): the slim owner row has a 32dp avatar at 16dp and a 16sp title, not the card's 36dp at 12dp, so avatar position and text start differ by a few dp; the title weight may still be the client's. Unverified: tap on the owner row (field 3 may only take a browse endpoint).
- 2026-12-17: Comment preview reuses the feed video card's info row (proxy; compiles, built, NOT device-tested). New default comments box style (15.33+): `commentsEntryPoint` -> comments_header with title/count only + one `videoWithContextRenderer` (89018663) built by `commentCard`: commenter avatar at the left, title = comment text regular weight (bold 0) in grey 0xFF909090 (new `VideoListProto.TextRun.setColor`, field 8), no byline/duration/menu, full-bleed style field 26 = {1:5} on 16.x, tap = card field 7 = the open-comments-panel endpoint. The earlier reply-input row is the style `reply`; slim box `box`. Unverified: that the client accepts a card inside the comments section, whether the thumbnail area collapses with no thumbnail sent (if a big empty 16:9 area shows, a thumbnail workaround is needed), whether field 7 accepts the panel endpoint, and the card's avatar/text size vs the reply input. Built as `YoutubeLocalProxy-comment-preview-card.apk`.
- 2026-12-17: Preview avatar to the far left (client patch only; NOT run, no client APK in the zip). `tools/patch_comments_preview_own_mode.py`: new constant `PREVIEW_LEFT_DP = 0` sets `simplebox_av_left` (preview avatar start margin, was 16dp); re-running on an already patched APK now just updates the value. The reply input is untouched (raw 2 reads `reply_*`, the script still restores `reply_layout_margin_left` to 32dp). Proxy unchanged: on a stock client every avatar mode starts at 16dp (raw 0/1/3 `comment_layout_margin_left`) or 32dp (raw 2), so the proxy cannot move it.
- 2026-12-17: Comment preview now reuses the reply input's row, as a separate thing (proxy source; compiles, NOT built into an APK, NOT device-tested). `YoutubeiResponses`: new shared builder `simpleboxRow(picture, text, style, button, tapEndpoint)`; `replyBoxPayload` ("Add a public reply...", raw 2 = `REPLY_SIMPLEBOX_STYLE`) and `commentsPreviewSimpleboxPayload` (raw 3 = `PREVIEW_SIMPLEBOX_STYLE`) both build their row with it. The preview therefore gets the reply input's layout: 24 px avatar picture (`REPLY_ROW_AVATAR_PX`, was 48) + one text line, tap = open the comments panel (no submit button). It does NOT share the reply mode: the patched client keeps reading preview-owned dimens (`simplebox_av_size/left/margin_*`) for raw 3 and `reply_avatar_size`/`reply_layout_margin_left` stay reply-only. Stock-client default mode keeps the 48 px picture. Wire output of the reply box is unchanged (same fields; only the write order of field 12 vs 3 is as before). Client side NOT changed (no client APK in the zip). Built as `YoutubeLocalProxy-comment-preview-reply-row.apk` (assets verified, 11 files; v1/v2/v3 signature and zipalign ok), NOT installed or run. The original `debug.keystore` was not in the zip, so a NEW debug key was generated (SHA-256 fe2f9551...22cf): uninstall the older proxy first or sign with your own key.
- 2026-12-17 (fix, previous entry showed no visible change): on 16.02+ the default comments box was still the slim description box (no avatar row), so the reply-row preview never appeared. Now the default (setting "Current") is the comments_header preview built from the reply input's row for ALL clients from 15.33; the slim box is a new option `comments_box_style` = `box` ("Slim box (16.02+, no avatar)"). Built as `YoutubeLocalProxy-comment-preview-reply-row.apk` (replaces the earlier one), NOT device-tested. Stock (unpatched) 16.x draws raw 3 with its backstage dimensions (40dp avatar); the compact 24dp look needs the client patches.
- 2026-12-17: 15.x own channel now uses the app's modern header with the app's REAL cogwheel. Why: in the plain 15.33.34 header (`channel_header_info`, a match_parent GridLayout) the built-in gear (`profile_editor_icon`, shown by header field 39) is laid out beyond the right edge, so it took 48dp of height and drew nothing. In the modern header (`channel_header_v2_layout`, avatar beside the name, info grid wrap_content) it is on screen next to the name. The client picks that header when the header oneof case is field 55 (Lbewl) instead of the plain avatar field 9; Lbewl carries `ChannelReelAvatarRenderer` as extension 0xddd4110 {1: avatar thumbnails}. `YoutubeiResponses.channel`: own channel, app < 16 -> field 55 {0xddd4110 {1: avatar}} instead of field 9, plus field 39 = browse endpoint FEchannel_settings (tap target still answers HTTP 400 on purpose). The text-gear link row experiment (field 15) was removed. Other channels and 16.x+ are unchanged. Built as `YoutubeLocalProxy-own-channel-gear.apk` (assets verified), NOT device-tested. Open: the reel avatar also draws a ring around the avatar and an avatar tap goes nowhere (no endpoint sent); the gear sits next to the name, not at the far right (client layout).
- 2026-12-16: 15.x own-channel cogwheel redone as a SEPARATE button. The built-in header cogwheel (`Lavrb` field 39, `profile_editor_icon`) was removed: on the user's device it reserved its 48dp but drew nothing and ignored taps. Now `YoutubeiResponses.channel` (own channel, app < 16) sends the header link row (15.33.34: `Lavrb` field 15 = `Lavqv` {51967489: `Lavwn` {1: repeated `Lavwp` {1: tap endpoint, 3: title}}}; `Lmqs` adds one `channel_link_item` TextView per item to its own LinearLayout, blue call-to-action text, own click listener `Lmqm` -> endpoint). The item is text only, so the icon is the gear character U+2699 + U+FE0E (text style). Target = browse `FEchannel_settings` (HTTP 400 on purpose for now). Built as `YoutubeLocalProxy-cogwheel-link.apk` (assets verified), NOT device-tested. Open: whether the gear glyph renders (font fallback) and how small it looks at small_font_size.
- 2026-12-16: Own channel header on 15.x shows the app's own cogwheel (top right, where Subscribe would be): `YoutubeiResponses.channel` now adds header field 39 = a browse endpoint to `FEchannel_settings` for the signed-in account's channel when the app is < 16. 15.33.34: `Lmqs.a` shows `profile_editor_icon` (ic_settings_grey, present in all four channel_header_info layouts) when the header message `Lavrb` has the endpoint with presence bit 33 (= field 39 by the info string; field 39 is inferred from the hasbit index, not seen in a real YouTube response) and tapping it executes that endpoint. The target still answers HTTP 400 on purpose (existing placeholder), so a tap shows the app's error. Built as `YoutubeLocalProxy-channel-cogwheel.apk` (assets verified), NOT device-tested.
- 2026-12-16: Subscriptions bar (15.33+) now uses the client's LARGEST bar style, driven by the proxy: `ChannelBarProto.withLargerTitles()` (menu style raw 3) -> 60dp round pictures with each name under its picture (client 15.33.34: `Lmst` copies the bar style into every avatar as extension 0x758c5d8 (`Lavxl.b`, message `Lavxv` {1: enum}); `Lavxu.a` maps raw 0..3 to 1..4; `Lmsi.b()` = mapped 4 -> `channel_list_sub_menu_larger_avatar_size` 60dp, container 72dp, title shown only for this style; raw 2 (`withTitles`, still used by Trending and < 15.33) = 40dp, no names). Pictures are the proxy's 192 px circles (`ChannelAvatarEndpoint`). The grid/shelf experiment stays in the code but `subs_channel_shelf` now defaults OFF (user rejected the grid). Built as `YoutubeLocalProxy-subs-larger-bar.apk` (assets verified), NOT device-tested.
- 2026-12-16: Subscriptions channels without the client's channel bar, second attempt, based on reading the 15.33.34 client (YouTube_Vanced.apk). The `horizontalListRenderer` shelf (previous entry) is replaced by a GRID: `ShelfRenderer.Contents.setGrid` (shelf content extension 51805506 = gridRenderer, client class Laykr) holding `gridChannelRenderer` items (extension 60373547, client class Layjp, layout `grid_channel_item`: round picture + name under it) inside `Laykx` items (field 1). Card fields: 2 picture, 6 tap endpoint (browse), 9 name (4 = video count, 5 = subscriber count, unused). `ALL` = last card, coloured name, transparent picture, opens FEchannels. Built as `YoutubeLocalProxy-subs-grid.apk` (assets verified, 11 files); NOT device-tested. Setting `subs_channel_shelf` default ON again (Off = client bar). Expect rows of 3 on a phone (`grid_shelf_num_columns`), not one scrolling strip.
- 2026-12-16 (fix, videos did not play; built as `YoutubeLocalProxy-assets-fix.apk`, NOT device-tested): the two builds made earlier the same day (`...channel-avatars-proxy.apk`, `...subs-channel-shelf.apk`) were packaged WITHOUT the `app/src/main/assets` folder (aapt2 link was run without `-A`). Log from the user (16_12-12-11-43_852.log): `PoToken: the page did not answer in time`, `TemplateStore: Could not read ejs_lib.min.js / ejs_core.min.js / n_solver.js`, `zero_state_templates.bin FileNotFound`, then the client's `Problem fetching player response ... TimeoutException: Waited 15000 ms` because the player request waited for the missing token page. The build recipe must pass `-A app/src/main/assets` to `aapt2 link`; the new APK holds all 11 assets (checked with `unzip -l`). No source change for this. Also: the Subscriptions channel shelf setting (`subs_channel_shelf`) now defaults OFF, because on 15.33.34 the client draws the shelf as vertical rows (screenshot 84443).
- 2026-12-16: Subscriptions channel strip without the client's own channel bar (15.33+; setting Layout > "Subscriptions channel strip made by the proxy", key `subs_channel_shelf`, default ON; built, NOT device-tested). `YoutubeiResponses.videoListWithChannelShelf`: the channels are a sideways shelf (`horizontalListRenderer`, 51431404) of `channelRenderer` items (ext 50794305, tap = the channel's browse endpoint) placed as the first content part, with the proxy-drawn 192 px circles (`ChannelAvatarEndpoint`), then the "Videos only" header on the video section; the blue `ALL` is a last channel item (coloured name via the new `ChannelRenderer.setRawName`, transparent picture, opens FEchannels). No `subMenu`/`channelListSubMenuRenderer` is sent. Off = the previous client channel bar. Unknown until tried on a device: how the client lays out a channelRenderer inside a horizontal list (target: round picture, name under it, ~50dp, as in screenshot 84441), whether it draws a row-style card instead, whether the shelf shows without a header, whether the tap works.
- 2026-12-16: Subscriptions channel bar (15.33+): the channel pictures are now made and served by the proxy, like the Trending categories' pictures. New `ChannelAvatarEndpoint` (`/proxy/avatar/<base64url of the avatar URL>.png`): fetches the avatar at s240, crops it square, scales to a real 192 px, masks it to a full circle, PNG, disk cache (area `avatars`, 16 MB), grey circle if the fetch fails; only https YouTube picture hosts are fetched. `YoutubeiResponses.videoList` (channel-bar overload) points every channel at it when `AppVersion.atLeast(15, 33)`; older clients keep YouTube's own address. No client patch is used or needed (`tools/patch_subscriptions_avatar_size.py` is NOT part of this). Before, the bar sent YouTube's small avatar (s48/s88) and only declared 192 px. Compiled and built 2026-12-16 as `YoutubeLocalProxy-channel-avatars-proxy.apk` (see BUILD_RESULT_2026-12-16_channel_avatars.md), NOT device-tested; whether the on-screen diameter grows depends on how the 15.33.34 client sizes the picture, see HANDOFF.
- 2026-12-13: 16.40+ videos without comments show YouTube's "No comments yet" element (assets zero_state*.bin). The element drew on a 16.40 device; this placement is not yet device-tested.
- 2026-12-13 (experimental): setting "Comments box (16.02+)": current, old comments header, or an Elements test that sends a captured 21.04 comment_zero_state element and template. Built, not tried on a device.
- 2026-12-12: comments box 16.02+: the preview is a second description line (same size as "Comments <count>"), no avatar; tapping the preview text opens the panel. Built, not device-tested.
- 2026-12-12 (experimental): NDecoder solves the "n" and signature challenges of MWEB/WEB links in a hidden WebView (yt-dlp/ejs 0.9.0 in assets); a refused 360p link is retried with a video-bound token. Built, not tested against YouTube.
- 2026-12-12 (fix, videos loading forever): the single 360p file is now asked from ANDROID_VR first (itag 18, the one format that client still gets without a PO token); the MWEB link and muxing are the fallbacks. Not tested against YouTube.
- 2026-12-12: the proxy's own Invidious (LocalInvidious) puts the proof-of-origin token on the links of the browser clients as "pot" (PlayerLookup.withToken; the token was minted for the player request but never added to links), also on the single 360p link before it is relayed; the minter is on by default (key po_token, Android 6+). Untested against YouTube: the n parameter of those links is still not decoded, and the ANDROID_VR links are refused with 403 even with their own user agent.
- 2026-12-12: log of the previous build: MWEB single file 403, and the muxed fallback 403 too ("link of client ANDROID_VR", with the VR user agent), so YouTube refuses every token-less link on this connection. New: setting "Your own Invidious server" (key invidious_instance, e.g. http://192.168.0.10:3000): asked first with ?local=true so the server relays the streams; the proxy's own lookups come after it; still no public instance or list. Manifest: android:usesCleartextTraffic="true" so a plain-http server on the LAN is reachable.
- 2026-12-12 (fix): the 360p mux fallback failed with "HTTP 403 for media range" because Mp4Mux fetched YouTube links with a desktop browser user agent; links are tied to the client that asked for them (c=/cver=), so it now uses that client's user agent (PlayerLookup.streamUserAgent), and a refusal names the client ("link of client X"). Log of the previous build: the single 360p link came from MWEB (403) since MWEB now answers on m.youtube.com.
- 2026-12-12 (fix, videos loading forever): log showed "Stream relay: HTTP 403" with the browser user agent, i.e. the single 360p link came from a browser-type client (needs a PO token / n decoding). When the relay is refused the proxy now muxes 360p from the VR-client streams of the local Invidious (Mp4Mux, same path as 720p) instead of redirecting to the refused link; the redirect is the last resort. The refusal is logged with the client of the link ("Stream relay: HTTP 403 for the link of client X").
- 2026-12-11 (fix, videos loading forever): /video/ID no longer 302-redirects the phone's media player to the googlevideo link. The player fetched it with its own user agent and no token and got 403 ("source returned error -1" ten times, then "cannot create extractor"). The proxy now fetches YouTube stream links itself with the user agent the link was made for (c=/cver= parameters) and passes the bytes and Range requests on; a refusal is logged as "Stream relay: HTTP <code>" and falls back to the old redirect.
- 2026-12-11: playback never uses a third-party Invidious instance, whatever the quality: InvidiousLookup only ever asks the proxy's own LocalInvidious; the instance, instance-list and "other people's instances" settings are gone.
- 2026-12-11 (fix): MWEB player requests go to m.youtube.com (www gave HTTP 400 "Origin doesn't match Host"); a client answered with HTTP 400/404 (MWEB, TVHTML5) is skipped for 30 minutes instead of being asked for every video; the local Invidious asks only the first working mux client.

- 2026-12-11: the proxy hosts its own Invidious-compatible API (`LocalInvidious`, route `/api/v1/videos/*`) built from its own player lookups and asks it first, in-process. Third-party instance lists are off unless "Also use other people's instances" is on (Settings -> Playback); a manually entered instance still works. Links are YouTube's direct links (cut off after ~1 min without a PO token, no 720p-with-sound file). Comment preview font size: the 16.40.36 client has no per-run size field (text runs only carry text, style flags, colour 8/11, font face 9), so it cannot be set from the proxy.
- **Comments box 16.02+: top-comment preview row (proxy; NOT compiled, NOT built, NOT device-tested)**: `commentsBoxSection` now shows the first comment's avatar and a grey one-line preview (fallback: own avatar + "Add a comment..."). Dark fill, right chevron, 12sp size not possible from the proxy.
- **Comments: client-side container dropped for 16.02+ (proxy; built, NOT device-tested)**: the "Client side container (comments)" setting is removed. On 16.02 and later `commentsEntryPoint` always sends the proxy-only box (`commentsBoxSection`: "Comments  <count>" line + avatar row, no separators between them). 15.33 (below 16.02) still gets the comments_header preview. Known: the "Add a comment..." text is the owner row's 16sp title (no size control server side); 16.02 to 16.18 were not checked for slimVideoMetadataSection support (the earlier option was 16.19+).

- **Comments container OFF: avatar style and chevron back (proxy; built, NOT device-tested)**: the stock-header variant dropped simplebox style 3 and the cosmetic sort menu, so the 24dp avatar and the chevron of the patched client disappeared. Both are sent again (`stockHeader` = false), so on the patched 16.40.36 client the OFF mode now sends the same header as the ON mode.

- **Comments "Client side container" OFF now uses the stock comments_header (proxy only; built, NOT device-tested)**: instead of the slim description + owner rows, the section sends the same comments_header as the ON mode but without the client-patch extras: no simplebox style (field 12 unset) and no cosmetic chevron menu. "Add a comment..." is then the header's own simplebox text (12sp grey caption in `comments_header.xml`), i.e. the size of the preview text; the avatar keeps the stock size and the header draws its own divider under the row. `commentsBoxSection` (slim rows, with the separator fix of the entry below) is no longer called.

- **Proxy-only comments container: no line between "Comments" and "Add a comment..." (16.19+; built, NOT device-tested)**: two separators were drawn there. (1) The description layout's own `bottom_separator`: `Lnrm.h` hides it (INVISIBLE) when field 7 of the slimVideoDescriptionRenderer (`Lavdp.f`, mapped by `Lanhn.cn`: 1 -> hidden) is 1; `commentsBoxSection` now writes `7 = 1`. (2) The slim owner row's background (`Lnee.d`): with none of the enum fields 19/20/21 present it draws `topAndBottomSeparator`; with field 19 present the top line is drawn only if `Lanhn.cm(raw)` == 3 (raw 2), so `19 = 0` removes the top line and keeps the bottom one. The hidden separator keeps its 16dp margin, so the spacing is unchanged. Font size of "Add a comment...": NOT changed. The row's title is a fixed `textAppearanceSubhead` (16sp) in all three owner layouts and the title runs carry no size, so the proxy cannot make it the 12sp of the preview.

- **Comments: "Client side container" setting and an experimental proxy-only container (16.19+; compiled, NOT device-tested)**: new Layout setting `client_comments_container` (default ON = unchanged comments_header preview that the patched client lays out). OFF: `commentsEntryPoint` returns `commentsBoxSection` instead: one slimVideoMetadataSectionRenderer (same container as the comments-disabled row, started expanded) with a description-renderer title line "Comments  <count>" (white + grey) and a slim owner row (ext 119170535: signed-in account avatar, title "Add a comment...", no subscribe button, click = the showEngagementPanel endpoint of the comments panel). Unverified: the darker box (the owner layout only has top/bottom separators), spacing, whether the title line shows above the row, that the owner click opens the panel.

- **Home feed: edge-to-edge thumbnails on 16.x/17.x (proxy source change; NOT compiled as a whole, NOT device-tested)**: found in the 16.40.36 client dex. The Home card binder `Lngd.oD` binds videoWithContextRenderer (`Lawig`, ext 89018663) and reads **field 26** (`Lawih`, hasbit 0x2000000), a message whose **field 1 is a style enum**. Mapped through `Lanhn.bp`, raw 5 -> `Lnfv` -> provider id 107 -> `Lekp.cR` -> layout `video_with_context_full_bleed_isolated`; raw 6 -> `Lnfu` (compact row), 7 -> `Lnft` (compact row), 9 -> `Lnfw` (`video_with_context_half_bleed`); anything else or absent -> `Lnfy` -> `video_with_context`, whose thumbnail `include` has marginTop 16dp and paddingStart/End 16dp (the inset seen in screenshot 82849). The full-bleed layout has no such margin/padding. `YoutubeiResponses.wideCard` now writes field 26 = {1: 5} for feed cards (`browseFeedVideo`, 16.01+). The watch page's Up next/related cards (`relatedShelf`, `relatedSection`) use it too; search results keep the default layout. The old guesses (fields 20 and 22) are removed: field 20 is a text message in the real schema and 22 does not exist. Only applies in portrait (`Lngd.g()` == orientation 2 uses the tablet layouts). Not checked on 16.01 to 16.39 clients, only 16.40.36.

- **Fix: Library "Downloads" tap crashed 15.x (proxy; built, not device-tested)**: read from the 15.33.34 client dex (`YouTube_Vanced.apk`, classes.dex/classes3.dex). The previous fix sent `offlineEndpoint` (51958981) for every client; on 15.33.34 that endpoint is routed to an "Offline not supported" path (`plo.a`), and the client's own Downloads link is built from `downloadsPageEndpoint` (ext 167315449, message `Laxjp`, empty; see `ezw.<clinit>`). Clients with major < 16 now get `downloadsPageEndpoint`; 16.x/17.x keep `offlineEndpoint`, which the user confirmed works. The exact crash site was not reproduced (no logcat), so the cause is inferred from the dex.

- **Fix: Library "Downloads" row could not be tapped (proxy; built, not device-tested)**: the Downloads `AccountTabLink` in `YoutubeiResponses.library(...)` had no navigation endpoint, so the row did nothing. It now carries `offlineEndpoint` (ext 51958981, `Laiui` in the 17.03.38 schema, see `tools/apk_check/yt17_03_38_extensions.tsv`) as an empty message in link field 4, which should open the app's own Downloads screen (client side; the proxy serves nothing for it). Whether the 15.33 / 16.40 clients accept the empty message is unverified.

- **Comments disabled row: regular-weight text container (proxy only; built, not device-tested)**: the plain section title was drawn in the client's medium weight and the run bold flag (field 2) did not change it (user screenshot 82842). On 16.19+ the row is now a slimVideoMetadataSectionRenderer (216561405, expanded: field 8 and 239610506 true) holding a slimVideoDescriptionRenderer (217570036) whose description is the same runs (white "Comments are disabled. ", blue tappable "Learn more"). Older clients keep the plain section title. Comments-enabled videos are untouched.

- **Comments disabled row: text not bold (proxy; built, not device-tested)**: both runs of the plain section title ("Comments are disabled. " and "Learn more") now carry TextRun bold = 0 explicitly. If the 16.40.36 client's title style is bold by itself, the run flag may not override it; that is unverified.

- **Comments disabled row: own container, no avatar slot (proxy source change only; NOT compiled, NOT device-tested)**: the "Comments are disabled. Learn more" line was the comments_header simplebox row (105977417 > 93764576), whose client layout reserves an invisible avatar slot, so the text sat ~72dp from the left. It is now a plain `itemSectionHeaderRenderer` (61393757) whose title is the same runs (white text, blue tappable "Learn more" with the Learn more URL). No simplebox, no avatar, so the text starts at the normal header padding. Only the `commentEntry == null && sortable` branch of `YoutubeiResponses` changed; comments-enabled videos never reach it.

- **Fix (16.02+): Library row icons flip to black when the page is reloaded (proxy; built, not device-tested)**: read from YouTube 16.40.36. The Library rows (History, Your videos, Purchases, Watch later, Downloads, Liked videos) are compactLinkRenderers bound by `Lmux.d`; their icons resolve to black outline drawables (`yt_outline_arrow_time_black_24`, `yt_outline_clock_black_24`, `yt_outline_price_tag_black_24`, `yt_outline_my_videos_black_24`, `yt_outline_download_black_24`, `yt_outline_thumb_up_black_24`) and the binder greys them (`TintableImageView.a(Lmux.p)`) only when `Laqir.o` is true, else it passes a null tint and the raw black shows. `Laqir.o` is compactLinkRenderer **field 17** (bool, schema entry `\u0011ဇ`), which the proxy never sent. `AccountTabLink.setTintIcon` writes field 17 and `YoutubeiResponses.tintIcon` sets it on every signed-in Library icon row when `hasModernLayoutFamily()` (16.01+). 15.33 keeps its grey quantum drawables and is unchanged. Also: the anonymous comment Comparator in `InnertubeEndpoint` is now the named `NewestFirst` class. Build note: JDK 21 javac writes `MethodParameters` attributes that this D8 (3.3.20) rejects (NPE in `String.length()`); build with `-g:none` and rename the attribute (`\x00\x10MethodParameters` -> `XethodParameters`) in the .class files before d8. Output `YoutubeLocalProxy-library-icon-tint.apk` (net.truehosting.ytproxy, versionCode 8 / 0.5, signed with a NEW debug key, so uninstall the old proxy first or sign with your own key).
- Description columns use per-character Roboto widths (estimates; not device-tested). Font and size cannot be set: `Laaku.a` / `Lajjb.b` pass a null Context, so run fontFace is skipped.

- Description sheet (16.19+): white text confirmed by user. Header and body now share one field to narrow the gap under the divider (not device-tested). Larger numbers are not possible through formatted-string runs in 16.40.36 (`Lajjb.s` has no size span).

- Description sheet white text now has its own setting, **White description text**, on by default (was tied to the dark icon colours option). Not device-tested.

- **Built, not device-tested**: Description sheet columns nudged; timestamps link to watchEndpoint with start seconds (field 7); white text when "Dark theme icon colors" is on (the hot config attempt had no effect and is removed). 15.33 to below 16.01: signed-in header shows the upload button (icon 141; glyph unverified).

- **Description sheet layout (16.19+; second attempt at the blank sheet confirmed by user screenshot)**: columns recentred, divider widened, white text via hot config 132499096/349. The new layout and colour are not device-tested.

- **Blank Description sheet, second attempt (16.19+; built, not device-tested)**: the first fix (field 8 on an item section) did not work. Field 8 belongs to `Lavds`, the slimVideoMetadataSectionRenderer (216561405), so the description is now sent inside that section, expanded. Whether the engagement panel list draws this section is unverified.

- **16.19+ Description sheet header (proxy; built, not device-tested)**: bold title, likes / views / date as padded text columns, drawn divider. Text approximation, not the native factoid row. Timestamps are not yet tappable.

- **Fix (all versions): parent comment missing above its replies (proxy; not device-tested)**: the parent was looked up only in the short-lived comments list cache, while reply tokens outlive it, so replies loaded without a parent. Comments are now also kept by id (`SEEN_COMMENTS`, 1500), and an unknown parent is searched in the first five pages of Top, then Newest.

- **16.02+ comment row alignment + capital replies link (built, not device-tested)**: measured on screenshots 82620 (target) vs 82622 (16.40.36): dislike icon 14px (4dp) lower than like, reply icon ~3dp lower, like->dislike gap ~7dp too wide, counts ~1dp low. Cause is the client's own `comment_action_toolbar` dimens, not the proxy. Client patch `tools/patch_comment_toolbar_16_40.py` (resources.arsc, in place, old values checked): `comment_dislike_button_top_padding` 6->2dp, `comment_button_top_padding` 5->2dp, `comment_dislike_button_padding_left` 8->1dp, `comment_toolbar_text_top_padding` 4->3dp. Output `YouTube_16.40.36_comment_toolbar.apk` (signed with the new debug key, so it cannot update over a build signed with another key). Proxy: the "N replies" link is sent in capitals ("6 REPLIES") on 16.02+; the client does not capitalise it.

- **Comment look on 16.02+ (proxy; built, not device-tested)**: target screenshot 82620 (avatar, "name - time" over the text, like / dislike / reply-count row, overflow menu, blue "3 REPLIES"). 16.40.36 `Lxyt.e(Laqfu)` picks the row layout from the repeated enum `Laqfu.L` (field 59, checked in the `Laqfu` schema): raw 5 -> `comment_infoline_above`, raw 1 -> `backstage_post`, absent -> `comment_infoline_below`. `commentRenderer` now sends field 59 = {1: 5} for the main list (STYLE_NORMAL) when the client is 16.02+, as it already did for the replies panel. `viewReplies` returns "N replies" / "1 reply" (no "View") on 16.02+; the client draws it in capitals. 15.x output is unchanged.

- **Fix (16.x): Description header showed two close X buttons (proxy)**: with the drag handle back, the 16.40.36 header draws its own close button, so the proxy's header close button (kept for 15.x) is no longer sent when the client major is 16. Source change; built, not device-tested.

- **Fix (16.01+): "Swap Shorts with Explore" did nothing (proxy)**: on 16.x both `hasShortsPivot` and `hasExplore` are true, so swapping the two flags was a no-op. With the setting on, `pivotBar` now shows Explore in place of Shorts (Home, Explore, +, Subscriptions, Library). 15.33-15.49 still use the fixed classic bar. The 16.40.36 dex references `yt_outline_compass_black_24`, so the Explore icon (292) has a drawable. Source change; built, not device-tested. The app reads the pivot bar from its saved guide response, so it shows after the next app start.

- **Fix (16.x): Comments / Description panel drag handle and rounded top returned (proxy; source change only, not compiled or device-tested)**: in the 16.40.36 client the handle (`arrow_drag_handle`) and the rounded top corners are shown through `Loao.c(Lnyu.v(), true, header_container)`, and `Lnxb.v()` is true only when the engagement panel message (`Larav`, schema string in `classes2.dex`) has **field 13 (enum, hasbit 10) = 1** (the experiment-flag branch accepts any value but 2). `panel()` never sent field 13, so the client read 0 and drew a flat, handle-less header. `YoutubeiResponses.panel` now writes field 13 = 1 when the client major is 16, for both the Comments and the Description panel. Field 4 (`Laras`) stays unset (its enum value 2 forces false). Field numbers read from the `Larav` protobuf-lite info string; what the enum is called upstream is not known. The debug header-type chooser below is unchanged and no longer needed for this.

- **Debug chooser for the Comments / Description panel header type (16.x; built, not device-tested)**: Settings -> Layout, two dropdowns (`comments_header_type`, `desc_header_type`) pick the extension the panel header is sent as: 138681548 (default title header) or 50434392 / 184740635 / 195013039 / 194605894, the other header types in the 16.40.36 client's panel-header oneof. Same title/count/sort/close fields in each; other types may draw differently or crash. Used to find which header carries drag.

- **16.x notifications bell now the outline bell (proxy; built, not device-tested)**: in the 16.40.36 icon table id 264 (NOTIFICATIONS) draws `quantum_ic_notifications_grey600_24` (filled); the outline bell `yt_outline_bell_black_24` is 269 (NOTIFICATIONS_NONE). `YoutubeiEndpoint.notificationsButton` sends 269 when major == 16, 264 otherwise. Comments/description panel header dragging on 16.40.36 is NOT fixed (cause not found; panel/header protos match the client's schema).

- **Fix: Create (+) button on bottom pivot bar (16.02+ when header create is disabled)**: previously rendered using a regular navigation tab item (`pivotBarItemRenderer`), resulting in a small 24dp icon at the top of the tab with empty label space underneath. It now renders as a native `pivotButtonRenderer` (extension tag 309756362), wrapping `buttonRenderer` (65153809) inside `ButtonSupportedRenderers` (field 1) along with navigation endpoints and accessibility data, drawing as a large vertically-centered circular Create button without crashing on launch.

- **Fix: EDIT CHANNEL / MANAGE VIDEOS lost their blue outline (16.x/17.x)**: a regression from the merge. `HeaderButtonProto` wrote the style into buttonRenderer field 2, which is the *size* enum, so the buttons drew as plain text. Style now goes to field 1 again (`BLUE_OUTLINE_STYLE = 20`), as in BUTTONSWORKINGYoutubeLocalProxy-merged. Also restored the tap targets that the same regression dropped: EDIT CHANNEL opens `https://studio.youtube.com/channel/<id>/editing/details`, MANAGE VIDEOS opens `.../videos` (urlEndpoint in field 9). Cogwheel, `own_button_style` and the style finder are unchanged (the finder now also writes field 1, so its numbers match the real style enum). Source change only: not compiled or device-tested here.

- **Fix: YouTube 14.43.55 Settings & Library crash on Android 4.4 / KitKat**:
  1. **Root cause analysis from device logs (`settings.txt` & `library2.txt`)**: On Android 4.4 (API 19 / Dalvik), framework classes (`ImageView`, `View`, `Switch`, `CompoundButton`, `ProgressBar`) lack tint methods (`setImageTintList`, `setButtonTintList`, `setThumbTintList`, `setTrackTintList`, `setProgressTintList`, `setBackgroundTintList`). When opening Settings or Library, 14.43.55 invokes these methods without an API check, causing a `NoSuchMethodError`.
  2. **Multi-DEX Client Patch ([`tools/patch_client_host_14_43.py`](file:///C:/Users/sayem/Documents/projects/proxy/Proxy_Latest/tools/patch_client_host_14_43.py))**: Updated script to process all `.dex` files in multidex packages and NOP out 11 framework tint call sites across `classes2.dex`, `classes3.dex`, and `classes4.dex`.
  3. **Proxy side ([`YoutubeiResponses.java`](file:///C:/Users/sayem/Documents/projects/proxy/Proxy_Latest/app/src/main/java/com/viitube/proxy/YoutubeiResponses.java) & [`AppVersion.java`](file:///C:/Users/sayem/Documents/projects/proxy/Proxy_Latest/app/src/main/java/com/viitube/proxy/AppVersion.java))**: Home page feed cards (`VideoWithContextRenderer`), watch page native offline button, and Purchases icon type 4 are enabled for 14.38+, matching reference screenshots.

- **YouTube 14.43.55 client pointed at the proxy (client patch only; built, not device-tested)**: new `tools/patch_client_host_14_43.py in.apk out_unsigned.apk [port]`. Repoints three `const-string`s in `classes.dex` (found by content): the PRODUCTION youtubei host of the host enum `zrl` (was `https://youtubei.googleapis.com`) and the connectivity-check URL (was `.../generate_204`) now load `http://127.0.0.1:8080` / `http://127.0.0.1:8080/generate_204`, and the Google-host allow-list entry `youtubei.googleapis.com` now loads the existing string `127.0.0.1`. The two new texts are written into the string slots of the enum's own debug host `http://127.0.0.1:8787` and the unused CAMI sandbox host, so the dex string table stays sorted and unique; length prefixes, checksum and SHA-1 are rewritten (the older `patch_inplace.py` left the uleb128 length at the old size). Output is unsigned (signature files dropped), 4-byte aligned. Port 8080, not 8787. The manifest allows cleartext (base-config permitted; only two named domains forbid it). **No proxy-side change**: 14.43.55 uses the 14.38 protobuf family, and every gate in `AppVersion` is "14.38 or later" (`hasNativeLibrary`, `hasGuestAvatar`) or `major >= 12` (`SIGN_IN_VERSION`, `PIVOT_BAR_VERSION`), so 14.43 already takes those paths. **Not done: sign-in on 14.43.55** (needs account/token hooks in the client dex, see HANDOFF) and **the 12.45.56 endpoints** (see HANDOFF: no removed route found in this zip).

- **15.33.34 comments-header avatar clearance (client v24)**: the user screenshot showed the channel avatar touching the header. Changed only `simplebox_margin_top` from 0dp to 8dp in `resources.arsc`; the reply composer retains its separate 12dp margins and all DEX files are unchanged from v23. Built, signature-verified, and installed on the Pixel 7 Pro; an on-device screenshot confirms visible clearance above the avatar.

- **Collapsed comments container on 16.01+**: the watch-page comments header/preview is now explicitly routed through the native 15.33+ comments-container path for 16.01 and later as well. Stock 16.x/17.x clients use their native backstage simplebox dimensions; the compact mode remains tied to the patched 15.33 client. The range probe checks both generations.

- **16.x UI compatibility**: 16.01+ now gets the shared 17.03 layout paths for watch metadata, channel headers, related videos, guide pivots, and the account top bar. The watch-page and channel cache keys were bumped so older responses do not hide the layouts. The version gate probe covers 15.49, 16.01, 16.40.36, 17.03, and the 17.39 upper bound; visual verification is still needed in the 16.40.36 client.

- **16.01-17.39 protobuf compatibility window**: the 17.03.38 protobuf family is now explicitly supported from 16.01 through 17.39. Versions newer than 17.39 are logged as outside the supported range, and the signed-in bottom-bar Create pivot is limited to 16.01-17.39. The 16.02.35 and 17.03.38 schemas were inspected; 16.01 and 17.04-17.39 retain the existing compatibility assumption and still need APK-level verification.

- **Fix: proxy crashed on start (`UnsatisfiedLinkError: libconscrypt_jni.so`, in `ProxyService.onCreate` -> `HttpClient.initTls`)**: in the first `YoutubeLocalProxy-library-layout.apk` the Conscrypt natives were packed under `jni/<abi>/` (their path inside the AAR). An APK needs `lib/<abi>/`, so Android extracted nothing. Repacked under `lib/<abi>/` (stored, zipalign -p 4). Source unchanged. Not re-run on a device.

- **15.33.34 Library: playlist section corrected to the reference screenshots (proxy only; built, not device-tested)**: `YoutubeiResponses.library(playlists, recent, ownChannel, sortAz)`. The first group is now **History, Downloads, Your videos, Purchases, Watch later** (Watch later keeps its "N unwatched videos" subtitle) as one section of its own; "Your movies" is removed. The **Playlists** section is now the sort header ("Playlists" left, "Recently added" right), **New playlist**, **Liked videos** (unchanged position, right after New playlist), then the account's playlists. Purchases uses `/proxy/icon/purchases.png` and a URL endpoint (field 49548181) to `PURCHASES_URL`. Output `YoutubeLocalProxy-library-layout.apk` (net.truehosting.ytproxy, versionCode 8 / 0.5). Client APK unchanged. Open: Downloads subtitle is still the placeholder "20 recommendations" (reference shows "3 videos" and a blue check badge; no real offline count is available to the proxy); Purchases icon is the proxy-drawn tag, not an app drawable.

- **Comment/reply photos and GIFs now open the native full-screen image viewer when tapped (client v21 + proxy; built, not device-tested)**: the proxy already sent the image (CommentRenderer field 24, `Lawkh.z`) so photos drew, but tapping did nothing. In the 15.33.34 comment presenter `Laaui` the click listener (`Laatw`, which starts `ImageViewerActivity` with `commentRenderer`, `imageUrl`, `timestamp`, `authorText`, `likeCount`) and the content description are attached only when `Lawkh.G` is true (`0326: iget-boolean ... Lawkh;.G`, `0328: if-eqz v1, 0359`). `G` is CommentRenderer **field 54** (bool; hasbit index 48): the bool entries of the awkh protobuf-lite schema in order are fields 27, 40, 50, 54, 79, 90 = `m, D, H, G, M, O`. The proxy never wrote it. Fix on both sides: (1) proxy `YoutubeiResponses.commentRenderer` now adds `addVarintField(54, 1)` next to field 24, only for comments with an image; (2) client `tools/patch_comment_image_click.py` turns that `if-eqz` into two `nop`s (same length, dex SHA-1/Adler-32 fixed), so the listener is attached whatever the proxy sends. Client output `YouTube_Vanced15_CommentImageClick_v21.apk` (from v20), proxy output `YoutubeLocalProxy-comment-image-click.apk`. Checked: dex checksum, disassembly of the patched spot, only classes.dex changes, zipalign, apksigner v1/v2/v3, same debug cert (SHA-256 d2266b12...f527); proxy rebuilt without Gradle (recipe in `BUILD_RESULT_2026-12-03.md`) and `tools/tests/CommentImageFlagProbe.java` (needs a test-only android.util.Base64 shim on a plain JVM) decoded the replies page: the image reply has fields 24 and 54 = 1, the parent and a plain reply have neither. **Not run: install or on-screen test.**

- **15.33.34 client: comment/reply composer separated from the collapsed preview (client v20, built; not device-tested)**: the preview, "Add a public comment..." and "Add a public reply..." share `comments_header.xml` and the binder `Laatm.a`, so the preview's 12sp text also shrank the composers. `tools/patch_comments_composer_separate.py` (input v17, output `YouTube_Vanced15_CommentsComposerSeparate_v19.apk`): `@id/simplebox` back to Body1; binder sets text size per mode (preview 12sp, composers 14sp); composer avatars and the reply box left offset get their own dimens (`simplebox_av_cmnt` 40dp, `simplebox_av_rply` 24dp, `simplebox_lf_rply` 36dp, from apktool placeholders e1b/e1f/e20) instead of the comment/reply row dimens. Reply box vertical margins are now 3 x simplebox_margin_top (12dp) top and bottom, set in the binder for raw 2 only (v20; v19 left the band at ~43dp vs ~56dp in screenshot 82356). Matches screenshot 82356 (24dp avatar, text at 72dp). Proxy unchanged. Details: `COMMENTS_COMPOSER_SEPARATION.md`.

- **15.33.34 client: comments preview row centred between the title and the bottom divider (client patch, built; not device-tested)**: v16's bottom margin 12dp -> 15dp on the preview row (`0x7f0b0deb`), top stays 0dp. Geometry (from the layout, not measured on screen): title block 48dp min height with the title centred (about 15dp of space under the text), row text view minHeight 32dp with the 24dp avatar centred (4dp slack), so space above the avatar is about 15+0+4 and below it is 15+4 (it was 12+4 in v16). "Divider" = the line between the comments container and the Up next / autoplay list. Input v16, output `YouTube_Vanced15_CommentsPreviewCentered_v17.apk`. Tune the bottom margin if the on-screen result is off.

- **15.33.34 client: comments preview row moved up (client patch, built; not device-tested)**: `comments_header.xml` preview row (`0x7f0b0deb`, avatar + text): `layout_marginTop` `@simplebox_margin_top` (4dp) -> literal 0dp, `layout_marginBottom` `@simplebox_margin_bottom` (8dp) -> literal 12dp. The row moves up 4dp and the section keeps its height. Literal values (not the dimens) so other users of `simplebox_margin_*` are unaffected. Input v15, output `YouTube_Vanced15_CommentsPreviewUp_v16.apk`. Unverified on screen; tune the two numbers if it is not centred between the title and the bottom divider.

- **15.33.34 client: comments preview line smaller (client patch, built; not device-tested)**: `comments_header.xml` preview text view (`0x7f0b0de9`) `?textAppearanceBody1` (14sp) -> `?textAppearanceCaption` (12sp). Its explicit textColor is unchanged. The avatar (`0x7f0b0dea`, `simplebox_av_size`), its margins, the title and the count (Body1, v14) are untouched. Input v14, output `YouTube_Vanced15_CommentsPreviewSmaller_v15.apk`, same debug cert. Unverified on screen; if 12sp is too small there is no 13sp style, a `textSize` attribute would have to be added to the layout.

- **15.33.34 client: comments title and count smaller than the channel name (client patch, built; not device-tested)**: in `res/layout/comments_header.xml` the "Comments" title and its count used `?textAppearanceSubhead` (16sp), the same style as the channel name in the channel drawer (`slim_owner_default`, `?textAppearanceSubhead`), so they drew at the same size. Both now use `?textAppearanceBody1` (14sp, regular). The preview text already used Body1 and is unchanged. Binary XML: the two attribute values `0x7f0405c0` -> `0x7f0405a4`. Input `YouTube_Vanced15_AccountHeader_NoDivider_v13.apk`, output `YouTube_Vanced15_CommentsFontSmaller_v14.apk` (includes the v13 divider patch), same debug cert.

- **15.33.34 collapsed comments preview: chevron shown again (proxy, built; not device-tested)**: the preview header sent its sort menu (field 3) with no items, and the client only shows the top-right anchor (chevron) when the menu has at least one item (see `openMenu`). `cosmeticCommentsChevronMenu` now sends one already-selected item ("Top comments", field 2 = true) with no reload endpoint, so choosing it does nothing and the preview is never replaced by a comments reload. Output `YoutubeLocalProxy-comments-chevron-v11.apk` (same package/versionCode 8). Not verified on a device: that the chevron appears at the right as in the reference, and what tapping it shows (a one-item popup is expected).

- **15.33.34 client: divider under the account header removed (client patch, built; not device-tested)**: `res/layout/active_account_header.xml`, the 1dp `View` (id `0x7f0b0d7d`) at the end of the header: `layout_height` 1dp -> 0dp (binary XML attribute at 0xb94, data 0x101 -> 0x1). Input `YouTube_Vanced15_CommentsPreview_Container_v12.apk`, output `YouTube_Vanced15_AccountHeader_NoDivider_v13.apk`, same debug signing cert. The divider above Settings is untouched.

- **15.33.34 account menu rearranged to the reference screenshot (built; not device-tested)**: `YoutubeiEndpoint.topbar`, 15.33/15.34 branch only (the 16.x/17.x branch is untouched). Order is now: Your channel, **YouTube Studio** (new, external-link icon at the right edge), Time watched, Get YouTube TV, Paid memberships, Switch account, Turn on Incognito, **Your data in YouTube** (new) | Settings, Help & feedback. The **Get YouTube Premium** row is removed (it is not in the screenshot). Header (name on top, email under it, blue "Manage your Google Account") and the Privacy Policy / Terms footer are unchanged.
  - New `menuLinkSecondary`: compactLinkRenderer (`Lawph`) **field 7 = secondary icon** (message `Laypo` {iconType = 1}); the client's `compact_link` layout has a ViewStub `compact_link_secondary_icon` for it. Field numbers read from the 15.33.34 dex message info (fields: 1 icon, 2 thumbnails, 3 title, 4 endpoint, 5 Laudk, 6 tracking bytes, 7 secondary icon, 8 text, 9 endpoint, 11 Lawpf, 12 string, 13 text, 17 bool).
  - Icons (all resolved to real drawables in the 15.33.34 icon table): Studio `CREATOR_STUDIO` 34 (`quantum_ic_youtube_creator_grey600_24`), secondary `OPEN_IN_NEW` 240 (`quantum_ic_open_in_new_grey600_12`), Your data `SHIELD_WITH_AVATAR` 631 (`ic_shield_with_avatar`). Others unchanged (258, 149, 369, 321, 182, 504, 44, 80).
  - Studio opens `https://studio.youtube.com/`, Your data opens `https://myaccount.google.com/yourdata/youtube`, as URL endpoints like the other web rows.
  - **Not done: the all-caps "YOUTUBE PREMIUM" label** between the header and "Your channel". The 15.33.34 menu fragment (`Lman`) registers renderers only for the header (`Laugf`), compact link (`Lawph`), `Lavhf` and the divider (`Lndh`); the menu section message (`Lbcot`) has only repeated items (1) and one `Laudk` (2). The all-caps header layout `account_item_section_header` belongs to the account list (`Lzan`, renderer `Laufp`), not to this menu. So no verified way to send that label.
  - **TV icon is not the grey monitor of the screenshot**: 369 (`ic_youtube_u`) kept. `TV` 473 is a big blue 48dp glyph and `YOUTUBE_LINKED_TV` 649 has no drawable in the icon table (the drawable `quantum_ic_youtube_linked_tv_grey600_24` exists but is not mapped), so no IconType gives the plain monitor.
  - Unverified on device: that the secondary icon draws (12dp vs the screenshot's larger arrow; fallback `EXTERNAL_LINK` 177 is white 36dp), that the Studio icon looks like the screenshot's gear, row order on screen.

- **15.33.34 replies panel: reply box and replies indented to match the reference (v9, built; not device-tested)**: screenshots 82354 (current) vs 82356 (target) showed the "Add a public reply..." avatar and the replies at 16dp with text at 56dp; target is avatars 32dp in and text at 72dp, aligned under the parent comment's text. `reply_layout_margin_left` had been cut from 32dp to 16dp by the earlier preview patches; with the preview on its own mode it is restored to 32dp by `tools/patch_comments_preview_own_mode.py` (only 16dp values are changed). Proxy unchanged. Output `YouTube_Vanced15_CommentsPreview_OwnMode_v9.apk`.

- **15.33.34 collapsed comments preview now has its own avatar mode (built and signed; not device-tested)**: the preview was drawn in the reply mode (commentSimpleboxRenderer field 12 = 2), so the client binder `Laatm.a(Lbgjz;I;CharSequence;OnClickListener)V` sized and positioned it from `reply_avatar_size` and `reply_layout_margin_left`, the replies' own dimensions, overriding every layout-XML margin at runtime. The proxy now sends `PREVIEW_SIMPLEBOX_STYLE = 3` for the preview (the replies box keeps 2). New client patch `tools/patch_comments_preview_own_mode.py` re-points the client's mode-4 branch, in place and with no instruction-length change, at preview-owned dimens: `simplebox_av_size` 24dp (0x7f070e06), `simplebox_av_left` 16dp (0x7f070e19, both repurposed apktool placeholders renamed in place), plus the existing `simplebox_margin_top`/`_bottom`. Same numbers as v7, so the preview looks the same; visibility is untouched (layout XML unchanged, binder still shows avatar/text/container). Reply mode and reply dimens are not touched. Details and the mode table: `COMMENTS_PREVIEW_OWN_MODE.md`. Outputs `YouTube_Vanced15_CommentsPreview_OwnMode_v8.apk` + `YoutubeLocalProxy-comments-preview-own-mode.apk`; static checks only, see `BUILD_RESULT_2026-12-03.md`. Use the two together: an unpatched client given raw 3 draws a 40dp avatar.

- **15.33.34 search header fallback, replies divider and comment photos**: `guide` now emits the 15.33+ guest topbar (including the Search button / `SEARCH_ENDPOINT`) whenever the request is not resolved as the active signed-in proxy account, even when an authorization header is present. This avoids returning a header with no Search action for a partially resolved session. The replies-panel parent `CommentThreadRenderer` alone now carries field 10 = true (`Lawml.i`, the native bottom-divider visibility flag), removing the divider between the parent and the “Add a public reply...” composer; ordinary comments and reply rows keep their dividers. Comment image rendering is forced on for 15.33.34+ (no longer suppressed by a saved false setting), all `image.sources[]` size variants are encoded in the native field-24 image union, image-bearing reply pages are followed through continuation tokens until the upstream continuation ends or a repeated token is detected, and comment view-model joins were raised beyond the previous 200-item limit. The image union keeps the stock comment-image click handler, which opens the client’s native full-screen comment image viewer. **Build + protobuf-structure probe passed; visual/tap testing on an Android device is still required.**

- **15.33.34 comments composer spacing correction**: restored `simplebox_margin_top` to 8 dp in the native `comments_header.xml` content row. The previous zero-margin client patch made the channel avatar beside “Add a public comment” touch the header/divider. The chevron sort icon and 16 dp reply-left inset are retained. The updated client patch script accepts both stock and earlier-patched dimension values, so it can repair the previous APK. Current rebuilt client: `YouTube_Vanced15_CommentsPreview_SpacingFixed.apk`.

- **15.33.34+ collapsed watch-page comments preview — native comments_header correction**: the previous two proxy-only attempts used a standalone `itemSectionHeaderRenderer` and then `commentThreadRenderer`; neither reproduces the `comments_header` layout. The watch-page section now uses the real `comments_header` protobuf renderer (extension 105977417), with the title/count, sort-menu anchor and a `commentSimpleboxRenderer` in its dedicated content slot. The simplebox payload uses compact style field 12 = 2, the first comment's avatar and one-line text (or the signed-in account/“Add a comment...” fallback), and a tap endpoint that opens the proxy-generated comments engagement panel. It no longer emits the normal comment-thread author/time/replies row in the collapsed section. The full comments/replies panel and its thread renderers remain unchanged.

  **Companion YouTube 15.33.34 client resource patch** (`tools/patch_comments_chevron.py`): swaps the `comments_header` tune icon for the existing `arrows_expand` chevron, changes `simplebox_margin_top` from 8 dp to 0 dp, and changes `reply_layout_margin_left` from 32 dp to 16 dp. Combined with simplebox style 2 (24 dp avatar), this yields the compact avatar + text row without the stock reply-style indent or top gap. The APK patch changes only `res/layout/comments_header.xml` and two `resources.arsc` dimension values; no HTML/WebView/JavaScript or client-side custom renderer was added. Proxy response remains protobuf end-to-end.

  The Vanced 15.33.34 client APK and proxy APK were compiled/repacked, zipaligned and signature-verified with the project debug key. The input client APK carries the same debug certificate, so the patched client preserves its signing identity. On-device visual/tap testing is still required; this runtime has no connected Android device.


## 15.33+ search page and watch-page Up next use the wide video card (untested on device)
- Search results (first page and continuations) and the watch page's Up next list (shelf, plain section and
  `relatedContinuation`) now send the Home feed card (`videoWithContextRenderer`, itemSectionRenderer ext 89018663)
  instead of `compactVideoRenderer`: full-width 16:9 thumbnail with duration, title underneath, one
  "Channel \u00B7 views \u00B7 age" line. Gate: `AppVersion.hasWideVideoCards()` (15.33+); older apps keep the compact row.
- Search: no channel picture (matches the reference screenshot, text keeps the avatar indent). Watch page: channel
  picture beside the text; missing pictures come from the Home feed's budgeted `feedAvatars` lookup (`fillRelatedAvatars`).
- Separator is the middle dot U+00B7 on these two pages; Home keeps its bullet.
- Cache keys got `_w1` (next/related/search) so old compact answers are not replayed.
- Unverified: whether 15.33.34 keeps the avatar-sized indent in search when no avatar is sent; if the text sits flush
  left, send a transparent avatar. The three-dot menu is whatever the client draws for this renderer (no menu field sent).

- **15.33.34+ comment images and native image viewer (built; device test still needed)**: the prior comment model discarded attachments because they are not stored in `commentEntityPayload`. `InnertubeEndpoint.attachToolbars` now also joins each `commentViewModel.commentSurfaceKey` to its `commentSurfaceEntityPayload`, then extracts all `image.sources[]` variants from `imageAttachmentViewModel.commentImageAttachmentViewModel`. Watch Page settings now includes **Render GIFs and photos in comments** (off by default); when off the comment text gets a filename/type label, and when on the response contains the original source URLs and dimensions. For 15.33.34+, `YoutubeiResponses.commentRenderer` writes `Lawkh.z` (CommentRenderer field 24) as the `Lavkf` image union: tag 120744665 (`Lavie`) -> field 1 (`Bgjz` thumbnails) -> repeated field 1 (`Bgjy` URL, width, height). This is the structure the existing `Laatj` presenter reads to draw the preview; the client already attaches its own click listener and opens `com.google.android.libraries.youtube.comment.image.ImageViewerActivity`, so the client APK does not need to be modified. **The field number is 24, not 81** (the earlier attempts wrote the wrong slot). The project was compiled with the bundled Android 33 jar, D8, NanoHTTPD 2.3.1 and Conscrypt 2.5.2; APK alignment and v1/v2/v3 signing verified against the bundled debug key. Not installed or tested on a device. YouTube's current InnerTube response does not consistently include the original upload filename; when absent, the proxy uses the image format hint/URL extension to show a truthful generic label such as `image.gif` or `image.png`.

- **15.33.34: delete your own comments and refresh the comments section after writes (built; not device-tested)**: the per-comment ⋮ menu now includes **Delete** only when the proxy is signed in, the parsed author channel matches the active YouTube channel, and the comment has a real server ID (not a placeholder). The app's `performCommentActionEndpoint` action is registered server-side against that exact video/comment/account; `AccountActions` forwards only registered delete actions to YouTube and invalidates caches only after the upstream request succeeds. The synthetic action is the raw Base64 `PerformCommentActionParams` protobuf `{1: 6, 2: 2, 3: commentId, 5: videoId}` (not URL-escaped inside the JSON action array).

  After a successful top-level comment, reply, or delete, the proxy invalidates the in-memory comments feed and the cached watch-page/comments answers. The next comments continuation is forced to offset zero; for major 15, it returns a complete section-list replacement including the comments header/sort controls rather than appending rows to the old section. A top-level post is also seeded at the front of the in-memory first page when YouTube returned its real comment ID. **Important unverified part:** a proxy cannot push a new HTTP request into an already-open client panel. The full reload is ready on the next comments request, but whether Vanced 15.33.34 automatically asks for that continuation immediately after a post/delete has not been confirmed on a device. If it does not, a client-side refresh trigger (or closing and reopening the panel) is still needed. Built with Java 21 + D8; signed with the bundled debug key and verified with `apksigner` and `zipalign`. Not installed or tested on a device.

- **15.33.34 comments panel: remove the duplicate header close button (built and signed; not device-tested)**:
  `YoutubeiResponses.panel` now omits header field 6 (`buttonRenderer` with `ICON_CLOSE`) only when the
  panel id is `COMMENTS_PANEL_ID` (`comment-item-section`). The client already supplies the comments
  panel's own close affordance, so this removes the extra white X. The Description panel keeps its
  header close button unchanged. The full Java source compiled; D8 completed with the existing
  `MethodParameters` attribute workaround; the APK was assembled, zipaligned, and verified by `apksigner`
  using the project's bundled debug key. It was not installed or tested on a device.

- **15.33.34 Library: New playlist plus color/size correction**: the client rendered native ADD_SMALL (560,
  `quantum_ic_add_googblue_18`) grey and at only 18dp, despite the icon table's blue drawable. The New playlist row now
  uses the proxy's 96x96 `/proxy/icon/add.png` thumbnail in all client versions; `IconEndpoint` draws it in the same blue
  as the row title, and the thumbnail is larger than the native 18dp glyph. Downloads remains the app's OFFLINE icon
  (8, `ic_drawer_offline_normal`) for 15.33-15.49. The proxy icon is already blue in both themes. A Library response
  probe now checks that 15.33 includes the blue plus thumbnail. The proxy APK was built and installed; a Pixel 7 Pro
  Library screenshot confirms the blue plus is visible at an appropriate size.

- **15.33.34 replies panel: grey background on the comment being viewed (untested on device)**: the parent comment now carries commentRenderer field 31 = 2. Read from YouTube_Vanced15.apk: schema decode of `awkh` puts the enum `g` at field 31 (30 = `j`, the reply look); `aaui.b(awkh,Z)` paints `awkg.a(g)` == 3 with `cmtBgStyleGrey` (attr 0x7f040151: `cmt_bg_style_grey_dark` in dark theme, `cmt_bg_style_grey_light` in light), otherwise `cmtBgStyleDefault`; `awkg.a` maps raw 0->1, 1->2, 2->3, else 0, so raw 2 is the grey one. Only `STYLE_PANEL_PARENT`; replies and normal comments are unchanged.

- **15.33.34 tap a comment = "View N replies" (untested on device)**: tapping a top-level comment in the watch-page comments list now opens the replies panel (the same `repliesCommand` as the reply icon and the "View N replies" line). Not applied to the parent or replies inside the replies panel (their videoId argument is empty). Mechanism read from YouTube_Vanced15.apk: the comment view's click listener `aatr.onClick` (set in `aaui.b(awkh,Z)` on the whole comment view) runs `awkh.A` (a Command) when presence bit 0x100 of the second bit word is set, else `awkh.B` (bit 0x200), else only click tracking. Decoded schema string of `awkh` (dex string 0x908 of classes2.dex: header + (field, type, hasbit index) triples): hasbit 40 = field 32 (message) -> A; hasbit 41 = field 38 -> B. Cross-check: `awkh.y` clickTrackingParams (bit 0x10, index 36) = field 19, type bytes, which fits. `YoutubeiResponses.commentRenderer` now writes field 32 for `STYLE_NORMAL` comments on 15.33+ with a video id. Field 38 (B) is not used.

- **15.33.34 replies panel: "Add a public reply..." box now shows (untested on device)**: device test 82024 showed the panel with the parent and replies but no box (it was sent as a list item, a slot the app does not draw it in). Read from YouTube_Vanced15.apk: the simplebox (awmt, ext 93764576) is drawn by the comments-header presenter `aatp.b(awlf)` (commentsHeaderRenderer 105977417 -> content slot awmp -> awmt), which builds `aatn` (plain box) or `aato` (box with the thread's commentRenderer, reply mode). `YoutubeiResponses.repliesPage` now sends two item sections: (1) the parent comment, (2) the replies with a commentsHeaderRenderer as section header whose content is `replyBoxPayload` (so the box sits between parent and replies, as in 82002.png). With no replies section 2 keeps an empty `emptyToken` continuation so the header is not dropped. Whether `aatn` accepts the reply endpoint, or `aato` is needed, is not verified.

- **15.33.34 reply to any comment (untested on device)**: the reply icon (speech bubble) on a comment in the watch-page comments list now always runs the app's replies panel (`repliesCommand`, ShowCommentRepliesEngagementPanelCommand), also for comments with 0 replies. Before, the tap action was only attached when the comment already had replies, so a comment without replies could not be replied to. The panel is unchanged (parent comment, "Add a public reply..." box, replies, as in 82002.png); with no replies `InnertubeEndpoint.replies` returns an empty list and the panel shows just the parent and the box. Change: one condition in `YoutubeiResponses.commentRenderer`. Still unverified: `createReplyParams` bytes and the `create_comment_reply` request shape (see HANDOFF), and whether a signed-out proxy can post (it cannot).

- **Replies panel fix (untested)**: "No results found" came from the request: the app sends the command's field 1 as the browse id (Laywi field 2) and field 2 as params, not as the continuation. `browse()` now answers a `cr` token found in the browse id.
- **15.33.34 replies panel (untested on device)**: tapping "View N replies" or the reply icon (count) of a comment now runs the app's own `ShowCommentRepliesEngagementPanelCommand` (ext 141942083, read from YouTube_Vanced15.apk: continuation = 1, title = 3) instead of the generic engagement panel. The app's CommentRepliesEngagementPanel then sends a `browse` request with that token; `browseContinuation` answers the `cr` token with `YoutubeiResponses.repliesPage` (one tab, section list: parent comment, "Add a public reply..." box, replies). The reply icon previously had no tap action. `InnertubeEndpoint.findComment` supplies the parent from the comments cache.

# Changelog

- **Channel Videos tab: sort menu as section-list subMenu on 14+ (untested on device)**: the previous attempt (dropdown titled with the
  current choice in the item-section header, empty "Uploads" heading) changed nothing on the user's client (screenshot 82035.png shows
  the target: sort icon, "Sort by", arrow, far left over the video list). That client evidently does not draw the item-section header
  menu. For client major >= 14 (`SORT_SUBMENU_VERSION`) the Videos tab now sends the menu as `ContentData.setSubMenu` (section list field 5,
  union holding sortFilterSubMenuRenderer 76818770: icon 192, title "Sort by", the three browse-endpoint items), and no header. Older
  clients keep the item-section header with "Uploads" (original behaviour). `sortMenu` is back to "Sort by" + icon. Threshold 14 is a guess
  (12.45 documented as header-only; 14.38 assumed to draw the subMenu). **Not verified on a device**; if nothing shows, send both menu
  forms, or read which one the user's client draws with `tools/apk_check`.

- **15.33.34 replies panel: correction after device test 82018 (untested)**: the previous values were wrong. Field 59 value 1 selected the
  app's third info-line layout (it spread the like/dislike/reply row and left the author under the text). Layout chosen by
  `aaui.b`: awka(raw) - 1 == 5 -> comment_infoline_above (author over text), so the entry is now `{1: 5}`; value 1 must not be used.
  The reply-look enum is commentRenderer field **30** (not 31): in the schema objects array the three enum fields appear as the
  duplicated names j, g, F in field order (30, 31, 42) and the app reads `j`. The "Add a public reply..." box is now sent even when
  the proxy has no session (it was missing in 82018); posting still needs one. Dark/light colours come from the app's theme, not
  the proxy (82002.png was dark mode).

- **15.33.34 replies panel look (untested on device)**: the parent comment and the replies are now sent with the app's own
  "info line above" style (commentRenderer field 59 = repeated {enum = 1}: name + time over the text, as in screenshot 82002.png;
  the app's default draws them under the text, as seen in 82016.png) and replies also get field 31 = 2 (the app's reply look:
  `reply_avatar_size`, `reply_layout_margin_left`). Read from YouTube_Vanced15.apk: `aaui.b(Lapgy;Object)` and the inflate of
  `comment_infoline_above/below` in `aaui.<init>`, enum maps `awka.a` / `awke.a`. **The two field numbers (59, 31) come from matching the
  `awkh` protobuf schema string to its Java field types (best of several mappings, 10 mismatches), not from a device run.** If
  nothing changes, or other things change, those numbers are the first suspects. Other comment lists are unchanged.
  New `CommentRenderer.addVarintField`.

- **15.33.34 replies panel: working "Add a public reply..." (untested on device)**: the box in the replies panel used the
  new-comment params, so it would have posted a top-level comment. It now (1) uses the compact avatar style (field 12 = 2,
  24 dp, smaller than the parent's avatar as in screenshot 82002.png) and (2) submits through createCommentReplyEndpoint
  (ext 66712070, `{createReplyParams = 1}`; field 1 = string confirmed from `CreateCommentReplyEndpoint` in YouTube_Vanced15.apk).
  `InnertubeEndpoint.createReplyParams(videoId, commentId)` builds the params (protobuf {2 video, 4 comment, 5 {1:0}, 6:7},
  base64, `=` -> `%3D`; layout from public InnerTube clients, NOT verified); `InnertubeEndpoint.createReply` posts
  `comment/create_comment_reply`; `AccountActions.createReply` reads params (field 2, else 1) and text (field 3) and logs all
  top-level strings if the shape differs. **Built (javac, only the missing generated `R` errors), not run on a device.**

- **Comments ⋮ button** (untested on device): every comment and reply carries the post-style ⋮ menu (commentRenderer field 8) with Share, which shares the comment text.

- **15.33.34 comments turned off (untested on device)**: when YouTube answers the comments with only a message, the
  watch page shows that text ("Comments are turned off") as a plain messageRenderer (ext 58508690, text = 1) line in
  the comments' place instead of nothing.

- **15.33.34 comments sort (untested on device)**: choosing Top/Newest in the comments panel is answered with a
  section list continuation (header + threads) instead of an item section continuation, which the panel's list did
  not apply (it kept showing the top comments). Other apps are unchanged.

- **15.33.34 comments box, round 2**: ext 118523928 turned out to be the create-comment dialog launcher
  (it never opens the panel), so the box is the composer simplebox again, with style enum (field 12) = 2
  (the app's 24 dp reply avatar) and the top comment + its avatar as preview. Header field 3 now carries a
  sort menu whose single item opens the panel, so the header's top-right anchor shows. That anchor's icon is
  fixed in comments_header.xml (quantum tune); tools/patch_comments_chevron.py swaps it for arrows_expand and sets simplebox_margin_top to 0dp.

- **15.33.34 comments box (latest, untested on device)**: the header's content (awmn field 2, union awmp) now
  carries the entry-point teaser (ext 118523928: avatar = 1, text = 5; top comment with its author's picture,
  or "Add a comment..." when there are none) instead of the composer box (ext 93764576). Cause of the big box
  and the missing chevron, read from YouTube_Vanced15.apk: the composer is the big "Add a comment" row with no
  chevron, and the header message has no icon field (the old field 6 / icon 844 was ignored; 844 is also absent
  from 15.33's icon table). The composer row under the title is gone. Other apps keep the old output.

## Posted comment shows at the top (untested)
`InnertubeEndpoint.createComment` now inserts the account's new comment at index 0 of every cached comment list of that video (Top and Newest, signed-in key) via `addPostedComment`; the video is found by reverse lookup of the create params in `CREATE_PARAMS`. The comment YouTube answers with is parsed when possible, else a local one (`local-<ms>` id, account name, utcNow) is used. Open risk: whether the app re-requests the list after posting; if it does not, the comment appears on the next reload of the comments panel.

## Unreleased
- **15.33.34 Activity page header**: separate the bottom-navigation label from the page title. The pivot remains **Activity** as in the 15.33 client, while the notification destination uses the standard `Notifications` page title/header for both signed-in and signed-out responses. Newer clients continue to show `Notifications` in both places.
- **Activity / Notifications page layout (15.33)**: `YoutubeiResponses.notificationList` now has the two
  sections of the app's own page: "Latest comments" (new top-level comments on the account's videos: the
  notification link carries `lc=<id>` with no dot, parsed into `Notification.commentId`) and "More
  notifications" (replies, likes, uploads, everything else), instead of Today / This week groups. Empty
  inboxes use the native `iconMessageRenderer` with `NOTIFICATIONS_NONE` (269) and localized English/Spanish
  copy. The existing root `HeaderRender` is preserved. Cache key `_v6` includes the response language.
  The "All / Mentions" chips remain unimplemented. **Built, not run.**
- **Gentler on Invidious instances** (after a report that the proxy got instances of the list banned by
  YouTube): (1) `InvidiousLookup.instances` no longer walks the list in its fixed order or pins the last
  instance that worked; the list is shuffled for every lookup (a manually entered instance still goes
  first, it is the person's own choice), and an instance that errored rests for 5 minutes. (2) The race
  asks 2 instances at a time instead of 3. (3) The list download, the Invidious API calls and the
  muxer/warm-up reads of instance streams now say `YoutubeLocalProxy/0.5 (https://github.com/Basket5125/YoutubeLocalProxy)`
  instead of the Firefox 102 / browser User-Agent; YouTube's own hosts (googlevideo.com, youtube.com)
  and the InnerTube requests keep their browser identity. **Built, not run.** Change the repository URL in
  `InvidiousLookup.COMMUNITY_USER_AGENT` if the project lives elsewhere.
- **Own private videos play when signed in**: a video the signed-in account uploaded and set to private
  is only answered to a signed request. `PlayerLookup.fetchPlaybackPlayer` now makes one extra attempt
  with a browser (WEB) client profile (`SIGNED_WEB_PROFILE`) when the proxy holds a session and none of the
  usual clients returned a stream; `InnertubeEndpoint.post` signs it (cookies + SAPISIDHASH) and now sends
  `X-YouTube-Bootstrap-Logged-In: true` on signed web requests (was always `false`). Player answers
  (`PlayerLookup`), playlist loads (`PlaylistEndpoint.fetchPlaylist`, which serves the `UU` uploads list
  where the owner sees private uploads) and the uploads feed disk cache (`ChannelEndpoint`) are now keyed
  by sign-in state, so a LOGIN_REQUIRED answer or a public-only list cached while signed out is not reused
  after signing in. Another account's private video stays unavailable (YouTube decides).
  **Built, not run on a device or against YouTube** (no network in the build environment).
- **Own-channel cogwheel (16.x/17.x)**: icon-only settings button added to the own channel header
  (`HeaderButtonProto.icon`, c4 field 48). It opens browse id `FEchannel_settings`, which the proxy answers
  with HTTP 400 **deliberately** for now (see HANDOFF). Placement on the far right is unverified.
- **15.33.34 account menu icons + Activity routing** (read from `YouTube_Vanced15.apk`: IconType enum
  `aypn`, drawable table `gdo`, resources.arsc). "Time watched" used 574 (INSERT_CHART), which has no
  drawable in 15.33.34 (blank); "Get YouTube TV" used 473 (TV = big blue `quantum_ic_tv_googblue_48`);
  "Get YouTube Premium" used 456 (YOUTUBE_RED_LOGO_SHORT = the `ytr_wordmark_header` wordmark image).
  Now 149 ASSESSMENT (bar chart), 369 UNPLUGGED_LOGO (`ic_youtube_u`, the YouTube TV logo) and
  437 YOUTUBE_ROUND (round YouTube logo). The 16.x/17.x menu ids are unchanged. The Activity page is now
  matched case-insensitively (`YoutubeiEndpoint.isNotificationsId`): FEnotifications_inbox,
  FEnotifications, FENotifications and FEactivity (the 15.33 app special-cases both
  FEactivity and FEnotifications_inbox) all return the notifications inbox; resolve_url too.
  **Untested on a device**; if an icon looks off, pick another id from the 15.33 table.
- **15.33.34 bottom bar (crash fix + own layout)**: 15.33 to 15.49 now get a dedicated guide
  pivot bar (`YoutubeiResponses.classicPivotBar`, selected by `AppVersion.hasClassicPivotBar()`):
  Home, Explore, Subscriptions, Activity (FEnotifications_inbox), Library, with icon types 406, 292,
  408, 355, 410 only. It ignores `new_layout`, `swap_shorts_explore`, `header_create`, the Create
  dropdowns and the sign-in state. Why: the shared builder could send Shorts (769) or Create
  (740/734/custom) to a 15.33 client; 15.33.34's icon table (`gdo`) has no drawable for 769 or 740, so
  the pivot bar crashed on launch with `Resources$NotFoundException: Resource ID #0x0`
  (`mpc.c` -> `alk.a`). 16.01+ is unchanged. **Untested on a device.**
- **Watch-page comments**: reply continuations are captured across classic and view-model thread
  shapes, including recovery when a cached watch response is opened after a proxy restart.
  Newest-first results are ordered chronologically, and comment-response cache keys are versioned
  so older no-op sort responses are not reused. Reply continuations now use the same WATCH screen
  and video URL context as the parent comment request, fixing YouTube's `FAILED_PRECONDITION`
  rejection. The replies panel now matches the client's "All replies" layout with the parent
  comment and an "Add a public reply..." composer before the reply list. Like toggles only send a
  real unlike action when YouTube supplied one; they never substitute another like for it.
- **16.01.XX–17.49 watch page metadata (like/dislike row missing, only the player)**: the
  information, action bar, channel and description renderers are now sent as one
  `slimVideoMetadataSectionRenderer` (field 216561405) directly in the section list, the way the
  16.02.35 app builds it for its own placeholder and offline watch pages. They were sent inside an
  item section before, where the client has no field for them and drops them. 15.33 and earlier
  clients keep their current response.
- **15.33.34 new-layout icons**: the pivot bar uses PIVOT_HOME, PIVOT_SUBSCRIPTIONS and the newer
  Library icon. The top bar uses the outlined NOTIFICATIONS bell rather than TAB_INBOX and retains
  Search and the account avatar. Cast is only sent to 16.01+ clients because 15.33 has no drawable
  mapping for CAST_ICON 242; sending it caused a `Resources$NotFoundException` while opening the
  watch page.
- **16.02 new-layout startup**: the top bar no longer sends CAST_ICON or NOTIFICATIONS. The
  16.02 drawable resolver has no resources for either icon, and resolving them as menu buttons
  crashes the app with `Resources$NotFoundException`; Search and the account avatar remain.
- **15.33.34 watch page comments**: the collapsed preview limits the top-comment snippet to 44
  Unicode code points to keep the entry compact; the expanded comments panel is unchanged.
- **Library page, 14.38 and 15.33+**: the Recent shelf stays a sideways carousel (`horizontalListRenderer`, `51431404`) of vertical cards (thumbnail above the title, red progress bar), up to 10 videos (`RECENT_SHELF_SIZE`; History opens the rest). History / Your videos / Purchases / Watch later stay a group of their own, apart from the Playlists section (own divider, own section-list entry). **14.38 to 15.32 now get this Library too** (`AppVersion.hasNativeLibrary()` starts at 14.38, was 15.33), signed in; signed out keeps the old link page. The card size is the app's own. Unverified on device.
- **Library page (15.33+ layout)** (superseded by the entry above): the Recent shelf was a `horizontalListRenderer` (`51431404`) carousel of large cards. The Library groups (Recent / History..Watch later / Playlists) are separate entries of the section list so the app can draw its divider between them.
- **YouTube 16.01 to 17.39 are handled as one family.** Checked against the 17.03.38 app: all IconType ids the proxy uses (TAB_SHORTS 776, VIDEO_LIBRARY_WHITE 483, CREATION_TAB_LARGE 734, CAMERA_REMIX 740, TAB_INBOX 534, ...) have the same values, and 58 of the 60 renderer/endpoint field numbers in the `.proto` files exist in it. Not found in 17.03.38: `guideSection` 46887524 and `entry` 50982577 (guide). Every version gate is "this version or later", so 17.x uses the 16.01 screens; `AppVersion.inKnownRange()` covers 15.33 to 17.39 and newer apps log a note. Only 16.02.35 and 17.03.38 were read, so 16.01 and 17.04 to 17.39 are assumed, not tested. The checks and the full 17.03.38 extension table are in `tools/apk_check/`.
- **16.01 to 17.39 bottom bar**: Home, Shorts, + (signed in, `CREATION_TAB_LARGE` 734), Subscriptions, Library, with the 16.x icons (Library `VIDEO_LIBRARY_WHITE` 483, Shorts `TAB_SHORTS` 776) read from the 16.02.35 icon table. The app keeps the guide on disk, so the bar changes from the second launch. Unverified on device. Watch page 16.x: button row Like, Dislike, Share, Create (`CAMERA_REMIX` 740), Download (the app's offline button), Save; Create has no action yet. Signed out on 14.38+: the header shows a guest avatar (grey silhouette) whose menu is the account list (`Accounts` -> account picker), not the signed-in account menu.
  The signed-in + pivot includes an explicit empty title; 16.02's pivot item constructor requires a non-null title even though the tab is icon-only.

- **15.33.34 Library page redone to match the app's own** (signed in): a **Recent** shelf of the
  latest watched videos (cards with duration, title, channel and a red progress bar), then
  **History**, **Your videos**, **Purchases** and **Watch later** (with "N unwatched videos"), then
  **Playlists** with a "Recently added" sort menu (Recently added / A-Z), **New playlist**, **Liked
  videos** and the account's playlists. Watch later moved out of the Playlists section, as in the app.
  History opens a new `FEhistory` list (the account's watch history); Your videos opens the account's
  channel; Purchases opens the Paid memberships page. Older apps keep their Library.
  - Watch history comes from youtube.com's `FEhistory` (`InnertubeEndpoint.watchHistory`, kept 5
    minutes); `Video.percentWatched` is read from `percentDurationWatched` / `startPercent`.
  - The progress bar is painted into the thumbnail by the proxy (`/proxy/thumb/ID_PERCENT.jpg`,
    `WatchedThumbEndpoint`, cached on disk): the app's card has no progress field this proxy could name.
  - The History / Your videos / Purchases icons are drawn by the proxy too (`/proxy/icon/history.png`,
    `videos.png`, `purchases.png`), because their IconType numbers in the 15.33 icon table were not looked up.
  - Not done: the three-dot menu on the Recent cards. Unverified on device (compiled only against stubs).

- **YouTube 15.33.34 is supported.** The proxy now keeps the app's major.minor per request
  (`AppVersion`). For 15.33 and later the bottom bar, drawer and Library/Subscriptions/Account
  links show **Explore** instead of Trending (`FEexplore`, served the same chart and category bar),
  and the watch page's **Download** button is the app's own offline button (a flagged slim button
  plus the offline button in the player answer's playability status).
- **Sign-in for 14.38 and 15.33**: the account list, identity token and top bar answers used for
  12.45 apply from version 12 on, and their layouts were checked against the 15.33.34 app.

## 0.41 - 2026-11-02

- **A list of Invidious instances** can be set in Settings -> Playback: a link to a JSON list (its
  `invidious` field), with `http://144.31.189.129/notPipe.json` filled in by default. For playback,
  muxing and audio the proxy tries the instances one after another - the one that last worked first,
  then the manually entered one, then the list - and skips any that does not answer in time or
  returns an error, so a dead instance no longer stops a video or a song from playing. Links an
  instance gives relative to itself are made absolute so they open.

## 0.4 - 2026-11-01

- **The old Google Play Music app plays again**, backed by YouTube Music. A separate **Play Music
  API** switch turns it on; the app (patched to reach this proxy) searches, browses Explore and
  plays, with the account token ignored so any signed-in account gets through.
- **Search and Explore come from YouTube Music**, not plain YouTube, so a result carries its real
  title, artist, album and square album art instead of a video thumbnail and an "official video"
  title.
- **The first play waits less.** The audio of the top search result is built ahead of the tap,
  the whole file is fetched once and remuxed from memory into the classic MP4 the old player can
  prepare, and a repeated request for the same track reuses that build.
- **Audio quality** is chosen in Settings -> Playback (high, normal or low); it sets the bitrate
  served for music and for background and audio-only play.
- The playback links of an Invidious instance are now fetched at the same time as YouTube's own
  answer instead of after it, the request log keeps 8 KB of a body instead of 48 KB, and the
  connection pool is large enough for the lookups a feed fans out to - so a video starts and a
  feed arrives sooner.
- **One screen and a Settings screen.** The app now shows the proxy switch and a way to its
  settings; the settings open as a list of categories - Playback, Watch page, Data, Storage - each of them a
  page of its own, and every category and every option says what it is for.
- **Less memory, fewer crashes on old phones.** How many lookups run at once and how many
  answers are kept are now read from the heap the phone gives the app, the proxy lets go of
  everything it holds when Android says it is short of memory, reading pages ahead can no longer
  hold up a request, and the answers kept on disk are written as bytes instead of base64 text.

- **Playlists play on.** A video opened from a playlist now comes with the whole queue, so the
  apps from version 12 show the list above the related videos, jump to an entry when it is
  tapped, and start the next one when a video ends.
- **Playing the next video by itself**, inside a playlist and, outside one, the first related
  video. It is turned on and off with the app's own **Autoplay** switch, in the "Up next" line
  above the related videos, which the apps from version 11 get.
- The buttons that step forwards and backwards beside the play button now appear only while a
  playlist is being played, as they do on YouTube.
- The apps from **version 14** get a **Download** button in the row under a video.
- The **home feed follows what has been searched for**: after three searches it is built out of
  them, the video last opened and the chart together, instead of the chart alone. What it is
  built from stays on the phone and **Clear cache** forgets it.
- **Select in app** no longer needs an Invidious instance: minting the token unlocks it too, the
  apps then get every quality YouTube has for a video, and the one chosen there is muxed out of
  YouTube's own streams instead of falling back to 360p.
- **A proof-of-origin token**, minted on the phone from Android 6 on: YouTube's own program is
  run in a hidden WebView and the token it mints goes with the player and media requests, which
  is what the server wants before it serves more than the first minute of a video.
- **Subtitles** can be turned off in Settings -> Watch page; a video no longer crashes the app
  from version 12 when it starts (the tracks were sent without the audio track they belong to).
- The Community tab loads ten posts instead of twenty and their pictures at the size the apps
  draw them, which is what made that tab crawl, and the proxy keeps its request threads between
  requests instead of starting one per connection.
- **Subtitles.** The player answer now carries the tracks of a video and they are served from
  the proxy at `/api/timedtext`, turned from what YouTube answers with today into the transcript
  these apps read; the same tracks are also served as the GData caption feed.
- A **Community tab** on channel pages for the apps from version 11: the posts of the channel,
  with their pictures, drawn by the view those apps use for comments.
- The comments scroll on for as long as YouTube has them, and reaching them no longer makes the
  phone stutter: pages are read from where the last one stopped instead of from the beginning,
  and the next page is read while the one on screen is being looked at.
- **Comments are on by default** and sit at the end of the watch page, under a "Comments" line of
  their own. The related videos then stay at one page: scrolling to the bottom of a video now
  arrives at the comments and goes on through them instead of loading more related videos.

## 0.3 - 2026-10-20

The release that serves the 2017 YouTube apps. Those apps (version 12 and up)
already understood most of what this proxy sent, but had no view for it, so
their screens stayed empty; they now get the pages they were written for.

### The 2017 apps (YouTube 12 and up)

- The classic **bottom bar** - Home, Trending, Library, Account - instead of the
  tab strip above the feed. It comes from the guide answer, so it appears on the
  next start of the app.
- A **watch page** with the title, the view count, the upload date, the
  description that opens, and the channel with its picture and a **SUBSCRIBE**
  button. The collapsed line shows the short subscriber count (390K), the
  expanded one the full number.
- **Home feed cards** as the app's own: a wide thumbnail, the title, the channel,
  views and age on a lighter line under it, and the channel picture beside them.
- **Comments** under the video, off by default - **Show comments** in the
  settings turns them on. Twenty per page, and the next ones load on scrolling.
- **Share** on the watch page opens the system share sheet with the video link.

### Lists that do not end

- **Search results, channel uploads and related videos** load the next page when
  the list is scrolled to its end, instead of stopping after the first twenty.
- **Search** answers with channels and playlists next to the videos.

### Playback

- An **Invidious instance** can be entered in the settings. With one set, the
  playback links come from it, which gives 720p with sound in a single file -
  the instance's links keep working past the first minute, which YouTube's own
  no longer do. Without an instance nothing changes.
- **Select in app**, a new playback format available while an instance is
  entered: the player answer lists every quality the video has (144p to 1080p)
  and the choice is made in the app's own quality menu. 360p comes straight from
  YouTube, the higher qualities are muxed by the proxy.
- The **original audio track** is used. A video with dubs lists one stream per
  language and the answer does not name them, so a Polish video used to play
  with its English AI dub.
- **Playing in the background** works again: the answer now carries the sound of
  the video as an adaptive stream, with the ranges and the length the background
  player needs. The apps used to stop at the lock screen with "No streaming data
  available for background playback" or "Audio not supported/available".

### Settings and speed

- A **Clear cache** button: it forgets the feeds, videos and search results kept
  on the phone, and keeps the settings. The settings screen scrolls, so the
  buttons at its bottom can be reached on a small screen.
- Answers are built from fewer lookups and cached in memory, feeds carry the
  channel pictures they already contain instead of asking for them one by one,
  and requests that cannot be read are answered instead of failing with HTTP 400.

## 0.21 and earlier

See the commit history: the protobuf Innertube API for the 2015-2016 apps,
HTTPS on rooted devices, playlists, Shorts in uploads, the activity feed,
search paging and the live Most Popular feed.

## 15.33.34 (follow-up)
- Watch page (15.33.34 only): the comments section sits directly under the channel / subscribe row, above the related videos.
- Bottom bar (15.33.34 only): Notifications tab (FEnotifications_inbox, bell icon) between Subscriptions and Library; served from the account's notification menu.
- `/generate_204` answers 204 (the patched app's connectivity check).
- Watch page (15.33.34 only): the subscribe button is sent with style 1 (SubContents field 6), so the app draws no mark in front of the label.
- Watch page (15.33.34 only): the SUBSCRIBE label is sent red (text run field 8 = 0xFFCC0000); SUBSCRIBED stays grey.
- No subscribe button on the signed-in account's own channel: channel page and watch page (slim and older owner rows). The own channel id is looked up before the page is built.

- 15.33.34: account menu restyled (Your channel/Add account; Premium/Purchases/Time watched/Your data; Settings/Help; Music/Kids). No Incognito/footer/Sign out (no endpoint found). Notifications tab unchanged (generic list).
- 15.33.34 comments: collapsed box (count + top comment or "Add a comment") opens the app panel (sort, new comment, threads, replies panel); comment/create_comment forwarded. Unverified on device.
- 15.33.34 account page redone to match the current app: toolbar title "Account", header with name / email / blue "Manage your Google Account", group 1 (Your channel, YouTube Studio, Time watched, Get YouTube Premium, Paid memberships, Switch account, Your data in YouTube), group 2 (Settings, Help & feedback), and the Privacy Policy / Terms of Service footer. Field numbers read from the 15.33.34 dex. No "Turn on Incognito" yet: the app has the feature but no menu endpoint for it was found. Unverified on device (not compiled here).

## 17.03 own channel buttons
- Channel page of the signed-in account's own channel (16.x and 17.x apps): EDIT CHANNEL and MANAGE VIDEOS buttons under the subscriber count, in place of the hidden SUBSCRIBE button, now with the blue outline (buttonRenderer style, `HeaderButtonProto.BLUE_OUTLINE_STYLE`). Sent in field 48 of the c4 header (repeated, each holding one buttonRenderer, extension 65153809, label in field 5). New `proto/HeaderButtonProto.java`, `C4Header.addButton`, used in `YoutubeiResponses.channel`. Apps older than 16 keep the previous fields 21/22.
- **Unverified on a device**: the style value is a guess. If the buttons are not blue-outlined, change the constant (try 1, 5, 6, 7).

## Import / export of sign-in data and settings
- Settings -> Data: "Export sign-in data and settings" and "Import sign-in data and settings" now write/read one file (`DataExport.java`) through the system file picker (Android 4.4+; older phones ask for a path). Import replaces the saved sign-in and the app settings (`Config.replaceAll`, `YouTubeAuth.reload`). Replaces the old Downloads-only sign-in backup buttons. The file holds the login cookies: keep it private.

## Create (+) tab on the pivot bar, with test dropdowns
- `YoutubeiResponses.createPivotItem(config)`: the Create tab is back in the 16.x/17.x bottom bar (signed in, header create off) between Shorts and Subscriptions. In the 16.01 style bar it replaces Explore.
- Settings -> Layout: three dropdowns, one per assumption about how the app draws the tab (`create_label`, `create_icon`, `create_dest`): label (empty text / no title field / one space / "Create"), icon (734 CREATION_TAB_LARGE default, 730, 405, 650, 732, 300, 295), destination (FEupload + upload flag [default, old behaviour] / FEuploads / FEuploads + flag / FEuploads with pivot id `pivot-creation` as YouTube 21.04.223 sends). Defaults equal the old zip behaviour. **None of it tested on a device**; the app needs to refresh its cached guide (clear data or two launches) to show a change.

## Request dump
- Settings -> Data -> "Dump client requests (protobuf)" (`dump_protobufs`): `YoutubeiEndpoint.dumpRequest` saves each request body to `Android/data/<package>/files/dump/<time>_<mode>_<path>.pb` with the headers (authorization/cookie hidden) in a `.txt`. Untested. Used with the separate Client Patcher app (`YoutubeClientPatcher-source.zip`).

## Mod Menu (dump)
- Settings -> new "Mod Menu" page: "Protobuf dump support" (`dump_protobufs`, moved from Data) and "Force dump" (`dump_force`): also saves requests to paths the proxy answers 404 (`ProxyServer.serve`). New `ProxyDumpEndpoint` (`/proxy/dump?on=&force=`, loopback only) so the Client Patcher can switch them on. Untested.

- **15.33.34+ watch-page comments container — initial proxy-composed prototype (superseded)**: the first replacement for `comments_header.xml` used a compact `commentThreadRenderer` and separate `buttonRenderer`. That produced the oversized avatar, author/time metadata, replies link and extra button shown in the follow-up screenshot. It has been replaced by the compact `commentSimpleboxRenderer` preview row documented in the top Unreleased entry and the latest HANDOFF section.


## 2026-12-01 — Comments preview avatar sizing

- Reduced the watch-page preview avatar thumbnail request from 72×72 to 64×64 pixels while preserving the standard, non-reply comment row.
- Kept the comment preview text unchanged. The proxy payload does not expose independent vertical margins for the client-rendered avatar and text; those offsets are controlled by YouTube 15.33.34 native comment-row layout.

## 2026-12-01 — compact comments header and paged replies crash fix

- Client: moved the avatar / Add a public comment composer up by reducing the simplebox top margin to 4dp; reduced only the Comments title to Body2, retaining the count style, chevron, and 16dp reply indent.
- Proxy: replies now stream in 20-comment native continuation pages instead of one large thread response; repeated tokens are rejected and a 250-page safety guard bounds pathological threads.
- Proxy: every available image size/source variant is passed through the native CommentRenderer image union, independent of the legacy image setting; native client viewer handling is preserved.
- Proxy: the parent comment alone hides its bottom divider on the replies page; the guest toolbar fallback includes Search.
- Proxy: corrected packaging to include NanoHTTPD and Conscrypt class definitions that were referenced but absent from the prior proxy DEX.

- **Comment sort on 16.x/17.x (2026-12-09; built, NOT device-tested)**: sort choices (Top/Newest) on major >= 16 were answered with an item-section continuation (no panel replacement); `YoutubeiEndpoint.commentsContinuation` now sends `commentsPanelReload` for major >= 15 (was == 15). If sort still does nothing, get the proxy log line "comments of <id> from 0" after tapping; no line means the client never sends the sort token (panel header field 3 not honoured by that client).

- **Comments disabled (2026-12-09; built, NOT device-tested)**: a video whose comments are off now gets no comments box/token on the watch page (`YoutubeiEndpoint`: `commentsOff`), and shows one line "Comments are disabled. " + blue tappable "Learn more" (messageRenderer 58508690 with two text runs; url taken from YouTube own message, else support.google.com/youtube/answer/9706180). Applies to clients >= 12. Detection needs the first comments fetch to finish inside the 4 s wait.
- **Comments disabled, left-aligned (2026-12-09; not device-tested)**: the line moved from a messageRenderer (client centres it) to the comments_header title (fields 1/10 = runs "Comments are disabled. " + blue tappable "Learn more"), no composer/sort menu.
- **Comments disabled divider (2026-12-09; not device-tested)**: the left-aligned header-only section drew no divider (16.40.36 comments_header never shows its own divider view; xxz.g only hides it), so the section now also holds one empty message line (58508690, text " ").
- **Comments disabled, gap removed (2026-12-09; not device-tested)**: screenshot 82825.png showed a tall gap under the text (the " " message line keeps its padding/line height). The body message line is now empty text. If the gap stays, the padding belongs to the message renderer itself and another body item type is needed.
- **Comments disabled, gap under the text shrunk again (2026-12-09; built, NOT device-tested)**: screenshot 82830.png: the gap stayed, so the empty-text message was not the fix. Cause read from the 16.40.36 dex (no client change made): the divider under the "Comments are disabled." header is only drawn when the section has a body item, and the body message `Lfye.d` only hides its text/subtext/icons when those fields are ABSENT; with field 1 present (even empty) the text view keeps one line of height, and the default layout `message_item_default` adds 8dp top + 16dp bottom padding (about 46dp in total). `YoutubeiResponses` (comments-off branch of the watch page) now sends the body message with NO text and the banner style: message field 8 (`Latkr.g`) = {1: 2}. `Lfyk.d` picks the layout from that style: raw 2 = `message_item_banner` (`Lfyg`, only 8dp margins top and bottom, wrap_content), raw 4 = horizontal, anything else = default. The expected height under the header is now 16dp instead of about 46dp. **The comments container (`comments_header.xml`, the client dimens, the comments preview) is not touched**: proxy-side change only, so the normal comments preview keeps its look. Output `YoutubeLocalProxy-comments-disabled-compact.apk` (net.truehosting.ytproxy, versionCode 8 / 0.5, signed with the project `debug.keystore`). Remaining 48dp of the row is the header's own `comment_section_title_min_height`, which cannot be changed from the proxy. If a smaller gap is wanted it needs a client patch of that one dimen, which would also change the normal comments header, so it was not done.
- **Comments disabled, divider close to the text, fully server side (2026-12-09; built, NOT device-tested)**: the banner version left the 48dp title-row minimum above the divider. The comments-off section now has NO comments_header: one message (58508690) with the "Comments are disabled. " + blue "Learn more" runs as its text (field 1) and style field 8 = {1: 4} = `message_item_horizontal` (`Lfyi`, 16dp padding on all sides), so the text should sit equally far from the divider above and below. Trade-off: the client centres message text, so the line is no longer left-aligned. No client patch. Output `YoutubeLocalProxy-comments-disabled-server-side.apk`. Unverified on device: that the divider still draws under a header-less section, the actual spacing, and how the horizontal layout places the text (icon views are gone; if the start margin shows, the text is shifted by 16dp). Fallback: style {1: 0} (default layout, 8dp top / 16dp bottom).
- **Comments disabled, text smaller / white / no black box (2026-12-09; built, NOT device-tested)**: the body-message version showed a black box (a message item has no background of its own; the comments header paints `ytBrandBackgroundSolid` #212121 over the list's darker background) and 16sp text. The comments-off section is a header-only section again, with the line in the header's simplebox slot (field 2 of 105977417; `Lxxz.i`): 12sp caption text, header background, divider (`0f4e`) drawn right under the row, no title/count (the 48dp title row hides when both are empty, `Lxxz.e`), no sort menu, style field 12 unset (default mode: margins 4dp above / 8dp below the 40dp row). Text runs: "Comments are disabled. " white (0xFFFFFFFF), "Learn more" blue with its URL; the simplebox endpoint (field 5) also opens the Learn more URL, because the row text view is not set up for span links. No avatar is sent, but the client keeps the invisible avatar slot, so the text starts about 72dp from the left. Fully server side. Output `YoutubeLocalProxy-comments-disabled-row.apk`. Unverified on device: that field 5 accepts a URL endpoint, the indent, and the exact spacing (24dp above / 28dp below the text centre by calculation). Mode 3 (style field 12 = 3) would give a 56dp indent but 16dp above / 28dp below.

- **Header camera button (14.38+, incl. 15.33.34)**: now sends `CAMERA_ENDPOINT` 98957793 (the native create flow: "Start the show - allow access to Photos and Camera", then camera/gallery) instead of `UPLOAD_ENDPOINT` 63555155 (bare system video picker). Taken from the Improved-Release_4 source, where it is used for 14.x. Not tested on 15.33.34 on a device. APK built: YoutubeLocalProxy-camera-create-flow.apk (usedtools.zip recipe, debug key, v1/v2/v3 verified). Below 14.38 the old endpoint stays.

- **Signed-out Subscriptions page, native zero state (13+; ported from Improved-Release_4; built, NOT device-tested)**: signed out, `FEsubscriptions` now returns an `itemSectionRenderer` with a `backgroundPromo` (icsContents field 94317419): picture, "Don't miss new videos", "Sign in to see updates from your favourite YouTube channels" and a blue SIGN IN button (account picker endpoint 49706687). New: `IcsContents.setBackgroundPromo` in `VideoListProto`, `/proxy/icon/subscriptions.png` in `IconEndpoint` (drawn, no asset), `subscriptions(boolean signedIn)` in `YoutubeiResponses`. Signed in with nothing to show: "No subscription videos available." Below 13 the old link page stays. The original was verified only on 14.38.53; 15.33.34 is unchecked.

- **Library playlist rows: compact list item on 13+ (ported from Improved-Release_4; built, NOT device-tested)**: the playlist rows of the Library (thumbnail rows, `libraryRow` with no icon) are now `compactListItemRenderer` (icsContents field 48602820: title 1, subtitle 2, avatar 3, navigation 4) with a square cropped thumbnail and the video count under the title. Watch later / Liked videos keep their tinted icon link rows. New: `IcsContents.setCompactList`. Below 13 the old link rows stay. Their layout was verified only on 14.38.53; 15.33.34 is unchecked.

- **Watch page, expanded subtitle shows the upload date (built, NOT device-tested)**: with the description open, the line under the title is now "357,242 views · Dec 3, 2026" instead of "... · 1 week ago". The collapsed line keeps the relative age. `slimMetadata` in `YoutubeiResponses` takes the date from `publishedOn(video.published, page.dateText)` (the "Published on " prefix removed); if no date is known it falls back to the relative age.
