package dev.fluxwave.browser;

import android.content.*;
import android.net.Uri;
import android.widget.*;
import android.util.AtomicFile;
import java.io.*;

final class Profiles {
  public static final class Fourth extends Main {}
  public static final class Fifth extends Main {}
  static final Class<?>[] ACTIVITIES={Main.class,Second.class,Third.class,Fourth.class,Fifth.class};
  static final String[] DEFAULTS={"Personal","Work","Extra","Study","Travel"};

  static int id(Main m) {
    for(int i=0;i<ACTIVITIES.length;i++) if(m.getClass()==ACTIVITIES[i]) return i;
    return 0;
  }

  final Main m;
  Profiles(Main owner) { m=owner; }

  AtomicFile file(int id) {
    return new AtomicFile(m.getFileStreamPath("identity-"+id));
  }

  // Read only display metadata across processes. Each profile owns its preferences.
  String name(int i) {
    if(i==m.profileId) return m.profileName().isEmpty()?DEFAULTS[i]:m.profileName();
    try(DataInputStream in=new DataInputStream(file(i).openRead())) {
      return in.readUTF();
    } catch(Exception e) { return DEFAULTS[i]; }
  }

  void publish() {
    if(m.priv || m.quick) return;
    int id=m.profileId;
    String name=name(id);
    m.photos.execute(() -> {
      AtomicFile f=file(id);
      FileOutputStream out=null;
      try {
        out=f.startWrite();
        new DataOutputStream(out).writeUTF(name);
        f.finishWrite(out);
      } catch(Exception e) { if(out!=null) f.failWrite(out); }
    });
  }

  void open(String link) {
    if(m.priv || m.quick) return;
    LinearLayout p=m.box(false);
    p.addView(m.text(link==null?"Browser profiles":"Open page in another profile",23,true));
    m.gap(p,12);
    if(link==null) {
      LinearLayout active=m.box(true);
      active.setBackground(m.pill(m.selected,28));
      m.pad(active,16,16);
      m.put(active,m.avatar(50),50,50);
      m.gap(active,12);
      LinearLayout labels=m.box(false);
      labels.addView(m.line(name(m.profileId),20));
      labels.addView(m.text(m.tabs.size()+" tabs · "+m.list("saved").length()+" bookmarks",14,false));
      m.grow(active,labels);
      m.btn(active,"edit","Edit profile",m::profile);
      p.addView(active);
      m.gap(p,10);
      m.item(p,"palette","Profile color","Personalize this window",() ->
          m.choose("Profile color",new String[]{"System","Ocean","Forest","Berry","Orchid","Sunset"},i -> {
            String[] colors={"","#3365AE","#257050","#A63566","#7450AC","#A14819"};
            String[] light={"","#A7C8FF","#81DCAC","#FFABCB","#D1B7FF","#FFB68B"};
            m.prefs.edit().putString("ink",(m.dark?light:colors)[i]).apply();
            m.palette(); m.show(m.page); open(null);
          }));
      m.item(p,"home","Startup page",m.flag("startHome",false)?"Home":"Resume last tab",() ->
          m.choose("When restoring tabs",new String[]{"Resume last tab","Start on Home"},i -> {
            m.prefs.edit().putBoolean("startHome",i==1).apply(); open(null);
          }));
      m.action(p,"lock","Encrypted sync",m.librarySync::open);
      m.gap(p,16);
      p.addView(m.text("Switch profile",18,true));
    } else {
      p.addView(m.text(link,14,false));
    }
    m.gap(p,10);
    for(int i=0;i<ACTIVITIES.length;i++) {
      int k=i;
      if(k==m.profileId) continue;
      m.item(p,"person",name(k),"Profile "+(k+1),() -> {
        m.modal.dismiss();
        Intent intent=new Intent(m,ACTIVITIES[k]).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if(link!=null) intent.setAction(Intent.ACTION_VIEW).setData(Uri.parse(link));
        m.startActivity(intent);
      });
    }
    m.gap(p,10);
    p.addView(m.text("Profiles keep separate logins, settings and tabs. Downloads and Incognito are shared. External links use Personal.",14,false));
    m.popup(p);
  }
}
