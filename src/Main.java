package dev.fluxwave.browser;

import static android.view.ViewGroup.LayoutParams.*;

import android.app.*;
import android.content.*;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.print.PrintManager;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.text.*;
import android.util.LruCache;
import android.view.*;
import android.view.inputmethod.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public class Main extends Activity {
  SharedPreferences prefs;
  final LibrarySync librarySync = new LibrarySync(this);
  final Profiles accounts = new Profiles(this);
  final PageAssistant assistant = new PageAssistant(this);
  final ExtensionShop extensions = new ExtensionShop(this);
  final TabBudget budget = new TabBudget(this);
  boolean wide() {
    Configuration c = getResources().getConfiguration();
    return !quick && val("wideMode") != 1 && c.screenWidthDp >= 600;
  }
  LinearLayout shell, bar;
  FrameLayout stage;
  final ScreenState screens = new ScreenState(this);
  final TabMotion tabMotion = new TabMotion(this);
  ArrayList<Tab> tabs = new ArrayList<>();
  Tab current;
  String page = "home";
  int bg, card, fg, muted, accent, on, selected, nav;
  boolean dark, priv, floating;
  boolean quick;
  static boolean drawingEnabled;
  Dialog modal;
  View fullscreen;
  WebChromeClient.CustomViewCallback exitFull;
  ValueCallback<Uri[]> chooser;
  ExecutorService worker = Executors.newFixedThreadPool(5);
  final ExecutorService covers = Executors.newFixedThreadPool(3);
  LruCache<String, Bitmap> images =
      new LruCache<String, Bitmap>(22 * 1024 * 1024) {
        protected int sizeOf(String k, Bitmap b) {
          return b.getByteCount();
        }
      };
  String[] engines = {"Google", "DuckDuckGo", "Bing", "Brave"};
  String[] bases = {
    "https://www.google.com/search?q=",
    "https://duckduckgo.com/?q=",
    "https://www.bing.com/search?q=",
    "https://search.brave.com/search?q="
  };

  int dp(float v) {
    return Math.round(v * getResources().getDisplayMetrics().density);
  }

  int shade(String s) {
    return Color.parseColor("#" + s);
  }

  boolean flag(String k, boolean d) {
    return prefs.getBoolean(k, d);
  }

  int val(String k) {
    return prefs.getInt(k, 0);
  }

  void toast(String s) {
    Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
  }

  void palette() {
    int t = val("theme");
    dark = t == 0 ? (getResources().getConfiguration().uiMode & 48) == 32 : t != 1;
    floating = flag("float", false);
    bg = shade(t == 3 ? "000000" : dark ? "1e2021" : "f8f9fc");
    card = shade(dark ? "303235" : "e6e9ef");
    fg = shade(dark ? "f2f3f6" : "16191d");
    muted = shade(dark ? "c1c7ce" : "464b54");
    accent = shade(dark ? "c1c7ce" : "445b76");
    on = shade(dark ? "1e2021" : "ffffff");
    selected = shade(dark ? "48515c" : "ccdff7");
    nav = shade(dark ? "252729" : "eff1f6");
    if (Build.VERSION.SDK_INT >= 31 && flag("dynamic", true)) {
      accent =
          getColor(dark ? android.R.color.system_accent1_200 : android.R.color.system_accent1_600);
      on = getColor(dark ? android.R.color.system_accent1_800 : android.R.color.system_accent1_0);
      selected =
          getColor(dark ? android.R.color.system_accent2_700 : android.R.color.system_accent2_100);
      card =
          getColor(
              dark ? android.R.color.system_neutral2_800 : android.R.color.system_neutral2_100);
      if (t != 3)
        bg =
            getColor(
                dark ? android.R.color.system_neutral1_900 : android.R.color.system_neutral1_10);
      nav =
          Color.rgb(
              (Color.red(bg) + Color.red(card)) / 2,
              (Color.green(bg) + Color.green(card)) / 2,
              (Color.blue(bg) + Color.blue(card)) / 2);
    }
    String custom = prefs.getString("ink", "");
    if (!custom.isEmpty()) {
      accent = Color.parseColor(custom);
      on = Color.luminance(accent) > .4f ? Color.BLACK : Color.WHITE;
      selected = tint(card, accent, .35f);
    }
    systemBars();
    if (shell != null) shell.setBackgroundColor(bg);
  }

  boolean edgeLayout() {
    return Build.VERSION.SDK_INT >= 35 || (floating && !quick);
  }

  void systemBars() {
    Window w = getWindow();
    w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
    w.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
    w.setStatusBarColor(bg);
    w.setNavigationBarColor(floating && !quick ? Color.TRANSPARENT : nav);
    w.setNavigationBarContrastEnforced(false);
    w.setNavigationBarDividerColor(Color.TRANSPARENT);
    int flags = dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
    if (Build.VERSION.SDK_INT < 30 && edgeLayout())
      flags |= View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
          | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
    w.getDecorView().setSystemUiVisibility(flags);
    if (Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(!edgeLayout());
    if (!edgeLayout() && shell != null) {
      shell.setPadding(0, 0, 0, 0);
      bottom = 0;
      floatingInsets = Insets.NONE;
    }
  }

  Insets floatingInsets = Insets.NONE;

  // The background fills the window. Only controls and the last scroll position
  // need clearance for the device navigation buttons or gesture handle.
  void positionFloatingControls() {
    if (stage == null || !floating || quick) return;
    Insets a = floatingInsets;
    stage.setPadding(a.left, 0, a.right, a.bottom);
    stage.setClipToPadding(false);
    View content = stage.getChildAt(0);
    // Web surfaces fill the window. Only the overlaid controls use the safe bottom inset.
    if (content instanceof ScrollView || (content != null && "browserSurface".equals(content.getTag()))) {
      FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) content.getLayoutParams();
      if (lp.bottomMargin != -a.bottom) {
        lp.bottomMargin = -a.bottom;
        content.setLayoutParams(lp);
      }
      if (content instanceof ScrollView) {
        ((ScrollView) content).setClipToPadding(false);
        content.setPadding(0, 0, 0, a.bottom);
      }
    }
  }

  WindowInsets applyBars(View root, WindowInsets in) {
    if (!edgeLayout()) return in;
    Insets safe;
    int keyboard;
    if (Build.VERSION.SDK_INT >= 30) {
      safe = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
      keyboard = in.getInsets(WindowInsets.Type.ime()).bottom;
    } else {
      safe = in.getSystemWindowInsets();
      keyboard = safe.bottom > in.getStableInsetBottom() ? safe.bottom : 0;
    }
    boolean typing = keyboard > 0 && (Build.VERSION.SDK_INT < 30 || keyboard > safe.bottom);
    int lower = typing ? keyboard : safe.bottom;
    if (floating && !quick) {
      root.setPadding(0, safe.top, 0, typing ? keyboard : 0);
      floatingInsets = Insets.of(safe.left, 0, safe.right, typing ? 0 : safe.bottom);
      bottom = 0;
      positionFloatingControls();
    } else {
      root.setPadding(safe.left, safe.top, safe.right, quick ? lower : 0);
      bottom = quick ? 0 : lower;
      if (bar != null) bar.setPadding(dp(5), dp(9), dp(5), dp(3) + bottom);
    }
    return Build.VERSION.SDK_INT >= 30 ? WindowInsets.CONSUMED : in.consumeSystemWindowInsets();
  }

  final Map<String, Integer> iconResources = new HashMap<>();

  int iconId(String n) {
    return iconResources.computeIfAbsent(
        n, k -> getResources().getIdentifier("s_" + k, "drawable", getPackageName()));
  }

  GradientDrawable pill(int c, int r) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(c);
    g.setCornerRadius(
        dp(r >= 12 && r <= 23 ? val("roundness") == 1 ? 8 : val("roundness") == 2 ? 26 : r : r));
    return g;
  }

  void pad(View v, int x, int y) {
    v.setPadding(dp(x), dp(y), dp(x), dp(y));
  }

  LinearLayout box(boolean horizontal) {
    LinearLayout v = new LinearLayout(this);
    v.setOrientation(horizontal ? 0 : 1);
    if (horizontal) v.setGravity(Gravity.CENTER_VERTICAL);
    return v;
  }

  void put(ViewGroup p, View v, int w, int h) {
    p.addView(v, w > 0 ? dp(w) : w, h > 0 ? dp(h) : h);
  }

  void grow(LinearLayout p, View v) {
    p.addView(
        v,
        p.getOrientation() == 0
            ? new LinearLayout.LayoutParams(0, -2, 1)
            : new LinearLayout.LayoutParams(-1, 0, 1));
  }

  void gap(LinearLayout p, int h) {
    put(p, new Space(this), h, h);
  }

  TextView text(String s, int size, boolean bold) {
    TextView v = new TextView(this);
    v.setText(s);
    v.setTextColor(fg);
    v.setTextSize(size);
    v.setTypeface(Typeface.create(Typeface.SANS_SERIF, bold ? 700 : 450, false));
    v.setGravity(Gravity.CENTER_VERTICAL);
    return v;
  }

  TextView line(String s, int sz) {
    TextView t = text(s, sz, false);
    t.setSingleLine();
    t.setEllipsize(TextUtils.TruncateAt.END);
    return t;
  }

  void tap(View v, Runnable r) {
    v.setOnClickListener(
        z -> {
          feedback(z);
          r.run();
        });
    if (v instanceof ImageView
        || v instanceof TextView
        || "AI Mode".equals(v.getTag())
        || "Incognito".equals(v.getTag()))
      v.setOnTouchListener(
          (target, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN
                || a == MotionEvent.ACTION_UP
                || a == MotionEvent.ACTION_CANCEL) {
              float scale =
                  a == MotionEvent.ACTION_DOWN ? (target.getWidth() > dp(150) ? .985f : .925f) : 1f;
              target
                  .animate()
                  .setStartDelay(0)
                  .alpha(1f)
                  .translationY(0)
                  .scaleX(scale)
                  .scaleY(scale)
                  .setDuration(ms(a == MotionEvent.ACTION_DOWN ? 85 : 160))
                  .setInterpolator(new android.view.animation.DecelerateInterpolator())
                  .start();
            }
            return false;
          });
    v.setForeground(
        new RippleDrawable(ColorStateList.valueOf(0x338e99ab), null, pill(Color.WHITE, 26)));
  }

  ImageView glyph(String name, int color, int size) {
    ImageView i = new ImageView(this);
    i.setImageResource(iconId(name));
    i.setColorFilter(color);
    i.setScaleType(ImageView.ScaleType.FIT_CENTER);
    i.setAdjustViewBounds(false);
    i.setMinimumHeight(dp(size));
    return i;
  }

  ImageView button(String n, String desc, Runnable r) {
    ImageView i = glyph(n, fg, 24);
    pad(i, 10, 10);
    i.setContentDescription(desc);
    tap(i, r);
    return i;
  }

  void btn(LinearLayout p, String n, String s, Runnable r) {
    put(p, button(n, s, r), 46, 46);
  }

  LinearLayout item(LinearLayout p, String n, String title, String sub, Runnable r) {
    LinearLayout b = box(true);
    b.setBackground(pill(tint(card,bg,.18f), 20));
    pad(b, 13, 12);
    b.setMinimumHeight(dp(54));
    if (n != null) {
      ImageView leading = glyph(n, fg, 22);
      leading.setBackground(pill(tint(selected,card,.2f),18));
      pad(leading,8,8);
      put(b,leading,38,38);
      gap(b, 14);
    }
    LinearLayout t = box(false);
    t.addView(text(title, 16, true));
    if (sub != null) {
      TextView u =
          "updates".equals(page) || "barca".equals(page) ? text(sub, 13, false) : line(sub, 13);
      u.setTextColor(muted);
      t.addView(u);
    }
    grow(b, t);
    if (r != null) tap(b, r);
    put(p, b, -1, -2);
    gap(p, 3);
    return b;
  }

  ScrollView scroll(LinearLayout p) {
    ScrollView s = new Pull();
    s.addView(p);
    s.setVerticalScrollBarEnabled(false);
    return s;
  }

  LinearLayout screen() {
    LinearLayout p = box(false);
    int inset = wide() ? Math.max(24,(getResources().getConfiguration().screenWidthDp -
        ("tabs".equals(page)?1280:"home".equals(page)?820:720))/2) : 16;
    p.setPadding(dp(inset), dp(12), dp(inset), dp(floating ? 106 : 16));
    stage.addView(scroll(p), -1, -1);
    return p;
  }

  LinearLayout header(LinearLayout p, String title) {
    LinearLayout h = box(true);
    btn(h, "arrow_back", "Back", this::onBackPressed);
    TextView heading=text(title,29,true);
    heading.setLetterSpacing(-.025f);
    grow(h,heading);
    h.setMinimumHeight(dp(66));
    p.addView(h);
    gap(p, 14);
    return h;
  }

  void enter(View v, int offset, int delay) {
    if (!android.animation.ValueAnimator.areAnimatorsEnabled()) return;
    v.setAlpha(0f);
    v.setTranslationY(dp(offset));
    v.animate()
        .alpha(1f)
        .translationY(0f)
        .setStartDelay(delay)
        .setDuration(ms(245))
        .setInterpolator(new android.view.animation.PathInterpolator(.2f, 0, 0, 1))
        .withEndAction(() -> v.animate().setStartDelay(0))
        .start();
  }

  void chrome(String url) {
    try {
      startActivity(
          new Intent(Intent.ACTION_VIEW, Uri.parse(url))
              .setPackage("com.android.chrome")
              .addCategory(Intent.CATEGORY_BROWSABLE));
    } catch (Exception ex) {
      toast("Chrome isn't available. Choose a sharing app.");
      share(url);
    }
  }

  void chromeFiles(int code) {
    try {
      Intent i =
          new Intent(code == 113 ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
              .addCategory(Intent.CATEGORY_OPENABLE)
              .setType(code == 113 ? "text/html" : "*/*");
      if (code == 113) i.putExtra(Intent.EXTRA_TITLE, "Flux bookmarks.html");
      startActivityForResult(i, code);
    } catch (Exception ex) {
      toast("No file picker available");
    }
  }

  String chromeHtml(JSONArray rows) {
    StringBuilder out =
        new StringBuilder(
            "<!DOCTYPE NETSCAPE-Bookmark-file-1>\n"
                + "<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">\n"
                + "<TITLE>Flux</TITLE>\n"
                + "<H1>Bookmarks</H1>\n"
                + "<DL><p>\n");
    for (int i = 0; i < rows.length(); i++) {
      JSONArray row = rows.optJSONArray(i);
      if (row == null || !web(row.optString(1))) continue;
      out.append("<DT><A HREF=\"")
          .append(TextUtils.htmlEncode(row.optString(1)))
          .append("\">")
          .append(TextUtils.htmlEncode(row.optString(0)))
          .append("</A>\n");
    }
    return out.append("</DL><p>\n").toString();
  }

  JSONArray chromeRows(Reader reader, boolean history) throws Exception {
    LinkedHashMap<String, JSONArray> found = new LinkedHashMap<>();
    if (history) {
      android.util.JsonReader j = new android.util.JsonReader(reader);
      boolean object = j.peek() == android.util.JsonToken.BEGIN_OBJECT;
      if (object) {
        j.beginObject();
        while (j.hasNext()) {
          String name = j.nextName();
          if (name.equalsIgnoreCase("Browser History") || name.equalsIgnoreCase("history")) break;
          j.skipValue();
        }
      }
      j.beginArray();
      PriorityQueue<JSONArray> recent =
          new PriorityQueue<>(Comparator.comparingLong(row -> row.optLong(2)));
      while (j.hasNext()) {
        String title = "", url = "";
        long stamp = 0;
        j.beginObject();
        while (j.hasNext()) {
          String key = j.nextName();
          if (j.peek() == android.util.JsonToken.NULL) {
            j.skipValue();
            continue;
          }
          if (key.equals("url")) url = j.nextString();
          else if (key.equals("title")) title = j.nextString();
          else if (key.equals("time_usec")) stamp = j.nextLong() / 1000;
          else j.skipValue();
        }
        j.endObject();
        if (!web(url) || url.length() > 8192) continue;
        JSONArray old = found.get(url);
        if (old != null && old.optLong(2) >= stamp) continue;
        if (old != null) recent.remove(old);
        JSONArray row =
            new JSONArray()
                .put(
                    title.isEmpty() ? host(url) : title.substring(0, Math.min(title.length(), 512)))
                .put(url)
                .put(stamp);
        found.put(url, row);
        recent.offer(row);
        if (recent.size() > 500) found.remove(recent.poll().optString(1));
      }
      j.endArray();
    } else {
      char[] buf = new char[8192];
      StringBuilder html = new StringBuilder();
      int n;
      while ((n = reader.read(buf)) != -1) {
        if (html.length() + n > 24000000) throw new IOException();
        html.append(buf, 0, n);
      }
      java.util.regex.Matcher links =
          java.util.regex.Pattern.compile(
                  "(?is)<a\\b[^>]*?\\bhref\\s*=\\s*[\"']([^\"']+)[\"'][^>]*>(.*?)</a\\s*>")
              .matcher(html);
      while (links.find()) {
        String url = android.text.Html.fromHtml(links.group(1), 0).toString().trim();
        if (!web(url) || url.length() > 8192) continue;
        String title = android.text.Html.fromHtml(links.group(2), 0).toString().trim();
        if (found.size() >= 5000) throw new IOException();
        found.put(
            url,
            new JSONArray()
                .put(
                    title.isEmpty() ? host(url) : title.substring(0, Math.min(title.length(), 512)))
                .put(url)
                .put(System.currentTimeMillis()));
      }
    }
    ArrayList<JSONArray> result = new ArrayList<>(found.values());
    if (history) result.sort((a, b) -> Long.compare(b.optLong(2), a.optLong(2)));
    return new JSONArray(result);
  }

  void importChrome(int code, Uri uri) {
    if (priv || uri == null || !"content".equals(uri.getScheme())) return;
    worker.execute(
        () -> {
          try {
            if (code == 113) {
              try (Writer w =
                  new OutputStreamWriter(
                      getContentResolver().openOutputStream(uri, "wt"), "UTF-8")) {
                w.write(chromeHtml(list("saved")));
              }
              runOnUiThread(() -> toast("Bookmarks exported"));
              return;
            }
            JSONArray input;
            try (Reader r =
                new BufferedReader(
                    new InputStreamReader(getContentResolver().openInputStream(uri), "UTF-8"))) {
              input = chromeRows(r, code == 111);
            }
            runOnUiThread(
                () -> {
                  if (isFinishing() || isDestroyed()) return;
                  if (input.length() == 0) {
                    toast("No supported web links found");
                    return;
                  }
                  String key = code == 111 ? "history" : code == 112 ? "reading" : "saved";
                  choose(
                      "Merge " + input.length() + " links?",
                      new String[] {
                        "Import into "
                            + (code == 111
                                ? "history"
                                : code == 112 ? "reading list" : "bookmarks"),
                        "Cancel"
                      },
                      n -> {
                        if (n != 0) return;
                        LinkedHashMap<String, JSONArray> map = new LinkedHashMap<>();
                        for (JSONArray rows : new JSONArray[] {list(key), input})
                          for (int i = 0; i < rows.length(); i++) {
                            JSONArray row = rows.optJSONArray(i);
                            if (row == null) continue;
                            String url = row.optString(1);
                            if (!map.containsKey(url)
                                || code == 111 && map.get(url).optLong(2) < row.optLong(2))
                              map.put(url, row);
                          }
                        ArrayList<JSONArray> all = new ArrayList<>(map.values());
                        if (code == 111) {
                          all.sort((a, b) -> Long.compare(b.optLong(2), a.optLong(2)));
                          if (all.size() > 500) all.subList(500, all.size()).clear();
                        }
                        store(key, new JSONArray(all));
                        toast("Import complete · " + all.size() + " links total");
                      });
                });
          } catch (Exception error) {
            runOnUiThread(
                () ->
                    toast(
                        code == 113
                            ? "Export failed"
                            : "Check the file type and size. Extract Takeout ZIP files first."));
          }
        });
  }

  void chromeTools() {
    LinearLayout p = box(false);
    p.addView(text("Chrome transfer", 23, true));
    gap(p, 8);
    p.addView(
        text(
            "Choose an extracted Chrome file. Bookmarks are merged by URL. History keeps the latest"
                + " 500 distinct pages.",
            14,
            false));
    gap(p, 10);
    action(p, "bookmark", "Import bookmarks HTML", () -> chromeFiles(110));
    action(p, "history", "Import Takeout history JSON", () -> chromeFiles(111));
    action(p, "bookmark", "Import HTML into reading list", () -> chromeFiles(112));
    action(p, "share", "Export bookmarks for Chrome", () -> chromeFiles(113));
    action(p, "open_in_new", "Open Google Takeout", () -> newTab("https://takeout.google.com/"));
    gap(p, 10);
    p.addView(
        text(
            "For PC handoff, open a page in Chrome from the Flux menu. Chrome manages sync between"
                + " signed-in devices.",
            14,
            false));
    popup(p);
  }

  class PageView extends WebView {
    float x0, y0;
    boolean eligible, drag;

    PageView() {
      super(Main.this);
    }

    public boolean dispatchTouchEvent(MotionEvent event) {
      int action = event.getActionMasked();
      float y = event.getRawY(), dy = y - y0;
      if (action == 0) {
        x0 = event.getRawX();
        y0 = y;
        eligible =
            current != null
                && this == current.w
                && page.equals("web")
                && !canScrollVertically(-1)
                && fullscreen == null
                && companion == null;
        drag = false;
      }
      if (!drag && eligible && action == 2) {
        if (event.getPointerCount() != 1
            || dy < -dp(5)
            || Math.abs(event.getRawX() - x0) > dp(26)
            || canScrollVertically(-1)) eligible = false;
        else if (dy > dp(20)) {
          MotionEvent cancel = MotionEvent.obtain(event);
          cancel.setAction(MotionEvent.ACTION_CANCEL);
          super.dispatchTouchEvent(cancel);
          cancel.recycle();
          drag = true;
          animate().cancel();
          refreshHint = text("Pull to refresh", 14, true);
          refreshHint.setGravity(Gravity.CENTER);
          refreshHint.setTextColor(on);
          refreshHint.setBackground(pill(accent, 26));
          FrameLayout.LayoutParams lp =
              new FrameLayout.LayoutParams(
                  dp(166), dp(40), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
          int[] point = new int[2], base = new int[2];
          getLocationInWindow(point);
          stage.getLocationInWindow(base);
          lp.topMargin = Math.max(0, point[1] - base[1]) + dp(6);
          refreshHint.setSingleLine();
          refreshHint.setMinimumWidth(dp(166));
          lp.width = -2;
          pad(refreshHint, 14, 0);
          stage.addView(refreshHint, lp);
        }
      }
      if (drag) {
        if (action == 2) {
          float f = Math.max(0, Math.min(1, dy / dp(106)));
          setTranslationY(dp(54) * f);
          refreshHint.setAlpha(f);
          refreshHint.setText(f >= 1 ? "Release to refresh" : "Pull to refresh");
        }
        if (action == 1 || action == 3 || action == 5) {
          boolean fire = action == 1 && dy >= dp(106);
          stopPull();
          if (fire) {
            feedback(this);
            reload();
          }
        }
        return true;
      }
      return super.dispatchTouchEvent(event);
    }

    TextView refreshHint;

    void stopPull() {
      drag = eligible = false;
      if (refreshHint != null && refreshHint.getParent() != null)
        ((ViewGroup) refreshHint.getParent()).removeView(refreshHint);
      refreshHint = null;
      animate().translationY(0).setDuration(ms(165)).start();
    }

    protected void onDetachedFromWindow() {
      if (drag) stopPull();
      animate().cancel();
      setTranslationY(0);
      super.onDetachedFromWindow();
    }
  }

  void matchPosition(LinearLayout p) {
    List<Integer> sequence = new ArrayList<>();
    for (int i : order("sections", editNames.length)) sequence.add(i);
    boolean above = sequence.indexOf(3) < sequence.indexOf(2);
    item(
        p,
        "schedule",
        "Match card position",
        above ? "Above Discover" : "Below Discover",
        () ->
            choose(
                "Match card position",
                new String[] {"Above Discover", "Below Discover"},
                i -> {
                  sequence.remove(Integer.valueOf(3));
                  sequence.add(sequence.indexOf(2) + i, 3);
                  store("sections", new JSONArray(sequence));
                  show(page);
                }));
  }

  boolean footballFeed() {
    return flag("teamNews", false) && flag("clubChip", true);
  }

  List<String[]> teamHeadlines(Side team) throws Exception {
    try {
      JSONObject club = (JSONObject) Football.embedded(Football.page("team/_/id/" + team.id),
          "clubhouse", "{\"type\":\"clubhouse\"");
      JSONArray items = club.getJSONArray("feed");
      List<String[]> news = new ArrayList<>();
      for (int i = 0; i < items.length(); i++) {
        JSONObject item = items.optJSONObject(i);
        if (item == null) continue;
        String link = item.optString("link"), title = item.optString("headline");
        if (!link.startsWith("/soccer/story/") || title.isEmpty()) continue;
        JSONObject image = item.optJSONObject("image");
        String cover = image == null ? "" : image.optString("url");
        String date = "";
        try {
          date = java.time.Instant.parse(item.getString("published"))
              .atZone(java.time.ZoneOffset.UTC).format(java.time.format.DateTimeFormatter
                  .ofPattern("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US));
        } catch (Exception ignored) {}
        news.add(new String[]{title, "https://www.espn.com" + link, cover, date, "ESPN", ""});
      }
      if (!news.isEmpty()) return news;
    } catch (Exception ignored) {}
    return News.parse(
                    News.fetch(
                        "https://news.google.com/rss/search?q="
                            + Uri.encode("\"" + team.name + "\" football")
                            + "&hl=en-US&gl=US&ceid=US:en",
                        3000000));

  }


  void popup(LinearLayout p) {
    popup(p, null);
  }

  void popup(LinearLayout p, LinearLayout fixed) {
    if (modal != null) modal.dismiss();
    Dialog dialog =
        new Dialog(
            this,
            dark
                ? android.R.style.Theme_Material_NoActionBar
                : android.R.style.Theme_Material_Light_NoActionBar);

    modal = dialog;
    LinearLayout panel = box(false);
    GradientDrawable surface = pill(bg, 0);
    float r = dp(32);
    surface.setCornerRadii(new float[] {r, r, r, r, 0, 0, 0, 0});
    panel.setBackground(surface);
    FrameLayout grip = new FrameLayout(this);
    View strip = new View(this);
    strip.setBackground(pill(muted, 4));
    strip.setAlpha(.65f);
    grip.addView(strip, new FrameLayout.LayoutParams(dp(36), dp(4), Gravity.CENTER));
    grip.setContentDescription("Dismiss");
    grip.setOnClickListener(v -> dialog.dismiss());
    grip.setOnTouchListener(
        new View.OnTouchListener() {
          float start;

          public boolean onTouch(View v, MotionEvent event) {
            int a = event.getActionMasked();
            float y = event.getRawY();
            if (a == MotionEvent.ACTION_DOWN) {
              start = y;
              panel.animate().cancel();
            }
            if (a == MotionEvent.ACTION_MOVE) panel.setTranslationY(Math.max(0, y - start));
            if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
              if (a == MotionEvent.ACTION_UP && y - start > dp(48)) dialog.dismiss();
              else if (a == MotionEvent.ACTION_UP && Math.abs(y - start) < dp(4)) v.performClick();
              else panel.animate().translationY(0).setDuration(ms(165)).start();
            }
            return true;
          }
        });
    put(panel, grip, -1, 31);
    p.setPadding(dp(16), dp(3), dp(16), dp(22));
    ScrollView sc;
    if (fixed == null) sc = scroll(p);
    else {
      fixed.setPadding(dp(16), dp(4), dp(16), dp(4));
      put(panel, fixed, -1, -2);
      sc = new ScrollView(this);
      sc.addView(p);
      sc.setVerticalScrollBarEnabled(false);
      sc.setTag("suggestionScroll");
    }
    panel.addView(sc, new LinearLayout.LayoutParams(-1, -2, 1));
    FrameLayout frame = new FrameLayout(this);
    frame.setOnClickListener(v -> dialog.dismiss());
    panel.setClickable(true);
    if (wide()) {
      surface.setCornerRadius(dp(32));
      frame.addView(panel,new FrameLayout.LayoutParams(dp(530),-2,Gravity.CENTER));
    } else frame.addView(panel, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

    dialog.setContentView(frame);
    Window w = dialog.getWindow();
    w.setGravity(Gravity.BOTTOM);
    w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
    w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
    w.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
    w.setNavigationBarContrastEnforced(false);
    w.setNavigationBarColor(Build.VERSION.SDK_INT >= 30 ? Color.TRANSPARENT : bg);
    w.setNavigationBarDividerColor(Color.TRANSPARENT);
    w.setStatusBarColor(Color.TRANSPARENT);
    w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
    w.getDecorView()
        .setSystemUiVisibility(
            dark
                ? 0
                : View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
    int space = Math.round(getResources().getDisplayMetrics().heightPixels * .10f);
    frame.setPadding(0, space, 0, 0);
    if (Build.VERSION.SDK_INT >= 30) {
      w.setDecorFitsSystemWindows(false);
      frame.setOnApplyWindowInsetsListener(
          (v, in) -> {
            Insets bars =
                in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            int ime = in.getInsets(WindowInsets.Type.ime()).bottom;
            frame.setPadding(
                0,
                ime > bars.bottom ? bars.top : Math.max(space, bars.top),
                0,
                ime > bars.bottom ? ime : 0);
            panel.setPadding(bars.left, 0, bars.right, ime > bars.bottom ? 0 : bars.bottom);
            return WindowInsets.CONSUMED;
          });
    }

    if (priv) w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    if (Build.VERSION.SDK_INT >= 31 && flag("blur", true)) {
      w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
      WindowManager.LayoutParams lp = w.getAttributes();
      lp.setBlurBehindRadius(dp(18));
      w.setAttributes(lp);
    }
    w.setDimAmount(.48f);
    w.setWindowAnimations(0);
    w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    dialog.setCanceledOnTouchOutside(true);
    dialog.show();
    if (Build.VERSION.SDK_INT >= 34) GestureBack.attachSheet(this, dialog, panel);
    panel.requestApplyInsets();
    w.setLayout(-1, -1);
    panel.setTranslationY(dp(42));
    panel.setAlpha(.4f);
    panel
        .animate()
        .alpha(1)
        .translationY(0)
        .setDuration(ms(185))
        .setInterpolator(new android.view.animation.PathInterpolator(.18f, 0, 0, 1))
        .start();
  }

  void menuRow(LinearLayout p, String icon, String title, Runnable job) {
    LinearLayout row = box(true);
    row.setMinimumHeight(dp(54));
    pad(row, 17, 8);
    put(row, glyph(icon, muted, 24), 24, 24);
    gap(row, 16);
    grow(row, text(title, 16, false));
    if (icon.equals("desktop_windows")) {
      MdSwitch sw = new MdSwitch();
      sw.setChecked(current.desktop);
      sw.setClickable(false);
      sw.setFocusable(false);
      row.addView(sw);
    } else if (Arrays.asList("settings", "palette", "history", "download", "edit").contains(icon)) {
      put(row, glyph("chevron_right", muted, 20), 20, 20);
    }
    tap(
        row,
        () -> {
          if ("settings".equals(icon) || "palette".equals(icon)) job.run();
          else runMenuAction(job);
        });
    if (p.getChildCount() > 0) gap(p, 2);
    p.addView(row);
    for (int i = 0; i < p.getChildCount(); i += 2) {
      float top = dp(i == 0 ? 22 : 5), bot = dp(i == p.getChildCount() - 1 ? 22 : 5);
      GradientDrawable shape = pill(card, 0);
      shape.setCornerRadii(new float[] {top, top, top, top, bot, bot, bot, bot});
      p.getChildAt(i).setBackground(shape);
    }
  }

  void shortcuts(LinearLayout p, String[] icons, String[] labels, Runnable[] jobs) {
    LinearLayout h = box(true);
    for (int i = 0; i < 4; i++) {
      final int k = i;
      LinearLayout col = box(false);
      col.setGravity(Gravity.CENTER);
      ImageView icon = glyph(icons[i], i == 0 ? on : fg, 25);
      icon.setBackground(pill(i == 0 ? accent : selected, i == 0 ? 19 : 36));
      pad(icon, 13, 13);
      put(col, icon, 52, 52);
      gap(col, 5);
      TextView caption = line(labels[i], 12);
      caption.setGravity(Gravity.CENTER);
      col.addView(caption);
      tap(
          col,
          () -> {
            runMenuAction(jobs[k]);
          });
      grow(h, col);
    }
    p.addView(h);
    gap(p, 18);
  }

  void action(LinearLayout p, String icon, String name, Runnable r) {
    item(
        p,
        icon,
        name,
        null,
        () -> {
          modal.dismiss();
          r.run();
        });
  }

  void choose(String title, String[] options, java.util.function.IntConsumer f) {
    LinearLayout p = box(false);
    p.addView(text(title, 22, true));
    gap(p, 12);
    for (int i = 0; i < options.length; i++) {
      int k = i;
      action(p, null, options[i], () -> f.accept(k));
    }
    popup(p);
  }

  JSONArray list(String name) {
    try {
      return new JSONArray(prefs.getString(name, "[]"));
    } catch (Exception e) {
      return new JSONArray();
    }
  }

  void store(String name, JSONArray a) {
    if ("pins".equals(name)) {
      Map<String,Integer> sizes = new HashMap<>();
      for (int j = 0; j < a.length(); j++) sizes.merge(a.optJSONArray(j).optString(3), 1, Integer::sum);
      for (int j = 0; j < a.length(); j++) {
        JSONArray row = a.optJSONArray(j);
        if (row.length() > 3 && sizes.get(row.optString(3)) == 1) row.remove(3);
      }
    }
    prefs.edit().putString(name, a.toString()).apply();
  }

  void remember(String key, String name, String url) {
    if (!web(url)) return;
    JSONArray old = list(key), a = new JSONArray();
    JSONArray first = new JSONArray().put(name == null ? url : name).put(url).put(System.currentTimeMillis());
    if (key.equals("pins")) for (int j = 0; j < old.length(); j++) {
      JSONArray prior = old.optJSONArray(j);
      if (url.equals(prior.optString(1)) && !prior.optString(3).isEmpty()) first.put(prior.optString(3));
    }
    a.put(first);
    for (int i = 0; i < old.length() && (!key.equals("history") || a.length() < 500); i++)
      if (!url.equals(old.optJSONArray(i).optString(1))) a.put(old.opt(i));
    store(key, a);
  }

  boolean web(String u) {
    if (u == null) return false;
    Uri x = Uri.parse(u);
    return ("https".equals(x.getScheme()) || "http".equals(x.getScheme()))
        && !TextUtils.isEmpty(x.getHost());
  }

  String host(String url) {
    String h = Uri.parse(url).getHost();
    return h == null ? "" : h.replaceFirst("^www[.]", "");
  }

  String resolve(String q) {
    q = q.trim();
    String direct = shortcutQuery(q);
    if (direct != null) return direct;
    if (web(q)) return q;
    if (!q.matches(".*\\s.*")
        && q.matches("(?i)(localhost|[^/:]+[.][^/:]+)(:[0-9]+)?([/?#].*)?")
        && web("https://" + q)) return "https://" + q;
    return bases[val("engine")] + Uri.encode(q);
  }

  String installedVersion(boolean build) {
    try {
      android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
      return build ? "Build " + info.getLongVersionCode() : "Flux " + info.versionName;
    } catch (android.content.pm.PackageManager.NameNotFoundException missing) {
      return build ? "" : "Flux";
    }
  }

  static class Launch31 {
    static void attach(Main activity) {
      // Never hold the first app frame behind a second timed animation.
      activity.getSplashScreen().setOnExitAnimationListener(view -> view.remove());
    }
  }

  public void onCreate(Bundle state) {
    profileId = Profiles.id(this);
    if (!directory) {
      if (this instanceof Private) WebView.setDataDirectorySuffix("private");
      else if (profileId != 0) WebView.setDataDirectorySuffix("profile" + profileId);
      directory = true;
    }
    if (!drawingEnabled) {
      WebView.enableSlowWholeDocumentDraw();
      drawingEnabled = true;
    }
    priv = this instanceof Private;
    quick = this instanceof QuickPage;

    boolean appLaunch = getClass() == Main.class && state == null
        && Intent.ACTION_MAIN.equals(getIntent().getAction());
    if (getClass() == Main.class) setTheme(R.style.Theme);
    super.onCreate(state);
    if (priv) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    prefs = getSharedPreferences(prefix() + "flux", MODE_PRIVATE);
    extensions.filters.restore();
    extensions.mozilla.started();
    accounts.publish();
    if (appLaunch && Build.VERSION.SDK_INT >= 31) Launch31.attach(this);
    if (!flag("newsParser17", false)) {
      SharedPreferences.Editor refreshNews = prefs.edit().putBoolean("newsParser17", true);
      for (String key : prefs.getAll().keySet())
        if (key.startsWith("feedCache")
            || key.startsWith("updated")
            || key.startsWith("clubFeed")
            || key.startsWith("clubTime")) refreshNews.remove(key);
      refreshNews.apply();
    }
    if (!flag("shortcuts18", false)) {
      SharedPreferences.Editor migration = prefs.edit().putBoolean("shortcuts18", true);
      if (prefs.contains("matchCard") && !prefs.contains("matchBesidePins") && flag("matchCard", false))
        migration.putBoolean("matchBesidePins", false);
      if (flag("matchPill", false)) {
        JSONArray positions = new JSONArray();
        for (int index : order("shortcutPillOrder", homePillIds.length - 1))
          positions.put(index == 1 ? homePillIds.length - 1 : index);
        migration.putString("shortcutPillOrder", positions.put(1).toString()).putBoolean("pill6", false);
      }
      migration.apply();
    }
    if (!flag("discover18", false)) {
      SharedPreferences.Editor ed = prefs.edit().putBoolean("discover18", true);
      ed.putInt("visibleTopics", allowedTopics() | (1 << News.MOVIES));
      // Keep existing user-selected mixes. Make the new pill easy to find on the default row.
      if (!prefs.contains("topicOrder")) ed.putString("topicOrder", "[0," + News.MOVIES + "]");
      for (String key : prefs.getAll().keySet())
        if (key.startsWith("updated") || key.startsWith("watchUpdated") || key.startsWith("clubTime"))
          ed.remove(key);
      ed.apply();
    }
    if (!flag("publisherArt18", false)) {
      SharedPreferences.Editor refresh = prefs.edit().putBoolean("publisherArt18", true);
      for (String key : prefs.getAll().keySet())
        if (key.startsWith("updated") || key.startsWith("watchUpdated")) refresh.remove(key);
      refresh.apply();
    }
    rules(false);
    if (!quick) initializePins();
    shell = box(false);
    palette();
    setContentView(shell);
    shell.setOnApplyWindowInsetsListener(this::applyBars);
    if (priv) {
      CookieManager.getInstance().removeAllCookies(null);
      WebStorage.getInstance().deleteAllData();
    }
    String u = getIntent().getDataString();
    if ((getIntent().getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) u = null;
    if (quick) {
      if (!web(u)) {
        finish();
        return;
      }
      newTab(u);
      return;
    }
    if (!priv) {
      JSONArray prior = list("session"), recovery = new JSONArray();
      for (int j = 0; j < prior.length(); j++)
        if (web(prior.optString(j))) recovery.put(prior.optString(j));
      if (recovery.length() > 0) store("recovery", recovery);
      JSONArray a = prior, info = list("tabInfo");
      for (int k = 0; k < a.length(); k++) {
        Tab t = new Tab();
        t.url = a.optString(k);
        JSONArray data = info.optJSONArray(k);
        if (data != null) {
          t.pinned = data.optBoolean(0);
          t.group = data.optString(1);
          t.color = data.optInt(2);
          t.last = data.optLong(3, System.currentTimeMillis());
          t.title = data.optString(4);
          t.autoGroup = data.optBoolean(5);
          t.detachedGroup = data.optBoolean(6);
          t.extensionMode=extensions.mozilla.supported() && data.optBoolean(7,false);
        }
        if (flag("restore", true) || t.pinned) tabs.add(t);
      }
    }
    boolean shortcutLaunch = getClass() == Main.class && state == null
        && LauncherActions.fresh(getIntent());
    if (shortcutLaunch && LauncherActions.NEW.equals(getIntent().getAction())) newTab("");
    else if (tabs.isEmpty() || web(u) || !flag("restore", true)) newTab(web(u) ? u : "");
    else {
      current = tabs.get(Math.max(0, Math.min(val("index"), tabs.size() - 1)));
      if (state == null && flag("startHome", false)) current.atHome = true;
      resumePage();
    }
    if (getIntent().getBooleanExtra("grid", false)) show("tabs");
    widget(getIntent());
    handleText(getIntent());
    if (getClass() == Main.class) {
      LauncherActions.publish(this);
      if (shortcutLaunch && !LauncherActions.NEW.equals(getIntent().getAction()))
        LauncherActions.open(this, getIntent());
      extensions.mozilla.launched(appLaunch && !shortcutLaunch);
    }
  }

  int bottom;

  protected void onNewIntent(Intent i) {
    super.onNewIntent(i);
    if (getClass() == Main.class && LauncherActions.open(this, i)) return;
    widget(i);
    handleText(i);
    if (web(i.getDataString())) newTab(i.getDataString());
    else if (i.getBooleanExtra("grid", false)) show("tabs");
  }

  public void onConfigurationChanged(Configuration c) {
    super.onConfigurationChanged(c);
    palette();
    screens.previews.evictAll();
    if (fullscreen == null) show(page);
  }

  final Runnable savePending = this::saveTabs;
  void scheduleSave() {
    if (priv || quick || shell == null || isDestroyed()) return;
    shell.removeCallbacks(savePending);
    shell.postDelayed(savePending, 180);
  }

  void saveTabs() {
    if (priv || quick) return;
    if (shell != null) shell.removeCallbacks(savePending);
    JSONArray a = new JSONArray();
    JSONArray meta = new JSONArray();
    for (Tab t : tabs) {
      a.put(t.url);
      meta.put(new JSONArray().put(t.pinned).put(t.group).put(t.color).put(t.last).put(t.title).put(t.autoGroup).put(t.detachedGroup).put(t.extensionMode));
    }
    prefs
        .edit()
        .putString("tabInfo", meta.toString())
        .putString("session", a.toString())
        .putInt("index", tabs.indexOf(current))
        .apply();
  }

  protected void onPause() {
    if (shell != null) shell.removeCallbacks(scoreTick);
    tabMotion.cancel();
    super.onPause();
    saveTabs();
    if(current!=null && current.gecko!=null && current.gecko.current() && !flag("audio",false)) current.gecko.active(false);
    if (companion != null && companion.w != null) companion.w.onPause();
    if (current != null
        && current.w != null
        && (priv || (!flag("audio", false) && fullscreen == null))) current.w.onPause();
  }

  protected void onStop() {
    super.onStop();
    if (shell != null) shell.removeCallbacks(budget);
    if (priv && getFileStreamPath("lock-private").exists()) {
      locked = true;
      shell.setVisibility(View.INVISIBLE);
      if (modal != null) modal.dismiss();
      if (fullscreen != null) hideVideo();
    }
  }

  protected void onResume() {
    super.onResume();
    if (shell != null && !quick) budget.schedule();
    if (shell != null && watched != null) {
      shell.removeCallbacks(scoreTick);
      loadScores(watched, false);
      shell.postDelayed(scoreTick, 60000);
    }
    if (priv && getFileStreamPath("lock-private").exists()) privateGate();
    else if (priv && locked) {
      locked = false;
      FrameLayout root = findViewById(android.R.id.content);
      View cover = root.findViewWithTag("privateGate");
      if (cover != null) root.removeView(cover);
      shell.setVisibility(View.VISIBLE);
    }
    if (!locked && companion != null && companion.w != null && page.equals("web"))
      companion.w.onResume();
    if (!quick && current != null) {
      int count = tabs.size();
      prune();
      if (count != tabs.size()) show(page);
    }
    if(!locked && current!=null && current.gecko!=null && current.gecko.current()) current.gecko.active(true);
    if (!locked && current != null && current.w != null && page.equals("web")) current.w.onResume();
  }

  protected void onDestroy() {
    tabMotion.cancel();
    if (shell != null) { shell.removeCallbacks(savePending); shell.removeCallbacks(budget); }
    generation++;
    sports.shutdownNow();
    querySerial++;
    completionPool.shutdownNow();
    if (shell != null) shell.removeCallbacks(scoreTick);
    photos.shutdownNow();
    covers.shutdownNow();
    worker.shutdownNow();
    for (Tab t : tabs) destroyTab(t);
    extensions.mozilla.shutdown();
    if (backBinding != null) backBinding.enable(false);
    screens.previews.evictAll();
    super.onDestroy();
  }

  void newExtensionTab() {
    if(!extensions.mozilla.supported()) return;
    newTab("",true);
    current.explicitEngine=true;
    search("");
  }

  void engineCopy(boolean extensionMode) {
    if(current!=null && web(current.url)) newTab(current.url,extensionMode);
  }

  void newTab(String u) { newTab(u,extensions.mozilla.preferred()); }
  void newTab(String u,boolean extensionMode) {
    if (u == null) u = "";
    if (u.isEmpty() && !quick && !launching) newMotion = true;

    Tab t = new Tab();
    t.url = sanitize(u);
    t.extensionMode=extensionMode && extensions.mozilla.supported();
    tabs.add(t);
    current = t;
    resumePage();
  }

  void resumePage() {
    show(screens.browser());
  }

  boolean launchLink(String url, boolean top, boolean gesture, String method) {
    if (!AppLinks.eligible(flag("appLinks", true), priv, top, gesture, method) || !web(url))
      return false;
    return AppLinks.launch(this, sanitize(url));
  }

  void openLink(String url) {
    if (!launchLink(url, true, true, "GET")) go(url);
  }

  void go(String u) {
    u = sanitize(u);
    if (!web(u)) return;
    // A Home shortcut starts a new visit in this tab. Do not append to the
    // detached WebView's history or use clearHistory() before an async load.
    if (Navigation.freshVisit(page, current.atHome, quick)) {
      if (current.pinned && !current.url.isEmpty()) {
        newTab(u);
        return;
      }
      if(!current.url.isEmpty() || !current.explicitEngine) current.extensionMode=extensions.mozilla.preferred();
      current.explicitEngine=false;
      destroyTab(current);
      current.fromShortcut = true;
      current.title = "";
      current.shot = null;
      current.destination.start(u);
    }
    if(current.extensionMode && current.gecko!=null) {
      if(!page.equals("web")) show("web");
      current.gecko.load(u);
      return;
    }
    if (current.w == null) {
      current.resumeUrl = null;
      current.url = u;
      show("web");
    } else {
      show("web");
      if (!priv && current.desktop != flag("desktop:" + site(u), false))
        useDesktop(current, u, !current.desktop);
      applySite(current,u);
      current.w.loadUrl(u);
    }
  }

  void show(String mode) {
    if (isDestroyed() || isFinishing()) return;
    tabMotion.cancel();
    if ("newsTeam".equals(page) && !"newsTeam".equals(mode)) addingTeam = false;
    String route = Navigation.route(mode, studioPage, editing);
    boolean redraw = route.equals(screens.displayed) && Navigation.remembersScroll(route);
    screens.leave(route);
    if (current != null && (mode.equals("home") || mode.equals("web")))
      current.atHome = mode.equals("home");
    shell.removeCallbacks(scoreTick);
    watched = null;
    scoreViews.clear();
    if (barMotion != null) {
      barMotion.cancel();
      barMotion = null;
    }
    if (addressMotion != null) {
      addressMotion.cancel();
      addressMotion = null;
    }

    if ("home".equals(page)
        && "tabs".equals(mode)
        && current.url.isEmpty()
        && val("tabLayout") != 1
        && stage != null
        && stage.getWidth() > 0) {
      int width = Math.min(stage.getWidth(), 400);
      Bitmap snap =
          current.shot != null && current.shot.getWidth() == width && current.shot.isMutable()
              ? current.shot
              : Bitmap.createBitmap(width, width, Bitmap.Config.ARGB_8888);
      Canvas c = new Canvas(snap);
      c.drawColor(bg);
      float ratio = width / (float) stage.getWidth();
      c.scale(ratio, ratio);
      stage.draw(c);
      current.shot = snap;
    }
    tabMotion.prepare(mode);
    generation++;
    String before = page;
    if (!mode.equals("appearance")) studioPage = 0;
    if (current != null && (mode.equals("web") || mode.equals("home")))
      current.last = System.currentTimeMillis();
    if (mode.equals("home") && val("backdrop") == 3) {
      dark = true;
      bg = 0xff000000;
      fg = 0xfffafafa;
      muted = 0xffc2c6ce;
      card = 0xff26272b;
      selected = 0xff414750;
      nav = 0xff141519;
      systemBars();
    } else if (before.equals("home") && val("backdrop") == 3) palette();
    if (mode.equals("tabs")) prune();
    if (!quick
        && bar != null
        && bar.getVisibility() == View.GONE
        && Build.VERSION.SDK_INT >= 30
        && getWindow().getInsetsController() != null)
      getWindow().getInsetsController().show(WindowInsets.Type.systemBars());
    if (companion == current || !tabs.contains(companion) || !mode.equals("web")) companion = null;
    page = mode;
    if (!mode.equals("home")) editing = false;
    if (modal != null) modal.dismiss();
    for(Tab tab:tabs) if(tab.gecko!=null) tab.gecko.detach();
    budget.detachVisible();
    shell.removeAllViews();
    screens.host = new FrameLayout(this);
    grow(shell, screens.host);
    floatingAddress = null;
    stage = new FrameLayout(this);
    if (!mode.equals("home")) stage.setBackgroundColor(bg);
    screens.host.addView(stage, -1, -1);
    switch (mode) {
      case "menu":
        menuScreen();
        break;
      case "newsTeam":
        newsTeamPicker();
        break;
      case "teams":
        teamManager();
        break;
      case "barca":
        barca();
        break;
      case "updates":
        updates();
        break;
      case "home":
        home();
        break;
      case "web":
        browse();
        break;
      case "tabs":
        tabGrid();
        break;
      case "watch":
        entertainment();
        break;
      case "extras":
        extras();
        break;
      case "settings":
        settings();
        break;
      case "appearance":
        appearance();
        break;
      default:
        library(mode);
    }
    dock();
    positionFloatingControls();
    shell.requestApplyInsets();
    if ("web".equals(mode)) websiteColors(current);
    screens.enter(route);
    syncBack();
    launching = false;
    if (tabMotion.play()) { newMotion = false; pullDown = false; }
    else if (!redraw) animateScreen(before, mode);
    if (!quick) {
      backdrop();
      if (flag("boost", true)) budget.trim();
      if (!priv && current != null && !redraw && (mode.equals("home") || mode.equals("web") || mode.equals("tabs"))) scheduleSave();
    }
  }

  // The same recognizer owns the dock and cards. Child buttons keep ordinary taps.
  class SwipeArea extends LinearLayout {
    final Tab tab;
    float startX, startY;
    boolean tracking, dragging, leaving;
    boolean horizontal;
    int verticalSign;
    int slop = ViewConfiguration.get(Main.this).getScaledTouchSlop();
    VelocityTracker velocity;

    final boolean fromTop;

    SwipeArea(Tab target) {
      this(target, false);
    }

    SwipeArea(Tab target, boolean fromTop) {
      super(Main.this);
      this.fromTop = fromTop;
      tab = target;
      setOrientation(tab == null ? HORIZONTAL : VERTICAL);
      if (tab == null) setGravity(Gravity.CENTER_VERTICAL);
    }

    void reset() {
      tracking = false;
      dragging = horizontal = false;
      verticalSign = 0;
      if (velocity != null) {
        velocity.recycle();
        velocity = null;
      }
    }

    @Override
    protected void onDetachedFromWindow() {
      reset();
      super.onDetachedFromWindow();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
      int action = e.getActionMasked();
      if (leaving) return true;
      if (tab != null && val("tabLayout") == 2) return super.dispatchTouchEvent(e);
      boolean addressGesture = fromTop && "webSearch".equals(getTag());
      if (action == MotionEvent.ACTION_DOWN) {
        reset();
        if (tab == null
            && !fromTop
            && ("tabs".equals(page) || (!floating && e.getY() >= getHeight() - bottom)))
          return super.dispatchTouchEvent(e);
        if (fromTop) getParent().requestDisallowInterceptTouchEvent(true);
        animate().cancel();
        setTranslationX(0);
        setAlpha(1);
        setScaleX(1);
        setScaleY(1);
        startX = e.getRawX();
        startY = e.getRawY();
        tracking = true;
        velocity = VelocityTracker.obtain();
        velocity.addMovement(e);
        boolean handled = super.dispatchTouchEvent(e);
        return handled || tracking;
      }
      if (!tracking) return super.dispatchTouchEvent(e);
      float dx = e.getRawX() - startX, dy = e.getRawY() - startY;
      if (addressGesture && verticalSign == 0 && Math.abs(dy) > slop) verticalSign = dy < 0 ? -1 : 1;
      int sign = addressGesture ? verticalSign : fromTop ? 1 : -1;
      float along = tab == null ? sign * dy : Math.abs(dx);
      float cross = tab == null ? Math.abs(dx) : Math.abs(dy);
      velocity.addMovement(e);
      if (action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_CANCEL) {
        boolean hadDrag = dragging;
        reset();
        if (hadDrag) {
          springBack();
          return true;
        }
        return super.dispatchTouchEvent(e);
      }
      if (!dragging && action == MotionEvent.ACTION_MOVE) {
        if (cross > slop && cross > Math.abs(along)) {
          if (tab == null && (!fromTop || addressGesture) && cross > Math.abs(dy) * 1.25f) {
            horizontal = true;
          } else if (tab != null || fromTop && !addressGesture) {
            reset();
            return super.dispatchTouchEvent(e);
          }
        }
        if (horizontal || along > slop && along > cross * 1.2f) {
          dragging = true;
          getParent().requestDisallowInterceptTouchEvent(true);
          MotionEvent cancel = MotionEvent.obtain(e);
          cancel.setAction(MotionEvent.ACTION_CANCEL);
          super.dispatchTouchEvent(cancel);
          cancel.recycle();
          cancelLongPress();
        }
      }
      if (dragging && horizontal) {
        if (action == MotionEvent.ACTION_UP) {
          velocity.computeCurrentVelocity(1000);
          boolean accepted = Polish.swipe(dx, dy, velocity.getXVelocity(), getResources().getDisplayMetrics().density);
          reset();
          if (accepted && tabs.size() > 1) switchTab(dx > 0 ? -1 : 1);
        }
        return true;
      }
      if (dragging) {
        if (action == MotionEvent.ACTION_MOVE) {
          if (tab == null) {
            float f = Math.min(1, Math.max(0, along / dp(75)));
            View content = stage.getChildAt(0);
            content.setTranslationY(sign * dp(16) * f);
          } else {
            float f = Math.min(1, Math.abs(dx) / getWidth());
            setTranslationX(dx);
            setAlpha(1 - .65f * f);
            setScaleX(1 - .05f * f);
            setScaleY(1 - .05f * f);
          }
        }
        if (action == MotionEvent.ACTION_UP) {
          velocity.computeCurrentVelocity(1000);
          float speed =
              tab == null
                  ? sign * velocity.getYVelocity()
                  : velocity.getXVelocity() * Math.signum(dx);
          // Tabs should dismiss as soon as the gesture is intentional. A third of a
          // card made the swipe feel sluggish on narrow phones, while the lower
          // distance still leaves taps and short horizontal scrolls alone.
          boolean commit =
              along > (tab == null ? dp(42) : Math.min(dp(68), getWidth() * .23f))
                  || (speed > dp(tab == null ? 650 : 450) && along > dp(14));
          reset();
          if (!commit) springBack();
          else if (tab == null) {
            pullDown = sign > 0;
            stage.getChildAt(0).setTranslationY(0);
            show("tabs");
          } else dismiss(dx < 0 ? -1 : 1);
        }
        return true;
      }
      if (action == MotionEvent.ACTION_UP) reset();
      return super.dispatchTouchEvent(e);
    }

    void springBack() {
      View target = tab == null ? stage.getChildAt(0) : this;
      target
          .animate()
          .translationX(0)
          .translationY(0)
          .scaleX(1)
          .scaleY(1)
          .alpha(1)
          .setDuration(ms(215))
          .setInterpolator(
              new android.view.animation.OvershootInterpolator(flag("spring", true) ? .72f : 0))
          .start();
    }

    void dismiss(int dir) {
      if (leaving) return;
      leaving = true;
      animate()
          .translationX(dir * (getWidth() + dp(20)))
          .alpha(0)
          .scaleX(.91f)
          .scaleY(.91f)
          .setDuration(ms(108))
          .setInterpolator(new android.view.animation.DecelerateInterpolator())
          .withEndAction(
              () -> {
                if (isAttachedToWindow() && tabs.contains(tab)) {
                  ScrollView list = (ScrollView) stage.getChildAt(0);
                  int scroll = list.getScrollY();
                  int old = tabs.indexOf(tab);
                  close(tab);
                  if ("tabs".equals(page) && !tabs.isEmpty() && !isFinishing()) {
                    ScrollView updated = (ScrollView) stage.getChildAt(0);
                    updated.post(() -> updated.scrollTo(0, scroll));
                    for (int k = old; k < tabs.size(); k++) {
                      View next = updated.findViewWithTag(tabs.get(k));
                      if (next == null) continue;
                      next.setAlpha(.55f);
                      next.setScaleX(.95f);
                      next.setScaleY(.95f);
                      next.animate().alpha(1).scaleX(1).scaleY(1).setDuration(ms(135)).start();
                    }
                  }
                }
              })
          .start();
    }
  }

  boolean pullDown;

  void animateScreen(String before, String after) {
    if (!android.animation.ValueAnimator.areAnimatorsEnabled() || ms(100) == 0) {
      newMotion = false;
      pullDown = false;
      return;
    }
    if (newMotion && stage.getChildCount() > 0) {
      newMotion = false;
      View root = stage.getChildAt(0);
      root.setPivotX(getResources().getDisplayMetrics().widthPixels * startFraction);
      root.setPivotY(getResources().getDisplayMetrics().heightPixels);
      root.setScaleX(.97f);
      root.setScaleY(.97f);
      root.setAlpha(.8f);
      root.animate()
          .scaleX(1)
          .scaleY(1)
          .alpha(1)
          .setDuration(ms(220))
          .setInterpolator(new android.view.animation.PathInterpolator(.17f, 0, 0, 1))
          .start();
      return;
    }
    if (stage.getChildCount() == 0 || (before.equals(after)
        && !("appearance".equals(after) || "barca".equals(after) || "web".equals(after)))) return;
    View content = stage.getChildAt(0);
    boolean entering = "tabs".equals(after), returning = "tabs".equals(before);
    float scale = entering ? .985f : 1f;
    content.setAlpha(entering || returning ? .85f : .91f);
    content.setScaleX(scale);
    content.setScaleY(scale);
    content.setTranslationY(dp(entering ? (pullDown ? -12 : 12) : returning ? 8 : 5));
    pullDown = false;
    content
        .animate()
        .alpha(1)
        .scaleX(1)
        .scaleY(1)
        .translationY(0)
        .setInterpolator(new android.view.animation.PathInterpolator(.2f, 0, 0, 1))
        .setDuration(ms(entering ? 185 : 155))
        .start();
  }

  String profileName() {
    return priv ? "Incognito" : prefs.getString("profileName", "");
  }

  volatile Bitmap portrait;
  final ExecutorService photos = Executors.newSingleThreadExecutor();

  void choosePicture() {
    try {
      Intent pick =
          new Intent(Intent.ACTION_OPEN_DOCUMENT)
              .setType("image/*")
              .addCategory(Intent.CATEGORY_OPENABLE);
      startActivityForResult(pick, 53);
    } catch (ActivityNotFoundException e) {
      toast("No image picker installed");
    }
  }

  void loadPicture(Uri uri) {
    if (uri == null || priv || !"content".equals(uri.getScheme())) return;
    photos.execute(
        () -> {
          try {
            Bitmap picture =
                ImageDecoder.decodeBitmap(
                    ImageDecoder.createSource(getContentResolver(), uri),
                    (d, info, source) -> {
                      int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                      float scale =
                          Math.min(1f, Math.min(384f / Math.min(w, h), 2048f / Math.max(w, h)));
                      d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                      d.setTargetSize(
                          Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)));
                    });
            int size = Math.min(picture.getWidth(), picture.getHeight());
            Bitmap thumb =
                Bitmap.createBitmap(
                    picture,
                    (picture.getWidth() - size) / 2,
                    (picture.getHeight() - size) / 2,
                    size,
                    size);
            File tmp = local("avatar.tmp");
            try (FileOutputStream stream = new FileOutputStream(tmp)) {
              if (!thumb.compress(Bitmap.CompressFormat.PNG, 100, stream)) throw new IOException();
            }
            if (!tmp.renameTo(local("profile.png"))) throw new IOException();
            runOnUiThread(
                () -> {
                  if (!isDestroyed()) {
                    portrait = thumb;
                    show("home");
                  }
                });
          } catch (Exception ex) {
            android.util.Log.w("FluxAvatar", ex.getClass().getSimpleName());
            runOnUiThread(() -> toast("Couldn’t read that photo. Try another image."));
          }
        });
  }

  View avatar(int size) {
    FrameLayout circle = new FrameLayout(this);
    circle.setBackground(pill(selected, 64));
    if (!priv) {
      if (portrait == null) {
        File image = local("profile.png");
        if (image.exists()) portrait = BitmapFactory.decodeFile(image.getAbsolutePath());
      }
      if (portrait != null) {
        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
        icon.setImageBitmap(portrait);
        circle.setClipToOutline(true);
        circle.addView(icon, -1, -1);
        return circle;
      }
    }
    String name = profileName();
    if (name.isEmpty() || priv) {
      int side = dp(size * .63f);
      circle.addView(
          glyph(priv ? "incognito" : "filled_person", fg, 22),
          new FrameLayout.LayoutParams(side, side, Gravity.CENTER));
    } else {
      TextView initial =
          text(
              name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT),
              size / 2,
              true);
      initial.setGravity(Gravity.CENTER);
      circle.addView(initial, -1, -1);
    }
    return circle;
  }

  void profile() {
    LinearLayout p = box(false), row = box(true);
    put(row, avatar(54), 54, 54);
    gap(row, 14);
    String name = profileName();
    grow(row, line(name.isEmpty() ? "Local profile" : name, 21));
    p.addView(row);
    gap(p, 16);
    if (!priv) {
      action(p, "google", "Manage your Google Account", () -> go("https://myaccount.google.com/"));
      action(p, "person", "Browser profiles", this::profiles);
      action(p, "lock", "Encrypted sync", librarySync::open);
      action(p, "apps", "Flux tools", this::tools);
      action(
          p,
          "photo_camera",
          portrait == null ? "Choose profile photo" : "Change profile photo",
          this::choosePicture);
      if (portrait != null)
        action(
            p,
            "delete",
            "Remove profile photo",
            () -> {
              deleteFile(prefix() + "profile.png");
              portrait = null;
              show("home");
            });
      action(
          p,
          "edit",
          "Edit profile name",
          () -> {
            LinearLayout editor = box(false);
            EditText field = input("Your name", name);
            field.setFilters(new InputFilter[] {new InputFilter.LengthFilter(36)});
            editor.addView(field);
            gap(editor, 12);
            action(
                editor,
                "check",
                "Save",
                () -> {
                  prefs.edit().putString("profileName", field.getText().toString().trim()).apply();
                  accounts.publish();
                  show("home");
                });
            popup(editor);
            field.requestFocus();
          });
      action(p, "bookmark", "Saved", () -> show("saved"));
      action(p, "history", "History", () -> show("history"));
    }
    action(p, "settings", "Settings", () -> show("settings"));
    popup(p);
  }

  int previousSlot = -1;
  int lastTap = -1;

  int webSelection() {
    return current == null
        ? -1
        : current.destination.active(current.url, page.equals("web"), val("geminiTarget") == 1);
  }

  void openWebShortcut(int id, String url) {
    if (webSelection() == id) return;
    current.destination.start(url);
    go(url);
  }

  int selectedIcon, selectedPill, centerIcon, centerPill;

  void navigationColors() {
    selectedPill = selected;
    selectedIcon = dark ? 0xffcee2fb : 0xff23394f;
    centerPill = accent;
    centerIcon = on;
    if (Build.VERSION.SDK_INT >= 34 && flag("dynamic", true)) {
      selectedPill =
          getColor(
              dark
                  ? android.R.color.system_secondary_container_dark
                  : android.R.color.system_secondary_container_light);
      selectedIcon =
          getColor(
              dark
                  ? android.R.color.system_on_secondary_container_dark
                  : android.R.color.system_on_secondary_container_light);
    } else if (Build.VERSION.SDK_INT >= 31 && flag("dynamic", true)) {
      selectedIcon =
          getColor(dark ? android.R.color.system_accent2_100 : android.R.color.system_accent2_900);
    }
    if (!prefs.getString("ink", "").isEmpty()) {
      selectedPill = selected;
      selectedIcon =
          tint(Color.luminance(selected) < .18f ? Color.WHITE : Color.BLACK, accent, .24f);
    }
  }

  final Map<Integer, java.util.function.Consumer<Boolean>> webIndicators = new HashMap<>();
  int displayedWeb = -1;

  void syncWebIndicators() {
    int active = webSelection();
    if (displayedWeb == active) return;
    displayedWeb = active;
    for (Map.Entry<Integer, java.util.function.Consumer<Boolean>> entry : webIndicators.entrySet())
      entry.getValue().accept(entry.getKey() == active);
  }

  GradientDrawable searchSurface(int color, boolean square, int height) {
    GradientDrawable surface = new GradientDrawable();
    surface.setColor(color);
    surface.setCornerRadius(dp(square ? Math.round(height*.24f) : height/2f));
    return surface;
  }

  GradientDrawable addressSurface(int color, int height) {
    return searchSurface(color, val("navSearchShape") == 1, height);
  }

  void shapeChoice(LinearLayout p, String title, String key, boolean navigation) {
    boolean sizeChoice = key.equals("navSearchSize");
    gap(p,10);
    p.addView(text(title,17,true));
    gap(p,8);
    LinearLayout row = box(true);
    for (int i=0;i<2;i++) {
      int choice=i;
      boolean selectedNow=val(key)==choice;
      LinearLayout option=box(false);
      option.setGravity(Gravity.CENTER);
      option.setBackground(pill(selectedNow ? selected : card,20));
      pad(option,10,10);
      LinearLayout sample=box(true);
      sample.setGravity(Gravity.CENTER);
      int height = navigation && (sizeChoice ? i : val("navSearchSize"))==1 ? 32 : 38;
      sample.setBackground(searchSurface(accent,sizeChoice ? val("navSearchShape")==1 : i==1,height));
      put(sample,glyph("search",on,20),20,20);
      FrameLayout frame=new FrameLayout(this);
      frame.addView(sample,new FrameLayout.LayoutParams(navigation?dp(56):-1,dp(height),Gravity.CENTER));
      put(option,frame,-1,38);
      gap(option,7);
      String label=sizeChoice ? (i==0?"Standard":"Compact") : (i==0?"Rounded":"Squircle");
      TextView caption=text((selectedNow ? "✓  " : "")+label,14,true);
      caption.setGravity(Gravity.CENTER);
      option.addView(caption);
      option.setSelected(selectedNow);
      option.setContentDescription(title+" · "+label);
      tap(option,() -> {
        if (val(key)==choice) return;
        prefs.edit().putInt(key,choice).apply();
        show("appearance");
      });
      if(i==1) gap(row,8);
      grow(row,option);
    }
    p.addView(row);
    gap(p,14);
  }

  static final int FLOATING_GAP = 6;
  LinearLayout floatingAddress;

  void dock() {
    navigationColors();
    webIndicators.clear();
    displayedWeb = webSelection();
    bar = new SwipeArea(null);
    bar.setBaselineAligned(false);
    bar.setBackground(pill(tint(nav,selected,.1f), floating ? 30 : 0));
    bar.setPadding(dp(5), dp(9), dp(5), dp(3) + bottom);
    int previous = previousSlot;
    for (int pos = 0; pos < 5; pos++) {
      int i = navId(pos);
      boolean active =
          i == displayedWeb
              || i == 0 && page.equals("home")
              || i == 1 && (page.equals("saved") || page.equals("reading"))
              || i == 3 && page.equals("tabs")
              || i == 4 && page.equals("menu")
              || i == 15 && page.equals("watch")
              || i == 8 && page.equals("history")
              || i == 10 && page.equals("settings");
      LinearLayout slot = box(false);
      slot.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
      slot.setBaselineAligned(false);
      slot.setPadding(0, flag("labels", !floating) ? dp(2) : 0, 0, 0);
      FrameLayout tile = new FrameLayout(this);
      slot.setTag("navTouch");
      slot.setSelected(active);
      boolean center = pos == 2;
      boolean actionPill = i == 2 || i == 9;
      int shape = center || actionPill ? 0 : val("indicator");
      int height = actionPill ? (val("navSearchSize")==1 ? 32 : 38) : center ? 38 : 32;
      boolean marked = center || actionPill || active && shape != 3;
      View indicator = new View(this);
      indicator.setBackground(actionPill ? addressSurface(center ? centerPill : selectedPill,height)
          : pill(center ? centerPill : shape == 2 ? accent : selectedPill,center ? 13 : 26));
      indicator.setAlpha(marked ? 1f : 0f);
      tile.addView(
          indicator,
          new FrameLayout.LayoutParams(
              shape == 1 ? dp(32) : shape == 2 ? dp(24) : -1,
              shape == 2 ? dp(3) : dp(height),
              shape == 2 ? Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL : Gravity.CENTER));
      if (active) previousSlot = pos;
      boolean animateChoice = active && previous != pos && !center && marked;
      if (lastTap == pos) lastTap = -1;
      ImageView img =
          glyph(
              (active && iconId("filled_" + symbols[i]) != 0 ? "filled_" : "") + symbols[i],
              center ? centerIcon : actionPill ? selectedIcon : active ? (shape < 2 ? selectedIcon : accent) : muted,
              26);
      tile.addView(img, new FrameLayout.LayoutParams(dp(27), dp(27), Gravity.CENTER));
      int activeTint = center ? centerIcon : shape < 2 ? selectedIcon : accent;
      int restingTint = center ? centerIcon : actionPill ? selectedIcon : muted;
      if (animateChoice)
        BrowserMotion.indicator(this,indicator,img,symbols[i],true,restingTint,activeTint);
      if (i == WebDestination.AI || i == WebDestination.GEMINI) {
        webIndicators.put(
            i,
            chosen -> {
              slot.setSelected(chosen);
              if (center) return;
              img.setColorFilter(chosen ? (shape < 2 ? selectedIcon : accent) : muted);
              indicator.animate().cancel();
              if (chosen && shape != 3)
                BrowserMotion.indicator(this,indicator,img,symbols[i],true,restingTint,activeTint);
              else {
                indicator.animate().setUpdateListener(null);
                indicator.setAlpha(0f);
                img.setImageResource(iconId(symbols[i]));
              }
            });
      }
      if (i == 3 && val("badge") != 2) {
        TextView count = text("" + tabs.size(), 10, true);
        count.setTextColor(center ? centerPill : on);
        count.setBackground(pill(center ? centerIcon : accent, 10));
        count.setGravity(Gravity.CENTER);
        tile.addView(
            count,
            new FrameLayout.LayoutParams(
                dp(18), dp(16), val("badge") == 1 ? Gravity.CENTER : Gravity.TOP | Gravity.END));
      }
      put(
          slot,
          tile,
          Math.max(
              36,
              Math.min(
                  56,
                  (getResources().getConfiguration().screenWidthDp
                              - (floating ? new int[] {42, 20, 78}[val("width")] : 10))
                          / 5
                      - 3)),
          38);

      if (flag("labels", !floating)) {
        TextView l = text(labels[i], 12, true);
        l.setTag("navLabel" + i);
        l.setAutoSizeTextTypeUniformWithConfiguration(
            9, 12, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        l.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        l.setPadding(0, 0, 0, 0);
        l.setMinHeight(0);
        l.setSingleLine();
        l.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        l.setPadding(0, dp(3), 0, 0);
        l.setIncludeFontPadding(false);
        put(slot, l, -1, 20);
      }
      slot.setMinimumHeight(dp(flag("labels", !floating) ? 56 : 48));
      if (!flag("labels", !floating)) slot.setGravity(Gravity.CENTER);
      slot.setContentDescription(labels[i]);
      float from = (pos + .5f) / 5;
      tap(
          slot,
          () -> {
            if (i == webSelection()) return;
            lastTap = Math.round(from * 5 - .5f);
            if (!marked && shape != 3 && i!=0 && i!=1 && i!=3 && i!=4 && i!=8 && i!=10 && i!=15)
              BrowserMotion.indicator(this,indicator,img,symbols[i],false,restingTint,activeTint);
            if (i == 2) {
              newMotion = true;
              startFraction = from;
            }
            command(i);
            lastTap = -1;
          });
      slot.setForeground(null);
      if (i == 3)
        slot.setOnLongClickListener(
            v -> {
              reopen(0);
              return true;
            });
      if (i == 2)
        slot.setOnLongClickListener(
            v -> {
              privateMode();
              return true;
            });
      grow(bar, slot);
    }
    if (floating) {
      FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
      int edge =
          dp(
              Math.max(
                  0,
                  Math.min(
                      new int[] {16, 5, 34}[val("width")],
                      (getResources().getConfiguration().screenWidthDp - 258) / 2)));
      lp.setMargins(edge, 0, edge, dp(FLOATING_GAP));
      bar.setPadding(dp(5), dp(4), dp(5), dp(4));
      bar.setElevation(dp(5));
      bar.setClipToOutline(true);
      stage.addView(bar, lp);
      if (floatingAddress != null) {
        LinearLayout overlay = floatingAddress;
        bar.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
          FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) overlay.getLayoutParams();
          int clearance = b - t + dp(FLOATING_GAP + 6);
          if (params.bottomMargin != clearance) {
            params.bottomMargin = clearance;
            overlay.setLayoutParams(params);
          }
        });
      }
    } else {
      int railWidth = wide() ? Math.min(680,getResources().getConfiguration().screenWidthDp) : -1;
      LinearLayout.LayoutParams dockParams = new LinearLayout.LayoutParams(railWidth<0?-1:dp(railWidth),-2);
      dockParams.gravity=Gravity.CENTER_HORIZONTAL;
      if (wide()) bar.setBackground(pill(nav,30));
      shell.addView(bar,dockParams);
    }
  }

  final String[][] defaults = {
    {"GitHub", "https://github.com/", "github"},
    {"Skidrow", "https://www.skidrowreloaded.com/", "sports_esports"},
    {"A2ZAPK", "https://a2zapk.dev/", "android"},
    {"DODI", "https://dodi-repacks.site/", "package_2"},
    {"GSMArena", "https://gsmarena.com/", "phone_android"},
    {"Remote", "https://remotedesktop.google.com/access/", "desktop_windows"},
    {"DXOMARK", "https://www.dxomark.com/smartphones/", "camera"},
    {"Enhance", "https://letsenhance.io/", "auto_awesome"},
    {"APKMirror", "https://apkmirror.com/", "apk_install"}
  };

  void initializePins() {
    if (priv || flag("customPins04", false)) return;
    JSONArray pins = new JSONArray();
    for (String[] row : defaults) pins.put(new JSONArray().put(row[0]).put(row[1]));
    prefs.edit().putString("pins", pins.toString()).putBoolean("customPins04", true).apply();
  }

  String site(String url) {
    return host(url).toLowerCase(Locale.ROOT);
  }

  boolean fixedSite(String domain) {
    JSONArray a = list("pins");
    for (int i = 0; i < a.length(); i++)
      if (site(a.optJSONArray(i).optString(1)).equals(domain)) return true;
    return false;
  }

  void removeVisits(String url) {
    JSONArray a = list("freq");
    String d = site(url);
    for (int i = a.length() - 1; i >= 0; i--)
      if (d.equals(site(a.optJSONArray(i).optString(1)))) a.remove(i);
    store("freq", a);
  }

  // Only the origin is needed for a suggested shortcut. Never store its path or search.
  void visited(String url) {
    if (priv || !flag("frequent", true) || !web(url)) return;
    String d = site(url);
    Uri parsed = Uri.parse(url);
    if (d.isEmpty() || fixedSite(d) || parsed.getUserInfo() != null) return;
    String root =
        parsed.buildUpon().clearQuery().fragment(null).encodedPath("/").build().toString();
    String name = d.split("[.]")[0];
    if (name.length() == 0) return;
    name = name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
    for (String[] item : defaults)
      if (d.equals(site(item[1]))) {
        root = item[1];
        name = item[0];
      }
    JSONArray a = list("freq");
    int count = 1;
    for (int i = 0; i < a.length(); i++) {
      JSONArray e = a.optJSONArray(i);
      if (site(e.optString(1)).equals(d)) {
        count += e.optInt(2);
        a.remove(i);
        break;
      }
    }
    JSONArray next = new JSONArray().put(new JSONArray().put(name).put(root).put(count));
    for (int i = 0; i < a.length() && i < 99; i++) next.put(a.opt(i));
    store("freq", next);
  }

  JSONArray visiblePins() {
    JSONArray a = list("pins");
    if (!flag("frequent", true)) return a;
    List<JSONArray> suggestions = new ArrayList<>();
    JSONArray f = list("freq");
    for (int i = 0; i < f.length(); i++) {
      JSONArray row = f.optJSONArray(i);
      if (row.optInt(2) >= 3 && !fixedSite(site(row.optString(1)))) suggestions.add(row);
    }
    suggestions.sort((l, r) -> Integer.compare(r.optInt(2), l.optInt(2)));
    for (int i = 0; i < Math.min(5, suggestions.size()); i++) a.put(suggestions.get(i));
    return a;
  }

  void frequentOptions(JSONArray a) {
    String name = a.optString(0), url = a.optString(1);
    choose(
        host(url),
        new String[] {"Keep pinned", "Remove from frequent sites"},
        i -> {
          if (i == 0) remember("pins", name, url);
          removeVisits(url);
          show("home");
        });
  }

  void shortcut(FrameLayout tile, String name, String url) {
    File custom = pinFile(url);
    if (custom.exists()) {
      String key = "pin:" + custom.getPath() + ":" + custom.lastModified();
      Bitmap b = images.get(key);
      ImageView pic = new ImageView(this);
      pad(pic, 6, 6);
      tile.addView(pic, -1, -1);
      if (b != null) pic.setImageBitmap(b);
      else
        photos.execute(
            () -> {
              Bitmap decoded = BitmapFactory.decodeFile(custom.getPath());
              if (decoded != null) {
                images.put(key, decoded);
                runOnUiThread(() -> pic.setImageBitmap(decoded));
              }
            });
      return;
    }
    String key = site(url);
    int index = -1;
    for (int i = 0; i < defaults.length; i++)
      if (site(defaults[i][1]).equals(key)) {
        index = i;
        break;
      }
    int[] colors = {
      fg,
      0xff6d9cff,
      0xff56bd83,
      0xffef985f,
      0xffe65d72,
      0xff6f9bef,
      0xffd0a641,
      0xffb283ff,
      0xffff9153
    };
    boolean theme = flag("themed", true);
    if (!theme && !priv) {
      File f = local("site-" + key.hashCode() + ".png");
      if (f.exists()) {
        ImageView icon = new ImageView(this);
        tile.addView(icon, new FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER));
        photos.execute(
            () -> {
              Bitmap b = BitmapFactory.decodeFile(f.getPath());
              if (b != null) icon.post(() -> icon.setImageBitmap(b));
            });
        return;
      }
    }
    if (index < 0) {
      TextView initial =
          text(
              name.isEmpty()
                  ? "•"
                  : name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT),
              22,
              true);
      initial.setGravity(Gravity.CENTER);
      initial.setTextColor(muted);
      tile.addView(initial, -1, -1);
      return;
    }
    ImageView im = new ImageView(this);
    im.setImageResource(index == 0 ? R.drawable.pin_github : iconId(defaults[index][2]));
    im.setColorFilter(theme ? muted : colors[index]);
    tile.addView(
        im,
        new FrameLayout.LayoutParams(
            dp(index == 0 ? 29 : 32), dp(index == 0 ? 29 : 32), Gravity.CENTER));
  }

  static final String AI_URL =
      "https://www.google.com/search?q=&sourceid=chrome-mobile&ie=UTF-8&udm=50&aep=43&cud=0&source=chrome.crn.obic";

  class ProfileRing extends View {
    Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    final int spinPeriod = num("period", 18) * 1000;
    final boolean spin = flag("spin", true) && ms(100) > 0 && val("ring") != 2;

    ProfileRing() {
      super(Main.this);
      ink.setStyle(Paint.Style.STROKE);
    }

    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
      int base = dark ? 0xff078aff : 0xff0066da, light = dark ? 0xffa7adff : 0xff8173dc;
      if (val("ring") == 0 && Build.VERSION.SDK_INT >= 31 && flag("dynamic", true)) {
        base =
            getColor(
                dark ? android.R.color.system_accent1_300 : android.R.color.system_accent1_600);
        light =
            getColor(
                dark ? android.R.color.system_accent3_100 : android.R.color.system_accent3_400);
        light = tint(light, fg, .18f);
      }
      if (val("ring") == 2) base = light = accent;
      else if (val("ring") == 0 && !prefs.getString("ink", "").isEmpty()) {
        base = accent;
        light = tint(base, fg, .6f);
      }
      ink.setStrokeWidth(w * num("stroke", 6) / 154f);
      ink.setShader(
          new SweepGradient(
              w / 2f,
              h / 2f,
              val("gradient") == 0
                  ? new int[] {base, base, light, light, base, base}
                  : new int[] {light, base, light, base, light, light},
              val("gradient") == 0 ? new float[] {0, .666f, .743f, .92f, .992f, 1} : null));
    }

    protected void onDraw(Canvas c) {
      if (spin && android.animation.ValueAnimator.areAnimatorsEnabled()) {
        c.rotate(
            (SystemClock.uptimeMillis() % spinPeriod) * 360f / spinPeriod,
            getWidth() / 2f,
            getHeight() / 2f);
        postInvalidateOnAnimation();
      }
      c.drawCircle(getWidth() / 2f, getHeight() / 2f, (getWidth() - ink.getStrokeWidth()) / 2, ink);
    }
  }

  final BrowserMotion.Badges shortcutBadges = new BrowserMotion.Badges();

  @Override protected void onRestart() {
    super.onRestart();
    shortcutBadges.shuffle();
  }

  void shortcut(LinearLayout parent, String icon, String label, boolean primary, Runnable job) {
    LinearLayout b = box(true);
    b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    b.setPaddingRelative(dp(7), 0, dp(9), 0);
    b.setMinimumHeight(dp(num("actionH", 50)));
    b.setBackground(pill(primary ? selected : card, 24));
    ImageView mark = glyph(icon, primary ? on : fg, 20);
    shortcutBadges.bind(this, mark, label, primary ? accent : selected);
    pad(mark, 8, 8);
    put(b, mark, 36, 36);
    gap(b, 8);
    TextView name = line(label, 14);
    name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    grow(b, name);
    b.setTag(label);
    tap(b, job);
    BrowserMotion.press(this,b,mark);
    grow(parent, b);
  }

  void home() {
    LinearLayout p = screen(), h = box(true);
    ImageView logo = new Waves();
    if (!priv) {
      p.setOnLongClickListener(
          v -> {
            editHome();
            return true;
          });
      h.setOnLongClickListener(
          v -> {
            editHome();
            return true;
          });
      if (editing) {
        LinearLayout row = box(true);
        grow(row, text("Edit home", 21, true));
        btn(row, "check", "Done", this::editHome);
        p.addView(row);
        slider(p, "Section spacing", "sectionGap", 0, 36, 4, " dp");
      }
    }

    if (val("logo") != 2) put(h, logo, 48, 48);
    grow(h, word(priv ? "flux   •   Private" : val("logo") == 0 ? "flux" : "", 28));
    FrameLayout profileButton = new FrameLayout(this);
    profileButton.addView(avatar(37), new FrameLayout.LayoutParams(dp(37), dp(37), Gravity.CENTER));
    if (!priv && val("ring") != 3) profileButton.addView(new ProfileRing(), -1, -1);
    profileButton.setContentDescription("Profile");
    tap(profileButton, this::profile);
    if (!priv && (val("reach") != 0 || topWeather())) {
      LinearLayout top = box(true);
      if (topWeather() && val("weatherPosition") == 2) {
        addWeather(top);
        gap(top, 8);
      }
      ImageView pulseButton = button("pulse", "Flux Pulse", this::pulse);
      pulseButton.setBackground(pill(card, 30));
      pad(pulseButton, 11, 11);
      put(top, pulseButton, 44, 44);
      grow(top, new Space(this));
      if (topWeather() && val("weatherPosition") == 1) {
        addWeather(top);
        gap(top, 9);
      }
      put(top, profileButton, 44, 44);
      p.addView(top);
      if (val("reach") == 0) {
        if (val("logo") != 2) p.addView(h);
      } else {
        int space =
            Math.max(
                0,
                getResources().getConfiguration().screenHeightDp
                        * (val("reach") == 1
                            ? 20
                            : val("reach") == 2 ? 27 : val("reach") == 3 ? 15 : num("offset", 20))
                        / 100
                    - 96);

        gap(p, space);
        h.removeAllViews();
        h.setGravity(Gravity.CENTER);
        h.setTag("centerLogo");
        if (val("logo") != 2) put(h, logo, 64, 64);
        if (val("logo") == 0) h.addView(word("flux", 35));
        put(p, h, -1, val("logo") == 2 ? 1 : 67);
      }
    } else {
      put(h, profileButton, 44, 44);
      p.addView(h);
    }
    gap(p, 10);
    homeTime(p);
    SwipeArea q = new SwipeArea(null, true);
    q.setTag("homeSearch");
    boolean expressive = val("searchStyle")==0;
    boolean squareHome = val("homeSearchShape")==1;
    q.setBackground(searchSurface(expressive ? tint(selected,card,.50f) : card,squareHome,searchHeight()));
    q.setClipToOutline(true);
    if (expressive) {
      q.setElevation(dp(1));
      q.setClipToOutline(true);
    }
    q.getBackground().setAlpha(num("searchOpacity", 100) * 255 / 100);
    gap(q, expressive ? 10 : 18);
    if (expressive && !priv) {
      ImageView spark = button("auto_awesome","Flux Assist",assistant::open);
      spark.setColorFilter(on);
      spark.setBackground(searchSurface(accent,squareHome,40));
      pad(spark,9,9);
      put(q,spark,40,40);
    } else put(
        q,
        glyph(
            flag("googleMark", false) ? "google" : "search",
            flag("googleMark", false) ? accent : fg,
            26),
        26,
        26);
    gap(q, 13);
    TextView hint = line("Search the web", expressive ? 17 : 18);
    hint.setTextColor(fg);
    grow(q, hint);
    if (!priv && flag("scanButton", true))
      put(
          q,
          button(
              val("scanner") == 1 ? "manage_search" : "qr_code_scanner",
              "Scan or use Lens",
              this::scan),
          43,
          44);
    ImageView mic = button("mic", "Voice search", this::voice);
    if (val("searchStyle") == 0) mic.setBackground(searchSurface(accent,squareHome,46));
    mic.setColorFilter(val("searchStyle") == 0 ? on : fg);
    pad(mic, 11, 11);
    if (flag("voiceButton", true)) put(q, mic, 46, 46);
    gap(q, 9);
    tap(q, () -> search(""));
    if (flag("lower", false) && val("reach") == 0) {
      FrameLayout.LayoutParams lp =
          new FrameLayout.LayoutParams(-1, dp(searchHeight()), Gravity.BOTTOM);
      lp.setMargins(dp(16), 0, dp(16), dp(floating ? 90 : 10) + (floating ? bottom : 0));
      stage.addView(q, lp);
      q.setElevation(dp(4));
      p.setPadding(dp(16), dp(12), dp(16), dp(floating ? 180 : 96));
    } else put(p, q, -1, searchHeight());
    ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) q.getLayoutParams();
    int margin =
        getResources().getDisplayMetrics().widthPixels * (100 - num("searchWidth", 100)) / 200;
    margins.leftMargin += margin;
    margins.rightMargin += margin;
    if (launching || newMotion) {
      q.setTranslationY(dp(10));
      q.animate().translationY(0).setDuration(ms(launching ? 380 : 220)).start();
    }
    gap(p, 10);
    if (priv) {
      p.addView(
          text(
              "Private tabs use separate site data. Close all private tabs to clear it. Downloads"
                  + " and saved items remain.",
              15,
              false));
      return;
    }
    if (flag("pulseHome", false))
      item(p, "pulse", "Flux Pulse", "Weather, free games and top stories", this::pulse);
    for (int section : order("sections", editNames.length)) {
      if (editing) blockEditor(p, section);
      if (section >= 4) {
        if (flag("widget" + section, false)) {
          homeWidget(p, section);
          gap(p, num("sectionGap", 4));
        }
        continue;
      }
      if (section == 0) {
        LinearLayout actions = null;
        int count = 0;
        for (int index : order("shortcutPillOrder", homePillIds.length)) {
          int id = homePillIds[index];
          if (id == MATCH_SHORTCUT ? flag("matchPill", false) : flag("pill" + id, id == 5 || id == 6)) {
            if (count % 2 == 0) {
              actions = box(true);
              p.addView(actions);
              gap(p, 8);
            } else gap(actions, 10);
            if (id == MATCH_SHORTCUT) matchShortcut(actions);
            else shortcut(actions, symbols[id], labels[id], id == 5, () -> command(id));
            count++;
          }
        }
      }
      if (section == 1) pinBlock(p);
      if (section == 2) discoverBlock(p);
      boolean standaloneMatch = flag("matchCard", false) && !flag("matchBesidePins", true);
      if (section == 3 && standaloneMatch) {
        LinearLayout widget = box(false);
        p.addView(widget);
        watch(widget, primaryClub(), 0);
      }
      if (section != 3 || standaloneMatch) gap(p, num("sectionGap", 4));
    }
  }

  void homeWidget(LinearLayout parent, int section) {
    LinearLayout panel = box(false), head = box(true);
    panel.setBackground(pill(card, 24));
    pad(panel, 14, 10);
    grow(head, text(editNames[section], 18, true));
    String route = section == 4 ? "tabs" : section == 5 ? "saved" : "reading";
    btn(head, "arrow_forward", "Show all", () -> show(route));
    panel.addView(head);
    if (section == 4) {
      List<Tab> recent = new ArrayList<>();
      for (Tab tab : tabs) if (!tab.temporary && web(tab.url)) recent.add(tab);
      recent.sort((a,b) -> Long.compare(b.last, a.last));
      for (Tab tab : recent.subList(0, Math.min(recent.size(), 3)))
        widgetLink(panel, tab.label(), tab.url, () -> {
          if (!tabs.contains(tab)) { show("tabs"); return; }
          current = tab;
          current.atHome = false;
          resumePage();
        });
    } else {
      JSONArray entries = list(route);
      for (int j = 0; j < Math.min(entries.length(), 3); j++) {
        JSONArray row = entries.optJSONArray(j);
        if (row == null || !web(row.optString(1))) continue;
        widgetLink(panel, row.optString(0), row.optString(1), () -> openLink(row.optString(1)));
      }
    }
    if (panel.getChildCount() == 1) {
      TextView empty = text(section == 4 ? "No open pages yet" : "Nothing saved yet", 14, false);
      empty.setTextColor(muted);
      panel.addView(empty);
    }
    parent.addView(panel);
  }

  void widgetLink(LinearLayout panel, String title, String url, Runnable job) {
    LinearLayout row = box(true), words = box(false);
    row.setMinimumHeight(dp(54));
    put(row, glyph("public", accent, 22), 24, 24);
    gap(row, 12);
    words.addView(line(title, 15));
    TextView origin = line(host(url), 12);
    origin.setTextColor(muted);
    words.addView(origin);
    grow(row, words);
    tap(row, job);
    panel.addView(row);
  }


  void pinBlock(LinearLayout p) {
    if (flag("matchBesidePins", true)) {
      LinearLayout selector = box(true), pane = box(false);
      selector.setBackground(pill(nav, 28));
      pad(selector, 4, 4);
      TextView pins = text("Pinned", 14, true), games = text("Matches", 14, true);
      for (TextView label : new TextView[] {pins, games}) {
        label.setGravity(Gravity.CENTER);
        label.setMinHeight(dp(40));
        pad(label, 8, 8);
        if(label==games)gap(selector,4);
        grow(selector, label);
      }
      put(p, selector, -1, -2);
      gap(p, 14);
      put(p, pane, -1, -2);
      class PaneSwitch {
        void select(boolean matches, boolean animate) {
          if (animate && games.isSelected() == matches) return;
          if (animate) prefs.edit().putBoolean("pinMatchPane", matches).apply();
          for (TextView label : new TextView[] {pins, games}) {
            boolean chosen = (label == games) == matches;
            label.setSelected(chosen);
            label.setTextColor(chosen ? on : fg);
            label.setBackground(BrowserMotion.segment(Main.this,label==pins,chosen));
          }
          scoreViews.remove(pane);
          if (scoreViews.isEmpty()) {
            shell.removeCallbacks(scoreTick);
            watched = null;
          }
          pane.removeAllViews();
          pane.setTag(matches ? "matchRail" : "pinGrid");
          pane.setBackground(null);
          pane.setPadding(0, 0, 0, 0);
          if (matches) watch(pane, primaryClub(), 3);
          else renderPins(pane);
          if (animate) BrowserMotion.reveal(Main.this,pane);
        }
      }
      PaneSwitch control = new PaneSwitch();
      tap(pins, () -> control.select(false, true));
      tap(games, () -> control.select(true, true));
      pins.setOnLongClickListener(v -> { editPins(); return true; });
      games.setOnLongClickListener(v -> { manageTeams(); return true; });
      control.select(flag("pinMatchPane", false), false);
    } else {
      if (flag("pinHeading", true)) {
        TextView heading = text("Pinned", 21, true);
        heading.setOnLongClickListener(v -> { editPins(); return true; });
        p.addView(heading);
        gap(p, 12);
      }
      LinearLayout grid = box(false);
      grid.setTag("pinGrid");
      p.addView(grid);
      renderPins(grid);
    }
    gap(p, flag("latestHeading", true) ? 8 : 4);
  }

  class DiscoverStories extends LinearLayout {
    final LinearLayout latest = box(false);

    DiscoverStories() {
      super(Main.this);
      setOrientation(VERTICAL);
      latest.setTag("latestSection");
    }

    void updateLatest(List<String[]> items) {
      if (!flag("headlines", true)) return;
      latest.removeAllViews();
      if (items.size() > 2)
        briefing(latest, items, "Latest headlines", flag("latestHeading", true));
    }
  }

  void discoverBlock(LinearLayout p) {
    LinearLayout h = box(true);
    boolean enabled = flag("feed", true);
    TextView title = text("Discover", 22, true);
    h.addView(title);
    btn(h, enabled ? "expand_more" : "expand_less", "Toggle feed", () -> toggle("feed", true));
    title.setSingleLine();
    title.setAutoSizeTextTypeUniformWithConfiguration(12, 22, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
    h.removeView(title);
    h.addView(title, 0, new LinearLayout.LayoutParams(0, -2, 1f));
    DiscoverStories stories = new DiscoverStories();
    if (enabled && flag("headlines", true)) {
      p.addView(stories.latest);
      if (!activeExtra().isEmpty() || footballFeed() || currentTopic() != 0) {
        List<List<String[]>> parts = new ArrayList<>();
        for (int id : sourceIds(0)) parts.add(cached(id));
        List<String[]> mixed = News.mix(parts);
        filterHidden(mixed);
        stories.updateLatest(mixed);
      }
    }
    if (enabled) btn(h, "refresh", "Refresh stories", () -> feed(stories, true));
    btn(h, "add", "Add a team or keyword", this::managePills);
    btn(h, "sports_esports", "Free games", this::freeGames);
    btn(h, "tune", "Reorder news pills and customize For you", this::topics);
    p.addView(h);
    if (enabled) topicBar(p, stories);
    stories.setTag("stories");
    p.addView(stories);
    if (enabled) feed(stories, false);
  }

  void toggle(String k, boolean def) {
    prefs.edit().putBoolean(k, !flag(k, def)).apply();
    palette();
    show(page);
  }

  void renderPins(LinearLayout p) {
    p.removeAllViews();
    boolean grouped = flag("pinContainer", false);
    if (grouped) {
      p.setBackground(pill(tint(bg, accent, dark ? .105f : .085f), 28));
      p.setPadding(dp(8), dp(12), dp(8), dp(6));
      p.setClipToPadding(true);
    } else {
      p.setBackground(null);
      p.setPadding(0, 0, 0, 0);
    }
    JSONArray pins = visiblePins();
    HomePins layoutPins = new HomePins(this, pins, list("pins").length());
    LinearLayout row = null;
    int layout = val("pinLayout"),
        size = num("customSize", pinSize()),
        width =
            layout == 2
                ? Math.max(
                    size + 12, (getResources().getConfiguration().screenWidthDp - 32) * 10 / 35)
                : size + 20,
        cols = size > 52 ? 4 : 5;
    if (grouped && layout == 0) {
      int available =
          getResources().getConfiguration().screenWidthDp
              - 48
              - (page.equals("appearance") ? 24 : 0);
      cols = Math.min(cols, Math.max(1, available / (size + 6)));
    }
    if (layout != 0) {
      Rail rail = new Rail(width, layout == 2);
      p.addView(rail);
      row = rail.content;
    }
    for (int i = 0; i < layoutPins.groups.size() + (flag("addPin", true) ? 1 : 0); i++) {
      if (layout == 0 && i % cols == 0) {
        row = box(true);
        p.addView(row);
      }
      String label = i < layoutPins.groups.size() ? layoutPins.name(i) : null;
      LinearLayout slot = box(false);
      slot.setGravity(Gravity.CENTER);
      FrameLayout tile = new FrameLayout(this);
      tile.setBackground(pinShape());
      if (label != null) {
        layoutPins.bind(i, slot, tile);
      } else {
        ImageView plus = glyph("add", accent, 26);
        tile.addView(plus, new FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER));
        GradientDrawable dotted = pill(0, 19);
        dotted.setStroke(dp(1), muted, dp(4), dp(4));
        tile.setBackground(dotted);
        tap(slot, () -> pin("", ""));
      }
      put(slot, tile, size, size);
      slot.setContentDescription(label == null ? "Add" : label);
      if (flag("pinNames", true)) {

        gap(slot, 5);
        TextView l = line(label == null ? "Add" : label, 12);
        l.setAutoSizeTextTypeUniformWithConfiguration(
            9, 12, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        l.setGravity(Gravity.CENTER);
        put(slot, l, -1, 20);
      }
      gap(slot, 6);
      if (layout == 0) grow(row, slot);
      else put(row, slot, width, -2);
    }
    while (layout == 0 && row != null && row.getChildCount() < cols) grow(row, new Space(this));
  }

  void editPins() {
    LinearLayout p = box(false), head = box(true);
    grow(head, text("Edit shortcuts", 21, true));
    btn(
        head,
        "add",
        "Add website",
        () -> {
          modal.dismiss();
          pin("", "");
        });
    btn(
        head,
        "check",
        "Done",
        () -> {
          modal.dismiss();
          show("home");
        });
    p.addView(head);
    gap(p, 7);
    p.addView(
        text("Hold and drag a row, or use the arrows. Changes save automatically.", 14, false));
    gap(p, 14);
    LinearLayout rows = box(false);
    p.addView(rows);
    pinRows(rows);
    popup(p);
  }

  void movePin(LinearLayout rows, int from, int to) {
    JSONArray a = list("pins");
    if (from == to || from < 0 || to < 0 || from >= a.length() || to >= a.length()) return;
    Object entry = a.remove(from);
    JSONArray updated = new JSONArray();
    for (int j = 0; j <= a.length(); j++) {
      if (j == to) updated.put(entry);
      if (j < a.length()) updated.put(a.opt(j));
    }
    store("pins", updated);
    View row = rows.getChildAt(from);
    rows.removeViewAt(from);
    rows.addView(row, to);
    int d = from < to ? 1 : -1;
    for (int j = from; j != to; j += d) {
      View shifted = rows.getChildAt(j);
      shifted.setTranslationY(d * dp(59));
      shifted.animate().translationY(0).setDuration(ms(160)).start();
    }
    row.setAlpha(.5f);
    row.animate().alpha(1f).setDuration(ms(145)).start();
    if (page.equals("home")) {
      LinearLayout grid = stage.findViewWithTag("pinGrid");
      if (grid != null) renderPins(grid);
    }
  }

  void pinRows(LinearLayout rows) {
    JSONArray a = list("pins");
    for (int i = 0; i < a.length(); i++) {
      JSONArray entry = a.optJSONArray(i);
      String name = entry.optString(0);
      LinearLayout row = box(true);
      row.setBackground(pill(card, 15));
      FrameLayout mark = new FrameLayout(this);
      shortcut(mark, name, entry.optString(1));
      put(row, mark, 48, 48);
      grow(row, line(entry.optString(3).isEmpty() ? name : entry.optString(3) + "  /  " + name, 15));
      btn(
          row,
          "arrow_upward",
          "Move " + name + " up",
          () -> {
            int pos = rows.indexOfChild(row);
            movePin(rows, pos, pos - 1);
          });
      btn(
          row,
          "arrow_downward",
          "Move " + name + " down",
          () -> {
            int pos = rows.indexOfChild(row);
            movePin(rows, pos, pos + 1);
          });
      btn(row, "more_vert", "Options for " + name, () -> pinOptions(rows.indexOfChild(row)));
      row.setOnLongClickListener(
          v ->
              v.startDragAndDrop(
                  ClipData.newPlainText("Flux shortcut", "pin"),
                  new View.DragShadowBuilder(v),
                  v,
                  0));
      row.setOnDragListener(
          (view, e) -> {
            if (!(e.getLocalState() instanceof View)
                || ((View) e.getLocalState()).getParent() != rows) return false;
            if (e.getAction() == DragEvent.ACTION_DRAG_ENTERED)
              row.setBackground(pill(selected, 15));
            if (e.getAction() == DragEvent.ACTION_DRAG_EXITED
                || e.getAction() == DragEvent.ACTION_DRAG_ENDED
                || e.getAction() == DragEvent.ACTION_DROP) row.setBackground(pill(card, 15));
            if (e.getAction() == DragEvent.ACTION_DROP)
              movePin(rows, rows.indexOfChild((View) e.getLocalState()), rows.indexOfChild(row));
            return true;
          });
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(56));
      lp.bottomMargin = dp(3);
      rows.addView(row, lp);
    }
  }

  void pinOptions(int k) {
    JSONArray a = list("pins"), b = a.optJSONArray(k);
    choose(
        b.optString(0),
        new String[] {
          "Move to front", "Rename", "Unpin", "Photo icon", "Installed icon pack", "Reset icon", "Arrange and group on Home"
        },
        i -> {
          if (i == 6) {
            editing = true;
            show("home");
            toast("Drag one shortcut onto another");
            return;
          }
          if (i >= 3) {
            pendingIcon = pinFile(b.optString(1));
            if (i == 3) pick(98);
            else if (i == 4) packs();
            else {
              pendingIcon.delete();
              show("home");
            }
            return;
          }
          if (i == 0) remember("pins", b.optString(0), b.optString(1));
          else if (i == 1) {
            pin(b.optString(0), b.optString(1));
            return;
          } else {
            removeVisits(b.optString(1));
            a.remove(k);
            store("pins", a);
          }
          show("home");
        });
  }

  EditText input(String hint, String value) {
    EditText e = new EditText(this);
    e.setHint(hint);
    e.setHintTextColor(muted);
    e.setTextColor(fg);
    e.setSingleLine();
    e.setText(value);
    e.setBackground(pill(card, 22));
    pad(e, 14, 13);
    return e;
  }

  void pin(String name, String url) {
    LinearLayout p = box(false);
    EditText n = input("Website name", name), u = input("Website address", url);
    p.addView(n);
    gap(p, 8);
    p.addView(u);
    gap(p, 14);
    item(
        p,
        "push_pin",
        "Pin website",
        null,
        () -> {
          String x = u.getText().toString().trim(), label = n.getText().toString().trim();
          if (!web(x)) x = "https://" + x;
          if (!web(x) || x.contains(" ")) {
            toast("Check the website address");
            return;
          }
          remember("pins", label.isEmpty() ? host(x) : label, x);
          modal.dismiss();
          show("home");
        });
    popup(p);
  }

  // The team gets a stable order slot without changing any existing RSS topic IDs.
  static final int CLUB_TOPIC = News.topics.length;
  static final int CLUB_BIT = 1 << CLUB_TOPIC;
  static final int CUSTOM_TOPIC = 12;

  int allowedTopics() {
    int visible = prefs.getInt("visibleTopics", News.DEFAULT_TOPICS) & (News.SOURCES | 1);
    if (list("sources").length() == 0) visible &= ~(1 << CUSTOM_TOPIC);
    return visible == 0 ? 1 : visible;
  }

  int currentTopic() {
    int t = val("feedTopic2");
    int allowed = allowedTopics();
    return t < 0 || t >= News.topics.length || (allowed & (1 << t)) == 0
        ? Integer.numberOfTrailingZeros(allowed) : t;
  }

  String newsName(int id) {
    return id == CLUB_TOPIC ? newsClub().name : News.topics[id];
  }

  int[] newsOrder() {
    int[] result = order("topicOrder", CLUB_TOPIC + 1);
    JSONArray saved = list("topicOrder");
    for (int i = 0; i < saved.length(); i++)
      if (saved.optInt(i, -1) == CLUB_TOPIC) return result;
    // Preserve the previous second-position default until the first manual reorder.
    System.arraycopy(result, 1, result, 2, CLUB_TOPIC - 1);
    result[1] = CLUB_TOPIC;
    return result;
  }

  int selectedSources() {
    int valid = News.SOURCES | CLUB_BIT;
    if (list("sources").length() == 0) valid &= ~(1 << CUSTOM_TOPIC);
    int selected = prefs.getInt("mixedTopics", News.DEFAULT_MIX) & valid;
    if (!prefs.contains("mixedTopics")) selected &= allowedTopics();
    if (selected == 0) selected = allowedTopics() & valid;
    return selected != 0 ? selected : News.DEFAULT_MIX;
  }

  int[] sourceIds(int topic) {
    if (topic != 0) return new int[] {topic};
    int mix = selectedSources();
    int[] ids = new int[Integer.bitCount(mix)];
    int n = 0;
    for (int id : newsOrder()) if ((mix & (1 << id)) != 0) ids[n++] = id;
    return ids;
  }

  void topics() { newsEditor(false); }

  void newsEditor(boolean startWithMix) {
    LinearLayout fixed = box(false), title = box(true), segments = box(true);
    LinearLayout body = box(false), pills = box(false), mix = box(false);
    grow(title, text("Customize Discover", 20, true));
    TextView done = text("Save", 15, true);
    done.setTextColor(on);
    done.setBackground(pill(accent, 24));
    pad(done, 18, 11);
    title.addView(done);
    fixed.addView(title);
    gap(fixed, 12);
    segments.setBackground(pill(card, 26));
    pad(segments, 4, 4);
    TextView pillTab = text("News pills", 14, true), mixTab = text("For you", 14, true);
    for (TextView tab : new TextView[]{pillTab, mixTab}) {
      tab.setGravity(Gravity.CENTER);
      tab.setMinHeight(dp(40));
      grow(segments, tab);
    }
    fixed.addView(segments);
    gap(fixed, 8);
    TextView hint = text("", 13, false);
    hint.setTextColor(muted);
    fixed.addView(hint);
    gap(fixed, 6);
    body.addView(pills);
    body.addView(mix);
    int initialMix = selectedSources();
    int visible = allowedTopics() | (flag("clubChip", true) ? CLUB_BIT : 0);
    boolean hasCustom = list("sources").length() != 0;
    MdSwitch[] shown = new MdSwitch[CLUB_TOPIC + 1], chosen = new MdSwitch[CLUB_TOPIC + 1];

    class Editor {
      void select(boolean forYou) {
        for (TextView tab : new TextView[]{pillTab, mixTab}) {
          boolean active = (tab == mixTab) == forYou;
          tab.setSelected(active);
          tab.setTextColor(active ? on : fg);
          tab.setBackground(pill(active ? accent : Color.TRANSPARENT, 22));
        }
        hint.setText(forYou
            ? "Choose topics for your feed. Hidden pills can still contribute stories."
            : "Hold and drag or use the arrows to reorder. Switch off any pill to hide it.");
        pills.setVisibility(forYou ? View.GONE : View.VISIBLE);
        mix.setVisibility(forYou ? View.VISIBLE : View.GONE);
        if (body.getParent() instanceof ScrollView) {
          ((ScrollView) body.getParent()).scrollTo(0, 0);
          enter(forYou ? mix : pills, 4, 0);
        }
      }
      void move(View row, int to) {
        int from = pills.indexOfChild(row);
        if (from < 0 || to == from || to < 0 || to >= pills.getChildCount()) return;
        pills.removeViewAt(from);
        pills.addView(row, to);
        enter(row, 5, 0);
        row.post(() -> row.requestRectangleOnScreen(new Rect(0, 0, row.getWidth(), row.getHeight()), false));
      }
      void save() {
        JSONArray ordered = new JSONArray();
        int mask = 0, sources = 0;
        for (int j = 0; j < pills.getChildCount(); j++) {
          int id = (int) pills.getChildAt(j).getTag();
          ordered.put(id);
          if (shown[id].isChecked()) mask |= 1 << id;
          if (id != 0 && chosen[id].isChecked()) sources |= 1 << id;
        }
        if (sources == 0) {
          select(true);
          toast("Choose at least one topic for For you");
          return;
        }
        if ((mask & ~CLUB_BIT) == 0) {
          select(false);
          toast("Keep For you or another news topic visible");
          return;
        }
        boolean openMix = sources != initialMix && (mask & 1) != 0;
        boolean keepClub = footballFeed() && (mask & CLUB_BIT) != 0 && !openMix;
        int next = openMix ? 0 : currentTopic();
        if ((mask & (1 << next)) == 0) {
          for (int j = 0; j < ordered.length(); j++) {
            int id = ordered.optInt(j);
            if (id != CLUB_TOPIC && (mask & (1 << id)) != 0) { next = id; break; }
          }
        }
        prefs.edit().remove("activePill").putString("topicOrder", ordered.toString())
            .putInt("visibleTopics", mask & ~CLUB_BIT).putInt("mixedTopics", sources)
            .putBoolean("clubChip", (mask & CLUB_BIT) != 0).putBoolean("teamNews", keepClub)
            .putInt("feedTopic2", next).putBoolean("feed", true).apply();
        modal.dismiss();
        show(page);
      }
    }
    Editor editor = new Editor();
    for (int id : newsOrder()) {
      String name = newsName(id);
      boolean available = id != CUSTOM_TOPIC || hasCustom;
      LinearLayout row = box(true);
      row.setTag(id);
      row.setBackground(pill(card, 16));
      row.setPadding(dp(12), dp(2), dp(9), dp(2));
      TextView label = text(name, 15, true);
      grow(row, label);
      btn(row, "arrow_upward", "Move " + name + " up", () -> editor.move(row, pills.indexOfChild(row) - 1));
      btn(row, "arrow_downward", "Move " + name + " down", () -> editor.move(row, pills.indexOfChild(row) + 1));
      MdSwitch sw = shown[id] = new MdSwitch();
      sw.setContentDescription("Show " + name);
      sw.setChecked((visible & (1 << id)) != 0);
      sw.setEnabled(available);
      sw.setAlpha(available ? 1f : .35f);
      row.addView(sw);
      if (available) tap(row, sw::toggle);
      else label.setText("Custom · Add RSS first");
      row.setOnLongClickListener(v -> v.startDragAndDrop(
          ClipData.newPlainText("topic", ""), new View.DragShadowBuilder(v), v, 0));
      row.setOnDragListener((v, event) -> {
        if (!(event.getLocalState() instanceof View)) return false;
        View source = (View) event.getLocalState();
        if (source.getParent() != pills) return false;
        if (event.getAction() == DragEvent.ACTION_DROP) editor.move(source, pills.indexOfChild(v));
        return true;
      });
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
      lp.bottomMargin = dp(4);
      pills.addView(row, lp);
      if (id == 0) continue;
      MdSwitch include = chosen[id] = new MdSwitch();
      include.setContentDescription("Include " + name + " in For you");
      include.setChecked((initialMix & (1 << id)) != 0);
      include.setEnabled(available);
      LinearLayout choice = item(mix, null, name,
          !available ? "Add a custom RSS feed first" : id == CLUB_TOPIC ? "Favorite team" : null,
          available ? include::toggle : null);
      pad(choice, 13, 3);
      choice.addView(include);
      if (!available) choice.setAlpha(.5f);
    }
    tap(pillTab, () -> editor.select(false));
    tap(mixTab, () -> editor.select(true));
    tap(done, editor::save);
    editor.select(startWithMix);
    popup(body, fixed);
  }

  class Chips extends ViewGroup {
    Chips() {
      super(Main.this);
    }

    int arrange(int width, boolean layout) {
      int y = 0, g = dp(num("topicGap", 2)), count = getChildCount();
      for (int i = 0; i < count; ) {
        int end = i, used = 0, height = 0;
        while (end < count) {
          View v = getChildAt(end);
          if (!layout)
            v.measure(
                MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
          int need = v.getMeasuredWidth() + (end == i ? 0 : g);
          if (end > i && used + need > width) break;
          used += need;
          height = Math.max(height, v.getMeasuredHeight());
          end++;
        }
        if (layout) {
          int x = 0, extra = width - used;
          for (int j = i; j < end; j++) {
            View v = getChildAt(j);
            int add = extra / (end - j);
            extra -= add;
            int w = v.getMeasuredWidth() + add;
            BrowserMotion.edges(Main.this,v,j==i,j==end-1,num("topicCorner",22));
            v.layout(x, y, x + w, y + height);
            x += w + g;
          }
        }
        i = end;
        y += height + (i < count ? g : 0);
      }
      return y;
    }

    protected void onMeasure(int w, int h) {
      int width = MeasureSpec.getSize(w);
      setMeasuredDimension(width, arrange(width, false));
    }

    protected void onLayout(boolean c, int l, int t, int r, int b) {
      arrange(r - l, true);
    }
  }

  // Extras have stable keys, independent of the bit mask used by For you.
  boolean addingTeam;
  List<String> extraPills() {
    JSONArray data = list("extraPills");
    List<String> result = new ArrayList<>();
    if (data.length() == 0) return result;
    Side primary = newsClub();
    for (int i = 0; i < data.length() && result.size() < 12; i++) {
      String key = data.optString(i);
      if (result.contains(key)) continue;
      if (key.startsWith("q:") && key.length() > 2 && key.length() <= 62) result.add(key);
      else if (key.startsWith("t:")) {
        Side team = directoryTeams.get(key.substring(2));
        if (team != null && !team.league && (team != primary || !flag("clubChip", true))) result.add(key);
      }
    }
    return result;
  }

  String activeExtra() {
    String key = prefs.getString("activePill", "");
    return !key.isEmpty() && extraPills().contains(key) ? key : "";
  }

  String extraTitle(String key) {
    return key.startsWith("q:") ? key.substring(2) : directoryTeams.get(key.substring(2)).name;
  }

  void managePills() {
    LinearLayout panel = box(false);
    panel.addView(text("Teams & keywords", 21, true));
    action(panel, "star", "Add a team", () -> {
      addingTeam = true;
      chooseNewsTeam();
    });
    action(panel, "search", "Add a keyword", () -> prompt("Keyword for Google News", "", q -> {
      if (q.isEmpty() || q.length() > 60) { toast("Use 1–60 characters"); return; }
      if (addExtra("q:" + q)) show(page);
    }));
    for (String key : extraPills()) {
      LinearLayout row = box(true);
      if (key.startsWith("t:")) put(row, crest(key.substring(2)), 28, 28);
      else put(row, glyph("search", muted, 22), 28, 28);
      gap(row, 10);
      grow(row, line(extraTitle(key), 16));
      btn(row, "close", "Remove " + extraTitle(key), () -> removeExtra(key));
      panel.addView(row);
    }
    gap(panel, 8);
    panel.addView(text("Keywords are sent to Google News when you view their stories. Hold an extra pill to remove it.", 13, false));
    popup(panel);
  }

  boolean addExtra(String key) {
    List<String> extra = extraPills();
    if ((key.equals("t:" + newsClub().id) && flag("clubChip", true))
        || extra.stream().anyMatch(key::equalsIgnoreCase)) { toast("This pill is already on Home"); return false; }
    if (extra.size() >= 12) { toast("Remove a pill first (12 maximum)"); return false; }
    extra.add(key);
    prefs.edit().putString("extraPills", new JSONArray(extra).toString()).putString("activePill", key)
        .putBoolean("feed", true).putBoolean("teamNews", false).apply();
    if (current != null) current.homeRows = 0;
    return true;
  }

  void removeExtra(String key) {
    choose("Remove “" + extraTitle(key) + "” from Discover?", new String[]{"Remove", "Cancel"}, i -> {
      if (i != 0) return;
      List<String> extra = extraPills();
      extra.remove(key);
      SharedPreferences.Editor ed = prefs.edit().putString("extraPills", new JSONArray(extra).toString());
      if (key.equals(activeExtra())) ed.remove("activePill");
      if (key.startsWith("q:")) ed.remove("queryFeed:" + key).remove("queryTime:" + key);
      ed.apply();
      show(page);
    });
  }

  void pillCrest(TextView chip, Side team) {
    ImageView receiver = new ImageView(this) {
      public void setImageBitmap(Bitmap image) {
        if (image == null) return;
        Drawable icon = new BitmapDrawable(getResources(), image);
        icon.setBounds(0, 0, dp(18), dp(18));
        chip.setCompoundDrawablesRelative(icon, null, null, null);
        chip.setCompoundDrawablePadding(dp(5));
      }
    };
    Drawable placeholder = getDrawable(iconId("star")).mutate();
    placeholder.setTint(muted);
    placeholder.setBounds(0, 0, dp(18), dp(18));
    chip.setCompoundDrawablesRelative(placeholder, null, null, null);
    chip.setCompoundDrawablePadding(dp(5));
    chip.setTag(receiver); // Keep the receiver alive only as long as its chip.
    bindCrest(receiver, team.id);
  }


  void topicBar(LinearLayout p, LinearLayout stories) {
    int style = val("topicLayout"), spacing = num("topicGap", 2);
    ArrayList<TextView> chips = new ArrayList<>();
    ArrayList<Integer> ids = new ArrayList<>();
    List<String> extras = extraPills();
    String active = activeExtra();
    int mask = allowedTopics();
    for (int id : newsOrder()) {
      if (id == CLUB_TOPIC) {
        if (flag("clubChip", true)) ids.add(-1);
        for (int i = 0; i < extras.size(); i++) ids.add(-2 - i);
      } else if ((mask & (1 << id)) != 0) ids.add(id);
    }
    for (int k : ids) {
      String key = k < -1 ? extras.get(-2 - k) : "";
      String label = k < -1 ? extraTitle(key) : k == -1 ? newsClub().name : News.topics[k];
      TextView t = text(label, style == 3 ? 12 : 13, true);
      t.setMaxWidth(dp(220));
      t.setEllipsize(TextUtils.TruncateAt.END);
      chips.add(t);
      t.setSingleLine();
      t.setGravity(Gravity.CENTER);
      pad(t, style == 3 ? 6 : 10, style == 3 ? 6 : 9);
      if (k == -1 || key.startsWith("t:")) {
        pillCrest(t, k == -1 ? newsClub() : directoryTeams.get(key.substring(2)));
      } else if (flag("topicIcons", false)) {
        Drawable d =
            getDrawable(
                    iconId(
                        k < 0
                            ? "star"
                            : k == 1
                                ? "android"
                                : k == 2 || k == 3
                                    ? "sports_esports"
                                    : k == News.MOVIES ? "movie" : k == 0 ? "auto_awesome" : "public"))
                .mutate();
        d.setTint(muted);
        d.setBounds(0, 0, dp(16), dp(16));
        t.setCompoundDrawables(d, null, null, null);
        t.setCompoundDrawablePadding(dp(5));
      }
      t.setSelected(!active.isEmpty() ? key.equals(active) : footballFeed() ? k == -1 : k == currentTopic());
      t.setOnLongClickListener(v -> {
        if (k < -1) removeExtra(key);
        else if (k == -1) chooseNewsTeam();
        else newsEditor(k == 0);
        return true;
      });
      GradientDrawable g = pill(t.isSelected() ? selected : card, 24);
      g.setCornerRadius(dp(num("topicCorner", 22)));
      t.setBackground(g);
      tap(
          t,
          () -> {
            if (t.isSelected()) return;
            SharedPreferences.Editor ed = prefs.edit().putBoolean("teamNews", k == -1).putString("activePill", key);
            if (k >= 0) ed.putInt("feedTopic2", k);
            ed.apply();

            for (TextView chip : chips) {
              chip.setSelected(chip == t);
              ((GradientDrawable) chip.getBackground()).setColor(chip == t ? selected : card);
            }
            int effect = val("chipMotion");
            if (effect != 3) {
              t.animate().cancel();
              t.setScaleX(effect == 1 ? 1 : .87f);
              t.setScaleY(t.getScaleX());
              t.setAlpha(effect == 1 ? .4f : 1);
              t.animate()
                  .scaleX(1)
                  .scaleY(1)
                  .alpha(1)
                  .setDuration(ms(190))
                  .setInterpolator(
                      new android.view.animation.OvershootInterpolator(effect == 2 ? 1.7f : 0))
                  .start();
            }
            if (current != null) current.homeRows = 0;
            feed(stories, false);
            enter(stories, 5, 0);
          });
    }
    if (style == 0 || style == 3) {
      Chips group = new Chips();
      for (View t : chips) group.addView(t);
      p.addView(group);
    } else if (style == 4) {
      Rail rail = new Rail(130 + spacing, true);
      for (TextView t : chips) {
        t.setAutoSizeTextTypeUniformWithConfiguration(9, 13, 1, 2);
        BrowserMotion.edges(this,t,t==chips.get(0),t==chips.get(chips.size()-1),num("topicCorner",22));
        put(rail.content, t, 130, 40);
        gap(rail.content, spacing);
      }
      p.addView(rail);
    } else {
      HorizontalScrollView sc = new HorizontalScrollView(this);
      sc.setTag("topicsRail");
      sc.setHorizontalScrollBarEnabled(false);
      LinearLayout both = box(false);
      sc.addView(both, -2, -2);
      int rows = style == 2 ? 2 : 1;
      for (int j = 0; j < rows && j < chips.size(); j++) {
        LinearLayout row = box(true);
        if (j > 0) gap(both, spacing);
        both.addView(row, -2, -2);
        for (int i = j; i < chips.size(); i += rows) {
          if (i != j) gap(row, spacing);
          BrowserMotion.edges(this,chips.get(i),i==j,i+rows>=chips.size(),num("topicCorner",22));
          row.addView(chips.get(i), -2, -2);
        }
      }
      put(p, sc, -1, -2);
    }
    gap(p, 12);
  }

  volatile int generation;

  List<String[]> cached(int i) {
    return cachedRows(i == CLUB_TOPIC ? "clubFeed18-" + newsClub().id : "feedCache" + i);
  }

  List<String[]> cachedRows(String key) {
    JSONArray a = list(key);
    List<String[]> rows = new ArrayList<>();
    for (int j = 0; j < a.length(); j++) {
      JSONArray item = a.optJSONArray(j);
      if (item == null) continue;
      rows.add(
          new String[] {
            item.optString(0),
            item.optString(1),
            item.optString(2),
            item.optString(3),
            item.optString(4),
            item.optString(5)
          });
    }
    return rows;
  }

  void feed(LinearLayout p, boolean force) {
    int version = ++generation, topic = currentTopic();
    String extra = activeExtra();
    boolean query = extra.startsWith("q:");
    int[] ids = sourceIds(!extra.isEmpty() || footballFeed() ? CLUB_TOPIC : topic);
    Side club = extra.startsWith("t:") ? directoryTeams.get(extra.substring(2)) : newsClub();
    String feedKey = query ? "queryFeed:" + extra : "clubFeed18-" + club.id;
    String timeKey = query ? "queryTime:" + extra : "clubTime" + club.id;
    List<List<String[]>> parts = new ArrayList<>();
    ArrayList<Integer> needs = new ArrayList<>();
    for (int id : ids) {
      List<String[]> rows = id == CLUB_TOPIC ? cachedRows(feedKey) : cached(id);
      parts.add(rows);
      if (force
          || rows.isEmpty()
          || System.currentTimeMillis() - prefs.getLong(id == CLUB_TOPIC ? timeKey : "updated" + id, 0) > 21600000L)
        needs.add(parts.size() - 1);
    }
    stories(p, News.mix(parts), needs.isEmpty() ? "" : "Refreshing…");
    int[] left = {needs.size()}, failed = {0};
    for (int index : needs) {
      int id = ids[index];
      worker.execute(
          () -> {
            // Skip queued requests when the user has already moved on.
            if (version != generation || Thread.currentThread().isInterrupted()) return;
            List<String[]> fetched = new ArrayList<>();
            try {
              if (query) fetched.addAll(News.parse(News.fetch("https://news.google.com/rss/search?q="
                  + Uri.encode(extra.substring(2)) + "&hl=en-US&gl=US&ceid=US:en", 3000000)));
              else fetched.addAll(id == CLUB_TOPIC ? teamHeadlines(club) : loadNews(id));
            } catch (Exception ignored) {
            }
            if (version != generation) return;
            JSONArray packed = new JSONArray();
            for (String[] s : fetched) packed.put(new JSONArray(Arrays.asList(s)));
            String serialized = packed.toString();
            runOnUiThread(
                () -> {
                  if (isDestroyed() || version != generation) return;
                  if (!fetched.isEmpty()) {
                    parts.set(index, fetched);
                    prefs
                        .edit()
                        .putString(id == CLUB_TOPIC ? feedKey : "feedCache" + id, serialized)
                        .putLong(id == CLUB_TOPIC ? timeKey : "updated" + id, System.currentTimeMillis())
                        .apply();
                  } else failed[0]++;
                  if (--left[0] > 0 && !fetched.isEmpty() && p.getChildCount() <= 1)
                    stories(p, News.mix(parts), "Refreshing…");
                  if (left[0] == 0) {
                    List<String[]> all = News.mix(parts);
                    stories(
                        p,
                        all,
                        failed[0] == 0
                            ? ""
                            : all.isEmpty()
                                ? "Couldn’t load stories. Tap to retry."
                                : failed[0] == ids.length
                                    ? "Saved headlines · Tap to retry"
                                    : "Some sources unavailable · Tap to retry");
                  }
                });
          });
    }
  }

  static final String[] watchTopics = {"For you", "Movies", "TV series", "Streaming", "Trailers"};

  void entertainment() {
    LinearLayout p = screen(), header = box(true);
    grow(header, text("Watch", 25, true));
    btn(header, "search", "Search movies and series", () -> search("movies and TV series"));
    p.addView(header);
    gap(p, 6);
    TextView intro = text("Movies, series, streaming and trailers", 13, false);
    intro.setTextColor(muted);
    p.addView(intro);
    gap(p, 12);
    HorizontalScrollView sc = new HorizontalScrollView(this);
    sc.setHorizontalScrollBarEnabled(false);
    LinearLayout row = box(true);
    sc.addView(row, -2, -2);
    LinearLayout articles = box(false);
    ArrayList<TextView> chips = new ArrayList<>();
    int selectedTopic = Math.max(0, Math.min(watchTopics.length - 1, val("watchTopic")));
    for (int i = 0; i < watchTopics.length; i++) {
      final int id = i;
      TextView chip = text(watchTopics[i], 13, true);
      chip.setGravity(Gravity.CENTER);
      chip.setSingleLine();
      pad(chip, 15, 10);
      chip.setSelected(i == selectedTopic);
      chip.setTextColor(i == selectedTopic ? on : fg);
      chip.setBackground(pill(i == selectedTopic ? accent : card, 24));
      BrowserMotion.edges(this,chip,i==0,i==watchTopics.length-1,24);
      chips.add(chip);
      tap(
          chip,
          () -> {
            if (val("watchTopic") == id) return;
            prefs.edit().putInt("watchTopic", id).apply();
            for (int j = 0; j < chips.size(); j++) {
              TextView other = chips.get(j);
              boolean active = j == id;
              other.setSelected(active);
              other.setTextColor(active ? on : fg);
              ((GradientDrawable)other.getBackground()).setColor(active ? accent : card);
            }
            watchFeed(articles, false);
            enter(articles, 5, 0);
          });
      row.addView(chip);
      if (i + 1 < watchTopics.length) gap(row, 2);
    }
    put(p, sc, -1, -2);
    gap(p, 12);
    articles.setTag("watchStories");
    p.addView(articles);
    watchFeed(articles, false);
  }

  int[] watchSourceIds(int topic) {
    return topic == 0 ? new int[] {1, 2, 3} : new int[] {topic};
  }

  List<String[]> cachedWatch(int id) {
    JSONArray a = list("watchCache" + id);
    List<String[]> rows = new ArrayList<>();
    for (int i = 0; i < a.length(); i++) {
      JSONArray item = a.optJSONArray(i);
      if (item == null) continue;
      rows.add(
          new String[] {
            item.optString(0), item.optString(1), item.optString(2), item.optString(3),
            item.optString(4), item.optString(5)
          });
    }
    return rows;
  }

  List<String[]> loadWatchNews(int id) throws Exception {
    // Publisher feeds include article links and actual artwork, unlike many search feeds.
    if (id >= 0 && id <= 4) {
      String[] feeds = {"https://collider.com/feed/", "https://deadline.com/v/film/feed/",
          "https://deadline.com/v/tv/feed/", "https://www.techradar.com/feeds/tag/streaming",
          "https://www.slashfilm.com/category/trailers/feed/"};
      try {
        List<String[]> results = News.parse(News.fetch(feeds[id], 4000000, false, 4500, 6500));
        String[] publishers = {"Collider", "Deadline", "Deadline", "TechRadar", "SlashFilm"};
        for (String[] item : results) item[4] = publishers[id];
        return results;
      } catch (Exception unavailable) {}
    }
    if (id <= 2) {
      String section = new String[] {"", "/v/film", "/v/tv"}[id];
      try {
        List<String[]> rows = News.parse(News.fetch(
            "https://variety.com" + section + "/feed/", 4000000, false, 5500, 7500));
        for (String[] item : rows) item[4] = "Variety";
        return rows;
      } catch (Exception unavailable) {
        // Try an independent publisher before falling back to a search feed.
      }
      try {
        String path = new String[] {"culture", "film", "tv-and-radio"}[id];
        List<String[]> rows = News.parse(News.fetch(
            "https://www.theguardian.com/" + path + "/rss", 4000000, false, 5500, 7500));
        for (String[] item : rows) item[4] = "The Guardian";
        if (id == 0)
          rows.removeIf(item -> !item[1].contains("/film/") && !item[1].contains("/tv-and-radio/"));
        if (!rows.isEmpty()) return rows;
      } catch (Exception unavailable) {}
    }
    String[] queries = {
      "\"movie news\" OR \"TV series\" OR \"box office\"",
      "\"movie news\" OR \"film releases\" OR \"box office\"",
      "\"TV series\" OR \"TV show\" OR \"television news\"",
      "streaming Netflix OR Disney+ OR \"Prime Video\"",
      "\"movie trailer\" OR \"official trailer\""
    };
    String url =
        "https://news.google.com/rss/search?q="
            + Uri.encode(queries[id] + " when:7d")
            + "&hl=en-US&gl=US&ceid=US:en";
    List<String[]> rows = News.parse(News.fetch(url, 4000000));
    for (String[] item : rows) if (item[4].isEmpty()) item[4] = "Google News";
    return rows;
  }

  void watchFeed(LinearLayout p, boolean force) {
    int token = ++generation;
    int topic = Math.max(0, Math.min(watchTopics.length - 1, val("watchTopic")));
    int[] ids = watchSourceIds(topic);
    List<List<String[]>> parts = new ArrayList<>();
    ArrayList<Integer> needs = new ArrayList<>();
    for (int id : ids) {
      List<String[]> rows = cachedWatch(id);
      parts.add(rows);
      if (force
          || rows.isEmpty()
          || System.currentTimeMillis() - prefs.getLong("watchUpdated" + id, 0) > 21600000L)
        needs.add(parts.size() - 1);
    }
    watchStories(p, News.mix(parts), needs.isEmpty() ? "" : "Updating Watch…");
    if (needs.isEmpty()) return;
    int[] left = {needs.size()}, failed = {0};
    for (int index : needs) {
      int id = ids[index];
      worker.execute(
          () -> {
            List<String[]> fetched = new ArrayList<>();
            try {
              fetched.addAll(loadWatchNews(id));
            } catch (Exception ignored) {
            }
            runOnUiThread(
                () -> {
                  if (isDestroyed() || !page.equals("watch") || token != generation) return;
                  if (!fetched.isEmpty()) {
                    parts.set(index, fetched);
                    JSONArray packed = new JSONArray();
                    for (String[] item : fetched) packed.put(new JSONArray(Arrays.asList(item)));
                    prefs
                        .edit()
                        .putString("watchCache" + id, packed.toString())
                        .putLong("watchUpdated" + id, System.currentTimeMillis())
                        .apply();
                  } else failed[0]++;
                  if (--left[0] > 0 && !fetched.isEmpty() && p.getChildCount() <= 1)
                    watchStories(p, News.mix(parts), "Updating Watch…");
                  if (left[0] == 0) {
                    List<String[]> all = News.mix(parts);
                    watchStories(
                        p,
                        all,
                        failed[0] == 0
                            ? ""
                            : all.isEmpty() ? "Couldn’t load Watch stories · Tap to retry" : "");
                  }
                });
          });
    }
  }

  int watchRows;

  void watchStories(LinearLayout p, List<String[]> items, String status) {
    p.removeAllViews();
    filterHidden(items);
    if (items.isEmpty() && status.isEmpty()) status = "No stories yet · Tap to retry";
    if (!status.isEmpty()) {
      TextView label = text(status, 13, false);
      label.setTextColor(muted);
      pad(label, 0, 8);
      p.addView(label);
      if (!status.startsWith("Updating")) tap(label, () -> watchFeed(p, true));
    }
    ScrollView container = (ScrollView) p.getParent().getParent();
    int[] limit = {0};
    Runnable more =
        () -> {
          int end = Math.min(items.size(), limit[0] + 4);
          while (limit[0] < end) storyRow(p, items.get(limit[0]++));
          watchRows = limit[0];
        };
    int restoreCount = Math.min(watchRows, items.size());
    do { more.run(); } while (limit[0] < restoreCount);
    container.setOnScrollChangeListener(
        (v, x, y, ox, oy) -> {
          hideBar(y, oy);
          if (y > oy
              && limit[0] < items.size()
              && container.getChildAt(0).getHeight() - y - v.getHeight() < dp(740)) more.run();
        });
  }

  String age(String date) {
    try {
      long stamp =
          new java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US)
              .parse(date)
              .getTime();
      long mins = Math.max(0, (System.currentTimeMillis() - stamp) / 60000);
      return mins < 1
          ? "now"
          : mins < 60 ? mins + "m" : mins < 1440 ? (mins / 60) + "h" : (mins / 1440) + "d";
    } catch (Exception e) {
      return "";
    }
  }

  void filterHidden(List<String[]> stories) {
    Set<String> hidden = new HashSet<>();
    JSONArray blocked = list("hidden");
    for (int i = 0; i < blocked.length(); i++) hidden.add(blocked.optString(i));
    JSONArray dismissed = list("dismissed");
    Set<String> ignored = new HashSet<>();
    for (int i = 0; i < dismissed.length(); i++)
      ignored.add(dismissed.optJSONArray(i).optString(1));
    stories.removeIf(row -> hidden.contains(row[4]) || ignored.contains(row[1]));
  }

  void stories(LinearLayout p, List<String[]> stories, String status) {
    p.removeAllViews();
    filterHidden(stories);
    if (activeExtra().isEmpty() && !footballFeed() && currentTopic() == 0) {
      if (p instanceof DiscoverStories) ((DiscoverStories) p).updateLatest(stories);
      if (flag("personal", true))
        stories.sort((a, b) -> Integer.compare(val(interest(b)), val(interest(a))));
    }
    if (stories.isEmpty() && status.isEmpty()) status = "No stories · Tap to retry";
    if (!status.isEmpty()) {
      TextView label = text(status, 13, false);
      label.setTextColor(muted);
      pad(label, 0, 8);
      p.addView(label);
      if (!status.startsWith("Refreshing")) tap(label, () -> feed(p, true));
    }
    ScrollView container = (ScrollView) p.getParent().getParent();
    int[] limit = {0};
    Runnable more =
        () -> {
          int end = Math.min(stories.size(), limit[0] + 4);
          while (limit[0] < end) storyRow(p, stories.get(limit[0]++));
          if (current != null) current.homeRows = limit[0];
        };
    int restoreCount = current == null ? 0 : Math.min(current.homeRows, stories.size());
    do { more.run(); } while (limit[0] < restoreCount);
    container.setOnScrollChangeListener(
        (v, x, y, ox, oy) -> {
          hideBar(y, oy);
          if (y > oy
              && limit[0] < stories.size()
              && container.getChildAt(0).getHeight() - y - v.getHeight() < dp(740)) more.run();
        });
  }

  final Set<String> loadingBrands = new HashSet<>();

  void storyRow(LinearLayout p, String[] article) {
    String title = article[0], u = article[1];
    LinearLayout b = new Article(article);
    int layout = val("cards");
    LinearLayout body = box(layout == 2);
    LinearLayout words = box(false);
    if (layout != 1) {
      StoryImage im = new StoryImage(article);
      put(body, im, layout == 2 ? new int[] {112, 84, 134}[Math.min(2, val("picture"))] : -1, -2);
      gap(body, 9);
    }
    TextView headline = text(title, num("headline", layout == 0 ? 20 : 16), true);
    headline.setLineSpacing(dp(1), 1f);
    words.addView(headline);
    if (layout == 2) grow(body, words);
    else body.addView(words);
    b.addView(body);
    LinearLayout h = box(true);
    String time = age(article[3]);
    int duration = val("minutes:" + u.hashCode());
    if (duration > 0) time += " · " + duration + " min";
    else if (article.length > 5 && !article[5].isEmpty()) time += " · ~" + article[5] + " min";
    TextView publisher = text(article[4].isEmpty() ? "•" : article[4].substring(0, 1), 12, true);
    publisher.setGravity(Gravity.CENTER);
    publisher.setBackground(pill(selected, 20));
    FrameLayout brand = new FrameLayout(this);
    brand.addView(publisher, -1, -1);
    put(h, brand, 23, 23);
    if (u.startsWith("https://") && !host(u).equals("news.google.com")) {
      String iconUrl =
          Uri.parse(u)
              .buildUpon()
              .clearQuery()
              .fragment(null)
              .encodedPath("/favicon.ico")
              .build()
              .toString();
      ImageView mark = new ImageView(this);
      brand.addView(mark, -1, -1);
      Bitmap cachedIcon = images.get(iconUrl);
      if (cachedIcon != null) {
        publisher.setVisibility(View.INVISIBLE);
        mark.setImageBitmap(cachedIcon);
      } else if (loadingBrands.add(iconUrl))
        worker.execute(
            () -> {
              try {
                byte[] data = News.fetch(iconUrl, 180000);
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(data, 0, data.length, o);
                if (o.outWidth < 1 || o.outHeight < 1 || o.outWidth > 512 || o.outHeight > 512)
                  return;
                o.inJustDecodeBounds = false;
                Bitmap icon = BitmapFactory.decodeByteArray(data, 0, data.length, o);
                if (icon != null) {
                  images.put(iconUrl, icon);
                  mark.post(
                      () -> {
                        publisher.setVisibility(View.INVISIBLE);
                        mark.setImageBitmap(icon);
                      });
                }
              } catch (Exception ignored) {
              }
            });
    }
    gap(h, 6);
    TextView by = line(article[4] + (time.isEmpty() ? "" : "  ·  " + time), 13);
    by.setTextColor(muted);
    grow(h, by);
    btn(h, "bookmark", "Save", () -> save(title, u));
    btn(h, "share", "Share", () -> share(u));
    btn(
        h,
        "more_vert",
        "Story options",
        () ->
            choose(
                title,
                new String[] {
                  "Open in new tab", "Copy link", "Add to reading list", "Hide " + article[4]
                },
                i -> {
                  if (i == 0) newTab(u);
                  else if (i == 3) {
                    JSONArray hidden = list("hidden");
                    hidden.put(article[4]);
                    store("hidden", hidden);
                    show("home");
                  } else if (i == 1) copy(u);
                  else {
                    remember("reading", title, u);
                    toast("Added to reading list");
                  }
                }));
    b.addView(h);
    tap(
        b,
        () -> {
          taste(article, 1);
          openLink(u);
        });
    p.addView(b);
    gap(p, 14);
  }

  // A headline and its full card may be visible together. Share their fetch and decoded image.
  final Map<String, List<StoryImage>> pendingCovers = new HashMap<>();

  Bitmap decodeCover(byte[] bytes) throws IOException {
    BitmapFactory.Options opt = new BitmapFactory.Options();
    opt.inJustDecodeBounds = true;
    BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opt);
    // Real feed thumbnails can be 120x90. Reject tracking pixels and malformed images.
    if (opt.outWidth < 48 || opt.outHeight < 36) throw new IOException("Invalid preview");
    opt.inJustDecodeBounds = false;
    opt.inSampleSize = 1;
    while (opt.outWidth / opt.inSampleSize > 1600 || opt.outHeight / opt.inSampleSize > 1600)
      opt.inSampleSize *= 2;
    Bitmap decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opt);
    if (decoded == null) throw new IOException("Invalid image");
    return decoded;
  }

  Bitmap loadCover(String key, String url, String article) throws Exception {
    File disk = local("news-image-" + UUID.nameUUIDFromBytes(key.getBytes("UTF-8")) + ".img");
    if (disk.isFile() && disk.length() > 0 && disk.length() <= 8000000
        && System.currentTimeMillis() - disk.lastModified() < 2592000000L) {
      try {
        return decodeCover(java.nio.file.Files.readAllBytes(disk.toPath()));
      } catch (IOException corrupted) {
        disk.delete();
      }
    }
    byte[] bytes;
    Bitmap result;
    try {
      bytes = News.coverBytes(url);
      result = decodeCover(bytes);
    } catch (Exception missing) {
      String preview = News.articleCover(article);
      if (preview.isEmpty() || preview.equals(url)) return null;
      bytes = News.coverBytes(preview);
      result = decodeCover(bytes);
    }
    try {
      try (FileOutputStream out = new FileOutputStream(disk)) {
        out.write(bytes);
      }
      trimNewsImages();
    } catch (IOException ignored) {
      disk.delete();
    }
    return result;
  }

  // ScrollView measures all children. Start work only when a card is actually drawn.
  class StoryImage extends ImageView {
    final String url, article, key;
    boolean requested;

    StoryImage(String[] story) {
      super(Main.this);
      url = story[2];
      article = story[1];
      key = "cover:" + article + "|" + url;
      setScaleType(ScaleType.CENTER_INSIDE);
      String topic = (story[4] + " " + story[0]).toLowerCase(Locale.ROOT);
      String icon = topic.matches(".*(movie|variety|film|series|netflix|trailer|tv ).*") ? "movie"
          : topic.contains("gam") ? "sports_esports" : topic.contains("android") ? "android"
          : "public";
      Drawable mark = Main.this.getDrawable(iconId(icon)).mutate();
      mark.setTint(fg);
      setImageDrawable(mark);
      int tone = Color.HSVToColor(new float[] {
          Math.floorMod(article.hashCode(), 360), .55f, dark ? .72f : .87f});
      GradientDrawable mask = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
          new int[] {tint(card, tone, .63f), tint(card, tone, .24f)});
      mask.setCornerRadius(dp(num("newsCorner", 20)));
      setBackground(mask);
      setClipToOutline(true);
    }

    protected void onMeasure(int w, int h) {
      int width = MeasureSpec.getSize(w);
      setMeasuredDimension(
          width,
          Math.round(width * new float[] {.5625f, .4f, .78f, 1f, .667f, .429f}[val("picture")]));
    }

    void display(Bitmap cover, boolean animate) {
      setScaleType(ScaleType.CENTER_CROP);
      setImageBitmap(cover);
      if (animate) enter(this, 2, 0);
    }

    protected void onDraw(Canvas canvas) {
      super.onDraw(canvas);
      if (requested || covers.isShutdown()) return;
      requested = true;
      Bitmap existing = images.get(key);
      if (existing != null) {
        post(() -> display(existing, false));
        return;
      }
      List<StoryImage> waiting = pendingCovers.computeIfAbsent(key, k -> new ArrayList<>());
      waiting.add(this);
      if (waiting.size() > 1) return;
      covers.execute(
          () -> {
            Bitmap loaded = null;
            try {
              loaded = loadCover(key, url, article);
            } catch (Exception ignored) {
              // Retain local topic art when both the feed and the publisher lack a usable image.
            }
            final Bitmap result = loaded;
            runOnUiThread(
                () -> {
                  pendingCovers.remove(key);
                  if (isDestroyed() || result == null) return;
                  images.put(key, result);
                  for (StoryImage image : waiting)
                    if (image.isAttachedToWindow()) image.display(result, true);
                });
          });
    }
  }

  void trimNewsImages() {
    try {
      ArrayList<File> saved = new ArrayList<>();
      long size = 0;
      for (String name : fileList())
        if (name.startsWith(prefix() + "news-image-") && name.endsWith(".img")) {
          File file = local(name.substring(prefix().length()));
          if (file.isFile()) {
            saved.add(file);
            size += file.length();
          }
        }
      if (size <= 64L * 1024 * 1024) return;
      saved.sort(Comparator.comparingLong(File::lastModified));
      for (File file : saved) {
        if (size <= 48L * 1024 * 1024) break;
        size -= file.length();
        file.delete();
      }
    } catch (Exception ignored) {
    }
  }

  void search(String value) {
    LinearLayout p = box(false);
    EditText e = input("Search or type URL", value);
    e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
    e.setImeOptions(EditorInfo.IME_ACTION_GO);
    e.setTag("addressInput");
    e.setBackground(addressSurface(card, 52));
    p.addView(e);
    LinearLayout urlActions = box(false);
    p.addView(urlActions);
    if (web(value)) {
      gap(urlActions, 12);
      LinearLayout options = box(true);
      shortcut(
          options,
          "link",
          "Copy link",
          true,
          () -> {
            modal.dismiss();
            copy(value);
          });
      gap(options, 8);
      shortcut(
          options,
          "share",
          "Share",
          false,
          () -> {
            modal.dismiss();
            share(value);
          });
      options.setBaselineAligned(false);
      urlActions.addView(options);
      e.addTextChangedListener(
          new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

            public void onTextChanged(CharSequence s, int a, int b, int c) {}

            public void afterTextChanged(Editable s) {
              urlActions.setVisibility(value.contentEquals(s) ? View.VISIBLE : View.GONE);
            }
          });
    }
    gap(p, 10);
    Runnable submit =
        () -> {
          String q = e.getText().toString().trim();
          if (!q.isEmpty()) {
            modal.dismiss();
            go(resolve(q));
          }
        };
    e.setOnEditorActionListener(
        (v, i, event) -> {
          submit.run();
          return true;
        });
    TextView queryButton = line("Search with " + engines[val("engine")], 16);
    pad(queryButton, 16, 12);
    queryButton.setBackground(pill(selected, 24));
    tap(queryButton, submit);
    p.addView(queryButton);
    gap(p, 5);
    LinearLayout suggestions = box(false);
    suggestions.setTag("suggestions");
    if (!priv) {
      JSONArray historyRows = list("history");
      JSONArray bookmarks = list("saved");
      Runnable update =
          () -> {
            suggestions.removeAllViews();
            if (suggestions.getParent() instanceof ScrollView)
              ((ScrollView) suggestions.getParent()).scrollTo(0, 0);
            String q = e.getText().toString().trim().toLowerCase(Locale.ROOT);
            if (web(value) && value.contentEquals(e.getText())) {
              queryButton.setText("Open address");
              return;
            }
            smart(q, suggestions, bookmarks);
            queryButton.setText(
                q.isEmpty()
                    ? "Search with " + engines[val("engine")]
                    : web(q) ? "Open address" : "Search for “" + e.getText() + "”");
            JSONArray a = historyRows;
            for (int i = 0; i < a.length() && suggestions.getChildCount() < 10; i++) {
              JSONArray r = a.optJSONArray(i);
              String u = r.optString(1);
              if (r.toString().toLowerCase(Locale.ROOT).contains(q))
                action(suggestions, "history", r.optString(0), () -> openLink(u));
            }
          };
      e.addTextChangedListener(
          new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

            public void afterTextChanged(Editable s) {
              update.run();
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {}
          });
      update.run();
    }
    popup(suggestions, p);
    if (ms(1) > 0) {
      e.setScaleX(.965f);
      e.setScaleY(.965f);
      e.animate()
          .scaleX(1)
          .scaleY(1)
          .setDuration(ms(190))
          .setInterpolator(
              new android.view.animation.OvershootInterpolator(flag("spring", true) ? .5f : 0))
          .start();
    }
    e.requestFocus();
    e.selectAll();
    modal
        .getWindow()
        .setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
  }

  void voice() {
    try {
      startActivityForResult(
          new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
              .putExtra(
                  RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM),
          1);
    } catch (Exception ex) {
      toast("No speech service installed");
      search("");
    }
  }

  protected void onActivityResult(int code, int result, Intent data) {
    super.onActivityResult(code, result, data);
    if (result == RESULT_OK && data != null) {
      if (code == 123) extensions.importFile(data.getData());
      if (code == 124) extensions.exportFile(data.getData());
      if (code == 121 || code == 122) librarySync.password(data.getData(),code==121);
      if (code == 99) checkUpdate(data.getData());
      if (code >= 110 && code <= 113) importChrome(code, data.getData());
      if (code == 98) loadIcon(data.getData());
      if (code >= 71 && code <= 73) media(code, data);
      if (code == 74 || code == 75) transfer(code, data.getData());
    }
    if (code == 53 && result == RESULT_OK && data != null) loadPicture(data.getData());
    if (code == 1 && result == RESULT_OK && data != null) {
      ArrayList<String> a = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
      if (a != null && !a.isEmpty()) go(resolve(a.get(0)));
    }
    if (code == 2 && chooser != null) {
      chooser.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
      chooser = null;
    }
  }

  class Tab {
    boolean extensionMode, explicitEngine;
    EngineTab gecko;
    final WebDestination destination = new WebDestination();
    WebView w;
    int themeColor, colorVersion;
    String url = "", title = "", agent;
    TextView peekOrigin;
    boolean pinned, temporary, atHome, fromShortcut;
    ScreenState.Position homePosition;
    int homeRows;
    String resumeUrl;
    int resumeY;
    String group = "";
    boolean autoGroup, detachedGroup;
    volatile String activeHost = "";
    int color;
    long last = System.currentTimeMillis();
    boolean desktop;
    Bitmap shot;
    final Runnable snapshot =
        () -> {
          if (!quick
              && w != null
              && w.isAttachedToWindow()
              && current == this
              && page.equals("web")) capture();
        };

    void scheduleSnapshot() {
      if (!quick && !temporary && current == this && w != null && w.isAttachedToWindow()) {
        w.removeCallbacks(snapshot);
        w.postDelayed(snapshot, 310);
      }
    }

    String label() {
      return url.isEmpty() ? "Flux" : title.isEmpty() ? host(url) : title;
    }

    void init() {
      w = new PageView();
      w.setBackgroundColor(Color.WHITE);
      WebSettings s = w.getSettings();
      agent = s.getUserAgentString();
      if (val("ua") == 1)
        agent =
            "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko)"
                + " Chrome/130.0 Mobile Safari/537.36";
      if (val("ua") == 2) agent = desktopAgent;
      if (val("ua") == 3)
        agent =
            "Mozilla/5.0 (Linux; Android 15; Tablet) AppleWebKit/537.36 (KHTML, like Gecko)"
                + " Chrome/130.0 Safari/537.36";
      useDesktop(this, url, !priv && flag("desktop:" + site(url), false));
      darkSite(s);
      s.setAllowFileAccess(false);
      s.setAllowContentAccess(false);
      applySite(this,url);
      s.setDomStorageEnabled(true);
      s.setSafeBrowsingEnabled(true);
      s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
      s.setBuiltInZoomControls(true);
      s.setDisplayZoomControls(false);
      s.setUseWideViewPort(true);
      s.setLoadWithOverviewMode(true);
      if (priv) {
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        w.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
      }
      w.setOnScrollChangeListener(
          (view, x, y, ox, oy) -> {
            scheduleSnapshot();
            hideBar(y, oy);
          });
      w.setWebViewClient(
          new WebViewClient() {
            boolean failed, counted;

            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
              if (!r.isForMainFrame() && intercept(activeHost,r.getUrl().getHost()))
                return new WebResourceResponse(
                    "text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
              return null;
            }

            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
              String u = req.getUrl().toString();
              if (web(u)) {
                if (launchLink(
                    u,
                    req.isForMainFrame(),
                    req.hasGesture() && !req.isRedirect(),
                    req.getMethod())) return true;
                if (req.isForMainFrame()) applySite(Tab.this,u);
                if (req.isForMainFrame()
                    && req.hasGesture()
                    && req.getMethod().equals("GET")
                    && !sanitize(u).equals(u)) {
                  v.loadUrl(sanitize(u));
                  return true;
                }
                if (req.isForMainFrame() && !priv && desktop != flag("desktop:" + site(u), false))
                  useDesktop(Tab.this, u, !desktop);
                return false;
              }
              if (req.isForMainFrame()
                  && req.hasGesture()
                  && !req.isRedirect()
                  && "GET".equals(req.getMethod())) {
                if ("intent".equals(req.getUrl().getScheme())) {
                  try {
                    Intent parsed = Intent.parseUri(u, Intent.URI_INTENT_SCHEME);
                    Uri target = parsed.getData();
                    String fallback = parsed.getStringExtra("browser_fallback_url");
                    if (target != null && AppLinks.http(target)) {
                      String destination = sanitize(target.toString());
                      if (!launchLink(destination, true, true, "GET")) v.loadUrl(destination);
                    } else if (target != null
                        && !priv
                        && flag("appLinks", true)
                        && AppLinks.nativeLink(Main.this, target)) return true;
                    else if (web(fallback)) v.loadUrl(sanitize(fallback));
                  } catch (Exception invalid) {
                  }
                  return true;
                }
                if (!priv && flag("appLinks", true) && AppLinks.nativeLink(Main.this, req.getUrl()))
                  return true;
              }
              if (req.isForMainFrame()
                  && req.hasGesture()
                  && Arrays.asList("mailto", "tel", "geo", "sms")
                      .contains(req.getUrl().getScheme()))
                try {
                  startActivity(new Intent(Intent.ACTION_VIEW, req.getUrl()));
                } catch (Exception e) {
                  toast("No compatible app");
                }
              return true;
            }

            public void onPageStarted(WebView v, String u, Bitmap icon) {
              if (v != w) return;
              applySite(Tab.this,u);
              failed = false;
              counted = false;
              themeColor = 0;
              colorVersion++;
              if (web(u)) {
                destination.arrived();
                url = u;
                title = "";
              }
              websiteColors(Tab.this);
              update();
            }

            public void doUpdateVisitedHistory(WebView v, String u, boolean reload) {
              if (v != w) return;
              if (web(u)) {
                destination.arrived();
                url = u;
              }
              update();
            }

            public void onPageFinished(WebView v, String u) {
              if (v != w) return;
              if (!failed && web(u) && u.equals(v.getUrl())) {
                if (!temporary) extensions.apply(v,u);
                readWebsiteColor(Tab.this, v, u);
                if (flag("cookieHide", false) && flag("js", true))
                  v.evaluateJavascript(
                      "document.querySelectorAll('#onetrust-banner-sdk,#onetrust-consent-sdk,.cc-window,#cookie-law-info-bar,#CybotCookiebotDialog,[id=cookie-banner],[class=cookie-banner]').forEach(x=>x.style.setProperty('display','none','important'))",
                      null);
                if (!priv && !temporary && flag("js", true))
                  v.evaluateJavascript(
                      "(function(){let a=document.querySelector('article,main');return"
                          + " a?Math.ceil(a.innerText.split(/\\s+/).length/220):0})()",
                      x -> {
                        try {
                          int n = Integer.parseInt(x);
                          if (n > 0) prefs.edit().putInt("minutes:" + u.hashCode(), n).apply();
                        } catch (Exception ignored) {
                        }
                      });
                if (!counted && !temporary) {
                  visited(u);
                  counted = true;
                }
                url = u;
                if (v.getTitle() != null) title = v.getTitle();
                if (!priv && !temporary) remember("history", label(), url);
                if (resumeUrl != null) {
                  String expected = resumeUrl;
                  int y = resumeY;
                  resumeUrl = null;
                  if (expected.equals(u)) v.post(() -> {
                    if (v == w && expected.equals(v.getUrl()) && v.getScrollY() == 0) v.scrollTo(0, y);
                  });
                }
                if (!temporary) scheduleSave();
                scheduleSnapshot();
              }
              update();
            }

            public void onReceivedError(WebView v, WebResourceRequest req, WebResourceError err) {
              if (req.isForMainFrame()) failed = true;
              if (req.isForMainFrame() && current == Tab.this)
                toast(err.getDescription().toString());
            }

            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
              if (view.getParent() != null) ((ViewGroup) view.getParent()).removeView(view);
              if (view == w) budget.visible.remove(Tab.this);
              view.removeCallbacks(snapshot);
              view.destroy();
              if (view != w) return true;
              w = null;
              if (companion == Tab.this) {
                companion = null;
                shell.post(() -> { if ("web".equals(page)) show("web"); });
              }
              if (current == Tab.this) {
                if (quick) {
                  finish();
                  return true;
                }
                show("tabs");
                toast("Page stopped. Select the tab to reload.");
              }
              return true;
            }
          });
      w.setWebChromeClient(
          new WebChromeClient() {
            public void onPermissionRequest(PermissionRequest req) {
              grant(req, w);
            }

            public void onPermissionRequestCanceled(PermissionRequest req) {
              if (req == pendingMedia) pendingMedia = null;
            }

            public void onReceivedIcon(WebView v, Bitmap b) {
              if (v != w) return;
              if (!priv
                  && b != null
                  && web(v.getUrl())
                  && fixedSite(site(v.getUrl()))
                  && !photos.isShutdown()) {
                String key = "site-" + site(v.getUrl()).hashCode() + ".png";
                photos.execute(
                    () -> {
                      try (FileOutputStream stream = openFileOutput(prefix() + key, 0)) {
                        b.compress(Bitmap.CompressFormat.PNG, 100, stream);
                      } catch (Exception ignored) {
                      }
                    });
              }
            }

            public void onProgressChanged(WebView v, int progress) {
              if (v == w) update();
            }

            public void onReceivedTitle(WebView v, String value) {
              if (v != w) return;
              if (value != null) {
                title = value;
                if (Tab.this==current && stage!=null && wide()) {
                  TextView caption=stage.findViewWithTag("activeTitle");
                  if(caption!=null) caption.setText(label());
                }
              }
            }

            public void onShowCustomView(View view, CustomViewCallback cb) {
              if (fullscreen != null) {
                cb.onCustomViewHidden();
                return;
              }
              fullscreen = view;
              syncBack();
              exitFull = cb;
              addContentView(view, new ViewGroup.LayoutParams(-1, -1));
              getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            }

            public void onHideCustomView() {
              hideVideo();
            }

            public boolean onShowFileChooser(
                WebView v, ValueCallback<Uri[]> c, FileChooserParams f) {
              if (chooser != null) chooser.onReceiveValue(null);
              chooser = c;
              try {
                startActivityForResult(f.createIntent(), 2);
              } catch (Exception e) {
                c.onReceiveValue(null);
                chooser = null;
                toast("No file picker available");
              }
              return true;
            }
          });
      w.setDownloadListener((u, ua, cd, mime, size) -> download(u, ua, cd, mime));
      w.setOnLongClickListener(
          view -> {
            WebView.HitTestResult hit = w.getHitTestResult();
            String u = hit.getExtra();
            if (!web(u)) return false;
            choose(
                host(u),
                new String[] {"Open in new tab", "Copy link", "Share", "Download", "Flux Peek"},
                i -> {
                  if (i == 0) newTab(u);
                  if (i == 1) copy(u);
                  if (i == 2) share(u);
                  if (i == 4) peek(u);
                  if (i == 3) download(u, s.getUserAgentString(), null, null);
                });
            return true;
          });
    }

    void update() {
      if (peekOrigin != null) peekOrigin.setText(host(url));
      if (current == this && page.equals("web") && address != null && w != null) {
        if (quick) syncBack();
        syncWebIndicators();
        String display = quick ? host(url) : url.replaceFirst("^https://", "");
        if (!display.contentEquals(address.getText())) address.setText(display);
        security.setImageResource(iconId(url.startsWith("https:") ? "tune" : "info"));
        progressBar.progress(w.getProgress());
      }
    }

    void capture() {
      if (w == null || w.getWidth() == 0 || w.getHeight() == 0) return;
      try {
        int size = Math.min(budget.previewSize(), w.getWidth());
        if (shot == null || shot.getWidth() != size)
          shot = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        shot.eraseColor(bg);
        Canvas c = new Canvas(shot);
        c.scale((float) size / w.getWidth(), (float) size / w.getWidth());
        c.translate(-w.getScrollX(), -w.getScrollY());
        w.draw(c);
      } catch (Exception ignored) {
      }
    }
  }

  void hideVideo() {
    if (fullscreen == null) return;
    ((ViewGroup) fullscreen.getParent()).removeView(fullscreen);
    fullscreen = null;
    syncBack();
    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
    exitFull.onCustomViewHidden();
  }

  TextView address;
  ImageView security;

  // Rounded active stroke, separated track and terminal marker.
  class LoadingLine extends View {
    final Path wave = new Path();
    final boolean expressive = flag("wave", true);
    final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
    float fraction;
    int goal = -1;
    android.animation.ValueAnimator running;
    final Runnable fade = () -> animate().alpha(0f).setDuration(ms(150)).start();

    LoadingLine() {
      super(Main.this);
      setAlpha(0f);
      brush.setStrokeCap(Paint.Cap.ROUND);
      brush.setStrokeWidth(dp(4));
    }

    void progress(int value) {
      if (value == goal) return;
      removeCallbacks(fade);
      animate().cancel();
      if (value < goal || goal < 0) fraction = 0;
      goal = value;
      if (running != null) running.cancel();
      if (value == 100 && getAlpha() == 0) return;
      if (ms(100) == 0 || !android.animation.ValueAnimator.areAnimatorsEnabled()) {
        fraction = value / 100f;
        setAlpha(value == 100 ? 0 : 1);
        invalidate();
        return;
      }
      setAlpha(1);
      running = android.animation.ValueAnimator.ofFloat(fraction, Math.max(.04f, value / 100f));
      running.setDuration(ms(value == 100 ? 100 : 145));
      running.setInterpolator(new android.view.animation.DecelerateInterpolator());
      running.addUpdateListener(
          anim -> {
            fraction = (Float) anim.getAnimatedValue();
            invalidate();
          });
      running.start();
      if (value == 100) postDelayed(fade, 175);
    }

    protected void onDraw(Canvas c) {
      float left = 0, right = getWidth() - left, y = getHeight() / 2f;
      float x = left + fraction * (right - left);
      brush.setColor(selected);
      if (x + dp(9) < right) c.drawLine(x + dp(9), y, right, y, brush);
      brush.setColor(accent);
      if (expressive && x > dp(6) && ms(100) > 0 && android.animation.ValueAnimator.areAnimatorsEnabled()) {
        float phase = (SystemClock.uptimeMillis() % 1000L) / 1000f;
        float half = dp(13), amplitude = Math.min(dp(2), y - brush.getStrokeWidth() / 2f);
        amplitude = Math.max(0f, amplitude) * Math.min(1f, (1f - fraction) * 6f);
        float start = -2f * half * (1f - phase);
        wave.rewind();
        wave.moveTo(start, y);
        for (float i = start; i < x; i += half) {
          wave.quadTo(i + half / 2f, y + 2f * amplitude, i + half, y);
          amplitude = -amplitude;
        }
        c.save();
        c.clipRect(0f, 0f, x, getHeight());
        brush.setStyle(Paint.Style.STROKE);
        c.drawPath(wave, brush);
        c.restore();
        brush.setStyle(Paint.Style.FILL);
        float radius = Math.min(y, dp(3) + dp(1) * (float) Math.sin(phase * 6.283));
        c.drawCircle(x, y, radius, brush);
        if (goal < 100 && isShown() && getWindowVisibility() == VISIBLE) postInvalidateOnAnimation();
      } else c.drawLine(left, y, x, y, brush);
      if (x + dp(10) < right) c.drawCircle(right - dp(2), y, dp(2), brush);
    }


    protected void onDetachedFromWindow() {
      removeCallbacks(fade);
      if (running != null) running.cancel();
      super.onDetachedFromWindow();
    }
  }

  LoadingLine progressBar;

  void tabHistory(Tab tab) {
    WebView webView = tab.w;
    if (webView == null || tab != current) return;
    WebBackForwardList history = webView.copyBackForwardList();
    int here = history.getCurrentIndex();
    LinearLayout sheet = box(false);
    sheet.addView(text("This tab", 22, true));
    gap(sheet, 12);
    int shown = 0;
    for (int i = here - 1; i >= 0 && shown < 50; i--) {
      WebHistoryItem entry = history.getItemAtIndex(i);
      if (entry == null || !web(entry.getUrl())) continue;
      String url = entry.getUrl();
      String label = TextUtils.isEmpty(entry.getTitle()) ? host(url) : entry.getTitle();
      final int index = i;
      item(sheet, "history", label, host(url), () -> {
        modal.dismiss();
        if (current != tab || tab.w != webView) return;
        WebBackForwardList live = webView.copyBackForwardList();
        int delta = index - live.getCurrentIndex();
        if (index >= live.getSize() || live.getItemAtIndex(index) == null
            || !url.equals(live.getItemAtIndex(index).getUrl()) || delta >= 0
            || !webView.canGoBackOrForward(delta)) {
          toast("This tab changed. Hold Back again.");
          return;
        }
        webView.goBackOrForward(delta);
      });
      shown++;
    }
    if (shown == 0) sheet.addView(text("No earlier pages in this tab", 15, false));
    gap(sheet, 8);
    action(sheet, "home", "Go to Home", () -> show("home"));
    popup(sheet);
  }

  // Only tint neutral surfaces. Icons, security indicators and private browsing keep Flux colors.
  void websiteColors(Tab tab) {
    if (quick || priv || tab != current || !"web".equals(page) || stage == null || bar == null
        || !flag("siteColors", false)) return;
    View header = stage.findViewWithTag("webHeader"), search = stage.findViewWithTag("webSearch");
    if (header == null || search == null) return;
    int color = tab.themeColor;
    if (color == 0 && web(tab.url)) {
      int hue = Math.floorMod(site(tab.url).hashCode(), 360);
      color = Color.HSVToColor(new float[]{hue, .55f, .76f});
    }
    float amount = color == 0 ? 0f : dark ? .14f : .12f;
    if (floatingAddress != null) header.setBackground(addressSurface(tint(bg, color, amount), 56));
    else header.setBackgroundColor(tint(bg, color, amount));
    search.setBackground(addressSurface(tint(card, color, amount * .55f), 44));
    bar.setBackground(pill(tint(nav, color, amount), floating ? 36 : 0));
  }

  void readWebsiteColor(Tab tab, WebView source, String url) {
    if (quick || priv || tab.temporary || !flag("siteColors", false)
        || !source.getSettings().getJavaScriptEnabled()) return;
    int version = tab.colorVersion;
    source.evaluateJavascript("(function(){const t=document.querySelector('meta[name=theme-color]');"
        + "return t ? t.content.trim().slice(0,8) : ''})()", raw -> {
      if (isDestroyed() || source != tab.w || tab.colorVersion != version || !url.equals(tab.url)
          || !flag("siteColors", false)) return;
      int color = ThemeHex.parse(raw);
      if (color != 0) {
        tab.themeColor = color;
        websiteColors(tab);
      }
    });
  }


  void showTabStrip(LinearLayout parent) {
    LinearLayout strip=box(true), items=box(true);
    strip.setTag("windowTabs");
    strip.setBackgroundColor(nav);
    HorizontalScrollView sc=new HorizontalScrollView(this);
    sc.setHorizontalScrollBarEnabled(false);
    sc.addView(items);
    grow(strip,sc);
    int active=tabs.indexOf(current);
    int start=Math.max(0,Math.min(active-9,tabs.size()-20));
    for(int i=start;i<Math.min(start+20,tabs.size());i++) {
      Tab t=tabs.get(i);
      LinearLayout chip=box(true);
      boolean chosen=t==current;
      chip.setBackground(pill(chosen?selected:card,chosen?18:12));
      gap(chip,10);
      put(chip,glyph(t.pinned?"push_pin":"public",chosen?fg:muted,17),18,18);
      gap(chip,8);
      TextView label=line(t.label(),14);
      if(chosen) label.setTag("activeTitle");
      grow(chip,label);
      if(!t.pinned) {
        ImageView closeButton=button("close","Close "+t.label(),() -> close(t));
        pad(closeButton,10,10);
        put(chip,closeButton,38,40);
      } else gap(chip,12);
      tap(chip,() -> {
        if(t==current || !tabs.contains(t)) return;
        current=t;
        if(web(t.url)) t.atHome=false;
        resumePage();
      });
      gap(items,5);
      put(items,chip,chosen?210:170,42);
      if(chosen) sc.post(() -> sc.scrollTo(Math.max(0,chip.getLeft()-(sc.getWidth()-chip.getWidth())/2),0));
    }
    btn(strip,"add","New tab",() -> newTab(""));
    btn(strip,"tabs","All tabs",() -> show("tabs"));
    put(parent,strip,-1,50);
  }

  // Both engines share the same bottom address placement. Keep browser controls
  // out of the page's measured height when the navigation pill floats.
  void bottomAddress(LinearLayout surface, LinearLayout header) {
    if (!floating) {
      put(surface, progressBar, -1, 10);
      surface.addView(header);
      return;
    }
    floatingAddress = box(false);
    header.setBackground(addressSurface(bg, 56));
    header.setClipToOutline(true);
    header.setClickable(true);
    floatingAddress.setElevation(dp(4));
    put(floatingAddress, progressBar, -1, 10);
    floatingAddress.addView(header, new LinearLayout.LayoutParams(-1, -2));
    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
    lp.setMargins(dp(8), 0, dp(8), dp(FLOATING_GAP + 6 + (flag("labels",false) ? 68 : 56)));
    stage.addView(floatingAddress, lp);
  }

  void browse() {
    Tab t = current;
    if(t.extensionMode && extensions.mozilla.supported()) {
      extensions.mozilla.display(t);
      return;
    }
    LinearLayout p = box(false), h = box(true);
    pad(h, 4, 5);
    p.setTag("browserSurface");
    stage.addView(p, -1, -1);
    h.setTag("webHeader");
    if (wide()) showTabStrip(p);
    p.addView(h);
    ImageView back = button("arrow_back", "Back · Hold for tab history", this::onBackPressed);
    back.setOnLongClickListener(v -> { tabHistory(t); return true; });
    put(h, back, 46, 46);
    btn(
        h,
        "arrow_forward",
        "Forward",
        () -> {
          if (t.w.canGoForward()) t.w.goForward();
        });
    SwipeArea url = new SwipeArea(null, true);
    url.setTag("webSearch");
    url.setBackground(addressSurface(card, 44));
    url.setClipToOutline(true);
    security =
        button(
            "tune",
            "Page address",
            () ->
                choose(
                    t.url,
                    new String[] {"Copy link", "Share"},
                    k -> {
                      if (k == 0) copy(t.url);
                      else share(t.url);
                    }));
    put(url, security, 42, 42);
    address = line("", 15);
    grow(url, address);
    gap(url, 9);
    tap(url, () -> search(t.url));
    url.setOnLongClickListener(
          v -> {
            choose(
                t.url,
                new String[] {"Edit address", "Copy", "Share", "Flux Share QR", "Split view"},
                i -> {
                  if (i == 0) search(t.url);
                  if (i == 1) copy(t.url);
                  if (i == 2) share(t.url);
                  if (i == 3) shareQr(t.url);
                  if (i == 4) split();
                });
            return true;
          });
    grow(h, url);
    gap(h, 6);
    if (!priv && !quick && getResources().getConfiguration().screenWidthDp>=370)
      btn(h,"auto_awesome","Flux Assist",assistant::open);
    if (wide()) btn(h,"grid_view","Split view",this::split);
    btn(
        h,
        "refresh",
        "Reload",
        () -> {
          if (t.w.getProgress() < 100) t.w.stopLoading();
          else t.w.reload();
        });
    progressBar = new LoadingLine();
    put(p, progressBar, -1, 10);
    boolean first = t.w == null;
    if (first) t.init();
    if (wide() && companion != null && companion != t && tabs.contains(companion)) {
      LinearLayout panes=box(true), primary=box(false), secondary=box(false);
      panes.setBaselineAligned(false);
      grow(p,panes);
      panes.addView(primary,new LinearLayout.LayoutParams(0,-1,1));
      gap(panes,16);
      panes.addView(secondary,new LinearLayout.LayoutParams(0,-1,1));
      grow(primary,t.w);
      attachSplit(secondary);
    } else {
      grow(p, t.w);
      attachSplit(p);
    }
    if (flag("bottomUrl", false)) {
      p.removeView(h);
      p.removeView(progressBar);
      bottomAddress(p, h);
    }
    budget.activate(t);
    t.update();
    if (first) t.w.loadUrl(sanitize(t.url));
  }

  void extensionPage(Tab t) {
    EngineTab engine=t.gecko;
    LinearLayout p=box(false),h=box(true);
    pad(h,4,5);
    p.setTag("browserSurface");
    stage.addView(p,-1,-1);
    h.setTag("webHeader");
    if(wide()) showTabStrip(p);
    boolean low=flag("bottomUrl",false);
    btn(h,"arrow_back","Back",this::onBackPressed);
    btn(h,"arrow_forward","Forward",()->{if(engine.forward)engine.goForward();});
    SwipeArea url=new SwipeArea(null,true);
    url.setTag("webSearch");
    url.setBackground(addressSurface(card, 44));
    url.setClipToOutline(true);
    security=button("extension","Extension controls",()->extensions.mozilla.controls(engine));
    security.setColorFilter(accent);
    put(url,security,44,44);
    address=line(t.url,15);
    grow(url,address); gap(url,9);
    tap(url,()->search(t.url));
    url.setOnLongClickListener(v->{choose(t.url,new String[]{"Copy","Share"},i->{if(i==0)copy(t.url);else share(t.url);});return true;});
    grow(h,url);
    btn(h,"refresh","Reload",()->{if(engine.percent<100)engine.stop();else engine.reload();});
    progressBar=new LoadingLine();
    if(!low){p.addView(h);put(p,progressBar,-1,10);}
    engine.attach(p);
    if (low) bottomAddress(p, h);
  }

  void arrangeSites() {
    boolean enabled = flag("autoGroup", true);
    Map<Tab,String> candidates = new LinkedHashMap<>();
    Map<String,Integer> counts = new HashMap<>();
    for (Tab t : tabs) {
      if (t.autoGroup) { t.group = ""; t.autoGroup = false; }
      if (!enabled || t.pinned || t.detachedGroup || !t.group.isEmpty() || !web(t.url)) continue;
      String name = site(t.url);
      candidates.put(t,name);
      counts.merge(name,1,Integer::sum);
    }
    for (Map.Entry<Tab,String> entry : candidates.entrySet()) {
      String name = entry.getValue();
      if (counts.get(name) < 2) continue;
      Tab t = entry.getKey();
      t.group = name;
      t.autoGroup = true;
      t.color = Math.floorMod(name.hashCode(), swatches.length);
    }
    if (enabled) {
      ArrayList<Tab> ordered = new ArrayList<>();
      Map<String,List<Tab>> groups = new LinkedHashMap<>();
      for (Tab t : tabs) if (t.autoGroup)
        groups.computeIfAbsent(t.group,k -> new ArrayList<>()).add(t);
      for (Tab t : tabs) {
        if (!t.autoGroup) ordered.add(t);
        else if (groups.containsKey(t.group)) ordered.addAll(groups.remove(t.group));
      }
      tabs.clear();
      tabs.addAll(ordered);
    }
  }

  void tabGrid() {
    arrangeSites();
    LinearLayout p = screen();
    p.setPadding(p.getPaddingLeft(), p.getPaddingTop(), p.getPaddingRight(), p.getPaddingBottom() + dp(76));
    LinearLayout segments = box(true);
    segments.setBackground(pill(card, 32));
    pad(segments, 4, 4);
    for (int j = 0; j < 2; j++) {
      boolean active = priv == (j == 1);
      LinearLayout segment = box(true);
      segment.setGravity(Gravity.CENTER);
      segment.setMinimumHeight(dp(46));
      if(j==1)gap(segments,4);
      segment.setSelected(active);
      segment.setBackground(BrowserMotion.segment(this,j==0,active));
      put(segment, glyph(j == 0 ? "tabs" : "incognito", active ? on : fg, 23), 23, 23);
      gap(segment, 8);
      TextView name = text(j == 0 ? "Tabs" : "Incognito", 15, active);
      name.setTextColor(active ? on : fg);
      segment.addView(name);
      if (!active)
        tap(
            segment,
            () -> {
              if (priv) {
                startActivity(
                    new Intent(this, Main.class)
                        .addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                        .putExtra("grid", true));
              } else
                startActivity(
                    new Intent(this, Private.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra("grid", true));
            });
      grow(segments, segment);
    }
    p.addView(segments);
    gap(p, 9);
    LinearLayout h = box(true);
    gap(h, 4);
    grow(h, text(tabs.size() + (tabs.size() == 1 ? " tab" : " tabs"), 20, true));
    btn(
        h,
        "grid_view",
        "Tab layout",
        () ->
            choose(
                "Tab layout",
                new String[] {"Grid", "List", "Carousel"},
                i -> {
                  prefs.edit().putInt("tabLayout", i).apply();
                  show("tabs");
                }));
    if (!priv) btn(h, "folder", "Flux Spaces", this::spaces);
    btn(h, "search", "Search tabs", this::searchTabs);
    btn(
        h,
        "more_vert",
        "Tab options",
        () -> {
          LinearLayout m = box(false);
          action(m, "folder", flag("autoGroup",true) ? "Turn off automatic groups" : "Group tabs by site", () -> {
            prefs.edit().putBoolean("autoGroup",!flag("autoGroup",true)).apply();
            show("tabs");
          });
          action(m, "add", "New tab", () -> newTab(""));
          if (!priv) action(m, "history", "Recently closed", this::recent);
          action(
              m,
              "delete",
              "Close all tabs",
              () ->
                  choose(
                      "Close all tabs?",
                      new String[] {"Close all", "Cancel"},
                      i -> {
                        if (i == 0) closeAll();
                      }));
          action(m, "settings", "Settings", () -> show("settings"));
          popup(m);
        });
    p.addView(h);
    gap(p, 8);
    TextView help = text("Hold a tab to pin, duplicate or group it", 13, false);
    help.setTextColor(muted);
    p.addView(help);
    gap(p, 10);
    LinearLayout row = null;
    int columns=wide()?Math.min(5,Math.max(3,getResources().getConfiguration().screenWidthDp/230)):2;
    int style = val("tabLayout"),
        step = Math.max(200, getResources().getConfiguration().screenWidthDp - 95);
    if (style == 2) {
      Rail rail = new Rail(step, true);
      row = rail.content;
      p.addView(rail);
      rail.post(() -> rail.scrollTo(dp(step) * tabs.indexOf(current), 0));
    }
    for (int i = 0; i < tabs.size(); i++) {
      if (style != 2 && (style == 1 || i % columns == 0)) {
        row = box(true);
        p.addView(row);
        gap(p, 12);
      } else if (style == 0) gap(row, 12);
      Tab t = tabs.get(i);
      SwipeArea tile = new SwipeArea(t);
      tile.setTag(t);
      LinearLayout top = box(true);
      GradientDrawable shape = pill(card, 19);
      if (t == current) shape.setStroke(dp(3), accent);
      tile.setBackground(shape);
      tile.setPadding(dp(5), dp(2), dp(5), dp(5));
      gap(top, 6);
      ImageView icon = new ImageView(this);
      if (t.w != null && t.w.getFavicon() != null) icon.setImageBitmap(t.w.getFavicon());
      else {
        icon.setImageResource(t.extensionMode ? iconId("extension") : t.url.isEmpty() ? R.drawable.globe : iconId("public"));
        icon.setColorFilter(muted);
      }
      put(top, icon, 20, 20);
      gap(top, 6);
      TextView name = line((t.pinned ? "★ " : "") + t.label(), 14);
      name.setTypeface(Typeface.create(Typeface.SANS_SERIF, 600, false));
      grow(top, name);
      ImageView close = button("close", "Close " + t.label(), () -> tile.dismiss(1));
      pad(close, 9, 9);
      put(top, close, 40, 42);
      tile.addView(top);
      if (!t.group.isEmpty()) {
        TextView badge = line((t.autoGroup ? "Auto · " : "") + t.group, 13);
        badge.setBackground(pill(swatches[t.color], 12));
        badge.setTextColor(Color.BLACK);
        pad(badge, 10, 3);
        tile.addView(badge);
      }
      tile.setOnLongClickListener(
          v -> {
            tabMenu(t);
            return true;
          });
      ImageView im = new ImageView(this);
      im.setBackground(pill(bg, 14));
      im.setClipToOutline(true);
      if (t.shot != null) {
        im.setScaleType(ImageView.ScaleType.CENTER_CROP);
        im.setImageBitmap(t.shot);
      } else {
        im.setImageResource(t.url.isEmpty() ? R.drawable.globe : iconId("public"));
        im.setColorFilter(muted);
        pad(im, 35, 35);
      }
      if (style != 1)
        put(
            tile,
            im,
            -1,
            Math.min(
                210, Math.max(134, (getResources().getConfiguration().screenWidthDp - 62) / 2)));
      tap(
          tile,
          () -> {
            current = t;
            if (!t.url.isEmpty()) t.atHome = false;
            resumePage();
          });
      if (style == 2) {
        put(row, tile, step - 12, -2);
        gap(row, 12);
      } else grow(row, tile);
      row.setClipChildren(false);
    }
    while (style == 0 && row != null && row.getChildCount() < columns*2-1) {
      gap(row, 12);
      grow(row, new Space(this));
    }
    LinearLayout fab = box(true);
    fab.setGravity(Gravity.CENTER);
    GradientDrawable fabShape = new GradientDrawable();
    fabShape.setColor(accent);
    fabShape.setCornerRadius(dp(16));
    fab.setBackground(fabShape);
    fab.setClipToOutline(true);
    fab.setMinimumHeight(dp(56));
    pad(fab, 20, 12);
    put(fab, glyph("add", on, 21), 21, 21);
    gap(fab, 8);
    TextView fabLabel = text("New tab", 15, true);
    fabLabel.setTextColor(on);
    fab.addView(fabLabel);
    fab.setElevation(dp(5));
    fab.setContentDescription("New tab");
    tap(fab, () -> { startFraction = .84f; newTab(""); });
    fab.setForeground(new RippleDrawable(ColorStateList.valueOf(0x33000000), null, null));
    FrameLayout.LayoutParams fabLayout =
        new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
    fabLayout.setMargins(0, 0, dp(18), dp(floating ? 92 : 18) + (floating ? bottom : 0));
    stage.addView(fab, fabLayout);
  }

  void searchTabs() {
    LinearLayout p = box(false), results = box(false);
    EditText q = input("Search open tabs", "");
    p.addView(q);
    gap(p, 10);
    p.addView(results);
    Runnable refresh =
        () -> {
          results.removeAllViews();
          String needle = q.getText().toString().trim().toLowerCase(Locale.ROOT);
          for (Tab t : tabs)
            if ((t.label() + " " + t.url).toLowerCase(Locale.ROOT).contains(needle)) {
              item(
                  results,
                  "tab",
                  t.label(),
                  t.url.isEmpty() ? "Home" : host(t.url),
                  () -> {
                    current = t;
                    if (!t.url.isEmpty()) t.atHome = false;
                    resumePage();
                  });
            }
          if (results.getChildCount() == 0) results.addView(text("No matching tabs", 15, false));
        };
    q.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

          public void onTextChanged(CharSequence s, int a, int b, int c) {}

          public void afterTextChanged(Editable e) {
            refresh.run();
          }
        });
    refresh.run();
    popup(p);
    q.requestFocus();
    modal
        .getWindow()
        .setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
  }

  void close(Tab t) {
    int index = tabs.indexOf(t);
    if (index < 0) return;
    boolean inStrip = page.equals("web") && wide();
    archive(t);
    tabs.remove(t);
    destroyTab(t);
    if (tabs.isEmpty()) {
      if (priv) finishPrivate();
      else newTab("");
    } else {
      if (current == t) current = tabs.get(inStrip ? Math.min(index,tabs.size()-1) : tabs.size()-1);
      if (inStrip) resumePage(); else show("tabs");
    }
    saveTabs();
    snackbar(t, index);
  }

  void destroyTab(Tab t) {
    if(t.gecko!=null){t.gecko.close();t.gecko=null;}
    budget.visible.remove(t);
    t.colorVersion++;
    t.themeColor = 0;
    if (t.w != null) {
      WebView old = t.w;
      t.w = null;
      if (old.getParent() != null) ((ViewGroup) old.getParent()).removeView(old);
      old.removeCallbacks(t.snapshot);
      old.setWebChromeClient(null);
      old.setWebViewClient(new WebViewClient());
      old.destroy();
    }
  }

  void closeAll() {
    closeAll(true);
  }

  void closeAll(boolean record) {
    for (Tab t : tabs) {
      if (record) archive(t);
      destroyTab(t);
    }
    tabs.clear();
    if (priv) finishPrivate();
    else newTab("");
    saveTabs();
  }

  void privateMode() {
    if (priv) {
      moveTaskToBack(true);
      return;
    }
    startActivity(
        new Intent(this, Private.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
  }

  void finishPrivate() {
    CookieManager.getInstance().removeAllCookies(null);
    WebStorage.getInstance().deleteAllData();
    finishAndRemoveTask();
  }

  void save(String title, String url) {
    remember("saved", title, url);
    toast("Saved to bookmarks");
  }

  void share(String u) {
    startActivity(
        Intent.createChooser(
            new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, u),
            "Share"));
  }

  void copy(String u) {
    getSystemService(android.content.ClipboardManager.class)
        .setPrimaryClip(ClipData.newPlainText("Link", u));
    toast(web(u)?"Link copied":"Text copied");
  }

  void download(String u, String ua, String cd, String type) {
    download(u,ua,cd,type,true);
  }

  void download(String u, String ua, String cd, String type,boolean useStandardCookies) {
    if (!web(u)) {
      toast("This download requires a direct web link");
      return;
    }
    DownloadFile file = new DownloadFile(u, cd, type, "");
    LinearLayout panel = box(false);
    panel.addView(text("Save file", 22, true));
    gap(panel, 12);
    EditText field = input("File name", file.name);
    field.setInputType(android.text.InputType.TYPE_CLASS_TEXT
        | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    field.setSingleLine(true);
    field.setSelectAllOnFocus(false);
    field.setSelection(field.length());
    panel.addView(field);
    gap(panel, 7);
    TextView detail = text(file.uncertain ? "Checking file type…" : host(u), 13, false);
    detail.setTextColor(muted);
    panel.addView(detail);
    gap(panel, 15);
    int location = val("location");
    String folder = location == 1 ? "Documents" : location == 2 ? "Downloads/Flux" : "Downloads";
    DownloadFile[] resolved = {file};
    LinearLayout save = item(panel, "download", "Save to " + folder, null, () -> {
      String name = DownloadFile.bounded(DownloadFile.clean(field.getText().toString()));
      if (name.isEmpty()) {
        field.setError("Enter a file name");
        return;
      }
      if (!name.equals(field.getText().toString())) {
        field.setText(name);
        field.setSelection(name.length());
        field.setError("Check the adjusted name and save again");
        return;
      }
      try {
        DownloadManager.Request r = new DownloadManager.Request(Uri.parse(u));
        r.setTitle(name);
        String mime = DownloadFile.typeOf(name, resolved[0].type);
        if (!mime.isEmpty()) r.setMimeType(mime);
        String cookies = useStandardCookies ? CookieManager.getInstance().getCookie(u) : null;
        if (cookies != null) r.addRequestHeader("Cookie", cookies);
        if (ua != null) r.addRequestHeader("User-Agent", ua);
        r.setDestinationInExternalPublicDir(
            location == 1 ? Environment.DIRECTORY_DOCUMENTS : Environment.DIRECTORY_DOWNLOADS,
            (location == 2 ? "Flux/" : "") + System.currentTimeMillis() + "-" + name);
        r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        long id = getSystemService(DownloadManager.class).enqueue(r);
        modal.dismiss();
        downloadPill(id, name);
        toast("Download started");
      } catch (Exception ex) {
        toast("Download could not start");
      }
    });
    action(panel, "close", "Cancel", () -> {});
    popup(panel);
    if (file.uncertain && !worker.isShutdown()) {
      Dialog dialog = modal;
      String cookie = useStandardCookies ? CookieManager.getInstance().getCookie(u) : null;
      save.setEnabled(false);
      save.setAlpha(.55f);
      Runnable enable = () -> {
        save.setEnabled(true);
        save.setAlpha(1);
        detail.setText("Unknown file type. You can add an extension before saving.");
      };
      save.postDelayed(enable, 4300);
      worker.execute(() -> {
        DownloadFile result = file.lookup(u, ua, cookie);
        runOnUiThread(() -> {
          if (isDestroyed() || modal != dialog || !dialog.isShowing() || save.isEnabled()) return;
          save.removeCallbacks(enable);
          enable.run();
          if (!result.uncertain) {
            resolved[0] = result;
            if (field.getText().toString().equals(file.name)) {
              field.setText(result.name);
              field.setSelection(field.length());
            }
            detail.setText(host(u));
          }
        });
      });
    }
  }

  void library(String key) {
    boolean saved = key.equals("saved") || key.equals("reading");
    LinearLayout p = screen(), h = header(p, saved ? "Saved" : "History");
    btn(
        h,
        "delete",
        "Clear list",
        () ->
            choose(
                "Clear this list?",
                new String[] {"Clear", "Cancel"},
                i -> {
                  if (i == 0) {
                    if ("history".equals(key)) prefs.edit().remove("freq").remove("closed").apply();
                    store(key, new JSONArray());
                    show(key);
                    screens.positions.remove(key);
                  }
                }));
    if (saved && !priv) btn(h,"lock","Encrypted sync",librarySync::open);
    if (saved) {
      LinearLayout r = box(true);
      r.setBackground(pill(nav,28));
      pad(r,4,4);
      for (String name : new String[] {"saved", "reading"}) {
        TextView v = text(name.equals("saved") ? "Bookmarks" : "Reading list", 15, true);
        if(name.equals("reading"))gap(r,4);
        boolean chosen=key.equals(name);
        v.setSelected(chosen);
        v.setTextColor(chosen?on:fg);
        v.setBackground(BrowserMotion.segment(this,name.equals("saved"),chosen));
        v.setGravity(Gravity.CENTER);
        pad(v, 3, 12);
        tap(v, () -> { if(!chosen)show(name); });
        grow(r, v);
      }
      p.addView(r);
      gap(p, 12);
    }
    JSONArray a = list(key);
    if (a.length() == 0 && saved) {
      boolean reading=key.equals("reading");
      LinearLayout empty=box(false);
      empty.setGravity(Gravity.CENTER);
      pad(empty,18,24);
      empty.setBackground(pill(card,28));
      ImageView mark=glyph(reading?"schedule":"bookmark",on,28);
      BrowserMotion.badge(this,mark,accent,!reading);
      pad(mark,15,15);
      put(empty,mark,64,64);
      gap(empty,14);
      empty.addView(text(reading?"Read it later":"Keep a page handy",20,true));
      gap(empty,6);
      TextView tip=text(reading?"Pages added to your reading list appear here.":"Open a page and choose Save from the menu.",15,false);
      tip.setGravity(Gravity.CENTER);
      empty.addView(tip);
      p.addView(empty);
    } else if(a.length()==0)p.addView(text("Nothing here yet",16,false));
    libraryChunk(key, p, a, 0);
  }

  void libraryChunk(String key, LinearLayout p, JSONArray a, int start) {
    boolean saved = !"history".equals(key);
    int limit = 48;
    if (start == 0 && screens.positions.containsKey(key)) {
      int wanted = screens.positions.get(key).row / 2 + 8;
      limit = Math.max(48, ((wanted + 47) / 48) * 48);
    }
    final int end = Math.min(start + limit, a.length());
    for (int i = start; i < end; i++) {
      int k = i;
      JSONArray row = a.optJSONArray(i);
      String u = row.optString(1), title = row.optString(0);
      LinearLayout b =
          item(
              p,
              saved ? "bookmark" : "history",
              title,
              host(u)
                  + "  ·  "
                  + android.text.format.DateUtils.getRelativeTimeSpanString(row.optLong(2)),
              () -> openLink(u));
      btn(
          b,
          "more_vert",
          "Options",
          () ->
              choose(
                  title,
                  new String[] {"Open in new tab", "Pin to home", "Share", "Remove"},
                  which -> {
                    if (which == 0) newTab(u);
                    if (which == 1) pin(title, u);
                    if (which == 2) share(u);
                    if (which == 3) {
                      a.remove(k);
                      if ("history".equals(key)) removeVisits(u);
                      store(key, a);
                      show(key);
                    }
                  }));
    }
    if (end < a.length()) {
      TextView more = text("Show more  ·  " + (a.length() - end) + " remaining", 15, true);
      more.setGravity(Gravity.CENTER);
      more.setBackground(pill(selected, 24));
      tap(
          more,
          () -> {
            p.removeView(more);
            libraryChunk(key, p, a, end);
          });
      put(p, more, -1, 48);
    }
  }

  String menuParent = "home";

  void menu() {
    if ("menu".equals(page)) return;
    menuParent = switch (page) {
      case "home", "web", "saved", "reading", "history", "tabs", "watch" -> page;
      default -> screens.browser();
    };
    show("menu");
  }

  void runMenuAction(Runnable job) {
    // Page tools such as Find and Split need the live browser surface attached.
    if ("web".equals(menuParent) && "web".equals(screens.browser())) show("web");
    job.run();
  }

  void menuScreen() {
    LinearLayout p = screen();
    header(p, "Menu");
    Tab t = current;
    boolean fromWeb = "web".equals(menuParent) && "web".equals(screens.browser());
    boolean browsing = fromWeb && t.w != null && !t.extensionMode;
    boolean extensionPage = fromWeb && t.gecko!=null && t.extensionMode;
    if(extensionPage) {
      shortcuts(p,new String[]{"bookmark","share","link","refresh"},new String[]{"Save","Share","Copy link","Reload"},
        new Runnable[]{()->save(t.label(),t.url),()->share(t.url),()->copy(t.url),()->t.gecko.reload()});
    } else if (browsing) {
      shortcuts(
          p,
          new String[] {"bookmark", "share", "link", "refresh"},
          new String[] {"Save", "Share", "Copy link", "Reload"},
          new Runnable[] {
            () -> save(t.label(), t.url), () -> share(t.url), () -> copy(t.url), () -> t.w.reload()
          });
    } else {
      shortcuts(
          p,
          new String[] {"add", "tabs", "bookmark", "search"},
          new String[] {"New tab", "Tabs", "Saved", "Search"},
          new Runnable[] {
            () -> newTab(""), () -> show("tabs"), () -> show("saved"), () -> search("")
          });
    }
    LinearLayout group = box(false);
    p.addView(group);
    menuRow(
        group,
        priv ? "tabs" : "incognito",
        priv ? "Return to regular tabs" : "Incognito tabs",
        this::privateMode);
    if (priv) menuRow(group, "close", "Close private session", this::closeAll);
    else menuRow(group, "history", "History", () -> show("history"));
    if (!priv && !quick) menuRow(group,"extension","Extensions",extensions::open);
    if(extensions.mozilla.available()) {
      if(extensionPage) menuRow(group,"tune","Add-on controls",()->extensions.mozilla.controls(t.gecko));
      if(browsing || extensionPage) menuRow(group,"open_in_new",extensionPage?"Open in standard tab":"Open in extension tab",()->engineCopy(!extensionPage));
      else menuRow(group,"open_in_new","New extension tab",this::newExtensionTab);
    }
    menuRow(group, "apps", "Flux tools", this::tools);
    if (!priv)
      menuRow(
          group, "star", "Football  ·  " + primaryClub().name, () -> openFootball(primaryClub()));
    menuRow(group, "download", "Downloads", this::downloads);
    menuRow(group, "qr_code_scanner", "Scan QR code", this::scan);
    if (browsing) {
      if (!priv) menuRow(group, "open_in_new", "Open in Chrome", () -> chrome(t.url));
      gap(p, 13);
      LinearLayout webTools = box(false);
      p.addView(webTools);
      if (!priv && !quick) {
        menuRow(webTools, "auto_awesome", "Flux Assist", assistant::open);
        menuRow(webTools, "person", "Open in another profile", () -> accounts.open(t.url));
      }
      if (!priv) menuRow(webTools, "tune", "Site settings", () -> sitePanel(t));
      menuRow(webTools, "shield", "Privacy dashboard", this::dashboard);
      menuRow(webTools, "text_fields", "Flux Focus", () -> reader(t));
      if (!quick) menuRow(webTools, "grid_view", "Split view", this::split);
      menuRow(webTools, "qr_code_scanner", "Flux Share QR", () -> shareQr(t.url));
      if (!priv) menuRow(webTools, "home", "Add to launcher", () -> installSite(t));
      menuRow(webTools, "fullscreen", "Immersive mode", this::immersive);
      menuRow(webTools, "language", "Translate", () -> translate(t.url));
      if (!priv)
        menuRow(
            webTools,
            "camera",
            "Screenshot",
            () ->
                choose(
                    "Save to Pictures/Flux",
                    new String[] {"Visible area", "Full page"},
                    i -> capturePage(t.w, i == 1)));
      menuRow(webTools, "find_in_page", "Find in page", this::find);
      menuRow(
          webTools,
          "desktop_windows",
          "Desktop site",
          () -> {
            useDesktop(t, t.url, !t.desktop);
            if (!priv) prefs.edit().putBoolean("desktop:" + site(t.url), t.desktop).apply();
            t.w.reload();
          });
      menuRow(webTools, "push_pin", "Pin to home", () -> pin(host(t.url), t.url));
      menuRow(
          webTools,
          "bookmark",
          "Add to reading list",
          () -> {
            remember("reading", t.label(), t.url);
            toast("Added to reading list");
          });
      menuRow(
          webTools,
          "print",
          "Print or save PDF",
          () -> {
            try {
              getSystemService(PrintManager.class)
                  .print("Flux", t.w.createPrintDocumentAdapter(t.label()), null);
            } catch (Exception ex) {
              toast("Print service unavailable");
            }
          });
    }
    gap(p, 13);
    LinearLayout options = box(false);
    p.addView(options);
    if (!browsing && !extensionPage && !priv) menuRow(options, "edit", "Edit shortcuts", this::editPins);
    menuRow(options, "palette", "Appearance", () -> show("appearance"));
    menuRow(options, "settings", "Settings", () -> show("settings"));
  }

  void find() {
    WebView w = current.w;
    LinearLayout h = box(true);
    EditText e = input("Find in page", "");
    grow(h, e);
    TextView count = text("", 12, false);
    h.addView(count);
    w.setFindListener((i, n, done) -> count.setText(n == 0 ? "0" : (i + 1) + "/" + n));
    e.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

          public void afterTextChanged(Editable s) {
            w.findAllAsync(s.toString());
          }

          public void onTextChanged(CharSequence s, int a, int b, int c) {}
        });
    btn(h, "arrow_upward", "Previous", () -> w.findNext(false));
    btn(h, "arrow_downward", "Next", () -> w.findNext(true));
    btn(
        h,
        "close",
        "Close",
        () -> {
          w.clearMatches();
          w.setFindListener(null);
          ((ViewGroup) h.getParent()).removeView(h);
        });
    LinearLayout parent = (LinearLayout) w.getParent();
    if (parent.findViewWithTag("find") != null) return;
    h.setTag("find");
    parent.addView(h, Math.min(1,parent.getChildCount()));
    e.requestFocus();
    getSystemService(InputMethodManager.class).showSoftInput(e, InputMethodManager.SHOW_IMPLICIT);
  }

  int tint(int a, int b, float f) {
    return Color.rgb(
        Math.round(Color.red(a) * (1 - f) + Color.red(b) * f),
        Math.round(Color.green(a) * (1 - f) + Color.green(b) * f),
        Math.round(Color.blue(a) * (1 - f) + Color.blue(b) * f));
  }

  class MdSwitch extends CompoundButton {
    float pos;
    Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    android.animation.ValueAnimator motion;

    MdSwitch() {
      super(Main.this, null, 0);
      setButtonDrawable((Drawable) null);
      setBackground(null);
      setClickable(true);
      setFocusable(true);
    }

    public CharSequence getAccessibilityClassName() {
      return "android.widget.Switch";
    }

    protected void onMeasure(int w, int h) {
      setMeasuredDimension(resolveSize(dp(52), w), resolveSize(dp(48), h));
    }

    public void setChecked(boolean value) {
      if (isChecked() == value) return;
      super.setChecked(value);
      if (motion != null) motion.cancel();
      float dest = isChecked() ? 1 : 0;
      if (!isLaidOut() || !android.animation.ValueAnimator.areAnimatorsEnabled()) {
        pos = dest;
        invalidate();
        return;
      }
      motion = android.animation.ValueAnimator.ofFloat(pos, dest);
      motion.setDuration(ms(230));
      motion.setInterpolator(new android.view.animation.PathInterpolator(.2f, 0, 0, 1));
      motion.addUpdateListener(
          a -> {
            pos = (float) a.getAnimatedValue();
            invalidate();
          });
      motion.start();
    }

    protected void onDraw(Canvas c) {
      float d = getResources().getDisplayMetrics().density;
      c.save();
      c.translate(getWidth() / 2f, getHeight() / 2f);
      c.scale(isLayoutRtlCompat() ? -d : d, d);
      ink.setColor(tint(tint(card, muted, .68f), accent, pos));
      c.drawRoundRect(-26, -16, 26, 16, 16, 16, ink);
      ink.setColor(tint(nav, accent, pos));
      c.drawRoundRect(-24, -14, 24, 14, 14, 14, ink);
      ink.setColor(tint(muted, on, pos));
      c.drawCircle(-10 + 20 * pos, 0, isPressed() ? 13 : 8 + 4 * pos, ink);
      c.restore();
    }

    boolean isLayoutRtlCompat() {
      return getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
    }
  }

  void setting(LinearLayout p, String title, String k, boolean def) {
    MdSwitch sw = new MdSwitch();
    sw.setChecked(flag(k, def));
    sw.setContentDescription(title);
    sw.setTag("switch-" + k);
    LinearLayout row = item(p, null, title, null, sw::toggle);
    pad(row, 14, 4);
    gap(row, 8);
    row.addView(sw);
    row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    sw.setOnCheckedChangeListener(
        (button, value) -> {
          prefs.edit().putBoolean(k, value).apply();
          if (k.equals("boost") && !quick) budget.schedule();
          if (k.equals("js") || k.equals("cookies") || k.equals("webDark")) applyWeb();
          if ((editing && k.startsWith("widget")) || k.equals("clubColor")
              || (k.equals("matchCard") || k.equals("pinHeading") || k.equals("latestHeading"))
                  && editing
              || k.equals("dynamic")
              || k.equals("float")
              || k.equals("labels")
              || k.equals("pinContainer")
              || k.equals("pinNames")
              || k.equals("themed")
              || k.equals("addPin")) {
            palette();
            show(page);
          }
        });
  }

  void darkSite(WebSettings s) {
    if (Build.VERSION.SDK_INT >= 33) s.setAlgorithmicDarkeningAllowed(flag("webDark", false));
    else
      s.setForceDark(
          flag("webDark", false) ? WebSettings.FORCE_DARK_ON : WebSettings.FORCE_DARK_OFF);
  }

  String domainOf(String u) {
    return web(u) ? Uri.parse(u).getHost().toLowerCase(Locale.ROOT) : "";
  }

  boolean siteFlag(String domain, String key, boolean fallback) {
    return priv || domain.isEmpty() ? fallback : flag("site:"+domain+"/"+key, fallback);
  }

  void applySite(Tab t, String u) {
    if (t.w == null) return;
    String d = domainOf(u);
    t.activeHost = d;
    WebSettings s = t.w.getSettings();
    s.setJavaScriptEnabled(siteFlag(d,"js",flag("js",true)));
    s.setLoadsImagesAutomatically(siteFlag(d,"images",true));
    CookieManager.getInstance().setAcceptThirdPartyCookies(t.w,
        !priv && siteFlag(d,"cookies",flag("cookies",false)));
    int zoom = priv ? 0 : val("site:"+d+"/zoom");
    s.setTextZoom(zoom == 0 ? 100 + val("zoom")*10 : zoom);
  }

  void refreshDomain(String d) {
    for(Tab tab:tabs) if(tab.gecko!=null && domainOf(tab.url).equals(d)) {
      tab.gecko.settings(tab.url);
      tab.gecko.reload();
    }
    for (Tab tab : tabs) if (tab.w != null && domainOf(tab.url).equals(d)) {
      applySite(tab,tab.url);
      tab.w.reload();
    }
  }

  void sitePanel(Tab t) {
    String d = domainOf(t.url);
    if (priv || d.isEmpty()) return;
    LinearLayout p = box(false);
    p.addView(text("Site settings",23,true));
    p.addView(text(d,16,false));
    gap(p,12);
    String base = "site:"+d+"/";
    String[] labels = {"JavaScript","Load images","Third-party cookies","Block ads and trackers"};
    String[] keys = {"js","images","cookies","block"};
    for (int i=0;i<keys.length;i++) {
      String key = keys[i], label = labels[i];
      boolean def = key.equals("images") || flag(key,!key.equals("cookies"));
      boolean active = siteFlag(d,key,def);
      item(p,"tune",label,(active ? "On" : "Off") + (prefs.contains(base+key) ? " · Custom" : " · Default"),
          () -> choose(label,new String[]{"Use default","On","Off"},choice -> {
            SharedPreferences.Editor e = prefs.edit();
            if (choice==0) e.remove(base+key); else e.putBoolean(base+key,choice==1);
            e.apply();
            refreshDomain(d);
            if (d.equals(domainOf(t.url))) sitePanel(t);
          }));
    }
    int z = val(base+"zoom");
    item(p,"text_fields","Text size",z==0 ? "Default" : z+"%", () ->
        choose("Text size",new String[]{"Default","85%","100%","115%","130%","150%"},i -> {
          prefs.edit().putInt(base+"zoom",new int[]{0,85,100,115,130,150}[i]).apply();
          refreshDomain(d);
          if (d.equals(domainOf(t.url))) sitePanel(t);
        }));
    action(p,"refresh","Restore site defaults",() -> {
      SharedPreferences.Editor e = prefs.edit();
      for (String k : prefs.getAll().keySet()) if (k.startsWith(base)) e.remove(k);
      e.apply();
      refreshDomain(d);
      toast("Site defaults restored");
    });
    popup(p);
  }

  void applyWeb() {
    for (Tab t : tabs)
      if(t.gecko!=null) t.gecko.settings(t.url);
      else if (t.w != null) {
        darkSite(t.w.getSettings());
        applySite(t,t.url);
      }
  }

  void select(LinearLayout p, String n, String name, String k, String[] values) {
    item(
        p,
        n,
        name,
        values[val(k)],
        () ->
            choose(
                name,
                values,
                i -> {
                  prefs.edit().putInt(k, i).apply();
                  if (k.equals("pinSize")) prefs.edit().remove("customSize").apply();
                  if (k.equals("searchStyle")) prefs.edit().remove("searchH").apply();
                  palette();
                  if (k.equals("zoom")) applyWeb();
                  show(page);
                }));
  }

  void settings() {
    LinearLayout p = screen();
    btn(header(p, "Settings"), "search", "Search settings", () -> new SettingFinder(this).open());
    if (!priv) {
      LinearLayout personal = box(true);
      personal.setBackground(pill(selected,30));
      pad(personal,16,18);
      put(personal,avatar(48),48,48);
      gap(personal,14);
      LinearLayout name = box(false);
      name.addView(text("Browser profiles",19,true));
      name.addView(line(accounts.name(profileId),15));
      grow(personal,name);
      put(personal,glyph("chevron_right",fg,22),24,24);
      tap(personal,this::profiles);
      p.addView(personal);
      gap(p,10);
      item(p,"lock","Encrypted sync",prefs.contains("syncDoc")?"Linked library · Sync now":"Bookmarks and reading list",librarySync::open);
      item(p,"auto_awesome","Flux Assist","Page summaries and AI questions",assistant::open);
      item(p,"extension","Extensions","Shop, install and manage add-ons",extensions::open);
      gap(p,18);
    }
    item(p, "apps", "Flux options", "Lens, privacy, media and downloads", () -> show("extras"));
    select(p, "search", "Search engine", "engine", engines);
    if (!priv) item(p, "download", "Updates and changelog", installedVersion(false), () -> show("updates"));
    if (!priv) item(p, "star", "My football", "Follow teams and leagues", this::manageTeams);
    if (!priv) item(p, "folder", "Import or export", "Bookmarks and settings", this::backup);
    if (!priv)
      item(
          p,
          "open_in_new",
          "Chrome transfer",
          "Import history and bookmarks or export bookmarks",
          this::chromeTools);
    item(p, "palette", "Appearance", "Theme, icons and navigation", () -> show("appearance"));
    select(
        p,
        "text_fields",
        "Web text size",
        "zoom",
        new String[] {"100%", "110%", "120%", "130%", "140%", "150%"});
    item(
        p,
        "open_in_browser",
        "Default browser",
        "Android default apps",
        () -> {
          try {
            startActivity(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
          } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
          }
        });
    gap(p, 14);
    if (!priv) {
      setting(p, "Show frequently visited sites", "frequent", true);
      setting(p, "Restore tabs on startup", "restore", true);
      setting(p, "Show Discover feed", "feed", true);
      item(
          p,
          "tune",
          "Customize Discover",
          "Reorder news pills and choose For you topics",
          this::topics);
      item(p, "filled_star", "News team", newsClub().name + "  ·  Discover", this::chooseNewsTeam);
    }
    gap(p, 15);
    p.addView(text("Privacy and site data", 19, true));
    gap(p, 10);
    setting(p, "Block ads and trackers", "block", true);
    setting(p, "Dark websites", "webDark", false);
    setting(p, "Allow JavaScript", "js", true);
    if (!priv) setting(p, "Allow third-party cookies", "cookies", false);
    item(
        p,
        "delete",
        "Clear browsing data",
        "Closes tabs and clears history, cookies and cache",
        () ->
            choose(
                "Clear browsing data?",
                new String[] {"Clear data", "Cancel"},
                i -> {
                  if (i != 0) return;
                  WebView tmp = new WebView(this);
                  tmp.clearCache(true);
                  tmp.clearHistory();
                  tmp.destroy();
                  WebStorage.getInstance().deleteAllData();
                  CookieManager.getInstance().removeAllCookies(null);
                  WebViewDatabase.getInstance(this).clearHttpAuthUsernamePassword();
                  extensions.mozilla.clear();
                  generation++;
                  if (!priv) {
                    prefs
                        .edit()
                        .remove("recovery")
                        .remove("dismissed")
                        .remove("history")
                        .remove("closed")
                        .remove("tabInfo")
                        .remove("freq")
                        .remove("session")
                        .apply();
                    SharedPreferences.Editor clean = prefs.edit();
                    for (String k : prefs.getAll().keySet())
                      if (k.startsWith("read:") || k.startsWith("minutes:")
                          || k.startsWith("interest:")
                          || k.startsWith("site:") || k.startsWith("grant:")) clean.remove(k);
                    resetStats();
                    clean.apply();
                    for (String file : fileList())
                      if ((file.startsWith(prefix() + "site-") && file.endsWith(".png"))
                          || file.startsWith(prefix() + "news-image-"))
                        deleteFile(file);
                    for (int k = 0; k < News.topics.length; k++)
                      prefs
                          .edit()
                          .remove("stories" + k)
                          .remove("feedCache" + k)
                          .remove("updated" + k)
                          .apply();
                    for (int k = 1; k <= 4; k++)
                      prefs.edit().remove("watchCache" + k).remove("watchUpdated" + k).apply();
                  }
                  images.evictAll();
                  screens.previews.evictAll();
                  closeAll(false);
                }));
    gap(p, 14);
    p.addView(text(installedVersion(false) + "   ·   Android System WebView", 14, true));
    p.addView(
        text(
            "Discover uses RSS from Android Central, PC Gamer, TheGamer, Android Police, PCGamesN,"
                + " GamesRadar+, BBC, Variety and The Guardian. Material Symbols by Google. Shortcut marks"
                + " from Simple Icons. QR decoding by ZXing. Additional topics via Google News"
                + " RSS.",
            13,
            false));
  }

  final String[] labels = {
    "Home",
    "Saved",
    "New tab",
    "Tabs",
    "Menu",
    "AI Mode",
    "Incognito",
    "Downloads",
    "History",
    "Search",
    "Settings",
    "Reading",
    "Scan QR",
    "Google Lens",
    "Gemini",
    "Watch"
  };
  final String[] symbols = {
    "home",
    "bookmark",
    "add",
    "tab",
    "flux_menu",
    "ai_search",
    "incognito",
    "download",
    "history",
    "search",
    "settings",
    "bookmark",
    "qr_code_scanner",
    "manage_search",
    "gemini",
    "movie"
  };
  static final int MATCH_SHORTCUT = 16;
  final int[] homePillIds = {5, 6, 7, 8, 1, 11, 12, 13, 15, MATCH_SHORTCUT};
  final String[] homePillNames = {
    "AI Mode", "Incognito", "Downloads", "History", "Saved", "Reading", "Scan QR",
    "Google Lens", "Watch", "Matches"
  };
  boolean newMotion;
  float startFraction = .5f;
  long lastHome;

  void command(int id) {
    switch (id) {
      case 0:
        long now = SystemClock.uptimeMillis();
        if (now - lastHome < 450 && stage.getChildAt(0) instanceof ScrollView)
          ((ScrollView) stage.getChildAt(0)).smoothScrollTo(0, 0);
        else if (!page.equals("home")) show("home");
        lastHome = now;
        break;
      case 1:
        show("saved");
        break;
      case 2:
        newTab("");
        break;
      case 3:
        show("tabs");
        break;
      case 4:
        menu();
        break;
      case 5:
        openWebShortcut(WebDestination.AI, AI_URL);
        break;
      case 6:
        privateMode();
        break;
      case 7:
        downloads();
        break;
      case 8:
        if (priv) toast("Private history is off");
        else show("history");
        break;
      case 9:
        search("");
        break;
      case 10:
        show("settings");
        break;
      case 11:
        show("reading");
        break;
      case 12:
        scan();
        break;
      case 14:
        if (val("geminiTarget") == 1)
          openWebShortcut(WebDestination.GEMINI, WebDestination.GEMINI_URL);
        else launchCompanion("com.google.android.apps.bard", "Gemini");
        break;
      case 15:
        show("watch");
        break;
      case 13:
        lens();
        break;
    }
  }

  int[] order(String k, int n) {
    JSONArray a = list(k);
    int[] out = new int[n];
    boolean[] used = new boolean[n];
    int j = 0;
    for (int i = 0; i < a.length(); i++) {
      int id = a.optInt(i, -1);
      if (id >= 0 && id < n && !used[id]) {
        out[j++] = id;
        used[id] = true;
      }
    }
    for (int i = 0; i < n; i++) if (!used[i]) out[j++] = i;
    return out;
  }

  void arrange(String key, String[] names) {
    LinearLayout p = box(false);
    p.addView(text("Hold and drag to reorder", 20, true));
    gap(p, 12);
    LinearLayout rows = box(false);
    p.addView(rows);
    for (int id : order(key, names.length)) {
      LinearLayout row = box(true);
      row.setTag(id);
      row.setBackground(pill(card, 16));
      pad(row, 8, 2);
      grow(row, line(names[id], 15));
      btn(row, "arrow_upward", "Move up", () -> shift(rows, key, row, rows.indexOfChild(row) - 1));
      btn(
          row,
          "arrow_downward",
          "Move down",
          () -> shift(rows, key, row, rows.indexOfChild(row) + 1));
      row.setOnLongClickListener(
          v ->
              v.startDragAndDrop(
                  ClipData.newPlainText("order", ""), new View.DragShadowBuilder(v), v, 0));
      row.setOnDragListener(
          (v, e) -> {
            if (!(e.getLocalState() instanceof View)
                || ((View) e.getLocalState()).getParent() != rows) return false;
            if (e.getAction() == DragEvent.ACTION_DROP)
              shift(rows, key, (View) e.getLocalState(), rows.indexOfChild(v));
            return true;
          });
      rows.addView(row);
    }
    action(p, "check", "Done", () -> show(page));
    popup(p);
  }

  void shift(LinearLayout rows, String key, View v, int to) {
    if (to < 0 || to >= rows.getChildCount()) return;
    rows.removeView(v);
    rows.addView(v, to);
    JSONArray a = new JSONArray();
    for (int i = 0; i < rows.getChildCount(); i++) a.put(rows.getChildAt(i).getTag());
    store(key, a);
    enter(v, 5, 0);
  }

  class Rail extends HorizontalScrollView {
    int step;
    boolean carousel;
    LinearLayout content;

    Rail(int width, boolean style) {
      super(Main.this);
      step = dp(width);
      carousel = style;
      setHorizontalScrollBarEnabled(false);
      content = box(true);
      addView(content);
      if (style) post(this::effect);
    }

    Runnable snap =
        () -> {
          if (step > 0) smoothScrollTo(Math.round(getScrollX() / (float) step) * step, 0);
        };

    public boolean dispatchTouchEvent(MotionEvent e) {
      if (e.getActionMasked() == 0) removeCallbacks(snap);
      boolean result = super.dispatchTouchEvent(e);
      if (step > 0 && e.getActionMasked() == 1) postDelayed(snap, 145);
      return result;
    }

    protected void onScrollChanged(int x, int y, int ox, int oy) {
      super.onScrollChanged(x, y, ox, oy);
      if (carousel) effect();
    }

    void effect() {
      if (content == null) return;
      for (int i = 0; i < content.getChildCount(); i++) {
        View v = content.getChildAt(i);
        float distance =
            Math.min(v.getRight() - getScrollX(), getWidth() + getScrollX() - v.getLeft());
        float s = .73f + .27f * Math.max(0, Math.min(1, distance / step));
        v.setScaleX(s);
        v.setScaleY(s);
        v.setAlpha(s);
      }
    }
  }

  int pinSize() {
    return new int[] {52, 44, 60}[val("pinSize")];
  }

  Drawable pinShape() {
    int style = val("pinShape");
    int tileColor = flag("pinContainer", false) ? tint(card, accent, dark ? .13f : .055f) : card;
    if (style != 3) return pill(tileColor, new int[] {19, 60, 14, 0}[style]);
    Path path = new Path();
    for (int i = 0; i <= 180; i++) {
      double a = i * Math.PI / 90, r = 47 + 3 * Math.cos(8 * a);
      float x = 50 + (float) (r * Math.cos(a)), y = 50 + (float) (r * Math.sin(a));
      if (i == 0) path.moveTo(x, y);
      else path.lineTo(x, y);
    }
    path.close();
    ShapeDrawable d =
        new ShapeDrawable(new android.graphics.drawable.shapes.PathShape(path, 100, 100));
    d.getPaint().setColor(tileColor);
    return d;
  }

  void preview(LinearLayout p) {
    LinearLayout demo = box(false);
    pad(demo, 12, 10);
    demo.setBackground(pill(nav, 23));
    LinearLayout header = box(true);
    TextView word = text(val("logo") == 0 ? "flux" : val("logo") == 1 ? "●" : "", 20, true);
    if (val("reach") > 0) {
      gap(demo, 14 * val("reach"));
      gap(header, 30);
      word.setGravity(Gravity.CENTER);
    }
    grow(header, word);
    FrameLayout head = new FrameLayout(this);
    head.addView(avatar(23), new FrameLayout.LayoutParams(dp(23), dp(23), Gravity.CENTER));
    if (val("ring") != 3) head.addView(new ProfileRing(), -1, -1);
    put(header, head, 30, 30);
    demo.addView(header);
    gap(demo, 8);
    TextView search = line("   Search the web", 14);
    search.setBackground(searchSurface(tint(card,accent,.1f), val("homeSearchShape")==1, searchHeight()-15));
    search.setTextColor(fg);
    if (!flag("lower", false) || val("reach") != 0) put(demo, search, -1, searchHeight() - 15);
    LinearLayout pins = box(false);
    renderPins(pins);
    gap(demo, 8);
    demo.addView(pins);
    if (flag("lower", false) && val("reach") == 0) put(demo, search, -1, searchHeight() - 15);
    p.addView(demo);
    gap(p, 12);
  }

  void opt(LinearLayout p, String title, String key, String... choices) {
    select(p, null, title, key, choices);
  }

  Map<String, ?> previewState;

  void resetPreview() {
    if (previewState == null) return;
    SharedPreferences.Editor ed = prefs.edit();
    for (String key : prefs.getAll().keySet())
      if (key.matches(
          "homeSearchShape|navSearchShape|navSearchSize|siteColors|widget[4-6]|pinHeading|latestHeading|pinContainer|geminiTarget|weatherApp|matchSize|matchTheme|googleMark|weatherPosition|matchPill|matchBesidePins|pinMatchPane|stroke|period|gradient|photoBlur|brightness|overlay|offset|homeClock|homeDate|homeWeather|weatherCity|matchCard|wordFont|wordSize|weight|waveMode|searchH|searchWidth|searchOpacity|scanButton|voiceButton|sectionGap|autoAddress|indicator|badge|customSize|reach|pinSize|pinShape|pinLayout|pinNames|addPin|themed|theme|dynamic|ink|ring|roundness|backdrop|logo|searchStyle|lower|sections|pill[0-9]+|shortcutPillOrder|labels|autoHide|bottomUrl|width|float|nav[0-4]")) {
        Object old = previewState.get(key);
        if (old instanceof Boolean) ed.putBoolean(key, (boolean) old);
        else if (old instanceof String) ed.putString(key, (String) old);
        else if (old instanceof Integer) ed.putInt(key, (int) old);
        else ed.remove(key);
      }
    ed.apply();
    palette();
    show("appearance");
  }

  int studioPage;

  int searchHeight() {
    return num("searchH", new int[] {64, 56, 48}[val("searchStyle")]);
  }

  void appearance() {
    LinearLayout p = screen();
    LinearLayout h = header(p, studioPage == 0 ? "Appearance" : sections[studioPage - 1]);
    h.getChildAt(0).setOnClickListener(v -> onBackPressed());
    if (studioPage <= 3) preview(p);
    if (studioPage > 0 && studioPage <= 4) {
      btn(h, "restart_alt", "Undo appearance changes", this::resetPreview);
      btn(
          h,
          "check",
          "Keep changes",
          () -> {
            previewState = null;
            studioPage = 0;
            show("appearance");
          });
    }
    if (studioPage == 0) {
      String[] icons = {"palette", "push_pin", "home", "apps", "tabs", "tune", "auto_awesome"};
      String[] desc = {
        "Wallpaper, accent, corners and profile",
        "Grid, horizontal scroll or carousel",
        "Search, shortcuts and section order",
        "Buttons, gestures and address bar",
        "Layout, groups and automatic closing",
        "Cards, topics and RSS sources",
        "Speed, springs and feedback"
      };
      for (int j = 0; j < sections.length; j++) {
        int k = j + 1;
        item(
            p,
            icons[j],
            sections[j],
            desc[j],
            () -> {
              previewState = new HashMap<>(prefs.getAll());
              studioPage = k;
              show("appearance");
            });
      }
    } else if (studioPage == 1) {
      opt(p, "Theme", "theme", "System", "Light", "Dark", "AMOLED");
      if (Build.VERSION.SDK_INT >= 31) setting(p, "Dynamic color", "dynamic", true);
      item(
          p,
          "palette",
          "Custom accent",
          prefs.getString("ink", "Automatic"),
          () ->
              prompt(
                  "Accent • #RRGGBB or blank",
                  prefs.getString("ink", ""),
                  s -> {
                    if (!s.isEmpty() && !s.matches("#[a-fA-F0-9]{6}")) {
                      toast("Use #RRGGBB");
                      return;
                    }
                    prefs.edit().putString("ink", s).apply();
                    palette();
                    show(page);
                  }));
      opt(p, "Profile ring", "ring", "Dynamic", "Blue gradient", "Solid", "Off");
      opt(p, "Corners", "roundness", "Default", "Soft square", "Extra round");
      opt(p, "Background", "backdrop", "System color", "Wallpaper", "Custom photo", "AMOLED");
      item(p, "photo_camera", "Choose background photo", null, () -> pick(71));
      slider(p, "Ring thickness", "stroke", 4, 16, 11, "");
      slider(p, "Rotation period", "period", 4, 45, 18, " s");
      opt(p, "Gradient", "gradient", "Soft arc", "Alternating");
      slider(p, "Background blur", "photoBlur", 0, 40, 0, "");
      slider(p, "Brightness", "brightness", 30, 140, 100, "%");
      slider(p, "Tint opacity", "overlay", 0, 95, 60, "%");
    } else if (studioPage == 2) {
      opt(p, "Layout", "pinLayout", "Grid", "Horizontal scroll", "Carousel");
      setting(p, "Background container", "pinContainer", false);
      opt(p, "Icon size", "pinSize", "Medium", "Small", "Large");
      opt(p, "Icon shape", "pinShape", "Squircle", "Circle", "Rounded square", "Flower");
      setting(p, "Website names", "pinNames", true);
      setting(p, "Show Add button", "addPin", true);
      setting(p, "Themed shortcuts", "themed", true);
      p.addView(text("Original icons appear after visiting a site that provides one.", 13, false));
    } else if (studioPage == 3) {
      shapeChoice(p,"Home search shape","homeSearchShape",false);
      if (!flag("matchBesidePins", true)) setting(p, "Show Pinned heading", "pinHeading", true);
      setting(p, "Show Latest headlines heading", "latestHeading", true);
      gap(p, 10);
      opt(
          p,
          "Header position",
          "reach",
          "Top left",
          "Centered • balanced",
          "Centered • extra reach",
          "Centered • high",
          "Custom");
      if (val("reach") == 4) slider(p, "Center from top", "offset", 12, 40, 20, "%");
      opt(p, "Search field", "searchStyle", "Expressive", "Classic", "Compact");
      if (val("reach") == 0) setting(p, "Bottom search field", "lower", false);
      else
        p.addView(
            text(
                "The search field follows the centered logo. Choose Top left to dock it at the"
                    + " bottom.",
                13,
                false));
      opt(p, "Flux logo", "logo", "Full", "Icon only", "Hidden");
      item(p, "edit", "Edit home layout", "Drag sections or adjust their size", this::openEditor);
      setting(p, "Clock", "homeClock", false);
      setting(p, "Date", "homeDate", false);
      setting(p, "Weather", "homeWeather", false);
      setting(p, "Open Weather Today on tap", "weatherApp", false);
      opt(
          p,
          "Weather position",
          "weatherPosition",
          "With clock and date",
          "Beside profile",
          "Top left • Pulse beside it");
      item(
          p,
          "public",
          "Weather city",
          prefs.getString("weatherCity", "Choose city for Open-Meteo"),
          this::weatherCity);
      item(
          p,
          "star",
          "My football",
          primaryClub().name + "  ·  Teams and leagues",
          this::manageTeams);
      setting(p, "Next match card", "matchCard", false);
      setting(p, "Matches beside Pinned", "matchBesidePins", true);
      opt(p, "Match card size", "matchSize", "Standard", "Compact", "Large");
      setting(p, "Use dynamic colors for match card", "matchTheme", !flag("clubColor", true));
      matchPosition(p);
      setting(p, "Themed Google icon", "googleMark", false);
      opt(p, "Wordmark font", "wordFont", "System", "Rounded", "Condensed", "Serif", "Mono");
      slider(p, "Font weight", "weight", 300, 900, 750, "");
      slider(p, "Wordmark size", "wordSize", 20, 46, val("reach") == 0 ? 28 : 35, " sp");
      opt(p, "Logo motion", "waveMode", "Static", "Wave", "Breathe", "Occasional wave");
      slider(p, "Search height", "searchH", 48, 80, searchHeight(), " dp");
      slider(p, "Search width", "searchWidth", 80, 100, 100, "%");
      slider(p, "Search opacity", "searchOpacity", 15, 100, 100, "%");
      setting(p, "Voice button", "voiceButton", true);
      setting(p, "Scanner button", "scanButton", true);
      slider(p, "Section spacing", "sectionGap", 0, 36, 4, " dp");

      p.addView(text("Home widgets", 19, true));
      for (int id = 4; id < editNames.length; id++) setting(p, editNames[id], "widget" + id, false);
      item(p, "edit", "Reorder home sections", null, () -> arrange("sections", editNames));
      gap(p, 12);
      p.addView(text("Shortcut pills", 19, true));
      for (int id : homePillIds)
        setting(
            p,
            id == MATCH_SHORTCUT ? "Matches" : labels[id],
            id == MATCH_SHORTCUT ? "matchPill" : "pill" + id,
            id == 5 || id == 6);
      item(
          p,
          "edit",
          "Reorder shortcut pills",
          null,
          () -> arrange("shortcutPillOrder", homePillNames));
    } else if (studioPage == 4) {
      p.addView(text("Shape and size apply to New tab (+) and Search in the bottom bar. Shape also applies to the web address bar.",14,false));
      boolean searchAssigned=false;
      for(int slot=0;slot<5;slot++) if(navId(slot)==9) searchAssigned=true;
      if(!searchAssigned) {
        p.addView(text("To show Search in the navigation bar, choose a button below and assign Search to it.",14,false));
        gap(p,6);
      }
      shapeChoice(p,"New tab and Search shape","navSearchShape",true);
      shapeChoice(p,"New tab and Search size","navSearchSize",true);
      setting(p, "Website colors", "siteColors", false);
      setting(p, "Floating bar", "float", false);
      setting(p, "Show labels", "labels", !floating);
      setting(p, "Hide while scrolling", "autoHide", false);
      setting(p, "Collapse address bar on scroll", "autoAddress", false);
      opt(p, "Open Gemini in", "geminiTarget", "Gemini app", "Flux • Web");
      opt(p, "Active indicator", "indicator", "Pill", "Circle", "Underline", "Icon only");
      opt(p, "Tab count", "badge", "Corner", "Inside", "Hidden");
      setting(p, "Bottom web address bar", "bottomUrl", false);
      opt(p, "Floating width", "width", "Standard", "Wide", "Compact");
      for (int j = 0; j < 5; j++) {
        int k = j;
        item(
            p,
            symbols[navId(k)],
            "Button " + (k + 1),
            labels[navId(k)],
            () ->
                choose(
                    "Choose action",
                    labels,
                    id -> {
                      int last = navId(k);
                      if (last == 4) {
                        boolean swap = false;
                        for (int z = 0; z < 5; z++) if (navId(z) == id) swap = true;
                        if (!swap) {
                          toast("Move Menu by choosing it in another slot first");
                          return;
                        }
                      }
                      SharedPreferences.Editor ed = prefs.edit();
                      for (int l = 0; l < 5; l++) if (navId(l) == id) ed.putInt("nav" + l, last);
                      ed.putInt("nav" + k, id).apply();
                      show(page);
                    }));
      }
      p.addView(
          text(
              "Swipe the address bar sideways to switch tabs, up or down to see all tabs. Hold Back for this tab’s history. Hold Tabs to reopen. Double-tap Home to scroll up."
                  + " Tap the profile for Settings.",
              14,
              false));
    } else if (studioPage == 5) {
      opt(p, "Tab layout", "tabLayout", "Grid", "List", "Carousel");
      setting(p, "Automatically group tabs by site", "autoGroup", true);
      setting(p, "Tab transitions", "tabMotion", true);
      opt(
          p,
          "Close inactive tabs",
          "expire",
          "Never",
          "After 1 day",
          "After 7 days",
          "After 30 days");
      item(p, "history", "Recently closed", null, this::recent);
    } else if (studioPage == 6) {
      opt(p, "News cards", "cards", "Large", "Compact", "Side image");
      opt(p, "Image size", "picture", "Standard", "Small", "Tall", "Square", "3 × 2", "21 × 9");
      opt(
          p,
          "Topic pills",
          "topicLayout",
          "Wrap",
          "One scrolling row",
          "Two scrolling rows",
          "Compact wrap",
          "Carousel");
      setting(p, "Favorite team news pill", "clubChip", true);
      item(p, "filled_star", "News team", newsClub().name, this::chooseNewsTeam);
      item(p, "add", "Teams & keywords", "Add more Discover pills", this::managePills);
      setting(p, "Topic icons", "topicIcons", false);
      opt(p, "Pill animation", "chipMotion", "Scale", "Fade", "Spring", "Off");
      slider(p, "Pill spacing", "topicGap", 2, 16, 2, " dp");
      slider(p, "Pill corners", "topicCorner", 0, 24, 22, " dp");
      slider(p, "Headline size", "headline", 15, 25, 20, " sp");
      slider(p, "Image corners", "newsCorner", 0, 36, 20, " dp");
      item(p, "edit", "Reorder news pills", "Move or hide Discover topics", this::topics);
      item(p, "tune", "Customize For you", "Choose which topics appear in your feed", () -> newsEditor(true));
      item(p, "add", "Custom RSS feeds", null, this::sources);
      item(p, "visibility_off", "Hidden publishers", null, this::hiddenSources);
    } else {
      opt(p, "Animation speed", "speed", "Default", "Relaxed", "Fast", "Instant");
      setting(p, "Spring motion", "spring", true);
      opt(p, "Haptics", "vibration", "Light", "Off", "Medium", "Strong");
      setting(p, "Tab haptics", "tabHaptic", true);
      setting(p, "Navigation haptics", "navHaptic", true);
      setting(p, "Button haptics", "buttonHaptic", true);
      opt(p, "Pull effect", "pullStyle", "Default", "Stretch", "Bounce");
    }
  }

  String[] sections = {
    "Colors & shapes",
    "Pinned apps",
    "Home screen",
    "Navigation",
    "Tabs",
    "Discover",
    "Motion & touch"
  };

  int navId(int i) {
    return prefs.getInt("nav" + i, i);
  }

  void prompt(String title, String value, java.util.function.Consumer<String> done) {
    LinearLayout p = box(false);
    p.addView(text(title, 20, true));
    EditText e = input(title, value);
    p.addView(e);
    action(p, "check", "Apply", () -> done.accept(e.getText().toString().trim()));
    popup(p);
    e.requestFocus();
  }

  void pick(int code) {
    try {
      startActivityForResult(
          new Intent(Intent.ACTION_OPEN_DOCUMENT)
              .addCategory(Intent.CATEGORY_OPENABLE)
              .setType("image/*"),
          code);
    } catch (Exception e) {
      toast("No image picker");
    }
  }

  void nativeScan() {
    choose(
        "Scan QR code",
        new String[] {"Camera", "Choose image"},
        i -> {
          if (i == 1) pick(72);
          else if (checkSelfPermission(android.Manifest.permission.CAMERA) != 0)
            requestPermissions(new String[] {android.Manifest.permission.CAMERA}, 202);
          else cameraScan();
        });
  }

  void cameraScan() {
    try {
      startActivityForResult(new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE), 73);
    } catch (Exception e) {
      toast("Camera unavailable. Choose a QR image.");
      pick(72);
    }
  }

  void media(int code, Intent data) {
    photos.execute(
        () -> {
          try {
            Bitmap b =
                code == 73
                    ? (Bitmap) data.getExtras().get("data")
                    : ImageDecoder.decodeBitmap(
                        ImageDecoder.createSource(getContentResolver(), data.getData()),
                        (d, info, src) -> {
                          d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                          int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                          float f = Math.min(1f, 1920f / Math.max(w, h));
                          d.setTargetSize(Math.max(1, (int) (w * f)), Math.max(1, (int) (h * f)));
                        });
            if (code == 71) {
              try (FileOutputStream o = openFileOutput(prefix() + "background.jpg", 0)) {
                b.compress(Bitmap.CompressFormat.JPEG, 91, o);
              }
              wall = b;
              prefs.edit().putInt("backdrop", 2).apply();
              runOnUiThread(() -> show(page));
              return;
            }
            int w = b.getWidth(), h = b.getHeight();
            int[] pixels = new int[w * h];
            b.getPixels(pixels, 0, w, 0, 0, w, h);
            com.google.zxing.RGBLuminanceSource source =
                new com.google.zxing.RGBLuminanceSource(w, h, pixels);
            String result =
                new com.google.zxing.qrcode.QRCodeReader()
                    .decode(
                        new com.google.zxing.BinaryBitmap(
                            new com.google.zxing.common.HybridBinarizer(source)))
                    .getText();
            runOnUiThread(
                () ->
                    choose(
                        result,
                        new String[] {web(result) ? "Open link" : "Search", "Copy", "Cancel"},
                        i -> {
                          if (i == 0) go(resolve(result));
                          else if (i == 1) copy(result);
                        }));
          } catch (Exception e) {
            runOnUiThread(
                () ->
                    toast(
                        code == 71
                            ? "Cannot read image"
                            : "No QR code found. Try a closer photo."));
          }
        });
  }

  volatile Bitmap wall;
  Bitmap softWall;
  int wallSource = -1, wallRadius = -1;

  Bitmap wallpaperPhoto(Bitmap src, int radius) {
    if (radius == 0) return src;
    if (softWall == null || src.getGenerationId() != wallSource || wallRadius != radius) {
      wallSource = src.getGenerationId();
      wallRadius = radius;
      softWall =
          Bitmap.createScaledBitmap(
              src,
              Math.max(1, src.getWidth() / (radius + 1)),
              Math.max(1, src.getHeight() / (radius + 1)),
              true);
    }
    return softWall;
  }

  void backdrop() {
    Window win = getWindow();
    int mode = page.equals("home") && !priv ? val("backdrop") : 0;
    if (Build.VERSION.SDK_INT >= 31)
      win.setBackgroundBlurRadius(mode == 1 ? dp(val("photoBlur")) : 0);
    if (mode == 1) {
      win.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
      win.setBackgroundDrawable(new ColorDrawable(0));
      shell.setBackgroundColor(
          Color.argb(
              Math.min(
                  255, num("overlay", 60) * 255 / 100 + Math.abs(100 - num("brightness", 100))),
              num("brightness", 100) > 100 ? 255 : Color.red(bg),
              num("brightness", 100) > 100 ? 255 : Color.green(bg),
              num("brightness", 100) > 100 ? 255 : Color.blue(bg)));

    } else {
      win.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
      win.setBackgroundDrawable(new ColorDrawable(bg));
      shell.setBackgroundColor(mode == 3 ? Color.BLACK : bg);
      if (mode == 2) {
        if (wall != null) {
          final Bitmap photo = wallpaperPhoto(wall, val("photoBlur"));

          stage.setBackground(
              new Drawable() {
                Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

                public void draw(Canvas c) {
                  Rect r = getBounds();
                  float f =
                      Math.max(
                          r.width() / (float) photo.getWidth(),
                          r.height() / (float) photo.getHeight());
                  float dx = (r.width() - photo.getWidth() * f) / 2,
                      dy = (r.height() - photo.getHeight() * f) / 2;
                  c.drawBitmap(
                      photo, null, new RectF(dx, dy, r.width() - dx, r.height() - dy), paint);
                  int brightness = num("brightness", 100);
                  c.drawColor(
                      Color.argb(
                          Math.abs(brightness - 100) * 255 / 100,
                          brightness > 100 ? 255 : 0,
                          brightness > 100 ? 255 : 0,
                          brightness > 100 ? 255 : 0));
                  c.drawColor((bg & 0xffffff) | (num("overlay", 60) * 255 / 100 << 24));
                }

                public void setAlpha(int a) {}

                public void setColorFilter(ColorFilter f) {}

                public int getOpacity() {
                  return PixelFormat.OPAQUE;
                }
              });
        } else if (local("background.jpg").exists()) {
          FrameLayout target = stage;
          photos.execute(
              () -> {
                wall = BitmapFactory.decodeFile(local("background.jpg").getPath());
                runOnUiThread(
                    () -> {
                      if (target == stage && wall != null) backdrop();
                    });
              });
        }
      }
    }
  }

  void downloads() { downloads(0,"",50); }

  String bytesLabel(long n) {
    return android.text.format.Formatter.formatShortFileSize(this,Math.max(0,n));
  }

  void downloads(int filter,String search,int limit) {
    String[] filters = {"All downloads","In progress","Completed","Failed"};
    LinearLayout header = box(false), h = box(true), p = box(false);
    grow(h,text("Downloads",23,true));
    btn(h,"search","Find a download",() -> prompt("File name",search,q -> downloads(filter,q,50)));
    btn(h,"folder","All device downloads",() -> {
      try { startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)); }
      catch(Exception e) { toast("No downloads app"); }
    });
    header.addView(h);
    LinearLayout tools = box(true);
    TextView filterLabel = text(filters[filter]+"  ▾",16,true);
    pad(filterLabel,12,12);
    filterLabel.setBackground(pill(card,22));
    tap(filterLabel,() -> choose("Show downloads",filters,i -> downloads(i,search,50)));
    grow(tools,filterLabel);
    btn(tools,"refresh","Refresh",() -> downloads(filter,search,limit));
    header.addView(tools);
    if (!search.isEmpty()) item(header,"close",search,"Clear search",() -> downloads(filter,"",50));
    p.addView(text("Loading downloads…",15,false));
    popup(p,header);
    Dialog owner = modal;
    DownloadManager mgr = getSystemService(DownloadManager.class);
    Runnable poll = new Runnable() {
      public void run() {
        if (!owner.isShowing() || isDestroyed() || worker.isShutdown()) return;
        Runnable next = this;
        worker.execute(() -> {
          List<Runnable> rows = new ArrayList<>();
          boolean live = false;
          try (android.database.Cursor c = mgr.query(new DownloadManager.Query())) {
            while (c.moveToNext() && rows.size()<=limit) {
              long id = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID));
              String raw = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE));
              String name = TextUtils.isEmpty(raw) ? "Download "+id : raw;
              if (!name.toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT))) continue;
              int state = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
              boolean ok = state==DownloadManager.STATUS_SUCCESSFUL, failed = state==DownloadManager.STATUS_FAILED;
              boolean running = !ok && !failed;
              live |= running;
              if (filter!=0 && filter!=(ok?2:failed?3:1)) continue;
              long done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
              long size = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
              String url = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_URI));
              String mime = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_MEDIA_TYPE));
              int reason = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON));
              String status = ok ? "Complete" : failed ? (reason==DownloadManager.ERROR_INSUFFICIENT_SPACE ?
                  "Storage full" : "Failed ("+reason+")") : state==DownloadManager.STATUS_PAUSED ?
                  "Paused" : state==DownloadManager.STATUS_PENDING ? "Queued" : "Downloading";
              int percent = size>0 ? Math.min(100,(int)(100.0*done/size)) : -1;
              String detail = status+" · "+bytesLabel(done)+(running && size>0 ?
                  " / "+bytesLabel(size)+" · "+percent+"%" : "");
              rows.add(() -> {
                item(p,ok?"check":"download",name,detail,() -> {
                  LinearLayout actions = box(false);
                  actions.addView(text(name,19,true));
                  actions.addView(text(detail,14,false));
                  gap(actions,12);
                  if (ok) {
                    action(actions,"open_in_new","Open",() -> sendDownload(mgr,id,name,false));
                    action(actions,"share","Share file",() -> sendDownload(mgr,id,name,true));
                  } else if (failed && web(url)) {
                    action(actions,"refresh","Retry download",() ->
                        download(url,null,null,mime));
                  }
                  action(actions,"delete",ok?"Delete file":failed?"Remove failed entry":"Cancel download",() ->
                      choose(name,new String[]{ok?"Delete file permanently":failed?"Remove entry":"Stop download","Keep"},i -> {
                        if (i==0) try { mgr.remove(id); } catch(Exception e) { toast("Could not remove download"); }
                        downloads(filter,search,limit);
                      }));
                  action(actions,"arrow_back","Back to downloads",() -> downloads(filter,search,limit));
                  popup(actions);
                });
                if (running) {
                  ProgressBar progress = new ProgressBar(Main.this,null,android.R.attr.progressBarStyleHorizontal);
                  progress.setIndeterminate(size<=0);
                  if (size>0) progress.setProgress(percent);
                  put(p,progress,-1,8);
                }
              });
            }
          } catch(Exception e) {
            rows.clear();
            rows.add(() -> p.addView(text("Downloads unavailable. Tap refresh to retry.",15,false)));
          }
          boolean again = live;
          runOnUiThread(() -> {
            if (!owner.isShowing() || isDestroyed()) return;
            p.removeAllViews();
            if (rows.isEmpty()) p.addView(text("No matching downloads",16,false));
            for (int i=0;i<Math.min(limit,rows.size());i++) rows.get(i).run();
            if (rows.size()>limit) action(p,"add","Show more",() -> downloads(filter,search,limit+50));
            if (again) p.postDelayed(next,1500);
          });
        });
      }
    };
    poll.run();
  }

  void sendDownload(DownloadManager mgr,long id,String name,boolean share) {
    try {
      Uri uri = mgr.getUriForDownloadedFile(id);
      if (uri==null) throw new IOException();
      String type = DownloadFile.typeOf(name,mgr.getMimeTypeForDownloadedFile(id));
      if (TextUtils.isEmpty(type)) type = "*/*";
      Intent intent = share ? new Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM,uri)
          : new Intent(Intent.ACTION_VIEW).setDataAndType(uri,type);
      intent.setClipData(ClipData.newRawUri(name,uri));
      intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
      startActivity(share ? Intent.createChooser(intent,"Share file") : intent);
    } catch(Exception e) { toast("File unavailable or no compatible app"); }
  }

  static final String[] blocklist = {
    "doubleclick.net",
    "googlesyndication.com",
    "googleadservices.com",
    "googletagmanager.com",
    "google-analytics.com",
    "adservice.google.com",
    "adnxs.com",
    "scorecardresearch.com",
    "taboola.com",
    "outbrain.com",
    "adsrvr.org",
    "connect.facebook.net",
    "hotjar.com",
    "clarity.ms",
    "criteo.com",
    "criteo.net",
    "amazon-adsystem.com",
    "quantserve.com",
    "segment.io",
    "pubmatic.com",
    "rubiconproject.com",
    "adsafeprotected.com",
    "adform.net",
    "openx.net",
    "moatads.com",
    "analytics.twitter.com",
    "bat.bing.com",
    "snap.licdn.com"
  };

  boolean blocked(String h) {
    if (h == null) return false;
    h = h.toLowerCase(Locale.ROOT);
    for (String key = h; !key.isEmpty(); ) {
      if (domains.contains(key) || extensions.filters.contains(key)) return true;
      int dot = key.indexOf(46);
      if (dot < 0) break;
      key = key.substring(dot + 1);
    }
    for (String d : blocklist) if (h.equals(d) || h.endsWith("." + d)) return true;
    return false;
  }

  void reader(Tab t) {
    if (t.w == null || !t.w.getSettings().getJavaScriptEnabled()) {
      toast("Reader needs JavaScript enabled");
      return;
    }
    t.w.evaluateJavascript(
        "(function(){let n=document.querySelector('article,main,[role=main]')||document.body;return"
            + " Array.from(n.querySelectorAll('h1,h2,h3,p,blockquote,li')).map(x=>x.innerText).filter(Boolean).join('\\n"
            + "\\n"
            + "').slice(0,160000)})()",
        raw -> {
          try {
            String body = new JSONArray("[" + raw + "]").optString(0, "");
            if (body.length() < 25) throw new IOException();
            focus(t.label(), body, t.url);
          } catch (Exception ex) {
            toast("No readable article found");
          }
        });
  }

  void translate(String url) {
    String[] locales = {"ar", "en", "tr", "fr", "de", "es", "ja", "ko", "zh-CN"};
    choose(
        "Send page URL to Google Translate?",
        new String[] {
          "Arabic",
          "English",
          "Turkish",
          "French",
          "German",
          "Spanish",
          "Japanese",
          "Korean",
          "Chinese"
        },
        i ->
            newTab(
                "https://translate.google.com/translate?sl=auto&tl="
                    + locales[i]
                    + "&u="
                    + Uri.encode(url)));
  }

  void capturePage(WebView w, boolean full) {
    try {
      int width = w.getWidth(),
          height =
              full
                  ? Math.max(w.getHeight(), Math.round(w.getContentHeight() * w.getScale()))
                  : w.getHeight();
      float f =
          Math.min(1f, Math.min(16000f / height, (float) Math.sqrt(10000000d / width / height)));
      Bitmap b =
          Bitmap.createBitmap(
              Math.max(1, (int) (width * f)),
              Math.max(1, (int) (height * f)),
              Bitmap.Config.ARGB_8888);
      Canvas c = new Canvas(b);
      c.drawColor(Color.WHITE);
      c.scale(f, f);
      if (!full) c.translate(-w.getScrollX(), -w.getScrollY());
      w.draw(c);
      photos.execute(
          () -> {
            ContentResolver cr = getContentResolver();
            Uri u = null;
            try {
              ContentValues v = new ContentValues();
              v.put("_display_name", "Flux-" + System.currentTimeMillis() + ".png");
              v.put("mime_type", "image/png");
              v.put("relative_path", "Pictures/Flux");
              v.put("is_pending", 1);
              u = cr.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
              try (OutputStream out = cr.openOutputStream(u)) {
                if (!b.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new IOException();
              }
              v.clear();
              v.put("is_pending", 0);
              cr.update(u, v, null, null);
              runOnUiThread(() -> toast("Saved to Pictures/Flux"));
            } catch (Exception ex) {
              if (u != null) cr.delete(u, null, null);
              runOnUiThread(() -> toast("Unable to save screenshot"));
            }
          });
    } catch (Exception | OutOfMemoryError ex) {
      toast("Page could not be captured");
    }
  }

  String desktopAgent =
      "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0"
          + " Safari/537.36";

  void useDesktop(Tab t, String url, boolean value) {
    t.desktop = value;
    t.w.getSettings().setUserAgentString(value ? desktopAgent : t.agent);
  }

  void backup() {
    choose(
        "Bookmarks and settings",
        new String[] {"Export JSON", "Import JSON"},
        i -> {
          try {
            startActivityForResult(
                i == 0
                    ? new Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .setType("application/json")
                        .putExtra(Intent.EXTRA_TITLE, "Flux.json")
                    : new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"),
                74 + i);
          } catch (Exception e) {
            toast("No document provider");
          }
        });
  }

  boolean exportKey(String k, Object v) {
    if (k.equals("openAddonShop22") || k.equals("clearGecko22") || k.equals("geckoDefault") || k.equals("hasAddons") || k.equals("usedGecko") || k.startsWith("netFilter:") || k.startsWith("sync") || k.startsWith("read:") || k.startsWith("grant:")
        || k.startsWith("interest:")
        || k.startsWith("minutes:")
        || k.startsWith("site:") || k.startsWith("desktop:")) return false;
    return v instanceof Boolean
        || v instanceof Integer
        || Arrays.asList(
                "saved", "reading", "pins", "sections", "shortcutPillOrder", "topicOrder", "ink", "sources", "hidden", "newsClub", "extraPills")
            .contains(k);
  }

  void transfer(int code, Uri uri) {
    try {
      if (!"content".equals(uri.getScheme())) throw new IOException();
      if (code == 74) {
        JSONObject root = new JSONObject();
        root.put("Flux", 7);
        for (Map.Entry<String, ?> en : prefs.getAll().entrySet())
          if (exportKey(en.getKey(), en.getValue())) root.put(en.getKey(), en.getValue());
        try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
          out.write(root.toString().getBytes("UTF-8"));
        }
        toast("Export complete");
        return;
      }
      ByteArrayOutputStream buf = new ByteArrayOutputStream();
      try (InputStream in = getContentResolver().openInputStream(uri)) {
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) > 0) {
          if (buf.size() + n > 4000000) throw new IOException();
          buf.write(b, 0, n);
        }
      }
      JSONObject root = new JSONObject(buf.toString("UTF-8"));
      if (root.optInt("Flux") != 7) throw new IOException();
      SharedPreferences.Editor ed = prefs.edit();
      String[] sets = {
        "engine",
        "theme",
        "zoom",
        "pinLayout",
        "pinSize",
        "pinShape",
        "ring",
        "roundness",
        "backdrop",
        "searchStyle",
        "logo",
        "width",
        "tabLayout",
        "expire",
        "cards",
        "picture",
        "speed",
        "vibration",
        "feedTopic2",
        "mixedTopics",
        "visibleTopics"
      };
      int[] max = {3, 3, 4, 2, 2, 3, 3, 2, 3, 2, 2, 2, 2, 3, 2, 2, 3, 3,
          News.topics.length - 1, News.SOURCES | CLUB_BIT, News.SOURCES | 1};
      for (Iterator<String> it = root.keys(); it.hasNext(); ) {
        String k = it.next();
        Object value = root.get(k);
        if (value instanceof Boolean
            && k.matches(
                "siteColors|wave|widget[4-6]|tabMotion|pinHeading|latestHeading|appLinks|clubChip|matchPill|matchBesidePins|matchCard|pinContainer|js|cookies|dynamic|float|themed|pinNames|addPin|lower|labels|autoHide|bottomUrl|spring|block|restore|frequent|feed|webDark|pill[0-9]{1,2}"))
          ed.putBoolean(k, (boolean) value);
        if (value instanceof Integer) {
          int j = Arrays.asList(sets).indexOf(k);
          int limit = j >= 0 ? max[j] : k.matches("nav[0-4]") ? labels.length-1 :
              k.equals("navSearchSize") || k.equals("navSearchShape") || k.equals("homeSearchShape") ? 1 : -1;
          int x = (int) value;
          if (x >= 0 && x <= limit && (!k.equals("visibleTopics") || x != 0))
            ed.putInt(k, x);
        }
        if (!(value instanceof String) || !exportKey(k, value)) continue;
        String raw = (String) value;
        if (k.equals("newsClub")) {
          primaryClub(); // ensure directory is loaded before validating imported IDs
          Side team = directoryTeams.get(raw);
          if (raw.isEmpty() || (team != null && !team.league)) ed.putString(k, raw);
          continue;
        }
        if (k.equals("ink")) {
          if (raw.isEmpty() || raw.matches("#[a-fA-F0-9]{6}")) ed.putString(k, raw);
          continue;
        }
        JSONArray a = new JSONArray(raw);
        if (k.equals("extraPills")) {
          if (a.length() > 12) throw new IOException();
          ed.remove("activePill");
          for (int i = 0; i < a.length(); i++) {
            String key = a.getString(i);
            if (!key.matches("[qt]:.{1,60}")) throw new IOException();
          }
        }
        for (int i = 0; i < a.length(); i++) {
          if (Arrays.asList("saved", "reading", "pins").contains(k)) {
            JSONArray row = a.getJSONArray(i);
            if (!web(row.getString(1))) throw new IOException();
            if (k.equals("pins") && row.optString(3).length() > 32) throw new IOException();
          }
          if (k.equals("sources") && !a.getString(i).startsWith("https://"))
            throw new IOException();
        }
        ed.putString(k, raw);
      }
      choose(
          "Replace saved items and settings from this file?",
          new String[] {"Import", "Cancel"},
          i -> {
            if (i == 0) {
              ed.remove("feedCache12").apply();
              palette();
              applyWeb();
              show("home");
              toast("Imported");
            }
          });
    } catch (Exception e) {
      toast("Could not read or write a Flux backup");
    }
  }

  void tabMenu(Tab t) {
    LinearLayout p = box(false);
    p.addView(line(t.label(), 20));
    gap(p, 10);
    action(
        p,
        "push_pin",
        t.pinned ? "Unpin tab" : "Pin tab",
        () -> {
          t.pinned = !t.pinned;
          tabs.sort((a, b) -> Boolean.compare(b.pinned, a.pinned));
          saveTabs();
          show("tabs");
        });
    if (t.detachedGroup) action(p, "folder", "Allow automatic grouping", () -> {
      t.detachedGroup = false;
      show("tabs");
    });
    action(p, "content_copy", "Duplicate", () -> newTab(t.url));
    action(
        p,
        "folder",
        "Add to group",
        () -> {
          LinearLayout groups = box(false);
          Set<String> known = new LinkedHashSet<>();
          for (Tab other : tabs)
            if (!other.autoGroup && !other.group.isEmpty() && known.add(other.group))
              action(groups, "folder", other.group, () -> group(t, other.group, other.color));
          action(
              groups,
              "add",
              "Create group",
              () ->
                  prompt(
                      "Group name",
                      "",
                      name -> {
                        if (name.isEmpty()) return;
                        choose(
                            "Group color",
                            new String[] {"Sky", "Mint", "Rose", "Amber", "Lilac"},
                            i -> group(t, name, i));
                      }));
          if (!t.group.isEmpty())
            action(groups, "close", "Remove from group", () -> group(t, "", 0));
          popup(groups);
        });
    action(p, "close", "Close tab", () -> close(t));
    popup(p);
  }

  int[] swatches = {0xff8ac7ff, 0xff82dbb1, 0xffff9aae, 0xffffce77, 0xffc8a6ff};

  void group(Tab t, String name, int c) {
    t.autoGroup = false;
    t.detachedGroup = name.isEmpty();
    t.group = name;
    t.color = c;
    tabs.sort(
        (a, b) ->
            a.pinned != b.pinned
                ? Boolean.compare(b.pinned, a.pinned)
                : a.group.compareToIgnoreCase(b.group));
    saveTabs();
    show("tabs");
  }

  void archive(Tab t) {
    if (!priv && !quick && web(t.url)) {
      remember("closed", t.label(), t.url);
      JSONArray a = list("closed");
      while (a.length() > 30) a.remove(a.length() - 1);
      store("closed", a);
    }
  }

  void recent() {
    JSONArray a = list("closed");
    if (priv || a.length() == 0) {
      toast("No recently closed tabs");
      return;
    }
    LinearLayout p = box(false);
    p.addView(text("Recently closed", 22, true));
    gap(p, 10);
    for (int i = 0; i < a.length(); i++) {
      int id = i;
      action(p, "history", a.optJSONArray(i).optString(0), () -> reopen(id));
    }
    popup(p);
  }

  void reopen(int index) {
    JSONArray a = list("closed");
    if (priv || a.length() <= index) {
      toast("No recently closed tabs");
      return;
    }
    String u = a.optJSONArray(index).optString(1);
    a.remove(index);
    store("closed", a);
    newTab(u);
  }

  void snackbar(Tab t, int index) {
    if (priv || isFinishing()) return;
    FrameLayout container = stage;
    LinearLayout b = box(true);
    b.setBackground(pill(fg, 18));
    pad(b, 16, 6);
    TextView label = line("Tab closed", 15);
    label.setTextColor(bg);
    grow(b, label);
    TextView undo = text("Undo", 15, true);
    undo.setTextColor(bg);
    pad(undo, 12, 10);
    b.addView(undo);
    tap(
        undo,
        () -> {
          JSONArray a = list("closed");
          if (a.length() > 0 && a.optJSONArray(0).optString(1).equals(t.url)) {
            a.remove(0);
            store("closed", a);
          }
          tabs.add(Math.min(index, tabs.size()), t);
          current = t;
          show("tabs");
          saveTabs();
        });
    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
    int clearance = page.equals("tabs") ? 72 : 0;
    lp.setMargins(dp(14), 0, dp(14), dp((floating ? 90 : 12) + clearance) + (floating ? bottom : 0));
    container.addView(b, lp);
    enter(b, 18, 0);
    // Keep the undo affordance visible without making a swipe feel blocked.
    b.postDelayed(() -> b.animate().alpha(0).setDuration(ms(105))
        .withEndAction(() -> container.removeView(b)).start(), 2500);
  }

  boolean stale(Tab t) {
    int days = new int[] {0, 1, 7, 30}[val("expire")];
    return days > 0 && !t.pinned && System.currentTimeMillis() - t.last > 86400000L * days;
  }

  void prune() {
    for (Tab t : new ArrayList<>(tabs))
      if (t != current && stale(t)) {
        archive(t);
        tabs.remove(t);
        destroyTab(t);
      }
  }

  void switchTab(int direction) {
    if (tabs.size() < 2) return;
    current = tabs.get((tabs.indexOf(current) + direction + tabs.size()) % tabs.size());
    if (!current.url.isEmpty()) current.atHome = false;
    resumePage();
    View target = stage.getChildAt(0);
    target.animate().cancel();
    target.setTranslationY(0);
    target.setAlpha(1);
    target.setTranslationX(dp(16) * direction);
    target
        .animate()
        .translationX(0)
        .setDuration(ms(185))
        .setInterpolator(new android.view.animation.PathInterpolator(.2f, 0, 0, 1))
        .start();
  }

  android.animation.ValueAnimator barMotion;

  void hideBar(int y, int old) {
    collapseAddress(y, old);
    if (quick || bar == null || !flag("autoHide", false) || Math.abs(y - old) < 3 && y > 0) return;
    boolean hide = y > old && y > dp(64);
    if (bar.isSelected() == hide) return;
    bar.setSelected(hide);
    if (floating)
      bar.animate()
          .translationY(hide ? bar.getHeight() + floatingInsets.bottom + dp(18) : 0)
          .setDuration(ms(190))
          .start();
    else {
      LinearLayout dock = bar;
      int height = dock.getHeight();
      if (height <= 0) return;
      android.animation.ValueAnimator motion =
          android.animation.ValueAnimator.ofInt(
              ((LinearLayout.LayoutParams) dock.getLayoutParams()).bottomMargin,
              hide ? -height + bottom : 0);
      if (barMotion != null) barMotion.cancel();
      barMotion = motion;
      motion.setDuration(ms(185));
      motion.addUpdateListener(
          a -> {
            if (bar == dock) {
              LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) dock.getLayoutParams();
              lp.bottomMargin = (int) a.getAnimatedValue();
              dock.setLayoutParams(lp);
            }
          });
      motion.start();
    }
  }

  long ms(long n) {
    return Math.round(n * new float[] {1, 1.35f, .68f, 0}[val("speed")]);
  }

  void feedback(View v) {
    if (!flag(
        "navTouch".equals(v.getTag())
            ? "navHaptic"
            : v instanceof SwipeArea || page.equals("tabs") ? "tabHaptic" : "buttonHaptic",
        true)) return;
    int k = val("vibration");
    if (k != 1)
      v.performHapticFeedback(
          k == 0
              ? HapticFeedbackConstants.CLOCK_TICK
              : k == 2 ? HapticFeedbackConstants.KEYBOARD_TAP : HapticFeedbackConstants.LONG_PRESS);
  }

  private BackBinding backBinding;

  // With no in-app destination, let Android own the entire back-to-home or
  // cross-activity gesture. A registered callback would disable that preview.
  void syncBack() {
    if (Build.VERSION.SDK_INT < 33 || isDestroyed() || isFinishing()) return;
    boolean history = quick && current != null && current.w != null && current.w.canGoBack();
    boolean intercept = BackPolicy.handles(quick, history, priv, editing,
        fullscreen != null, locked, "home".equals(page));
    if (backBinding == null) backBinding = new BackBinding(this);
    backBinding.enable(intercept);
  }

  static final class BackBinding {
    final Main owner;
    final android.window.OnBackInvokedCallback callback;
    boolean enabled;

    BackBinding(Main owner) {
      this.owner = owner;
      callback = Build.VERSION.SDK_INT >= 34 ? new GestureBack(owner) : owner::onBackPressed;
    }

    void enable(boolean value) {
      if (enabled == value) return;
      if (value) owner.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
          android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
      else owner.getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(callback);
      enabled = value;
    }
  }

  void sources() {
    LinearLayout p = box(false);
    p.addView(text("Custom RSS feeds", 21, true));
    gap(p, 12);
    action(
        p,
        "add",
        "Add HTTPS feed",
        () ->
            prompt(
                "RSS 2.0 address",
                "https://",
                u -> {
                  if (!web(u) || !u.startsWith("https://") || Uri.parse(u).getUserInfo() != null) {
                    toast("Use an HTTPS feed");
                    return;
                  }
                  JSONArray a = list("sources");
                  if (a.length() >= 12) {
                    toast("Limit of 12 feeds");
                    return;
                  }
                  a.put(u);
                  store("sources", a);
                  prefs
                      .edit()
                      .putInt("visibleTopics", allowedTopics() | 4096)
                      .remove("feedCache12")
                      .apply();
                  show(page);
                  toast("Added to Custom");
                }));
    JSONArray a = list("sources");
    for (int i = 0; i < a.length(); i++) {
      int j = i;
      action(
          p,
          "delete",
          "Remove " + a.optString(i),
          () -> {
            a.remove(j);
            store("sources", a);
            prefs.edit().remove("feedCache12").apply();
            show(page);
          });
    }
    popup(p);
  }

  void hiddenSources() {
    JSONArray a = list("hidden");
    if (a.length() == 0) {
      toast("No hidden publishers");
      return;
    }
    LinearLayout p = box(false);
    for (int i = 0; i < a.length(); i++) {
      int j = i;
      action(
          p,
          "refresh",
          "Show " + a.optString(i),
          () -> {
            a.remove(j);
            store("hidden", a);
            show(page);
          });
    }
    popup(p);
  }

  List<String[]> loadNews(int id) throws Exception {
    if (id < 8) return News.load(id);
    if (id == News.MOVIES) return loadWatchNews(0);
    if (id >= 8 && id <= 11) {
      String[] feeds = {"https://www.pcgamesn.com/valorant/feed", "https://gamerant.com/feed/tag/steam/",
          "https://www.tomshardware.com/feeds/all", "https://www.androidpolice.com/feed/tag/customization/"};
      String[] names = {"PCGamesN", "Game Rant", "Tom's Hardware", "Android Police"};
      try {
        List<String[]> rows = News.parse(News.fetch(feeds[id - 8], 4000000, false, 5000, 7500));
        for (String[] row : rows) row[4] = names[id - 8];
        return rows;
      } catch (Exception unavailable) {}
    }
    JSONArray urls = list("sources");
    if (id == 12 && urls.length() == 0) throw new IOException();
    List<List<String[]>> parts = new ArrayList<>();
    if (id != 12)
      urls =
          new JSONArray()
              .put(
                  "https://news.google.com/rss/search?q="
                          + Uri.encode(
                          new String[] {
                                "Valorant game",
                                "Steam PC games",
                                "PC hardware GPU CPU",
                                "Android customization launchers ROM"
                              }
                              [id - 8] + " when:7d")
                      + "&hl=en-US&gl=US&ceid=US:en");
    for (int j = 0; j < urls.length(); j++) {
      String url = urls.optString(j);
      try {
        List<String[]> items = News.parse(News.fetch(url, 4000000));
        for (String[] row : items) {
          if (row[4].isEmpty()) row[4] = host(url);
        }
        parts.add(items);
      } catch (Exception ignored) {
      }
    }
    if (parts.isEmpty()) throw new IOException();
    return News.mix(parts);
  }

  class Pull extends ScrollView {
    float downX, downY;
    boolean pulling;

    Pull() {
      super(Main.this);
    }

    public boolean dispatchTouchEvent(MotionEvent e) {
      float dy = e.getY() - downY;
      if (e.getActionMasked() == 0) {
        downX = e.getX();
        downY = e.getY();
        pulling = getScrollY() == 0;
      }
      if (pulling
          && e.getActionMasked() == 2
          && (Math.abs(e.getX() - downX) > dp(38) || dy < -dp(8))) pulling = false;
      if (pulling && dy > dp(14) && e.getActionMasked() == 2 && !isDisallow()) {
        getChildAt(0).setTranslationY(Math.min(dp(60), dy * .38f));
        if (val("pullStyle") == 1) {
          getChildAt(0).setPivotY(0);
          getChildAt(0).setScaleY(1 + Math.min(.07f, dy / getHeight() * .3f));
        }
      }
      if (e.getActionMasked() == 1 || e.getActionMasked() == 3) {
        boolean refresh =
            pulling && e.getActionMasked() == 1 && getChildAt(0).getTranslationY() > dp(35);
        if (getChildAt(0).getTranslationY() != 0)
          getChildAt(0)
              .animate()
              .scaleY(1)
              .translationY(0)
              .setInterpolator(
                  val("pullStyle") == 2
                      ? new android.view.animation.OvershootInterpolator(2)
                      : new android.view.animation.DecelerateInterpolator())
              .setDuration(ms(200))
              .start();
        pulling = false;
        if (refresh && page.equals("tabs")) {
          super.dispatchTouchEvent(e);
          resumePage();
          return true;
        }
        LinearLayout holder = findViewWithTag("stories");
        if (refresh && holder != null && flag("feed", true)) {
          feedback(this);
          feed(holder, true);
          toast("Refreshing stories");
        }
      }
      return super.dispatchTouchEvent(e);
    }

    boolean isDisallow() {
      return !page.equals("tabs") && (!page.equals("home") || priv);
    }

    public void requestDisallowInterceptTouchEvent(boolean b) {
      if (b) pulling = false;
      super.requestDisallowInterceptTouchEvent(b);
    }
  }

  int profileId;

  String prefix() {
    return profileId == 0 ? "" : "user" + profileId + "-";
  }

  static boolean directory;

  File local(String path) {
    return getFileStreamPath(prefix() + path);
  }

  void profiles() { accounts.open(null); }

  void launcher() {
    String[] names = {"Flux", "Ice", "Ember", "Mono", "Dynamic"};
    LinearLayout p = box(false);
    p.addView(text("Launcher icon", 23, true));
    gap(p, 12);
    for (int i = 0; i < names.length; i++) {
      int k = i;
      LinearLayout row =
          item(
              p,
              null,
              i == 0 ? "Flux · Expressive white" : i == 4 ? "Flux · Dynamic" : names[i],
              null,
              () -> {
                modal.dismiss();
                android.content.pm.PackageManager pm = getPackageManager();
                for (int j = -1; j < names.length; j++) {
                  if (j == k) continue;
                  int n = j < 0 ? k : j;
                  pm.setComponentEnabledSetting(
                      new ComponentName(this, getPackageName() + ".Icon" + names[n]),
                      j < 0 ? 1 : 2,
                      1);
                }
                LauncherActions.publish(this);
                toast("Launcher icon updated");
              });
      ImageView icon = new ImageView(this);
      icon.setImageResource(
          new int[] {R.mipmap.ic, R.mipmap.alt1, R.mipmap.alt2, R.mipmap.alt3, R.mipmap.dynamic}[k]);
      put(row, icon, 54, 54);
    }
    p.addView(text("Changing icons may move your shortcut on some launchers.", 13, false));
    popup(p);
  }

  void widget(Intent in) {
    if (priv || quick || in == null) return;
    String a = in.getAction();
    if (a == null
        || !a.startsWith("flux.widget.")
        || !getPackageName().equals(getComponentName().getPackageName())) return;
    shell.post(
        () -> {
          if (a.endsWith(".0")) search("");
          else if (a.endsWith(".1")) scan();
          else if (a.endsWith(".2")) newTab(AI_URL);
        });
  }

  void lens() {
    try {
      Intent i = getPackageManager().getLaunchIntentForPackage("com.google.ar.lens");
      if (i != null) {
        startActivity(i);
        return;
      }
    } catch (Exception ignored) {
    }
    String google = "com.google.android.googlequicksearchbox";
    for (Intent lens :
        new Intent[] {
          new Intent(Intent.ACTION_VIEW)
              .setClassName(google, "com.google.android.apps.search.lens.LensExportedActivity"),
          new Intent("com.google.android.googlequicksearchbox.LENS").setPackage(google),
          new Intent(Intent.ACTION_VIEW, Uri.parse("googleapp://lens")).setPackage(google),
          new Intent(Intent.ACTION_VIEW, Uri.parse("google://lens")).setPackage(google)
        })
      try {
        startActivity(lens);
        return;
      } catch (Exception ignored) {
      }
    choose(
        "Choose visual search",
        new String[] {"Google Lens on the web", "Flux QR scanner", "Install or update Google Lens"},
        x -> {
          if (x == 0) newTab("https://lens.google.com/");
          else if (x == 1) nativeScan();
          else
            try {
              startActivity(
                  new Intent(
                          Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.ar.lens"))
                      .setPackage("com.android.vending"));
            } catch (Exception e) {
              go("https://play.google.com/store/apps/details?id=com.google.ar.lens");
            }
        });
  }

  void scan() {
    if (val("scanner") == 1) lens();
    else if (val("scanner") == 2) nativeScan();
    else
      choose(
          "Scan a code",
          new String[] {"Google Lens", "Flux camera or image"},
          i -> {
            if (i == 0) lens();
            else nativeScan();
          });
  }

  void shareQr(String url) {
    try {
      com.google.zxing.common.BitMatrix matrix =
          new com.google.zxing.qrcode.QRCodeWriter()
              .encode(url, com.google.zxing.BarcodeFormat.QR_CODE, 720, 720);
      int w = matrix.getWidth();
      int[] pixels = new int[w * w];
      for (int y = 0; y < w; y++)
        for (int x = 0; x < w; x++)
          pixels[y * w + x] = matrix.get(x, y) ? Color.BLACK : Color.WHITE;
      LinearLayout p = box(false);
      p.addView(text("Flux Share", 22, true));
      gap(p, 12);
      ImageView v = new ImageView(this);
      v.setImageBitmap(Bitmap.createBitmap(pixels, w, w, Bitmap.Config.ARGB_8888));
      put(p, v, -1, 275);
      gap(p, 10);
      p.addView(line(url, 14));
      gap(p, 12);
      action(p, "share", "Share link", () -> share(url));
      popup(p);
    } catch (Exception e) {
      toast("This link is too long for a QR code");
    }
  }

  void installSite(Tab t) {
    android.content.pm.ShortcutManager sm =
        getSystemService(android.content.pm.ShortcutManager.class);
    if (!sm.isRequestPinShortcutSupported()) {
      toast("Launcher does not support pinning");
      return;
    }
    Bitmap b = t.w.getFavicon();
    Icon icon = b == null ? Icon.createWithResource(this, R.mipmap.ic) : Icon.createWithBitmap(b);
    Intent in =
        new Intent(this, Main.class).setData(Uri.parse(t.url)).setAction(Intent.ACTION_VIEW);
    sm.requestPinShortcut(
        new android.content.pm.ShortcutInfo.Builder(this, "site-" + t.url.hashCode())
            .setShortLabel(t.label())
            .setIcon(icon)
            .setIntent(in)
            .build(),
        null);
  }

  void enginesEditor() {
    LinearLayout p = box(false);
    p.addView(text("Search shortcuts", 22, true));
    gap(p, 8);
    p.addView(text("Try !g Android, !yt trailers or !w Baghdad.", 14, false));
    JSONArray a = list("shortcuts");
    for (int i = 0; i < a.length(); i++) {
      int k = i;
      action(
          p,
          "delete",
          "Remove !" + a.optJSONArray(k).optString(0),
          () -> {
            a.remove(k);
            store("shortcuts", a);
            enginesEditor();
          });
    }
    action(
        p,
        "add",
        "Add shortcut",
        () ->
            prompt(
                "Keyword without !",
                "",
                k -> {
                  if (!k.matches("[a-z0-9]{1,12}")) {
                    toast("Use lowercase letters or numbers");
                    return;
                  }
                  prompt(
                      "Search URL with %s",
                      "https://www.google.com/search?q=%s",
                      url -> {
                        if (!url.startsWith("https://") || !web(url) || !url.contains("%s")) {
                          toast("Use an HTTPS address containing %s");
                          return;
                        }
                        a.put(new JSONArray().put(k).put(url));
                        store("shortcuts", a);
                        enginesEditor();
                      });
                }));
    popup(p);
  }

  String shortcutQuery(String q) {
    if (!q.startsWith("!") || q.indexOf(' ') < 2) return null;
    String k = q.substring(1, q.indexOf(' ')), term = Uri.encode(q.substring(q.indexOf(' ') + 1));
    JSONArray a = list("shortcuts");
    for (int i = a.length() - 1; i >= 0; i--) {
      JSONArray r = a.optJSONArray(i);
      if (k.equals(r.optString(0))) return r.optString(1).replace("%s", term);
    }
    if (k.equals("g")) return bases[0] + term;
    if (k.equals("yt")) return "https://www.youtube.com/results?search_query=" + term;
    if (k.equals("w")) return "https://en.wikipedia.org/wiki/Special:Search?search=" + term;
    return null;
  }

  Runnable suggest;
  final java.util.concurrent.ThreadPoolExecutor completionPool =
      new java.util.concurrent.ThreadPoolExecutor(
          2,
          2,
          15,
          java.util.concurrent.TimeUnit.SECONDS,
          new java.util.concurrent.ArrayBlockingQueue<Runnable>(1),
          new java.util.concurrent.ThreadPoolExecutor.DiscardOldestPolicy());
  volatile int querySerial;

  JSONArray completions(String q) throws Exception {
    for (String endpoint :
        new String[] {
          "https://www.google.com/complete/search?client=firefox&ie=utf-8&oe=utf-8&q=",
          "https://suggestqueries.google.com/complete/search?client=firefox&oe=utf-8&q="
        }) {
      java.net.HttpURLConnection c =
          (java.net.HttpURLConnection) new java.net.URL(endpoint + Uri.encode(q)).openConnection();
      try {
        c.setConnectTimeout(1800);
        c.setReadTimeout(2000);
        c.setRequestProperty("Accept", "application/json,*/*");
        try (java.io.InputStream in = c.getInputStream();
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream()) {
          byte[] buf = new byte[2048];
          int n;
          while ((n = in.read(buf)) != -1) {
            if (bytes.size() + n > 65536) throw new java.io.IOException();
            bytes.write(buf, 0, n);
          }
          return new JSONArray(bytes.toString("UTF-8")).getJSONArray(1);
        }
      } catch (Exception ignored) {
      } finally {
        c.disconnect();
      }
    }
    return new JSONArray();
  }

  void smart(String q, LinearLayout holder, JSONArray bookmarks) {
    final int serial = ++querySerial;
    if (suggest != null) shell.removeCallbacks(suggest);
    if (q.isEmpty()) return;
    JSONArray pinned = list("pins");
    for (int j = 0; j < pinned.length() && holder.getChildCount() < 3; j++) {
      JSONArray pin = pinned.optJSONArray(j);
      if (pin == null) continue;
      String name = pin.optString(0), url = pin.optString(1);
      if ((name + " " + url).toLowerCase(Locale.ROOT).contains(q))
        action(holder, "push_pin", name, () -> openLink(url));
    }
    if (q.length() >= 2)
      for (String term :
          new String[] {
            "android",
            "android news",
            "android games",
            "barcelona",
            "barcelona fixtures",
            "fc barcelona",
            "football",
            "gaming news",
            "google",
            "google maps",
            "google translate",
            "gmail",
            "github",
            "instagram",
            "pc gaming",
            "reddit",
            "steam",
            "weather",
            "whatsapp web",
            "youtube",
            "youtube music"
          }) {
        if (holder.getChildCount() >= 4) break;
        if (term.startsWith(q) && !term.equals(q))
          action(holder, "search", term, () -> go(bases[val("engine")] + Uri.encode(term)));
      }
    for (Tab t : tabs)
      if (t != current
          && (t.label() + t.url).toLowerCase(Locale.ROOT).contains(q)
          && holder.getChildCount() < 6)
        action(
            holder,
            "tab",
            "Switch to " + t.label(),
            () -> {
              current = t;
              if (!t.url.isEmpty()) t.atHome = false;
              resumePage();
            });

    for (int i = 0; i < bookmarks.length() && holder.getChildCount() < 9; i++) {
      JSONArray row = bookmarks.optJSONArray(i);
      if (row.toString().toLowerCase(Locale.ROOT).contains(q))
        action(holder, "bookmark", row.optString(0), () -> openLink(row.optString(1)));
    }
    if (!flag("onlineSuggest", true)
        || q.length() < 2
        || q.length() > 160
        || q.matches(".*[.:/@].*")
        || q.startsWith("!")) return;
    LinearLayout results = box(false);
    holder.addView(results, 0);
    suggest =
        () -> {
          if (!results.isAttachedToWindow() || priv || serial != querySerial) return;
          completionPool.execute(
              () -> {
                try {
                  if (serial != querySerial) return;
                  JSONArray arr = completions(q);
                  runOnUiThread(
                      () -> {
                        if (!results.isAttachedToWindow() || serial != querySerial || priv) return;
                        for (int i = 0; i < Math.min(5, arr.length()); i++) {
                          String term = arr.optString(i).trim();
                          if (!term.isEmpty())
                            action(
                                results,
                                "search",
                                term,
                                () -> go(bases[val("engine")] + Uri.encode(term)));
                        }
                      });
                } catch (Exception ignored) {
                }
              });
        };
    shell.postDelayed(suggest, 145);
  }

  Tab companion;

  void split() {
    LinearLayout p = box(false);
    p.addView(text("Split view", 22, true));
    gap(p, 12);
    if (companion != null)
      action(
          p,
          "close",
          "End split view",
          () -> {
            companion = null;
            show("web");
          });
    for (Tab t : tabs)
      if (t != current && !t.extensionMode && web(t.url))
        action(
            p,
            "tab",
            t.label(),
            () -> {
              companion = t;
              show("web");
            });
    action(
        p,
        "add",
        "Open another address",
        () ->
            prompt(
                "Second address",
                "",
                s -> {
                  if (s.isEmpty()) return;
                  Tab t = new Tab();
                  t.url = resolve(s);
                  tabs.add(t);
                  companion = t;
                  show("web");
                }));
    popup(p);
  }

  void attachSplit(LinearLayout p) {
    if (companion == null || companion == current || !tabs.contains(companion)) return;
    Tab t = companion;
    LinearLayout h = box(true);
    h.setBackgroundColor(nav);
    gap(h, 12);
    grow(h, line(t.label(), 14));
    btn(
        h,
        "tabs",
        "Swap pages",
        () -> {
          companion = current;
          current = t;
          show("web");
        });
    btn(
        h,
        "close",
        "End split",
        () -> {
          companion = null;
          show("web");
        });
    p.addView(h);
    boolean fresh = t.w == null;
    if (fresh) t.init();
    grow(p, t.w);
    budget.activate(t);
    if (fresh) t.w.loadUrl(sanitize(t.url));
  }

  void peek(String u) {
    LinearLayout p = box(false), header = box(true);
    Tab t = new Tab();
    t.url = sanitize(u);
    t.temporary = true;
    t.init();
    TextView origin = line(host(u), 17);
    grow(header, origin);
    t.peekOrigin = origin;
    btn(
        header,
        "fullscreen",
        "Resize preview",
        () -> {
          ViewGroup.LayoutParams params = t.w.getLayoutParams();
          int height = getResources().getConfiguration().screenHeightDp;
          params.height =
              dp(params.height > dp(height * .6f) ? (int) (height * .46f) : (int) (height * .72f));
          t.w.setLayoutParams(params);
        });
    btn(
        header,
        "open_in_new",
        "Open in tab",
        () -> {
          String link = t.url;
          modal.dismiss();
          newTab(link);
        });
    btn(header, "close", "Dismiss", () -> modal.dismiss());
    p.addView(header);
    put(p, t.w, -1, Math.max(190, (int) (getResources().getConfiguration().screenHeightDp * .56f)));
    popup(p);
    Dialog d = modal;
    d.setOnDismissListener(z -> destroyTab(t));
    t.w.loadUrl(t.url);
  }

  void saveSpace() {
    prompt(
        "Save current tabs as a Space",
        "",
        name -> {
          if (name.isEmpty()) return;
          JSONArray links = new JSONArray();
          for (Tab t : tabs) if (web(t.url)) links.put(new JSONArray().put(t.label()).put(t.url));
          if (links.length() == 0) {
            toast("Open a website first");
            return;
          }
          JSONArray a = list("spaces");
          a.put(new JSONArray().put(name).put(links));
          store("spaces", a);
          spaces();
        });
  }

  void spaces() {
    LinearLayout p = box(false);
    p.addView(text("Flux Spaces", 24, true));
    gap(p, 8);
    p.addView(text("Save a collection of open websites and reopen them together.", 15, false));
    gap(p, 14);
    action(p, "add", "Save open tabs", this::saveSpace);
    JSONArray a = list("spaces");
    for (int i = 0; i < a.length(); i++) {
      int k = i;
      JSONArray r = a.optJSONArray(i), links = r.optJSONArray(1);
      String name = r.optString(0);
      action(
          p,
          "folder",
          name + "   ·   " + links.length(),
          () ->
              choose(
                  name,
                  new String[] {"Open as group", "Delete collection"},
                  x -> {
                    if (x == 1) {
                      a.remove(k);
                      store("spaces", a);
                      spaces();
                      return;
                    }
                    for (int n = 0; n < links.length(); n++) {
                      JSONArray row = links.optJSONArray(n);
                      Tab t = new Tab();
                      t.extensionMode=extensions.mozilla.preferred();
                      t.url = row.optString(1);
                      t.title = row.optString(0);
                      t.group = name;
                      t.color = k % 5;
                      tabs.add(t);
                    }
                    show("tabs");
                    saveTabs();
                  }));
    }
    popup(p);
  }

  int suspend(boolean all) {
    int count = 0;
    for (Tab t : tabs)
      if (t != current
          && t != companion
          && !t.pinned
          && (t.w!=null || t.gecko!=null)
          && (all || System.currentTimeMillis() - t.last > 600000)
          && (t.w==null || !t.w.isAttachedToWindow())) {
        if (t.w!=null && !priv && web(t.url) && t.url.equals(t.w.getUrl()) && t.w.getScrollY() > 0) {
          t.resumeUrl = t.url;
          t.resumeY = t.w.getScrollY();
        }
        destroyTab(t);
        t.shot = null;
        count++;
      }
    return count;
  }

  public void onTrimMemory(int level) {
    super.onTrimMemory(level);
    if (level >= 10) { tabMotion.cancel(); screens.previews.evictAll(); }
    if (prefs != null && flag("boost", true) && level >= 10) {
      suspend(true);
      for (Tab t : tabs) if (t != current && t != companion) t.shot = null;
      images.evictAll();
      crestCache.evictAll();
    }
  }

  void restore() {
    JSONArray a = list("recovery");
    if (a.length() == 0) {
      toast("No earlier session yet");
      return;
    }
    choose(
        "Reopen " + a.length() + " pages?",
        new String[] {"Open in tabs", "Cancel"},
        i -> {
          if (i == 0) {
            for (int j = 0; j < a.length(); j++) {
              Tab t = new Tab();
              t.extensionMode=extensions.mozilla.preferred();
              t.url = a.optString(j);
              tabs.add(t);
            }
            show("tabs");
          }
        });
  }

  void immersive() {
    boolean on = bar.getVisibility() == View.VISIBLE;
    bar.setVisibility(on ? View.GONE : View.VISIBLE);
    LinearLayout p = (LinearLayout) stage.getChildAt(0);
    View h = floatingAddress != null ? floatingAddress : p.findViewWithTag("webHeader");
    if (floatingAddress != null) {
      h.animate().cancel();
      h.setAlpha(1f);
      h.setTranslationY(0);
      View addressRow = h.findViewWithTag("webHeader");
      if (addressRow != null) addressRow.setSelected(false);
    }
    if (h != null) h.setVisibility(on ? View.GONE : View.VISIBLE);
    View strip=p.findViewWithTag("windowTabs");
    if(strip!=null) strip.setVisibility(on?View.GONE:View.VISIBLE);
    if (Build.VERSION.SDK_INT >= 30) {
      WindowInsetsController c = getWindow().getInsetsController();
      if (c != null) {
        c.setSystemBarsBehavior(2);
        if (on) c.hide(WindowInsets.Type.systemBars());
        else c.show(WindowInsets.Type.systemBars());
      }
    } else if (on) getWindow().getDecorView().setSystemUiVisibility(5894);
    else palette();
    if (on) toast("Back to show controls");
  }

  protected void onUserLeaveHint() {
    super.onUserLeaveHint();
    if (fullscreen != null
        && !priv
        && !quick
        && flag("pip", true)
        && getPackageManager().hasSystemFeature("android.software.picture_in_picture"))
      try {
        enterPictureInPictureMode(
            new PictureInPictureParams.Builder()
                .setAspectRatio(new android.util.Rational(16, 9))
                .build());
      } catch (Exception ignored) {
      }
  }

  void tools() {
    LinearLayout p = box(false);
    p.addView(text("Flux tools", 23, true));
    gap(p, 12);
    if (!priv) {
      action(p, "auto_awesome", "Flux Assist", assistant::open);
      action(p, "lock", "Encrypted sync", librarySync::open);
      action(p, "folder", "Spaces", this::spaces);
      action(p, "pulse", "Pulse", this::pulse);
      action(p, "lock", "Vault", this::vault);
      action(p, "bookmark", "Offline articles", this::offline);
      action(p, "shield", "Privacy dashboard", this::dashboard);
      action(p, "history", "Previous session", this::restore);
      action(p, "person", "Profiles", this::profiles);
    }
    action(
        p,
        "restart_alt",
        "Boost • suspend inactive tabs",
        () -> toast("Suspended " + suspend(true) + " tabs"));
    action(p, "tune", "More options", () -> show("extras"));
    popup(p);
  }

  void extras() {
    LinearLayout p = screen();
    header(p, "Flux options");
    opt(p,"Wide screen layout","wideMode","Adaptive","Compact");
    opt(p,"Memory use","tabBudget","Balanced","Economy","Keep more tabs");
    opt(p, "QR scanner", "scanner", "Ask each time", "Google Lens", "Flux camera");
    if (!priv) {
      item(p, "search", "Search shortcuts", "Custom !keywords", this::enginesEditor);
      setting(p, "Open supported links in apps", "appLinks", true);
      setting(p, "Send search suggestions to Google", "onlineSuggest", true);
      setting(p, "Automatic picture-in-picture", "pip", true);
      setting(p, "Background audio", "audio", false);
      setting(p, "Automatic Boost", "boost", true);
      opt(p, "Downloads folder", "location", "Downloads", "Documents", "Downloads / Flux");
      item(p, "shield", "Privacy dashboard", null, this::dashboard);
      item(
          p,
          "lock",
          "Lock Incognito",
          getFileStreamPath("lock-private").exists() ? "On" : "Off",
          this::toggleLock);
      setting(p, "Weekly filter updates", "autoRules", true);
      setting(p, "Personalize For you on device", "personal", true);
      setting(p, "Latest headlines", "headlines", true);
      setting(p, "Show Pulse on Home", "pulseHome", false);
      item(p, "photo_camera", "Launcher icon", null, this::launcher);
    }
    setting(p, "Remove tracking parameters", "clean", true);
    setting(p, "Prefer HTTPS", "https", true);
    setting(p, "Hide cookie banners", "cookieHide", false);
    setting(p, "Wavy progress bar", "wave", true);
    setting(p, "Animate profile ring", "spin", true);
    setting(p, "Blur behind menus", "blur", true);
    opt(p, "User agent", "ua", "Default", "Android mobile", "Desktop", "Tablet");
  }

  volatile Set<String> domains = Collections.emptySet();
  final java.util.concurrent.atomic.AtomicInteger blockedCount =
      new java.util.concurrent.atomic.AtomicInteger();
  ConcurrentHashMap<String, Integer> recentBlocks = new ConcurrentHashMap<>();

  Set<String> readRules(InputStream stream) throws Exception {
    HashSet<String> set = new HashSet<>();
    try (BufferedReader r = new BufferedReader(new InputStreamReader(stream))) {
      String l;
      while ((l = r.readLine()) != null) {
        if (!l.startsWith("127.0.0.1 ") && !l.startsWith("0.0.0.0 ")) continue;
        String h = l.substring(l.indexOf(' ') + 1).trim().split(" ")[0];
        if (h.contains(".") && h.length() < 254) set.add(h);
      }
    }
    if (set.size() < 500) throw new IOException();
    return set;
  }

  void rules(boolean manual) {
    worker.execute(
        () -> {
          File file = getFileStreamPath("adaway-current");
          if (domains.isEmpty())
            try {
              domains =
                  readRules(
                      file.exists() ? new FileInputStream(file) : getAssets().open("adaway.txt"));
            } catch (Exception e) {
              try {
                domains = readRules(getAssets().open("adaway.txt"));
              } catch (Exception ignored) {
              }
            }
          if (!manual
              && (priv
                  || quick
                  || !flag("autoRules", true)
                  || System.currentTimeMillis() - file.lastModified() < 604800000L)) return;
          try {
            byte[] bytes = News.fetch("https://adaway.org/hosts.txt", 3000000);
            Set<String> update = readRules(new ByteArrayInputStream(bytes));
            File tmp = File.createTempFile("rules", "tmp", getFilesDir());
            try (FileOutputStream o = new FileOutputStream(tmp)) {
              o.write(bytes);
            }
            if (!tmp.renameTo(file)) throw new IOException();
            domains = update;
            if (manual) runOnUiThread(() -> toast("Updated " + domains.size() + " rules"));
          } catch (Exception e) {
            if (manual) runOnUiThread(() -> toast("Kept existing rules. Update unavailable."));
          }
        });
  }

  final Map<String,Integer> blockedSites = new HashMap<>();

  synchronized boolean intercept(String d, String h) {
    if (!siteFlag(d,"block",flag("block",true)) || !blocked(h)) return false;
    blockedCount.incrementAndGet();
    if (recentBlocks.size()<150 || recentBlocks.containsKey(h)) recentBlocks.merge(h,1,Integer::sum);
    if (!d.isEmpty() && (blockedSites.size()<150 || blockedSites.containsKey(d)))
      blockedSites.merge(d,1,Integer::sum);
    return true;
  }

  synchronized void resetStats() {
    blockedCount.set(0);
    recentBlocks.clear();
    blockedSites.clear();
  }

  void ranking(LinearLayout p,String label,Map<String,Integer> data) {
    if (data.isEmpty()) return;
    gap(p,14);
    p.addView(text(label,18,true));
    List<String> hosts = new ArrayList<>(data.keySet());
    hosts.sort((a,b) -> Integer.compare(data.get(b),data.get(a)));
    for (String h : hosts.subList(0,Math.min(10,hosts.size()))) {
      LinearLayout row = box(true);
      grow(row,line(h,14));
      row.addView(text(""+data.get(h),14,true));
      pad(row,8,7);
      p.addView(row);
      View bar = new View(this);
      bar.setBackground(pill(accent,3));
      put(p,bar,Math.max(3,Math.min(240,getResources().getConfiguration().screenWidthDp-64)
          *data.get(h)/data.get(hosts.get(0))),3);
    }
  }

  void dashboard() {
    LinearLayout p = box(false);
    p.addView(text("Privacy dashboard", 23, true));
    gap(p, 12);
    LinearLayout info = box(false);
    pad(info, 16, 16);
    info.setBackground(pill(selected, 22));
    info.addView(text("" + blockedCount.get(), 36, true));
    info.addView(text("Requests blocked in this window", 14, false));
    info.addView(text(domains.size() + " AdAway domains plus built-in rules", 14, false));
    p.addView(info);
    gap(p, 10);
    setting(p, "Block ads and trackers", "block", true);
    setting(p, "Prefer HTTPS", "https", true);
    setting(p, "Remove tracking parameters", "clean", true);
    setting(p, "Hide cookie banners", "cookieHide", false);
    action(p, "refresh", "Update filter list", () -> rules(true));
    action(
        p,
        "delete",
        "Reset site permissions",
        () -> {
          SharedPreferences.Editor e = prefs.edit();
          for (String k : prefs.getAll().keySet()) if (k.startsWith("grant:")) e.remove(k);
          e.apply();
          toast("Site choices reset");
        });
    Map<String,Integer> sites, trackers;
    synchronized (this) {
      sites = new HashMap<>(blockedSites);
      trackers = new HashMap<>(recentBlocks);
    }
    if (current != null && web(current.url)) {
      String d = domainOf(current.url);
      item(p,"shield",d,sites.getOrDefault(d,0)+" blocked here · Protection "+
          (siteFlag(d,"block",flag("block",true)) ? "on" : "off"),priv ? null : () -> sitePanel(current));
    }
    ranking(p,"Most protected sites",sites);
    ranking(p,"Top blocked domains",trackers);
    gap(p,12);
    action(p,"delete","Clear window statistics",() -> { resetStats(); dashboard(); });
    popup(p);
  }

  String sanitize(String link) {
    if (!web(link)) return link;
    Uri u = Uri.parse(link);
    String h = u.getHost();
    Uri.Builder b = u.buildUpon();
    if (flag("https", true)
        && "http".equals(u.getScheme())
        && u.getPort() < 0
        && h.contains(".")
        && !h.matches("[0-9.]+")
        && !h.endsWith(".local")) b.scheme("https");
    if (flag("clean", true) && u.getEncodedQuery() != null) {
      ArrayList<String> keep = new ArrayList<>();
      for (String param : u.getEncodedQuery().split("&", -1)) {
        String key = Uri.decode(param.split("=", 2)[0]).toLowerCase(Locale.ROOT);
        if (!key.startsWith("utm_")
            && !Arrays.asList(
                    "fbclid", "gclid", "msclkid", "mc_eid", "mc_cid", "dclid", "igshid", "_hsenc",
                    "ttclid")
                .contains(key)) keep.add(param);
      }
      b.encodedQuery(keep.isEmpty() ? null : TextUtils.join("&", keep));
    }
    return b.build().toString();
  }

  PermissionRequest pendingMedia;
  WebView permissionView;
  String[] grantResources;

  boolean validOrigin(PermissionRequest r, WebView v) {
    if (v == null
        || !v.isAttachedToWindow()
        || v.getUrl() == null
        || isFinishing()
        || isDestroyed()
        || !page.equals("web")) return false;
    Uri a = Uri.parse(v.getUrl()), b = r.getOrigin();
    return "https".equals(a.getScheme())
        && "https".equals(b.getScheme())
        && Objects.equals(a.getHost(), b.getHost())
        && a.getPort() == b.getPort();
  }

  void grant(PermissionRequest r, WebView v) {
    if (pendingMedia != null || !validOrigin(r, v) || quick || priv || v != current.w) {
      r.deny();
      return;
    }
    ArrayList<String> res = new ArrayList<>(), names = new ArrayList<>(), perms = new ArrayList<>();
    for (String x : r.getResources()) {
      if (x.equals(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) {
        res.add(x);
        names.add("camera");
        perms.add(android.Manifest.permission.CAMERA);
      }
      if (x.equals(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) {
        res.add(x);
        names.add("microphone");
        perms.add(android.Manifest.permission.RECORD_AUDIO);
      }
    }
    if (res.isEmpty()) {
      r.deny();
      return;
    }
    String key = "grant:" + r.getOrigin() + names.toString();
    if (val(key) == 2) {
      r.deny();
      return;
    }
    pendingMedia = r;
    permissionView = v;
    grantResources = res.toArray(new String[0]);
    Runnable allow =
        () -> {
          if (pendingMedia != r) return;
          for (String perm : perms)
            if (checkSelfPermission(perm) != 0) {
              requestPermissions(perms.toArray(new String[0]), 201);
              return;
            }
          complete(true);
        };
    if (val(key) == 1) {
      allow.run();
      return;
    }
    new AlertDialog.Builder(this)
        .setTitle(r.getOrigin().toString())
        .setMessage("Allow this site to use your " + TextUtils.join(" and ", names) + "?")
        .setPositiveButton("Once", (d, i) -> allow.run())
        .setNeutralButton(
            "Remember allow",
            (d, i) -> {
              prefs.edit().putInt(key, 1).apply();
              allow.run();
            })
        .setNegativeButton(
            "Block",
            (d, i) -> {
              prefs.edit().putInt(key, 2).apply();
              complete(false);
            })
        .setOnCancelListener(d -> complete(false))
        .show();
  }

  void complete(boolean success) {
    PermissionRequest r = pendingMedia;
    pendingMedia = null;
    if (r == null) return;
    if (success && validOrigin(r, permissionView) && permissionView == current.w)
      r.grant(grantResources);
    else r.deny();
    permissionView = null;
  }

  public void onRequestPermissionsResult(int c, String[] p, int[] values) {
    super.onRequestPermissionsResult(c, p, values);
    if (c == 202) {
      if (values.length > 0 && values[0] == 0) cameraScan();
      else toast("Camera permission denied. You can still scan an image.");
      return;
    }
    if (c == 201) {
      boolean ok = values.length > 0;
      for (int v : values) if (v != 0) ok = false;
      complete(ok);
    }
  }

  boolean authPending, locked;

  void auth(
      String title,
      javax.crypto.Cipher cipher,
      java.util.function.Consumer<javax.crypto.Cipher> yes) {
    if (authPending) return;
    try {
      android.hardware.biometrics.BiometricPrompt.Builder b =
          new android.hardware.biometrics.BiometricPrompt.Builder(this)
              .setTitle(title)
              .setNegativeButton("Cancel", getMainExecutor(), (d, i) -> authPending = false);
      if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(15);
      android.hardware.biometrics.BiometricPrompt prompt = b.build();
      authPending = true;
      android.hardware.biometrics.BiometricPrompt.AuthenticationCallback cb =
          new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
            public void onAuthenticationError(int e, CharSequence msg) {
              authPending = false;
              toast(msg.toString());
            }

            public void onAuthenticationSucceeded(
                android.hardware.biometrics.BiometricPrompt.AuthenticationResult r) {
              authPending = false;
              if (!isDestroyed() && !isFinishing())
                yes.accept(r.getCryptoObject() == null ? null : r.getCryptoObject().getCipher());
            }
          };
      if (cipher == null) prompt.authenticate(new CancellationSignal(), getMainExecutor(), cb);
      else
        prompt.authenticate(
            new android.hardware.biometrics.BiometricPrompt.CryptoObject(cipher),
            new CancellationSignal(),
            getMainExecutor(),
            cb);
    } catch (Exception e) {
      authPending = false;
      toast("Biometric authentication unavailable");
    }
  }

  void toggleLock() {
    File f = getFileStreamPath("lock-private");
    auth(
        f.exists() ? "Disable private lock" : "Lock private tabs",
        null,
        c -> {
          try {
            if (f.exists()) f.delete();
            else f.createNewFile();
            show("extras");
          } catch (Exception e) {
            toast("Could not change lock");
          }
        });
  }

  void privateGate() {
    locked = true;
    if (modal != null) modal.dismiss();
    if (fullscreen != null) hideVideo();
    shell.setVisibility(View.INVISIBLE);
    FrameLayout root = findViewById(android.R.id.content);
    View old = root.findViewWithTag("privateGate");
    if (old != null) return;
    LinearLayout pane = box(false);
    pane.setTag("privateGate");
    pane.setBackgroundColor(bg);
    pane.setGravity(Gravity.CENTER);
    pad(pane, 24, 16);
    Runnable unlock =
        () ->
            auth(
                "Unlock private tabs",
                null,
                c -> {
                  locked = false;
                  root.removeView(pane);
                  shell.setVisibility(View.VISIBLE);
                  if (current.w != null && page.equals("web")) current.w.onResume();
                });
    item(pane, "lock", "Unlock private tabs", null, unlock);
    item(pane, "delete", "Close private session", null, this::finishPrivate);
    root.addView(pane, -1, -1);
    pane.post(unlock);
  }

  void vault() {
    LinearLayout p = box(false);
    p.addView(text("Flux Vault", 24, true));
    gap(p, 10);
    p.addView(text("Protected bookmarks. Browsing history is separate.", 14, false));
    gap(p, 12);
    if (web(current.url))
      action(
          p, "lock", "Protect current page", () -> vaultCipher(null, current.label(), current.url));
    JSONArray a = list("vault");
    for (int j = 0; j < a.length(); j++) {
      int k = j;
      action(p, "lock", "Bookmark " + (j + 1), () -> vaultCipher(a.optJSONArray(k), "" + k, null));
    }
    popup(p);
  }

  void vaultCipher(JSONArray record, String name, String link) {
    try {
      String alias = "flux.vault." + profileId;
      java.security.KeyStore ks = java.security.KeyStore.getInstance("AndroidKeyStore");
      ks.load(null);
      if (!ks.containsAlias(alias)) {
        if (record != null) throw new Exception();
        javax.crypto.KeyGenerator generator =
            javax.crypto.KeyGenerator.getInstance("AES", "AndroidKeyStore");
        android.security.keystore.KeyGenParameterSpec.Builder b =
            new android.security.keystore.KeyGenParameterSpec.Builder(alias, 3)
                .setBlockModes("GCM")
                .setEncryptionPaddings("NoPadding")
                .setUserAuthenticationRequired(true);
        if (Build.VERSION.SDK_INT >= 30) b.setUserAuthenticationParameters(0, 15);
        generator.init(b.build());
        generator.generateKey();
      }
      javax.crypto.Cipher c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
      java.security.Key key = ks.getKey(alias, null);
      if (record == null) c.init(1, key);
      else
        c.init(
            2,
            key,
            new javax.crypto.spec.GCMParameterSpec(
                128, android.util.Base64.decode(record.getString(0), 2)));
      auth(
          record == null ? "Protect bookmark" : "Unlock bookmark",
          c,
          cipher -> {
            try {
              JSONArray items = list("vault");
              if (record == null) {
                byte[] encoded =
                    cipher.doFinal(
                        new JSONArray().put(name).put(link).toString().getBytes("UTF-8"));
                items.put(
                    new JSONArray()
                        .put(android.util.Base64.encodeToString(cipher.getIV(), 2))
                        .put(android.util.Base64.encodeToString(encoded, 2)));
                store("vault", items);
                toast("Bookmark protected");
              } else {
                JSONArray data =
                    new JSONArray(
                        new String(
                            cipher.doFinal(android.util.Base64.decode(record.getString(1), 2)),
                            "UTF-8"));
                choose(
                    data.getString(0),
                    new String[] {"Open", "Remove from Vault"},
                    i -> {
                      if (i == 0) newTab(data.optString(1));
                      else {
                        items.remove(Integer.parseInt(name));
                        store("vault", items);
                      }
                    });
                modal.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
              }
            } catch (Exception e) {
              toast("Could not access this bookmark");
            }
          });
    } catch (Exception e) {
      toast("Vault needs an enrolled strong biometric and its original device key");
    }
  }

  void focus(String title, String body, String url) {
    LinearLayout p = box(false);
    LinearLayout h = box(true);
    TextView progress = line("Flux Focus",17);
    grow(h,progress);
    String marker = "read:"+UUID.nameUUIDFromBytes((url+"\\n"+body.hashCode())
        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
    int[] position = {priv ? 0 : val(marker)};
    btn(h,"text_fields","Reading style",() -> {
      LinearLayout options = box(false);
      options.addView(text("Reading style",22,true));
      String[] labels = {"Typeface and size","Page color","Line spacing"};
      String[] keys = {"fontStyle","paper","leading"};
      String[][] choices = {{"Regular","Large","Serif","Large serif"},{"System","Sepia","Night"},{"Normal","Compact","Relaxed"}};
      for (int i=0;i<keys.length;i++) {
        int k = i;
        item(options,"tune",labels[i],choices[i][Math.floorMod(val(keys[i]),choices[i].length)],
            () -> choose(labels[k],choices[k],j -> {
              prefs.edit().putInt(keys[k],j).apply();
              focus(title,body,url);
            }));
      }
      action(options,"arrow_back","Continue reading",() -> focus(title,body,url));
      popup(options);
    });
    if (!priv)
      btn(
          h,
          "download",
          "Save offline",
          () -> {
            try {
              String file = "article-" + UUID.randomUUID().toString();
              try (OutputStream o = openFileOutput(file, 0)) {
                o.write(body.getBytes("UTF-8"));
              }
              JSONArray a = list("offline");
              a.put(new JSONArray().put(title).put(file).put(url));
              store("offline", a);
              toast("Saved to Offline articles");
            } catch (Exception e) {
              toast("Unable to save article");
            }
          });
    btn(h,"close","Close reader",() -> modal.dismiss());
    int paper = val("paper");
    int ink = paper==1 ? 0xff453225 : paper==2 ? 0xffe1e5ef : fg;
    p.setBackgroundColor(paper==1 ? 0xfff7ecd4 : paper==2 ? 0xff15171c : bg);
    TextView heading = text(title,24,true), estimate = text(minutes(body)+" min read",13,false);
    heading.setTextColor(ink);
    estimate.setTextColor(ink);
    gap(p,12);
    p.addView(heading);
    gap(p,6);
    p.addView(estimate);
    gap(p,15);
    TextView v = text(body,val("fontStyle")%2==0 ? 18 : 23,false);
    v.setTextColor(ink);
    v.setLineSpacing(dp(val("leading")==1 ? 1 : val("leading")==2 ? 10 : 5),1.1f);
    v.setTextIsSelectable(true);
    if (val("fontStyle")>=2) v.setTypeface(Typeface.SERIF);
    p.addView(v);
    popup(p,h);
    ScrollView sc = (ScrollView)p.getParent();
    Dialog owner = modal;
    Runnable save = () -> {
      if (!priv) prefs.edit().putInt(marker,position[0]).apply();
    };
    owner.setOnDismissListener(d -> { sc.removeCallbacks(save); save.run(); });
    sc.post(() -> {
      if (!owner.isShowing()) return;
      int range = Math.max(0,p.getHeight()-sc.getHeight());
      sc.scrollTo(0,Math.round(range*position[0]/10000f));
      progress.setText("Focus · "+(range==0 ? 100 : position[0]/100)+"%");
      sc.setOnScrollChangeListener((view,x,y,ox,oy) -> {
        int span = p.getHeight()-sc.getHeight();
        if (span<=0) return;
        position[0] = Math.max(0,Math.min(10000,Math.round(10000f*y/span)));
        progress.setText("Focus · "+position[0]/100+"%");
        sc.removeCallbacks(save);
        sc.postDelayed(save,400);
      });
    });
  }

  int minutes(String body) {
    return Math.max(1, (body.split("\\s+").length + 219) / 220);
  }

  void offline() {
    JSONArray a = list("offline");
    LinearLayout p = box(false);
    p.addView(text("Offline articles", 22, true));
    gap(p, 12);
    if (a.length() == 0)
      p.addView(
          text("Open an article, choose Flux Focus and tap Download to save its text.", 16, false));
    for (int i = 0; i < a.length(); i++) {
      int k = i;
      JSONArray r = a.optJSONArray(i);
      LinearLayout row =
          item(
              p,
              "bookmark",
              r.optString(0),
              host(r.optString(2)),
              () -> {
                try (BufferedReader br =
                    new BufferedReader(
                        new InputStreamReader(openFileInput(r.optString(1)), "UTF-8"))) {
                  StringBuilder body = new StringBuilder();
                  String l;
                  while ((l = br.readLine()) != null) body.append(l).append('\n');
                  focus(r.optString(0), body.toString(), r.optString(2));
                } catch (Exception e) {
                  toast("Offline copy unavailable");
                }
              });
      btn(
          row,
          "delete",
          "Remove",
          () -> {
            deleteFile(r.optString(1));
            a.remove(k);
            store("offline", a);
            offline();
          });
    }
    popup(p);
  }

  class Article extends LinearLayout {
    String[] data;
    float sx, sy;
    boolean drag;

    Article(String[] a) {
      super(Main.this);
      data = a;
      setOrientation(VERTICAL);
    }

    public boolean dispatchTouchEvent(MotionEvent e) {
      int action = e.getActionMasked();
      if (action == 0) {
        sx = e.getRawX();
        sy = e.getRawY();
        drag = false;
      }
      float dx = e.getRawX() - sx, dy = e.getRawY() - sy;
      if (!drag && action == 2 && Math.abs(dx) > dp(16) && Math.abs(dx) > Math.abs(dy) * 1.4f) {
        drag = true;
        getParent().requestDisallowInterceptTouchEvent(true);
        MotionEvent cancel = MotionEvent.obtain(e);
        cancel.setAction(3);
        super.dispatchTouchEvent(cancel);
        cancel.recycle();
      }
      if (!drag) return super.dispatchTouchEvent(e);
      if (action == 2) {
        setTranslationX(dx * .75f);
        setAlpha(1 - .4f * Math.min(1, Math.abs(dx) / getWidth()));
      }
      if (action == 1 || action == 3) {
        boolean commit = action == 1 && Math.abs(dx) > getWidth() * .28f;
        if (commit) {
          feedback(this);
          if (dx > 0) save(data[0], data[1]);
          else {
            remember("dismissed", data[0], data[1]);
            taste(data, -2);
            toast("Fewer stories like this");
          }
        }
        boolean gone = commit && dx < 0;
        animate()
            .translationX(gone ? -getWidth() : 0)
            .alpha(gone ? 0 : 1)
            .setDuration(ms(185))
            .withEndAction(
                () -> {
                  if (gone) setVisibility(GONE);
                })
            .start();
        drag = false;
      }
      return true;
    }
  }

  String interest(String[] row) {
    return "interest:" + row[4];
  }

  void taste(String[] row, int delta) {
    if (!flag("personal", true)) return;
    String k = interest(row);
    prefs.edit().putInt(k, Math.max(-8, Math.min(8, val(k) + delta))).apply();
  }

  static final int HOME_CARD_WIDTH = 270, HOME_CARD_HEIGHT = 124;

  Rail homeRail() {
    Rail rail = new Rail(0, false);
    rail.setOverScrollMode(View.OVER_SCROLL_NEVER);
    return rail;
  }

  void briefing(LinearLayout p, List<String[]> list, String title) {
    briefing(p, list, title, true);
  }

  void briefing(LinearLayout p, List<String[]> list, String title, boolean showHeading) {
    if (list.isEmpty()) return;
    if (showHeading) {
      LinearLayout section = box(true);
      grow(section, text(title, 18, true));
      btn(section, "pulse", "Pulse", this::pulse);
      p.addView(section);
    }
    Rail rail = homeRail();
    rail.setTag("headlines");
    for (int i = 0; i < Math.min(6, list.size()); i++) {
      String[] row = list.get(i);
      LinearLayout tile = box(false);
      tile.setBackground(pill(i % 2 == 0 ? selected : card, 23));
      pad(tile, 15, 12);
      TextView v = line(row[4] + "   ·   " + age(row[3]), 12);
      v.setTextColor(fg);
      LinearLayout source = box(true);
      grow(source,v);
      ImageView open = glyph("arrow_forward",on,16);
      open.setRotation(-45);
      open.setBackground(pill(accent,14));
      pad(open,4,4);
      put(source,open,24,24);
      tile.addView(source);
      gap(tile, 3);
      TextView h = text(row[0], 16, true);
      h.setMaxLines(3);
      h.setEllipsize(TextUtils.TruncateAt.END);
      LinearLayout headlineBody = box(true);
      grow(headlineBody, h);
      StoryImage pic =
          new StoryImage(row) {
            protected void onMeasure(int w, int hh) {
              setMeasuredDimension(dp(72), dp(72));
            }
          };
      ((GradientDrawable) pic.getBackground()).setCornerRadius(dp(14));
      pic.setTag("storyThumb");
      gap(headlineBody, 8);
      put(headlineBody, pic, 72, 72);
      tile.addView(headlineBody);
      tap(
          tile,
          () -> {
            taste(row, 1);
            if (modal != null) modal.dismiss();
            openLink(row[1]);
          });
      BrowserMotion.press(this,tile,null);
      put(rail.content, tile, HOME_CARD_WIDTH, HOME_CARD_HEIGHT);
      gap(rail.content, 10);
    }
    p.addView(rail);
    gap(p, showHeading ? 14 : 8);
  }

  void pulse() {
    LinearLayout p = box(false), h = box(true);
    grow(h, text("Flux Pulse", 25, true));
    btn(h, "refresh", "Refresh", this::pulse);
    p.addView(h);
    gap(p, 10);
    String city = prefs.getString("weatherCity", "");
    LinearLayout stats = box(true);
    stats.setBackground(pill(selected, 24));
    pad(stats, 16, 14);
    ImageView weatherBadge = new ImageView(this);
    put(stats, weatherBadge, 38, 38);
    gap(stats, 10);
    showWeatherIcon(weatherBadge, 2, true);
    TextView weather = text(city.isEmpty() ? "Choose weather city" : city + " …", 18, true);
    grow(stats, weather);
    put(stats, glyph("edit", fg, 21), 21, 21);
    p.addView(stats);
    gap(p, 12);
    tap(
        stats,
        () ->
            prompt(
                "Send city to Open-Meteo • blank to disable",
                city,
                x -> {
                  prefs.edit().putString("weatherCity", x).apply();
                  pulse();
                }));
    LinearLayout quick = box(true);
    shortcut(quick, "sports_esports", "Free games", true, this::freeGames);
    gap(quick, 8);
    shortcut(quick, "bookmark", "Offline", false, this::offline);
    p.addView(quick);
    gap(p, 10);
    LinearLayout headline = box(false);
    p.addView(headline);
    List<String[]> saved = new ArrayList<>();
    for (int id : sourceIds(0)) saved.addAll(cached(id));
    saved.sort((a, b) -> Integer.compare(val(interest(b)), val(interest(a))));
    briefing(p, saved, "Your picks");
    LinearLayout trends = box(false);
    p.addView(trends);
    p.addView(text("News via Google News · Giveaways via GamerPower", 12, false));
    popup(p);
    if (!city.isEmpty())
      worker.execute(
          () -> {
            String result;
            try {
              JSONObject place =
                  new JSONObject(
                          fetchText(
                              "https://geocoding-api.open-meteo.com/v1/search?name="
                                  + Uri.encode(city)
                                  + "&count=1"))
                      .getJSONArray("results")
                      .getJSONObject(0);
              JSONObject now =
                  new JSONObject(
                          fetchText(
                              "https://api.open-meteo.com/v1/forecast?latitude="
                                  + place.getDouble("latitude")
                                  + "&longitude="
                                  + place.getDouble("longitude")
                                  + "&current=temperature_2m,weather_code,is_day"))
                      .getJSONObject("current");
              int c = now.getInt("weather_code");
              runOnUiThread(() -> showWeatherIcon(weatherBadge, c, now.optInt("is_day", 1) == 1));
              result =
                  place.getString("name")
                      + "   "
                      + Math.round(now.getDouble("temperature_2m"))
                      + "°C\n"
                      + (c == 0
                          ? "Clear"
                          : c <= 3
                              ? "Cloudy"
                              : c <= 48
                                  ? "Fog"
                                  : c >= 95
                                      ? "Thunderstorms"
                                      : c >= 71 && c <= 77 ? "Snow" : "Precipitation");
            } catch (Exception e) {
              result = city + " · Weather unavailable";
            }
            String r = result;
            runOnUiThread(() -> weather.setText(r));
          });
    newsRail(headline, "Top stories", "https://news.google.com/rss?hl=en-US&gl=US&ceid=US:en");
    newsRail(
        trends,
        "Trending in gaming & Android",
        "https://news.google.com/rss/search?q=gaming%20OR%20Android%20when%3A2d&hl=en-US&gl=US&ceid=US:en");
  }

  String fetchText(String url) throws Exception {
    return new String(News.fetch(url, 2500000), "UTF-8");
  }

  void newsRail(LinearLayout p, String name, String url) {
    p.addView(text("Loading " + name + "…", 14, false));
    worker.execute(
        () -> {
          try {
            List<String[]> articles = News.parse(News.fetch(url, 3000000));
            runOnUiThread(
                () -> {
                  p.removeAllViews();
                  briefing(p, articles, name);
                });
          } catch (Exception e) {
            runOnUiThread(
                () -> {
                  p.removeAllViews();
                  p.addView(text(name + " unavailable", 14, false));
                });
          }
        });
  }

  void freeGames() {
    LinearLayout p = box(false);
    p.addView(text("Free games", 23, true));
    p.addView(
        text(
            "Giveaways via GamerPower. Check eligibility and expiry with the provider.",
            14,
            false));
    gap(p, 10);
    for (String platform : new String[] {"steam", "epic-games-store"}) {
      LinearLayout rows = box(false);
      p.addView(rows);
      String title = platform.equals("steam") ? "Steam" : "Epic Games";
      rows.addView(text(title + " …", 16, true));
      worker.execute(
          () -> {
            try {
              String raw =
                  fetchText(
                      "https://www.gamerpower.com/api/giveaways?platform="
                          + platform
                          + "&type=game");
              JSONArray a = raw.startsWith("[") ? new JSONArray(raw) : new JSONArray();
              runOnUiThread(
                  () -> {
                    rows.removeAllViews();
                    rows.addView(text(title, 18, true));
                    gap(rows, 8);
                    if (a.length() == 0) rows.addView(text("No offers returned", 14, false));
                    for (int i = 0; i < Math.min(12, a.length()); i++) {
                      JSONObject o = a.optJSONObject(i);
                      if (o == null) continue;
                      String url = o.optString("gamerpower_url", o.optString("open_giveaway_url"));
                      if (web(url))
                        action(rows, "sports_esports", o.optString("title"), () -> openLink(url));
                    }
                    gap(rows, 12);
                  });
            } catch (Exception e) {
              runOnUiThread(
                  () -> {
                    rows.removeAllViews();
                    rows.addView(text(title + " unavailable", 14, false));
                  });
            }
          });
    }
    popup(p);
  }

  void downloadPill(long id, String title) {
    if (isDestroyed() || worker.isShutdown() || stage == null) return;
    worker.execute(
        () -> {
          try (android.database.Cursor cur =
              getSystemService(DownloadManager.class)
                  .query(new DownloadManager.Query().setFilterById(id))) {
            if (!cur.moveToFirst()) return;
            int state = cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
            long
                size =
                    cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
                done =
                    cur.getLong(
                        cur.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
            boolean finish = state == 8 || state == 16;
            String status =
                state == 8
                    ? "Saved"
                    : state == 16
                        ? "Failed"
                        : size > 0
                            ? done * 100 / size + "%"
                            : android.text.format.Formatter.formatFileSize(this, done);
            runOnUiThread(
                () -> {
                  if (isDestroyed()) return;
                  String key = "download-" + id;
                  TextView chip = stage.findViewWithTag(key);
                  if (chip == null) {
                    chip = line("", 14);
                    chip.setGravity(Gravity.CENTER);
                    chip.setTextColor(on);
                    chip.setTag(key);
                    chip.setElevation(dp(8));
                    chip.setBackground(pill(accent, 28));
                    pad(chip, 16, 9);
                    tap(chip, this::downloads);
                    FrameLayout.LayoutParams lp =
                        new FrameLayout.LayoutParams(
                            (int) (getResources().getDisplayMetrics().widthPixels * .72),
                            -2,
                            Gravity.TOP | Gravity.CENTER_HORIZONTAL);
                    lp.topMargin = dp(8);
                    stage.addView(chip, lp);
                    enter(chip, -20, 0);
                  }
                  chip.setText(status + "   ·   " + title);
                  TextView view = chip;
                  if (finish)
                    view.postDelayed(
                        () ->
                            view.animate()
                                .alpha(0)
                                .setDuration(ms(180))
                                .withEndAction(
                                    () -> {
                                      if (view.getParent() != null)
                                        ((ViewGroup) view.getParent()).removeView(view);
                                    })
                                .start(),
                        2300);
                  else shell.postDelayed(() -> downloadPill(id, title), 950);
                });
          } catch (Exception ignored) {
          }
        });
  }

  int num(String k, int d) {
    return prefs.getInt(k, d);
  }

  void slider(LinearLayout p, String title, String k, int min, int max, int def, String suffix) {
    LinearLayout box = box(false);
    box.setBackground(pill(card, 16));
    pad(box, 12, 8);
    TextView v = line(title + "   " + num(k, def) + suffix, 15);
    box.addView(v);
    SeekBar s = new SeekBar(this);
    s.setMin(min);
    s.setMax(max);
    s.setProgress(num(k, def));
    s.setThumbTintList(ColorStateList.valueOf(accent));
    s.setProgressTintList(ColorStateList.valueOf(accent));
    s.setContentDescription(title);
    put(box, s, -1, 40);
    s.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          public void onStartTrackingTouch(SeekBar z) {}

          public void onProgressChanged(SeekBar z, int n, boolean touch) {
            v.setText(title + "   " + n + suffix);
            if (touch) prefs.edit().putInt(k, n).apply();
          }

          public void onStopTrackingTouch(SeekBar z) {
            if (page.equals("home")) {
              int y = stage.getChildAt(0).getScrollY();
              show("home");
              View top = stage.getChildAt(0);
              top.post(() -> top.scrollTo(0, y));
            }
          }
        });
    p.addView(box);
    gap(p, 5);
  }

  void editHome() {
    editing = !editing;
    show("home");
  }

  boolean editing;
  String[] editNames = {"Shortcut pills", "Pinned apps", "Discover", "Match widget", "Continue browsing", "Recent bookmarks", "Reading list"};

  void blockEditor(LinearLayout p, int id) {
    LinearLayout row = box(true);
    row.setBackground(pill(selected, 20));
    pad(row, 10, 0);
    grow(row, text(editNames[id], 16, true));
    int[] order = order("sections", editNames.length);
    int where = 0;
    while (order[where] != id) where++;
    int index = where;
    btn(row, "arrow_upward", "Move up", () -> moveBlock(index, index - 1));
    btn(row, "arrow_downward", "Move down", () -> moveBlock(index, index + 1));
    row.setOnLongClickListener(
        v ->
            v.startDragAndDrop(
                ClipData.newPlainText("move", ""), new View.DragShadowBuilder(v), index, 0));
    row.setOnDragListener(
        (v, e) -> {
          if (!(e.getLocalState() instanceof Integer)) return false;
          if (e.getAction() == DragEvent.ACTION_DROP) moveBlock((int) e.getLocalState(), index);
          return true;
        });
    p.addView(row);
    gap(p, 6);
    if (id >= 4) setting(p, "Show on Home", "widget" + id, false);
    if (id == 1) p.addView(text("Hold a shortcut and drag it onto another to move or group them.", 14, false));
    if (id == 0) slider(p, "Pill height", "actionH", 40, 64, 44, " dp");
    if (id == 1 && !flag("matchBesidePins", true)) setting(p, "Show Pinned heading", "pinHeading", true);
    if (id == 2) setting(p, "Show Latest headlines heading", "latestHeading", true);
    if (id == 1) slider(p, "Pin size", "customSize", 36, 64, pinSize(), " dp");
    if (id == 2) slider(p, "Headline size", "headline", 15, 25, 20, " sp");
    if (id == 3) {
      setting(p, "Show next match", "matchCard", false);
      slider(p, "Match padding", "matchPad", 8, 30, 15, " dp");
    }
  }

  void moveBlock(int src, int dst) {
    if (dst < 0 || dst >= editNames.length) return;
    ArrayList<Integer> ids = new ArrayList<>();
    for (int k : order("sections", editNames.length)) ids.add(k);
    ids.add(dst, ids.remove(src));
    store("sections", new JSONArray(ids));
    show("home");
  }

  void openEditor() {
    if (priv) return;
    studioPage = 0;
    editing = true;
    show("home");
  }

  void homeTime(LinearLayout p) {
    if (priv) return;
    boolean clock = flag("homeClock", false),
        date = flag("homeDate", false),
        weather = flag("homeWeather", false) && !topWeather();
    if (!(clock || date || weather)) return;
    LinearLayout all = box(true), left = box(false);
    all.setGravity(Gravity.CENTER);
    if (clock || date) {
      grow(all, left);
      if (clock) {
        TextClock v = new TextClock(this);
        v.setFormat12Hour("h:mm a");
        v.setFormat24Hour("HH:mm");
        v.setTextColor(fg);
        v.setTextSize(26);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        left.addView(v);
      }
      if (date) {
        TextClock v = new TextClock(this);
        v.setFormat12Hour("EEE, MMM d");
        v.setFormat24Hour("EEE, MMM d");
        v.setTextColor(fg);
        v.setTextSize(15);
        left.addView(v);
      }
    }
    if (weather) addWeather(all);

    p.addView(all);
    gap(p, 10);
  }

  boolean topWeather() {
    return !priv && flag("homeWeather", false) && val("weatherPosition") != 0;
  }

  void launchCompanion(String id, String label) {
    try {
      Intent i = getPackageManager().getLaunchIntentForPackage(id);
      if (i != null) {
        startActivity(i);
        return;
      }
    } catch (Exception ignored) {
    }
    choose(
        label + " unavailable",
        new String[] {"View on Google Play", "Cancel"},
        k -> {
          if (k == 0) go("https://play.google.com/store/apps/details?id=" + id);
        });
  }

  void addWeather(LinearLayout all) {
    LinearLayout block = box(true);
    block.setBackground(pill(card, 25));
    pad(block, 12, 7);
    String city = prefs.getString("weatherCity", "");
    ImageView icon = new ImageView(this);
    put(block, icon, 31, 31);
    gap(block, 6);
    TextView temp = line(city.isEmpty() ? "Choose city" : "Loading…", 15);
    temp.setMaxWidth(dp(109));
    block.addView(temp);
    block.setTag("weatherPill");
    tap(
        block,
        () -> {
          if (flag("weatherApp", false))
            launchCompanion("com.kokoschka.michael.weather", "Weather Today");
          else weatherCity();
        });
    block.setOnLongClickListener(
        v -> {
          weatherCity();
          return true;
        });
    all.addView(block);
    if (!city.isEmpty()) weatherFor(city, icon, temp);
    else showWeatherIcon(icon, 2, true);
  }

  void weatherCity() {
    prompt(
        "City for Open-Meteo",
        prefs.getString("weatherCity", ""),
        city -> {
          prefs.edit().putString("weatherCity", city).remove("forecast").apply();
          show(page);
        });
  }

  void renderForecast(JSONObject o, ImageView v, TextView label, boolean stale) {
    int c = o.optInt("weather_code");
    boolean day = o.optInt("is_day", 1) == 1;
    showWeatherIcon(v, c, day);

    label.setText(Math.round(o.optDouble("temperature_2m")) + "°C" + (stale ? " · saved" : ""));
  }

  void weatherFor(String city, ImageView v, TextView label) {
    boolean old = false;
    try {
      JSONObject cache = new JSONObject(prefs.getString("forecast", ""));
      if (cache.getString("city").equals(city)) {
        old = true;
        boolean stale = System.currentTimeMillis() - cache.getLong("timestamp") > 1800000;
        renderForecast(cache, v, label, stale);
        if (!stale) return;
      }
    } catch (Exception e) {
    }
    boolean saved = old;
    worker.execute(
        () -> {
          try {
            JSONObject place =
                new JSONObject(
                        fetchText(
                            "https://geocoding-api.open-meteo.com/v1/search?name="
                                + Uri.encode(city)
                                + "&count=1"))
                    .getJSONArray("results")
                    .getJSONObject(0);
            JSONObject o =
                new JSONObject(
                        fetchText(
                            "https://api.open-meteo.com/v1/forecast?latitude="
                                + place.getDouble("latitude")
                                + "&longitude="
                                + place.getDouble("longitude")
                                + "&current=temperature_2m,weather_code,is_day"))
                    .getJSONObject("current");
            o.put("timestamp", System.currentTimeMillis()).put("city", city);
            if (!city.equals(prefs.getString("weatherCity", ""))) return;
            prefs.edit().putString("forecast", o.toString()).apply();
            runOnUiThread(() -> renderForecast(o, v, label, false));
          } catch (Exception e) {
            if (!saved)
              runOnUiThread(
                  () -> {
                    v.setVisibility(View.GONE);
                    label.setText("Unavailable");
                  });
          }
        });
  }

  void updates() {
    LinearLayout p = screen();
    header(p, "Updates").getChildAt(0).setOnClickListener(v -> show("settings"));
    LinearLayout hero = box(false);
    hero.setBackground(pill(selected, 26));
    pad(hero, 22, 20);
    ImageView img = new ImageView(this);
    img.setImageResource(R.mipmap.ic);
    put(hero, img, 64, 64);
    hero.addView(text(installedVersion(false), 30, true));
    hero.addView(text("Installed version   ·   " + installedVersion(true), 15, false));
    p.addView(hero);
    gap(p, 12);
    item(
        p,
        "download",
        "Check a downloaded APK",
        "Verify the app, signature and version",
        () -> {
          try {
            startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/vnd.android.package-archive"),
                99);
          } catch (Exception e) {
            toast("No document picker available");
          }
        });
    gap(p, 10);
    p.addView(
        text(
            "Updates are distributed manually. Select a newer Flux APK to open Android’s"
                + " installer.",
            14,
            false));
    gap(p, 18);
    p.addView(text("What’s new", 22, true));
    gap(p, 10);
    item(p,"palette","2.2.6   •   Shortcuts and filters",
        "Discover and Watch use connected filters. Shortcut badges sit at the start and shuffle shapes when you reopen Flux. New tab now uses your chosen navigation shape and size.",null);
    item(p,"flux_menu","2.2.5   •   Menu and search",
        "Menu now opens in its own navigation tab. The floating address bar follows your search shape. AI Mode has a new search icon and both Home shortcuts align to the start.",null);
    item(p,"palette","2.2.4   •   Home and tabs",
        "New shortcut badges, connected filters and smoother tab transitions. Bookmark and reading list pages now include tips when empty.",null);
    item(p,"palette","2.2.2   •   Floating navigation",
        "Websites now fill the space behind the floating navigation bar. The bar sits closer to the bottom of the screen. The optional bottom address bar floats above it.",null);
    item(p,"palette","2.2.1   •   Home and navigation",
        "The floating bar lets your background show behind Android navigation. Matches now scroll like Latest headlines, with equally sized cards and no zoom.",null);
    item(p,"download","2.2   •   Optional Firefox engine",
        "Standard tabs, filters and themes work in the small app. In Personal, open Extensions → Online to add the Firefox engine as a signed Flux update. Choose add-ons individually after installation.",null);
    item(p,"extension","2.1   •   Firefox add-ons",
        "Install uBlock Origin, AdGuard, Dark Reader and more from Extensions → Online. Use extension tabs in Personal or make them the default. Flux Pulse has a new waveform icon.",null);
    item(p,"extension","2.0.2   •   Online extensions",
        "Browse the Online shop, download extensions or install a Flux style from an HTTPS link. In Appearance → Navigation, choose Current size or Match Home for the Search button.",null);
    item(p,"extension","2.0.1   •   Extensions",
        "Open Extensions from the menu to install add-ons, create your own or import a Flux JSON file. Change the Home search bar and navigation Search button independently in Appearance.",null);
    item(p,"auto_awesome","2.0   •   Flux Assist",
        "Summarize an article and find relevant passages on device. Review excerpts before sending a question to Google AI Mode.",null);
    item(p,"lock","Your library and profiles",
        "Merge bookmarks and reading lists through an encrypted file. Customize five profiles and open links in a different profile.",null);
    item(p,"grid_view","More room to browse",
        "Expressive controls, adaptive tab grids and side-by-side browsing on wide screens. Choose how many inactive pages Flux keeps in memory.",null);
    item(p, "auto_awesome", "1.9.5   •   Power features",
        "Search and filter downloads, follow live progress, retry failed links and share files. Customize individual sites and see which domains Flux blocked.", null);
    item(p, "text_fields", "Read at your pace",
        "Flux Focus remembers your place, with sepia and night colors and adjustable spacing. Tabs from the same site group automatically. Change this in Appearance → Tabs.", null);
    item(p, "auto_awesome", "1.9   •   Make Home yours",
        "Switch tabs without stretched previews. Hold Home to arrange shortcuts into folders and add widgets. Follow multiple clubs and keywords in Discover, or try website colors in Navigation.", null);
    item(p, "tune", "1.8.5   •   Faster navigation",
        "Search Settings, hold Back for this tab’s history, or swipe the address bar up or down to see your tabs. Hold the launcher icon for quick actions. Improved Back previews and scroll restoration.", null);
    item(p, "tune", "1.8.4   •   Back and shortcuts",
        "Open a different shortcut from Home without returning to the last site. Preview Back on supported devices, keep your place in Appearance, and open your Google Account from Profile.", null);
    item(p, "tune", "1.8.3   •   Navigation and Discover",
        "System Back when leaving Flux, a quicker launch, smaller tab previews and a white launcher icon. Hold the team pill to choose a separate team for news.", null);
    item(p, "download", "1.8.2   •   Download file names",
        "Flux keeps file extensions from download names and links, checks the file type when needed, and lets you edit the name before saving.", null);
    item(p, "tune", "1.8.1   •   Customize Discover",
        "Hold any news pill to reorder or hide it. Hold For you to choose your mix, including your favorite team and custom RSS feeds.", null);
    item(p, "auto_awesome", "1.8   •   A new start",
        "The Flux waves animate on launch. The default icon follows your Android color palette.", null);
    item(p, "star", "Football and Home",
        "Switch between Pinned and Matches without reloading Home. Hold either side to edit it. Reorder Matches separately from Incognito. Browse fixtures, results and league tables with team crests.", null);
    item(p, "movie", "Movies & TV in Discover",
        "Find film and TV news in Discover. Headlines now use larger feed images and look for a publisher photo when a cover is missing.", null);
    item(p, "tabs", "Faster tabs",
        "Swipe a shorter distance to close a tab. The New tab button has rounded corners and stays clear of Undo.", null);
    item(p, "auto_awesome", "1.7   •   Watch and shortcuts",
        "Added Watch, shortcut ordering, the Pinned and Matches selector, and a floating New tab button.", null);
    gap(p, 10);
    item(
        p,
        "auto_awesome",
        "1.6   •   Home headings",
        "Hide Pinned and Latest headlines headings separately in Appearance → Home screen. Their"
            + " icons and empty space disappear along with the headings.",
        null);
    item(
        p,
        "auto_awesome",
        "1.5   •   Home and app links",
        "Restored the center pill color, added a Pinned background, moved Latest headlines above"
            + " Discover and enabled opening supported links in installed apps.",
        null);
    item(
        p,
        "auto_awesome",
        "1.4   •   Navigation",
        "Dynamic pill icons, persistent AI Mode selection and the option to open Gemini in Flux.",
        null);
    item(
        p,
        "auto_awesome",
        "1.3   •   Home and search",
        "Fixed-size headlines, adjustable match cards, Weather Today and Gemini shortcuts, improved"
            + " suggestions and address layout.",
        null);
    item(
        p,
        "auto_awesome",
        "1.2   •   Browsing",
        "Center-out navigation, headline photos, pull to refresh, favorite team news, Chrome"
            + " transfer and edge-to-edge progress.",
        null);
    item(
        p,
        "star",
        "1.1   •   Football and weather",
        "Club crests on the home match pill, tabs, fixtures and results. New filled weather icons"
            + " for Home and Flux Pulse.",
        null);
    item(
        p,
        "star",
        "1.0   •   My football",
        "Follow teams and leagues. Show a fixture or live score beside AI Mode. Move weather next"
            + " to your profile or Pulse. Smoother tab transitions and faster returning visits.",
        null);
    item(
        p,
        "auto_awesome",
        "0.9   •   Personalization",
        "Wave animation, adjustable header, live home editor, scrolling topics, Barça match center,"
            + " weather and navigation gestures.",
        null);
    item(
        p,
        "apps",
        "0.8   •   Tools",
        "Spaces, Peek, Focus, Pulse, Vault, profiles, split view and Lens.",
        null);
    item(
        p,
        "palette",
        "0.7   •   Appearance",
        "Scrollable pins, gesture controls, tab groups and custom feeds.",
        null);
    item(
        p,
        "history",
        "0.6 and earlier",
        "Dynamic colors, instant pages, AI Mode, Incognito and Discover.",
        null);
  }

  android.content.pm.PackageInfo verifiedPackage(File file) throws Exception {
    android.content.pm.PackageManager pm = getPackageManager();
    int flags = android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES;
    android.content.pm.PackageInfo next = pm.getPackageArchiveInfo(file.getPath(), flags),
        self = pm.getPackageInfo(getPackageName(), flags);
    if (next == null
        || !self.packageName.equals(next.packageName)
        || next.signingInfo == null
        || !Arrays.equals(
            next.signingInfo.getApkContentsSigners(),
            self.signingInfo.getApkContentsSigners())) throw new IOException();
    return next;
  }

  void checkUpdate(Uri uri) {
    if (uri == null || !"content".equals(uri.getScheme())) return;
    toast("Checking package…");
    worker.execute(
        () -> {
          File file = null;
          try {
            file = File.createTempFile("upgrade", ".apk", getCacheDir());
            try (InputStream in = getContentResolver().openInputStream(uri);
                OutputStream out = new FileOutputStream(file)) {
              byte[] buf = new byte[32768];
              int len;
              long total = 0;
              while ((len = in.read(buf)) != -1) {
                total += len;
                if (total > 384L * 1024 * 1024) throw new IOException();
                out.write(buf, 0, len);
              }
            }
            android.content.pm.PackageInfo next = verifiedPackage(file);
            android.content.pm.PackageInfo self = getPackageManager().getPackageInfo(getPackageName(),0);
            if (next.getLongVersionCode() <= self.getLongVersionCode()) {
              runOnUiThread(() -> toast("Your version is the same or newer"));
              return;
            }
            File verified = new File(getCacheDir(), "verified-update.apk");
            if (!file.renameTo(verified)) throw new IOException();
            runOnUiThread(
                () ->
                    choose(
                        "Verified Flux " + next.versionName,
                        new String[] {"Open Android installer", "Cancel"},
                        i -> {
                          if (i != 0) return;
                          try {
                            startActivity(
                                new Intent(Intent.ACTION_VIEW)
                                    .setDataAndType(
                                        Uri.parse(
                                            "content://dev.fluxwave.browser.upgrade/update.apk"),
                                        "application/vnd.android.package-archive")
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                          } catch (Exception e) {
                            toast("Open the verified APK in Files to install");
                          }
                        }));
          } catch (Exception e) {
            runOnUiThread(() -> toast("Unable to verify this Flux package"));
          } finally {
            if (file != null) file.delete();
          }
        });
  }

  void handleText(Intent i) {
    if (i == null || !Intent.ACTION_PROCESS_TEXT.equals(i.getAction())) return;
    CharSequence c = i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT);
    if (c == null) return;
    String term = c.toString().trim();
    if (!term.isEmpty() && term.length() <= 8192) newTab(bases[val("engine")] + Uri.encode(term));
    else if (term.length() > 8192) toast("Select a shorter passage");
    setIntent(new Intent(this, Main.class));
  }

  final String espn = "https://site.api.espn.com/apis/site/v2/sports/soccer/";

  static class Side {
    final String id, name, code, abbr;
    final boolean league;
    String index;
    int color = 0xff36406D;

    Side(String[] p) {
      id = p[0];
      name = p[1];
      code = p[2];
      abbr = p[3];
      league = id.equals(code);
      try {
        color = Color.parseColor("#" + p[4]);
      } catch (Exception ignore) {
      }
    }
  }

  final Map<String, Side> directoryTeams = new LinkedHashMap<>();
  Side activeSide;

  Side side(String id) {
    if (directoryTeams.isEmpty()) {
      try (BufferedReader r =
          new BufferedReader(new InputStreamReader(getAssets().open("football.tsv"), "UTF-8"))) {
        for (String row; (row = r.readLine()) != null; ) {
          Side s = new Side(row.split("\t", -1));
          directoryTeams.put(s.id, s);
        }
      } catch (Exception e) {
        directoryTeams.put(
            "83", new Side(new String[] {"83", "FC Barcelona", "esp.1", "BAR", "990000"}));
      }
    }
    return directoryTeams.getOrDefault(id, directoryTeams.get("83"));
  }

  Side primaryClub() {
    return side(prefs.getString("primaryClub", "83"));
  }

  // An empty preference tracks the match team, as it did before 1.8.3.
  Side newsClub() {
    Side home = primaryClub();
    Side pinned = directoryTeams.get(prefs.getString("newsClub", ""));
    return pinned == null || pinned.league ? home : pinned;
  }

  String newsReturn = "home";
  int newsReturnStudio;

  void chooseNewsTeam() {
    newsReturn = page;
    newsReturnStudio = studioPage;
    show("newsTeam");
  }

  void finishNewsTeam() {
    addingTeam = false;
    studioPage = newsReturnStudio;
    show(newsReturn);
  }

  void selectNewsTeam(Side team) {
    if (team != null && team.league) return;
    if (addingTeam) {
      if (team != null && addExtra("t:" + team.id)) finishNewsTeam();
      return;
    }
    List<String> extras = extraPills();
    extras.remove("t:" + (team == null ? primaryClub() : team).id);
    SharedPreferences.Editor ed = prefs.edit().remove("activePill").putString("extraPills", new JSONArray(extras).toString())
        .putString("newsClub", team == null ? "" : team.id);
    if ("home".equals(newsReturn)) ed.putBoolean("clubChip", true).putBoolean("teamNews", true);
    ed.apply();
    finishNewsTeam();
  }

  void newsTeamPicker() {
    LinearLayout p = box(false);
    pad(p, 16, 12);
    stage.addView(p, -1, -1);
    LinearLayout h = header(p, addingTeam ? "Add a team" : "News team");
    h.getChildAt(0).setOnClickListener(v -> finishNewsTeam());
    btn(h, "tune", "Customize Discover", () -> { finishNewsTeam(); topics(); });
    boolean automatic = prefs.getString("newsClub", "").isEmpty();
    if (!addingTeam) item(p, automatic ? "check" : "star", "Use home team", primaryClub().name,
        () -> selectNewsTeam(null));
    TextView hint = text(addingTeam ? "Add a separate news pill without changing your match team." : "Choose a team for Discover without changing your match scores.", 13, false);
    hint.setTextColor(muted);
    pad(hint, 4, 6);
    p.addView(hint);
    teamList(p, true);
  }

  LinkedHashSet<String> following() {
    LinkedHashSet<String> out = new LinkedHashSet<>();
    out.add(primaryClub().id);
    JSONArray a = list("following");
    for (int i = 0; i < a.length(); i++)
      if (directoryTeams.containsKey(a.optString(i))) out.add(a.optString(i));
    return out;
  }

  void openFootball(Side s) {
    activeSide = s;
    show("barca");
  }

  void setPrimary(Side s) {
    if (s.league) return;
    LinkedHashSet<String> old = following();
    old.add(s.id);
    prefs
        .edit()
        .putString("primaryClub", s.id)
        .putString("following", new JSONArray(old).toString())
        .apply();
  }

  String managerReturn = "home";
  int managerReturnStudio;

  void manageTeams() {
    managerReturn = page;
    managerReturnStudio = studioPage;
    show("teams");
  }

  void finishTeams() {
    if (managerReturn.equals("appearance")) studioPage = managerReturnStudio;
    if (managerReturn.equals("barca") && !following().contains(activeSide.id))
      activeSide = primaryClub();
    show(managerReturn);
  }

  final LruCache<String, Bitmap> crestCache = new LruCache<>(80);
  final Map<String, ArrayList<java.lang.ref.WeakReference<ImageView>>> crestLoads = new HashMap<>();

  ImageView crest(String id) {
    ImageView v = new ImageView(this);
    v.setScaleType(ImageView.ScaleType.FIT_CENTER);
    bindCrest(v, id);
    return v;
  }

  void bindCrest(ImageView v, String id) {
    if (id == null || !id.matches("[A-Za-z0-9._-]{1,48}")) {
      v.setTag(null);
      v.setImageDrawable(null);
      return;
    }
    if (id.equals(v.getTag())) return;
    v.setTag(id);
    Bitmap cached = crestCache.get(id);
    v.setImageBitmap(cached);
    if (cached != null || photos.isShutdown()) return;
    ArrayList<java.lang.ref.WeakReference<ImageView>> listeners = crestLoads.get(id);
    boolean start = listeners == null;
    if (start) {
      listeners = new ArrayList<>();
      crestLoads.put(id, listeners);
    }
    listeners.add(new java.lang.ref.WeakReference<>(v));
    if (!start) return;
    Side club = directoryTeams.get(id);
    photos.execute(
        () -> {
          Bitmap image = null;
          try (InputStream in = getAssets().open("crests/" + id + ".webp")) {
            image = BitmapFactory.decodeStream(in);
          } catch (IOException ignored) {
          }
          if (image == null && club != null) {
            image = Bitmap.createBitmap(112, 112, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(image);
            Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
            pen.setColor(tint(club.color, Color.BLACK, .36f));
            c.drawCircle(56, 56, 55, pen);
            pen.setTextAlign(Paint.Align.CENTER);
            pen.setColor(Color.WHITE);
            pen.setTypeface(Typeface.DEFAULT_BOLD);
            pen.setTextSize(36);
            if (pen.measureText(club.abbr) > 94)
              pen.setTextSize(36 * 94 / pen.measureText(club.abbr));
            c.drawText(club.abbr, 56, 56 - (pen.descent() + pen.ascent()) / 2, pen);
          }
          Bitmap result = image;
          if (result == null && id.matches("[0-9]{1,9}") && !worker.isShutdown()) {
            try {
              worker.execute(
                  () -> {
                    Bitmap extra = null;
                    try {
                      byte[] data =
                          News.fetch(
                              "https://a.espncdn.com/i/teamlogos/soccer/500/" + id + ".png",
                              900000);
                      BitmapFactory.Options opt = new BitmapFactory.Options();
                      opt.inSampleSize = 4;
                      extra = BitmapFactory.decodeByteArray(data, 0, data.length, opt);
                    } catch (Exception ignored) {
                    }
                    finishCrest(id, extra);
                  });
              return;
            } catch (RejectedExecutionException ignored) {
            }
          }
          finishCrest(id, result);
        });
  }

  void finishCrest(String id, Bitmap b) {
    runOnUiThread(
        () -> {
          ArrayList<java.lang.ref.WeakReference<ImageView>> views = crestLoads.remove(id);
          if (views == null || isDestroyed()) return;
          if (b != null) crestCache.put(id, b);
          for (java.lang.ref.WeakReference<ImageView> weak : views) {
            ImageView v = weak.get();
            if (v == null || !id.equals(v.getTag())) continue;
            if (b != null) v.setImageBitmap(b);
            else {
              Drawable fallback = getDrawable(iconId("star")).mutate();
              fallback.setTint(muted);
              v.setImageDrawable(fallback);
            }
          }
        });
  }

  void fixtureRow(LinearLayout parent, Match m, String info) {
    LinearLayout row = box(true);
    row.setBackground(pill(card, 18));
    pad(row, 12, 12);
    put(row, crest(m.homeId), 32, 32);
    gap(row, 9);
    LinearLayout center = box(false);
    grow(row, center);
    TextView title = text(m.name, 15, true);
    title.setGravity(Gravity.CENTER);
    center.addView(title);
    TextView subtitle = text(info, 12, false);
    subtitle.setTextColor(m.live() ? accent : muted);
    subtitle.setGravity(Gravity.CENTER);
    center.addView(subtitle);
    gap(row, 9);
    put(row, crest(m.awayId), 32, 32);
    tap(row, () -> matchOptions(m));
    put(parent, row, -1, -2);
    gap(parent, 4);
  }

  String weatherSymbol(int c, boolean day) {
    switch (c) {
      case 0:
        return day ? "clear_day" : "clear_night";
      case 1:
        return day ? "partly_cloudy_day" : "mostly_clear_night";
      case 2:
        return day ? "partly_cloudy_day" : "partly_cloudy_night";
      case 3:
        return "cloudy";
      case 45:
      case 48:
        return "haze_fog_dust_smoke";
      case 51:
      case 53:
      case 55:
        return "drizzle";
      case 56:
      case 57:
      case 66:
      case 67:
        return "icy";
      case 61:
      case 63:
        return "showers_rain";
      case 65:
      case 82:
        return "heavy_rain";
      case 71:
      case 77:
        return "flurries";
      case 73:
        return "snow_showers_snow";
      case 75:
        return "heavy_snow";
      case 80:
      case 81:
        return day ? "scattered_showers_day" : "scattered_showers_night";
      case 85:
      case 86:
        return day ? "scattered_snow_showers_day" : "scattered_snow_showers_night";
      case 95:
        return "isolated_tstorms";
      case 96:
      case 99:
        return "strong_tstorms";
      default:
        return "not_available";
    }
  }

  void showWeatherIcon(ImageView v, int code, boolean day) {
    String key = weatherSymbol(code, day);
    v.setImageResource(
        getResources()
            .getIdentifier("w_" + key + (dark ? "_dark" : ""), "drawable", getPackageName()));
    v.setContentDescription(key.replace('_', ' '));
  }

  void teamManager() {
    LinearLayout p = box(false);
    pad(p, 16, 12);
    stage.addView(p, -1, -1);
    LinearLayout h = header(p, "My football");
    h.getChildAt(0).setOnClickListener(v -> finishTeams());
    btn(h, "check", "Done", this::finishTeams);
    item(
        p,
        "filled_star",
        "Home team",
        primaryClub().name + "  ·  Tap to change",
        () -> {
          ArrayList<Side> teams = new ArrayList<>();
          for (String id : following()) if (!side(id).league) teams.add(side(id));
          if (teams.size() == 1) {
            toast("Follow another team below first");
            return;
          }
          LinearLayout options = box(false);
          options.addView(text("Choose home team", 22, true));
          gap(options, 12);
          for (Side choice : teams) {
            LinearLayout r =
                item(
                    options,
                    null,
                    choice.name,
                    null,
                    () -> {
                      setPrimary(choice);
                      show("teams");
                    });
            r.addView(crest(choice.id), 0, new LinearLayout.LayoutParams(dp(32), dp(32)));
            gap(r, 6);
            if (choice == primaryClub()) put(r, glyph("check", accent, 20), 22, 22);
          }
          popup(options);
        });
    setting(p, "Matches shortcut on Home", "matchPill", false);
    teamList(p, false);
  }

  void teamList(LinearLayout p, boolean newsOnly) {
    gap(p, 9);
    EditText search = new EditText(this);
    search.setSingleLine();
    search.setTextColor(fg);
    search.setHint(newsOnly ? "Find a team" : "Find a team or league");
    search.setHintTextColor(muted);
    search.setTextSize(16);
    search.setBackground(pill(card, 30));
    pad(search, 18, 0);
    put(p, search, -1, 50);
    gap(p, 10);
    LinearLayout filters = box(true);
    if (!newsOnly) p.addView(filters);
    gap(p, 9);
    ListView list = new ListView(this);
    list.setDividerHeight(0);
    list.setVerticalScrollBarEnabled(false);
    grow(p, list);
    if (floating) gap(p, 94);
    LinkedHashSet<String> saved = following();
    Side home = primaryClub(), chosen = newsOnly ? newsClub() : home;
    Set<String> selectedTeams = addingTeam ? new HashSet<>(extraPills()) : Collections.emptySet();
    class Picker extends BaseAdapter {
      ArrayList<Side> rows = new ArrayList<>();
      int filter = newsOnly ? 1 : 0;
      final Runnable update = this::refresh;

      public int getCount() {
        return rows.size();
      }

      public Side getItem(int k) {
        return rows.get(k);
      }

      public long getItemId(int k) {
        return k;
      }

      public View getView(int k, View old, ViewGroup parent) {
        Side s = getItem(k);
        boolean yes = newsOnly ? (addingTeam ? selectedTeams.contains("t:" + s.id) || (s == chosen && flag("clubChip", true)) : s == chosen) : saved.contains(s.id);
        String markIcon = newsOnly ? "check" : s == home ? "filled_star" : yes ? "check" : "add";
        if (old != null) {
          LinearLayout recycled = (LinearLayout) ((LinearLayout) old).getChildAt(0);
          recycled.setBackground(pill(yes ? selected : card, 16));
          bindCrest((ImageView) recycled.getChildAt(0), s.id);

          LinearLayout info = (LinearLayout) recycled.getChildAt(2);
          ((TextView) info.getChildAt(0)).setText(s.name);
          ((TextView) info.getChildAt(1)).setText(s.league ? "League or cup" : side(s.code).name);
          ImageView mark = (ImageView) recycled.getChildAt(3);
          mark.setImageResource(iconId(markIcon));
          mark.setColorFilter(yes ? fg : muted);
          mark.setVisibility(newsOnly && !yes ? View.INVISIBLE : View.VISIBLE);
          return old;
        }
        LinearLayout row = box(true);
        row.setBackground(pill(yes ? selected : card, 16));
        row.setMinimumHeight(dp(62));
        pad(row, 13, 9);
        put(row, crest(s.id), 36, 36);

        gap(row, 11);
        LinearLayout words = box(false);
        grow(row, words);
        words.addView(line(s.name, 16));
        TextView sub = line(s.league ? "League or cup" : side(s.code).name, 12);
        sub.setTextColor(muted);
        words.addView(sub);
        put(
            row,
            glyph(markIcon, yes ? fg : muted, 22),
            24,
            24);
        if (newsOnly && !yes) row.getChildAt(3).setVisibility(View.INVISIBLE);
        LinearLayout wrap = box(false);
        wrap.addView(row);
        gap(wrap, 4);
        return wrap;
      }

      void refresh() {
        rows.clear();
        String q = norm(search.getText().toString());
        for (Side s : directoryTeams.values())
          if ((filter == 0 || filter == 1 && !s.league || filter == 2 && s.league)
              && (q.isEmpty() || indexed(s).contains(q))) rows.add(s);
        rows.sort(
            Comparator.comparingInt(
                    (Side s) -> s == chosen ? 0 : saved.contains(s.id) ? 1 : 2)
                .thenComparing(s -> s.name));
        for (int i = 0; !newsOnly && i < 3; i++)
          filters.getChildAt(i * 2).setBackground(pill(i == filter ? selected : card, 22));
        notifyDataSetChanged();
        list.setSelection(0);
      }

      String indexed(Side s) {
        if (s.index == null) s.index = norm(s.name + " " + s.abbr + " " + side(s.code).name);
        return s.index;
      }

      String norm(String s) {
        return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "")
            .toLowerCase(Locale.ROOT);
      }
    }
    Picker picker = new Picker();
    list.setAdapter(picker);
    for (int i = 0; !newsOnly && i < 3; i++) {
      int f = i;
      TextView t = text(new String[] {"All", "Teams", "Leagues"}[i], 14, true);
      pad(t, 4, 10);
      t.setGravity(Gravity.CENTER);
      if (i != 0) gap(filters, 6);
      grow(filters, t);
      tap(
          t,
          () -> {
            picker.filter = f;
            picker.refresh();
          });
    }
    picker.refresh();
    list.setOnItemClickListener(
        (a, v, k, id) -> {
          Side s = picker.getItem(k);
          if (newsOnly) {
            feedback(v);
            selectNewsTeam(s);
            return;
          }
          if (s == home) {
            toast("Choose a different home team before removing this one");
            return;
          }
          if (!saved.remove(s.id)) saved.add(s.id);
          store("following", new JSONArray(saved));
          picker.notifyDataSetChanged();
          feedback(v);
        });
    search.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

          public void afterTextChanged(Editable e) {
            search.removeCallbacks(picker.update);
            search.postDelayed(picker.update, 95);
          }

          public void onTextChanged(CharSequence s, int a, int b, int c) {}
        });
  }

  void barca() {
    if (activeSide == null) activeSide = primaryClub();
    Side s = activeSide;
    LinearLayout p = screen(), h = header(p, "Football"), content = box(false);
    btn(h, "tune", "Manage teams and leagues", this::manageTeams);
    btn(h, "refresh", "Update matches", () -> loadScores(s, true));
    HorizontalScrollView rail = new HorizontalScrollView(this);
    rail.setHorizontalScrollBarEnabled(false);
    LinearLayout strip = box(true);
    rail.addView(strip);
    put(p, rail, -1, -2);
    LinkedHashSet<String> ids = following();
    ids.add(s.id);
    ids.add(primaryClub().code);
    ids.add("eng.1");
    ids.add("uefa.champions");
    for (String id : ids) {
      Side team = side(id);
      LinearLayout v = box(true);
      pad(v, 12, 8);
      v.setBackground(pill(team == s ? accent : card, 25));
      put(v, crest(team.id), 25, 25);
      gap(v, 7);
      TextView name = text(team.name, 14, true);
      name.setTextColor(team == s ? on : fg);
      v.addView(name);

      strip.addView(v);
      gap(strip, 6);
      tap(
          v,
          () -> {
            if (team != s) openFootball(team);
          });
      if (team == s)
        v.post(
            () ->
                rail.scrollTo(Math.max(0, v.getLeft() - (rail.getWidth() - v.getWidth()) / 2), 0));
    }
    gap(p, 10);
    LinearLayout chooser = box(true);
    shortcut(chooser, "add", "Teams & leagues", false, this::manageTeams);
    p.addView(chooser);
    gap(p, 10);
    p.addView(content);
    if (!s.league && s != primaryClub())
      item(
          p,
          "star",
          "Set as home team",
          s.name,
          () -> {
            setPrimary(s);
            openFootball(s);
          });
    setting(p, "Matches shortcut on Home", "matchPill", false);
    setting(p, "Next match on Home", "matchCard", false);
    setting(p, "Club colors", "clubColor", true);
    p.addView(text("Match times in Baghdad  ·  Scores via ESPN", 13, false));
    watch(content, s, 1);
  }

  static class Slate {
    ArrayList<Match> games = new ArrayList<>();
    long checked;
    boolean partial;

    Match featured() {
      for (Match m : games) if (m.live()) return m;
      for (Match m : games) if (m.next()) return m;
      return null;
    }

    boolean fresh() {
      Match m = featured();
      long now = System.currentTimeMillis();
      for (Match game : games)
        if (game.state.equals("pre") && game.at <= now && game.at > now - 14400000)
          return now - checked < 55000;
      return now - checked
          < (partial || m == null || m.live() || m.at - now < 3600000 ? 55000 : 600000);
    }
  }

  final LruCache<String, Slate> scores = new LruCache<>(12);
  final Set<String> fetching = new HashSet<>();
  final ExecutorService sports = Executors.newFixedThreadPool(2);
  final Map<LinearLayout, Integer> scoreViews = new LinkedHashMap<>();
  Side watched;
  final Runnable scoreTick =
      new Runnable() {
        public void run() {
          if (watched == null || isDestroyed()) return;
          if (hasWindowFocus()) loadScores(watched, false);
          shell.postDelayed(this, 60000);
        }
      };

  void watch(LinearLayout v, Side s, int kind) {
    scoreViews.put(v, kind);
    watched = s;
    renderScore(v, kind, s, scores.get(s.id));
    loadScores(s, false);
    shell.removeCallbacks(scoreTick);
    shell.postDelayed(scoreTick, 60000);
  }

  void renderScore(LinearLayout root, int kind, Side s, Slate table) {
    if (kind == 2) {
      LinearLayout mid = (LinearLayout) root.getChildAt(1);
      TextView a = (TextView) mid.getChildAt(0), b = (TextView) mid.getChildAt(1);
      Match m = table == null ? null : table.featured();
      FrameLayout pair = (FrameLayout) root.getChildAt(0);
      ImageView home = (ImageView) pair.getChildAt(0), away = (ImageView) pair.getChildAt(1);
      bindCrest(home, m == null ? s.id : m.homeId);
      bindCrest(away, m == null ? null : m.awayId);
      int size = dp(m == null ? 22 : 17);
      home.setLayoutParams(new FrameLayout.LayoutParams(size, size,
          m == null ? Gravity.CENTER : Gravity.START | Gravity.TOP));
      away.setVisibility(m == null ? View.GONE : View.VISIBLE);
      boolean live = m != null && m.live(),
          old = table != null && (table.partial || !table.fresh());
      String title = m == null ? s.name : m.shortName;
      String details =
          table == null
              ? "Checking fixtures…"
              : m == null
                  ? (old ? "Tap to retry" : "No fixture listed")
                  : live ? (old ? "Saved " : "LIVE  ") + m.score : compactTime(m);
      if (!title.contentEquals(a.getText()) || !details.contentEquals(b.getText())) {
        a.setText(title);
        b.setText(details);
        b.setTextColor(live ? accent : muted);
        root.setContentDescription(title + ", " + details);
        if (root.isAttachedToWindow()) {
          b.setAlpha(.45f);
          b.animate().alpha(1).setDuration(ms(150)).start();
        }
      }
    } else if (kind == 3) drawMatchRail(root, s, table);
    else drawMatches(root, kind == 1, table != null && table.partial, s, table);
  }

  String compactTime(Match m) {
    return java.time.Instant.ofEpochMilli(m.at)
        .atZone(java.time.ZoneId.of("Asia/Baghdad"))
        .format(
            java.time.format.DateTimeFormatter.ofPattern(
                m.confirmed ? "d MMM  ·  h:mm a" : "d MMM  ·  'TBC'", Locale.ENGLISH));
  }

  void matchShortcut(LinearLayout row) {
    Side s = primaryClub();
    LinearLayout pill = box(true);
    pill.setTag("matchPill");
    pill.setMinimumHeight(dp(num("actionH", 50)));
    pill.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    pill.setPaddingRelative(dp(7),0,dp(9),0);
    pill.setBackground(pill(card, 26));
    FrameLayout pair = new FrameLayout(this);
    shortcutBadges.bind(this, pair, "Matches", selected);
    pad(pair,5,5);
    pair.addView(crest(null));
    pair.addView(crest(null), new FrameLayout.LayoutParams(dp(17),dp(17),Gravity.BOTTOM | Gravity.END));
    put(pill, pair, 36, 36);
    gap(pill,8);
    LinearLayout center = box(false);
    grow(pill, center);
    for (int i = 0; i < 2; i++) {
      TextView t = line("", i == 0 ? 14 : 11);
      t.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
      t.setTypeface(Typeface.DEFAULT_BOLD);
      t.setIncludeFontPadding(false);
      t.setAutoSizeTextTypeUniformWithConfiguration(
          9, i == 0 ? 14 : 11, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
      put(center, t, -1, i == 0 ? 18 : 15);
    }
    grow(row, pill);
    tap(pill, () -> openFootball(s));
    BrowserMotion.press(this,pill,pair);
    pill.setOnLongClickListener(
        v -> {
          manageTeams();
          return true;
        });
    watch(pill, s, 2);
  }

  void loadScores(Side s, boolean force) {
    Slate cached = scores.get(s.id);
    if (!force && cached != null && cached.fresh() || sports.isShutdown() || !fetching.add(s.id))
      return;
    sports.execute(
        () -> {
          File file = new File(getCacheDir(), "fixtures-" + s.id + ".json");
          Slate saved = cached;
          if (saved == null && file.isFile())
            try {
              saved =
                  decodeSlate(
                      new JSONArray(
                          new String(java.nio.file.Files.readAllBytes(file.toPath()), "UTF-8")),
                      file.lastModified(),
                      false);
              if (!saved.fresh()) saved.partial = true;
            } catch (Exception ignored) {
            }
          if (saved != null && !force && saved.fresh() && !saved.partial) {
            publishScores(s, saved);
            return;
          }
          if (saved != null && cached == null) {
            Slate prior = saved;
            runOnUiThread(() -> displayScores(s, prior));
          }
          JSONArray events = new JSONArray();
          boolean failed = Football.fixtures(events, s.id, s.name, s.league);
          if (events.length() == 0 || (failed && !Football.hasUpcoming(events))) {
          int fromPages = events.length();
          String path =
              espn + (s.league ? s.code + "/scoreboard" : "all/teams/" + s.id + "/schedule");
          if (s.league) {
            try {
              JSONObject board = new JSONObject(fetchText(path));
              addEvents(events, board);
              JSONArray dates =
                  board.getJSONArray("leagues").getJSONObject(0).getJSONArray("calendar");
              String today =
                  java.time.LocalDate.now(java.time.ZoneId.of("America/New_York")).toString();
              String last = "", next = "";
              for (int i = 0; i < dates.length(); i++) {
                String d = dates.optString(i);
                if (d.length() < 10) continue;
                d = d.substring(0, 10);
                if (d.compareTo(today) < 0) last = d;
                else if (d.compareTo(today) > 0) {
                  next = d;
                  break;
                }
              }
              for (String day : new String[] {last, next})
                if (!day.isEmpty())
                  try {
                    addEvents(
                        events, new JSONObject(fetchText(path + "?dates=" + day.replace("-", ""))));
                  } catch (Exception e) {
                    failed = true;
                  }
            } catch (Exception e) {
              failed = true;
            }
          } else {
            for (String suffix : new String[] {"?fixture=true", ""})
              try {
                addEvents(events, new JSONObject(fetchText(path + suffix)));
              } catch (Exception e) {
                failed = true;
              }
          }
          if (!s.league) {
            long now = System.currentTimeMillis();
            String league = s.code;
            boolean near = false, hasLive = false;
            for (int j = 0; j < events.length(); j++)
              try {
                JSONObject e = events.getJSONObject(j);
                Match candidate = new Match(e, "");
                if (candidate.live()) hasLive = true;
                if (Math.abs(candidate.at - now) < 4 * 3600000L && candidate.state.equals("pre")) {
                  near = true;
                  league = e.getJSONObject("league").getString("slug");
                }
              } catch (Exception ignore) {
              }
            if (saved != null)
              for (Match game : saved.games)
                if ((game.state.equals("pre") || game.live())
                    && Math.abs(game.at - now) < 4 * 3600000L) {
                  near = true;
                  if (!game.competitionKey.isEmpty()) league = game.competitionKey;
                }
            if (near && !hasLive && league.matches("[a-z0-9._-]+"))
              try {
                JSONObject board = new JSONObject(fetchText(espn + league + "/scoreboard"));
                JSONArray games = board.getJSONArray("events");
                for (int k = 0; k < games.length(); k++) {
                  JSONObject ev = games.getJSONObject(k);
                  JSONArray sides =
                      ev.getJSONArray("competitions").getJSONObject(0).getJSONArray("competitors");
                  for (int j = 0; j < sides.length(); j++)
                    if (s.id.equals(sides.getJSONObject(j).getJSONObject("team").optString("id"))) {
                      ev.put("league", board.getJSONArray("leagues").getJSONObject(0));
                      events.put(ev);
                      break;
                    }
                }
              } catch (Exception ignore) {
              }
          }
          if (events.length() > fromPages && Football.hasUpcoming(events)) failed = false;
          }
          Slate out = decodeSlate(events, System.currentTimeMillis(), failed);
          if (out.games.isEmpty() && saved != null && !saved.games.isEmpty()) failed = true;
          if (failed && saved != null) {
            out.partial = true;
            Set<String> known = new HashSet<>();
            for (Match m : out.games) known.add(m.id);
            for (Match m : saved.games) if (known.add(m.id)) out.games.add(m);
            out.games.sort(Comparator.comparingLong(m -> m.at));
          }
          if (events.length() > 0 && !out.partial)
            try {
              java.nio.file.Files.write(file.toPath(), events.toString().getBytes("UTF-8"));
            } catch (Exception ignore) {
            }
          publishScores(s, out);
        });
  }

  void addEvents(JSONArray into, JSONObject response) throws Exception {
    JSONArray events = response.getJSONArray("events");
    for (int i = 0; i < events.length(); i++) {
      JSONObject source = events.getJSONObject(i);
      JSONObject compact = new JSONObject();
      for (String key : new String[] {"id", "date", "timeValid", "competitions", "league"})
        compact.put(key, source.opt(key));
      into.put(compact);
    }
  }

  Slate decodeSlate(JSONArray events, long stamp, boolean failed) {
    Slate out = new Slate();
    out.checked = stamp;
    out.partial = failed;
    Map<String, Match> all = new HashMap<>();
    for (int i = 0; i < events.length(); i++)
      try {
        JSONObject e = events.getJSONObject(i), l = e.optJSONObject("league");
        Match m = new Match(e, l == null ? "League" : l.optString("shortName", "Football"));
        all.put(m.id, m);
      } catch (Exception bad) {
        out.partial = true;
      }
    out.games.addAll(all.values());
    out.games.sort(Comparator.comparingLong(m -> m.at));
    return out;
  }

  void publishScores(Side s, Slate out) {
    runOnUiThread(
        () -> {
          fetching.remove(s.id);
          if (!isDestroyed()) displayScores(s, out);
        });
  }

  void displayScores(Side s, Slate out) {
    scores.put(s.id, out);
    if (watched != s) return;
    for (Map.Entry<LinearLayout, Integer> e : scoreViews.entrySet())
      renderScore(e.getKey(), e.getValue(), s, out);
  }

  static class Match {
    long at;
    String shortName, name, score, detail, id, competition, state;
    String homeId, awayId;
    String competitionKey;
    boolean confirmed;

    Match(JSONObject e, String league) throws Exception {
      competitionKey =
          e.optJSONObject("league") == null ? "" : e.optJSONObject("league").optString("slug");
      id = e.getString("id");
      competition = league;
      at =
          java.time.Instant.from(
                  java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME.parse(
                      e.getString("date")))
              .toEpochMilli();
      confirmed = e.optBoolean("timeValid", true);
      JSONObject game = e.getJSONArray("competitions").getJSONObject(0),
          status = game.getJSONObject("status").getJSONObject("type");
      state = status.optString("state");
      detail = status.optString("shortDetail");
      JSONArray sides = game.getJSONArray("competitors");
      JSONObject a = sides.getJSONObject(0), b = sides.getJSONObject(1);
      if ("away".equals(a.optString("homeAway"))) {
        JSONObject tmp = a;
        a = b;
        b = tmp;
      }
      homeId = a.getJSONObject("team").optString("id", a.optString("id"));
      awayId = b.getJSONObject("team").optString("id", b.optString("id"));
      shortName =
          a.getJSONObject("team")
                  .optString(
                      "abbreviation", a.getJSONObject("team").optString("shortDisplayName", "Home"))
              + "  ·  "
              + b.getJSONObject("team")
                  .optString(
                      "abbreviation",
                      b.getJSONObject("team").optString("shortDisplayName", "Away"));
      name =
          a.getJSONObject("team").getString("displayName")
              + "  vs  "
              + b.getJSONObject("team").getString("displayName");
      score = goals(a) + " – " + goals(b);
      if ("pre".equals(state) && !"STATUS_SCHEDULED".equals(status.optString("name")))
        confirmed = false;
    }

    String goals(JSONObject side) {
      JSONObject score = side.optJSONObject("score");
      return score == null ? side.optString("score", "–") : score.optString("displayValue", "–");
    }

    String when() {
      return java.time.Instant.ofEpochMilli(at)
          .atZone(java.time.ZoneId.of("Asia/Baghdad"))
          .format(
              java.time.format.DateTimeFormatter.ofPattern(
                  confirmed ? "EEE, d MMM  ·  h:mm a" : "d MMM  ·  'Time TBC'", Locale.ENGLISH));
    }

    boolean live() {
      return state.equals("in") && Math.abs(System.currentTimeMillis() - at) < 4 * 3600000L;
    }

    boolean next() {
      return state.equals("pre") && at > System.currentTimeMillis();
    }
  }

  void drawMatches(LinearLayout root, boolean hub, boolean stale, Side s, Slate slate) {
    root.removeAllViews();
    ArrayList<Match> data = slate == null ? new ArrayList<>() : new ArrayList<>(slate.games);
    Match next = slate == null ? null : slate.featured();

    boolean club = hub ? flag("clubColor", true) : !flag("matchTheme", !flag("clubColor", true));
    int size = hub ? 0 : val("matchSize");
    int logoSize = size == 1 ? 32 : size == 2 ? 58 : 44;
    LinearLayout banner = box(false);
    banner.setTag("matchBanner");
    pad(
        banner,
        size == 1 ? 12 : 17,
        hub ? 15 : size == 1 ? 8 : size == 2 ? 24 : num("matchPad", 15));
    int surface = club ? tint(card, s.color, dark ? .24f : .12f) : card;
    GradientDrawable g = pill(surface, 24);
    g.setStroke(dp(1), club ? tint(s.color, fg, .24f) : tint(card, accent, .45f));
    banner.setBackground(g);
    LinearLayout top = box(true);
    TextView label = text(s.name.toUpperCase(Locale.ROOT), 12, true);
    label.setLetterSpacing(.1f);
    label.setTextColor(club ? tint(s.color, fg, dark ? .35f : .18f) : accent);
    grow(top, label);
    TextView status =
        text(next != null && next.live() ? (stale ? "SAVED" : "LIVE") : "NEXT MATCH", 11, true);
    status.setTextColor(fg);
    top.addView(status);
    banner.addView(top);
    gap(banner, size == 1 ? 4 : 10);
    TextView title =
        text(
            next != null
                ? next.name
                : stale
                    ? "Fixtures unavailable"
                    : slate == null ? "Checking fixtures…" : "No upcoming match listed",
            size == 1 ? 15 : size == 2 ? 23 : 19,
            true);
    title.setTextColor(fg);
    if (next == null) banner.addView(title);
    else {
      LinearLayout sides = box(true);
      put(sides, crest(next.homeId), logoSize, logoSize);
      gap(sides, 8);
      title.setGravity(Gravity.CENTER);
      grow(sides, title);
      gap(sides, 8);
      put(sides, crest(next.awayId), logoSize, logoSize);
      put(banner, sides, -1, -2);
    }
    gap(banner, 6);
    if (next != null) {
      TextView detail =
          text(
              (size == 1 ? "" : (s.league ? s.name : next.competition) + "\n")
                  + (next.live() ? next.score + "  ·  " + next.detail : next.when() + "  Baghdad"),
              14,
              false);
      detail.setTextColor(muted);
      detail.setGravity(Gravity.CENTER);
      banner.addView(detail);
    }
    Match target = next;
    tap(
        banner,
        () -> {
          if (!hub) openFootball(s);
          else if (target != null) matchOptions(target);
          else loadScores(s, true);
        });
    root.addView(banner);
    gap(root, 10);
    if (!hub) return;
    LinearLayout buttons = box(true);
    shortcut(buttons, "grid_view", "Table", true, () -> standings(s));
    gap(buttons, 8);
    if (s.league) shortcut(buttons, "star", "Manage", false, this::manageTeams);
    else shortcut(buttons, "star", "My player", false, () -> players(s));
    root.addView(buttons);
    gap(root, 10);
    LinearLayout news = box(true);
    shortcut(news, "public", "News", false, () -> clubNews(s.name + " football"));
    gap(news, 8);
    shortcut(news, "search", "Team news", false, () -> clubNews(s.name + " injury OR transfer"));
    root.addView(news);
    String player = prefs.getString(playerKey(s), "");
    if (!player.isEmpty()) {
      gap(root, 8);
      item(root, "star", player, "Player news", () -> clubNews(s.name + " " + player));
    }
    gap(root, 12);
    if (slate != null && !data.isEmpty() && stale) root.addView(text("Showing saved or partial results", 13, false));
    root.addView(text("Fixtures", 21, true));
    gap(root, 6);
    int n = 0;
    for (Match m : data)
      if (m.live() || m.next()) {
        if (n++ >= 10) break;
        fixtureRow(
            root,
            m,
            (s.league ? s.name : m.competition)
                + " · "
                + (m.live() ? m.score + " · " + m.detail : m.when()));
      }
    if (n == 0 && slate != null) {
      action(root, "public", "Open schedule", () -> go(Football.WEB + (s.league
          ? "schedule/_/league/" : "team/fixtures/_/id/") + s.id));
    }
    gap(root, 12);
    root.addView(text("Recent results", 21, true));
    gap(root, 6);
    Collections.reverse(data);
    n = 0;
    for (Match m : data)
      if (m.state.equals("post")) {
        if (n++ >= 7) break;
        fixtureRow(
            root,
            m,
            m.score
                + "  ·  "
                + (s.league ? s.name : m.competition)
                + "  ·  "
                + m.when().split("  ·")[0]);
      }
    if (n == 0 && slate != null) root.addView(text("No recent results listed", 14, false));
    gap(root, 10);
  }

  TextView fixtureLabel(String value, int sp, boolean bold, int gravity) {
    TextView label = text(value, sp, bold);
    label.setSingleLine();
    label.setEllipsize(TextUtils.TruncateAt.END);
    label.setIncludeFontPadding(false);
    label.setGravity(gravity);
    label.setAutoSizeTextTypeUniformWithConfiguration(9, sp, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
    return label;
  }

  void drawMatchRail(LinearLayout root, Side s, Slate slate) {
    int offset = root.getChildAt(0) instanceof Rail ? root.getChildAt(0).getScrollX() : 0;
    root.removeAllViews();
    Rail rail = homeRail();
    root.addView(rail, -1, -2);
    ArrayList<Match> games = new ArrayList<>();
    if (slate != null) {
      for (Match match : slate.games)
        if (match.live() || match.next()) games.add(match);
      games.sort(
          (a, b) -> {
            if (a.live() != b.live()) return a.live() ? -1 : 1;
            return Long.compare(a.at, b.at);
          });
    }
    if (games.isEmpty()) {
      LinearLayout empty = box(false);
      empty.setGravity(Gravity.CENTER_VERTICAL);
      empty.setBackground(pill(card, 23));
      pad(empty, 16, 14);
      empty.addView(
          text(
              slate == null ? "Checking " + s.name + " fixtures…" : "No upcoming matches listed",
              14,
              true));
      TextView hint = text("Tap to open your team's fixtures", 12, false);
      hint.setTextColor(muted);
      empty.addView(hint);
      tap(empty, () -> openFootball(s));
      put(rail.content, empty, HOME_CARD_WIDTH, HOME_CARD_HEIGHT);
      return;
    }
    if (offset > 0) rail.post(() -> rail.scrollTo(offset, 0));
    int count = Math.min(5, games.size());
    for (int i = 0; i < count; i++) {
      Match match = games.get(i);
      LinearLayout tile = box(false);
      tile.setBackground(pill(tint(card, accent, dark ? .12f : .055f), 23));
      pad(tile, 14, 10);
      LinearLayout meta = box(true);
      meta.setBaselineAligned(false);
      TextView competition = fixtureLabel(match.competition, 12, false, Gravity.START | Gravity.CENTER_VERTICAL);
      competition.setTextColor(muted);
      meta.addView(competition, new LinearLayout.LayoutParams(0, -1, 1));
      gap(meta, 6);
      String status = match.live() ? (slate.partial ? "SAVED" : "LIVE") : "UPCOMING";
      TextView state = fixtureLabel(status, 11, true, Gravity.END | Gravity.CENTER_VERTICAL);
      state.setTextColor(match.live() ? 0xffc34242 : accent);
      put(meta, state, 76, -1);
      put(tile, meta, -1, 18);
      LinearLayout crests = box(true);
      crests.setGravity(Gravity.CENTER);
      crests.setBaselineAligned(false);
      crests.addView(crest(match.homeId), new LinearLayout.LayoutParams(0, dp(36), 1));
      TextView versus = fixtureLabel(match.live() ? match.score : "VS", 16, true, Gravity.CENTER);
      crests.addView(versus, new LinearLayout.LayoutParams(0, -1, 1));
      crests.addView(crest(match.awayId), new LinearLayout.LayoutParams(0, dp(36), 1));
      grow(tile, crests);
      TextView teams = fixtureLabel(match.shortName.replace("  ·  ", "   vs   "), 14, true, Gravity.CENTER);
      put(tile, teams, -1, 21);
      String details = match.live() ? match.detail : match.when();
      TextView time = fixtureLabel(details, 12, false, Gravity.CENTER);
      time.setTextColor(muted);
      put(tile, time, -1, 18);
      tile.setContentDescription(match.name + ", " + match.competition + ", " + status + ", "
          + (match.live() ? match.score + ", " : "") + details);
      tap(tile, () -> openFootball(s));
      put(rail.content, tile, HOME_CARD_WIDTH, HOME_CARD_HEIGHT);
      if (i < count - 1) gap(rail.content, 10);
    }
  }

  void matchOptions(Match m) {
    choose(
        m.name,
        m.next() && m.confirmed
            ? new String[] {"Match details", "Add calendar reminder"}
            : new String[] {"Match details"},
        i -> {
          if (i == 0) newTab("https://www.espn.com/soccer/match/_/gameId/" + m.id);
          else
            try {
              startActivity(
                  new Intent(
                          Intent.ACTION_INSERT,
                          android.provider.CalendarContract.Events.CONTENT_URI)
                      .putExtra("title", m.name)
                      .putExtra(
                          "description", m.competition + " · Set your match reminder in Calendar.")
                      .putExtra("beginTime", m.at)
                      .putExtra("endTime", m.at + 7200000L)
                      .putExtra("allDay", false)
                      .putExtra("hasAlarm", true));
            } catch (Exception e) {
              toast("No calendar app available");
            }
        });
  }

  String playerKey(Side s) {
    return s.id.equals("83") ? "favouritePlayer" : "player-" + s.id;
  }

  void clubNews(String q) {
    LinearLayout p = box(false);
    p.addView(text("Football news", 22, true));
    gap(p, 8);
    LinearLayout rows = box(false);
    p.addView(rows);
    rows.addView(text("Loading…", 14, false));
    popup(p);
    worker.execute(
        () -> {
          try {
            List<String[]> results =
                News.parse(
                    News.fetch(
                        "https://news.google.com/rss/search?q="
                            + Uri.encode(q)
                            + "&hl=en-US&gl=US&ceid=US:en",
                        3000000));
            runOnUiThread(
                () -> {
                  if (!rows.isAttachedToWindow()) return;
                  rows.removeAllViews();
                  for (String[] r : results) action(rows, null, r[0], () -> go(r[1]));
                });
          } catch (Exception e) {
            runOnUiThread(
                () -> {
                  rows.removeAllViews();
                  action(rows, "search", "Search for updates", () -> go(resolve(q)));
                });
          }
        });
  }

  void standings(Side side) {
    LinearLayout p = box(false);
    p.addView(text(side(side.code).name, 23, true));
    gap(p, 8);
    LinearLayout columnNames = box(true);
    pad(columnNames, 10, 5);
    put(columnNames, line("#", 13), 33, -2);
    grow(columnNames, line("Club", 13));
    put(columnNames, line("Played", 12), 55, -2);
    put(columnNames, line("Pts", 12), 32, -2);
    p.addView(columnNames);
    LinearLayout rows = box(false);
    p.addView(rows);
    rows.addView(text("Loading table…", 15, false));
    popup(p);
    worker.execute(
        () -> {
          try {
            JSONArray clubs = Football.standings(side.code);
            runOnUiThread(
                () -> {
                  rows.removeAllViews();
                  for (int i = 0; i < clubs.length(); i++)
                    try {
                      JSONObject c = clubs.getJSONObject(i), team = c.getJSONObject("team");
                      Map<String, String> stats = new HashMap<>();
                      JSONArray values = c.getJSONArray("stats");
                      for (int j = 0; j < values.length(); j++) {
                        JSONObject s = values.getJSONObject(j);
                        stats.put(s.getString("name"), s.getString("displayValue"));
                      }
                      LinearLayout row = box(true);
                      row.setBackground(
                          pill(
                              (side.league ? primaryClub().id : side.id)
                                      .equals(team.getString("id"))
                                  ? selected
                                  : card,
                              13));
                      pad(row, 10, 9);
                      put(row, line(stats.get("rank"), 14), 33, -2);
                      put(row, crest(team.getString("id")), 23, 23);
                      gap(row, 7);
                      grow(row, line(team.getString("displayName"), 15));
                      put(row, line(stats.get("gamesPlayed"), 14), 55, -2);
                      put(row, text(stats.get("points"), 15, true), 32, -2);
                      rows.addView(row);
                      gap(rows, 3);
                    } catch (Exception ignored) {
                    }
                });
          } catch (Exception e) {
            runOnUiThread(
                () -> {
                  rows.removeAllViews();
                  action(
                      rows,
                      "public",
                      "Open standings",
                      () -> go("https://www.espn.com/soccer/standings/_/league/" + side.code));
                });
          }
        });
  }

  void players(Side side) {
    LinearLayout p = box(false);
    p.addView(text("Favorite player", 22, true));
    gap(p, 10);
    action(p, "edit", "Enter a name", () -> prompt("Player name", "", this::favorite));
    action(p, "close", "Clear favorite", () -> favorite(""));
    popup(p);
    worker.execute(
        () -> {
          try {
            JSONArray squad =
                Football.players(side.id);
            runOnUiThread(
                () -> {
                  for (int i = 0; i < squad.length(); i++) {
                    if (squad.optJSONObject(i) == null) continue;
                    String name = squad.optJSONObject(i).optString("displayName");
                    action(p, "person", name, () -> favorite(name));
                  }
                });
          } catch (Exception ignored) {
            runOnUiThread(() -> {
              if (p.isAttachedToWindow()) action(p, "public", "Open squad",
                  () -> go(Football.WEB + "team/squad/_/id/" + side.id));
            });
          }
        });
  }

  void favorite(String name) {
    prefs.edit().putString(playerKey(activeSide), name).apply();
    show("barca");
  }

  boolean launching = true;

  class Waves extends ImageView {
    Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    Path[] bands = {
      new Path() {
        {
          moveTo(24, 44);
          cubicTo(31, 20, 63, 12, 81, 35);
          quadTo(83, 38, 80, 40);
          cubicTo(60, 53, 47, 30, 24, 44);
          close();
        }
      },
      new Path() {
        {
          moveTo(22, 51);
          cubicTo(42, 32, 60, 63, 85, 45);
          quadTo(88, 52, 86, 61);
          cubicTo(65, 80, 47, 49, 23, 66);
          quadTo(20, 60, 22, 51);
          close();
        }
      },
      new Path() {
        {
          moveTo(27, 72);
          cubicTo(44, 58, 61, 82, 83, 69);
          cubicTo(73, 89, 42, 94, 27, 72);
          close();
        }
      }
    };
    long start = SystemClock.uptimeMillis(), intro;
    int style = val("waveMode");
    boolean motionEnabled = ms(100) > 0;

    Waves() {
      super(Main.this);
      pen.setColor(muted);
      intro = ms(launching ? 420 : newMotion ? 220 : 0);
    }

    protected void onDraw(Canvas c) {
      long t = SystemClock.uptimeMillis() - start;
      boolean motion = motionEnabled && android.animation.ValueAnimator.areAnimatorsEnabled();
      float f = motion && t < intro ? (1 - t / (float) intro) * (1 - t / (float) intro) : 0;
      float wave = motion ? (float) Math.sin((t - intro) * .003) : 0;
      float scale = getWidth() / 108f * (1 - .23f * f + (style == 2 ? .045f * wave : 0));
      c.translate(getWidth() / 2f, getHeight() / 2f);
      c.scale(scale, scale);
      c.translate(-54, -54);
      for (int i = 0; i < 3; i++) {
        c.save();
        float flow =
            style == 1
                ? wave
                : style == 3 && (t - intro) % 8000 < 1050
                    ? (float) Math.sin((t - intro) % 8000 * .006)
                    : 0;
        c.translate((i == 1 ? -1 : 1) * (flow * 3 + f * 18), (i - 1) * 12 * f);
        c.drawPath(bands[i], pen);
        c.restore();
      }
      if (f > 0) postInvalidateOnAnimation();
      else if (motion && style != 0)
        if (style == 3 && (t - intro) % 8000 >= 1050)
          postInvalidateDelayed(8000 - (t - intro) % 8000);
        else postInvalidateOnAnimation();
    }
  }

  TextView word(String name, int size) {
    TextView v = text(name, num("wordSize", size), true);
    v.setTypeface(
        Typeface.create(
            Typeface.create(
                new String[] {
                      "sans-serif",
                      "sans-serif-rounded",
                      "sans-serif-condensed",
                      "serif",
                      "monospace"
                    }
                    [val("wordFont")],
                0),
            num("weight", 750),
            false));
    if (launching || newMotion) {
      v.setTranslationX(-dp(9));
      v.setAlpha(0);
      v.animate().alpha(1).translationX(0).setDuration(ms(launching ? 355 : 200)).start();
    }
    return v;
  }

  android.animation.ValueAnimator addressMotion;

  void collapseAddress(int y, int old) {
    if (quick
        || !page.equals("web")
        || !flag("autoAddress", false)
        || Math.abs(y - old) < 3 && y > 0) return;
    View h = stage.findViewWithTag("webHeader");
    if (h == null || h.getHeight() == 0) return;
    boolean hide = y > old && y > dp(64);
    if (h.isSelected() == hide) return;
    h.setSelected(hide);
    boolean low = flag("bottomUrl", false);
    if (floatingAddress != null) {
      LinearLayout overlay = floatingAddress;
      overlay.animate().cancel();
      if (!hide) overlay.setVisibility(View.VISIBLE);
      overlay.animate().alpha(hide ? 0f : 1f).translationY(hide ? dp(8) : 0)
          .setDuration(ms(150)).withEndAction(() -> {
            if (hide && h.isSelected()) overlay.setVisibility(View.INVISIBLE);
          }).start();
      return;
    }
    LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) h.getLayoutParams();
    if (addressMotion != null) addressMotion.cancel();
    addressMotion =
        android.animation.ValueAnimator.ofInt(
            low ? lp.bottomMargin : lp.topMargin, hide ? -h.getHeight() : 0);
    addressMotion.setDuration(ms(185));
    addressMotion.addUpdateListener(
        a -> {
          if (low) lp.bottomMargin = (int) a.getAnimatedValue();
          else lp.topMargin = (int) a.getAnimatedValue();
          h.setLayoutParams(lp);
        });
    addressMotion.start();
  }

  File pinFile(String url) {
    return local("custom-" + UUID.nameUUIDFromBytes(site(url).getBytes()) + ".png");
  }

  File pendingIcon;

  void saveIcon(Bitmap b, File file) {
    try (FileOutputStream f = new FileOutputStream(file)) {
      b.compress(Bitmap.CompressFormat.PNG, 100, f);
      show("home");
    } catch (Exception e) {
      toast("Cannot save icon");
    }
  }

  void loadIcon(Uri uri) {
    File file = pendingIcon;
    if (file == null || uri == null) return;
    worker.execute(
        () -> {
          try {
            Bitmap b =
                ImageDecoder.decodeBitmap(
                    ImageDecoder.createSource(getContentResolver(), uri),
                    (d, info, s) -> {
                      d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                      d.setTargetSize(144, 144);
                    });
            runOnUiThread(() -> saveIcon(b, file));
          } catch (Exception e) {
            runOnUiThread(() -> toast("Cannot read icon"));
          }
        });
  }

  void packs() {
    Map<String, String> names = new TreeMap<>();
    android.content.pm.PackageManager pm = getPackageManager();
    for (String action :
        new String[] {
          "org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.gau.go.launcherex.theme"
        })
      for (android.content.pm.ResolveInfo r : pm.queryIntentActivities(new Intent(action), 0))
        names.put(r.loadLabel(pm).toString(), r.activityInfo.packageName);
    if (names.isEmpty()) {
      toast("No compatible icon packs found");
      return;
    }
    String[] a = names.keySet().toArray(new String[0]);
    choose("Icon packs", a, i -> packIcons(names.get(a[i])));
  }

  void packIcons(String pkg) {
    try {
      Resources r = getPackageManager().getResourcesForApplication(pkg);
      ArrayList<String> keys = new ArrayList<>();
      for (String key : new String[] {"drawable", "appfilter"}) {
        int id = r.getIdentifier(key, "xml", pkg);
        if (id == 0) continue;
        try (XmlResourceParser x = r.getXml(id)) {
          while (x.next() != 1)
            if (x.getEventType() == 2) {
              String name = x.getAttributeValue(null, "drawable");
              if (name != null) keys.add(name);
            }
        }
        if (!keys.isEmpty()) break;
      }
      if (keys.isEmpty()) {
        toast("Pack has no compatible icon index");
        return;
      }
      LinearLayout p = box(false), grid = box(false);
      EditText q = new EditText(this);
      q.setHint("Find an icon");
      q.setTextColor(fg);
      q.setHintTextColor(muted);
      p.addView(q);
      p.addView(grid);
      Runnable render =
          () -> {
            grid.removeAllViews();
            LinearLayout row = null;
            int n = 0;
            String term = q.getText().toString().trim().toLowerCase(Locale.ROOT);
            for (String name : keys)
              if (name.toLowerCase(Locale.ROOT).contains(term)) {
                try {
                  Drawable d = r.getDrawable(r.getIdentifier(name, "drawable", pkg), null);
                  if (n % 5 == 0) {
                    row = box(true);
                    grid.addView(row);
                  }
                  ImageView icon = new ImageView(this);
                  icon.setImageDrawable(d);
                  icon.setContentDescription(name);
                  pad(icon, 5, 5);
                  row.addView(icon, new LinearLayout.LayoutParams(0, dp(54), 1));
                  tap(
                      icon,
                      () -> {
                        Bitmap b = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888);
                        d.setBounds(0, 0, 144, 144);
                        d.draw(new Canvas(b));
                        saveIcon(b, pendingIcon);
                      });
                  if (++n == 60) break;
                } catch (Exception ignored) {
                }
              }
          };
      q.addTextChangedListener(
          new TextWatcher() {
            public void onTextChanged(CharSequence s, int i, int a, int b) {
              q.removeCallbacks(render);
              q.postDelayed(render, 180);
            }

            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

            public void afterTextChanged(Editable e) {}
          });
      render.run();
      popup(p);
    } catch (Exception e) {
      toast("Could not read this pack");
    }
  }

  public void onBackPressed() {
    if (editing) {
      editHome();
      return;
    }
    if (page.equals("menu") && !locked) {
      show(screens.parent("menu"));
      return;
    }
    if (page.equals("newsTeam") && !locked) {
      finishNewsTeam();
      return;
    }
    if (page.equals("teams") && !locked) {
      finishTeams();
      return;
    }
    if (page.equals("updates")) {
      show("settings");
      return;
    }
    if (locked) {
      moveTaskToBack(true);
      return;
    }
    if(page.equals("web") && current!=null && current.gecko!=null && current.gecko.fullscreen) {
      current.gecko.exitFullScreen();
      return;
    }
    if (!quick && bar != null && bar.getVisibility() == View.GONE && page.equals("web")) {
      immersive();
      return;
    }
    if (page.equals("extras")) {
      show(screens.extrasParent);
      return;
    }

    if (fullscreen != null) {
      hideVideo();
      return;
    }
    if (page.equals("appearance")) {
      if (studioPage != 0) {
        studioPage = 0;
        show("appearance");
        return;
      }
      show(screens.appearanceParent);
      return;
    }
    if (page.equals("settings")) {
      show(screens.settingsParent);
      return;
    }
    if (page.equals("web")) {
      if(current!=null && current.gecko!=null && current.gecko.back) current.gecko.goBack();
      else if (current != null && current.w != null && current.w.canGoBack()) current.w.goBack();
      else {
        if (current != null && !current.pinned && current.fromShortcut) {
          destroyTab(current);
          current.fromShortcut = false;
          current.url = current.title = "";
          current.shot = null;
          current.destination.arrived();
        }
        show("home");
      }
    } else if (page.equals("home")) {
      if (priv) closeAll();
      else moveTaskToBack(true);
    } else resumePage();
  }
}



