package dev.fluxwave.browser;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.regex.*;
import javax.net.ssl.HttpsURLConnection;

final class OnlineData {
  static final String INDEX="https://api.github.com/repos/tinted-theming/schemes/contents/base16?ref=spec-0.11";
  static final String PALETTES="https://raw.githubusercontent.com/tinted-theming/schemes/spec-0.11/base16/";
  static final String FILTERS="https://raw.githubusercontent.com/hagezi/dns-blocklists/main/wildcard/";
  private static final Pattern FILE=Pattern.compile("[a-z0-9_-]{1,64}\\.ya?ml");
  private static final Pattern NUMERIC=Pattern.compile("[0-9.]+");
  private static final Pattern COLOR=Pattern.compile("(?m)^\\s*base(00|05|0[Dd]):[ \\t]*[\"']?#?([a-fA-F0-9]{6})[\"']?[ \\t]*(?:#.*)?\\r?$");

  static URL endpoint(String link) throws Exception {
    URI u=new URI(link);
    if(link.length()>3072 || !"https".equalsIgnoreCase(u.getScheme()) || u.getHost()==null
        || u.getRawUserInfo()!=null || u.getFragment()!=null || (u.getPort()!=-1 && u.getPort()!=443))
      throw new IOException("Use a direct HTTPS link");
    return u.toURL();
  }

  static String fetch(String link,int max) throws Exception {
    HttpsURLConnection c=(HttpsURLConnection)endpoint(link).openConnection();
    c.setConnectTimeout(9000);
    c.setReadTimeout(15000);
    c.setInstanceFollowRedirects(false);
    c.setRequestProperty("User-Agent","FluxBrowser/2.2.2");
    c.setRequestProperty("Accept-Encoding","identity");
    try {
      if(c.getResponseCode()!=200 || c.getContentLengthLong()>max) throw new IOException();
      try(InputStream in=c.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream()) {
        byte[] block=new byte[16384];
        for(int n;(n=in.read(block))!=-1;) {
          if(n+out.size()>max) throw new IOException();
          out.write(block,0,n);
        }
        return out.toString("UTF-8");
      }
    } finally { c.disconnect(); }
  }

  static boolean filename(String name) { return FILE.matcher(name).matches(); }

  static String[] colors(String data) throws IOException {
    String[] result=new String[3];
    Matcher matcher=COLOR.matcher(data);
    while(matcher.find()) {
      String k=matcher.group(1);
      result[k.equals("00")?0:k.equals("05")?1:2]="#"+matcher.group(2);
    }
    for(String hex:result) if(hex==null) throw new IOException("Incomplete palette");
    return result;
  }

  static Set<String> domains(String data) throws IOException {
    Set<String> set=new HashSet<>();
    BufferedReader reader=new BufferedReader(new StringReader(data));
    for(String l;(l=reader.readLine())!=null;) {
      l=l.trim().toLowerCase(Locale.ROOT);
      if(l.isEmpty() || l.startsWith("#") || l.startsWith("!")) continue;
      if(l.contains(".") && AddonRules.host(l) && !NUMERIC.matcher(l).matches()) set.add(l);
      if(set.size()>125000) throw new IOException("List too large");
    }
    if(set.size()<20) throw new IOException("No domain rules");
    return Collections.unmodifiableSet(set);
  }
}
