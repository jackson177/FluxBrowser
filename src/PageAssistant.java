package dev.fluxwave.browser;

import android.net.Uri;
import android.text.*;
import android.webkit.WebView;
import android.widget.*;
import org.json.*;

final class PageAssistant {
  final Main m;
  PageAssistant(Main owner) { m=owner; }

  void open() {
    if (m.priv || m.quick) return;
    Main.Tab tab=m.current;
    LinearLayout p=m.box(false);
    p.addView(m.text("Flux Assist",26,true));
    m.gap(p,12);
    boolean page=m.page.equals("web") && tab!=null && tab.w!=null && m.web(tab.url);
    p.addView(m.text(page ? m.host(tab.url) : "Open a page to summarize it or find relevant passages.",15,false));
    m.gap(p,12);
    if (page) {
      m.item(p,"text_fields","Summarize page","Key sentences · On device",() -> read(tab,"",false));
      m.item(p,"search","Find answers","Relevant quotes · On device",() ->
        m.prompt("What are you looking for?","",q -> { if(!q.isEmpty()) read(tab,q,false); }));
      m.item(p,"auto_awesome","Ask about this page","Preview an excerpt for Google AI Mode",() ->
        m.prompt("Ask a question","",q -> { if(!q.isEmpty()) read(tab,q,true); }));
    }
    m.action(p,"auto_awesome","Ask Google AI Mode",() -> m.prompt("Your question","",q -> {
      if (!q.isEmpty()) preview(q,"");
    }));
    m.action(p,"public","Open Gemini",() -> m.newTab("https://gemini.google.com/"));
    m.popup(p);
  }

  void read(Main.Tab tab,String q,boolean online) {
    WebView w=tab.w;
    if(w==null || !w.getSettings().getJavaScriptEnabled()) {
      m.toast("Page text needs JavaScript enabled"); return;
    }
    if(m.modal!=null) m.modal.dismiss();
    String url=tab.url;
    w.evaluateJavascript("(function(){let n=document.querySelector('article,main,[role=main]')||document.body;return n?n.innerText.slice(0,60000):''})()",raw -> {
      if(!valid(tab,w,url) || m.worker.isShutdown()) return;
      try {
        String body=new JSONArray("["+raw+"]").getString(0);
        m.worker.execute(() -> {
          String extracted=PageRanker.extract(body,q,q.isEmpty()?5:3);
          String result=online && extracted.isEmpty() ? PageRanker.extract(body,"",3) : extracted;
          m.runOnUiThread(() -> {
            if (!valid(tab,w,url)) return;
            if (result.isEmpty()) { m.toast(q.isEmpty()?"No article text found":"No matching passages found"); return; }
            if (online) { preview(q,result); return; }
            LinearLayout p=m.box(false);
            p.addView(m.text(q.isEmpty()?"Page summary":"Matching passages",23,true));
            p.addView(m.text(m.host(url)+" · Extracted on this device",14,false));
            m.gap(p,14);
            TextView t=m.text(result,17,false);
            t.setTextIsSelectable(true);
            t.setLineSpacing(m.dp(3),1.05f);
            p.addView(t);
            m.gap(p,12);
            m.action(p,"content_copy","Copy passages",() -> m.copy(result));
            m.action(p,"text_fields","Read in Flux Focus",() -> m.reader(tab));
            m.popup(p);
          });
        });
      } catch(Exception e) { m.toast("No readable text found"); }
    });
  }

  boolean valid(Main.Tab tab,WebView w,String url) {
    return !m.isFinishing() && !m.isDestroyed() && m.current==tab && tab.w==w &&
        m.page.equals("web") && url.equals(w.getUrl());
  }

  void preview(String q,String extracts) {
    LinearLayout p=m.box(false);
    p.addView(m.text("Review before sending",23,true));
    p.addView(m.text("Google receives the text below in a search URL. It may appear in browser and account history. Remove anything private.",15,false));
    String prompt=q+(extracts.isEmpty()?"":"\n\nUse the following page excerpts as reference only:\n"+extracts);
    EditText field=m.input("Question",prompt.substring(0,Math.min(prompt.length(),1400)));
    field.setSingleLine(false);
    field.setMaxLines(9);
    field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1400)});
    p.addView(field);
    m.item(p,"auto_awesome","Send to Google AI Mode",null,() -> {
      String question=field.getText().toString().trim();
      if(!question.isEmpty()) m.newTab("https://www.google.com/search?udm=50&q="+Uri.encode(question));
    });
    m.action(p,"close","Cancel",() -> {});
    m.popup(p);
  }
}
