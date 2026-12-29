package com.viitube.proxy;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.net.URLDecoder;
import java.net.URLEncoder;

/** Resolves YouTube player responses and direct stream URLs. */
public class PlayerLookup {

    private static final String ANDROID_USER_AGENT =
        "com.google.android.youtube/21.29.366 (Linux; U; Android 14; en_US; Pixel 7 Build/UP1A.231005.007) gzip";
    private static final String IOS_USER_AGENT =
        "com.google.ios.youtube/20.11.6 (iPhone14,5; U; CPU iOS 18_5 like Mac OS X;)";
    private static final String WEB_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36,gzip(gfe)";
    private static final String TV_USER_AGENT =
        "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version";


    private static final PlayerProfile[] PLAYBACK_PROFILES = {
        new PlayerProfile("ANDROID", "21.29.366", ANDROID_USER_AGENT, "3", "MOBILE",
            "Android", "14", "Google", "Pixel 7", "", 34),
        new PlayerProfile("MWEB", "2.20260722.01.00", WEB_USER_AGENT, "2", "MOBILE",
            "Android", "16", "", "", "", 0),
        new PlayerProfile("IOS", "20.11.6", IOS_USER_AGENT, "5", "MOBILE",
            "iPhone", "18.5.0.22F76", "Apple", "iPhone14,5", "", 0),
        new PlayerProfile("WEB_EMBEDDED_PLAYER", "2.20260722.01.00", WEB_USER_AGENT,
            "56", "DESKTOP", "Windows", "10.0", "", "", "EMBED", 0),
        new PlayerProfile("TVHTML5", "2.20260722.01.00", WEB_USER_AGENT, "7", "",
            "", "", "", "", "", 0)
    };

    /**
     * Browser client used only when the proxy holds a signed-in session: the answer of a video
     * the account itself uploaded and set to private is only given to a signed request, and
     * InnertubeEndpoint signs WEB and MWEB requests with the session cookies (SAPISIDHASH).
     */
    private static final PlayerProfile SIGNED_WEB_PROFILE = new PlayerProfile("WEB",
        "2.20260722.01.00", WEB_USER_AGENT, "1", "DESKTOP", "Windows", "10.0", "", "", "", 0);

    /**
     * The signed-in TV client, asked before the browser one for a video the others refused. It
     * needs no proof-of-origin token. Values follow yt-dlp's "tv_downgraded".
     */
    private static final PlayerProfile SIGNED_TV_PROFILE = new PlayerProfile("TVHTML5",
        "5.20260707", TV_USER_AGENT, "7", "", "", "", "", "", "", 0);

    /** Videos the signed-in account was told are private (its own, or shared with it). */
    private static final java.util.Set<String> PRIVATE_VIDEOS =
            java.util.Collections.synchronizedSet(new java.util.HashSet<String>());

    static boolean isOwnPrivate(String videoId) {
        return YouTubeAuth.signedIn() && PRIVATE_VIDEOS.contains(videoId);
    }

    private static boolean isPrivate(JSONObject player) {
        JSONObject details = player == null ? null : player.optJSONObject("videoDetails");
        return details != null && details.optBoolean("isPrivate", false);
    }

    private static JSONObject found(String videoId, JSONObject player) {
        if (isPrivate(player)) PRIVATE_VIDEOS.add(videoId);
        return player;
    }

    /** Part of every cache key: sessionless, and each channel's, answers never mix. */
    private static String authTag() {
        return YouTubeAuth.signedIn()
                ? ":a" + Integer.toHexString(YouTubeAuth.datasyncId().hashCode()) : "";
    }

    private static boolean signedTvLink(String url) {
        String version = queryParam(url, "cver");
        return "TVHTML5".equals(queryParam(url, "c")) && version != null && version.startsWith("5.");
    }

    /**
     * The user agent a stream link wants. YouTube ties a link to the client that asked for it
     * (the "c" and "cver" parameters) and refuses it, with 403, when it is fetched with another
     * user agent, which is what Android's own media player sends.
     */
    static String streamUserAgent(String url) {
        String client = queryParam(url, "c");
        if (signedTvLink(url)) return TV_USER_AGENT;
        if ("ANDROID".equals(client)) return ANDROID_USER_AGENT;
        if ("IOS".equals(client)) return IOS_USER_AGENT;
        if ("ANDROID_VR".equals(client)) {
            String version = queryParam(url, "cver");
            return String.format(VR_USER_AGENT_FORMAT,
                    version == null || version.isEmpty() ? "1.62.27" : version);
        }
        return WEB_USER_AGENT;
    }

    /** The client a stream link was made for, for the log. */
    static String streamClient(String url) {
        String client = queryParam(url, "c");
        return client == null ? "unknown" : client;
    }

    private static String queryParam(String url, String name) {
        int query = url.indexOf('?');
        if (query < 0) return null;
        for (String pair : url.substring(query + 1).split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).equals(name)) {
                try {
                    return java.net.URLDecoder.decode(pair.substring(eq + 1), "UTF-8");
                } catch (Exception e) {
                    return pair.substring(eq + 1);
                }
            }
        }
        return null;
    }

    private static final String VR_USER_AGENT_FORMAT =
        "com.google.android.apps.youtube.vr.oculus/%s (Linux; U; Android 12L; "
            + "eureka-user Build/SQ3A.220605.009.A1) gzip";

    /**
     * Clients tried for the experimental 720p muxer. Without a PO token YouTube cuts most
     * adaptive stream URLs off after about the first minute (HTTP 403 beyond that); older
     * ANDROID_VR versions still get complete files for some videos, so they come first.
     */
    private static final PlayerProfile[] MUX_PROFILES = {
        // YouTube's creator app for iPhone: its H.264 links play to the end without a token.
        new PlayerProfile("IOS_PRODUCER", "0.147.945",
            "com.google.ios.youtubeproducer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            "92", "MOBILE", "iPhone", "18.3.2.22D82", "Apple", "iPhone16,2", "", 0),
        new PlayerProfile("ANDROID_VR", "1.62.27", String.format(VR_USER_AGENT_FORMAT, "1.62.27"),
            "28", "", "Android", "12L", "Oculus", "Quest 3", "", 32),
        new PlayerProfile("ANDROID_VR", "1.65.10", String.format(VR_USER_AGENT_FORMAT, "1.65.10"),
            "28", "", "Android", "12L", "Oculus", "Quest 3", "", 32),
        PLAYBACK_PROFILES[0],
        PLAYBACK_PROFILES[2],
        PLAYBACK_PROFILES[1]
    };

    /** A client the server refused outright (HTTP 400/404) is left alone for this long. */
    private static final long PROFILE_DOWN_MS = 30L * 60 * 1000;
    private static final Map<String, Long> PROFILE_DOWN = new HashMap<String, Long>();

    private static boolean profileDown(PlayerProfile profile) {
        synchronized (PROFILE_DOWN) {
            Long at = PROFILE_DOWN.get(profile.name + ":" + profile.version);
            return at != null && System.currentTimeMillis() - at.longValue() < PROFILE_DOWN_MS;
        }
    }

    /** Remembers a client the server answered with 400 or 404, so it is not asked for every video. */
    private static void profileFailed(PlayerProfile profile, Exception error) {
        String message = String.valueOf(error.getMessage());
        if (message.contains("HTTP 400") || message.contains("HTTP 404")) {
            synchronized (PROFILE_DOWN) {
                PROFILE_DOWN.put(profile.name + ":" + profile.version,
                        Long.valueOf(System.currentTimeMillis()));
            }
        }
    }

    /**
     * Itag 18 (360p with sound) from the ANDROID_VR client, or null. YouTube still serves this
     * one file to that client without a PO token; its other streams are refused with 403.
     */
    static String findVr360Url(String videoId, Config config) {
        for (PlayerProfile profile : MUX_PROFILES) {
            if (!"ANDROID_VR".equals(profile.name) || profileDown(profile)) continue;
            try {
                String url = findStreamUrl(fetchProfilePlayer(videoId, config, profile), 18);
                if (url != null) return url;
            } catch (Exception error) {
                profileFailed(profile, error);
                android.util.Log.w("PlayerLookup", profile.name + " " + profile.version
                        + " player failed: " + error.getMessage());
            }
        }
        return null;
    }

    /** The first mux client that answers with streams the muxer can use, or null. */
    public static JSONObject fetchFirstMuxCandidate(String videoId, Config config) {
        for (PlayerProfile profile : MUX_PROFILES) {
            if (profile.name.startsWith("WEB") || "MWEB".equals(profile.name)) continue;
            if (profileDown(profile)) continue;
            try {
                JSONObject player = fetchProfilePlayer(videoId, config, profile);
                if (findMuxFormats(player, 720) != null) return player;
            } catch (Exception error) {
                profileFailed(profile, error);
                android.util.Log.w("PlayerLookup", profile.name + " " + profile.version
                        + " player failed: " + error.getMessage());
            }
        }
        return null;
    }

    /** Players of every mux client that answered, in preference order (cached). */
    public static java.util.List<JSONObject> fetchPlaybackCandidatesForMux(String videoId, Config config) {
        java.util.List<JSONObject> players = new java.util.ArrayList<JSONObject>();
        for (PlayerProfile profile : MUX_PROFILES) {
            // Never the browser: its links carry an "n" that has to be put through the player
            // script before the server serves them at full speed, and this proxy cannot run
            // that script, so a stream muxed out of one of them arrives a trickle at a time.
            if (profile.name.startsWith("WEB") || "MWEB".equals(profile.name)) continue;
            if (profileDown(profile)) continue;
            try {
                JSONObject player = fetchProfilePlayer(videoId, config, profile);
                if (findMuxFormats(player, 720) != null) players.add(player);
            } catch (Exception error) {
                profileFailed(profile, error);
                android.util.Log.w("PlayerLookup", profile.name + " " + profile.version
                        + " player failed: " + error.getMessage());
            }
        }
        return players;
    }


    private static String signatureTimestamp = "";
    private static long signatureTimestampTime;

    /**
     * The number the browser sends with a player request to say which player script it has. The
     * answers of the browser client are refused without it, and it is read out of that script,
     * which is named by the page that loads the player. Kept for a day.
     */
    // The page writes the player's address with escaped slashes, so the backslash may be there.
    private static final java.util.regex.Pattern PLAYER_HASH =
            java.util.regex.Pattern.compile("player\\\\?/([a-zA-Z0-9_-]{6,})\\\\?/");
    private static final java.util.regex.Pattern SIGNATURE_TIMESTAMP =
            java.util.regex.Pattern.compile("signatureTimestamp[:=](\\d+)");
    /** After a failed lookup nobody waits on another one for this long. */
    private static final long LOOKUP_RETRY_MS = 10L * 60 * 1000;
    private static long signatureTimestampFailed;

    /** The player script the signature timestamp came from; challenges are solved with it. */
    private static volatile String playerHash = "";

    private static final java.util.Set<String> DECODED_N =
            java.util.Collections.synchronizedSet(new java.util.HashSet<String>());

    /** A browser link with its "n" parameter solved; other links come back unchanged. */
    private static String decodeN(String url) {
        String client = queryParam(url, "c");
        String n = queryParam(url, "n");
        boolean tv = signedTvLink(url);
        if (client == null || n == null || DECODED_N.contains(n)
                || !(tv || client.startsWith("WEB") || client.equals("MWEB"))) return url;
        String solved = NDecoder.solve(tokenContext, tv ? tvPlayer() : playerHash, "n", n);
        if (solved.isEmpty()) return url;
        DECODED_N.add(solved);
        try {
            return url.replaceFirst("([?&])n=[^&]*", "$1n=" + URLEncoder.encode(solved, "UTF-8"));
        } catch (Exception e) {
            return url;
        }
    }

    /** The player variant the TV client's timestamp and challenges belong to. */
    private static final String TV_PLAYER_PATH = "/player_ias_tcl.vflset/en_US/base.js";
    private static String tvTimestamp = "";
    private static String tvTimestampHash = "";

    private static String tvPlayer() {
        return playerHash.isEmpty() ? "" : playerHash + TV_PLAYER_PATH;
    }

    private static synchronized String tvSignatureTimestamp(Config config) {
        signatureTimestamp(config); // learns playerHash
        String hash = playerHash;
        if (hash.isEmpty() || hash.equals(tvTimestampHash)) return tvTimestamp;
        try {
            String found = HttpClient.findInUrl("https://www.youtube.com/s/player/" + hash
                    + TV_PLAYER_PATH, SIGNATURE_TIMESTAMP, WEB_USER_AGENT);
            if (!found.isEmpty()) {
                tvTimestamp = found;
                tvTimestampHash = hash;
            }
        } catch (Exception error) {
            android.util.Log.w("PlayerLookup", "No TV signature timestamp: " + error);
        }
        return tvTimestamp;
    }

    static synchronized String signatureTimestamp(Config config) {
        long now = System.currentTimeMillis();
        if (!signatureTimestamp.isEmpty() && now - signatureTimestampTime < 24L * 3600 * 1000) {
            return signatureTimestamp;
        }
        // Every player request comes through here, one at a time: a lookup that failed is not
        // tried again at once, or each of them would wait for youtube.com to fail again.
        if (now - signatureTimestampFailed < LOOKUP_RETRY_MS) return signatureTimestamp;
        signatureTimestampFailed = now;
        try {
            String hash = HttpClient.findInUrl("https://www.youtube.com/iframe_api", PLAYER_HASH,
                    WEB_USER_AGENT);
            if (hash.isEmpty()) return signatureTimestamp;
            playerHash = hash;
            String found = HttpClient.findInUrl("https://www.youtube.com/s/player/" + hash
                            + "/player_ias.vflset/en_US/base.js", SIGNATURE_TIMESTAMP, WEB_USER_AGENT);
            if (!found.isEmpty()) {
                signatureTimestamp = found;
                signatureTimestampTime = System.currentTimeMillis();
                signatureTimestampFailed = 0;
                android.util.Log.i("PlayerLookup", "player " + hash + ", signature timestamp " + found);
            }
        } catch (Exception error) {
            android.util.Log.w("PlayerLookup", "No signature timestamp: " + error);
        }
        return signatureTimestamp;
    }

    private static String visitorData;
    private static long visitorDataTime;

    /** A fresh visitor id (some clients answer LOGIN_REQUIRED without one); cached for a day. */
    private static long visitorDataFailed;

    private static synchronized String freshVisitorData(Config config) {
        long now = System.currentTimeMillis();
        if (visitorData != null && now - visitorDataTime < 24L * 3600 * 1000) {
            return visitorData;
        }
        if (now - visitorDataFailed < LOOKUP_RETRY_MS) return visitorData == null ? "" : visitorData;
        visitorDataFailed = now;
        try {
            JSONObject response = InnertubeEndpoint.request("visitor_id", InnertubeEndpoint.context(config), config);
            JSONObject context = response.optJSONObject("responseContext");
            String value = context == null ? "" : context.optString("visitorData", "");
            if (!value.isEmpty()) {
                visitorData = value;
                visitorDataTime = System.currentTimeMillis();
                visitorDataFailed = 0;
            }
        } catch (Exception error) {
            android.util.Log.w("PlayerLookup", "Could not get visitor data: " + error.getMessage());
        }
        return visitorData == null ? "" : visitorData;
    }

    /** A player answer is the heaviest thing this proxy keeps, so few of them are held. */
    private static final int PLAYER_CACHE_LIMIT = MemoryBudget.entries(64);
    private static final Map<String, JSONObject> PLAYER_CACHE =
            new LinkedHashMap<String, JSONObject>(16, 0.75f, true);
    private static final Map<String, Object> PLAYER_LOCKS = new HashMap<String, Object>();
    private static long playerCacheGeneration;

    /** Lets go of the player answers held in memory, keeping the ones on disk. */
    public static void clearMemory() {
        synchronized (PLAYER_CACHE) {
            PLAYER_CACHE.clear();
            PLAYER_LOCKS.clear();
            playerCacheGeneration++;
        }
    }

    public static void clearPlayerCache(Context context) {
        clearMemory();
        File cacheDir = context.getCacheDir();
        deleteRecursively(new File(cacheDir, "videoinfo_v2"));
        deleteRecursively(new File(cacheDir, "upload_player_v1"));
        deleteRecursively(new File(cacheDir, "playback_v2"));
    }

    /** Forgets the feed metadata of videos; the player answers go with clearPlayerCache(). */
    public static void clearMetadataCache() {
        synchronized (METADATA_CACHE) {
            METADATA_CACHE.clear();
        }
    }

    private static void deleteRecursively(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteRecursively(child);
        if (file.exists()) file.delete();
    }

    public static JSONObject fetch(String videoId, Config config, Context context) throws Exception {
        return fetch(videoId, config, context, InnertubeEndpoint.hl(config));
    }

    public static JSONObject fetch(String videoId, Config config, Context context, String language)
            throws Exception {
        final String requestedLanguage = language == null || language.isEmpty() ? InnertubeEndpoint.hl(config) : language;
        return cachedPlayer("player:" + videoId + ":" + requestedLanguage + authTag(), new PlayerLoader() {
            @Override
            public JSONObject load() throws Exception {
                JSONObject payload = InnertubeEndpoint.context(config).put("videoId", videoId);
                payload.getJSONObject("context").getJSONObject("client").put("hl", requestedLanguage);
                return InnertubeEndpoint.request("player", payload, config);
            }
        });
    }

    private static final long METADATA_MAX_AGE_MS = 24L * 60 * 60 * 1000;
    private static final Map<String, JSONObject> METADATA_CACHE =
            new LinkedHashMap<String, JSONObject>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, JSONObject> eldest) {
                    return size() > 512;
                }
            };

    /**
     * Feed metadata of a video (title, description, counts, author, publish date). Only these
     * few fields are kept - in memory and for 24 hours on disk - instead of the full player
     * response, which is hundreds of KB and slow to copy and parse on old phones. No stream
     * URLs are stored. The returned object is shared and must not be modified.
     */
    public static JSONObject fetchUploadMetadata(String videoId, Config config, Context context)
            throws Exception {
        synchronized (METADATA_CACHE) {
            JSONObject cached = METADATA_CACHE.get(videoId);
            if (cached != null) return cached;
        }
        File cache = context == null ? null
                : HttpClient.cacheFile(context.getCacheDir(), "video_metadata_v1", videoId);
        if (cache != null && HttpClient.isFresh(cache, METADATA_MAX_AGE_MS)) {
            try {
                JSONObject cached = new JSONObject(HttpClient.readFile(cache));
                rememberMetadata(videoId, cached);
                return cached;
            } catch (Exception ignored) { }
        }
        JSONObject payload = InnertubeEndpoint.context(config)
                .put("videoId", videoId)
                .put("contentCheckOk", true)
                .put("racyCheckOk", true);
        JSONObject client = payload.getJSONObject("context").getJSONObject("client");
        client.put("clientScreen", "WATCH")
                .put("originalUrl", "https://www.youtube.com/watch?v=" + videoId);
        JSONObject response = InnertubeEndpoint.requestFast("player", payload, config);
        JSONObject metadata = slimMetadata(response);
        // A private video's details are not kept: they would outlive a sign-out.
        if (metadata.optJSONObject("videoDetails") != null && !isPrivate(response)) {
            rememberMetadata(videoId, metadata);
            if (cache != null) {
                try { HttpClient.writeFile(cache, metadata.toString()); }
                catch (Exception ignored) { }
            }
        }
        return metadata;
    }

    private static void rememberMetadata(String videoId, JSONObject metadata) {
        synchronized (METADATA_CACHE) {
            METADATA_CACHE.put(videoId, metadata);
        }
    }

    private static JSONObject slimMetadata(JSONObject player) throws org.json.JSONException {
        JSONObject slim = new JSONObject();
        JSONObject details = player.optJSONObject("videoDetails");
        if (details != null) {
            JSONObject copy = new JSONObject();
            for (String key : new String[]{"title", "shortDescription", "viewCount",
                    "lengthSeconds", "author", "channelId"}) {
                if (details.has(key)) copy.put(key, details.opt(key));
            }
            slim.put("videoDetails", copy);
        }
        JSONObject microformat = player.optJSONObject("microformat");
        JSONObject renderer = microformat == null
                ? null : microformat.optJSONObject("playerMicroformatRenderer");
        if (renderer != null) {
            JSONObject copy = new JSONObject();
            for (String key : new String[]{"publishDate", "uploadDate", "description", "category"}) {
                if (renderer.has(key)) copy.put(key, renderer.opt(key));
            }
            slim.put("microformat", new JSONObject().put("playerMicroformatRenderer", copy));
        }
        return slim;
    }

    /**
     * Zwraca bezpośredni URL progresywnego strumienia (wideo+audio w jednym pliku) dla danego itagu,
     * np. 18 = 360p H.264+AAC mp4. Zwraca null, jeśli format ma tylko "signatureCipher"
     * (patrz README - deszyfrowanie sygnatury nie jest tu zaimplementowane).
     */
    public static String findStreamUrl(JSONObject player, int itag) {
        try {
            JSONArray formats = player.getJSONObject("streamingData").getJSONArray("formats");
            for (int i = 0; i < formats.length(); i++) {
                JSONObject f = formats.getJSONObject(i);
                if (f.optInt("itag") == itag && f.has("url")) {
                    return f.getString("url");
                }
            }
        } catch (Exception e) {
            // brak streamingData/formats albo tylko signatureCipher
        }
        return null;
    }

    public static String findProgressive360pUrl(JSONObject player) {
        try {
            if (player == null || !player.has("streamingData")) return null;
            JSONArray formats = player.getJSONObject("streamingData").optJSONArray("formats");
            if (formats == null || formats.length() == 0) return null;
            String exact360 = null;
            String anyMp4 = null;
            String anyFormat = null;
            for (int i = 0; i < formats.length(); i++) {
                JSONObject format = formats.optJSONObject(i);
                if (format == null) continue;
                String mimeType = format.optString("mimeType", "").toLowerCase(java.util.Locale.US);
                String quality = format.optString("qualityLabel", "");
                int height = format.optInt("height", 0);
                int itag = format.optInt("itag", 0);
                boolean mp4 = mimeType.startsWith("video/mp4");
                boolean hasAudioAndVideoCodecs = (mimeType.contains("avc") || mimeType.contains("mp4v"))
                        && (mimeType.contains("mp4a") || mimeType.contains("aac"));
                boolean is360p = "360p".equals(quality) || height == 360 || itag == 18;
                String url = playableFormatUrl(format);
                if (url == null || url.isEmpty()) continue;
                if (anyFormat == null) anyFormat = url;
                if (mp4 || hasAudioAndVideoCodecs) {
                    if (anyMp4 == null) anyMp4 = url;
                    if (is360p) {
                        if (itag == 18) return url;
                        if (exact360 == null) exact360 = url;
                    }
                }
            }
            if (exact360 != null) return exact360;
            if (anyMp4 != null) return anyMp4;
            return anyFormat;
        } catch (Exception e) {
            return null;
        }
    }

    public static JSONObject fetchProgressivePlayer(String videoId, Config config, Context context) throws Exception {
        return fetchPlaybackPlayer(videoId, config, "360p");
    }

    public static JSONObject fetchPlaybackPlayer(String videoId, Config config, String mode)
            throws Exception {
        JSONObject latest = null;
        Exception lastError = null;
        // The WEB response almost never has direct stream URLs; use it only when it is already
        // cached (from /feeds/api/videos/ID) instead of spending a request on it first.
        JSONObject web;
        synchronized (PLAYER_CACHE) {
            web = PLAYER_CACHE.get("player:" + videoId + ":en" + authTag());
        }
        if (web != null && findModeUrl(web, mode) != null) return found(videoId, web);
        for (PlayerProfile profile : PLAYBACK_PROFILES) {
            if (profileDown(profile)) continue;
            try {
                JSONObject candidate = fetchProfilePlayer(videoId, config, profile);
                latest = candidate;
                if (findModeUrl(candidate, mode) != null) return found(videoId, candidate);
            } catch (Exception error) {
                lastError = error;
                profileFailed(profile, error);
                android.util.Log.w("PlayerLookup", profile.name
                        + " player profile failed: " + error.getMessage());
            }
        }
        // A private video of the signed-in account: the clients above that carry no session are
        // refused with LOGIN_REQUIRED, so signed clients are asked: TV first, then the browser.
        if (YouTubeAuth.signedIn() && !hasUrl(latest, mode)) {
            for (PlayerProfile profile : new PlayerProfile[]{SIGNED_TV_PROFILE, SIGNED_WEB_PROFILE}) {
                try {
                    JSONObject candidate = fetchProfilePlayer(videoId, config, profile);
                    found(videoId, candidate);
                    if (findModeUrl(candidate, mode) != null) return candidate;
                    android.util.Log.w("PlayerLookup", "Signed " + profile.name + " player of "
                            + videoId + ": " + status(candidate) + ", no usable stream");
                    if (latest == null || !"OK".equals(status(latest))) latest = candidate;
                } catch (Exception error) {
                    lastError = error;
                    android.util.Log.w("PlayerLookup", "Signed " + profile.name
                            + " player profile failed: " + error.getMessage());
                }
            }
        }
        if (web == null) {
            try {
                JSONObject candidate = fetch(videoId, config, null);
                if (findModeUrl(candidate, mode) != null || latest == null) latest = candidate;
            } catch (Exception error) {
                lastError = error;
                android.util.Log.w("PlayerLookup", "WEB player profile failed: " + error.getMessage());
            }
        }
        if (latest == null && lastError != null) throw lastError;
        if (latest == null) throw new java.io.IOException("YouTube returned no player response");
        return latest;
    }

    private static boolean hasUrl(JSONObject player, String mode) {
        return player != null && findModeUrl(player, mode) != null;
    }

    private static String status(JSONObject player) {
        JSONObject playability = player == null ? null : player.optJSONObject("playabilityStatus");
        return playability == null ? "" : playability.optString("status", "");
    }

    private static JSONObject fetchProfilePlayer(String videoId, Config config, PlayerProfile profile)
            throws Exception {
        return cachedPlayer("player:" + videoId + ":" + profile.name + ":" + profile.version + authTag(),
                new PlayerLoader() {
            @Override
            public JSONObject load() throws Exception {
                JSONObject client = new JSONObject()
                        .put("clientName", profile.name)
                        .put("clientVersion", profile.version)
                        .put("hl", InnertubeEndpoint.hl(config))
                    .put("gl", config.getString("gl", "US"));
                if (!profile.platform.isEmpty()) client.put("platform", profile.platform);
                if (!profile.osName.isEmpty()) client.put("osName", profile.osName);
                if (!profile.osVersion.isEmpty()) client.put("osVersion", profile.osVersion);
                if (!profile.deviceMake.isEmpty()) client.put("deviceMake", profile.deviceMake);
                if (!profile.deviceModel.isEmpty()) client.put("deviceModel", profile.deviceModel);
                // The token belongs to one visitor, so when one is minted every request carries
                // that same visitor id; otherwise nothing changes from what worked before.
                boolean minting = PoTokenMinter.supported(config);
                boolean signedTv = profile == SIGNED_TV_PROFILE;
                String visitor = signedTv ? "" : "ANDROID_VR".equals(profile.name)
                        || (minting && (profile.name.startsWith("WEB") || "MWEB".equals(profile.name)))
                        ? freshVisitorData(config)
                        : config.getString("visitor_data", "");
                if (!visitor.isEmpty()) client.put("visitorData", visitor);
                if (profile.androidSdkVersion > 0) {
                    client.put("androidSdkVersion", profile.androidSdkVersion);
                }
                JSONObject requestContext = new JSONObject().put("client", client);
                if (!profile.clientScreen.isEmpty()) {
                    client.put("clientScreen", profile.clientScreen);
                    requestContext.put("thirdParty", new JSONObject().put("embedUrl",
                            "https://www.youtube.com/embed/" + videoId));
                }
                JSONObject payload = new JSONObject()
                        .put("context", requestContext)
                        .put("videoId", videoId)
                        .put("contentCheckOk", true)
                        .put("racyCheckOk", true);
                // The browser client is refused without the number of the player script it
                // claims to have, and it says more about itself than the app clients do.
                if (profile.name.startsWith("WEB") || "MWEB".equals(profile.name)) {
                    client.put("browserName", "Chrome").put("browserVersion", "131.0.0.0")
                            .put("originalUrl", ("MWEB".equals(profile.name)
                                    ? "https://m.youtube.com" : "https://www.youtube.com")
                                    + "/watch?v=" + videoId);
                    String timestamp = signatureTimestamp(config);
                    if (!timestamp.isEmpty()) {
                        payload.put("playbackContext", new JSONObject().put("contentPlaybackContext",
                                new JSONObject().put("html5Preference", "HTML5_PREF_WANTS")
                                        .put("signatureTimestamp", Integer.parseInt(timestamp))));
                    }
                }
                if (signedTv) {
                    client.put("userAgent", profile.userAgent);
                    String timestamp = tvSignatureTimestamp(config);
                    if (!timestamp.isEmpty()) {
                        payload.put("playbackContext", new JSONObject().put("contentPlaybackContext",
                                new JSONObject().put("html5Preference", "HTML5_PREF_WANTS")
                                        .put("signatureTimestamp", Integer.parseInt(timestamp))));
                    }
                }
                // The proof this phone is a real client. With it the links of the answer play
                // the whole video; without it the server stops after the first minute. The one
                // sent here belongs to the session, and it is the one put on the links as well.
                if (profile.name.startsWith("WEB") || "MWEB".equals(profile.name)) {
                    String token = sessionToken(config);
                    if (!token.isEmpty()) {
                        payload.put("serviceIntegrityDimensions",
                                new JSONObject().put("poToken", token));
                    }
                }
                java.util.Map<String, String> headers = new HashMap<String, String>();
                headers.put("X-YouTube-Client-Name", profile.protoId);
                headers.put("X-YouTube-Client-Version", profile.version);
                // The server matches the visitor of the request against the one the token was
                // made for, so it goes in the header of the browser's requests as well.
                if (!visitor.isEmpty() && ("ANDROID_VR".equals(profile.name)
                        || profile.name.startsWith("WEB") || "MWEB".equals(profile.name))) {
                    headers.put("X-Goog-Visitor-Id", visitor);
                }
                return InnertubeEndpoint.request("player", payload, config,
                        profile.userAgent, headers);
            }
        });
    }

    /** Where the phone's own token comes from; set once the app has a context to run it in. */
    static Context tokenContext;

    static void useTokensFrom(Context context) {
        tokenContext = context == null ? null : context.getApplicationContext();
    }

    /** The token for a video, bound to it; this is the one the media protocol asks for. */
    static String poToken(String videoId, Config config) {
        Context context = tokenContext;
        if (context == null || !PoTokenMinter.supported(config)) return "";
        return PoTokenMinter.get(context).token(videoId);
    }

    /**
     * A stream link of a browser client with the proof-of-origin token on it ("pot"), which is
     * what lets YouTube serve more than the first minute, or anything at all, to a client it
     * cannot place. Other links, and any link when no token can be minted, come back unchanged.
     */
    static String withToken(String url, Config config) {
        if (url != null && url.contains("googlevideo.com")) url = decodeN(url);
        if (url == null || url.contains("pot=") || !url.contains("googlevideo.com")) return url;
        String client = queryParam(url, "c");
        if (client == null || !(client.startsWith("WEB") || client.equals("MWEB"))) return url;
        String token = sessionToken(config);
        if (token.isEmpty()) {
            android.util.Log.w("PlayerLookup", "No proof-of-origin token for the link of client "
                    + client + " (switched off in the settings, or the minter failed)");
            return url;
        }
        try {
            return url + (url.contains("?") ? "&" : "?") + "pot=" + URLEncoder.encode(token, "UTF-8");
        } catch (Exception e) {
            return url;
        }
    }

    /** The token this proxy adds to the stream links, kept as the last one minted. */
    private static volatile String sessionToken = "";

    /**
     * The token of this session. The links of a stream are let through for the visitor they
     * were made for, so the token is minted for the same visitor id the requests carry and goes
     * on those links as "pot".
     */
    static String sessionToken(Config config) {
        Context context = tokenContext;
        if (context == null || !PoTokenMinter.supported(config)) return "";
        String visitor = freshVisitorData(config);
        if (visitor.isEmpty()) return "";
        String token = PoTokenMinter.get(context).token(visitor);
        if (!token.isEmpty()) sessionToken = token;
        return token;
    }


    /**
     * Video-only H.264 stream up to {@code maxHeight} and an AAC stream for the experimental
     * muxer, or null. Both need direct URLs and init/index ranges (fragmented MP4).
     */
    public static JSONObject[] findMuxFormats(JSONObject player, int maxHeight) {
        JSONArray formats = adaptiveFormats(player);
        if (formats == null) return null;
        JSONObject bestVideo = null;
        int bestVideoScore = Integer.MIN_VALUE;
        JSONObject bestAudio = null;
        long bestAudioScore = Long.MIN_VALUE;
        for (int i = 0; i < formats.length(); i++) {
            JSONObject format = formats.optJSONObject(i);
            if (format == null || format.optJSONObject("initRange") == null
                    || format.optJSONObject("indexRange") == null
                    || playableFormatUrl(format).isEmpty()) continue;
            String mime = baseMimeType(format);
            String codecs = format.optString("mimeType", "").toLowerCase(java.util.Locale.US);
            if ("video/mp4".equals(mime) && codecs.contains("avc1")) {
                int quality = qualityHeight(format);
                if (quality <= 0 || quality > maxHeight) continue;
                int score = quality * 10 + (format.optInt("fps", 30) <= 30 ? 1 : 0);
                if (score > bestVideoScore) {
                    bestVideoScore = score;
                    bestVideo = format;
                }
            } else if ("audio/mp4".equals(mime)) {
                JSONObject track = format.optJSONObject("audioTrack");
                boolean defaultTrack = track == null || track.optBoolean("audioIsDefault", false);
                boolean drc = format.optBoolean("isDrc", false);
                long score = (defaultTrack ? 2_000_000_000L : 0) + (drc ? 0 : 1_000_000_000L)
                        + format.optInt("averageBitrate", format.optInt("bitrate", 0));
                if (score > bestAudioScore) {
                    bestAudioScore = score;
                    bestAudio = format;
                }
            }
        }
        return bestVideo == null || bestAudio == null ? null : new JSONObject[]{bestVideo, bestAudio};
    }

    /**
     * The audio-only MP4 stream the apps ask for when they keep playing in the background. The
     * track of the video itself wins over a dub, and the loudness-normalised copy loses, so a
     * Polish video is not continued with its English dub. Returns the format as the player
     * answer writes it, ranges and all, or null when the video has none.
     */
    public static JSONObject findAudioFormat(JSONObject player) {
        JSONArray formats = adaptiveFormats(player);
        if (formats == null) return null;
        JSONObject best = null;
        long bestScore = Long.MIN_VALUE;
        for (int i = 0; i < formats.length(); i++) {
            JSONObject format = formats.optJSONObject(i);
            if (format == null || !"audio/mp4".equals(baseMimeType(format))) continue;
            if (format.optJSONObject("initRange") == null
                    || format.optJSONObject("indexRange") == null) continue;
            if (playableFormatUrl(format).isEmpty()) continue;
            JSONObject track = format.optJSONObject("audioTrack");
            boolean defaultTrack = track == null || track.optBoolean("audioIsDefault", false);
            boolean drc = format.optBoolean("isDrc", false);
            long score = (defaultTrack ? 2_000_000_000L : 0) + (drc ? 0 : 1_000_000_000L)
                    + format.optInt("averageBitrate", format.optInt("bitrate", 0));
            if (score > bestScore) {
                bestScore = score;
                best = format;
            }
        }
        return best;
    }

    /** The heights of the H.264 streams of a player answer, so the apps can offer them. */
    public static java.util.List<Integer> heights(JSONObject player) {
        java.util.List<Integer> heights = new java.util.ArrayList<Integer>();
        JSONArray formats = adaptiveFormats(player);
        if (formats == null) return heights;
        for (int i = 0; i < formats.length(); i++) {
            JSONObject format = formats.optJSONObject(i);
            if (format == null || !"video/mp4".equals(baseMimeType(format))) continue;
            if (!format.optString("mimeType", "").toLowerCase(java.util.Locale.US).contains("avc1")) {
                continue;
            }
            Integer height = Integer.valueOf(qualityHeight(format));
            if (height.intValue() > 0 && !heights.contains(height)) heights.add(height);
        }
        return heights;
    }

    /** Direct (deciphered) URL of an adaptive format, with the token of this session on it. */
    /** A new link to the same file of a video (same itag and size), or null. */
    static String renewedUrl(String videoId, Config config, int itag, String contentLength) {
        synchronized (PLAYER_CACHE) {
            Iterator<String> keys = PLAYER_CACHE.keySet().iterator();
            while (keys.hasNext()) {
                if (keys.next().startsWith("player:" + videoId + ":")) keys.remove();
            }
        }
        for (PlayerProfile profile : MUX_PROFILES) {
            if (!"IOS_PRODUCER".equals(profile.name)) continue;
            try {
                JSONArray formats = adaptiveFormats(fetchProfilePlayer(videoId, config, profile));
                for (int i = 0; formats != null && i < formats.length(); i++) {
                    JSONObject format = formats.optJSONObject(i);
                    if (format != null && format.optInt("itag") == itag
                            && contentLength.equals(format.optString("contentLength", "0"))) {
                        return playableFormatUrl(format);
                    }
                }
            } catch (Exception e) {
                android.util.Log.w("PlayerLookup", "Could not renew a link: " + e.getMessage());
            }
        }
        return null;
    }

    /** {client, HLS playlist address, user agent} for every client that offers one. */
    static java.util.List<String[]> hlsManifests(String videoId, Config config) {
        java.util.List<PlayerProfile> profiles = new java.util.ArrayList<PlayerProfile>();
        for (PlayerProfile profile : MUX_PROFILES) {
            if ("IOS_PRODUCER".equals(profile.name)) profiles.add(profile);
        }
        for (PlayerProfile profile : PLAYBACK_PROFILES) {
            if ("IOS".equals(profile.name)) profiles.add(0, profile);
            else profiles.add(profile);
        }
        java.util.List<String[]> found = new java.util.ArrayList<String[]>();
        for (PlayerProfile profile : profiles) {
            try {
                JSONObject data = fetchProfilePlayer(videoId, config, profile)
                        .optJSONObject("streamingData");
                String url = data == null ? "" : data.optString("hlsManifestUrl", "");
                if (url.isEmpty()) {
                    android.util.Log.i("Hls", profile.name + " offers no playlist");
                } else {
                    found.add(new String[]{profile.name, url, profile.userAgent});
                    break;
                }
            } catch (Exception e) {
                android.util.Log.w("Hls", profile.name + ": " + e.getMessage());
            }
        }
        return found;
    }

    public static String formatUrl(JSONObject format) {
        return playableFormatUrl(format);
    }

    /** Returns the stream URL for a playback mode ("360p", "video1080", "audio", "mux720"), or null. */
    public static String findModeUrl(JSONObject player, String mode) {
        if ("mux720".equals(mode)) {
            JSONObject[] mux = findMuxFormats(player, 720);
            return mux == null ? null : playableFormatUrl(mux[0]);
        }
        if ("video1080".equals(mode)) return find1080pVideoUrl(player);
        if ("audio".equals(mode)) return findBestAudioUrl(player);
        return findProgressive360pUrl(player);
    }

    /**
     * Picks the best video-only MP4 stream up to 1080p. H.264 (avc1) is preferred because older
     * devices cannot decode VP9/AV1; vertical videos (Shorts) are ranked by their quality label,
     * so a 1080x1920 stream counts as 1080p. When a video has no 1080p stream the highest lower
     * quality is used instead of failing.
     */
    public static String find1080pVideoUrl(JSONObject player) {
        JSONArray formats = adaptiveFormats(player);
        if (formats == null) return null;
        String bestUrl = null;
        int bestScore = Integer.MIN_VALUE;
        for (int i = 0; i < formats.length(); i++) {
            JSONObject format = formats.optJSONObject(i);
            if (format == null || !baseMimeType(format).equals("video/mp4")) continue;
            String url = playableFormatUrl(format);
            if (url.isEmpty()) continue;
            int quality = qualityHeight(format);
            if (quality <= 0) continue;
            String codecs = format.optString("mimeType", "").toLowerCase(java.util.Locale.US);
            int codecRank = codecs.contains("avc1") ? 2 : codecs.contains("av01") ? 0 : 1;
            // Streams above 1080p rank below every stream at or under it.
            int qualityRank = quality <= 1080 ? quality : 1080 - quality;
            int score = qualityRank * 10 + codecRank * 3
                    + (format.optInt("fps", 30) <= 30 ? 1 : 0);
            if (score > bestScore) {
                bestScore = score;
                bestUrl = url;
            }
        }
        return bestUrl;
    }

    /**
     * Picks the highest-bitrate audio stream, preferring AAC (audio/mp4) for old Android
     * players, the original/default audio track over dubs, and non-DRC variants.
     */
    public static String findBestAudioUrl(JSONObject player) {
        JSONArray formats = adaptiveFormats(player);
        if (formats == null) return null;
        String bestUrl = null;
        long bestScore = Long.MIN_VALUE;
        for (int i = 0; i < formats.length(); i++) {
            JSONObject format = formats.optJSONObject(i);
            if (format == null || !baseMimeType(format).startsWith("audio/")) continue;
            String url = playableFormatUrl(format);
            if (url.isEmpty()) continue;
            int bitrate = format.optInt("averageBitrate", format.optInt("bitrate", 0));
            JSONObject track = format.optJSONObject("audioTrack");
            boolean defaultTrack = track == null || track.optBoolean("audioIsDefault", false);
            boolean drc = format.optBoolean("isDrc", false) || url.contains("drc%3D1")
                    || url.contains("xtags=drc");
            long score = ("audio/mp4".equals(baseMimeType(format)) ? 4_000_000_000L : 0)
                    + (defaultTrack ? 2_000_000_000L : 0)
                    + (drc ? 0 : 1_000_000_000L)
                    + bitrate;
            if (score > bestScore) {
                bestScore = score;
                bestUrl = url;
            }
        }
        return bestUrl;
    }

    private static final java.util.regex.Pattern QUALITY_LABEL = java.util.regex.Pattern.compile("([0-9]+)p");

    /** Height as YouTube labels the quality ("1080p60" -> 1080), independent of orientation. */
    private static int qualityHeight(JSONObject format) {
        java.util.regex.Matcher matcher = QUALITY_LABEL.matcher(format.optString("qualityLabel", ""));
        if (matcher.find()) return Integer.parseInt(matcher.group(1));
        int width = format.optInt("width", 0);
        int height = format.optInt("height", 0);
        if (width > 0 && height > 0) return Math.min(width, height);
        return height;
    }

    private static String baseMimeType(JSONObject format) {
        String mimeType = format.optString("mimeType", "").toLowerCase(java.util.Locale.US);
        int separator = mimeType.indexOf(';');
        return separator < 0 ? mimeType : mimeType.substring(0, separator).trim();
    }

    private static JSONArray adaptiveFormats(JSONObject player) {
        JSONObject streamingData = player.optJSONObject("streamingData");
        return streamingData == null ? null : streamingData.optJSONArray("adaptiveFormats");
    }

    /** Cached responses are shared between requests and must be treated as read-only. */
    private static JSONObject cachedPlayer(String key, PlayerLoader loader) throws Exception {
        Object lock;
        synchronized (PLAYER_CACHE) {
            JSONObject cached = PLAYER_CACHE.get(key);
            if (cached != null) return cached;
            lock = PLAYER_LOCKS.get(key);
            if (lock == null) {
                lock = new Object();
                PLAYER_LOCKS.put(key, lock);
            }
        }
        try {
            synchronized (lock) {
                long generation;
                synchronized (PLAYER_CACHE) {
                    JSONObject cached = PLAYER_CACHE.get(key);
                    if (cached != null) return cached;
                    generation = playerCacheGeneration;
                }
                JSONObject response = loader.load();
                synchronized (PLAYER_CACHE) {
                    if (generation == playerCacheGeneration) {
                        PLAYER_CACHE.put(key, response);
                        while (PLAYER_CACHE.size() > PLAYER_CACHE_LIMIT) {
                            Iterator<String> oldest = PLAYER_CACHE.keySet().iterator();
                            oldest.next();
                            oldest.remove();
                        }
                    }
                }
                return response;
            }
        } finally {
            synchronized (PLAYER_CACHE) {
                if (PLAYER_LOCKS.get(key) == lock) PLAYER_LOCKS.remove(key);
            }
        }
    }

    private interface PlayerLoader {
        JSONObject load() throws Exception;
    }

    private static final class PlayerProfile {
        final String name;
        final String version;
        final String userAgent;
        final String protoId;
        final String platform;
        final String osName;
        final String osVersion;
        final String deviceMake;
        final String deviceModel;
        final String clientScreen;
        final int androidSdkVersion;

        PlayerProfile(String name, String version, String userAgent, String protoId,
                      String platform, String osName, String osVersion, String deviceMake,
                      String deviceModel, String clientScreen, int androidSdkVersion) {
            this.name = name;
            this.version = version;
            this.userAgent = userAgent;
            this.protoId = protoId;
            this.platform = platform;
            this.osName = osName;
            this.osVersion = osVersion;
            this.deviceMake = deviceMake;
            this.deviceModel = deviceModel;
            this.clientScreen = clientScreen;
            this.androidSdkVersion = androidSdkVersion;
        }
    }

    private static String playableFormatUrl(JSONObject format) {
        String url = format.optString("url", "");
        if (!url.isEmpty()) return url;

        String cipher = format.optString("signatureCipher", format.optString("cipher", ""));
        if (cipher.isEmpty()) return "";
        try {
            String cipherUrl = null;
            String signature = null;
            String signatureParameter = "signature";
            String scrambled = null;
            for (String pair : cipher.split("&")) {
                int separator = pair.indexOf('=');
                if (separator < 0) continue;
                String key = URLDecoder.decode(pair.substring(0, separator), "UTF-8");
                String value = URLDecoder.decode(pair.substring(separator + 1), "UTF-8");
                if ("url".equals(key)) cipherUrl = value;
                else if ("sig".equals(key) || "signature".equals(key)) signature = value;
                else if ("s".equals(key)) scrambled = value;
                else if ("sp".equals(key)) signatureParameter = value;
            }
            if (signature == null && scrambled != null) {
                String solved = NDecoder.solve(tokenContext,
                        cipherUrl != null && signedTvLink(cipherUrl) ? tvPlayer() : playerHash,
                        "sig", scrambled);
                if (!solved.isEmpty()) signature = solved;
            }
            if (cipherUrl != null && signature != null) {
                String joiner = cipherUrl.contains("?") ? "&" : "?";
                return cipherUrl + joiner + URLEncoder.encode(signatureParameter, "UTF-8")
                        + "=" + URLEncoder.encode(signature, "UTF-8");
            }
        } catch (Exception ignored) { }
        return "";
    }
}
