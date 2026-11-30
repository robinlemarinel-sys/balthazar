package fr.balthazar.compagnon;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.BitmapFactory;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Calendar;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Agenda des annonces qui font bouger le S&P 500 : décisions de la Réserve fédérale, inflation, emploi, PIB, PCE.
 * Base : le calendrier officiel relevé par GitHub, figé dans l'application à chaque version ; la Réserve fédérale est relue par le téléphone deux fois par jour.
 * Rappel quinze minutes avant, sauf entre 23 h et 7 h.
 */
final class Agenda {
  private Agenda() { }
  private static final ZoneId NY = ZoneId.of("America/New_York");
  private static final String[] MOIS = { "january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december" };
  private static SharedPreferences p(Context c) { return c.getSharedPreferences("agenda", Context.MODE_PRIVATE); }

  private static JSONArray fige(Context c) { try (java.io.InputStream i = c.getAssets().open("agenda.json")) { return new JSONArray(Ia.texte(i)); } catch (Exception e) { return new JSONArray(); } }
  static long instant(JSONObject e) { try { return java.time.Instant.parse(e.getString("quand")).toEpochMilli(); } catch (Exception x) { return 0; } }

  /** Annonces à venir (et celles de la journée déjà passées), triées. */
  static JSONArray liste(Context c) {
    java.util.Map<String, JSONObject> m = new java.util.TreeMap<>(); long t = System.currentTimeMillis();
    for (JSONArray l : new JSONArray[] { fige(c), vive(c) }) for (int i = 0; i < l.length(); i++) {
      JSONObject e = l.optJSONObject(i); long q = instant(e); if (e == null || q < t - 12 * 3600000L || q > t + 120 * 864e5) continue;
      m.put(e.optString("id"), e);
    }
    java.util.List<JSONObject> r = new java.util.ArrayList<>(m.values()); r.sort((a, b) -> Long.compare(instant(a), instant(b)));
    return new JSONArray(r);
  }
  private static JSONArray vive(Context c) { try { return new JSONArray(p(c).getString("fomc", "[]")); } catch (Exception e) { return new JSONArray(); } }
  static long fraicheur(Context c) { return p(c).getLong("lu", 0); }

  /** Calendrier de la Réserve fédérale, lu sur federalreserve.gov ; décision à 14 h, heure de New York. */
  static JSONArray fomc(String html) throws Exception {
    String x = html.replaceAll("(?s)<!--.*?-->", " "); JSONArray out = new JSONArray(); int an = 0;
    Matcher m = Pattern.compile("(?s)(\\d{4}) FOMC Meetings|fomc-meeting__month[^>]*>(.*?)</div>.*?fomc-meeting__date[^>]*>(.*?)</div>").matcher(x);
    while (m.find()) {
      if (m.group(1) != null) { an = Integer.parseInt(m.group(1)); continue; }
      String mois = m.group(2).replaceAll("<[^>]+>", " ").trim().toLowerCase(); String[] mm = mois.split("/"); mois = mm[mm.length - 1].trim();
      String jours = m.group(3).replaceAll("<[^>]+>", " "); Matcher j = Pattern.compile("(\\d{1,2})\\s*[-–]\\s*(\\d{1,2})").matcher(jours);
      int k = -1; for (int i = 0; i < 12; i++) if (mois.length() >= 3 && MOIS[i].startsWith(mois.substring(0, 3))) k = i;
      if (an == 0 || k < 0 || !j.find()) continue;
      long q = LocalDateTime.of(an, k + 1, Integer.parseInt(j.group(2)), 14, 0).atZone(NY).toInstant().toEpochMilli();
      out.put(new JSONObject().put("id", "fed-taux-" + an + String.format("%02d%02d", k + 1, Integer.parseInt(j.group(2)))).put("quand", java.time.Instant.ofEpochMilli(q).toString())
        .put("titre", "Décision de politique monétaire de la Réserve fédérale" + (jours.contains("*") ? ", avec projections" : "")).put("nature", "taux").put("source", "Réserve fédérale")
        .put("url", "https://www.federalreserve.gov/monetarypolicy/fomccalendars.htm").put("points", "Fourchette visée, vote, changements dans le texte, projections si elles sont publiées."));
    }
    if (out.length() == 0) throw new Exception("calendrier illisible");
    return out;
  }
  /** Relecture du calendrier de la Fed, au plus deux fois par jour, puis reprogrammation des rappels. Hors du fil principal. */
  static void actualiser(Context c) {
    if (System.currentTimeMillis() - fraicheur(c) > 12 * 3600000L) try {
      JSONArray l = fomc(Marches.http("https://www.federalreserve.gov/monetarypolicy/fomccalendars.htm"));
      p(c).edit().putString("fomc", l.toString()).putLong("lu", System.currentTimeMillis()).putString("erreur", "").apply();
    } catch (Exception e) { p(c).edit().putString("erreur", String.valueOf(e.getMessage())).apply(); }
    programmer(c);
  }
  static String erreur(Context c) { return p(c).getString("erreur", ""); }

  private static PendingIntent alarme(Context c, String id) { return PendingIntent.getBroadcast(c, ("annonce" + id).hashCode(), new Intent(c, Recepteur.class).setAction("annonce").putExtra("id", id), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE); }
  private static boolean nuit(long t) { Calendar k = Calendar.getInstance(Avis.PARIS); k.setTimeInMillis(t); int h = k.get(Calendar.HOUR_OF_DAY); return h >= 23 || h < 7; }
  /** Rappels quinze minutes avant les annonces des dix prochains jours. */
  static void programmer(Context c) {
    JSONArray l = liste(c); long t = System.currentTimeMillis(); AlarmManager a = c.getSystemService(AlarmManager.class);
    for (int i = 0; i < l.length(); i++) {
      JSONObject e = l.optJSONObject(i); long q = instant(e) - 15 * 60000L;
      if (q < t + 30000 || q > t + 10 * 864e5 || nuit(q)) continue;
      if (Veilleur.alarmesExactes(c)) a.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, q, alarme(c, e.optString("id"))); else a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, q, alarme(c, e.optString("id")));
    }
  }
  static JSONObject trouver(Context c, String id) { JSONArray l = liste(c); for (int i = 0; i < l.length(); i++) if (id.equals(l.optJSONObject(i).optString("id"))) return l.optJSONObject(i); return null; }
  static void sonner(Context c, String id) {
    JSONObject e = trouver(c, id); if (e == null) return;
    String texte = "📅 Dans 15 minutes, à " + Avis.heure(instant(e)) + " : " + e.optString("titre") + " (" + e.optString("source") + ")." + (e.optString("points").isEmpty() ? "" : "\nÀ surveiller : " + e.optString("points"));
    Avis.canaux(c); Alertes.ajouter(c, "Agenda", texte);
    Intent lire = new Intent(c, Accueil.class).setAction("annonce" + id).putExtra("lire_message", texte).putExtra("jeton", Avis.jeton(c)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    Notification n = new Notification.Builder(c, Avis.calme(c) ? Avis.CALME : Avis.RAPPELS).setSmallIcon(R.drawable.ic_notif).setColor(0xFFE8B15A).setContentTitle("Balthazar, annonce").setContentText(texte.split("\n")[0])
      .setLargeIcon(BitmapFactory.decodeResource(c.getResources(), R.drawable.visage)).setStyle(new Notification.BigTextStyle().bigText(texte)).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PUBLIC)
      .setContentIntent(PendingIntent.getActivity(c, ("a" + id).hashCode(), lire, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build();
    c.getSystemService(NotificationManager.class).notify(Math.abs(id.hashCode() % 100000) + 30000, n);
  }
  /** Annonces du jour, pour le brief et le widget. */
  static JSONArray aujourdhui(Context c) {
    JSONArray l = liste(c), r = new JSONArray();
    for (int i = 0; i < l.length(); i++) if (Rappels.jour(instant(l.optJSONObject(i))).startsWith("aujourd")) r.put(l.optJSONObject(i));
    return r;
  }
  /** Nom court pour la voix et le widget. */
  static String court(JSONObject e) {
    String n = e.optString("nature");
    return n.equals("taux") ? "décision de la Fed" : n.equals("prix") ? "inflation américaine" : n.equals("emploi") ? "emploi américain" : n.equals("pib") ? "PIB américain" : n.equals("pce") ? "inflation PCE" : e.optString("titre");
  }
}
