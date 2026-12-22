package dev.fluxwave.browser;

import android.app.ActivityManager;
import android.view.ViewGroup;
import java.util.*;

final class TabBudget implements Runnable {
  final Main m;
  final Set<Main.Tab> visible=new LinkedHashSet<>();
  private Boolean small;

  TabBudget(Main main) { m=main; }

  void activate(Main.Tab t) {
    visible.add(t);
    t.w.onResume();
  }

  void detachVisible() {
    for(Main.Tab t:visible) if(t.w!=null) {
      t.w.removeCallbacks(t.snapshot);
      if(t.w.getParent() instanceof ViewGroup) ((ViewGroup)t.w.getParent()).removeView(t.w);
      t.w.onPause();
    }
    visible.clear();
  }

  int capacity() {
    if(small==null) {
      ActivityManager am=m.getSystemService(ActivityManager.class);
      small=am.isLowRamDevice() || am.getMemoryClass()<192;
    }
    int mode=m.val("tabBudget");
    return mode==1 ? 2 : mode==2 ? (small?5:10) : (small?3:6);
  }

  int previewSize() { return capacity()<=3?256:360; }

  void schedule() {
    m.shell.removeCallbacks(this);
    if(m.flag("boost",true)) m.shell.postDelayed(this,60000);
  }

  @Override public void run() {
    if(m.isDestroyed() || m.isFinishing() || !m.flag("boost",true)) return;
    trim();
    schedule();
  }

  void trim() {
    int max=capacity();
    List<Main.Tab> inactive=new ArrayList<>();
    int live=0;
    for(Main.Tab t:m.tabs) {
      if(t.gecko!=null) {
        live++;
        if(t!=m.current && t!=m.companion && !t.pinned && t.gecko.idle()) inactive.add(t);
        continue;
      }
      if(t.w==null) continue;
      live++;
      if(t!=m.current && t!=m.companion && !t.pinned && !visible.contains(t) &&
          !t.w.isAttachedToWindow() && t.w!=m.permissionView && t.w.getProgress()==100)
        inactive.add(t);
    }
    long now=System.currentTimeMillis();
    inactive.sort(Comparator.comparingLong(t -> t.last));
    for(Main.Tab t:inactive) {
      if(live<=max && now-t.last<600000) break;
      if(m.flag("audio",false) && now-t.last<600000) continue;
      release(t);
      live--;
    }
    if(m.tabs.size()>max*2) {
      ArrayList<Main.Tab> snapshots=new ArrayList<>();
      for(Main.Tab t:m.tabs) if(t.shot!=null && t!=m.current && t!=m.companion) snapshots.add(t);
      snapshots.sort((a,b)->Long.compare(b.last,a.last));
      for(int i=max*2;i<snapshots.size();i++) snapshots.get(i).shot=null;
    }
  }

  void release(Main.Tab t) {
    if(t.w!=null && !m.priv && m.web(t.url) && t.url.equals(t.w.getUrl()) && t.w.getScrollY()>0) {
      t.resumeUrl=t.url;
      t.resumeY=t.w.getScrollY();
    }
    m.destroyTab(t);
  }
}
