package com.viitube.proxy;

import com.viitube.proxy.proto.ProtoWriter;
import com.viitube.proxy.proto.AndroidFullNextProto;
import com.viitube.proxy.proto.LikeProto;
import com.viitube.proxy.proto.AndroidGuideProto;
import com.viitube.proxy.proto.AndroidPlayerProto;
import com.viitube.proxy.proto.AndroidResolveProto;
import com.viitube.proxy.proto.AndroidSearchProto;
import com.viitube.proxy.proto.VideoListProto;

import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Builds the protobuf answers of the Innertube API used by the 2015-2016 YouTube Android apps
 * (/youtubei/v1/browse, next, player, search, guide, navigation/resolve_url). The message
 * layouts and the values the apps expect come from the gdatav2innertube server; this class only
 * turns data into messages and does no network access, so it can be tested on a desktop JVM.
 */
final class YoutubeiResponses {

    static final String DEFAULT_AVATAR = "https://yt3.ggpht.com/a/default-user=s88-c-k-c0x00ffffff-no-rj";

    /**
     * Apps from this version on get the classic bottom bar (Home, Trending, Library, Account)
     * instead of tabs above the feed, and the watch page of the 2017 apps.
     */
    static final int PIVOT_BAR_VERSION = 12;

    private static final int COMMENT_PREVIEW_MAX_CODE_POINTS = 78;
    /**
     * commentSimpleboxRenderer field 12 (avatar mode) for the collapsed watch-page preview. Raw 2 is the
     * REPLY mode (reply_avatar_size / reply_layout_margin_left), which the replies panel box keeps. Raw 3
     * uses the native backstage dimensions in stock 16.x/17.x clients; the 15.33 client patch
     * tools/patch_comments_preview_own_mode.py repoints that mode at compact preview dimensions.
     */
    static final int PREVIEW_SIMPLEBOX_STYLE = 3;
    /** Avatar mode of the "Add a public reply..." input (reply_avatar_size, reply_layout_margin_left). */
    static final int REPLY_SIMPLEBOX_STYLE = 2;
    /** Avatar picture size of the reply input row; the preview row reuses it (own mode, same picture). */
    private static final int REPLY_ROW_AVATAR_PX = 24;

    // IconType values of the 2017 apps (the enum of YouTube 12.45.56). Only the ones the app has
    // a drawable for are used; it draws an unknown icon as an empty image.
    private static final int ICON_MIX = 17;
    private static final int ICON_DISLIKE = 51;
    private static final int ICON_TAB_TRENDING = 67;
    private static final int ICON_TAB_ACCOUNT = 69;
    private static final int ICON_LIKE = 160;
    private static final int ICON_LIKE_SELECTED = 301;
    private static final int ICON_DISLIKE_SELECTED = 302;
    /** SHARE_ARROW: the curved arrow (ic_share); SHARE (48) is the three dots instead. */
    private static final int ICON_SHARE = 100;
    private static final int ICON_ADDTO = 46;
    /** The circled arrow of the Download button, which the apps from version 14 have a row for. */
    private static final int ICON_DOWNLOAD = 147;
    /** The bottom bar's own icons */
    private static final int ICON_PIVOT_SUBSCRIPTIONS = 408;
    private static final int ICON_PIVOT_HOME = 406;
    private static final int ICON_PIVOT_TRENDING = 407;
    /**
     * The compass of Explore. 15.33.34's icon table has no PIVOT_EXPLORE; its Explore tab is
     * TAB_EXPLORE (292), the one compass the app has a drawable for.
     */
    private static final int ICON_PIVOT_EXPLORE = 292;
    /** TAB_ACTIVITY: the legacy bell used by the classic bottom-bar Notifications tab. */
    private static final int ICON_PIVOT_NOTIFICATIONS = 355;
    /** Cogwheel on the signed-in account's own channel header (IconType SETTINGS). */
    private static final int ICON_CHANNEL_SETTINGS = 44;
    /** Browse id the cogwheel opens. DELIBERATELY answered with HTTP 400 for now (placeholder). */
    static final String CHANNEL_SETTINGS_BROWSE_ID = "FEchannel_settings";
    /** NOTIFICATIONS: the outlined bell used by the modern top bar. */
    private static final int ICON_NOTIFICATIONS = 264;
    /** NOTIFICATIONS_NONE: the bell used by the empty Notifications page. */
    private static final int ICON_NOTIFICATIONS_NONE = 269;
    private static final int ICON_PIVOT_LIBRARY = 410;
    private static final int ICON_PIVOT_LIBRARY_1533 = 483; // yt_outline_library_black_24
    // 16.01+: these ids request the newer artwork from the client's icon table.
    /** VIDEO_LIBRARY_WHITE: the Library tab of 16.x. */
    private static final int ICON_PIVOT_LIBRARY_16 = 410;   // PIVOT_LIBRARY: outlined library (17.03 maps it to yt_outline_library_black_24)
    /** TAB_INBOX: retained for the existing non-new-layout 16+ top bar. */
    private static final int ICON_PIVOT_NOTIFICATIONS_16 = 534;
    /** CAMERA_REMIX: yt_outline_camera_audio_black_24, the Create button under a 16.x video. */
    private static final int ICON_CREATE = 740;
    // 17.01+
    private static final int ICON_PIVOT_ADD = 734;       // CREATION_TAB_LARGE: yt_outline_add_circle_black_36 (the 16.x + button)
    private static final int ICON_PIVOT_SHORTS = 769;    // YOUTUBE_SHORTS_OUTLINE_24 (outlined Shorts, as in the 17.x bar)

    // Extensions verified in yt17_03_38_extensions.tsv
    private static final int FEED_FILTER_CHIP_BAR = 213380311;
    private static final int CHIP_CLOUD_CHIP = 91394224;
    /** Related videos drawn above the watch-page chip bar so it starts below the comments box. */
    private static final int CHIP_LEAD_VIDEOS = 2;
    private static final int CHIP_DIVIDER = 325920579;
    private static final int CHIP_STYLE_HOME_FILTER = 6;

    /** Builds one rounded pill (chipCloudChipRenderer 91394224) with native styling. */
    private static byte[] filterChip(String label, String browseId, String params, boolean selected) {
        com.viitube.proxy.proto.ProtoWriter style = new com.viitube.proxy.proto.ProtoWriter();
        style.writeInt32(1, CHIP_STYLE_HOME_FILTER);

        com.viitube.proxy.proto.ProtoWriter chip = new com.viitube.proxy.proto.ProtoWriter();
        chip.writeBytes(1, style.toByteArray());                                      // field 1: style (pill + border)
        chip.writeBytes(2, formattedBytes(label));                                    // field 2: text
        chip.writeBytes(3, browseNavigation(browseId, params, null).toByteArray());   // field 3: navigationEndpoint
        chip.writeBool(4, selected);                                                  // field 4: isSelected (inverts fill/text)
        return rawField(CHIP_CLOUD_CHIP, chip.toByteArray());
    }

    /** Puts the chips (field 1 of the message) first in the list, in one sideways-scrolling row. */
    private static void addChipRow(VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs tab,
                                   byte[] chips) {
        com.viitube.proxy.proto.ProtoWriter cloud = new com.viitube.proxy.proto.ProtoWriter();
        cloud.writeBool(5, true);                                   // field 5: single scrolling row
        byte[] flags = cloud.toByteArray();
        byte[] both = java.util.Arrays.copyOf(chips, chips.length + flags.length);
        System.arraycopy(flags, 0, both, chips.length, flags.length);
        tab.getTabRender(0).getContentsEntry(0).getContentArray(0).prependC(
                new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                        .ContentEntry.ContentData.ContentActualData()
                        .setChipCloud(new EncodedProtoMessage(both)));
    }

    /** v87: the Shorts shelf of the list being built (Subscriptions, Search); set per request. */
    static final ThreadLocal<byte[]> LIST_SHELF = new ThreadLocal<byte[]>();

    /** The chip the Home page being built shows as selected: its token, "" for All. */
    static final ThreadLocal<String> ACTIVE_CHIP = new ThreadLocal<String>();

    /**
     * The Home chips YouTube gave for this account/visitor, as chipCloudRenderer chips (field 1).
     */
    static final String[] DEFAULT_HOME_CHIPS = {"Music", "Gaming", "News", "Sports", "Live", "Comedy", "Entertainment"};

    private static byte[] homeChipCloud() {
        List<String[]> chips = InnertubeEndpoint.homeChips();
        String active = ACTIVE_CHIP.get() == null ? "" : ACTIVE_CHIP.get();
        com.viitube.proxy.proto.ProtoWriter bar = new com.viitube.proxy.proto.ProtoWriter();
        bar.writeBytes(1, filterChip("All", "FEwhat_to_watch", "", active.isEmpty()));
        // v85: YouTube gave the proxy no chips (e.g. no watch history): the broad default
        // categories instead. A tap loads that category's popular videos (see YoutubeiEndpoint).
        if (chips.isEmpty()) {
            for (String name : DEFAULT_HOME_CHIPS) {
                bar.writeBytes(1, filterChip(tr(name), "FEwhat_to_watch",
                        InnertubeEndpoint.CHIP_PARAMS + InnertubeEndpoint.CATEGORY_CHIP + name,
                        active.equals(InnertubeEndpoint.CATEGORY_CHIP + name)));
            }
        }
        for (String[] chip : chips) {
            bar.writeBytes(1, filterChip(chip[0], "FEwhat_to_watch",
                    InnertubeEndpoint.CHIP_PARAMS + chip[1], active.equals(chip[1])));
        }
        return bar.toByteArray();
    }

    private YoutubeiResponses() { }

    // ------------------------------------------------------------------ text formatting

    /**
     * The language of the response being built, set once per request from the phone's language, so
     * the labels the proxy writes itself (not the data YouTube sends) match the rest of the app.
     */
    private static final ThreadLocal<String> LANGUAGE = new ThreadLocal<String>();

    static void setLanguage(String hl) {
        LANGUAGE.set(hl == null ? "" : hl.toLowerCase(Locale.US));
    }

    private static boolean isPolish() {
        String language = LANGUAGE.get();
        return language != null && language.startsWith("pl");
    }

    private static boolean isSpanish() {
        String language = LANGUAGE.get();
        return language != null && language.startsWith("es");
    }

    private static String notificationText(String english) {
        if (isSpanish()) {
            if ("Notifications".equals(english)) return "Notificaciones";
            if ("Activity".equals(english)) return "Actividad";
            if ("Latest comments".equals(english)) return "Comentarios más recientes";
            if ("More notifications".equals(english)) return "Más notificaciones";
            if ("Here you'll find notifications".equals(english)) return "Aquí encontrarás las notificaciones";
            if ("Subscribe to your favorite channels to receive notifications about their latest videos."
                    .equals(english)) {
                return "Suscríbete a tus canales favoritos para recibir notificaciones sobre sus videos más recientes.";
            }
            if ("Subscribe to your favorite channels to get notifications about their latest videos."
                    .equals(english)) {
                return "Suscríbete a tus canales favoritos para obtener notificaciones sobre sus videos más recientes.";
            }
        }
        if (isBritish()) return english.replace("favorite", "favourite");
        return tr(english);
    }

    private static boolean isBritish() {
        String language = LANGUAGE.get();
        return language != null && language.replace('_', '-').toLowerCase(java.util.Locale.US).startsWith("en-gb");
    }

    /** One of the fixed labels the proxy writes, in the request's language (English otherwise). */
    static String tr(String english) {
        if (!isPolish()) return english;
        if ("Sort by".equals(english)) return "Sortuj według";
        if ("Upload".equals(english)) return "Prześlij";
        if ("Save to playlist".equals(english)) return "Zapisz na playliście";
        if ("Play all".equals(english)) return "Odtwórz wszystko";
        if ("Videos only".equals(english)) return "Tylko filmy";
        if ("Music".equals(english)) return "Muzyka";
        if ("Subscriptions".equals(english)) return "Subskrypcje";
        if ("Gaming".equals(english)) return "Gry";
        if ("News".equals(english)) return "Wiadomości";
        if ("Movies".equals(english)) return "Filmy";
        if ("Top comments".equals(english)) return "Najlepsze komentarze";
        if ("Add a public comment...".equals(english)) return "Dodaj publiczny komentarz...";
        if ("Add a public reply...".equals(english)) return "Dodaj publiczną odpowiedź...";
        if ("All replies".equals(english)) return "Wszystkie odpowiedzi";
        if ("Newest first".equals(english)) return "Najpierw najnowsze";
        if ("Playlists".equals(english)) return "Playlisty";
        if ("Recent".equals(english)) return "Ostatnie";
        if ("History".equals(english)) return "Historia";
        if ("Latest comments".equals(english)) return "Najnowsze komentarze";
        if ("More notifications".equals(english)) return "Więcej powiadomień";
        if ("Notifications".equals(english)) return "Powiadomienia";
        if ("Your videos".equals(english)) return "Twoje filmy";
        if ("Purchases".equals(english)) return "Zakupy";
        if ("Recently added".equals(english)) return "Ostatnio dodane";
        if ("A-Z".equals(english)) return "A-Z";
        if ("New playlist".equals(english)) return "Nowa playlista";
        if ("Watch later".equals(english)) return "Do obejrzenia";
        if ("Liked videos".equals(english)) return "Filmy, które mi się podobają";
        if ("Search".equals(english)) return "Szukaj";
        if ("My channel".equals(english)) return "Mój kanał";
        if ("Switch account".equals(english)) return "Przełącz konto";
        if ("Settings".equals(english)) return "Ustawienia";
        if ("Sign out".equals(english)) return "Wyloguj się";
        if ("Uploads".equals(english)) return "Przesłane";
        if ("Most popular".equals(english)) return "Najpopularniejsze";
        if ("Date added (oldest)".equals(english)) return "Data dodania (najstarsze)";
        if ("Date added (newest)".equals(english)) return "Data dodania (najnowsze)";
        if ("views".equals(english)) return "wyświetleń";
        if ("view".equals(english)) return "wyświetlenie";
        if ("Up next".equals(english)) return "Następny";
        if ("Comments".equals(english)) return "Komentarze";
        if ("Autoplay".equals(english)) return "Autoodtwarzanie";
        if ("Like".equals(english)) return "Lubię";
        if ("Dislike".equals(english)) return "Nie lubię";
        if ("Share".equals(english)) return "Udostępnij";
        if ("Download".equals(english)) return "Pobierz";
        if ("likes".equals(english)) return "polubień";
        if ("About".equals(english)) return "Informacje";
        if ("Channels".equals(english)) return "Kanały";
        if ("dislikes".equals(english)) return "nie lubi\u0119";
        if ("comments".equals(english)) return "komentarzy";
        return english;
    }

    /** "1.2M views", like formatViewCount() in the reference server. */
    static String shortCount(long count, String unit) {
        unit = tr(unit);
        if (count >= 1_000_000_000L) return oneDecimal(count / 1_000_000_000d) + "B " + unit;
        if (count >= 1_000_000L) return oneDecimal(count / 1_000_000d) + "M " + unit;
        if (count >= 1_000L) return oneDecimal(count / 1_000d) + "K " + unit;
        return count + " " + unit;
    }

    /** "1.2M", the label YouTube put on the like button. */
    static String shortNumber(long count) {
        return shortCount(count, "").trim();
    }

    private static String oneDecimal(double value) {
        String text = String.format(Locale.US, "%.1f", value);
        return text.endsWith(".0") ? text.substring(0, text.length() - 2) : text;
    }

    /** "1,234,567 views" / "1 view", the long form YouTube showed under videos. */
    static String fullCount(long count, String singular, String plural) {
        return String.format(Locale.US, "%,d", count) + " " + tr(count == 1 ? singular : plural);
    }

    static long parseCount(String value) {
        try {
            return Long.parseLong(InnertubeEndpoint.numericCount(value));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** m:ss or h:mm:ss; empty when the length is unknown (live streams). */
    static String lengthText(String duration) {
        int seconds = InnertubeEndpoint.durationSecondsPublic(duration);
        if (seconds <= 0) return "";
        int hours = seconds / 3600;
        int minutes = seconds % 3600 / 60;
        int rest = seconds % 60;
        if (hours > 0) return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, rest);
        return String.format(Locale.US, "%d:%02d", minutes, rest);
    }

    /**
     * reelPlayerOverlayRenderer as 15.33 reads it: 1 likeButton, 2 title, 3 header {150475697:
     * 1 title, 2 timestamp, 4 channel, 5 thumbnail}, 8 viewCommentsButton, 9 shareButton.
     */
    private static String countText(long n) {
        return n >= 1000000 ? n / 100000 / 10.0 + "M"
                : n >= 1000 ? n / 100 / 10.0 + "K" : String.valueOf(n);
    }

    static byte[] reelOverlay(InnertubeEndpoint.WatchPage page, String videoId,
            List<InnertubeEndpoint.Comment> loadedComments) {
        InnertubeEndpoint.Video video = page.video;
        ProtoWriter target = new ProtoWriter();
        target.writeString(1, videoId);
        ProtoWriter like = new ProtoWriter();
        like.writeBytes(1, target.toByteArray());
        like.writeInt32(2, "LIKE".equals(page.likeStatus) ? 0
                : "DISLIKE".equals(page.likeStatus) ? 1 : 2);
        long likes = 0;
        try {
            likes = Long.parseLong(video.likes.replaceAll("[^0-9]", ""));
        } catch (NumberFormatException ignored) {
            // No count: the button stays without a number.
        }
        like.writeInt32(3, (int) Math.min(likes, Integer.MAX_VALUE));
        String count = countText(likes);
        like.writeBytes(4, reelText(count));

        // LikeButtonRenderer texts (17.03.38 reads them on every state change): 5 / 6 = the like
        // count after liking / un-liking, 7 = dislike count, 8 = dislike text now, 9 / 10 = after
        // disliking / un-disliking. The dislike count needs Return YouTube Dislike (setting).
        boolean liked = "LIKE".equals(page.likeStatus);
        boolean disliked = "DISLIKE".equals(page.likeStatus);
        like.writeBytes(5, reelText(countText(liked ? likes : likes + 1)));
        like.writeBytes(6, reelText(countText(liked ? Math.max(0, likes - 1) : likes)));
        long dislikes = parseCount(video.dislikes);
        if (dislikes > 0) {
            like.writeInt32(7, (int) Math.min(dislikes, Integer.MAX_VALUE));
            like.writeBytes(8, reelText(countText(dislikes)));
            like.writeBytes(9, reelText(countText(disliked ? dislikes : dislikes + 1)));
            like.writeBytes(10, reelText(countText(disliked ? Math.max(0, dislikes - 1) : dislikes)));
        } else {
            for (int field = 8; field <= 10; field++) like.writeBytes(field, reelText(tr("Dislike")));
        }

        if (AppVersion.current().hasShortsPivot()) {
            // LikeButtonRenderer 13 = likesAllowed (without it both thumbs are greyed out),
            // 15 = serviceEndpoints (like, dislike, remove).
            like.writeInt32(13, 1);
            for (int status : new int[]{LikeProto.LIKE, LikeProto.DISLIKE, LikeProto.INDIFFERENT}) {
                like.writeBytes(15, new LikeProto.Endpoint(status, videoId).toByteArray());
            }
        }

        ProtoWriter picture = new ProtoWriter();
        picture.writeString(1, avatarOrDefault(page.ownerAvatar.isEmpty()
                ? video.channelAvatar : page.ownerAvatar));
        picture.writeInt32(2, 88);
        picture.writeInt32(3, 88);
        ProtoWriter thumbnail = new ProtoWriter();
        thumbnail.writeBytes(1, picture.toByteArray());

        ProtoWriter header = new ProtoWriter();
        header.writeBytes(1, reelText(video.title));
        String date = video.published.isEmpty() ? relativeOr(page.dateText, System.currentTimeMillis())
                : ageOf(video, System.currentTimeMillis());
        header.writeBytes(2, reelText(date));
        header.writeBytes(4, reelText(video.channel));
        header.writeBytes(5, thumbnail.toByteArray());

        ProtoWriter overlay = new ProtoWriter();
        overlay.writeBytes(1, rawField(60091038, like.toByteArray()));
        overlay.writeBytes(2, reelText(video.title));
        overlay.writeBytes(3, rawField(150475697, header.toByteArray()));
        if (AppVersion.current().hasShortsPivot()) {
            addModernReelFields(overlay, page, videoId, thumbnail.toByteArray(),
                    reelCommentsCommand(videoId, loadedComments));
            return overlay.toByteArray();
        }
        overlay.writeBytes(8, rawField(BUTTON_RENDERER, tracked(new AndroidFullNextProto.ButtonRenderer()
                .setText(nextRuns(tr("Comments")))
                .setIcon(new AndroidFullNextProto.IconContainer().setIconType(ICON_COMMENT))
                .toByteArray(), "comments")));
        overlay.writeBytes(9, rawField(BUTTON_RENDERER, tracked(new AndroidFullNextProto.ButtonRenderer()
                .setText(nextRuns(tr("Share")))
                .setIcon(new AndroidFullNextProto.IconContainer().setIconType(ICON_SHARE))
                .toByteArray(), "share")));
        return overlay.toByteArray();
    }

    /** SubscribeButtonRendererOuterClass.subscribeButtonRenderer of 17.03.38 (0x34da2d9). */
    private static final int REEL_SUBSCRIBE_RENDERER = 55419609;
    /** ReelPlayerOverlayRendererOuterClass.pivotButtonRenderer of 17.03.38 (0x127681ca). */
    private static final int REEL_PIVOT_RENDERER = 309756362;

    /**
     * The 16.01+ Shorts screen (screenshot 84932), field numbers read from the 17.03.38 dex
     * (reelPlayerOverlayRenderer = Lajri, binders Lgqw.f / Lgqw.r / Lgqw.v):
     * 11 subscribeButtonRenderer (footer Subscribe button, Lgzw.m), 13 comments button (the count is
     * its text), 18 enum 3 = the dislike button is drawn (Laddw.bB: 3 -> 4), 19 share button, 22 pivot
     * button (the sound thumbnail at the bottom right), 23 {1 = 1} puts the "..." menu on top of the
     * column (Laddw.bC: 1 -> 2, Lgqw.r), 25 = the camera button at the top right (field 32 would be
     * the search button instead). The 15.33 layout (comments = 8, share = 9) is not used here:
     * 8 and 9 are other renderers in these apps.
     */
    private static void addModernReelFields(ProtoWriter overlay, InnertubeEndpoint.WatchPage page,
            String videoId, byte[] thumbnailBytes, byte[] commentsCommand) {
        InnertubeEndpoint.Video video = page.video;
        String channelId = video.channelId;
        if (channelId != null && !channelId.isEmpty() && !ownChannel(channelId)) {
            // Renderer field 35 {1 = not subscribed {3 = colour}}: 53 = THEME_ATTRIBUTE_MEDIUM_RED_ALPHA90
            // (Lgqw.h picks the theme with the #CC0000 background). Without it the button is grey.
            // Nothing is set for the subscribed state (field 2), which stays grey.
            ProtoWriter colour = new ProtoWriter();
            colour.writeInt32(3, 53);
            ProtoWriter style = new ProtoWriter();
            style.writeBytes(1, colour.toByteArray());
            ProtoWriter red = new ProtoWriter();
            red.writeRawBytes(nextSubscribeButton(channelId, "", true).toByteArray());
            red.writeBytes(35, style.toByteArray());
            overlay.writeBytes(11, rawField(REEL_SUBSCRIBE_RENDERER, red.toByteArray()));
        }
        // 12 = overlay layout style. Absent/0 = 10 = the 15.x bottom bar (like, dislike, comments, share in a
        // row; screenshot 85023). Lgqw.o: style = enum + 1, so enum 11 = style 12 = the right-hand column.
        overlay.writeInt32(12, 11);
        // The "..." button is drawn only with a menu (field 4); its tap also wants field 6 set.
        overlay.writeBytes(4, videoMenu(video));
        overlay.writeBytes(6, new byte[0]);
        String shown = InnertubeEndpoint.hideZero(page.commentCount);
        String comments = shown.isEmpty() ? tr("Comments") : shown;
        overlay.writeBytes(13, rawField(BUTTON_RENDERER, tracked(new AndroidFullNextProto.ButtonRenderer()
                .setText(nextRuns(comments))
                .setIcon(new AndroidFullNextProto.IconContainer().setIconType(ICON_COMMENT))
                .toByteArray(), "comments", commentsCommand)));
        overlay.writeInt32(18, 3);
        AndroidFullNextProto.ButtonEndpoint share = shareEndpoint(videoId, video.title);
        overlay.writeBytes(19, rawField(BUTTON_RENDERER, tracked(new AndroidFullNextProto.ButtonRenderer()
                .setText(nextRuns(tr("Share")))
                .setIcon(new AndroidFullNextProto.IconContainer().setIconType(ICON_SHARE))
                .setServiceEndpoint(share).setNavigationEndpoint(share)
                .toByteArray(), "share")));
        ProtoWriter pivot = new ProtoWriter();
        pivot.writeBytes(1, thumbnailBytes);
        pivot.writeString(3, "reel-pivot");
        overlay.writeBytes(22, rawField(REEL_PIVOT_RENDERER, pivot.toByteArray()));
        ProtoWriter style = new ProtoWriter();
        style.writeInt32(1, 1);
        overlay.writeBytes(23, style.toByteArray());
        overlay.writeBytes(25, rawField(BUTTON_RENDERER, tracked(new AndroidFullNextProto.ButtonRenderer()
                .toByteArray(), "camera")));
    }

    /** The watch page's comments panel, as a showEngagementPanelEndpoint. */
    private static byte[] reelCommentsCommand(String videoId,
            List<InnertubeEndpoint.Comment> comments) {
        AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer list =
                nextSection().setSectionHeader(commentsHeader(videoId, false));
        long now = System.currentTimeMillis();
        for (InnertubeEndpoint.Comment comment : comments) {
            list.addContent(nextSectionContents().addCommentThread(commentThread(comment, now, videoId)));
        }
        // v84: the Shorts screen (ReelWatchActivity) forwards showEngagementPanelEndpoint to
        // WatchWhileActivity with a CLEAR_TOP launch, which closes the Short. Its own command is
        // showReelsCommentsOverlayCommand: oneof field 1 = a renderer container (Lajst, empty
        // message) carrying sectionListRenderer; the client shows that list in its in-Shorts overlay.
        ProtoWriter container = new ProtoWriter();
        container.writeBytes(PANEL_SECTION_LIST, sectionListOf(listEntry().addItemSectionRender(list)));
        ProtoWriter command = new ProtoWriter();
        command.writeBytes(1, container.toByteArray());
        return rawField(REEL_COMMENTS_OVERLAY_COMMAND, command.toByteArray());
    }

    /** ShowReelsCommentsOverlayCommandOuterClass.showReelsCommentsOverlayCommand of 17.03.38. */
    private static final int REEL_COMMENTS_OVERLAY_COMMAND = 206635851;

    /** A button with its command in field 19, the one the Shorts column's tap reads. */
    private static byte[] tracked(byte[] button, String name, byte[] command) {
        ProtoWriter extra = new ProtoWriter();
        extra.writeBytes(19, command);
        byte[] bytes = extra.toByteArray();
        byte[] joined = java.util.Arrays.copyOf(button, button.length + bytes.length);
        System.arraycopy(bytes, 0, joined, button.length, bytes.length);
        return tracked(joined, name);
    }

    /** buttonRenderer 13 = trackingParams; the Shorts overlay crashes (ujl.<init>) without it. */
    private static byte[] tracked(byte[] button, String name) {
        ProtoWriter tracking = new ProtoWriter();
        tracking.writeString(13, "reel-" + name);
        byte[] extra = tracking.toByteArray();
        byte[] joined = java.util.Arrays.copyOf(button, button.length + extra.length);
        System.arraycopy(extra, 0, joined, button.length, extra.length);
        return joined;
    }

    private static byte[] reelText(String text) {
        ProtoWriter run = new ProtoWriter();
        run.writeString(1, text);
        ProtoWriter runs = new ProtoWriter();
        runs.writeBytes(1, run.toByteArray());
        return runs.toByteArray();
    }

    /** Date filter: the signed-in account's own videos read "6 months ago" (as of the cutoff). */
    static String ageOf(InnertubeEndpoint.Video video, long now) {
        if (DateFilter.ownShift(video.channelId)) return ago(DateFilter.OWN_MONTHS, "month");
        return relativeTime(video.published, now);
    }

    static String publishedOnOf(InnertubeEndpoint.Video video, String dateText) {
        if (DateFilter.ownShift(video.channelId)) return "Published on " + DateFilter.describe(new java.util.Date(DateFilter.ownTime()));
        String shown = publishedOn(video.published, dateText);
        // A relative date text from the watch page ("3 years ago") is counted from the cutoff too.
        return shown.startsWith("Published on ") ? shown : relativeOr(shown, System.currentTimeMillis());
    }

    /** The watch page's own date text ("3 years ago", "Mar 5, 2015"), counted from the cutoff when the filter is on. */
    static String relativeOr(String dateText, long now) {
        if (dateText == null || dateText.isEmpty() || !DateFilter.active()) return dateText;
        String shifted = relativeTime(dateText, now);
        return shifted.isEmpty() ? dateText : shifted;
    }

    static String commentAge(InnertubeEndpoint.Comment comment, long now) {
        if (DateFilter.ownShift(comment.authorId)) return ago(DateFilter.OWN_MONTHS, "month");
        return relativeTime(comment.published, now);
    }

    /** A post's age label; with the date filter on, counted from the cutoff day (keeps "(edited)"). */
    static String postAge(String label) {
        if (label == null || label.isEmpty() || !DateFilter.active()) return label;
        String shifted = relativeTime(label, System.currentTimeMillis());
        if (shifted.isEmpty() || shifted.equals(label.trim())) return label;
        return label.contains("(edited)") ? shifted + " (edited)" : shifted;
    }

    /** "3 days ago" for feed items; YouTube's relative labels are passed through. */
    static String relativeTime(String published, long now) {
        if (published == null || published.trim().isEmpty()) return "";
        String text = published.trim();
        long time = 0;
        // Settings > Date filter: ages are counted from the cutoff day, as they were then
        // ("10 years ago" with a cutoff 3 years back reads "7 years ago").
        long cutoff = DateFilter.cutoff();
        if (cutoff > 0) {
            long labelled = DateFilter.parse(text, System.currentTimeMillis());
            if (labelled > 0 && labelled <= cutoff) {
                time = labelled;
                now = cutoff;
            }
        }
        if (time == 0) {
            // Related videos use compact labels ("1d ago", "2mo ago"); the apps showed "1 day ago".
            boolean compact = COMPACT_AGE.matcher(text).matches();
            if (!compact && !text.matches("\\d{4}-\\d{2}-\\d{2}.*")) return text;
            time = parseAtomDate(InnertubeEndpoint.toAtomDate(text));
            if (time <= 0) return "";
        }
        long minutes = Math.max(0, (now - time) / 60_000L);
        if (minutes < 60) return ago(Math.max(1, minutes), "minute");
        long hours = minutes / 60;
        if (hours < 24) return ago(hours, "hour");
        long days = hours / 24;
        if (days < 7) return ago(days, "day");
        if (days < 30) return ago(days / 7, "week");
        if (days < 365) return ago(days / 30, "month");
        return ago(days / 365, "year");
    }

    private static final java.util.regex.Pattern COMPACT_AGE =
            java.util.regex.Pattern.compile("\\d+\\s*(?:s|m|h|d|w|mo|y) ago");

    /** "3 days ago" / "3 dni temu": the number, the unit, and the "ago" word, in the app's language. */
    private static String ago(long amount, String unit) {
        if (isPolish()) {
            String pl;
            if ("minute".equals(unit)) pl = "min";
            else if ("hour".equals(unit)) pl = "godz.";
            else if ("day".equals(unit)) pl = amount == 1 ? "dzień" : "dni";
            else if ("week".equals(unit)) pl = "tyg.";
            else if ("month".equals(unit)) pl = "mies.";
            else pl = "lat";
            return amount + " " + pl + " temu";
        }
        return amount + " " + unit + (amount == 1 ? "" : "s") + " ago";
    }

    /** "Published on Oct 3, 2024" from an ISO date, or from YouTube's own date label. */
    static String publishedOn(String published, String dateText) {
        if (published != null && published.matches("\\d{4}-\\d{2}-\\d{2}.*")) {
            long time = parseAtomDate(InnertubeEndpoint.toAtomDate(published));
            if (time > 0) {
                SimpleDateFormat format = new SimpleDateFormat("MMM d, yyyy", Locale.US);
                format.setTimeZone(TimeZone.getTimeZone("UTC"));
                return "Published on " + format.format(new java.util.Date(time));
            }
        }
        if (dateText != null && !dateText.isEmpty()) {
            return dateText.matches("[A-Z][a-z]{2} \\d{1,2}, \\d{4}") ? "Published on " + dateText : dateText;
        }
        return "";
    }

    private static long parseAtomDate(String atom) {
        try {
            return InnertubeEndpoint.ATOM_DATE.get().parse(atom).getTime();
        } catch (Exception e) {
            return 0;
        }
    }

    private static String hqThumbnail(String videoId) {
        return "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg";
    }

    /** The wide picture the feed cards show; YouTube falls back to the smaller file itself. */
    private static String maxresThumbnail(String videoId) {
        return "https://i.ytimg.com/vi/" + videoId + "/maxresdefault.jpg";
    }

    private static String avatarOrDefault(String avatar) {
        return avatar == null || avatar.isEmpty() ? DEFAULT_AVATAR : avatar;
    }

    /**
     * The same picture at 240 px: YouTube's avatar addresses carry their size ("=s88-c-k-..." or
     * "/s88-c-k/"), and the channel header otherwise scales up an 88 px one.
     */
    static String largeAvatar(String url) {
        if (url == null) return "";
        return url.replaceFirst("([=/])s\\d+(-|$|/)", "$1s240$2");
    }

    /** Smaller source for the compact, single-line watch-page comment teaser. */
    private static String compactAvatar(String url) {
        if (url == null) return "";
        return url.replaceFirst("([=/])s\\d+(-|$|/)", "$1s64$2");
    }


    // ------------------------------------------------------------------ browse (video_list_proto)

    /** A line the app draws in bold, like the subscribe button's own label. */
    private static VideoListProto.TextRuns browseRunsBold(String text) {
        return new VideoListProto.TextRuns().addRun(
                new VideoListProto.TextRuns.TextRun().setText(text).setBold(1));
    }

    private static VideoListProto.TextRuns browseRuns(String text) {
        return new VideoListProto.TextRuns().addRun(new VideoListProto.TextRuns.TextRun().setText(text));
    }

    private static VideoListProto.Thumbnails browseThumbnails(String url, int width, int height) {
        return new VideoListProto.Thumbnails().addThumb(new VideoListProto.Thumbnails.Thumbnail()
                .setUrl(url).setWidth(width).setHeight(height));
    }

    private static VideoListProto.BrowseNavigation browseNavigation(String browseId, String params,
                                                                   String canonicalBaseUrl) {
        VideoListProto.BrowseNavigation.BrowseData data = new VideoListProto.BrowseNavigation.BrowseData()
                .setBrowseId(browseId);
        if (params != null && !params.isEmpty()) data.setParams(params);
        if (canonicalBaseUrl != null && !canonicalBaseUrl.isEmpty()) data.setCanonicalBaseUrl(canonicalBaseUrl);
        return new VideoListProto.BrowseNavigation().setData(data);
    }

    private static VideoListProto.AuthorData browseAuthor(String name, String channelId) {
        VideoListProto.AuthorData.AuthorDataContent content = new VideoListProto.AuthorData.AuthorDataContent()
                .setAuthorDisplayName(name);
        if (channelId != null && !channelId.isEmpty()) {
            content.setNavigation(browseNavigation(channelId, null, "/channel/" + channelId));
        }
        return new VideoListProto.AuthorData().setAc(content);
    }

    /** generateVideo() of the reference server. */
    static VideoListProto.CompactVideoRenderer browseVideo(InnertubeEndpoint.Video video,
                                                          String authorAvatar, long now) {
        long views = parseCount(video.views);
        VideoListProto.AuthorData author = browseAuthor(video.channel, video.channelId);
        VideoListProto.CompactVideoRenderer card = new VideoListProto.CompactVideoRenderer();
        // List cards: compactVideoRenderer field 25 is the menu (read from the 11.01.56 client,
        // CompactVideoPresenter binds it to the 3-dot button at the card's far right). Field numbers
        // of the InnerTube protos are stable, so 12+ (incl. 14+) get it too - NOT verified in a 14+ dex.
        if (video.id != null && !video.id.isEmpty() && AppVersion.current().atLeast(11, 0)) {
            card.setRawMenu(videoMenu(video));
        }
        return card
                .setVideoId(video.id)
                .setThumblist(browseThumbnails(hqThumbnail(video.id), 480, 360))
                .setTitleData(browseRuns(video.title))
                .setPublishedTimeText(browseRuns(ageOf(video, now)))
                .setViewCountText(browseRuns(fullCount(views, "view", "views")))
                .setLengthText(browseRuns(lengthText(video.duration)))
                .setShortViewCounts(browseRuns(shortCount(views, "views")))
                .setShortAuthorData(author)
                .setLongAuthorData(author)
                .setNavData(new VideoListProto.NavigationData().setNavProperties(
                        new VideoListProto.NavigationData.NavData().setNavId(video.id)))
                .setAuthorAvatar(browseThumbnails(avatarOrDefault(authorAvatar), 88, 88));
    }

    /** generatePlaylist() of the reference server. */
    static VideoListProto.PlaylistRenderer browsePlaylist(String id, String title, String author,
                                                         String authorId, String count,
                                                         String firstVideoId, String thumbnail) {
        String thumbUrl = firstVideoId != null && !firstVideoId.isEmpty() ? hqThumbnail(firstVideoId)
                : thumbnail != null && !thumbnail.isEmpty() ? InnertubeEndpoint.absoluteUrl(thumbnail)
                : DEFAULT_AVATAR;
        VideoListProto.AuthorData owner = browseAuthor(author, authorId);
        String videoCount = count + " videos";
        return new VideoListProto.PlaylistRenderer()
                .setId(id)
                .setPlaylistName(browseRuns(title))
                .setThumbnail(browseThumbnails(thumbUrl, 480, 360))
                .setSeparatedThumbnail(browseThumbnails(thumbUrl, 480, 360))
                .setShortOwner(owner)
                .setLongOwner(owner)
                .setVideoCount(browseRuns(videoCount))
                .setVideoCount2(browseRuns(videoCount))
                .setPlaylistBrowse(browseNavigation("VL" + id, null, null))
                .setBareVideoCount(browseRuns(count))
                .setWebUrl("https://www.youtube.com/playlist?list=" + id);
    }

    private static VideoListProto.ShelfRenderer tvMixesShelf(List<InnertubeEndpoint.Video> videos) {
        VideoListProto.ShelfRenderer.Contents.ShelfContents cards =
                new VideoListProto.ShelfRenderer.Contents.ShelfContents();
        int shown = 0;
        for (InnertubeEndpoint.Video video : videos) {
            if (shown++ >= 10) break;
            cards.addContent(new VideoListProto.ShelfRenderer.Contents.ShelfContents.ShelfContentsContents()
                    .addPlaylist(browsePlaylist("RDAMVM" + video.id, "Mix - " + video.title,
                            video.channel, video.channelId, "50", video.id, video.thumbnail)));
        }
        return new VideoListProto.ShelfRenderer()
                .setHeader(new VideoListProto.ShelfRenderer.ShelfHeader().addContent(
                        new VideoListProto.ShelfRenderer.ShelfHeader.Contents().setShelfName("YouTube Mixes")))
                .setContent(new VideoListProto.ShelfRenderer.Contents().setHorizontalList(cards));
    }

    private static VideoListProto.ShelfRenderer tvVideoShelf(String title,
                                                              List<InnertubeEndpoint.Video> videos,
                                                              long now) {
        VideoListProto.ShelfRenderer.Contents.ShelfContents cards =
                new VideoListProto.ShelfRenderer.Contents.ShelfContents();
        int shown = 0;
        for (InnertubeEndpoint.Video video : videos) {
            if (shown++ >= 10) break;
            cards.addContent(new VideoListProto.ShelfRenderer.Contents.ShelfContents.ShelfContentsContents()
                    .addVideo(browseVideo(video, video.channelAvatar, now)));
        }
        return new VideoListProto.ShelfRenderer()
                .setHeader(new VideoListProto.ShelfRenderer.ShelfHeader().addContent(
                        new VideoListProto.ShelfRenderer.ShelfHeader.Contents().setShelfName(title)))
                .setContent(new VideoListProto.ShelfRenderer.Contents().setHorizontalList(cards));
    }

    private static VideoListProto.Root browseRoot() {
        VideoListProto.Root.ContextType.ClientType client = new VideoListProto.Root.ContextType.ClientType()
                .setService(6)
                .addParam(new VideoListProto.Root.ContextType.ClientType.ClientParam()
                        .setName("client.name").setValue("ANDROID"))
                .addParam(new VideoListProto.Root.ContextType.ClientType.ClientParam()
                        .setName("client.version").setValue("1.0"));
        return new VideoListProto.Root().addContext(new VideoListProto.Root.ContextType()
                .addClient(client).setMaxAgeSeconds(300));
    }

    private static VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs tab(
            String identifier, String title, boolean selected, int icon,
            VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                    .ContentEntry.ContentData.ContentActualData content) {
        return tab(identifier, title, selected, icon, content, null);
    }

    /**
     * One tab. With a continuation token the app loads the next entries when the list is
     * scrolled to its end and sends the token back with the browse request.
     */
    private static VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs tab(
            String identifier, String title, boolean selected, int icon,
            VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                    .ContentEntry.ContentData.ContentActualData content, String continuationToken) {
        return tab(identifier, title, selected, icon, content, null, continuationToken);
    }

    private static VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs tab(
            String identifier, String title, boolean selected, int icon,
            VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                    .ContentEntry.ContentData.ContentActualData content,
            com.viitube.proxy.proto.ChannelBarProto bar,
            String continuationToken) {
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer.ContentEntry.ContentData data =
                sectionList(content, continuationToken);
        if (bar != null) data.setSubMenu(bar);
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer renderer =
                new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer()
                        .addContentsEntry(new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer
                                .Tabs.TabRenderer.ContentEntry().addContentArray(data))
                        .setSelected(selected ? 1 : 0)
                        .setTabIdentifier(identifier)
                        .setTabTitle(title);
        if (icon > 0) {
            renderer.addIconData(new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer
                    .Tabs.TabRenderer.Icon().setIconType(icon));
        }
        if (identifier != null && !identifier.isEmpty()) {
            renderer.addNavigationData(browseNavigation(identifier, null, null));
        }
        return new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs().addTabRender(renderer);
    }

    /**
     * A tab with no inline content: the client loads it from the tab's browse endpoint when it is
     * selected, so the page is the same one FEsubscriptions / FEaccount answer (channel bar, account header).
     */
    private static VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs lazyTab(
            String identifier, String title, int icon) {
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer renderer =
                new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer()
                        .addNavigationData(browseNavigation(identifier, null, null))
                        .setSelected(0)
                        .setTabIdentifier(identifier)
                        .setTabTitle(title);
        if (icon > 0) {
            renderer.addIconData(new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer
                    .Tabs.TabRenderer.Icon().setIconType(icon));
        }
        return new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs().addTabRender(renderer);
    }

    /** The section list of a tab, with the token for its next page when there is one. */
    private static VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer.ContentEntry.ContentData sectionList(
            VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer.ContentEntry.ContentData.ContentActualData content, String continuationToken) {
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer.ContentEntry.ContentData data =
                new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer.ContentEntry.ContentData().addC(content);
        if (continuationToken != null && !continuationToken.isEmpty()) {
            data.addLoadCommand(new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer.ContentEntry.ContentData.LoadData().addNext(
                    new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer.ContentEntry.ContentData.LoadData.NextContinuationData()
                            .setToken(continuationToken)));
        }
        return data;
    }

    /** One item section holding every video, as the channel tabs and their next pages use. */
    private static VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer.ContentEntry.ContentData.ContentActualData videoSection(
            List<InnertubeEndpoint.Video> videos, String authorAvatar, long now) {
        VideoListProto.ItemSectionRenderer section = new VideoListProto.ItemSectionRenderer();
        for (InnertubeEndpoint.Video video : videos) {
            section.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents()
                    .addVideo(browseVideo(video, authorAvatar, now)));
        }
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer.ContentEntry.ContentData.ContentActualData content = tabContent();
        content.addSection(section);
        return content;
    }

    /**
     * The answer to a browse request with a continuation token: more videos for the list the app
     * is showing, and the token for the page after them.
     */
    static byte[] browseVideosContinuation(List<InnertubeEndpoint.Video> videos, String authorAvatar,
                                           long now, String continuationToken) {
        return new VideoListProto.Root().setContinuation(new VideoListProto.Root.ContinuationContents()
                .addSectionListContinuation(sectionList(videoSection(videos, authorAvatar, now),
                        continuationToken))).toByteArray();
    }

    /** Sort parameter of a channel browse: opens the Videos tab in that order (see YoutubeiEndpoint). */
    static final String SORT_PARAMS = "vtpsort:";

    /** From this client version the Videos tab sort menu is the section list subMenu (12.x draws it as an item section header). */
    static final int SORT_SUBMENU_VERSION = 14;

    /**
     * The Videos tab's "Sort by" menu: newest first, most popular, oldest first; each choice opens
     * the channel again with its Videos tab sorted that way.
     */
    static com.viitube.proxy.proto.SortMenuProto sortMenu(String channelId, int selected) {
        com.viitube.proxy.proto.ProtoMessage[] endpoints = new com.viitube.proxy.proto.ProtoMessage[3];
        for (int i = 0; i < 3; i++) endpoints[i] = browseNavigation(channelId, SORT_PARAMS + i, "/channel/" + channelId);
        return new com.viitube.proxy.proto.SortMenuProto(tr("Sort by"),
                new String[]{tr("Date added (newest)"), tr("Most popular"), tr("Date added (oldest)")},
                endpoints, selected);
    }

    /** Videos for a reloaded or continued Videos tab, with the sort menu when it was reloaded. */
    static byte[] browseVideosContinuation(List<InnertubeEndpoint.Video> videos, String authorAvatar,
                                           long now, String continuationToken,
                                           com.viitube.proxy.proto.ProtoMessage sortMenu) {
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData data = sectionList(videoSection(videos, authorAvatar, now),
                continuationToken);
        if (sortMenu != null) data.getC(0).getSection(0).setHeader(sortMenu);
        return new VideoListProto.Root().setContinuation(new VideoListProto.Root.ContinuationContents()
                .addSectionListContinuation(data)).toByteArray();
    }

    /** More posts of a channel's Community tab, as the answer to a continuation request. */
    static byte[] communityContinuation(List<ChannelEndpoint.Post> posts, String continuationToken) {
        VideoListProto.ItemSectionRenderer section = new VideoListProto.ItemSectionRenderer();
        for (ChannelEndpoint.Post post : posts) {
            addCommunityPost(section, post);
        }
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData content = tabContent();
        content.addSection(section);
        return new VideoListProto.Root().setContinuation(new VideoListProto.Root.ContinuationContents()
                .addSectionListContinuation(sectionList(content, continuationToken))).toByteArray();
    }

    /** More playlists of a channel, as the answer to a continuation request. */
    static byte[] playlistsContinuation(List<ChannelEndpoint.PlaylistSummary> playlists,
                                        String channelName, String channelId,
                                        String continuationToken) {
        VideoListProto.ItemSectionRenderer section = new VideoListProto.ItemSectionRenderer();
        for (ChannelEndpoint.PlaylistSummary playlist : playlists) {
            section.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addPlaylist(
                    browsePlaylist(playlist.id, playlist.title, channelName, channelId,
                            playlist.count, playlist.firstVideoId, playlist.thumbnail)));
        }
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData content = tabContent();
        content.addSection(section);
        return new VideoListProto.Root().setContinuation(new VideoListProto.Root.ContinuationContents()
                .addSectionListContinuation(sectionList(content, continuationToken))).toByteArray();
    }

    private static VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
            .ContentEntry.ContentData.ContentActualData tabContent() {
        return new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData();
    }

    /**
     * The card the 2017 apps show in the home and Trending feeds: a wide thumbnail with the
     * duration over it, the title under it and one line of "Channel - views - age". The compact
     * renderer below is what the 2015-2016 apps use, and it is what those feeds keep.
     */
    static VideoListProto.VideoWithContextRenderer browseFeedVideo(InnertubeEndpoint.Video video,
                                                                   String authorAvatar, long now) {
        return wideCard(video, authorAvatar, now, " \u2022 ", true, true);
    }

    /**
     * The wide card of search results and the watch page's Up next list in 15.33+: the Home card
     * with the middle-dot separator the real app shows ("BBC \u00B7 1.4M views \u00B7 3 years ago").
     * Search draws it without the channel picture (the text keeps the picture's indent, as in the
     * real app); the watch page passes {@code withAvatar}.
     */
    private static byte[] wideCardBytes(InnertubeEndpoint.Video video, boolean withAvatar, long now,
            boolean fullBleed) {
        return wideCard(video, video.channelAvatar, now, " \u00B7 ", withAvatar, fullBleed).toByteArray();
    }

    private static VideoListProto.VideoWithContextRenderer wideCard(InnertubeEndpoint.Video video,
            String authorAvatar, long now, String separator, boolean withAvatar, boolean fullBleed) {
        StringBuilder byline = new StringBuilder();
        if (!video.channel.isEmpty()) byline.append(video.channel);
        long views = parseCount(video.views);
        if (views > 0) {
            if (byline.length() > 0) byline.append(separator);
            byline.append(shortCount(views, "views"));
        }
        String age = ageOf(video, now);
        if (!age.isEmpty()) {
            if (byline.length() > 0) byline.append(separator);
            byline.append(age);
        }
        VideoListProto.VideoWithContextRenderer card = new VideoListProto.VideoWithContextRenderer()
                .setVideoId(video.id)
                .setTitle(browseRuns(video.title))
                .setByline(browseRuns(byline.toString()))
                // Prefer the exact thumbnail URL carried by YouTube's Home response. The
                // generated maxresdefault URL is only a fallback: not every video has one, and
                // replacing the source thumbnail can show a 404 or the wrong crop in 15.33.34.
                .setThumbnail(feedThumbnails(video))
                .setNavData(new VideoListProto.NavigationData().setNavProperties(
                        new VideoListProto.NavigationData.NavData().setNavId(video.id)));
        if (withAvatar) {
            VideoListProto.VideoWithContextRenderer.ChannelAvatar.Avatar avatar =
                    new VideoListProto.VideoWithContextRenderer.ChannelAvatar.Avatar()
                            .setThumbnail(browseThumbnails(avatarOrDefault(
                                    video.channelAvatar.isEmpty() ? authorAvatar : video.channelAvatar),
                                    88, 88));
            if (!video.channelId.isEmpty()) {
                avatar.setNavigation(browseNavigation(video.channelId, null, "/channel/" + video.channelId));
            }
            card.setAvatar(new VideoListProto.VideoWithContextRenderer.ChannelAvatar().addImage(avatar));
        }
        String length = lengthText(video.duration);
        if (!length.isEmpty()) {
            card.setDuration(browseRuns(length));
            card.addOverlay(new VideoListProto.VideoWithContextRenderer.Overlays().addTime(
                    new VideoListProto.VideoWithContextRenderer.Overlays.TimeStatus()
                            .addText(browseRuns(length))));
        }
        // 16.x/17.x edge-to-edge Home cards. Read from the 16.40.36 client (dex): the card binder
        // (Lngd.oD) reads videoWithContextRenderer field 26 (Lawih, hasbit 0x2000000), whose field 1
        // is a style enum. Value 5 selects layout video_with_context_full_bleed_isolated (no 16dp
        // margin/padding around the thumbnail); 6 = compact row, 7 = compact row, 9 = half bleed,
        // anything else or absent = the inset video_with_context layout. Home/feed cards and the watch
        // page's Up next/related cards ask for it, and so do search results. (The earlier fields 20
        // and 22 were guesses: field 20 is the title-like text message there, 22 does not exist.)
        // 15.33.34 has the same selector (Lnid.b reads Lbhtm field 26 hasbit 0x2000000, Lbhtp.a maps
        // raw 5 -> 6 -> -1 = 5 -> marker Lnhu = video_with_context_full_bleed_isolated), so 15.33+ asks too.
        if (fullBleed && AppVersion.current().atLeast(15, 33)) {
            card.addRawField(26, new byte[] {0x08, 0x05});
        }
        // Attach the 3-dot overflow menu (field 11 on videoWithContextRenderer)
        if (video.id != null && !video.id.isEmpty()) {
            // The menu wrapper (Lbcff {66439850: menuRenderer}) is field 11 on 16.x but field 9 of the
            // 15.33.34 card (Lbhtm has no field 11; Lnid.b binds Lbhtm.m, the 3-dot contextual_menu_anchor).
            card.addRawField(AppVersion.current().hasModernLayoutFamily() ? 11 : 9,
                    videoMenu(video));
        }
        return card;
    }

    /** The source Home thumbnail first, followed by known YouTube fallback sizes. */
    private static VideoListProto.Thumbnails feedThumbnails(InnertubeEndpoint.Video video) {
        VideoListProto.Thumbnails thumbnails = new VideoListProto.Thumbnails();
        String source = video.thumbnail == null ? "" : video.thumbnail.trim();
        if (!source.isEmpty()) {
            thumbnails.addThumb(new VideoListProto.Thumbnails.Thumbnail()
                    .setUrl(source).setWidth(1280).setHeight(720));
        }
        String maxres = maxresThumbnail(video.id);
        if (!maxres.equals(source)) {
            thumbnails.addThumb(new VideoListProto.Thumbnails.Thumbnail()
                    .setUrl(maxres).setWidth(1280).setHeight(720));
        }
        String high = hqThumbnail(video.id);
        if (!high.equals(source) && !high.equals(maxres)) {
            thumbnails.addThumb(new VideoListProto.Thumbnails.Thumbnail()
                    .setUrl(high).setWidth(480).setHeight(360));
        }
        return thumbnails;
    }

    /** One item section per video, as on the reference server's home and trending tabs. */
    private static VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
            .ContentEntry.ContentData.ContentActualData videoSections(List<InnertubeEndpoint.Video> videos,
                                                                       long now) {
        return videoSections(videos, now, false, NO_AVATARS);
    }

    private static final java.util.Map<String, String> NO_AVATARS =
            java.util.Collections.unmodifiableMap(new java.util.HashMap<String, String>());

    private static VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
            .ContentEntry.ContentData.ContentActualData videoSections(List<InnertubeEndpoint.Video> videos,
                                                                      long now, boolean feedCards,
                                                                      java.util.Map<String, String> avatars) {
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData content = tabContent();
        if (feedCards) {
            for (InnertubeEndpoint.Video video : videos) {
                VideoListProto.ItemSectionRenderer section = new VideoListProto.ItemSectionRenderer();
                VideoListProto.ItemSectionRenderer.IcsContents item =
                        new VideoListProto.ItemSectionRenderer.IcsContents();
                item.addFeedVideo(browseFeedVideo(video, avatars.get(video.channelId), now));
                section.addIcsContent(item);
                // Suppress the grey bottom divider line between Home feed cards on 16.x/17.x
                if (AppVersion.current().hasModernLayoutFamily()) {
                    com.viitube.proxy.proto.ProtoWriter sep = new com.viitube.proxy.proto.ProtoWriter();
                    sep.writeBool(1, false);
                    section.addRawField(6, sep.toByteArray());
                }
                content.addSection(section);
            }
        } else {
            for (InnertubeEndpoint.Video video : videos) {
                VideoListProto.ItemSectionRenderer.IcsContents item =
                        new VideoListProto.ItemSectionRenderer.IcsContents();
                item.addVideo(browseVideo(video, null, now));
                content.addSection(new VideoListProto.ItemSectionRenderer().addIcsContent(item));
            }
        }
        return content;
    }

    private static final int REEL_SHELF_RENDERER = 187049775;
    private static final int REEL_ITEM_RENDERER = 158884182;
    private static final int ICON_SHORTS_RED = 773;      // ic_youtube_shorts_24
    private static final int REEL_STYLE_SHORTS_VIDEO = 9; // wire value; 11 is the full-width channel card
    private static final int SHORTS_SHELF_SIZE = 10;
    private static final float SHORTS_WIDTH_PORTRAIT = 0.41f;
    private static final float SHORTS_WIDTH_LANDSCAPE = 0.23f;
    private static final float SHORTS_ASPECT = 9f / 16f;

    /** 16.01+ with the setting on (default). */
    static boolean shortsShelfEnabled() {
        Config config = Config.peek();
        // A date before Shorts existed: there are none to fetch.
        if (DateFilter.active() && DateFilter.cutoff() < 1600000000000L) return false;
        return AppVersion.current().hasShortsPivot()
                && (config == null || config.getBool("shorts_shelf", true));
    }

    /** The token for Home's next page, set around a call to home() while the date filter is on. */
    static final ThreadLocal<String> HOME_NEXT = new ThreadLocal<String>();

    /** More of Home: cards as on the first page, and the token for the page after. */
    static byte[] homeContinuation(List<InnertubeEndpoint.Video> videos, boolean feedCards,
                                   java.util.Map<String, String> avatars, long now, String token) {
        return new VideoListProto.Root().setContinuation(new VideoListProto.Root.ContinuationContents()
                .addSectionListContinuation(sectionList(videoSections(videos, now, feedCards, avatars),
                        token))).toByteArray();
    }

    /** The Home feed: the first video, the Shorts shelf, then the rest. */
    private static VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
            .ContentEntry.ContentData.ContentActualData withShortsShelf(
            VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                    .ContentEntry.ContentData.ContentActualData first,
            VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                    .ContentEntry.ContentData.ContentActualData rest) {
        String chip = ACTIVE_CHIP.get();
        if (shortsShelfEnabled() && (chip == null || chip.isEmpty())) {
            byte[] shelf = shortsShelf(InnertubeEndpoint.recentShorts(Config.peek()));
            if (shelf != null) {
                first.addSection(new VideoListProto.ItemSectionRenderer()
                        .addRawField(1, rawField(REEL_SHELF_RENDERER, shelf)));
            }
        }
        for (int i = 0; i < rest.getSectionCount(); i++) first.addSection(rest.getSection(i));
        return first;
    }

    /** reelShelfRenderer: 1 title, 3 items, 8 icon, 9 "beta"; null without Shorts. */
    static byte[] shortsShelf(List<InnertubeEndpoint.Video> videos) {
        if (videos.isEmpty()) return null;
        ProtoWriter shelf = new ProtoWriter();
        shelf.writeBytes(1, reelText("Shorts"));
        for (int i = 0; i < videos.size() && i < SHORTS_SHELF_SIZE; i++) {
            InnertubeEndpoint.Video video = videos.get(i);
            ProtoWriter item = new ProtoWriter();
            item.writeBytes(2, reelText(video.title));
            ProtoWriter thumbnail = new ProtoWriter();
            thumbnail.writeBytes(1, YoutubeiEndpoint.thumbnail(hqThumbnail(video.id), 480, 360));
            item.writeBytes(4, thumbnail.toByteArray());
            long views = parseCount(video.views);
            // Field 3 is the line under the title, inside the card (20 is the corner tag).
            if (views > 0) item.writeBytes(3, reelText(shortCount(views, "views")));
            ProtoWriter reel = new ProtoWriter();
            reel.writeString(1, video.id);
            reel.writeInt32(12, 2);
            reel.writeString(13, "reel:" + video.id);
            item.writeBytes(8, rawField(139608561, reel.toByteArray()));
            item.writeBytes(9, videoMenu(video));
            item.writeInt32(14, REEL_STYLE_SHORTS_VIDEO);
            shelf.writeBytes(3, rawField(REEL_ITEM_RENDERER, item.toByteArray()));
        }
        ProtoWriter icon = new ProtoWriter();
        icon.writeInt32(1, ICON_SHORTS_RED);
        shelf.writeBytes(8, icon.toByteArray());
        shelf.writeBytes(9, reelText("beta"));
        // Field 7, card size: 1 and 2 are the width as a share of the screen (portrait,
        // landscape), 3 is width/height. Without it the app uses 0.26 and 0.6.
        ProtoWriter size = new ProtoWriter();
        size.writeFixed32(1, Float.floatToIntBits(SHORTS_WIDTH_PORTRAIT));
        size.writeFixed32(2, Float.floatToIntBits(SHORTS_WIDTH_LANDSCAPE));
        size.writeFixed32(3, Float.floatToIntBits(SHORTS_ASPECT));
        shelf.writeBytes(7, size.toByteArray());
        return shelf.toByteArray();
    }

    private static byte[] finishBrowse(VideoListProto.Root root,
                                       VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer tabs,
                                       VideoListProto.Root.HeaderRender header) {
        root.addContents(new VideoListProto.Root.ResponseBody().addBrowseData(tabs));
        if (header != null) root.addHeader(header);
        return root.toByteArray();
    }

    private static VideoListProto.Root.HeaderRender textHeader(String text) {
        return new VideoListProto.Root.HeaderRender().addContent(
                new VideoListProto.Root.HeaderRender.HeaderContent().addText(browseRuns(text)));
    }

    /**
     * FEwhat_to_watch. Apps from version 12 get a single Home tab, because they navigate with
     * the bottom bar of the guide response and leave out the tab strip when a browse answer has
     * one tab; version 11 shows tabs (Home, Trending, Account) above the feed, and older ones
     * get Home and Music tabs under a "What to watch" header.
     */
    static byte[] home(int clientMajorVersion, List<InnertubeEndpoint.Video> home,
                       List<InnertubeEndpoint.Video> second, long now,
                       java.util.Map<String, String> avatars) {
        return home(clientMajorVersion, home, second, now, avatars, null, null);
    }

    static byte[] home(int clientMajorVersion, List<InnertubeEndpoint.Video> home,
                       List<InnertubeEndpoint.Video> second, long now,
                       java.util.Map<String, String> avatars, List<InnertubeEndpoint.Video> subs) {
        return home(clientMajorVersion, home, second, now, avatars, subs, null);
    }

    /** 11.01 tab IconType numbers, from the client's icon table (cmc): 65 home, 66 subscriptions, 67 trending, 68 library, 69 account. */
    private static final int ICON_V11_TAB_SUBSCRIPTIONS = 66;

    /** Content of the v11 Subscriptions tab: the account's feed, or the signed-out/empty links. */
    private static VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
            .ContentEntry.ContentData.ContentActualData v11SubscriptionsContent(
            List<InnertubeEndpoint.Video> subs, long now) {
        List<InnertubeEndpoint.Video> videos = (subs != null && !subs.isEmpty()) ? subs : new java.util.ArrayList<InnertubeEndpoint.Video>();
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData content = videoSections(videos, now);
        if (content.getSectionCount() > 0) {
            String label = tr("Videos only");
            content.getSection(0).setHeader(new com.viitube.proxy.proto.SortMenuProto(label,
                    new String[]{label},
                    new com.viitube.proxy.proto.ProtoMessage[]{browseNavigation("FEsubscriptions", null, null)},
                    0).withoutIcon().header(label));
        }
        return content;
    }

    /** As above; {@code subs} is the account's Subscriptions feed for the v11 Subscriptions tab (null when signed out). */
    static byte[] home(int clientMajorVersion, List<InnertubeEndpoint.Video> home,
                       List<InnertubeEndpoint.Video> second, long now,
                       java.util.Map<String, String> avatars, List<InnertubeEndpoint.Video> subs,
                       List<String[]> channelBar) {
        return home(clientMajorVersion, home, second, now, avatars, subs, channelBar, null);
    }

    /**
     * {@code selectedTab}: v11 only. The browse id of the tab that is shown first (FEtrending,
     * FEsubscriptions, FEaccount) when the client re-requests that id (Back); null = Home.
     */
    static byte[] home(int clientMajorVersion, List<InnertubeEndpoint.Video> home,
                       List<InnertubeEndpoint.Video> second, long now,
                       java.util.Map<String, String> avatars, List<InnertubeEndpoint.Video> subs,
                       List<String[]> channelBar, String selectedTab) {
        boolean v11Tabs = clientMajorVersion >= 11;
        VideoListProto.Root root = browseRoot();
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer tabs =
                new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer();
        if (clientMajorVersion == 1) {
            VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                    .ContentEntry.ContentData.ContentActualData content = tabContent();
            List<InnertubeEndpoint.Video> mixes = second.isEmpty() ? home : second;
            if (!mixes.isEmpty()) content.addShelf(tvMixesShelf(mixes));
            if (!home.isEmpty()) content.addShelf(tvVideoShelf("Recommended", home, now));
            tabs.addTab(tab("FEwhat_to_watch", "Home", true, 0, content));
            return finishBrowse(root, tabs, null);
        }
        if (clientMajorVersion >= PIVOT_BAR_VERSION) {
            boolean feedCards = AppVersion.current().hasWideVideoCards();
            VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs homeTab =
                    tab("FEwhat_to_watch", "Home", true, 0,
                            withShortsShelf(videoSections(home.subList(0, Math.min(1, home.size())),
                                    now, feedCards, avatars),
                                    videoSections(home.subList(Math.min(1, home.size()), home.size()),
                                            now, feedCards, avatars)), HOME_NEXT.get());
            if (AppVersion.current().atLeast(15, 33)) {
                addChipRow(homeTab, homeChipCloud());
            }
            tabs.addTab(homeTab);
            return finishBrowse(root, tabs, null);
        }
        tabs.addTab(tab("FEwhat_to_watch", "Home", selectedTab == null || !v11Tabs, v11Tabs ? 65 : 0,
                videoSections(home, now), HOME_NEXT.get()));
        if (!v11Tabs) {
            tabs.addTab(tab("FEmusic", "Music", false, 0, videoSections(second, now)));
            return finishBrowse(root, tabs, textHeader("What to watch"));
        }
        tabs.addTab(tab("FEtrending", "Trending", "FEtrending".equals(selectedTab), 67, videoSections(second, now)));

        com.viitube.proxy.proto.ChannelBarProto subsBar = null;
        if (channelBar != null && !channelBar.isEmpty()) {
            List<com.viitube.proxy.proto.ChannelBarProto.Channel> channels =
                    new java.util.ArrayList<com.viitube.proxy.proto.ChannelBarProto.Channel>();
            for (String[] channel : channelBar) {
                channels.add(new com.viitube.proxy.proto.ChannelBarProto.Channel(
                        channel[0], channel[1], avatarOrDefault(channel[2])));
            }
            subsBar = new com.viitube.proxy.proto.ChannelBarProto(channels)
                    .withTitles()
                    .withPinnedButton(tr("All"), ALL_CHANNELS);
        }
        List<InnertubeEndpoint.Video> subVideos = (subs != null && !subs.isEmpty()) ? subs : home;
        tabs.addTab(tab("FEsubscriptions", "Subscriptions", "FEsubscriptions".equals(selectedTab), ICON_V11_TAB_SUBSCRIPTIONS,
                v11SubscriptionsContent(subVideos, now), subsBar, null));
        tabs.addTab(v11AccountTab("FEaccount".equals(selectedTab)));
        return finishBrowse(root, tabs, textHeader("YouTube"));
    }

    private static final int ICON_FAB_VIDEOCAM = 141;       // quantum_ic_videocam_white_24 (11.01 InnerTubeIcons)
    private static final int HEADER_FAB_RENDERER = 95228729;  // ActiveAccountHeaderFabSupportedRenderers.headerFabRenderer

    /**
     * The 11.01 account header (ActiveAccountHeaderRenderer: 1 name, 2 photo, 3 channelArt = banner,
     * 4 settingsEndpoint, 5 channelEndpoint, 6 fab {95228729: HeaderFabRenderer {1 icon, 2 endpoint,
     * 4 accessibility}}, 7 unlimitedStatus). HeaderFabRenderer in 11.01: 1 icon, 2 serviceEndpoint, 3 navigationEndpoint, 4 accessibility. Read from the client's nano class. Without banner art
     * the client draws its default channel art. Returned wrapped as TabHeaderSupportedRenderers /
     * root header content (field 77195710).
     */
    static byte[] v11AccountHeader() {
        String name = YouTubeAuth.accountName();
        String email = YouTubeAuth.storedEmail();
        if (email.isEmpty()) email = YouTubeAuth.accountEmail();
        String picture = YouTubeAuth.accountPhoto();
        com.viitube.proxy.proto.ProtoWriter header = new com.viitube.proxy.proto.ProtoWriter();
        header.writeBytes(1, YoutubeiEndpoint.formattedString(name.isEmpty() ? email : name));
        if (!picture.isEmpty()) {
            com.viitube.proxy.proto.ProtoWriter photo = new com.viitube.proxy.proto.ProtoWriter();
            photo.writeBytes(1, YoutubeiEndpoint.thumbnail(largeAvatar(picture), 240, 240));
            header.writeBytes(2, photo.toByteArray());
        }
        String own = YouTubeAuth.ownChannel();
        if (!own.isEmpty()) {
            try {
                ChannelEndpoint.ChannelInfo info = ChannelEndpoint.fetchChannelInfo(own, Config.peek());
                if (info != null && !info.banner.isEmpty()) {
                    com.viitube.proxy.proto.ProtoWriter art = new com.viitube.proxy.proto.ProtoWriter();
                    art.writeBytes(1, YoutubeiEndpoint.thumbnail(info.banner, 1060, 175));
                    header.writeBytes(3, art.toByteArray());
                }
            } catch (Exception e) {
                android.util.Log.w("YoutubeiResponses", "account banner: " + e);
            }
            header.writeBytes(5, browseNavigation(own, null, null).toByteArray());
        }
        // Red camera button: HeaderFabRenderer {1 icon, 2 navigationEndpoint, 4 accessibility}.
        com.viitube.proxy.proto.ProtoWriter fab = new com.viitube.proxy.proto.ProtoWriter();
        fab.writeBytes(1, iconBytes(ICON_FAB_VIDEOCAM));
        // 11.01 HeaderFabRenderer (read from its computeSerializedSize): 2 = serviceEndpoint, 3 = navigationEndpoint.
        // The upload endpoint is a navigation endpoint; in field 2 the client says "Unknown ServiceData encountered".
        fab.writeBytes(3, YoutubeiEndpoint.uploadFabEndpoint());
        fab.writeBytes(4, stringField(1, tr("Upload")));
        header.writeBytes(6, rawField(HEADER_FAB_RENDERER, fab.toByteArray()));
        return YoutubeiEndpoint.bytesField(YoutubeiEndpoint.ACTIVE_ACCOUNT_HEADER, header.toByteArray());
    }

    /** The Account tab of the 11.x bottom bar (inline content; extra sections are added as parts like the Library does). */
    private static VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs v11AccountTab(boolean selected) {
        if (!YouTubeAuth.signedIn()) {
            VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData content = tabContent();
            VideoListProto.ItemSectionRenderer section = new VideoListProto.ItemSectionRenderer();
            section.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                    browseLinkEndpoint(tr("Sign in"), ICON_TAB_ACCOUNT,
                            YoutubeiEndpoint.bytesField(YoutubeiEndpoint.SIGN_IN_ENDPOINT, new byte[0]))));
            content.addSection(section);
            return tab("FEaccount", "Account", selected, 69, content);
        }
        return attachParts(null, "FEaccount", "Account", selected, 69, v11AccountParts(false));
    }

    /** One tab whose first part is its content and whose other parts follow as separate sections (as library() does). */
    private static VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs attachParts(
            VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs unused, String identifier, String title, boolean selected, int icon,
            List<VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData> parts) {
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs tab = tab(identifier, title, selected, icon, parts.get(0));
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer.ContentEntry.ContentData data =
                tab.getTabRender(0).getContentsEntry(0).getContentArray(0);
        for (int i = 1; i < parts.size(); i++) data.addC(parts.get(i));
        // TabRenderer.header (field 7, TabHeaderSupportedRenderers): the account's banner/avatar/name/fab.
        if ("FEaccount".equals(identifier)) tab.getTabRender(0).addRawField(7, v11AccountHeader());
        return tab;
    }

    private static VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData onePart(VideoListProto.ItemSectionRenderer section) {
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData part = tabContent();
        part.addSection(section);
        return part;
    }

    /**
     * The 2016-style Account page (reference screenshot): History, My videos, Watch Later |
     * "Library (A-Z)" sort header with Liked videos | Get YouTube Red. 11.x only. IconTypes are the
     * 11.01 client's InnerTubeIcons table: 2 watch history, 10 uploads, 3 watch later, 16 likes,
     * 117 ic_video_youtube_grey (4 is "purchases" = a tag, 34 has no drawable). Each section is its
     * own part: several sections in one content collapse into one list.
     */
    private static List<VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData> v11AccountParts(boolean withAccountActions) {
        List<VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData> parts = new java.util.ArrayList<VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData>();
        VideoListProto.ItemSectionRenderer s1 = new VideoListProto.ItemSectionRenderer();
        s1.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                browseLink(tr("History"), 2, "FEhistory")));
        s1.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                browseLink(tr("My videos"), 10, "FEmy_videos")));
        s1.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                browseLink(isPolish() ? tr("Watch later") : "Watch Later", ICON_WATCH_LATER, "VLWL")));
        parts.add(onePart(s1));

        // "Library (A-Z)" with the drop-down arrow (the client draws only the heading + arrow), then Liked videos.
        VideoListProto.ItemSectionRenderer s2 = new VideoListProto.ItemSectionRenderer();
        String az = tr("A-Z");
        com.viitube.proxy.proto.ProtoMessage[] sortEndpoints = new com.viitube.proxy.proto.ProtoMessage[] {
                browseNavigation("FEaccount", null, null)};
        s2.setHeader(new com.viitube.proxy.proto.SortMenuProto(az,
                new String[] {az}, sortEndpoints, 0).withoutIcon().header(tr("Library") + " (" + az + ")"));
        s2.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                browseLink(tr("Liked videos"), ICON_LIKES_PLAYLIST, "VLLL")));
        // The account's own and saved playlists (FEplaylist_aggregation, cached by accountPlaylists),
        // A-Z under Liked videos; Watch later and Liked videos already have their rows.
        List<String[]> others = new java.util.ArrayList<String[]>();
        try {
            for (String[] playlist : InnertubeEndpoint.accountPlaylists(Config.peek())) {
                if (playlist[0].equals("WL") || playlist[0].equals("LL")) continue;
                others.add(playlist);
            }
        } catch (Exception e) {
            android.util.Log.w("YoutubeiResponses", "account playlists: " + e);
        }
        java.util.Collections.sort(others, new TitleOrder());
        for (String[] playlist : others) s2.addIcsContent(libraryRow(playlist, playlist[1], 0));
        parts.add(onePart(s2));

        VideoListProto.ItemSectionRenderer s3 = new VideoListProto.ItemSectionRenderer();
        s3.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                browseLinkEndpoint(tr("Get YouTube Red"), 117,
                        YoutubeiEndpoint.urlEndpoint("https://www.youtube.com/red"))));
        parts.add(onePart(s3));

        if (withAccountActions) {
            VideoListProto.ItemSectionRenderer s4 = new VideoListProto.ItemSectionRenderer();
            s4.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                    browseLinkEndpoint(tr("Switch account"), YoutubeiEndpoint.ICON_SWITCH_ACCOUNT,
                            YoutubeiEndpoint.bytesField(YoutubeiEndpoint.SIGN_IN_ENDPOINT, new byte[0]))));
            s4.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                    browseLinkEndpoint(tr("Sign out"), YoutubeiEndpoint.ICON_EXIT,
                            YoutubeiEndpoint.bytesField(YoutubeiEndpoint.SIGN_OUT_ENDPOINT, new byte[0]))));
            s4.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                    browseLinkEndpoint(tr("Settings"), YoutubeiEndpoint.ICON_SETTINGS,
                            YoutubeiEndpoint.bytesField(YoutubeiEndpoint.SETTINGS_ENDPOINT, new byte[0]))));
            parts.add(onePart(s4));
        }
        return parts;
    }

    private static VideoListProto.AccountTabLink browseLink(String text, int icon, String browseId) {
        VideoListProto.AccountTabLink link = new VideoListProto.AccountTabLink()
                .setIconData(new VideoListProto.AccountTabLink.Icon().setIconType(icon))
                .addText(browseRuns(text));
        if (browseId != null) link.setNavigation(browseNavigation(browseId, null, null));
        return link;
    }

    private static VideoListProto.AccountTabLink browseLinkEndpoint(String text, int icon, byte[] endpoint) {
        VideoListProto.AccountTabLink link = new VideoListProto.AccountTabLink()
                .setIconData(new VideoListProto.AccountTabLink.Icon().setIconType(icon))
                .addText(browseRuns(text));
        if (endpoint != null) link.setRawNavigation(endpoint);
        return link;
    }

    /** One tab of link rows, as the Library and Account pages of the bottom bar are built. */
    private static byte[] linkPage(String identifier, String title,
                                   List<VideoListProto.AccountTabLink> links) {
        return linkPage(identifier, title, links, true);
    }

    private static byte[] linkPage(String identifier, String title,
                                   List<VideoListProto.AccountTabLink> links, boolean pageHeader) {
        VideoListProto.ItemSectionRenderer section = new VideoListProto.ItemSectionRenderer();
        for (VideoListProto.AccountTabLink link : links) {
            section.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(link));
        }
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData content = tabContent();
        content.addSection(section);
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer tabs =
                new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer()
                        .addTab(tab(identifier, title, true, 0, content));
        return finishBrowse(browseRoot(), tabs, pageHeader ? textHeader(title) : null);
    }

    // Icons of the Library rows (IconType numbers from the app's icon table, gsu).
    /** The blue "+" thumbnail; the 15.33 client tints its native ADD_SMALL icon grey and renders it at 18dp. */
    private static final String ADD_ICON_URL = "http://127.0.0.1:8080/proxy/icon/add.png";
    private static final int ICON_WATCH_LATER = 3;
    private static final int ICON_LIKES_PLAYLIST = 16;
    /** NavigationEndpoint field of createPlaylistServiceEndpoint (acmx): opens the app's dialog. */
    private static final int CREATE_PLAYLIST_ENDPOINT = 85650004;
    /** offlineEndpoint: opens the app's own Downloads screen (nothing is served by the proxy). */
    private static final int OFFLINE_ENDPOINT = 51958981;
    /** downloadsPageEndpoint: the Downloads screen link the 15.33.34 client builds itself. */
    private static final int DOWNLOADS_PAGE_ENDPOINT = 167315449;

    // The Library rows are compactLinkRenderers (acgl: icon 1, thumbnail 2, title 3, endpoint 4,
    // subtitle 13).

    /** FormattedString addp {runs = 1 {text = 1, textColor = 8 (ARGB)}}. */
    private static byte[] coloredText(String text, int argb) {
        com.viitube.proxy.proto.ProtoWriter run = new com.viitube.proxy.proto.ProtoWriter();  // afmq
        run.writeString(1, text);
        run.writeUInt32(8, argb);
        com.viitube.proxy.proto.ProtoWriter string = new com.viitube.proxy.proto.ProtoWriter();
        string.writeBytes(1, run.toByteArray());
        return string.toByteArray();
    }

    /**
     * 16.02+: the Library's row icons are black outline drawables that the client greys only when
     * the row says so (compactLinkRenderer field 17); without it they flip to plain black.
     */
    private static VideoListProto.AccountTabLink tintIcon(VideoListProto.AccountTabLink link) {
        // compactLinkRenderer field 17. Without it the app can draw its outline icons raw (black),
        // so it is sent on every version rather than only 16.01+.
        link.setTintIcon(true);
        return link;
    }

    /** One Library row: {id, title, count, thumbnail}, with an icon or else the thumbnail. */
    private static VideoListProto.ItemSectionRenderer.IcsContents libraryRow(String[] playlist,
                                                                           String title, int icon) {
        if (icon == 0 && AppVersion.current().atLeast(13, 0)) {
            // Ported from Improved-Release_4: compactListItemRenderer (title 1, subtitle 2,
            // avatar 3, navigation 4), a two-line row with a square cropped thumbnail.
            com.viitube.proxy.proto.ProtoWriter image = new com.viitube.proxy.proto.ProtoWriter();
            String url = playlist[3].isEmpty() ? DEFAULT_PLAYLIST_THUMB : playlist[3];
            image.writeBytes(72426385, rawField(1, browseThumbnails(url, 120, 90).toByteArray()));
            com.viitube.proxy.proto.ProtoWriter row = new com.viitube.proxy.proto.ProtoWriter();
            row.writeMessage(1, browseRuns(title));
            row.writeMessage(2, browseRuns(videoCount(playlist[2])));
            row.writeBytes(3, image.toByteArray());
            row.writeMessage(4, browseNavigation("VL" + playlist[0], null, null));
            return new VideoListProto.ItemSectionRenderer.IcsContents().setCompactList(row.toByteArray());
        }
        VideoListProto.AccountTabLink link = new VideoListProto.AccountTabLink()
                .addText(browseRuns(title))
                .setSubtitle(browseRuns(videoCount(playlist[2])))
                .setNavigation(browseNavigation("VL" + playlist[0], null, null));
        if (icon != 0) {
            link.setIconData(new VideoListProto.AccountTabLink.Icon().setIconType(icon));
            tintIcon(link);
        } else {
            link.setImage(browseThumbnails(playlist[3].isEmpty() ? DEFAULT_PLAYLIST_THUMB : playlist[3],
                    120, 90));
        }
        return new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(link);
    }

    private static final String DEFAULT_PLAYLIST_THUMB = "https://i.ytimg.com/img/no_thumbnail.jpg";

    /** "12 videos", "No videos"; Polish with its plural forms. */
    static String videoCount(String count) {
        String digits = count.replaceAll("[^0-9]", "");
        if (digits.isEmpty() || digits.equals("0")) return isPolish() ? "Brak filmów" : "No videos";
        long n;
        try {
            n = Long.parseLong(digits);
        } catch (NumberFormatException e) {
            return count;
        }
        String number = String.format(Locale.US, "%,d", n);
        if (!isPolish()) return number + (n == 1 ? " video" : " videos");
        number = number.replace(',', ' ');
        if (n == 1) return "1 film";
        long tens = n % 100;
        long ones = n % 10;
        if (ones >= 2 && ones <= 4 && (tens < 12 || tens > 14)) return number + " filmy";
        return number + " filmów";
    }

    /**
     * FElibrary for the signed-in account, as 12.x drew it: one "Playlists" section with "New
     * playlist" (blue, the app's own create dialog), Watch later and Liked videos with their
     * icons, then the account's playlists as compact rows (thumbnail, title, count).
     */
    static byte[] library(List<String[]> playlists, List<InnertubeEndpoint.Video> recent) {
        // 14.x keeps its Recent shelf even when the account has no playlists.
        if (playlists.isEmpty() && (recent.isEmpty() || !AppVersion.current().atLeast(14, 0))) {
            return library();
        }
        String[] watchLater = null;
        String[] liked = null;
        for (String[] playlist : playlists) {
            if (playlist[0].equals("WL")) watchLater = playlist;
            else if (playlist[0].equals("LL")) liked = playlist;
        }
        VideoListProto.ItemSectionRenderer section = new VideoListProto.ItemSectionRenderer();
        section.setHeader(new com.viitube.proxy.proto.SortMenuProto.TitleHeader(tr("Playlists")));
        com.viitube.proxy.proto.ProtoWriter create = new com.viitube.proxy.proto.ProtoWriter(); // acdz
        create.writeBytes(CREATE_PLAYLIST_ENDPOINT, new byte[0]);
        section.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                new VideoListProto.AccountTabLink()
                        .setImage(browseThumbnails(ADD_ICON_URL, 96, 96))
                        .setRawTitle(coloredText(tr("New playlist"), IconEndpoint.BLUE))
                        .setRawNavigation(create.toByteArray())));
        if (watchLater != null) section.addIcsContent(libraryRow(watchLater, tr("Watch later"), ICON_WATCH_LATER));
        if (liked != null) section.addIcsContent(libraryRow(liked, tr("Liked videos"), ICON_LIKES_PLAYLIST));
        for (String[] playlist : playlists) {
            if (playlist == watchLater || playlist == liked) continue;
            section.addIcsContent(libraryRow(playlist, playlist[1], 0));
        }
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData content = tabContent();
        content.addSection(section);
        // Recent, a sideways carousel, above the playlists.
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs tab =
                tab("FElibrary", tr("Library"), true, 0, recent.isEmpty()
                        ? content : AppVersion.current().isV13ToV1519()
                        ? recentSection(recent, System.currentTimeMillis())
                        : recentShelf(recent, System.currentTimeMillis(), true));
        if (!recent.isEmpty()) tab.getTabRender(0).getContentsEntry(0).getContentArray(0).addC(content);
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer tabs =
                new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer().addTab(tab);
        return finishBrowse(browseRoot(), tabs, textHeader(tr("Library")));
    }

    // ------------------------------------------------------------------ 15.33 Library

    /** Browse params of the Library's Playlists sort menu ("Recently added" is the default). */
    static final String LIBRARY_SORT_ADDED = "vtplib:added";
    static final String LIBRARY_SORT_AZ = "vtplib:az";
    /** The proxy's own pictures (IconEndpoint, WatchedThumbEndpoint), as the app loads them. */
    private static final String PROXY_BASE = "http://127.0.0.1:8080/proxy/";
    /** What the Purchases row opens: the same page as the account menu's "Paid memberships". */
    private static final String PURCHASES_URL = "https://www.youtube.com/paid_memberships";
    /** NavigationEndpoint field of urlEndpoint (abzm {url = 1}): opens the address in the browser. */
    private static final int URL_ENDPOINT = 49679253;

    /** Orders playlists by title, ignoring case. A named class: the project's D8 dislikes anonymous ones. */
    private static final class TitleOrder implements java.util.Comparator<String[]> {
        @Override
        public int compare(String[] a, String[] b) {
            return a[1].compareToIgnoreCase(b[1]);
        }
    }

    /** "1 unwatched video", "12 unwatched videos"; Polish with its plural forms. */
    static String unwatchedCount(String count) {
        String digits = count.replaceAll("[^0-9]", "");
        long n;
        try {
            n = digits.isEmpty() ? 0 : Long.parseLong(digits);
        } catch (NumberFormatException e) {
            return "";
        }
        String number = String.format(Locale.US, "%,d", n);
        if (!isPolish()) {
            if (n == 0) return "No unwatched videos";
            return number + (n == 1 ? " unwatched video" : " unwatched videos");
        }
        number = number.replace(',', ' ');
        if (n == 0) return "Brak nieobejrzanych filmów";
        if (n == 1) return "1 nieobejrzany film";
        long tens = n % 100;
        long ones = n % 10;
        if (ones >= 2 && ones <= 4 && (tens < 12 || tens > 14)) return number + " nieobejrzane filmy";
        return number + " nieobejrzanych filmów";
    }

    private static VideoListProto.ItemSectionRenderer.IcsContents iconRow(
            String title, int iconType, VideoListProto.BrowseNavigation navigation) {
        return iconRow(title, iconType, navigation, null);
    }

    private static VideoListProto.ItemSectionRenderer.IcsContents iconRow(
            String title, int iconType, VideoListProto.BrowseNavigation navigation, byte[] rawNavigation) {
        VideoListProto.AccountTabLink link = new VideoListProto.AccountTabLink()
                .setIconData(new VideoListProto.AccountTabLink.Icon().setIconType(iconType))
                .addText(browseRuns(title));
        tintIcon(link);
        if (navigation != null) link.setNavigation(navigation);
        else if (rawNavigation != null) link.setRawNavigation(rawNavigation);
        return new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(link);
    }

    /** One of the Library's link rows with a picture the proxy draws (IconEndpoint). */
    private static VideoListProto.ItemSectionRenderer.IcsContents pictureRow(
            String title, String icon, VideoListProto.BrowseNavigation navigation, byte[] rawNavigation) {
        VideoListProto.AccountTabLink link = new VideoListProto.AccountTabLink()
                .setImage(browseThumbnails(PROXY_BASE + "icon/" + icon, 96, 96))
                .addText(browseRuns(title));
        if (navigation != null) link.setNavigation(navigation);
        else if (rawNavigation != null) link.setRawNavigation(rawNavigation);
        return new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(link);
    }

    /** How many watched videos the Library's Recent shelf lists (History opens the rest). */
    static final int RECENT_SHELF_SIZE = 10;

    /**
     * The Recent shelf: the latest watched videos as a sideways carousel of vertical cards
     * (thumbnail above the title, duration on the thumbnail, red progress bar), horizontalListRenderer.
     */
    private static VideoListProto.ShelfRenderer.Contents.ShelfContents recentCards(
            List<InnertubeEndpoint.Video> recent, long now) {
        VideoListProto.ShelfRenderer.Contents.ShelfContents cards =
                new VideoListProto.ShelfRenderer.Contents.ShelfContents();
        int shown = 0;
        // Compact cards are drawn as a vertical list; the carousel needs the vertical card.
        boolean verticalCards = AppVersion.current().atLeast(13, 0);
        for (InnertubeEndpoint.Video video : recent) {
            // Entries without a channel (Shorts, removed videos) are skipped, as for the Watch later list.
            if (video.channel == null || video.channel.trim().isEmpty()) continue;
            if (shown++ >= RECENT_SHELF_SIZE) break;
            // Vertical cards draw watch progress themselves; only the old compact cards need it
            // painted into the picture.
            // Watched videos get the progress bar painted into the picture (WatchedThumbEndpoint) on
            // every client. The card's own resume-playback overlay is no longer sent: the shelf drew
            // with Watch later videos (progress 0) but vanished with a real history (progress > 0).
            // v114: exactly the card the Watch later fallback draws (plain thumbnail, no progress), to
            // rule out everything but the data. The painted progress bar is only kept for the old compact cards.
            String thumb = !verticalCards && video.percentWatched > 0
                    ? PROXY_BASE + "thumb/" + video.id + "_" + video.percentWatched + ".jpg"
                    : hqThumbnail(video.id);
            if (verticalCards) {
                // 15.33+: the app's own Recent card (videoCardRenderer): thumbnail above the
                // title, channel under it, duration on the thumbnail.
                com.viitube.proxy.proto.VideoCardProto card = new com.viitube.proxy.proto.VideoCardProto()
                        .setThumbnail(browseThumbnails(thumb, 640, 360))
                        .setTitle(browseRuns(video.title))
                        .setAuthor(browseRuns(video.channel))
                        .setNavigation(new VideoListProto.NavigationData().setNavProperties(
                                new VideoListProto.NavigationData.NavData().setNavId(video.id)));
                String length = lengthText(video.duration);
                if (length != null && !length.isEmpty()) {
                    card.setDuration(browseRuns(length));
                }
                cards.addContent(new VideoListProto.ShelfRenderer.Contents.ShelfContents.ShelfContentsContents()
                        .addVideoCard(card));
                continue;
            }
            VideoListProto.CompactVideoRenderer card = browseVideo(video, video.channelAvatar, now);
            if (video.percentWatched > 0) {
                card.setThumblist(browseThumbnails(thumb, 640, 360));
            }
            cards.addContent(new VideoListProto.ShelfRenderer.Contents.ShelfContents.ShelfContentsContents()
                    .addVideo(card));
        }
        return cards;
    }

    /** Item-section identifier the 17.x client gives its own Library Recent section (class irc/ipr). */
    private static final String LIBRARY_RECENT_ID = "library-recent";
    /** ItemSectionRenderer field 9: the section identifier (17.03.38 Lahoh.i). */
    private static final int ITEM_SECTION_IDENTIFIER = 9;

    /**
     * The Recent shelf as a bare shelfRenderer: the latest watched videos as a sideways carousel of
     * vertical cards (thumbnail above the title, duration on the thumbnail, red progress bar).
     */
    private static VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
            .ContentEntry.ContentData.ContentActualData recentShelf(List<InnertubeEndpoint.Video> recent, long now,
                                                             boolean titled) {
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData part = tabContent();
        VideoListProto.ShelfRenderer shelf = new VideoListProto.ShelfRenderer()
                .setContent(new VideoListProto.ShelfRenderer.Contents().setHorizontalList(recentCards(recent, now)));
        if (titled) {
            shelf.setHeader(new VideoListProto.ShelfRenderer.ShelfHeader().addContent(
                    new VideoListProto.ShelfRenderer.ShelfHeader.Contents().setShelfName(tr("Recent"))));
        }
        part.addShelf(shelf);
        return part;
    }

    /**
     * 17.x: the Recent carousel the way the client's own Library has it. In 17.03.38 a
     * the card carousel (ahok field 88962895, class agip, items = video cards) is an item-section entry, and the section's
     * identifier "library-recent" (field 9) is the one the client's controller (irc -> iqt/ipr) is
     * made for. The title is the section header (field 5), as on the Playlists / Available offline
     * sections.
     */
    private static VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
            .ContentEntry.ContentData.ContentActualData recentSection(List<InnertubeEndpoint.Video> recent,
                                                                     long now) {
        VideoListProto.ItemSectionRenderer section = new VideoListProto.ItemSectionRenderer();
        section.setHeader(new com.viitube.proxy.proto.SortMenuProto.TitleHeader(tr("Recent")));
        section.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents()
                .setHorizontalList(recentCards(recent, now)));
        section.addRawField(ITEM_SECTION_IDENTIFIER, LIBRARY_RECENT_ID.getBytes(
                java.nio.charset.Charset.forName("UTF-8")));
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData part = tabContent();
        part.addSection(section);
        return part;
    }

    /**
     * FElibrary of a signed-in account, laid out like the app's own. The 15.33 Library has a
     * Recent shelf, History / Your videos / Watch later, then Playlists. Newer clients also show
     * Downloads and Purchases in the links group.
     *
     * @param ownChannel the account's channel id for the Your videos row ("" when unknown)
     */
    static byte[] library(List<String[]> playlists, List<InnertubeEndpoint.Video> recent,
                          String ownChannel, boolean sortAz) {
        long now = System.currentTimeMillis();
        String[] watchLater = null;
        String[] liked = null;
        List<String[]> others = new java.util.ArrayList<String[]>();
        for (String[] playlist : playlists) {
            if (playlist[0].equals("WL")) watchLater = playlist;
            else if (playlist[0].equals("LL")) liked = playlist;
            else others.add(playlist);
        }
        if (sortAz) java.util.Collections.sort(others, new TitleOrder());

        List<VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData> parts =
                new java.util.ArrayList<VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer
                        .Tabs.TabRenderer.ContentEntry.ContentData.ContentActualData>();

        // 1) The titled Recent carousel first (17.01+: an item section like the client's own
        // Library, which has no card slot in a bare shelf), then the links group with History.
        boolean recentInSection = AppVersion.current().atLeast(17, 1)
                || AppVersion.current().isV13ToV1519();
        if (!recent.isEmpty()) {
            parts.add(recentInSection ? recentSection(recent, now) : recentShelf(recent, now, true));
        }

        // 2) Top links section: History, My videos, Purchases, Watch later
        VideoListProto.ItemSectionRenderer links = new VideoListProto.ItemSectionRenderer();
        links.addIcsContent(iconRow(tr("History"), 2, browseNavigation("FEhistory", null, null)));

        // My videos opens the native list page (FEmy_videos), not the channel page.
        links.addIcsContent(iconRow(tr("My videos"), 658, browseNavigation("FEmy_videos", null, null)));

        com.viitube.proxy.proto.ProtoWriter purchasesUrl = new com.viitube.proxy.proto.ProtoWriter(); // abzm
        purchasesUrl.writeString(1, PURCHASES_URL);
        com.viitube.proxy.proto.ProtoWriter purchasesNav = new com.viitube.proxy.proto.ProtoWriter();
        purchasesNav.writeBytes(URL_ENDPOINT, purchasesUrl.toByteArray());
        links.addIcsContent(iconRow(tr("Purchases"), 4, null, purchasesNav.toByteArray()));

        VideoListProto.AccountTabLink watchLaterLink = new VideoListProto.AccountTabLink()
                .setIconData(new VideoListProto.AccountTabLink.Icon().setIconType(ICON_WATCH_LATER))
                .addText(browseRuns(tr("Watch later")))
                .setNavigation(browseNavigation("VLWL", null, null));
        tintIcon(watchLaterLink);
        if (watchLater != null) {
            String subtitle = unwatchedCount(watchLater[2]);
            if (!subtitle.isEmpty()) watchLaterLink.setSubtitle(browseRuns(subtitle));
        }
        links.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(watchLaterLink));

        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData linkRows = tabContent();
        linkRows.addSection(links);
        parts.add(linkRows);

        // 3) Available offline section: Downloads
        VideoListProto.ItemSectionRenderer offlineSection = new VideoListProto.ItemSectionRenderer();
        offlineSection.setHeader(new com.viitube.proxy.proto.SortMenuProto.TitleHeader(tr("Available offline")));
        VideoListProto.AccountTabLink downloadsLink = new VideoListProto.AccountTabLink()
                .setIconData(new VideoListProto.AccountTabLink.Icon().setIconType(ICON_DOWNLOAD))
                .addText(browseRuns(tr("Downloads")));
        // The row had no navigation endpoint at all, so tapping it did nothing. The app's own
        // Downloads page is a client screen, so the proxy only names the endpoint (empty message).
        // 16.x/17.x (confirmed by the user): offlineEndpoint (ext 51958981). 15.x: that endpoint
        // is routed to "Offline not supported" and crashed on tap; the 15.33.34 client builds its
        // own Downloads link (ezw.<clinit>) from downloadsPageEndpoint (ext 167315449, message
        // Laxjp, empty), so older clients get that one.
        com.viitube.proxy.proto.ProtoWriter downloadsNav = new com.viitube.proxy.proto.ProtoWriter();
        downloadsNav.writeBytes(AppVersion.current().major < 16
                ? DOWNLOADS_PAGE_ENDPOINT : OFFLINE_ENDPOINT, new byte[0]);
        downloadsLink.setRawNavigation(downloadsNav.toByteArray());
        tintIcon(downloadsLink);
        offlineSection.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(downloadsLink));

        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData offlineRows = tabContent();
        offlineRows.addSection(offlineSection);
        parts.add(offlineRows);

        // 4) Playlists section: Header with sort dropdown, New playlist, Liked videos, and playlists
        VideoListProto.ItemSectionRenderer section = new VideoListProto.ItemSectionRenderer();
        String added = tr("Recently added");
        String alphabetical = tr("A-Z");
        com.viitube.proxy.proto.ProtoMessage[] endpoints = new com.viitube.proxy.proto.ProtoMessage[] {
                browseNavigation("FElibrary", LIBRARY_SORT_ADDED, null),
                browseNavigation("FElibrary", LIBRARY_SORT_AZ, null)};
        section.setHeader(new com.viitube.proxy.proto.SortMenuProto(sortAz ? alphabetical : added,
                new String[] {added, alphabetical}, endpoints, sortAz ? 1 : 0)
                .withoutIcon().header(tr("Playlists")));

        com.viitube.proxy.proto.ProtoWriter create = new com.viitube.proxy.proto.ProtoWriter(); // acdz
        create.writeBytes(CREATE_PLAYLIST_ENDPOINT, new byte[0]);
        VideoListProto.AccountTabLink newPlaylist = new VideoListProto.AccountTabLink()
                .setRawTitle(coloredText(tr("New playlist"), IconEndpoint.BLUE))
                .setImage(browseThumbnails(ADD_ICON_URL, 96, 96))
                .setRawNavigation(create.toByteArray());
        section.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(newPlaylist));
        if (liked != null) section.addIcsContent(libraryRow(liked, tr("Liked videos"), ICON_LIKES_PLAYLIST));
        for (String[] playlist : others) section.addIcsContent(libraryRow(playlist, playlist[1], 0));

        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData playlistRows = tabContent();
        playlistRows.addSection(section);
        parts.add(playlistRows);

        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs tab =
                tab("FElibrary", tr("Library"), true, 0, parts.get(0));
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData data = tab.getTabRender(0).getContentsEntry(0).getContentArray(0);
        for (int i = 1; i < parts.size(); i++) data.addC(parts.get(i));
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer tabs =
                new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer().addTab(tab);
        return finishBrowse(browseRoot(), tabs, textHeader(tr("Library")));
    }

    /**
     * The link to the chart on the Library, Subscriptions and Account pages: "Popular on YouTube"
     * to Trending, or to Explore for the apps whose bottom bar has Explore in Trending's place.
     */
    private static VideoListProto.AccountTabLink popularLink() {
        if (AppVersion.current().hasExplore()) return browseLink("Explore", ICON_PIVOT_EXPLORE, "FEexplore");
        return browseLink("Popular on YouTube", ICON_TAB_TRENDING, "FEtrending");
    }

    /**
     * FElibrary, the third item of the bottom bar. Watch history, Watch later and playlists need
     * an account, so the page links to the feeds this proxy does serve.
     */
    static byte[] library() {
        List<VideoListProto.AccountTabLink> links = new java.util.ArrayList<VideoListProto.AccountTabLink>();
        links.add(popularLink());
        links.add(browseLink("Music", ICON_MIX, "FEmusic"));
        return linkPage("FElibrary", "Library", links);
    }

    /** Explore tiles: {label, picture key (IconEndpoint explore_KEY.png), category param}. */
    private static final String[][] EXPLORE_TILES = {
            {"Trending", "Trending", "Trending"},
            {"Music", "Music", "Music"},
            {"Gaming", "Gaming", "Gaming"},
            {"News", "News", "News"},
            {"Movies & Shows", "Movies", "Movies"},
            {"Fashion & Beauty", "Fashion", "Fashion"}};

    /** One row of two tiles: a sideways shelf of two picture-only cards that browse a category. */
    private static VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
            .ContentEntry.ContentData.ContentActualData exploreTileRow(String paramsPrefix, String[] left,
                                                                        String[] right) {
        VideoListProto.ShelfRenderer.Contents.ShelfContents cards =
                new VideoListProto.ShelfRenderer.Contents.ShelfContents();
        for (String[] tile : new String[][] {left, right}) {
            com.viitube.proxy.proto.VideoCardProto card = new com.viitube.proxy.proto.VideoCardProto()
                    .setThumbnail(browseThumbnails(PROXY_BASE + "icon/explore_" + tile[1] + ".png", 480, 270))
                    .setEndpoint(browseNavigation("FEexplore", paramsPrefix + tile[2], null));
            cards.addContent(new VideoListProto.ShelfRenderer.Contents.ShelfContents.ShelfContentsContents()
                    .addVideoCard(card));
        }
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData part = tabContent();
        if (AppVersion.current().atLeast(17, 1)) {
            VideoListProto.ItemSectionRenderer section = new VideoListProto.ItemSectionRenderer();
            section.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().setHorizontalList(cards));
            part.addSection(section);
        } else {
            part.addShelf(new VideoListProto.ShelfRenderer()
                    .setContent(new VideoListProto.ShelfRenderer.Contents().setHorizontalList(cards)));
        }
        return part;
    }

    /**
     * FEexplore (15.33+): the category tiles two to a row (the client has no tile grid, so each row is
     * a two-card shelf whose cards are pictures the proxy draws in IconEndpoint), then the
     * "Trending videos" feed. A tile browses FEexplore with the category param.
     */
    static byte[] explorePage(String paramsPrefix, List<InnertubeEndpoint.Video> videos,
                              long now, java.util.Map<String, String> avatars) {
        List<VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData> parts =
                new java.util.ArrayList<VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer
                        .Tabs.TabRenderer.ContentEntry.ContentData.ContentActualData>();
        for (int i = 0; i + 1 < EXPLORE_TILES.length; i += 2) {
            parts.add(exploreTileRow(paramsPrefix, EXPLORE_TILES[i], EXPLORE_TILES[i + 1]));
        }
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData feed = videoSections(videos, now, true, avatars);
        if (feed.getSectionCount() > 0) {
            feed.getSection(0).setHeader(new com.viitube.proxy.proto.SortMenuProto.TitleHeader(
                    tr("Trending videos")));
        }
        parts.add(feed);

        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs tab =
                tab("FEexplore", tr("Explore"), true, 0, parts.get(0));
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData data = tab.getTabRender(0).getContentsEntry(0).getContentArray(0);
        for (int i = 1; i < parts.size(); i++) data.addC(parts.get(i));
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer tabs =
                new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer().addTab(tab);
        return finishBrowse(browseRoot(), tabs, textHeader(tr("Explore")));
    }

    /** The native signed-out subscriptions zero-state promo (ported from Improved-Release_4). */
    private static byte[] subscriptionsPromo() {
        return zeroStatePromo("Don't miss new videos",
                "Sign in to see updates from your favourite YouTube channels", "SIGN IN", "subscriptions_v2.png");
    }

    private static byte[] zeroStatePromo(String title, String text, String buttonText, String icon) {
        com.viitube.proxy.proto.ProtoWriter colors = new com.viitube.proxy.proto.ProtoWriter();
        colors.writeUInt32(1, 0xff065fd4);
        colors.writeUInt32(2, 0xffffffff);
        com.viitube.proxy.proto.ProtoWriter button = new com.viitube.proxy.proto.ProtoWriter();
        button.writeBytes(17, rawField(118483990, colors.toByteArray()));
        button.writeBytes(5, formattedBytes(tr(buttonText)));
        button.writeBytes(9, rawField(49706687, new byte[0]));
        com.viitube.proxy.proto.ProtoWriter promo = new com.viitube.proxy.proto.ProtoWriter();
        promo.writeBytes(1, formattedBytes(tr(title)));
        promo.writeBytes(2, formattedBytes(tr(text)));
        // The app defines SUBS_ZERO_STATE but its icon resolver has no drawable for it.
        promo.writeMessage(7, browseThumbnails("http://localhost:8080/proxy/icon/" + icon, 200, 200));
        promo.writeBytes(8, rawField(65153809, button.toByteArray()));
        return promo.toByteArray();
    }

    /** FElibrary signed out (13+): the native zero state, picture + "Enjoy your favorite videos" + Sign in. */
    static byte[] libraryZeroState() {
        VideoListProto.ItemSectionRenderer section = new VideoListProto.ItemSectionRenderer()
                .addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents()
                        .setBackgroundPromo(zeroStatePromo("Enjoy your favorite videos",
                                "Sign in to access videos that you\u2019ve liked or saved", "Sign in", "library_v2.png")));
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData content = tabContent();
        content.addSection(section);
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer tabs =
                new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer()
                        .addTab(tab("FElibrary", tr("Library"), true, 0, content));
        return finishBrowse(browseRoot(), tabs, textHeader(tr("Library")));
    }

    /** FEsubscriptions, the third item of the bottom bar. Signed out: the native zero state (13+). */
    static byte[] subscriptions(boolean signedIn) {
        if (!signedIn && AppVersion.current().atLeast(13, 0)) {
            VideoListProto.ItemSectionRenderer section = new VideoListProto.ItemSectionRenderer()
                    .addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents()
                            .setBackgroundPromo(subscriptionsPromo()));
            VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                    .ContentEntry.ContentData.ContentActualData content = tabContent();
            content.addSection(section);
            VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer tabs =
                    new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer()
                            .addTab(tab("FEsubscriptions", tr("Subscriptions"), true, 0, content));
            return finishBrowse(browseRoot(), tabs, textHeader(tr("Subscriptions")));
        }
        List<VideoListProto.AccountTabLink> links = new java.util.ArrayList<VideoListProto.AccountTabLink>();
        links.add(browseLink(tr(signedIn ? "No subscription videos available."
                        : "Subscriptions need an account, which the proxy cannot sign in to"),
                ICON_PIVOT_SUBSCRIPTIONS, null));
        links.add(popularLink());
        links.add(browseLink("Music", ICON_MIX, "FEmusic"));
        return linkPage("FEsubscriptions", "Subscriptions", links);
    }

    /** FEaccount (Account tab in v11 and older). */
    static byte[] account() {
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData content = tabContent();

        List<VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData> v11Parts = null;
        if (YouTubeAuth.signedIn() && AppVersion.current().major < 12) {
            v11Parts = v11AccountParts(true);
            content = v11Parts.get(0);
        } else if (YouTubeAuth.signedIn()) {
            // Section 1: Main links (History, My videos, Notifications, Watch later)
            VideoListProto.ItemSectionRenderer section1 = new VideoListProto.ItemSectionRenderer();
            section1.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                    browseLink(tr("History"), 4, "FEhistory")));
            section1.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                    browseLink(tr("My videos"), 34, "FEmy_videos")));
            section1.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                    browseLink(tr("Notifications"), ICON_NOTIFICATIONS, "FEnotifications_inbox")));
            section1.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                    browseLink(tr("Watch later"), ICON_WATCH_LATER, "VLWL")));
            content.addSection(section1);

            // Section 2: Available offline
            VideoListProto.ItemSectionRenderer section2 = new VideoListProto.ItemSectionRenderer();
            section2.setHeader(new com.viitube.proxy.proto.SortMenuProto.TitleHeader(tr("Available offline")));
            VideoListProto.AccountTabLink offlineLink = browseLinkEndpoint(tr("Offline videos"), 147,
                    YoutubeiEndpoint.bytesField(51958981, new byte[0]))
                    .setSubtitle(browseRuns("0 " + tr("videos")));
            section2.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(offlineLink));
            content.addSection(section2);

            // Section 3: Playlists (A-Z)
            VideoListProto.ItemSectionRenderer section3 = new VideoListProto.ItemSectionRenderer();
            section3.setHeader(new com.viitube.proxy.proto.SortMenuProto.TitleHeader(tr("Playlists (A-Z)")));
            section3.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                    browseLink(tr("Liked videos"), ICON_LIKES_PLAYLIST, "VLLL")));
            content.addSection(section3);

            // Section 4: Account Management (Switch account, Sign out, Settings)
            VideoListProto.ItemSectionRenderer section4 = new VideoListProto.ItemSectionRenderer();
            section4.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                    browseLinkEndpoint(tr("Switch account"), YoutubeiEndpoint.ICON_SWITCH_ACCOUNT,
                            YoutubeiEndpoint.bytesField(YoutubeiEndpoint.SIGN_IN_ENDPOINT, new byte[0]))));
            section4.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                    browseLinkEndpoint(tr("Sign out"), YoutubeiEndpoint.ICON_EXIT,
                            YoutubeiEndpoint.bytesField(YoutubeiEndpoint.SIGN_OUT_ENDPOINT, new byte[0]))));
            section4.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                    browseLinkEndpoint(tr("Settings"), YoutubeiEndpoint.ICON_SETTINGS,
                            YoutubeiEndpoint.bytesField(YoutubeiEndpoint.SETTINGS_ENDPOINT, new byte[0]))));
            content.addSection(section4);
        } else {
            VideoListProto.ItemSectionRenderer section = new VideoListProto.ItemSectionRenderer();
            section.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                    browseLinkEndpoint(tr("Sign in"), ICON_TAB_ACCOUNT,
                            YoutubeiEndpoint.bytesField(YoutubeiEndpoint.SIGN_IN_ENDPOINT, new byte[0]))));
            section.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                    browseLink(tr("History"), 4, "FEhistory")));
            section.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                    popularLink()));
            section.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                    browseLink("Music", ICON_MIX, "FEmusic")));
            section.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAccountLink(
                    browseLinkEndpoint(tr("Settings"), YoutubeiEndpoint.ICON_SETTINGS,
                            YoutubeiEndpoint.bytesField(YoutubeiEndpoint.SETTINGS_ENDPOINT, new byte[0]))));
            content.addSection(section);
        }

        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer tabs =
                new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer()
                        .addTab(v11Parts != null
                                ? attachParts(null, "FEaccount", tr("Account"), true, 0, v11Parts)
                                : tab("FEaccount", tr("Account"), true, 0, content));
        VideoListProto.Root root = browseRoot();
        if (YouTubeAuth.signedIn() && v11Parts == null) {
            String name = YouTubeAuth.accountName();
            String email = YouTubeAuth.storedEmail();
            if (email.isEmpty()) email = YouTubeAuth.accountEmail();
            String picture = YouTubeAuth.accountPhoto();
            com.viitube.proxy.proto.ProtoWriter header = new com.viitube.proxy.proto.ProtoWriter();
            header.writeBytes(1, YoutubeiEndpoint.formattedString(name.isEmpty() ? email : name));
            if (!picture.isEmpty()) {
                com.viitube.proxy.proto.ProtoWriter photo = new com.viitube.proxy.proto.ProtoWriter();
                photo.writeBytes(1, YoutubeiEndpoint.thumbnail(largeAvatar(picture), 240, 240));
                header.writeBytes(2, photo.toByteArray());
            }
            if (!email.isEmpty()) {
                header.writeBytes(7, YoutubeiEndpoint.formattedString(email));
                header.writeBytes(9, YoutubeiEndpoint.formattedString(email));
            }
            header.writeBytes(5, YoutubeiEndpoint.urlEndpoint("https://myaccount.google.com/"));
            header.writeBytes(6, YoutubeiEndpoint.bytesField(YoutubeiEndpoint.SIGN_IN_ENDPOINT, new byte[0]));

            root.addHeader(new VideoListProto.Root.HeaderRender().setRawHeader(YoutubeiEndpoint.bytesField(YoutubeiEndpoint.ACTIVE_ACCOUNT_HEADER, header.toByteArray())));
        }
        return finishBrowse(root, tabs, null);
    }

    /** Bottom-navigation label: 15.33.34 calls this destination "Activity". */
    static String notificationsLabel() {
        return AppVersion.current().hasNewPivotIcons() ? "Notifications" : "Activity";
    }

    /** The page title is "Notifications" even when the 15.33 bottom tab is labelled "Activity". */
    static String notificationsPageTitle() {
        return notificationText("Notifications");
    }

    /** FEnotifications_inbox signed out page. */
    static byte[] notificationsSignedOut() {
        return notificationsSignedOut("FEnotifications_inbox", notificationsPageTitle());
    }

    static byte[] notificationsSignedOut(String identifier, String title) {
        List<VideoListProto.AccountTabLink> links = new java.util.ArrayList<VideoListProto.AccountTabLink>();
        links.add(browseLink("Sign in to see notifications", ICON_TAB_ACCOUNT, null));
        links.add(popularLink());
        links.add(browseLink("Music", ICON_MIX, "FEmusic"));
        // Use the same HeaderRender structure as Library so the native YouTube
        // toolbar actions remain available on the signed-out Activity page too.
        return linkPage(identifier, title, links);
    }

    /** A single list of videos (FEtrending, FEmusic). */
    /** Carried by the History search box's endpoint, so its searches are recognised. */
    static final String HISTORY_SEARCH_PARAMS = "dnRoaXN0b3J5";

    /**
     * FEhistory: the "Search watch history" row is always there (signed out, paused or empty
     * history too), over the videos or "This list has no videos.".
     */
    static byte[] historyList(List<InnertubeEndpoint.Video> videos, long now, boolean feedCards,
                              java.util.Map<String, String> avatars) {
        String title = tr("History");
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData head = tabContent();
        com.viitube.proxy.proto.ProtoWriter search = new com.viitube.proxy.proto.ProtoWriter();
        search.writeString(2, HISTORY_SEARCH_PARAMS);                // searchEndpoint.params
        com.viitube.proxy.proto.ProtoWriter endpoint = new com.viitube.proxy.proto.ProtoWriter();
        endpoint.writeBytes(48687709, search.toByteArray());         // searchEndpoint
        head.addSection(new VideoListProto.ItemSectionRenderer().setIcsContentFieldNumber(1)
                .addIcsContent(iconRow(tr("Search watch history"), 60, null, endpoint.toByteArray())));

        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData body;
        if (videos.isEmpty()) {
            com.viitube.proxy.proto.ProtoWriter message = new com.viitube.proxy.proto.ProtoWriter();
            message.writeMessage(1, browseRuns(tr("This list has no videos.")));  // messageRenderer.text
            VideoListProto.ItemSectionRenderer.IcsContents empty =
                    new VideoListProto.ItemSectionRenderer.IcsContents();
            empty.addMessage(message.toByteArray());
            body = tabContent();
            body.addSection(new VideoListProto.ItemSectionRenderer().setIcsContentFieldNumber(1)
                    .addIcsContent(empty));
        } else {
            body = videoSections(videos, now, feedCards, avatars);
        }

        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer.ContentEntry
                .ContentData data = new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer
                .Tabs.TabRenderer.ContentEntry.ContentData().addC(head).addC(body);
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer renderer =
                new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer()
                        .addContentsEntry(new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer
                                .Tabs.TabRenderer.ContentEntry().addContentArray(data))
                        .setSelected(1).setTabIdentifier("FEhistory").setTabTitle(title);
        return finishBrowse(browseRoot(),
                new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer().addTab(
                        new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs()
                                .addTabRender(renderer)),
                textHeader(title));
    }

    static byte[] videoList(String identifier, String title, List<InnertubeEndpoint.Video> videos,
                            long now) {
        return videoList(identifier, title, videos, now, false, NO_AVATARS);
    }

    /** With {@code feedCards} the videos are the wide cards of the 2017 apps' feeds. */
    static byte[] videoList(String identifier, String title, List<InnertubeEndpoint.Video> videos,
                            long now, boolean feedCards, java.util.Map<String, String> avatars) {
        return videoList(identifier, title, videos, now, feedCards, avatars, null);
    }

    /** The same, with the bar of the account's channels over the list (the Subscriptions feed). */
    static byte[] videoList(String identifier, String title, List<InnertubeEndpoint.Video> videos,
                            long now, boolean feedCards, java.util.Map<String, String> avatars,
                            List<String[]> channelBar) {
        return videoList(identifier, title, videos, now, feedCards, avatars, channelBar, false);
    }

    /**
     * With {@code channelShelf} the channels are NOT the client's own channel bar (subMenu): they
     * are a sideways shelf (horizontalListRenderer) of channelRenderer items on top of the list,
     * with the proxy-made 192 px circle pictures, and the "Videos only" header on the videos.
     */
    static byte[] videoList(String identifier, String title, List<InnertubeEndpoint.Video> videos,
                            long now, boolean feedCards, java.util.Map<String, String> avatars,
                            List<String[]> channelBar, boolean channelShelf) {
        if (channelShelf && channelBar != null && !channelBar.isEmpty()) {
            return videoListWithChannelShelf(identifier, title, videos, now, feedCards, avatars, channelBar);
        }
        com.viitube.proxy.proto.ChannelBarProto bar = null;
        com.viitube.proxy.proto.ProtoMessage header = null;
        if (channelBar != null && !channelBar.isEmpty()) {
            List<com.viitube.proxy.proto.ChannelBarProto.Channel> channels =
                    new java.util.ArrayList<com.viitube.proxy.proto.ChannelBarProto.Channel>();
            // 13.0+: the pictures are made by the proxy (ChannelAvatarEndpoint), real 192 px
            // circles like the Trending categories' pictures, instead of YouTube's small avatar.
            boolean proxyAvatars = AppVersion.current().atLeast(13, 0);
            for (String[] channel : channelBar) {
                String avatar = avatarOrDefault(channel[2]);
                if (proxyAvatars) avatar = ChannelAvatarEndpoint.proxyUrl(avatar);
                channels.add(new com.viitube.proxy.proto.ChannelBarProto.Channel(
                        channel[0], channel[1], avatar));
            }
            // The Subscriptions feed: append ALL as a normal, blue-labelled item at the end.
            // This uses the same FEchannels browse endpoint as the native trailing arrow, but
            // avoids rendering that arrow so the blue ALL label takes its place.
            bar = new com.viitube.proxy.proto.ChannelBarProto(channels);
            // 13.0+: the 60dp style with the names under the pictures (the proxy's 192 px circles).
            bar = proxyAvatars ? bar.withLargerTitles() : bar.withTitles();
            // ALL is the client's pinned button at the right edge (outside the scrolling list), so it
            // stays visible however far the channels are scrolled.
            bar = bar.withPinnedButton(tr("All"), ALL_CHANNELS);
            String label = tr("Videos only");
            header = new com.viitube.proxy.proto.SortMenuProto(label, new String[]{label},
                    new com.viitube.proxy.proto.ProtoMessage[]{browseNavigation("FEsubscriptions", null, null)},
                    0).withoutIcon().header(label);
        }
        return videoList(identifier, title, videos, now, feedCards, avatars, bar, header);
    }

    /**
     * gridChannelRenderer (extension 60373547, client class Layjp, layout grid_channel_item): a
     * round picture with the name under it. Fields: 2 picture, 6 tap endpoint, 9 name.
     */
    private static final class GridChannelCard extends com.viitube.proxy.proto.ProtoMessage {
        com.viitube.proxy.proto.ProtoMessage picture, endpoint, name;
        byte[] rawName;
        @Override public void writeTo(com.viitube.proxy.proto.ProtoWriter writer) {
            if (picture != null) writer.writeMessage(2, picture);
            if (endpoint != null) writer.writeMessage(6, endpoint);
            if (rawName != null) writer.writeBytes(9, rawName);
            else if (name != null) writer.writeMessage(9, name);
        }
        @Override public void mergeFrom(com.viitube.proxy.proto.ProtoReader reader) throws java.io.IOException {
            throw new java.io.IOException("write only");
        }
    }

    /** gridRenderer (shelf content extension 51805506, client class Laykr): items = field 1. */
    private static final class GridChannels extends com.viitube.proxy.proto.ProtoMessage {
        final List<GridChannelCard> cards = new java.util.ArrayList<GridChannelCard>();
        @Override public void writeTo(final com.viitube.proxy.proto.ProtoWriter writer) {
            for (final GridChannelCard card : cards) {
                writer.writeMessage(1, new com.viitube.proxy.proto.ProtoMessage() {
                    @Override public void writeTo(com.viitube.proxy.proto.ProtoWriter inner) {
                        inner.writeMessage(60373547, card);
                    }
                    @Override public void mergeFrom(com.viitube.proxy.proto.ProtoReader reader) throws java.io.IOException {
                        throw new java.io.IOException("write only");
                    }
                });
            }
        }
        @Override public void mergeFrom(com.viitube.proxy.proto.ProtoReader reader) throws java.io.IOException {
            throw new java.io.IOException("write only");
        }
    }

    private static GridChannelCard gridChannel(String id, String name, String avatarUrl, boolean all) {
        GridChannelCard card = new GridChannelCard();
        card.picture = browseThumbnails(avatarUrl, ChannelAvatarEndpoint.SIZE, ChannelAvatarEndpoint.SIZE);
        card.endpoint = all ? browseNavigation(id, null, null) : browseNavigation(id, null, "/channel/" + id);
        if (all) card.rawName = coloredText(name, IconEndpoint.BLUE);
        else card.name = browseRuns(name);
        return card;
    }

    private static byte[] videoListWithChannelShelf(String identifier, String title,
            List<InnertubeEndpoint.Video> videos, long now, boolean feedCards,
            java.util.Map<String, String> avatars, List<String[]> channelBar) {
        GridChannels grid = new GridChannels();
        for (String[] channel : channelBar) {
            String avatar = ChannelAvatarEndpoint.proxyUrl(avatarOrDefault(channel[2]));
            grid.cards.add(gridChannel(channel[0], channel[1], avatar, false));
        }
        grid.cards.add(gridChannel(ALL_CHANNELS, tr("ALL"),
                "http://127.0.0.1:8080/proxy/icon/transparent.png", true));
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData shelfPart = tabContent();
        shelfPart.addShelf(new VideoListProto.ShelfRenderer()
                .setContent(new VideoListProto.ShelfRenderer.Contents().setGrid(grid)));

        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs tab =
                tab(identifier, title, true, 0, videoSections(videos, now, feedCards, avatars));
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData data = tab.getTabRender(0).getContentsEntry(0).getContentArray(0);
        String label = tr("Videos only");
        if (data.getCCount() > 0 && data.getC(0).getSectionCount() > 0) {
            data.getC(0).getSection(0).setHeader(new com.viitube.proxy.proto.SortMenuProto(label,
                    new String[]{label},
                    new com.viitube.proxy.proto.ProtoMessage[]{browseNavigation("FEsubscriptions", null, null)},
                    0).withoutIcon().header(label));
        }
        // The shelf goes first: rebuild the part list as [shelf, videos...].
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData ordered = new VideoListProto.Root.ResponseBody
                .SingleColumnBrowseResultsRenderer.Tabs.TabRenderer.ContentEntry.ContentData().addC(shelfPart);
        for (int i = 0; i < data.getCCount(); i++) ordered.addC(data.getC(i));
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer renderer =
                tab.getTabRender(0);
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer rebuilt =
                new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer()
                        .addContentsEntry(new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer
                                .Tabs.TabRenderer.ContentEntry().addContentArray(ordered))
                        .setSelected(1).setTabIdentifier(identifier).setTabTitle(title);
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer tabs =
                new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer()
                        .addTab(new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs()
                                .addTabRender(rebuilt));
        return finishBrowse(browseRoot(), tabs, textHeader(title));
    }

    /** A video list with the categories as text chips in the list, as on Home instead of a bar. */
    static byte[] categoryChipList(String identifier, String title, List<InnertubeEndpoint.Video> videos,
            long now, java.util.Map<String, String> avatars, String paramsPrefix,
            String[] categories, String active) {
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs tab =
                tab(identifier, title, true, 0, videoSections(videos, now, true, avatars));
        com.viitube.proxy.proto.ProtoWriter bar = new com.viitube.proxy.proto.ProtoWriter();
        bar.writeBytes(1, filterChip(tr("All"), identifier, "", active.isEmpty()));
        for (String name : categories) {
            bar.writeBytes(1, filterChip(tr(name), identifier, paramsPrefix + name, name.equals(active)));
        }
        addChipRow(tab, bar.toByteArray());
        return finishBrowse(browseRoot(),
                new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer().addTab(tab),
                textHeader(title));
    }

    /** The browse id of the list of every subscribed channel (the bar's "ALL"). */
    static final String ALL_CHANNELS = "FEchannels";

    /** With a bar over the list (channels, categories) and a header on its first section. */
    static byte[] videoList(String identifier, String title, List<InnertubeEndpoint.Video> videos,
                            long now, boolean feedCards, java.util.Map<String, String> avatars,
                            com.viitube.proxy.proto.ChannelBarProto bar,
                            com.viitube.proxy.proto.ProtoMessage sectionHeader) {
        byte[] listShelf = LIST_SHELF.get();
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData list;
        if (listShelf == null) {
            list = videoSections(videos, now, feedCards, avatars);
        } else {
            // v87: the first video, the Shorts shelf, then the rest (as on Home).
            int head = Math.min(1, videos.size());
            list = videoSections(videos.subList(0, head), now, feedCards, avatars);
            list.addSection(new VideoListProto.ItemSectionRenderer()
                    .addRawField(1, rawField(REEL_SHELF_RENDERER, listShelf)));
            VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                    .ContentEntry.ContentData.ContentActualData rest =
                    videoSections(videos.subList(head, videos.size()), now, feedCards, avatars);
            for (int i = 0; i < rest.getSectionCount(); i++) list.addSection(rest.getSection(i));
        }
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs tab =
                tab(identifier, title, true, 0, list);
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData data = tab.getTabRender(0).getContentsEntry(0).getContentArray(0);
        if (bar != null) data.setSubMenu(bar);
        if (sectionHeader != null && data.getCCount() > 0 && data.getC(0).getSectionCount() > 0) {
            data.getC(0).getSection(0).setHeader(sectionHeader);
        }
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer tabs =
                new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer().addTab(tab);
        return finishBrowse(browseRoot(), tabs, textHeader(title));
    }

    /**
     * The empty Notifications page, the same on every version (the 15.x look): a
     * messageRenderer (58508690; 15.33.34 class Lbcfx, 17.03.38 class Laiim): field 1 =
     * title (regular weight, primary colour), field 2 = icon {1: iconType} (grey tinted), field 6 =
     * subtext {101425885: {1: text}} (smaller, secondary colour), the two-line look of screenshot 84600.
     */
    private static byte[] notificationMessageRenderer() {
        VideoListProto.TextRuns title = new VideoListProto.TextRuns()
                .addRun(new VideoListProto.TextRuns.TextRun()
                        .setText(notificationText("Your notifications live here"))
                        .setBold(0));
        VideoListProto.TextRuns body = new VideoListProto.TextRuns()
                .addRun(new VideoListProto.TextRuns.TextRun()
                        .setText(notificationText(
                                "Subscribe to your favorite channels to receive notifications about their latest videos."))
                        .setBold(0));
        com.viitube.proxy.proto.ProtoWriter subInner = new com.viitube.proxy.proto.ProtoWriter();
        subInner.writeMessage(1, body);
        com.viitube.proxy.proto.ProtoWriter subtext = new com.viitube.proxy.proto.ProtoWriter();
        subtext.writeBytes(101425885, subInner.toByteArray());
        com.viitube.proxy.proto.ProtoWriter renderer = new com.viitube.proxy.proto.ProtoWriter();
        renderer.writeMessage(1, title);
        // Field 7 (thumbnail, oneof with the icon): a proxy-drawn 120x350 dp picture with a large bell
        // low in it (IconEndpoint.notificationsEmptyBell), because the icon slot is a fixed 24 dp and
        // the list gives the message no vertical centring. Lbcgj {123268268: Lbcgh {1: pictures, 2: w dp, 3: h dp}}.
        com.viitube.proxy.proto.ProtoWriter size = new com.viitube.proxy.proto.ProtoWriter();
        size.writeMessage(1, browseThumbnails("http://127.0.0.1:8080/proxy/icon/notifications_empty.png",
                360, 1050));
        size.writeInt32(2, IconEndpoint.BELL_W_DP);
        size.writeInt32(3, IconEndpoint.BELL_H_DP);
        com.viitube.proxy.proto.ProtoWriter thumb = new com.viitube.proxy.proto.ProtoWriter();
        thumb.writeBytes(123268268, size.toByteArray());
        renderer.writeBytes(7, thumb.toByteArray());
        renderer.writeBytes(6, subtext.toByteArray());
        return renderer.toByteArray();
    }

    /**
     * FEnotifications_inbox in the app's own Notifications page: a "Latest comments" section with
     * the new top-level comments on the account's videos, then "More notifications" with everything
     * else, newest first in both. A comment id with a dot in it is a reply (second section).
     */
    static byte[] notificationList(String identifier, String title,
                                   List<InnertubeEndpoint.Notification> items) {
        return notificationList(identifier, title, items, "");
    }

    /** {@code filter}: "" (All), "comments" or "mentions": the chip that is drawn selected. */
    static byte[] notificationList(String identifier, String title,
                                   List<InnertubeEndpoint.Notification> items, String filter) {
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData content = tabContent();
        VideoListProto.ItemSectionRenderer comments = null;
        VideoListProto.ItemSectionRenderer others = null;
        for (InnertubeEndpoint.Notification item : items) {
            boolean comment = !item.commentId.isEmpty() && item.commentId.indexOf('.') < 0;
            if (comment && comments == null) {
                comments = notificationItemSection();
                comments.setHeader(new com.viitube.proxy.proto.SortMenuProto.TitleHeader(
                        notificationText("Latest comments")));
            }
            if (!comment && others == null) {
                others = notificationItemSection();
                others.setHeader(new com.viitube.proxy.proto.SortMenuProto.TitleHeader(
                        notificationText("More notifications")));
            }
            com.viitube.proxy.proto.NotificationProto row = new com.viitube.proxy.proto.NotificationProto()
                    .setMessage(browseRuns(item.message))
                    .setSentTime(browseRuns(item.time))
                    .setId(item.id);
            if (!item.avatar.isEmpty()) row.setAvatar(browseThumbnails(item.avatar, 88, 88));
            String picture = item.thumbnail;
            if (picture.isEmpty() && !item.videoId.isEmpty()) picture = hqThumbnail(item.videoId);
            if (!picture.isEmpty()) row.setThumbnail(browseThumbnails(picture, 480, 270));
            if (!item.videoId.isEmpty()) {
                row.setNavigation(new VideoListProto.NavigationData().setNavProperties(
                        new VideoListProto.NavigationData.NavData().setNavId(item.videoId)));
            } else if (!item.browseId.isEmpty()) {
                row.setNavigation(browseNavigation(item.browseId, null,
                        item.browseId.startsWith("UC") ? "/channel/" + item.browseId : null));
            }
            (comment ? comments : others).addIcsContent(
                    new VideoListProto.ItemSectionRenderer.IcsContents().addNotification(row));
        }
        if (comments != null) content.addSection(comments);
        if (others != null) content.addSection(others);
        if (items.isEmpty()) {
            VideoListProto.ItemSectionRenderer.IcsContents empty =
                    new VideoListProto.ItemSectionRenderer.IcsContents();
            empty.addMessage(notificationMessageRenderer());
            content.addSection(notificationItemSection().addIcsContent(empty));
        }
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs tab =
                tab(identifier, title, true, 0, content);
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData data = tab.getTabRender(0).getContentsEntry(0).getContentArray(0);
        com.viitube.proxy.proto.ProtoWriter notifBar = new com.viitube.proxy.proto.ProtoWriter();
        notifBar.writeBytes(1, filterChip(notificationText("All"), "FEnotifications_inbox", "", filter.isEmpty()));
        notifBar.writeBytes(1, filterChip(notificationText("Comments"), "FEnotifications_comments", "",
                "comments".equals(filter)));
        notifBar.writeBytes(1, filterChip(notificationText("Mentions"), "FEnotifications_mentions", "",
                "mentions".equals(filter)));
        data.setSubMenu(new EncodedProtoMessage(rawField(FEED_FILTER_CHIP_BAR, notifBar.toByteArray())));

        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer tabs =
                new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer().addTab(tab);
        // Match the Library browse response's HeaderRender structure. In 15.33.34
        // this is what keeps the native YouTube toolbar (logo, account, upload,
        // search and Cast actions) present while the Activity tab is selected.
        return finishBrowse(browseRoot(), tabs, textHeader(title));
    }

    private static VideoListProto.ItemSectionRenderer notificationItemSection() {
        return new VideoListProto.ItemSectionRenderer().setIcsContentFieldNumber(1);
    }

    /** UC... channel page: header, Home (latest uploads shelf), Videos and Playlists tabs. */
    /** Apps from this version on get the Community tab of a channel. */
    static final int COMMUNITY_TAB_VERSION = 11;

    static byte[] channel(ChannelEndpoint.ChannelInfo info, List<InnertubeEndpoint.Video> uploads,
                          List<ChannelEndpoint.PlaylistSummary> playlists, long now,
                          String uploadsToken, List<ChannelEndpoint.Post> posts,
                          int clientMajorVersion, String communityToken, String playlistsToken) {
        return channel(info, uploads, playlists, now, uploadsToken, posts, clientMajorVersion,
                communityToken, playlistsToken, -1);
    }

    /** With {@code videosSort} 0-2 the Videos tab opens selected, sorted as the menu says. */
    static byte[] channel(ChannelEndpoint.ChannelInfo info, List<InnertubeEndpoint.Video> uploads,
                          List<ChannelEndpoint.PlaylistSummary> playlists, long now,
                          String uploadsToken, List<ChannelEndpoint.Post> posts,
                          int clientMajorVersion, String communityToken, String playlistsToken,
                          int videosSort) {
        String channelId = info.id;
        String name = info.name.isEmpty() ? channelId : info.name;
        VideoListProto.Root root = browseRoot();
        BlockList.remember(channelId, name);

        VideoListProto.SubscribeButtonData.SubContents subscribe = new VideoListProto.SubscribeButtonData.SubContents()
                .setChannelId(channelId)
                // Field 3 is "subscribed" (subscribeButtonRenderer afmv.c).
                .setInt3(AccountActions.isSubscribed(channelId) ? 1 : 0).setInt4(1).setInt6(0).setInt8(0)
                .addSubscribeButton(browseRunsBold("SUBSCRIBE"))
                .addSubscribedLabel(browseRunsBold("SUBSCRIBED"))
                .addSubscribeLabel(browseRunsBold("SUBSCRIBE"))
                .addUnsubscribeLabel(browseRunsBold("UNSUBSCRIBE"))
                .addAction(new VideoListProto.SubscribeButtonData.SubContents.SubAction().addSubscr1(
                        new VideoListProto.SubscribeButtonData.SubContents.SubAction.Sub1()
                                .setId(channelId).setParams("b")))
                // The reference server put the unsubscribe action into the subscribe field too.
                .addAction(new VideoListProto.SubscribeButtonData.SubContents.SubAction().addSubscr2(
                        new VideoListProto.SubscribeButtonData.SubContents.SubAction.Sub2()
                                .setId(channelId).setParams("c")))
                .setIdentifier("c4-subscribe");
        VideoListProto.Root.HeaderRender.C4Header c4 = new VideoListProto.Root.HeaderRender.C4Header()
                .setChannelId(channelId)
                .setChannelName(name)
                .addSubscribeCount(browseRuns(channelStatsText(info)));
        // The redesigned centred header is shared by the 16.x and 17.x layout family.
        if (AppVersion.current().hasModernLayoutFamily()) c4.setRenderStyle(2);
        final boolean own = ownChannel(channelId);
        VideoListProto.Thumbnails headerAvatar =
                browseThumbnails(largeAvatar(avatarOrDefault(info.avatar)), 240, 240);
        if (own && !AppVersion.current().hasModernLayoutFamily()) {
            // 15.x own channel: the app switches to its modern header (channel_header_v2_layout, whose info
            // grid is only as wide as its content, so the built-in cogwheel is on screen) when the header's
            // oneof is field 55 = Lbewl {0xddd4110: ChannelReelAvatarRenderer {1: avatar}} instead of the
            // plain avatar in field 9 (client 15.33.34, Lmqs.a: Lavrb.c == 55).
            com.viitube.proxy.proto.ProtoWriter reel = new com.viitube.proxy.proto.ProtoWriter();
            reel.writeMessage(1, headerAvatar);
            com.viitube.proxy.proto.ProtoWriter wrapper55 = new com.viitube.proxy.proto.ProtoWriter();
            wrapper55.writeBytes(0xddd4110, reel.toByteArray());
            c4.addRawField(55, wrapper55.toByteArray());
        } else {
            c4.addAvatars(headerAvatar);
        }

        if (own && AppVersion.current().atLeast(15, 33) && !AppVersion.current().atLeast(16, 1)
                && !createInClassicPivot(Config.peek())) {
            // The channel page's own toolbar upload icon (15.33.34, Lnya.h): c4 header field 18
            // {63096351: button {2: endpoint}}. The app adds its "Upload" menu item for it.
            com.viitube.proxy.proto.ProtoWriter button = new com.viitube.proxy.proto.ProtoWriter();
            button.writeBytes(2, creationSheetEndpoint());
            com.viitube.proxy.proto.ProtoWriter upload = new com.viitube.proxy.proto.ProtoWriter();
            upload.writeBytes(63096351, button.toByteArray());
            c4.addRawField(18, upload.toByteArray());
        }

        if (own) {
            if (clientMajorVersion >= 16) {
                // 16.x/17.x: the two blue outlined buttons under the name (c4 header field 48, see HeaderButtonProto).
                Config cfg = Config.peek();
                int finderPage = cfg == null ? 0 : cfg.getInt("style_finder_page", 0);
                if (finderPage >= 1 && finderPage <= 3) {
                    // Style finder: 13 buttons per page, each labelled with the style it is drawn with.
                    for (int n = (finderPage - 1) * 13; n <= Math.min(38, finderPage * 13 - 1); n++) {
                        c4.addButton(new com.viitube.proxy.proto.HeaderButtonProto(browseRuns("STYLE " + n), n));
                    }
                } else {
                    int style = cfg == null ? com.viitube.proxy.proto.HeaderButtonProto.BLUE_OUTLINE_STYLE
                            : cfg.getInt("own_button_style", com.viitube.proxy.proto.HeaderButtonProto.BLUE_OUTLINE_STYLE);
                    c4.addButton(new com.viitube.proxy.proto.HeaderButtonProto(browseRuns("EDIT CHANNEL"), style,
                            com.viitube.proxy.proto.HeaderButtonProto.editChannelUrl(channelId)));
                    c4.addButton(new com.viitube.proxy.proto.HeaderButtonProto(browseRuns("MANAGE VIDEOS"), style,
                            com.viitube.proxy.proto.HeaderButtonProto.manageVideosUrl(channelId)));
                }
                // Cogwheel (channel settings). Its target answers HTTP 400 on purpose for now, see
                // YoutubeiEndpoint.browse and HANDOFF.md.
                c4.addButton(com.viitube.proxy.proto.HeaderButtonProto.icon(ICON_CHANNEL_SETTINGS,
                        CHANNEL_SETTINGS_BROWSE_ID, tr("Settings")));
            } else {
                c4.addRawField(21, channelHeaderButton("EDIT CHANNEL"));
                c4.addRawField(22, channelHeaderButton("MANAGE VIDEOS"));
                // 15.x: the app's own cogwheel (profile_editor_icon, ic_settings_grey) is shown when the header
                // (Lavrb, 15.33.34) has a navigation endpoint in field 39 (presence bit 33; verified in
                // Lmqs.a: Lavrb.q). It only appears in the modern header (field 55, see above): in the plain
                // header the title fills the row and pushes the icon off screen. Target as in 16.x
                // (HTTP 400 on purpose for now, see YoutubeiEndpoint.browse).
                c4.addRawField(39, browseNavigation(CHANNEL_SETTINGS_BROWSE_ID, null, null).toByteArray());
            }
        } else {
            c4.addSubscribeButton(new VideoListProto.SubscribeButtonData().addContent(subscribe));
            String label = "BLOCK CHANNEL";
            String target = BlockList.BLOCK_PAGE + channelId;
            if (clientMajorVersion >= 16) {
                c4.addButton(com.viitube.proxy.proto.HeaderButtonProto.browse(browseRuns(label),
                        com.viitube.proxy.proto.HeaderButtonProto.BLUE_OUTLINE_STYLE, target));
            } else {
                // 15.x: the header's own text button slot (as EDIT CHANNEL uses), with a target.
                com.viitube.proxy.proto.ProtoWriter button = new com.viitube.proxy.proto.ProtoWriter();
                button.writeBytes(9, browseNavigation(target, null, null).toByteArray());
                button.writeBytes(10, formattedBytes(label));
                c4.addRawField(21, rawField(65153809, button.toByteArray()));
            }
        }
        if (!info.banner.isEmpty()) c4.addMobileBanners(browseThumbnails(info.banner, 1060, 175));
        VideoListProto.Root.HeaderRender header = new VideoListProto.Root.HeaderRender().addChannelHeader(c4);

        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer tabs =
                new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer();
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData home = tabContent();
        // youtube.com's Home tab: the spotlight video, then its shelves. Each goes in a content
        // entry of its own (two in one entry merge into a single message).
        List<VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData> homeParts =
                new java.util.ArrayList<VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer
                        .Tabs.TabRenderer.ContentEntry.ContentData.ContentActualData>();
        if (info.spotlight != null) {
            VideoListProto.ItemSectionRenderer spotlight = new VideoListProto.ItemSectionRenderer();
            VideoListProto.ItemSectionRenderer.IcsContents item = new VideoListProto.ItemSectionRenderer.IcsContents();
            if (clientMajorVersion >= PIVOT_BAR_VERSION) {
                item.addFeedVideo(browseFeedVideo(info.spotlight, info.avatar, now));
            } else {
                item.addVideo(browseVideo(info.spotlight, info.avatar, now));
            }
            spotlight.addIcsContent(item);
            VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                    .ContentEntry.ContentData.ContentActualData part = tabContent();
            part.addSection(spotlight);
            homeParts.add(part);
        }
        List<String[]> featuredChannels = new java.util.ArrayList<String[]>();
        for (ChannelEndpoint.HomeShelf shelf : info.shelves) {
            VideoListProto.ShelfRenderer.Contents.ShelfContents shelfContents =
                    new VideoListProto.ShelfRenderer.Contents.ShelfContents();
            for (int i = 0; i < shelf.videos.size() && i < 12; i++) {
                shelfContents.addContent(new VideoListProto.ShelfRenderer.Contents.ShelfContents.ShelfContentsContents()
                        .addVideo(browseVideo(shelf.videos.get(i), info.avatar, now)));
            }
            for (int i = 0; i < shelf.playlists.size() && i < 12; i++) {
                ChannelEndpoint.PlaylistSummary playlist = shelf.playlists.get(i);
                shelfContents.addContent(new VideoListProto.ShelfRenderer.Contents.ShelfContents.ShelfContentsContents()
                        .addPlaylist(browsePlaylist(playlist.id, playlist.title, name, channelId,
                                playlist.count, playlist.firstVideoId, playlist.thumbnail)));
            }
            for (String[] channel : shelf.channels) {
                featuredChannels.add(channel);
                shelfContents.addContent(new VideoListProto.ShelfRenderer.Contents.ShelfContents.ShelfContentsContents()
                        .addChannel(browseChannel(channel)));
            }
            VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                    .ContentEntry.ContentData.ContentActualData part = tabContent();
            part.addShelf(new VideoListProto.ShelfRenderer()
                    .setHeader(new VideoListProto.ShelfRenderer.ShelfHeader().addContent(
                            new VideoListProto.ShelfRenderer.ShelfHeader.Contents().setShelfName(shelf.title)))
                    .setContent(new VideoListProto.ShelfRenderer.Contents().setShelfContent(shelfContents)));
            homeParts.add(part);
        }
        if (!homeParts.isEmpty()) {
            home = homeParts.remove(0);
        } else if (!uploads.isEmpty()) {
            VideoListProto.ShelfRenderer.Contents.ShelfContents shelfContents =
                    new VideoListProto.ShelfRenderer.Contents.ShelfContents();
            for (int i = 0; i < uploads.size() && i < 10; i++) {
                shelfContents.addContent(new VideoListProto.ShelfRenderer.Contents.ShelfContents.ShelfContentsContents()
                        .addVideo(browseVideo(uploads.get(i), info.avatar, now)));
            }
            home.addShelf(new VideoListProto.ShelfRenderer()
                    .setHeader(new VideoListProto.ShelfRenderer.ShelfHeader().addContent(
                            new VideoListProto.ShelfRenderer.ShelfHeader.Contents().setShelfName("Latest uploads")))
                    .setContent(new VideoListProto.ShelfRenderer.Contents().setShelfContent(shelfContents)));
        }
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs homeTab =
                tab("Home", "Home", videosSort < 0, 0, home);
        for (VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData part : homeParts) {
            homeTab.getTabRender(0).getContentsEntry(0).getContentArray(0).addC(part);
        }
        tabs.addTab(homeTab);

        if (!uploads.isEmpty()) {
            VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs videos =
                    tab("Videos", "Videos", videosSort >= 0, 0, videoSection(uploads, info.avatar, now), uploadsToken);
            com.viitube.proxy.proto.SortMenuProto videosMenu = sortMenu(channelId, Math.max(0, videosSort));
            // The "Uploads" dropdown header over the list, on every client version (it used to be
            // v11-v13 only; 14+ got the "Sort by" subMenu instead).
            videos.getTabRender(0).getContentsEntry(0).getContentArray(0).getC(0).getSection(0)
                    .setHeader(videosMenu.header(tr("Uploads")));
            tabs.addTab(videos);
        }

        if (clientMajorVersion >= COMMUNITY_TAB_VERSION && !posts.isEmpty()) {
            VideoListProto.ItemSectionRenderer section = new VideoListProto.ItemSectionRenderer();
            for (ChannelEndpoint.Post post : posts) {
                addCommunityPost(section, post);
            }
            VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                    .ContentEntry.ContentData.ContentActualData content = tabContent();
            content.addSection(section);
            tabs.addTab(tab("Community", "Community", false, 0, content, communityToken));
        }

        if (clientMajorVersion >= COMMUNITY_TAB_VERSION && (!info.description.isEmpty()
                || !info.views.isEmpty() || !info.links.isEmpty())) {
            // The About view (hkn) reads field 1 (description), 6 (the line under it: country),
            // 4 and 5 (the stats block: joined, views) and 2 (links, each opening its address).
            VideoListProto.AboutRenderer about = new VideoListProto.AboutRenderer()
                    .addChannelDescription(linkedBrowseRuns(info.description));
            if (!info.country.isEmpty()) about.addJoinDate(browseRuns(info.country));
            String joined = DateFilter.ownShift(info.id) ? DateFilter.ownJoined() : info.joined;
            if (!joined.isEmpty()) about.setStatsLine(browseRuns(joined));
            StringBuilder counts = new StringBuilder(info.views);
            for (String part : new String[]{info.subscribers, info.uploads}) {
                if (part.isEmpty()) continue;
                if (counts.length() > 0) counts.append(" · ");
                counts.append(part);
            }
            if (counts.length() > 0) about.addTotalViews(browseRuns(counts.toString()));
            for (String[] link : info.links) {
                String label = link[0].isEmpty() ? link[1] : link[0] + ": " + link[1];
                String url = link[1].toLowerCase(Locale.US).startsWith("http") ? link[1] : "https://" + link[1];
                about.addSite(new VideoListProto.AboutRenderer.ExternalSite().addName(browseRuns(label))
                        .setEndpoint(new AndroidFullNextProto.NavigationData().setUrl(url)));
            }
            VideoListProto.ItemSectionRenderer section = new VideoListProto.ItemSectionRenderer();
            section.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAbout(about));
            VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                    .ContentEntry.ContentData.ContentActualData content = tabContent();
            content.addSection(section);
            tabs.addTab(tab("About", tr("About"), false, 0, content));
        }

        if (!playlists.isEmpty()) {
            VideoListProto.ItemSectionRenderer section = new VideoListProto.ItemSectionRenderer();
            for (ChannelEndpoint.PlaylistSummary playlist : playlists) {
                section.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addPlaylist(
                        browsePlaylist(playlist.id, playlist.title, name, channelId, playlist.count,
                                playlist.firstVideoId, playlist.thumbnail)));
            }
            VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                    .ContentEntry.ContentData.ContentActualData content = tabContent();
            content.addSection(section);
            tabs.addTab(tab("Playlists", "Playlists", false, 0, content, playlistsToken));
        }

        // Channels: the channels the Home tab features (youtube.com dropped the tab itself).
        if (!featuredChannels.isEmpty()) {
            VideoListProto.ItemSectionRenderer section = new VideoListProto.ItemSectionRenderer();
            java.util.Set<String> seen = new java.util.HashSet<String>();
            for (String[] channel : featuredChannels) {
                if (!seen.add(channel[0])) continue;
                section.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents()
                        .addChannel(browseChannel(channel)));
            }
            VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                    .ContentEntry.ContentData.ContentActualData content = tabContent();
            content.addSection(section);
            tabs.addTab(tab("Channels", tr("Channels"), false, 0, content));
        }
        return finishBrowse(root, tabs, header);
    }

    /** Subscriber and upload counts on the redesigned 16.x/17.x channel header. */
    private static String channelStatsText(ChannelEndpoint.ChannelInfo info) {
        String subs = subscriberText(info.subscribers);
        if (!AppVersion.current().hasModernLayoutFamily()
                || info.uploads == null || info.uploads.isEmpty()) return subs;
        return subs + " \u2022 " + info.uploads;
    }

    /** A page listing channels ({id, name, avatar}), as cards opening them. */
    static byte[] channelList(String identifier, String title, List<String[]> channels) {
        VideoListProto.ItemSectionRenderer section = new VideoListProto.ItemSectionRenderer();
        for (String[] channel : channels) {
            section.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addChannel(
                    browseChannel(new String[]{channel[0], channel[1], channel[2], ""})));
        }
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer
                .ContentEntry.ContentData.ContentActualData content = tabContent();
        content.addSection(section);
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer tabs =
                new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer()
                        .addTab(tab(identifier, title, true, 0, content));
        return finishBrowse(browseRoot(), tabs, textHeader(title));
    }

    /** A channel card from {id, name, avatar, subscribers}; tapping it opens the channel. */
    private static VideoListProto.ChannelRenderer browseChannel(String[] channel) {
        VideoListProto.ChannelRenderer renderer = new VideoListProto.ChannelRenderer()
                .setId(channel[0])
                .setName(browseRuns(channel[1]))
                // The channel card (acgf, hlu) shows its title from field 9.
                .setName2(browseRuns(channel[1]))
                .setAvatar(browseThumbnails(avatarOrDefault(channel[2]), 88, 88))
                .setAvatar2(browseThumbnails(avatarOrDefault(channel[2]), 176, 176))
                .setNavigation(browseNavigation(channel[0], null, "/channel/" + channel[0]));
        String subscribers = subscriberText(channel[3]);
        if (!subscribers.isEmpty()) renderer.setSubCount(browseRuns(subscribers));
        return renderer;
    }

    /**
     * One post of a channel's Community tab, as the post renderer the apps draw with their
     * comment view: who wrote it with their picture, the text, when it was written, and the
     * picture attached to it when it has one.
     */
    private static final int POST_WHOLE = 0, POST_HEADER = 1, POST_FOOTER = 2;

    /**
     * Adds a post to the list. Setting "Full-width post text" (trial) splits it in three: a post
     * row with only the avatar, name and age; the text in the About tab's full-width block; and a
     * post row with the picture and buttons.
     */
    private static void addCommunityPost(VideoListProto.ItemSectionRenderer section,
                                         ChannelEndpoint.Post post) {
        Config config = Config.peek();
        if (config == null || !config.getBool("posts_full_width", false)
                || AppVersion.current().major < 14) {
            section.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents()
                    .addPost(communityPost(post, POST_WHOLE)));
            return;
        }
        section.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents()
                .addPost(communityPost(post, POST_HEADER)));
        VideoListProto.TextRuns body = new VideoListProto.TextRuns();
        for (String[] piece : post.runs.isEmpty()
                ? java.util.Collections.singletonList(new String[]{post.text, null}) : post.runs) {
            VideoListProto.TextRuns.TextRun run =
                    new VideoListProto.TextRuns.TextRun().setText(piece[0]).setColor(0xFFFFFFFF);
            if (piece[1] != null) {
                run.setNavigation(new AndroidFullNextProto.NavigationData().setUrl(piece[1]));
            }
            body.addRun(run);
        }
        section.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents().addAbout(
                new VideoListProto.AboutRenderer().addChannelDescription(body)));
        section.addIcsContent(new VideoListProto.ItemSectionRenderer.IcsContents()
                .addPost(communityPost(post, POST_FOOTER)));
    }

    private static VideoListProto.CommunityPostThreadRenderer communityPost(ChannelEndpoint.Post post,
                                                                           int part) {
        VideoListProto.CommunityPostRenderer renderer = new VideoListProto.CommunityPostRenderer()
                .setPostId(post.id)
                .setAuthor(browseRuns(post.author))
                .setAuthorThumbnail(browseThumbnails(avatarOrDefault(post.avatar), 88, 88))
                .setContent(post.runs.isEmpty() ? browseRuns(post.text) : postRuns(post.runs));
        if (!post.authorId.isEmpty()) {
            renderer.setAuthorEndpoint(browseNavigation(post.authorId, null, null));
        }
        // Always the comment view's own row (like, count, dislike on the left; comment icon and
        // count on the right). Without vote tokens (signed out) the toggles have no endpoint.
        renderer.setPublishedTime(browseRuns(postAge(post.published)));
        if (part != POST_HEADER) {
            renderer.addRawField(10, postActionButtons(post));
            renderer.addRawField(28, formattedBytes(post.likes.isEmpty() ? "0" : post.likes));
            if (!post.id.isEmpty()) renderer.addRawField(8, postMenu(post));
        }
        // 14+: field 59 = {1: 1} and no field 53, as v110: on the test device the only mix with the
        // counts beside the icons (menu at the bottom right). That layout puts the name and age
        // under the text, so both are sent as the first lines of the text instead.
        if (AppVersion.current().major >= 14) {
            VideoListProto.TextRuns text = new VideoListProto.TextRuns().addRun(
                    new VideoListProto.TextRuns.TextRun().setText(post.author + "\n").setBold(1));
            if (!post.published.isEmpty()) {
                text.addRun(new VideoListProto.TextRuns.TextRun()
                        .setText(part == POST_WHOLE ? postAge(post.published) + "\n\n" : postAge(post.published))
                        .setColor(0xFFAAAAAA));
            }
            if (part == POST_WHOLE && post.runs.isEmpty()) {
                text.addRun(new VideoListProto.TextRuns.TextRun().setText(post.text));
            }
            for (String[] piece : part == POST_WHOLE ? post.runs
                    : java.util.Collections.<String[]>emptyList()) {
                VideoListProto.TextRuns.TextRun run =
                        new VideoListProto.TextRuns.TextRun().setText(piece[0]);
                if (piece[1] != null) {
                    run.setNavigation(new AndroidFullNextProto.NavigationData().setUrl(piece[1]));
                }
                text.addRun(run);
            }
            renderer.setContent(part == POST_FOOTER ? null : text);
            if (part == POST_FOOTER) renderer.setAuthorThumbnail(null);
            renderer.setAuthor(null);
            renderer.setPublishedTime(null);
            com.viitube.proxy.proto.ProtoWriter layout = new com.viitube.proxy.proto.ProtoWriter();
            layout.writeInt32(1, 1);
            renderer.addRawField(59, layout.toByteArray());
        }
        if (part != POST_HEADER && !post.image.isEmpty()) {
            VideoListProto.CommunityPostRenderer.Attachment.Image image =
                    new VideoListProto.CommunityPostRenderer.Attachment.Image()
                            .setPicture(browseThumbnails(post.image, 480, 480));
            // A tap opens the picture at full size, in the app's viewer (it takes the largest
            // copy of the picture up to 4096 pixels).
            String full = post.imageFull.isEmpty() ? post.image : post.imageFull;
            if (!post.imageFull.isEmpty() && !post.imageFull.equals(post.image)) {
                image.getPicture().addThumb(new VideoListProto.Thumbnails.Thumbnail()
                        .setUrl(post.imageFull).setWidth(1440).setHeight(1440));
            }
            image.setEndpoint(new AndroidFullNextProto.NavigationData().setUrl(full));
            renderer.setImageViewer(true);
            renderer.setBackstageAttachment(new VideoListProto.CommunityPostRenderer.Attachment()
                    .addBackstageImage(image));
        }
        return new VideoListProto.CommunityPostThreadRenderer().setPost(
                new VideoListProto.CommunityPostThreadRenderer.PostWrapper().setPost(renderer));
    }

    // A post's row of the comment view (12.45.56): commentRenderer acey field 10 = union acec
    // {commentActionButtonsRenderer aceb, ext 66744747}: likeButton = 1, replyButton = 2,
    // dislikeButton = 7, each a button union abxg (buttonRenderer abxa 65153809, toggle afqg
    // 79971800). The row is drawn only with both toggles. A toggle (afqg): isToggled = 3, icon =
    // 5, endpoint = 7, toggled icon = 8, toggled endpoint = 10 (run when tapped while toggled).
    // The endpoints are performCommentActionEndpoint (acdz 65929205, aemq {action = 1}); the app
    // sends the action to comment/perform_comment_action, which the proxy passes to youtube.com.
    private static final int PERFORM_COMMENT_ACTION = 65929205;
    private static final int ICON_COMMENT = 243;

    private static byte[] postActionButtons(ChannelEndpoint.Post post) {
        boolean liked = "LIKE".equals(post.voteStatus);
        String base = post.likes.isEmpty() ? "0" : post.likes;
        return actionButtons(post.voteStatus, post.likeAction, post.unlikeAction, post.dislikeAction,
                post.undislikeAction, liked ? base : bumpCount(base, 1),
                liked ? bumpCount(base, -1) : base, post.comments, null);
    }

    /**
     * The action row of the comment view (aceb, see above) for a post or a comment: like and
     * dislike toggles carrying youtube.com's action tokens, and the reply button with the reply
     * count. {@code withLike}/{@code withoutLike} are the like counts shown after a tap.
     */
    private static byte[] actionButtons(String voteStatus, String likeAction, String unlikeAction,
                                        String dislikeAction, String undislikeAction,
                                        String withLike, String withoutLike, String replies,
                                        byte[] repliesTap) {
        return actionButtons(voteStatus, likeAction, unlikeAction, dislikeAction, undislikeAction,
                withLike, withoutLike, replies, repliesTap, null);
    }

    /**
     * The creator heart of a comment: commentActionButtons (17.03.38 Laezz) field 15 = Lafjt
     * {128905810: creatorHeartRenderer Lafjs}. Lafjs field 1 is the creator's picture (a
     * Thumbnails like the author's, Lakpa), field 5 the hearted flag. Read from the 17.03.38 dex
     * (Lrbk.a, Lkxa.g); field 16 (an enum that dims the badge) is left out on purpose.
     */
    private static byte[] creatorHeart(String creatorAvatar) {
        com.viitube.proxy.proto.ProtoWriter heart = new com.viitube.proxy.proto.ProtoWriter(); // afjs
        if (creatorAvatar != null && !creatorAvatar.isEmpty()) {
            heart.writeBytes(1, nextThumbnails(creatorAvatar, 48, 48).toByteArray());
        }
        heart.writeBool(5, true);
        return rawField(128905810, heart.toByteArray());                              // afjt
    }

    private static boolean creatorHeartWanted() {
        Config config = Config.peek();
        return config == null || config.getBool("comments_creator_heart", true);
    }

    private static byte[] actionButtons(String voteStatus, String likeAction, String unlikeAction,
                                        String dislikeAction, String undislikeAction,
                                        String withLike, String withoutLike, String replies,
                                        byte[] repliesTap, byte[] heart) {
        com.viitube.proxy.proto.ProtoWriter buttons = new com.viitube.proxy.proto.ProtoWriter(); // aceb
        buttons.writeBytes(1, rawField(79971800, postToggle("LIKE".equals(voteStatus), ICON_LIKE,
                ICON_LIKE_SELECTED, likeAction, withLike, unlikeAction, withoutLike)));
        com.viitube.proxy.proto.ProtoWriter reply = new com.viitube.proxy.proto.ProtoWriter();   // abxa
        if (replies != null && !replies.isEmpty()) reply.writeBytes(5, formattedBytes(replies));
        reply.writeBytes(8, iconBytes(ICON_COMMENT));
        if (repliesTap != null) reply.writeBytes(9, repliesTap);
        buttons.writeBytes(2, rawField(65153809, reply.toByteArray()));
        buttons.writeBytes(7, rawField(79971800, postToggle("DISLIKE".equals(voteStatus),
                ICON_DISLIKE, ICON_DISLIKE_SELECTED, dislikeAction, withoutLike,
                undislikeAction, withoutLike)));
        if (heart != null) buttons.writeBytes(15, heart);
        return rawField(66744747, buttons.toByteArray());                            // acec
    }

    /** A plain count moved by {@code delta}; "172K" and the like stay as they are. */
    private static String bumpCount(String count, int delta) {
        if (!count.matches("[0-9]{1,9}")) return count;
        return Long.toString(Math.max(0, Long.parseLong(count) + delta));
    }

    private static byte[] postToggle(boolean toggled, int icon, int toggledIcon, String action,
                                     String actionCount, String undo, String undoCount) {
        com.viitube.proxy.proto.ProtoWriter toggle = new com.viitube.proxy.proto.ProtoWriter();  // afqg
        if (toggled) toggle.writeBool(3, true);
        toggle.writeBytes(5, iconBytes(icon));
        if (action != null && !action.isEmpty()) {
            toggle.writeBytes(7, commentAction(action, actionCount));
        }
        toggle.writeBytes(8, iconBytes(toggledIcon));
        if (undo != null && !undo.isEmpty()) {
            toggle.writeBytes(10, commentAction(undo, undoCount));
        }
        return toggle.toByteArray();
    }

    /**
     * performCommentActionEndpoint aemq {action = 1, actions = 2}. The app reads the first of
     * the actions without checking there is one, so it always carries the count update: acdz
     * 119065485 (afty {text = 1}), the like count the row shows afterwards.
     */
    private static byte[] commentAction(String action, String count) {
        com.viitube.proxy.proto.ProtoWriter update = new com.viitube.proxy.proto.ProtoWriter();  // afty
        update.writeBytes(1, formattedBytes(count));
        com.viitube.proxy.proto.ProtoWriter endpoint = new com.viitube.proxy.proto.ProtoWriter(); // aemq
        endpoint.writeString(1, action);
        endpoint.writeBytes(2, rawField(119065485, update.toByteArray()));
        return rawField(PERFORM_COMMENT_ACTION, endpoint.toByteArray());               // acdz
    }

    /**
     * The post's ⋮ menu (commentRenderer field 8, menuRenderer aeal 66439850 -> aeaj {items = 1,
     * each aeah 66441108 -> menu item aeai {text = 1, icon = 2, endpoint = 3}}): Share, which
     * hands the post's address to Android's share sheet.
     */
    private static byte[] postMenu(ChannelEndpoint.Post post) {
        return shareMenu("https://www.youtube.com/post/" + post.id);
    }

    /** A ⋮ menu with one Share item handing the text to Android's share sheet. */
    private static byte[] shareMenu(String address) {
        com.viitube.proxy.proto.ProtoWriter share = new com.viitube.proxy.proto.ProtoWriter();   // aeai
        share.writeBytes(1, formattedBytes(tr("Share")));
        share.writeBytes(2, iconBytes(ICON_SHARE));
        AndroidFullNextProto.ButtonEndpoint.ShareIntent intent = new AndroidFullNextProto.ButtonEndpoint.ShareIntent()
                .setType("text/plain")
                .setChooserTitle(tr("Share"))
                .addExtras(new AndroidFullNextProto.ButtonEndpoint.ShareIntent.Extra()
                        .setKey("android.intent.extra.TEXT").setValue(address));
        share.writeBytes(3, new AndroidFullNextProto.ButtonEndpoint().setShare(intent).toByteArray());
        com.viitube.proxy.proto.ProtoWriter menu = new com.viitube.proxy.proto.ProtoWriter();    // aeaj
        menu.writeBytes(1, rawField(66441108, share.toByteArray()));
        return rawField(66439850, menu.toByteArray());                                 // aeal
    }

    /** The addToPlaylistEndpoint of a NavigationEndpoint (acdz 69487224, abpa {videoId = 1}). */
    private static final int ADD_TO_PLAYLIST_ENDPOINT = 69487224;

    /**
     * A video's menu (menuRenderer aeal 66439850 -> aeaj {items = 1, each aeah 66441108 ->
     * aeai {text = 1, icon = 2, endpoint = 3}}): Save to playlist (the app's own dialog, which
     * lists the account's playlists) when signed in, and Share.
     */
    private static byte[] videoMenu(InnertubeEndpoint.Video video) {
        String videoId = video.id;
        String title = video.title;
        com.viitube.proxy.proto.ProtoWriter menu = new com.viitube.proxy.proto.ProtoWriter();    // aeaj
        if (YouTubeAuth.signedIn()) {
            com.viitube.proxy.proto.ProtoWriter save = new com.viitube.proxy.proto.ProtoWriter(); // aeai
            save.writeBytes(1, formattedBytes(tr("Save to playlist")));
            save.writeBytes(2, iconBytes(ICON_ADDTO));
            save.writeBytes(3, rawField(ADD_TO_PLAYLIST_ENDPOINT, stringField(1, videoId)));
            menu.writeBytes(1, rawField(66441108, save.toByteArray()));
        }
        com.viitube.proxy.proto.ProtoWriter share = new com.viitube.proxy.proto.ProtoWriter();   // aeai
        share.writeBytes(1, formattedBytes(tr("Share")));
        share.writeBytes(2, iconBytes(ICON_SHARE));
        share.writeBytes(3, shareEndpoint(videoId, title).toByteArray());
        menu.writeBytes(1, rawField(66441108, share.toByteArray()));
        if (!BlockList.own(video.channelId)) {
            menu.writeBytes(1, blockItem("Not interested", "v|" + videoId + "|" + title));
            if (!video.channelId.isEmpty() || !video.channel.isEmpty()) {
                menu.writeBytes(1, blockItem("Don't recommend channel",
                        "c|" + video.channelId + "|" + video.channel));
            }
        }
        return rawField(66439850, menu.toByteArray());
    }

    /** A menu item whose tap sends a BlockList token back to the proxy (see AccountActions). */
    private static byte[] blockItem(String label, String what) {
        com.viitube.proxy.proto.ProtoWriter item = new com.viitube.proxy.proto.ProtoWriter();    // aeai
        item.writeBytes(1, formattedBytes(tr(label)));
        item.writeBytes(2, iconBytes(ICON_CLOSE));
        com.viitube.proxy.proto.ProtoWriter endpoint = new com.viitube.proxy.proto.ProtoWriter(); // aemq
        endpoint.writeString(1, BlockList.TOKEN + what);      // as the comment's Delete item does
        item.writeBytes(3, rawField(PERFORM_COMMENT_ACTION, endpoint.toByteArray()));
        return rawField(66441108, item.toByteArray());
    }

    /** The post's text as runs, the linked ones opening their address. */
    private static VideoListProto.TextRuns postRuns(List<String[]> pieces) {
        VideoListProto.TextRuns runs = new VideoListProto.TextRuns();
        for (String[] piece : pieces) {
            VideoListProto.TextRuns.TextRun run = new VideoListProto.TextRuns.TextRun().setText(piece[0]);
            if (piece[1] != null) run.setNavigation(new AndroidFullNextProto.NavigationData().setUrl(piece[1]));
            runs.addRun(run);
        }
        return runs;
    }

    private static byte[] rawField(int field, byte[] value) {
        com.viitube.proxy.proto.ProtoWriter writer = new com.viitube.proxy.proto.ProtoWriter();
        writer.writeBytes(field, value);
        return writer.toByteArray();
    }

    /** FormattedString addp with one run. */
    private static byte[] formattedBytes(String text) {
        com.viitube.proxy.proto.ProtoWriter run = new com.viitube.proxy.proto.ProtoWriter();
        run.writeString(1, text);
        return rawField(1, run.toByteArray());
    }

    private static byte[] iconBytes(int iconType) {
        com.viitube.proxy.proto.ProtoWriter icon = new com.viitube.proxy.proto.ProtoWriter();
        icon.writeInt32(1, iconType);
        return icon.toByteArray();
    }

    /** "1.2M subscribers" from YouTube's label ("1.23M subscribers") or a plain number. */
    static String subscriberText(String subscribers) {
        if (subscribers == null || subscribers.trim().isEmpty()) return "";
        return shortCount(parseCount(subscribers), "subscribers");
    }

    // The playlist header's buttons (playlistHeaderRenderer aesr of 12.45.56, drawn by gbk).
    private static final int ICON_PLAYLIST_ADD = 46;
    private static final int ICON_OFFLINE_DOWNLOAD = 147;
    private static final int ICON_PLAY = 247;
    private static final int WATCH_ENDPOINT = 48687757;   // acdz {videoId 1, playlistId 2, index 3}
    private static final int LIKE_ENDPOINT = 63158558;    // acdz adqn {status 1, target 2}

    /**
     * The red play button floating over the header's edge (field 50: union aeso {95228729: adjm
     * {icon = 1, endpoint = 2, accessibility = 4}}, drawn by the app's fab controller dla; its
     * endpoint a watchEndpoint of the first video in the playlist). Field 47 is the share
     * button's endpoint, not this. For the signed-in
     * account the save toggle (field 45: union abxg {toggle afqg 79971800}), whose endpoints
     * like/removelike the playlist (adqn target adqq {playlistId = 2}). Watch later and Liked
     * videos are the account's own lists and have no save toggle.
     */
    private static void addPlaylistButtons(VideoListProto.Root.HeaderRender.VlHeader vl, String playlistId,
                                           PlaylistEndpoint.Playlist playlist) {
        if (!playlist.videos.isEmpty()) {
            com.viitube.proxy.proto.ProtoWriter watch = new com.viitube.proxy.proto.ProtoWriter();
            watch.writeString(1, playlist.videos.get(0).id);
            watch.writeString(2, playlistId);
            com.viitube.proxy.proto.ProtoWriter play = new com.viitube.proxy.proto.ProtoWriter(); // adjm
            play.writeBytes(1, iconBytes(ICON_PLAY));
            play.writeBytes(2, rawField(WATCH_ENDPOINT, watch.toByteArray()));
            play.writeBytes(4, stringField(1, tr("Play all")));
            vl.addRawField(50, rawField(95228729, play.toByteArray()));
            // playlistHeaderRenderer.playEndpoint (field 2, a NavigationEndpoint). The 11.01 client shows
            // its red play button only when this is set (PlaylistHeaderPresenter: playAllButton is
            // hidden while playEndpoint == null) and plays it on tap. Sent to every client: the
            // newer ones that do not read it skip the unknown field.
            vl.addRawField(2, rawField(WATCH_ENDPOINT, watch.toByteArray()));
        }
        if (YouTubeAuth.signedIn() && !playlistId.equals("WL") && !playlistId.equals("LL")) {
            com.viitube.proxy.proto.ProtoWriter toggle = new com.viitube.proxy.proto.ProtoWriter(); // afqg
            toggle.writeBytes(5, iconBytes(ICON_PLAYLIST_ADD));
            toggle.writeBytes(7, playlistLike(playlistId, 0));
            toggle.writeBytes(8, iconBytes(ICON_PLAYLIST_ADD));
            toggle.writeBytes(10, playlistLike(playlistId, 2));
            vl.addRawField(45, rawField(79971800, toggle.toByteArray()));
        }
    }

    /** likeEndpoint for a playlist: status 0 like, 2 remove the like. */
    private static byte[] playlistLike(String playlistId, int status) {
        com.viitube.proxy.proto.ProtoWriter like = new com.viitube.proxy.proto.ProtoWriter();     // adqn
        if (status != 0) like.writeInt32(1, status);
        like.writeBytes(2, stringField(2, playlistId));
        return rawField(LIKE_ENDPOINT, like.toByteArray());
    }

    private static byte[] stringField(int field, String value) {
        com.viitube.proxy.proto.ProtoWriter writer = new com.viitube.proxy.proto.ProtoWriter();
        writer.writeString(field, value);
        return writer.toByteArray();
    }

    /** VL... playlist page, with a continuation when more entries remain. */
    static byte[] playlist(String playlistId, PlaylistEndpoint.Playlist playlist) {
        VideoListProto.Root root = browseRoot();
        int total = Math.max(playlist.total, playlist.videos.size());
        String count = total + " videos";
        VideoListProto.Root.HeaderRender.VlHeader vl = new VideoListProto.Root.HeaderRender.VlHeader()
                .setId(playlistId).addName(browseRuns(playlist.title)).addVideoCount(browseRuns(count));
        if (!playlist.description.isEmpty()) vl.addDescription(browseRuns(playlist.description));
        vl.addOwner(browseAuthor(playlist.author, playlist.authorId))
                .addUnk11(new VideoListProto.Root.HeaderRender.VlHeader.Pb11().setInt1(1))
                .setPublic(1).addNavigationData(browseNavigation(playlistId, null, null))
                .addInlineProperty(browseRuns(count));
        addPlaylistButtons(vl, playlistId, playlist);
        VideoListProto.Root.HeaderRender header = new VideoListProto.Root.HeaderRender().addPlaylistHeader(vl);
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer.ContentEntry.ContentData.ContentActualData content = tabContent();
        content.addPlaylist(playlistData(playlistId, playlist.videos, 0));
        String next = playlist.hasMore ? "vtp1|pl|" + playlist.videos.size() + "|" + playlistId : "";
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer tabs =
                new VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer()
                        .addTab(tab("Playlist", playlist.title, true, 0, content, next));
        return finishBrowse(root, tabs, header);
    }

    /** Additional playlist entries returned for the playlist tab's continuation token. */
    static byte[] playlistContinuation(String playlistId, PlaylistEndpoint.Playlist playlist,
                                       int offset, int pageSize) {
        int from = Math.min(offset, playlist.videos.size());
        int to = Math.min(from + pageSize, playlist.videos.size());
        java.util.List<InnertubeEndpoint.Video> page = new java.util.ArrayList<InnertubeEndpoint.Video>(
                playlist.videos.subList(from, to));
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer.ContentEntry.ContentData.ContentActualData content = tabContent();
        content.addPlaylist(playlistData(playlistId, page, from));
        String next = playlist.hasMore ? "vtp1|pl|" + to + "|" + playlistId : "";
        VideoListProto.Root.ResponseBody.SingleColumnBrowseResultsRenderer.Tabs.TabRenderer.ContentEntry.ContentData data = sectionList(content, next);
        return new VideoListProto.Root().setContinuation(new VideoListProto.Root.ContinuationContents()
                .addSectionListContinuation(data)).toByteArray();
    }

    private static VideoListProto.PlaylistData playlistData(String playlistId,
            java.util.List<InnertubeEndpoint.Video> videos, int baseIndex) {
        VideoListProto.PlaylistData data = new VideoListProto.PlaylistData().setId(playlistId);
        for (int index = 0; index < videos.size(); index++) {
            InnertubeEndpoint.Video video = videos.get(index);
            int absoluteIndex = baseIndex + index;
            VideoListProto.PlaylistData.PlaylistVideo.Contents contents =
                    new VideoListProto.PlaylistData.PlaylistVideo.Contents().setId(video.id)
                            .addTitle(browseRuns(video.title))
                            .addIndex(browseRuns(Integer.toString(absoluteIndex + 1)))
                            .setThumbnail(browseThumbnails(hqThumbnail(video.id), 480, 360))
                            .setOwner(browseAuthor(video.channel, video.channelId))
                            .addLength(browseRuns(lengthText(video.duration)))
                            .addEndpoint(new VideoListProto.PlaylistData.PlaylistVideo.Contents.EndpointData()
                                    .addContent(new VideoListProto.PlaylistData.PlaylistVideo.Contents.EndpointData.EndpointDataContents()
                                            .setId(video.id).setPlaylistId(playlistId).setIndex(absoluteIndex)));
            contents.setRawMenu(videoMenu(video));
            data.addVideo(new VideoListProto.PlaylistData.PlaylistVideo().addContent(contents));
        }
        return data;
    }

    // ------------------------------------------------------------------ search (android_search)

    /** itemSectionRenderer.contents extension of the wide video card (videoWithContextRenderer). */
    private static final int FEED_VIDEO_RENDERER = 89018663;

    private static AndroidSearchProto.TextRuns searchRuns(String text) {
        return new AndroidSearchProto.TextRuns().addRun(new AndroidSearchProto.TextRuns.TextRun().setText(text));
    }

    private static AndroidSearchProto.Thumbnails searchThumbnails(String url, int width, int height) {
        return new AndroidSearchProto.Thumbnails().addThumb(new AndroidSearchProto.Thumbnails.Thumbnail()
                .setUrl(url).setWidth(width).setHeight(height));
    }

    private static AndroidSearchProto.AuthorData searchAuthor(String name, String channelId) {
        AndroidSearchProto.AuthorData.AuthorDataContent content = new AndroidSearchProto.AuthorData.AuthorDataContent()
                .setAuthorDisplayName(name);
        if (channelId != null && !channelId.isEmpty()) {
            content.setNavigation(new AndroidSearchProto.BrowseNavigation().addData(
                    new AndroidSearchProto.BrowseNavigation.BrowseData()
                            .setBrowseId(channelId).setCanonicalBaseUrl("/channel/" + channelId)));
        }
        return new AndroidSearchProto.AuthorData().setAc(content);
    }

    static AndroidSearchProto.CompactVideoRenderer searchVideo(InnertubeEndpoint.Video video, long now) {
        long views = parseCount(video.views);
        AndroidSearchProto.AuthorData author = searchAuthor(video.channel, video.channelId);
        return new AndroidSearchProto.CompactVideoRenderer()
                .setVideoId(video.id)
                .setThumblist(searchThumbnails(hqThumbnail(video.id), 480, 360))
                .setTitleData(searchRuns(video.title))
                .setPublishedTimeText(searchRuns(ageOf(video, now)))
                .setViewCountText(searchRuns(fullCount(views, "view", "views")))
                .setLengthText(searchRuns(lengthText(video.duration)))
                .setShortViewCounts(searchRuns(shortCount(views, "views")))
                .setShortAuthorData(author)
                .setLongAuthorData(author)
                .setNavData(new AndroidSearchProto.NavigationData().setNavProperties(
                        new AndroidSearchProto.NavigationData.NavData().setNavId(video.id)))
                .setAuthorAvatar(searchThumbnails(DEFAULT_AVATAR, 88, 88));
    }

    /** The channel cards YouTube mixes into the results. */
    private static AndroidSearchProto.ChannelRenderer searchChannel(InnertubeEndpoint.SearchChannel channel) {
        AndroidSearchProto.ChannelRenderer renderer = new AndroidSearchProto.ChannelRenderer()
                .setId(channel.id)
                .setName(searchRuns(channel.name))
                .setAvatar(searchThumbnails(avatarOrDefault(channel.avatar), 88, 88))
                .setAvatar2(searchThumbnails(avatarOrDefault(channel.avatar), 176, 176))
                .setNavigation(new AndroidSearchProto.BrowseNavigation().addData(
                        new AndroidSearchProto.BrowseNavigation.BrowseData()
                                .setBrowseId(channel.id)
                                .setCanonicalBaseUrl("/channel/" + channel.id)));
        String subscribers = subscriberText(channel.subscribers);
        if (!subscribers.isEmpty()) renderer.setSubCount(searchRuns(subscribers));
        if (!channel.handle.isEmpty()) renderer.setHandle(searchRuns(channel.handle));
        return renderer;
    }

    /** 14.38+: a playlist on the same wide card as a video; tapping it browses VL<id>. */
    private static VideoListProto.VideoWithContextRenderer widePlaylistCard(
            InnertubeEndpoint.SearchPlaylist playlist) {
        String url = PROXY_BASE + "playlist_thumb?v=" + encode(playlist.firstVideoId)
                + "&u=" + encode(playlist.thumbnail) + "&n=" + encode(playlist.count);
        String byline = playlist.author;
        if (!playlist.count.isEmpty()) {
            byline += (byline.isEmpty() ? "" : " \u00B7 ") + playlist.count + " videos";
        }
        VideoListProto.VideoWithContextRenderer card = new VideoListProto.VideoWithContextRenderer()
                .setTitle(browseRuns(playlist.title))
                .setByline(browseRuns(byline))
                .setThumbnail(new VideoListProto.Thumbnails().addThumb(
                        new VideoListProto.Thumbnails.Thumbnail().setUrl(url).setWidth(960).setHeight(540)));
        // Field 7 is the card's navigation endpoint: a browse here, not the video's watch.
        card.addRawField(7, browseNavigation("VL" + playlist.id, null, null).toByteArray());
        // Edge to edge like the Home cards (field 26, style 5; see wideCard).
        if (AppVersion.current().atLeast(15, 33)) card.addRawField(26, new byte[] {0x08, 0x05});
        return card;
    }

    private static String encode(String value) {
        try {
            return java.net.URLEncoder.encode(value, "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The playlist cards; tapping one opens the playlist with browse VL<id>. */
    private static AndroidSearchProto.PlaylistRenderer searchPlaylist(InnertubeEndpoint.SearchPlaylist playlist) {
        String thumbnail = !playlist.firstVideoId.isEmpty() ? hqThumbnail(playlist.firstVideoId)
                : !playlist.thumbnail.isEmpty() ? playlist.thumbnail : DEFAULT_AVATAR;
        AndroidSearchProto.AuthorData owner = searchAuthor(playlist.author, playlist.authorId);
        AndroidSearchProto.PlaylistRenderer renderer = new AndroidSearchProto.PlaylistRenderer()
                .setId(playlist.id)
                .setPlaylistName(searchRuns(playlist.title))
                .setThumbnail(searchThumbnails(thumbnail, 480, 360))
                .setSeparatedThumbnail(searchThumbnails(thumbnail, 480, 360))
                .setShortOwner(owner)
                .setLongOwner(owner)
                .setPlaylistBrowse(new AndroidSearchProto.BrowseNavigation().addData(
                        new AndroidSearchProto.BrowseNavigation.BrowseData().setBrowseId("VL" + playlist.id)))
                .setWebUrl("https://www.youtube.com/playlist?list=" + playlist.id);
        if (!playlist.count.isEmpty()) {
            String count = playlist.count + " videos";
            renderer.setVideoCount(searchRuns(count))
                    .setVideoCount2(searchRuns(count))
                    .setBareVideoCount(searchRuns(playlist.count));
        }
        return renderer;
    }

    private static AndroidSearchProto.Continuations searchContinuations(String token) {
        return new AndroidSearchProto.Continuations().addNext(
                new AndroidSearchProto.Continuations.NextContinuationData().setToken(token));
    }

    private static AndroidSearchProto.Root.Contents.SearchResults.SearchResultsContents
            .ItemSectionRender.ItemSectionRenderContents searchItem() {
        return new AndroidSearchProto.Root.Contents.SearchResults.SearchResultsContents
                .ItemSectionRender.ItemSectionRenderContents();
    }

    /**
     * One page of results: the channels and playlists YouTube found first, then the videos. The
     * token is what the app sends back when the last result is on screen; it is empty on the
     * last page, which ends the list.
     */
    static byte[] search(List<InnertubeEndpoint.Video> videos,
                         List<InnertubeEndpoint.SearchChannel> channels,
                         List<InnertubeEndpoint.SearchPlaylist> playlists,
                         long now, String continuationToken) {
        AndroidSearchProto.Root.Contents.SearchResults results = searchResults(videos, channels,
                playlists, now, continuationToken);
        return new AndroidSearchProto.Root().addContent(new AndroidSearchProto.Root.Contents()
                .addResultsContainer(results)).toByteArray();
    }

    /** The same page as an answer to a continuation request, which the app appends to the list. */
    static byte[] searchContinuation(List<InnertubeEndpoint.Video> videos, long now,
                                     String continuationToken) {
        AndroidSearchProto.Root.Contents.SearchResults results = searchResults(videos,
                new java.util.ArrayList<InnertubeEndpoint.SearchChannel>(),
                new java.util.ArrayList<InnertubeEndpoint.SearchPlaylist>(), now, continuationToken);
        return new AndroidSearchProto.Root().setContinuation(
                new AndroidSearchProto.Root.ContinuationContents().addSectionListContinuation(results))
                .toByteArray();
    }

    private static AndroidSearchProto.Root.Contents.SearchResults searchResults(
            List<InnertubeEndpoint.Video> videos,
            List<InnertubeEndpoint.SearchChannel> channels,
            List<InnertubeEndpoint.SearchPlaylist> playlists,
            long now, String continuationToken) {
        AndroidSearchProto.Root.Contents.SearchResults.SearchResultsContents.ItemSectionRender section =
                new AndroidSearchProto.Root.Contents.SearchResults.SearchResultsContents.ItemSectionRender();
        for (InnertubeEndpoint.SearchChannel channel : channels) {
            section.addContent(searchItem().addChannel(searchChannel(channel)));
        }
        for (InnertubeEndpoint.SearchPlaylist playlist : playlists) {
            if (AppVersion.current().hasWideVideoCards()) {
                section.addContent(searchItem().addRaw(FEED_VIDEO_RENDERER,
                        new EncodedProtoMessage(widePlaylistCard(playlist).toByteArray())));
            } else {
                section.addContent(searchItem().addPlaylist(searchPlaylist(playlist)));
            }
        }
        byte[] listShelf = LIST_SHELF.get();
        int position = 0;
        for (InnertubeEndpoint.Video video : videos) {
            if (AppVersion.current().hasWideVideoCards()) {
                section.addContent(searchItem().addRaw(FEED_VIDEO_RENDERER,
                        new EncodedProtoMessage(wideCardBytes(video, false, now, true))));
            } else {
                section.addContent(searchItem().addVideo(searchVideo(video, now)));
            }
            // v87: the Shorts shelf under the first result.
            if (++position == 1 && listShelf != null) {
                section.addContent(searchItem().addRaw(REEL_SHELF_RENDERER,
                        new EncodedProtoMessage(listShelf)));
            }
        }
        if (position == 0 && listShelf != null) {
            section.addContent(searchItem().addRaw(REEL_SHELF_RENDERER,
                    new EncodedProtoMessage(listShelf)));
        }
        AndroidSearchProto.Root.Contents.SearchResults results =
                new AndroidSearchProto.Root.Contents.SearchResults();
        results.addContent(new AndroidSearchProto.Root.Contents.SearchResults.SearchResultsContents()
                .addSection(section));
        if (continuationToken != null && !continuationToken.isEmpty()) {
            results.addContinuation(searchContinuations(continuationToken));
        }
        return results;
    }

    // ------------------------------------------------------------------ next (android_full_next)

    /** Addresses in a description: full links, "www." ones and bare "site.tld/path" ones. */
    private static final java.util.regex.Pattern LINK = java.util.regex.Pattern.compile(
            "(?i)\\b(?:https?://|www\\.)[^\\s<>\"]+|\\b[a-z0-9][a-z0-9.-]*\\.[a-z]{2,6}/[^\\s<>\"]*");

    /** A text cut into {piece, address} pairs; the address is null for plain text. */
    private static List<String[]> linkPieces(String text) {
        List<String[]> pieces = new java.util.ArrayList<String[]>();
        if (text == null) return pieces;
        java.util.regex.Matcher matcher = LINK.matcher(text);
        int last = 0;
        while (matcher.find()) {
            String link = matcher.group();
            // A sentence's full stop or a closing bracket after an address is not part of it.
            int end = link.length();
            while (end > 0 && ".,;:!?)]}'\"".indexOf(link.charAt(end - 1)) >= 0) end--;
            if (end == 0) continue;
            link = link.substring(0, end);
            int start = matcher.start();
            if (start > last) pieces.add(new String[]{text.substring(last, start), null});
            String url = link.toLowerCase(Locale.US).startsWith("http") ? link : "https://" + link;
            pieces.add(new String[]{link, url});
            last = start + link.length();
        }
        if (last < text.length() || pieces.isEmpty()) pieces.add(new String[]{text.substring(last), null});
        return pieces;
    }

    /**
     * A description as runs, with every address in it a run that opens the address when tapped
     * (urlEndpoint), the way YouTube's own descriptions are clickable.
     */
    private static AndroidFullNextProto.TextRuns linkedRuns(String text, boolean dark) {
        AndroidFullNextProto.TextRuns runs = new AndroidFullNextProto.TextRuns();
        for (String[] piece : linkPieces(text)) {
            AndroidFullNextProto.TextRuns.TextRun run = new AndroidFullNextProto.TextRuns.TextRun().setText(piece[0]);
            if (piece[1] != null) {
                run.setNavigation(new AndroidFullNextProto.NavigationData().setUrl(piece[1]));
            }
            runs.addRun(run);
        }
        return runs;
    }

    private static AndroidFullNextProto.TextRuns linkedRuns(String text) {
        return linkedRuns(text, true);
    }

    /** m:ss or h:mm:ss, not glued to other digits or colons. */
    private static final java.util.regex.Pattern TIMESTAMP = java.util.regex.Pattern.compile(
            "(?<![\\d:])(?:(\\d{1,2}):)?([0-5]?\\d):([0-5]\\d)(?![\\d:])");

    private static AndroidFullNextProto.TextRuns.TextRun white(
            AndroidFullNextProto.TextRuns.TextRun run, boolean dark) {
        return run;
    }

    /**
     * The sheet's description: addresses as in {@link #linkedRuns}, and timestamps as watch
     * endpoints of this video. 16.40.36 reads watchEndpoint field 7 (float) as the start second.
     */
    private static AndroidFullNextProto.TextRuns sheetRuns(String text, String videoId, boolean dark) {
        AndroidFullNextProto.TextRuns runs = new AndroidFullNextProto.TextRuns();
        for (String[] piece : linkPieces(text)) {
            if (piece[1] != null) {
                runs.addRun(new AndroidFullNextProto.TextRuns.TextRun().setText(piece[0])
                        .setNavigation(new AndroidFullNextProto.NavigationData().setUrl(piece[1])));
                continue;
            }
            java.util.regex.Matcher time = TIMESTAMP.matcher(piece[0]);
            int last = 0;
            while (time.find()) {
                if (time.start() > last) {
                    runs.addRun(white(new AndroidFullNextProto.TextRuns.TextRun()
                            .setText(piece[0].substring(last, time.start())), dark));
                }
                int seconds = (time.group(1) == null ? 0 : Integer.parseInt(time.group(1)) * 3600)
                        + Integer.parseInt(time.group(2)) * 60 + Integer.parseInt(time.group(3));
                com.viitube.proxy.proto.ProtoWriter watch = new com.viitube.proxy.proto.ProtoWriter();
                watch.writeString(1, videoId);
                watch.writeFixed32(7, Float.floatToIntBits(seconds));
                com.viitube.proxy.proto.ProtoWriter endpoint = new com.viitube.proxy.proto.ProtoWriter();
                endpoint.writeBytes(WATCH_ENDPOINT, watch.toByteArray());
                runs.addRun(new AndroidFullNextProto.TextRuns.TextRun().setText(time.group())
                        .addRawField(5, endpoint.toByteArray()));
                last = time.end();
            }
            if (last < piece[0].length()) {
                runs.addRun(white(new AndroidFullNextProto.TextRuns.TextRun()
                        .setText(piece[0].substring(last)), dark));
            }
        }
        return runs;
    }

    /** The same for the browse answers (a channel's About description). */
    private static VideoListProto.TextRuns linkedBrowseRuns(String text) {
        VideoListProto.TextRuns runs = new VideoListProto.TextRuns();
        for (String[] piece : linkPieces(text)) {
            VideoListProto.TextRuns.TextRun run = new VideoListProto.TextRuns.TextRun().setText(piece[0]);
            if (piece[1] != null) run.setNavigation(new AndroidFullNextProto.NavigationData().setUrl(piece[1]));
            runs.addRun(run);
        }
        return runs;
    }

    private static AndroidFullNextProto.TextRuns nextRunsBold(String text) {
        return new AndroidFullNextProto.TextRuns().addRun(
                new AndroidFullNextProto.TextRuns.TextRun().setText(text).setBold(1));
    }

    /** A bold run in YouTube's subscribe red (#CC0000). */
    private static AndroidFullNextProto.TextRuns nextRunsBoldRed(String text) {
        return new AndroidFullNextProto.TextRuns().addRun(
                new AndroidFullNextProto.TextRuns.TextRun().setText(text).setBold(1).setColor(0xFFCC0000));
    }

    /** Whether the signed-in account owns this channel (no subscribe button there). */
    private static boolean ownChannel(String channelId) {
        return YouTubeAuth.signedIn() && channelId != null && !channelId.isEmpty()
                && channelId.equals(YouTubeAuth.ownChannel());
    }

    private static AndroidFullNextProto.TextRuns nextRuns(String text) {
        return new AndroidFullNextProto.TextRuns().addRun(new AndroidFullNextProto.TextRuns.TextRun().setText(text));
    }

    private static AndroidFullNextProto.Thumbnails nextThumbnails(String url, int width, int height) {
        return new AndroidFullNextProto.Thumbnails().addThumb(new AndroidFullNextProto.Thumbnails.Thumbnail()
                .setUrl(url).setWidth(width).setHeight(height));
    }

    private static AndroidFullNextProto.BrowseNavigation nextChannelNavigation(String channelId) {
        return new AndroidFullNextProto.BrowseNavigation().addData(
                new AndroidFullNextProto.BrowseNavigation.BrowseData()
                        .setBrowseId(channelId).setCanonicalBaseUrl("/channel/" + channelId));
    }

    static AndroidFullNextProto.CompactVideoRenderer nextVideo(InnertubeEndpoint.Video video, long now) {
        long views = parseCount(video.views);
        AndroidFullNextProto.AuthorData.AuthorDataContent content =
                new AndroidFullNextProto.AuthorData.AuthorDataContent().setAuthorDisplayName(video.channel);
        if (!video.channelId.isEmpty()) content.setNavigation(nextChannelNavigation(video.channelId));
        AndroidFullNextProto.AuthorData author = new AndroidFullNextProto.AuthorData().setAc(content);
        return new AndroidFullNextProto.CompactVideoRenderer()
                .setVideoId(video.id)
                .setThumblist(nextThumbnails(hqThumbnail(video.id), 480, 360))
                .setTitleData(nextRuns(video.title))
                .setPublishedTimeText(nextRuns(ageOf(video, now)))
                .setViewCountText(nextRuns(fullCount(views, "view", "views")))
                .setLengthText(nextRuns(lengthText(video.duration)))
                .setShortViewCounts(nextRuns(shortCount(views, "views")))
                .setShortAuthorData(author)
                .setLongAuthorData(author)
                .setNavData(new AndroidFullNextProto.NavigationData().setNavProperties(
                        new AndroidFullNextProto.NavigationData.NavData().setNavId(video.id)))
                .setAuthorAvatar(nextThumbnails(avatarOrDefault(video.channelAvatar), 88, 88));
    }

    /** The playlist a video is being played as part of, as the queue of the watch page. */
    static final class Queue {
        String playlistId = "";
        String title = "";
        /** Whose playlist it is, for the line under its name. */
        String author = "";
        /** Which entry is playing, counted from zero. */
        int index;
        int total;
        final List<InnertubeEndpoint.Video> videos = new java.util.ArrayList<InnertubeEndpoint.Video>();

        /** The entry after the one playing, which is what autoplay moves on to. */
        int next() {
            return index + 1 < videos.size() ? index + 1 : -1;
        }
    }

    /**
     * A watch endpoint. With a playlist it also carries which entry of it this is, so the app
     * asks /next for the same queue again and keeps playing down the list.
     */
    private static AndroidFullNextProto.WatchNavigation watchNavigation(String videoId,
                                                                       String playlistId, int index) {
        AndroidFullNextProto.WatchNavigation.WatchData data =
                new AndroidFullNextProto.WatchNavigation.WatchData().setVideoId(videoId);
        if (playlistId != null && !playlistId.isEmpty()) {
            data.setPlaylistId(playlistId).setIndex(index);
        }
        return new AndroidFullNextProto.WatchNavigation().setWatchProperties(data);
    }

    /** The queue of the playlist: the app plays its way down this list on its own. */
    private static AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults.PlaylistPanel
            playlistPanel(Queue queue, long now) {
        AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults.PlaylistPanel
                .PlaylistPanelRenderer panel = new AndroidFullNextProto.Root.Contents
                .SingleColumnWatchNextResults.PlaylistPanel.PlaylistPanelRenderer()
                        .setTitle(queue.title)
                        .setTitleText(nextRuns(queue.title))
                        .setPlaylistId(queue.playlistId)
                        .setCurrentIndex(queue.index)
                        .setTotalVideos(Math.max(queue.total, queue.videos.size()));
        int total = Math.max(queue.total, queue.videos.size());
        String byline = total + (total == 1 ? " video" : " videos")
                + (queue.author.isEmpty() ? "" : " \u00b7 " + queue.author);
        panel.setShortByline(nextRuns(byline)).setLongByline(nextRuns(byline));
        for (int i = 0; i < queue.videos.size(); i++) {
            InnertubeEndpoint.Video video = queue.videos.get(i);
            AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults.PlaylistPanel
                    .PlaylistPanelRenderer.Items.PlaylistPanelVideoRenderer entry =
                    new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults.PlaylistPanel
                            .PlaylistPanelRenderer.Items.PlaylistPanelVideoRenderer()
                            .setVideoId(video.id)
                            .setTitle(nextRuns(video.title))
                            .setThumbnail(nextThumbnails(hqThumbnail(video.id), 480, 360))
                            .setByline(nextRuns(video.channel))
                            .setLength(nextRuns(lengthText(video.duration)))
                            .setNavData(watchNavigation(video.id, queue.playlistId, i));
            if (i == queue.index) entry.setSelected(1);
            panel.addItem(new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                    .PlaylistPanel.PlaylistPanelRenderer.Items().addVideo(entry));
        }
        return new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults.PlaylistPanel()
                .addPanel(panel);
    }

    /**
     * What the app plays when this video ends. The set it reads is the one whose mode is 1: the
     * endpoint in field 2 for AUTOPLAY, in field 3 for the next button, and the one wrapped in
     * field 5 for AUTONAV, which is the move the app makes by itself.
     */
    private static AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults.Autoplay
            autoplaySet(String videoId) {
        // The next button steps to the video that would autoplay (the first related one), so the
        // forward arrow beside play is there on every video, not only inside a list - which is how
        // YouTube drew it. There is nothing before a video outside a list, so no previous button.
        AndroidFullNextProto.WatchNavigation target = watchNavigation(videoId, "", 0);
        return autoplay(newSet().setAutoplayVideo(target)
                .setNextButtonVideo(target).setAutonavVideo(autonav(target)));
    }

    /** The playlist being played: what comes next, and the buttons that step through it. */
    private static AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults.Autoplay
            queueSet(Queue queue) {
        AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults.Autoplay.AutoplayRenderer
                .AutoplaySet set = newSet();
        if (queue.next() >= 0) {
            AndroidFullNextProto.WatchNavigation next = watchNavigation(
                    queue.videos.get(queue.next()).id, queue.playlistId, queue.next());
            set.setAutoplayVideo(next).setNextButtonVideo(next).setAutonavVideo(autonav(next));
        }
        if (queue.index > 0) {
            set.setPreviousButtonVideo(watchNavigation(queue.videos.get(queue.index - 1).id,
                    queue.playlistId, queue.index - 1));
        }
        return autoplay(set);
    }

    private static AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults.Autoplay
            .AutoplayRenderer.AutoplaySet newSet() {
        return new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .Autoplay.AutoplayRenderer.AutoplaySet().setMode(1);
    }

    private static AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults.Autoplay
            .AutoplayRenderer.AutoplaySet.Autonav autonav(AndroidFullNextProto.WatchNavigation target) {
        return new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults.Autoplay
                .AutoplayRenderer.AutoplaySet.Autonav()
                        .addVideo(new AndroidFullNextProto.Root.Contents
                                .SingleColumnWatchNextResults.Autoplay.AutoplayRenderer
                                .AutoplaySet.Autonav.AutonavVideo().setNavData(target));
    }

    private static AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults.Autoplay
            autoplay(AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults.Autoplay
                    .AutoplayRenderer.AutoplaySet set) {
        return new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults.Autoplay()
                .addAutoplay(new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                        .Autoplay.AutoplayRenderer().addSet(set).setCountDownSecs(AUTOPLAY_SECONDS));
    }

    /**
     * "Up next" with the Autoplay switch on its right, as the header above the related videos.
     * The switch itself is the app's own: it draws a toggleButtonRenderer as a Switch and reads
     * and writes its autonav setting with it, so only the name of the switch is sent.
     */
    /**
     * The line the comments start with, which is what sets them apart from the related videos
     * above them. It belongs to the section itself (itemSectionHeaderRenderer), so it stays with
     * the comments however the list is scrolled.
     */
    private static AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
            .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer.Header
            commentsTitleHeader() {
        return new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer
                .Header().addSectionHeader(new AndroidFullNextProto.Root.Contents
                        .SingleColumnWatchNextResults.SingleColumnWatchNextResultsContents.Results
                        .ResultsContents.ItemSectionRenderer.Header.ItemSectionHeaderRenderer()
                                .setTitle(nextRuns(tr("Comments"))));
    }

    private static AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
            .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer.Header
            commentsHeader(String videoId, boolean newest) {
        return new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer
                .Header().setRaw(commentsHeaderRenderer(videoId, newest));
    }

    /**
     * The comments' header with its sort menu: commentsHeaderRenderer acfr (ext 105977417 of the
     * section header union) {title = 1, sortMenu = 3 (union acfh {sortFilterSubMenuRenderer
     * afkc 76818770})}. The menu's items (afkb) carry reloadContinuationData (field 3, union afkd
     * {60487319: afad {continuation = 1}}): choosing one makes the app ask /next with that token
     * and replace the comments with the answer (commentsReload).
     */
    private static byte[] commentSortMenu(String videoId, boolean newest) {
        com.viitube.proxy.proto.ProtoWriter menu = new com.viitube.proxy.proto.ProtoWriter();   // afkc
        String[] labels = {tr("Top comments"), tr("Newest first")};
        for (int i = 0; i < 2; i++) {
            com.viitube.proxy.proto.ProtoWriter reload = new com.viitube.proxy.proto.ProtoWriter(); // afad
            reload.writeString(1, YoutubeiEndpoint.commentsSortToken(videoId, i == 1));
            com.viitube.proxy.proto.ProtoWriter item = new com.viitube.proxy.proto.ProtoWriter();   // afkb
            item.writeString(1, labels[i]);
            if ((i == 1) == newest) item.writeBool(2, true);
            item.writeBytes(3, rawField(60487319, reload.toByteArray()));
            menu.writeBytes(1, item.toByteArray());
        }
        menu.writeString(2, tr("Sort by"));
        return menu.toByteArray();
    }

    /** A one-item sort menu that does nothing when chosen (the header's top-right anchor needs an item to show). */
    private static byte[] openMenu(byte[] open) {
        com.viitube.proxy.proto.ProtoWriter menu = new com.viitube.proxy.proto.ProtoWriter();
        com.viitube.proxy.proto.ProtoWriter item = new com.viitube.proxy.proto.ProtoWriter();
        item.writeString(1, tr("Comments"));
        menu.writeBytes(1, item.toByteArray());
        menu.writeString(2, tr("Comments"));
        return menu.toByteArray();
    }

    // --- 15.33.34: the comments box, its panel and the replies panel (all from the app's own
    // classes: showEngagementPanelEndpoint, engagementPanelSectionListRenderer, ...) ---
    private static final int SHOW_ENGAGEMENT_PANEL = 138681778;   // ShowEngagementPanelEndpoint
    private static final int PANEL_UNION = 138681066;             // axsw -> axte (the panel)
    private static final int PANEL_TITLE_HEADER = 138681548;      // axtc -> axti
    private static final int PANEL_SECTION_LIST = 49399797;       // axta -> sectionListRenderer
    private static final int BUTTON_RENDERER = 65153809;
    private static final int CREATE_COMMENT_ENDPOINT = 68212148;  // {createCommentParams = 1}
    private static final int CREATE_COMMENT_REPLY_ENDPOINT = 66712070;  // {createReplyParams = 1} (read from 15.33: field 1 string)
    private static final int ICON_CLOSE = 215;
    private static final int PANEL_DRAGGABLE_FIELD = 13;      // 16.40.36 Larav.k enum read by Lnxb.v()
    private static final int PANEL_DRAGGABLE_VALUE = 1;
    static final String COMMENTS_PANEL_ID = "comment-item-section";
    static final String DESCRIPTION_PANEL_ID = "engagement-panel-structured-description";

    private static byte[] descriptionPanel(InnertubeEndpoint.Video video, String dateText, long likes, long views,
                                          boolean dark) {
        String stats = (likes > 0 ? shortNumber(likes) : "0") + " " + tr("Likes")
                + "   \u2022   " + (views > 0 ? shortCount(views, "views") : "0 Views")
                + (dateText.isEmpty() ? "" : "   \u2022   " + dateText);

        AndroidFullNextProto.SlimVideoDescriptionRenderer description =
                new AndroidFullNextProto.SlimVideoDescriptionRenderer();
        if (AppVersion.current().atLeast(16, 19)) {
            // Header and body in one string: the app puts a blank line between the subtitle and
            // the description fields, which left too wide a gap under the divider.
            AndroidFullNextProto.TextRuns all = columnHeader(video, dateText, likes, views, dark);
            if (!video.description.isEmpty()) {
                all.addRun(new AndroidFullNextProto.TextRuns.TextRun().setText("\n"));
                for (AndroidFullNextProto.TextRuns.TextRun run
                        : sheetRuns(video.description, video.id, dark).getRunList()) {
                    all.addRun(run);
                }
            }
            description.setDescription(all);
        } else {
            description.setExpandedSubtitle(nextRunsBold(video.title + "\n\n" + stats));
            if (!video.description.isEmpty()) description.setDescription(linkedRuns(video.description, dark));
        }

        // 16.19+: slim_video_description belongs to a slimVideoMetadataSectionRenderer (its
        // presenter Lnrm reads that section's controller, Loqa), not to an item section, and it
        // draws its text only when the section starts expanded (field 8, or extension 239610506).
        if (AppVersion.current().atLeast(16, 19)) {
            com.viitube.proxy.proto.RawFieldsMessage slimSection =
                    new com.viitube.proxy.proto.RawFieldsMessage()
                            .addMessage(1, rendererContainer(217570036, description))
                            .addString(2, video.id)
                            .addBool(8, true)
                            .addBool(239610506, true);
            return panel(DESCRIPTION_PANEL_ID, tr("Description"), "", null,
                    sectionListOf(listEntry().addRaw(SLIM_VIDEO_METADATA_SECTION, slimSection)));
        }
        return panel(DESCRIPTION_PANEL_ID, tr("Description"), "", null,
                sectionListOf(listEntry().addItemSectionRender(nextSection().addContent(
                        nextSectionContents().addRaw(217570036, description)))));
    }

    private static final int LABEL_GREY = 0xFFAAAAAA;

    /**
     * 16.19+: title, likes / views / date in three text columns, then a drawn divider. A text
     * stand-in for YouTube's factoid row; centring is estimated, so it can drift with the font.
     */
    private static AndroidFullNextProto.TextRuns columnHeader(InnertubeEndpoint.Video video,
                                                              String dateText, long likes, long views,
                                                              boolean dark) {
        String day = dateText;
        String year = tr("Date");
        String published = video.published == null ? "" : video.published;
        if (published.matches("\\d{4}-\\d{2}-\\d{2}.*")) {
            int month = Integer.parseInt(published.substring(5, 7));
            if (month >= 1 && month <= 12) {
                day = Integer.parseInt(published.substring(8, 10)) + " "
                        + new java.text.DateFormatSymbols(Locale.US).getShortMonths()[month - 1];
                year = published.substring(0, 4);
            }
        }
        String values = row(likes > 0 ? shortNumber(likes) : "0",
                String.format(Locale.US, "%,d", Math.max(0, views)), day);
        String labels = row(tr("Likes"), tr("Views"), year);
        StringBuilder divider = new StringBuilder();
        for (int i = 0; i < 37; i++) divider.append('\u2500');
        return new AndroidFullNextProto.TextRuns()
                .addRun(white(new AndroidFullNextProto.TextRuns.TextRun()
                        .setText(video.title + "\n\n").setBold(1), dark))
                .addRun(white(new AndroidFullNextProto.TextRuns.TextRun()
                        .setText(values + "\n").setBold(1), dark))
                .addRun(new AndroidFullNextProto.TextRuns.TextRun().setText(labels + "\n").setColor(LABEL_GREY))
                .addRun(new AndroidFullNextProto.TextRuns.TextRun().setText(divider.toString()).setColor(0x40AAAAAA));
    }

    /** Column centres in digit widths, measured from YouTube's sheet (about 45 digits wide). */
    private static final double[] COLUMN_CENTRES = {6.9, 22.0, 38.9};

    /** One line with each text centred on its column. */
    private static String row(String... texts) {
        StringBuilder out = new StringBuilder();
        double cursor = 0;
        for (int i = 0; i < texts.length; i++) {
            double gap = Math.max(i == 0 ? 0 : 1, COLUMN_CENTRES[i] - textWidth(texts[i]) / 2 - cursor);
            int wide = (int) gap;
            int narrow = (int) Math.round((gap - wide) / 0.44);
            for (int n = 0; n < wide; n++) out.append('\u2007');
            for (int n = 0; n < narrow; n++) out.append('\u00a0');
            out.append(texts[i].replace(' ', '\u00a0'));
            cursor += wide + narrow * 0.44 + textWidth(texts[i]);
        }
        return out.toString();
    }

    private static final String WIDTH_CHARS = "0123456789 .,KMBLVDNJFASOikesacvwyonulpbrgt";
    private static final double[] WIDTHS = {1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0.44, 0.47, 0.35, 1.12, 1.55, 1.11, 0.96, 1.13, 1.17, 1.27, 0.98, 0.98, 1.16, 1.06, 1.23, 0.43, 0.9, 0.94, 0.92, 0.97, 0.93, 0.86, 1.34, 0.84, 1.02, 0.98, 0.98, 0.43, 1.0, 1.0, 0.6, 1.0, 0.58};

    /** Approximate Roboto width in digit widths. */
    private static double textWidth(String text) {
        double width = 0;
        for (int i = 0; i < text.length(); i++) {
            int at = WIDTH_CHARS.indexOf(text.charAt(i));
            width += at >= 0 ? WIDTHS[at] : Character.isUpperCase(text.charAt(i)) ? 1.12 : 0.93;
        }
        return width;
    }

    /** A showEngagementPanelEndpoint carrying its panel: {panelIdentifier = 1, panel = 2}. */
    private static byte[] showPanel(String id, byte[] panel) {
        com.viitube.proxy.proto.ProtoWriter endpoint = new com.viitube.proxy.proto.ProtoWriter();
        endpoint.writeString(1, id);
        endpoint.writeBytes(2, rawField(PANEL_UNION, panel));
        return rawField(SHOW_ENGAGEMENT_PANEL, endpoint.toByteArray());
    }

    /** engagementPanelSectionListRenderer: id = 1, header = 2, content = 3. */
    private static byte[] panel(String id, String title, String count, byte[] sortMenu,
                                byte[] sectionList) {
        com.viitube.proxy.proto.ProtoWriter header = new com.viitube.proxy.proto.ProtoWriter(); // axti
        header.writeBytes(1, formattedBytes(title));
        if (count != null && !count.isEmpty()) header.writeBytes(2, formattedBytes(count));
        if (sortMenu != null) header.writeBytes(3, rawField(76818770, sortMenu));
        // The comments panel has its own close affordance in the client. Sending another
        // header close button adds an unwanted white X; keep the proxy close button for
        // the Description panel, where it is needed.
        // 16.x and newer: the panel header has its own close button (two X otherwise).
        if (!COMMENTS_PANEL_ID.equals(id) && AppVersion.current().major < 16) {
            com.viitube.proxy.proto.ProtoWriter close = new com.viitube.proxy.proto.ProtoWriter();  // avpo
            close.writeBytes(8, iconBytes(ICON_CLOSE));
            header.writeBytes(6, rawField(BUTTON_RENDERER, close.toByteArray()));
        }
        com.viitube.proxy.proto.ProtoWriter panel = new com.viitube.proxy.proto.ProtoWriter();  // axte
        panel.writeString(1, id);
        int headerExt = PANEL_TITLE_HEADER;   // debug chooser: Settings -> Layout -> panel header
        Config cfg = Config.peek();
        if (cfg != null) {
            try {
                headerExt = Integer.parseInt(cfg.getString(COMMENTS_PANEL_ID.equals(id)
                        ? "comments_header_type" : "desc_header_type", String.valueOf(PANEL_TITLE_HEADER)));
            } catch (NumberFormatException ignored) { }
        }
        panel.writeBytes(2, rawField(headerExt, header.toByteArray()));
        panel.writeBytes(3, rawField(PANEL_SECTION_LIST, sectionList));
        // 16.x: the client draws the drag handle and the rounded top corners of an engagement
        // panel only when Lnxb.v() is true, and with the experiment flag off that needs panel
        // field 13 (enum, hasbit 10) == 1. With it absent (0) the panel has no handle and cannot
        // be dragged. Larav field 4 (Laras) must stay unset: its enum value 2 forces false.
        if (AppVersion.current().major == 16) {
            panel.writeInt32(PANEL_DRAGGABLE_FIELD, PANEL_DRAGGABLE_VALUE);
        }
        return panel.toByteArray();
    }

    private static byte[] sectionListOf(
            AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                    .SingleColumnWatchNextResultsContents.Results.ResultsContents entry) {
        com.viitube.proxy.proto.ProtoWriter list = new com.viitube.proxy.proto.ProtoWriter();   // bfcg
        list.writeBytes(1, entry.toByteArray());
        return list.toByteArray();
    }

    /**
     * Build the collapsed watch-page preview in the dedicated comments_header renderer.
     * This is the only 15.33.34 presenter that owns the header's compact avatar/text row;
     * commentThreadRenderer belongs to the full comment list and adds the author/time/replies UI.
     */
    private static byte[] commentsPreviewSimpleboxPayload(String picture, String previewText,
                                                            byte[] openPanel) {
        return commentsPreviewSimpleboxPayload(picture, previewText, openPanel, false);
    }

    private static byte[] commentsPreviewSimpleboxPayload(String picture, String previewText,
                                                            byte[] openPanel, boolean stock) {
        // The preview is built by the same row builder as the "Add a public reply..." input (24 px
        // avatar, one text line) but stays a separate thing: it gets its own avatar mode (raw 3,
        // PREVIEW_SIMPLEBOX_STYLE) instead of the reply box's raw 2, so the patched client reads the
        // preview-owned dimensions (simplebox_av_*, simplebox_margin_*) and reply_avatar_size /
        // reply_layout_margin_left stay reply-only. Tap = open the comments panel (no submit button).
        // Stock client (no patch): default mode, or raw 2 when the "small avatar" style is chosen.
        int style = !stock ? PREVIEW_SIMPLEBOX_STYLE : (smallAvatarWanted ? REPLY_SIMPLEBOX_STYLE : -1);
        return simpleboxRow(picture, previewText, style, null, openPanel);
    }

    /**
     * One commentSimpleboxRenderer row, shared by the reply input and the collapsed preview:
     * field 12 = avatar mode (omitted when negative), 3 = the 24 px avatar of the reply input,
     * 4 = the text line, 1 = optional submit button, 5 = optional tap endpoint.
     */
    private static byte[] simpleboxRow(String picture, String text, int style, byte[] button,
                                       byte[] tapEndpoint) {
        com.viitube.proxy.proto.ProtoWriter box = new com.viitube.proxy.proto.ProtoWriter();
        if (button != null) box.writeBytes(1, button);
        if (style >= 0) box.writeInt32(12, style);
        // 24 px picture in the two small-avatar modes; the stock default mode draws 40dp, so 48 px.
        int px = style == PREVIEW_SIMPLEBOX_STYLE || style == REPLY_SIMPLEBOX_STYLE ? REPLY_ROW_AVATAR_PX : 48;
        box.writeBytes(3, browseThumbnails(avatarOrDefault(picture), px, px).toByteArray());
        box.writeBytes(4, formattedBytes(text));
        if (tapEndpoint != null) box.writeBytes(5, tapEndpoint);
        return box.toByteArray();
    }

    private static byte[] simplebox(String picture, String placeholder, String createParams,
                                    byte[] tapEndpoint) {
        return rawField(93764576, simpleboxPayload(picture, placeholder, createParams, tapEndpoint));
    }

    /**
     * The "Add a public reply..." box of the replies panel: the 24 dp avatar style (field 12 = 2,
     * as in the screenshot where it is smaller than the parent's avatar) and a submit button that
     * runs createCommentReplyEndpoint instead of the new-comment endpoint.
     */
    private static byte[] replyBoxPayload(String picture, String placeholder, String replyParams) {
        byte[] button = null;
        if (replyParams != null && !replyParams.isEmpty()) {
            com.viitube.proxy.proto.ProtoWriter create = new com.viitube.proxy.proto.ProtoWriter();
            create.writeString(1, replyParams);
            com.viitube.proxy.proto.ProtoWriter b = new com.viitube.proxy.proto.ProtoWriter();
            b.writeBytes(7, rawField(CREATE_COMMENT_REPLY_ENDPOINT, create.toByteArray()));
            button = rawField(BUTTON_RENDERER, b.toByteArray());
        }
        return simpleboxRow(picture, placeholder, REPLY_SIMPLEBOX_STYLE, button, null);
    }

    private static byte[] simpleboxPayload(String picture, String placeholder, String createParams,
                                           byte[] tapEndpoint) {
        com.viitube.proxy.proto.ProtoWriter box = new com.viitube.proxy.proto.ProtoWriter();
        if (tapEndpoint == null && createParams != null && !createParams.isEmpty()) {
            com.viitube.proxy.proto.ProtoWriter create = new com.viitube.proxy.proto.ProtoWriter();
            create.writeString(1, createParams);
            com.viitube.proxy.proto.ProtoWriter button = new com.viitube.proxy.proto.ProtoWriter();
            button.writeBytes(7, rawField(CREATE_COMMENT_ENDPOINT, create.toByteArray()));
            box.writeBytes(1, rawField(BUTTON_RENDERER, button.toByteArray()));
        }
        box.writeBytes(3, browseThumbnails(avatarOrDefault(picture), 48, 48).toByteArray());
        box.writeBytes(4, formattedBytes(placeholder));
        if (tapEndpoint != null) box.writeBytes(5, tapEndpoint);
        return box.toByteArray();
    }

    /** The comments header as the older apps and the panel's own list draw it. */
    private static byte[] commentsHeaderRenderer(String videoId, boolean newest) {
        boolean panelList = AppVersion.current().hasNativeDownload();
        com.viitube.proxy.proto.ProtoWriter header = new com.viitube.proxy.proto.ProtoWriter();     // acfr
        if (!panelList) {
            header.writeBytes(1, formattedBytes(tr("Comments")));
            // The heading the app draws: title = 10, the count beside it = 11.
            header.writeBytes(10, formattedBytes(tr("Comments")));
            String count = InnertubeEndpoint.commentsCount(videoId);
            if (!count.isEmpty()) header.writeBytes(11, formattedBytes(count));
        }
        if (YouTubeAuth.signedIn()) {
            // "Add a public comment..." with the account's picture: createRenderer = 2.
            String photo = YouTubeAuth.accountPhoto();
            if (panelList) {
                header.writeBytes(2, simplebox(photo, tr("Add a public comment..."),
                        InnertubeEndpoint.createCommentParams(videoId), null));
            } else {
                com.viitube.proxy.proto.ProtoWriter box = new com.viitube.proxy.proto.ProtoWriter();  // acfi
                box.writeBytes(3, browseThumbnails(avatarOrDefault(photo), 88, 88).toByteArray());
                box.writeBytes(4, formattedBytes(tr("Add a public comment...")));
                header.writeBytes(2, rawField(93764576, box.toByteArray()));
            }
        }
        if (!panelList) header.writeBytes(3, rawField(76818770, commentSortMenu(videoId, newest)));
        return rawField(105977417, header.toByteArray());
    }

    /**
     * comments_header acfr for the collapsed watch-page section. Fields 10/11 are the 15.33+
     * title/count pair; fields 1/3 retain the older title/sort fields for the app's shared header
     * presenter. Field 2 is the dedicated commentSimpleboxRenderer slot (avatar + one text line).
     */
    /** Empty sort-menu payload keeps the client's decorative chevron visible without exposing
     * sort actions. The collapsed-preview chevron is cosmetic; sorting remains available only
     * inside the expanded comments panel. */
    private static byte[] cosmeticCommentsChevronMenu() {
        // The client only shows the header's top-right anchor (the chevron) when the sort menu has
        // at least one item (see openMenu). One already-selected item with no reload endpoint:
        // choosing it does nothing, so the preview section is never replaced by a comments reload.
        com.viitube.proxy.proto.ProtoWriter menu = new com.viitube.proxy.proto.ProtoWriter();
        com.viitube.proxy.proto.ProtoWriter item = new com.viitube.proxy.proto.ProtoWriter();   // afkb
        item.writeString(1, tr("Top comments"));
        item.writeBool(2, true);
        menu.writeBytes(1, item.toByteArray());
        menu.writeString(2, tr("Sort by"));
        // The menu's icon field (sortFilterSubMenuRenderer.icon): without it the 16.40 client draws
        // its sliders icon. 775 = EXPAND_MORE, 662 = EXPAND_ALL, 844 = YT_OUTLINE_CHEVRON_EXPAND_24.
        if (chevronIcon > 0) menu.writeBytes(3, iconBytes(chevronIcon));
        return menu.toByteArray();
    }

    private static byte[] commentsPreviewHeaderRenderer(String videoId, boolean newest,
                                                         String count, String picture, String previewText,
                                                         byte[] openPanel) {
        return commentsPreviewHeaderRenderer(videoId, newest, count, picture, previewText, openPanel, false);
    }

    /** Set for the "headerChevron" box style: the stock header with the chevron as well. */
    private static volatile boolean chevronWanted;
    private static volatile int chevronIcon;
    private static volatile boolean smallAvatarWanted;

    /** stock = no client patch: default simplebox style (stock avatar size, 12sp grey caption text
     * from comments_header.xml) and no cosmetic chevron menu. */
    private static byte[] commentsPreviewHeaderRenderer(String videoId, boolean newest,
                                                         String count, String picture, String previewText,
                                                         byte[] openPanel, boolean stock) {
        com.viitube.proxy.proto.ProtoWriter header = new com.viitube.proxy.proto.ProtoWriter();
        // 17.x with the small avatar: the client indents that avatar row (84793: avatar at ~54 px,
        // title at 0), so the title gets one em space (about the same width) to line the group up.
        boolean indentTitle = stock && smallAvatarWanted && AppVersion.current().major >= 17;
        byte[] title = formattedBytes((indentTitle ? "\u2003" : "") + tr("Comments"));
        header.writeBytes(1, title);
        header.writeBytes(10, title);
        if (count != null && !count.isEmpty()) header.writeBytes(11, formattedBytes(count));
        header.writeBytes(2, rawField(93764576,
                commentsPreviewSimpleboxPayload(picture, previewText, openPanel, stock)));
        // 17.x (84787, 17.03.38 unmodified): the header draws its sliders icon (TUNE, 530) for any sort
        // menu whatever icon (662 EXPAND_ALL = yt_outline_chevron_expand_black_24) the menu carries,
        // so the menu is left out there: no sliders. Unknown whether the header then shows a chevron.
        if ((!stock || chevronWanted) && AppVersion.current().major < 17) {
            header.writeBytes(3, rawField(76818770, cosmeticCommentsChevronMenu()));
        }
        return rawField(105977417, header.toByteArray());
    }

    /**
     * Proxy-generated comments entry point for 15.33.34 and later. The collapsed section uses the
     * app's actual comments_header presenter; its contentRenderer slot receives the one-line
     * avatar/text preview, while the expanded comments panel remains a normal protobuf thread list.
     */
    private static AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
            .SingleColumnWatchNextResultsContents.Results.ResultsContents commentsEntryPoint(
            String videoId, List<InnertubeEndpoint.Comment> comments, long now, String commentsToken,
            Config config) {
        String count = InnertubeEndpoint.commentsCount(videoId);
        AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer section =
                nextSection();

        AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer panelList =
                nextSection().setSectionHeader(commentsHeader(videoId, false));
        for (InnertubeEndpoint.Comment comment : comments) {
            panelList.addContent(nextSectionContents().addCommentThread(commentThread(comment, now, videoId)));
        }
        if (commentsToken != null && !commentsToken.isEmpty()) {
            panelList.addCommentRequest(commentRequest(commentsToken));
        }
        byte[] panelBytes = panel(COMMENTS_PANEL_ID, tr("Comments"), count,
                commentSortMenu(videoId, false),
                sectionListOf(listEntry().addItemSectionRender(panelList)));
        byte[] openPanel = showPanel(COMMENTS_PANEL_ID, panelBytes);

        // The first comment that fits on one line, with its author's picture; with none,
        // "Add a comment..." and the account's own picture. Never the channel row's.
        InnertubeEndpoint.Comment shown = oneLineComment(comments);
        String photo = shown == null ? "" : shown.avatar;
        String previewText = shown == null ? "" : shown.text.replace('\u00a0', ' ').trim();
        // 15.x below 15.33 has no comment preview. The collapsed box is only the avatar and the
        // "Add a comment..." line (the client patch v7 puts the avatar at the far left and the
        // chevron at the far right). Tapping still opens the panel.
        if (previewText.isEmpty()
                || (AppVersion.current().major == 15 && !AppVersion.current().atLeast(15, 33))) {
            previewText = tr("Add a comment...");
            photo = YouTubeAuth.signedIn() ? YouTubeAuth.accountPhoto() : "";
        }

        // 15.33+: the row is the same renderer as the panel's "Add a public comment..." input
        // (comments_header with only the simplebox, field 2), so the app centres the text against
        // the avatar itself. No title fields: the caller adds the title above (threadRowTitle).
        // Tapping (field 5) opens the panel.
        if (AppVersion.current().atLeast(15, 33)) {
            String rowText = previewRowText(previewText);
            // Dark theme (the "Dark theme icon colors" setting): light grey text. Otherwise the app's
            // own theme colour is used, which stays readable on the light theme.
            boolean lightText = lightComments(config);
            if (rowText.indexOf('\n') >= 0) {
                // Two lines: the comment row, which puts the text at the top beside the avatar.
                section.addContent(nextSectionContents().addCommentThread(
                        previewThread(photo, rowText, openPanel, lightText)));
            } else {
                section.setSectionHeader(new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                        .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer.Header()
                        .setRaw(rawField(105977417, rawField(2,
                                previewBox(ChannelAvatarEndpoint.insetUrl(avatarOrDefault(photo)),
                                        rowText, openPanel, lightText)))));
            }
            return listEntry().addItemSectionRender(section);
        }
        // Default = the 82865 look as far as a stock client allows: comments_header preview with the
        // 24dp avatar of the reply mode, the header row's own 14sp text and the chevron (775).
        // Older clients: comments_header preview with a chevron. 15.x and 16.x use the composer's
        // 40dp avatar, the others the 24dp one of the reply mode.
        int major = AppVersion.current().major;
        smallAvatarWanted = major < 15 || major > 16;
        chevronIcon = major >= 15 && major <= 17 ? 662 : 775;
        chevronWanted = true;
        boolean stockHeader = true;

        // Put the avatar + single preview line in comments_header's native content slot. Putting
        // commentThreadRenderer in itemSectionRenderer.contents creates a full native comment row
        // (author/time/replies); placing commentSimpleboxRenderer there is ignored. The dedicated
        // comments_header slot draws exactly the compact entry row, and its endpoint opens our
        // proxy-generated protobuf comments panel.
        section.setSectionHeader(new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer.Header()
                .setRaw(commentsPreviewHeaderRenderer(videoId, false, count, photo, previewText, openPanel, stockHeader)));

        return listEntry().addItemSectionRender(section);
    }





    /**
     * The preview text, at most two lines, split with '\n'. The proxy cannot measure text, so
     * widths are estimated (1 = an average lower-case letter; a 1440 px screen fits about 45).
     * A comment that only just spills over is cut to one line; a long second line is cut with an
     * ellipsis at about 37, between the middle and the right edge. Line breaks typed by the
     * commenter are kept.
     */
    private static String previewRowText(String preview) {
        List<String> parts = new java.util.ArrayList<>();
        for (String part : preview.split("[\\r\\n\\u2028\\u2029]+")) {
            part = part.replaceAll("[\\s\\u00a0]+", " ").trim();
            if (!part.isEmpty()) parts.add(part);
        }
        if (parts.isEmpty()) return "";
        String first = parts.get(0);
        boolean typedBreak = false;
        String rest;
        if (previewWidth(first) <= 40) {
            if (parts.size() == 1) return first;
            typedBreak = true;
            rest = parts.get(1);
        } else {
            int cut = fit(first, 43);
            rest = first.substring(cut).trim();
            first = first.substring(0, cut).trim();
        }
        boolean more = parts.size() > (typedBreak ? 2 : 1);
        // Only a few words would reach the second line: stay on one centred line.
        if (!typedBreak && !more && previewWidth(rest) < 20) {
            String all = first + " " + rest;
            return all.substring(0, fit(all, 37)).trim() + "\u2026";
        }
        if (previewWidth(rest) > 40 || more) {
            if (previewWidth(rest) > 37) rest = rest.substring(0, fit(rest, 37)).trim();
            rest = rest + "\u2026";
        }
        return first + "\n" + rest;
    }

    /** The first comment with no line break that fits on one row, null when there is none. */
    private static InnertubeEndpoint.Comment oneLineComment(List<InnertubeEndpoint.Comment> comments) {
        for (InnertubeEndpoint.Comment comment : comments) {
            String text = comment.text.replace('\u00a0', ' ').trim();
            if (!text.isEmpty() && !text.matches("(?s).*[\\r\\n\\u2028\\u2029].*")
                    && previewWidth(text) <= 40) {
                return comment;
            }
        }
        return null;
    }

    /** How many chars of text fit in max, ending at a word if that keeps most of the line. */
    private static int fit(String text, float max) {
        float width = 0;
        int wordEnd = -1;
        for (int i = 0; i < text.length(); ) {
            int c = text.codePointAt(i);
            if (c == ' ' && width >= max - 12) wordEnd = i;
            width += charWidth(c);
            if (width > max) return c == ' ' ? i : (wordEnd > 0 ? wordEnd : i);
            i += Character.charCount(c);
        }
        return text.length();
    }

    private static float previewWidth(String text) {
        float width = 0;
        for (int i = 0; i < text.length(); i += Character.charCount(text.codePointAt(i))) {
            width += charWidth(text.codePointAt(i));
        }
        return width;
    }

    /** Light grey comments title and preview; on by default, off for the light theme. */
    private static boolean lightComments(Config config) {
        if (followsAppTheme(config)) return false;
        return config == null || config.getBool("comments_light_text", true);
    }

    /**
     * 15.x-17.x: send no preview text colour, so the client's light or dark theme colours it.
     * The request does not tell us the theme.
     */
    private static boolean followsAppTheme(Config config) {
        int major = AppVersion.current().major;
        return major >= 15 && major <= 17
                && (config == null || config.getBool("comments_follow_theme", true));
    }

    /** Preview text colour on the dark theme (text run field 8). */
    private static final int PREVIEW_LIGHT_GREY = 0xFFE1E1E1;

    /** Two-line preview: avatar + text only; field 32 = tap command (opens the comments panel). */
    private static AndroidFullNextProto.CommentThreadRenderer previewThread(
            String photo, String text, byte[] openPanel, boolean lightText) {
        AndroidFullNextProto.TextRuns.TextRun run =
                new AndroidFullNextProto.TextRuns.TextRun().setText(text).setBold(0);
        if (lightText) run.setColor(PREVIEW_LIGHT_GREY);
        AndroidFullNextProto.CommentRenderer row = new AndroidFullNextProto.CommentRenderer()
                .setContent(new AndroidFullNextProto.TextRuns().addRun(run))
                .setAuthorThumbnail(nextThumbnails(avatarOrDefault(photo), 48, 48));
        row.addRawField(32, openPanel);
        return new AndroidFullNextProto.CommentThreadRenderer().setComment(
                new AndroidFullNextProto.CommentThreadRenderer.CommentWrapper().setComment(row));
    }

    /**
     * The input row's renderer. Light grey text on the dark theme setting, else no colour (the app's theme colour).
     */
    private static byte[] previewBox(String picture, String text, byte[] openPanel, boolean lightText) {
        com.viitube.proxy.proto.ProtoWriter run = new com.viitube.proxy.proto.ProtoWriter();
        run.writeString(1, text);
        if (lightText) run.writeUInt32(8, PREVIEW_LIGHT_GREY);
        com.viitube.proxy.proto.ProtoWriter box = new com.viitube.proxy.proto.ProtoWriter();
        box.writeBytes(3, browseThumbnails(avatarOrDefault(picture), 48, 48).toByteArray());
        box.writeBytes(4, rawField(1, run.toByteArray()));
        box.writeBytes(5, openPanel);
        return rawField(93764576, box.toByteArray());
    }

    /** Estimated width of a character in average lower-case letters. */
    private static float charWidth(int c) {
        if (c >= 0x2E80) return 2f;                                  // CJK, emoji
        if (" .,:;'!|ijlIft()[]".indexOf(c) >= 0) return 0.55f;
        if (c == 'm' || c == 'w' || c == 'M' || c == 'W' || c == '@') return 1.6f;
        return Character.isUpperCase(c) ? 1.25f : 1f;
    }

    /**
     * "Comments 37K" as the compact title element of the comments box, alone in a metadata section:
     * shorter than the comments_header, so the row under it sits higher.
     */
    private static AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
            .SingleColumnWatchNextResultsContents.Results.ResultsContents threadRowTitle(String videoId, Config config) {
        String count = InnertubeEndpoint.commentsCount(videoId);
        String number = count == null || count.isEmpty() ? "" : "\u2009\u2009" + count;
        byte[] title = withTexts(asset(lightComments(config) ? "comments_box_light.bin" : "comments_box.bin"), 0, new byte[][] {
                utf8("\u2003" + tr("Comments")), utf8(number)});
        com.viitube.proxy.proto.RawFieldsMessage box = new com.viitube.proxy.proto.RawFieldsMessage()
                .addMessage(1, rendererContainer(153515154, new EncodedProtoMessage(title)))
                .addString(2, videoId)
                .addBool(8, true)
                .addBool(239610506, true);
        return listEntry().addRaw(SLIM_VIDEO_METADATA_SECTION, box);
    }

    /**
     * "Comments 37K" as its own block above the preview: a title-only comments_header (fields 1/10,
     * count 11, no preview slot). Unlike a text element it has an image slot at the top right,
     * shown when the sort menu (field 3) has an item. The client chooses the drawable: a patched
     * comments_header draws its chevron, a stock one may draw sliders.
     */
    private static AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
            .SingleColumnWatchNextResultsContents.Results.ResultsContents headerRowTitle(String videoId) {
        com.viitube.proxy.proto.ProtoWriter header = new com.viitube.proxy.proto.ProtoWriter();
        byte[] title = formattedBytes(tr("Comments"));
        header.writeBytes(1, title);
        header.writeBytes(10, title);
        String count = InnertubeEndpoint.commentsCount(videoId);
        if (count != null && !count.isEmpty()) header.writeBytes(11, formattedBytes(count));
        chevronIcon = 662;   // EXPAND_ALL, the double chevron, for clients that honour the icon
        header.writeBytes(3, rawField(76818770, cosmeticCommentsChevronMenu()));
        return listEntry().addItemSectionRender(nextSection().setSectionHeader(
                new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                        .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer.Header()
                        .setRaw(rawField(105977417, header.toByteArray()))));
    }

    private static String commentPreview(String text) {
        String preview = text.replace('\n', ' ').trim();
        int length = preview.codePointCount(0, preview.length());
        if (length <= COMMENT_PREVIEW_MAX_CODE_POINTS) return preview;

        int end = preview.offsetByCodePoints(0, COMMENT_PREVIEW_MAX_CODE_POINTS - 1);
        int wordEnd = preview.lastIndexOf(' ', end);
        if (wordEnd > 0 && preview.codePointCount(0, wordEnd) >= COMMENT_PREVIEW_MAX_CODE_POINTS / 2) {
            end = wordEnd;
        }
        return preview.substring(0, end).trim() + "\u2026";
    }

    /** Related videos as a shelf's vertical list (57988071). */
    private static AndroidFullNextProto.ShelfRenderer.Contents relatedItems(
            List<InnertubeEndpoint.Video> related, long now) {
        AndroidFullNextProto.ShelfRenderer.Contents.ShelfContents items =
                new AndroidFullNextProto.ShelfRenderer.Contents.ShelfContents();
        for (InnertubeEndpoint.Video video : related) {
            items.addItem(new AndroidFullNextProto.ShelfRenderer.Contents.ShelfContents.Items()
                    .addRaw(FEED_VIDEO_RENDERER,
                            new EncodedProtoMessage(wideCardBytes(video, true, now, true))));
        }
        return new AndroidFullNextProto.ShelfRenderer.Contents()
                .setShelfContent(items.setCollapsedItemCount(related.size()));
    }

    /**
     * relatedChipCloudRenderer 188360221 {1: {chipCloudRenderer 90823135}}. A chip's endpoint is
     * relatedChipCommand 189079648: {1: {60487319: {1: continuation}}} loads other videos,
     * {3: true} puts the first list back.
     */
    private static com.viitube.proxy.proto.ProtoMessage relatedChipHeader(List<String[]> chips) {
        com.viitube.proxy.proto.ProtoWriter cloud = new com.viitube.proxy.proto.ProtoWriter();
        com.viitube.proxy.proto.ProtoWriter reset = new com.viitube.proxy.proto.ProtoWriter();
        reset.writeBool(3, true);
        cloud.writeBytes(1, relatedChip(tr("All"), reset.toByteArray(), true));
        for (String[] chip : chips) {
            if ("All".equalsIgnoreCase(chip[0]) || tr("All").equalsIgnoreCase(chip[0])) continue;
            com.viitube.proxy.proto.ProtoWriter token = new com.viitube.proxy.proto.ProtoWriter();
            token.writeBytes(1, utf8(InnertubeEndpoint.RELATED_CHIP + chip[1]));
            cloud.writeBytes(1, relatedChip(chip[0], rawField(1, rawField(60487319, token.toByteArray())), false));
        }
        cloud.writeBool(5, true);
        return new EncodedProtoMessage(rawField(188360221,
                rawField(1, rawField(90823135, cloud.toByteArray()))));
    }

    private static byte[] relatedChip(String label, byte[] command, boolean selected) {
        com.viitube.proxy.proto.ProtoWriter style = new com.viitube.proxy.proto.ProtoWriter();
        style.writeInt32(1, CHIP_STYLE_HOME_FILTER);
        com.viitube.proxy.proto.ProtoWriter chip = new com.viitube.proxy.proto.ProtoWriter();
        chip.writeBytes(1, style.toByteArray());
        chip.writeBytes(2, formattedBytes(label));
        chip.writeBytes(3, rawField(189079648, command));
        chip.writeBool(4, selected);
        return rawField(CHIP_CLOUD_CHIP, chip.toByteArray());
    }

    /** A tapped related chip: continuationContents {196516197 {1: the new vertical list}}. */
    static byte[] relatedChipContinuation(List<InnertubeEndpoint.Video> videos, long now) {
        return rawField(10, rawField(196516197, rawField(1, relatedItems(videos, now).toByteArray())));
    }

    private static AndroidFullNextProto.ShelfRenderer relatedShelf(
            List<InnertubeEndpoint.Video> related, long now) {
        AndroidFullNextProto.ShelfRenderer.Contents.ShelfContents items =
                new AndroidFullNextProto.ShelfRenderer.Contents.ShelfContents();
        boolean wide = AppVersion.current().hasWideVideoCards();
        for (InnertubeEndpoint.Video video : related) {
            AndroidFullNextProto.ShelfRenderer.Contents.ShelfContents.Items entry =
                    new AndroidFullNextProto.ShelfRenderer.Contents.ShelfContents.Items();
            if (wide) entry.addRaw(FEED_VIDEO_RENDERER, new EncodedProtoMessage(wideCardBytes(video, true, now, true)));
            else entry.addVideo(nextVideo(video, now));
            items.addItem(entry);
        }
        return new AndroidFullNextProto.ShelfRenderer()
                .setTitle(nextRuns(tr("Up next")))
                .setContent(new AndroidFullNextProto.ShelfRenderer.Contents().setShelfContent(
                        items.setCollapsedItemCount(related.size())))
                .setAutoplayToggle(new AndroidFullNextProto.ShelfRenderer.Toggle().addButton(
                        new AndroidFullNextProto.ToggleButtonRenderer()
                                .setDefaultText(nextRuns(tr("Autoplay")))
                                .setToggledText(nextRuns(tr("Autoplay")))));
    }

    /**
     * The watch page: video metadata, channel with subscribe button, related videos. Apps from
     * version 12 get the metadata as slimVideoMetadataRenderer: they still parse
     * videoMetadataRenderer but have no view for it, so with the older message their watch page
     * stayed empty above the related videos.
     */
    static byte[] asset(String name) {
        try {
            java.io.InputStream in = PlayerLookup.tokenContext.getAssets().open(name);
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            in.close();
            return out.toByteArray();
        } catch (Exception error) {
            android.util.Log.w("YoutubeiResponses", "asset " + name + ": " + error);
            return new byte[0];
        }
    }

    /** YouTube's own "No comments yet" layout (a captured 21.04 element); seen drawing on 16.40. */

    /** v149: temporarily off - the "No comments yet" element made the comments box redraw wrongly. */
    private static final boolean ZERO_STATE_ENABLED = false;

    static boolean hasZeroState() {
        return ZERO_STATE_ENABLED && AppVersion.current().atLeast(16, 40) && asset("zero_state_grey.bin").length > 0;
    }

    /** Settings > Watch > comments carousel (trial). Off by default; 16.40+ only. */
    private static boolean carouselWanted(Config config) {
        return config != null && config.getBool("comments_carousel", false)
                && AppVersion.current().atLeast(16, 40)
                && asset("comments_element.bin").length > 0
                && asset("comments_templates.bin").length > 0;
    }

    /** comments_element.bin: element model (408379376) -> carousel data. */
    private static final int[] CAROUSEL = {172660663, 1, 168777401, 5, 408379376, 1};
    /** Carousel data -> the comment item's lockup. */
    private static final int[] CAROUSEL_ITEM = {2, 11, 33561759};

    /**
     * The captured 21.04 video_metadata_carousel element with this video's values. The layout
     * itself is the template in comments_templates.bin, which must travel in the same answer.
     */
    private static byte[] carouselElement(String videoId, String count, String photo,
            String preview, String author, byte[] openPanel) {
        byte[] out = asset("comments_element.bin");
        String name = author == null ? "" : author;
        out = replaceAt(out, path(CAROUSEL, 1, 1), 0, utf8(tr("Comments")));
        out = replaceAt(out, path(CAROUSEL, 1, 2), 0, utf8(count == null ? "" : count));
        int[] item = path(CAROUSEL, CAROUSEL_ITEM[0], CAROUSEL_ITEM[1], CAROUSEL_ITEM[2]);
        out = replaceAt(out, path(item, 7, 1178, 1, 437811886, 1, 1, 1), 0,
                utf8(avatarOrDefault(photo)));
        out = replaceAt(out, path(item, 7, 1178, 2, 1), 0, utf8(preview));
        out = replaceAt(out, path(item, 7, 1178, 12, 1), 0, utf8(name));
        out = replaceAt(out, path(item, 7, 1178, 12, 7), 0, utf8(name));
        // The captured tap only names a panel; ours also carries the panel's content.
        if (openPanel != null) out = replaceAt(out, path(item, 2), 0, openPanel);
        // v94: field 6 (index-entity key) and field 24 (collection token) stay as captured. The
        // collection record in comments_templates.bin is keyed by that token and both name the
        // captured video; changing only one of them (v92/v93) may orphan the element.
        return out;
    }


    private static int[] path(int[] base, int... more) {
        int[] joined = java.util.Arrays.copyOf(base, base.length + more.length);
        System.arraycopy(more, 0, joined, base.length, more.length);
        return joined;
    }

    /** A copy of the message with every field at {@code path} set to {@code replacement}. */
    private static byte[] replaceAt(byte[] data, int[] path, int depth, byte[] replacement) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        int[] at = {0};
        while (at[0] < data.length) {
            int start = at[0];
            long tag = varint(data, at);
            int wire = (int) (tag & 7);
            if (wire == 2) {
                int length = (int) varint(data, at);
                byte[] value = java.util.Arrays.copyOfRange(data, at[0], at[0] + length);
                at[0] += length;
                if ((int) (tag >>> 3) == path[depth]) {
                    value = depth == path.length - 1
                            ? replacement : replaceAt(value, path, depth + 1, replacement);
                }
                putVarint(out, tag);
                putVarint(out, value.length);
                out.write(value, 0, value.length);
            } else {
                if (wire == 0) varint(data, at);
                else at[0] += wire == 5 ? 4 : 8;
                out.write(data, start, at[0] - start);
            }
        }
        return out.toByteArray();
    }

    /** The fields leading from the captured element to its two text strings. */
    private static final int[] ZERO_STATE_TEXT = {172660663, 3, 1, 168777401, 5, 267389848, 2};

    /** A copy of the message with fields 1 and 2 at the end of the path replaced by the texts. */
    private static byte[] withTexts(byte[] data, int depth, byte[][] texts) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        int[] at = {0};
        while (at[0] < data.length) {
            int start = at[0];
            long tag = varint(data, at);
            int field = (int) (tag >>> 3);
            int wire = (int) (tag & 7);
            if (wire == 2) {
                int length = (int) varint(data, at);
                byte[] value = java.util.Arrays.copyOfRange(data, at[0], at[0] + length);
                at[0] += length;
                if (depth < ZERO_STATE_TEXT.length && field == ZERO_STATE_TEXT[depth]) {
                    value = withTexts(value, depth + 1, texts);
                } else if (depth == ZERO_STATE_TEXT.length && (field == 1 || field == 2)) {
                    value = texts[field - 1];
                }
                putVarint(out, tag);
                putVarint(out, value.length);
                out.write(value, 0, value.length);
            } else {
                if (wire == 0) varint(data, at);
                else at[0] += wire == 5 ? 4 : 8;
                out.write(data, start, at[0] - start);
            }
        }
        return out.toByteArray();
    }

    private static long varint(byte[] data, int[] at) {
        long value = 0;
        for (int shift = 0; ; shift += 7) {
            byte next = data[at[0]++];
            value |= (long) (next & 0x7f) << shift;
            if (next >= 0) return value;
        }
    }

    private static void putVarint(java.io.ByteArrayOutputStream out, long value) {
        while ((value & ~0x7fL) != 0) {
            out.write((int) (value & 0x7f) | 0x80);
            value >>>= 7;
        }
        out.write((int) value);
    }

    private static void addZeroState(AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
            .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer section) {
        addElement(section, asset("zero_state_grey.bin"));
    }

    private static void addElement(AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
            .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer section,
            final byte[] element) {
        section.addContent(nextSectionContents().addRaw(153515154,
                new com.viitube.proxy.proto.ProtoMessage() {
                    @Override
                    public void writeTo(com.viitube.proxy.proto.ProtoWriter writer) {
                        writer.writeRawBytes(element);
                    }

                    @Override
                    public void mergeFrom(com.viitube.proxy.proto.ProtoReader reader) {
                    }
                }));
    }

    /** The layout template travels in field 777; appending it merges it into the answer. */
    private static byte[] withZeroStateTemplates(byte[] answer) {
        return withTemplates(answer, asset("zero_state_grey_templates.bin"));
    }

    private static byte[] withTemplates(byte[] answer, byte[] templates) {
        byte[] joined = java.util.Arrays.copyOf(answer, answer.length + templates.length);
        System.arraycopy(templates, 0, joined, answer.length, templates.length);
        return joined;
    }

    /** The first page of a video without comments, in the shape the request expects. */
    static byte[] commentsZeroState(boolean reload, boolean inSection, String videoId, boolean newest) {
        AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer section =
                nextSection();
        if (reload) section.setSectionHeader(commentsHeader(videoId, newest));
        addZeroState(section);
        AndroidFullNextProto.Root.ContinuationContents contents =
                new AndroidFullNextProto.Root.ContinuationContents();
        if (inSection && !reload) {
            contents.addItemSectionContinuation(section);
        } else {
            contents.addSectionListContinuation(new AndroidFullNextProto.Root.Contents
                    .SingleColumnWatchNextResults.SingleColumnWatchNextResultsContents.Results()
                    .addContent(listEntry().addItemSectionRender(section)));
        }
        return withZeroStateTemplates(
                new AndroidFullNextProto.Root().setContinuation(contents).toByteArray());
    }

    static byte[] next(InnertubeEndpoint.WatchPage page, long now, int clientMajorVersion,
                       String relatedToken, String commentsToken,
                       List<InnertubeEndpoint.Comment> comments, Queue queue, Config config) {
        InnertubeEndpoint.Video video = page.video;
        String channelId = video.channelId;
        long views = parseCount(video.views);
        long likes = parseCount(video.likes);

        AndroidFullNextProto.VideoMetadataRenderer metadata = new AndroidFullNextProto.VideoMetadataRenderer()
                .setTitle(nextRuns(video.title))
                .setViewCount(nextRuns(fullCount(views, "view", "views")))
                .setDescription(linkedRuns(video.description))
                .setPublishDate(nextRuns(publishedOnOf(video, page.dateText)))
                .setVideoId(video.id)
                .setShortViewCount(nextRuns(shortCount(views, "views")))
                .setAllowRatings(1)
                .setIsLimitedState(0)
                .addPb13(new AndroidFullNextProto.VideoMetadataRenderer.PbVarious13().addPb(
                        new AndroidFullNextProto.VideoMetadataRenderer.PbVarious13.PbVarious()
                                .setVideoId(nextRuns(video.id))
                                .addCount1(new AndroidFullNextProto.SimpleText().setText(likes + " likes"))
                                .setInt2(2)
                                .setInt3((int) Math.min(likes, Integer.MAX_VALUE))
                                .setInt13(1)
                                .setInt23(0)));

        AndroidFullNextProto.AuthorRendererData.SubscribeButtonData.SubContents subscribe =
                nextSubscribeButton(channelId, page.subscribers);
        AndroidFullNextProto.AuthorRendererData author = new AndroidFullNextProto.AuthorRendererData()
                .setAvatars(nextThumbnails(avatarOrDefault(page.ownerAvatar), 48, 48))
                .setName(nextRuns(video.channel))
                .setNaviData(nextChannelNavigation(channelId));
        if (!ownChannel(channelId)) {
            author.addSubscribeButton(new AndroidFullNextProto.AuthorRendererData.SubscribeButtonData()
                    .addContent(subscribe));
        }
        String subscribers = subscriberText(page.subscribers);
        if (!subscribers.isEmpty()) author.setSubscribeCount(nextRuns(subscribers));

        // One entry of the list per section: the app reads each entry as a single renderer and
        // merges what arrives in one of them, so sections written together would end up as one
        // and two headers would end up as a single header.
        AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .SingleColumnWatchNextResultsContents.Results results =
                new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                        .SingleColumnWatchNextResultsContents.Results();
        boolean newLayout = AppVersion.current().hasModernLayoutFamily()
                || (config != null && config.getBool("new_layout", false));
        if (clientMajorVersion >= PIVOT_BAR_VERSION) {
            AndroidFullNextProto.SlimVideoMetadataRenderer slim =
                    slimMetadata(page, subscribe, now, clientMajorVersion, newLayout);
            if (newLayout && AppVersion.current().hasSectionWatchMetadata()) {
                AndroidFullNextProto.SlimVideoActionBarRenderer actionBar =
                        new AndroidFullNextProto.SlimVideoActionBarRenderer();
                for (AndroidFullNextProto.SlimMetadataButton button : slim.getButtonsList()) {
                    actionBar.addButton(button);
                }
                byte[] descPanel = descriptionPanel(video, publishedOnOf(video, page.dateText), likes, views,
                        config == null || config.getBool("white_description", true));
                byte[] openDesc = showPanel(DESCRIPTION_PANEL_ID, descPanel);

                AndroidFullNextProto.SlimVideoInformationRenderer info =
                        new AndroidFullNextProto.SlimVideoInformationRenderer()
                                .setTitle(nextRuns(video.title))
                                .setCollapsedSubtitle(slim.getCollapsedSubtitle())
                                .setExpandedSubtitle(slim.getExpandedSubtitle());
                info.addRawField(3, openDesc).addRawField(4, openDesc).addRawField(5, openDesc).addRawField(6, openDesc).addRawField(7, openDesc).addRawField(8, openDesc).addRawField(9, openDesc).addRawField(10, openDesc);

                // One slimVideoMetadataSectionRenderer in the section list: the information, the
                // action bar (like, dislike, share, download), and the channel row.
                com.viitube.proxy.proto.RawFieldsMessage section =
                        new com.viitube.proxy.proto.RawFieldsMessage()
                                .addMessage(1, rendererContainer(218178449, info))
                                .addMessage(1, rendererContainer(217811633, actionBar));
                if (slim.getOwner() != null && slim.getOwner().getOwnerCount() > 0) {
                    section.addMessage(1, rendererContainer(119170535, slim.getOwner().getOwner(0)));
                }
                section.addString(2, video.id)
                        .addBool(239610506, false);
                results.addContent(listEntry().addRaw(SLIM_VIDEO_METADATA_SECTION, section));
            } else {
                results.addContent(listEntry().addItemSectionRender(nextSection().addContent(
                        nextSectionContents().addSlimVideoMetadata(slim))));
            }
        } else {
            results.addContent(listEntry().addItemSectionRender(nextSection()
                    .addContent(nextSectionContents().addVideoMetadata(metadata))));
            results.addContent(listEntry().addItemSectionRender(nextSection()
                    .addContent(nextSectionContents().addAuthorData(author))));
        }
        // 15.33.34 draws the comments directly under the channel row (the subscribe line), with the
        // related videos below them; every older app keeps the comments after the related videos.
        // The comments come after the related videos, under a header of their own. The list of
        // related videos then ends after one page - the token of the list goes to the comments
        // instead - so scrolling to the bottom of the watch page arrives at the comments and
        // goes on through them.
        boolean sortable = clientMajorVersion >= PIVOT_BAR_VERSION;
        AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .SingleColumnWatchNextResultsContents.Results.ResultsContents commentEntry = null;
        if (!comments.isEmpty() || (commentsToken != null && !commentsToken.isEmpty())) {
            if (AppVersion.current().hasWatchCommentsPreview() && sortable) {
                commentEntry = commentsEntryPoint(video.id, comments, now, commentsToken, config);
            }
            AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                    .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer
                    commentSection = nextSection().setSectionHeader(sortable
                            ? commentsHeader(video.id, false) : commentsTitleHeader());
            for (InnertubeEndpoint.Comment comment : comments) {
                commentSection.addContent(nextSectionContents().addCommentThread(
                        commentThread(comment, now, video.id)));
            }
            if (sortable && commentsToken != null && !commentsToken.isEmpty()) {
                commentSection.addCommentRequest(commentRequest(commentsToken));
            }
            if (commentEntry == null) commentEntry = listEntry().addItemSectionRender(commentSection);
        }
        if (commentEntry == null && sortable) {
            // Comments turned off: a plain line (messageRenderer, ext 58508690: text = 1) reading
            // "Comments are disabled." with a blue, tappable "Learn more" run after it.
            String off = InnertubeEndpoint.commentsMessage(video.id);
            if (!off.isEmpty()) {
                // Theme-coloured text, blue tappable "Learn more" (that colour comes from its run).
                AndroidFullNextProto.TextRuns offText = new AndroidFullNextProto.TextRuns()
                        .addRun(new AndroidFullNextProto.TextRuns.TextRun()
                                .setText(tr("Comments are disabled") + ". ").setBold(0))
                        .addRun(new AndroidFullNextProto.TextRuns.TextRun().setText(tr("Learn more"))
                                .setBold(0).setColor(IconEndpoint.BLUE)
                                .setNavigation(new AndroidFullNextProto.NavigationData()
                                        .setUrl(InnertubeEndpoint.commentsOffUrl(video.id))));
                // Fully server side, no client patch. The line is its own container, not the
                // comments_header simplebox (that reserves an invisible avatar slot) and not a
                // section title (the client draws titles in a medium weight; the run's bold flag
                // does not change that). 16.19+: a description renderer (217570036) inside a
                // slimVideoMetadataSectionRenderer, started expanded: ordinary regular-weight,
                // left-aligned body text with the runs' own colours (white + blue tappable
                // "Learn more"). Older clients (and the fallback) keep a plain section title.
                if (AppVersion.current().atLeast(16, 19)) {
                    AndroidFullNextProto.SlimVideoDescriptionRenderer offDesc =
                            new AndroidFullNextProto.SlimVideoDescriptionRenderer()
                                    .setDescription(offText);
                    com.viitube.proxy.proto.RawFieldsMessage offSection =
                            new com.viitube.proxy.proto.RawFieldsMessage()
                                    .addMessage(1, rendererContainer(217570036, offDesc))
                                    .addString(2, video.id)
                                    .addBool(8, true)
                                    .addBool(239610506, true);
                    commentEntry = listEntry().addRaw(SLIM_VIDEO_METADATA_SECTION, offSection);
                } else {
                    commentEntry = listEntry().addItemSectionRender(nextSection().setSectionHeader(
                            new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                                    .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer.Header()
                                    .addSectionHeader(new AndroidFullNextProto.Root.Contents
                                            .SingleColumnWatchNextResults.SingleColumnWatchNextResultsContents
                                            .Results.ResultsContents.ItemSectionRenderer.Header
                                            .ItemSectionHeaderRenderer().setTitle(offText))));
                }
            }
        }
        // The element comments box needs its layout template in the same answer.
        boolean commentsBoxShown = commentEntry != null && sortable
                && AppVersion.current().hasWatchCommentsPreview() && hasElementCommentsBox()
                && (!comments.isEmpty() || (commentsToken != null && !commentsToken.isEmpty()));
        boolean zeroStateShown = false;
        if (commentEntry == null && sortable && comments.isEmpty() && hasZeroState()
                && InnertubeEndpoint.commentsMessage(video.id).isEmpty()) {
            AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                    .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer
                    empty = nextSection();
            addZeroState(empty);
            commentEntry = listEntry().addItemSectionRender(empty);
            zeroStateShown = true;
        }
        boolean commentsFirst = AppVersion.current().hasWatchCommentsPreview();
        // Only when the preview entry is the thread row (not the full list used as a fallback).
        boolean rowTitle = commentEntry != null && sortable
                && AppVersion.current().hasWatchCommentsPreview() && hasElementCommentsBox()
                && (!comments.isEmpty() || (commentsToken != null && !commentsToken.isEmpty()));
        if (commentsFirst && commentEntry != null) {
            if (rowTitle) results.addContent(config != null && config.getBool("comments_title_icon", false)
                    ? headerRowTitle(video.id) : threadRowTitle(video.id, config));
            results.addContent(commentEntry);
            results.addContent(listEntry().addItemSectionRender(nextSection()));
        }
        // The related videos. From version 11 they go into a shelf of the section list, which is
        // what carries "Up next" and the app's own Autoplay switch above them; the older apps
        // get the plain section they have always had.
        // v87: the Shorts shelf in the watch page's own list: above the related chip bar when
        // there is one (a chip tap replaces the list under it), else after the second video.
        List<String[]> relatedChips = InnertubeEndpoint.relatedChips(page.video.id);
        byte[] watchShelf = null;
        if (shortsShelfEnabled() && !page.related.isEmpty()) {
            List<InnertubeEndpoint.Video> shorts = new java.util.ArrayList<InnertubeEndpoint.Video>(
                    InnertubeEndpoint.onlyShorts(page.related));
            // v89: only Shorts about this video: from its related list, then from its title.
            String about = page.video.title.replaceAll("#\\S+", " ").trim();
            if (about.isEmpty()) about = page.video.channel;
            if (shorts.size() < SHORTS_SHELF_SIZE && !about.isEmpty()) {
                for (InnertubeEndpoint.Video v : InnertubeEndpoint.searchShorts(about, Config.peek())) {
                    boolean seen = v.id.equals(page.video.id);
                    for (InnertubeEndpoint.Video have : shorts) seen |= have.id.equals(v.id);
                    if (!seen) shorts.add(v);
                }
            }
            watchShelf = shortsShelf(InnertubeEndpoint.withViews(shorts, Config.peek()));
        }
        if (watchShelf != null && !relatedChips.isEmpty()) {
            results.addContent(listEntry().addItemSectionRender(nextSection().addContent(
                    nextSectionContents().addRaw(REEL_SHELF_RENDERER,
                            new EncodedProtoMessage(watchShelf)))));
        }
        if (watchShelf != null && relatedChips.isEmpty()) {
            int head = Math.min(2, page.related.size());
            AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                    .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer
                    mixed = relatedSection(page.related.subList(0, head), now);
            mixed.addContent(nextSectionContents().addRaw(REEL_SHELF_RENDERER,
                    new EncodedProtoMessage(watchShelf)));
            boolean wide = AppVersion.current().hasWideVideoCards();
            for (InnertubeEndpoint.Video item : page.related.subList(head, page.related.size())) {
                if (wide) {
                    mixed.addContent(nextSectionContents().addRaw(FEED_VIDEO_RENDERER,
                            new EncodedProtoMessage(wideCardBytes(item, true, now, true))));
                } else {
                    mixed.addContent(nextSectionContents().addNextVideo(nextVideo(item, now)));
                }
            }
            results.addContent(listEntry().addItemSectionRender(mixed));
        } else if (clientMajorVersion >= AUTOPLAY_SWITCH_VERSION
                && !AppVersion.current().hasModernLayoutFamily() && !page.related.isEmpty()) {
            results.addContent(listEntry().addShelf(relatedShelf(page.related, now)));
        } else if (AppVersion.current().atLeast(15, 33) && !page.related.isEmpty()
                && !relatedChips.isEmpty()) {
            // The app's related chip bar needs a shelf with a header over a vertical list.
            // v142: the chips must not show while the comments container is still on screen, so
            // the first related videos go in a plain section above the shelf and the chip row
            // starts below them. (The first video is always taller than the gap left under the
            // comments box.) A chip tap replaces only the shelf's list, not these videos.
            int chipHead = page.related.size() > CHIP_LEAD_VIDEOS ? CHIP_LEAD_VIDEOS : 0;
            if (chipHead > 0) {
                results.addContent(listEntry().addItemSectionRender(
                        relatedSection(page.related.subList(0, chipHead), now)));
            }
            results.addContent(listEntry().addShelf(new AndroidFullNextProto.ShelfRenderer()
                    .setContent(relatedItems(page.related.subList(chipHead, page.related.size()), now))
                    .setHeader(relatedChipHeader(relatedChips))));
        } else if (!page.related.isEmpty()) {
            results.addContent(listEntry().addItemSectionRender(relatedSection(page.related, now)));
        }
        if (!commentsFirst && commentEntry != null) {
            results.addContent(listEntry().addItemSectionRender(nextSection()));
            if (rowTitle) results.addContent(config != null && config.getBool("comments_title_icon", false)
                    ? headerRowTitle(video.id) : threadRowTitle(video.id, config));
            results.addContent(commentEntry);
        }
        // One token for the whole list: the comments when they are switched on - whether the
        // first ones made it into this answer or not - and more related videos otherwise. From
        // 12 on the comments carry their own token (in their section, for the sort menu).
        // With the date filter on, the comments that have their own token (12 on) leave the
        // list's token to the related videos, which go on loading.
        String listToken = commentsToken == null || commentsToken.isEmpty()
                ? relatedToken : sortable ? (DateFilter.active() ? relatedToken : "") : commentsToken;
        if (listToken != null && !listToken.isEmpty()) {
            results.addContinuation(nextContinuations(listToken));
        }
        AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults watchResults =
                new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults().addContent(
                        new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                                .SingleColumnWatchNextResultsContents().addResult(results));
        if (queue != null && !queue.videos.isEmpty()) {
            watchResults.setPlaylist(playlistPanel(queue, now));
        }
        // Where the app goes when the video ends. In a playlist that is the next entry of the
        // queue, and the queue is also what the buttons beside the play button step through;
        // outside one it is the first related video, played only when autoplay is switched on.
        if (queue != null) {
            watchResults.setAutoplayNext(queueSet(queue));
        } else if (!page.related.isEmpty()) {
            watchResults.setAutoplayNext(autoplaySet(page.related.get(0).id));
        }
        byte[] answer = new AndroidFullNextProto.Root()
                .addContent(new AndroidFullNextProto.Root.Contents().addNextResults(watchResults))
                .setNavigationEndpoint(new AndroidFullNextProto.NavigationData().setNavProperties(
                        new AndroidFullNextProto.NavigationData.NavData().setNavId(video.id)))
                .setPoverlays(new AndroidFullNextProto.Root.PlayerOverlays().setOverlay(
                        playerOverlay(video, page.related, upNext(queue, page.related), now)))
                .toByteArray();
        if (commentsBoxShown) {
            // The title element needs its layout template.
            answer = withTemplates(answer, asset(lightComments(config)
                    ? "comments_box_light_templates.bin" : "comments_box_templates.bin"));
        }
        return zeroStateShown ? withZeroStateTemplates(answer) : answer;
    }

    /**
     * What the player draws over the video: the title and channel in fullscreen, and the list of
     * videos that comes up when fullscreen is swiped up and when the video ends.
     */
    private static AndroidFullNextProto.Root.PlayerOverlays.PlayerOverlaysRenderer playerOverlay(
            InnertubeEndpoint.Video video, List<InnertubeEndpoint.Video> related,
            InnertubeEndpoint.Video upNext, long now) {
        AndroidFullNextProto.OverlayVideoDetails details = new AndroidFullNextProto.OverlayVideoDetails()
                .setTitle(nextRuns(video.title));
        if (!video.channel.isEmpty()) details.setSubtitle(nextRuns(video.channel));
        AndroidFullNextProto.Root.PlayerOverlays.PlayerOverlaysRenderer overlay =
                new AndroidFullNextProto.Root.PlayerOverlays.PlayerOverlaysRenderer()
                        .setDetails(new AndroidFullNextProto.OverlayDetailsSlot().setDetails(details))
                        .setShowButtons(true);
        if (upNext != null) overlay.setAutoplayCard(autoplayCard(upNext));
        // The share arrow of the top bar: the same button and share sheet as under the video.
        AndroidFullNextProto.ButtonEndpoint share = shareEndpoint(video.id, video.title);
        overlay.setShareButton(new AndroidFullNextProto.SlimMetadataButton.SlimMetadataButtonRenderer
                .ButtonContainer().setButton(new AndroidFullNextProto.ButtonRenderer()
                        .setText(nextRuns(tr("Share")))
                        .setIcon(new AndroidFullNextProto.IconContainer().setIconType(ICON_SHARE))
                        .setServiceEndpoint(share).setNavigationEndpoint(share)));
        if (related != null && !related.isEmpty()) {
            AndroidFullNextProto.EndScreen endScreen = new AndroidFullNextProto.EndScreen()
                    .setTitle(nextRuns(tr("Up next")));
            for (int i = 0; i < related.size() && i < 12; i++) {
                InnertubeEndpoint.Video item = related.get(i);
                long views = parseCount(item.views);
                AndroidFullNextProto.EndScreenVideo entry = new AndroidFullNextProto.EndScreenVideo()
                        .setVideoId(item.id)
                        .setThumbnail(nextThumbnails(hqThumbnail(item.id), 480, 360))
                        .setTitle(nextRuns(item.title))
                        .setByline(nextRuns(item.channel))
                        .setLength(nextRuns(lengthText(item.duration)))
                        .setViews(nextRuns(shortCount(views, "views")))
                        .setLengthSeconds(InnertubeEndpoint.durationSecondsPublic(item.duration))
                        .setNavigation(new AndroidFullNextProto.NavigationData().setNavProperties(
                                new AndroidFullNextProto.NavigationData.NavData().setNavId(item.id)));
                endScreen.addResult(new AndroidFullNextProto.EndScreenItem().setVideo(entry));
            }
            overlay.setEndScreen(new AndroidFullNextProto.EndScreenSlot().setEndScreen(endScreen));
        }
        return overlay;
    }

    /** What plays after this video: the next entry of a playlist, else the first related video. */
    private static InnertubeEndpoint.Video upNext(Queue queue, List<InnertubeEndpoint.Video> related) {
        if (queue != null) return queue.next() >= 0 ? queue.videos.get(queue.next()) : null;
        return related.isEmpty() ? null : related.get(0);
    }

    /**
     * The "Up next in 7" card drawn over a finished video, with Cancel and Play now
     * (playerOverlayAutoplayRenderer 92155347; 17.03.38 class Lajfp). The app plays the video of
     * the watch answer's autoplay set; this is only what the card shows.
     * Fields: 1 heading, 2 video title, 3 channel, 7 picture, 8 seconds, 9 cancel button,
     * 10 play button, 16 picture badges, 21 video id.
     */
    private static byte[] autoplayCard(InnertubeEndpoint.Video next) {
        com.viitube.proxy.proto.ProtoWriter card = new com.viitube.proxy.proto.ProtoWriter();
        card.writeBytes(1, formattedBytes(tr("Up next")));
        card.writeBytes(2, formattedBytes(next.title));
        if (!next.channel.isEmpty()) card.writeBytes(3, formattedBytes(next.channel));
        card.writeMessage(7, nextThumbnails(hqThumbnail(next.id), 480, 360));
        card.writeUInt32(8, AUTOPLAY_SECONDS);
        // Both buttons are required: the app drops the whole card when either one is missing.
        card.writeBytes(9, cardButton("Cancel"));
        card.writeBytes(10, cardButton("Play now"));
        String length = lengthText(next.duration);
        if (!length.isEmpty()) {
            card.writeMessage(16, new VideoListProto.VideoWithContextRenderer.Overlays().addTime(
                    new VideoListProto.VideoWithContextRenderer.Overlays.TimeStatus()
                            .addText(browseRuns(length))));
        }
        card.writeString(21, next.id);
        return rawField(92155347, card.toByteArray());
    }

    private static final int AUTOPLAY_SECONDS = 8;

    /** The wrapper around a buttonRenderer with only its label; the app handles the taps. */
    private static byte[] cardButton(String label) {
        com.viitube.proxy.proto.ProtoWriter button = new com.viitube.proxy.proto.ProtoWriter();
        button.writeBytes(5, formattedBytes(tr(label)));
        return rawField(65153809, button.toByteArray());
    }

    /** One entry of the section list, which holds exactly one renderer. */
    private static AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
            .SingleColumnWatchNextResultsContents.Results.ResultsContents listEntry() {
        return new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .SingleColumnWatchNextResultsContents.Results.ResultsContents();
    }

    /**
     * The field of a section list entry that holds the slimVideoMetadataSectionRenderer. 15.33 and
     * 16.02 read it the same way (it is where the app puts the watch page it builds itself, for a
     * video that is loading or saved offline).
     */
    private static final int SLIM_VIDEO_METADATA_SECTION = 216561405;

    /** 15.33+: the box is the element (see tools/make_comments_box_assets.py). */
    private static boolean hasElementCommentsBox() {
        return AppVersion.current().atLeast(15, 33) && asset("comments_box.bin").length > 0
                && asset("comments_box_templates.bin").length > 0;
    }

    private static byte[] utf8(String text) {
        try {
            return text.getBytes("UTF-8");
        } catch (java.io.UnsupportedEncodingException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    /** A renderer container: the message that carries one renderer under its extension number. */
    private static com.viitube.proxy.proto.RawFieldsMessage rendererContainer(
            int rendererField, com.viitube.proxy.proto.ProtoMessage renderer) {
        return new com.viitube.proxy.proto.RawFieldsMessage().addMessage(rendererField, renderer);
    }

    private static AndroidFullNextProto.Continuations nextContinuations(String token) {
        return new AndroidFullNextProto.Continuations().addNext(
                new AndroidFullNextProto.Continuations.NextContinuationData().setToken(token));
    }

    private static AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
            .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer
            relatedSection(List<InnertubeEndpoint.Video> related, long now) {
        AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer section =
                nextSection();
        boolean wide = AppVersion.current().hasWideVideoCards();
        for (InnertubeEndpoint.Video item : related) {
            if (wide) {
                section.addContent(nextSectionContents().addRaw(FEED_VIDEO_RENDERER,
                        new EncodedProtoMessage(wideCardBytes(item, true, now, true))));
            } else {
                section.addContent(nextSectionContents().addNextVideo(nextVideo(item, now)));
            }
        }
        return section;
    }

    /** One comment, as the apps of 2015-2017 draw it, with a "View N replies" line under it. */
    private static AndroidFullNextProto.CommentThreadRenderer commentThread(
            InnertubeEndpoint.Comment comment, long now, String videoId) {
        return commentThread(comment, now, videoId, true);
    }

    private static AndroidFullNextProto.CommentThreadRenderer commentThread(
            InnertubeEndpoint.Comment comment, long now, String videoId, boolean withRepliesAction) {
        return commentThread(comment, now, videoId, withRepliesAction, STYLE_NORMAL);
    }

    /** commentRenderer looks used by the replies panel (see {@link #commentRenderer}). */
    private static final int STYLE_NORMAL = 0;
    private static final int STYLE_PANEL_PARENT = 1;   // name + time above the text
    private static final int STYLE_PANEL_REPLY = 2;    // the same, indented with the small reply avatar

    private static AndroidFullNextProto.CommentThreadRenderer commentThread(
            InnertubeEndpoint.Comment comment, long now, String videoId, boolean withRepliesAction, int style) {
        AndroidFullNextProto.CommentThreadRenderer thread = new AndroidFullNextProto.CommentThreadRenderer()
                .setComment(new AndroidFullNextProto.CommentThreadRenderer.CommentWrapper()
                        .setComment(commentRenderer(comment, now, withRepliesAction ? videoId : "", style, videoId)));
        long replies = parseCount(comment.replyCount);
        if (withRepliesAction && replies > 0) {
            // commentRepliesRenderer acez (thread field 2, union acfd 65060753): its button
            // (field 8, a buttonRenderer abxa {text = 5}) is the "View N replies" line the thread
            // view (rbg -> rba) draws under the comment; the button opens the replies panel below.
            com.viitube.proxy.proto.ProtoWriter button = new com.viitube.proxy.proto.ProtoWriter(); // abxa
            button.writeBytes(5, formattedBytes(viewReplies(comment.replyCount, replies)));
            com.viitube.proxy.proto.ProtoWriter renderer = new com.viitube.proxy.proto.ProtoWriter(); // acez
            if (AppVersion.current().hasNativeDownload() && !comment.id.isEmpty()) {
                // The app's own replies panel (ShowCommentRepliesEngagementPanelCommand).
                button.writeBytes(9, repliesCommand(videoId, comment.id));
            }
            renderer.writeBytes(8, rawField(65153809, button.toByteArray()));
            thread.setRawReplies(rawField(65060753, renderer.toByteArray()));
        }
        return thread;
    }

    private static final int SHOW_COMMENT_REPLIES = 141942083;   // ShowCommentRepliesEngagementPanelCommand

    /** {continuation = 1, title = 3}: the app asks browse with the token and fills its "Replies" panel. */
    private static byte[] repliesCommand(String videoId, String commentId) {
        com.viitube.proxy.proto.ProtoWriter cmd = new com.viitube.proxy.proto.ProtoWriter();
        cmd.writeString(1, YoutubeiEndpoint.repliesToken(videoId, commentId));
        cmd.writeBytes(3, formattedBytes(tr("Replies")));
        return rawField(SHOW_COMMENT_REPLIES, cmd.toByteArray());
    }

    /**
     * The browse answer of the replies panel: one tab whose section list holds the parent comment,
     * the reply box and the replies.
     */
    static byte[] repliesPage(InnertubeEndpoint.Comment parent, List<InnertubeEndpoint.Comment> replies,
                              long now, String videoId, String continuationToken) {
        // Section 1: the parent comment. Section 2: the replies, with the reply box as the section
        // header (a commentsHeaderRenderer whose content slot holds the simplebox; the 15.33.34 app
        // only draws the box there, not as a list item: device test 82024 showed no box).
        AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer parentList =
                nextSection();
        if (parent != null) {
            // Only the parent thread at the top of the Replies page suppresses its bottom
            // comment_divider; ordinary comment lists and individual reply rows keep theirs.
            AndroidFullNextProto.CommentThreadRenderer parentThread =
                    commentThread(parent, now, videoId, false, STYLE_PANEL_PARENT).setHideDivider(true);
            parentList.addContent(nextSectionContents().addCommentThread(parentThread));
        }
        AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer list =
                nextSection();
        {   // shown even when the proxy holds no session; posting needs one
            com.viitube.proxy.proto.ProtoWriter boxHeader = new com.viitube.proxy.proto.ProtoWriter();   // acfr
            boxHeader.writeBytes(2, rawField(93764576, replyBoxPayload(YouTubeAuth.accountPhoto(),
                    tr("Add a public reply..."),
                    parent == null ? "" : InnertubeEndpoint.createReplyParams(videoId, parent.id))));
            list.setSectionHeader(new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                    .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer.Header()
                    .setRaw(rawField(105977417, boxHeader.toByteArray())));
        }
        for (InnertubeEndpoint.Comment reply : replies) {
            list.addContent(nextSectionContents().addCommentThread(commentThread(reply, now, videoId, false, STYLE_PANEL_REPLY)));
        }
        // Keep the composer in the section header and let the app ask the proxy for the next
        // replies page as the user scrolls. Empty threads retain the harmless empty continuation
        // so the client does not discard the header containing the reply composer.
        if (continuationToken != null && !continuationToken.isEmpty()) {
            list.addCommentRequest(commentRequest(continuationToken));
        } else if (replies.isEmpty()) {
            list.addCommentRequest(commentRequest(YoutubeiEndpoint.emptyToken(videoId)));
        }
        com.viitube.proxy.proto.ProtoWriter actualParent = new com.viitube.proxy.proto.ProtoWriter();
        actualParent.writeBytes(50195462, parentList.toByteArray());
        com.viitube.proxy.proto.ProtoWriter actual = new com.viitube.proxy.proto.ProtoWriter();
        actual.writeBytes(50195462, list.toByteArray());
        com.viitube.proxy.proto.ProtoWriter data = new com.viitube.proxy.proto.ProtoWriter();
        if (parent != null) data.writeBytes(1, actualParent.toByteArray());
        data.writeBytes(1, actual.toByteArray());
        com.viitube.proxy.proto.ProtoWriter entry = new com.viitube.proxy.proto.ProtoWriter();
        entry.writeBytes(49399797, data.toByteArray());
        com.viitube.proxy.proto.ProtoWriter tabRenderer = new com.viitube.proxy.proto.ProtoWriter();
        tabRenderer.writeString(2, tr("Replies"));
        tabRenderer.writeInt32(3, 1);
        tabRenderer.writeBytes(4, entry.toByteArray());
        tabRenderer.writeString(11, "comment-replies");
        com.viitube.proxy.proto.ProtoWriter tabs = new com.viitube.proxy.proto.ProtoWriter();
        tabs.writeBytes(58174010, tabRenderer.toByteArray());
        com.viitube.proxy.proto.ProtoWriter single = new com.viitube.proxy.proto.ProtoWriter();
        single.writeBytes(1, tabs.toByteArray());
        com.viitube.proxy.proto.ProtoWriter body = new com.viitube.proxy.proto.ProtoWriter();
        body.writeBytes(58173949, single.toByteArray());
        com.viitube.proxy.proto.ProtoWriter out = new com.viitube.proxy.proto.ProtoWriter();
        out.writeRawBytes(browseRoot().toByteArray());
        out.writeBytes(9, body.toByteArray());
        return out.toByteArray();
    }


    /** One later page of the replies list, appended without replacing the parent or composer. */
    static byte[] repliesContinuation(List<InnertubeEndpoint.Comment> replies, String continuationToken,
                                      String videoId) {
        AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer section =
                nextSection();
        for (InnertubeEndpoint.Comment reply : replies) {
            section.addContent(nextSectionContents().addCommentThread(
                    commentThread(reply, System.currentTimeMillis(), videoId, false, STYLE_PANEL_REPLY)));
        }
        if (continuationToken != null && !continuationToken.isEmpty()) {
            section.addCommentRequest(commentRequest(continuationToken));
        }
        return new AndroidFullNextProto.Root().setContinuation(
                new AndroidFullNextProto.Root.ContinuationContents().addItemSectionContinuation(section))
                .toByteArray();
    }

    private static final class EncodedProtoMessage extends com.viitube.proxy.proto.ProtoMessage {
        private final byte[] encoded;

        EncodedProtoMessage(byte[] encoded) {
            this.encoded = encoded;
        }

        @Override
        public void writeTo(com.viitube.proxy.proto.ProtoWriter writer) {
            writer.writeRawBytes(encoded);
        }

        @Override
        public void mergeFrom(com.viitube.proxy.proto.ProtoReader reader) throws java.io.IOException {
            while (reader.hasMore()) reader.skip(reader.readTag());
        }
    }

    /** "View 66 replies", "View reply"; YouTube's own count text is kept ("1.2K"). */
    private static String viewReplies(String countText, long count) {
        if (isPolish()) {
            if (AppVersion.current().atLeast(16, 2)) {
                return (count == 1 ? "1 odpowiedź" : countText + " odpowiedzi").toUpperCase(java.util.Locale.ROOT);
            }
            return count == 1 ? "Wyświetl odpowiedź" : "Wyświetl " + countText + " odpowiedzi";
        }
        if (AppVersion.current().atLeast(16, 2)) {
            // 16.02+: "3 REPLIES" (no "View"), sent in capitals; the client does not capitalise it.
            return (count == 1 ? "1 reply" : countText + " replies").toUpperCase(java.util.Locale.ROOT);
        }
        return count == 1 ? "View reply" : "View " + countText + " replies";
    }

    /** Encodes the 15.33.34 Lavkf.image -> Lavie -> Bgjz -> Bgjy source hierarchy. */
    private static byte[] commentImageAttachment(InnertubeEndpoint.Comment comment) {
        com.viitube.proxy.proto.ProtoWriter sourceList = new com.viitube.proxy.proto.ProtoWriter();
        for (InnertubeEndpoint.CommentImageSource source : comment.imageSources) {
            if (source == null || source.url == null || source.url.isEmpty()) continue;
            com.viitube.proxy.proto.ProtoWriter thumbnail = new com.viitube.proxy.proto.ProtoWriter();
            thumbnail.writeString(1, source.url); // Bgjy.url
            if (source.width > 0) thumbnail.writeInt32(2, source.width);
            if (source.height > 0) thumbnail.writeInt32(3, source.height);
            sourceList.writeBytes(1, thumbnail.toByteArray()); // Bgjz.thumbnails
        }
        com.viitube.proxy.proto.ProtoWriter image = new com.viitube.proxy.proto.ProtoWriter();
        image.writeBytes(1, sourceList.toByteArray()); // Lavie.image / Bgjz
        com.viitube.proxy.proto.ProtoWriter union = new com.viitube.proxy.proto.ProtoWriter();
        union.writeBytes(120744665, image.toByteArray()); // Lavkf.image (Lavie)
        return union.toByteArray();
    }

    private static AndroidFullNextProto.CommentRenderer commentRenderer(
            InnertubeEndpoint.Comment comment, long now, String videoId) {
        return commentRenderer(comment, now, videoId, STYLE_NORMAL);
    }

    /**
     * Read from 15.33.34 (comment presenter aaui, commentRenderer class awkh). Field 59 is a repeated
     * {style enum}: raw 5 -> inflate comment_infoline_above (author + time over the text, as in the
     * target screenshot); raw 1 -> the third layout (spreads the like/dislike/reply row; device
     * test 82018 showed this, so do NOT use 1). Field 30 is an enum: raw 2 -> reply look
     * (reply_avatar_size, reply_layout_margin_left). 59 is certain (the only repeated field whose
     * element class is awkb); 30 is the first of the three enum fields (30/31/42), picked because the
     * three duplicated name entries in the schema objects array are in the order j, g, F and the app
     * reads j. Not verified on a device.
     */
    private static AndroidFullNextProto.CommentRenderer commentRenderer(
            InnertubeEndpoint.Comment comment, long now, String videoId, int style) {
        return commentRenderer(comment, now, videoId, style, videoId);
    }

    /** The menu still needs the video's id in a replies page, where the reply navigation is disabled. */
    private static AndroidFullNextProto.CommentRenderer commentRenderer(
            InnertubeEndpoint.Comment comment, long now, String videoId, int style, String menuVideoId) {
        String visibleContent = comment.text;
        if (!comment.renderMedia && !comment.imageFileName.isEmpty()) {
            visibleContent = visibleContent.isEmpty() ? comment.imageFileName
                    : visibleContent + "\n" + comment.imageFileName;
        }
        AndroidFullNextProto.CommentRenderer renderer = new AndroidFullNextProto.CommentRenderer()
                .setCommentId(comment.id)
                .setAuthor(nextRuns(comment.author))
                .setContent(nextRuns(visibleContent))
                .setAuthorThumbnail(nextThumbnails(avatarOrDefault(comment.avatar), 48, 48));
        if (comment.renderMedia && !comment.imageSources.isEmpty()
                && AppVersion.current().atLeast(15, 33)) {
            // 15.33.34's Lawkh.z is CommentRenderer field 24, a Lavkf oneof. Its GIF/photo
            // branch is tag 120744665 (Lavie), whose field 1 contains Bgjz image sources.
            // The existing comment presenter reads this field and installs the native image click
            // listener which opens ImageViewerActivity with the serialized commentRenderer.
            renderer.addRawField(24, commentImageAttachment(comment));
            // Field 54 = Lawkh.G (bool). The binder (Laaui) only sets the image's click listener
            // (Laatw -> ImageViewerActivity) and its content description when G is true; without
            // it the photo/GIF draws but tapping it does nothing. Read from the 15.33.34 dex:
            // bool entries of the awkh schema in order = fields 27,40,50,54,79,90 = m,D,H,G,M,O.
            renderer.addVarintField(54, 1);
        }
        if (!comment.authorId.isEmpty()) {
            renderer.setAuthorEndpoint(nextChannelNavigation(comment.authorId));
        }
        // The subtitle line under the author is field 5 (field 28 is not drawn by these apps, which
        // is why the time used to be missing). Keep the time there; the counts go on the buttons.
        String age = commentAge(comment, now);
        if (!age.isEmpty() && comment.edited && AppVersion.current().atLeast(16, 1)) {
            age += isPolish() ? " (edytowano)" : " (edited)";
        }
        if (!age.isEmpty()) renderer.setSecondary(nextRuns(age));
        {   // sent signed out too: without vote tokens the buttons draw but carry no action
            // Like / dislike / reply row with the counts (commentRenderer fields 10 and 28).
            boolean liked = "LIKE".equals(comment.voteStatus);
            String without = comment.likeCount.isEmpty() ? "0" : comment.likeCount;
            String with = comment.likeCountLiked.isEmpty() ? bumpCount(without, 1) : comment.likeCountLiked;
            renderer.addRawField(10, actionButtons(comment.voteStatus, comment.likeAction,
                    comment.unlikeAction, comment.dislikeAction, comment.undislikeAction, with,
                    without, comment.replyCount,
                    // Always tappable (also with 0 replies) so any comment can be replied to.
                    !comment.id.isEmpty()
                            && AppVersion.current().hasNativeDownload() && videoId != null && !videoId.isEmpty()
                            ? repliesCommand(videoId, comment.id) : null,
                    comment.hearted && AppVersion.current().atLeast(17, 0) && creatorHeartWanted()
                            ? creatorHeart(comment.creatorAvatar) : null));
            renderer.addRawField(28, formattedBytes(liked ? with : without));
        }
        // Tapping the comment itself (not a reply inside the replies panel, which gets videoId "")
        // runs the same command as "View N replies". Read from 15.33.34: the comment view's click
        // listener (aatr.onClick) runs awkh.A when presence bit 0x100 of its second word is set;
        // schema entry (field 32, message, hasbit index 40) = that bit. awkh.B (field 38) is the
        // fallback and is left unset. Cross-check: clickTrackingParams (awkh.y, bit 0x10, index 36)
        // is field 19 in the same schema.
        if (style == STYLE_NORMAL && !comment.id.isEmpty() && AppVersion.current().hasNativeDownload()
                && videoId != null && !videoId.isEmpty()) {
            renderer.addRawField(32, repliesCommand(videoId, comment.id));
        }
        if (style == STYLE_NORMAL && AppVersion.current().atLeast(16, 1)) {
            // 16.02+: the main comment list also uses the "info line above" layout: avatar, then
            // "name - time" over the text, like / dislike / reply count under it, the overflow menu at the
            // end. 16.40.36 reads this from Laqfu.L = field 59 (repeated {enum}), raw 5 -> comment_infoline_above
            // (Lxyt.e); with the field absent it inflates comment_infoline_below.
            com.viitube.proxy.proto.ProtoWriter above = new com.viitube.proxy.proto.ProtoWriter();
            above.writeInt32(1, infolineAboveStyle());
            renderer.addRawField(59, above.toByteArray());
        }
        if (style != STYLE_NORMAL && AppVersion.current().hasNativeDownload()) {
            com.viitube.proxy.proto.ProtoWriter above = new com.viitube.proxy.proto.ProtoWriter();
            above.writeInt32(1, infolineAboveStyle());
            renderer.addRawField(59, above.toByteArray());
            if (style == STYLE_PANEL_REPLY) renderer.addVarintField(30, 2);
            // The comment being replied to has the grey background (17.03 screenshot): awkh.g (field 31,
            // enum) goes through awkg.a (raw 2 -> 3) and aaui.b paints cmtBgStyleGrey for 3.
            if (style == STYLE_PANEL_PARENT) renderer.addVarintField(31, 2);
        }
        // Share remains available on every comment. Delete is added only when the parsed author
        // channel is exactly the active account's channel; the registered action is validated again
        // when the app sends it back to /comment/perform_comment_action.
        if (!comment.id.isEmpty()) renderer.addRawField(8, commentMenu(comment, menuVideoId));
        return renderer;
    }

    /**
     * commentRenderer field 59 {enum} picks the comment layout. Lrav.d in 17.03.38 (re-read after v157
     * was wrong): raw 5 -> comment_infoline_above (name and time over the text), raw 1 -> backstage_post
     * (the spread, community-post look, screenshot 85790), none -> comment_infoline_below. Same on 15.33/16.40.
     */
    private static int infolineAboveStyle() {
        return 5;
    }

    /** The comment's ⋮ menu: Share for everyone, Delete only for the active account's own comment. */
    private static byte[] commentMenu(InnertubeEndpoint.Comment comment, String videoId) {
        com.viitube.proxy.proto.ProtoWriter menu = new com.viitube.proxy.proto.ProtoWriter(); // aeaj
        com.viitube.proxy.proto.ProtoWriter share = new com.viitube.proxy.proto.ProtoWriter(); // aeai
        share.writeBytes(1, formattedBytes(tr("Share")));
        share.writeBytes(2, iconBytes(ICON_SHARE));
        AndroidFullNextProto.ButtonEndpoint.ShareIntent intent = new AndroidFullNextProto.ButtonEndpoint.ShareIntent()
                .setType("text/plain")
                .setChooserTitle(tr("Share"))
                .addExtras(new AndroidFullNextProto.ButtonEndpoint.ShareIntent.Extra()
                        .setKey("android.intent.extra.TEXT").setValue(comment.text));
        share.writeBytes(3, new AndroidFullNextProto.ButtonEndpoint().setShare(intent).toByteArray());
        menu.writeBytes(1, rawField(66441108, share.toByteArray()));

        String deleteAction = InnertubeEndpoint.deleteCommentAction(videoId, comment.id, comment.authorId);
        if (!deleteAction.isEmpty()) {
            com.viitube.proxy.proto.ProtoWriter delete = new com.viitube.proxy.proto.ProtoWriter(); // aeai
            delete.writeBytes(1, formattedBytes(tr("Delete")));
            com.viitube.proxy.proto.ProtoWriter endpoint = new com.viitube.proxy.proto.ProtoWriter(); // aemq
            endpoint.writeString(1, deleteAction);
            delete.writeBytes(3, rawField(PERFORM_COMMENT_ACTION, endpoint.toByteArray()));
            menu.writeBytes(1, rawField(66441108, delete.toByteArray()));
        }
        return rawField(66439850, menu.toByteArray()); // aeal
    }

    /**
     * The comments under a video, as the answer to the continuation the watch page asked for.
     * They go back as more entries for the section that is already on screen.
     */
    static byte[] commentsContinuation(List<InnertubeEndpoint.Comment> comments, long now,
                                       String continuationToken, String videoId) {
        AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer section =
                nextSection();
        for (InnertubeEndpoint.Comment comment : comments) {
            section.addContent(nextSectionContents().addCommentThread(
                    commentThread(comment, now, videoId)));
        }
        AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .SingleColumnWatchNextResultsContents.Results results =
                new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                        .SingleColumnWatchNextResultsContents.Results()
                        .addContent(listEntry().addItemSectionRender(section));
        if (continuationToken != null && !continuationToken.isEmpty()) {
            results.addContinuation(nextContinuations(continuationToken));
        }
        // The same kind of answer the related videos give: the comments are the end of the list
        // of the watch page, and the app asks for the next page of that list as it scrolls.
        return new AndroidFullNextProto.Root().setContinuation(
                new AndroidFullNextProto.Root.ContinuationContents()
                        .addSectionListContinuation(results)).toByteArray();
    }

    /**
     * A page of the comments' own section (apps from 12 on): itemSectionContinuation (Root
     * continuationContents 50195462, itemSectionRenderer adpe {contents = 1, continuations = 2,
     * header = 5}). With {@code reloadVideoId} it is the first page of a sort choice, which
     * replaces the section. In the 15.33+ engagement panel the sort menu belongs to the panel
     * header, not to this section continuation.
     */
    static byte[] commentsSection(List<InnertubeEndpoint.Comment> comments, long now,
                                  String continuationToken, String reloadVideoId, boolean newest,
                                  String videoId) {
        AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer section =
                nextSection();
        if (reloadVideoId != null && !AppVersion.current().hasNativeDownload()) {
            section.setSectionHeader(commentsHeader(reloadVideoId, newest));
        }
        for (InnertubeEndpoint.Comment comment : comments) {
            section.addContent(nextSectionContents().addCommentThread(
                    commentThread(comment, now, videoId)));
        }
        if (continuationToken != null && !continuationToken.isEmpty()) {
            section.addCommentRequest(commentRequest(continuationToken));
        }
        return new AndroidFullNextProto.Root().setContinuation(
                new AndroidFullNextProto.Root.ContinuationContents()
                        .addItemSectionContinuation(section)).toByteArray();
    }

    /**
     * 15.33.34: the answer to a sort choice made in the comments panel. The app hands the answer to
     * the panel's list (the panel holds a section list), so it is a section list continuation that
     * replaces the list with the comments section, header (sort menu, new-comment box) included.
     * The small item section continuation used before left the panel showing the top comments.
     */
    static byte[] commentsPanelReload(List<InnertubeEndpoint.Comment> comments, long now,
                                      String continuationToken, boolean newest, String videoId) {
        AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer section =
                nextSection().setSectionHeader(commentsHeader(videoId, newest));
        for (InnertubeEndpoint.Comment comment : comments) {
            section.addContent(nextSectionContents().addCommentThread(commentThread(comment, now, videoId)));
        }
        if (continuationToken != null && !continuationToken.isEmpty()) {
            section.addCommentRequest(commentRequest(continuationToken));
        }
        AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .SingleColumnWatchNextResultsContents.Results results =
                new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                        .SingleColumnWatchNextResultsContents.Results()
                        .addContent(listEntry().addItemSectionRender(section));
        return new AndroidFullNextProto.Root().setContinuation(
                new AndroidFullNextProto.Root.ContinuationContents()
                        .addSectionListContinuation(results)).toByteArray();
    }

    /** The token the app sends back to ask for the comments of a video. */
    private static AndroidFullNextProto.NextRequest commentRequest(String token) {
        return new AndroidFullNextProto.NextRequest().addContinuation(
                new AndroidFullNextProto.NextRequest.ContinuationData().setToken(token));
    }

    /** More related videos for the list under a video, as the answer to a continuation request. */
    static byte[] relatedContinuation(List<InnertubeEndpoint.Video> related, long now,
                                      String continuationToken) {
        AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .SingleColumnWatchNextResultsContents.Results results =
                new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                        .SingleColumnWatchNextResultsContents.Results()
                        .addContent(listEntry().addItemSectionRender(relatedSection(related, now)));
        if (continuationToken != null && !continuationToken.isEmpty()) {
            results.addContinuation(nextContinuations(continuationToken));
        }
        return new AndroidFullNextProto.Root().setContinuation(
                new AndroidFullNextProto.Root.ContinuationContents()
                        .addSectionListContinuation(results)).toByteArray();
    }

    /** The subscribe button; the 2017 apps read the subscriber count out of it. */
    private static AndroidFullNextProto.AuthorRendererData.SubscribeButtonData.SubContents
            nextSubscribeButton(String channelId, String subscribers) {
        return nextSubscribeButton(channelId, subscribers, false);
    }

    /** {@code plainLabels}: no red colour on the labels (the Shorts button is a red box itself). */
    private static AndroidFullNextProto.AuthorRendererData.SubscribeButtonData.SubContents
            nextSubscribeButton(String channelId, String subscribers, boolean plainLabels) {
        final boolean red = !plainLabels && AppVersion.current().hasNativeDownload();
        AndroidFullNextProto.AuthorRendererData.SubscribeButtonData.SubContents subscribe =
                new AndroidFullNextProto.AuthorRendererData.SubscribeButtonData.SubContents()
                        .setChannelId(channelId)
                        .setInt3(AccountActions.isSubscribed(channelId) ? 1 : 0).setInt4(1)
                        // Field 6 is the button's style. 15.33.34 (flj.a) draws the YouTube mark in front of the
                        // label for style 0 and none for style 1; the icon message (field 17) is left out.
                        .setInt6(AppVersion.current().hasNativeDownload() ? 1 : 0).setInt8(0)
                        // 15.33.34 draws the label as sent, so "SUBSCRIBE" goes out red there.
                        .setSubscribeButton(red
                                ? nextRunsBoldRed("SUBSCRIBE") : nextRunsBold("SUBSCRIBE"))
                        .setSubscribedLabel(nextRunsBold("SUBSCRIBED"))
                        .setSubscribeLabel(red
                                ? nextRunsBoldRed("SUBSCRIBE") : nextRunsBold("SUBSCRIBE"))
                        .setUnsubscribeLabel(nextRunsBold("UNSUBSCRIBE"))
                        .addAction(new AndroidFullNextProto.AuthorRendererData.SubscribeButtonData.SubContents
                                .SubAction().addSubscr1(new AndroidFullNextProto.AuthorRendererData
                                        .SubscribeButtonData.SubContents.SubAction.Sub1()
                                        .setId(channelId).setParams("b")))
                        .addAction(new AndroidFullNextProto.AuthorRendererData.SubscribeButtonData.SubContents
                                .SubAction().addSubscr2(new AndroidFullNextProto.AuthorRendererData
                                        .SubscribeButtonData.SubContents.SubAction.Sub2()
                                        .setId(channelId).setParams("c")))
                        .setIdentifier("watch-subscribe");
        long count = parseCount(subscribers);
        if (count > 0) {
            // Field 20 is the line of the expanded panel and field 23 the one of the collapsed
            // panel, the other way round from what their names on the reference server suggest.
            subscribe.setShortSubscriberCount(nextRuns(fullCount(count, "subscriber", "subscribers")));
            subscribe.setLongSubscriberCount(nextRuns(shortCount(count, "subscribers")));
        }
        return subscribe;
    }

    /**
     * The share sheet of the system, as the 2017 apps build it: every extra of an ACTION_SEND
     * intent, its type and the title of the chooser.
     */
    private static AndroidFullNextProto.ButtonEndpoint shareEndpoint(String videoId, String title) {
        AndroidFullNextProto.ButtonEndpoint.ShareIntent share =
                new AndroidFullNextProto.ButtonEndpoint.ShareIntent()
                        .setType("text/plain")
                        .setChooserTitle(tr("Share"))
                        .addExtras(new AndroidFullNextProto.ButtonEndpoint.ShareIntent.Extra()
                                .setKey("android.intent.extra.TEXT")
                                .setValue("https://youtu.be/" + videoId))
                        .addExtras(new AndroidFullNextProto.ButtonEndpoint.ShareIntent.Extra()
                                .setKey("android.intent.extra.SUBJECT")
                                .setValue(title));
        return new AndroidFullNextProto.ButtonEndpoint().setShare(share);
    }

    private static byte[] channelHeaderButton(String text) {
        com.viitube.proxy.proto.ProtoWriter button = new com.viitube.proxy.proto.ProtoWriter(); // buttonRenderer (65153809)
        button.writeBytes(10, formattedBytes(text));
        return rawField(65153809, button.toByteArray());
    }

    /**
     * The like or the dislike button: a toggle whose taps send likeEndpoints (like/like or
     * like/dislike, then like/removelike), which the proxy carries out on the signed-in account.
     * Toggled, it shows the count one higher.
     */
    private static AndroidFullNextProto.SlimMetadataButton likeButton(String videoId, boolean like,
                                                                     long count, String label,
                                                                     boolean rated) {
        // Already rated: the count includes the account's own vote, so "off" is one lower.
        long off = rated ? Math.max(0, count - 1) : count;
        AndroidFullNextProto.ToggleButtonRenderer toggle = new AndroidFullNextProto.ToggleButtonRenderer()
                .setIsToggled(rated ? 1 : 0)
                .setDefaultIcon(new AndroidFullNextProto.IconContainer()
                        .setIconType(like ? ICON_LIKE : ICON_DISLIKE))
                // LIKE_SELECTED / DISLIKE_SELECTED: the blue thumbs (IconType 301/302, gsu).
                .setToggledIcon(new AndroidFullNextProto.IconContainer()
                        .setIconType(like ? ICON_LIKE_SELECTED : ICON_DISLIKE_SELECTED))
                .setDefaultText(nextRuns(off > 0 ? shortNumber(off) : label))
                .setToggledText(nextRuns(shortNumber(off + 1)))
                .setDefaultServiceEndpoint(new LikeProto.Endpoint(
                        like ? LikeProto.LIKE : LikeProto.DISLIKE, videoId))
                .setToggledServiceEndpoint(new LikeProto.Endpoint(LikeProto.INDIFFERENT, videoId));
        return new AndroidFullNextProto.SlimMetadataButton()
                .setToggleButton(new LikeProto.SlimToggleButton(videoId, like, toggle));
    }

    /**
     * The Download button of 15.33: a slim button flagged offline (field 12), which the app draws
     * with its own offline arrow. It shows only when the player response carries the matching
     * offlineability (field 10 of playabilityStatus), which {@link #player} adds for these apps.
     */
    private static AndroidFullNextProto.SlimMetadataButton offlineButton(String text) {
        AndroidFullNextProto.SlimMetadataButton button = slimButton(ICON_DOWNLOAD, text);
        for (AndroidFullNextProto.SlimMetadataButton.SlimMetadataButtonRenderer renderer
                : button.getButtonList()) {
            renderer.setOffline(true);
        }
        return button;
    }

    /** One of the buttons under the video of the 2017 apps' watch page. */
    private static AndroidFullNextProto.SlimMetadataButton slimButton(int icon, String text) {
        return slimButton(icon, text, null);
    }

    private static AndroidFullNextProto.SlimMetadataButton slimButton(int icon, String text,
                                                                     AndroidFullNextProto.ButtonEndpoint endpoint) {
        AndroidFullNextProto.ButtonRenderer button = new AndroidFullNextProto.ButtonRenderer()
                .setText(nextRuns(text))
                .setIcon(new AndroidFullNextProto.IconContainer().setIconType(icon));
        if (endpoint != null) {
            button.setServiceEndpoint(endpoint).setNavigationEndpoint(endpoint);
        }
        return new AndroidFullNextProto.SlimMetadataButton().addButton(
                new AndroidFullNextProto.SlimMetadataButton.SlimMetadataButtonRenderer().setButton(
                        new AndroidFullNextProto.SlimMetadataButton.SlimMetadataButtonRenderer
                                .ButtonContainer().setButton(button)));
    }

    /**
     * The watch metadata of the 2017 apps: title, the collapsed and the expanded subtitle, the
     * like and dislike buttons, the channel row and the description (the apps show it after the
     * panel is expanded).
     */
    /** Apps from this version on get "Up next" with the Autoplay switch over the related videos. */
    static final int AUTOPLAY_SWITCH_VERSION = 11;

    /** Apps from this version on draw a Download button in the row under a video. */
    private static final int DOWNLOAD_BUTTON_VERSION = 14;


    /**
     * 16.01+ apps no longer read slimVideoMetadataRenderer. The watch metadata is a section
     * whose itemSectionRendererContents carries one renderer extension. Each renderer needs its
     * own section-list entry; wrapping them in an extra 111078448 field makes the client skip them.
     */
    private static AndroidFullNextProto.SlimVideoMetadataRenderer slimMetadata(
            InnertubeEndpoint.WatchPage page,
            AndroidFullNextProto.AuthorRendererData.SubscribeButtonData.SubContents subscribe,
            long now, int clientMajorVersion, boolean newLayout) {
        InnertubeEndpoint.Video video = page.video;
        long views = parseCount(video.views);
        long likes = parseCount(video.likes);
        String age = ageOf(video, now);
        if (age.isEmpty()) age = relativeOr(page.dateText, now);
        // Expanded (description open): the upload date instead of the relative age.
        String uploaded = publishedOnOf(video, page.dateText);
        if (uploaded.startsWith("Published on ")) uploaded = uploaded.substring("Published on ".length());
        if (uploaded.isEmpty()) uploaded = age;
        String expanded = fullCount(views, "view", "views");
        if (!uploaded.isEmpty()) expanded = expanded + " \u00b7 " + uploaded;

        String collapsed = shortCount(views, "views");
        if (!age.isEmpty()) collapsed = collapsed + " \u00b7 " + age;

        AndroidFullNextProto.SlimVideoMetadataRenderer slim =
                new AndroidFullNextProto.SlimVideoMetadataRenderer()
                        .setTitle(nextRuns(video.title))
                        .setCollapsedSubtitle(nextRuns(collapsed))
                        .setExpandedSubtitle(nextRuns(expanded))
                        .setVideoId(video.id);
        if (!video.description.isEmpty()) slim.setDescription(linkedRuns(video.description));
        long dislikes = parseCount(video.dislikes);
        slim.addButtons(likeButton(video.id, true, likes, tr("Like"), "LIKE".equals(page.likeStatus)));
        slim.addButtons(likeButton(video.id, false, dislikes, tr("Dislike"), "DISLIKE".equals(page.likeStatus)));
        slim.addButtons(slimButton(ICON_SHARE, tr("Share"), shareEndpoint(video.id, video.title)));
        if (clientMajorVersion >= DOWNLOAD_BUTTON_VERSION) {
            // 14.x draws a plain button in the row; 15.33 has the app's own offline button, which
            // is the same row flagged as such and fed by the player response (see player()).
            slim.addButtons(AppVersion.current().hasNativeDownload()
                    ? offlineButton(tr("Download")) : slimButton(ICON_DOWNLOAD, tr("Download")));
        }
        slim.addButtons(slimButton(470, tr("Save"),
                new AndroidFullNextProto.ButtonEndpoint().setAddToPlaylist(video.id)));
        // No Create button in the watch page's action row (removed on request, 2026-12-18).

        AndroidFullNextProto.SlimOwner.SlimOwnerRenderer owner =
                new AndroidFullNextProto.SlimOwner.SlimOwnerRenderer()
                        .setAvatar(nextThumbnails(avatarOrDefault(page.ownerAvatar), 88, 88))
                        .setTitle(nextRuns(video.channel));
        if (!video.channelId.isEmpty()) owner.setNavigation(nextChannelNavigation(video.channelId));
        // No subscribe button on the account's own channel.
        if (!ownChannel(video.channelId)) {
            owner.setSubscribeButton(new AndroidFullNextProto.SlimOwner.SlimOwnerRenderer
                    .SubscribeContainer().addButton(subscribe));
        }
        String subscribers = subscriberText(page.subscribers);
        if (!subscribers.isEmpty()) owner.setSubscribeCount(nextRuns(subscribers));
        slim.setOwner(new AndroidFullNextProto.SlimOwner().addOwner(owner));
        return slim;
    }

    private static AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
            .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer nextSection() {
        return new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer();
    }

    private static AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
            .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer
            .ItemSectionRendererContents nextSectionContents() {
        return new AndroidFullNextProto.Root.Contents.SingleColumnWatchNextResults
                .SingleColumnWatchNextResultsContents.Results.ResultsContents.ItemSectionRenderer
                .ItemSectionRendererContents();
    }

    // ------------------------------------------------------------------ player (android_player)

    static final class PlayerInfo {
        String videoId = "";
        String title = "";
        int lengthSeconds;
        String channelId = "";
        String author = "";
        String description = "";
        long viewCount;
        /** Set when there is nothing to play; the app shows it instead of starting the player. */
        String error = "";
        final java.util.List<StreamFormat> formats = new java.util.ArrayList<StreamFormat>();
        final java.util.List<CaptionTrack> captions = new java.util.ArrayList<CaptionTrack>();
    }

    /** One subtitle track of the player answer. */
    static final class CaptionTrack {
        final String url;
        final String name;
        final String languageCode;
        final String vssId;
        final boolean translatable;

        CaptionTrack(String url, String name, String languageCode, String vssId, boolean translatable) {
            this.url = url;
            this.name = name;
            this.languageCode = languageCode;
            this.vssId = vssId;
            this.translatable = translatable;
        }
    }

    static final class StreamFormat {
        final int itag;
        final String url;
        final int width;
        final int height;
        final String quality;
        final String label;
        final String mimeType;
        /** Set when the format belongs in the adaptive list of the answer instead of the plain one. */
        boolean adaptive;
        int bitrate;
        long contentLength;
        int[] initRange;
        int[] indexRange;

        StreamFormat(int itag, String url, int width, int height, String quality, String label,
                     String mimeType) {
            this.itag = itag;
            this.url = url;
            this.width = width;
            this.height = height;
            this.quality = quality;
            this.label = label;
            this.mimeType = mimeType;
        }
    }

    static StreamFormat progressive360p(String url) {
        return new StreamFormat(18, url, 640, 360, "medium", "360p",
                "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"");
    }

    /**
     * The audio-only file the apps ask for when they play a video in the background. Without one
     * they log "No streaming data available for background playback" and stop at the lock screen.
     */
    static StreamFormat audioOnly(String url) {
        return new StreamFormat(140, url, 0, 0, "tiny", "",
                "audio/mp4; codecs=\"mp4a.40.2\"");
    }

    /**
     * The sound of the video as an adaptive stream. The apps keep two lists of formats: playing
     * a video on screen reads the plain one, playing it in the background reads the adaptive one
     * and only accepts itag 139 or 140 in it ("Audio not supported/available" otherwise), so the
     * same file is offered in both.
     */
    static StreamFormat adaptiveAudio(int itag, String url, String mimeType, int bitrate,
                                      long contentLength, int[] initRange, int[] indexRange) {
        StreamFormat format = new StreamFormat(itag == 139 ? 139 : 140, url, 0, 0, "tiny", "",
                mimeType.isEmpty() ? "audio/mp4; codecs=\"mp4a.40.2\"" : mimeType);
        format.adaptive = true;
        format.bitrate = bitrate;
        format.contentLength = contentLength;
        format.initRange = initRange;
        format.indexRange = indexRange;
        return format;
    }

    static StreamFormat muxed720p(String url) {
        return muxedQuality(720, url);
    }

    /**
     * One quality of the stream this proxy muxes. The itag and the quality name are YouTube's
     * own for that height - 17, 36, 18, 59, 22, 37 - because that is the table these apps were
     * written against; a number they do not know is dropped from their quality menu.
     */
    static StreamFormat muxedQuality(int height, String url) {
        int itag;
        String quality;
        if (height >= 1080) {
            itag = 37;
            quality = "hd1080";
        } else if (height >= 720) {
            itag = 22;
            quality = "hd720";
        } else if (height >= 480) {
            itag = 59;
            quality = "large";
        } else if (height >= 360) {
            itag = 18;
            quality = "medium";
        } else if (height >= 240) {
            itag = 36;
            quality = "small";
        } else {
            itag = 17;
            quality = "tiny";
        }
        // The H.264 level has to allow the size: the app drops a format its decoder cannot take,
        // and level 3.1 (64001F) stops at 720p - 1080p is level 4.0 (640028), as YouTube's own.
        String level = height > 720 ? "640028" : "64001F";
        return new StreamFormat(itag, url, height * 16 / 9, height, quality, height + "p",
                "video/mp4; codecs=\"avc1." + level + ", mp4a.40.2\"");
    }

    static byte[] player(PlayerInfo info) {
        AndroidPlayerProto.Root root = new AndroidPlayerProto.Root();
        AndroidPlayerProto.Root.PlayabilityStatus playability = new AndroidPlayerProto.Root.PlayabilityStatus();
        if (info.error.isEmpty() && !info.formats.isEmpty()) {
            playability.setStatus(0).setPlayableInEmbed(1).setContentParams("CAESAggB");
            if (AppVersion.current().hasNativeDownload()) {
                // The text and icon of 15.33's own Download button (its presenter reads them from
                // here; the button of the watch page is flagged offline to match).
                playability.setOfflineability(new AndroidPlayerProto.Root.PlayabilityStatus
                        .OfflineabilityRenderer().setButton(new AndroidPlayerProto.Root.PlayabilityStatus
                        .OfflineabilityRenderer.ButtonRenderer()
                        .setText(new AndroidPlayerProto.TextRuns().addRun(
                                new AndroidPlayerProto.TextRuns.TextRun().setText(tr("Download"))))
                        .setIcon(new AndroidPlayerProto.Root.PlayabilityStatus.OfflineabilityRenderer
                                .ButtonRenderer.IconContainer().setIconType(ICON_DOWNLOAD))));
            }
        } else {
            // Innertube status 2 is UNPLAYABLE; the reason is shown to the user.
            playability.setStatus(2).setError(info.error.isEmpty()
                    ? "This video is not available on this device" : info.error);
        }
        root.addPlayability(playability);

        if (!info.formats.isEmpty()) {
            AndroidPlayerProto.Root.PlayerFormats formats = new AndroidPlayerProto.Root.PlayerFormats()
                    .setExpiresInSeconds(21540);
            for (StreamFormat format : info.formats) {
                AndroidPlayerProto.Root.PlayerFormats.Format entry =
                        new AndroidPlayerProto.Root.PlayerFormats.Format()
                                .setFormatId(format.itag)
                                .setUrl(format.url)
                                .setMimeType(format.mimeType)
                                .setVideoWidth(format.width)
                                .setVideoHeight(format.height)
                                .setVideoQuality(format.quality)
                                .setQualityLabel(format.label)
                                .setSortKey(format.height);
                if (!format.adaptive) {
                    formats.addNondashFormat(entry);
                    continue;
                }
                entry.setTotalBitrate(format.bitrate).setContentLength(format.contentLength);
                if (format.initRange != null) {
                    entry.addInitRange(new AndroidPlayerProto.NumberRange()
                            .setStart(format.initRange[0]).setEnd(format.initRange[1]));
                }
                if (format.indexRange != null) {
                    entry.addIndexRange(new AndroidPlayerProto.NumberRange()
                            .setStart(format.indexRange[0]).setEnd(format.indexRange[1]));
                }
                formats.addDashFormat(entry);
            }
            root.addFormats(formats);
        }

        // The subtitle tracks. The app fetches the link of a track as it is, so it points back
        // at this proxy, which turns YouTube's own answer into the transcript these apps read.
        if (!info.captions.isEmpty()) {
            AndroidPlayerProto.Root.CaptionTracks.Contents tracks =
                    new AndroidPlayerProto.Root.CaptionTracks.Contents();
            for (CaptionTrack track : info.captions) {
                tracks.addTrack(new AndroidPlayerProto.Root.CaptionTracks.Contents.CaptionTrack()
                        .setUrl(track.url)
                        .addName(new AndroidPlayerProto.TextRuns().addRun(
                                new AndroidPlayerProto.TextRuns.TextRun().setText(track.name)))
                        .setVssId(track.vssId)
                        .setLanguageCode(track.languageCode)
                        .setIsTranslatable(track.translatable ? 1 : 0));
            }
            // The audio track the subtitles belong to. Without it the app has nothing to read
            // the list of tracks out of, and starting the video ends in a NullPointerException.
            AndroidPlayerProto.Root.CaptionTracks.Contents.AudioTracks audio =
                    new AndroidPlayerProto.Root.CaptionTracks.Contents.AudioTracks();
            for (int i = 0; i < info.captions.size(); i++) audio.addCaptionTrackIndices(i);
            tracks.addAudioTrack(audio.setDefaultCaptionTrackIndex(0)).setDefaultAudioTrackIndex(0);
            root.addCaptions(new AndroidPlayerProto.Root.CaptionTracks().addContent(tracks));
        }

        root.addVideoMetadata(new AndroidPlayerProto.Root.Metadata()
                .setId(info.videoId)
                .setTitle(info.title)
                .setVideoLength(info.lengthSeconds)
                .setChannelId(info.channelId)
                .setDescription(info.description)
                .setViewCount(Long.toString(info.viewCount))
                .setAuthorName(info.author)
                .setIsOwnerViewing(0)
                .setIsCrawlable(0)
                .setAllowRatings(1)
                .setIsPrivate(0)
                .setIsUnpluggedCorpus(0)
                .setIsLiveContent(0));
        root.setPbVarious69("CAA%3D");
        return root.toByteArray();
    }

    // ------------------------------------------------------------------ guide and resolve_url

    private static AndroidGuideProto.BrowseNavigation guideNavigation(String browseId) {
        return new AndroidGuideProto.BrowseNavigation().addData(
                new AndroidGuideProto.BrowseNavigation.BrowseData().setBrowseId(browseId));
    }

    private static AndroidGuideProto.TextRuns guideRuns(String text) {
        return new AndroidGuideProto.TextRuns().addRun(new AndroidGuideProto.TextRuns.TextRun().setText(text));
    }

    /** A Short for the Shorts tab to open; set before the guide is built. */
    static volatile String shortsVideoId = "";

    /** 16+: the tab opens the Shorts player (reelWatchEndpoint 139608561, videoId = 1). */
    private static AndroidGuideProto.PivotBarItem shortsPivotItem() {
        String id = shortsVideoId;
        if (AppVersion.current().major < 16 || id.isEmpty()) {
            return pivotItem("FEshorts", "Shorts", ICON_PIVOT_SHORTS);
        }
        com.viitube.proxy.proto.ProtoWriter reel = new com.viitube.proxy.proto.ProtoWriter();
        reel.writeString(1, id);
        reel.writeInt32(12, 2);          // sequenceProvider = RPC
        reel.writeString(13, "reel:" + id);
        AndroidGuideProto.PivotBarItem.PivotBarItemRenderer item = new AndroidGuideProto.PivotBarItem.PivotBarItemRenderer()
                .setPivotIdentifier("FEshorts")
                .addIcon(new AndroidGuideProto.PivotBarItem.PivotBarItemRenderer.IconContainer()
                        .setIconType(ICON_PIVOT_SHORTS));
        item.addTitle(guideRuns("Shorts"));
        item.addRawField(2, rawField(139608561, reel.toByteArray()));
        return new AndroidGuideProto.PivotBarItem().addItem(item);
    }

    private static AndroidGuideProto.PivotBarItem pivotItem(String identifier, String title, int icon) {
        AndroidGuideProto.PivotBarItem.PivotBarItemRenderer item = new AndroidGuideProto.PivotBarItem.PivotBarItemRenderer()
                .setPivotIdentifier(identifier)
                .addNavigation(guideNavigation(identifier))
                .addIcon(new AndroidGuideProto.PivotBarItem.PivotBarItemRenderer.IconContainer()
                        .setIconType(icon));
        if (title != null) {
            if (title.isEmpty()) {
                item.addTitle(new AndroidGuideProto.TextRuns().addRun(new AndroidGuideProto.TextRuns.TextRun().setText("")));
            } else {
                item.addTitle(guideRuns(title));
            }
        }
        return new AndroidGuideProto.PivotBarItem().addItem(item);
    }

    /**
     * The Create (+) tab of the bottom bar (16.x/17.x), built from the Layout dropdowns.
     * Uses InnerTube's pivotBarIconOnlyItemRenderer (field tag 318370163) inside PivotBarSupportedRenderers.
     * This schema omits the title field entirely, causing YouTube 16.40.36 to inflate the image_only_tab
     * template (a single centered ImageView) without inflating any TextView in the view hierarchy.
     */
    static boolean hasCreationSheet() {
        return AppVersion.current().atLeast(15, 33);
    }

    private static byte[] message(int field, byte[] value) {
        com.viitube.proxy.proto.ProtoWriter writer = new com.viitube.proxy.proto.ProtoWriter();
        writer.writeBytes(field, value);
        return writer.toByteArray();
    }

    private static byte[] creationButton(String title, int icon, int endpointField, byte[] endpoint) {
        com.viitube.proxy.proto.ProtoWriter type = new com.viitube.proxy.proto.ProtoWriter();
        type.writeInt32(1, icon);
        com.viitube.proxy.proto.ProtoWriter button = new com.viitube.proxy.proto.ProtoWriter();
        button.writeMessage(5, browseRuns(tr(title)));
        button.writeBytes(8, type.toByteArray());
        button.writeBytes(9, message(endpointField, endpoint));
        return message(65153809, button.toByteArray()); // buttonRenderer
    }

    private static byte[] creationLink(String title, int icon, String url) {
        com.viitube.proxy.proto.ProtoWriter link = new com.viitube.proxy.proto.ProtoWriter();
        link.writeString(1, url);
        return creationButton(title, icon, 49679253, link.toByteArray()); // urlEndpoint
    }

    /**
     * NavigationEndpoint bytes that open the client's own "Create" bottom sheet (15.33.34 Lgpk,
     * 17.03.38 Linz):
     * creationEntryEndpoint {1: {144798207: {items = 1, title = 2}}}.
     */
    static byte[] creationSheetEndpoint() {
        String channel = YouTubeAuth.ownChannel();
        com.viitube.proxy.proto.ProtoWriter sheet = new com.viitube.proxy.proto.ProtoWriter();
        if (AppVersion.current().atLeast(16, 1)) {
            // shortsCreationEndpoint, uploadEndpoint, then the live dashboard page.
            sheet.writeBytes(1, creationButton("Create a Short", ICON_PIVOT_SHORTS, 307460408, new byte[0]));
            sheet.writeBytes(1, creationButton("Upload a video", 492, 63555155, new byte[0]));
            sheet.writeBytes(1, creationLink("Go live", 493, "https://www.youtube.com/live_dashboard"));
            sheet.writeMessage(2, browseRuns(tr("Create")));
            return message(144891985, message(1, message(144798207, sheet.toByteArray())));
        }
        sheet.writeBytes(1, creationButton("Video", 670, 98957793, new byte[0]));
        sheet.writeBytes(1, creationLink("Live", 102, "https://www.youtube.com/live_dashboard"));
        sheet.writeBytes(1, creationLink("Story", 715, "https://www.youtube.com/"));
        sheet.writeBytes(1, creationLink("Post", 174, channel.isEmpty() ? "https://www.youtube.com/"
                : "https://www.youtube.com/channel/" + channel + "/community"));
        sheet.writeMessage(2, browseRuns(tr("Create")));
        return message(144891985, message(1, message(144798207, sheet.toByteArray())));
    }

    private static AndroidGuideProto.PivotBarItem createPivotItem(Config config) {
        String labelMode = config == null ? "none" : config.getString("create_label", "none");
        String dest = config == null ? "uploads_creation" : config.getString("create_dest", "uploads_creation");
        int icon = ICON_PIVOT_ADD;
        if (config != null) {
            try {
                icon = Integer.parseInt(config.getString("create_icon", "734"));
            } catch (NumberFormatException ignored) {
            }
        }
        String browseId = "upload".equals(dest) ? "FEupload" : "FEuploads";
        String identifier = "uploads_creation".equals(dest) ? "pivot-creation" : browseId;
        boolean uploadFlag = "upload".equals(dest) || "uploads_flag".equals(dest) || "uploads_creation".equals(dest);

        // Navigation Endpoint
        AndroidGuideProto.BrowseNavigation nav = guideNavigation(browseId);
        if (uploadFlag) nav.setUpload(true);

        // Accessibility data
        com.viitube.proxy.proto.ProtoWriter accessibilityData = new com.viitube.proxy.proto.ProtoWriter();
        accessibilityData.writeString(1, tr("Create"));

        com.viitube.proxy.proto.ProtoWriter accessibility = new com.viitube.proxy.proto.ProtoWriter();
        accessibility.writeString(1, tr("Create"));
        accessibility.writeBytes(2, accessibilityData.toByteArray());

        // 1. PivotBarIconOnlyItemRenderer (field tag 318370163)
        com.viitube.proxy.proto.ProtoWriter iconOnly = new com.viitube.proxy.proto.ProtoWriter();
        iconOnly.writeString(1, identifier);                 // field 1: pivot_identifier
        // field 3 is the tap endpoint; field 2 is a string (17.03.38 Lajbl).
        if (hasCreationSheet()) {
            iconOnly.writeBytes(3, creationSheetEndpoint());
        } else {
            iconOnly.writeMessage(3, nav);
        }
        iconOnly.writeBytes(4, accessibility.toByteArray());  // field 4: accessibility

        com.viitube.proxy.proto.ProtoWriter iconContainer = new com.viitube.proxy.proto.ProtoWriter();
        iconContainer.writeInt32(1, icon);
        iconOnly.writeBytes(5, iconContainer.toByteArray());  // field 5: icon (CREATION_PIVOT 734)

        iconOnly.writeBytes(8, accessibility.toByteArray());  // field 8: accessibility

        byte[] iconOnlyBytes = iconOnly.toByteArray();

        // 2. PivotBarItemRenderer fallback (field tag 117501096) for older 16.02 null-safety
        AndroidGuideProto.PivotBarItem.PivotBarItemRenderer renderer = new AndroidGuideProto.PivotBarItem.PivotBarItemRenderer()
                .setPivotIdentifier(identifier)
                .addIcon(new AndroidGuideProto.PivotBarItem.PivotBarItemRenderer.IconContainer().setIconType(icon));
        if (hasCreationSheet()) {
            renderer.addRawField(2, creationSheetEndpoint());
        } else {
            renderer.addNavigation(nav);
        }

        renderer.addRawField(4, accessibility.toByteArray());
        renderer.addRawField(8, accessibility.toByteArray());

        if ("none".equals(labelMode)) {
            renderer.addTitle(new AndroidGuideProto.TextRuns());
        } else if ("space".equals(labelMode)) {
            renderer.addTitle(guideRuns(" "));
        } else if ("create".equals(labelMode)) {
            renderer.addTitle(guideRuns(tr("Create")));
        } else {
            renderer.addTitle(new AndroidGuideProto.TextRuns().addRun(new AndroidGuideProto.TextRuns.TextRun().setText("")));
        }

        AndroidGuideProto.PivotBarItem item = new AndroidGuideProto.PivotBarItem();
        item.addRawField(318370163, iconOnlyBytes); // InnerTube pivotBarIconOnlyItemRenderer (318370163)
        item.addItem(renderer);                     // PivotBarItemRenderer fallback (117501096)

        return item;
    }

    private static AndroidGuideProto.PivotBarItem pivotButton(int icon) {
        return createPivotItem(null);
    }

    /**
     * The classic bottom bar of the 2017 apps, as an item of the guide answer: Home, Trending,
     * Subscriptions and Library (Explore in Trending's place from 15.33). The app reads the pivot bar out of the guide response it keeps on
     * disk, so it appears on the next start of the app.
     */
    /**
     * The 15.33.34 bottom bar (15.33 to 15.49): Home, Explore, Subscriptions, Activity, Library.
     * Fixed on purpose: it ignores the new_layout / swap_shorts_explore / header_create settings and
     * the sign-in state, and uses only IconTypes that 15.33.34's icon table (gdo) has a drawable for
     * (406, 292, 408, 355, 410). Any other id resolves to resource 0 and crashes the pivot bar.
     */
    private static AndroidGuideProto.Root.Items.PivotBarRenderer classicPivotBar(Config config) {
        boolean atLeast1533 = AppVersion.current().atLeast(15, 33);
        AndroidGuideProto.Root.Items.PivotBarRenderer bar = new AndroidGuideProto.Root.Items.PivotBarRenderer()
                .addItems(pivotItem("FEwhat_to_watch", "Home", ICON_PIVOT_HOME))
                .addItems(pivotItem(atLeast1533 ? "FEexplore" : "FEtrending",
                        atLeast1533 ? "Explore" : "Trending",
                        atLeast1533 ? ICON_PIVOT_EXPLORE : ICON_TAB_TRENDING));
        if (createInClassicPivot(config)) bar.addItems(createPivotItem(config)); // same button as 16.01+
        bar.addItems(pivotItem("FEsubscriptions", "Subscriptions", ICON_PIVOT_SUBSCRIPTIONS));
        if (AppVersion.current().isV13ToV1519()) bar.addItems(notificationsPivotItem());
        return bar
                .addItems(pivotItem("FElibrary", "Library",
                        atLeast1533 ? ICON_PIVOT_LIBRARY_1533 : ICON_PIVOT_LIBRARY));
    }

    private static AndroidGuideProto.PivotBarItem notificationsPivotItem() {
        return pivotItem("FEnotifications_inbox", "Notifications", ICON_PIVOT_NOTIFICATIONS);
    }

    /** "Add the create button to the pivot bar" (15.33 to 15.49, signed in). */
    static boolean createInClassicPivot(Config config) {
        return config != null && config.getBool("pivot_create", false)
                && AppVersion.current().atLeast(15, 33) && !AppVersion.current().atLeast(16, 1)
                && YouTubeAuth.signedIn();
    }

    private static AndroidGuideProto.Root.Items.PivotBarRenderer pivotBar(Config config) {
        if (AppVersion.current().hasClassicPivotBar()) return classicPivotBar(config);
        boolean explore = AppVersion.current().hasExplore();
        boolean shorts = AppVersion.current().hasShortsPivot();
        boolean upload = AppVersion.current().hasAddPivot();
        boolean swapShortsExplore = config != null && config.getBool("swap_shorts_explore", false);
        if (swapShortsExplore) {
            if (AppVersion.current().hasShortsPivot()) {
                // 16.01+: Shorts and Explore are both available, so a plain swap of the two flags
                // changed nothing. Explore takes Shorts' place in the bar.
                shorts = false;
                explore = true;
            } else {
                boolean temp = shorts;
                shorts = explore;
                explore = temp;
            }
        }
        boolean newLayout = AppVersion.current().hasModernLayoutFamily()
                || (config != null && config.getBool("new_layout", false));
        boolean newIcons = AppVersion.current().hasNewPivotIcons()
                || (AppVersion.current().atLeast(15, 33) && newLayout);
        boolean headerCreate = config != null && config.getBool("header_create", false);

        AndroidGuideProto.Root.Items.PivotBarRenderer bar = new AndroidGuideProto.Root.Items.PivotBarRenderer()
                .addItems(pivotItem("FEwhat_to_watch", "Home",
                        ICON_PIVOT_HOME));
        // 15.33 to 15.49: Home, Explore, Subscriptions, Library. 16.01+: Home, Shorts, Subscriptions, Library.
        if (newLayout && AppVersion.current().atLeast(15, 33)) {
            if (shorts) {
                bar.addItems(shortsPivotItem());
            } else if (explore) {
                bar.addItems(pivotItem("FEexplore", "Explore", ICON_PIVOT_EXPLORE));
            }
            if (!headerCreate && YouTubeAuth.signedIn()) bar.addItems(createPivotItem(config));
            bar.addItems(pivotItem("FEsubscriptions", "Subscriptions",
                    ICON_PIVOT_SUBSCRIPTIONS));
            bar.addItems(pivotItem("FElibrary", "Library",
                    newIcons ? ICON_PIVOT_LIBRARY_16 : ICON_PIVOT_LIBRARY));
        } else if (shorts) {
            bar.addItems(shortsPivotItem());
            if (upload && !headerCreate) {
                // 16.01+: the + button replaces Explore, signed in only (hidden when signed out).
                if (YouTubeAuth.signedIn()) bar.addItems(createPivotItem(config));
            } else if (!upload) {
                bar.addItems(pivotItem("FEexplore", "Explore", ICON_PIVOT_EXPLORE));
            }
            bar.addItems(pivotItem("FEsubscriptions", "Subscriptions",
                    ICON_PIVOT_SUBSCRIPTIONS));
            bar.addItems(pivotItem("FElibrary", "Library", newIcons ? ICON_PIVOT_LIBRARY_16 : ICON_PIVOT_LIBRARY));
        } else {
            bar.addItems(explore
                    ? pivotItem("FEexplore", "Explore", ICON_PIVOT_EXPLORE)
                    : pivotItem("FEtrending", "Trending", ICON_PIVOT_TRENDING));
            bar.addItems(pivotItem("FEsubscriptions", "Subscriptions",
                    ICON_PIVOT_SUBSCRIPTIONS));
            if (AppVersion.current().isV13ToV1519()) bar.addItems(notificationsPivotItem());
            bar.addItems(pivotItem("FElibrary", "Library",
                    newIcons ? ICON_PIVOT_LIBRARY_16 : ICON_PIVOT_LIBRARY));
        }
        return bar;
    }

    static byte[] guide(int clientMajorVersion, Config config) {
        if (clientMajorVersion == 1) return TvResponses.guide();
        AndroidGuideProto.Root root = new AndroidGuideProto.Root();
        if (clientMajorVersion == 1) {
            AndroidGuideProto.Root.Items.GuideSectionRenderer primary =
                    new AndroidGuideProto.Root.Items.GuideSectionRenderer();
            primary.addContent(guideEntry("Home", "FEwhat_to_watch", 5));
            primary.addContent(guideEntry("Subscriptions", "FEsubscriptions", 0));
            primary.addContent(new AndroidGuideProto.Root.Items.GuideSectionRenderer.Contents().addEntry(
                    new AndroidGuideProto.GuideEntry().setTitle("Uploads")
                            .addNavigation(new AndroidGuideProto.BrowseNavigation().setUpload(true))));
            primary.addContent(guideEntry("History", "FEhistory", 2));
            primary.addContent(guideEntry("Watch Later", "VLWL", 3));
            primary.addContent(guideEntry("Settings", "FEsettings", 0));
            root.addItem(new AndroidGuideProto.Root.Items().addGuideSection(primary));

            AndroidGuideProto.Root.Items.GuideSectionRenderer subscriptions =
                    new AndroidGuideProto.Root.Items.GuideSectionRenderer().setHeader("SUBSCRIPTIONS");
            subscriptions.addContent(guideEntry("Popular on YouTube", "FEtrending", 0));
            subscriptions.addContent(guideEntry("Music", "FEmusic", 0));
            root.addItem(new AndroidGuideProto.Root.Items().addGuideSection(subscriptions));
            return root.toByteArray();
        }
        AndroidGuideProto.GuideEntry home = new AndroidGuideProto.GuideEntry()
                .setTitle("What to Watch")
                .addIcon(new AndroidGuideProto.GuideEntry.IconContainer().setIconType(5))
                .addNavigation(guideNavigation("FEwhat_to_watch"));
        root.addItem(new AndroidGuideProto.Root.Items().addGuideSection(
                new AndroidGuideProto.Root.Items.GuideSectionRenderer().addContent(
                        new AndroidGuideProto.Root.Items.GuideSectionRenderer.Contents().addEntry(home))));

        AndroidGuideProto.Root.Items.GuideSectionRenderer best = new AndroidGuideProto.Root.Items.GuideSectionRenderer()
                .setHeader("Best of YouTube");
        // The reference server linked Music to a browse id it did not serve; FEmusic is served here.
        String[][] entries = AppVersion.current().hasExplore()
                ? new String[][]{{"Explore", "FEexplore"}, {"Music", "FEmusic"}}
                : new String[][]{{"Popular on YouTube", "FEtrending"}, {"Music", "FEmusic"}};
        for (String[] entry : entries) {
            best.addContent(new AndroidGuideProto.Root.Items.GuideSectionRenderer.Contents().addEntry(
                    new AndroidGuideProto.GuideEntry().setTitle(entry[0]).addNavigation(guideNavigation(entry[1]))));
        }
        root.addItem(new AndroidGuideProto.Root.Items().addGuideSection(best));
        if (clientMajorVersion >= PIVOT_BAR_VERSION) {
            root.addItem(new AndroidGuideProto.Root.Items().addPivotBar(pivotBar(config)));
        }
        return root.toByteArray();
    }

    private static AndroidGuideProto.Root.Items.GuideSectionRenderer.Contents guideEntry(
            String title, String browseId, int icon) {
        AndroidGuideProto.GuideEntry entry = new AndroidGuideProto.GuideEntry()
                .setTitle(title).addNavigation(guideNavigation(browseId));
        if (icon != 0) entry.addIcon(new AndroidGuideProto.GuideEntry.IconContainer().setIconType(icon));
        return new AndroidGuideProto.Root.Items.GuideSectionRenderer.Contents().addEntry(entry);
    }

    static byte[] resolveVideo(String videoId) {
        return new AndroidResolveProto.Root().addContent(new AndroidResolveProto.Root.Contents()
                .addVideo(new AndroidResolveProto.VideoNavigation().setId(videoId))).toByteArray();
    }

    static byte[] resolveBrowse(String browseId) {
        return new AndroidResolveProto.Root().addContent(new AndroidResolveProto.Root.Contents()
                .addBrowse(new AndroidResolveProto.BrowseNavigation().setBrowseId(browseId))).toByteArray();
    }

    static byte[] resolveSearch(String query) {
        return new AndroidResolveProto.Root().addContent(new AndroidResolveProto.Root.Contents()
                .addSearch(new AndroidResolveProto.SearchNavigation().setQuery(query))).toByteArray();
    }
}
