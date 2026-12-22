package dev.fluxwave.browser;

final class ThemeHex {
  // evaluateJavascript returns a JSON-quoted string, not a trusted Android color.
  static int parse(String raw) {
    if (raw == null || !raw.matches("\"#(?:[a-fA-F0-9]{3}|[a-fA-F0-9]{6})\"")) return 0;
    String hex = raw.substring(2, raw.length() - 1);
    if (hex.length() == 3) hex = hex.replaceAll("(.)", "$1$1");
    return 0xff000000 | Integer.parseInt(hex, 16);
  }
}
