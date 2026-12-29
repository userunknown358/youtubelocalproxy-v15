package com.viitube.proxy;

/**
 * Which video's media is being sent to the player. An app playing a list asks about the next
 * video while this one is still on screen; getting that one ready then takes the link and the
 * processor away from the picture.
 */
final class NowPlaying {
    private static final long RECENT_MS = 2L * 60 * 1000;
    private static volatile String video = "";
    private static volatile long at;

    private NowPlaying() { }

    /** The player asked for media of this video. */
    static void requested(String videoId) {
        video = videoId;
        at = System.currentTimeMillis();
    }

    /** Media bytes were handed out. */
    static void sending() {
        at = System.currentTimeMillis();
    }

    static boolean otherThan(String videoId) {
        return !video.isEmpty() && !video.equals(videoId)
                && System.currentTimeMillis() - at < RECENT_MS;
    }
}
