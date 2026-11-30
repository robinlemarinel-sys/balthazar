package fr.balthazar.compagnon;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Icon;
import java.security.SecureRandom;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONObject;

/** Notifications de Balthazar : ses messages, les mouvements de cours avec graphique, les rappels. Silence d'une heure et heures calmes (23 h - 7 h) : notifications sans son. */
final class Avis {
  static final String MESSAGES = "messages", RAPPELS = "rappels", SURVEILLANCE = "surveillance", CALME = "calme";
  private static final int DRAP = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
  static final TimeZone PARIS = TimeZone.getTimeZone("Europe/Paris");

  private Avis() { }

  static void canaux(Context c) {
    NotificationManager m = c.getSystemService(NotificationManager.class); Alertes.canal(c);
    NotificationChannel k = new NotificationChannel(MESSAGES, "Messages de Balthazar", NotificationManager.IMPORTANCE_HIGH);
    k.setDescription("Ses réponses quand l'application n'est pas à l'écran"); k.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE); m.createNotificationChannel(k);
    k = new NotificationChannel(RAPPELS, "Rappels", NotificationManager.IMPORTANCE_HIGH); k.setDescription("Rappels et échéances"); m.createNotificationChannel(k);
    k = new NotificationChannel(CALME, "Pendant le silence", NotificationManager.IMPORTANCE_LOW); k.setDescription("Heures calmes (23 h - 7 h) et « Silence 1 h » : affichées sans son"); k.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE); m.createNotificationChannel(k);
    k = new NotificationChannel(SURVEILLANCE, "Surveillance des cours", NotificationManager.IMPORTANCE_MIN); k.setDescription("Notification permanente pendant la surveillance"); k.setShowBadge(false); m.createNotificationChannel(k);
  }

  // ---------------------------------------------------------------- écriture
  static String nombre(double v) { return String.format(Locale.FRANCE, Math.abs(v) >= 1000 ? "%,.2f" : "%.2f", v).replace(' ', ' ').replace(' ', ' '); }
  static String pct(double v) { return (v > 0 ? "+" : v < 0 ? "−" : "") + String.format(Locale.FRANCE, "%.1f", Math.abs(v)) + " %"; }
  static String unite(JSONObject h) { if ("INDEX".equals(h.optString("type"))) return ""; String d = h.optString("devise"); return d.equals("USD") ? " $" : d.equals("EUR") ? " €" : d.isEmpty() ? "" : " " + d; }
  static String heure(long t) { Calendar k = Calendar.getInstance(PARIS); k.setTimeInMillis(t); int m = k.get(Calendar.MINUTE); return k.get(Calendar.HOUR_OF_DAY) + " h " + (m < 10 ? "0" : "") + m; }

  static boolean calme(Context c) {
    if (System.currentTimeMillis() < c.getSharedPreferences("avis", 0).getLong("silence", 0)) return true;
    int h = Calendar.getInstance(PARIS).get(Calendar.HOUR_OF_DAY); return h >= 23 || h < 7;
  }
  static void silence(Context c, long ms) { c.getSharedPreferences("avis", 0).edit().putLong("silence", System.currentTimeMillis() + ms).apply(); }
  /** Jeton propre à ce téléphone : seules nos notifications peuvent faire agir l'accueil. */
  static synchronized String jeton(Context c) {
    String j = c.getSharedPreferences("avis", 0).getString("jeton", "");
    if (j.isEmpty()) { byte[] b = new byte[18]; new SecureRandom().nextBytes(b); j = android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP | android.util.Base64.URL_SAFE); c.getSharedPreferences("avis", 0).edit().putString("jeton", j).apply(); }
    return j;
  }

  private static Intent vers(Context c, String quoi, String valeur, int code) {
    return new Intent(c, Accueil.class).setAction(quoi + code).putExtra(quoi, valeur).putExtra("jeton", jeton(c)).putExtra("nid", code).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  }
  private static PendingIntent ouvrir(Context c, int code, int nid, String quoi, String valeur) { return PendingIntent.getActivity(c, code, vers(c, quoi, valeur, nid).setAction(quoi + code), DRAP); }
  private static Notification.Action action(Context c, String t, PendingIntent p) { return new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_notif), t, p).build(); }
  private static PendingIntent silenceAction(Context c) { return PendingIntent.getBroadcast(c, 9, new Intent(c, Recepteur.class).setAction("silence"), DRAP); }
  private static Notification.Builder base(Context c, String canal, String texte) {
    // Android ne permet pas de taire une seule notification : pendant le silence, elle passe par une catégorie sans son.
    Notification.Builder b = new Notification.Builder(c, calme(c) ? CALME : canal).setSmallIcon(R.drawable.ic_notif).setColor(0xFFE8B15A).setContentTitle("Balthazar").setContentText(texte.replace('\n', ' '))
      .setLargeIcon(BitmapFactory.decodeResource(c.getResources(), R.drawable.visage)).setAutoCancel(true).setShowWhen(true).setWhen(System.currentTimeMillis());
    return b;
  }

  /** Réponse de Balthazar arrivée quand l'application n'était pas à l'écran. Sur l'écran verrouillé : « Nouveau message » seulement. */
  static void message(Context c, String texte) {
    canaux(c);
    String t = texte.length() > 3000 ? texte.substring(0, 3000) + "…" : texte; int id = 7000 + Math.abs(t.hashCode() % 900);
    RemoteInput ri = new RemoteInput.Builder("reponse").setLabel("Répondre à Balthazar").build();
    PendingIntent pr = PendingIntent.getActivity(c, id + 3, vers(c, "repondre", "1", id), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
    Notification pub = new Notification.Builder(c, MESSAGES).setSmallIcon(R.drawable.ic_notif).setColor(0xFFE8B15A).setContentTitle("Balthazar").setContentText("Nouveau message").build();
    Notification.Builder b = base(c, MESSAGES, t).setStyle(new Notification.BigTextStyle().bigText(t)).setCategory(Notification.CATEGORY_MESSAGE)
      .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(pub).setContentIntent(ouvrir(c, id, id, "message", t))
      .addAction(action(c, "Écouter", ouvrir(c, id + 1, id, "lire_message", t)))
      .addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_notif), "Répondre", pr).addRemoteInput(ri).build())
      .addAction(action(c, "Silence 1 h", silenceAction(c)));
    c.getSystemService(NotificationManager.class).notify(id, b.build());
  }

  /** Mouvement de cours ou graphique demandé : image visible en dépliant la notification, vignette quand elle est repliée. */
  static void marche(Context c, String texte, JSONObject h, String symbole, boolean garder) {
    canaux(c);
    if (garder) { Alertes.ajouter(c, "Téléphone", texte); Accueil.signaler(); }
    int id = Alertes.cle(texte);
    Notification.Builder b = base(c, Alertes.CANAL, texte).setCategory(Notification.CATEGORY_STATUS).setVisibility(Notification.VISIBILITY_PUBLIC)
      .setContentIntent(ouvrir(c, id, id, "graphe", symbole))
      .addAction(action(c, "Voir le graphique", ouvrir(c, id + 1, id, "graphe", symbole)))
      .addAction(action(c, "Écouter", ouvrir(c, id + 2, id, "lire_message", texte)))
      .addAction(action(c, "Silence 1 h", silenceAction(c)));
    Bitmap img = null;
    try { if (h != null && h.optJSONArray("c") != null && h.getJSONArray("c").length() > 1) img = Graphe.dessiner(h, 800, 400); } catch (Throwable e) { android.util.Log.w("Balthazar", "graphique : " + e); }
    if (img != null) b.setLargeIcon(Graphe.vignette(img)).setStyle(new Notification.BigPictureStyle().bigPicture(img).bigLargeIcon((Bitmap) null).setSummaryText(texte.replace('\n', ' ')));
    else b.setStyle(new Notification.BigTextStyle().bigText(texte));
    c.getSystemService(NotificationManager.class).notify(id, b.build());
  }

  /** Essai seulement : notification avec le graphique du jour de NVIDIA, données réelles, texte marqué ESSAI. */
  static void essaiGraphe(Context c) {
    JSONObject h = Marches.historique("NVDA", "1j");
    marche(c, "ESSAI. Graphique du jour de NVDA : " + nombre(h.optDouble("prix", 0)) + unite(h) + ", donnée de " + heure(h.optLong("heure")) + ".", h, "NVDA", false);
  }
}
