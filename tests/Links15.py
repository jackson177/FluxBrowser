"""JDK test of AppLinks with a simulated Android intent resolver. No device required."""
from pathlib import Path
import tempfile,subprocess
base=Path(__file__).resolve().parents[1]
src=(base/'src/AppLinks.java').read_text()
code=src[:src.index('import android')]+src[src.index('/** Only'):].replace('android.content.ActivityNotFoundException','ActivityNotFoundException')+'''
class Uri {
 java.net.URI u;
 Uri(String raw){u=java.net.URI.create(raw);}
 static Uri parse(String raw){return new Uri(raw);}
 String getHost(){return u.getHost();}
 String getUserInfo(){return u.getUserInfo();}
 String getPath(){return u.getPath();}
 String getScheme(){return u.getScheme();}
 String getQueryParameter(String name){
   if(u.getRawQuery()!=null)for(String part:u.getRawQuery().split("&"))if(part.startsWith(name+"="))
     return java.net.URLDecoder.decode(part.substring(name.length()+1),java.nio.charset.StandardCharsets.UTF_8);
   return null;
 }
 public String toString(){return u.toString();}
}
class Build{static class VERSION{static int SDK_INT=36;}}
class ActivityNotFoundException extends RuntimeException{}
class Intent{
 static final int FLAG_ACTIVITY_NEW_TASK=1,FLAG_ACTIVITY_REQUIRE_NON_BROWSER=2;
 static final String ACTION_VIEW="view",CATEGORY_BROWSABLE="browse";
 int flags;Uri data;String pkg;boolean browsable;
 Intent(String act,Uri data){assert act.equals(ACTION_VIEW);this.data=data;}
 Intent addCategory(String cat){browsable=cat.equals(CATEGORY_BROWSABLE);return this;}
 Intent addFlags(int n){flags|=n;return this;}
 Intent setPackage(String p){pkg=p;return this;}
}
class ResolveInfo{
 ResolveInfo activityInfo=this,filter=this;
 String packageName="app";int hosts=1;
 int countDataAuthorities(){return hosts;}
}
class PackageManager{
 static final int MATCH_DEFAULT_ONLY=1,GET_RESOLVED_FILTER=2;
 ResolveInfo answer=new ResolveInfo();
 ResolveInfo resolveActivity(Intent i,int flags){return answer;}
}
class Activity{
 PackageManager pm=new PackageManager(); Intent sent;boolean missing;
 String getPackageName(){return "flux";}
 PackageManager getPackageManager(){return pm;}
 void startActivity(Intent i){assert i.browsable;if(missing)throw new ActivityNotFoundException(); sent=i;}
}
class LinksTest{
 public static void main(String[] args){
  Activity a=new Activity();
  for(int i=0;i<32;i++)assert AppLinks.eligible((i&1)!=0,(i&2)==0,(i&4)!=0,(i&8)!=0,(i&16)==0?"POST":"GET")== (i==31);
  String yt="https://youtu.be/example?t=11";
  for(String url:new String[]{yt,"https://www.youtube.com/watch?v=example","https://www.reddit.com/r/Android/","https://t.me/channel","https://facebook.com/example","https://www.instagram.com/example/","https://app.example/path"}){
   assert AppLinks.launch(a,url);assert a.sent.data.toString().equals(url);assert a.sent.flags==3;
  }
  assert AppLinks.launch(a,"https://www.google.com/url?q=https%3A%2F%2Fyoutu.be%2Fexample%3Ft%3D11");
  assert a.sent.data.toString().equals(yt);
  for(String url:new String[]{"https://gemini.google.com/app","https://www.google.com/search?udm=50","file:///test","https://foo@host.com","javascript:void(0)"})assert !AppLinks.launch(a,url);
  assert AppLinks.nativeLink(a,Uri.parse("tg://resolve?domain=example"));
  assert !AppLinks.nativeLink(a,Uri.parse("file:///test"));
  a.missing=true;assert !AppLinks.launch(a,yt);
  a.missing=false;Build.VERSION.SDK_INT=29;assert AppLinks.launch(a,yt);
  assert a.sent.pkg.equals("app");a.pm.answer.packageName="flux";assert !AppLinks.launch(a,yt);
  a.pm.answer.packageName="browser";a.pm.answer.hosts=0;assert !AppLinks.launch(a,yt);
  System.out.println("PASS: link routing, browser fallback, incognito, direct taps and custom schemes");
 }
}
'''
with tempfile.TemporaryDirectory() as d:
 f=Path(d)/'LinksTest.java'; f.write_text(code)
 subprocess.run(['java','-m','jdk.compiler/com.sun.tools.javac.Main','-d',d,str(base/'src/WebDestination.java'),str(f)],check=True)
 subprocess.run(['java','-ea','-cp',d,'dev.fluxwave.browser.LinksTest'],check=True)
s=(base/'src/Main.java').read_text()
nav=s.split('void navigationColors() {')[1].split('final Map<Integer,')[0]
assert nav.count('centerPill =')==1 and 'centerPill = accent;' in nav
assert nav.count('centerIcon =')==1 and 'centerIcon = on;' in nav
home=s.split('void discoverBlock(LinearLayout p)')[1].split('void toggle(')[0]
order=['p.addView(stories.latest)','p.addView(h)','topicBar(p, stories)','p.addView(stories)']
assert sorted(order,key=home.index)==order
assert 'flag("pinContainer", false)' in s and 'setting(p, "Background container", "pinContainer", false)' in s
print('PASS: center color bindings, container setting and section order')
