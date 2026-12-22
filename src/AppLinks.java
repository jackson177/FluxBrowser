package dev.fluxwave.browser;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;

/** Only a user-initiated link may leave this browser. Never forward an arbitrary Intent. */
final class AppLinks {
  static boolean eligible(
      boolean enabled, boolean incognito, boolean top, boolean tapped, String method) {
    return enabled && !incognito && top && tapped && "GET".equals(method);
  }

  static boolean http(Uri uri) {
    return ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
        && uri.getHost() != null
        && !uri.getHost().isEmpty()
        && uri.getUserInfo() == null;
  }

  static Uri target(Uri original) {
    if (!http(original)) return null;
    String host = original.getHost();
    if (("www.google.com".equalsIgnoreCase(host) || "google.com".equalsIgnoreCase(host))
        && "/url".equals(original.getPath())) {
      String nested = original.getQueryParameter("url");
      if (nested == null) nested = original.getQueryParameter("q");
      if (nested != null && http(Uri.parse(nested))) return Uri.parse(nested);
    }
    return original;
  }

  // Never pass on packages, extras, components or flags supplied by a page.
  static boolean nativeLink(Activity owner, Uri uri) {
    String scheme = uri.getScheme();
    if (!java.util.Arrays.asList(
            "tg", "instagram", "reddit", "fb", "vnd.youtube", "youtube", "whatsapp")
        .contains(scheme)) return false;
    try {
      owner.startActivity(
          new Intent(Intent.ACTION_VIEW, uri)
              .addCategory(Intent.CATEGORY_BROWSABLE)
              .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      return true;
    } catch (android.content.ActivityNotFoundException
        | SecurityException
        | IllegalArgumentException unavailable) {
      return false;
    }
  }

  static boolean launch(Activity owner, String url) {
    try {
      Uri uri = target(Uri.parse(url));
      if (uri == null || WebDestination.identify(uri.toString()) != WebDestination.NONE)
        return false;
      Intent view =
          new Intent(Intent.ACTION_VIEW, uri)
              .addCategory(Intent.CATEGORY_BROWSABLE)
              .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      if (Build.VERSION.SDK_INT >= 30) {
        view.addFlags(Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER);
      } else {
        ResolveInfo info =
            owner
                .getPackageManager()
                .resolveActivity(
                    view, PackageManager.MATCH_DEFAULT_ONLY | PackageManager.GET_RESOLVED_FILTER);
        if (info == null
            || info.activityInfo == null
            || info.filter == null
            || info.filter.countDataAuthorities() == 0
            || owner.getPackageName().equals(info.activityInfo.packageName)) return false;
        view.setPackage(info.activityInfo.packageName);
      }
      owner.startActivity(view);
      return true;
    } catch (android.content.ActivityNotFoundException
        | SecurityException
        | IllegalArgumentException unavailable) {
      return false;
    }
  }
}
