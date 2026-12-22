package dev.fluxwave.browser;

import java.nio.file.*;
import java.util.*;

public class Release8Test {
  public static void main(String[] paths) throws Exception {
    String text = String.join(" ", Collections.nCopies(455, "read"));
    String rss =
        "<rss><channel><item><title>Long"
            + " article</title><link>https://example.org/news</link><description>"
            + text
            + "</description><source>Test publisher</source></item></channel></rss>";
    String[] row = News.parse(rss.getBytes("UTF-8")).get(0);
    if (!"3".equals(row[5]) || !"Test publisher".equals(row[4]))
      throw new AssertionError(Arrays.toString(row));
    List<List<String[]>> feeds = new ArrayList<>();
    for (String path : paths) {
      List<String[]> rows = News.parse(Files.readAllBytes(Paths.get(path)));
      if (rows.isEmpty()) throw new AssertionError("Empty feed");
      for (String[] item : rows)
        if (item.length != 6 || !item[1].startsWith("https://")) throw new AssertionError(path);
      feeds.add(rows);
    }
    List<String[]> mix = News.mix(feeds);
    if (!feeds.isEmpty() && mix.isEmpty()) throw new AssertionError("Missing mixed feed");
    System.out.println(
        "PASS • reading estimate, publisher, "
            + paths.length
            + " feeds and "
            + mix.size()
            + " mixed articles");
  }
}
