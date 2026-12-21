package com.viitube.proxy;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.viitube.proxy.proto.ProtoMessage;
import com.viitube.proxy.proto.ProtoReader;
import com.viitube.proxy.proto.ProtoWriter;
import com.viitube.proxy.proto.SortMenuProto;
import com.viitube.proxy.proto.VideoListProto;

import java.io.IOException;

public final class LibraryLayoutProbe {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static ProtoReader messageField(ProtoReader reader, int field) throws IOException {
        while (reader.hasMore()) {
            int tag = reader.readTag();
            if ((tag >>> 3) == field && (tag & 7) == 2) return reader.readMessage();
            reader.skip(tag);
        }
        throw new AssertionError("Missing protobuf message field " + field);
    }

    private static String stringField(ProtoReader reader, int field) throws IOException {
        while (reader.hasMore()) {
            int tag = reader.readTag();
            if ((tag >>> 3) == field && (tag & 7) == 2) return reader.readString();
            reader.skip(tag);
        }
        throw new AssertionError("Missing protobuf string field " + field);
    }

    private static String formattedText(ProtoReader reader) throws IOException {
        return stringField(messageField(reader, 1), 1);
    }

    private static void checkPlaylistHeaderWireFormat() throws IOException {
        ProtoMessage[] endpoints = {
                new SortMenuProto.TitleHeader("recent"),
                new SortMenuProto.TitleHeader("alphabetical")
        };
        ProtoWriter output = new ProtoWriter();
        new SortMenuProto("Recently added", new String[] {"Recently added", "A-Z"}, endpoints, 0)
                .withoutIcon().header("Playlists").writeTo(output);

        byte[] bytes = output.toByteArray();
        ProtoReader root = new ProtoReader(bytes, 0, bytes.length);
        ProtoReader renderer = messageField(root, 88941025);
        check("Playlists".equals(formattedText(messageField(renderer, 3))),
                "sort-filter header field 3 must contain the Playlists heading");
        ProtoReader sortMenu = messageField(messageField(renderer, 4), 76818770);
        check("Recently added".equals(stringField(sortMenu, 2)),
                "sort-filter header field 4 must contain the sort menu");
    }

    private static byte[] library(String version) {
        AppVersion.set(AppVersion.parse(version));
        try {
            List<String[]> playlists = new ArrayList<String[]>();
            playlists.add(new String[] {"WL", "Watch later", "6", ""});
            return YoutubeiResponses.library(playlists, Collections.<InnertubeEndpoint.Video>emptyList(),
                    "", false);
        } finally {
            AppVersion.clear();
        }
    }

    private static boolean contains(byte[] data, String value) {
        return new String(data, StandardCharsets.UTF_8).contains(value);
    }

    private static boolean containsBytes(byte[] data, byte[] value) {
        for (int i = 0; i <= data.length - value.length; i++) {
            int j = 0;
            while (j < value.length && data[i + j] == value[j]) j++;
            if (j == value.length) return true;
        }
        return false;
    }

    private static boolean containsFieldTag(byte[] data, int field, int wireType) {
        long tag = ((long) field << 3) | wireType;
        byte[] encoded = new byte[5];
        int length = 0;
        while ((tag & ~0x7fL) != 0) {
            encoded[length++] = (byte) ((tag & 0x7f) | 0x80);
            tag >>>= 7;
        }
        encoded[length++] = (byte) tag;
        for (int i = 0; i <= data.length - length; i++) {
            int j = 0;
            while (j < length && data[i + j] == encoded[j]) j++;
            if (j == length) return true;
        }
        return false;
    }

    private static int rootHeaderCount(byte[] response) {
        try {
            return VideoListProto.Root.parseFrom(response).getHeaderCount();
        } catch (IOException e) {
            throw new AssertionError("Invalid browse response protobuf", e);
        }
    }

    private static int notificationEmptyIconCount(byte[] response) {
        try {
            VideoListProto.Root root = VideoListProto.Root.parseFrom(response);
            return root.getContents(0).getBrowseData(0).getTab(0).getTabRender(0)
                    .getContentsEntry(0).getContentArray(0).getC(0)
                    .getSection(0).getIcsContent(0).getIconMessageCount();
        } catch (IOException e) {
            throw new AssertionError("Invalid Notifications response protobuf", e);
        }
    }

    private static boolean notificationHasContentsField(byte[] response, int field) {
        try {
            ProtoReader root = new ProtoReader(response, 0, response.length);
            ProtoReader responseBody = messageField(root, 9);
            ProtoReader browseData = messageField(responseBody, 58173949);
            ProtoReader tab = messageField(browseData, 1);
            ProtoReader tabRenderer = messageField(tab, 58174010);
            ProtoReader contentEntry = messageField(tabRenderer, 4);
            ProtoReader contentArray = messageField(contentEntry, 49399797);
            ProtoReader contentData = messageField(contentArray, 1);
            ProtoReader itemSection = messageField(contentData, 50195462);
            while (itemSection.hasMore()) {
                int tag = itemSection.readTag();
                if ((tag >>> 3) == field && (tag & 7) == 2) return true;
                itemSection.skip(tag);
            }
            return false;
        } catch (IOException e) {
            throw new AssertionError("Invalid Notifications response protobuf", e);
        }
    }

    public static void main(String[] args) {
        try {
            checkPlaylistHeaderWireFormat();
        } catch (IOException e) {
            throw new AssertionError("Invalid playlist header protobuf structure", e);
        }

        byte[] classic = library("15.33.34");
        check(!contains(classic, "Downloads") && !contains(classic, "Purchases"),
                "15.33 Library must omit Downloads and Purchases");
        check(contains(classic, "6 videos"),
                "15.33 Watch later must show the total video count");
        check(contains(classic, "http://127.0.0.1:8080/proxy/icon/add.png"),
                "15.33 New playlist must use the blue plus thumbnail instead of the small grey native icon");
        check(contains(classic, "Playlists")
                        && contains(classic, "Recently added")
                        && contains(classic, "A-Z"),
                "15.33 Playlists heading must include the sort dropdown options");

        byte[] modern = library("16.40.36");
        check(contains(modern, "Downloads") && contains(modern, "Purchases"),
                "16.40 Library must retain Downloads and Purchases");
        check(contains(modern, "6 unwatched videos"),
                "16.40 Watch later must retain the unwatched count");

        AppVersion.set(AppVersion.parse("15.33.34"));
        try {
            YoutubeiResponses.setLanguage("en");
            byte[] emptyNotifications = YoutubeiResponses.notificationList(
                    "FEnotifications_inbox", YoutubeiResponses.notificationsPageTitle(), Collections
                            .<InnertubeEndpoint.Notification>emptyList());
            check(!contains(emptyNotifications, "Latest comments")
                            && !contains(emptyNotifications, "More notifications"),
                    "an empty inbox must not produce notification sections");
            check(contains(emptyNotifications, "Here you'll find notifications")
                            && contains(emptyNotifications,
                                    "Subscribe to your favorite channels to get notifications about their latest videos."),
                    "an empty inbox must show the localized empty-state message");
            check(containsFieldTag(emptyNotifications,
                            VideoListProto.ItemSectionRenderer.IcsContents.ICON_MESSAGE_RENDERER_FIELD, 2)
                            && containsBytes(emptyNotifications,
                                    new VideoListProto.AccountTabLink.Icon().setIconType(269).toByteArray()),
                    "an empty inbox must use the native notifications-none icon-message renderer");
            check(notificationEmptyIconCount(emptyNotifications) == 1,
                    "the native empty-state renderer must be nested in the selected tab's item section");
            check(notificationHasContentsField(emptyNotifications, 7)
                            && !notificationHasContentsField(emptyNotifications, 1),
                    "15.33 Notifications item-section contents must use protobuf field 7");
            check(rootHeaderCount(emptyNotifications) > 0,
                    "the empty Notifications page must retain its header");

            AppVersion.set(AppVersion.parse("16.40.36"));
            byte[] modernEmptyNotifications = YoutubeiResponses.notificationList(
                    "FEnotifications_inbox", YoutubeiResponses.notificationsPageTitle(), Collections
                            .<InnertubeEndpoint.Notification>emptyList());
            check(notificationHasContentsField(modernEmptyNotifications, 1)
                            && !notificationHasContentsField(modernEmptyNotifications, 7)
                            && notificationEmptyIconCount(modernEmptyNotifications) == 1,
                    "16.40 Notifications must retain the current field-1 contents layout");
            AppVersion.set(AppVersion.parse("15.33.34"));

            YoutubeiResponses.setLanguage("es");
            byte[] spanishEmptyNotifications = YoutubeiResponses.notificationList(
                    "FEnotifications_inbox", YoutubeiResponses.notificationsPageTitle(), Collections
                            .<InnertubeEndpoint.Notification>emptyList());
            check(contains(spanishEmptyNotifications, "Notificaciones"),
                    "the empty Notifications page title must use Spanish text when requested");
            check(contains(spanishEmptyNotifications, "Aquí encontrarás las notificaciones"),
                    "the empty Notifications message must use Spanish text when requested");
            check(contains(spanishEmptyNotifications,
                            "Suscríbete a tus canales favoritos para obtener notificaciones sobre sus videos más recientes."),
                    "the empty Notifications description must use Spanish text when requested");
            check(rootHeaderCount(spanishEmptyNotifications) > 0,
                    "the Spanish empty Notifications page must retain its header");

            YoutubeiResponses.setLanguage("en");
            InnertubeEndpoint.Notification notification = new InnertubeEndpoint.Notification();
            notification.message = "One test notification";
            notification.time = "1 hour ago";
            byte[] populatedNotifications = YoutubeiResponses.notificationList(
                    "FEnotifications_inbox", YoutubeiResponses.notificationsPageTitle(),
                    Collections.singletonList(notification));
            check(contains(populatedNotifications, "One test notification")
                            && !contains(populatedNotifications, "Here you'll find notifications")
                            && !containsFieldTag(populatedNotifications,
                                    VideoListProto.ItemSectionRenderer.IcsContents.ICON_MESSAGE_RENDERER_FIELD, 2),
                    "a non-empty inbox must render its notification");
            check(rootHeaderCount(populatedNotifications) > 0,
                    "a populated Notifications page must retain its header");
        } finally {
            AppVersion.clear();
        }

        System.out.println("PASS: Library sort menu and empty/non-empty notification responses");
    }
}
