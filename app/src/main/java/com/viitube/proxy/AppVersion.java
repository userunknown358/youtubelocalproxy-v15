package com.viitube.proxy;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The version of the YouTube app a request comes from: the {@code major.minor} of its client
 * version ("15.33.34" is 15.33). Most of the proxy only needs the major number
 * ({@code YoutubeiEndpoint.clientMajorVersion}); the screens that changed inside one major
 * version - the 15.x apps - need the minor too.
 *
 * <p>Like the language and the signed-out flag, the version of the request being answered is
 * carried on its thread ({@link #current()}), so the response builders can ask for it without
 * every one of them taking another parameter.
 */
public final class AppVersion {

    /** What an app that sends no readable version is taken for (the proxy's oldest target). */
    static final AppVersion UNKNOWN = new AppVersion(6, 0);

    /**
     * The first version whose bottom bar has Explore where the older ones have Trending. 15.33.34
     * is the app this was read from (its icon table has TAB_EXPLORE, and no explore pivot of its
     * own); earlier 15.x apps were not looked at, so they keep the Trending bar.
     */
    private static final int EXPLORE_MAJOR = 15;
    private static final int EXPLORE_MINOR = 33;

    /** 14.x has a Download row under a video that is drawn by the proxy's button; 15.33 has its own. */
    private static final int NATIVE_DOWNLOAD_MAJOR = 15;
    private static final int NATIVE_DOWNLOAD_MINOR = 33;

    /**
     * The Library page with the Recent shelf, account links, and a Playlists section. In 15.33,
     * the links are History / Your videos / Watch later; newer layouts also show Downloads and
     * Purchases. 14.38 and later use this page.
     */
    private static final int NATIVE_LIBRARY_MAJOR = 14;
    private static final int NATIVE_LIBRARY_MINOR = 38;

    private static final Pattern VERSION = Pattern.compile("^(\\d+)(?:\\.(\\d+))?");
    private static final ThreadLocal<AppVersion> CURRENT = new ThreadLocal<AppVersion>();

    final int major;
    final int minor;

    AppVersion(int major, int minor) {
        this.major = major;
        this.minor = minor;
    }

    /** "15.33.34" -> 15.33, "12.45.56" -> 12.45, "14" -> 14.0; {@link #UNKNOWN} when unreadable. */
    static AppVersion parse(String version) {
        if (version == null) return UNKNOWN;
        Matcher matcher = VERSION.matcher(version.trim());
        if (!matcher.find()) return UNKNOWN;
        try {
            int major = Integer.parseInt(matcher.group(1));
            int minor = matcher.group(2) == null ? 0 : Integer.parseInt(matcher.group(2));
            return new AppVersion(major, minor);
        } catch (NumberFormatException e) {
            return UNKNOWN;
        }
    }

    boolean atLeast(int otherMajor, int otherMinor) {
        return major > otherMajor || (major == otherMajor && minor >= otherMinor);
    }

    /** 16.01 and later: the shared layout family includes the creation/upload pivot. */
    boolean hasUploadPivot() {
        return hasModernLayoutFamily();
    }

    /** 16.01 and later use the shared 16.x/17.x layout and protobuf family. */
    public boolean hasModernLayoutFamily() {
        return atLeast(16, 1);
    }

    /** 16.01 and later get the watch-page metadata as a slimVideoMetadataSectionRenderer entry of the section list. */
    boolean hasSectionWatchMetadata() {
        return hasModernLayoutFamily();
    }

    /**
     * The newest supported app version. The 16.01-17.39 clients use the protobuf family checked
     * against YouTube 17.03.38. Versions 16.02.35 and 17.03.38 were inspected directly; 16.01 and
     * 17.04-17.39 are assumed to retain that family.
     */
    private static final int NEWEST_SUPPORTED_MAJOR = 17;
    private static final int NEWEST_SUPPORTED_MINOR = 39;

    /** True for 15.33 up to 17.39 - the app versions whose protobuf layouts this proxy supports. */
    boolean inKnownRange() {
        return atLeast(EXPLORE_MAJOR, EXPLORE_MINOR)
                && !atLeast(NEWEST_SUPPORTED_MAJOR, NEWEST_SUPPORTED_MINOR + 1);
    }

    /** 16.01 and later: Shorts takes Explore's place in the bottom bar (Explore becomes a chip). */
    boolean hasShortsPivot() {
        return atLeast(16, 1);
    }

    /** 16.01 to 17.39: the + button sits between Shorts and Subscriptions (signed in). */
    boolean hasAddPivot() {
        return atLeast(16, 1) && inKnownRange();
    }

    /**
     * 16.01 and later: the bottom bar is drawn with the newer artwork, which the app picks by
     * IconType - the Library and Notifications tabs have different ids than in 15.33 (read from
     * the 16.02.35 icon table). The layout and messages stay 15.33.34's.
     */
    boolean hasNewPivotIcons() {
        return atLeast(16, 1);
    }

    /** 14.38 and later: signed out, the header shows a guest avatar that opens the account list. */
    boolean hasGuestAvatar() {
        return atLeast(14, 38);
    }

    /** The bottom bar, the drawer and the Library/Account links point at Explore, not Trending. */
    boolean hasExplore() {
        return atLeast(EXPLORE_MAJOR, EXPLORE_MINOR);
    }

    /** 13.0 to 15.19: Notifications tab in the bottom bar, and the Recent shelf as a card carousel. */
    boolean isV13ToV1519() {
        return atLeast(13, 0) && !atLeast(15, 20);
    }

    /**
     * 15.33 up to (not including) 16.01: the classic bottom bar Home, Explore, Subscriptions,
     * Activity (notifications), Library. It has its own guide pivot-bar builder
     * ({@code YoutubeiResponses.classicPivotBar}) and never gets the 16.x/17.x items (Shorts, Create),
     * whose icon types 15.33.34's icon table has no drawable for.
     */
    boolean hasClassicPivotBar() {
        return atLeast(14, 38) && !atLeast(16, 1);
    }

    /** The watch page's Download button is the app's own offline button, not a plain slim button. */
    boolean hasNativeDownload() {
        return atLeast(14, 38);
    }

    /** 15.33+ clients support the collapsed watch-page comments header/container. */
    boolean hasWatchCommentsPreview() {
        return atLeast(NATIVE_DOWNLOAD_MAJOR, NATIVE_DOWNLOAD_MINOR);
    }

    /**
     * 14.38 and later draw search results, home feed cards and the watch page's Up next list as the wide card
     * (full-width 16:9 thumbnail, title and "Channel - views - age" underneath; with channel picture).
     */
    boolean hasWideVideoCards() {
        return atLeast(14, 38);
    }

    /**
     * The Library page is drawn the way the app's own does (14.38 and later): a small Recent shelf
     * of watched videos as a horizontal carousel of cards with progress bars, History / Your videos / Purchases /
     * Watch later, then - as a group of its own - the Playlists section with its "Recently added"
     * sort.
     */
    boolean hasNativeLibrary() {
        return atLeast(14, 38);
    }

    @Override
    public String toString() {
        return major + "." + minor;
    }

    // ------------------------------------------------------------------ per request

    static void set(AppVersion version) {
        if (version == null) CURRENT.remove(); else CURRENT.set(version);
    }

    static void clear() {
        CURRENT.remove();
    }

    /** The version of the request this thread is answering; {@link #UNKNOWN} outside a request. */
    public static AppVersion current() {
        AppVersion version = CURRENT.get();
        return version == null ? UNKNOWN : version;
    }
}
