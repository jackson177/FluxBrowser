package dev.fluxwave.browser;

import android.animation.ValueAnimator;
import android.app.Dialog;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.window.*;

/** API 34+: drive the foreground and its destination from the same gesture. */
final class GestureBack implements OnBackAnimationCallback {
  private final Main m;
  private FrameLayout host, front;
  private View behind;
  private boolean tracking;
  private final ViewOutlineProvider rounded = new ViewOutlineProvider() {
    public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), m.dp(24)); }
  };
  GestureBack(Main owner) { m = owner; }
  public void onBackStarted(BackEvent e) {
    clear();
    m.tabMotion.cancel();
    tracking = true;
    if (m.locked || m.fullscreen != null || m.ms(100) == 0 || !ValueAnimator.areAnimatorsEnabled()
        || m.stage == null || m.priv && "home".equals(m.page) && !m.editing) return;
    host = m.screens.host;
    front = m.stage;
    behind = m.screens.destination();
    behind.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    host.addView(behind, 0, new FrameLayout.LayoutParams(-1, -1));
    front.setOutlineProvider(rounded);
    front.setClipToOutline(true);
    front.setElevation(m.dp(6));
    onBackProgressed(e);
  }
  public void onBackProgressed(BackEvent e) {
    if (!tracking || front == null || front != m.stage) return;
    float progress = Math.max(0, Math.min(1, e.getProgress()));
    float p = 1 - (1 - progress) * (1 - progress);
    float sign = e.getSwipeEdge() == BackEvent.EDGE_LEFT ? 1f : -1f;
    float scale = 1f - .085f * p;
    front.setScaleX(scale);
    front.setScaleY(scale);
    front.setTranslationX(sign * front.getWidth() * .38f * p);
    behind.setTranslationX(-sign * front.getWidth() * .075f * (1 - p));
    behind.setAlpha(.68f + .32f * p);
    if (behind instanceof TextView) {
      TextView label = (TextView) behind;
      label.setGravity(Gravity.CENTER_VERTICAL | (sign > 0 ? Gravity.LEFT : Gravity.RIGHT));
      int margin = m.dp(12);
      int far = Math.max(margin, front.getWidth() * 60 / 100);
      int left = sign > 0 ? margin : far, right = sign > 0 ? far : margin;
      if (left != label.getPaddingLeft() || right != label.getPaddingRight())
        label.setPadding(left, 0, right, 0);
    }
  }
  public void onBackCancelled() {
    tracking = false;
    if (front == null) return;
    behind.animate().alpha(.55f).setDuration(m.ms(145)).start();
    front.animate().translationX(0).scaleX(1).scaleY(1).setDuration(m.ms(155))
        .withEndAction(this::clear).start();
  }
  private void clear() {
    if (front == null) return;
    front.animate().cancel();
    behind.animate().cancel();
    front.setScaleX(1); front.setScaleY(1); front.setTranslationX(0);
    front.setElevation(0); front.setClipToOutline(false);
    front.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
    host.removeView(behind);
    host = front = null;
    behind = null;
  }
  public void onBackInvoked() {
    boolean stale = tracking && front != null && front != m.stage;
    tracking = false;
    clear();
    if (!stale && !m.isDestroyed() && !m.isFinishing()) m.onBackPressed();
  }
  static void attachSheet(Main m, Dialog dialog, View panel) {
    dialog.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
        OnBackInvokedDispatcher.PRIORITY_DEFAULT, new OnBackAnimationCallback() {
          public void onBackStarted(BackEvent e) {
            panel.animate().cancel();
            panel.setTranslationY(0); panel.setAlpha(1);
          }
          public void onBackProgressed(BackEvent e) {
            if (m.ms(100) == 0 || !ValueAnimator.areAnimatorsEnabled()) return;
            panel.setTranslationY(panel.getHeight() * .32f * e.getProgress());
            panel.setAlpha(1f - .12f * e.getProgress());
          }
          public void onBackCancelled() {
            panel.animate().alpha(1).translationY(0).setDuration(m.ms(150)).start();
          }
          public void onBackInvoked() { dialog.cancel(); }
        });
  }
}
