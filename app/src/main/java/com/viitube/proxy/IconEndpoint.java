package com.viitube.proxy;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import fi.iki.elonen.NanoHTTPD;

/**
 * Small images the proxy draws itself, for rows whose icon the apps have no drawable for:
 * GET /proxy/icon/add.png is the blue "+" of the Library's "New playlist" row (12.45.56 has only
 * a white "+" in its icon table, which is invisible on the white Library);
 * /proxy/icon/category_Music.png (Gaming, News, Movies) are the Trending categories;
 * /proxy/icon/history.png, videos.png and purchases.png are the 15.33 Library's link rows.
 */
public class IconEndpoint implements Endpoint {

    /** The blue of YouTube's links in the 2017 apps. */
    static final int BLUE = 0xFF167AC6;
    private static volatile byte[] add;

    @Override
    public NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session, String[] params,
                                     Config config, Context context) throws Exception {
        String uri = session.getUri();
        String name = uri.substring(uri.lastIndexOf('/') + 1);
        boolean dark = config != null && config.getBool("dark_theme", false);
        String cacheKey = name + "_" + dark;
        byte[] png = CATEGORIES.get(cacheKey);
        if (png == null) {
            if (name.equals("notifications_empty.png")) {
                png = notificationsEmptyBell();
            } else if (name.equals("transparent.png")) {
                png = transparentPixel();
            } else if (name.equals("add.png")) {
                png = drawPlus(dark);
            } else if (name.equals("library_v2.png")) {
                // The client's own ic_logged_out_library_light, the folder 15.x shows.
                png = YoutubeiResponses.asset("library_folder.png");
            } else if (name.equals("subscriptions_v2.png")) {
                png = drawSubscriptions();
            } else if (name.equals("history_grey.png")) {
                // For the Library's History row: one grey that reads on light and dark.
                png = tinted(libraryIcon("history", false), 0xFF909090);
            } else if (name.equals("history.png") || name.equals("videos.png") || name.equals("purchases.png")
                    || name.equals("yt_outline_arrow_time_black_24.png")
                    || name.equals("yt_outline_my_videos_black_24.png")
                    || name.equals("yt_outline_download_black_24.png")
                    || name.equals("yt_outline_film_strip_black_24.png")
                    || name.equals("yt_outline_youtube_logo_icon_black_24.png")
                    || name.equals("yt_outline_dollar_sign_circle_black_24.png")
                    || name.equals("yt_outline_bar_graph_box_vertical_black_24.png")
                    || name.equals("yt_outline_help_black_24.png")
                    || name.equals("yt_outline_music_black_24.png")
                    || name.equals("yt_outline_child_black_24.png")) {
                String key = name;
                if (name.contains("arrow_time")) key = "history";
                else if (name.contains("my_videos")) key = "videos";
                else if (name.contains("download")) key = "downloads";
                else if (name.contains("film_strip")) key = "movies";
                else if (name.contains("youtube_logo")) key = "youtube_logo";
                else if (name.contains("dollar_sign")) key = "dollar_circle";
                else if (name.contains("bar_graph")) key = "bar_graph";
                else if (name.contains("help")) key = "help";
                else if (name.contains("music")) key = "music";
                else if (name.contains("child")) key = "kids";
                else key = name.substring(0, name.length() - 4);
                png = libraryIcon(key, dark);
            } else if (name.startsWith("explore_") && name.endsWith(".png")) {
                png = exploreTile(name.substring("explore_".length(), name.length() - 4));
            } else if (name.startsWith("category_") && name.endsWith(".png")) {
                png = category(name.substring("category_".length(), name.length() - 4), dark);
            } else {
                png = null;
            }
            if (png != null) CATEGORIES.put(cacheKey, png);
        }
        if (png == null) {
            return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.NOT_FOUND,
                    "text/plain", "no such icon");
        }
        NanoHTTPD.Response response = NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK,
                "image/png", new java.io.ByteArrayInputStream(png), png.length);
        response.addHeader("Cache-Control", "max-age=86400");
        return response;
    }


    /**
     * The big filled bell of the empty Notifications page (screenshot 84600), 360x1050 px = 120x350 dp
     * at 3x: Material "notifications" glyph in a 120 dp box with 190 dp of transparent space above
     * (so the bell sits near the middle of the page) and 40 dp below (gap to the title).
     */
    static final int BELL_W_DP = 120, BELL_H_DP = 350;
    private static byte[] notificationsEmptyBell() {
        final float px = 3f;
        Bitmap bitmap = Bitmap.createBitmap((int) (BELL_W_DP * px), (int) (BELL_H_DP * px), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(0xFF606060);
        float u = BELL_W_DP * px / 24f;          // one glyph unit
        canvas.translate(0, 190 * px);
        canvas.scale(u, u);
        Path bell = new Path();
        bell.moveTo(18, 16); bell.lineTo(18, 11);
        bell.cubicTo(18, 7.93f, 16.36f, 5.36f, 13.5f, 4.68f);
        bell.lineTo(13.5f, 4);
        bell.cubicTo(13.5f, 3.17f, 12.83f, 2.5f, 12, 2.5f);
        bell.cubicTo(11.17f, 2.5f, 10.5f, 3.17f, 10.5f, 4);
        bell.lineTo(10.5f, 4.68f);
        bell.cubicTo(7.63f, 5.36f, 6, 7.92f, 6, 11);
        bell.lineTo(6, 16); bell.lineTo(4, 18); bell.lineTo(4, 19);
        bell.lineTo(20, 19); bell.lineTo(20, 18); bell.lineTo(18, 16);
        bell.close();
        canvas.drawPath(bell, paint);
        Path clapper = new Path();
        clapper.moveTo(12, 22);
        clapper.cubicTo(13.1f, 22, 14, 21.1f, 14, 20);
        clapper.lineTo(10, 20);
        clapper.cubicTo(10, 21.1f, 10.89f, 22, 12, 22);
        clapper.close();
        canvas.drawPath(clapper, paint);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        bitmap.recycle();
        return out.toByteArray();
    }

    /** A transparent placeholder for the proxy's text-only blue ALL channel-bar entry. */
    private static byte[] transparentPixel() {
        byte[] known = CATEGORIES.get("transparent_placeholder");
        if (known != null) return known;
        Bitmap bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        bitmap.recycle();
        byte[] png = out.toByteArray();
        CATEGORIES.put("transparent_placeholder", png);
        return png;
    }

    private static final java.util.Map<String, byte[]> CATEGORIES =
            java.util.Collections.synchronizedMap(new java.util.HashMap<String, byte[]>());

    /**
     * The Trending tab's category pictures of the 2018 apps: a dark grey circle with a white
     * sign - a note for music, a game pad, a newspaper, a film strip. Drawn once each.
     */
    /** Colours of the Explore tiles (left, right), read off the 2020 app's tiles in the dark theme. */
    private static int[] exploreColors(String key) {
        if (key.equals("Trending")) return new int[] {0xFFB02E3B, 0xFF8A2A33};
        if (key.equals("Music")) return new int[] {0xFF1E9A8E, 0xFF176F68};
        if (key.equals("Gaming")) return new int[] {0xFFB5655A, 0xFF8C4F46};
        if (key.equals("News")) return new int[] {0xFF14589C, 0xFF0F4274};
        if (key.equals("Movies")) return new int[] {0xFFB89A1E, 0xFF8C7617};
        return new int[] {0xFF565873, 0xFF42445A};
    }

    private static String exploreLabel(String key) {
        if (key.equals("Movies")) return YoutubeiResponses.tr("Movies & Shows");
        if (key.equals("Fashion")) return YoutubeiResponses.tr("Fashion & Beauty");
        return YoutubeiResponses.tr(key);
    }

    /**
     * One Explore tile, 480x270 (16:9, the shape the app gives a card's picture): rounded, in the
     * category's colour, with the app's own white icon (assets/explore_ic_*.png, taken from the
     * client's drawables; Fashion's hanger is drawn) over the name.
     */
    private static byte[] exploreTile(String key) {
        String cacheKey = "explore_tile_" + key;
        byte[] known = CATEGORIES.get(cacheKey);
        if (known != null) return known;
        int w = 480, h = 270;
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int[] colors = exploreColors(key);
        paint.setShader(new android.graphics.LinearGradient(0, 0, w, 0, colors[0], colors[1],
                android.graphics.Shader.TileMode.CLAMP));
        canvas.drawRoundRect(new RectF(0, 0, w, h), 24f, 24f, paint);
        paint.setShader(null);
        paint.setColor(0xFFFFFFFF);
        float iconSize = 112f;
        float iconX = 36f, iconY = 34f;
        if (key.equals("Fashion")) {
            Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            stroke.setColor(0xFFFFFFFF);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(8f);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            float u = iconSize / 96f;
            Path hanger = new Path();
            hanger.moveTo(iconX + 48 * u, iconY + 50 * u);
            hanger.lineTo(iconX + 48 * u, iconY + 40 * u);
            hanger.quadTo(iconX + 48 * u, iconY + 28 * u, iconX + 58 * u, iconY + 28 * u);
            hanger.quadTo(iconX + 68 * u, iconY + 28 * u, iconX + 68 * u, iconY + 20 * u);
            hanger.moveTo(iconX + 48 * u, iconY + 50 * u);
            hanger.lineTo(iconX + 10 * u, iconY + 76 * u);
            hanger.lineTo(iconX + 86 * u, iconY + 76 * u);
            hanger.close();
            canvas.drawPath(hanger, stroke);
        } else {
            byte[] raw = YoutubeiResponses.asset("explore_ic_" + key.toLowerCase(java.util.Locale.US) + ".png");
            if (raw != null) {
                Bitmap icon = android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.length);
                if (icon != null) {
                    canvas.drawBitmap(icon, null,
                            new RectF(iconX, iconY, iconX + iconSize, iconY + iconSize), paint);
                }
            }
        }
        String label = exploreLabel(key);
        paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        float size = 46f;
        paint.setTextSize(size);
        while (paint.measureText(label) > w - 72f && size > 24f) {
            size -= 2f;
            paint.setTextSize(size);
        }
        canvas.drawText(label, 36f, h - 36f, paint);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        byte[] png = out.toByteArray();
        CATEGORIES.put(cacheKey, png);
        return png;
    }

    private static byte[] category(String name, boolean dark) {
        String key = "category_" + name + "_" + dark;
        byte[] known = CATEGORIES.get(key);
        if (known != null) return known;
        int size = 176;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(dark ? 0xFF303030 : 0xFFE0E0E0);
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint);
        paint.setColor(dark ? 0xFFFFFFFF : 0xFF000000);
        float u = size / 100f;
        if (name.equals("Music")) {
            canvas.drawCircle(40 * u, 66 * u, 10 * u, paint);
            canvas.drawCircle(66 * u, 60 * u, 10 * u, paint);
            canvas.drawRect(46 * u, 30 * u, 50 * u, 66 * u, paint);
            canvas.drawRect(72 * u, 24 * u, 76 * u, 60 * u, paint);
            android.graphics.Path beam = new android.graphics.Path();
            beam.moveTo(46 * u, 30 * u);
            beam.lineTo(76 * u, 24 * u);
            beam.lineTo(76 * u, 32 * u);
            beam.lineTo(46 * u, 38 * u);
            beam.close();
            canvas.drawPath(beam, paint);
        } else if (name.equals("Gaming")) {
            canvas.drawRoundRect(new android.graphics.RectF(24 * u, 36 * u, 76 * u, 64 * u),
                    12 * u, 12 * u, paint);
            paint.setColor(dark ? 0xFF303030 : 0xFFE0E0E0);
            canvas.drawRect(32 * u, 48 * u, 46 * u, 52 * u, paint);
            canvas.drawRect(37 * u, 43 * u, 41 * u, 57 * u, paint);
            canvas.drawCircle(60 * u, 46 * u, 3.5f * u, paint);
            canvas.drawCircle(67 * u, 53 * u, 3.5f * u, paint);
        } else if (name.equals("News")) {
            canvas.drawRect(28 * u, 28 * u, 72 * u, 72 * u, paint);
            paint.setColor(dark ? 0xFF303030 : 0xFFE0E0E0);
            canvas.drawRect(34 * u, 34 * u, 48 * u, 48 * u, paint);
            canvas.drawRect(52 * u, 36 * u, 66 * u, 39 * u, paint);
            canvas.drawRect(52 * u, 43 * u, 66 * u, 46 * u, paint);
            for (int line = 0; line < 4; line++) {
                float y = (53 + line * 5) * u;
                canvas.drawRect(34 * u, y, 66 * u, y + 2.5f * u, paint);
            }
        } else if (name.equals("Movies")) {
            canvas.drawRect(30 * u, 26 * u, 70 * u, 74 * u, paint);
            paint.setColor(dark ? 0xFF303030 : 0xFFE0E0E0);
            canvas.drawRect(40 * u, 30 * u, 60 * u, 48 * u, paint);
            canvas.drawRect(40 * u, 52 * u, 60 * u, 70 * u, paint);
            for (int hole = 0; hole < 5; hole++) {
                float y = (29 + hole * 9) * u;
                canvas.drawRect(32.5f * u, y, 36.5f * u, y + 4.5f * u, paint);
                canvas.drawRect(63.5f * u, y, 67.5f * u, y + 4.5f * u, paint);
            }
        } else {
            bitmap.recycle();
            return null;
        }
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        bitmap.recycle();
        byte[] png = out.toByteArray();
        CATEGORIES.put(key, png);
        return png;
    }

    /** The grey of the Library's own row icons: readable on the dark and on the white Library. */
    static final int LIBRARY_GREY = 0xFF909090;

    /**
     * The icons of the 15.33 Library's History, Your videos and Purchases rows (the app's icon
     * table has no drawable this proxy could name for them): a clock with a back arrow, a play
     * button in a frame and a price tag, 96x96, drawn once each.
     */
    private static byte[] libraryIcon(String name, boolean dark) {
        String key = "library_outline_" + name + "_" + dark;
        byte[] known = CATEGORIES.get(key);
        if (known != null) return known;
        int size = 96;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setColor(dark ? 0xFFFFFFFF : 0xFF000000);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(5f);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);

        if (name.equals("history")) {
            // Outline clock circle
            canvas.drawCircle(48f, 50f, 26f, stroke);
            // Outline back arrow
            Path arrow = new Path();
            arrow.moveTo(30f, 36f);
            arrow.lineTo(24f, 48f);
            arrow.lineTo(36f, 48f);
            canvas.drawPath(arrow, stroke);
            // Clock hands
            canvas.drawLine(48f, 36f, 48f, 50f, stroke);
            canvas.drawLine(48f, 50f, 58f, 56f, stroke);
        } else if (name.equals("videos")) {
            // Outline video frame
            canvas.drawRoundRect(new RectF(18f, 24f, 78f, 72f), 8f, 8f, stroke);
            // Outline play triangle
            Path play = new Path();
            play.moveTo(40f, 38f);
            play.lineTo(40f, 58f);
            play.lineTo(60f, 48f);
            play.close();
            canvas.drawPath(play, stroke);
        } else if (name.equals("downloads")) {
            // Outline download tray line
            canvas.drawLine(24f, 70f, 72f, 70f, stroke);
            // Outline down arrow
            canvas.drawLine(48f, 24f, 48f, 58f, stroke);
            Path arrow = new Path();
            arrow.moveTo(34f, 44f);
            arrow.lineTo(48f, 58f);
            arrow.lineTo(62f, 44f);
            canvas.drawPath(arrow, stroke);
        } else if (name.equals("movies")) {
            // Outline film strip
            canvas.drawRoundRect(new RectF(20f, 28f, 76f, 68f), 4f, 4f, stroke);
            canvas.drawLine(20f, 41f, 76f, 41f, stroke);
            canvas.drawLine(20f, 55f, 76f, 55f, stroke);
        } else if (name.equals("youtube_logo")) {
            canvas.drawRoundRect(new RectF(16f, 26f, 80f, 70f), 10f, 10f, stroke);
            Path play = new Path();
            play.moveTo(40f, 40f);
            play.lineTo(40f, 56f);
            play.lineTo(58f, 48f);
            play.close();
            canvas.drawPath(play, stroke);
        } else if (name.equals("dollar_circle")) {
            canvas.drawCircle(48f, 48f, 26f, stroke);
            canvas.drawLine(48f, 26f, 48f, 70f, stroke);
            Path topLoop = new Path();
            topLoop.moveTo(56f, 34f);
            topLoop.cubicTo(56f, 30f, 40f, 30f, 40f, 42f);
            topLoop.cubicTo(40f, 54f, 56f, 54f, 56f, 62f);
            topLoop.cubicTo(56f, 74f, 40f, 74f, 40f, 70f);
            canvas.drawPath(topLoop, stroke);
        } else if (name.equals("bar_graph")) {
            canvas.drawRect(new RectF(20f, 24f, 76f, 72f), stroke);
            canvas.drawRect(new RectF(28f, 50f, 36f, 64f), stroke);
            canvas.drawRect(new RectF(44f, 40f, 52f, 64f), stroke);
            canvas.drawRect(new RectF(60f, 30f, 68f, 64f), stroke);
        } else if (name.equals("help")) {
            canvas.drawCircle(48f, 48f, 26f, stroke);
            Path q = new Path();
            q.moveTo(38f, 38f);
            q.cubicTo(38f, 26f, 58f, 26f, 58f, 40f);
            q.cubicTo(58f, 54f, 48f, 50f, 48f, 62f);
            canvas.drawPath(q, stroke);
            canvas.drawCircle(48f, 72f, 3f, stroke);
        } else if (name.equals("music")) {
            canvas.drawCircle(36f, 62f, 10f, stroke);
            canvas.drawCircle(68f, 54f, 10f, stroke);
            canvas.drawLine(46f, 62f, 46f, 30f, stroke);
            canvas.drawLine(78f, 54f, 78f, 22f, stroke);
            canvas.drawLine(46f, 30f, 78f, 22f, stroke);
        } else if (name.equals("kids")) {
            canvas.drawCircle(48f, 48f, 26f, stroke);
            canvas.drawCircle(38f, 42f, 4f, stroke);
            canvas.drawCircle(58f, 42f, 4f, stroke);
            Path smile = new Path();
            smile.addArc(new RectF(38f, 48f, 58f, 62f), 0f, 180f);
            canvas.drawPath(smile, stroke);
        } else {
            bitmap.recycle();
            return null;
        }
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        bitmap.recycle();
        byte[] png = out.toByteArray();
        CATEGORIES.put(key, png);
        return png;
    }

    /** The same picture with every pixel in one colour, keeping its transparency. */
    private static byte[] tinted(byte[] png, int colour) {
        Bitmap source = android.graphics.BitmapFactory.decodeByteArray(png, 0, png.length);
        Bitmap bitmap = Bitmap.createBitmap(source.getWidth(), source.getHeight(), Bitmap.Config.ARGB_8888);
        Paint paint = new Paint();
        paint.setColorFilter(new android.graphics.PorterDuffColorFilter(colour,
                android.graphics.PorterDuff.Mode.SRC_IN));
        new Canvas(bitmap).drawBitmap(source, 0, 0, paint);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        source.recycle();
        bitmap.recycle();
        return out.toByteArray();
    }

    private static byte[] drawPlus(boolean dark) {
        int size = 96;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(BLUE);  // blue in both themes (was black/white from the proxy's own dark_theme switch)
        float stroke = size * 0.09f;
        float from = size * 0.22f;
        float to = size * 0.78f;
        float middle = size / 2f;
        canvas.drawRect(middle - stroke / 2, from, middle + stroke / 2, to, paint);
        canvas.drawRect(from, middle - stroke / 2, to, middle + stroke / 2, paint);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        bitmap.recycle();
        return out.toByteArray();
    }

    /** The signed-out Subscriptions zero state picture (the app has no drawable for SUBS_ZERO_STATE). */
    private static byte[] drawSubscriptions() {
        Bitmap bitmap = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(0xFF757575);
        canvas.drawRect(75, 58, 125, 67, paint);
        canvas.drawRect(67, 74, 133, 83, paint);
        canvas.drawRect(59, 90, 141, 140, paint);
        // The triangle is a see-through hole, so the page background shows in it on any theme.
        paint.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR));
        Path play = new Path();
        play.moveTo(92, 103);
        play.lineTo(92, 127);
        play.lineTo(111, 115);
        play.close();
        canvas.drawPath(play, paint);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        bitmap.recycle();
        return out.toByteArray();
    }
}
