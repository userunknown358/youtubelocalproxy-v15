package com.viitube.proxy;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;

import fi.iki.elonen.NanoHTTPD;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * GET /proxy/thumb/VIDEOID_PERCENT.jpg: a video's thumbnail with the red "watched so far" bar
 * along its bottom edge, as the 15.33 Library's Recent shelf draws it. The app's cards have no
 * field this proxy could fill with the progress, so the bar is painted into the picture: the
 * thumbnail (16:9) is fetched from i.ytimg.com, the bar drawn over it, and the result kept in
 * the disk cache.
 */
public class WatchedThumbEndpoint implements Endpoint {

    private static final Pattern NAME = Pattern.compile("([A-Za-z0-9_-]{11})_(\\d{1,3})\\.jpg");
    private static final String AREA = "watched";
    private static final long CACHE_BYTES = 24L * 1024 * 1024;
    private static final String AGENT = "Mozilla/5.0";

    @Override
    public NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session, String[] params,
                                     Config config, Context context) throws Exception {
        DiskCache.init(context);
        String uri = session.getUri();
        String name = uri.substring(uri.lastIndexOf('/') + 1);
        Matcher matcher = NAME.matcher(name);
        if (!matcher.matches()) return notFound();
        String id = matcher.group(1);
        int percent = Math.max(1, Math.min(100, Integer.parseInt(matcher.group(2))));
        String key = id + "_" + percent;
        byte[] jpeg = DiskCache.get(AREA, key);
        if (jpeg == null) {
            jpeg = render(id, percent);
            if (jpeg == null) return notFound();
            DiskCache.put(AREA, key, jpeg, CACHE_BYTES);
        }
        NanoHTTPD.Response response = NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK,
                "image/jpeg", new java.io.ByteArrayInputStream(jpeg), jpeg.length);
        response.addHeader("Cache-Control", "max-age=3600");
        return response;
    }

    private static NanoHTTPD.Response notFound() {
        return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.NOT_FOUND,
                "text/plain", "no such thumbnail");
    }

    /** hq720 (1280x720) where the video has one, else mqdefault (320x180): both are 16:9, no bars. */
    private static byte[] fetch(String id) {
        String[] names = {"hq720.jpg", "mqdefault.jpg"};
        for (String name : names) {
            try {
                byte[] bytes = HttpClient.getBytes("https://i.ytimg.com/vi/" + id + "/" + name,
                        AGENT, 8000, 12000);
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
                // A missing picture can come back as a small placeholder instead of a 404.
                if (bounds.outWidth >= 300) return bytes;
            } catch (Exception e) {
                android.util.Log.i("WatchedThumb", name + " of " + id + ": " + e);
            }
        }
        return null;
    }

    private static byte[] render(String id, int percent) {
        byte[] source = fetch(id);
        if (source == null) return null;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(source, 0, source.length, bounds);
        int sample = 1;
        while (bounds.outWidth / sample > 800) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        Bitmap decoded = BitmapFactory.decodeByteArray(source, 0, source.length, options);
        if (decoded == null) return null;
        int width = decoded.getWidth();
        int height = decoded.getHeight();
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawBitmap(decoded, 0f, 0f, null);
        decoded.recycle();

        float bar = Math.max(4f, height * 0.055f);
        Paint paint = new Paint();
        paint.setColor(0xCCBDBDBD);
        canvas.drawRect(0f, height - bar, width, height, paint);
        paint.setColor(0xFFFF0000);
        canvas.drawRect(0f, height - bar, width * (percent / 100f), height, paint);

        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out);
        bitmap.recycle();
        return out.toByteArray();
    }
}
