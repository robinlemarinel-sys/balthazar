package fr.balthazar.compagnon;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import org.json.JSONObject;

/**
 * Mise à jour proposée : une fois par jour, l'application regarde la dernière version publiée de la version partageable.
 * Elle ne télécharge et n'installe rien elle-même : elle ouvre la page de la version, Android demande toujours votre accord.
 */
final class Maj {
  private Maj() { }
  /** Dépôt public prévu pour la version partageable. Tant qu'il n'existe pas, la vérification le dit simplement. */
  static final String DEPOT = "robinlemarinel-sys/balthazar";

  static int[] chiffres(String v) { String[] p = v.replaceAll("[^0-9.]", "").split("\\."); int[] r = new int[3]; for (int i = 0; i < 3 && i < p.length; i++) try { r[i] = Integer.parseInt(p[i]); } catch (Exception ignore) { } return r; }
  static boolean plusRecente(String a, String b) { int[] x = chiffres(a), y = chiffres(b); for (int i = 0; i < 3; i++) if (x[i] != y[i]) return x[i] > y[i]; return false; }

  /** Interroge GitHub ; rend l'état pour l'écran « État ». Hors du fil principal. */
  static JSONObject verifier(Context c, boolean force) {
    android.content.SharedPreferences p = c.getSharedPreferences("balthazar", Context.MODE_PRIVATE); JSONObject r = new JSONObject();
    try {
      long t = System.currentTimeMillis();
      if (!force && t - p.getLong("maj_lu", 0) < 864e5) return new JSONObject(p.getString("maj", "{}"));
      r.put("lu", t).put("actuelle", Accueil.VERSION);
      try {
        JSONObject g = new JSONObject(Marches.http("https://api.github.com/repos/" + DEPOT + "/releases/latest"));
        String v = g.optString("tag_name").replaceFirst("^v", ""), lien = g.optString("html_url");
        r.put("derniere", v).put("lien", lien.startsWith("https://github.com/") ? lien : "").put("nouvelle", plusRecente(v, Accueil.VERSION));
        if (r.optBoolean("nouvelle") && !v.equals(p.getString("maj_annoncee", ""))) { annoncer(c, v, r.optString("lien")); p.edit().putString("maj_annoncee", v).apply(); }
      } catch (Exception e) { r.put("erreur", String.valueOf(e.getMessage()).contains("404") ? "aucune version publiée pour l’instant" : String.valueOf(e.getMessage())); }
      p.edit().putLong("maj_lu", t).putString("maj", r.toString()).apply();
    } catch (Exception ignore) { }
    return r;
  }
  private static void annoncer(Context c, String v, String lien) {
    if (lien.isEmpty()) return; Avis.canaux(c);
    PendingIntent pi = PendingIntent.getActivity(c, 81, new Intent(Intent.ACTION_VIEW, Uri.parse(lien)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    c.getSystemService(NotificationManager.class).notify(82, new Notification.Builder(c, Avis.MESSAGES).setSmallIcon(R.drawable.ic_notif).setColor(0xFFE8B15A).setContentTitle("Balthazar " + v + " est disponible")
      .setContentText("Touchez pour ouvrir la page de la version. L’installation vous sera demandée par Android.").setAutoCancel(true).setContentIntent(pi).build());
  }
}
