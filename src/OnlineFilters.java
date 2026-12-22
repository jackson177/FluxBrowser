package dev.fluxwave.browser;

import android.util.AtomicFile;
import android.widget.*;
import java.io.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;

final class OnlineFilters {
  static final String[] IDS={"popupads","native.amazon","native.tiktok","social"};
  static final String[] NAMES={"Pop-up ads","Amazon trackers","TikTok trackers","Social networks"};
  static final String[] DESCS={"Ad networks used by pop-ups","Amazon tracking domains","TikTok tracking domains","Can break social feeds and sign-ins"};
  final Main m;
  final ExtensionShop shop;
  private final Map<Integer,Set<String>> rules=new HashMap<>();
  private volatile List<Set<String>> active=Collections.emptyList();
  private final Set<Integer> busy=new HashSet<>(), failed=new HashSet<>();

  OnlineFilters(Main m,ExtensionShop shop) { this.m=m; this.shop=shop; }
  private String key(int i) { return "netFilter:"+IDS[i]; }
  private AtomicFile file(int i) { return new AtomicFile(m.local("filter-"+IDS[i]+".txt")); }
  boolean has(int i) { return m.prefs.contains(key(i)); }
  int count() { int n=0; for(int i=0;i<IDS.length;i++) if(has(i)) n++; return n; }
  void restore() {
    if(m.priv || m.quick) return;
    for(int i=0;i<IDS.length;i++) if(has(i)) load(i,false);
  }
  boolean contains(String domain) {
    for(Set<String> list:active) if(list.contains(domain)) return true;
    return false;
  }
  private void publish() {
    List<Set<String>> next=new ArrayList<>();
    for(int i:rules.keySet()) if(m.flag(key(i),false)) next.add(rules.get(i));
    active=next;
  }
  private void load(int i,boolean download) {
    if(!busy.add(i)) return;
    failed.remove(i);
    if(download) shop.refresh();
    m.worker.execute(() -> {
      try {
        AtomicFile file=file(i);
        String data=download?OnlineData.fetch(OnlineData.FILTERS+IDS[i]+"-onlydomains.txt",3000000)
            :new String(file.readFully(),UTF_8);
        Set<String> parsed=OnlineData.domains(data);
        if(download) {
          FileOutputStream stream=file.startWrite();
          try { stream.write(data.getBytes(UTF_8)); file.finishWrite(stream); }
          catch(Exception error) { file.failWrite(stream); throw error; }
        }
        m.runOnUiThread(() -> {
          if(m.isDestroyed()) return;
          busy.remove(i);
          if(!has(i) && download) m.prefs.edit().putBoolean(key(i),true).apply();
          rules.put(i,parsed);
          publish();
          if(download) m.toast(NAMES[i]+" · "+parsed.size()+" domains");
          shop.refresh();
        });
      } catch(Exception error) {
        m.runOnUiThread(() -> {
          if(m.isDestroyed()) return;
          busy.remove(i);
          failed.add(i);
          if(download) m.toast("Could not download list. Try again.");
          shop.refresh();
        });
      }
    });
  }

  void rows(LinearLayout p,boolean online) {
    for(int j=0;j<IDS.length;j++) {
      int i=j;
      if(!online && !has(i)) continue;
      boolean ready=has(i), loading=busy.contains(i);
      String summary=ready?(m.flag(key(i),false)?"Enabled":"Disabled")+
          (rules.containsKey(i)?" · "+rules.get(i).size()+" domains":""):DESCS[i];
      if(failed.contains(i)) summary=rules.containsKey(i)?"Update failed · Previous list kept":"Download failed · Retry";
      LinearLayout row=m.item(p,"shield",NAMES[i],summary,loading?null:() -> details(i));
      TextView button=m.text(loading?"Loading…":ready?"Manage":"Install",13,true);
      button.setContentDescription(button.getText()+" "+NAMES[i]);
      button.setBackground(m.pill(ready?m.selected:m.accent,24));
      button.setTextColor(ready?m.fg:m.on);
      m.pad(button,11,10); m.gap(row,5);
      if(!loading) m.tap(button,() -> { if(ready || IDS[i].equals("social")) details(i); else load(i,true); });
      row.addView(button);
    }
  }

  private void details(int i) {
    LinearLayout p=m.box(false);
    p.addView(m.text(NAMES[i],23,true));
    m.gap(p,10);
    p.addView(m.text(DESCS[i]+". Filters embedded requests in regular tabs when site protection is on. Reload pages to see changes.",15,false));
    m.gap(p,10);
    if(has(i)) {
      boolean on=m.flag(key(i),false);
      m.item(p,"tune",on?"Disable":"Enable",null,() -> {
        m.prefs.edit().putBoolean(key(i),!on).apply();
        publish(); shop.open();
      });
      m.item(p,"refresh","Update filter list",null,() -> { shop.open(); load(i,true); });
      m.item(p,"delete","Uninstall",null,() -> m.choose("Remove "+NAMES[i]+"?",
          new String[]{"Uninstall","Keep"},which -> {
            if(which==0) {
              m.prefs.edit().remove(key(i)).apply();
              rules.remove(i); failed.remove(i); publish();
              file(i).delete();
            }
            shop.open();
          }));
    } else m.item(p,"download","Install",null,() -> { shop.open(); load(i,true); });
    m.action(p,"public","Source and license · HaGeZi",() -> m.newTab("https://github.com/hagezi/dns-blocklists"));
    m.action(p,"arrow_back","Back to extensions",shop::open);
    m.popup(p);
  }
}
