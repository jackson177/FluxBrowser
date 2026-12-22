package dev.fluxwave.browser;

import java.nio.charset.StandardCharsets;
import java.util.List;

/** Offline regression fixtures for RSS image extraction. */
public final class NewsImageTest {
  public static void main(String[] args) throws Exception {
    String xml =
        "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
            + "<rss version=\"2.0\" xmlns:media=\"http://search.yahoo.com/mrss/\" "
            + "xmlns:content=\"http://purl.org/rss/1.0/modules/content/\"><channel>"
            + "<item><title>Media image</title><link>https://news.example/a</link>"
            + "<media:content url=\"https://cdn.example/a.jpg\" type=\"image/jpeg\"/>"
            + "</item>"
            + "<item><title>Description image</title><link>https://news.example/b</link>"
            + "<description>&lt;div&gt;&lt;img data-src='https://cdn.example/b.webp'&gt;&lt;/div&gt;"
            + "</description></item>"
            + "<item><title>Encoded body srcset</title><link>https://news.example/c</link>"
            + "<content:encoded><![CDATA[<img srcset=\"https://cdn.example/c-2x.jpg 2x, "
            + "https://cdn.example/c.jpg 1x\">]]></content:encoded></item>"
            + "<item><title>Lazy cover</title><link>https://news.example/d</link>"
            + "<description><![CDATA[<img width='1' src='/tracking.gif'><img src='blank.jpg' "
            + "data-lazy-src='//cdn.example/d.jpg?q=1&amp;w=480'>]]></description></item>"
            + "<item><title>Responsive</title><link>https://news.example/e</link>"
            + "<description><![CDATA[<img data-srcset='/tiny.jpg 64w, /cover.jpg 640w'>]]></description></item>"
            + "<item><title>Not audio</title><link>https://news.example/f</link>"
            + "<enclosure url='https://cdn.example/audio.mp3' type='audio/mpeg'/>"
            + "<media:thumbnail url='/thumb.jpg'/></item>"
            + "</channel></rss>";

    List<String[]> rows = News.parse(xml.getBytes(StandardCharsets.UTF_8));
    if (rows.size() != 6) throw new AssertionError("Expected six fixture stories");
    assertImage(rows.get(0), "https://cdn.example/a.jpg");
    assertImage(rows.get(1), "https://cdn.example/b.webp");
    assertImage(rows.get(2), "https://cdn.example/c-2x.jpg");
    assertImage(rows.get(3), "https://cdn.example/d.jpg?q=1&w=480");
    assertImage(rows.get(4), "https://news.example/cover.jpg");
    assertImage(rows.get(5), "https://news.example/thumb.jpg");
    String article = "https://news.example/sports/a";
    if (!"https://news.example/og.jpg".equals(
        News.preview("<meta content='/og.jpg' property='og:image' />", article)))
      throw new AssertionError("Missing relative Open Graph image");
    if (!"https://cdn.example/card.jpg".equals(
        News.preview("<meta property='og:image' content='http://example.org/insecure.jpg'>"
          + "<META NAME='twitter:image:src' CONTENT='https://cdn.example/card.jpg'>", article)))
      throw new AssertionError("Missing secure Twitter card image");
    if (!News.topics[12].equals("Custom") || !News.topics[7].equals("Football")
        || !News.topics[News.MOVIES].equals("Movies & TV")
        || (News.DEFAULT_MIX & News.DEFAULT_TOPICS & (1 << News.MOVIES)) == 0)
      throw new AssertionError("Topic migration");
    if (!News.imageUrl("https://images.example/photo.jpg"))
      throw new AssertionError("Valid HTTPS image URL rejected");
    for (String bad :
        new String[] {"http://images.example/photo.jpg", "javascript:alert(1)", "data:image/png;base64,AA==", "//images.example/photo.jpg"}) {
      if (News.imageUrl(bad)) throw new AssertionError("Unsafe image URL accepted: " + bad);
    }
    System.out.println("PASS: RSS media, lazy/responsive art, social previews, safe URLs and Movies & TV");
  }

  static void assertImage(String[] story, String expected) {
    if (!expected.equals(story[2]))
      throw new AssertionError("Expected " + expected + " but got " + story[2]);
  }
}
