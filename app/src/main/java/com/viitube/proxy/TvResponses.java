package com.viitube.proxy;

import com.viitube.proxy.proto.ProtoWriter;

import java.util.List;

/**
 * Answers for YouTube TV 1.3.11 (leanback). Field numbers were read from that APK: its browse
 * screen draws only BrowseResponse.contents.sectionListRenderer (not the phone's tabs), and its
 * horizontal lists take gridVideoRenderer, not compactVideoRenderer.
 */
final class TvResponses {
    private static final int SECTION_LIST = 49399797;
    private static final int SHELF = 51845067;
    private static final int HORIZONTAL_LIST = 51431404;
    private static final int GRID_VIDEO = 60373625;
    private static final int GUIDE_SECTION = 46887524;
    private static final int GUIDE_ENTRY = 50982577;
    private static final int BROWSE_ENDPOINT = 48687626;
    private static final int SETTINGS_ENDPOINT = 50078082;
    private static final int PER_SHELF = 15;

    private TvResponses() { }

    private static byte[] field(int number, byte[] value) {
        ProtoWriter out = new ProtoWriter();
        out.writeBytes(number, value);
        return out.toByteArray();
    }

    private static byte[] text(int number, String value) {
        ProtoWriter out = new ProtoWriter();
        out.writeString(number, value);
        return out.toByteArray();
    }

    /** One row. The grid video uses the same field layout as the compact one the proxy builds. */
    static void shelf(ProtoWriter list, String title, List<InnertubeEndpoint.Video> videos, long now) {
        if (videos.isEmpty()) return;
        ProtoWriter cards = new ProtoWriter();
        int shown = 0;
        for (InnertubeEndpoint.Video video : videos) {
            if (shown++ >= PER_SHELF) break;
            cards.writeBytes(1, field(GRID_VIDEO,
                    YoutubeiResponses.browseVideo(video, video.channelAvatar, now).toByteArray()));
        }
        ProtoWriter shelf = new ProtoWriter();
        shelf.writeBytes(1, field(1, text(1, title)));
        shelf.writeBytes(5, field(HORIZONTAL_LIST, cards.toByteArray()));
        list.writeBytes(1, field(SHELF, shelf.toByteArray()));
    }

    static byte[] browse(ProtoWriter list) {
        return field(9, field(SECTION_LIST, list.toByteArray()));
    }

    private static void entry(ProtoWriter section, String title, byte[] endpoint, int icon) {
        ProtoWriter entry = new ProtoWriter();
        entry.writeBytes(1, endpoint);
        entry.writeString(2, title);
        if (icon != 0) {
            ProtoWriter type = new ProtoWriter();
            type.writeInt32(1, icon);
            entry.writeBytes(7, type.toByteArray());
        }
        section.writeBytes(3, field(GUIDE_ENTRY, entry.toByteArray()));
    }

    private static byte[] browseTo(String id) {
        return field(BROWSE_ENDPOINT, text(2, id));
    }

    static byte[] guide() {
        ProtoWriter main = new ProtoWriter();
        entry(main, "Home", browseTo("FEwhat_to_watch"), 5);
        entry(main, "Subscriptions", browseTo("FEsubscriptions"), 0);
        entry(main, "History", browseTo("FEhistory"), 2);
        entry(main, "Watch Later", browseTo("VLWL"), 3);
        entry(main, "Popular on YouTube", browseTo("FEtrending"), 0);
        entry(main, "Music", browseTo("FEmusic"), 0);
        // The app opens its own settings screen only for this endpoint, never for a browse id.
        entry(main, "Settings", field(SETTINGS_ENDPOINT, new byte[0]), 44);
        return field(4, field(GUIDE_SECTION, main.toByteArray()));
    }
}
