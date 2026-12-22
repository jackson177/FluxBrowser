package dev.fluxwave.browser;

import android.view.*;
import android.widget.*;
import java.util.*;
import org.mozilla.geckoview.*;

final class ExtensionTab extends EngineTab implements GeckoSession.NavigationDelegate, GeckoSession.ProgressDelegate, GeckoSession.ContentDelegate {
  final Main m;
  final Main.Tab tab;
  final MozillaStore store;
  final GeckoSession session;
  final Map<String,WebExtension.Action> actions=new HashMap<>();
  GeckoView view;
  boolean closed;
  boolean idle() { return view == null && session.isOpen() && percent == 100; }
  void active(boolean on) { session.setActive(on); }
  void reload() { if(session.isOpen()) session.reload(); }
  void stop() { session.stop(); }
  void goForward() { session.goForward(); }
  void goBack() { session.goBack(); }
  void exitFullScreen() { session.exitFullScreen(); }

  ExtensionTab(Main owner,Main.Tab tab) {
    this.m=owner;
    this.tab=tab;
    this.store=m.extensions.mozilla;
    session=new GeckoSession(new GeckoSessionSettings.Builder().allowJavascript(m.flag("js",true))
        .useTrackingProtection(m.flag("block",true)).build());
    session.setNavigationDelegate(this);
    session.setContentDelegate(this);
    session.setProgressDelegate(this);
    m.prefs.edit().putBoolean("usedGecko",true).apply();
    store.runtime();
    store.bind(session);
  }
  void bind(WebExtension e) { session.getWebExtensionController().setActionDelegate(e,store); }
  void settings(String url) {
    String d=m.domainOf(url);
    session.getSettings().setAllowJavascript(m.siteFlag(d,"js",m.flag("js",true)));
    session.getSettings().setUseTrackingProtection(m.siteFlag(d,"block",m.flag("block",true)));
  }
  boolean current() { return !closed && m.current==tab && "web".equals(m.page) && view!=null; }
  void update() {
    if(!current()) return;
    m.address.setText(tab.url);
    m.syncWebIndicators();
    m.progressBar.progress(percent);
    if(m.wide()) {
      TextView caption=m.stage.findViewWithTag("activeTitle");
      if(caption!=null) caption.setText(tab.label());
    }
  }
  void attach(LinearLayout p) {
    boolean first=!session.isOpen();
    if(first) session.open(store.runtime());
    view=new GeckoView(m);
    view.setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW);
    view.setSession(session);
    m.grow(p,view);
    store.active(session,true);
    session.setActive(true);
    if(first) load(tab.url);
    update();
  }
  void detach() {
    if(view==null) return;
    if(session.isOpen()) {
      if(fullscreen) session.exitFullScreen();
      store.active(session,false);
      session.setActive(false);
    }
    view.releaseSession();
    view=null;
  }
  void close() {
    closed=true;
    detach();
    if(session.isOpen()) session.close();
  }
  void load(String uri) {
    if(closed || !m.web(uri)) return;
    tab.url=uri;tab.title="";tab.shot=null;
    settings(uri);
    session.loadUri(uri);
  }
  public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession s,LoadRequest request) {
    if(closed) return GeckoResult.deny();
    if(!m.web(request.uri)) return "about:blank".equals(request.uri)?GeckoResult.allow():GeckoResult.deny();
    settings(request.uri);
    return GeckoResult.allow();
  }
  public GeckoResult<GeckoSession> onNewSession(GeckoSession s,String uri) {
    if(!current()) return null;
    return store.childExtensionTab(uri);
  }
  public void onLocationChange(GeckoSession s,String uri,List<GeckoSession.PermissionDelegate.ContentPermission> permissions,Boolean gesture) {
    if(closed) return;
    if(m.web(uri)) {tab.url=uri;tab.destination.arrived();m.scheduleSave();}
    update();
  }
  public void onCanGoBack(GeckoSession s,boolean value) {back=value;}
  public void onCanGoForward(GeckoSession s,boolean value) {forward=value;}
  public void onTitleChange(GeckoSession s,String value) {if(!closed && value!=null){tab.title=value;update();}}
  public void onProgressChange(GeckoSession s,int progress) {percent=progress;update();}
  public void onPageStart(GeckoSession s,String url) {
    if(closed) return;
    percent=5;
    if(m.web(url)) {tab.title="";tab.url=url;tab.destination.arrived();}
    update();
  }
  public void onPageStop(GeckoSession s,boolean success) {
    if(closed) return;
    percent=100;
    update();
    if(success && m.web(tab.url)) {
      m.visited(tab.url);
      m.remember("history",tab.label(),tab.url);
      m.scheduleSave();
    }
  }
  public void onFullScreen(GeckoSession s,boolean value) {
    fullscreen=value;
    if(current() && m.bar!=null && (m.bar.getVisibility()==View.VISIBLE)==value) m.immersive();
  }
  public GeckoResult<String> onLoadError(GeckoSession s,String uri,WebRequestError error) {
    if(closed) return null;
    String page="<html><meta name='viewport' content='width=device-width,initial-scale=1'>"+
        "<style>body{font:18px sans-serif;padding:32px;color-scheme:light dark}</style>"+
        "<h2>Page unavailable</h2><p>Check the address or your connection and tap Reload.</p></html>";
    return GeckoResult.fromValue("data:text/html;charset=utf-8,"+android.net.Uri.encode(page));
  }
  public void onExternalResponse(GeckoSession s,WebResponse response) {
    try { if(response.body!=null) response.body.close(); } catch(Exception ignored) {}
    if(current() && m.web(response.uri)) m.download(response.uri,GeckoSession.getDefaultUserAgent(),
        response.headers.get("Content-Disposition"),response.headers.get("Content-Type"),false);
  }
  public void onCloseRequest(GeckoSession s) { if(!closed && m.tabs.contains(tab)) m.close(tab); }
  public void onCrash(GeckoSession s) { failed(); }
  public void onKill(GeckoSession s) { failed(); }
  private void failed() {
    if(closed || !store.alive()) return;
    boolean visible=current();
    m.destroyTab(tab);
    if(visible) {
      m.show("home");
      m.choose("Extension tab stopped",new String[]{"Reload","Stay on Home"},i->{if(i==0)m.show("web");});
    }
  }
}
