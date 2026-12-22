package dev.fluxwave.browser;

import java.util.*;
import java.util.regex.Pattern;

/** Declarative page styles. A file cannot introduce scripts, external resources or arbitrary CSS. */
final class AddonRules {
  private static final Pattern HOST=Pattern.compile("(?i)[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)*");
  private static final Pattern SELECTOR=Pattern.compile("(?:\\*|[a-zA-Z][a-zA-Z0-9-]*)?(?:[.#][a-zA-Z_][a-zA-Z0-9_-]*)*");
  static boolean host(String h) {
    return h.length()<=253 && HOST.matcher(h).matches();
  }
  static boolean matches(String host,String scope) {
    return host!=null && !host.isEmpty() && ("*".equals(scope) || host.equals(scope) || host.endsWith("."+scope));
  }

  static String selector(String input) {
    if(input.length()>160) throw new IllegalArgumentException("Selector is too long");
    String[] groups=input.trim().split(",",-1);
    for(String part:groups) {
      if(part.trim().isEmpty()) throw new IllegalArgumentException("Missing CSS selector");
      for(String word:part.trim().split("\\s+"))
        if(!SELECTOR.matcher(word).matches())
          throw new IllegalArgumentException("Use element names, .classes and #ids");
    }
    return input.trim();
  }

  static String declarations(String styles) {
    if(styles.length()>512 || styles.trim().isEmpty()) throw new IllegalArgumentException("Check style length");
    StringBuilder css=new StringBuilder();
    for(String pair:styles.toLowerCase(Locale.ROOT).split(";")) {
      if(pair.trim().isEmpty()) continue;
      String[] kv=pair.split(":",-1);
      if(kv.length!=2) throw new IllegalArgumentException("Use property and value pairs");
      String key=kv[0].trim(), value=kv[1].trim();
      String rule;
      switch(key) {
        case "color": case "background-color": rule="#(?:[0-9a-f]{3}|[0-9a-f]{6})"; break;
        case "font-size": rule="(?:1[0-9]|2[0-9]|3[0-6])px"; break;
        case "font-family": rule="serif|sans-serif|monospace|system-ui"; break;
        case "font-weight": rule="[3-9]00|normal|bold"; break;
        case "line-height": rule="1(?:\\.[0-9])?|2(?:\\.[0-5])?"; break;
        case "display": case "animation": case "transition": rule="none"; break;
        case "filter": rule="grayscale\\(1\\)|sepia\\(0\\.[1-9]\\)"; break;
        case "text-decoration": rule="underline|none"; break;
        case "scroll-behavior": rule="auto|smooth"; break;
        case "overflow-wrap": rule="anywhere|normal"; break;
        case "text-align": rule="start|center|end|justify"; break;
        default: throw new IllegalArgumentException("Unsupported property "+key);
      }
      if(!value.matches(rule)) throw new IllegalArgumentException("Unsupported value for "+key);
      css.append(key).append(':').append(value).append("!important;");
    }
    if(css.length()==0) throw new IllegalArgumentException("Missing styles");
    return css.toString();
  }
}
