package dev.fluxwave.browser;

import android.app.Dialog;
import android.text.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;

final class OnlineShelf {
  private final Main m;
  private final ExtensionShop shop;
  private List<String> names=new ArrayList<>();
  private boolean attempted, fetching, failed;
  private String query="";
  private int shown=10;
  private LinearLayout results;

  OnlineShelf(Main owner,ExtensionShop parent) { m=owner; shop=parent; }

  static String title(String filename) {
    StringBuilder text=new StringBuilder();
    for(String part:filename.substring(0,filename.lastIndexOf('.')).split("[-_]+")) {
      if(part.isEmpty()) continue;
      if(text.length()>0) text.append(' ');
      text.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
    }
    if(text.length()==0) return "Reading theme";
    return text.substring(0,Math.min(text.length(),48));
  }

  void render(LinearLayout body) {
    body.addView(m.text("Standard tabs",20,true));
    m.gap(body,8);
    m.item(body,"link","Install from link","Review a Flux JSON extension",() ->
        m.prompt("Direct HTTPS link to Flux JSON","",link -> download(link,null)));
    m.gap(body,12);
    body.addView(m.text("Privacy filters",20,true));
    body.addView(m.text("HaGeZi lists block embedded requests where site protection is on. Reload open pages after changes.",13,false));
    m.gap(body,8);
    shop.filters.rows(body,true);
    m.gap(body,14);
    LinearLayout heading=m.box(true);
    m.grow(heading,m.text("Reading themes",20,true));
    m.btn(heading,"refresh","Refresh theme catalog",this::index);
    body.addView(heading);
    body.addView(m.text("Tinted Theming · Changes page colors on all sites. One reading theme can be active at a time.",13,false));
    m.gap(body,8);
    EditText search=m.input("Find a theme",query);
    search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(48)});
    search.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    body.addView(search);
    LinearLayout list=m.box(false);
    results=list;
    body.addView(list);
    search.addTextChangedListener(new TextWatcher() {
      public void beforeTextChanged(CharSequence s,int a,int b,int c) {}
      public void onTextChanged(CharSequence s,int a,int b,int c) {}
      public void afterTextChanged(Editable value) {
        if(results!=list) return;
        query=value.toString();
        shown=10;
        display();
      }
    });
    if(!attempted) {
      try(BufferedReader in=new BufferedReader(new InputStreamReader(m.getAssets().open("base16-index.txt"),"UTF-8"))) {
        for(String line;(line=in.readLine())!=null;) if(OnlineData.filename(line)) names.add(line);
      } catch(IOException ignored) {}
      index();
    } else display();
  }

  private void index() {
    if(fetching) return;
    attempted=fetching=true;
    failed=false;
    display();
    m.worker.execute(() -> {
      List<String> found=new ArrayList<>();
      try {
        JSONArray items=new JSONArray(OnlineData.fetch(OnlineData.INDEX,1000000));
        for(int i=0;i<items.length();i++) {
          JSONObject file=items.optJSONObject(i);
          if(file==null || !"file".equals(file.optString("type"))) continue;
          String name=file.optString("name");
          if(OnlineData.filename(name)) found.add(name);
        }
        Collections.sort(found);
      } catch(Exception ignored) { found.clear(); }
      m.runOnUiThread(() -> {
        fetching=false;
        failed=found.isEmpty();
        if(!failed) names=found;
        if(shop.showingOnline()) display();
      });
    });
  }

  private void display() {
    results.removeAllViews();
    m.gap(results,8);
    if(failed) m.item(results,"refresh","Refresh failed · Retry","Showing saved theme names",this::index);
    String needle=query.trim().toLowerCase(Locale.ROOT).replace('-',' ').replace('_',' ');
    List<String> hits=new ArrayList<>();
    for(String name:names) if(title(name).toLowerCase(Locale.ROOT).contains(needle)) hits.add(name);
    TextView status=m.text((hits.isEmpty()?"No themes found":Math.min(shown,hits.size())+" of "+hits.size()+" themes")+
        (fetching?" · Refreshing…":""),13,false);
    status.setTextColor(m.muted);
    results.addView(status);
    m.gap(results,6);
    for(int i=0;i<Math.min(shown,hits.size());i++) {
      String name=hits.get(i);
      boolean installed=shop.hasTheme(name);
      Runnable action=() -> {
        if(installed) shop.manageTheme(name);
        else download(OnlineData.PALETTES+name,name);
      };
      LinearLayout row=m.item(results,"palette",title(name),null,action);
      TextView button=m.text(installed?"Manage":"Install",13,true);
      button.setBackground(m.pill(installed?m.selected:m.accent,24));
      button.setTextColor(installed?m.fg:m.on);
      button.setContentDescription(button.getText()+" "+title(name));
      m.pad(button,11,10);
      m.gap(row,5);
      m.tap(button,action);
      row.addView(button);
    }
    if(hits.size()>shown) m.item(results,"add","Show more themes",null,() -> { shown+=15; display(); });
  }

  private void download(String link,String name) {
    try { OnlineData.endpoint(link); }
    catch(Exception bad) { m.toast("Use a direct HTTPS link"); shop.open(); return; }
    LinearLayout panel=m.box(false);
    panel.addView(m.text(name==null?"Fetching extension…":"Installing "+title(name)+"…",20,true));
    m.gap(panel,12);
    m.action(panel,"close","Cancel",shop::open);
    m.popup(panel);
    Dialog waiting=m.modal;
    m.worker.execute(() -> {
      try {
        String data=OnlineData.fetch(link,32768);
        String[] colors=name==null?null:OnlineData.colors(data);
        m.runOnUiThread(() -> {
          if(!pending(waiting)) return;
          try {
            if(name==null) shop.reviewLink(data);
            else shop.theme(name,colors);
          } catch(Exception bad) {
            m.toast("Choose a valid Flux style JSON file");
          }
          if(pending(waiting)) shop.open();
        });
      } catch(Exception failure) {
        m.runOnUiThread(() -> {
          if(!pending(waiting)) return;
          m.toast(name==null?"Check the direct HTTPS link and 32 KB size limit":"Could not download theme. Try again.");
          shop.open();
        });
      }
    });
  }

  private boolean pending(Dialog dialog) {
    return m.modal==dialog && dialog.isShowing() && !m.isDestroyed() && !m.isFinishing();
  }
}
