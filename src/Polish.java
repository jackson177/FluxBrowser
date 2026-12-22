package dev.fluxwave.browser;

import java.util.Locale;

final class Polish {
  static boolean swipe(float dx, float dy, float velocity, float density) {
    float distance = Math.abs(dx);
    return distance > 1.35f * Math.abs(dy) && (distance >= 54 * density
        || distance >= 22 * density && velocity * Math.signum(dx) >= 650 * density);
  }
  static boolean matches(String text, String query) {
    String searchable = text.toLowerCase(Locale.ROOT);
    for (String term : query.trim().toLowerCase(Locale.ROOT).split("\\s+"))
      if (!searchable.contains(term)) return false;
    return true;
  }
  static int visibleScroll(int itemStart, int itemEnd, int scroll, int height, int inset) {
    if (itemStart < scroll) return Math.max(0, itemStart - inset);
    if (itemEnd > scroll + height - inset) return Math.max(0, itemEnd - height + inset);
    return scroll;
  }
}
