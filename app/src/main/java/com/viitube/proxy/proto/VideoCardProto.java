package com.viitube.proxy.proto;

/**
 * videoCardRenderer (extension 120168182): the vertical card the app draws in a horizontal
 * carousel - thumbnail on top, title and channel under it, duration over the thumbnail. It is
 * what the 15.33 Library's own "Recent" shelf is made of (layout video_card_item, presenter
 * ljz, message bhlj). Field numbers were read from the 15.33.34 binary:
 * 2 thumbnail, 3 title, 4 author (channel), 5 details, 7 navigation (watch endpoint),
 * 12 thumbnail overlays (repeated; the time status carries the duration).
 */
public final class VideoCardProto extends ProtoMessage {

    /** Extension number of the renderer inside a list item. */
    public static final int EXTENSION = 120168182;
    /** thumbnailOverlayTimeStatusRenderer, an extension of the overlay wrapper (bgjc). */
    private static final int OVERLAY_TIME_STATUS = 115279480;
    /** TimeStatus style DEFAULT. */
    private static final int STYLE_DEFAULT = 1;

    private VideoListProto.Thumbnails mThumbnail;
    private VideoListProto.TextRuns mTitle;
    private VideoListProto.TextRuns mAuthor;
    private VideoListProto.TextRuns mDetails;
    private VideoListProto.NavigationData mNavigation;
    private VideoListProto.TextRuns mDuration;

    public VideoCardProto setThumbnail(VideoListProto.Thumbnails value) { mThumbnail = value; return this; }
    public VideoCardProto setTitle(VideoListProto.TextRuns value) { mTitle = value; return this; }
    public VideoCardProto setAuthor(VideoListProto.TextRuns value) { mAuthor = value; return this; }
    public VideoCardProto setDetails(VideoListProto.TextRuns value) { mDetails = value; return this; }
    public VideoCardProto setNavigation(VideoListProto.NavigationData value) { mNavigation = value; return this; }
    /** The text of the duration badge on the thumbnail (\"3:52\"). */
    public VideoCardProto setDuration(VideoListProto.TextRuns value) { mDuration = value; return this; }

    @Override
    public void writeTo(ProtoWriter writer) {
        if (mThumbnail != null) writer.writeMessage(2, mThumbnail);
        if (mTitle != null) writer.writeMessage(3, mTitle);
        if (mAuthor != null) writer.writeMessage(4, mAuthor);
        if (mDetails != null) writer.writeMessage(5, mDetails);
        if (mNavigation != null) writer.writeMessage(7, mNavigation);
        if (mDuration != null) {
            ProtoWriter status = new ProtoWriter();
            status.writeInt32(2, STYLE_DEFAULT);
            status.writeMessage(4, mDuration);
            ProtoWriter overlay = new ProtoWriter();
            overlay.writeBytes(OVERLAY_TIME_STATUS, status.toByteArray());
            writer.writeBytes(12, overlay.toByteArray());
        }
    }

    /** Only written, never read back. */
    @Override
    public void mergeFrom(ProtoReader reader) throws java.io.IOException {
        while (reader.hasMore()) reader.skip(reader.readTag());
    }
}
