package dev.fluxwave.browser;

import java.nio.file.*;
import java.util.*;
import java.io.IOException;
import java.util.regex.*;

public final class OnlineDataTest {
  private static void check(boolean value) { if(!value) throw new AssertionError(); }

  public static void main(String[] args) throws Exception {
    for(String url:new String[]{"http://example.org/a","https://user@example.org/",
        "https://example.org:8080/x","https://example.org/x#part","file:///tmp/x","data:,a"}) {
      try { OnlineData.endpoint(url); throw new AssertionError(url); }
      catch(IOException expected) {}
    }
    check(OnlineData.endpoint("https://example.org/extension.json?v=1").getHost().equals("example.org"));
    check(OnlineData.filename("gruvbox-dark-medium.yaml"));
    check(!OnlineData.filename("../nord.yaml") && !OnlineData.filename("x.js") && !OnlineData.filename("nord.yaml?x"));
    try { OnlineData.colors("base00: red"); throw new AssertionError(); }
    catch(IOException expected) {}
    try { OnlineData.domains("invalid\n# ignored\n127.0.0.1\n"); throw new AssertionError(); }
    catch(IOException expected) {}
    String palette=args.length>0?Files.readString(Path.of(args[0])):
        "  base00: \"#2E3440\"\n  base05: \"#E5E9F0\"\n  base0D: \"#81A1C1\"";
    String[] colors=OnlineData.colors(palette);
    check(Arrays.equals(colors,new String[]{"#2E3440","#E5E9F0","#81A1C1"}));
    AddonRules.selector("body,article,main,article p,main p,pre,code");
    AddonRules.selector("a,article a,main a");
    AddonRules.declarations("background-color:"+colors[0]+";color:"+colors[1]);
    AddonRules.declarations("color:"+colors[2]);
    StringBuilder demo=new StringBuilder("bad host\n127.0.0.1\nexample.com/*\n");
    for(int i=0;i<25;i++) demo.append("Demo"+i+".TEST\n");
    Set<String> parsed=OnlineData.domains(demo.toString());
    check(parsed.size()==25 && parsed.contains("demo0.test"));
    for(int i=1;i<args.length;i++) {
      String data=Files.readString(Path.of(args[i]));
      Set<String> list=OnlineData.domains(data);
      Matcher total=Pattern.compile("# Number of entries: (\\d+)").matcher(data);
      check(total.find());
      System.out.println(args[i]+" "+list.size()+" of "+total.group(1));
      check(list.size()>=Integer.parseInt(total.group(1))*0.99);
    }
    System.out.println("Online data checks passed");
  }
}
