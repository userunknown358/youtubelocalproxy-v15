package com.viitube.proxy;
public final class CommentImageFlagProbe {
  public static void main(String[] a) throws Exception {
    AppVersion.set(AppVersion.parse("15.33.34"));
    InnertubeEndpoint.Comment parent = new InnertubeEndpoint.Comment();
    parent.id = "parent-id"; parent.author = "Parent"; parent.text = "Parent comment";
    InnertubeEndpoint.Comment withImg = new InnertubeEndpoint.Comment();
    withImg.id = "img-id"; withImg.author = "Pic"; withImg.text = "Reply with photo"; withImg.renderMedia = true;
    InnertubeEndpoint.CommentImageSource s = new InnertubeEndpoint.CommentImageSource();
    s.url = "https://example.test/photo-1280.jpg"; s.width = 1280; s.height = 720; withImg.imageSources.add(s);
    InnertubeEndpoint.Comment plain = new InnertubeEndpoint.Comment();
    plain.id = "plain-id"; plain.author = "Plain"; plain.text = "No photo here";
    byte[] page = YoutubeiResponses.repliesPage(parent, java.util.Arrays.asList(withImg, plain),
        System.currentTimeMillis(), "abcdefghijk", "");
    java.nio.file.Files.write(java.nio.file.Paths.get(a[0]), page);
    System.out.println("bytes=" + page.length);
  }
}
