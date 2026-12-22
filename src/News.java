package dev.fluxwave.browser;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.regex.*;
import javax.xml.parsers.*;
import org.w3c.dom.*;

public final class News {
  public static final String[] topics = {
    "For you",
    "Android",
    "PC gaming",
    "Gaming",
    "Technology",
    "World",
    "Science",
    "Football",
    "Valorant",
    "Steam",
    "PC hardware",
    "Android customization",
    "Custom",
    "Movies & TV"
  };
  // Append new topics so existing feed selections, custom RSS and saved orders keep their IDs.
  static final int MOVIES = 13;
  static final int SOURCES = (1 << topics.length) - 2;
  static final int DEFAULT_MIX = 14 | (1 << MOVIES);
  static final int DEFAULT_TOPICS = 4095 | (1 << MOVIES);
  public static final String[] feeds = {
    "https://www.androidcentral.com/rss",
    "https://www.pcgamer.com/rss/",
    "https://www.thegamer.com/feed/",
    "https://feeds.bbci.co.uk/news/technology/rss.xml",
    "https://feeds.bbci.co.uk/news/world/rss.xml",
    "https://feeds.bbci.co.uk/news/science_and_environment/rss.xml",
    "https://feeds.bbci.co.uk/sport/football/rss.xml",
    "https://www.androidpolice.com/feed/",
    "https://www.pcgamesn.com/mainrss.xml",
    "https://www.gamesradar.com/rss/",
    "https://www.theguardian.com/technology/rss"
  };
  static final String[] names = {
    "Android Central",
    "PC Gamer",
    "TheGamer",
    "BBC Tech",
    "BBC World",
    "BBC Science",
    "BBC Sport",
    "Android Police",
    "PCGamesN",
    "GamesRadar+",
    "The Guardian"
  };

  static List<String[]> load(int category) throws Exception {
    int primary = category - 1;
    for (int i : new int[] {primary, primary + 7}) {
      if (i >= feeds.length) break;
      try {
        List<String[]> out = parse(fetch(feeds[i], 4000000));
        for (String[] row : out) row[4] = names[i];
        return out;
      } catch (Exception fail) {
        if (i != primary) throw fail;
      }
    }
    throw new IOException("Feed unavailable");
  }

  static List<String[]> mix(List<List<String[]>> groups) {
    ArrayList<String[]> all = new ArrayList<>();
    Set<String> links = new HashSet<>(), titles = new HashSet<>();
    for (int i = 0; i < 24; i++)
      for (List<String[]> g : groups) {
        if (i >= g.size()) continue;
        String[] r = g.get(i);
        if (links.add(r[1]) && titles.add(r[0].toLowerCase(Locale.ROOT))) all.add(r);
        if (all.size() >= 24) return all;
      }
    return all;
  }

  private static final Pattern IMAGE_TAG = Pattern.compile("(?is)<img\\b[^>]{1,16384}>");
  private static final Pattern META_TAG = Pattern.compile("(?is)<meta\\b[^>]{1,16384}>");
  private static final Pattern ATTR =
      Pattern.compile("(?is)\\s([\\w:-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'<>]+))");

  static Map<String, String> attributes(String tag) {
    Map<String, String> values = new HashMap<>();
    Matcher m = ATTR.matcher(tag);
    while (m.find()) {
      String v = m.group(2) != null ? m.group(2) : m.group(3) != null ? m.group(3) : m.group(4);
      values.put(m.group(1).toLowerCase(Locale.ROOT), v.trim().replace("&amp;", "&").replace("&#38;", "&"));
    }
    return values;
  }

  static String coverUrl(String url, String base) {
    if (url == null || url.isEmpty() || url.startsWith("#")) return "";
    try {
      String resolved = URI.create(base).resolve(url.trim()).toString();
      return imageUrl(resolved) ? resolved : "";
    } catch (IllegalArgumentException ignored) {
      return "";
    }
  }

  static String preview(String html, String article) {
    Matcher tags = META_TAG.matcher(html);
    while (tags.find()) {
      Map<String, String> attrs = attributes(tags.group());
      String name = attrs.getOrDefault("property", attrs.getOrDefault("name", ""));
      if (!name.matches("(?i)og:image(:url|:secure_url)?|twitter:image(:src)?")) continue;
      String url = coverUrl(attrs.get("content"), article);
      if (!url.isEmpty()) return url;
    }
    return "";
  }

  static String image(Element e) {
    String base = value(e, "link");
    for (String tag : new String[] {"media:content", "enclosure", "media:thumbnail"}) {
      NodeList a = e.getElementsByTagName(tag);
      int bestWidth = -1;
      String selected = "";
      for (int j = 0; j < a.getLength(); j++) {
        Element m = (Element) a.item(j);
        String type = m.getAttribute("type").toLowerCase(Locale.ROOT);
        if (type.startsWith("video") || type.startsWith("audio")
            || "video".equals(m.getAttribute("medium"))) continue;
        String u = coverUrl(m.getAttribute("url"), base);
        if (u.isEmpty()) continue;
        if (u.startsWith("https://ichef.bbci.co.uk/"))
          return u.replace("/standard/240/", "/standard/1280/");
        int width = 0;
        try { width = Integer.parseInt(m.getAttribute("width")); } catch (NumberFormatException ignored) {}
        if (width > 0 && width < 36) continue;
        if (width > bestWidth) {
          selected = u;
          bestWidth = width;
        }
      }
      if (!selected.isEmpty()) return selected;
    }
    // Google News and several publisher feeds put the thumbnail inside description HTML
    // instead of exposing a media:content element. Check the encoded body as well.
    for (String key : new String[] {"content:encoded", "description"}) {
      String html = value(e, key);
      if (html.isEmpty()) continue;
      Matcher tag = IMAGE_TAG.matcher(html);
      while (tag.find()) {
        Map<String, String> fields = attributes(tag.group());
        if ("1".equals(fields.get("width")) || "1".equals(fields.get("height"))) continue;
        for (String attr : new String[] {"data-src", "data-original", "data-lazy-src", "data-srcset", "srcset", "src"}) {
          String field = fields.get(attr);
          if (field == null || field.isEmpty() || field.startsWith("data:")) continue;
          if (!attr.endsWith("srcset")) {
            String url = coverUrl(field, base);
            if (!url.isEmpty()) return url;
            continue;
          }
          String best = "";
          float largest = -1;
          for (String part : field.split(",")) {
            String[] pair = part.trim().split("\\s+");
            String url = coverUrl(pair[0], base);
            if (url.isEmpty()) continue;
            float size = 1;
            if (pair.length > 1 && pair[1].matches("[0-9.]+[xw]")) {
              try {
                size = Float.parseFloat(pair[1].substring(0, pair[1].length() - 1));
              } catch (NumberFormatException ignored) {}
            }
            if (size > largest) {
              largest = size;
              best = url;
            }
          }
          if (!best.isEmpty()) return best;
        }
      }
    }
    return "";
  }

  static boolean imageUrl(String value) {
    try {
      URI uri = URI.create(value);
      return "https".equalsIgnoreCase(uri.getScheme())
          && uri.getHost() != null
          && !uri.getHost().isEmpty()
          && uri.getUserInfo() == null;
    } catch (Exception ignored) {
      return false;
    }
  }

  public static byte[] fetch(String url, int max) throws Exception {
    return fetch(url, max, false, 12500, 18000);
  }

  static byte[] coverBytes(String url) throws Exception {
    if (!imageUrl(url)) throw new IOException();
    return fetch(url, 8000000, false, 5000, 7000);
  }

  static String articleCover(String url) throws Exception {
    if (!imageUrl(url) || "news.google.com".equalsIgnoreCase(URI.create(url).getHost())) return "";
    return preview(new String(fetch(url, 196608, true, 4500, 5500), "UTF-8"), url);
  }

  static byte[] fetch(String url, int max, boolean headOnly, int connect, int read) throws Exception {
    if (!url.startsWith("https://")) throw new IOException();
    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
    c.setConnectTimeout(connect);
    c.setReadTimeout(read);
    c.setRequestProperty("User-Agent", "FluxBrowser/1.0 (Android; RSS reader)");
    try (InputStream s = c.getInputStream();
        ByteArrayOutputStream b = new ByteArrayOutputStream()) {
      byte[] buf = new byte[16384];
      int n;
      while ((n = s.read(buf)) != -1) {
        if (headOnly && b.size() + n >= max) {
          b.write(buf, 0, max - b.size());
          break;
        }
        if (b.size() + n > max) throw new IOException();
        b.write(buf, 0, n);
      }
      return b.toByteArray();
    } finally {
      c.disconnect();
    }
  }

  static String value(Element e, String key) {
    Node n = e.getElementsByTagName(key).item(0);
    return n == null ? "" : n.getTextContent().trim();
  }

  public static List<String[]> parse(byte[] data) throws Exception {
    String raw = new String(data, "UTF-8");
    if (raw.indexOf(0) >= 0 || raw.toUpperCase(Locale.ROOT).contains("<!DOCTYPE"))
      throw new IOException();
    DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
    f.setExpandEntityReferences(false);
    DocumentBuilder builder = f.newDocumentBuilder();
    builder.setEntityResolver(
        (id, url) -> {
          throw new IOException();
        });
    NodeList items = builder.parse(new ByteArrayInputStream(data)).getElementsByTagName("item");
    List<String[]> out = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (int i = 0; i < items.getLength() && out.size() < 24; i++) {
      Element e = (Element) items.item(i);
      String title = value(e, "title"), link = value(e, "link");
      if (!link.startsWith("https://") || title.isEmpty() || !seen.add(link)) continue;
      String body = value(e, "content:encoded");
      if (body.isEmpty()) body = value(e, "description");
      int words = body.replaceAll("<[^>]+>", " ").trim().split("\\s+").length;
      out.add(
          new String[] {
            title,
            link,
            image(e),
            value(e, "pubDate"),
            value(e, "source"),
            words >= 100 ? String.valueOf((words + 219) / 220) : ""
          });
    }
    if (out.isEmpty()) throw new IOException("No stories");
    return out;
  }
}
