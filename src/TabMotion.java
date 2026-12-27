package dev.fluxwave.browser;

import android.animation.*;
import android.graphics.Rect;
import android.view.*;
import android.view.animation.OvershootInterpolator;
import android.widget.*;

/** Depth transition on the real destination. Thumbnails never leave their cards. */
final class TabMotion {
  private final Main m;
  private final OvershootInterpolator easing = new OvershootInterpolator(.92f);
  private ValueAnimator running;
  private int serial;
  private boolean pending, overview;
  private float anchorX, anchorY;

  TabMotion(Main owner) { m = owner; }

  void cancel() {
    serial++;
    pending = false;
    if (running != null) running.cancel();
  }

  void prepare(String next) {
    cancel();
    if (m.quick || m.current == null || m.stage == null || m.newMotion || m.locked) return;
    overview = "tabs".equals(next) && ("web".equals(m.page) || "home".equals(m.page));
    pending = overview || ("tabs".equals(m.page) && ("home".equals(next) || "web".equals(next)));
    if (!pending) return;
    anchorX = anchorY = .5f;
    if (overview) {
      if ("web".equals(m.page) && m.current.shot == null && m.val("tabLayout") != 1)
        m.current.capture();
    } else anchor(m.stage.findViewWithTag(m.current));
  }

  private void anchor(View tile) {
    if (tile == null) return;
    Rect visible = new Rect(), area = new Rect();
    if (!tile.getGlobalVisibleRect(visible) || !m.stage.getGlobalVisibleRect(area)
        || !visible.intersect(area)) return;
    anchorX = (visible.exactCenterX() - area.left) / area.width();
    anchorY = (visible.exactCenterY() - area.top) / area.height();
  }

  boolean play() {
    if (!pending) return false;
    pending = false;
    final int token = serial;
    final FrameLayout stage = m.stage;
    final View content = stage.getChildAt(0);
    if (content == null) return true;
    stage.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
      public boolean onPreDraw() {
        stage.getViewTreeObserver().removeOnPreDrawListener(this);
        if (token != serial || stage != m.stage || m.locked || !stage.isAttachedToWindow()) return true;
        if (overview && content instanceof ScrollView) {
          View tile = stage.findViewWithTag(m.current);
          if (tile != null) {
            ScrollView sc = (ScrollView) content;
            Rect r = new Rect();
            tile.getDrawingRect(r);
            sc.offsetDescendantRectToMyCoords(tile, r);
            sc.scrollTo(0, Polish.visibleScroll(r.top, r.bottom, sc.getScrollY(), sc.getHeight(),
                m.dp(m.floating ? 160 : 84)));
            anchor(tile);
          }
        }
        if (m.flag("tabMotion", true) && ValueAnimator.areAnimatorsEnabled() && m.ms(100) > 0)
          reveal(content);
        return true;
      }
    });
    return true;
  }

  private void reveal(View content) {
    // The dock stays still. A small, uniform zoom with a short fade settles at native resolution.
    final float depth = overview ? .032f : -.055f;
    content.setPivotX(content.getWidth() * anchorX);
    content.setPivotY(content.getHeight() * anchorY);
    ValueAnimator a = ValueAnimator.ofFloat(1f, 0f);
    running = a;
    a.setDuration(m.ms(overview ? 250 : 280));
    a.setInterpolator(easing);
    a.addUpdateListener(frame -> {
      float left = (float) frame.getAnimatedValue();
      float scale = 1f + depth * left;
      content.setScaleX(scale);
      content.setScaleY(scale);
      content.setAlpha(1f - .45f * Math.max(0f,left));
    });
    a.addListener(new AnimatorListenerAdapter() {
      public void onAnimationEnd(Animator ended) {
        content.setAlpha(1f);
        content.setScaleX(1f);
        content.setScaleY(1f);
        content.resetPivot();
        if (running == ended) running = null;
      }
    });
    a.start();
  }
}
