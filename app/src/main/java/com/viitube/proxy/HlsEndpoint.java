package com.viitube.proxy;

import android.content.Context;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import fi.iki.elonen.NanoHTTPD;

/**
 * Experiment for long videos on Android below 6.0: YouTube's HLS playlist is passed to the
 * phone's media player through this proxy, so nothing has to be muxed first.
 * Paths: /hls/VIDEO/index.m3u8, then /hls/VIDEO/NUMBER.m3u8 and /hls/VIDEO/NUMBER.ts.
 */
public class HlsEndpoint implements Endpoint {

    private static final String TAG = "Hls";
    private static final int MAX_HEIGHT = 360;
    private static final String TYPE = "application/vnd.apple.mpegurl";
    private static final Pattern URI = Pattern.compile("URI=\"([^\"]*)\"");

    /** One prepared video: its cut-down master playlist and the links behind the numbers. */
    private static final class Video {
        String userAgent;
        String master;          // links still YouTube's own
        String masterUrl;
        long created = System.currentTimeMillis();
        final List<String> links = new ArrayList<String>();
        final Map<String, Integer> numbers = new java.util.HashMap<String, Integer>();
    }

    private static final Map<String, Video> VIDEOS = new LinkedHashMap<String, Video>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Video> eldest) {
            return size() > 3;
        }
    };

    /** Looks the playlist up; false when no client offers one that can be used. */
    static boolean prepare(String videoId, Config config) {
        synchronized (VIDEOS) {
            Video known = VIDEOS.get(videoId);
            if (known != null && System.currentTimeMillis() - known.created < 30L * 60 * 1000) {
                return true;
            }
        }
        for (String[] found : PlayerLookup.hlsManifests(videoId, config)) {
            try {
                Video video = new Video();
                video.userAgent = found[2];
                video.masterUrl = found[1];
                video.master = cutDown(HttpClient.getUrl(found[1], found[2]));
                if (video.master == null) {
                    android.util.Log.w(TAG, found[0] + ": no H.264 variant in the playlist");
                    continue;
                }
                android.util.Log.i(TAG, videoId + ": playlist from " + found[0] + "\n" + video.master
                        .replaceAll("https://[^\\s\"]+", "(link)"));
                synchronized (VIDEOS) {
                    VIDEOS.put(videoId, video);
                }
                return true;
            } catch (IOException e) {
                android.util.Log.w(TAG, found[0] + " playlist: " + e.getMessage());
            }
        }
        android.util.Log.w(TAG, videoId + ": no usable HLS playlist");
        return false;
    }

    /**
     * One variant of the master playlist: the best up to 360p, preferring one that carries its
     * own sound, with the sound rendition it names otherwise.
     */
    static String cutDown(String master) {
        String[] lines = master.split("\r?\n");
        String bestInfo = null, bestLink = null;
        int bestScore = Integer.MIN_VALUE;
        for (int i = 0; i + 1 < lines.length; i++) {
            String info = lines[i];
            if (!info.startsWith("#EXT-X-STREAM-INF") || !info.contains("avc1")) continue;
            Matcher size = Pattern.compile("RESOLUTION=(\\d+)x(\\d+)").matcher(info);
            int height = size.find()
                    ? Math.min(Integer.parseInt(size.group(1)), Integer.parseInt(size.group(2))) : 0;
            int score = height <= MAX_HEIGHT ? 10000 + height : -height;
            if (info.contains("mp4a") && !info.contains("AUDIO=")) score += 100000;
            if (score > bestScore) {
                bestScore = score;
                bestInfo = info;
                bestLink = lines[i + 1];
            }
        }
        if (bestLink == null) return null;
        StringBuilder out = new StringBuilder("#EXTM3U\n");
        Matcher group = Pattern.compile("AUDIO=\"([^\"]*)\"").matcher(bestInfo);
        if (group.find()) {
            String sound = null;
            for (String line : lines) {
                if (line.startsWith("#EXT-X-MEDIA") && line.contains("TYPE=AUDIO")
                        && line.contains("GROUP-ID=\"" + group.group(1) + "\"")
                        && (sound == null || line.contains("DEFAULT=YES"))) {
                    sound = line;
                }
            }
            if (sound != null) out.append(sound).append('\n');
        }
        // A subtitle group that is not listed would make the playlist invalid.
        bestInfo = bestInfo.replaceAll(",(SUBTITLES|CLOSED-CAPTIONS)=(\"[^\"]*\"|NONE)", "");
        return out.append(bestInfo).append('\n').append(bestLink).append('\n').toString();
    }

    /** The playlist with every link replaced by a numbered one on this proxy. */
    private static String rewrite(Video video, String text, String from, String base)
            throws IOException {
        StringBuilder out = new StringBuilder();
        boolean playlistNext = false;
        for (String line : text.split("\r?\n")) {
            if (line.startsWith("#")) {
                Matcher uri = URI.matcher(line);
                if (uri.find()) {
                    boolean playlist = line.startsWith("#EXT-X-MEDIA");
                    line = line.substring(0, uri.start(1))
                            + local(video, from, uri.group(1), base, playlist)
                            + line.substring(uri.end(1));
                }
                playlistNext = line.startsWith("#EXT-X-STREAM-INF");
            } else if (line.length() > 0) {
                line = local(video, from, line, base, playlistNext);
                playlistNext = false;
            }
            out.append(line).append('\n');
        }
        return out.toString();
    }

    private static String local(Video video, String from, String link, String base,
                                boolean playlist) throws IOException {
        String absolute = new URL(new URL(from), link).toString();
        synchronized (video) {
            Integer number = video.numbers.get(absolute);
            if (number == null) {
                number = video.links.size();
                video.links.add(absolute);
                video.numbers.put(absolute, number);
            }
            return base + number + (playlist ? ".m3u8" : ".ts");
        }
    }

    @Override
    public NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session, String[] params,
                                     Config config, Context context) throws Exception {
        String[] path = session.getUri().split("/");    // "", "hls", video, file
        if (path.length < 4) return missing();
        String videoId = path[2], file = path[3];
        Video video;
        synchronized (VIDEOS) {
            video = VIDEOS.get(videoId);
        }
        if (video == null) {
            if (!InnertubeEndpoint.isValidVideoId(videoId) || !prepare(videoId, config)) {
                return missing();
            }
            synchronized (VIDEOS) {
                video = VIDEOS.get(videoId);
            }
        }
        String base = "http://" + session.getHeaders().get("host") + "/hls/" + videoId + "/";
        if (file.startsWith("index")) {
            return playlist(rewrite(video, video.master, video.masterUrl, base));
        }
        String link;
        try {
            int number = Integer.parseInt(file.substring(0, file.indexOf('.')));
            synchronized (video) {
                link = video.links.get(number);
            }
        } catch (RuntimeException e) {
            return missing();
        }
        if (file.contains(".m3u8")) {
            return playlist(rewrite(video, HttpClient.getUrl(link, video.userAgent), link, base));
        }
        NowPlaying.requested(videoId);
        return segment(link, video.userAgent);
    }

    private static NanoHTTPD.Response segment(String link, String userAgent) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(link).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", userAgent);
        conn.setRequestProperty("Accept-Encoding", "identity");
        int code = conn.getResponseCode();
        if (code != 200) {
            android.util.Log.w(TAG, "segment: HTTP " + code);
            conn.disconnect();
            return missing();
        }
        return NanoHTTPD.newChunkedResponse(NanoHTTPD.Response.Status.OK, "video/mp2t",
                conn.getInputStream());
    }

    private static NanoHTTPD.Response playlist(String text) {
        return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK, TYPE, text);
    }

    private static NanoHTTPD.Response missing() {
        return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.NOT_FOUND,
                "text/plain", "not found");
    }
}
