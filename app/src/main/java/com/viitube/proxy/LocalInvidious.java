package com.viitube.proxy;

import android.content.Context;
import fi.iki.elonen.NanoHTTPD;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The proxy's own Invidious: it answers {@code /api/v1/videos/ID} in the shape of an Invidious
 * instance (formatStreams, adaptiveFormats with init/index ranges) out of the player answers
 * {@link PlayerLookup} already gets from YouTube, so playback no longer needs somebody else's
 * instance. {@link InvidiousLookup} asks it in-process first; the same answer is also served on
 * the proxy's port for other apps that speak the Invidious API.
 *
 * Limits, the same as for the proxy's own playback: the links are YouTube's direct links (an
 * instance with "local=true" would relay them), so what YouTube cuts off after the first minute
 * for a client without a PO token is cut off here too, and no progressive 720p exists (itag 22
 * is gone from YouTube). Streams are only as good as the clients of PlayerLookup get.
 */
public final class LocalInvidious implements Endpoint {

    /** The name {@link InvidiousLookup} gives this instance in its list of instances. */
    static final String INSTANCE = "local:";

    @Override
    public NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session, String[] pathParams,
                                     Config config, Context context) throws Exception {
        String videoId = pathParams.length == 0 ? "" : pathParams[0];
        if (!InnertubeEndpoint.isValidVideoId(videoId)) return json(NanoHTTPD.Response.Status.BAD_REQUEST,
                new JSONObject().put("error", "Invalid video id"));
        try {
            JSONObject answer = answer(videoId, config);
            if (answer == null) return json(NanoHTTPD.Response.Status.NOT_FOUND,
                    new JSONObject().put("error", "No playable streams"));
            return json(NanoHTTPD.Response.Status.OK, answer);
        } catch (Exception e) {
            return json(NanoHTTPD.Response.Status.INTERNAL_ERROR,
                    new JSONObject().put("error", String.valueOf(e.getMessage())));
        }
    }

    private static NanoHTTPD.Response json(NanoHTTPD.Response.IStatus status, JSONObject body) {
        return NanoHTTPD.newFixedLengthResponse(status, "application/json", body.toString());
    }

    /**
     * The Invidious answer for a video, or null when YouTube gave nothing to play. Progressive
     * files come from the playback player (itag 18 and any 22 it still offers); the DASH streams
     * come from the first client whose answer can be muxed (init and index ranges present).
     */
    static JSONObject answer(String videoId, Config config) throws Exception {
        JSONObject playback = null;
        try {
            playback = PlayerLookup.fetchPlaybackPlayer(videoId, config, "360p");
        } catch (Exception e) {
            android.util.Log.i("LocalInvidious", "Playback player of " + videoId + " failed: " + e);
        }
        // One mux client is enough (the first that answers); asking all of them cost several
        // requests for every video that was opened.
        JSONObject dash = PlayerLookup.fetchFirstMuxCandidate(videoId, config);
        if (dash == null) dash = playback;
        if (playback == null && dash == null) return null;

        JSONArray formatStreams = new JSONArray();
        JSONArray progressive = formats(playback, "formats");
        for (int i = 0; i < progressive.length(); i++) {
            JSONObject format = progressive.optJSONObject(i);
            JSONObject out = format == null ? null : convert(format, false, config);
            if (out != null) formatStreams.put(out);
        }
        JSONArray adaptiveFormats = new JSONArray();
        JSONArray adaptive = formats(dash, "adaptiveFormats");
        for (int i = 0; i < adaptive.length(); i++) {
            JSONObject format = adaptive.optJSONObject(i);
            JSONObject out = format == null ? null : convert(format, true, config);
            if (out != null) adaptiveFormats.put(out);
        }
        if (formatStreams.length() == 0 && adaptiveFormats.length() == 0) return null;

        JSONObject details = playback != null ? playback.optJSONObject("videoDetails")
                : dash.optJSONObject("videoDetails");
        JSONObject answer = new JSONObject();
        answer.put("type", "video");
        answer.put("videoId", videoId);
        if (details != null) {
            answer.put("title", details.optString("title", ""));
            answer.put("author", details.optString("author", ""));
            answer.put("authorId", details.optString("channelId", ""));
            answer.put("lengthSeconds", parse(details.optString("lengthSeconds", "0")));
            answer.put("liveNow", details.optBoolean("isLiveContent", false)
                    && details.optBoolean("isLive", false));
        }
        answer.put("formatStreams", formatStreams);
        answer.put("adaptiveFormats", adaptiveFormats);
        return answer;
    }

    private static JSONArray formats(JSONObject player, String key) {
        JSONObject streaming = player == null ? null : player.optJSONObject("streamingData");
        JSONArray array = streaming == null ? null : streaming.optJSONArray(key);
        return array == null ? new JSONArray() : array;
    }

    /** One player-answer format as an Invidious format, or null when it has no usable link. */
    private static JSONObject convert(JSONObject format, boolean adaptive, Config config)
            throws Exception {
        String url = PlayerLookup.withToken(PlayerLookup.formatUrl(format), config);
        if (url == null || url.isEmpty()) return null;
        String mime = format.optString("mimeType", "");
        JSONObject out = new JSONObject();
        // Invidious writes numbers as strings in these fields.
        out.put("url", url);
        out.put("itag", String.valueOf(format.optInt("itag", 0)));
        out.put("type", mime);
        out.put("bitrate", String.valueOf(format.optInt("bitrate", 0)));
        out.put("clen", format.optString("contentLength", ""));
        out.put("lmt", format.optString("lastModified", ""));
        out.put("projectionType", format.optString("projectionType", "RECTANGULAR"));
        int index = mime.indexOf('/');
        int semicolon = mime.indexOf(';');
        if (index > 0) out.put("container", mime.substring(index + 1,
                semicolon > index ? semicolon : mime.length()));
        if (mime.startsWith("video/")) {
            int height = format.optInt("height", 0);
            int width = format.optInt("width", 0);
            if (height > 0) {
                out.put("size", width + "x" + height);
                String label = format.optString("qualityLabel", height + "p");
                out.put("qualityLabel", label);
                out.put("resolution", label.replaceAll("[^0-9].*$", "") + "p");
            }
            out.put("fps", format.optInt("fps", 30));
        } else if (mime.startsWith("audio/")) {
            out.put("audioQuality", format.optString("audioQuality", ""));
            out.put("audioSampleRate", parse(format.optString("audioSampleRate", "0")));
            out.put("audioChannels", format.optInt("audioChannels", 2));
        }
        if (adaptive) {
            JSONObject init = format.optJSONObject("initRange");
            JSONObject idx = format.optJSONObject("indexRange");
            if (init != null) out.put("init", init.optString("start", "0") + "-" + init.optString("end", "0"));
            if (idx != null) out.put("index", idx.optString("start", "0") + "-" + idx.optString("end", "0"));
        } else {
            out.put("quality", format.optString("quality", ""));
        }
        return out;
    }

    private static long parse(String value) {
        try {
            return Long.parseLong(value.trim());
        } catch (Exception e) {
            return 0;
        }
    }
}
