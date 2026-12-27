package com.viitube.proxy;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

/**
 * Comment answers name the author by "@handle". This finds the channel's name: first from an
 * InnerTube browse (as ChannelEndpoint reads it), then from the channel's RSS feed.
 */
final class AuthorNames {

    interface Fallback {
        String name(String channelId) throws Exception;
    }

    private static final Pattern CHANNEL_ID = Pattern.compile("UC[0-9A-Za-z_-]{22}");
    private static final Pattern TITLE = Pattern.compile("<title>([^<]*)</title>");
    private static final long WAIT_MS = 9000;
    private static final String TAG = "AuthorNames";

    private static final Map<String, String> CACHE =
            new LinkedHashMap<String, String>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
                    return size() > 3000;
                }
            };
    private static final ExecutorService POOL = Executors.newFixedThreadPool(8);

    /** Replaces the handles in {@code comments}; a name not found in time stays a handle. */
    static void apply(List<InnertubeEndpoint.Comment> comments, final Fallback fallback) {
        Map<String, Future<?>> pending = new HashMap<String, Future<?>>();
        for (InnertubeEndpoint.Comment comment : comments) {
            final String id = comment.authorId;
            if (!comment.author.startsWith("@") || !CHANNEL_ID.matcher(id).matches()
                    || cached(id) != null || pending.containsKey(id)) continue;
            pending.put(id, POOL.submit(new Runnable() {
                @Override
                public void run() {
                    String name = "";
                    try {
                        name = fallback.name(id);
                        if (name.isEmpty()) note("browse gave no title for " + id);
                    } catch (Exception e) {
                        note("browse failed for " + id + ": " + e);
                    }
                    if (name.isEmpty()) name = fromFeed(id);
                    if (!name.isEmpty()) {
                        synchronized (CACHE) { CACHE.put(id, name); }
                    }
                }
            }));
        }
        long end = System.currentTimeMillis() + WAIT_MS;
        for (Future<?> future : pending.values()) {
            try {
                future.get(Math.max(1, end - System.currentTimeMillis()), TimeUnit.MILLISECONDS);
            } catch (Exception ignored) {
                // Still running: it fills the cache for the next answer.
            }
        }
        int left = 0;
        int withoutId = 0;
        for (InnertubeEndpoint.Comment comment : comments) {
            if (!comment.author.startsWith("@")) continue;
            String name = cached(comment.authorId);
            if (name != null) {
                comment.author = name;
            } else {
                left++;
                if (!CHANNEL_ID.matcher(comment.authorId).matches()) withoutId++;
            }
        }
        for (int i = 0; i < comments.size() && i < 5; i++) {
            note("author sent: " + comments.get(i).author);
        }
        note(comments.size() + " comments, " + left + " still handles, "
                + withoutId + " without a channel id");
    }

    private static final LinkedList<String> NOTES = new LinkedList<String>();

    static void note(String line) {
        android.util.Log.i(TAG, line);
        String time = new java.text.SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        synchronized (NOTES) {
            NOTES.add(time + " " + line);
            if (NOTES.size() > 80) NOTES.removeFirst();
        }
    }

    /** What /proxy/names shows: readable on the phone, without adb. */
    static String report() {
        StringBuilder text = new StringBuilder("Comment name lookups, proxy 0.5.117\n\n");
        synchronized (NOTES) {
            if (NOTES.isEmpty()) text.append("No lookup has run since the proxy started.\n");
            for (String line : NOTES) text.append(line).append('\n');
        }
        return text.toString();
    }

    private static String cached(String id) {
        synchronized (CACHE) { return CACHE.get(id); }
    }

    private static String fromFeed(String id) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(
                    "https://www.youtube.com/feeds/videos.xml?channel_id=" + id).openConnection();
            connection.setConnectTimeout(2500);
            connection.setReadTimeout(2500);
            int code = connection.getResponseCode();
            if (code != 200) {
                note("feed " + code + " for " + id);
                return "";
            }
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(connection.getInputStream(), "UTF-8"));
            StringBuilder head = new StringBuilder();
            char[] buffer = new char[1024];
            int read;
            while (head.length() < 8192 && (read = reader.read(buffer)) > 0) {
                head.append(buffer, 0, read);
                Matcher title = TITLE.matcher(head);
                if (title.find()) return unescape(title.group(1).trim());
            }
        } catch (Exception e) {
            note("feed failed for " + id + ": " + e);
        } finally {
            if (connection != null) connection.disconnect();
        }
        return "";
    }

    private static String unescape(String text) {
        return text.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                .replace("&#39;", "'").replace("&apos;", "'").replace("&amp;", "&");
    }

    static String fromBrowse(JSONObject response) {
        JSONObject metadata = response.optJSONObject("metadata");
        JSONObject channel = metadata == null ? null : metadata.optJSONObject("channelMetadataRenderer");
        return channel == null ? "" : channel.optString("title", "");
    }
}
