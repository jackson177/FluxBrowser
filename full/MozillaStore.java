package dev.fluxwave.browser;

import android.app.*;
import android.widget.*;
import android.view.*;
import org.json.*;
import org.mozilla.geckoview.*;
import java.io.*;
import java.util.*;
import java.util.function.Consumer;

/** Mozilla-signed add-ons are confined to the regular Personal profile. */
final class MozillaStore implements WebExtensionController.PromptDelegate, WebExtension.ActionDelegate, WebExtension.TabDelegate {
  final Main m;
  private final ExtensionShop shop;
  private final Map<String,JSONObject> catalog=new LinkedHashMap<>();
  private final Map<String,WebExtension> installed=new LinkedHashMap<>();
  private final Map<String,WebExtension.Action> actions=new HashMap<>();
  private WebExtensionController controller;
  private static GeckoRuntime processRuntime;
  private GeckoRuntime runtime;
  private boolean loaded,loading,failed,expanded,cancelled;
  private String pending,problem;
  private AlertDialog prompt;

  MozillaStore(Main m,ExtensionShop shop) { this.m=m; this.shop=shop; }
  boolean supported() { return !m.priv && !m.quick && m.profileId==0; }
  boolean preferred() { return supported() && m.flag("geckoDefault",false); }
  boolean alive() { return !m.isDestroyed() && !m.isFinishing(); }
  int count() { return supported() ? installed.size() : 0; }
  GeckoRuntime runtime() {
    if(!supported()) throw new IllegalStateException("Personal tabs only");
    if(runtime==null) {
      if(processRuntime==null) processRuntime=GeckoRuntime.create(m.getApplicationContext(),
          new GeckoRuntimeSettings.Builder().extensionsProcessEnabled(true)
              .extensionsWebAPIEnabled(false).remoteDebuggingEnabled(false).build());
      runtime=processRuntime;
      controller=runtime.getWebExtensionController();
      controller.setPromptDelegate(this);
    }
    return runtime;
  }
  boolean available() { return supported(); }
  void display(Main.Tab t) {
    if(t.gecko==null) t.gecko=new ExtensionTab(m,t);
    m.extensionPage(t);
  }
  GeckoResult<GeckoSession> childExtensionTab(String uri) {
    if(!supported() || !m.web(uri)) return null;
    Main.Tab t=m.new Tab();
    t.extensionMode=true;
    t.url=uri;
    ExtensionTab child=new ExtensionTab(m,t);
    t.gecko=child;
    m.tabs.add(t);
    m.shell.postDelayed(new Runnable() {
      int remaining=60;
      public void run() {
        if(!alive() || t.gecko!=child || !m.tabs.contains(t)) return;
        if(!child.session.isOpen()) {
          if(--remaining>0) m.shell.postDelayed(this,30);
          else {m.tabs.remove(t);m.destroyTab(t);}
          return;
        }
        m.current=t;
        m.resumePage();
      }
    },40);
    return GeckoResult.fromValue(child.session);
  }
  void launched(boolean launcher) {
    if(launcher && supported() && m.flag("openAddonShop22",false)) {
      m.prefs.edit().remove("openAddonShop22").apply();
      m.shell.post(()->{ if(alive()) shop.online(); });
    }
  }
  void started() {
    if(supported()) {
      new File(m.getCacheDir(),"engine-43.apk").delete();
      if(m.flag("clearGecko22",false)) clear();
    }
    if(supported() && m.flag("hasAddons",false)) load();
  }
  void shutdown() {
    if(prompt!=null) prompt.dismiss();
    if(controller!=null) {
      controller.setPromptDelegate(null);
      for(WebExtension e:installed.values()) {
        e.setActionDelegate(null);
        e.setTabDelegate(null);
      }
    }
  }
  void clear() {
    if(supported() && m.flag("usedGecko",false)) {
      runtime().getStorageController().clearData(StorageController.ClearFlags.SITE_DATA |
          StorageController.ClearFlags.ALL_CACHES).accept(v->m.prefs.edit().remove("clearGecko22").apply(),error->m.toast("Unable to clear extension tab data"));
    }
  }
  private void readCatalog() {
    if(!catalog.isEmpty()) return;
    try(BufferedReader reader=new BufferedReader(new InputStreamReader(m.getAssets().open("mozilla-addons.json"),"UTF-8"))) {
      StringBuilder json=new StringBuilder();
      for(String line;(line=reader.readLine())!=null;) json.append(line);
      JSONArray list=new JSONArray(json.toString());
      for(int i=0;i<list.length();i++) {
        JSONObject item=list.getJSONObject(i);
        catalog.put(item.getString("id"),item);
      }
    } catch(Exception ex) { problem="Could not read the add-on catalog"; }
  }
  private void register(WebExtension e) {
    installed.put(e.id,e);
    e.setTabDelegate(this);
    e.setActionDelegate(this);
    for(Main.Tab t:m.tabs) if(t.gecko!=null) ((ExtensionTab)t.gecko).bind(e);
  }
  void bind(GeckoSession session) {
    for(WebExtension e:installed.values()) session.getWebExtensionController().setActionDelegate(e,this);
    if(!loaded && !loading && !failed) load();
  }
  void active(GeckoSession s,boolean active) {
    if(controller!=null && s.isOpen()) controller.setTabActive(s,active);
  }
  private void load() {
    if(loading || !supported()) return;
    readCatalog();
    loading=true;
    failed=false;
    runtime();
    controller.list().accept(list->{
      if(!alive()) return;
      installed.clear();
      for(WebExtension e:list) if(!e.isBuiltIn && catalog.containsKey(e.id)) register(e);
      loaded=true;
      loading=false;
      m.prefs.edit().putBoolean("hasAddons",!installed.isEmpty()).apply();
      shop.refresh();
    },error->{
      loading=false;
      failed=true;
      if(alive()) shop.refresh();
    });
  }
  private void result(String msg) {
    if(!alive()) return;
    pending=null;
    m.toast(msg);
    shop.refresh();
  }
  private void error(Throwable cause) {
    if(cancelled) {cancelled=false;result("Installation cancelled");return;}
    String reason="Could not complete the add-on request. Check your connection and try again.";
    if(cause instanceof WebExtension.InstallException)
      reason="Installation stopped by Firefox engine (code "+((WebExtension.InstallException)cause).code+").";
    problem=reason;
    result(reason);
  }
  private void offer(JSONObject entry) {
    if(blocker(entry)) for(WebExtension other:installed.values()) {
      if(other.metaData.enabled && blocker(catalog.get(other.id))) {
        m.choose("Another ad blocker is enabled. Running both can break sites.",new String[]{"Keep current blocker","Install anyway"},i->{
          if(i==1) install(entry); else shop.open();
        });
        return;
      }
    }
    install(entry);
  }
  private boolean blocker(JSONObject entry) {
    return entry!=null && Arrays.asList("ublock-origin","adblock-plus","adguard-adblocker","ghostery","ublock-origin-lite").contains(entry.optString("slug"));
  }
  private void install(JSONObject entry) {
    if(pending!=null || !loaded) return;
    cancelled=false;
    String id=entry.optString("id"), slug=entry.optString("slug");
    pending=id;
    problem=null;
    shop.open();
    m.worker.execute(()->{
      try {
        JSONObject addon=new JSONObject(OnlineData.fetch("https://addons.mozilla.org/api/v5/addons/addon/"+slug+"/",1048576));
        JSONObject version=addon.getJSONObject("current_version");
        String url=version.getJSONObject("file").getString("url");
        if(!id.equals(addon.getString("guid")) || !slug.equals(addon.getString("slug"))
            || version.getJSONObject("compatibility").optJSONObject("android")==null
            || !url.matches("https://addons\\.mozilla\\.org/firefox/downloads/file/[0-9]+/[A-Za-z0-9_.+-]+\\.xpi"))
          throw new IOException();
        m.runOnUiThread(()->{
          if(!alive()) return;
          if(!shop.showingOnline()) {pending=null;shop.refresh();return;}
          controller.install(url,WebExtensionController.INSTALLATION_METHOD_MANAGER).accept(ext->{
            if(!alive()) return;
            if(ext==null || !ext.id.equals(id)) {error(null);return;}
            register(ext);
            m.prefs.edit().putBoolean("hasAddons",true).apply();
            pending=null;
            m.toast(entry.optString("name")+" installed");
            if(shop.showingOnline()) {
              if(preferred()) shop.open();
              else chooseDefault();
            }
          },this::error);
        });
      } catch(Exception e) { m.runOnUiThread(()->error(e)); }
    });
  }
  private void chooseDefault() {
    LinearLayout p=m.box(false);
    p.addView(m.text("Use add-ons while browsing?",22,true));
    m.gap(p,10);
    p.addView(m.text("Extension tabs use Firefox’s Gecko engine with separate cookies and sign-ins. Standard tabs keep Flux styles, domain lists and WebView tools. This choice applies to new Personal tabs and Home searches.",15,false));
    m.gap(p,14);
    m.item(p,"extension","Use extension tabs by default",null,()->{ setDefault(true); shop.open(); });
    m.item(p,"tab","Choose per tab",null,shop::open);
    m.popup(p);
  }
  private void setDefault(boolean value) {
    m.prefs.edit().putBoolean("geckoDefault",value).apply();
  }
  private void approve(String title,String name,String[] permissions,String[] sites,String[] data,Consumer<Boolean> reply) {
    if(prompt!=null || !alive() || !m.hasWindowFocus() && (m.modal==null || !m.modal.isShowing())) {reply.accept(false);return;}
    StringBuilder text=new StringBuilder(name+"\n\nOnly install add-ons you trust. This add-on can access the following in extension tabs.");
    if(permissions!=null && permissions.length>0) text.append("\n\nPermissions\n").append(String.join(", ",permissions));
    if(sites!=null && sites.length>0) text.append("\n\nSite access\n").append(String.join("\n",sites));
    if(data!=null && data.length>0) text.append("\n\nDeclared data collection\n").append(String.join(", ",data));
    text.append("\n\nPrivate tabs stay excluded.");
    boolean[] granted={false};
    prompt=new AlertDialog.Builder(m).setTitle(title).setMessage(text.toString())
        .setNegativeButton("Cancel",null).setPositiveButton("Allow",(d,i)->granted[0]=true).create();
    prompt.setOnDismissListener(d->{prompt=null;reply.accept(granted[0]);});
    prompt.show();
  }
  public GeckoResult<WebExtension.PermissionPromptResponse> onInstallPromptRequest(WebExtension e,String[] p,String[] o,String[] d) {
    GeckoResult<WebExtension.PermissionPromptResponse> answer=new GeckoResult<>();
    Consumer<Boolean> done=allow->{cancelled=!allow;answer.complete(new WebExtension.PermissionPromptResponse(allow,false,false));};
    if(!e.id.equals(pending) || !catalog.containsKey(e.id) || !shop.showingOnline()) done.accept(false);
    else approve("Install "+catalog.get(e.id).optString("name")+"?",e.metaData==null ? e.id : e.metaData.name+" · "+e.metaData.version,p,o,d,done);
    return answer;
  }
  public GeckoResult<AllowOrDeny> onUpdatePrompt(WebExtension e,String[] p,String[] o,String[] d) {
    if(!e.id.equals(pending) || !installed.containsKey(e.id)) return GeckoResult.deny();
    return permission(e,p,o,d);
  }
  public GeckoResult<AllowOrDeny> onOptionalPrompt(WebExtension e,String[] p,String[] o,String[] d) {
    if(!installed.containsKey(e.id)) return GeckoResult.deny();
    return permission(e,p,o,d);
  }
  private GeckoResult<AllowOrDeny> permission(WebExtension e,String[] p,String[] o,String[] d) {
    GeckoResult<AllowOrDeny> answer=new GeckoResult<>();
    approve("Allow additional access?",e.metaData.name,p,o,d,allow->answer.complete(allow?AllowOrDeny.ALLOW:AllowOrDeny.DENY));
    return answer;
  }

  void rows(LinearLayout body,boolean online) {
    if(!supported()) {
      if(online) body.addView(m.text("Switch to the Personal profile for Firefox add-ons.",15,true));
      return;
    }
    if(!loaded && !loading && !failed) load();
    LinearLayout head=m.box(true);
    m.grow(head,m.text("Firefox add-ons",20,true));
    m.btn(head,"info","About extension tabs",()->m.choose("Extension tabs have separate logins and use Firefox add-ons. Standard tabs keep Flux styles and WebView tools.",new String[]{"Got it"},i->shop.open()));
    body.addView(head);
    body.addView(m.text("Personal profile · Runs in extension tabs only. Choose one ad blocker to avoid conflicts.",13,false));
    m.gap(body,8);
    LinearLayout row=m.item(body,"extension","Extension tabs by default","New tabs and Home searches",null);
    Main.MdSwitch sw=m.new MdSwitch();
    sw.setChecked(preferred());
    sw.setContentDescription("Extension tabs by default");
    sw.setOnCheckedChangeListener((v,on)->setDefault(on));
    m.tap(row,sw::toggle);row.addView(sw);
    if(m.page.equals("web") && m.current!=null && m.web(m.current.url))
      m.action(body,"open_in_new",m.current.gecko==null?"Open in extension tab":"Open in standard tab",()->m.engineCopy(m.current.gecko==null));
    else m.action(body,"add","New extension tab",m::newExtensionTab);
    if(loading) body.addView(m.text("Checking installed add-ons…",14,false));
    if(pending!=null && catalog.containsKey(pending))
      body.addView(m.text("Working on "+catalog.get(pending).optString("name")+"…",14,true));
    if(failed) m.item(body,"refresh","Retry loading add-ons",null,()->{load();shop.open();});
    if(problem!=null) body.addView(m.text(problem,14,false));
    int index=0;
    for(JSONObject info:catalog.values()) {
      String id=info.optString("id");
      WebExtension ext=installed.get(id);
      if(!online && ext==null) continue;
      if(online && !expanded && index>=5) break;
      if(online && (index==0 || index==5 || index==13)) {
        m.gap(body,10);
        body.addView(m.text(index==0?"Ad blockers":index==5?"Privacy & security":"Reading, video & focus",16,true));
        m.gap(body,6);
      }
      boolean busy=id.equals(pending);
      String title=info.optString("name").split(" [–-] ")[0];
      String sub=ext==null ? info.optString("creator") : (ext.metaData.enabled?"Enabled":"Disabled")+" · "+ext.metaData.version;
      LinearLayout card=m.item(body,index<5 && online?"shield":"extension",title,sub,()->details(info));
      String label=busy?"Working…":ext!=null?"Manage":"Install";
      TextView button=m.text(label,13,true);
      button.setContentDescription(label+" "+title);
      boolean ready=pending==null && loaded;
      button.setBackground(m.pill(ext==null && ready?m.accent:m.selected,22));
      button.setTextColor(ext==null && ready?m.on:m.fg);
      m.pad(button,12,11);m.gap(card,4);
      if(ready) m.tap(button,()->{if(ext==null) offer(info);else details(info);});
      else button.setAlpha(.6f);
      card.addView(button);
      index++;
    }
    if(online) m.item(body,"apps",expanded?"Show ad blockers only":"All "+catalog.size()+" add-ons",expanded?null:"Dark Reader, Privacy Badger, SponsorBlock and more",()->{expanded=!expanded;shop.open();});
    m.gap(body,12);
  }

  private void details(JSONObject info) {
    String id=info.optString("id");
    WebExtension e=installed.get(id);
    LinearLayout p=m.box(false);
    p.addView(m.text(info.optString("name"),22,true));
    p.addView(m.text(info.optString("creator")+(e==null?"":" · "+e.metaData.version),15,false));
    m.gap(p,10);
    if(e==null) {
      if(loaded && pending==null) m.item(p,"download","Install from Mozilla","Review permissions first",()->offer(info));
    } else if(pending==null) {
      boolean on=e.metaData.enabled;
      WebExtension.Action action=actions.get(id);
      if(on && action!=null && m.current!=null && m.current.gecko!=null && "web".equals(m.page))
        m.action(p,"extension","Open add-on controls",action::click);
      if(on && e.metaData.optionsPageUrl!=null && !e.metaData.optionsPageUrl.isEmpty())
        m.action(p,"tune","Add-on settings",()->onOpenOptionsPage(e));
      m.item(p,"tune",on?"Disable":"Enable",null,()->{
        pending=id;shop.open();
        int user=WebExtensionController.EnableSource.USER;
        (on?controller.disable(e,user):controller.enable(e,user)).accept(a->{register(a);result(a.metaData.enabled?"Enabled":"Disabled");},this::error);
      });
      m.item(p,"refresh","Check for updates",null,()->{
        pending=id;shop.open();
        controller.update(e).accept(a->{if(a!=null) register(a); result(a==null?"Already up to date":"Updated");},this::error);
      });
      m.item(p,"delete","Remove add-on",null,()->m.choose("Remove "+info.optString("name")+"?",new String[]{"Remove","Cancel"},i->{
        if(i==0) {
          pending=id;shop.open();
          controller.uninstall(e).accept(v->{
            installed.remove(id);actions.remove(id);
            m.prefs.edit().putBoolean("hasAddons",!installed.isEmpty()).apply();
            result("Removed");
          },this::error);
        } else shop.open();
      }));
    }
    m.action(p,"public","View on Mozilla Add-ons",()->m.newTab("https://addons.mozilla.org/firefox/addon/"+info.optString("slug")+"/"));
    m.action(p,"arrow_back","Back to extensions",shop::open);
    m.popup(p);
  }

  public void onBrowserAction(WebExtension e,GeckoSession session,WebExtension.Action action) {
    if(session==null) actions.put(e.id,action);
    else for(Main.Tab t:m.tabs) if(t.gecko!=null && session==((ExtensionTab)t.gecko).session) ((ExtensionTab)t.gecko).actions.put(e.id,action);
  }
  void controls(EngineTab active) {
    ExtensionTab tab=(ExtensionTab)active;
    LinearLayout p=m.box(false);
    p.addView(m.text("Extension tab",22,true));
    m.gap(p,10);
    for(WebExtension e:installed.values()) if(e.metaData.enabled) {
      WebExtension.Action base=actions.get(e.id), custom=tab.actions.get(e.id);
      WebExtension.Action a=custom==null?base:base==null?custom:custom.withDefault(base);
      m.item(p,"extension",catalog.get(e.id).optString("name"),a==null?"Manage":a.badgeText,()->{
        if(a==null) details(catalog.get(e.id));
        else {m.modal.dismiss();a.click();}
      });
    }
    m.action(p,"apps","Browse add-ons",shop::online);
    m.action(p,"open_in_new","Open in standard tab",()->m.engineCopy(false));
    m.popup(p);
  }
  public GeckoResult<GeckoSession> onTogglePopup(WebExtension e,WebExtension.Action a) { return panel(e,null); }
  public GeckoResult<GeckoSession> onOpenPopup(WebExtension e,WebExtension.Action a) { return panel(e,null); }
  public void onOpenOptionsPage(WebExtension e) {
    if(e.metaData.optionsPageUrl!=null && e.metaData.baseUrl!=null && e.metaData.optionsPageUrl.startsWith(e.metaData.baseUrl))
      panel(e,e.metaData.optionsPageUrl);
  }
  private GeckoResult<GeckoSession> panel(WebExtension e,String uri) {
    if(!alive() || !installed.containsKey(e.id) || e.metaData.baseUrl==null) return null;
    Dialog d=new Dialog(m,android.R.style.Theme_Material_NoActionBar);
    GeckoSession session=new GeckoSession();
    GeckoView view=new GeckoView(m);
    LinearLayout root=m.box(false), h=m.box(true);
    root.setBackgroundColor(m.bg);
    root.setOnApplyWindowInsetsListener((v,in)->{
      v.setPadding(in.getSystemWindowInsetLeft(),in.getSystemWindowInsetTop(),
          in.getSystemWindowInsetRight(),in.getSystemWindowInsetBottom());
      return in;
    });
    m.pad(h,12,6);
    m.grow(h,m.text(e.metaData.name,18,true));m.btn(h,"close","Close",d::dismiss);root.addView(h);
    m.grow(root,view);
    d.setContentView(root);
    session.setContentDelegate(new GeckoSession.ContentDelegate(){
      public void onCloseRequest(GeckoSession s){d.dismiss();}
    });
    session.setNavigationDelegate(new GeckoSession.NavigationDelegate(){
      public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession s,LoadRequest r) {
        if(r.uri.startsWith(e.metaData.baseUrl) || r.uri.equals("about:blank")) return GeckoResult.allow();
        if(m.web(r.uri) && r.hasUserGesture) { d.dismiss(); m.newTab(r.uri); }
        return GeckoResult.deny();
      }
    });
    session.open(runtime());
    view.setSession(session);
    d.setOnDismissListener(x->{view.releaseSession();session.close();});
    if(m.modal!=null) m.modal.dismiss();
    m.modal=d;
    d.show();
    if(uri!=null) session.loadUri(uri);
    return GeckoResult.fromValue(session);
  }
  public GeckoResult<GeckoSession> onNewTab(WebExtension source,WebExtension.CreateTabDetails details) {
    if(!alive() || !installed.containsKey(source.id)) return null;
    if(details.url!=null && source.metaData.baseUrl!=null && details.url.startsWith(source.metaData.baseUrl)) {panel(source,details.url);return null;}
    return childExtensionTab(details.url);
  }
}
