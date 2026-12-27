package dev.fluxwave.browser;

import java.io.*;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;

/** Accept only the release's pinned archive. Resume a short response using HTTP ranges. */
final class EngineDownload {
  volatile boolean cancelled;
  private volatile HttpsURLConnection active;
  void cancel() {
    cancelled=true;
    HttpsURLConnection c=active;
    if(c!=null) new Thread(c::disconnect,"Flux stop download").start();
  }
  void check() throws InterruptedIOException {
    if(cancelled || Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
  }
  void fetch(EnginePackage plan,File file,EnginePackage.Progress progress) throws IOException {
    int failures=0,requests=0;
    byte[] buf=new byte[65536];
    URL url=new URL(plan.url());
    while(file.length()<plan.sourceSize) {
      check();
      if(++requests>160) throw new IOException("Too many short responses");
      long start=file.length();
      HttpsURLConnection c=(HttpsURLConnection)url.openConnection();
      active=c;
      try {
        c.setConnectTimeout(20000);
        c.setReadTimeout(30000);
        c.setUseCaches(false);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("Accept-Encoding","identity");
        c.setRequestProperty("User-Agent","FluxBrowser/2.2.5");
        if(start!=0) c.setRequestProperty("Range","bytes="+start+"-");
        int code=c.getResponseCode();
        if(code==200) {
          if(c.getContentLengthLong()!=-1 && c.getContentLengthLong()!=plan.sourceSize)
            throw new IOException("Unexpected download size");
          start=0;
        }
        else if(code==206) {
          String range=c.getHeaderField("Content-Range");
          if(range==null || !range.startsWith("bytes "+start+"-") || !range.endsWith("/"+plan.sourceSize))
            throw new IOException("Wrong download range");
        } else throw new IOException("Mozilla returned HTTP "+code);
        if(c.getContentLengthLong()>plan.sourceSize-start) throw new IOException("Unexpected download size");
        try(InputStream in=c.getInputStream(); OutputStream out=new FileOutputStream(file,start!=0)) {
          long count=start;
          for(int n;(n=in.read(buf))!=-1;) {
            check();
            if(count+n>plan.sourceSize) throw new IOException("Oversized engine");
            out.write(buf,0,n);
            count+=n;
            progress.update((int)(80*count/plan.sourceSize));
          }
          if(count==start || (code==200 && count!=plan.sourceSize)) throw new EOFException();
        }
      } catch(IOException ex) {
        check();
        if(++failures>2) throw ex;
      } finally { active=null; c.disconnect(); }
    }
  }
}
