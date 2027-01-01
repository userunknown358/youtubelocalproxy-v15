package com.viitube.proxy;

import android.util.Base64;
import android.content.Context;
import fi.iki.elonen.NanoHTTPD;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public class InnertubeEndpoint implements Endpoint {

    private static final String YOUTUBEI = "https://www.youtube.com/youtubei/v1/";
    private static final String YT2009_CLIENT_VERSION = "2.20230206.06.00";
    private static final String YT2009_VISITOR_DATA = "CgtaUVZYcmNmQXlIUSjtuZ-fBg%3D%3D";
    private static final String DEFAULT_WEB_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; "
            + "rv:102.0) Gecko/20100101 Firefox/102.0";
    private static final int MAX_RESULTS = 20;
    private final String mode;

    public InnertubeEndpoint(String mode) {
        this.mode = mode;
    }

    /**
     * The language for the requests sent to YouTube: the one set in the settings, or, when none is
     * set, the phone's own language (the proxy runs on the phone). This is why, with the proxy on,
     * the feeds and the data no longer come back in English on a non-English phone.
     */
    static String hl(Config config) {
        String configured = config.getString("hl", "").trim();
        if (!configured.isEmpty()) return configured;
        String device = java.util.Locale.getDefault().getLanguage();
        return device == null || device.isEmpty() ? "en" : device;
    }

    public static JSONObject context(Config config) throws JSONException {
        return context(config, null);
    }

    /** Build an Innertube context for the requested country, falling back to the phone's region. */
    public static JSONObject context(Config config, String region) throws JSONException {
        String userAgent = configuredUserAgent(config);
        JSONObject client = new JSONObject()
                .put("clientName", "WEB")
                .put("clientVersion", YT2009_CLIENT_VERSION)
                .put("hl", hl(config))
                .put("gl", popularRegion(region, config))
                .put("visitorData", config.getString("visitor_data", YT2009_VISITOR_DATA))
                .put("osName", "Windows")
                .put("osVersion", "10.0")
                .put("platform", "DESKTOP")
                .put("clientFormFactor", "UNKNOWN_FORM_FACTOR")
                .put("browserName", "Firefox")
                .put("browserVersion", "102.0")
                .put("originalUrl", "https://www.youtube.com/")
                .put("userAgent", userAgent);
        return new JSONObject().put("context", new JSONObject().put("client", client));
    }

    @Override
    public NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session, String[] params,
                                     Config config, Context context) throws Exception {
        if ("search".equals(mode)) {
            String query = session.getParms().get("q");
            if (query == null || query.trim().isEmpty()) {
                return text(NanoHTTPD.Response.Status.BAD_REQUEST, "Missing 'q' parameter");
            }
            String normalizedQuery = query.trim();
            // gdata uses max-results/start-index; "limit" is kept for older callers.
            String maxParam = session.getParms().get("max-results");
            int limit = parseLimit(maxParam != null ? maxParam : session.getParms().get("limit"));
            int startIndex = parseStartIndex(session.getParms().get("start-index"));
            String requestHost = requestHost(session);
            java.io.File cache = HttpClient.cacheFile(context.getCacheDir(), "search",
                    "v7_" + requestHost + "_" + normalizedQuery + "_" + startIndex + "_" + limit);
            if (HttpClient.isFresh(cache, SEARCH_MAX_AGE_MS)) return atom(HttpClient.readFile(cache));
            boolean[] complete = {false};
            String feed = searchFeed(normalizedQuery, startIndex, limit, session, config, context,
                    complete);
            HttpClient.writeFeedCache(cache, feed, complete[0], SEARCH_MAX_AGE_MS);
            return atom(feed);
        }
        if ("suggestions".equals(mode)) {
            String query = session.getParms().get("q");
            if (query == null || query.trim().isEmpty()) {
                return text(NanoHTTPD.Response.Status.BAD_REQUEST, "Missing 'q' parameter");
            }
            return xml(suggestions(query.trim(), config), "application/xml; charset=utf-8");
        }
        String videoId = params.length > 0 ? params[0] : "";
        if ("related".equals(mode)) return atom(relatedFeed(videoId, session, config, context));
        if ("comments".equals(mode)) return atom(commentsFeed(videoId, session, config, context));
        return text(NanoHTTPD.Response.Status.NOT_FOUND, "not found");
    }

    public static String fetchPopularFeed(String region, Config config, String baseUrl,
                                          Context context) throws Exception {
        return fetchPopularFeed(region, "", config, baseUrl, context);
    }

    public static String fetchPopularFeed(String region, String category, Config config,
                                          String baseUrl, Context context) throws Exception {
        return fetchPopularFeed(region, category, MAX_RESULTS, config, baseUrl, context);
    }

    /** Search filter: sort by view count, uploaded this week, videos only. */
    private static final String POPULAR_THIS_WEEK = "CAMSBAgDEAE=";
    /** Search filter: sort by view count, uploaded this month, videos only. */
    private static final String POPULAR_THIS_MONTH = "CAMSBAgEEAE=";
    private static final int MAX_SHORTS_SECONDS = 60;
    /** Regular videos between two chart music videos in the general popular feed. */
    private static final int MUSIC_VIDEO_EVERY = 4;

    /**
     * Most popular videos from Innertube. YouTube removed the Trending page (FEtrending now
     * answers HTTP 400), so the feed is built the way the page was ranked: the most viewed
     * videos uploaded this week in the region (an empty search sorted by view count). Music
     * uses the region's "Top 100 Music Videos" chart; other categories search the category
     * name among the most viewed videos of this month.
     */
    public static String fetchPopularFeed(String region, String category, int resultLimit,
                                          Config config, String baseUrl, Context context) throws Exception {
        String gl = popularRegion(region, config);
        boolean hasCategory = category != null && !category.isEmpty();
        List<Video> videos = popularVideos(gl, category, resultLimit, config);
        if (videos.isEmpty()) throw new IOException("YouTube returned no popular videos");
        enrichVideos(videos, config, context);
        String title = "YouTube Most Popular " + (hasCategory ? category : "Videos") + " in " + gl;
        String feedId = baseUrl + "/feeds/api/standardfeeds/" + gl + "/most_popular"
                + (hasCategory ? "?category=" + URLEncoder.encode(category, "UTF-8") : "");
        return buildFeed(videos, title, feedId, baseUrl);
    }

    static String popularRegion(String region, Config config) {
        // The user's saved proxy country is authoritative. Vanced can send its own gl value
        // (which may be stale or unrelated to the selected region), so never let that override
        // an explicitly saved country. Request/device values are fallbacks only when gl is unset.
        String configured = config.getString("gl", "").trim();
        if (configured.matches("[A-Za-z]{2}")) return configured.toUpperCase(Locale.US);
        if (region != null && region.matches("[A-Za-z]{2}")) {
            return region.toUpperCase(Locale.US);
        }
        String deviceRegion = Locale.getDefault().getCountry();
        if (deviceRegion != null && deviceRegion.matches("[A-Za-z]{2}")) {
            return deviceRegion.toUpperCase(Locale.US);
        }
        return "US";
    }

    /** The videos of the popular feed, without the extra metadata lookups. */
    static List<Video> popularVideos(String region, String category, int resultLimit,
                                     Config config) throws Exception {
        return DateFilter.backfill(BlockList.filter(popularVideosUnfiltered(region, category, resultLimit, config)),
                category != null && !category.isEmpty() ? new String[]{category} : DateFilter.homeSeeds(),
                resultLimit, config);
    }

    private static List<Video> popularVideosUnfiltered(String region, String category, int resultLimit,
                                     Config config) throws Exception {
        String gl = popularRegion(region, config);
        boolean hasCategory = category != null && !category.isEmpty();
        boolean music = hasCategory && category.toLowerCase(Locale.US).contains("music");
        List<Video> videos = new ArrayList<Video>();
        if (music) {
            videos.addAll(chartVideos(gl, "Top 100 Music Videos", resultLimit, config));
        }
        // Without a category the feed mixes the most viewed videos with the region's music
        // chart. They are two independent lookups, so the chart is started here and collected
        // below: the home feed then waits for the slower of the two instead of for both.
        final String chartRegion = gl;
        final Config chartConfig = config;
        final int chartLimit = resultLimit / (MUSIC_VIDEO_EVERY + 1) + 1;
        Future<List<Video>> localChart = hasCategory ? null
                : ENRICH_POOL.submit(new java.util.concurrent.Callable<List<Video>>() {
                    @Override
                    public List<Video> call() {
                        return chartVideos(chartRegion, "Trending 20", chartLimit, chartConfig);
                    }
                });
        if (videos.size() < resultLimit) {
            List<Video> found = new ArrayList<Video>();
            collectPopular(hasCategory ? category : "", hasCategory ? POPULAR_THIS_MONTH : POPULAR_THIS_WEEK,
                    gl, resultLimit, config, found);
            if (found.size() < resultLimit && !hasCategory) {
                // Quiet weeks: widen to this month.
                collectPopular("", POPULAR_THIS_MONTH, gl, resultLimit, config, found);
            }
            // Left in the order YouTube answered in. Sorted by view count instead, the list
            // stopped being the region's: a search this wide also returns what the rest of the
            // world watched, and those videos have the view counts that sort to the top - which
            // is how a feed in Poland filled up with Indian serials.
            if (hasCategory) {
                for (Video video : found) if (!containsVideo(videos, video.id)) videos.add(video);
            } else {
                // Mostly regular videos; every fifth entry is a music video from the region's
                // trending chart, which also gives the global view-count ranking a local touch.
                List<Video> local = awaitVideos(localChart, "Trending 20 chart");
                int nextLocal = 0;
                for (Video video : found) {
                    if (videos.size() % (MUSIC_VIDEO_EVERY + 1) == MUSIC_VIDEO_EVERY) {
                        while (nextLocal < local.size()
                                && containsVideo(videos, local.get(nextLocal).id)) nextLocal++;
                        if (nextLocal < local.size()) videos.add(local.get(nextLocal++));
                    }
                    if (!containsVideo(videos, video.id)) videos.add(video);
                }
                // Too few regular videos: fill up with the chart.
                for (; nextLocal < local.size() && videos.size() < resultLimit; nextLocal++) {
                    if (!containsVideo(videos, local.get(nextLocal).id)) videos.add(local.get(nextLocal));
                }
            }
        }
        if (videos.size() > resultLimit) {
            videos = new ArrayList<Video>(videos.subList(0, resultLimit));
        }
        if (hasCategory) for (Video video : videos) video.category = category;
        return videos;
    }

    /** The result of a lookup started earlier; an empty list when it failed or took too long. */
    private static List<Video> awaitVideos(Future<List<Video>> pending, String what) {
        if (pending == null) return new ArrayList<Video>();
        try {
            return pending.get(15, TimeUnit.SECONDS);
        } catch (Exception e) {
            android.util.Log.w("InnertubeEndpoint", what + " unavailable: " + e);
            return new ArrayList<Video>();
        }
    }

    private static List<Video> chartVideos(String gl, String chartTitle, int limit, Config config) {
        List<Video> videos = new ArrayList<Video>();
        try {
            String chart = musicChartPlaylist(gl, chartTitle, config);
            if (!chart.isEmpty()) {
                for (Video video : PlaylistEndpoint.fetchPlaylist(chart, limit, config).videos) {
                    if (isPopularCandidate(video, gl)) videos.add(video);
                }
            }
        } catch (Exception e) {
            android.util.Log.w("InnertubeEndpoint", chartTitle + " chart unavailable: " + e);
        }
        return videos;
    }

    // ------------------------------------------------------------ Shorts for one page's shelf

    /** The Shorts tab of a channel page. */
    private static final String SHORTS_TAB_PARAMS = "EgZzaG9ydHPyBgUKA5oBAA%3D%3D";
    private static final long SHELF_TTL = 30 * 60 * 1000L;
    private static final java.util.Map<String, Object[]> SHELVES =
            java.util.Collections.synchronizedMap(new java.util.HashMap<String, Object[]>());

    @SuppressWarnings("unchecked")
    private static List<Video> shelf(String key) {
        Object[] entry = SHELVES.get(key);
        return entry != null && System.currentTimeMillis() - (Long) entry[0] < SHELF_TTL
                ? (List<Video>) entry[1] : null;
    }

    private static void keepShelf(String key, List<Video> videos) {
        if (videos.isEmpty()) return;
        if (SHELVES.size() > 60) SHELVES.clear();
        SHELVES.put(key, new Object[]{System.currentTimeMillis(), videos});
    }

    /** Shorts YouTube finds for these words (a search query, a watched video's title). */
    static List<Video> searchShorts(String query, Config config) {
        return BlockList.filter(searchShortsUnfiltered(query, config));
    }

    private static List<Video> searchShortsUnfiltered(String query, Config config) {
        List<Video> cached = shelf("q:" + query);
        if (cached != null) return withViews(cached, config);
        List<Video> found = new ArrayList<Video>();
        for (String words : new String[]{query, query + " #shorts"}) {
            try {
                collectShorts(post("search", englishContext(config).put("query", words), config), found);
            } catch (Exception e) {
                android.util.Log.w("InnertubeEndpoint", "Shorts search unavailable: " + e);
            }
            if (found.size() >= 6) break;
        }
        keepShelf("q:" + query, found);
        return withViews(found, config);
    }

    /** The newest Shorts of these channels, taken in turns; at most {@code CHANNELS} of them. */
    static List<Video> channelShorts(List<String> channelIds, final Config config) {
        return BlockList.filter(channelShortsUnfiltered(channelIds, config));
    }

    private static List<Video> channelShortsUnfiltered(List<String> channelIds, final Config config) {
        final int channels = Math.min(12, channelIds.size());
        String key = "c:" + channelIds.subList(0, channels);
        List<Video> cached = shelf(key);
        if (cached != null) return withViews(cached, config);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(4);
        List<java.util.concurrent.Callable<List<Video>>> tasks =
                new ArrayList<java.util.concurrent.Callable<List<Video>>>();
        for (final String id : channelIds.subList(0, channels)) {
            tasks.add(new java.util.concurrent.Callable<List<Video>>() {
                public List<Video> call() throws Exception {
                    List<Video> videos = new ArrayList<Video>();
                    collectShorts(post("browse", englishContext(config).put("browseId", id)
                            .put("params", SHORTS_TAB_PARAMS), config), videos);
                    return videos;
                }
            });
        }
        List<List<Video>> lists = new ArrayList<List<Video>>();
        try {
            for (java.util.concurrent.Future<List<Video>> future
                    : pool.invokeAll(tasks, 6, java.util.concurrent.TimeUnit.SECONDS)) {
                try {
                    lists.add(future.get());
                } catch (Exception e) {
                    android.util.Log.w("InnertubeEndpoint", "Channel Shorts unavailable: " + e);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        pool.shutdownNow();
        List<Video> found = new ArrayList<Video>();
        for (int round = 0; round < 3; round++) {
            for (List<Video> list : lists) {
                if (round < list.size() && !containsVideo(found, list.get(round).id)) {
                    found.add(list.get(round));
                }
            }
        }
        keepShelf(key, found);
        return withViews(found, config);
    }

    private static JSONObject englishContext(Config config) throws org.json.JSONException {
        JSONObject body = context(config);
        body.getJSONObject("context").getJSONObject("client").put("hl", "en");
        return body;
    }

    /** Looks up the view count of the shelf's videos that came without one. */
    static List<Video> withViews(List<Video> videos, Config config) {
        List<Video> missing = new ArrayList<Video>();
        for (Video v : videos.subList(0, Math.min(10, videos.size()))) {
            if ("0".equals(numericCount(v.views))) missing.add(v);
        }
        if (!missing.isEmpty() && PlayerLookup.tokenContext != null) {
            enrichVideos(missing, config, PlayerLookup.tokenContext);
        }
        return videos;
    }

    /** shortsLockupViewModel, reelItemRenderer and ordinary videos of at most a minute. */
    private static void collectShorts(Object node, List<Video> out) {
        if (out.size() >= 30) return;
        if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.length(); i++) collectShorts(array.opt(i), out);
            return;
        }
        if (!(node instanceof JSONObject)) return;
        JSONObject object = (JSONObject) node;
        Video video = null;
        JSONObject lockup = object.optJSONObject("shortsLockupViewModel");
        JSONObject reel = object.optJSONObject("reelItemRenderer");
        JSONObject plain = object.optJSONObject("videoRenderer");
        if (lockup != null) {
            JSONObject tap = lockup.optJSONObject("onTap");
            tap = tap == null ? null : tap.optJSONObject("innertubeCommand");
            tap = tap == null ? null : tap.optJSONObject("reelWatchEndpoint");
            JSONObject texts = lockup.optJSONObject("overlayMetadata");
            if (tap != null && texts != null) {
                video = new Video();
                video.id = tap.optString("videoId", "");
                JSONObject title = texts.optJSONObject("primaryText");
                JSONObject views = texts.optJSONObject("secondaryText");
                if (title != null) video.title = title.optString("content", "");
                if (views != null) video.views = plainCount(views.optString("content", ""));
                if ("0".equals(video.views)) {
                    java.util.regex.Matcher spoken = java.util.regex.Pattern.compile(
                            "([0-9][0-9.,]*)\\s*(thousand|million|billion)?\\s+views")
                            .matcher(lockup.optString("accessibilityText", ""));
                    if (spoken.find()) {
                        String unit = spoken.group(2);
                        video.views = plainCount(spoken.group(1) + (unit == null ? ""
                                : unit.startsWith("t") ? "K" : unit.startsWith("m") ? "M" : "B"));
                    }
                }
            }
        } else if (reel != null) {
            video = new Video();
            video.id = reel.optString("videoId", "");
            JSONObject title = reel.optJSONObject("headline");
            JSONObject views = reel.optJSONObject("viewCountText");
            if (title != null) video.title = title.optString("simpleText", "");
            if (views != null) video.views = plainCount(views.optString("simpleText", ""));
        } else if (plain != null) {
            Video parsed = parseVideo(plain);
            int seconds = parsed.duration.isEmpty() ? 0 : durationSecondsPublic(parsed.duration);
            if (seconds > 0 && seconds <= SHORTS_MAX_SECONDS) video = parsed;
        }
        if (video != null && isValidVideoId(video.id) && !containsVideo(out, video.id)) out.add(video);
        java.util.Iterator<String> names = object.keys();
        while (names != null && names.hasNext()) collectShorts(object.opt(names.next()), out);
    }

    /** "1.2M views" as "1200000"; "0" when there is no number. */
    private static String plainCount(String text) {
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("([0-9][0-9.,]*)\\s*([KMB]?)").matcher(text);
        if (!m.find()) return "0";
        String unit = m.group(2);
        long scale = "K".equals(unit) ? 1000L : "M".equals(unit) ? 1000000L
                : "B".equals(unit) ? 1000000000L : 1L;
        try {
            return String.valueOf((long) (Double.parseDouble(m.group(1).replace(",", "")) * scale));
        } catch (NumberFormatException e) {
            return "0";
        }
    }

    private static List<Video> recentShorts = new ArrayList<Video>();
    private static long recentShortsAt;

    /** Shorts uploaded this week, then this month (search filters: date, video, under 4 minutes). */
    static List<Video> recentShorts(Config config) {
        return BlockList.filter(recentShortsUnfiltered(config));
    }

    private static synchronized List<Video> recentShortsUnfiltered(Config config) {
        if (!recentShorts.isEmpty() && System.currentTimeMillis() - recentShortsAt < 30 * 60 * 1000L) {
            return recentShorts;
        }
        List<Video> found = new ArrayList<Video>();
        for (String params : new String[]{"EgYIAxABGAE=", "EgYIBBABGAE="}) {
            try {
                JSONObject response = post("search",
                        context(config).put("query", "#shorts").put("params", params), config);
                for (int page = 0; page < 4; page++) {
                    List<Video> videos = new ArrayList<Video>();
                    collectVideoObjects(response, videos, Integer.MAX_VALUE);
                    for (Video v : videos) {
                        int seconds = v.duration.isEmpty() ? 0 : durationSecondsPublic(v.duration);
                        if (seconds > 0 && seconds <= 60 && !containsVideo(found, v.id)) found.add(v);
                    }
                    String next = PlaylistEndpoint.findContinuation(response);
                    if (next.isEmpty() || found.size() >= 80) break;
                    response = post("search", context(config).put("continuation", next), config);
                }
            } catch (Exception e) {
                android.util.Log.w("InnertubeEndpoint", "Recent Shorts unavailable: " + e);
            }
        }
        if (!found.isEmpty()) {
            recentShorts = found;
            recentShortsAt = System.currentTimeMillis();
        }
        return recentShorts;
    }

    /** Adds search results (with continuations) until {@code limit} candidates are known. */
    private static void collectPopular(String query, String params, String gl, int limit,
                                       Config config, List<Video> videos) throws Exception {
        JSONObject payload = context(config).put("query", query).put("params", params);
        payload.getJSONObject("context").getJSONObject("client").put("gl", gl);
        JSONObject response = post("search", payload, config);
        for (int page = 0; page < 3; page++) {
            List<Video> found = new ArrayList<Video>();
            collectVideoObjects(response, found, Integer.MAX_VALUE);
            for (Video video : found) {
                if (isPopularCandidate(video, gl) && !containsVideo(videos, video.id)) videos.add(video);
            }
            String continuation = PlaylistEndpoint.findContinuation(response);
            if (videos.size() >= limit || continuation.isEmpty()) break;
            JSONObject next = context(config).put("continuation", continuation);
            next.getJSONObject("context").getJSONObject("client").put("gl", gl);
            response = post("search", next, config);
        }
    }

    /**
     * Skips live streams, premieres and Shorts, like the old most_popular chart, and videos
     * written in a script nobody in this region reads: the chart of the most viewed videos of a
     * week is a worldwide one, so without this the feed fills up with videos in languages the
     * phone was never set to.
     */
    private static boolean isPopularCandidate(Video video, String region) {
        return isPopularCandidate(video) && fitsRegion(region, video.title);
    }

    /** Scripts of the regions whose own videos are not written in the Latin alphabet. */
    private static final java.util.Map<String, String> REGION_SCRIPTS = regionScripts();

    private static java.util.Map<String, String> regionScripts() {
        java.util.Map<String, String> scripts = new java.util.HashMap<String, String>();
        for (String region : "SA AE EG MA DZ IQ JO KW LB LY OM QA SY TN YE BH PS SD".split(" ")) {
            scripts.put(region, "arabic");
        }
        for (String region : "RU UA BY BG RS MK KZ KG MN".split(" ")) {
            scripts.put(region, "cyrillic");
        }
        for (String region : "JP CN TW HK MO KR SG".split(" ")) scripts.put(region, "cjk");
        for (String region : "IN PK BD LK NP".split(" ")) scripts.put(region, "indic");
        scripts.put("TH", "thai");
        scripts.put("IL", "hebrew");
        scripts.put("GR", "greek");
        scripts.put("CY", "greek");
        return scripts;
    }

    /** Below this share of letters in a foreign script a title still counts as readable. */
    private static final int FOREIGN_LETTERS_PERCENT = 25;

    /**
     * Whether a title can be read in {@code region}: its own script and the Latin alphabet, which
     * titles everywhere borrow from, are allowed; a title mostly in a third script is not.
     */
    static boolean fitsRegion(String region, String title) {
        if (title == null || title.isEmpty()) return true;
        String own = region == null ? "latin"
                : REGION_SCRIPTS.get(region.toUpperCase(Locale.US));
        if (own == null) own = "latin";
        int letters = 0;
        int foreign = 0;
        for (int i = 0; i < title.length(); i++) {
            char letter = title.charAt(i);
            if (!Character.isLetter(letter)) continue;
            letters++;
            String script = scriptOf(letter);
            if (!script.equals(own) && !script.equals("latin")) foreign++;
        }
        // A title of two words says too little to judge; emoji and numbers say nothing at all.
        if (letters < 4) return true;
        return foreign * 100 / letters < FOREIGN_LETTERS_PERCENT;
    }

    /** Which alphabet a letter belongs to; everything not listed counts as Latin. */
    private static String scriptOf(char letter) {
        if (letter >= 0x0600 && letter <= 0x06FF) return "arabic";
        if (letter >= 0x0750 && letter <= 0x077F) return "arabic";
        if (letter >= 0xFB50 && letter <= 0xFDFF) return "arabic";
        if (letter >= 0xFE70 && letter <= 0xFEFF) return "arabic";
        if (letter >= 0x0590 && letter <= 0x05FF) return "hebrew";
        if (letter >= 0x0900 && letter <= 0x0DFF) return "indic";
        if (letter >= 0x0E00 && letter <= 0x0E7F) return "thai";
        if (letter >= 0x0400 && letter <= 0x052F) return "cyrillic";
        if (letter >= 0x0370 && letter <= 0x03FF) return "greek";
        if (letter >= 0x3040 && letter <= 0x30FF) return "cjk";
        if (letter >= 0x3400 && letter <= 0x9FFF) return "cjk";
        if (letter >= 0xAC00 && letter <= 0xD7AF) return "cjk";
        return "latin";
    }

    /** Skips live streams, premieres and Shorts, like the old most_popular chart. */
    private static boolean isPopularCandidate(Video video) {
        if (!isValidVideoId(video.id) || video.duration.isEmpty()) return false;
        String views = video.views.toLowerCase(Locale.US);
        if (views.contains("watching") || views.contains("waiting")) return false;
        int seconds = durationSecondsPublic(video.duration);
        return seconds == 0 || seconds > MAX_SHORTS_SECONDS;
    }

    private static final java.util.Map<String, String[]> MUSIC_CHARTS =
            java.util.Collections.synchronizedMap(new java.util.HashMap<String, String[]>());

    /**
     * Id of a YouTube Music chart playlist for a region, by title prefix ("Top 100 Music Videos"
     * or "Trending 20"); chart pages are cached for a day.
     */
    private static String musicChartPlaylist(String gl, String titlePrefix, Config config)
            throws Exception {
        String[] cached = MUSIC_CHARTS.get(gl + "|" + titlePrefix);
        if (cached != null && System.currentTimeMillis() - Long.parseLong(cached[1])
                < TimeUnit.DAYS.toMillis(1)) {
            return cached[0];
        }
        JSONObject payload = new JSONObject()
                .put("context", new JSONObject().put("client", new JSONObject()
                        .put("clientName", "WEB_REMIX")
                        .put("clientVersion", "1.20260720.01.00")
                        .put("hl", hl(config))
                        .put("gl", gl)))
                .put("browseId", "FEmusic_charts")
                .put("formData", new JSONObject().put("selectedValues", new JSONArray().put(gl)));
        java.util.Map<String, String> headers = new java.util.HashMap<String, String>();
        headers.put("Origin", "https://music.youtube.com");
        headers.put("X-YouTube-Client-Name", "67");
        headers.put("X-YouTube-Client-Version", "1.20260720.01.00");
        JSONObject response = new JSONObject(HttpClient.postJson(
                "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false",
                payload.toString(), DEFAULT_WEB_USER_AGENT, headers, 5000, 8000));
        String now = Long.toString(System.currentTimeMillis());
        for (String prefix : new String[]{"Top 100 Music Videos", "Trending 20"}) {
            MUSIC_CHARTS.put(gl + "|" + prefix, new String[]{findChartPlaylist(response, prefix), now});
        }
        return MUSIC_CHARTS.get(gl + "|" + titlePrefix)[0];
    }

    private static String findChartPlaylist(Object node, String titlePrefix) {
        if (node instanceof JSONObject) {
            JSONObject object = (JSONObject) node;
            JSONObject item = object.optJSONObject("musicTwoRowItemRenderer");
            if (item != null && runs(item.optJSONObject("title")).startsWith(titlePrefix)) {
                String browseId = findFirst(item.optJSONObject("navigationEndpoint"), "browseId");
                if (browseId.startsWith("VL")) return browseId.substring(2);
            }
            java.util.Iterator<String> names = object.keys();
            if (names != null) for (int i = 0; names.hasNext(); i++) {
                String found = findChartPlaylist(object.opt(names.next()), titlePrefix);
                if (!found.isEmpty()) return found;
            }
        } else if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.length(); i++) {
                String found = findChartPlaylist(array.opt(i), titlePrefix);
                if (!found.isEmpty()) return found;
            }
        }
        return "";
    }

    static String fetchLiveEventsFeed(int resultLimit, Config config, String baseUrl)
            throws Exception {
        JSONObject payload = context(config)
                .put("query", "live")
                .put("params", "EgJAAQ==");
        JSONObject response = post("search", payload, config);
        List<Video> videos = collectVideos(response, resultLimit);
        videos = completeFeedVideos(videos);
        String feedId = baseUrl + "/feeds/api/charts/live/events/live_now";
        return buildFeed(videos, "Live now", feedId, baseUrl);
    }

    private static final long SEARCH_MAX_AGE_MS = 30L * 60 * 1000;

    /** Search results loaded so far for a query, so later pages continue from the stored token. */
    /** A playlist among the search results. */
    static final class SearchPlaylist {
        String id = "";
        String title = "";
        String author = "";
        String authorId = "";
        /** Number of videos as YouTube wrote it, empty when the card does not say. */
        String count = "";
        String firstVideoId = "";
        String thumbnail = "";
    }

    /** A channel among the search results. */
    static final class SearchChannel {
        String id = "";
        String name = "";
        String handle = "";
        String subscribers = "";
        String avatar = "";
    }

    private static final class LoadedSearch {
        final List<Video> videos = new ArrayList<Video>();
        final List<SearchPlaylist> playlists = new ArrayList<SearchPlaylist>();
        final List<SearchChannel> channels = new ArrayList<SearchChannel>();
        String continuation = "";
        long estimatedResults;
        long loadedAt;
    }

    private static final java.util.Map<String, LoadedSearch> SEARCHES =
            new java.util.LinkedHashMap<String, LoadedSearch>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, LoadedSearch> eldest) {
                    return size() > MemoryBudget.entries(16);
                }
            };

    private String searchFeed(String query, int startIndex, int limit,
                              NanoHTTPD.IHTTPSession session, Config config, Context context,
                              boolean[] complete) throws Exception {
        SearchPage page = searchPage(query, startIndex, limit, config, context);
        List<Video> videos = page.videos;
        int count = videos.size();
        complete[0] = enrichVideos(videos, config, context);
        String baseUrl = "http://" + requestHost(session);
        String feedUrl = baseUrl + "/feeds/api/videos?q=" + URLEncoder.encode(query, "UTF-8");
        String nextLink = page.hasMore ? feedUrl + "&start-index=" + (startIndex + count)
                + "&max-results=" + limit : "";
        return buildFeed(videos, "Search results: " + query, feedUrl, baseUrl, startIndex,
                nextLink, "", (int) page.total, false);
    }

    /** One page of search results (videos only), without the extra metadata lookups. */
    static final class SearchPage {
        List<Video> videos;
        /** Channels and playlists YouTube mixed into the results; only on the first page. */
        List<SearchChannel> channels = new ArrayList<SearchChannel>();
        List<SearchPlaylist> playlists = new ArrayList<SearchPlaylist>();
        boolean hasMore;
        long total;
    }

    /**
     * Results {@code startIndex} (1-based) to {@code startIndex + limit - 1} of a search. Pages
     * already loaded are reused and the following page is prefetched in the background.
     */
    /** Videos of a search, without the paging and cache of {@link #searchPageUnfiltered}. */
    static List<Video> searchRaw(String query, int count, Config config) throws Exception {
        LoadedSearch loaded = new LoadedSearch();
        loadSearchPages(query, loaded, count, config);
        List<Video> out = new ArrayList<Video>();
        for (int i = 0; i < loaded.videos.size() && i < count; i++) out.add(loaded.videos.get(i).copy());
        return out;
    }

    static SearchPage searchPage(String query, int startIndex, int limit, Config config,
                                 Context context) throws Exception {
        // Started now, so the dated search runs alongside the ordinary one.
        if (DateFilter.active()) DateFilter.lookAhead(query, startIndex + limit, config);
        SearchPage found = searchPageUnfiltered(query, startIndex, limit, config, context);
        SearchPage page = new SearchPage();
        if (DateFilter.active()) {
            // Settings > Date filter: results from around the cutoff date, not just the old ones
            // among today's results.
            // One more than this page needs, so there is a next page while more can be found.
            List<Video> pool = DateFilter.around(query, startIndex + limit, config);
            int from = Math.min(Math.max(0, startIndex - 1), pool.size());
            int to = Math.min(pool.size(), from + limit);
            List<Video> slice = new ArrayList<Video>();
            for (int i = from; i < to; i++) slice.add(pool.get(i).copy());
            page.videos = BlockList.filter(slice);
            found.hasMore = to > from && (to < pool.size() || DateFilter.canLookFurther(query));
            found.total = found.hasMore ? Math.max(pool.size(), to + limit) : pool.size();
        } else {
            page.videos = BlockList.filter(found.videos);
        }
        for (SearchChannel channel : found.channels) {
            if (BlockList.channelBlocked(channel.id, channel.name)) continue;
            if (DateFilter.channelTooNew(channel.id, config)) continue;
            if (CountryFilter.channelHidden(channel.id, config)) continue;
            page.channels.add(channel);
        }
        page.playlists = found.playlists;
        page.hasMore = found.hasMore;
        page.total = found.total;
        return page;
    }

    private static SearchPage searchPageUnfiltered(String query, int startIndex, int limit, Config config,
                                 Context context) throws Exception {
        int endIndex = startIndex + limit - 1;
        LoadedSearch loaded;
        synchronized (SEARCHES) {
            loaded = SEARCHES.get(query);
            if (loaded == null || (loaded.loadedAt != 0
                    && System.currentTimeMillis() - loaded.loadedAt > SEARCH_MAX_AGE_MS)) {
                loaded = new LoadedSearch();
                SEARCHES.put(query, loaded);
            }
        }
        // Waits for a prefetch of the same query that is still running.
        synchronized (loaded) {
            loadSearchPages(query, loaded, endIndex, config);
        }
        if (!loaded.continuation.isEmpty()) {
            PREFETCH.execute(new SearchPrefetch(query, loaded, endIndex, limit, config, context));
        }

        int offset;
        int count;
        List<Video> videos;
        boolean hasContinuation;
        int loadedCount;
        synchronized (loaded) {
            offset = Math.min(startIndex - 1, loaded.videos.size());
            count = Math.min(limit, loaded.videos.size() - offset);
            videos = new ArrayList<Video>(count);
            for (int i = offset; i < offset + count; i++) videos.add(loaded.videos.get(i).copy());
            hasContinuation = !loaded.continuation.isEmpty();
            loadedCount = loaded.videos.size();
        }
        SearchPage page = new SearchPage();
        page.videos = videos;
        // The cards YouTube puts between the first results; later pages are videos only.
        if (startIndex <= 1) {
            synchronized (loaded) {
                page.channels = new ArrayList<SearchChannel>(loaded.channels);
                page.playlists = new ArrayList<SearchPlaylist>(loaded.playlists);
            }
        }
        page.hasMore = count > 0 && (hasContinuation || loadedCount > offset + count);
        long known = loadedCount + (hasContinuation ? limit : 0);
        page.total = !hasContinuation ? loadedCount
                : Math.max(known, Math.min(loaded.estimatedResults, 1000));
        return page;
    }

    /** Loads result pages until {@code endIndex} results are known. Caller holds the lock. */
    private static void loadSearchPages(String query, LoadedSearch loaded, int endIndex,
                                        Config config) throws Exception {
        if (loaded.loadedAt == 0) {
            // "query\u0001params": a filtered search.
            int split = query.indexOf('\u0001');
            JSONObject request = InnertubeEndpoint.context(config)
                    .put("query", split < 0 ? query : query.substring(0, split));
            if (split >= 0) request.put("params", query.substring(split + 1));
            JSONObject response = post("search", request, config);
            loaded.estimatedResults = parseLong(response.optString("estimatedResults", ""));
            addSearchPage(response, loaded);
            loaded.loadedAt = System.currentTimeMillis();
        }
        // About 20 results per page; follow continuations until the requested page is covered.
        for (int page = 0; page < 10 && loaded.videos.size() < endIndex
                && !loaded.continuation.isEmpty(); page++) {
            JSONObject next = post("search", InnertubeEndpoint.context(config)
                    .put("continuation", loaded.continuation), config);
            int before = loaded.videos.size();
            addSearchPage(next, loaded);
            if (loaded.videos.size() == before) loaded.continuation = "";
        }
    }

    private static final ExecutorService PREFETCH = Executors.newSingleThreadExecutor(
            new java.util.concurrent.ThreadFactory() {
                @Override
                public Thread newThread(Runnable task) {
                    Thread thread = new Thread(task, "search-prefetch");
                    thread.setDaemon(true);
                    thread.setPriority(Thread.MIN_PRIORITY);
                    return thread;
                }
            });

    /**
     * YouTube takes one to three seconds to answer a continuation, so the next page and its
     * metadata are loaded while the current page is shown; scrolling to it is then fast.
     */
    private static final class SearchPrefetch implements Runnable {
        private final String query;
        private final LoadedSearch loaded;
        private final int shownEnd;
        private final int limit;
        private final Config config;
        private final Context context;

        SearchPrefetch(String query, LoadedSearch loaded, int shownEnd, int limit, Config config,
                       Context context) {
            this.query = query;
            this.loaded = loaded;
            this.shownEnd = shownEnd;
            this.limit = limit;
            this.config = config;
            this.context = context;
        }

        @Override
        public void run() {
            List<Video> next = new ArrayList<Video>();
            synchronized (loaded) {
                try {
                    loadSearchPages(query, loaded, shownEnd + limit, config);
                } catch (Exception e) {
                    android.util.Log.w("InnertubeEndpoint", "Search prefetch failed: " + e);
                }
                for (int i = shownEnd; i < loaded.videos.size() && i < shownEnd + limit; i++) {
                    next.add(loaded.videos.get(i).copy());
                }
            }
            // Warm the metadata caches only; nothing waits for these lookups.
            for (Video video : next) {
                if (!isValidVideoId(video.id)) continue;
                ENRICH_POOL.submit(new MetadataTask(video, config, context));
                if (config.getYouTubeApiKey().isEmpty()) ENRICH_POOL.submit(new LikesTask(video, context, config.getBool("ryd_enabled", false)));
            }
        }
    }

    private static void addSearchPage(JSONObject page, LoadedSearch loaded) {
        List<Video> found = new ArrayList<Video>(loaded.videos);
        collectVideoObjects(page, found, Integer.MAX_VALUE);
        for (int i = loaded.videos.size(); i < found.size(); i++) loaded.videos.add(found.get(i));
        // Only the first answer is searched for channel and playlist cards: they are shown with
        // the first page of results, and walking every later answer for them would be wasted.
        if (loaded.loadedAt == 0) collectSearchCards(page, loaded);
        loaded.continuation = PlaylistEndpoint.findContinuation(page);
    }

    /**
     * The channel and playlist cards of a search answer. YouTube sends channels as
     * channelRenderer and playlists either as playlistRenderer or, since the move to view
     * models, as a lockupViewModel of type LOCKUP_CONTENT_TYPE_PLAYLIST.
     */
    private static void collectSearchCards(Object node, LoadedSearch loaded) {
        if (node instanceof JSONObject) {
            JSONObject object = (JSONObject) node;
            java.util.Iterator<String> names = object.keys();
            if (names == null) return;
            for (int i = 0; names.hasNext(); i++) {
                String key = names.next();
                Object value = object.opt(key);
                if (value instanceof JSONObject) {
                    JSONObject renderer = (JSONObject) value;
                    if ("channelRenderer".equals(key) || "gridChannelRenderer".equals(key)) {
                        addSearchChannel(renderer, loaded);
                        continue;
                    }
                    if ("playlistRenderer".equals(key) || "gridPlaylistRenderer".equals(key)
                            || "radioRenderer".equals(key)) {
                        addSearchPlaylist(parsePlaylistRenderer(renderer), loaded);
                        continue;
                    }
                    if ("lockupViewModel".equals(key)
                            && "LOCKUP_CONTENT_TYPE_PLAYLIST".equals(renderer.optString("contentType", ""))) {
                        addSearchPlaylist(parseLockupPlaylist(renderer), loaded);
                        continue;
                    }
                }
                collectSearchCards(value, loaded);
            }
        } else if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.length(); i++) collectSearchCards(array.opt(i), loaded);
        }
    }

    private static void addSearchChannel(JSONObject renderer, LoadedSearch loaded) {
        SearchChannel channel = new SearchChannel();
        channel.id = renderer.optString("channelId", "");
        if (channel.id.isEmpty()) channel.id = findFirst(renderer, "browseId");
        if (!channel.id.matches("UC[A-Za-z0-9_-]{22}")) return;
        for (SearchChannel known : loaded.channels) {
            if (known.id.equals(channel.id)) return;
        }
        channel.name = text(renderer.optJSONObject("title"));
        if (channel.name.isEmpty()) channel.name = runs(renderer.optJSONObject("title"));
        // YouTube fills these cards by position: the handle and the subscriber count swap places,
        // so each value is sorted by what it contains.
        for (String key : new String[]{"subscriberCountText", "videoCountText", "shortBylineText"}) {
            String value = text(renderer.optJSONObject(key)).trim();
            if (value.isEmpty()) value = runs(renderer.optJSONObject(key)).trim();
            if (value.isEmpty()) continue;
            if (value.startsWith("@")) {
                if (channel.handle.isEmpty()) channel.handle = value;
            } else if (value.toLowerCase(Locale.US).contains("subscriber")) {
                if (channel.subscribers.isEmpty()) channel.subscribers = value;
            }
        }
        channel.avatar = absoluteUrl(thumbnail(renderer));
        if (channel.name.isEmpty()) return;
        loaded.channels.add(channel);
    }

    private static void addSearchPlaylist(SearchPlaylist playlist, LoadedSearch loaded) {
        if (playlist == null || playlist.id.isEmpty() || playlist.title.isEmpty()) return;
        // A mix (RD...) is not a playlist: asking YouTube to browse it answers with an alert and
        // no videos, so such a card would lead nowhere.
        if (playlist.id.startsWith("RD")) return;
        for (SearchPlaylist known : loaded.playlists) {
            if (known.id.equals(playlist.id)) return;
        }
        loaded.playlists.add(playlist);
    }

    private static SearchPlaylist parsePlaylistRenderer(JSONObject renderer) {
        SearchPlaylist playlist = new SearchPlaylist();
        playlist.id = renderer.optString("playlistId", "");
        playlist.title = text(renderer.optJSONObject("title"));
        if (playlist.title.isEmpty()) playlist.title = runs(renderer.optJSONObject("title"));
        playlist.author = runs(renderer.optJSONObject("shortBylineText"));
        if (playlist.author.isEmpty()) playlist.author = runs(renderer.optJSONObject("longBylineText"));
        playlist.authorId = findFirst(renderer.optJSONObject("shortBylineText"), "browseId");
        playlist.count = numericCount(text(renderer.optJSONObject("videoCountText")));
        if (playlist.count.isEmpty()) playlist.count = renderer.optString("videoCount", "");
        playlist.thumbnail = absoluteUrl(thumbnail(renderer));
        playlist.firstVideoId = findFirst(renderer.opt("navigationEndpoint"), "videoId");
        return playlist;
    }

    private static SearchPlaylist parseLockupPlaylist(JSONObject renderer) {
        SearchPlaylist playlist = new SearchPlaylist();
        playlist.id = renderer.optString("contentId", "");
        JSONObject metadata = renderer.optJSONObject("metadata");
        JSONObject lockupMetadata = metadata == null
                ? null : metadata.optJSONObject("lockupMetadataViewModel");
        JSONObject titleModel = lockupMetadata == null ? null : lockupMetadata.optJSONObject("title");
        playlist.title = titleModel == null ? "" : titleModel.optString("content", "");
        JSONObject contentMetadata = lockupMetadata == null
                ? null : lockupMetadata.optJSONObject("metadata");
        JSONObject metadataView = contentMetadata == null
                ? null : contentMetadata.optJSONObject("contentMetadataViewModel");
        JSONArray rows = metadataView == null ? null : metadataView.optJSONArray("metadataRows");
        if (rows != null) {
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                JSONArray parts = row == null ? null : row.optJSONArray("metadataParts");
                if (parts == null) continue;
                for (int j = 0; j < parts.length(); j++) {
                    JSONObject part = parts.optJSONObject(j);
                    JSONObject textModel = part == null ? null : part.optJSONObject("text");
                    if (textModel == null) continue;
                    String value = textModel.optString("content", "");
                    if (value.isEmpty()) continue;
                    String linkedChannel = findFirst(textModel.opt("commandRuns"), "browseId");
                    if (playlist.author.isEmpty() && linkedChannel.startsWith("UC")) {
                        playlist.author = value;
                        playlist.authorId = linkedChannel;
                    } else if (playlist.author.isEmpty() && !value.equalsIgnoreCase("Playlist")
                            && !value.equalsIgnoreCase("Mix")) {
                        playlist.author = value;
                    }
                }
            }
        }
        playlist.firstVideoId = findFirst(renderer.opt("rendererContext"), "videoId");
        if (playlist.firstVideoId.isEmpty()) playlist.firstVideoId = findFirst(renderer, "videoId");
        JSONObject contentImage = renderer.optJSONObject("contentImage");
        JSONObject collection = contentImage == null
                ? null : contentImage.optJSONObject("collectionThumbnailViewModel");
        JSONObject primary = collection == null ? null : collection.optJSONObject("primaryThumbnail");
        JSONObject thumbnailModel = primary == null
                ? null : primary.optJSONObject("thumbnailViewModel");
        if (thumbnailModel == null && contentImage != null) {
            thumbnailModel = contentImage.optJSONObject("thumbnailViewModel");
        }
        JSONObject image = thumbnailModel == null ? null : thumbnailModel.optJSONObject("image");
        JSONArray sources = image == null ? null : image.optJSONArray("sources");
        if (sources != null && sources.length() > 0) {
            JSONObject last = sources.optJSONObject(sources.length() - 1);
            if (last != null) playlist.thumbnail = absoluteUrl(last.optString("url", ""));
        }
        playlist.count = lockupBadgeCount(thumbnailModel);
        return playlist;
    }

    /** "186 videos" from the badge over a playlist card, as the number alone. */
    private static String lockupBadgeCount(JSONObject thumbnailModel) {
        JSONArray overlays = thumbnailModel == null ? null : thumbnailModel.optJSONArray("overlays");
        if (overlays == null) return "";
        for (int i = 0; i < overlays.length(); i++) {
            JSONObject overlay = overlays.optJSONObject(i);
            JSONObject badgeModel = overlay == null
                    ? null : overlay.optJSONObject("thumbnailOverlayBadgeViewModel");
            JSONArray badges = badgeModel == null ? null : badgeModel.optJSONArray("thumbnailBadges");
            if (badges == null) continue;
            for (int j = 0; j < badges.length(); j++) {
                JSONObject badge = badges.optJSONObject(j);
                JSONObject view = badge == null ? null : badge.optJSONObject("thumbnailBadgeViewModel");
                String text = view == null ? "" : view.optString("text", "");
                if (text.toLowerCase(Locale.US).contains("video")) {
                    String count = numericCount(text);
                    if (!count.isEmpty() && !"0".equals(count)) return count;
                }
            }
        }
        return "";
    }

    private static long parseLong(String value) {
        try {
            return Long.parseLong(value.trim());
        } catch (Exception ignored) {
            return 0;
        }
    }

    private static int parseStartIndex(String value) {
        try {
            int start = Integer.parseInt(value.trim());
            return start < 1 ? 1 : Math.min(start, 1000);
        } catch (Exception ignored) {
            return 1;
        }
    }

    private String relatedFeed(String videoId, NanoHTTPD.IHTTPSession session,
                               Config config, Context context) throws Exception {
        JSONObject payload = InnertubeEndpoint.context(config)
                .put("videoId", videoId)
                .put("autonavState", "STATE_OFF")
                .put("captionsRequested", false)
                .put("contentCheckOk", true)
                .put("playbackContext", new JSONObject()
                        .put("vis", 0)
                        .put("lactMilliseconds", "1"))
                .put("racyCheckOk", true);
        JSONObject client = payload.getJSONObject("context").getJSONObject("client");
        client.put("clientScreen", "WATCH")
                .put("originalUrl", "https://www.youtube.com/watch?v=" + videoId);
        JSONObject response = post("next", payload, config);
        List<Video> candidates = collectVideos(response, 50);
        List<Video> videos = new ArrayList<Video>();
        for (Video candidate : candidates) {
            if (!videoId.equals(candidate.id)) videos.add(candidate);
        }
        if (videos.size() > 12) videos = new ArrayList<Video>(videos.subList(0, 12));
        if (DateFilter.active()) {
            JSONObject primary = firstObject(response, "videoPrimaryInfoRenderer");
            JSONObject owner = firstObject(response, "videoOwnerRenderer");
            videos = DateFilter.related(videoId, primary == null ? "" : runs(primary.optJSONObject("title")),
                    owner == null ? "" : runs(owner.optJSONObject("title")), 0, 20, config).videos;
        }
        enrichVideos(videos, config, context);
        String baseUrl = "http://" + requestHost(session);
        return buildFeed(videos, "Related videos",
            baseUrl + "/feeds/api/videos/" + videoId + "/related", baseUrl);
    }

    /** What the watch page shows: the video, its channel and the related videos. */
    static final class WatchPage {
        final Video video = new Video();
        String ownerAvatar = "";
        String subscribers = "";
        /** YouTube's own date label, for example "Oct 3, 2024". */
        String dateText = "";
        /** The signed-in account's rating of the video: LIKE, DISLIKE or INDIFFERENT ("" signed out). */
        String likeStatus = "";
        /** The comment count as YouTube writes it (\"1.2K\"); empty when the answer has none. */
        String commentCount = "";
        final List<Video> related = new ArrayList<Video>();
    }

    /**
     * Loads the watch page of a video: /next gives the channel (with its avatar) and the related
     * videos, while the description, exact counts and likes come from the cached metadata
     * lookups, which run in parallel.
     */
    static WatchPage watchPage(String videoId, int relatedLimit, Config config, Context context)
            throws Exception {
        WatchPage page = watchPageUnfiltered(videoId, relatedLimit, config, context);
        List<Video> kept = DateFilter.active()
                ? DateFilter.related(videoId, page.video.title, page.video.channel, 0,
                        Math.min(relatedLimit, DateFilter.BATCH), config).videos
                : BlockList.filter(page.related);
        if (kept != page.related) {
            page.related.clear();
            page.related.addAll(kept);
        }
        return page;
    }

    private static WatchPage watchPageUnfiltered(String videoId, int relatedLimit, Config config, Context context)
            throws Exception {
        WatchPage page = new WatchPage();
        page.video.id = videoId;
        Future<Runnable> metadata = ENRICH_POOL.submit(new MetadataTask(page.video, config, context));
        Future<Runnable> likes = config.getYouTubeApiKey().isEmpty()
                ? ENRICH_POOL.submit(new LikesTask(page.video, context, config.getBool("ryd_enabled", false))) : null;

        JSONObject response = post("next", watchNextPayload(videoId, config), config);

        JSONObject primary = firstObject(response, "videoPrimaryInfoRenderer");
        if (primary != null) {
            page.video.title = runs(primary.optJSONObject("title"));
            JSONObject viewCount = primary.optJSONObject("viewCount");
            JSONObject viewRenderer = viewCount == null
                    ? null : viewCount.optJSONObject("videoViewCountRenderer");
            if (viewRenderer != null) {
                String views = runs(viewRenderer.optJSONObject("viewCount"));
                if (!views.isEmpty()) page.video.views = numericCount(views);
            }
            page.dateText = runs(primary.optJSONObject("dateText"));
        }
        if (YouTubeAuth.signedIn()) page.likeStatus = findFirst(response, "likeStatus");
        JSONObject commentsEntry = firstObject(response, "commentsEntryPointHeaderRenderer");
        if (commentsEntry != null) {
            page.commentCount = runs(commentsEntry.optJSONObject("commentCount"));
            if (!page.commentCount.isEmpty()) {
                synchronized (PAGE_COMMENT_COUNT) { PAGE_COMMENT_COUNT.put(videoId, page.commentCount); }
            }
        }
        JSONObject owner = firstObject(response, "videoOwnerRenderer");
        if (owner != null) {
            page.video.channel = runs(owner.optJSONObject("title"));
            page.video.channelId = findFirst(owner.optJSONObject("navigationEndpoint"), "browseId");
            page.ownerAvatar = absoluteUrl(thumbnail(owner));
            page.subscribers = runs(owner.optJSONObject("subscriberCountText"));
        }
        // The list next to the player, found once: walking the whole answer again for the
        // continuation token would cost as much as collecting the videos did.
        JSONObject secondary = firstObject(response, "secondaryResults");
        for (Video candidate : collectVideos(secondary != null ? secondary : response, relatedLimit + 1)) {
            if (!videoId.equals(candidate.id) && page.related.size() < relatedLimit) {
                page.related.add(candidate);
            }
        }
        // The same answer holds the token for the videos after them, so a later page costs one
        // request instead of two.
        rememberRelated(videoId, secondary, page.related);

        // Applied here, on the request thread; a lookup that is too slow keeps filling the cache.
        try {
            metadata.get(4, TimeUnit.SECONDS).run();
        } catch (Exception e) {
            android.util.Log.w("InnertubeEndpoint", "Watch metadata unavailable for " + videoId + ": " + e);
        }
        if (likes != null) {
            try {
                likes.get(2, TimeUnit.SECONDS).run();
            } catch (Exception e) {
                android.util.Log.w("InnertubeEndpoint", "Likes unavailable for " + videoId + ": " + e);
            }
        }
        if (page.video.thumbnail.isEmpty()) {
            page.video.thumbnail = "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg";
        }
        return page;
    }

    private static JSONObject watchNextPayload(String videoId, Config config) throws Exception {
        JSONObject payload = InnertubeEndpoint.context(config)
                .put("videoId", videoId)
                .put("autonavState", "STATE_OFF")
                .put("captionsRequested", false)
                .put("contentCheckOk", true)
                .put("racyCheckOk", true);
        payload.getJSONObject("context").getJSONObject("client")
                .put("clientScreen", "WATCH")
                .put("originalUrl", "https://www.youtube.com/watch?v=" + videoId);
        return payload;
    }

    // ------------------------------------------------------------------ related videos, by page

    private static final long RELATED_MAX_AGE_MS = 15L * 60 * 1000;

    private static final class LoadedRelated {
        final List<Video> videos = new ArrayList<Video>();
        String continuation = "";
        long loadedAt;
    }

    private static final java.util.Map<String, LoadedRelated> RELATED =
            new java.util.LinkedHashMap<String, LoadedRelated>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, LoadedRelated> eldest) {
                    return size() > MemoryBudget.entries(16);
                }
            };

    static final class RelatedPage {
        List<Video> videos = new ArrayList<Video>();
        boolean hasMore;
    }

    private static LoadedRelated relatedEntry(String videoId) {
        synchronized (RELATED) {
            LoadedRelated loaded = RELATED.get(videoId);
            if (loaded == null || System.currentTimeMillis() - loaded.loadedAt > RELATED_MAX_AGE_MS) {
                loaded = new LoadedRelated();
                RELATED.put(videoId, loaded);
            }
            return loaded;
        }
    }

    /**
     * Keeps the related videos of a watch page, with YouTube's token for the ones after them.
     * The token is looked for in the list next to the player only, so the continuation of the
     * comments is not mistaken for it.
     */
    private static void rememberRelated(String videoId, JSONObject secondaryResults, List<Video> related) {
        if (secondaryResults == null) return;
        rememberRelatedChips(videoId, secondaryResults);
        LoadedRelated loaded = relatedEntry(videoId);
        synchronized (loaded) {
            if (loaded.loadedAt != 0) return;
            for (Video video : related) loaded.videos.add(video.copy());
            loaded.continuation = PlaylistEndpoint.findContinuation(secondaryResults);
            loaded.loadedAt = System.currentTimeMillis();
        }
    }

    /**
     * Related videos {@code offset} and after, following YouTube's continuations when the page
     * reaches past what is loaded. Used for the endless list under a video.
     */
    static RelatedPage relatedPage(String videoId, int offset, int limit, Config config)
            throws Exception {
        if (DateFilter.active()) return DateFilter.related(videoId, "", "", offset,
                Math.min(limit, DateFilter.BATCH), config);
        RelatedPage page = relatedPageUnfiltered(videoId, offset, limit, config);
        page.videos = BlockList.filter(page.videos);
        return page;
    }

    /** YouTube's own related list, unfiltered, for the date filter to pick from. */
    static RelatedPage relatedRaw(String videoId, int offset, int limit, Config config) throws Exception {
        return relatedPageUnfiltered(videoId, offset, limit, config);
    }

    private static RelatedPage relatedPageUnfiltered(String videoId, int offset, int limit, Config config)
            throws Exception {
        LoadedRelated loaded = relatedEntry(videoId);
        RelatedPage page = new RelatedPage();
        synchronized (loaded) {
            if (loaded.loadedAt == 0) {
                JSONObject response = post("next", watchNextPayload(videoId, config), config);
                JSONObject secondary = firstObject(response, "secondaryResults");
                JSONObject list = secondary != null ? secondary : response;
                rememberRelatedChips(videoId, list);
                for (Video candidate : collectVideos(list, limit + offset + 1)) {
                    if (!videoId.equals(candidate.id)) loaded.videos.add(candidate);
                }
                loaded.continuation = PlaylistEndpoint.findContinuation(list);
                loaded.loadedAt = System.currentTimeMillis();
            }
            for (int request = 0; request < 5 && loaded.videos.size() < offset + limit
                    && !loaded.continuation.isEmpty(); request++) {
                JSONObject next = post("next", InnertubeEndpoint.context(config)
                        .put("continuation", loaded.continuation), config);
                int before = loaded.videos.size();
                for (Video candidate : collectVideos(next, offset + limit + 1)) {
                    if (!videoId.equals(candidate.id) && !containsVideo(loaded.videos, candidate.id)) {
                        loaded.videos.add(candidate);
                    }
                }
                loaded.continuation = PlaylistEndpoint.findContinuation(next);
                if (loaded.videos.size() == before) loaded.continuation = "";
            }
            int start = Math.min(offset, loaded.videos.size());
            int count = Math.min(limit, loaded.videos.size() - start);
            for (int i = start; i < start + count; i++) page.videos.add(loaded.videos.get(i).copy());
            page.hasMore = count > 0
                    && (!loaded.continuation.isEmpty() || loaded.videos.size() > start + count);
        }
        return page;
    }

    private static JSONObject firstObject(Object node, String key) {
        List<JSONObject> found = new ArrayList<JSONObject>(1);
        collectObjects(node, key, found, 1);
        return found.isEmpty() ? null : found.get(0);
    }

    /** Image URLs on YouTube pages are often protocol-relative ("//yt3.ggpht.com/..."). */
    static String absoluteUrl(String url) {
        if (url == null) return "";
        return url.startsWith("//") ? "https:" + url : url;
    }

    /** One comment as the feeds and the protobuf answers need it. */
    static final class Comment {
        String id = "";
        String author = "";
        String authorId = "";
        String avatar = "";
        String text = "";
        /** The time as an Atom date, which the feeds print and the apps turn into "3 days ago". */
        String published = "";
        /** YouTube marked the time "(edited)". */
        boolean edited;
        /** The time came from a real date or an "N years ago" label, not from a missing one. */
        boolean dateKnown;
        /** The like count as YouTube wrote it ("1.2K"), empty when none. */
        String likeCount = "";
        /** The number of replies as YouTube wrote it, empty when none. */
        String replyCount = "";
        /** youtube.com's performCommentActionEndpoint tokens of the comment's toolbar. */
        String likeAction = "";
        String unlikeAction = "";
        String dislikeAction = "";
        String undislikeAction = "";
        /** "LIKE", "DISLIKE" or "INDIFFERENT", for the signed-in account. */
        String voteStatus = "";
        /** The like count with the account's like in it ("likeCountLiked"). */
        String likeCountLiked = "";
        /** The video's creator hearted the comment, and the creator's picture for the badge. */
        boolean hearted;
        String creatorAvatar = "";
        /** All size variants from commentSurfaceEntityPayload.imageAttachmentViewModel. */
        final List<CommentImageSource> imageSources = new ArrayList<CommentImageSource>();
        /** YouTube's imageFormatHint, often the only reliable way to recognise a GIF. */
        String imageFormatHint = "";
        /** Best available display name; YouTube often omits the original filename entirely. */
        String imageFileName = "";
        /** Set from the proxy's setting for each response, not when the comment is cached. */
        boolean renderMedia;
    }

    static final class CommentImageSource {
        String url = "";
        int width;
        int height;
    }

    /**
     * Adds the toolbar of each comment entity: today's answers keep the like/dislike tokens in
     * engagementToolbarSurfaceEntityPayload and the like state in
     * engagementToolbarStateEntityPayload, both found through the commentViewModel's keys.
     */
    private static void attachToolbars(JSONObject response, List<JSONObject> threads) {
        try {
            java.util.Map<String, JSONObject> entities = new java.util.HashMap<String, JSONObject>();
            JSONObject updates = response.optJSONObject("frameworkUpdates");
            JSONObject batch = updates == null ? null : updates.optJSONObject("entityBatchUpdate");
            JSONArray mutations = batch == null ? null : batch.optJSONArray("mutations");
            for (int i = 0; mutations != null && i < mutations.length(); i++) {
                JSONObject mutation = mutations.optJSONObject(i);
                JSONObject payload = mutation == null ? null : mutation.optJSONObject("payload");
                if (payload == null) continue;
                entities.put(mutation.optString("entityKey", ""), payload);
            }
            if (entities.isEmpty()) return;
            List<JSONObject> views = new ArrayList<JSONObject>();
            // The reply panel can contain many pages. Do not stop joining image mutations at
            // the old 500-view-model ceiling; keep the join limit above the reply loader guard.
            collectObjects(response, "commentViewModel", views, 5000);
            java.util.Map<String, JSONObject> byId = new java.util.HashMap<String, JSONObject>();
            for (JSONObject view : views) {
                JSONObject model = view.optJSONObject("commentViewModel");
                if (model == null) model = view;
                String id = model.optString("commentId", "");
                if (!id.isEmpty()) byId.put(id, model);
            }
            for (JSONObject thread : threads) {
                JSONObject model = byId.get(thread.optString("commentId", ""));
                if (model == null) continue;
                JSONObject surface = entities.get(model.optString("toolbarSurfaceKey", ""));
                surface = surface == null ? null : surface.optJSONObject("engagementToolbarSurfaceEntityPayload");
                if (surface != null) {
                    thread.put("likeAction", commandAction(surface, "likeCommand"));
                    thread.put("unlikeAction", commandAction(surface, "unlikeCommand"));
                    thread.put("dislikeAction", commandAction(surface, "dislikeCommand"));
                    thread.put("undislikeAction", commandAction(surface, "undislikeCommand"));
                }
                JSONObject state = entities.get(model.optString("toolbarStateKey", ""));
                state = state == null ? null : state.optJSONObject("engagementToolbarStateEntityPayload");
                if (state != null) {
                    String like = state.optString("likeState", "");
                    thread.put("voteStatus", like.endsWith("_LIKED") ? "LIKE"
                            : like.endsWith("_DISLIKED") ? "DISLIKE" : "INDIFFERENT");
                    String heart = state.optString("heartState", "");
                    thread.put("hearted", heart.endsWith("_HEARTED") && !heart.endsWith("_UNHEARTED"));
                }

                // Image attachments are not part of commentEntityPayload. They live in a
                // separate commentSurfaceEntityPayload, referenced by commentSurfaceKey.
                // Losing this join leaves the 15.33.34 comment renderer without its image union,
                // so it can neither draw the preview nor launch its own ImageViewerActivity.
                JSONObject surfacePayload = entities.get(model.optString("commentSurfaceKey", ""));
                JSONObject surfaceEntity = surfacePayload == null ? null
                        : surfacePayload.optJSONObject("commentSurfaceEntityPayload");
                JSONObject attachmentViewModel = surfaceEntity == null ? null
                        : surfaceEntity.optJSONObject("imageAttachmentViewModel");
                JSONObject attachment = attachmentViewModel == null ? null
                        : attachmentViewModel.optJSONObject("commentImageAttachmentViewModel");
                if (attachment == null && attachmentViewModel != null
                        && attachmentViewModel.optJSONObject("image") != null) {
                    attachment = attachmentViewModel;
                }
                if (attachment != null) thread.put("imageAttachment", attachment);
            }
        } catch (JSONException e) {
            // The comments stay without their toolbar.
        }
    }

    private static String commandAction(JSONObject surface, String name) {
        JSONObject command = surface.optJSONObject(name);
        JSONObject inner = command == null ? null : command.optJSONObject("innertubeCommand");
        JSONObject endpoint = inner == null ? null : inner.optJSONObject("performCommentActionEndpoint");
        return endpoint == null ? "" : endpoint.optString("action", "");
    }

    /** The comment threads YouTube answers with, newest first. */
    private static List<JSONObject> loadCommentThreads(String videoId, int limit, Config config)
            throws Exception {
        final int wanted = limit <= 0 ? 20 : limit;
        List<JSONObject> comments = new ArrayList<JSONObject>();
        JSONObject requestContext = commentRequestContext(config, videoId);
        String continuation = initialCommentsContinuation(videoId, false);
        JSONObject response = post("next", new JSONObject()
                .put("context", requestContext.getJSONObject("context"))
                .put("continuation", continuation), config);

        collectCommentEntities(response, comments, wanted);
        if (comments.isEmpty()) collectObjects(response, "commentThreadRenderer", comments, wanted);
        if (comments.isEmpty()) collectObjects(response, "commentViewModel", comments, wanted);
        continuation = findCommentsContinuation(response);

        int continuationRequests = 0;
        while (!continuation.isEmpty() && comments.size() < wanted && continuationRequests < 2) {
            response = post("next", new JSONObject()
                    .put("context", requestContext.getJSONObject("context"))
                    .put("continuation", continuation), config);
            int previousCount = comments.size();
            collectCommentEntities(response, comments, wanted);
            if (comments.isEmpty()) collectObjects(response, "commentThreadRenderer", comments, wanted);
            if (comments.isEmpty()) collectObjects(response, "commentViewModel", comments, wanted);
            String nextContinuation = findCommentsContinuation(response);
            if (comments.size() == previousCount || continuation.equals(nextContinuation)) break;
            continuation = nextContinuation;
            continuationRequests++;
        }
        return comments;
    }

    /** Pulls the actual image sources out of the separate comment-surface mutation. */
    private static void parseCommentImage(Comment comment, JSONObject attachment) {
        if (attachment == null) return;
        JSONObject image = attachment.optJSONObject("image");
        if (image == null) return;
        comment.imageFormatHint = image.optString("imageFormatHint",
                attachment.optString("imageFormatHint", ""));
        JSONArray sources = image.optJSONArray("sources");
        for (int i = 0; sources != null && i < sources.length(); i++) {
            JSONObject source = sources.optJSONObject(i);
            if (source == null) continue;
            String url = absoluteUrl(source.optString("url", ""));
            if (url.isEmpty()) continue;
            CommentImageSource parsed = new CommentImageSource();
            parsed.url = url;
            parsed.width = source.optInt("width", attachment.optInt("width", 0));
            parsed.height = source.optInt("height", attachment.optInt("height", 0));
            comment.imageSources.add(parsed);
        }

        // Prefer an explicit original name if one is present. Most current InnerTube responses
        // expose a signed image URL and a format hint rather than the upload's original filename.
        String name = attachment.optString("fileName", "");
        if (name.isEmpty()) name = attachment.optString("filename", "");
        if (name.isEmpty()) name = attachment.optString("originalFileName", "");
        if (name.isEmpty() && !comment.imageSources.isEmpty()) {
            String url = comment.imageSources.get(0).url;
            int query = url.indexOf('?');
            String path = query < 0 ? url : url.substring(0, query);
            int slash = path.lastIndexOf('/');
            String last = slash < 0 ? path : path.substring(slash + 1);
            if (last.matches("(?i).+\\.(gif|png|jpe?g|webp|avif)$")) name = last;
        }
        if (name.isEmpty()) {
            String hint = comment.imageFormatHint.toLowerCase(Locale.US);
            String extension = hint.contains("gif") ? "gif"
                    : hint.contains("webp") ? "webp"
                    : hint.contains("png") ? "png"
                    : hint.contains("jpeg") || hint.contains("jpg") ? "jpg" : "png";
            name = "image." + extension;
        }
        comment.imageFileName = name;
    }

    /** The fields of one thread, whichever of the three shapes YouTube used for it. */
    private static Comment parseComment(JSONObject thread) {
        Comment comment = new Comment();
            JSONObject renderer = thread.optJSONObject("comment");
            if (renderer == null && thread.has("commentId")) renderer = thread;
            if (renderer == null) renderer = thread.optJSONObject("commentViewModel");
            if (renderer == null) return comment;
            JSONObject commentRenderer = renderer.optJSONObject("commentRenderer");
            if (commentRenderer != null) renderer = commentRenderer;
            JSONObject commentViewModel = renderer.optJSONObject("commentViewModel");
            if (commentViewModel != null) renderer = commentViewModel;
            JSONObject properties = renderer.optJSONObject("properties");
            String id = renderer.optString("commentId", "");
            if (id.isEmpty() && properties != null) id = properties.optString("commentId", "");
            JSONObject authorText = renderer.optJSONObject("authorText");
            if (authorText == null) authorText = renderer.optJSONObject("authorName");
            JSONObject authorData = renderer.optJSONObject("author");
            String author = runs(authorText);
            if (author.isEmpty() && authorData != null) author = authorData.optString("displayName", "");
            JSONObject contentText = renderer.optJSONObject("contentText");
            if (contentText == null) contentText = renderer.optJSONObject("content");
            String body = runs(contentText);
            if (body.isEmpty() && properties != null) {
                JSONObject propertyContent = properties.optJSONObject("content");
                body = propertyContent == null ? "" : propertyContent.optString("content", "");
            }
            JSONObject publishedText = renderer.optJSONObject("publishedTimeText");
            if (publishedText == null) publishedText = renderer.optJSONObject("publishedTime");
            JSONObject authorEndpoint = renderer.optJSONObject("authorEndpoint");
            JSONObject browseEndpoint = authorEndpoint == null ? null : authorEndpoint.optJSONObject("browseEndpoint");
            String authorId = browseEndpoint == null ? "" : browseEndpoint.optString("browseId", "");
            if (authorId.isEmpty() && authorData != null) authorId = authorData.optString("channelId", "");
            String publishedAt = renderer.optString("publishedAt", "");
            if (publishedAt.isEmpty()) publishedAt = runs(publishedText);
            // "1 year ago (edited)": the date drops the mark, so keep it apart.
            comment.edited = publishedAt.contains("(");
            long labelled = DateFilter.parse(publishedAt, System.currentTimeMillis());
            comment.dateKnown = labelled > 0;
            // With the date filter on the label's middle is used, not "exactly N units".
            publishedAt = comment.dateKnown && DateFilter.active()
                    ? DateFilter.atom(labelled) : toAtomDate(publishedAt);
            if (id.isEmpty()) id = authorId;
        comment.id = id;
        comment.author = author;
        comment.authorId = authorId;
        comment.text = body;
        comment.published = publishedAt;
        comment.avatar = absoluteUrl(thumbnail(renderer));
        if (comment.avatar.isEmpty() && authorData != null) {
            // The entities of today's answers keep the picture as a plain link.
            String direct = authorData.optString("avatarThumbnailUrl", "");
            comment.avatar = direct.isEmpty() ? absoluteUrl(thumbnail(authorData)) : absoluteUrl(direct);
        }
        if (comment.avatar.isEmpty()) {
            comment.avatar = absoluteUrl(thumbnailUrl(renderer.optJSONObject("authorThumbnail")));
        }
        // Like and reply counts: from the normalized entity fields, or the classic renderer's own.
        comment.likeCount = renderer.optString("likeCount", "");
        if (comment.likeCount.isEmpty()) comment.likeCount = runs(renderer.optJSONObject("voteCount"));
        comment.likeAction = renderer.optString("likeAction", "");
        comment.unlikeAction = renderer.optString("unlikeAction", "");
        comment.dislikeAction = renderer.optString("dislikeAction", "");
        comment.undislikeAction = renderer.optString("undislikeAction", "");
        comment.voteStatus = renderer.optString("voteStatus", "");
        comment.likeCountLiked = renderer.optString("likeCountLiked", "");
        comment.hearted = renderer.optBoolean("hearted", false);
        comment.creatorAvatar = absoluteUrl(renderer.optString("creatorThumbnailUrl", ""));
        comment.replyCount = renderer.optString("replyCount", "");
        if (comment.replyCount.isEmpty()) {
            JSONObject replies = thread.optJSONObject("replies");
            JSONObject repliesRenderer = replies == null ? null
                    : replies.optJSONObject("commentRepliesRenderer");
            if (repliesRenderer != null) {
                comment.replyCount = runs(repliesRenderer.optJSONObject("moreText"));
            }
        }
        JSONObject imageAttachment = thread.optJSONObject("imageAttachment");
        if (imageAttachment == null) imageAttachment = renderer.optJSONObject("imageAttachmentViewModel");
        if (imageAttachment == null) imageAttachment = renderer.optJSONObject("imageAttachment");
        if (imageAttachment != null && imageAttachment.optJSONObject("commentImageAttachmentViewModel") != null) {
            imageAttachment = imageAttachment.optJSONObject("commentImageAttachmentViewModel");
        }
        parseCommentImage(comment, imageAttachment);
        return comment;
    }

    /** The comments of a video, for the protobuf API of the 2015-2017 apps. */
    private static final class LoadedComments {
        final List<Comment> comments = new ArrayList<Comment>();
        /** YouTube's token for the comments after the ones loaded; empty when there are none. */
        String continuation = "";
        boolean started;
        long loadedAt;
        /** How many are in their final "Newest" order; those may already be on screen and never move. */
        int sorted;
        /** Comments left out by the date filter; a page of only those still counts as progress. */
        int filtered;
        /** youtube.com's short comment count ("2.4M"), from the first page's header. */
        volatile String count = "";
        /** YouTube's own "Comments are turned off" text, when the first page has only that message. */
        volatile String message = "";
    }

    private static final java.util.Map<String, String> COMMENTS_OFF =
            java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<String, String>(8, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, String> eldest) {
                    return size() > 64;
                }
            });

    /**
     * Whether the comments of a video are turned off: YouTube's own watch page answer holds a message
     * ("Comments are turned off") in its comments section instead of the comments. Asked only when no
     * comment could be read; the answer (the message, or "" for enabled) is remembered per video.
     */
    static String checkCommentsOff(String videoId, Config config) {
        String known = COMMENTS_OFF.get(videoId);
        if (known != null) return known;
        String message = "";
        try {
            JSONObject response = post("next", watchNextPayload(videoId, config), config);
            List<JSONObject> sections = new ArrayList<JSONObject>(4);
            collectObjects(response, "itemSectionRenderer", sections, 8);
            for (JSONObject section : sections) {
                if (!"comment-item-section".equals(section.optString("sectionIdentifier", ""))) continue;
                List<JSONObject> messages = new ArrayList<JSONObject>(1);
                collectObjects(section, "messageRenderer", messages, 1);
                if (!messages.isEmpty()) {
                    message = runs(messages.get(0).optJSONObject("text"));
                    JSONArray textRuns = messages.get(0).optJSONObject("text") == null ? null
                            : messages.get(0).optJSONObject("text").optJSONArray("runs");
                    for (int i = 0; textRuns != null && i < textRuns.length(); i++) {
                        JSONObject nav = textRuns.optJSONObject(i).optJSONObject("navigationEndpoint");
                        JSONObject url = nav == null ? null : nav.optJSONObject("urlEndpoint");
                        if (url != null && !url.optString("url", "").isEmpty()) {
                            COMMENTS_OFF_URL.put(videoId, url.optString("url"));
                            break;
                        }
                    }
                }
                break;
            }
            COMMENTS_OFF.put(videoId, message);
        } catch (Exception e) {
            android.util.Log.i("YoutubeLocalProxy", "Comments check of " + videoId + " failed: " + e);
        }
        return message;
    }

    private static final java.util.Map<String, String> COMMENTS_OFF_URL =
            java.util.Collections.synchronizedMap(new java.util.HashMap<String, String>());

    /** Where "Learn more" of a comments-off video goes: YouTube's own link, else its help page. */
    static String commentsOffUrl(String videoId) {
        String url = COMMENTS_OFF_URL.get(videoId);
        return url == null || url.isEmpty() ? "https://support.google.com/youtube/answer/9706180" : url;
    }

    /** The text YouTube shows instead of the comments when they are turned off, "" otherwise. */
    static String commentsMessage(String videoId) {
        String off = COMMENTS_OFF.get(videoId);
        if (off != null && !off.isEmpty()) return off;
        LoadedComments loaded = commentsEntry(videoId, false);
        return loaded.comments.isEmpty() && loaded.count.isEmpty() ? loaded.message : "";
    }

    /** The short comment count of a video ("9 tys."), "" when not read yet or when it is zero. */
    static String commentsCount(String videoId) {
        String count = commentsEntry(videoId, false).count;
        // The comment pages do not always carry the header; the watch page's own entry point does.
        if (count == null || count.isEmpty()) {
            synchronized (PAGE_COMMENT_COUNT) { count = PAGE_COMMENT_COUNT.get(videoId); }
        }
        return hideZero(count);
    }

    /** The count the watch page's comments entry point showed, by video id (a small LRU). */
    private static final java.util.Map<String, String> PAGE_COMMENT_COUNT =
            new java.util.LinkedHashMap<String, String>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, String> eldest) {
                    return size() > 64;
                }
            };

    /** No counter until there is a comment: "0" and "0 Comments" become "". */
    static String hideZero(String count) {
        return count == null || count.trim().matches("0(\\s\\D*)?") ? "" : count;
    }

    /** Extract the count from the several comments-header shapes returned by Innertube. */
    private static String commentsCountFromResponse(JSONObject response) {
        String[] rendererNames = {"commentsHeaderRenderer", "commentsEntryPointHeaderRenderer",
                "engagementPanelTitleHeaderRenderer"};
        String[] countNames = {"commentsCount", "countText", "commentsCountText"};
        for (String rendererName : rendererNames) {
            List<JSONObject> renderers = new ArrayList<JSONObject>(2);
            collectObjects(response, rendererName, renderers, 8);
            for (JSONObject renderer : renderers) {
                for (String countName : countNames) {
                    JSONObject countObject = renderer.optJSONObject(countName);
                    String value = runs(countObject);
                    if (value.isEmpty() && countObject != null) {
                        value = runs(countObject.optJSONObject("text"));
                    }
                    if (value.isEmpty()) value = renderer.optString(countName, "").trim();
                    if (!value.isEmpty()) return value;
                }
            }
        }
        // Some Innertube clients expose the count object outside the header renderer.
        for (String countName : countNames) {
            List<JSONObject> values = new ArrayList<JSONObject>(1);
            collectObjects(response, countName, values, 1);
            if (!values.isEmpty()) {
                String value = runs(values.get(0)).trim();
                if (!value.isEmpty()) return value;
            }
        }
        return "";
    }

    /** The size of the pages YoutubeiEndpoint cuts the list into. */
    private static final int COMMENT_LIMIT_PAGE = 20;
    private static final long COMMENTS_MAX_AGE_MS = 15L * 60 * 1000;
    private static final java.util.Map<String, LoadedComments> COMMENTS =
            new java.util.LinkedHashMap<String, LoadedComments>(8, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, LoadedComments> eldest) {
                    return size() > MemoryBudget.entries(8);
                }
            };

    private static LoadedComments commentsEntry(String videoId, boolean newest) {
        synchronized (COMMENTS) {
            // The account's like state is in the answer, so signed-in and anonymous lists differ.
            String key = videoId + (newest ? "_n" : "") + (YouTubeAuth.signedIn() ? "_a" : "");
            LoadedComments loaded = COMMENTS.get(key);
            if (loaded == null || System.currentTimeMillis() - loaded.loadedAt > COMMENTS_MAX_AGE_MS) {
                loaded = new LoadedComments();
                COMMENTS.put(key, loaded);
            }
            return loaded;
        }
    }

    /** Forget every in-memory comments order and continuation for a video after a write. */
    static void invalidateComments(String videoId) {
        if (videoId == null || videoId.isEmpty()) return;
        synchronized (COMMENTS) {
            java.util.Iterator<java.util.Map.Entry<String, LoadedComments>> it = COMMENTS.entrySet().iterator();
            while (it.hasNext()) {
                java.util.Map.Entry<String, LoadedComments> entry = it.next();
                String key = entry.getKey();
                if (key.equals(videoId) || key.startsWith(videoId + "_")) it.remove();
            }
        }
        COMMENTS_OFF.remove(videoId);
        synchronized (CREATE_PARAMS) { CREATE_PARAMS.remove(videoId); }
        // Keep an already-open thread's continuation token: the next replies request uses it to
        // fetch a fresh page. The first top-level comments page repopulates tokens for other rows.
    }

    /**
     * Builds the InnerTube delete action only for a comment whose author channel is the active
     * account. The server remembers the exact action so a client cannot turn another user's
     * comment id into a delete request by fabricating a menu endpoint.
     */
    static String deleteCommentAction(String videoId, String commentId, String authorId) {
        if (!YouTubeAuth.signedIn() || videoId == null || !isValidVideoId(videoId)
                || commentId == null || commentId.isEmpty() || commentId.startsWith("local-")
                // parseComment uses the author id as a last-resort placeholder when YouTube omits
                // commentId. It is not a deletable comment identifier.
                || commentId.equals(authorId) || commentId.startsWith("UC")
                || authorId == null || authorId.isEmpty() || !authorId.equals(YouTubeAuth.ownChannel())) {
            return "";
        }
        try {
            ByteArrayOutputStream action = new ByteArrayOutputStream();
            // PerformCommentActionParams: action=6 (remove), commentType=2 (video comment),
            // commentId=3, videoId=5. YouTube's native remove action uses this same layout.
            writeProtoVarintField(action, 1, 6);
            writeProtoVarintField(action, 2, 2);
            writeProtoString(action, 3, commentId);
            writeProtoString(action, 5, videoId);
            // This is an InnerTube JSON action token, not a URL query parameter. Keep the
            // standard Base64 alphabet (including '=' padding) intact; URL-escaping it here
            // would send '%' sequences inside the JSON actions array and YouTube rejects it.
            String encoded = Base64.encodeToString(action.toByteArray(), Base64.NO_WRAP);
            synchronized (DELETE_COMMENT_ACTIONS) {
                DELETE_COMMENT_ACTIONS.put(encoded, new DeleteCommentTarget(videoId, commentId, authorId));
            }
            return encoded;
        } catch (Exception e) {
            android.util.Log.w("InnertubeEndpoint", "could not build own-comment delete action: " + e);
            return "";
        }
    }

    /** null = an ordinary like action; empty = registered delete action but wrong/signed-out account. */
    static boolean isDeleteCommentAction(String action) {
        synchronized (DELETE_COMMENT_ACTIONS) {
            return DELETE_COMMENT_ACTIONS.containsKey(action);
        }
    }

    static String deleteVideoForAction(String action) {
        synchronized (DELETE_COMMENT_ACTIONS) {
            DeleteCommentTarget target = DELETE_COMMENT_ACTIONS.get(action);
            if (target == null) return null;
            if (!YouTubeAuth.signedIn() || !target.authorId.equals(YouTubeAuth.ownChannel())) return "";
            return target.videoId;
        }
    }

    /** A delete succeeded upstream: forget its action and the cached comments so the next page is fresh. */
    static String completeDeleteAction(String action) {
        synchronized (DELETE_COMMENT_ACTIONS) {
            DeleteCommentTarget target = DELETE_COMMENT_ACTIONS.remove(action);
            if (target == null || !YouTubeAuth.signedIn()
                    || !target.authorId.equals(YouTubeAuth.ownChannel())) return "";
            synchronized (SEEN_COMMENTS) { SEEN_COMMENTS.remove(target.commentId); }
            return target.videoId;
        }
    }

    /**
     * The comments of a video, for the protobuf API of the 2015-2017 apps. What has been read is
     * kept with YouTube's token for the comments after it, so the next page of the endless list
     * is one request instead of reading every page from the first one again - which is what made
     * the phone stutter the moment the list reached the comments.
     */
    static List<Comment> comments(String videoId, int limit, Config config) throws Exception {
        return comments(videoId, limit, config, false);
    }

    /** With {@code newest} the comments come newest first, as youtube.com's "Newest" sorts them. */
    static List<Comment> comments(String videoId, int limit, Config config, boolean newest)
            throws Exception {
        LoadedComments loaded = commentsEntry(videoId, newest);
        synchronized (loaded) {
            JSONObject requestContext = commentRequestContext(config, videoId).getJSONObject("context");
            // Follow the server's actual continuation chain until the caller's requested page
            // is full or YouTube ends the list. Do not impose an arbitrary page count: long
            // comment threads can contain image-bearing comments much later in the list.
            java.util.Set<String> visitedTokens = new java.util.HashSet<String>();
            // Settings > Date filter: pages of only too-new comments can run for a long time; stop
            // after a while with what was found (the chain is kept and goes on at the next call).
            // With nothing new for the page asked for it goes on longer: an empty page looks like the end.
            long soft = DateFilter.active() ? System.currentTimeMillis() + 12000L : Long.MAX_VALUE;
            long hard = DateFilter.active() ? System.currentTimeMillis() + 25000L : Long.MAX_VALUE;
            while (loaded.comments.size() < limit) {
                if (loaded.started && loaded.continuation.isEmpty()) break;
                long time = System.currentTimeMillis();
                if (time > hard || time > soft && loaded.comments.size() > limit - COMMENT_LIMIT_PAGE) break;
                String token = loaded.started ? loaded.continuation
                        : initialCommentsContinuation(videoId, newest);
                if (!visitedTokens.add(token)) { loaded.continuation = ""; break; }
                JSONObject response = post("next", new JSONObject()
                        .put("context", requestContext).put("continuation", token), config);
                loaded.started = true;
                loaded.loadedAt = System.currentTimeMillis();
                captureCommentExtras(response, videoId);
                int before = loaded.comments.size();
                int filteredBefore = loaded.filtered;
                if (loaded.count.isEmpty()) {
                    loaded.count = commentsCountFromResponse(response);
                }
                addComments(response, loaded, limit + COMMENT_PAGE);
                if (loaded.comments.isEmpty() && loaded.message.isEmpty()) {
                    List<JSONObject> messages = new ArrayList<JSONObject>(1);
                    collectObjects(response, "messageRenderer", messages, 1);
                    if (!messages.isEmpty()) loaded.message = runs(messages.get(0).optJSONObject("text"));
                }
                String next = findCommentsContinuation(response);
                // A page that brings nothing new, points at itself, or loops to a prior token
                // is the end of this continuation chain.
                boolean progress = loaded.comments.size() != before || loaded.filtered != filteredBefore;
                loaded.continuation = next.isEmpty() || next.equals(token)
                        || visitedTokens.contains(next) || !progress ? "" : next;
            }
            if (newest) {
                // Only what arrived since the last page: pages are cut by position, so sorting the
                // whole list again moved comments across pages, which lost some and repeated others.
                int from = Math.min(loaded.sorted, loaded.comments.size());
                java.util.Collections.sort(loaded.comments.subList(from, loaded.comments.size()),
                        new NewestFirst());
                loaded.sorted = loaded.comments.size();
            }
            List<Comment> out = new ArrayList<Comment>();
            // On 15.33.34+ the client already has native comment-image rendering and its
            // ImageViewerActivity click handler. Always include the image union; an old saved
            // false setting must not cause image-bearing replies to fall back to filenames.
            boolean renderMedia = AppVersion.current().atLeast(15, 33);
            for (int i = 0; i < loaded.comments.size() && i < limit; i++) {
                Comment comment = loaded.comments.get(i);
                comment.renderMedia = renderMedia;
                out.add(comment);
                if (!comment.id.isEmpty()) {
                    synchronized (SEEN_COMMENTS) { SEEN_COMMENTS.put(comment.id, comment); }
                }
            }
            useChannelNames(out, config);
            return out;
        }
    }

    /** 16.01+ shows the channel's name over a comment, not the "@handle". */
    private static void useChannelNames(List<Comment> comments, final Config config) {
        if (!AppVersion.current().atLeast(16, 1)) {
            AuthorNames.note("skipped: app version " + AppVersion.current().major + "."
                    + AppVersion.current().minor);
            return;
        }
        AuthorNames.apply(comments, new AuthorNames.Fallback() {
            @Override
            public String name(String channelId) throws Exception {
                JSONObject payload = InnertubeEndpoint.context(config).put("browseId", channelId);
                return AuthorNames.fromBrowse(post("browse", payload, config, null, 5000, 8000));
            }
        });
    }

    /** Whether YouTube has more comments than the ones already read. */
    static boolean hasMoreComments(String videoId, int shown, boolean newest) {
        LoadedComments loaded = commentsEntry(videoId, newest);
        synchronized (loaded) {
            return loaded.comments.size() > shown || !loaded.continuation.isEmpty();
        }
    }

    /** One page's worth of threads, in whichever of the three shapes YouTube answered with. */
    private static void addComments(JSONObject response, LoadedComments loaded, int limit)
            throws JSONException {
        List<JSONObject> threads = new ArrayList<JSONObject>();
        collectCommentEntities(response, threads, limit);
        attachToolbars(response, threads);
        if (threads.isEmpty()) collectObjects(response, "commentThreadRenderer", threads, limit);
        if (threads.isEmpty()) collectObjects(response, "commentViewModel", threads, limit);
        for (JSONObject thread : threads) {
            Comment comment = parseComment(thread);
            if (comment.text.isEmpty() && comment.author.isEmpty()) continue;
            boolean known = false;
            for (Comment seen : loaded.comments) {
                if (!comment.id.isEmpty() && comment.id.equals(seen.id)) {
                    known = true;
                    break;
                }
            }
            if (known) continue;
            if (DateFilter.commentTooNew(comment) || CountryFilter.channelHiddenKnown(comment.authorId)) {
                loaded.filtered++;
                continue;
            }
            loaded.comments.add(comment);
        }
    }

    /** Forgets the loaded comment lists, so a changed date filter takes effect. */
    static void dropCommentLists() {
        synchronized (COMMENTS) { COMMENTS.clear(); }
        synchronized (SEEN_COMMENTS) { SEEN_COMMENTS.clear(); }
    }

    // ---- replies and new comments (15.33.34) ----

    private static final java.util.Map<String, String> REPLY_TOKENS =
            new java.util.LinkedHashMap<String, String>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, String> eldest) {
                    return size() > 1500;
                }
            };
    // Track upstream continuations per open replies panel. This stops a malformed A->B->A
    // continuation cycle and puts a hard ceiling on pathological threads without loading all
    // replies into memory at once. A normal thread is fetched one native page per scroll request.
    private static final int MAX_REPLY_PAGES_PER_THREAD = 250;
    private static final java.util.Map<String, java.util.Set<String>> REPLY_PAGE_HISTORY =
            new java.util.LinkedHashMap<String, java.util.Set<String>>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, java.util.Set<String>> eldest) {
                    return size() > 128;
                }
            };

    private static boolean beginReplyPageHistory(String commentId, String token) {
        synchronized (REPLY_PAGE_HISTORY) {
            java.util.Set<String> visited = new java.util.LinkedHashSet<String>();
            visited.add(token);
            REPLY_PAGE_HISTORY.put(commentId, visited);
            return true;
        }
    }

    private static boolean markReplyPageHistory(String commentId, String token) {
        synchronized (REPLY_PAGE_HISTORY) {
            java.util.Set<String> visited = REPLY_PAGE_HISTORY.get(commentId);
            if (visited == null) {
                visited = new java.util.LinkedHashSet<String>();
                REPLY_PAGE_HISTORY.put(commentId, visited);
            }
            if (visited.size() >= MAX_REPLY_PAGES_PER_THREAD || visited.contains(token)) return false;
            return visited.add(token);
        }
    }

    private static final java.util.Map<String, String> CREATE_PARAMS =
            new java.util.LinkedHashMap<String, String>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, String> eldest) {
                    return size() > 200;
                }
            };
    private static final java.util.Map<String, String> REPLY_PARAM_VIDEOS =
            new java.util.LinkedHashMap<String, String>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, String> eldest) {
                    return size() > 500;
                }
            };

    private static final class DeleteCommentTarget {
        final String videoId;
        final String commentId;
        final String authorId;

        DeleteCommentTarget(String videoId, String commentId, String authorId) {
            this.videoId = videoId;
            this.commentId = commentId;
            this.authorId = authorId;
        }
    }

    /** Only actions emitted for the currently signed-in channel can be used to delete a comment. */
    private static final java.util.Map<String, DeleteCommentTarget> DELETE_COMMENT_ACTIONS =
            new java.util.LinkedHashMap<String, DeleteCommentTarget>(32, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, DeleteCommentTarget> eldest) {
                    return size() > 500;
                }
            };

    /** First string value stored under {@code key} anywhere in {@code node}, or "". */
    private static String findString(Object node, String key) {
        if (node instanceof JSONObject) {
            JSONObject object = (JSONObject) node;
            String own = object.optString(key, "");
            if (!own.isEmpty() && object.opt(key) instanceof String) return own;
            java.util.Iterator<String> names = object.keys();
            while (names != null && names.hasNext()) {
                String found = findString(object.opt(names.next()), key);
                if (!found.isEmpty()) return found;
            }
        } else if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.length(); i++) {
                String found = findString(array.opt(i), key);
                if (!found.isEmpty()) return found;
            }
        }
        return "";
    }

    /**
     * Remembers what the comments' answer carries for later: the params youtube.com wants for a
     * new comment under the video and, per thread, the token of its replies.
     */
    private static void captureCommentExtras(JSONObject response, String videoId) {
        try {
            String params = findString(response, "createCommentParams");
            if (!params.isEmpty()) synchronized (CREATE_PARAMS) { CREATE_PARAMS.put(videoId, params); }
            List<JSONObject> threads = new ArrayList<JSONObject>();
            collectObjects(response, "commentThreadRenderer", threads, 5000);
            for (JSONObject thread : threads) {
                String id = thread.optString("commentId", "");
                JSONObject model = thread.optJSONObject("commentViewModel");
                JSONObject comment = thread.optJSONObject("comment");
                if (model == null && comment != null) {
                    model = comment.optJSONObject("commentViewModel");
                }
                if (id.isEmpty() && model != null) {
                    JSONObject inner = model.optJSONObject("commentViewModel");
                    id = (inner != null ? inner : model).optString("commentId", "");
                }
                if (id.isEmpty() && comment != null) {
                    JSONObject renderer = comment == null ? null : comment.optJSONObject("commentRenderer");
                    if (renderer != null) id = renderer.optString("commentId", "");
                    if (id.isEmpty()) id = comment.optString("commentId", "");
                }
                JSONObject replies = thread.optJSONObject("replies");
                String token = findString(replies, "token");
                if (token.isEmpty()) {
                    token = findString(thread.optJSONObject("commentRepliesRenderer"), "token");
                }
                if (!id.isEmpty() && !token.isEmpty()) synchronized (REPLY_TOKENS) { REPLY_TOKENS.put(id, token); }
            }
        } catch (Exception e) {
            android.util.Log.w("InnertubeEndpoint", "comment extras: " + e);
        }
    }

    /** The params of a new comment under {@code videoId}, "" when not known (signed out). */
    static String createCommentParams(String videoId) {
        synchronized (CREATE_PARAMS) {
            String params = CREATE_PARAMS.get(videoId);
            return params == null ? "" : params;
        }
    }

    /** One server page of a comment's replies. Keeping this bounded prevents large threads from
     * being inflated as one giant Android UI response; the native list requests the next page as
     * the user scrolls. Images are still joined and serialized for every comment in every page. */
    static final class ReplyPage {
        final List<Comment> comments = new ArrayList<Comment>();
        String continuation = "";
    }

    /** First page of replies, using the upstream continuation saved with the parent thread. */
    static ReplyPage firstRepliesPage(String videoId, String commentId, Config config) throws Exception {
        String token;
        synchronized (REPLY_TOKENS) { token = REPLY_TOKENS.get(commentId); }
        if ((token == null || token.isEmpty()) && isValidVideoId(videoId)) {
            comments(videoId, COMMENT_PAGE, config);
            synchronized (REPLY_TOKENS) { token = REPLY_TOKENS.get(commentId); }
        }
        if (token == null || token.isEmpty()) return new ReplyPage();
        beginReplyPageHistory(commentId, token);
        return loadRepliesPage(videoId, token, config);
    }

    /** A later page requested by the native replies-list continuation. */
    static ReplyPage nextRepliesPage(String videoId, String commentId, String token, Config config) throws Exception {
        if (!isValidVideoId(videoId) || token == null || token.isEmpty()
                || !markReplyPageHistory(commentId, token)) return new ReplyPage();
        return loadRepliesPage(videoId, token, config);
    }

    private static ReplyPage loadRepliesPage(String videoId, String token, Config config) throws Exception {
        JSONObject requestContext = commentRequestContext(config, videoId).getJSONObject("context");
        JSONObject response = post("next", new JSONObject()
                .put("context", requestContext).put("continuation", token), config);
        captureCommentExtras(response, videoId);
        LoadedComments parsed = new LoadedComments();
        // Keep each response to one native page. addComments joins all commentViewModel mutations
        // in this response (up to 5000 entity records), so no image attachment in the page is lost.
        addComments(response, parsed, COMMENT_PAGE);

        ReplyPage page = new ReplyPage();
        boolean renderMedia = AppVersion.current().atLeast(15, 33);
        for (Comment comment : parsed.comments) {
            comment.renderMedia = renderMedia;
            page.comments.add(comment);
        }
        useChannelNames(page.comments, config);
        String next = findCommentsContinuation(response);
        // Reject a server self-loop here. Cross-page loop detection is repeated by the proxy token
        // route using the returned token's current value before it asks YouTube for another page.
        page.continuation = next.isEmpty() || next.equals(token)
                || (page.comments.isEmpty() && parsed.filtered == 0) ? "" : next;
        return page;
    }

    /**
     * Every comment handed to a list, by id. The list cache (COMMENTS) is small, expires and is
     * dropped after a post or delete, while the reply tokens live on, so it cannot be the only
     * source of the parent shown over its replies.
     */
    private static final java.util.Map<String, Comment> SEEN_COMMENTS =
            new java.util.LinkedHashMap<String, Comment>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, Comment> eldest) {
                    return size() > 1500;
                }
            };

    /** The parent shown over its replies, null when not known. */
    static Comment findComment(String commentId) {
        synchronized (SEEN_COMMENTS) {
            return SEEN_COMMENTS.get(commentId);
        }
    }

    /**
     * As {@link #findComment(String)}, but reads the video's comments again when the id is not
     * known (the proxy restarted and the app still shows a stored list). Looks through the first
     * five pages of "Top", then of "Newest"; a parent further down stays unknown.
     */
    static Comment findComment(String videoId, String commentId, Config config) {
        Comment found = findComment(commentId);
        if (found != null || !isValidVideoId(videoId)) return found;
        try {
            for (int order = 0; order < 2; order++) {
                for (int pages = 1; pages <= 5; pages++) {
                    comments(videoId, pages * COMMENT_PAGE, config, order == 1);
                    found = findComment(commentId);
                    if (found != null) return found;
                    if (!hasMoreComments(videoId, pages * COMMENT_PAGE, order == 1)) break;
                }
            }
        } catch (Exception e) {
            android.util.Log.w("InnertubeEndpoint", "replies parent not reloaded: " + e);
        }
        return null;
    }

    /** Posts a new comment to youtube.com as the signed-in account. */
    static void createComment(String params, String text, Config config, Context appContext) throws Exception {
        JSONObject response = request("comment/create_comment", context(config)
                .put("createCommentParams", params).put("commentText", text), config);
        try {
            addPostedComment(params, text, response, appContext);
        } catch (Exception e) {
            android.util.Log.w("InnertubeEndpoint", "posted comment not added to the list: " + e);
        }
    }

    /**
     * Invalidates the video's cached answers after a successful post. When YouTube returns the
     * new comment, keep that server-issued item at the top while the first page is rebuilt.
     */
    private static void addPostedComment(String params, String text, JSONObject response, Context appContext) {
        String videoId = "";
        synchronized (CREATE_PARAMS) {
            for (java.util.Map.Entry<String, String> e : CREATE_PARAMS.entrySet()) {
                if (params.equals(e.getValue())) { videoId = e.getKey(); break; }
            }
        }
        if (videoId.isEmpty()) return;
        Comment posted = null;
        try {
            LoadedComments page = new LoadedComments();
            if (response != null) addComments(response, page, 5);
            if (!page.comments.isEmpty()) posted = page.comments.get(0);
        } catch (Exception ignored) {
        }
        // Never insert a made-up id: it cannot be removed or de-duplicated when YouTube's real
        // first page comes back. Invalidating below makes the next comments request discover it.
        if (posted != null && (posted.id.isEmpty() || posted.id.startsWith("local-"))) posted = null;
        YoutubeiEndpoint.invalidateCommentAnswers(appContext, videoId);
        if (posted != null) {
            if (posted.published.isEmpty()) posted.published = utcNow();
            // Keep the just-posted item visible while the fresh first page is requested. started
            // stays false, so comments() reads YouTube's first page and merges/deduplicates it.
            for (boolean newest : new boolean[]{false, true}) {
                LoadedComments loaded = commentsEntry(videoId, newest);
                synchronized (loaded) {
                    loaded.comments.add(posted);
                    loaded.loadedAt = System.currentTimeMillis();
                    loaded.started = false;
                    loaded.continuation = "";
                }
            }
        }
    }

    /**
     * The params youtube.com wants for a reply to {@code commentId} under {@code videoId}:
     * protobuf {videoId = 2, commentId = 4, {unk = 1: 0} = 5, 7 = 6}, standard base64, URL-escaped.
     * Layout taken from public InnerTube clients; <b>not verified against a live reply</b>.
     */
    static String createReplyParams(String videoId, String commentId) {
        if (videoId == null || videoId.isEmpty() || commentId == null || commentId.isEmpty()) return "";
        com.viitube.proxy.proto.ProtoWriter inner = new com.viitube.proxy.proto.ProtoWriter();
        inner.writeInt32(1, 0);
        com.viitube.proxy.proto.ProtoWriter w = new com.viitube.proxy.proto.ProtoWriter();
        w.writeString(2, videoId);
        w.writeString(4, commentId);
        w.writeBytes(5, inner.toByteArray());
        w.writeInt32(6, 7);
        String b64 = Base64.encodeToString(w.toByteArray(), Base64.NO_WRAP);
        String params = b64.replace("=", "%3D");
        synchronized (REPLY_PARAM_VIDEOS) { REPLY_PARAM_VIDEOS.put(params, videoId); }
        return params;
    }

    /** Posts a reply to youtube.com as the signed-in account, then invalidates its entire comments section. */
    static void createReply(String params, String text, Config config, Context appContext) throws Exception {
        request("comment/create_comment_reply", context(config)
                .put("createReplyParams", params).put("commentText", text), config);
        String videoId;
        synchronized (REPLY_PARAM_VIDEOS) { videoId = REPLY_PARAM_VIDEOS.remove(params); }
        if (videoId != null && !videoId.isEmpty()) {
            YoutubeiEndpoint.invalidateCommentAnswers(appContext, videoId);
        }
    }

    /** Comments YouTube answers with on one page. */
    private static final int COMMENT_PAGE = 20;

    private String commentsFeed(String videoId, NanoHTTPD.IHTTPSession session,
                                Config config, Context context) throws Exception {
        List<JSONObject> comments = loadCommentThreads(videoId, 20, config);
        String host = requestHost(session);
        String baseUrl = "http://" + host;
        String videoUrl = baseUrl + "/feeds/api/videos/" + videoId;
        String timestamp = utcNow();
        StringBuilder xml = new StringBuilder("<?xml version='1.0' encoding='UTF-8'?>")
                .append("<feed xmlns='http://www.w3.org/2005/Atom'")
                .append(" xmlns:yt='http://gdata.youtube.com/schemas/2007'")
                .append(" xmlns:gd='http://schemas.google.com/g/2005'")
                .append(" xmlns:openSearch='http://a9.com/-/spec/opensearch/1.1/'>")
                .append("<id>").append(XmlUtil.escape(videoUrl)).append("/comments</id>")
                .append("<updated>").append(timestamp).append("</updated>")
                .append("<title type='text'>Comments on Video</title>")
                .append("<openSearch:totalResults>").append(comments.size()).append("</openSearch:totalResults>")
                .append("<openSearch:startIndex>1</openSearch:startIndex>")
                .append("<openSearch:itemsPerPage>25</openSearch:itemsPerPage>");
        for (JSONObject thread : comments) {
            Comment comment = parseComment(thread);
            if (comment.text.isEmpty() && comment.author.isEmpty()) continue;
            String id = comment.id;
            String body = comment.text;
            String authorId = comment.authorId;
            String publishedAt = DateFilter.shiftAtom(comment.published);
            String shownAuthor = comment.author.startsWith("@") ? comment.author : "@" + comment.author;
            xml.append("<entry><id>tag:youtube.com,2008:comment:")
                    .append(XmlUtil.escape(videoId)).append(":").append(XmlUtil.escape(id)).append("</id>")
                    .append("<published>").append(XmlUtil.escape(publishedAt)).append("</published>")
                    .append("<updated>").append(XmlUtil.escape(publishedAt)).append("</updated>")
                    .append("<title type='text'>Comment by ").append(XmlUtil.escape(shownAuthor)).append("</title>")
                    .append("<content type='text'>").append(XmlUtil.escape(body)).append("</content>")
                    .append("<author><name>").append(XmlUtil.escape(shownAuthor)).append("</name>")
                    .append("<uri>").append(XmlUtil.escape(baseUrl)).append("/feeds/api/users/")
                    .append(XmlUtil.escape(authorId)).append("</uri></author>")
                    .append("<yt:videoid>").append(XmlUtil.escape(videoId)).append("</yt:videoid></entry>");
        }
        return xml.append("</feed>").toString();
    }

    /**
     * The Atom date format, one per thread: SimpleDateFormat is not thread-safe, and making one
     * for every date of every feed entry was a measurable part of building a feed.
     */
    /** Newest comment first; a named class because the project's D8 chokes on this anonymous one. */
    private static final class NewestFirst implements java.util.Comparator<Comment> {
        @Override
        public int compare(Comment left, Comment right) {
            if (left.published.isEmpty()) return right.published.isEmpty() ? 0 : 1;
            if (right.published.isEmpty()) return -1;
            return right.published.compareTo(left.published);
        }
    }

    static final ThreadLocal<SimpleDateFormat> ATOM_DATE = new ThreadLocal<SimpleDateFormat>() {
        @Override
        protected SimpleDateFormat initialValue() {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
            format.setTimeZone(TimeZone.getTimeZone("UTC"));
            return format;
        }
    };

    static String utcNow() {
        return ATOM_DATE.get().format(new java.util.Date());
    }

    private String suggestions(String query, Config config) throws Exception {
        List<Video> videos;
        if (DateFilter.active()) {
            // The predictions are video titles, so they come from the dated search too.
            videos = DateFilter.around(query, 5, config);
            if (videos.size() > 8) videos = videos.subList(0, 8);
        } else {
            JSONObject response = post("search", InnertubeEndpoint.context(config).put("query", query), config);
            videos = collectVideos(response, 8);
        }
        StringBuilder xml = new StringBuilder("<?xml version='1.0' encoding='UTF-8'?><toplevel><CompleteSuggestion>");
        for (Video video : videos) {
            xml.append("<suggestion data='").append(XmlUtil.escape(video.title)).append("'/>");
        }
        return xml.append("</CompleteSuggestion></toplevel>").toString();
    }

    private static JSONObject post(String endpoint, JSONObject payload, Config config)
            throws IOException, JSONException {
        return post(endpoint, payload, config, null, 10000, 15000);
    }

    private static JSONObject post(String endpoint, JSONObject payload, Config config, String userAgent)
            throws IOException, JSONException {
        return post(endpoint, payload, config, userAgent, 10000, 15000);
    }

    private static JSONObject post(String endpoint, JSONObject payload, Config config, String userAgent,
                                   int connectTimeout, int readTimeout)
            throws IOException, JSONException {
        return post(endpoint, payload, config, userAgent, connectTimeout, readTimeout, null);
    }

    private static JSONObject post(String endpoint, JSONObject payload, Config config, String userAgent,
                                   java.util.Map<String, String> extraHeaders)
            throws IOException, JSONException {
        return post(endpoint, payload, config, userAgent, 10000, 15000, extraHeaders);
    }

    private static JSONObject post(String endpoint, JSONObject payload, Config config, String userAgent,
                                   int connectTimeout, int readTimeout,
                                   java.util.Map<String, String> extraHeaders)
            throws IOException, JSONException {
        JSONObject requestContext = payload.optJSONObject("context");
        JSONObject client = requestContext == null ? null : requestContext.optJSONObject("client");
        String clientName = client == null ? "" : client.optString("clientName", "");
        String version = client == null ? "" : client.optString("clientVersion", "");
        if (version.isEmpty() && client != null) {
            version = YT2009_CLIENT_VERSION;
            client.put("clientVersion", version);
        }

        // The mobile browser client posts to its own host; sent to www it is refused with 400
        // "Origin doesn't match Host".
        StringBuilder url = new StringBuilder("MWEB".equals(clientName)
                ? "https://m.youtube.com/youtubei/v1/" : YOUTUBEI)
                .append(endpoint).append("?alt=json&prettyPrint=false");
        String apiKey = config.getInnertubeApiKey();
        if (!apiKey.isEmpty()) url.append("&key=").append(URLEncoder.encode(apiKey, "UTF-8"));

        java.util.Map<String, String> headers = new java.util.HashMap<String, String>();
        headers.put("X-Goog-Api-Format-Version", "1");
        String clientId = clientId(clientName);
        if (!clientId.isEmpty()) headers.put("X-YouTube-Client-Name", clientId);
        if (!version.isEmpty()) headers.put("X-YouTube-Client-Version", version);
        String language = client == null ? "en" : client.optString("hl", "en");
        headers.put("Accept-Language", language + ",en;q=0.9");
        headers.put("X-YouTube-Bootstrap-Logged-In", "false");
        String visitorData = client == null ? "" : client.optString("visitorData", "");
        if (!visitorData.isEmpty()) headers.put("X-Goog-EOM-Visitor-Id", visitorData);
        String defaultReferer = "MWEB".equals(clientName)
                ? "https://m.youtube.com/" : "https://www.youtube.com/";
        headers.put("Referer", client == null
                ? defaultReferer : client.optString("originalUrl", defaultReferer));
        headers.put("Accept", "*/*");
        // A signed-in session (see YouTubeAuth) goes with the web clients, the ones a browser
        // signs in with; the app clients (ANDROID, IOS...) would need an OAuth token instead.
        if (YouTubeAuth.signedIn() && ("WEB".equals(clientName) || "MWEB".equals(clientName))) {
            YouTubeAuth.sign(headers, "MWEB".equals(clientName)
                    ? "https://m.youtube.com" : "https://www.youtube.com");
            headers.put("X-YouTube-Bootstrap-Logged-In", "true");
        }
        // The signed TV client of PlayerLookup (5.x); the unsigned 2.x TV profile stays unsigned.
        if (YouTubeAuth.signedIn() && "TVHTML5".equals(clientName) && version.startsWith("5.")) {
            YouTubeAuth.sign(headers, "https://www.youtube.com");
            headers.put("X-YouTube-Bootstrap-Logged-In", "true");
        }
        if (extraHeaders != null) headers.putAll(extraHeaders);

        if (userAgent == null || userAgent.trim().isEmpty()) {
            userAgent = configuredUserAgent(config);
        }
        if ("Mozilla/5.0".equals(userAgent.trim())) {
            userAgent = "ANDROID".equals(clientName)
                    ? "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 "
                            + "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                    : DEFAULT_WEB_USER_AGENT;
        }

        String response = HttpClient.postJson(url.toString(), payload.toString(), userAgent, headers,
                connectTimeout, readTimeout);
        JSONObject result = new JSONObject(response);
        if (result.has("error")) {
            throw new IOException("YouTube Innertube " + endpoint + " returned an error: "
                    + result.opt("error"));
        }
        return result;
    }

    private static String configuredUserAgent(Config config) {
        String userAgent = config.getString("user_agent", DEFAULT_WEB_USER_AGENT);
        return userAgent.trim().isEmpty() || "Mozilla/5.0".equals(userAgent.trim())
                || userAgent.contains("Chrome/131.0.0.0")
                ? DEFAULT_WEB_USER_AGENT : userAgent;
    }

    private static String clientId(String clientName) {
        if ("WEB".equals(clientName)) return "1";
        if ("MWEB".equals(clientName)) return "2";
        if ("ANDROID".equals(clientName)) return "3";
        return "";
    }

    /**
     * A feed of the signed-in account (FEwhat_to_watch: its recommendations, FEsubscriptions: the
     * newest uploads of its channels); empty when not signed in or when YouTube gave nothing.
     */
    /** Marks a browse request's params as a Home chip; the rest is YouTube's continuation token. */
    static final String CHIP_PARAMS = "vtpchip:";
    static final String RELATED_CHIP = "vtprc:";
    /** Longest video the Shorts chips keep (the same limit the Shorts tab uses). */
    static final int SHORTS_MAX_SECONDS = 60;
    /** The Shorts chip of the Subscriptions page (browse params). */
    static final String SHORTS_BROWSE_PARAMS = "vtpshorts";
    /** The Shorts chip of Search: searchEndpoint params, base64 of "vtshorts". */
    static final String SHORTS_SEARCH_PARAMS = "dnRzaG9ydHM=";
    /** Query prefix inside a search continuation token that keeps the Shorts filter. */
    static final String SHORTS_QUERY_PREFIX = "vtshorts:";

    /** Only the videos of at most {@link #SHORTS_MAX_SECONDS}: what the Shorts chips show. */
    static List<Video> onlyShorts(List<Video> videos) {
        List<Video> out = new ArrayList<Video>();
        if (videos == null) return out;
        for (Video v : videos) {
            int seconds = v.duration == null || v.duration.isEmpty() ? 0 : durationSecondsPublic(v.duration);
            if (seconds > 0 && seconds <= SHORTS_MAX_SECONDS) out.add(v);
        }
        return out;
    }
    /** Chip token prefix of the default category chips (no YouTube chips): "cat:Music". */
    static final String CATEGORY_CHIP = "cat:";

    private static volatile List<String[]> sHomeChips = new ArrayList<String[]>();

    /** {label, token} of the chips on the last Home feed YouTube answered with. */
    static List<String[]> homeChips() {
        return sHomeChips;
    }

    private static void collectChips(Object node, List<String[]> out) {
        if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.length(); i++) collectChips(array.opt(i), out);
        } else if (node instanceof JSONObject) {
            JSONObject object = (JSONObject) node;
            JSONObject chip = object.optJSONObject("chipCloudChipRenderer");
            if (chip != null) {
                JSONObject text = chip.optJSONObject("text");
                JSONObject tap = chip.optJSONObject("navigationEndpoint");
                JSONObject command = tap == null ? null : tap.optJSONObject("continuationCommand");
                if (text != null && command != null) {
                    String label = text.optString("simpleText", "");
                    JSONArray runs = text.optJSONArray("runs");
                    if (label.isEmpty() && runs != null && runs.length() > 0) {
                        label = runs.optJSONObject(0).optString("text", "");
                    }
                    String token = command.optString("token", "");
                    // v115: YouTube's "Custom feed" chip is left out of every chip row.
                    boolean customFeed = label.trim().toLowerCase(Locale.US).startsWith("custom feed");
                    if (!label.isEmpty() && !token.isEmpty() && !customFeed) out.add(new String[]{label, token});
                }
                return;
            }
            java.util.Iterator<String> keys = object.keys();
            while (keys.hasNext()) collectChips(object.opt(keys.next()), out);
        }
    }

    private static void rememberChips(JSONObject response) {
        List<String[]> chips = new ArrayList<String[]>();
        collectChips(response, chips);
        android.util.Log.i("YouTubeAuth", "Home chips: " + chips.size());
        sHomeChips = chips;
    }

    private static final java.util.Map<String, List<String[]>> RELATED_CHIPS =
            new java.util.concurrent.ConcurrentHashMap<String, List<String[]>>();

    /** {label, token} of the chips YouTube gave over a video's related list; may be empty. */
    static List<String[]> relatedChips(String videoId) {
        List<String[]> chips = RELATED_CHIPS.get(videoId);
        return chips == null ? new ArrayList<String[]>() : chips;
    }

    private static void rememberRelatedChips(String videoId, JSONObject node) {
        List<String[]> chips = new ArrayList<String[]>();
        collectChips(node, chips);
        android.util.Log.i("YouTubeAuth", "Related chips of " + videoId + ": " + chips.size());
        if (!chips.isEmpty()) RELATED_CHIPS.put(videoId, chips);
    }

    /** The videos behind one Home or watch-page chip. */
    static List<Video> chipFeed(String token, int limit, Config config, String region) {
        return chipFeed("browse", token, limit, config, region);
    }

    static List<Video> chipFeed(String endpoint, String token, int limit, Config config, String region) {
        return BlockList.filter(chipFeedUnfiltered(endpoint, token, limit, config, region));
    }

    private static List<Video> chipFeedUnfiltered(String endpoint, String token, int limit, Config config, String region) {
        try {
            JSONObject response = post(endpoint, context(config, region).put("continuation", token), config);
            return completeFeedVideos(collectVideos(response, limit));
        } catch (Exception e) {
            android.util.Log.w("YouTubeAuth", "Home chip unavailable: " + e);
            return new ArrayList<Video>();
        }
    }

    static List<Video> accountFeed(String browseId, int limit, Config config) {
        return accountFeed(browseId, limit, config, null);
    }

    static List<Video> accountFeed(String browseId, int limit, Config config, String region) {
        // Settings > Date filter: Subscriptions as they were at the cutoff date.
        if ("FEsubscriptions".equals(browseId) && DateFilter.active() && YouTubeAuth.signedIn()) {
            List<Video> around = DateFilter.subscriptionsAround(limit, config);
            if (!around.isEmpty()) return around;
        }
        List<Video> found = accountFeedUnfiltered(browseId, limit, config, region);
        // The other feeds are the account's own lists, which stay whole.
        if ("FEwhat_to_watch".equals(browseId)) return DateFilter.home(found, limit, config);
        if ("FEsubscriptions".equals(browseId)) {
            return DateFilter.backfill(BlockList.filter(found), DateFilter.homeSeeds(), limit, config);
        }
        return DateFilter.filterResolving(found, config, 40);
    }

    private static List<Video> accountFeedUnfiltered(String browseId, int limit, Config config, String region) {
        if (!YouTubeAuth.signedIn()) return new ArrayList<Video>();
        try {
            JSONObject response = post("browse", context(config, region).put("browseId", browseId), config);
            if ("FEwhat_to_watch".equals(browseId)) rememberChips(response);
            return completeFeedVideos(collectVideos(response, limit));
        } catch (Exception e) {
            android.util.Log.w("YouTubeAuth", "feed " + browseId + " failed: " + e);
            return new ArrayList<Video>();
        }
    }

    /**
     * The actual Home recommendations returned by FEwhat_to_watch. Unlike the legacy
     * most-popular chart, this endpoint is the Home feed for both signed-in and anonymous
     * visitors; YouTube can personalise it from the visitor/session context. Keep the order
     * supplied by YouTube and flatten only video entries because the 15.33.34 client renders
     * the classic video-with-context cards itself.
     */
    /** A page of Home with the date filter on; the recommendations are only read for the first. */
    static RelatedPage datedHome(int offset, Config config, String region) {
        List<Video> recommended = null;
        if (offset == 0) {
            recommended = accountFeedUnfiltered("FEwhat_to_watch", 30, config, region);
            if (recommended.isEmpty()) recommended = homeRecommendationsUnfiltered(30, config, region);
        }
        return DateFilter.homePage(recommended, offset, DateFilter.BATCH, config);
    }

    static List<Video> homeRecommendations(int limit, Config config) {
        return homeRecommendations(limit, config, null);
    }

    static List<Video> homeRecommendations(int limit, Config config, String region) {
        return DateFilter.home(homeRecommendationsUnfiltered(limit, config, region), limit, config);
    }

    private static List<Video> homeRecommendationsUnfiltered(int limit, Config config, String region) {
        try {
            JSONObject response = post("browse", context(config, region).put("browseId", "FEwhat_to_watch"), config);
            rememberChips(response);
            List<Video> videos = completeFeedVideos(collectVideos(response, limit));
            android.util.Log.i("YouTubeAuth", "Home recommendations: " + videos.size()
                    + " valid video cards from FEwhat_to_watch");
            return videos;
        } catch (Exception e) {
            android.util.Log.w("YouTubeAuth", "Home recommendations unavailable: " + e);
            return new ArrayList<Video>();
        }
    }

    /** One entry of the account's notification inbox, as youtube.com's notificationRenderer gives it. */
    static final class Notification {
        String id = "";
        /** The whole message, e.g. "Channel uploaded: Title" or "Channel uploaded 2 new videos". */
        String message = "";
        /** The sent-time text, e.g. "3 hours ago". */
        String time = "";
        String thumbnail = "";
        String avatar = "";
        /** What a tap opens: a video, or else a browse page (a channel); both empty for none. */
        String videoId = "";
        String browseId = "";
        /** The comment a tap opens (the "lc" of the link): \"\" none, \"Ugx..\" a comment, \"Ugx...x\" a reply. */
        String commentId = "";
    }

    private static long sUnseenAt = 0;
    private static int sUnseen = 0;

    /**
     * How many notifications the signed-in account has not seen (youtube.com's
     * notification/get_unseen_count -> unseenCount), 0 when signed out or on a failure. Cached for
     * 30 seconds because the apps poll it often.
     */
    static synchronized int unseenNotificationCount(Config config) {
        if (!YouTubeAuth.signedIn()) return 0;
        long now = System.currentTimeMillis();
        if (now - sUnseenAt < 30000L) return sUnseen;
        try {
            JSONObject response = post("notification/get_unseen_count", context(config), config);
            sUnseen = Math.max(0, response.optInt("unseenCount", 0));
            sUnseenAt = now;
        } catch (Exception e) {
            android.util.Log.w("YouTubeAuth", "unseen count failed: " + e);
        }
        return sUnseen;
    }

    /** Forget the cached count (after the inbox was opened, which marks everything seen). */
    static synchronized void resetUnseenNotificationCount() {
        sUnseenAt = 0;
        sUnseen = 0;
    }

    /**
     * The account's notifications (youtube.com's notification/get_notification_menu), newest first.
     * Every notificationRenderer is kept, video or not, because the app draws its own rows.
     */
    static List<Notification> notificationInbox(int limit, Config config) {
        List<Notification> items = new ArrayList<Notification>();
        if (!YouTubeAuth.signedIn()) return items;
        try {
            JSONObject payload = context(config)
                    .put("notificationsMenuRequestType", "NOTIFICATIONS_MENU_REQUEST_TYPE_INBOX");
            JSONObject response = post("notification/get_notification_menu", payload, config);
            collectNotifications(response, items, limit, new java.util.HashSet<String>());
            if (items.isEmpty()) android.util.Log.i("YouTubeAuth", "notifications: none in the answer");
        } catch (Exception e) {
            android.util.Log.w("YouTubeAuth", "notifications failed: " + e);
        }
        return items;
    }

    private static final java.util.regex.Pattern VIDEO_ID = java.util.regex.Pattern.compile("[A-Za-z0-9_-]{11}");

    /** A YouTube text object as plain text: simpleText, or its runs joined. */
    private static String notificationText(JSONObject holder) {
        if (holder == null) return "";
        String simple = holder.optString("simpleText", "");
        if (!simple.isEmpty()) return simple.trim();
        JSONArray runs = holder.optJSONArray("runs");
        if (runs == null) return "";
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < runs.length(); i++) {
            JSONObject run = runs.optJSONObject(i);
            if (run != null) text.append(run.optString("text", ""));
        }
        return text.toString().trim();
    }

    /** The video a notification opens: "" when it opens something else (a comment, a post, a channel). */
    private static String notificationVideoId(JSONObject renderer) {
        JSONObject endpoint = renderer.optJSONObject("navigationEndpoint");
        if (endpoint == null) return "";
        JSONObject watch = endpoint.optJSONObject("watchEndpoint");
        String id = watch == null ? "" : watch.optString("videoId", "");
        if (id.isEmpty()) {
            JSONObject reel = endpoint.optJSONObject("reelWatchEndpoint");
            id = reel == null ? "" : reel.optString("videoId", "");
        }
        if (id.isEmpty()) {
            JSONObject meta = endpoint.optJSONObject("commandMetadata");
            meta = meta == null ? null : meta.optJSONObject("webCommandMetadata");
            String url = meta == null ? "" : meta.optString("url", "");
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("(?:[?&]v=|/shorts/)([A-Za-z0-9_-]{11})").matcher(url);
            if (m.find()) id = m.group(1);
        }
        return VIDEO_ID.matcher(id).matches() ? id : "";
    }

    private static final java.util.regex.Pattern COMMENT_LINK =
            java.util.regex.Pattern.compile("[?&]lc=([A-Za-z0-9_.-]+)");

    /** The comment id of a notification about a comment or a reply, \"\" for any other. */
    private static String notificationCommentId(JSONObject renderer) {
        JSONObject endpoint = renderer.optJSONObject("navigationEndpoint");
        if (endpoint == null) return "";
        JSONObject meta = endpoint.optJSONObject("commandMetadata");
        meta = meta == null ? null : meta.optJSONObject("webCommandMetadata");
        String url = meta == null ? "" : meta.optString("url", "");
        java.util.regex.Matcher m = COMMENT_LINK.matcher(url);
        return m.find() ? m.group(1) : "";
    }

    /** The page a notification opens when it is not a video: a channel (UC...) or another browse id. */
    private static String notificationBrowseId(JSONObject renderer) {
        JSONObject endpoint = renderer.optJSONObject("navigationEndpoint");
        if (endpoint == null) return "";
        JSONObject browse = endpoint.optJSONObject("browseEndpoint");
        String id = browse == null ? "" : browse.optString("browseId", "");
        if (id.isEmpty()) {
            JSONObject meta = endpoint.optJSONObject("commandMetadata");
            meta = meta == null ? null : meta.optJSONObject("webCommandMetadata");
            String url = meta == null ? "" : meta.optString("url", "");
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("/channel/(UC[A-Za-z0-9_-]{22})").matcher(url);
            if (m.find()) id = m.group(1);
        }
        return id;
    }

    private static void collectNotifications(Object node, List<Notification> out, int limit,
                                             java.util.Set<String> seen) {
        if (out.size() >= limit) return;
        if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.length() && out.size() < limit; i++) {
                collectNotifications(array.opt(i), out, limit, seen);
            }
        } else if (node instanceof JSONObject) {
            JSONObject object = (JSONObject) node;
            JSONObject renderer = object.optJSONObject("notificationRenderer");
            if (renderer != null) {
                Notification item = new Notification();
                item.id = renderer.optString("notificationId", "");
                item.message = notificationText(renderer.optJSONObject("shortMessage"));
                item.time = notificationText(renderer.optJSONObject("sentTimeText"));
                item.thumbnail = lastThumbnail(renderer.optJSONObject("videoThumbnail"));
                item.avatar = lastThumbnail(renderer.optJSONObject("thumbnail"));
                item.videoId = notificationVideoId(renderer);
                if (item.videoId.isEmpty()) item.browseId = notificationBrowseId(renderer);
                item.commentId = notificationCommentId(renderer);
                String key = item.id.isEmpty() ? item.message + "|" + item.time : item.id;
                if (!item.message.isEmpty() && seen.add(key)) out.add(item);
                return;
            }
            java.util.Iterator<String> keys = object.keys();
            while (keys.hasNext() && out.size() < limit) {
                collectNotifications(object.opt(keys.next()), out, limit, seen);
            }
        }
    }

    private static String lastThumbnail(JSONObject holder) {
        JSONArray list = holder == null ? null : holder.optJSONArray("thumbnails");
        if (list == null || list.length() == 0) return "";
        JSONObject last = list.optJSONObject(list.length() - 1);
        return last == null ? "" : last.optString("url", "");
    }

    /**
     * The channels the signed-in account subscribes to, as youtube.com's guide lists them (every
     * guideEntryRenderer that opens a UC... channel): {id, name, avatar}, guide order.
     */
    static List<String[]> subscribedChannels(Config config) {
        List<String[]> all = subscribedChannelsAll(config);
        // Settings > Date filter: subscribed channels created after the cutoff are not listed.
        List<String[]> shown = DateFilter.active() ? DateFilter.filterChannels(all, config) : all;
        return CountryFilter.active() ? CountryFilter.filterChannels(shown, config) : shown;
    }

    static List<String[]> subscribedChannelsAll(Config config) {
        List<String[]> channels = new ArrayList<String[]>();
        if (!YouTubeAuth.signedIn()) return channels;
        List<String[]> cached = subscribedCache;
        if (cached != null && System.currentTimeMillis() - subscribedAt < ACCOUNT_LISTS_TTL) {
            return new ArrayList<String[]>(cached);
        }
        try {
            JSONObject guide = post("guide", context(config), config);
            collectGuideChannels(guide, channels, new java.util.HashSet<String>());
            AccountActions.setSubscriptions(channels);
            if (!channels.isEmpty()) {
                subscribedCache = new ArrayList<String[]>(channels);
                subscribedAt = System.currentTimeMillis();
            }
        } catch (Exception e) {
            android.util.Log.w("YouTubeAuth", "subscribed channels failed: " + e);
        }
        return channels;
    }

    /**
     * The account's channel list and playlists are kept for a few minutes: the Subscriptions
     * feed, the channel pages and the Library each asked youtube.com for them again. Subscribing,
     * unsubscribing and changing a playlist drop them (forgetAccountLists).
     */
    private static final long ACCOUNT_LISTS_TTL = 5L * 60 * 1000;
    private static volatile List<String[]> subscribedCache;
    private static volatile long subscribedAt;
    private static volatile List<String[]> playlistsCache;
    private static volatile long playlistsAt;

    private static volatile List<Video> historyCache;
    private static volatile long historyAt;

    static void forgetAccountLists() {
        subscribedCache = null;
        playlistsCache = null;
        historyCache = null;
    }

    /**
     * The account's watch history (youtube.com's FEhistory), newest first, with how far it got
     * into each video: the Library's Recent shelf. Empty when not signed in or when YouTube gave
     * nothing. Kept for a few minutes like the playlists.
     */
    static void dropHistory() {
        historyCache = null;
    }

    /** What the account watched, whatever its date: only its words are used, to find older videos. */
    static List<Video> historyForSeeds(Config config) {
        return accountFeedUnfiltered("FEhistory", 12, config, null);
    }

    static List<Video> watchHistory(int limit, Config config) {
        List<Video> history = new ArrayList<Video>();
        if (!YouTubeAuth.signedIn()) return history;
        List<Video> cached = historyCache;
        if (cached != null && System.currentTimeMillis() - historyAt < ACCOUNT_LISTS_TTL) {
            return new ArrayList<Video>(cached.subList(0, Math.min(limit, cached.size())));
        }
        try {
            JSONObject page = post("browse", context(config).put("browseId", "FEhistory"), config);
            for (Video video : collectVideos(page, 40)) {
                // Shorts and removed videos come without a channel; the shelf cannot draw them.
                if (!isValidVideoId(video.id) || video.title.trim().isEmpty()) continue;
                if (video.thumbnail.trim().isEmpty()) {
                    video.thumbnail = "https://i.ytimg.com/vi/" + video.id + "/hqdefault.jpg";
                }
                history.add(video);
            }
            // Settings > Date filter: History cards carry no upload date, so it is looked up.
            history = CountryFilter.filterVideos(DateFilter.filterResolving(history, config, 40), config, 40);
            if (!history.isEmpty()) {
                historyCache = new ArrayList<Video>(history);
                historyAt = System.currentTimeMillis();
            }
        } catch (Exception e) {
            android.util.Log.w("YouTubeAuth", "history failed: " + e);
        }
        return new ArrayList<Video>(history.subList(0, Math.min(limit, history.size())));
    }

    private static final java.util.regex.Pattern LOCKUP_VIDEO_COUNT =
            java.util.regex.Pattern.compile("\"text\":\"([\\d,.\\s]+)\\s*videos?\"");
    private static final java.util.regex.Pattern LOCKUP_THUMBNAIL =
            java.util.regex.Pattern.compile("\"url\":\"(https:[^\"]+)\"");

    private static void collectGuideChannels(Object node, List<String[]> out, java.util.Set<String> seen) {
        if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.length(); i++) collectGuideChannels(array.opt(i), out, seen);
            return;
        }
        if (!(node instanceof JSONObject)) return;
        JSONObject object = (JSONObject) node;
        JSONObject entry = object.optJSONObject("guideEntryRenderer");
        if (entry != null) {
            String id = entry.optJSONObject("navigationEndpoint") == null ? ""
                    : entry.optJSONObject("navigationEndpoint").optJSONObject("browseEndpoint") == null ? ""
                    : entry.optJSONObject("navigationEndpoint").optJSONObject("browseEndpoint").optString("browseId", "");
            if (id.startsWith("UC") && seen.add(id)) {
                String name = entry.optJSONObject("formattedTitle") != null
                        ? entry.optJSONObject("formattedTitle").optString("simpleText", "") : "";
                if (name.isEmpty()) name = entry.optString("title", "");
                String avatar = "";
                JSONObject thumbnail = entry.optJSONObject("thumbnail");
                JSONArray thumbs = thumbnail == null ? null : thumbnail.optJSONArray("thumbnails");
                if (thumbs != null && thumbs.length() > 0) {
                    avatar = thumbs.optJSONObject(thumbs.length() - 1).optString("url", "");
                    if (avatar.startsWith("//")) avatar = "https:" + avatar;
                }
                out.add(new String[]{id, name, avatar});
            }
        }
        java.util.Iterator<String> keys = object.keys();
        while (keys.hasNext()) collectGuideChannels(object.opt(keys.next()), out, seen);
    }

    /**
     * The signed-in account's playlists as youtube.com's Playlists page lists them
     * (FEplaylist_aggregation, lockupViewModel entries): {id, title, video count, thumbnail}, with
     * Watch later and Liked videos first.
     */
    static List<String[]> accountPlaylists(Config config) {
        List<String[]> playlists = new ArrayList<String[]>();
        if (!YouTubeAuth.signedIn()) return playlists;
        List<String[]> cached = playlistsCache;
        if (cached != null && System.currentTimeMillis() - playlistsAt < ACCOUNT_LISTS_TTL) {
            return new ArrayList<String[]>(cached);
        }
        try {
            JSONObject page = post("browse", context(config).put("browseId", "FEplaylist_aggregation"), config);
            List<JSONObject> lockups = new ArrayList<JSONObject>();
            collectKey(page, "lockupViewModel", lockups);
            for (JSONObject lockup : lockups) {
                String id = lockup.optString("contentId", "");
                if (id.isEmpty() || !"LOCKUP_CONTENT_TYPE_PLAYLIST".equals(lockup.optString("contentType"))) continue;
                JSONObject metadata = lockup.optJSONObject("metadata");
                JSONObject lockupMetadata = metadata == null ? null : metadata.optJSONObject("lockupMetadataViewModel");
                JSONObject title = lockupMetadata == null ? null : lockupMetadata.optJSONObject("title");
                String image = String.valueOf(lockup.optJSONObject("contentImage"));
                java.util.regex.Matcher count = LOCKUP_VIDEO_COUNT.matcher(image);
                java.util.regex.Matcher thumb = LOCKUP_THUMBNAIL.matcher(image);
                String[] entry = {id, title == null ? id : title.optString("content", id),
                        count.find() ? count.group(1).replaceAll("[^0-9]", "") : "",
                        thumb.find() ? thumb.group(1).replace("\\/", "/") : ""};
                if (id.equals("WL") || id.equals("LL")) {
                    playlists.add(id.equals("WL") ? 0 : Math.min(1, playlists.size()), entry);
                } else {
                    playlists.add(entry);
                }
            }
            if (!playlists.isEmpty()) {
                playlistsCache = new ArrayList<String[]>(playlists);
                playlistsAt = System.currentTimeMillis();
            }
        } catch (Exception e) {
            android.util.Log.w("YouTubeAuth", "playlists failed: " + e);
        }
        return playlists;
    }

    private static void collectKey(Object node, String key, List<JSONObject> out) {
        if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.length(); i++) collectKey(array.opt(i), key, out);
        } else if (node instanceof JSONObject) {
            JSONObject object = (JSONObject) node;
            JSONObject found = object.optJSONObject(key);
            if (found != null) out.add(found);
            java.util.Iterator<String> keys = object.keys();
            while (keys.hasNext()) {
                String name = keys.next();
                if (!name.equals(key)) collectKey(object.opt(name), key, out);
            }
        }
    }

    static JSONObject request(String endpoint, JSONObject payload, Config config) throws Exception {
        return post(endpoint, payload, config);
    }

    static JSONObject request(String endpoint, JSONObject payload, Config config, String userAgent)
            throws Exception {
        return post(endpoint, payload, config, userAgent);
    }

    static JSONObject request(String endpoint, JSONObject payload, Config config, String userAgent,
                              java.util.Map<String, String> headers) throws Exception {
        return post(endpoint, payload, config, userAgent, headers);
    }

    static JSONObject requestFast(String endpoint, JSONObject payload, Config config) throws Exception {
        return post(endpoint, payload, config, null, 1200, 2500);
    }

    static String browseContinuation(String browseId, String params) throws IOException {
        ByteArrayOutputStream browseNavigation = new ByteArrayOutputStream();
        writeProtoString(browseNavigation, 2, browseId);
        writeProtoString(browseNavigation, 3, params);

        ByteArrayOutputStream continuation = new ByteArrayOutputStream();
        writeProtoMessage(continuation, 80226972, browseNavigation.toByteArray());
        String base64 = Base64.encodeToString(continuation.toByteArray(), Base64.NO_WRAP);
        return URLEncoder.encode(base64, "UTF-8");
    }

    private static JSONObject commentRequestContext(Config config, String videoId) throws JSONException {
        JSONObject requestContext = InnertubeEndpoint.context(config);
        JSONObject client = requestContext.getJSONObject("context").getJSONObject("client")
                .put("clientScreen", "WATCH")
                .put("originalUrl", "https://www.youtube.com/watch?v=" + videoId);
        return requestContext;
    }

    private static String initialCommentsContinuation(String videoId, boolean newest) throws IOException {
        ByteArrayOutputStream commentsRequest = new ByteArrayOutputStream();

        ByteArrayOutputStream videoMessage = new ByteArrayOutputStream();
        writeProtoString(videoMessage, 2, videoId);
        writeProtoMessage(commentsRequest, 2, videoMessage.toByteArray());
        writeProtoVarintField(commentsRequest, 3, 6);

        ByteArrayOutputStream commentsData = new ByteArrayOutputStream();
        writeProtoString(commentsData, 4, videoId);
        // Field 6 is the order: 0 top comments, 1 newest first.
        if (newest) writeProtoVarintField(commentsData, 6, 1);
        writeProtoVarintField(commentsData, 15, 2);

        ByteArrayOutputStream commentsSection = new ByteArrayOutputStream();
        writeProtoMessage(commentsSection, 4, commentsData.toByteArray());
        writeProtoString(commentsSection, 8, "comments-section");
        writeProtoMessage(commentsRequest, 6, commentsSection.toByteArray());

        String base64 = Base64.encodeToString(commentsRequest.toByteArray(), Base64.NO_WRAP);
        return URLEncoder.encode(base64, "UTF-8");
    }

    private static void writeProtoString(ByteArrayOutputStream output, int field, String value)
            throws IOException {
        writeProtoMessage(output, field, value.getBytes("UTF-8"));
    }

    private static void writeProtoMessage(ByteArrayOutputStream output, int field, byte[] value)
            throws IOException {
        writeProtoVarint(output, ((long) field << 3) | 2);
        writeProtoVarint(output, value.length);
        output.write(value);
    }

    private static void writeProtoVarintField(ByteArrayOutputStream output, int field, long value)
            throws IOException {
        writeProtoVarint(output, (long) field << 3);
        writeProtoVarint(output, value);
    }

    private static void writeProtoVarint(ByteArrayOutputStream output, long value) throws IOException {
        while ((value & ~0x7fL) != 0) {
            output.write((int) ((value & 0x7f) | 0x80));
            value >>>= 7;
        }
        output.write((int) value);
    }

    private static String findCommentsContinuation(JSONObject response) {
        JSONArray endpoints = response.optJSONArray("onResponseReceivedEndpoints");
        if (endpoints != null) {
            for (int i = 0; i < endpoints.length(); i++) {
                JSONObject endpoint = endpoints.optJSONObject(i);
                if (endpoint == null) continue;
                JSONObject command = endpoint.optJSONObject("reloadContinuationItemsCommand");
                if (command == null) command = endpoint.optJSONObject("appendContinuationItemsAction");
                JSONArray items = command == null ? null : command.optJSONArray("continuationItems");
                String token = continuationFromItems(items);
                if (!token.isEmpty()) return token;
            }
        }
        return findCommentContinuation(response, "");
    }

    private static String continuationFromItems(JSONArray items) {
        if (items == null) return "";
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            JSONObject renderer = item == null ? null : item.optJSONObject("continuationItemRenderer");
            JSONObject endpoint = renderer == null ? null : renderer.optJSONObject("continuationEndpoint");
            JSONObject command = endpoint == null ? null : endpoint.optJSONObject("continuationCommand");
            if (command != null) {
                String token = command.optString("token", "");
                if (!token.isEmpty()) return token;
            }
        }
        return "";
    }

    /** Time a feed request waits for extra metadata before it is answered. */
    private static final long ENRICH_BUDGET_MS = 2000;
    /**
     * Shared pool for metadata lookups. Lookups that miss the budget keep running here and fill
     * the caches, so the next request for the same videos is answered with full data at once
     * (the same idea as yt2009's video cache).
     */
    private static final ExecutorService ENRICH_POOL =
            MemoryBudget.pool("metadata", 10, Thread.NORM_PRIORITY - 1, 128);

    /**
     * Fills in metadata within {@link #ENRICH_BUDGET_MS}.
     *
     * @return true when every lookup finished in time, so the finished feed may be cached
     */
    static boolean enrichVideos(List<Video> videos, Config config, Context context) {
        if (videos.isEmpty()) return true;

        String apiKey = config.getYouTubeApiKey();
        if (!apiKey.isEmpty()) enrichVideosFromDataApi(videos, config, apiKey);
        boolean fetchFullMetadata = apiKey.isEmpty();
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(ENRICH_BUDGET_MS);

        // Each task returns the change to apply; changes are applied on this thread only.
        CompletionService<Runnable> completion = new ExecutorCompletionService<Runnable>(ENRICH_POOL);
        List<Future<Runnable>> futures = new ArrayList<Future<Runnable>>();
        int submitted = 0;
        for (Video video : videos) {
            if (!isValidVideoId(video.id)) continue;
            if (fetchFullMetadata || video.description.isEmpty()
                    || "0".equals(numericCount(video.views)) || video.channel.isEmpty()) {
                futures.add(completion.submit(new MetadataTask(video, config, context)));
                submitted++;
            }
            boolean ryd = config.getBool("ryd_enabled", false);
            if (fetchFullMetadata || ryd) {
                // With a Data API key the likes are YouTube's own; Return YouTube Dislike then
                // only adds the dislikes.
                futures.add(completion.submit(new LikesTask(video, context, ryd, fetchFullMetadata)));
                submitted++;
            }
        }

        int completed = 0;
        try {
            for (; completed < submitted; completed++) {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) break;
                Future<Runnable> future = completion.poll(remaining, TimeUnit.NANOSECONDS);
                if (future == null) break;
                try {
                    future.get().run();
                } catch (ExecutionException e) {
                    android.util.Log.w("InnertubeEndpoint", "Could not load video metadata: "
                            + e.getCause());
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        // Lookups already running finish in the background and fill the caches; queued ones are
        // dropped so they do not hold up the next page or feed.
        for (Future<Runnable> future : futures) future.cancel(false);
        return completed >= submitted;
    }

    private static void enrichVideosFromDataApi(List<Video> videos, Config config, String apiKey) {
        try {
            StringBuilder ids = new StringBuilder();
            for (Video video : videos) {
                if (video.id.isEmpty()) continue;
                if (ids.length() > 0) ids.append(',');
                ids.append(video.id);
            }
            if (ids.length() == 0) return;
            String url = "https://www.googleapis.com/youtube/v3/videos?part=snippet,statistics&id="
                    + URLEncoder.encode(ids.toString(), "UTF-8")
                    + "&key=" + URLEncoder.encode(apiKey, "UTF-8");
            JSONObject response = new JSONObject(HttpClient.getUrl(url, DEFAULT_WEB_USER_AGENT,
                    1000, 1500));
            JSONArray items = response.optJSONArray("items");
            if (items == null) return;
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.optJSONObject(i);
                if (item == null) continue;
                String id = item.optString("id", "");
                JSONObject snippet = item.optJSONObject("snippet");
                JSONObject statistics = item.optJSONObject("statistics");
                for (Video video : videos) {
                    if (!id.equals(video.id)) continue;
                    if (snippet != null) {
                        video.title = snippet.optString("title", video.title);
                        video.description = snippet.optString("description", video.description);
                        video.channel = snippet.optString("channelTitle", video.channel);
                        video.channelId = snippet.optString("channelId", video.channelId);
                        video.published = snippet.optString("publishedAt", video.published);
                    }
                    if (statistics != null) {
                        video.views = statistics.optString("viewCount", video.views);
                        video.likes = statistics.optString("likeCount", video.likes);
                    }
                    break;
                }
            }
        } catch (Exception e) {
            android.util.Log.w("InnertubeEndpoint", "Could not enrich videos with YouTube Data API", e);
        }
    }

    private static void applyPlayerMetadata(Video video, JSONObject player) {
        JSONObject details = player.optJSONObject("videoDetails");
        if (details == null) return;

        String title = details.optString("title", "");
        if (!title.isEmpty()) video.title = title;
        String description = details.optString("shortDescription", "");
        JSONObject microformat = player.optJSONObject("microformat");
        JSONObject playerMetadata = microformat == null
                ? null : microformat.optJSONObject("playerMicroformatRenderer");
        if (description.isEmpty() && playerMetadata != null) {
            description = text(playerMetadata.optJSONObject("description"));
        }
        if (!description.isEmpty()) video.description = description;

        String views = details.optString("viewCount", "");
        if (!views.isEmpty()) video.views = views;
        String duration = details.optString("lengthSeconds", "");
        if (!duration.isEmpty()) video.duration = duration;
        video.channel = details.optString("author", video.channel);
        video.channelId = details.optString("channelId", video.channelId);
        if (playerMetadata != null && video.category.isEmpty()) {
            video.category = playerMetadata.optString("category", "");
        }
        if (playerMetadata != null && !hasAbsoluteDate(video.published)) {
            String published = playerMetadata.optString("publishDate",
                    playerMetadata.optString("uploadDate", ""));
            if (!published.isEmpty()) video.published = published;
        }
    }

    private static boolean hasAbsoluteDate(String value) {
        return value != null && value.matches("\\d{4}-\\d{2}-\\d{2}.*");
    }

    /** Loads feed metadata in the background; the returned change is applied by the caller. */
    private static final class MetadataTask implements Callable<Runnable> {
        private final Video video;
        private final Config config;
        private final Context context;

        MetadataTask(Video video, Config config, Context context) {
            this.video = video;
            this.config = config;
            this.context = context;
        }

        @Override
        public Runnable call() throws Exception {
            return new ApplyMetadata(video, PlayerLookup.fetchUploadMetadata(video.id, config, context));
        }
    }

    private static final class ApplyMetadata implements Runnable {
        private final Video video;
        private final JSONObject metadata;

        ApplyMetadata(Video video, JSONObject metadata) {
            this.video = video;
            this.metadata = metadata;
        }

        @Override
        public void run() {
            applyPlayerMetadata(video, metadata);
        }
    }

    private static final class LikesTask implements Callable<Runnable> {
        private final Video video;
        private final Context context;
        private final boolean ryd;
        private final boolean likes;

        LikesTask(Video video, Context context, boolean ryd) {
            this(video, context, ryd, true);
        }

        /** {@code likes} false: only the dislikes are wanted (the likes came from the Data API). */
        LikesTask(Video video, Context context, boolean ryd, boolean likes) {
            this.video = video;
            this.context = context;
            this.ryd = ryd;
            this.likes = likes;
        }

        @Override
        public Runnable call() throws Exception {
            return new ApplyLikes(video, fetchRydLikes(video.id, context), ryd, likes);
        }
    }

    private static final class ApplyLikes implements Runnable {
        private final Video video;
        private final String counts;
        private final boolean ryd;
        private final boolean likes;

        ApplyLikes(Video video, String counts, boolean ryd, boolean likes) {
            this.video = video;
            this.counts = counts;
            this.ryd = ryd;
            this.likes = likes;
        }

        @Override
        public void run() {
            if (counts.isEmpty()) return;
            String[] parts = counts.split("\t", -1);
            if (likes && !parts[0].isEmpty()) video.likes = parts[0];
            // Dislikes only when the Return YouTube Dislike option is on; off means zero.
            if (ryd && parts.length > 1 && !parts[1].isEmpty()) video.dislikes = parts[1];
        }
    }

    private static final java.util.Map<String, String> RYD_MEMORY =
            java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<String, String>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, String> eldest) {
                    return size() > MemoryBudget.entries(512);
                }
            });

    /**
     * gd:rating from likes and dislikes, the way the old site turned them into stars: a like is
     * 5, a dislike 1. The apps of 2009-2012 draw the stars (or the like bar) from it.
     */
    static String gdRating(String likesText, String dislikesText) {
        long likes = 0;
        long dislikes = 0;
        try { likes = Long.parseLong(numericCount(likesText)); } catch (NumberFormatException ignored) { }
        try { dislikes = Long.parseLong(numericCount(dislikesText)); } catch (NumberFormatException ignored) { }
        long raters = likes + dislikes;
        double average = raters == 0 ? 5 : 1 + 4.0 * likes / raters;
        return "<gd:rating average='" + String.format(Locale.US, "%.2f", average)
                + "' max='5' min='1' numRaters='" + raters
                + "' rel='http://schemas.google.com/g/2005#overall'/>";
    }

    /** The dislike counts of some videos from Return YouTube Dislike, read side by side. */
    static java.util.Map<String, String> rydDislikes(List<String> videoIds, final Context context,
                                                     long budgetMs) {
        java.util.Map<String, String> result = new java.util.HashMap<String, String>();
        java.util.Map<String, Future<String>> pending = new java.util.LinkedHashMap<String, Future<String>>();
        for (final String id : videoIds) {
            if (!isValidVideoId(id) || pending.containsKey(id)) continue;
            pending.put(id, ENRICH_POOL.submit(new RydTask(id, context)));
        }
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(budgetMs);
        for (java.util.Map.Entry<String, Future<String>> entry : pending.entrySet()) {
            try {
                long left = Math.max(1, TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime()));
                String counts = entry.getValue().get(left, TimeUnit.MILLISECONDS);
                String[] parts = counts.split("\t", -1);
                if (parts.length > 1 && !parts[1].isEmpty()) result.put(entry.getKey(), parts[1]);
            } catch (Exception ignored) {
            }
        }
        return result;
    }

    private static final class RydTask implements Callable<String> {
        private final String videoId;
        private final Context context;

        RydTask(String videoId, Context context) {
            this.videoId = videoId;
            this.context = context;
        }

        @Override
        public String call() throws Exception {
            return fetchRydLikes(videoId, context);
        }
    }

    /** The like and dislike counts from Return YouTube Dislike, as "likes\tdislikes". */
    private static String fetchRydLikes(String videoId, Context context) throws Exception {
        String remembered = RYD_MEMORY.get(videoId);
        if (remembered != null) return remembered;
        String counts = fetchRydLikesUncached(videoId, context);
        RYD_MEMORY.put(videoId, counts);
        return counts;
    }

    private static String fetchRydLikesUncached(String videoId, Context context) throws Exception {
        java.io.File cache = HttpClient.cacheFile(context.getCacheDir(), "ryd_likes_v1", videoId);
        if (HttpClient.isFresh(cache, TimeUnit.HOURS.toMillis(24))) {
            JSONObject cached = new JSONObject(HttpClient.readFile(cache));
            return cached.optString("likes", "") + "\t" + cached.optString("dislikes", "");
        }
        String url = "https://returnyoutubedislikeapi.com/votes?videoId="
                + URLEncoder.encode(videoId, "UTF-8");
        JSONObject response = new JSONObject(HttpClient.getUrl(url, "ViitubeProxy/1.0",
                1000, 1500));
        if (!response.has("likes") || response.isNull("likes")) return "";
        String likes = response.optString("likes", "");
        String dislikes = response.isNull("dislikes") ? "" : response.optString("dislikes", "");
        HttpClient.writeFile(cache, new JSONObject().put("likes", likes)
                .put("dislikes", dislikes).toString());
        return likes + "\t" + dislikes;
    }

    private static boolean isTruncated(String text) {
        if (text == null) return false;
        String trimmed = text.trim();
        return trimmed.endsWith("...") || trimmed.endsWith("…");
    }

    private static List<Video> collectVideos(JSONObject root, int limit) {
        List<Video> result = new ArrayList<Video>();
        collectVideoObjects(root, result, limit);
        return result;
    }

    private static void collectVideoObjects(Object node, List<Video> result, int limit) {
        if (result.size() >= limit) return;
        if (node instanceof JSONObject) {
            JSONObject object = (JSONObject) node;
            String[] keys = {"videoRenderer", "compactVideoRenderer", "gridVideoRenderer",
                    "playlistVideoRenderer", "lockupViewModel"};
            for (String key : keys) {
                JSONObject renderer = object.optJSONObject(key);
                if (renderer != null) {
                    String id = renderer.optString("videoId", renderer.optString("contentId", ""));
                    if (isValidVideoId(id) && !containsVideo(result, id)) result.add(parseVideo(renderer));
                }
            }
            java.util.Iterator<String> names = object.keys();
            if (names != null) {
                for (int i = 0; names.hasNext() && result.size() < limit; i++) {
                    collectVideoObjects(object.opt(names.next()), result, limit);
                }
            }
        } else if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.length() && result.size() < limit; i++) {
                collectVideoObjects(array.opt(i), result, limit);
            }
        }
    }

    /** Forgets the lists and lookups kept in memory (the Clear cache button). */
    static void clearMemory() {
        synchronized (SEARCHES) {
            SEARCHES.clear();
        }
        synchronized (RELATED) {
            RELATED.clear();
        }
        synchronized (COMMENTS) {
            COMMENTS.clear();
        }
        synchronized (SEEN_COMMENTS) {
            SEEN_COMMENTS.clear();
        }
        MUSIC_CHARTS.clear();
        RYD_MEMORY.clear();
    }

    static Video parseVideo(JSONObject renderer) {
        Video video = new Video();
        JSONObject lockup = renderer.optJSONObject("lockupViewModel");
        if (lockup == null && "LOCKUP_CONTENT_TYPE_VIDEO".equals(renderer.optString("contentType", ""))) {
            lockup = renderer;
        }
        if (lockup != null) {
            Video parsed = parseLockupVideo(lockup);
            parsed.percentWatched = watchedPercent(lockup);
            return parsed;
        }

        video.id = renderer.optString("videoId", renderer.optString("contentId", ""));
        video.title = text(renderer.optJSONObject("title"));
        if (video.title.isEmpty()) video.title = runs(renderer.optJSONObject("title"));
        video.description = runs(renderer.optJSONObject("descriptionSnippet"));
        if (video.description.isEmpty()) video.description = renderer.optString("description", "");
        if (isTruncated(video.description)) video.description = "";
        video.channel = runs(renderer.optJSONObject("ownerText"));
        if (video.channel.isEmpty()) video.channel = runs(renderer.optJSONObject("shortBylineText"));
        video.channelId = findFirst(renderer, "browseId");
        video.views = text(renderer.optJSONObject("viewCountText"));
        if (video.views.isEmpty()) video.views = text(renderer.optJSONObject("shortViewCountText"));
        video.duration = text(renderer.optJSONObject("lengthText"));
        if (video.duration.isEmpty()) video.duration = renderer.optString("lengthSeconds", "");
        video.published = text(renderer.optJSONObject("publishedTimeText"));
        JSONArray videoInfo = renderer.optJSONObject("videoInfo") == null
                ? null : renderer.optJSONObject("videoInfo").optJSONArray("runs");
        if (videoInfo != null) {
            for (int i = 0; i < videoInfo.length(); i++) {
                JSONObject run = videoInfo.optJSONObject(i);
                String part = run == null ? "" : run.optString("text", "").trim();
                String normalized = part.toLowerCase(Locale.US);
                if (video.views.isEmpty() && normalized.contains("view")) video.views = part;
                else if (video.published.isEmpty() && normalized.endsWith(" ago")) video.published = part;
            }
        }
        if (video.views.isEmpty()) video.views = "0";
        video.channelAvatar = channelAvatar(renderer);
        video.thumbnail = thumbnail(renderer);
        video.description = video.description.replace("\n", " ");
        video.percentWatched = watchedPercent(renderer);
        return video;
    }

    /**
     * How far the account got into a video, from the progress bar its thumbnail carries:
     * videoRenderer's thumbnailOverlayResumePlaybackRenderer (percentDurationWatched), and the
     * lockup's thumbnailOverlayProgressBarViewModel (startPercent). 0 when there is none.
     */
    private static int watchedPercent(JSONObject renderer) {
        String found = findFirst(renderer, "percentDurationWatched");
        if (found.isEmpty()) found = findFirst(renderer, "startPercent");
        if (found.isEmpty()) return 0;
        try {
            return Math.max(0, Math.min(100, (int) Math.round(Double.parseDouble(found.trim()))));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * The channel picture a feed item carries: next to the video renderers as
     * channelThumbnailWithLinkRenderer, and in the newer view models as an avatarViewModel. It
     * is already in the answer, so the feeds need no lookup of their own for it.
     */
    private static String channelAvatar(JSONObject renderer) {
        JSONObject link = firstObject(renderer, "channelThumbnailWithLinkRenderer");
        String url = thumbnailUrl(link != null ? link.optJSONObject("thumbnail")
                : renderer.optJSONObject("channelThumbnail"));
        if (!url.isEmpty()) return url;
        JSONObject avatar = firstObject(renderer, "avatarViewModel");
        JSONObject image = avatar == null ? null : avatar.optJSONObject("image");
        JSONArray sources = image == null ? null : image.optJSONArray("sources");
        if (sources != null && sources.length() > 0) {
            JSONObject last = sources.optJSONObject(sources.length() - 1);
            if (last != null) return absoluteUrl(last.optString("url", ""));
        }
        return "";
    }

    private static String thumbnailUrl(JSONObject container) {
        JSONArray list = container == null ? null : container.optJSONArray("thumbnails");
        if (list == null || list.length() == 0) return "";
        JSONObject last = list.optJSONObject(list.length() - 1);
        return last == null ? "" : absoluteUrl(last.optString("url", ""));
    }

    static boolean isValidVideoId(String id) {
        return id != null && id.matches("[A-Za-z0-9_-]{11}");
    }

    static List<Video> completeFeedVideos(List<Video> videos) {
        List<Video> complete = new ArrayList<Video>(videos.size());
        int dropped = 0;
        for (Video video : videos) {
            if (video == null || !isValidVideoId(video.id)
                    || video.title.trim().isEmpty()
                    || video.channel.trim().isEmpty()
                    || video.channelId.trim().isEmpty()
                    || video.channel.trim().equals(video.channelId.trim())) {
                dropped++;
                continue;
            }
            if (video.thumbnail.trim().isEmpty()) {
                video.thumbnail = "https://i.ytimg.com/vi/" + video.id + "/hqdefault.jpg";
            }
            complete.add(video);
        }
        if (dropped > 0) {
            android.util.Log.w("InnertubeEndpoint", "Dropped " + dropped
                    + " incomplete or malformed video feed entr" + (dropped == 1 ? "y" : "ies"));
        }
        return complete;
    }

    private static final java.util.regex.Pattern COMPACT_COUNT =
            java.util.regex.Pattern.compile("[0-9][0-9.,]*\\s*[kmb]?");

    private static Video parseLockupVideo(JSONObject renderer) {
        Video video = new Video();
        video.id = renderer.optString("contentId", "");
        JSONObject metadata = renderer.optJSONObject("metadata");
        JSONObject lockupMetadata = metadata == null
                ? null : metadata.optJSONObject("lockupMetadataViewModel");
        JSONObject titleModel = lockupMetadata == null ? null : lockupMetadata.optJSONObject("title");
        video.title = titleModel == null ? "" : titleModel.optString("content", "");
        JSONObject contentMetadata = lockupMetadata == null
                ? null : lockupMetadata.optJSONObject("metadata");
        JSONObject metadataView = contentMetadata == null
                ? null : contentMetadata.optJSONObject("contentMetadataViewModel");
        JSONArray rows = metadataView == null ? null : metadataView.optJSONArray("metadataRows");
        List<String> metadataParts = new ArrayList<String>();
        if (rows != null) {
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                JSONArray parts = row == null ? null : row.optJSONArray("metadataParts");
                if (parts == null) continue;
                for (int j = 0; j < parts.length(); j++) {
                    JSONObject part = parts.optJSONObject(j);
                    JSONObject text = part == null ? null : part.optJSONObject("text");
                    if (text != null) {
                        String value = text.optString("content", "");
                        String linkedChannel = findFirst(text.opt("commandRuns"), "browseId");
                        if (video.channel.isEmpty() && !value.isEmpty()
                                && linkedChannel.startsWith("UC")) {
                            video.channel = value;
                            video.channelId = linkedChannel;
                        } else if (!value.isEmpty()) {
                            metadataParts.add(value);
                        }
                    }
                }
            }
        }
        if (video.channel.isEmpty() && !metadataParts.isEmpty()) {
            // Collaborations list "Channel A and Channel B" without a channel link.
            String first = metadataParts.get(0).toLowerCase(Locale.US);
            if (!first.contains(" view") && !first.contains(" ago")) video.channel = metadataParts.get(0);
        }
        for (String part : metadataParts) {
            String normalized = part.toLowerCase(Locale.US);
            if (normalized.contains(" view") || COMPACT_COUNT.matcher(normalized).matches()) {
                // "1.2M views", or the compact "207M" used for related videos
                video.views = numericCount(part);
            } else if (normalized.contains(" ago")) {
                video.published = part;
            }
        }
        if (video.channelId.isEmpty()) video.channelId = findFirst(renderer, "browseId");
        video.channelAvatar = channelAvatar(renderer);
        video.description = "";
        JSONObject contentImage = renderer.optJSONObject("contentImage");
        JSONObject thumbnailModel = contentImage == null
                ? null : contentImage.optJSONObject("thumbnailViewModel");
        JSONObject image = thumbnailModel == null ? null : thumbnailModel.optJSONObject("image");
        JSONArray sources = image == null ? null : image.optJSONArray("sources");
        if (sources != null && sources.length() > 0) {
            JSONObject last = sources.optJSONObject(sources.length() - 1);
            if (last != null) video.thumbnail = last.optString("url", "");
        }
        JSONArray overlayItems = thumbnailModel == null ? null : thumbnailModel.optJSONArray("overlays");
        if (overlayItems != null && overlayItems.length() > 0) {
            for (int i = 0; i < overlayItems.length(); i++) {
                JSONObject overlay = overlayItems.optJSONObject(i);
                if (overlay == null) continue;
                JSONObject badgeModel = overlay.optJSONObject("thumbnailOverlayBadgeViewModel");
                if (badgeModel == null) {
                    JSONObject bottomOverlay = overlay.optJSONObject("thumbnailBottomOverlayViewModel");
                    JSONArray badges = bottomOverlay == null ? null : bottomOverlay.optJSONArray("badges");
                    badgeModel = badges == null ? null : badges.optJSONObject(0);
                }
                JSONArray badges = badgeModel == null ? null : badgeModel.optJSONArray("thumbnailBadges");
                JSONObject badge = badges == null ? null : badges.optJSONObject(0);
                JSONObject badgeView = badge == null ? null : badge.optJSONObject("thumbnailBadgeViewModel");
                if (badgeView == null && badgeModel != null) {
                    badgeView = badgeModel.optJSONObject("thumbnailBadgeViewModel");
                }
                if (badgeView == null && overlay.optJSONObject("thumbnailBottomOverlayViewModel") != null) {
                    JSONObject bottomOverlay = overlay.optJSONObject("thumbnailBottomOverlayViewModel");
                    JSONArray bottomBadges = bottomOverlay.optJSONArray("badges");
                    JSONObject bottomBadge = bottomBadges == null ? null : bottomBadges.optJSONObject(0);
                    badgeView = bottomBadge == null ? null : bottomBadge.optJSONObject("thumbnailBadgeViewModel");
                }
                if (badgeView != null) {
                    video.duration = badgeView.optString("text", "");
                    break;
                }
            }
        }
        return video;
    }

    private static void collectCommentEntities(Object node, List<JSONObject> result, int limit)
            throws JSONException {
        // Today's answers keep the entities in one list; reading it directly spares a walk
        // through the whole answer (a megabyte of JSON) on every page of comments.
        if (node instanceof JSONObject) {
            JSONObject updates = ((JSONObject) node).optJSONObject("frameworkUpdates");
            JSONObject batch = updates == null ? null : updates.optJSONObject("entityBatchUpdate");
            JSONArray mutations = batch == null ? null : batch.optJSONArray("mutations");
            if (mutations != null) {
                for (int i = 0; i < mutations.length() && result.size() < limit; i++) {
                    JSONObject mutation = mutations.optJSONObject(i);
                    JSONObject payload = mutation == null ? null : mutation.optJSONObject("payload");
                    if (payload != null && payload.has("commentEntityPayload")) {
                        walkCommentEntities(payload, result, limit);
                    }
                }
                if (!result.isEmpty()) return;
            }
        }
        walkCommentEntities(node, result, limit);
    }

    private static void walkCommentEntities(Object node, List<JSONObject> result, int limit)
            throws JSONException {
        if (result.size() >= limit) return;
        if (node instanceof JSONObject) {
            JSONObject object = (JSONObject) node;
            JSONObject entity = object.optJSONObject("commentEntityPayload");
            if (entity != null) {
                JSONObject properties = entity.optJSONObject("properties");
                JSONObject author = entity.optJSONObject("author");
                JSONObject toolbar = entity.optJSONObject("toolbar");
                JSONObject content = properties == null ? null : properties.optJSONObject("content");
                String commentId = properties == null ? "" : properties.optString("commentId", "");
                if (!commentId.isEmpty() && !containsComment(result, commentId)) {
                    JSONObject normalized = new JSONObject()
                            .put("commentId", commentId)
                            .put("authorText", new JSONObject().put("simpleText",
                                    author == null ? "" : author.optString("displayName", "")))
                            .put("contentText", new JSONObject().put("simpleText",
                                    content == null ? "" : content.optString("content", "")))
                            .put("publishedAt", properties.optString("publishedTime", ""))
                            .put("author", author == null ? new JSONObject() : author)
                            .put("likeCountA11y", toolbar == null ? "" : toolbar.optString("likeCountA11y", ""))
                            .put("likeCount", toolbar == null ? "" : toolbar.optString("likeCountNotliked", ""))
                            .put("likeCountLiked", toolbar == null ? "" : toolbar.optString("likeCountLiked", ""))
                            .put("replyCount", toolbar == null ? "" : toolbar.optString("replyCount", ""))
                            .put("creatorThumbnailUrl", toolbar == null ? "" : toolbar.optString("creatorThumbnailUrl", ""));
                    result.add(normalized);
                }
            }
            java.util.Iterator<String> names = object.keys();
            if (names != null) {
                for (int i = 0; names.hasNext() && result.size() < limit; i++) {
                    walkCommentEntities(object.opt(names.next()), result, limit);
                }
            }
        } else if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.length() && result.size() < limit; i++) {
                walkCommentEntities(array.opt(i), result, limit);
            }
        }
    }

    private static boolean containsComment(List<JSONObject> comments, String id) {
        for (JSONObject comment : comments) {
            if (id.equals(comment.optString("commentId", ""))) return true;
        }
        return false;
    }

    static String buildFeed(List<Video> videos, String title, String feedId, String baseUrl) {
        return buildFeed(videos, title, feedId, baseUrl, 1, "");
    }

    static String buildFeed(List<Video> videos, String title, String feedId, String baseUrl,
                            int startIndex, String nextLink) {
        return buildFeed(videos, title, feedId, baseUrl, startIndex, nextLink, "", -1, false);
    }

    /**
     * @param extraHeader  raw XML inserted after the feed metadata (for example playlist details)
     * @param totalResults total number of results, or -1 to use the number of entries
     * @param positions    whether to add yt:position elements (playlist feeds)
     */
    static String buildFeed(List<Video> videos, String title, String feedId, String baseUrl,
                            int startIndex, String nextLink, String extraHeader,
                            int totalResults, boolean positions) {
        videos = completeFeedVideos(videos);
        StringBuilder xml = feedStart(title, feedId);
        String feedUrl = feedId;
        String basePath = feedUrl.contains("/feeds/api/videos")
            ? feedUrl.substring(0, feedUrl.indexOf("/feeds/api/videos")) + "/feeds/api/videos"
            : feedUrl;
        xml.append("<category scheme='http://schemas.google.com/g/2005#kind' term='http://gdata.youtube.com/schemas/2007#video'/>")
            .append("<logo>http://www.youtube.com/img/pic_youtubelogo_123x63.gif</logo>")
            .append("<link rel='alternate' type='text/html' href='http://www.youtube.com'/>")
            .append("<link rel='http://schemas.google.com/g/2005#feed' type='application/atom+xml' href='")
                .append(XmlUtil.escape(basePath)).append("'/>")
            .append("<link rel='http://schemas.google.com/g/2005#batch' type='application/atom+xml' href='")
                .append(XmlUtil.escape(basePath + "/batch")).append("'/>")
            .append("<author><name>YouTube/yt2009</name><uri>http://www.youtube.com/</uri></author>")
            .append("<generator version='2.0' uri='").append(XmlUtil.escape(baseUrl))
            .append("'>YouTube data API</generator>");
        xml.append("<openSearch:totalResults>")
                .append(totalResults >= 0 ? totalResults : videos.size()).append("</openSearch:totalResults>")
                .append("<openSearch:startIndex>").append(startIndex).append("</openSearch:startIndex>")
                .append("<openSearch:itemsPerPage>").append(videos.size()).append("</openSearch:itemsPerPage>");
        if (!nextLink.isEmpty()) {
            xml.append("<link rel='next' type='application/atom+xml' href='")
                    .append(XmlUtil.escape(nextLink)).append("'/>");
        }
        xml.append(extraHeader);
        int position = startIndex;
        for (Video video : videos) {
            appendVideoEntry(xml, video, baseUrl, positions ? position++ : 0);
        }
        return xml.append("</feed>").toString();
    }

    static String videoEntry(Video video, String baseUrl) {
        StringBuilder xml = new StringBuilder();
        appendVideoEntry(xml, video, baseUrl, 0);
        return xml.toString();
    }

    private static void appendVideoEntry(StringBuilder xml, Video video, String baseUrl, int position) {
        String videoUrl = baseUrl + "/feeds/api/videos/" + video.id;
        String safeId = XmlUtil.escape(video.id);
        String safeChannelId = XmlUtil.escape(video.channelId);
        String safeTitle = XmlUtil.escape(video.title);
        String safeDescription = XmlUtil.escape(video.description);
        String safeChannel = XmlUtil.escape(video.channel);
        String category = XmlUtil.escape(video.category);
        xml.append("<entry><id>").append(XmlUtil.escape(videoUrl)).append("</id>")
            .append("<youTubeId id='").append(safeId).append("'>").append(safeId).append("</youTubeId>")
            .append("<published>").append(XmlUtil.escape(DateFilter.shiftAtom(toAtomDate(video.published)))).append("</published>")
            .append("<updated>").append(XmlUtil.escape(DateFilter.shiftAtom(toAtomDate(video.published)))).append("</updated>")
            .append("<title type='text'>").append(safeTitle).append("</title>")
                .append("<content type='text'>").append(safeDescription).append("</content>")
            .append("<link rel='http://gdata.youtube.com/schemas/2007#video.related' href='")
            .append(XmlUtil.escape(videoUrl)).append("/related'/>")
            .append("<author><name>").append(safeChannel).append("</name><uri>")
            .append(XmlUtil.escape(baseUrl)).append("/feeds/api/users/").append(safeChannelId)
            .append("</uri><yt:userId>").append(safeChannelId).append("</yt:userId></author>")
            .append("<gd:comments><gd:feedLink href='").append(XmlUtil.escape(videoUrl))
            .append("/comments' countHint='0'/></gd:comments><media:group>")
            .append("<media:title>").append(safeTitle).append("</media:title>")
                .append(category.isEmpty() ? "" : "<category scheme='http://gdata.youtube.com/schemas/2007/categories.cat' label='" + category + "' term='" + category + "'/>")
                .append(category.isEmpty() ? "" : "<media:category label='" + category + "' scheme='http://gdata.youtube.com/schemas/2007/categories.cat'>" + category + "</media:category>")
            .append("<media:content url='").append(XmlUtil.escape(baseUrl)).append("/video/")
            .append(safeId).append("' type='video/3gpp' medium='video' expression='full' duration='")
            .append(durationSecondsPublic(video.duration)).append("' yt:format='3'/>")
            .append("<media:description type='plain'>").append(safeDescription).append("</media:description>")
            .append("<media:keywords>").append(safeTitle).append("</media:keywords>")
            .append("<media:player url='http://www.youtube.com/watch?v=").append(safeId).append("'/>")
                .append("<media:thumbnail yt:name='hqdefault' url='").append(XmlUtil.escape(video.thumbnail))
                .append("' height='240' width='320' time='00:00:00'/>")
            .append("<media:thumbnail yt:name='poster' url='http://i.ytimg.com/vi/").append(safeId)
            .append("/0.jpg' height='240' width='320' time='00:00:00'/>")
            .append("<media:thumbnail yt:name='default' url='http://i.ytimg.com/vi/").append(safeId)
            .append("/0.jpg' height='240' width='320' time='00:00:00'/>")
            .append("<yt:duration seconds='").append(durationSecondsPublic(video.duration)).append("'/>")
            .append("<yt:uploaded>").append(XmlUtil.escape(DateFilter.shiftAtom(toAtomDate(video.published)))).append("</yt:uploaded>")
            .append("<yt:uploaderId>").append(safeChannelId).append("</yt:uploaderId>")
            .append("<yt:videoid id='").append(safeId).append("'>").append(safeId).append("</yt:videoid>")
            .append("<youTubeId id='").append(safeId).append("'>").append(safeId).append("</youTubeId>")
            .append("<media:credit role='uploader' yt:display='").append(safeChannel)
            .append("' name='").append(safeChannelId).append("'>").append(safeChannelId)
            .append("</media:credit></media:group>").append(gdRating(video.likes, video.dislikes))
            .append("<yt:statistics favoriteCount='0' viewCount='").append(numericCount(video.views)).append("'/>")
            .append("<yt:rating numLikes='").append(numericCount(video.likes))
            .append("' numDislikes='").append(numericCount(video.dislikes)).append("'/>");
        if (position > 0) xml.append("<yt:position>").append(position).append("</yt:position>");
        xml.append("</entry>");
    }

    private static StringBuilder feedStart(String title, String id) {
        return new StringBuilder("<?xml version='1.0' encoding='UTF-8'?><feed xmlns='http://www.w3.org/2005/Atom'")
            .append(" xmlns:openSearch='http://a9.com/-/spec/opensearch/1.1/'")
            .append(" xmlns:media='http://search.yahoo.com/mrss/' xmlns:gd='http://schemas.google.com/g/2005'")
            .append(" xmlns:yt='http://gdata.youtube.com/schemas/2007'>")
            .append("<id>").append(XmlUtil.escape(id)).append("</id><title type='text'>")
            .append(XmlUtil.escape(title)).append("</title>");
    }

        static String numericCount(String value) {
            if (value == null) return "0";
            java.util.regex.Matcher matcher = java.util.regex.Pattern
                    .compile("([0-9]+(?:[.,][0-9]+)?)\\s*([kmb]?)",
                            java.util.regex.Pattern.CASE_INSENSITIVE)
                    .matcher(value.replace(",", ""));
            if (!matcher.find()) return "0";
            try {
                double count = Double.parseDouble(matcher.group(1));
                String suffix = matcher.group(2).toLowerCase(Locale.US);
                if ("k".equals(suffix)) count *= 1_000d;
                else if ("m".equals(suffix)) count *= 1_000_000d;
                else if ("b".equals(suffix)) count *= 1_000_000_000d;
                return Long.toString(Math.round(count));
            } catch (NumberFormatException ignored) {
                return "0";
            }
        }

        private static long viewCount(String value) {
            try {
                return Long.parseLong(numericCount(value));
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }

        private static String requestHost(NanoHTTPD.IHTTPSession session) {
            String host = session.getHeaders().get("host");
            return host == null || host.isEmpty() ? "127.0.0.1" : host;
        }

        private static void collectObjects(Object node, String key, List<JSONObject> result, int limit) {
        if (result.size() >= limit) return;
        if (node instanceof JSONObject) {
            JSONObject object = (JSONObject) node;
            JSONObject found = object.optJSONObject(key);
            if (found != null) result.add(found);
            java.util.Iterator<String> names = object.keys();
            if (names != null) for (int i = 0; names.hasNext() && result.size() < limit; i++)
                collectObjects(object.opt(names.next()), key, result, limit);
        } else if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.length() && result.size() < limit; i++) collectObjects(array.opt(i), key, result, limit);
        }
    }

    private static boolean containsVideo(List<Video> videos, String id) {
        for (Video video : videos) if (id.equals(video.id)) return true;
        return false;
    }

    private static String text(JSONObject value) {
        return runs(value);
    }

    private static String runs(JSONObject value) {
        if (value == null) return "";
        JSONArray runs = value.optJSONArray("runs");
        if (runs == null) return value.optString("simpleText", "");
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < runs.length(); i++) text.append(runs.optJSONObject(i) == null ? "" : runs.optJSONObject(i).optString("text", ""));
        return text.toString();
    }

    private static String thumbnail(JSONObject renderer) {
        JSONObject thumbnail = renderer.optJSONObject("thumbnail");
        JSONArray thumbs = thumbnail == null ? null : thumbnail.optJSONArray("thumbnails");
        if (thumbs == null || thumbs.length() == 0) return "";
        JSONObject last = thumbs.optJSONObject(thumbs.length() - 1);
        return last == null ? "" : last.optString("url", "");
    }

    private static String findFirst(Object node, String key) {
        if (node instanceof JSONObject) {
            JSONObject object = (JSONObject) node;
            if (object.has(key)) return object.optString(key, "");
            java.util.Iterator<String> names = object.keys();
            if (names != null) for (int i = 0; names.hasNext(); i++) {
                String found = findFirst(object.opt(names.next()), key);
                if (!found.isEmpty()) return found;
            }
        } else if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.length(); i++) {
                String found = findFirst(array.opt(i), key);
                if (!found.isEmpty()) return found;
            }
        }
        return "";
    }

    private static final java.util.regex.Pattern ISO_DURATION =
            java.util.regex.Pattern.compile("(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?");
    private static final java.util.regex.Pattern RELATIVE_AGE = java.util.regex.Pattern.compile(
            "(\\d+)\\s*(seconds?|minutes?|hours?|days?|weeks?|months?|years?|s|m|h|d|w|mo|y)\\s+ago",
            java.util.regex.Pattern.CASE_INSENSITIVE);

    static int durationSecondsPublic(String duration) {
        if (duration == null || duration.isEmpty()) return 0;
        try { return Integer.parseInt(duration); } catch (NumberFormatException ignored) { }
        int total = 0;
        java.util.regex.Matcher matcher = ISO_DURATION.matcher(duration);
        if (duration.startsWith("PT") && matcher.matches()) {
            try { total += Integer.parseInt(matcher.group(1)) * 3600; } catch (Exception ignored) { }
            try { total += Integer.parseInt(matcher.group(2)) * 60; } catch (Exception ignored) { }
            try { total += Integer.parseInt(matcher.group(3)); } catch (Exception ignored) { }
            if (total > 0) return total;
        }
        String[] parts = duration.split(":");
        try {
            if (parts.length == 3) return Integer.parseInt(parts[0]) * 3600 + Integer.parseInt(parts[1]) * 60 + Integer.parseInt(parts[2]);
            if (parts.length == 2) return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
        } catch (NumberFormatException ignored) { }
        return 0;
    }

    private static NanoHTTPD.Response atom(String body) {
        return xml(body, "application/atom+xml; charset=utf-8");
    }

    private static NanoHTTPD.Response xml(String body, String mimeType) {
        return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK, mimeType, body);
    }

    private static NanoHTTPD.Response text(NanoHTTPD.Response.IStatus status, String body) {
        return NanoHTTPD.newFixedLengthResponse(status, "text/plain; charset=utf-8", body);
    }

    private static int parseLimit(String value) {
        try {
            int limit = Integer.parseInt(value);
            return limit >= 1 && limit <= 50 ? limit : MAX_RESULTS;
        } catch (Exception ignored) {
            return MAX_RESULTS;
        }
    }

    private static String findCommentContinuation(Object node, String parentKey) {
        if (node instanceof JSONObject) {
            JSONObject object = (JSONObject) node;
            String panel = object.optString("panelIdentifier", "").toLowerCase(Locale.US);
            boolean commentSection = (parentKey != null && parentKey.toLowerCase(Locale.US).contains("comment"))
                    || object.has("commentSectionRenderer")
                    || object.has("commentThreadRenderer")
                    || panel.contains("comment");
            if (commentSection) {
                String token = object.optString("continuation", "");
                JSONObject endpoint = object.optJSONObject("continuationEndpoint");
                JSONObject command = endpoint == null ? null : endpoint.optJSONObject("continuationCommand");
                if (token.isEmpty() && command != null) token = command.optString("token", "");
                JSONObject button = object.optJSONObject("button");
                JSONObject buttonRenderer = button == null ? null : button.optJSONObject("buttonRenderer");
                JSONObject commandWrapper = buttonRenderer == null ? null : buttonRenderer.optJSONObject("command");
                JSONObject buttonContinuation = commandWrapper == null ? null : commandWrapper.optJSONObject("continuationCommand");
                if (token.isEmpty() && buttonContinuation != null) token = buttonContinuation.optString("token", "");
                if (token.isEmpty()) token = findFirst(object, "token");
                if (!token.isEmpty()) return token;
            }
            java.util.Iterator<String> names = object.keys();
            if (names != null) for (int i = 0; names.hasNext(); i++) {
                String key = names.next();
                String found = findCommentContinuation(object.opt(key), key);
                if (!found.isEmpty()) return found;
            }
        } else if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.length(); i++) {
                String found = findCommentContinuation(array.opt(i), parentKey);
                if (!found.isEmpty()) return found;
            }
        }
        return "";
    }

    private static final java.util.regex.Pattern ISO_DATE = java.util.regex.Pattern.compile(
            "(\\d{4})-(\\d{2})-(\\d{2})(?:[T ](\\d{2}):(\\d{2})(?::(\\d{2})(?:\\.(\\d{1,9}))?)?)?"
                    + "\\s*(Z|[+-]\\d{2}:?\\d{2})?");

    /**
     * Returns a date in the exact form the legacy apps parse, like yt2009's toISOString():
     * "2024-05-01T15:00:00.000Z" (UTC, milliseconds, 'Z'). YouTube's own dates such as
     * "2024-05-01T08:00:00-07:00" or "2024-05-01T15:00:00Z" are converted; relative texts
     * ("3 years ago") are approximated.
     */
    static String toAtomDate(String source) {
        java.util.regex.Matcher iso = ISO_DATE.matcher(source == null ? "" : source.trim());
        if (iso.matches()) {
            java.util.Calendar calendar = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US);
            calendar.clear();
            calendar.set(Integer.parseInt(iso.group(1)), Integer.parseInt(iso.group(2)) - 1,
                    Integer.parseInt(iso.group(3)),
                    iso.group(4) == null ? 0 : Integer.parseInt(iso.group(4)),
                    iso.group(5) == null ? 0 : Integer.parseInt(iso.group(5)),
                    iso.group(6) == null ? 0 : Integer.parseInt(iso.group(6)));
            String fraction = iso.group(7);
            if (fraction != null) {
                calendar.set(java.util.Calendar.MILLISECOND,
                        Integer.parseInt((fraction + "00").substring(0, 3)));
            }
            long time = calendar.getTimeInMillis();
            String zone = iso.group(8);
            if (zone != null && !"Z".equals(zone)) {
                String digits = zone.substring(1).replace(":", "");
                long offset = (Integer.parseInt(digits.substring(0, 2)) * 60L
                        + Integer.parseInt(digits.substring(2, 4))) * 60_000L;
                time -= zone.charAt(0) == '-' ? -offset : offset;
            }
            return ATOM_DATE.get().format(new java.util.Date(time));
        }
        long age = 0;
        java.util.regex.Matcher matcher = RELATIVE_AGE.matcher(source == null ? "" : source);
        if (matcher.find()) {
            long amount = Long.parseLong(matcher.group(1));
            String unit = matcher.group(2).toLowerCase(Locale.US);
            if (unit.startsWith("second") || "s".equals(unit)) age = amount * 1000L;
            else if (unit.startsWith("minute") || "m".equals(unit)) age = amount * 60_000L;
            else if (unit.startsWith("hour") || "h".equals(unit)) age = amount * 3_600_000L;
            else if (unit.startsWith("day") || "d".equals(unit)) age = amount * 86_400_000L;
            else if (unit.startsWith("week") || "w".equals(unit)) age = amount * 604_800_000L;
            else if (unit.startsWith("month") || "mo".equals(unit)) age = amount * 2_592_000_000L;
            else if (unit.startsWith("year") || "y".equals(unit)) age = amount * 31_536_000_000L;
        }
        return ATOM_DATE.get().format(new java.util.Date(System.currentTimeMillis() - age));
    }

    static class Video {
        String id = "";
        String title = "";
        String description = "";
        String channel = "";
        String channelId = "";
        String views = "0";
        String likes = "0";
        String dislikes = "0";
        String duration = "";
        String published = "";
        String thumbnail = "";
        String category = "";
        /** Picture of the channel, as the feed answer carried it. */
        String channelAvatar = "";
        /** How much of the video the account has watched (0-100); 0 when unknown or unwatched. */
        int percentWatched;

        Video copy() {
            Video copy = new Video();
            copy.id = id;
            copy.title = title;
            copy.description = description;
            copy.channel = channel;
            copy.channelId = channelId;
            copy.views = views;
            copy.channelAvatar = channelAvatar;
            copy.likes = likes;
            copy.dislikes = dislikes;
            copy.duration = duration;
            copy.published = published;
            copy.thumbnail = thumbnail;
            copy.category = category;
            copy.percentWatched = percentWatched;
            return copy;
        }
    }
}
