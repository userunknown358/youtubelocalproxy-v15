package com.viitube.proxy;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Shader;
import android.util.Base64;

import fi.iki.elonen.NanoHTTPD;

import java.security.MessageDigest;

/**
 * GET /proxy/avatar/BASE64URL.png: a channel picture drawn by the proxy, for the Subscriptions
 * channel bar of the 15.33+ apps.
 *
 * The Trending bar's pictures are made by {@link IconEndpoint}: full-size PNG circles that fill
 * the whole picture. The Subscriptions bar used to hand the app YouTube's own small avatar
 * address (usually "=s48" or "=s88") and only claim 192 px in the response, so the app got a
 * tiny picture. This endpoint does for channel pictures what IconEndpoint does for the
 * categories: it fetches the avatar at a large size, crops it square, scales it to a real
 * {@link #SIZE} px image, masks it to a circle that fills the picture and serves the PNG, kept in
 * the disk cache. Nothing is changed in the client app.
 *
 * The path holds the source address, URL-safe Base64 without padding, so the rendered picture
 * is a pure function of the path.
 */
public class ChannelAvatarEndpoint implements Endpoint {

    /** Real pixel size of the served picture; ChannelBarProto declares the same 192 px. */
    static final int SIZE = 192;

    private static final String AREA = "avatars";
    private static final long CACHE_BYTES = 16L * 1024 * 1024;
    private static final String AGENT = "Mozilla/5.0";

    @Override
    public NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session, String[] params,
                                     Config config, Context context) throws Exception {
        DiskCache.init(context);
        String uri = session.getUri();
        String name = uri.substring(uri.lastIndexOf('/') + 1);
        if (name.endsWith(".png")) name = name.substring(0, name.length() - 4);
        // "x.inset.png": the circle at the channel row's size inside the preview's larger slot.
        boolean inset = name.endsWith(".inset");
        if (inset) name = name.substring(0, name.length() - 6);
        String source = decode(name);
        if (source == null) return notFound();

        String key = sha1(source);
        byte[] png = DiskCache.get(AREA, key);
        if (png == null) {
            png = render(source);
            if (png == null) {
                // Not cached: a failed fetch should be tried again next time.
                png = placeholder();
            } else {
                DiskCache.put(AREA, key, png, CACHE_BYTES);
            }
        }
        if (inset) png = inset(png);
        NanoHTTPD.Response response = NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK,
                "image/png", new java.io.ByteArrayInputStream(png), png.length);
        response.addHeader("Cache-Control", "max-age=3600");
        return response;
    }

    /** The proxy address of the picture for {@code avatarUrl} (an absolute YouTube avatar URL). */
    static String proxyUrl(String avatarUrl) {
        String encoded = Base64.encodeToString(avatarUrl.getBytes(java.nio.charset.Charset.forName("UTF-8")),
                Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
        return "http://127.0.0.1:8080/proxy/avatar/" + encoded + ".png";
    }

    /** A sharp copy through this endpoint; a source that is not a YouTube picture stays as it is. */
    static String sharpUrl(String avatarUrl) {
        if (avatarUrl.startsWith("//")) avatarUrl = "https:" + avatarUrl;
        return allowedHost(avatarUrl) ? proxyUrl(avatarUrl) : avatarUrl;
    }

    /** {@link #sharpUrl}, drawn at the channel row's size (111 px against the slot's 139). */
    static String insetUrl(String avatarUrl) {
        String url = sharpUrl(avatarUrl);
        return url.startsWith("http://127.0.0.1:8080/proxy/avatar/")
                ? url.substring(0, url.length() - 4) + ".inset.png" : url;
    }

    /** The circle shrunk, at the left edge (as the channel avatar) and centred vertically. */
    private static byte[] inset(byte[] png) {
        Bitmap full = BitmapFactory.decodeByteArray(png, 0, png.length);
        Bitmap out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        float side = SIZE * 111f / 139f;
        float top = (SIZE - side) / 2f;
        new Canvas(out).drawBitmap(full, null, new android.graphics.RectF(0, top, side, top + side),
                new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
        full.recycle();
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        out.compress(Bitmap.CompressFormat.PNG, 100, bytes);
        out.recycle();
        return bytes.toByteArray();
    }

    private static NanoHTTPD.Response notFound() {
        return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.NOT_FOUND,
                "text/plain", "no such avatar");
    }

    /** The source address from the path, or null when it is not an https YouTube picture. */
    private static String decode(String name) {
        try {
            byte[] raw = Base64.decode(name, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
            String url = new String(raw, "UTF-8");
            if (url.startsWith("//")) url = "https:" + url;
            if (url.startsWith("http://")) url = "https://" + url.substring("http://".length());
            return allowedHost(url) ? url : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** Only YouTube's own picture hosts: this endpoint must not fetch arbitrary addresses. */
    private static boolean allowedHost(String url) {
        if (!url.startsWith("https://")) return false;
        String rest = url.substring("https://".length());
        int end = rest.length();
        for (int i = 0; i < rest.length(); i++) {
            char c = rest.charAt(i);
            if (c == '/' || c == '?' || c == '#') {
                end = i;
                break;
            }
        }
        String authority = rest.substring(0, end).toLowerCase(java.util.Locale.US);
        // A user-info part ("good.host@evil.host") would change the real host.
        if (authority.indexOf('@') >= 0) return false;
        int colon = authority.indexOf(':');
        String host = colon >= 0 ? authority.substring(0, colon) : authority;
        return host.equals("ggpht.com") || host.endsWith(".ggpht.com")
                || host.endsWith(".googleusercontent.com")
                || host.endsWith(".ytimg.com")
                || host.equals("youtube.com") || host.endsWith(".youtube.com");
    }

    /** YouTube's avatar addresses carry their size ("=s88-c-k-..."): ask for 240 px. */
    private static String large(String url) {
        return url.replaceFirst("([=/])s\\d+(-|$|/)", "$1s240$2");
    }

    private static byte[] fetch(String url) {
        String[] candidates = {large(url), url};
        for (int i = 0; i < candidates.length; i++) {
            if (i == 1 && candidates[1].equals(candidates[0])) break;
            try {
                byte[] bytes = HttpClient.getBytes(candidates[i], AGENT, 8000, 12000);
                if (bytes != null && bytes.length > 0) return bytes;
            } catch (Exception e) {
                android.util.Log.i("ChannelAvatar", candidates[i] + ": " + e);
            }
        }
        return null;
    }

    /** Square crop, scaled to SIZE x SIZE, circle mask filling the whole picture. */
    private static byte[] render(String url) {
        byte[] source = fetch(url);
        if (source == null) return null;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(source, 0, source.length, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
        int sample = 1;
        while (Math.min(bounds.outWidth, bounds.outHeight) / (sample * 2) >= SIZE) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        Bitmap decoded = BitmapFactory.decodeByteArray(source, 0, source.length, options);
        if (decoded == null) return null;

        int side = Math.min(decoded.getWidth(), decoded.getHeight());
        Bitmap square = Bitmap.createBitmap(decoded, (decoded.getWidth() - side) / 2,
                (decoded.getHeight() - side) / 2, side, side);
        Bitmap scaled = Bitmap.createScaledBitmap(square, SIZE, SIZE, true);
        if (square != decoded) square.recycle();
        if (scaled != decoded) decoded.recycle();

        Bitmap out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        paint.setShader(new BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        canvas.drawCircle(SIZE / 2f, SIZE / 2f, SIZE / 2f, paint);
        scaled.recycle();

        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        out.compress(Bitmap.CompressFormat.PNG, 100, bytes);
        out.recycle();
        return bytes.toByteArray();
    }

    /** A grey circle, served when the picture could not be fetched (and not cached). */
    private static byte[] placeholder() {
        Bitmap out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(0xFFBDBDBD);
        canvas.drawCircle(SIZE / 2f, SIZE / 2f, SIZE / 2f, paint);
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        out.compress(Bitmap.CompressFormat.PNG, 100, bytes);
        out.recycle();
        return bytes.toByteArray();
    }

    private static String sha1(String text) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-1").digest(text.getBytes("UTF-8"));
        StringBuilder hex = new StringBuilder();
        for (byte b : digest) hex.append(String.format("%02x", b & 0xff));
        return hex.toString();
    }
}
