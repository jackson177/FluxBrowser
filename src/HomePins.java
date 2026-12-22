package dev.fluxwave.browser;

import android.content.ClipData;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;

final class HomePins {
  final Main m;
  final JSONArray pins;
  final List<List<Integer>> groups;
  final int fixed;

  HomePins(Main owner, JSONArray rows, int count) {
    m = owner;
    pins = rows;
    fixed = count;
    List<String> names = new ArrayList<>();
    for (int i = 0; i < rows.length(); i++)
      names.add(i < count ? rows.optJSONArray(i).optString(3, "") : "");
    groups = PinLayout.groups(names);
  }
  int first(int i) { return groups.get(i).get(0); }
  boolean folder(int i) { return groups.get(i).size() > 1; }
  String name(int i) { return pins.optJSONArray(first(i)).optString(folder(i) ? 3 : 0); }

  void bind(int i, LinearLayout slot, FrameLayout tile) {
    JSONArray row = pins.optJSONArray(first(i));
    if (folder(i)) {
      tile.addView(m.glyph("folder", m.accent, 32), new FrameLayout.LayoutParams(m.dp(34), m.dp(34), Gravity.CENTER));
      TextView count = m.text("" + groups.get(i).size(), 11, true);
      count.setBackground(m.pill(m.accent, 12));
      count.setTextColor(m.on);
      count.setGravity(Gravity.CENTER);
      tile.addView(count, new FrameLayout.LayoutParams(m.dp(20), m.dp(18), Gravity.END | Gravity.BOTTOM));
      m.tap(slot, () -> open(i));
    } else {
      String url = row.optString(1);
      m.shortcut(tile, name(i), url);
      m.tap(slot, () -> m.openLink(url));
    }
    if (!"home".equals(m.page)) { slot.setOnClickListener(null); return; }
    if (!m.editing || first(i) >= fixed) {
      slot.setOnLongClickListener(v -> {
        if (folder(i)) open(i);
        else if (first(i) < fixed) m.pinOptions(first(i));
        else m.frequentOptions(row);
        return true;
      });
      return;
    }
    slot.setOnLongClickListener(v -> v.startDragAndDrop(ClipData.newPlainText("shortcut", ""),
        new View.DragShadowBuilder(v), new Drag(i), 0));
    slot.setOnDragListener((v, event) -> {
      if (!(event.getLocalState() instanceof Drag)) return false;
      Drag d = (Drag) event.getLocalState();
      if (d.owner != this || d.from == i) return false;
      switch (event.getAction()) {
        case DragEvent.ACTION_DRAG_ENTERED: v.setBackground(m.pill(m.selected, 20)); break;
        case DragEvent.ACTION_DROP: v.post(() -> drop(d.from, i)); break;
        case DragEvent.ACTION_DRAG_EXITED:
        case DragEvent.ACTION_DRAG_ENDED: v.setBackground(null); break;
      }
      return true;
    });
  }
  final class Drag {
    final HomePins owner = HomePins.this;
    final int from;
    Drag(int index) { from = index; }
  }
  void drop(int from, int to) {
    if (!m.editing || !"home".equals(m.page)) return;
    String group = folder(to) ? "Add to “" + name(to) + "”" : "Create folder";
    m.choose(name(from) + " → " + name(to), new String[]{"Move before", "Move after", group}, action -> {
      if (action < 2) {
        JSONArray reordered = new JSONArray();
        for (int index : PinLayout.move(groups, from, to, action == 1))
          if (index < fixed) reordered.put(pins.opt(index));
        m.store("pins", reordered);
        m.show("home");
      } else if (folder(to)) assign(groups.get(from), name(to));
      else {
        List<Integer> members = new ArrayList<>(groups.get(to));
        members.addAll(groups.get(from));
        rename(members, folder(from) ? name(from) : "");
      }
    });
  }
  void rename(List<Integer> members, String old) {
    m.prompt("Folder name", old, value -> {
      if (value.isEmpty() || value.length() > 32) { m.toast("Use 1–32 characters"); return; }
      for (int i = 0; i < fixed; i++)
        if (!members.contains(i) && value.equalsIgnoreCase(pins.optJSONArray(i).optString(3))) {
          m.toast("That folder name is already taken"); return;
        }
      assign(members, value);
    });
  }
  void assign(List<Integer> members, String value) {
    JSONArray updated = new JSONArray();
    for (int i = 0; i < fixed; i++) {
      JSONArray row = pins.optJSONArray(i);
      if (members.contains(i)) {
        row = new JSONArray().put(row.optString(0)).put(row.optString(1)).put(row.optLong(2));
        if (!value.isEmpty()) row.put(value);
      }
      updated.put(row);
    }
    m.store("pins", updated);
    m.show("home");
  }
  void open(int i) {
    LinearLayout body = m.box(false);
    body.addView(m.text(name(i), 22, true));
    List<Integer> members = groups.get(i);
    for (int index : members) {
      JSONArray row = pins.optJSONArray(index);
      String label = row.optString(0), url = row.optString(1);
      LinearLayout line = m.box(true);
      FrameLayout icon = new FrameLayout(m);
      m.shortcut(icon, label, url);
      m.put(line, icon, 44, 44);
      m.gap(line, 10);
      m.grow(line, m.line(label, 16));
      m.tap(line, () -> { m.modal.dismiss(); m.openLink(url); });
      m.btn(line, "more_vert", "Options for " + label, () -> m.choose(label,
          new String[]{"Move out of folder", "Shortcut options"}, k -> {
            if (k == 0) assign(Collections.singletonList(index), ""); else m.pinOptions(index);
          }));
      body.addView(line);
    }
    m.action(body, "edit", "Rename folder", () -> rename(members, name(i)));
    m.action(body, "grid_view", "Ungroup shortcuts", () -> assign(members, ""));
    m.popup(body);
  }
}
