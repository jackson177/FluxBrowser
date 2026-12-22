package dev.fluxwave.browser;

import java.util.*;
import java.util.regex.*;

/** Bounded sentence graph with query-biased ranking for offline reading. */
final class PageRanker {
  static final Pattern WORD=Pattern.compile("[\\p{L}\\p{N}]{3,}");
  static final Set<String> STOP=new HashSet<>(Arrays.asList(
      "and the for from have had was this that would their they with were how when why who what where which are has its not more about into than can but you your will also these those".split(" ")));

  static Set<String> words(String text) {
    Set<String> keys=new HashSet<>();
    Matcher m=WORD.matcher(text.toLowerCase(Locale.ROOT));
    while(m.find() && keys.size()<90) if (!STOP.contains(m.group())) keys.add(m.group());
    return keys;
  }

  static String extract(String body,String query,int limit) {
    List<String> lines=new ArrayList<>();
    List<Set<String>> terms=new ArrayList<>();
    Set<String> seen=new HashSet<>(), q=words(query);
    for(String line:body.split("(?<=[.!?؟。！？])\\s+|\\n+")) {
      line=line.trim().replaceAll("\\s+"," ");
      if (line.length()<16 || !seen.add(line)) continue;
      if (line.length()>750) line=line.substring(0,749)+"…";
      lines.add(line);
      terms.add(words(line));
      if(lines.size()==160) break;
    }
    int n=lines.size();
    double[][] edges=new double[n][n];
    double[] sum=new double[n], score=new double[n], bias=new double[n];
    for(int i=0;i<n;i++) {
      Set<String> a=terms.get(i);
      for(String w:q) if(a.contains(w)) bias[i]++;
      score[i]=1;
      for(int j=0;j<i;j++) {
        Set<String> b=terms.get(j);
        int shared=0;
        for(String w:a) if(b.contains(w)) shared++;
        double edge=shared/Math.sqrt(Math.max(1,a.size()*b.size()));
        edges[i][j]=edges[j][i]=edge;
        sum[i]+=edge; sum[j]+=edge;
      }
    }
    for(int k=0;k<12;k++) {
      double[] next=new double[n];
      for(int i=0;i<n;i++) {
        next[i]=.15;
        for(int j=0;j<n;j++) if(sum[j]>0) next[i]+=.85*score[j]*edges[j][i]/sum[j];
      }
      score=next;
    }
    List<Integer> picks=new ArrayList<>();
    for(int k=0;k<limit;k++) {
      int best=-1;
      double top=-1;
      for(int i=0;i<n;i++) {
        if (picks.contains(i) || (!query.isEmpty() && bias[i]==0)) continue;
        double rank=score[i]+.4/(i+1)+bias[i]*10;
        for(int j:picks) rank*=1-edges[i][j];
        if(rank>top) { best=i; top=rank; }
      }
      if(best<0) break;
      picks.add(best);
    }
    Collections.sort(picks);
    StringBuilder result=new StringBuilder();
    for(int i:picks) result.append("• ").append(lines.get(i)).append("\n\n");
    return result.toString().trim();
  }
}
