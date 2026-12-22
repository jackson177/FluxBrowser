package dev.fluxwave.browser;

import android.app.Dialog;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Search a local index. Jump to an option, never activate or toggle it automatically. */
final class SettingFinder {
  final Main m;
  final List<Entry> index = new ArrayList<>();
  static final class Entry {
    final int group;
    final String title, section, terms;
    Entry(int group, String title, String section, String extra) {
      this.group = group; this.title = title; this.section = section;
      terms = title + " " + section + " " + extra;
    }
  }
  SettingFinder(Main main) {
    m = main;
    add(0, "Flux options|Search engine|Appearance|Web text size|Default browser|Block ads and trackers|Dark websites|Allow JavaScript|Clear browsing data");
    if (!m.priv) add(0, "Extensions|Browser profiles|Encrypted sync|Flux Assist|Updates and changelog|My football|Import or export|Chrome transfer|Show frequently visited sites|Restore tabs on startup|Show Discover feed|Customize Discover|News team|Allow third-party cookies");
    add(-1, "Wide screen layout|Memory use|QR scanner|Remove tracking parameters|Prefer HTTPS|Hide cookie banners|Wavy progress bar|Animate profile ring|Blur behind menus|User agent");
    if (!m.priv) add(-1, "Search shortcuts|Open supported links in apps|Send search suggestions to Google|Automatic picture-in-picture|Background audio|Automatic Boost|Downloads folder|Privacy dashboard|Lock Incognito|Weekly filter updates|Personalize For you on device|Latest headlines|Show Pulse on Home|Launcher icon");
    add(1, "Theme|Custom accent|Profile ring|Corners|Background|Choose background photo|Ring thickness|Rotation period|Gradient|Background blur|Brightness|Tint opacity");
    if (android.os.Build.VERSION.SDK_INT >= 31) add(1, "Dynamic color");
    add(2, "Layout|Background container|Icon size|Icon shape|Website names|Show Add button|Themed shortcuts");
    if (!m.flag("matchBesidePins", true)) add(3, "Show Pinned heading");
    add(3, "Show Latest headlines heading|Home search shape|Header position|Search field|Flux logo|Edit home layout|Clock|Date|Weather|Open Weather Today on tap|Weather position|Weather city|My football|Next match card|Matches beside Pinned|Match card size|Use dynamic colors for match card|Themed Google icon|Wordmark font|Font weight|Wordmark size|Logo motion|Search height|Search width|Search opacity|Voice button|Scanner button|Section spacing|Home widgets|Continue browsing|Recent bookmarks|Reading list|Reorder home sections|Reorder shortcut pills");
    if (m.val("reach") == 0) add(3, "Bottom search field");
    if (m.val("reach") == 4) add(3, "Center from top");
    add(4, "Navigation search shape|Navigation search size|Website colors|Floating bar|Show labels|Hide while scrolling|Collapse address bar on scroll|Open Gemini in|Active indicator|Tab count|Bottom web address bar|Floating width|Button 1|Button 2|Button 3|Button 4|Button 5");
    add(5, "Automatically group tabs by site|Tab layout|Tab transitions|Close inactive tabs|Recently closed");
    add(6, "News cards|Image size|Topic pills|Teams & keywords|Favorite team news pill|News team|Topic icons|Pill animation|Pill spacing|Pill corners|Headline size|Image corners|Reorder news pills|Customize For you|Custom RSS feeds|Hidden publishers");
    add(7, "Animation speed|Spring motion|Haptics|Tab haptics|Navigation haptics|Button haptics|Pull effect");
  }
  void add(int group, String titles) {
    String section = group < 0 ? "Flux options" : group == 0 ? "Settings" : m.sections[group - 1];
    for (String title : titles.split("\\|")) {
      String extra = "";
      if (title.equals("Theme")) extra = "light dark amoled mode";
      if (title.equals("Block ads and trackers")) extra = "adblock privacy";
      if (title.equals("Background")) extra = "wallpaper";
      if (title.equals("Automatic Boost")) extra = "memory performance suspend sleeping tabs";
      if (title.equals("Web text size")) extra = "zoom font";
      if (title.equals("Launcher icon")) extra = "app drawer white";
      if (title.equals("Clear browsing data")) extra = "delete history cache cookies";
      if (title.contains("haptics") || title.equals("Haptics")) extra = "vibration";
      index.add(new Entry(group, title, section, extra));
    }
  }
  void open() {
    LinearLayout results = m.box(false), top = m.box(false);
    EditText field = m.input("Search settings", "");
    field.setContentDescription("Search settings");
    field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
    top.addView(field);
    Runnable draw = () -> {
      String query = field.getText().toString().trim();
      results.removeAllViews();
      if (query.isEmpty()) results.addView(m.text("Try “tabs”, “wallpaper” or “privacy”", 14, false));
      int count = 0;
      for (Entry entry : index) {
        if (!Polish.matches(entry.terms, query)) continue;
        if (query.isEmpty() && ++count > 8) break;
        m.item(results, "search", entry.title, entry.section, () -> jump(entry));
      }
      if (results.getChildCount() == 0) results.addView(m.text("No matching settings", 16, false));
      if (results.getParent() instanceof ScrollView) ((ScrollView) results.getParent()).scrollTo(0, 0);
    };
    field.addTextChangedListener(new TextWatcher() {
      public void onTextChanged(CharSequence s, int start, int before, int count) {}
      public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
      public void afterTextChanged(Editable e) { field.removeCallbacks(draw); field.postDelayed(draw, 100); }
    });
    draw.run();
    m.popup(results, top);
    Dialog sheet = m.modal;
    sheet.setOnDismissListener(d -> field.removeCallbacks(draw));
    field.requestFocus();
    sheet.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
        | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
  }
  private boolean contains(View row, String label) {
    if (row instanceof TextView) {
      String value = ((TextView) row).getText().toString();
      return label.equals(value) || value.startsWith(label + "   ");
    }
    if (row instanceof ViewGroup) {
      ViewGroup g = (ViewGroup) row;
      for (int i = 0; i < g.getChildCount(); i++) if (contains(g.getChildAt(i), label)) return true;
    }
    return false;
  }
  void jump(Entry entry) {
    m.modal.dismiss();
    if (entry.group > 0) {
      m.screens.appearanceParent = "settings";
      m.previewState = new HashMap<>(m.prefs.getAll());
      m.studioPage = entry.group;
      m.show("appearance");
    } else if (entry.group < 0) m.show("extras");
    final ScrollView scroll = (ScrollView) m.stage.getChildAt(0);
    final LinearLayout list = (LinearLayout) scroll.getChildAt(0);
    Runnable reveal = () -> {
      if (!scroll.isAttachedToWindow()) return;
      for (int i = 1; i < list.getChildCount(); i++) {
        View row = list.getChildAt(i);
        if (!contains(row, entry.title)) continue;
        scroll.scrollTo(0, Math.max(0, row.getTop() - m.dp(60)));
        row.setPressed(true);
        row.postDelayed(() -> row.setPressed(false), 420);
        if (m.ms(100) > 0 && android.animation.ValueAnimator.areAnimatorsEnabled()) m.enter(row, 6, 0);
        row.announceForAccessibility(entry.title);
        return;
      }
      m.toast("This option is unavailable with your current settings");
    };
    if (scroll.isLaidOut()) scroll.post(reveal);
    else scroll.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
      public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
        if (b <= t) return;
        v.removeOnLayoutChangeListener(this);
        scroll.post(reveal);
      }
    });
  }
}



