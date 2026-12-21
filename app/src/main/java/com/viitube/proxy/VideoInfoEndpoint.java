package com.viitube.proxy;

import android.content.Context;
import fi.iki.elonen.NanoHTTPD;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

/**
 * Odpowiednik get_video_xml() z Pythona: zwraca metadane wideo jako XML entry.
 * media:content wewnątrz wskazuje na /get_video?video_id=... , który robi redirect na googlevideo.com.
 */
public class VideoInfoEndpoint implements Endpoint {

    @Override
    public NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session, String[] params,
                                      Config config, Context context) throws Exception {
        String videoId = params[0];
        JSONObject player = PlayerLookup.fetchUploadMetadata(videoId, config, context);
        JSONObject details = player.optJSONObject("videoDetails");

        if (details == null) {
            return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.NOT_FOUND,
                    "text/plain", "video not found");
        }

        String host = session.getHeaders().get("host");
        String baseUrl = "http://" + (host != null ? host : "127.0.0.1:8080");

        JSONObject microformat = player.optJSONObject("microformat");
        JSONObject microformatRenderer = microformat == null ? null
                : microformat.optJSONObject("playerMicroformatRenderer");
        String publishDate = microformatRenderer == null ? ""
                : microformatRenderer.optString("publishDate", "");
        if (publishDate.trim().isEmpty() && microformatRenderer != null) {
            publishDate = microformatRenderer.optString("uploadDate", "");
        }
        String thumbnail = thumbnail(details);
        if (thumbnail.isEmpty()) {
            thumbnail = "https://i.ytimg.com/vi/" + videoId + "/maxresdefault.jpg";
        }
        String atomDate = publishDate.trim().isEmpty() ? "" : InnertubeEndpoint.toAtomDate(publishDate);

        Map<String, String> vars = new HashMap<String, String>();
        vars.put("videoId", videoId);
        vars.put("title", details.optString("title", ""));
        vars.put("description", details.optString("shortDescription", ""));
        vars.put("author", details.optString("author", ""));
        vars.put("channelId", details.optString("channelId", ""));
        vars.put("viewCount", details.optString("viewCount", "0"));
        vars.put("lengthSeconds", details.optString("lengthSeconds", "0"));
        vars.put("baseUrl", baseUrl);
        vars.put("thumbnail", thumbnail);
        vars.put("published", atomDate);

        String template = TemplateStore.load(context, "video_entry.xml");
        String xml = XmlUtil.render(template, vars);

        return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK,
                "application/atom+xml; charset=utf-8", xml);
    }

    private static String thumbnail(JSONObject details) {
        JSONObject container = details == null ? null : details.optJSONObject("thumbnail");
        org.json.JSONArray thumbnails = container == null ? null : container.optJSONArray("thumbnails");
        if (thumbnails == null || thumbnails.length() == 0) return "";
        // The final thumbnail is generally the highest-resolution one in Innertube's ordered list.
        for (int i = thumbnails.length() - 1; i >= 0; i--) {
            JSONObject item = thumbnails.optJSONObject(i);
            if (item == null) continue;
            String url = item.optString("url", "").trim();
            if (url.startsWith("https://") || url.startsWith("http://")) return url;
        }
        return "";
    }
}
