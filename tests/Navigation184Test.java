package dev.fluxwave.browser;

public final class Navigation184Test {
  static String parent(String current, String browser) {
    return Navigation.parent(current, browser, "settings", "settings", "appearance:6", "settings", browser);
  }
  static void check(boolean value) { if (!value) throw new AssertionError(); }
  public static void main(String[] args) {
    check(Navigation.freshVisit("home", true, false));
    check(!Navigation.freshVisit("web", false, false));
    check(!Navigation.freshVisit("web", false, true));
    check(Navigation.freshVisit("saved", true, false));
    check(!Navigation.freshVisit("saved", false, false));
    for (String base : new String[]{"home", "web"}) {
      check(parent("settings", base).equals(base));
      check(parent("extras", base).equals("settings"));
      check(parent("updates", base).equals("settings"));
      check(parent("teams", base).equals("settings"));
      check(parent("newsTeam", base).equals("appearance:6"));
      check(parent("tabs", base).equals(base));
      check(parent("appearance:0", base).equals("settings"));
      check(parent("web", base).equals("home"));
      for (int i = 1; i <= 7; i++) {
        String route = Navigation.route("appearance", i, false);
        check(!route.equals("appearance:0") && Navigation.remembersScroll(route));
        check(parent(route, base).equals("appearance:0"));
      }
    }
    check(!BackPolicy.handles(false, false, false, false, false, false, true));
    check(BackPolicy.handles(false, false, false, false, false, false, false));
    check(BackPolicy.handles(true, true, false, false, false, false, false));
    check(!BackPolicy.handles(true, false, false, false, false, false, false));
    check(BackPolicy.handles(false, false, true, false, false, false, true));
    System.out.println("PASS: shortcut boundaries, Back destinations, scroll keys and system delegation");
  }
}
