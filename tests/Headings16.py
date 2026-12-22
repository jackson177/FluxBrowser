"""Exercise the home row builders with a recording layout in place of Android views."""
from pathlib import Path
import tempfile,subprocess
s=(Path(__file__).resolve().parents[1]/'src/Main.java').read_text()
def part(a,b):
 start=s.index(a)
 return s[start:s.index(b,start)]
code="""import java.util.*;
class Main {
 static class LinearLayout extends ArrayList<Object>{
  String tag="";
  static final int VERTICAL=1;
  LinearLayout(){}
  LinearLayout(Main owner){}
  void setOrientation(int i){}
  void addView(Object child){add(child);}
  void removeAllViews(){clear();}
  void setTag(String s){tag=s;}
  void setBackground(Object v){}
  public String toString(){return tag+super.toString();}
 }
 static class Rail extends LinearLayout { Rail(int n,boolean b){} }
 static class Editor {
  Map<String,Boolean> values; Editor(Map<String,Boolean> values){this.values=values;}
  Editor putBoolean(String k,boolean v){values.put(k,v);return this;} void apply(){}
 }
 static class Prefs extends HashMap<String,Boolean>{Editor edit(){return new Editor(this);}}
 Prefs prefs=new Prefs();
 int nav=0,fg=1,on=2,accent=3;
 static class Gravity {static final int CENTER=1;}
 static class TextView {
  String value; TextView(String value){this.value=value;}
  void setGravity(int v){} void setTextColor(int v){} void setBackground(Object v){}
  public String toString(){return value;}
 }
 static class Side{}
 boolean flag(String k,boolean d){return prefs.getOrDefault(k,d);}
 Object pill(int c,int r){return c;} void pad(Object v,int x,int y){}
 void tap(TextView v,Runnable r){} void show(String s){} Side primaryClub(){return new Side();}
 void watch(LinearLayout v,Side s,int kind){v.add("matches");}
 void renderPins(LinearLayout v){v.add("icons");}
 void editPins(){} void pulse(){}
 void gap(LinearLayout v,int i){v.add(i);}
 void btn(LinearLayout v,String icon,String title,Runnable action){v.add(icon);}
 TextView text(String t,int size,boolean bold){return new TextView(t);}
 LinearLayout box(boolean row){return new LinearLayout();}
 void grow(LinearLayout v,String t){v.add(t);}
 void grow(LinearLayout v,LinearLayout t){v.add(t);}
 void grow(LinearLayout v,TextView t){v.add(t);}
"""+part('void pinBlock(', 'void discoverBlock(')+part('void briefing(', '    for (int i = 0; i < Math.min(6, list.size());')+part('    p.addView(rail);\n    gap(p, showHeading', '  void pulse()')+"""
 void test(){
  List<String[]> news=Arrays.asList(new String[1],new String[1],new String[1]);
  for(int mode=-1;mode<4;mode++){
   boolean pins=(mode&1)!=0,head=(mode&2)!=0;
   if(mode>=0){prefs.put("pinHeading",pins);prefs.put("latestHeading",head);}
   LinearLayout a=box(false);pinBlock(a);
   DiscoverStories b=new DiscoverStories();b.updateLatest(news);b.updateLatest(news);
   assert a.size()==(pins?3:2)&&a.toString().contains("pinGrid[icons]");
   assert a.toString().contains("[Pinned, edit]")==pins;
   assert b.latest.size()==(head?3:2)&&b.latest.toString().contains("headlines[]");
   assert b.latest.toString().contains("[Latest headlines, auto_awesome]")==head;
   LinearLayout other=box(false);briefing(other,news,"Your picks");
   assert other.toString().contains("Your picks");
  }
  prefs.put("matchBesidePins",true);prefs.put("pinMatchPane",true);
  LinearLayout matchPane=box(false);pinBlock(matchPane);
  assert matchPane.toString().contains("Pinned") && matchPane.toString().contains("Matches");
  assert matchPane.toString().contains("matches") && !matchPane.toString().contains("pinGrid[icons]");
  System.out.println("PASS: defaults, four combinations, refresh, Pinned/Matches selector, rails and unrelated Pulse headings");
 }
 public static void main(String[] args){new Main().test();}
}
"""
with tempfile.TemporaryDirectory() as d:
 f=Path(d)/'Main.java';f.write_text(code)
 subprocess.run(['java','-ea',str(f)],check=True)
