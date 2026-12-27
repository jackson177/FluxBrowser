package dev.fluxwave.browser;

/** Pure navigation rules, independent of Android's gesture and screen lifecycles. */
final class Navigation {
  static String route(String page, int section, boolean editing) {
    if ("appearance".equals(page)) return "appearance:" + section;
    if ("home".equals(page) && editing) return "editHome";
    return page;
  }

  static boolean remembersScroll(String route) {
    return route.startsWith("appearance:") || "settings".equals(route) || "extras".equals(route);
  }

  static boolean restoresPosition(String route) {
    return "menu".equals(route) || remembersScroll(route) || "saved".equals(route) || "reading".equals(route)
        || "history".equals(route) || "updates".equals(route) || "watch".equals(route)
        || "tabs".equals(route) || "home".equals(route) || "editHome".equals(route);
  }

  static String parent(String route, String browser, String appearanceParent, String extrasParent,
      String newsParent, String teamParent, String settingsParent) {
    if (route.startsWith("appearance:"))
      return "appearance:0".equals(route) ? appearanceParent : "appearance:0";
    switch (route) {
      case "editHome": case "web": return "home";
      case "newsTeam": return newsParent;
      case "teams": return teamParent;
      case "updates": return "settings";
      case "extras": return extrasParent;
      case "settings": return settingsParent;
      default: return browser;
    }
  }

  static boolean freshVisit(String page, boolean atHome, boolean quick) {
    return !quick && ("home".equals(page) || atHome);
  }
}
