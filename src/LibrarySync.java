package dev.fluxwave.browser;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.text.*;
import android.view.WindowManager;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;
import static java.nio.charset.StandardCharsets.UTF_8;

final class LibrarySync {
  private final Main m;
  private volatile boolean busy;
  LibrarySync(Main main) { m=main; }

  void open() {
    if (m.priv || m.quick) return;
    LinearLayout p=m.box(false);
    p.addView(m.text("Encrypted sync",25,true));
    m.gap(p,10);
    p.addView(m.text("Merge bookmarks and your reading list with one encrypted file. Choose a shared drive in the Android picker to use it on another device. Sync one device at a time.",15,false));
    m.gap(p,12);
    String link=m.prefs.getString("syncDoc","");
    if (!link.isEmpty()) {
      String time=java.text.DateFormat.getDateTimeInstance().format(new Date(m.prefs.getLong("lastSync",0)));
      m.item(p,"lock","Sync now","Last synced "+time,() -> password(Uri.parse(link),false));
      m.action(p,"close","Disconnect this profile",() -> {
        m.prefs.edit().remove("syncDoc").remove("lastSync").apply();
        open();
      });
    }
    m.action(p,"add","Create encrypted file",() -> picker(true));
    m.action(p,"folder","Merge with existing file",() -> picker(false));
    m.gap(p,12);
    p.addView(m.text("Manual sync adds links on both sides. Deletions stay local and a removed link can return. History, cookies, Vault and private tabs stay out. Keep your passphrase safe. Flux cannot recover it.",14,false));
    m.popup(p);
  }

  void picker(boolean create) {
    Intent i=new Intent(create?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT)
        .setType(create?"application/octet-stream":"*/*").addCategory(Intent.CATEGORY_OPENABLE)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
    if (create) i.putExtra(Intent.EXTRA_TITLE,"Flux library.flux");
    try { m.startActivityForResult(i,create?121:122); }
    catch(Exception e) { m.toast("No document picker available"); }
  }

  void password(Uri uri,boolean create) {
    if (busy) { m.toast("Sync in progress"); return; }
    if (uri==null || !"content".equals(uri.getScheme()) || m.priv || m.quick) return;
    LinearLayout p=m.box(false);
    p.addView(m.text(create?"Protect your library":"Unlock and merge",22,true));
    EditText a=secret("Passphrase · 12+ characters"), b=secret("Repeat passphrase");
    p.addView(a);
    if (create) p.addView(b);
    m.item(p,"lock",create?"Encrypt and save":"Merge both libraries",null,() -> {
      if (busy) return;
      if (a.length()<12) { a.setError("Use at least 12 characters"); return; }
      if (create && !TextUtils.equals(a.getText(),b.getText())) { b.setError("Check passphrase"); return; }
      char[] pass=new char[a.length()];
      a.getText().getChars(0,pass.length,pass,0);
      a.setText(""); b.setText("");
      m.modal.dismiss();
      busy=true;
      m.toast("Syncing library…");
      m.worker.execute(() -> sync(uri,create,pass));
    });
    m.popup(p);
    m.modal.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  }

  EditText secret(String hint) {
    EditText e=m.input(hint,"");
    e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
    e.setSaveEnabled(false);
    e.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
    return e;
  }

  JSONArray merge(JSONArray local,JSONArray remote) throws Exception {
    Map<String,JSONArray> rows=new LinkedHashMap<>();
    for (JSONArray list:new JSONArray[]{local,remote}) {
      for (int i=0;i<list.length();i++) {
        JSONArray item=list.getJSONArray(i);
        String url=item.getString(1);
        if (!m.web(url)) throw new IOException();
        JSONArray prior=rows.get(url);
        if (prior==null || item.optLong(2)>prior.optLong(2))
          rows.put(url,new JSONArray().put(item.getString(0)).put(url).put(item.optLong(2)));
      }
    }
    ArrayList<JSONArray> sorted=new ArrayList<>(rows.values());
    sorted.sort((a,b) -> Long.compare(b.optLong(2),a.optLong(2)));
    return new JSONArray(sorted);
  }

  void write(Uri u,byte[] data) throws Exception {
    try(OutputStream out=m.getContentResolver().openOutputStream(u,"wt")) {
      out.write(data);
    }
  }

  byte[] read(Uri u) throws Exception {
    return SyncCipher.read(m.getContentResolver().openInputStream(u));
  }

  void sync(Uri u,boolean create,char[] pass) {
    String message="Sync failed. Check the file, passphrase and write access.";
    try {
      byte[] before=read(u);
      JSONObject remote;
      if (create) {
        if (before.length!=0) throw new IOException();
        remote=new JSONObject().put("saved",new JSONArray()).put("reading",new JSONArray());
      } else {
        remote=new JSONObject(new String(SyncCipher.crypt(false,before,pass),UTF_8));
        if (remote.getInt("format")!=2) throw new IOException();
      }
      String a=m.prefs.getString("saved","[]"), b=m.prefs.getString("reading","[]");
      JSONArray saved=merge(new JSONArray(a),remote.getJSONArray("saved"));
      JSONArray reading=merge(new JSONArray(b),remote.getJSONArray("reading"));
      JSONObject merged=new JSONObject().put("format",2).put("saved",saved).put("reading",reading);
      byte[] data=SyncCipher.crypt(true,merged.toString().getBytes(UTF_8),pass);
      if (!Arrays.equals(before,read(u))) {
        message="File changed during sync. Try again.";
        throw new IOException();
      }
      try {
        write(u,data);
        if (!Arrays.equals(data,read(u))) throw new IOException();
      } catch(Exception error) {
        message="Could not verify the write. Check your drive before syncing again.";
        if (!create) {
          try {
            byte[] now=read(u);
            if (now.length<data.length && Arrays.equals(now,Arrays.copyOf(data,now.length)))
              write(u,before);
          } catch(Exception ignored) {}
        }
        throw error;
      }
      boolean persist=true;
      try { m.getContentResolver().takePersistableUriPermission(u,3); }
      catch(Exception error) { persist=false; }
      boolean linked=persist;
      m.runOnUiThread(() -> {
        busy=false;
        if (!a.equals(m.prefs.getString("saved","[]")) || !b.equals(m.prefs.getString("reading","[]"))) {
          m.toast("Local library changed. Sync again to finish merging.");
          return;
        }
        SharedPreferences.Editor ed=m.prefs.edit().putString("saved",saved.toString())
            .putString("reading",reading.toString()).putLong("lastSync",System.currentTimeMillis());
        if (linked) ed.putString("syncDoc",u.toString()); else ed.remove("syncDoc");
        ed.apply();
        if (!m.isDestroyed() && !m.isFinishing()) {
          if (m.page.equals("saved") || m.page.equals("reading")) m.show(m.page);
          m.toast("Synced "+saved.length()+" bookmarks and "+reading.length()+" reading links"+
              (linked?"":". Select the file again next time."));
        }
      });
    } catch(Exception e) {
      busy=false;
      String notice=message;
      m.runOnUiThread(() -> m.toast(notice));
    } finally { Arrays.fill(pass,'\0'); }
  }
}
