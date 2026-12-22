"""Exercise the production navigation methods with a counted stand-in for WebView.loadUrl."""
import tempfile,subprocess,pathlib
base=pathlib.Path(__file__).resolve().parents[1]
s=(base/'src/Main.java').read_text()
def fragment(a,b):
 i=s.index(a)
 return s[i:s.index(b,i)]
code='''package dev.fluxwave.browser;
import java.util.*;
class NavigationTest {
 static class Tab { WebDestination destination = new WebDestination(); String url=""; }
 Tab current=new Tab(); String page="home"; int loads,target;
 int val(String k){return target;}
 void go(String u){loads++;page="web";}
 void arrive(String u){current.url=u;current.destination.arrived();syncWebIndicators();}
''' +fragment('static final String AI_URL','class ProfileRing')+fragment('int webSelection()', 'int selectedIcon,')+fragment('final Map<Integer, java.util.function.Consumer<Boolean>> webIndicators','void dock()')+'''
 boolean ai,gem;
 void test(){
  webIndicators.put(5,v->ai=v);webIndicators.put(14,v->gem=v);
  openWebShortcut(5,AI_URL);
  syncWebIndicators(); assert ai && !gem;
  openWebShortcut(5,AI_URL); assert loads==1;
  arrive("https://www.google.com/search?q=example&udm=50&hl=en");
  openWebShortcut(5,AI_URL); assert loads==1 && ai;
  Tab saved=current;current=new Tab();syncWebIndicators();assert !ai;
  current=saved;syncWebIndicators();assert ai;
  arrive("https://www.google.com/search?q=ordinary");assert !ai;
  arrive("https://www.google.com.evil.example/search?udm=50");assert !ai;
  arrive("https://www.google.com/search?udm=501");assert !ai;
  target=1;openWebShortcut(14,WebDestination.GEMINI_URL);syncWebIndicators();
  assert gem && !ai && loads==2;
  arrive("https://gemini.google.com/app/123");
  openWebShortcut(14,WebDestination.GEMINI_URL);assert loads==2 && gem;
  target=0;syncWebIndicators();assert !gem;
  arrive(AI_URL);assert ai;
  page="tabs";syncWebIndicators();assert !ai;
  System.out.println("PASS: pending and loaded taps, URL changes, active pills, tabs, Gemini targets");
 }
 public static void main(String[] args){new NavigationTest().test();}
}
'''
with tempfile.TemporaryDirectory() as d:
 f=pathlib.Path(d)/'NavigationTest.java';f.write_text(code)
 subprocess.run(['java','-m','jdk.compiler/com.sun.tools.javac.Main','-d',d,str(base/'src/WebDestination.java'),str(f)],check=True)
 subprocess.run(['java','-ea','-cp',d,'dev.fluxwave.browser.NavigationTest'],check=True)
