package dev.fluxwave.browser;

public final class Polish185Test {
  static void check(boolean yes) { if (!yes) throw new AssertionError(); }
  public static void main(String[] args) {
    for (float d : new float[] {1, 2, 2.75f, 4}) {
      check(Polish.swipe(60*d, 6*d, 0, d));
      check(Polish.swipe(-27*d, 4*d, -800*d, d));
      check(!Polish.swipe(4*d, 0, 1000*d, d));
      check(!Polish.swipe(65*d, 70*d, 700*d, d));
      check(!Polish.swipe(-25*d, 5*d, 900*d, d));
    }
    check(Polish.matches("Automatic Boost memory performance", "  MEMORY  boost "));
    check(!Polish.matches("Search engine", "search tabs"));
    check(Polish.matches("Haptics vibration", "vibr"));
    check(Polish.visibleScroll(220, 410, 130, 600, 80) == 130);
    check(Polish.visibleScroll(10, 100, 300, 600, 80) == 0);
    check(Polish.visibleScroll(910, 1100, 30, 600, 80) == 580);
    for (String s : new String[]{"home","tabs","saved","history","reading","watch","extras","updates","appearance:4"})
      check(Navigation.restoresPosition(s));
    check(!Navigation.restoresPosition("web"));
    check(!Navigation.remembersScroll("tabs"));
    System.out.println("PASS: 1.8.5 swipe direction, density, flick rejection, settings matching, visible tab bounds, scroll scopes");
  }
}
