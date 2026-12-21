package com.viitube.proxy;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class RepliesPatchProbe {
  private static void check(boolean ok, String message) {
    if (!ok) throw new AssertionError(message);
  }
  public static void main(String[] args) throws Exception {
    AppVersion.set(AppVersion.parse("15.33.34"));
    InnertubeEndpoint.Comment parent = new InnertubeEndpoint.Comment();
    parent.id = "parent-id"; parent.author = "Parent"; parent.text = "Parent comment";
    InnertubeEndpoint.Comment reply = new InnertubeEndpoint.Comment();
    reply.id = "reply-id"; reply.author = "Reply"; reply.text = "Reply with photo";
    reply.renderMedia = true;
    InnertubeEndpoint.CommentImageSource source = new InnertubeEndpoint.CommentImageSource();
    source.url = "https://example.test/reply-photo-1280.jpg"; source.width = 1280; source.height = 720;
    reply.imageSources.add(source);
    InnertubeEndpoint.CommentImageSource sourceSmall = new InnertubeEndpoint.CommentImageSource();
    sourceSmall.url = "https://example.test/reply-photo-320.jpg"; sourceSmall.width = 320; sourceSmall.height = 180;
    reply.imageSources.add(sourceSmall);
    byte[] page = YoutubeiResponses.repliesPage(parent, java.util.Collections.singletonList(reply),
        System.currentTimeMillis(), "abcdefghijk", "vtp1|crp|0|abcdefghijk|parent-id|dG9rZW4");
    // field 10, varint true is the 15.33 CommentThreadRenderer hide-bottom-divider flag.
    boolean hideDivider = false;
    for (int i = 0; i + 1 < page.length; i++) {
      if ((page[i] & 255) == 0x50 && (page[i + 1] & 255) == 0x01) { hideDivider = true; break; }
    }
    check(hideDivider, "replies parent does not carry hide-divider field 10");
    String encoded = new String(page, StandardCharsets.ISO_8859_1);
    check(encoded.contains("vtp1|crp|0|abcdefghijk|parent-id|dG9rZW4"),
        "initial replies page does not include its native scroll continuation");
    check(encoded.contains("reply-photo-1280.jpg"), "reply image source URL missing from replies protobuf");
    check(encoded.contains("reply-photo-320.jpg"), "second image source/size variant missing from replies protobuf");
    // CommentRenderer field 24 (wire type 2) is tag 194 (0xC2 0x01).
    boolean imageUnionTag = false;
    for (int i = 0; i + 1 < page.length; i++) {
      if ((page[i] & 255) == 0xC2 && (page[i + 1] & 255) == 0x01) { imageUnionTag = true; break; }
    }
    check(imageUnionTag, "reply image union field 24 missing");
    java.lang.reflect.Method tokenBuilder = YoutubeiEndpoint.class.getDeclaredMethod(
        "repliesPageToken", String.class, String.class, String.class);
    tokenBuilder.setAccessible(true);
    String proxyToken = (String) tokenBuilder.invoke(null, "abcdefghijk", "parent-id", "upstream-next-token");
    String[] tokenParts = proxyToken.substring("vtp1|".length()).split("\\|", 3);
    String[] tokenArgs = tokenParts[2].split("\\|", 3);
    String decodedToken = new String(android.util.Base64.decode(tokenArgs[2],
        android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING),
        StandardCharsets.UTF_8);
    check("upstream-next-token".equals(decodedToken), "reply continuation token did not round-trip");
    byte[] laterPage = YoutubeiResponses.repliesContinuation(
        java.util.Collections.singletonList(reply), "", "abcdefghijk");
    String laterEncoded = new String(laterPage, StandardCharsets.ISO_8859_1);
    check(laterEncoded.contains("reply-photo-1280.jpg"), "later reply page lost the image source");
    check(laterEncoded.contains("reply-photo-320.jpg"), "later reply page lost the smaller source variant");
    System.out.println("PASS: parent-only divider suppression; initial and continuation reply pages both retain all image variants");
    AppVersion.clear();
  }
}
