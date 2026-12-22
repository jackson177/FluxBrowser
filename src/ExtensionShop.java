package dev.fluxwave.browser;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.text.*;
import android.view.*;
import android.webkit.WebView;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;
import static java.nio.charset.StandardCharsets.UTF_8;

final class ExtensionShop {
  private final Main m;
  private static final String KEY="fluxExtensions1";
  private static final int LIMIT=32;
  private final String styleId="flux-style-"+UUID.randomUUID();
  private final Set<WebView> styled=Collections.newSetFromMap(new WeakHashMap<WebView,Boolean>());
  private final Map<String,JSONObject> catalog=new LinkedHashMap<>();
  private final Map<String,String> icons=new HashMap<>(), descriptions=new HashMap<>();
  private final Map<String,JSONObject> installed=new LinkedHashMap<>();
  private String export;
  private boolean loaded;
  private int section;
  final MozillaStore mozilla;
  final OnlineFilters filters;
  final OnlineShelf shelf;
  private android.app.Dialog visible;
  ExtensionShop(Main owner) {
    m=owner;
    mozilla=new MozillaStore(m,this);
    filters=new OnlineFilters(m,this);
    shelf=new OnlineShelf(m,this);
  }
  boolean showingOnline() {
    return visible!=null && visible==m.modal && visible.isShowing() && section==2 && !m.isDestroyed() && !m.isFinishing();
  }
  void refresh() {
    if(visible!=null && visible==m.modal && visible.isShowing() && section!=0 && !m.isDestroyed() && !m.isFinishing()) open();
  }
  void reviewLink(String json) throws Exception {
    JSONTokener parser=new JSONTokener(json);
    JSONObject pack=new JSONObject(parser);
    if(parser.nextClean()!=0) throw new IOException();
    validate(pack);
    details("user-"+UUID.randomUUID(),pack);
  }
  void theme(String name,String[] colors) throws Exception {
    String id="theme-"+name;
    JSONObject pack=new JSONObject().put("format",1).put("host","*").put("name",OnlineShelf.title(name));
    JSONArray rules=new JSONArray();
    rules.put(new JSONObject().put("selector","body,article,main,article p,main p,pre,code")
      .put("style","background-color:"+colors[0]+";color:"+colors[1]));
    rules.put(new JSONObject().put("selector","a,article a,main a").put("style","color:"+colors[2]));
    pack.put("rules",rules);
    validate(pack);
    install(id,pack);
  }
  boolean hasTheme(String name) { return installed.containsKey("theme-"+name); }
  void manageTheme(String name) {
    String id="theme-"+name;
    if(installed.containsKey(id)) details(id,installed.get(id).optJSONObject("pack"));
  }

  private void offer(String id,String name,String desc,String icon,String selector,String style) throws Exception {
    JSONObject pack=new JSONObject().put("format",1).put("name",name).put("host","*")
        .put("rules",new JSONArray().put(new JSONObject().put("selector",selector).put("style",style)));
    validate(pack);
    catalog.put(id,pack);
    icons.put(id,icon); descriptions.put(id,desc);
  }

  private void load() {
    if(loaded) return;
    loaded=true;
    try {
      offer("links","Clear links","Underline links on every page","link","a","text-decoration:underline");
      offer("motion","Quiet motion","Stop CSS animations and transitions","movie","*","animation:none;transition:none;scroll-behavior:auto");
      offer("read","Easy reading","Larger type and roomier paragraphs","text_fields","p,li,blockquote","font-size:19px;line-height:1.8;overflow-wrap:anywhere");
      offer("mono","Monochrome","Make pages grayscale","contrast","html","filter:grayscale(1)");
      offer("serif","Book type","Serif text in articles and quotes","bookmark","article,p,blockquote","font-family:serif");
      offer("paper","Warm paper","Warm background for article text","palette","article,p,blockquote","background-color:#f8efd8;color:#392d22");
      offer("images","Hide media","Hide pictures and embedded videos","visibility_off","img,video,picture","display:none");
    } catch(Exception bad) { throw new IllegalStateException(bad); }
    JSONArray saved=m.list(KEY);
    for(int i=0;i<Math.min(LIMIT,saved.length());i++) try {
      JSONObject row=saved.getJSONObject(i);
      String id=row.getString("id");
      if(!id.startsWith("user-") && !id.startsWith("theme-") && !catalog.containsKey(id)) continue;
      validate(row.getJSONObject("pack"));
      installed.put(id,row);
    } catch(Exception ignored) {}
  }

  private static void fields(JSONObject o,String... names) {
    Set<String> known=new HashSet<>(Arrays.asList(names));
    for(Iterator<String> it=o.keys();it.hasNext();) if(!known.contains(it.next()))
      throw new IllegalArgumentException("Unknown field in extension");
  }

  private static String validate(JSONObject pack) throws Exception {
    fields(pack,"format","name","host","rules");
    if(pack.getInt("format")!=1) throw new IllegalArgumentException("Expected Flux extension format 1");
    String name=pack.getString("name"), host=pack.getString("host");
    if(name.trim().isEmpty() || name.length()>48 || name.matches("(?s).*[\\p{Cntrl}\\p{Cf}].*"))
      throw new IllegalArgumentException("Use a name of 1 to 48 characters");
    if(!host.equals("*") && (!AddonRules.host(host) || !host.equals(host.toLowerCase(Locale.ROOT))))
      throw new IllegalArgumentException("Enter a lowercase domain or * for all sites");
    JSONArray rules=pack.getJSONArray("rules");
    if(rules.length()<1 || rules.length()>12) throw new IllegalArgumentException("Use 1 to 12 rules");
    StringBuilder css=new StringBuilder();
    for(int i=0;i<rules.length();i++) {
      JSONObject rule=rules.getJSONObject(i);
      fields(rule,"selector","style");
      css.append(AddonRules.selector(rule.getString("selector"))).append("{")
          .append(AddonRules.declarations(rule.getString("style"))).append("}");
    }
    return css.toString();
  }

  void apply(WebView view,String url) {
    if(m.priv || m.quick || view==null || !m.web(url) || !view.getSettings().getJavaScriptEnabled()) return;
    load();
    String host=m.domainOf(url);
    StringBuilder css=new StringBuilder();
    for(JSONObject row:installed.values()) try {
      JSONObject pack=row.getJSONObject("pack");
      if(row.optBoolean("enabled") && AddonRules.matches(host,pack.getString("host")))
        css.append(validate(pack));
    } catch(Exception ignored) {}
    if(css.length()==0 && !styled.contains(view)) return;
    if(css.length()==0) styled.remove(view); else styled.add(view);
    view.evaluateJavascript("(function(){if(location.hostname.toLowerCase()!=="+JSONObject.quote(host)+
        "||!/^https?:$/.test(location.protocol))return;let old=document.getElementById('"+styleId+
        "');if(old)old.remove();let css="+JSONObject.quote(css.toString())+
        ";if(css){let node=document.createElement('style');node.id='"+styleId+
        "';node.textContent=css;(document.head||document.documentElement).appendChild(node)}})()",null);
  }

  private void save() {
    m.store(KEY,new JSONArray(installed.values()));
    for(Main.Tab tab:m.tabs) if(tab.w!=null) apply(tab.w,tab.w.getUrl());
  }
  private void install(String id,JSONObject pack) {
    if(installed.size()>=LIMIT && !installed.containsKey(id)) { m.toast("Remove an extension first"); return; }
    try {
      validate(pack);
      for(Map.Entry<String,JSONObject> entry:installed.entrySet())
        if(!entry.getKey().equals(id) && entry.getValue().getJSONObject("pack").getString("name")
            .equalsIgnoreCase(pack.getString("name"))) {
          m.toast("That name is already installed"); return;
        }
      if(id.startsWith("theme-")) disableOtherThemes(id);
      installed.put(id,new JSONObject().put("id",id).put("enabled",true).put("pack",pack));
      save();
      m.toast(pack.getString("name")+" installed");
      if(id.startsWith("user-") || id.startsWith("theme-")) section=1;
      open();
    } catch(Exception e) { m.toast("Check the extension file"); }
  }

  void online() { section=2;open(); }
  void open() {
    if(m.priv || m.quick) return;
    load();
    LinearLayout head=m.box(false), title=m.box(true), body=m.box(false);
    m.grow(title,m.text("Extensions",25,true));
    m.btn(title,"add","Add custom extension",this::add);
    head.addView(title);
    LinearLayout tabs=m.box(true);
    tabs.setBackground(m.pill(m.card,26)); m.pad(tabs,4,4);
    for(int i:new int[]{0,2,1}) {
      int index=i;
      TextView label=m.text(i==0?"Shop":i==2?"Online":"Installed · "+(installed.size()+filters.count()+mozilla.count()),14,true);
      label.setSingleLine();
      label.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
      label.setMinimumHeight(m.dp(42));
      label.setGravity(Gravity.CENTER); m.pad(label,4,10);
      if(i==section) { label.setBackground(m.pill(m.accent,24)); label.setTextColor(m.on); }
      label.setSelected(i==section);
      m.tap(label,() -> { section=index; open(); });
      m.grow(tabs,label);
    }
    head.addView(tabs);
    m.gap(body,6);
    if(section==0) {
      LinearLayout banner=m.box(true);
      banner.setBackground(m.pill(m.selected,24)); m.pad(banner,14,15);
      m.put(banner,m.glyph("extension",m.fg,29),32,32);
      m.gap(banner,12);
      LinearLayout words=m.box(false);
      words.addView(m.text("Made for Flux",18,true));
      words.addView(m.text("Free · Installs offline · This profile",13,false));
      m.grow(banner,words);
      body.addView(banner); m.gap(body,10);
      if(mozilla.supported()) m.item(body,"shield","Firefox add-ons","uBlock Origin, AdGuard, Dark Reader and more",this::online);
      for(String id:catalog.keySet()) addRow(body,id,catalog.get(id),true);
    } else {
      if(section==2) {
        mozilla.rows(body,true);
        shelf.render(body);
      } else {
      mozilla.rows(body,false);
      if(installed.isEmpty() && filters.count()==0 && mozilla.count()==0) {
        m.gap(body,14);
        body.addView(m.text("No extensions installed",20,true));
        m.item(body,"apps","Browse the shop",null,() -> { section=0;open(); });
      }
      if(!installed.isEmpty() || filters.count()!=0) body.addView(m.text("Standard tabs",18,true));
      filters.rows(body,false);
      for(String id:installed.keySet()) addRow(body,id,installed.get(id).optJSONObject("pack"),false);
      }
    }
    m.gap(body,10);
    m.item(body,"folder","Add custom extension","Create here or import Flux JSON",this::add);
    m.gap(body,8);
    body.addView(m.text("Flux styles and domain lists apply to standard tabs. Styles require JavaScript. They stay off in Incognito and quick pages.",13,false));
    m.popup(body,head);
    visible=m.modal;
  }

  private void addRow(LinearLayout body,String id,JSONObject pack,boolean shop) {
    boolean exists=installed.containsKey(id);
    LinearLayout row=m.box(true);
    row.setBackground(m.pill(m.card,20)); m.pad(row,12,12);
    ImageView icon=m.glyph(icons.getOrDefault(id,"extension"),m.fg,21);
    icon.setBackground(m.pill(m.selected,18)); m.pad(icon,8,8);
    m.put(row,icon,38,38); m.gap(row,10);
    LinearLayout names=m.box(false);
    names.addView(m.text(pack.optString("name"),16,true));
    TextView summary=m.text(shop?descriptions.get(id):scope(pack),13,false);
    summary.setTextColor(m.muted);
    names.addView(summary);
    m.grow(row,names); m.gap(row,6);
    m.tap(row,() -> details(id,pack));
    if(shop) {
      TextView get=m.text(exists?"Manage":"Install",13,true);
      get.setGravity(Gravity.CENTER); m.pad(get,12,11);
      get.setBackground(m.pill(exists?m.selected:m.accent,24));
      get.setTextColor(exists?m.fg:m.on);
      get.setContentDescription(get.getText()+" "+pack.optString("name"));
      m.tap(get,() -> { if(exists) details(id,pack); else install(id,pack); });
      row.addView(get);
    } else {
      Main.MdSwitch toggle=m.new MdSwitch();
      toggle.setChecked(installed.get(id).optBoolean("enabled"));
      toggle.setContentDescription("Enable "+pack.optString("name"));
      toggle.setOnCheckedChangeListener((v,on) -> enable(id,on));
      row.addView(toggle);
    }
    body.addView(row); m.gap(body,4);
  }
  private String scope(JSONObject pack) {
    return pack.optString("host").equals("*")?"All websites":pack.optString("host")+" and subdomains";
  }
  private void disableOtherThemes(String id) throws JSONException {
    for(String other:installed.keySet()) if(other.startsWith("theme-") && !other.equals(id))
      installed.get(other).put("enabled",false);
  }
  private void enable(String id,boolean on) {
    try {
      if(on && id.startsWith("theme-")) disableOtherThemes(id);
      installed.get(id).put("enabled",on);
      save();
      if(on && id.startsWith("theme-")) refresh();
    }
    catch(Exception e) { m.toast("Could not update extension"); }
  }

  private void details(String id,JSONObject pack) {
    LinearLayout p=m.box(false);
    boolean exists=installed.containsKey(id);
    p.addView(m.text(pack.optString("name"),23,true));
    p.addView(m.text(scope(pack),15,false));
    m.gap(p,12);
    if(id.startsWith("theme-")) {
      p.addView(m.text("Base16 reading theme · Tinted Theming",15,true));
      m.action(p,"public","Palette and credits",() -> m.newTab(OnlineData.PALETTES+id.substring(6)));
    }
    else if(descriptions.containsKey(id)) p.addView(m.text(descriptions.get(id),16,false));
    else {
      p.addView(m.text(exists?"Custom style":"Custom style · Review before installing",15,true));
      JSONArray rules=pack.optJSONArray("rules");
      for(int i=0;i<rules.length();i++) {
        JSONObject rule=rules.optJSONObject(i);
        m.gap(p,8);
        p.addView(m.text(rule.optString("selector")+"  { "+rule.optString("style")+" }",14,false));
      }
    }
    m.gap(p,14);
    if(!exists) m.item(p,"add","Install extension",null,() -> install(id,pack));
    else {
      boolean enabled=installed.get(id).optBoolean("enabled");
      m.item(p,"tune",enabled?"Disable":"Enable",null,() -> { enable(id,!enabled); open(); });
      if(id.startsWith("user-") && pack.optJSONArray("rules").length()==1)
        m.item(p,"edit","Edit style",null,() -> editor(id,pack));
      m.item(p,"share","Export Flux JSON",null,() -> {
        export=pack.toString();
        pick(true);
      });
      m.item(p,"delete","Uninstall",null,() -> m.choose("Remove "+pack.optString("name")+"?",
          new String[]{"Uninstall","Keep"},i -> { if(i==0) {installed.remove(id);save();} open(); }));
    }
    m.action(p,"arrow_back","Back to extensions",this::open);
    m.popup(p);
  }

  private void add() {
    LinearLayout p=m.box(false);
    p.addView(m.text("Custom extensions",23,true));
    m.gap(p,12);
    m.item(p,"edit","Create a style","Choose a site, page elements and styles",() -> editor(null,null));
    m.item(p,"folder","Import Flux JSON","Review rules before installing",() -> pick(false));
    m.gap(p,10);
    p.addView(m.text("Custom extensions use Flux page styles. For signed Firefox add-ons, use Online. Local XPI and Chrome packages are unsupported.",14,false));
    m.action(p,"arrow_back","Back to extensions",this::open);
    m.popup(p);
  }

  private EditText field(LinearLayout p,String label,String value,int limit) {
    m.gap(p,8);
    p.addView(m.text(label,14,true)); m.gap(p,4);
    EditText e=m.input(label,value);
    e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
    e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    e.setTextSize(15);
    p.addView(e); return e;
  }

  private void editor(String id,JSONObject pack) {
    LinearLayout p=m.box(false);
    p.addView(m.text(id==null?"Create a style":"Edit style",23,true));
    String active=m.page.equals("web") && m.current!=null?m.domainOf(m.current.url):"";
    JSONObject rule=pack==null?null:pack.optJSONArray("rules").optJSONObject(0);
    EditText name=field(p,"Extension name",pack==null?"My reading style":pack.optString("name"),48);
    EditText host=field(p,"Domain or * for all sites",pack==null?(active.isEmpty()?"*":active):pack.optString("host"),253);
    EditText selector=field(p,"Elements, .classes or #ids",rule==null?"article p, main p":rule.optString("selector"),160);
    EditText styles=field(p,"Style properties",rule==null?"font-size:20px; line-height:1.8":rule.optString("style"),512);
    styles.setSingleLine(false); styles.setMaxLines(5);
    m.gap(p,8);
    p.addView(m.text("Try color:#3366aa, font-family:serif or display:none. Separate properties with semicolons.",14,false));
    m.gap(p,12);
    m.item(p,"check",id==null?"Review extension":"Save and enable",null,() -> {
      try {
        JSONObject item=new JSONObject().put("format",1).put("name",name.getText().toString().trim())
            .put("host",host.getText().toString().trim().toLowerCase(Locale.ROOT))
            .put("rules",new JSONArray().put(new JSONObject().put("selector",selector.getText().toString().trim())
                .put("style",styles.getText().toString().trim())));
        validate(item);
        if(id==null) details("user-"+UUID.randomUUID(),item); else install(id,item);
      } catch(Exception e) { m.toast(e.getMessage()); }
    });
    m.popup(p);
  }

  private void pick(boolean write) {
    Intent i=new Intent(write?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT)
        .addCategory(Intent.CATEGORY_OPENABLE).setType(write?"application/json":"*/*");
    if(write) i.putExtra(Intent.EXTRA_TITLE,"Flux-extension.json");
    try { m.startActivityForResult(i,write?124:123); }
    catch(Exception e) { m.toast("No file picker available"); }
  }

  void exportFile(Uri uri) {
    if(m.priv || m.quick || uri==null || !"content".equals(uri.getScheme()) || export==null) return;
    String data=export; export=null;
    m.worker.execute(() -> {
      try(OutputStream out=m.getContentResolver().openOutputStream(uri,"wt")) {
        out.write(data.getBytes(UTF_8));
      } catch(Exception e) { m.runOnUiThread(() -> m.toast("Could not export extension")); return; }
      m.runOnUiThread(() -> m.toast("Extension exported"));
    });
  }

  void importFile(Uri uri) {
    if(m.priv || m.quick || uri==null || !"content".equals(uri.getScheme())) return;
    load();
    m.worker.execute(() -> {
      try(InputStream in=m.getContentResolver().openInputStream(uri)) {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        byte[] block=new byte[4096];
        for(int n;(n=in.read(block))!=-1;) {
          if(bytes.size()+n>32768) throw new IOException();
          bytes.write(block,0,n);
        }
        JSONTokener parser=new JSONTokener(bytes.toString("UTF-8"));
        JSONObject pack=new JSONObject(parser);
        if(parser.nextClean()!=0) throw new IOException();
        validate(pack);
        m.runOnUiThread(() -> {
          if(m.isFinishing() || m.isDestroyed()) return;
          details("user-"+UUID.randomUUID(),pack);
        });
      } catch(Exception e) {
        m.runOnUiThread(() -> m.toast("Invalid extension. Choose a Flux style JSON file up to 32 KB."));
      }
    });
  }
}
