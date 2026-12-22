package dev.fluxwave.browser;

import android.app.Dialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.json.*;

/** WebView edition. Preserves Personal Firefox tabs and preferences until an in-place update. */
final class MozillaStore {
  private final Main m;
  private final ExtensionShop shop;
  private EnginePackage plan;
  private EngineDownload job;
  private Dialog panel;
  private TextView status;
  private ProgressBar bar;
  private boolean expanded;
  private int percent=-1;
  private String state="";
  MozillaStore(Main m,ExtensionShop shop) { this.m=m; this.shop=shop; }
  boolean supported() { return !m.priv && !m.quick && m.profileId==0; }
  boolean preferred() { return false; }
  boolean available() { return false; }
  int count() { return 0; }
  boolean alive() { return !m.isDestroyed() && !m.isFinishing(); }
  File cached() { return new File(m.getCacheDir(),"engine-39.apk"); }
  void started() {
    if(!supported()) return;
    for(String abi:Build.SUPPORTED_ABIS) {
      if(!abi.equals("arm64-v8a") && !abi.equals("armeabi-v7a") && !abi.equals("x86_64")) continue;
      try {
        plan=new EnginePackage(abi,name->m.getAssets().open(name));
        break;
      } catch(Exception ignored) {}
    }
    File[] stale=m.getCacheDir().listFiles((dir,name)->name.startsWith("flux22-") && name.endsWith(".part"));
    if(stale!=null) for(File f:stale) f.delete();
  }
  void launched(boolean launcher) {}
  void shutdown() {
    if(job!=null) job.cancel();
    if(panel!=null) panel.dismiss();
  }
  void clear() {
    if(supported() && m.flag("usedGecko",false)) {
      m.prefs.edit().putBoolean("clearGecko22",true).apply();
      m.toast("Firefox data will clear when the engine is installed again");
    }
  }
  void controls(EngineTab tab) { shop.online(); }
  void display(Main.Tab tab) {
    LinearLayout p=m.box(false);
    m.pad(p,20,30);
    p.addView(m.text("Saved extension tab",24,true));
    m.gap(p,10);
    p.addView(m.text(tab.url,15,false));
    m.gap(p,16);
    p.addView(m.text("Install the Firefox engine to use this tab with its add-ons and sign-ins. You can also open a separate copy in a standard tab.",15,false));
    m.gap(p,18);
    m.item(p,"extension","Firefox engine",null,this::offer);
    m.item(p,"open_in_new","Open a standard copy",null,()->m.engineCopy(false));
    m.item(p,"tabs","All tabs",null,()->m.show("tabs"));
    m.gap(p,90);
    m.stage.addView(m.scroll(p),-1,-1);
  }
  String size() { return String.format(Locale.US,"%.1f MB",plan.sourceSize/1000000.0); }
  void rows(LinearLayout body,boolean online) {
    if(!supported()) {
      if(online) body.addView(m.text("Firefox add-ons are available in Personal.",14,false));
      return;
    }
    boolean saved=m.flag("hasAddons",false);
    if(!online && !saved) return;
    body.addView(m.text("Firefox add-ons",20,true));
    m.gap(body,6);
    if(plan==null) {
      body.addView(m.text("No Firefox engine package for this processor. Standard extensions are still available.",14,false));
      m.gap(body,14);
      return;
    }
    if(saved) body.addView(m.text("Your Firefox add-ons are paused. Install the engine to use them again.",14,false));
    m.item(body,"download",job!=null?"View engine progress":cached().exists()?"Review downloaded update":"Get Firefox engine",
        job!=null?state:cached().exists()?"Ready to verify and install":size()+" · Optional Flux update",this::offer);
    if(online) {
      body.addView(m.text("Choose add-ons separately after installing the engine. Standard tabs keep working without it.",13,false));
      m.gap(body,8);
      try(BufferedReader reader=new BufferedReader(new InputStreamReader(m.getAssets().open("mozilla-addons.json"),StandardCharsets.UTF_8))) {
        StringBuilder text=new StringBuilder();
        for(String line;(line=reader.readLine())!=null;) text.append(line);
        JSONArray list=new JSONArray(text.toString());
        for(int i=0;i<(expanded?list.length():Math.min(3,list.length()));i++) {
          JSONObject item=list.getJSONObject(i);
          m.item(body,"extension",item.getString("name"),item.getString("creator")+" · Requires engine",this::offer);
        }
        m.item(body,"apps",expanded?"Show fewer":"Preview all "+list.length()+" add-ons",null,()->{expanded=!expanded;shop.online();});
      } catch(Exception e) { body.addView(m.text("Could not read the preview.",14,false)); }
    }
    m.gap(body,16);
  }
  void offer() {
    if(!supported()) return;
    if(plan==null) { m.toast("Engine unavailable for this processor"); return; }
    if(job!=null) { showProgress(); return; }
    boolean saved=cached().exists();
    LinearLayout p=m.box(false);
    p.addView(m.text("Firefox engine",23,true));
    m.gap(p,12);
    p.addView(m.text((saved?"Flux will check the saved update.":"Flux will download "+size()+" from Mozilla for "+plan.abi+" and verify the engine and Flux signature. Use Wi-Fi if your data is limited.")+
        " Android will ask you to update Flux. Keep the app installed to retain profiles and tabs.",15,false));
    m.gap(p,10);
    p.addView(m.text("The larger app replaces this build. You cannot return to this smaller version as a normal update. Firefox tabs have separate sign-ins.",14,false));
    m.gap(p,14);
    m.action(p,"download",saved?"Verify saved update":"Download engine · "+size(),this::start);
    if(saved) m.action(p,"delete","Remove saved update",()->{cached().delete();shop.online();});
    m.action(p,null,"Cancel",()->{});
    m.popup(p);
  }
  void showProgress() {
    LinearLayout p=m.box(false);
    p.addView(m.text("Firefox engine",22,true));
    m.gap(p,14);
    status=m.text(state,15,false);
    p.addView(status);
    bar=new ProgressBar(m,null,android.R.attr.progressBarStyleHorizontal);
    bar.setProgressTintList(ColorStateList.valueOf(m.accent));
    bar.setMax(100);
    bar.setProgress(Math.max(0,percent));
    m.put(p,bar,-1,28);
    m.gap(p,10);
    m.action(p,null,"Hide progress",()->{});
    m.action(p,null,"Cancel",()->{if(job!=null) job.cancel();});
    m.popup(p);
    panel=m.modal;
  }
  void progress(EngineDownload owner,String text,int value) throws IOException {
    owner.check();
    m.runOnUiThread(()->{
      if(job!=owner || !alive()) return;
      percent=value;state=text;
      if(panel!=null && panel.isShowing()) { bar.setProgress(value,true);status.setText(text); }
    });
  }
  void start() {
    if(job!=null || !supported()) return;
    EngineDownload owner=job=new EngineDownload();
    state="Preparing…";percent=0;
    showProgress();
    m.worker.execute(()->{
      File source=null,temp=null,apk=cached();
      String error="Check your connection and try again.";
      boolean ok=false;
      try {
        int[] last={-1};
        if(!plan.ready(apk,p->{
          if(last[0]!=p) { last[0]=p;progress(owner,"Checking saved update…",p); }
        })) {
          if(apk.exists()) {
            apk.delete();
            error="The saved update is damaged. Download a new copy.";
            throw new IOException();
          }
          if(m.getCacheDir().getUsableSpace()<plan.sourceSize+plan.apkSize+64000000L) {
            error="Free at least 300 MB of storage, then try again.";
            throw new IOException();
          }
          source=File.createTempFile("flux22-",".part",m.getCacheDir());
          temp=File.createTempFile("flux22-",".part",m.getCacheDir());
          owner.fetch(plan,source,p->{
            if(last[0]!=p) {last[0]=p;progress(owner,"Downloading from Mozilla · "+(p*100/80)+"%",p);}
          });
          error="The download or update could not be verified. Check free space and try again.";
          plan.assemble(source,temp,p->{
            if(last[0]!=p) {last[0]=p;progress(owner,p<85?"Checking Mozilla download…":"Preparing signed update…",p);}
          });
          owner.check();
          if(!temp.renameTo(apk)) throw new IOException();
        }
        owner.check();
        error="The update does not match this installation. Use a Flux update signed with the same key.";
        if(m.verifiedPackage(apk).getLongVersionCode()!=39) throw new IOException();
        ok=true;
      } catch(Exception ignored) {
        if(!owner.cancelled && apk.exists() && !ok) apk.delete();
      } finally {
        if(source!=null) source.delete();
        if(temp!=null) temp.delete();
        String outcome=ok?null:error;
        m.runOnUiThread(()->finish(owner,outcome));
      }
    });
  }
  void finish(EngineDownload owner,String error) {
    if(!alive() || job!=owner) return;
    job=null;
    boolean visible=panel!=null && panel.isShowing();
    if(visible) panel.dismiss();
    panel=null;
    if(owner.cancelled) { m.toast("Engine setup cancelled");shop.refresh();return; }
    if(!visible) {
      shop.refresh();
      m.toast(error==null?"Update ready in Extensions → Online":error);
      return;
    }
    if(error!=null) {
      m.choose(error,new String[]{"Try again","Cancel"},i->{if(i==0)offer();});
      return;
    }
    if(!m.getPackageManager().canRequestPackageInstalls()) {
      m.choose("Allow Flux to install this update in Android settings, then return to Extensions → Online.",
          new String[]{"Open settings","Later"},i->{
            if(i!=0) return;
            try {m.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+m.getPackageName())));}
            catch(Exception ex) {m.toast("Open Android settings → Install unknown apps → Flux");}
          });
      return;
    }
    m.choose("Verified Flux 2.2.2 with Firefox engine",new String[]{"Open Android installer","Later"},i->{
      if(i!=0) return;
      try {
        m.saveTabs();
        m.prefs.edit().putBoolean("openAddonShop22",true).apply();
        m.startActivity(new Intent(Intent.ACTION_VIEW)
            .setDataAndType(Uri.parse("content://dev.fluxwave.browser.upgrade/engine.apk"),"application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
      } catch(Exception ex) {
        m.prefs.edit().remove("openAddonShop22").apply();
        m.toast("Cannot open Android installer on this device");
      }
    });
  }
}
