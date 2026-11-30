package fr.balthazar.compagnon;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Icon;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/** Alertes de Balthazar : tri, historique local, affichage sous son nom. Rien ne quitte le téléphone. */
final class Alertes {
  static final String CANAL = "alertes";
  /** Lien d'origine de chaque alerte (session Claude ou message Telegram), tant que l'application vit. */
  static final Map<Integer, PendingIntent> ORIGINES = new ConcurrentHashMap<>();
  private static final Pattern DEBUT = Pattern.compile("^(🔴|🟢|📄|Rectificatif|15 h 00|22 h 15|Dans \\d+ minutes|ESSAI)");
  private static final Pattern SUJET = Pattern.compile("(?s).*(NVDA|NVIDIA|\\bANT\\b|Anthropic|S&P 500|Fiabilité|Cours en direct).*");

  private Alertes() { }

  static boolean concerne(boolean claude, String titre, String texte) {
    String t = titre.toLowerCase(Locale.FRENCH);
    if (claude) return t.contains("balthazar") || texte.toLowerCase(Locale.FRENCH).contains("balthazar") || DEBUT.matcher(texte).find();
    return t.contains("balthazar") || t.contains("claudius") || (DEBUT.matcher(texte).find() && SUJET.matcher(texte).matches());
  }

  static String propre(CharSequence s) {
    return s == null ? "" : s.toString().replaceAll("</?routine_summary>", "").replaceAll("[ \\t]+", " ").trim();
  }

  /** « Balthazar. » sert à reconnaître l'avis ; inutile de le répéter sous son nom. */
  static String corps(String t) { return t.replaceFirst("(?i)^balthazar\\s*[.:·—-]+\\s*", "").trim(); }

  static int cle(String texte) {
    String l = texte.split("\n", 2)[0];
    return Math.abs((l.length() > 80 ? l.substring(0, 80) : l).hashCode() % 1000000) + 100;
  }

  private static SharedPreferences memoire(Context c) { return c.getSharedPreferences("balthazar", Context.MODE_PRIVATE); }

  static JSONArray liste(Context c) {
    try { return new JSONArray(memoire(c).getString("alertes", "[]")); } catch (Exception e) { return new JSONArray(); }
  }

  /** Enregistre l'alerte. Rend faux si la même était déjà connue depuis moins de six heures. */
  static boolean ajouter(Context c, String source, String texte) { return ajouter(c, source, texte, System.currentTimeMillis(), null); }
  static synchronized boolean ajouter(Context c, String source, String texte, long t, String ref) {
    JSONArray avant = liste(c), apres = new JSONArray();
    int id = cle(ref == null ? texte : ref); boolean neuve = true;
    try {
      JSONObject x = new JSONObject().put("id", id).put("quand", t).put("source", source).put("texte", texte).put("ref", ref == null ? "" : ref);
      for (int i = 0; i < avant.length(); i++) {
        JSONObject o = avant.getJSONObject(i);
        if (o.getInt("id") == id && (ref != null || t - o.getLong("quand") < 216e5)) { neuve = false; x.put("quand", o.getLong("quand")); }
      }
      apres.put(x);
      for (int i = 0; i < avant.length() && apres.length() < 60; i++) { JSONObject o = avant.getJSONObject(i); if (o.getInt("id") != id) apres.put(o); }
      memoire(c).edit().putString("alertes", apres.toString()).apply();
      Widget.actualiser(c);
    } catch (Exception e) { return true; }
    return neuve;
  }

  /** Fiches lues par la page de Balthazar : ajoutées à la liste, annoncées si elles sont récentes et que l'application n'est pas à l'écran. */
  static void fiches(Context c, String j) {
    try {
      JSONArray l = new JSONArray(j); boolean nouveau = false;
      for (int i = l.length() - 1; i >= 0; i--) {
        JSONObject f = l.getJSONObject(i); String texte = propre(f.optString("texte")); long q = f.optLong("quand", System.currentTimeMillis());
        if (texte.isEmpty() || !ajouter(c, "Veille", texte, q, f.optString("ref"))) continue;
        nouveau = true;
        if (System.currentTimeMillis() - q < 9e5 && !Accueil.aLEcran()) montrer(c, "Veille", texte, null, false);
      }
      if (nouveau) Accueil.signaler();
    } catch (Exception ignore) { }
  }

  static void canal(Context c) {
    NotificationChannel k = new NotificationChannel(CANAL, "Alertes de Balthazar", NotificationManager.IMPORTANCE_HIGH);
    k.setDescription("Cours, nouvelles et rendez-vous sur NVDA, ANT et le S&P 500");
    k.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
    c.getSystemService(NotificationManager.class).createNotificationChannel(k);
  }

  static void montrer(Context c, String source, String texte, PendingIntent origine, boolean discret) {
    canal(c);
    int id = cle(texte), drap = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
    if (origine != null) ORIGINES.put(id, origine);
    Intent ouvrir = new Intent(c, Accueil.class).setAction("alerte" + id).putExtra("alerte", id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    Intent lire = new Intent(c, Accueil.class).setAction("lire" + id).putExtra("alerte", id).putExtra("lire", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    Notification.Builder b = new Notification.Builder(c, CANAL)
      .setSmallIcon(R.drawable.ic_notif).setColor(0xFFE8B15A).setContentTitle("Balthazar").setContentText(texte.replace('\n', ' '))
      .setLargeIcon(BitmapFactory.decodeResource(c.getResources(), R.drawable.visage))
      .setStyle(new Notification.BigTextStyle().bigText(texte)).setCategory(Notification.CATEGORY_MESSAGE).setVisibility(Notification.VISIBILITY_PUBLIC)
      .setAutoCancel(true).setOnlyAlertOnce(discret).setWhen(System.currentTimeMillis()).setShowWhen(true)
      .setContentIntent(PendingIntent.getActivity(c, id, ouvrir, drap))
      .addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_notif), "Écouter", PendingIntent.getActivity(c, id + 1, lire, drap)).build());
    if (origine != null) b.addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_notif), source.equals("Claude") ? "Ouvrir l'analyse" : "Voir le message", origine).build());
    c.getSystemService(NotificationManager.class).notify(id, b.build());
  }
}
