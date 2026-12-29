package com.viitube.proxy;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Videos and channels the user asked not to see ("Not interested", "Don't recommend channel",
 * "Block channel"). Kept on the phone only; feeds, search and Up next are filtered as they are
 * read, so removing an entry brings the videos back.
 */
final class BlockList {

    /** Start of the action tokens the video menu sends to comment/perform_comment_action. */
    static final String TOKEN = "vtpblock|";
    static final String BLOCK_PAGE = "VTPBLOCK_";

    private static final String PREFS = "blocklist";
    private static final String CHANGED = "changed";

    private static SharedPreferences prefs;
    /** Keys: "v|videoId", "c|channelId" or "c|name:channel name". Values: what to show. */
    private static final Map<String, String> ENTRIES = new LinkedHashMap<String, String>();
    private static final Map<String, String> NAMES = new LinkedHashMap<String, String>();
    private static volatile long changedAt;

    private BlockList() { }

    static synchronized void init(Context context) {
        if (prefs != null) return;
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            if (entry.getKey().indexOf('|') == 1) ENTRIES.put(entry.getKey(), String.valueOf(entry.getValue()));
        }
        changedAt = prefs.getLong(CHANGED, 0);
    }

    /** Cached answers older than this are stale. */
    static long changedAt() {
        return changedAt;
    }

    /** Makes cached answers stale (a setting that changes what feeds show was changed). */
    static void touch() {
        changedAt = System.currentTimeMillis();
    }

    static synchronized void blockVideo(String videoId, String title) {
        if (videoId.length() == 0) return;
        put("v|" + videoId, title.length() == 0 ? videoId : title);
    }

    /** The signed-in account's own channel, which can never be blocked or filtered. */
    static boolean own(String channelId) {
        return YouTubeAuth.signedIn() && channelId.length() > 0
                && channelId.equals(YouTubeAuth.ownChannel());
    }

    static synchronized boolean videoBlocked(String videoId) {
        return ENTRIES.containsKey("v|" + videoId);
    }

    static synchronized void blockChannel(String channelId, String name) {
        if (own(channelId)) return;
        String key = channelKey(channelId, name);
        if (key == null) return;
        put(key, name.length() == 0 ? channelId : name);
    }

    private static String channelKey(String channelId, String name) {
        if (channelId.length() > 0) return "c|" + channelId;
        return name.length() > 0 ? "c|name:" + name : null;
    }

    private static void put(String key, String label) {
        ENTRIES.put(key, label);
        changedAt = System.currentTimeMillis();
        if (prefs != null) prefs.edit().putString(key, label).putLong(CHANGED, changedAt).commit();
    }

    static synchronized void remove(String key) {
        if (ENTRIES.remove(key) == null) return;
        changedAt = System.currentTimeMillis();
        if (prefs != null) prefs.edit().remove(key).putLong(CHANGED, changedAt).commit();
    }

    /** {key, label} of every entry. */
    static synchronized List<String[]> entries() {
        List<String[]> out = new ArrayList<String[]>();
        for (Map.Entry<String, String> entry : ENTRIES.entrySet()) {
            out.add(new String[]{entry.getKey(), entry.getValue()});
        }
        return out;
    }

    /** Keeps the name of a channel whose page was drawn, for its Block button. */
    static synchronized void remember(String channelId, String name) {
        if (NAMES.size() > 200) NAMES.clear();
        NAMES.put(channelId, name);
    }

    static synchronized String nameOf(String channelId) {
        String name = NAMES.get(channelId);
        return name == null ? "" : name;
    }

    static synchronized boolean channelBlocked(String channelId, String name) {
        if (own(channelId)) return false;
        if (channelId.length() > 0 && ENTRIES.containsKey("c|" + channelId)) return true;
        if (name.length() == 0) return false;
        if (ENTRIES.containsKey("c|name:" + name)) return true;
        // Some feed entries carry only the channel's name.
        if (channelId.length() == 0) {
            for (Map.Entry<String, String> entry : ENTRIES.entrySet()) {
                if (entry.getKey().startsWith("c|") && entry.getValue().equals(name)) return true;
            }
        }
        return false;
    }

    static synchronized List<InnertubeEndpoint.Video> filter(List<InnertubeEndpoint.Video> videos) {
        boolean dates = DateFilter.active();
        boolean countries = CountryFilter.active();
        if (videos == null || (ENTRIES.isEmpty() && !dates && !countries)) return videos;
        if (countries) CountryFilter.resolveVideos(videos, Config.peek(), 40);
        if (dates) DateFilter.resolveBorderline(videos, Config.peek(), 40);
        List<InnertubeEndpoint.Video> out = new ArrayList<InnertubeEndpoint.Video>(videos.size());
        for (InnertubeEndpoint.Video video : videos) {
            if (own(video.channelId)) {
                out.add(video);
                continue;
            }
            if (ENTRIES.containsKey("v|" + video.id) || channelBlocked(video.channelId, video.channel)) continue;
            // Settings > Date filter: uploaded after the cutoff, or by a channel created after it.
            if (dates && DateFilter.videoTooNew(video)) continue;
            // Settings > Hidden countries.
            if (countries && CountryFilter.videoHidden(video)) continue;
            out.add(video);
        }
        return out;
    }

    /** Carries out a menu token; false when the action is not one of ours. */
    static boolean handle(String action) {
        int at = action.indexOf(TOKEN);
        if (at < 0) return false;
        String[] parts = action.substring(at + TOKEN.length()).split("\\|", 3);
        if (parts.length == 3) {
            if ("v".equals(parts[0])) blockVideo(parts[1], parts[2]);
            else if ("c".equals(parts[0])) blockChannel(parts[1], parts[2]);
        }
        return true;
    }
}
