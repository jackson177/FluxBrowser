package dev.fluxwave.browser;

import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import java.util.*;

/** Publish for the selected launcher alias; never bind shortcuts to a profile or URL. */
final class LauncherActions {
  static final String PREFIX = "dev.fluxwave.browser.quick.";
  static final String NEW = PREFIX + "new";
  static final String[] IDS = {"new", "private", "downloads", "scan"};
  static final String[] LABELS = {"New tab", "Incognito", "Downloads", "Scan QR code"};
  static final int[] ICONS = {R.drawable.s_add, R.drawable.s_incognito, R.drawable.s_download,
      R.drawable.s_qr_code_scanner};
  static boolean fresh(Intent i) {
    return i != null && (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0
        && i.getAction() != null && i.getAction().startsWith(PREFIX);
  }
  static boolean open(Main m, Intent i) {
    if (!fresh(i)) return false;
    String id = i.getAction().substring(PREFIX.length());
    if (!Arrays.asList(IDS).contains(id)) return false;
    m.shell.post(() -> {
      if (m.isFinishing() || m.isDestroyed()) return;
      if (m.modal != null) m.modal.dismiss();
      if (m.fullscreen != null) m.hideVideo();
      switch (id) {
        case "new": m.newTab(""); break;
        case "private": m.privateMode(); break;
        case "downloads": m.downloads(); break;
        case "scan": m.nativeScan(); break;
      }
    });
    return true;
  }
  static void publish(Main m) {
    Context app = m.getApplicationContext();
    if (m.worker.isShutdown()) return;
    m.worker.execute(() -> {
      try {
        ShortcutManager sm = app.getSystemService(ShortcutManager.class);
        Intent launch = app.getPackageManager().getLaunchIntentForPackage(app.getPackageName());
        if (sm == null || launch == null || launch.getComponent() == null) return;
        ComponentName alias = launch.getComponent();
        int count = Math.min(sm.getMaxShortcutCountPerActivity(), IDS.length);
        List<ShortcutInfo> existing = sm.getDynamicShortcuts();
        boolean complete = existing.size() == count;
        for (ShortcutInfo info : existing)
          complete &= alias.equals(info.getActivity()) && info.getId().startsWith("flux185-");
        if (complete || sm.isRateLimitingActive()) return;
        List<ShortcutInfo> actions = new ArrayList<>();
        for (int i = 0; i < count; i++) {
          Bitmap b = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888);
          Canvas canvas = new Canvas(b);
          canvas.drawColor(i == 1 ? 0xff3e3659 : 0xff2550a9);
          Drawable mark = app.getDrawable(ICONS[i]).mutate();
          mark.setTint(Color.WHITE);
          mark.setBounds(34, 34, 110, 110);
          mark.draw(canvas);
          Intent intent = new Intent(app, Main.class).setAction(PREFIX + IDS[i])
              .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
          actions.add(new ShortcutInfo.Builder(app, "flux185-" + IDS[i]).setActivity(alias)
              .setShortLabel(LABELS[i]).setRank(i).setIcon(Icon.createWithAdaptiveBitmap(b))
              .setIntent(intent).build());
        }
        sm.setDynamicShortcuts(actions);
      } catch (RuntimeException ignored) { /* Retry on the next launch if the launcher is busy. */ }
    });
  }
}
