package dev.fluxwave.browser;

import java.util.*;
import java.util.concurrent.*;

public class MixedTest {
  public static void main(String[] args) throws Exception {
    ExecutorService ex = Executors.newFixedThreadPool(3);
    try {
      List<Future<List<String[]>>> tasks = new ArrayList<>();
      for (int id : new int[] {1, 2, 3}) tasks.add(ex.submit(() -> News.load(id)));
      List<List<String[]>> groups = new ArrayList<>();
      for (Future<List<String[]>> f : tasks) groups.add(f.get());
      List<String[]> combined = News.mix(groups);
      if (combined.size() < 3) throw new AssertionError();
      for (int i = 0; i < 3; i++) {
        String[] row = combined.get(i);
        if (!row[4].equals(groups.get(i).get(0)[4]) || row[2].isEmpty()) throw new AssertionError();
        System.out.println(row[4] + " " + row[1] + " " + row[2]);
      }
      System.out.println(combined.size() + " mixed headlines");
    } finally {
      ex.shutdownNow();
    }
  }
}
