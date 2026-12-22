package dev.fluxwave.browser;

import java.net.URI;

/** Per-tab navigation state. A pending launch counts before WebView reports its first URL. */
final class WebDestination {
  static final int AI = 5, GEMINI = 14, NONE = -1;
  static final String GEMINI_URL = "https://gemini.google.com/app";
  private int pending = NONE;
  private String last;
  private int resolved = NONE;

  static int identify(String url) {
    if (url == null || url.isEmpty()) return NONE;
    try {
      URI uri = URI.create(url);
      if (!"https".equalsIgnoreCase(uri.getScheme())) return NONE;
      String host = uri.getHost();
      if ("gemini.google.com".equalsIgnoreCase(host)) return GEMINI;
      if (!"www.google.com".equalsIgnoreCase(host) && !"google.com".equalsIgnoreCase(host)) return NONE;
      String path = uri.getPath();
      if ("/ai".equals(path) || "/ai/".equals(path)) return AI;
      if (!"/search".equals(path) && !"/".equals(path)) return NONE;
      String query = uri.getRawQuery();
      if (query != null) for (String part : query.split("&")) if ("udm=50".equals(part)) return AI;
    } catch (IllegalArgumentException ignored) {}
    return NONE;
  }

  void start(String url) { pending = identify(url); }
  void arrived() { pending = NONE; }

  int active(String url, boolean web, boolean geminiWeb) {
    if (!web) return NONE;
    if (!url.equals(last)) { last = url; resolved = identify(url); }
    int id = pending == NONE ? resolved : pending;
    return id == GEMINI && !geminiWeb ? NONE : id;
  }
}
