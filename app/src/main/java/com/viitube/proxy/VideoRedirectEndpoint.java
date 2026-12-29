package com.viitube.proxy;

import android.content.Context;
import fi.iki.elonen.NanoHTTPD;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Map;

/**
 * Zamiast download_video()+ffmpeg z Pythona: tylko HTTP redirect na oryginalny plik z googlevideo.com.
 * Zero pobierania i transkodowania na telefonie - cały ciężki ruch (sam film) idzie już
 * bezpośrednio telefon <-> Google.
 */
public class VideoRedirectEndpoint implements Endpoint {

    private static final long PLAN_MAX_AGE_MS = 60L * 60 * 1000;
    private static final java.util.Map<String, Mp4Mux.Plan> PLANS =
            new java.util.LinkedHashMap<String, Mp4Mux.Plan>(8, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, Mp4Mux.Plan> eldest) {
                    return size() > 8;
                }
            };

    /**
     * Experimental 720p: the 720p H.264 video-only stream and the AAC stream are muxed on the
     * phone while playing (see {@link Mp4Mux}). Players request the file several times with
     * Range headers, so the layout is kept per video.
     */
    /** YouTube answers 403 past about a minute when a URL needs a PO token: probe the end. */
    private static String userAgentFor(String url) {
        return InvidiousLookup.isYouTubeHost(url) ? PlayerLookup.streamUserAgent(url)
                : InvidiousLookup.COMMUNITY_USER_AGENT;
    }

    /** Whether the last bytes of a looked-up link can be read; true when its size is unknown. */
    private static boolean playsToEnd(JSONObject format, String url) {
        long length = format.optLong("contentLength", 0);
        if (length <= 1024) return true;
        try {
            HttpClient.getRange(url, length - 1024, length - 1, userAgentFor(url));
            return true;
        } catch (java.io.IOException e) {
            android.util.Log.w("Mp4Mux", "looked-up link refused: " + e.getMessage());
            return false;
        }
    }

    private static boolean endReachable(JSONObject format) {
        long length = format.optLong("contentLength", 0);
        if (length <= 0) return false;
        try {
            String url = PlayerLookup.formatUrl(format);
            HttpClient.getRange(url, length - 1024, length - 1, userAgentFor(url));
            return true;
        } catch (java.io.IOException e) {
            android.util.Log.i("Mp4Mux", "itag " + format.optInt("itag") + " stops early: " + e.getMessage());
            return false;
        }
    }

    /**
     * Whether the player asking for the file is a new enough one to read a fragmented MP4. The
     * apps say which Android they run on in their user agent; from 6 on the player behind them
     * is ExoPlayer, which reads one. The player of Android 5 and older is left on the classic
     * layout, because that is the one it was tested on.
     */
    private static boolean newPlayer(NanoHTTPD.IHTTPSession session) {
        return newPlayer(session.getHeaders().get("user-agent"));
    }

    private static NanoHTTPD.Response muxed(NanoHTTPD.IHTTPSession session, String videoId,
                                            Config config, int maxHeight) throws Exception {
        Mp4Mux.Plan plan = plan(videoId, config, maxHeight, newPlayer(session));

        long start = 0;
        long end = plan.length - 1;
        String range = session.getHeaders().get("range");
        boolean partial = false;
        if (range != null && range.startsWith("bytes=")) {
            String[] bounds = range.substring(6).split(",")[0].split("-", 2);
            try {
                if (!bounds[0].trim().isEmpty()) start = Long.parseLong(bounds[0].trim());
                if (bounds.length > 1 && !bounds[1].trim().isEmpty()) {
                    end = Math.min(end, Long.parseLong(bounds[1].trim()));
                }
                partial = true;
            } catch (NumberFormatException ignored) { }
        }
        if (start >= plan.length || start > end) {
            NanoHTTPD.Response invalid = NanoHTTPD.newFixedLengthResponse(
                    NanoHTTPD.Response.Status.RANGE_NOT_SATISFIABLE, "text/plain", "");
            invalid.addHeader("Content-Range", "bytes */" + plan.length);
            return invalid;
        }
        long length = end - start + 1;
        android.util.Log.i("Mp4Mux", session.getMethod() + " " + videoId + " bytes " + start + "-" + end
                + " (" + (range == null ? "no Range header" : range) + "), user agent: "
                + session.getHeaders().get("user-agent"));
        java.io.InputStream body = session.getMethod() == NanoHTTPD.Method.HEAD
                ? new java.io.ByteArrayInputStream(new byte[0]) : Mp4Mux.open(plan, start);
        NanoHTTPD.Response response = NanoHTTPD.newFixedLengthResponse(
                partial ? NanoHTTPD.Response.Status.PARTIAL_CONTENT : NanoHTTPD.Response.Status.OK,
                "video/mp4", body, length);
        response.addHeader("Accept-Ranges", "bytes");
        if (partial) response.addHeader("Content-Range", "bytes " + start + "-" + end + "/" + plan.length);
        response.addHeader("Cache-Control", "no-cache, no-store");
        return response;
    }

    /** One lock per plan, so a warm-up and the player's own request never build it twice. */
    private static final java.util.concurrent.ConcurrentHashMap<String, Object> PLAN_LOCKS =
            new java.util.concurrent.ConcurrentHashMap<String, Object>();

    /** Plans kept on the disk, so a video played again starts without reading its headers. */
    private static final String PLAN_AREA = "mux_plans";
    private static final long PLAN_DISK_BYTES = 24L * 1024 * 1024;

    /**
     * The muxed file of a video: from memory, from the disk (the plan of the same two formats,
     * with today's links put back in), or built - which reads the header of every fragment and
     * is what takes seconds.
     */
    static Mp4Mux.Plan plan(String videoId, Config config, int maxHeight, boolean newPlayer)
            throws Exception {
        String planKey = videoId + "|" + maxHeight + "|" + newPlayer;
        Mp4Mux.Plan plan;
        synchronized (PLANS) {
            plan = PLANS.get(planKey);
        }
        if (plan != null && System.currentTimeMillis() - plan.createdAt <= PLAN_MAX_AGE_MS
                && plan.createdAt > Mp4Mux.refusedAt) return plan;
        Object created = new Object();
        Object existing = PLAN_LOCKS.putIfAbsent(planKey, created);
        Object lock = existing != null ? existing : created;
        synchronized (lock) {
            try {
                synchronized (PLANS) {
                    plan = PLANS.get(planKey);
                }
                if (plan != null && System.currentTimeMillis() - plan.createdAt <= PLAN_MAX_AGE_MS
                        && plan.createdAt > Mp4Mux.refusedAt) {
                    return plan;
                }
                long started = System.currentTimeMillis();
                JSONObject[] formats = null;
                String[] urls = null;
                // An Invidious instance serves the two streams itself, so they stay reachable
                // past the first minute; YouTube's own links do not without a PO token.
                InvidiousLookup.Pair pair = null;
                for (int attempt = 0; attempt < 3 && pair == null; attempt++) {
                    InvidiousLookup.Streams instance = InvidiousLookup.streams(videoId, config);
                    pair = instance == null ? null : instance.pair(maxHeight);
                    if (pair == null) break;
                    if (!playsToEnd(pair.video, pair.videoUrl)
                            || !playsToEnd(pair.audio, pair.audioUrl)) {
                        InvidiousLookup.forget(videoId);
                        pair = null;
                    }
                }
                if (pair != null) {
                    formats = new JSONObject[]{pair.video, pair.audio};
                    urls = new String[]{pair.videoUrl, pair.audioUrl};
                }
                for (JSONObject player : formats != null
                        ? java.util.Collections.<JSONObject>emptyList()
                        : PlayerLookup.fetchPlaybackCandidatesForMux(videoId, config)) {
                    JSONObject[] candidate = PlayerLookup.findMuxFormats(player, maxHeight);
                    if (candidate != null && endReachable(candidate[0]) && endReachable(candidate[1])) {
                        formats = candidate;
                        break;
                    }
                }
                if (formats == null) {
                    throw new java.io.IOException("YouTube serves only the first minute of the "
                            + maxHeight + "p streams without a PO token");
                }
                if (urls == null) {
                    urls = new String[]{PlayerLookup.formatUrl(formats[0]),
                            PlayerLookup.formatUrl(formats[1])};
                }
                for (int i = 0; i < 2; i++) {
                    Mp4Mux.renewable(urls[i], new Renew(videoId, config, formats[i].optInt("itag"),
                            formats[i].optString("contentLength", "0")));
                }
                // The same two files (format and size) always give the same plan.
                String diskKey = videoId + "_" + formats[0].optInt("itag") + "_" + formats[1].optInt("itag")
                        + "_" + formats[0].optString("contentLength", "0") + "_"
                        + formats[1].optString("contentLength", "0") + (newPlayer ? "_n" : "_o") + "_2";
                byte[] stored = DiskCache.get(PLAN_AREA, diskKey);
                if (stored != null) {
                    try {
                        plan = Mp4Mux.readPlan(stored, urls[0], urls[1]);
                    } catch (java.io.IOException e) {
                        plan = null;
                    }
                }
                boolean fromDisk = plan != null;
                if (plan == null) {
                    plan = Mp4Mux.prepareBest(formats[0], formats[1], urls[0], urls[1], newPlayer);
                    try {
                        DiskCache.put(PLAN_AREA, diskKey, Mp4Mux.writePlan(plan), PLAN_DISK_BYTES);
                    } catch (java.io.IOException e) {
                        android.util.Log.i("Mp4Mux", "plan not kept: " + e);
                    }
                }
                android.util.Log.i("Mp4Mux", videoId + ": " + (plan.classic ? "classic" : "fragmented")
                        + " MP4, video itag " + formats[0].optInt("itag") + " + audio itag "
                        + formats[1].optInt("itag") + ", " + plan.pieces.size() + " chunks, "
                        + plan.length / (1024 * 1024) + " MB, " + (fromDisk ? "from disk" : "prepared")
                        + " in " + (System.currentTimeMillis() - started) + "ms");
                synchronized (PLANS) {
                    PLANS.put(planKey, plan);
                }
                return plan;
            } finally {
                PLAN_LOCKS.remove(planKey);
            }
        }
    }

    /** Builds plans ahead of the player, one at a time and at low priority. */
    private static final java.util.concurrent.ThreadPoolExecutor WARMERS =
            new java.util.concurrent.ThreadPoolExecutor(1, 1, 30, java.util.concurrent.TimeUnit.SECONDS,
                    new java.util.concurrent.LinkedBlockingQueue<Runnable>(2),
                    new java.util.concurrent.ThreadPoolExecutor.DiscardOldestPolicy());
    static {
        WARMERS.allowCoreThreadTimeOut(true);
    }

    /**
     * Starts building the muxed file of a video the app is about to play (its player request
     * came in), so the stream request that follows finds it ready or half done.
     */
    private static final class Renew implements Mp4Mux.Renewer {
        private final String videoId, contentLength;
        private final Config config;
        private final int itag;

        Renew(String videoId, Config config, int itag, String contentLength) {
            this.videoId = videoId;
            this.config = config;
            this.itag = itag;
            this.contentLength = contentLength;
        }

        @Override
        public String renew() {
            return PlayerLookup.renewedUrl(videoId, config, itag, contentLength);
        }
    }

    static void warm(String videoId, Config config, int maxHeight, boolean newPlayer) {
        WARMERS.execute(new Warm(videoId, config, maxHeight, newPlayer));
    }

    private static final class Warm implements Runnable {
        private final String videoId;
        private final Config config;
        private final int maxHeight;
        private final boolean newPlayer;

        Warm(String videoId, Config config, int maxHeight, boolean newPlayer) {
            this.videoId = videoId;
            this.config = config;
            this.maxHeight = maxHeight;
            this.newPlayer = newPlayer;
        }

        @Override
        public void run() {
            try {
                plan(videoId, config, maxHeight, newPlayer);
            } catch (Exception e) {
                android.util.Log.i("Mp4Mux", "warm-up of " + videoId + " failed: " + e);
            }
        }
    }

    /** Whether the app on this phone takes 720p when it is offered 1080p (see handle). */
    static volatile boolean appCapsAt720;

    /**
     * The quality the app last picked itself from a "select" list (0 until it has): it keeps
     * picking the same one, so the warm-up of the next video builds that one ahead.
     */
    static volatile int lastSelected;

    /** The height a playback format of the settings muxes up to. */
    static int defaultHeight(String mode) {
        return "mux1080".equals(mode) ? 1080 : 720;
    }

    /** Whether a player on this user agent reads a fragmented file (Android 6 and up). */
    static boolean newPlayer(String agent) {
        if (agent == null) return false;
        java.util.regex.Matcher android = ANDROID_VERSION.matcher(agent);
        return android.find() && Integer.parseInt(android.group(1)) >= 6;
    }

    private static final java.util.regex.Pattern ANDROID_VERSION = java.util.regex.Pattern.compile("Android (\\d+)");

    @Override
    public NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session, String[] params,
                                      Config config, Context context) throws Exception {
        Map<String, String> qs = session.getParms();
        DiskCache.init(context);
        String videoId = params.length > 0 ? params[0] : qs.get("v");
        if (videoId == null) {
            videoId = qs.get("video_id");
        }
        // yt2009-style links append suffixes such as "VIDEO_ID/lower" or "VIDEO_ID/mp4".
        if (videoId != null && videoId.length() > 11
                && InnertubeEndpoint.isValidVideoId(videoId.substring(0, 11))) {
            videoId = videoId.substring(0, 11);
        }
        if (!InnertubeEndpoint.isValidVideoId(videoId)) {
            return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.BAD_REQUEST,
                    "text/plain", "missing/invalid video id");
        }
        NowPlaying.requested(videoId);

        // Read on every request so a format change in the app applies to the next video.
        String mode = config.getString("playback_mode", "360p");
        // A request can name the quality it wants: "q" for the links this proxy writes, "fmt"
        // for the legacy clients, which ask for a format number.
        int wanted = requestedHeight(qs);
        // Offered 1080p and 720p, the app asked for 720p: it does not trust this phone with
        // 1080p, so the warm-up builds 720p from now on.
        if ("mux1080".equals(mode) && wanted == 720) appCapsAt720 = true;
        if ("select".equals(mode) && wanted > 0) lastSelected = wanted;
        // Third-party mode (below Android 6.0): 360p comes from the instance when it has it.
        if (InvidiousLookup.thirdParty(config) && !InvidiousLookup.youtubeFirst(config)
                && (wanted == 360 || (wanted == 0 && "360p".equals(mode)))) {
            for (int attempt = 0; attempt < 3; attempt++) {
                String single = InvidiousLookup.progressiveUrl(videoId, config);
                if (single == null) break;
                NanoHTTPD.Response relayed = relay(session, single);
                if (relayed != null) return relayed;
                InvidiousLookup.forget(videoId);
            }
        }
        if (wanted == 360) {
            // 360p plays straight from YouTube, with no instance in between.
            JSONObject direct = PlayerLookup.fetchPlaybackPlayer(videoId, config, "360p");
            String url360 = PlayerLookup.findProgressive360pUrl(direct);
            if (url360 != null) return serveOrMux(session, videoId, config, url360);
        }
        // The other formats are muxed from the streams of the Invidious instance, whose links
        // keep working past the first minute.
        if ((wanted > 360 || (wanted == 0 && !"360p".equals(mode)))
                && InvidiousLookup.hasInstance(config)) {
            try {
                return muxed(session, videoId, config, wanted > 0 ? wanted : defaultHeight(mode));
            } catch (Exception e) {
                android.util.Log.w("VideoRedirect", "No " + (wanted > 0 ? wanted : defaultHeight(mode))
                        + "p from the Invidious instance for " + videoId + ": " + e);
                // Its links for this video failed: the next request asks the instances again.
                InvidiousLookup.forget(videoId);
                synchronized (PLANS) {
                    java.util.Iterator<String> keys = PLANS.keySet().iterator();
                    while (keys.hasNext()) {
                        if (keys.next().startsWith(videoId + "|")) keys.remove();
                    }
                }
            }
            // 360p with sound instead: YouTube's own file first, which needs no instance.
            String direct = PlayerLookup.findProgressive360pUrl(
                    PlayerLookup.fetchPlaybackPlayer(videoId, config, "360p"));
            if (direct != null) return serveOrMux(session, videoId, config, direct);
            String single = InvidiousLookup.progressiveUrl(videoId, config);
            if (single != null) return serve(session, single);
        }
        if ("mux720".equals(mode) || "mux1080".equals(mode)) {
            try {
                return muxed(session, videoId, config, defaultHeight(mode));
            } catch (Exception e) {
                android.util.Log.w("VideoRedirect", mode + " mux failed for " + videoId
                        + "; falling back to 360p: " + e);
                mode = "360p";
            }
        }
        JSONObject player = PlayerLookup.fetchPlaybackPlayer(videoId, config, mode);
        String url = PlayerLookup.findModeUrl(player, mode);
        if (url == null && !"360p".equals(mode)) {
            android.util.Log.w("VideoRedirect", "No " + mode + " stream for " + videoId
                    + "; falling back to 360p");
            JSONObject fallback = PlayerLookup.fetchPlaybackPlayer(videoId, config, "360p");
            url = PlayerLookup.findProgressive360pUrl(fallback);
            if (url != null) player = fallback;
        }

        if (url == null) {
            // Some videos have no single 360p file from any client, while the separate picture
            // and sound streams are there: build the file out of those.
            try {
                android.util.Log.i("VideoRedirect", "No direct 360p link for " + videoId
                        + ", muxing instead");
                return muxed(session, videoId, config, 360);
            } catch (Exception e) {
                android.util.Log.w("VideoRedirect", "No muxed 360p for " + videoId + ": " + e);
            }
            JSONObject playability = player.optJSONObject("playabilityStatus");
            String playabilityStatus = playability == null ? "" : playability.optString("status", "");
            String playabilityReason = playability == null ? "" : playability.optString("reason", "");
            if (!playabilityStatus.isEmpty() && !"OK".equals(playabilityStatus)) {
                String message = "YouTube playback unavailable (" + playabilityStatus + ")"
                        + (playabilityReason.isEmpty() ? "" : ": " + playabilityReason);
                return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.SERVICE_UNAVAILABLE,
                        "text/plain; charset=utf-8", message);
            }
            String reason = "YouTube did not provide a direct stream for playback mode " + mode;
            try {
                JSONObject formats = player.optJSONObject("streamingData");
                JSONArray adaptive = formats == null ? null : formats.optJSONArray("adaptiveFormats");
                JSONArray progressive = formats == null ? null : formats.optJSONArray("formats");
                if ((adaptive == null || adaptive.length() == 0)
                        && (progressive == null || progressive.length() == 0)) {
                    reason += ": YouTube returned no playable formats";
                } else {
                    reason += "; the available format may require signature deciphering";
                }
            } catch (Exception ignored) { }
            return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.NOT_FOUND, "text/plain",
                    reason);
        }

        return "360p".equals(mode) ? serveOrMux(session, videoId, config, url) : serve(session, url);
    }

    /**
     * The height a request asks for: "q=720" from the links this proxy writes, or the format
     * number of the legacy clients ("fmt=22"). 0 when the request does not say.
     */
    private static int requestedHeight(Map<String, String> query) {
        int height = parseHeight(query.get("q"));
        if (height > 0) return height;
        String fmt = query.get("fmt");
        if (fmt == null) return 0;
        String value = fmt.trim();
        if ("37".equals(value)) return 1080;
        if ("22".equals(value)) return 720;
        if ("35".equals(value)) return 480;
        if ("34".equals(value) || "18".equals(value) || "3".equals(value)) return 360;
        if ("5".equals(value) || "6".equals(value) || "1".equals(value)) return 360;
        return parseHeight(value);
    }

    private static int parseHeight(String value) {
        if (value == null) return 0;
        try {
            int height = Integer.parseInt(value.trim().replace("p", ""));
            return height >= 144 && height <= 2160 ? height : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * A YouTube stream link is fetched here, with the user agent it was made for, and passed on
     * (Range requests included). Handed to the phone's media player as a redirect, it is fetched
     * with the player's own user agent and refused with 403, so the video never starts. Any
     * other link, or one that cannot be relayed, is redirected as before.
     */
    private static NanoHTTPD.Response serve(NanoHTTPD.IHTTPSession session, String url) {
        NanoHTTPD.Response relayed = relay(session, url);
        return relayed != null ? relayed : redirectTo(url);
    }

    /**
     * The single 360p file, relayed; when YouTube refuses it (the links of the browser clients
     * need a token this proxy does not have), 360p muxed from the streams of the clients whose
     * links are not refused; the plain redirect only as the last resort.
     */
    private static NanoHTTPD.Response serveOrMux(NanoHTTPD.IHTTPSession session, String videoId,
                                                 Config config, String plainUrl) {
        String vr = PlayerLookup.findVr360Url(videoId, config);
        if (vr != null) {
            NanoHTTPD.Response direct = relay(session, vr);
            if (direct != null) return direct;
        } else {
            android.util.Log.i("VideoRedirect", "No ANDROID_VR itag 18 for " + videoId);
        }
        String url = PlayerLookup.withToken(plainUrl, config);
        NanoHTTPD.Response relayed = relay(session, url);
        if (relayed != null) return relayed;
        // Some sessions want the token bound to the video instead of the visitor.
        String videoToken = PlayerLookup.poToken(videoId, config);
        if (!videoToken.isEmpty() && url.contains("pot=")) {
            relayed = relay(session, url.replaceFirst("pot=[^&]*", "pot=" + android.net.Uri.encode(videoToken)));
            if (relayed != null) return relayed;
        }
        try {
            android.util.Log.i("VideoRedirect", "Muxing 360p for " + videoId
                    + " instead of the refused file");
            return muxed(session, videoId, config, 360);
        } catch (Exception e) {
            android.util.Log.w("VideoRedirect", "No muxed 360p for " + videoId + " either: " + e);
        }
        return redirectTo(url);
    }

    /** The relayed stream, or null when the link is not YouTube's or YouTube refuses it. */
    private static NanoHTTPD.Response relay(NanoHTTPD.IHTTPSession session, String url) {
        // Old phones often cannot open an instance's link themselves, so it is relayed too.
        boolean youtube = InvidiousLookup.isYouTubeHost(url);
        if (!youtube && android.os.Build.VERSION.SDK_INT >= 23) return null;
        java.net.HttpURLConnection conn = null;
        try {
            conn = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("User-Agent", userAgentFor(url));
            conn.setRequestProperty("Accept-Encoding", "identity");
            String range = session.getHeaders().get("range");
            if (range != null) conn.setRequestProperty("Range", range);
            int code = conn.getResponseCode();
            if (code != 200 && code != 206) {
                android.util.Log.w("VideoRedirect", "Stream relay: HTTP " + code + " for the link of "
                        + "client " + PlayerLookup.streamClient(url));
                conn.disconnect();
                return null;
            }
            String type = conn.getContentType();
            if (type == null) type = "video/mp4";
            // getContentLengthLong() is API 24; the header works on every version.
            long length = -1;
            try {
                String header = conn.getHeaderField("Content-Length");
                if (header != null) length = Long.parseLong(header.trim());
            } catch (NumberFormatException ignored) {
                // Unreadable length: send the stream chunked.
            }
            RelayStream body = new RelayStream(conn.getInputStream(), conn);
            NanoHTTPD.Response.IStatus status = code == 206
                    ? NanoHTTPD.Response.Status.PARTIAL_CONTENT : NanoHTTPD.Response.Status.OK;
            NanoHTTPD.Response response = length >= 0
                    ? NanoHTTPD.newFixedLengthResponse(status, type, body, length)
                    : NanoHTTPD.newChunkedResponse(status, type, body);
            String contentRange = conn.getHeaderField("Content-Range");
            if (contentRange != null) response.addHeader("Content-Range", contentRange);
            response.addHeader("Accept-Ranges", "bytes");
            response.addHeader("Cache-Control", "no-store");
            return response;
        } catch (Exception e) {
            android.util.Log.w("VideoRedirect", "Stream relay failed: " + e);
            if (conn != null) conn.disconnect();
            return null;
        }
    }

    /** Closing the body ends the upstream connection too. */
    private static final class RelayStream extends java.io.FilterInputStream {
        private final java.net.HttpURLConnection conn;

        RelayStream(java.io.InputStream in, java.net.HttpURLConnection conn) {
            super(in);
            this.conn = conn;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws java.io.IOException {
            NowPlaying.sending();
            return super.read(buffer, offset, length);
        }

        @Override
        public void close() throws java.io.IOException {
            try {
                super.close();
            } finally {
                conn.disconnect();
            }
        }
    }

    /**
     * 302, not 301: a permanent redirect is cached by players and HTTP stacks, which kept
     * serving the stream of the previously selected format (and expired stream URLs).
     */
    private static NanoHTTPD.Response redirectTo(String url) {
        NanoHTTPD.Response resp = NanoHTTPD.newFixedLengthResponse(
                NanoHTTPD.Response.Status.FOUND, "text/plain", "");
        resp.addHeader("Location", url);
        resp.addHeader("Cache-Control", "no-cache, no-store, must-revalidate");
        resp.addHeader("Pragma", "no-cache");
        resp.addHeader("Expires", "0");
        return resp;
    }
}
