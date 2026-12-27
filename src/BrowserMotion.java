package dev.fluxwave.browser;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.PathShape;
import android.view.*;
import android.view.animation.*;
import android.widget.ImageView;

/** Small, local animations. Never translate the dock or the page horizontally. */
final class BrowserMotion {
  private static final OvershootInterpolator SPRING = new OvershootInterpolator(1.32f);
  private static final DecelerateInterpolator PRESS = new DecelerateInterpolator();
  private static boolean enabled(Main m) {
    return ValueAnimator.areAnimatorsEnabled() && m.ms(100)>0;
  }

  static void press(Main m, View target, View mark) {
    target.setOnTouchListener((v,event)->{
      int a=event.getActionMasked();
      if(a!=MotionEvent.ACTION_DOWN && a!=MotionEvent.ACTION_UP && a!=MotionEvent.ACTION_CANCEL)
        return false;
      boolean down=a==MotionEvent.ACTION_DOWN && enabled(m);
      float size=down?.969f:1;
      v.animate().scaleX(size).scaleY(size).setStartDelay(0)
          .setInterpolator(down?PRESS:SPRING).setDuration(m.ms(down?85:290)).start();
      if(mark!=null){
        float s=down?.86f:1;
        mark.animate().scaleX(s).scaleY(s).rotation(down?-9:0)
            .setInterpolator(down?PRESS:SPRING).setDuration(m.ms(down?90:330)).start();
      }
      return false;
    });
  }

  static void badge(Main m, ImageView icon, int color, boolean flower) {
    if(flower) {
      Path path=new Path();
      for(int i=0;i<96;i++){
        double a=i*Math.PI/48, r=46+3.6*Math.cos(a*8);
        float x=50+(float)(r*Math.cos(a)), y=50+(float)(r*Math.sin(a));
        if(i==0)path.moveTo(x,y); else path.lineTo(x,y);
      }
      path.close();
      ShapeDrawable shape=new ShapeDrawable(new PathShape(path,100,100));
      shape.getPaint().setAntiAlias(true);
      shape.getPaint().setColor(color);
      icon.setBackground(shape);
    } else {
      GradientDrawable petal=new GradientDrawable();
      petal.setColor(color);
      float l=m.dp(19),s=m.dp(7);
      petal.setCornerRadii(new float[]{l,l,s,s,l,l,s,s});
      icon.setBackground(petal);
    }
    int inset=m.dp(8);
    icon.setPadding(inset,inset,inset,inset);
  }

  static GradientDrawable segment(Main m, boolean left, boolean chosen) {
    GradientDrawable shape=new GradientDrawable();
    float a=m.dp(left?24:8), b=m.dp(left?8:24);
    shape.setCornerRadii(new float[]{a,a,b,b,b,b,a,a});
    shape.setColor(chosen?m.accent:m.card);
    return shape;
  }

  static void reveal(Main m,View pane){
    pane.animate().cancel();
    if(!enabled(m)){
      pane.setAlpha(1);pane.setTranslationY(0);return;
    }
    pane.setTranslationY(m.dp(7));pane.setAlpha(.65f);
    pane.animate().translationY(0).alpha(1).setDuration(m.ms(240))
        .setInterpolator(SPRING).start();
  }

  static void indicator(Main m, View pill, ImageView icon, String name, boolean persistent,
                        int restingColor,int activeColor) {
    pill.animate().cancel();
    pill.animate().setUpdateListener(null);
    int outline=m.iconId(name), filled=m.iconId("filled_"+name);
    if(!enabled(m)){
      pill.setAlpha(persistent?1:0);pill.setScaleX(1);
      icon.setImageResource(persistent && filled!=0?filled:outline);
      icon.setColorFilter(persistent?activeColor:restingColor);
      return;
    }
    icon.setImageResource(outline);
    icon.setColorFilter(restingColor);
    pill.setScaleX(.15f);pill.setAlpha(1);
    pill.animate().scaleX(1).setDuration(m.ms(260)).setInterpolator(SPRING)
      .setUpdateListener(frame->{
        if(pill.getScaleX()<.62f)return;
        pill.animate().setUpdateListener(null);
        if(filled!=0)icon.setImageResource(filled);
        icon.setColorFilter(activeColor);
      }).withEndAction(()->{
        if(!persistent){
          icon.setImageResource(outline);icon.setColorFilter(restingColor);
          pill.animate().alpha(0).setDuration(m.ms(95)).start();
        }
      }).start();
  }
}
