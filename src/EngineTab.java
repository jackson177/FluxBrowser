package dev.fluxwave.browser;

import android.widget.LinearLayout;

/** Only the edition with GeckoView creates live extension tabs. */
abstract class EngineTab {
  boolean back, forward, fullscreen;
  int percent = 100;
  abstract boolean current();
  abstract boolean idle();
  abstract void active(boolean on);
  abstract void attach(LinearLayout parent);
  abstract void detach();
  abstract void close();
  abstract void settings(String url);
  abstract void load(String url);
  abstract void reload();
  abstract void stop();
  abstract void goForward();
  abstract void goBack();
  abstract void exitFullScreen();
}
