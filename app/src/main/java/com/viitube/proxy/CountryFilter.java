package com.viitube.proxy;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

/**
 * "Hidden countries" (Settings > Hidden countries): channels whose About page names one of the
 * listed countries are left out, with their videos and comments. The country is the one the
 * channel owner chose; a channel that names none is never hidden. Countries are typed as names
 * ("United States") or two-letter codes ("US"), separated by commas. Your own channel is exempt.
 *
 * <p>The country costs a request per channel (its About page), so lists look up the channels they
 * show (up to 40 per list, six at a time) and the answers are kept on the phone. Comments only
 * use countries already known.
 */
final class CountryFilter {
    static final String KEY_LIST = "hidden_countries";
    private static final String PREFS = "countryfilter";

    private static SharedPreferences prefs;
    /** Channel id -> country name as the channel gives it, "" when it gives none. */
    private static final Map<String, String> COUNTRY = new HashMap<String, String>();

    private static String parsedFor = null;
    private static Set<String> parsed = new HashSet<String>();

    private CountryFilter() { }

    static synchronized void init(Context context) {
        if (prefs != null) return;
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            if (entry.getValue() instanceof String) COUNTRY.put(entry.getKey(), (String) entry.getValue());
        }
    }

    /** The hidden countries as lower-case names. */
    private static synchronized Set<String> hidden() {
        Config config = Config.peek();
        String text = config == null ? "" : config.getString(KEY_LIST, "");
        if (text.equals(parsedFor)) return parsed;
        Set<String> names = new HashSet<String>();
        for (String part : text.split("[,;\\n]")) {
            String item = part.trim();
            if (item.isEmpty()) continue;
            names.add(item.toLowerCase(Locale.ROOT));
            if (item.length() == 2) {
                String name = new Locale("", item.toUpperCase(Locale.ROOT)).getDisplayCountry(Locale.ENGLISH);
                if (!name.isEmpty()) names.add(name.toLowerCase(Locale.ROOT));
            }
        }
        parsedFor = text;
        parsed = names;
        return names;
    }

    static boolean active() {
        return !hidden().isEmpty();
    }

    private static boolean matches(String country) {
        if (country == null || country.trim().isEmpty()) return false;
        return hidden().contains(country.trim().toLowerCase(Locale.ROOT));
    }

    /** Called when a channel's About panel was read. */
    static void remember(String channelId, String country) {
        if (channelId == null || channelId.isEmpty()) return;
        String value = country == null ? "" : country.trim();
        synchronized (CountryFilter.class) {
            COUNTRY.put(channelId, value);
            if (prefs != null) prefs.edit().putString(channelId, value).apply();
        }
    }

    private static synchronized String known(String channelId) {
        return channelId == null ? null : COUNTRY.get(channelId);
    }

    /** True when the channel's already known country is hidden (no request). */
    static boolean channelHiddenKnown(String channelId) {
        if (!active() || channelId == null || channelId.isEmpty() || BlockList.own(channelId)) return false;
        return matches(known(channelId));
    }

    /** Whether the channel is in a hidden country; looks it up when not known yet. */
    static boolean channelHidden(String channelId, Config config) {
        if (!active() || channelId == null || channelId.isEmpty() || BlockList.own(channelId)) return false;
        if (known(channelId) == null) {
            try {
                ChannelEndpoint.fetchChannelInfo(channelId, config);
            } catch (Exception e) {
                android.util.Log.i("CountryFilter", "country of " + channelId + " unknown: " + e);
                return false;
            }
        }
        return matches(known(channelId));
    }

    /** Looks up the countries of the channels of a list (up to {@code cap} new ones). */
    static void resolve(Iterable<String> channelIds, final Config config, int cap) {
        if (!active() || config == null) return;
        Set<String> seen = new HashSet<String>();
        List<Callable<Void>> jobs = new ArrayList<Callable<Void>>();
        for (final String id : channelIds) {
            if (id == null || id.isEmpty() || !seen.add(id) || known(id) != null || BlockList.own(id)) continue;
            if (jobs.size() >= cap) break;
            jobs.add(new Callable<Void>() {
                @Override
                public Void call() {
                    channelHidden(id, config);
                    return null;
                }
            });
        }
        if (jobs.isEmpty()) return;
        try {
            DateFilter.LOOKUPS.invokeAll(jobs, 40, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static void resolveVideos(List<InnertubeEndpoint.Video> videos, Config config, int cap) {
        if (videos == null || !active()) return;
        List<String> ids = new ArrayList<String>(videos.size());
        for (InnertubeEndpoint.Video video : videos) ids.add(video.channelId);
        resolve(ids, config, cap);
    }

    static boolean videoHidden(InnertubeEndpoint.Video video) {
        return video != null && channelHiddenKnown(video.channelId);
    }

    /** Drops the videos of channels in hidden countries (looks the countries up first). */
    static List<InnertubeEndpoint.Video> filterVideos(List<InnertubeEndpoint.Video> videos, Config config, int cap) {
        if (videos == null || !active()) return videos;
        resolveVideos(videos, config, cap);
        List<InnertubeEndpoint.Video> out = new ArrayList<InnertubeEndpoint.Video>(videos.size());
        for (InnertubeEndpoint.Video video : videos) {
            if (!videoHidden(video)) out.add(video);
        }
        return out;
    }

    /** Drops the channels ({id, name, ...}) in hidden countries. */
    static List<String[]> filterChannels(List<String[]> channels, Config config) {
        if (channels == null || !active()) return channels;
        List<String> ids = new ArrayList<String>();
        for (String[] channel : channels) ids.add(channel[0]);
        resolve(ids, config, 60);
        List<String[]> out = new ArrayList<String[]>(channels.size());
        for (String[] channel : channels) {
            if (!channelHiddenKnown(channel[0])) out.add(channel);
        }
        return out;
    }

    /** Makes cached answers and comment lists be read again. */
    static void changed() {
        BlockList.touch();
        InnertubeEndpoint.dropCommentLists();
        InnertubeEndpoint.dropHistory();
        ChannelEndpoint.dropCommunity();
    }

    static synchronized int knownChannels() {
        return COUNTRY.size();
    }

    static synchronized void forgetChannels() {
        COUNTRY.clear();
        if (prefs != null) prefs.edit().clear().apply();
    }
}
