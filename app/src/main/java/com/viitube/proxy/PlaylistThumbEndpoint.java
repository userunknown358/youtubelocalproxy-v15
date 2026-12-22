package com.viitube.proxy;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;

import fi.iki.elonen.NanoHTTPD;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * GET /proxy/playlist_thumb?v=VIDEO_ID&n=COUNT (or u=IMAGE_URL): a 16:9 playlist thumbnail with the
 * video count and playlist icon on a dark panel over its right third, drawn here so that it can go
 * on the same wide card as a video.
 */
public class PlaylistThumbEndpoint implements Endpoint {

    private static final int WIDTH = 960, HEIGHT = 540;
    private static final Map<String, byte[]> CACHE = new LinkedHashMap<String, byte[]>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, byte[]> eldest) {
            return size() > 24;
        }
    };

    @Override
    public NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session, String[] params,
                                     Config config, Context context) throws Exception {
        String video = param(session, "v");
        String url = param(session, "u");
        String count = param(session, "n");
        String key = video + "|" + url + "|" + count;
        byte[] jpeg;
        synchronized (CACHE) {
            jpeg = CACHE.get(key);
        }
        if (jpeg == null) {
            Bitmap source = null;
            if (video.matches("[A-Za-z0-9_-]{11}")) {
                source = load("https://i.ytimg.com/vi/" + video + "/hq720.jpg");
                if (source == null) source = load("https://i.ytimg.com/vi/" + video + "/hqdefault.jpg");
            }
            if (source == null && url.matches("https://[A-Za-z0-9.-]+\\.(ytimg|ggpht|googleusercontent)\\.com/.*")) {
                source = load(url);
            }
            jpeg = draw(source, count);
            // A failed download is not remembered, so the next request tries again.
            if (source != null) {
                source.recycle();
                synchronized (CACHE) {
                    CACHE.put(key, jpeg);
                }
            }
        }
        return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK, "image/jpeg",
                new ByteArrayInputStream(jpeg), jpeg.length);
    }

    private static String param(NanoHTTPD.IHTTPSession session, String name) {
        String value = session.getParms().get(name);
        return value == null ? "" : value;
    }

    private static Bitmap load(String url) {
        try {
            byte[] data = HttpClient.getBytes(url, "Mozilla/5.0", 8000, 8000);
            return data == null ? null : BitmapFactory.decodeByteArray(data, 0, data.length);
        } catch (Exception e) {
            return null;
        }
    }

    private static byte[] draw(Bitmap source, String count) {
        Bitmap out = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        canvas.drawColor(0xFF303030);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (source != null) {
            // Centre crop to 16:9, which also removes the black bars of the 4:3 thumbnail.
            int w = source.getWidth(), h = source.getHeight();
            int cropW = Math.min(w, h * 16 / 9), cropH = Math.min(h, w * 9 / 16);
            Rect from = new Rect((w - cropW) / 2, (h - cropH) / 2, (w + cropW) / 2, (h + cropH) / 2);
            canvas.drawBitmap(source, from, new Rect(0, 0, WIDTH, HEIGHT), paint);
        }
        float left = WIDTH * 2f / 3f;
        float centre = (left + WIDTH) / 2f;
        paint.setColor(0xCC000000);
        canvas.drawRect(left, 0, WIDTH, HEIGHT, paint);
        paint.setColor(0xFFFFFFFF);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(42);
        if (!count.isEmpty()) canvas.drawText(count, centre, 254, paint);
        // The playlist glyph: three lines, the lowest one short, and a play triangle.
        float x = centre - 24, y = 284;
        canvas.drawRect(x, y, x + 48, y + 5, paint);
        canvas.drawRect(x, y + 13, x + 48, y + 18, paint);
        canvas.drawRect(x, y + 26, x + 28, y + 31, paint);
        Path play = new Path();
        play.moveTo(x + 33, y + 23);
        play.lineTo(x + 49, y + 32);
        play.lineTo(x + 33, y + 41);
        play.close();
        canvas.drawPath(play, paint);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        out.compress(Bitmap.CompressFormat.JPEG, 90, bytes);
        out.recycle();
        return bytes.toByteArray();
    }
}
