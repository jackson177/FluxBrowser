package dev.fluxwave.browser;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;

public class Widget extends AppWidgetProvider {
  public void onUpdate(Context c, AppWidgetManager mgr, int[] ids) {
    for (int id : ids) {
      RemoteViews views = new RemoteViews(c.getPackageName(), R.layout.widget);
      int i = 0;
      for (int key : new int[] {R.id.search, R.id.qr, R.id.ai}) {
        Intent intent =
            new Intent(c, Main.class)
                .setAction("flux.widget." + i)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        views.setOnClickPendingIntent(
            key,
            PendingIntent.getActivity(
                c, i++, intent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
      }
      mgr.updateAppWidget(id, views);
    }
  }
}
