package dev.fluxwave.browser;

import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Iterator;
import org.json.*;

// Read public ESPN schedule data as JSON only. Never execute scripts from a sports page.
final class Football {
  static final String WEB = "https://www.espn.com/soccer/";

  static String page(String path) throws Exception {
    return new String(News.fetch(WEB + path, 5000000, false, 5000, 7500), "UTF-8");
  }

  static Object embedded(String html, String field, String starts) throws Exception {
    String key = "\"" + field + "\":";
    int pos = 0;
    while ((pos = html.indexOf(key, pos)) >= 0) {
      pos += key.length();
      while (pos < html.length() && Character.isWhitespace(html.charAt(pos))) pos++;
      if (!html.startsWith(starts, pos)) continue;
      return new JSONTokener(html.substring(pos)).nextValue();
    }
    throw new IOException("No " + field);
  }

  static void schedule(JSONArray into, String html, String league, String teamId) throws Exception {
    Object events = embedded(html, "events", "");
    if (events instanceof JSONArray) append(into, (JSONArray) events, league, teamId);
    else if (events instanceof JSONObject) {
      JSONObject days = (JSONObject) events;
      for (Iterator<String> it = days.keys(); it.hasNext();) {
        String day = it.next();
        if (day.matches("[0-9]{8}")) append(into, days.optJSONArray(day), league, teamId);
      }
    }
  }

  private static void append(JSONArray into, JSONArray events, String league, String teamId) {
    if (events == null) return;
    for (int i = 0; i < events.length(); i++) {
      try {
        JSONObject e = events.getJSONObject(i);
        JSONArray sides = e.getJSONArray("competitors");
        JSONObject home = sides.getJSONObject(0), away = sides.getJSONObject(1);
        if (!home.optBoolean("isHome", true)) {
          JSONObject swap = home; home = away; away = swap;
        }
        if (!teamId.isEmpty() && !teamId.equals(home.getString("id"))
            && !teamId.equals(away.getString("id"))) continue;
        String id = e.getString("id");
        if (!id.matches("[0-9]+")) continue;
        JSONObject status = e.getJSONObject("status");
        String state = status.getString("state");
        if (!state.matches("pre|in|post")) continue;
        String detail = status.optString("detail", "");
        if ("pre".equals(state) && detail.matches("(?i).*(postponed|cancelled|canceled|suspended).*")) continue;
        String score = e.optString("score", "").trim();
        String[] goals = score.matches("[0-9]+ *[-–] *[0-9]+") ? score.split(" *[-–] *") : null;
        JSONArray teams = new JSONArray();
        for (int j = 0; j < 2; j++) {
          JSONObject side = j == 0 ? home : away;
          String name = side.getString("displayName");
          JSONObject team = new JSONObject().put("id",side.getString("id")).put("displayName",name)
              .put("abbreviation", side.optString("abbrev", side.optString("shortDisplayName", name)));
          teams.put(new JSONObject().put("team", team).put("homeAway", j == 0 ? "home" : "away")
              .put("score", goals == null ? side.optString("score","–") : goals[j]));
        }
        JSONObject type = new JSONObject().put("state", state).put("shortDetail", detail)
            .put("name", "pre".equals(state) ? "STATUS_SCHEDULED" : state);
        JSONObject match = new JSONObject().put("competitors", teams)
            .put("status", new JSONObject().put("type", type));
        into.put(new JSONObject().put("id", id).put("date", e.getString("date"))
            .put("timeValid", !e.optBoolean("tbd",false) && !detail.contains("TBD"))
            .put("league", new JSONObject().put("shortName",e.optString("league", league)))
            .put("competitions", new JSONArray().put(match)));
      } catch (Exception malformed) { /* One incomplete event must not hide the rest. */ }
    }
  }

  static boolean fixtures(JSONArray into, String id, String name, boolean league) {
    boolean partial = false;
    if (!league) {
      for (String section : new String[] {"fixtures", "results"}) {
        try {
          schedule(into, page("team/" + section + "/_/id/" + id), "Football", id);
        } catch (Exception ignored) { partial = true; }
      }
    } else {
      String path = "schedule/_/league/" + id;
      try {
        schedule(into, page(path), name, "");
        LocalDate today = LocalDate.now(ZoneId.of("America/New_York"));
        for (int days : new int[] {0, 8, 16, 24, 32, 40}) {
          if (hasUpcoming(into)) break;
          String date = today.plusDays(days).format(DateTimeFormatter.BASIC_ISO_DATE);
          schedule(into, page(path + "/date/" + date), name, "");
        }
      } catch (Exception ignored) { partial = true; }
    }
    return partial;
  }

  static boolean hasUpcoming(JSONArray into) {
    for (int i=0;i<into.length();i++) {
      try {
        JSONObject e = into.getJSONObject(i);
        String state = e.getJSONArray("competitions").getJSONObject(0)
            .getJSONObject("status").getJSONObject("type").getString("state");
        if ("in".equals(state) || ("pre".equals(state)
            && java.time.OffsetDateTime.parse(e.getString("date")).toInstant().toEpochMilli() > System.currentTimeMillis())) return true;
      } catch (Exception ignored) {}
    }
    return false;
  }

  static JSONArray standings(String code) throws Exception {
    JSONObject table = (JSONObject) embedded(page("standings/_/league/" + code), "groups", "{\"headers\":");
    JSONObject headers = table.getJSONObject("headers");
    JSONArray groups = table.getJSONArray("groups"), out = new JSONArray();
    for (int g=0;g<groups.length();g++) {
      JSONArray rows = groups.getJSONObject(g).getJSONArray("standings");
      for (int i=0;i<rows.length();i++) {
        JSONObject row = rows.getJSONObject(i);
        JSONArray stats = row.getJSONArray("stats"), converted = new JSONArray();
        for (String field : new String[]{"rank","gamesPlayed","points"}) {
          int j = headers.getJSONObject(field.toLowerCase(java.util.Locale.ROOT)).getInt("i");
          converted.put(new JSONObject().put("name",field).put("displayValue",stats.optString(j,"–")));
        }
        out.put(new JSONObject().put("team",row.getJSONObject("team")).put("stats",converted));
      }
    }
    if (out.length()==0) throw new IOException();
    return out;
  }

  static JSONArray players(String id) throws Exception {
    JSONArray groups = (JSONArray) embedded(page("team/squad/_/id/" + id), "groups", "[{\"name\":");
    JSONArray out = new JSONArray();
    for (int i=0;i<groups.length();i++) {
      JSONArray people = groups.getJSONObject(i).optJSONArray("athletes");
      if (people == null) continue;
      for (int j=0;j<people.length();j++)
        out.put(new JSONObject().put("displayName",people.getJSONObject(j).getString("name")));
    }
    if (out.length()==0) throw new IOException();
    return out;
  }
}
