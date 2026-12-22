package dev.fluxwave.browser;

final class BackPolicy {
  static boolean handles(boolean quick, boolean history, boolean priv, boolean editing,
      boolean fullscreen, boolean locked, boolean home) {
    if (fullscreen || locked) return true;
    if (quick) return history;
    return priv || editing || !home;
  }
}
