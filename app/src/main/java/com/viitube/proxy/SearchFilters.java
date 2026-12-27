package com.viitube.proxy;

import com.viitube.proxy.proto.ProtoWriter;

import java.util.ArrayList;
import java.util.List;

/**
 * The search filter dialog of the 15.x-17.x apps (read from the 17.03.38 dex). The app shows the
 * filter icon only when the response has a header (SearchResponse field 13 {188186167:
 * {1: {187333422 simpleSearchFilterGroupRenderer: {1: groups}}}}). A group is {1: options,
 * 2: many-choice, 3: title}; an option {1: label, 2: state (1 off, 2 selected), 3: id}. The ids
 * of the chosen options come back in the search request, field 20 {1: id}; in a single-choice
 * group the app leaves out the first (default) option.
 */
final class SearchFilters {
    private SearchFilters() { }

    /** {id, label, SearchRequestParams field, value}; field 0 = the default, sends nothing. */
    private static final String[][][] GROUPS = {
        {{"Sort by"}, {"sort0", "Relevance", "0", "0"}, {"sort3", "View count", "0", "3"}},
        {{"Upload date"}, {"date0", "Any time", "0", "0"}, {"date2", "Today", "1", "2"},
                {"date3", "This week", "1", "3"}, {"date4", "This month", "1", "4"},
                {"date5", "This year", "1", "5"}},
        {{"Type"}, {"type0", "Any", "0", "0"}, {"type1", "Video", "2", "1"},
                {"type2", "Channel", "2", "2"}, {"type3", "Playlist", "2", "3"},
                {"type4", "Movie", "2", "4"}},
        {{"Duration"}, {"dur0", "Any", "0", "0"}, {"dur1", "Short", "3", "1"},
                {"dur3", "Medium", "3", "3"}, {"dur2", "Long", "3", "2"}},
        {{"Features"}, {"f8", "Live", "8", "1"}, {"f14", "4K", "14", "1"}, {"f4", "HD", "4", "1"},
                {"f5", "Subtitles/CC", "5", "1"}, {"f6", "Creative Commons", "6", "1"},
                {"f25", "HDR", "25", "1"}, {"f15", "360\u00b0", "15", "1"}},
    };
    private static final int FEATURES = GROUPS.length - 1;

    /** The chosen option ids of a search request (field 20 {1: repeated string}). */
    static List<String> chosen(byte[] request) {
        List<String> out = new ArrayList<String>();
        try {
            for (byte[] list : fields(request, 20)) {
                for (byte[] id : fields(list, 1)) out.add(new String(id, "UTF-8"));
            }
        } catch (Exception e) {
            android.util.Log.w("SearchFilters", "Unreadable filters: " + e);
        }
        return out;
    }

    /** YouTube's "params" for the chosen options, "" without any. */
    static String params(List<String> chosen) {
        ProtoWriter filter = new ProtoWriter();
        int sort = 0;
        boolean filtered = false;
        for (String[][] group : GROUPS) {
            for (int i = 1; i < group.length; i++) {
                String[] o = group[i];
                if (!chosen.contains(o[0]) || "0".equals(o[3])) continue;
                int field = Integer.parseInt(o[2]);
                if (field == 0) {
                    sort = Integer.parseInt(o[3]);
                } else {
                    filter.writeInt32(field, Integer.parseInt(o[3]));
                    filtered = true;
                }
            }
        }
        if (sort == 0 && !filtered) return "";
        ProtoWriter params = new ProtoWriter();
        if (sort != 0) params.writeInt32(1, sort);
        if (filtered) params.writeBytes(2, filter.toByteArray());
        return android.util.Base64.encodeToString(params.toByteArray(), android.util.Base64.NO_WRAP);
    }

    /** The response field 13, to be appended to a serialized first search page. */
    static byte[] header(List<String> chosen) {
        ProtoWriter renderer = new ProtoWriter();
        for (int g = 0; g < GROUPS.length; g++) {
            String[][] group = GROUPS[g];
            boolean many = g == FEATURES;
            int selected = 1;
            if (!many) {
                for (int i = 2; i < group.length; i++) if (chosen.contains(group[i][0])) selected = i;
            }
            ProtoWriter out = new ProtoWriter();
            for (int i = 1; i < group.length; i++) {
                boolean on = many ? chosen.contains(group[i][0]) : i == selected;
                ProtoWriter option = new ProtoWriter();
                option.writeBytes(1, text(group[i][1]));
                option.writeInt32(2, on ? 2 : 1);
                option.writeString(3, group[i][0]);
                out.writeBytes(1, option.toByteArray());
            }
            out.writeBool(2, many);
            out.writeBytes(3, text(group[0][0]));
            renderer.writeBytes(1, out.toByteArray());
        }
        return wrap(13, wrap(188186167, wrap(1, wrap(187333422, renderer.toByteArray()))));
    }

    private static byte[] wrap(int field, byte[] value) {
        ProtoWriter w = new ProtoWriter();
        w.writeBytes(field, value);
        return w.toByteArray();
    }

    /** A formatted string with one run. */
    private static byte[] text(String label) {
        ProtoWriter run = new ProtoWriter();
        run.writeString(1, YoutubeiResponses.tr(label));
        return wrap(1, run.toByteArray());
    }

    private static List<byte[]> fields(byte[] data, int wanted) {
        List<byte[]> out = new ArrayList<byte[]>();
        int[] at = {0};
        while (at[0] < data.length) {
            long tag = varint(data, at);
            int wire = (int) (tag & 7);
            if (wire == 2) {
                int length = (int) varint(data, at);
                if ((tag >>> 3) == wanted) {
                    out.add(java.util.Arrays.copyOfRange(data, at[0], at[0] + length));
                }
                at[0] += length;
            } else if (wire == 0) {
                varint(data, at);
            } else if (wire == 5) {
                at[0] += 4;
            } else if (wire == 1) {
                at[0] += 8;
            } else {
                break;
            }
        }
        return out;
    }

    private static long varint(byte[] data, int[] at) {
        long value = 0;
        for (int shift = 0; shift < 64; shift += 7) {
            byte b = data[at[0]++];
            value |= (long) (b & 0x7f) << shift;
            if (b >= 0) break;
        }
        return value;
    }
}
