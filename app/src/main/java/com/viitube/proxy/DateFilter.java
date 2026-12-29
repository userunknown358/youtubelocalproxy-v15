package com.viitube.proxy;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Time filter": with a cutoff date set (Settings > Date filter) everything made AFTER that day
 * is left out: videos uploaded after it, channels created after it, comments written after it.
 * The cutoff day itself is kept. Off when the date is empty or the switch is off.
 *
 * <p>What YouTube tells us about time is often only a relative label ("3 years ago"). Such a
 * label is turned into its nominal date (3 years = 3 x 365 days before now) and compared with
 * the cutoff; since the real date can be up to one unit older, a label right at the border may
 * hide an item that was in fact just before the cutoff. Exact dates (ISO dates, "Mar 5, 2015")
 * are exact. An item whose time cannot be read at all is KEPT: hiding everything the proxy
 * cannot date would empty most feeds.
 *
 * <p>A channel's creation date is the "Joined ..." line of its About panel. It costs a request,
 * so feeds only use the dates already learned (kept on the phone); search results and the
 * channel page fetch it.
 */
final class DateFilter {
    static final String KEY_ON = "date_filter_on";
    static final String KEY_DATE = "date_filter_date";
    /** Only this many months before the cutoff are shown (0 = everything older too). */
    static final String KEY_MONTHS = "date_filter_window_months";
    static final int DEFAULT_MONTHS = 0;

    private static final String PREFS = "datefilter";

    private static final Pattern RELATIVE = Pattern.compile(
            "(\\d+)\\s*(seconds?|minutes?|hours?|days?|weeks?|months?|years?|s|m|h|d|w|mo|y)\\s+ago",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern ISO = Pattern.compile("\\d{4}-\\d{2}-\\d{2}.*");
    private static final Pattern WRITTEN = Pattern.compile("([A-Z][a-z]{2})[a-z]* (\\d{1,2}), (\\d{4})");
    private static final String[] MONTHS = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug",
            "sep", "oct", "nov", "dec"};
    private static final Pattern ISO_FULL = Pattern.compile(
            "\\d{4}-\\d{2}-\\d{2}(?:[T ]\\d{2}:\\d{2}(?::\\d{2}(?:\\.\\d{1,9})?)?)?\\s*(?:Z|[+-]\\d{2}:?\\d{2})?");
    private static final Pattern YMD = Pattern.compile("(\\d{4})-(\\d{2})-(\\d{2})");

    private static final Pattern YMD_FIND = Pattern.compile("(\\d{4})-(\\d{2})-(\\d{2})");

    private static SharedPreferences prefs;
    /** Channel id -> creation time (ms), -1 when YouTube gave none. Persisted. */
    private static final Map<String, Long> JOINED = new HashMap<String, Long>();

    private static String parsedFor = "";
    private static long parsedCutoff;

    private DateFilter() { }

    static synchronized void init(Context context) {
        if (prefs != null) return;
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Long) JOINED.put(entry.getKey(), (Long) value);
        }
    }

    /** The last moment (UTC) of the cutoff day; 0 when the filter is off or the date unreadable. */
    static long cutoff() {
        Config config = Config.peek();
        if (config == null || !config.getBool(KEY_ON, false)) return 0;
        return parseDay(config.getString(KEY_DATE, ""));
    }

    static boolean active() {
        return cutoff() > 0;
    }

    /** Earliest allowed cutoff day: January 1st 2006 (UTC). */
    static final long MINIMUM_MS = 1136073600000L;

    /** True when the switch is on and the set date is before the minimum: every request then fails. */
    static boolean belowMinimum() {
        long cutoff = cutoff();
        return cutoff > 0 && cutoff < MINIMUM_MS;
    }

    /** The start of the shown window (cutoff minus the months setting); 0 when there is none. */
    static long lowerBound() {
        long cutoff = cutoff();
        Config config = Config.peek();
        if (cutoff <= 0 || config == null) return 0;
        int months = config.getInt(KEY_MONTHS, DEFAULT_MONTHS);
        if (months <= 0) return 0;
        java.util.Calendar calendar = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US);
        calendar.setTimeInMillis(cutoff);
        calendar.add(java.util.Calendar.MONTH, -months);
        return calendar.getTimeInMillis();
    }

    /** True when a known time is after the cutoff or before the window's start. */
    static boolean outside(long time) {
        if (time <= 0) return false;
        long cutoff = cutoff();
        if (cutoff <= 0) return false;
        if (time > cutoff) return true;
        long lower = lowerBound();
        return lower > 0 && time < lower;
    }

    /** True when the last video with a readable date of a newest-first list is before the window. */
    static boolean beyondWindow(List<InnertubeEndpoint.Video> newestFirst) {
        long lower = lowerBound();
        if (lower <= 0 || newestFirst == null) return false;
        long now = System.currentTimeMillis();
        for (int i = newestFirst.size() - 1; i >= 0; i--) {
            long time = parse(newestFirst.get(i).published, now);
            if (time > 0) return time < lower;
        }
        return false;
    }

    /** End of the day "yyyy-MM-dd" in UTC, 0 when not a date. */
    static synchronized long parseDay(String day) {
        if (day == null) return 0;
        String text = day.trim();
        if (text.equals(parsedFor)) return parsedCutoff;
        long value = 0;
        Matcher m = YMD.matcher(text);
        if (m.matches()) {
            java.util.Calendar calendar = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US);
            calendar.clear();
            int month = Integer.parseInt(m.group(2));
            int date = Integer.parseInt(m.group(3));
            if (month >= 1 && month <= 12 && date >= 1 && date <= 31) {
                calendar.set(Integer.parseInt(m.group(1)), month - 1, date, 23, 59, 59);
                value = calendar.getTimeInMillis() + 999;
            }
        }
        parsedFor = text;
        parsedCutoff = value;
        return value;
    }

    /** A cutoff day typed in settings, normalized to yyyy-MM-dd, or null when it is not a date. */
    static String normalizeDay(String typed) {
        if (typed == null) return null;
        Matcher m = Pattern.compile("(\\d{4})[-/.](\\d{1,2})[-/.](\\d{1,2})").matcher(typed.trim());
        if (!m.matches()) return null;
        String text = String.format(Locale.US, "%s-%02d-%02d", m.group(1),
                Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
        return parseDay(text) > 0 ? text : null;
    }

    /**
     * The time a label stands for, in ms, or -1 when it says nothing about time. Reads ISO
     * dates, "Mar 5, 2015" (also with a leading "Joined " / "Published on ") and relative
     * labels ("3 years ago", "Streamed 2 weeks ago", "1d ago").
     */
    static long parse(String label, long now) {
        if (label == null) return -1;
        String text = label.trim();
        if (text.isEmpty()) return -1;
        if (ISO.matcher(text).matches()) {
            try {
                if (ISO_FULL.matcher(text).matches()) {
                    return ATOM.get().parse(InnertubeEndpoint.toAtomDate(text)).getTime();
                }
                Matcher y = YMD_FIND.matcher(text);
                if (y.find()) {
                    java.util.Calendar calendar = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US);
                    calendar.clear();
                    calendar.set(Integer.parseInt(y.group(1)), Integer.parseInt(y.group(2)) - 1,
                            Integer.parseInt(y.group(3)), 0, 0, 0);
                    return calendar.getTimeInMillis();
                }
            } catch (Exception e) {
                return -1;
            }
            return -1;
        }
        Matcher relative = RELATIVE.matcher(text);
        if (relative.find()) {
            long amount = Long.parseLong(relative.group(1));
            String unit = relative.group(2).toLowerCase(Locale.US);
            long unitMs = relativeUnitMs(unit);
            // "3 years ago" means between 3 and 4 years: the middle is the best single guess
            // (counting it as exactly 3 made videos just before the cutoff look newer than it).
            long age = unitMs >= 86_400_000L ? amount * unitMs + unitMs / 2 : amount * unitMs;
            return now - age;
        }
        Matcher written = WRITTEN.matcher(text);
        if (written.find()) {
            String month = written.group(1).toLowerCase(Locale.US);
            for (int i = 0; i < MONTHS.length; i++) {
                if (!MONTHS[i].equals(month)) continue;
                java.util.Calendar calendar = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US);
                calendar.clear();
                calendar.set(Integer.parseInt(written.group(3)), i, Integer.parseInt(written.group(2)), 0, 0, 0);
                return calendar.getTimeInMillis();
            }
        }
        return -1;
    }

    private static long relativeUnitMs(String unit) {
        if (unit.startsWith("second") || "s".equals(unit)) return 1000L;
        if (unit.startsWith("minute") || "m".equals(unit)) return 60_000L;
        if (unit.startsWith("hour") || "h".equals(unit)) return 3_600_000L;
        if (unit.startsWith("day") || "d".equals(unit)) return 86_400_000L;
        if (unit.startsWith("week") || "w".equals(unit)) return 604_800_000L;
        if (unit.startsWith("month") || "mo".equals(unit)) return 30L * 86_400_000L;
        return 365L * 86_400_000L;
    }

    /**
     * True when a relative label is too coarse to tell which side of the cutoff (or of the
     * window's start) the video is on: its possible range, half a unit either way of the
     * guess, holds the border.
     */
    static boolean borderline(String label) {
        if (label == null) return false;
        Matcher relative = RELATIVE.matcher(label.trim());
        if (!relative.find()) return false;
        long unitMs = relativeUnitMs(relative.group(2).toLowerCase(Locale.US));
        if (unitMs < 86_400_000L) return false;
        long time = parse(label, System.currentTimeMillis());
        long half = unitMs / 2;
        long cutoff = cutoff();
        long lower = lowerBound();
        return Math.abs(time - cutoff) <= half || (lower > 0 && Math.abs(time - lower) <= half);
    }

    /**
     * For feeds the old apps read: they work out "N years ago" against the phone's clock, so with
     * the filter on a date at or before the cutoff is moved forward by (now - cutoff). A video
     * made 2 years before the cutoff then reads "2 years ago", as it did then.
     */
    static String shiftAtom(String atomDate) {
        long cutoff = cutoff();
        if (cutoff <= 0 || atomDate == null) return atomDate;
        long now = System.currentTimeMillis();
        long time = parse(atomDate, now);
        if (time <= 0 || time > cutoff) return atomDate;
        return atom(time + (now - cutoff));
    }

    /** An Atom date ("2019-05-03T10:00:00.000Z") for a time in ms. */
    static String atom(long time) {
        return ATOM.get().format(new Date(time));
    }

    private static final ThreadLocal<SimpleDateFormat> ATOM = new ThreadLocal<SimpleDateFormat>() {
        @Override
        protected SimpleDateFormat initialValue() {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
            format.setTimeZone(TimeZone.getTimeZone("UTC"));
            return format;
        }
    };

    /** True when the label names a time after the cutoff day. */
    static boolean labelTooNew(String label) {
        long cutoff = cutoff();
        if (cutoff <= 0) return false;
        return outside(parse(label, System.currentTimeMillis()));
    }

    // ------------------------------------------------------------------ videos

    static boolean videoTooNew(InnertubeEndpoint.Video video) {
        long cutoff = cutoff();
        if (cutoff <= 0 || video == null) return false;
        if (BlockList.own(video.channelId)) return false;
        long time = parse(video.published, System.currentTimeMillis());
        if (time < 0) {
            Long resolved;
            synchronized (DATES) { resolved = DATES.get(video.id); }
            if (resolved != null) time = resolved;
        }
        if (outside(time)) return true;
        return channelKnownTooNew(video.channelId, cutoff);
    }

    // ------------------------------------------------------------------ dates looked up per video

    /** Video id -> upload time (ms), -1 when YouTube gave none. History and playlist cards carry no date. */
    private static final Map<String, Long> DATES = new java.util.LinkedHashMap<String, Long>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) {
            return size() > 4000;
        }
    };
    static final java.util.concurrent.ExecutorService LOOKUPS =
            java.util.concurrent.Executors.newFixedThreadPool(6, new java.util.concurrent.ThreadFactory() {
                @Override
                public Thread newThread(Runnable r) {
                    Thread thread = new Thread(r, "datefilter-lookup");
                    thread.setDaemon(true);
                    return thread;
                }
            });

    /**
     * Looks up the upload date of up to {@code cap} videos whose card gives no readable one
     * (History, playlists), six at a time, and keeps them. A video whose date cannot be had is
     * kept by the filter. The date also goes into the video's own "published" field.
     */
    static void resolveDates(List<InnertubeEndpoint.Video> videos, final Config config, int cap) {
        resolveDates(videos, config, cap, true);
    }

    /** Looks up the exact upload date of videos whose relative label leaves the border open. */
    static void resolveBorderline(List<InnertubeEndpoint.Video> videos, Config config, int cap) {
        resolveDates(videos, config, cap, true);
    }

    private static void resolveDates(List<InnertubeEndpoint.Video> videos, final Config config, int cap,
                                     boolean borderlineToo) {
        if (cutoff() <= 0 || videos == null || config == null) return;
        long now = System.currentTimeMillis();
        List<java.util.concurrent.Callable<Void>> jobs = new ArrayList<java.util.concurrent.Callable<Void>>();
        for (final InnertubeEndpoint.Video video : videos) {
            if (jobs.size() >= cap) break;
            if (video.id.isEmpty() || BlockList.own(video.channelId)) continue;
            boolean readable = parse(video.published, now) >= 0;
            if (readable && !(borderlineToo && borderline(video.published))) continue;
            synchronized (DATES) {
                Long known = DATES.get(video.id);
                if (known != null) {
                    if (known > 0) video.published = ATOM.get().format(new Date(known));
                    continue;
                }
            }
            jobs.add(new java.util.concurrent.Callable<Void>() {
                @Override
                public Void call() {
                    long time = -1;
                    try {
                        org.json.JSONObject root = PlayerLookup.fetchUploadMetadata(video.id, config, null);
                        org.json.JSONObject microformat = root == null ? null : root.optJSONObject("microformat");
                        org.json.JSONObject renderer = microformat == null
                                ? null : microformat.optJSONObject("playerMicroformatRenderer");
                        if (renderer != null) {
                            String date = renderer.optString("publishDate", renderer.optString("uploadDate", ""));
                            time = parse(date, System.currentTimeMillis());
                        }
                    } catch (Exception e) {
                        android.util.Log.i("DateFilter", "no date for " + video.id + ": " + e);
                        return null;
                    }
                    synchronized (DATES) { DATES.put(video.id, time); }
                    if (time > 0) video.published = ATOM.get().format(new Date(time));
                    return null;
                }
            });
        }
        if (jobs.isEmpty()) return;
        try {
            LOOKUPS.invokeAll(jobs, 25, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Resolves unknown dates, then drops what is after the cutoff. */
    static List<InnertubeEndpoint.Video> filterResolving(List<InnertubeEndpoint.Video> videos,
                                                         Config config, int cap) {
        if (videos == null || !active()) return videos;
        resolveDates(videos, config, cap);
        return filterVideos(videos);
    }

    // ------------------------------------------------------------------ videos from around the cutoff

    private static final Map<String, Object[]> AROUND = new java.util.LinkedHashMap<String, Object[]>(8, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Object[]> eldest) {
            return size() > 12;
        }
    };
    private static final String[] MONTH_NAMES = {"January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"};
    private static final String[] HOME_SEEDS = {"popular", "music", "gaming", "news", "funny", "trailer"};

    /**
     * Search results from around the cutoff: the query alone, and with the cutoff's year, the year
     * before and the cutoff's month added (YouTube cannot search a date range, so the year in
     * the words is the nearest thing). Whatever is after the cutoff is dropped; the rest is
     * ordered by how close its upload was to the cutoff, videos with no readable date last.
     */
    static List<InnertubeEndpoint.Video> aroundSearch(String query, Config config) {
        long cutoff = cutoff();
        if (cutoff <= 0) return new ArrayList<InnertubeEndpoint.Video>();
        String key = query + "|" + cutoff;
        synchronized (AROUND) {
            Object[] hit = AROUND.get(key);
            if (hit != null && System.currentTimeMillis() - (Long) hit[1] < 10L * 60 * 1000) {
                @SuppressWarnings("unchecked")
                List<InnertubeEndpoint.Video> cached = (List<InnertubeEndpoint.Video>) hit[0];
                return cached;
            }
        }
        java.util.Calendar calendar = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US);
        calendar.setTimeInMillis(cutoff);
        int year = calendar.get(java.util.Calendar.YEAR);
        String month = MONTH_NAMES[calendar.get(java.util.Calendar.MONTH)];
        List<String> queries = new ArrayList<String>();
        queries.add(query);
        if (query.indexOf('\u0001') < 0) {
            queries.add(query + " " + year);
            queries.add(query + " " + month + " " + year);
            queries.add(query + " " + (year - 1));
        }
        final List<InnertubeEndpoint.Video> pool = new ArrayList<InnertubeEndpoint.Video>();
        List<InnertubeEndpoint.Video> raw = new ArrayList<InnertubeEndpoint.Video>();
        java.util.Set<String> seen = new java.util.HashSet<String>();
        for (String q : queries) {
            try {
                for (InnertubeEndpoint.Video video : InnertubeEndpoint.searchRaw(q, 40, config)) {
                    if (seen.add(video.id)) raw.add(video);
                }
            } catch (Exception e) {
                android.util.Log.i("DateFilter", "around-search \"" + q + "\" failed: " + e);
            }
        }
        // Labels like "3 years ago" span a year: look up the exact date of those near the cutoff.
        resolveBorderline(raw, config, 40);
        for (InnertubeEndpoint.Video video : raw) {
            if (!videoTooNew(video)) pool.add(video);
        }
        final long now = System.currentTimeMillis();
        final long target = cutoff;
        java.util.Collections.sort(pool, new java.util.Comparator<InnertubeEndpoint.Video>() {
            @Override
            public int compare(InnertubeEndpoint.Video a, InnertubeEndpoint.Video b) {
                return Long.compare(distance(a), distance(b));
            }

            private long distance(InnertubeEndpoint.Video v) {
                long t = parse(v.published, now);
                return t < 0 ? Long.MAX_VALUE : Math.abs(target - t);
            }
        });
        synchronized (AROUND) { AROUND.put(key, new Object[]{pool, System.currentTimeMillis()}); }
        return pool;
    }

    /** Fills a feed that the filter thinned out with videos from around the cutoff. */
    static List<InnertubeEndpoint.Video> backfill(List<InnertubeEndpoint.Video> kept, String[] seeds,
                                                  int want, Config config) {
        if (kept == null || !active() || kept.size() >= want) return kept;
        List<InnertubeEndpoint.Video> out = new ArrayList<InnertubeEndpoint.Video>(kept);
        java.util.Set<String> ids = new java.util.HashSet<String>();
        for (InnertubeEndpoint.Video video : kept) ids.add(video.id);
        for (String seed : seeds) {
            for (InnertubeEndpoint.Video video : aroundSearch(seed, config)) {
                if (out.size() >= want) break;
                if (ids.add(video.id)) out.add(video.copy());
            }
            if (out.size() >= want) break;
        }
        return BlockList.filter(out);
    }

    private static final Map<String, Object[]> SUBS = new HashMap<String, Object[]>();

    /**
     * The Subscriptions feed as it was at the cutoff: the newest uploads of the subscribed
     * channels that fall in the shown window, newest first. Reads up to 40 channels, six at a
     * time; kept for 10 minutes.
     */
    static List<InnertubeEndpoint.Video> subscriptionsAround(final int limit, final Config config) {
        final long cutoff = cutoff();
        String key = cutoff + "|" + lowerBound() + "|" + limit;
        synchronized (SUBS) {
            Object[] hit = SUBS.get(key);
            if (hit != null && System.currentTimeMillis() - (Long) hit[1] < 10L * 60 * 1000) {
                @SuppressWarnings("unchecked")
                List<InnertubeEndpoint.Video> cached = (List<InnertubeEndpoint.Video>) hit[0];
                return copies(cached);
            }
        }
        List<String[]> channels = InnertubeEndpoint.subscribedChannels(config);
        final List<InnertubeEndpoint.Video> merged = new ArrayList<InnertubeEndpoint.Video>();
        List<java.util.concurrent.Callable<Void>> jobs = new ArrayList<java.util.concurrent.Callable<Void>>();
        for (int i = 0; i < channels.size() && jobs.size() < 40; i++) {
            final String id = channels.get(i)[0];
            final String name = channels.get(i)[1];
            if (channelKnownTooNew(id, cutoff)) continue;
            jobs.add(new java.util.concurrent.Callable<Void>() {
                @Override
                public Void call() {
                    try {
                        ChannelEndpoint.Uploads uploads = ChannelEndpoint.loadUploads(id, 6, config);
                        synchronized (merged) {
                            for (InnertubeEndpoint.Video video : uploads.videos) {
                                if (video.channel.isEmpty()) video.channel = name;
                                if (video.channelId.isEmpty()) video.channelId = id;
                                merged.add(video);
                            }
                        }
                    } catch (Exception e) {
                        android.util.Log.i("DateFilter", "subscription " + id + " failed: " + e);
                    }
                    return null;
                }
            });
        }
        try {
            LOOKUPS.invokeAll(jobs, 40, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        final long now = System.currentTimeMillis();
        List<InnertubeEndpoint.Video> out;
        synchronized (merged) {
            out = new ArrayList<InnertubeEndpoint.Video>(merged);
        }
        java.util.Collections.sort(out, new java.util.Comparator<InnertubeEndpoint.Video>() {
            @Override
            public int compare(InnertubeEndpoint.Video a, InnertubeEndpoint.Video b) {
                long ta = parse(a.published, now);
                long tb = parse(b.published, now);
                return Long.compare(tb < 0 ? Long.MIN_VALUE : tb, ta < 0 ? Long.MIN_VALUE : ta);
            }
        });
        out = BlockList.filter(out);
        if (out.size() > limit) out = new ArrayList<InnertubeEndpoint.Video>(out.subList(0, limit));
        if (!out.isEmpty()) {
            synchronized (SUBS) { SUBS.put(key, new Object[]{out, System.currentTimeMillis()}); }
        }
        return copies(out);
    }

    private static List<InnertubeEndpoint.Video> copies(List<InnertubeEndpoint.Video> videos) {
        List<InnertubeEndpoint.Video> out = new ArrayList<InnertubeEndpoint.Video>(videos.size());
        for (InnertubeEndpoint.Video video : videos) out.add(video.copy());
        return out;
    }

    static String[] homeSeeds() {
        return HOME_SEEDS;
    }

    static List<InnertubeEndpoint.Video> filterVideos(List<InnertubeEndpoint.Video> videos) {
        if (videos == null || !active()) return videos;
        List<InnertubeEndpoint.Video> out = new ArrayList<InnertubeEndpoint.Video>(videos.size());
        for (InnertubeEndpoint.Video video : videos) {
            if (!videoTooNew(video)) out.add(video);
        }
        return out;
    }

    /** The videos of a list that the filter would leave out. */
    static List<InnertubeEndpoint.Video> tooNew(List<InnertubeEndpoint.Video> videos) {
        List<InnertubeEndpoint.Video> out = new ArrayList<InnertubeEndpoint.Video>();
        for (InnertubeEndpoint.Video video : videos) {
            if (videoTooNew(video)) out.add(video);
        }
        return out;
    }

    // ------------------------------------------------------------------ comments

    /**
     * A comment written after the cutoff, or by a channel created after it. The comment's time is
     * an Atom date made from YouTube's label (see Comment.dateKnown).
     */
    static boolean commentTooNew(InnertubeEndpoint.Comment comment) {
        long cutoff = cutoff();
        if (cutoff <= 0 || comment == null) return false;
        if (BlockList.own(comment.authorId)) return false;
        if (comment.dateKnown && outside(parse(comment.published, System.currentTimeMillis()))) return true;
        return channelKnownTooNew(comment.authorId, cutoff);
    }

    // ------------------------------------------------------------------ channels

    /** Uses only a creation date already learned; never makes a request. */
    private static boolean channelKnownTooNew(String channelId, long cutoff) {
        if (channelId == null || channelId.isEmpty()) return false;
        synchronized (DateFilter.class) {
            Long joined = JOINED.get(channelId);
            return joined != null && joined > cutoff;
        }
    }

    /** Called when a channel's About panel was read ("Joined Mar 5, 2015"). */
    static void rememberJoined(String channelId, String joinedText) {
        if (channelId == null || channelId.isEmpty()) return;
        long time = parse(joinedText, System.currentTimeMillis());
        if (time <= 0) return;
        synchronized (DateFilter.class) {
            JOINED.put(channelId, time);
            if (prefs != null) prefs.edit().putLong(channelId, time).apply();
        }
    }

    /**
     * Whether the channel was created after the cutoff. Fetches the channel's details when its
     * date is not known yet (cached for an hour by ChannelEndpoint); a failed lookup keeps it.
     */
    static boolean channelTooNew(String channelId, Config config) {
        long cutoff = cutoff();
        if (cutoff <= 0 || channelId == null || channelId.isEmpty()) return false;
        if (BlockList.own(channelId)) return false;
        if (channelKnownTooNew(channelId, cutoff)) return true;
        synchronized (DateFilter.class) {
            if (JOINED.containsKey(channelId)) return false;
        }
        try {
            ChannelEndpoint.fetchChannelInfo(channelId, config);
        } catch (Exception e) {
            android.util.Log.i("DateFilter", "channel date of " + channelId + " unknown: " + e);
            return false;
        }
        return channelKnownTooNew(channelId, cutoff);
    }

    /**
     * Drops the channels ({id, name, ...}) created after the cutoff, except your own. Looks up
     * the creation date of up to 60 channels not seen yet, six at a time; a channel whose date
     * cannot be had is kept.
     */
    static List<String[]> filterChannels(List<String[]> channels, final Config config) {
        if (channels == null || !active()) return channels;
        List<java.util.concurrent.Callable<Void>> jobs = new ArrayList<java.util.concurrent.Callable<Void>>();
        for (final String[] channel : channels) {
            if (jobs.size() >= 60) break;
            synchronized (DateFilter.class) {
                if (JOINED.containsKey(channel[0])) continue;
            }
            jobs.add(new java.util.concurrent.Callable<Void>() {
                @Override
                public Void call() {
                    channelTooNew(channel[0], config);
                    return null;
                }
            });
        }
        if (!jobs.isEmpty()) {
            try {
                LOOKUPS.invokeAll(jobs, 40, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        long cutoff = cutoff();
        List<String[]> out = new ArrayList<String[]>(channels.size());
        for (String[] channel : channels) {
            if (BlockList.own(channel[0]) || !channelKnownTooNew(channel[0], cutoff)) out.add(channel);
        }
        return out;
    }

    /** Forgets nothing learned, but makes cached answers and comment lists be read again. */
    static void changed() {
        BlockList.touch();
        synchronized (AROUND) { AROUND.clear(); }
        synchronized (SUBS) { SUBS.clear(); }
        InnertubeEndpoint.dropCommentLists();
        InnertubeEndpoint.dropHistory();
        ChannelEndpoint.dropCommunity();
    }

    /** Dates learned so far, for the settings page. */
    static synchronized int knownChannels() {
        return JOINED.size();
    }

    static synchronized void forgetChannels() {
        JOINED.clear();
        if (prefs != null) prefs.edit().clear().apply();
    }

    /** Date filter: the signed-in channel counts as made this many months before the cutoff. */
    static final int OWN_MONTHS = 6;

    static boolean ownShift(String channelId) {
        return channelId != null && !channelId.isEmpty() && active() && BlockList.own(channelId);
    }

    /** The cutoff day minus six months: when the own channel and its videos "were made". */
    static long ownTime() {
        java.util.Calendar calendar = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US);
        calendar.setTimeInMillis(cutoff());
        calendar.add(java.util.Calendar.MONTH, -OWN_MONTHS);
        return calendar.getTimeInMillis();
    }

    static String ownJoined() {
        return "Joined " + describe(new Date(ownTime()));
    }

    static String describe(Date date) {
        SimpleDateFormat format = new SimpleDateFormat("MMM d, yyyy", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(date);
    }
}
