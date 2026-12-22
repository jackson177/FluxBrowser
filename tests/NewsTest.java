package dev.fluxwave.browser;

import java.nio.file.*;
import java.util.*;

public class NewsTest {
  public static void main(String[] args) throws Exception {
    int i = 0;
    for (String feed : News.feeds) {
      List<String[]> result =
          News.parse(
              args.length == 0
                  ? News.fetch(feed, 4000000)
                  : Files.readAllBytes(Paths.get(args[i++])));
      String[] item = result.get(0);
      System.out.println(feed + " " + result.size() + " " + item[1] + " " + item[2]);
      if (item[2].isEmpty()) throw new AssertionError();
      if (News.mix(Arrays.asList(result, result)).size() > result.size())
        throw new AssertionError();
    }
    for (String s :
        new String[] {
          "<rss/>",
          "<!DOCTYPE rss><rss/>",
          "<rss><item><link>javascript:bad</link><title>a</title></item></rss>"
        }) {
      try {
        News.parse(s.getBytes());
        throw new AssertionError();
      } catch (java.io.IOException ok) {
      }
    }
  }
}
