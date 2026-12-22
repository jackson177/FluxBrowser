package dev.fluxwave.browser;

import java.util.*;

/** Pin rows stay flat for search, backup and the pin editor. A group holds row indices. */
final class PinLayout {
  static List<List<Integer>> groups(List<String> names) {
    Map<String,List<Integer>> folders = new LinkedHashMap<>();
    List<List<Integer>> result = new ArrayList<>();
    for (int i = 0; i < names.size(); i++) {
      String name = names.get(i);
      List<Integer> group = name.isEmpty() ? null : folders.get(name);
      if (group == null) {
        group = new ArrayList<>();
        result.add(group);
        if (!name.isEmpty()) folders.put(name, group);
      }
      group.add(i);
    }
    return result;
  }

  static List<Integer> move(List<List<Integer>> groups, int from, int target, boolean after) {
    List<Integer> result = new ArrayList<>();
    for (int i = 0; i < groups.size(); i++) {
      if (i == target && !after) result.addAll(groups.get(from));
      if (i != from) result.addAll(groups.get(i));
      if (i == target && after) result.addAll(groups.get(from));
    }
    return result;
  }
}
