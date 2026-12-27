package dev.fluxwave.browser;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.os.Build;
import android.util.LruCache;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.util.HashMap;

/** Small in-memory destination previews; no history entries are created by a gesture. */
final class ScreenState {
  final Main m;
  FrameLayout host;
  String displayed = "";
  Main.Tab shownTab;
  String appearanceParent = "settings", extrasParent = "settings", settingsParent = "home";
  final HashMap<String, Position> positions = new HashMap<>();
  final LruCache<String, Bitmap> previews = new LruCache<String, Bitmap>(4 * 1024 * 1024) {
    protected int sizeOf(String key, Bitmap value) { return value.getAllocationByteCount(); }
  };
  ScreenState(Main owner) { m = owner; }

  // Record the actual screen on display, not the next section already chosen by a click.
  static final class Position {
    final int y, row, offset;
    Position(ScrollView scroll) {
      y = scroll.getScrollY();
      ViewGroup list = (ViewGroup) scroll.getChildAt(0);
      int i = 0;
      while (i + 1 < list.getChildCount() && list.getChildAt(i).getBottom() <= y) i++;
      row = i;
      offset = y - list.getChildAt(i).getTop();
    }
    void restore(ScrollView scroll) {
      scroll.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
        public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
          if (b <= t) return;
          v.removeOnLayoutChangeListener(this);
          ViewGroup list = (ViewGroup) scroll.getChildAt(0);
          View anchor = list.getChildAt(row);
          scroll.scrollTo(0, y == 0 || anchor == null ? y : anchor.getTop() + offset);
        }
      });
    }
  }

  String browser() {
    return m.current == null || m.current.atHome || m.current.url.isEmpty() ? "home" : "web";
  }
  String parent(String route) {
    if ("menu".equals(route)) {
      if ("web".equals(m.menuParent) || "home".equals(m.menuParent)) return browser();
      return m.menuParent;
    }
    return Navigation.parent(route, browser(), appearanceParent, extrasParent,
        Navigation.route(m.newsReturn, m.newsReturnStudio, false),
        Navigation.route(m.managerReturn, m.managerReturnStudio, false), settingsParent);
  }
  void leave(String next) {
    if (m.stage == null || displayed.isEmpty()) return;
    if (Navigation.restoresPosition(displayed) && m.stage.getChildAt(0) instanceof ScrollView) {
      ScrollView sc = (ScrollView) m.stage.getChildAt(0);
      if (sc.isLaidOut() && ((ViewGroup) sc.getChildAt(0)).getChildCount() > 0) {
        Position place = new Position(sc);
        if ("home".equals(displayed) && shownTab != null) shownTab.homePosition = place;
        else positions.put(displayed, place);
      }
    }
    if (next.equals(displayed)) return;
    if ("home".equals(next) && m.current != shownTab) previews.remove("home");
    if ("settings".equals(next) && !Navigation.remembersScroll(displayed)
        && !"updates".equals(displayed) && !"teams".equals(displayed) && !"newsTeam".equals(displayed)) {
      settingsParent = "menu".equals(displayed) || "tabs".equals(displayed) ? displayed : browser();
    }
    if ("appearance:0".equals(next) && !displayed.startsWith("appearance:")
        && !"teams".equals(displayed) && !"newsTeam".equals(displayed))
      appearanceParent = "menu".equals(displayed) || "settings".equals(displayed) ? displayed : browser();
    if ("extras".equals(next) && !"teams".equals(displayed) && !"newsTeam".equals(displayed))
      extrasParent = "settings".equals(displayed) ? "settings" : browser();
    if (Build.VERSION.SDK_INT < 34 || m.quick || m.priv || m.locked || m.ms(100) == 0
        || !ValueAnimator.areAnimatorsEnabled() || !displayed.equals(parent(next))) return;
    // Web content already has a tab preview. Never keep extra copies of a webpage.
    if ("web".equals(displayed)) return;
    View stage = m.stage;
    if (stage.getWidth() <= 0 || stage.getHeight() <= 0) return;
    float ratio = Math.min(1f, Math.min(480f / stage.getWidth(), 1024f / stage.getHeight()));
    try {
      Bitmap bitmap = Bitmap.createBitmap(Math.max(1, Math.round(stage.getWidth() * ratio)),
          Math.max(1, Math.round(stage.getHeight() * ratio)), Bitmap.Config.RGB_565);
      Canvas canvas = new Canvas(bitmap);
      canvas.drawColor(m.bg);
      canvas.scale(ratio, ratio);
      stage.draw(canvas);
      previews.put(displayed, bitmap);
    } catch (RuntimeException | OutOfMemoryError unavailable) {
      previews.evictAll();
    }
  }
  void enter(String route) {
    displayed = route;
    shownTab = m.current;
    Position saved = "home".equals(route) && shownTab != null ? shownTab.homePosition : positions.get(route);
    if (saved != null && m.stage.getChildAt(0) instanceof ScrollView)
      saved.restore((ScrollView) m.stage.getChildAt(0));
  }
  String previousSite() {
    if (m.current == null || m.current.w == null || !m.current.w.canGoBack()) return null;
    WebBackForwardList list = m.current.w.copyBackForwardList();
    if (list.getCurrentIndex() < 1) return "Previous page";
    WebHistoryItem item = list.getItemAtIndex(list.getCurrentIndex() - 1);
    if (item == null || !m.web(item.getUrl())) return "Previous page";
    return m.host(item.getUrl());
  }
  View destination() {
    String route = parent(displayed);
    String previous = "web".equals(displayed) ? previousSite() : null;
    boolean controls = "web".equals(displayed) && !m.quick && m.bar != null && m.bar.getVisibility() == View.GONE;
    Bitmap bitmap = previous == null && !controls && !m.priv ? previews.get(route) : null;
    if (bitmap != null) {
      ImageView image = new ImageView(m);
      image.setImageBitmap(bitmap);
      image.setScaleType(ImageView.ScaleType.FIT_XY);
      return image;
    }
    String title;
    if (controls) title = "Browser controls";
    else if (previous != null) title = previous;
    else if (route.startsWith("appearance:")) {
      int section = Integer.parseInt(route.substring(11));
      title = section == 0 ? "Appearance" : m.sections[section - 1];
    } else if ("web".equals(route) && m.current != null) title = m.host(m.current.url);
    else if ("home".equals(route)) title = m.priv ? "Private home" : "Flux Home";
    else if ("barca".equals(route)) title = "Football";
    else title = Character.toUpperCase(route.charAt(0)) + route.substring(1);
    TextView label = m.line(title, 19);
    label.setGravity(Gravity.CENTER);
    label.setBackgroundColor(m.card);
    return label;
  }
}
