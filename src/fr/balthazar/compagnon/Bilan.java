package fr.balthazar.compagnon;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import java.util.Calendar;
import org.json.JSONArray;
import org.json.JSONObject;

/** Bilan de la semaine, samedi à 10 h : performance de chaque valeur suivie, du portefeuille en pourcentage, alertes de la semaine, annonces de la semaine suivante. */
final class Bilan {
  private Bilan() { }
  private static PendingIntent alarme(Context c) { return PendingIntent.getBroadcast(c, 71, new Intent(c, Recepteur.class).setAction("bilan"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE); }
  static long prochain(long t) {
    Calendar k = Calendar.getInstance(Avis.PARIS); k.setTimeInMillis(t); k.set(Calendar.HOUR_OF_DAY, 10); k.set(Calendar.MINUTE, 0); k.set(Calendar.SECOND, 0); k.set(Calendar.MILLISECOND, 0);
    while (k.getTimeInMillis() <= t || k.get(Calendar.DAY_OF_WEEK) != Calendar.SATURDAY) k.add(Calendar.DAY_OF_MONTH, 1);
    return k.getTimeInMillis();
  }
  static void programmer(Context c) {
    AlarmManager a = c.getSystemService(AlarmManager.class); long q = prochain(System.currentTimeMillis());
    if (Veilleur.alarmesExactes(c)) a.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, q, alarme(c)); else a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, q, alarme(c));
  }

  /** Texte et barres du graphique. Pourcentages seulement : aucun montant. */
  static Object[] rediger(Context c) throws Exception {
    JSONArray l = new JSONArray(Marches.liste(c)), barres = new JSONArray(); StringBuilder b = new StringBuilder("Bilan de la semaine. ");
    java.util.Map<String, Double> perf = new java.util.HashMap<>(); String meilleur = null, pire = null; double hi = -1e9, lo = 1e9;
    for (int i = 0; i < l.length() && i < 8; i++) {
      JSONObject x = l.getJSONObject(i); JSONObject h = Marches.historique(x.getString("symbole"), "5j");
      if (!h.has("prix") || !h.has("veille") || h.optDouble("veille") <= 0) continue;
      double v = (h.getDouble("prix") / h.getDouble("veille") - 1) * 100; perf.put(x.getString("symbole"), v);
      barres.put(new JSONObject().put("nom", x.optString("nom")).put("v", v));
      if (v > hi) { hi = v; meilleur = x.optString("nom"); } if (v < lo) { lo = v; pire = x.optString("nom"); }
    }
    for (int i = 0; i < barres.length(); i++) { JSONObject x = barres.getJSONObject(i); b.append(i > 0 ? ", " : "").append(x.getString("nom")).append(" ").append(Avis.pct(x.getDouble("v"))); }
    if (barres.length() > 0) b.append(". "); else b.append("Cours indisponibles. ");
    if (barres.length() > 2 && meilleur != null) b.append("Meilleure : ").append(meilleur).append(" ; plus faible : ").append(pire).append(". ");
    // Portefeuille : variations pondérées par les valeurs saisies.
    try {
      JSONArray lg = new JSONObject(Coffre.lire(c, "portefeuille")).getJSONArray("lignes"); double s = 0, w = 0;
      java.util.Map<String, String> sym = new java.util.HashMap<>(); sym.put("nvda", "NVDA"); sym.put("anthropic", "ANT"); sym.put("psp5", "PSP5.PA");
      for (int i = 0; i < lg.length(); i++) { JSONObject x = lg.getJSONObject(i); Double v = perf.get(sym.get(x.optString("cle"))); if (v == null) { JSONObject h = Marches.historique(sym.get(x.optString("cle")), "5j"); if (h.has("prix") && h.optDouble("veille") > 0) v = (h.getDouble("prix") / h.getDouble("veille") - 1) * 100; } if (v != null) { s += v * x.getDouble("valeur"); w += x.getDouble("valeur"); } }
      if (w > 0) b.append("Votre portefeuille : ").append(Avis.pct(s / w)).append(" sur la semaine, en devise de cotation. ");
    } catch (Exception ignore) { }
    JSONArray a = Alertes.liste(c); int n = 0; long t = System.currentTimeMillis();
    for (int i = 0; i < a.length(); i++) if (t - a.optJSONObject(i).optLong("quand") < 7 * 864e5 && !"Rappel".equals(a.optJSONObject(i).optString("source"))) n++;
    b.append(n == 0 ? "Aucune alerte cette semaine. " : n == 1 ? "Une alerte cette semaine. " : n + " alertes cette semaine. ");
    JSONArray ag = Agenda.liste(c); StringBuilder s2 = new StringBuilder(); int k = 0;
    for (int i = 0; i < ag.length() && k < 4; i++) { JSONObject e = ag.optJSONObject(i); long q = Agenda.instant(e); if (q > t && q < t + 8 * 864e5) { s2.append(k++ > 0 ? " ; " : "").append(Rappels.jour(q)).append(Avis.heure(q)).append(", ").append(Agenda.court(e)); } }
    b.append(k == 0 ? "Aucune grande annonce prévue la semaine prochaine." : "La semaine prochaine : " + s2 + ".");
    return new Object[] { b.toString(), barres };
  }
  static void envoyer(Context c) {
    programmer(c);
    try {
      Object[] r = rediger(c); String t = (String) r[0]; Avis.canaux(c);
      Intent lire = new Intent(c, Accueil.class).setAction("bilan" + System.currentTimeMillis()).putExtra("lire_message", t).putExtra("jeton", Avis.jeton(c)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      PendingIntent pi = PendingIntent.getActivity(c, 72, lire, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
      Notification.Builder n = new Notification.Builder(c, Avis.calme(c) ? Avis.CALME : Avis.MESSAGES).setSmallIcon(R.drawable.ic_notif).setColor(0xFFE8B15A).setContentTitle("Balthazar, bilan de la semaine").setContentText(t)
        .setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(pi)
        .setPublicVersion(new Notification.Builder(c, Avis.MESSAGES).setSmallIcon(R.drawable.ic_notif).setContentTitle("Balthazar").setContentText("Bilan de la semaine").build())
        .addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_notif), "Écouter", pi).build());
      JSONArray barres = (JSONArray) r[1];
      if (barres.length() > 0) { Bitmap img = Graphe.barres(barres, "Semaine", 800, 400); n.setLargeIcon(Graphe.vignette(img)).setStyle(new Notification.BigPictureStyle().bigPicture(img).bigLargeIcon((Bitmap) null).setSummaryText(t)); }
      else n.setStyle(new Notification.BigTextStyle().bigText(t));
      c.getSystemService(NotificationManager.class).notify(73, n.build());
    } catch (Exception e) { android.util.Log.w("Balthazar", "bilan : " + e); }
  }
}
