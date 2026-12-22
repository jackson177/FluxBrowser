package dev.fluxwave.browser;

import android.content.Intent;
import android.net.Uri;
import android.view.*;
import android.widget.*;

// A browser link routed by Android gets its own activity above the calling app.
public final class QuickPage extends Main {
  void expand(String u) {
    if (!web(u)) return;
    startActivity(
        new Intent(this, Main.class)
            .setAction(Intent.ACTION_VIEW)
            .setData(Uri.parse(u))
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP));
    finish();
  }

  @Override
  void saveTabs() {}

  @Override
  void newTab(String u) {
    if (current != null) {
      expand(u);
      return;
    }
    if (!web(u)) {
      finish();
      return;
    }
    super.newTab(u);
  }

  @Override
  void dock() {}

  @Override
  void browse() {
    Tab t = current;
    LinearLayout p = box(false), h = box(true);
    pad(h, 4, 4);
    stage.addView(p, -1, -1);
    p.addView(h);
    btn(h, "close", "Close page", this::finish);
    address = line("", 16);
    security =
        button(
            "info",
            "View full address",
            () ->
                choose(
                    t.url,
                    new String[] {"Copy link", "Reload"},
                    i -> {
                      if (i == 0) copy(t.url);
                      else t.w.reload();
                    }));
    put(h, security, 40, 40);
    grow(h, address);
    tap(address, () -> security.performClick());
    btn(h, "share", "Share", () -> share(t.url));
    btn(h, "open_in_browser", "Open in Flux", () -> expand(t.url));
    progressBar = new LoadingLine();
    put(p, progressBar, -1, 7);
    boolean first = t.w == null;
    if (first) t.init();
    grow(p, t.w);
    budget.activate(t);
    t.update();
    if (first) t.w.loadUrl(t.url);
  }

  @Override
  public void onBackPressed() {
    if (fullscreen != null) hideVideo();
    else if (current != null && current.w != null && current.w.canGoBack()) current.w.goBack();
    else finish();
  }
}

