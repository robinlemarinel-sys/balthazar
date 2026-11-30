package fr.balthazar.compagnon;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Icon;
import java.util.Calendar;
import org.json.JSONArray;
import org.json.JSONObject;

/** Rappels et minuteurs demandés à Balthazar, puis brief du matin. Tout reste sur le téléphone ; l'alarme exacte sonne même écran éteint. */
final class Rappels {
  private Rappels() { }
  private static SharedPreferences p(Context c) { return c.getSharedPreferences("rappels", Context.MODE_PRIVATE); }
  static JSONArray liste(Context c) { try { return new JSONArray(p(c).getString("liste", "[]")); } catch (Exception e) { return new JSONArray(); } }
  private static void mettre(Context c, JSONArray l) { p(c).edit().putString("liste", l.toString()).apply(); }
  private static PendingIntent alarme(Context c, String id) {
    return PendingIntent.getBroadcast(c, id.hashCode(), new Intent(c, Recepteur.class).setAction("rappel").putExtra("id", id), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }
  private static void programmer(Context c, long quand, PendingIntent pi) {
    AlarmManager a = c.getSystemService(AlarmManager.class);
    if (Veilleur.alarmesExactes(c)) a.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quand, pi); else a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quand, pi);
  }

  static String ajouter(Context c, JSONObject o) {
    try {
      long quand = o.getLong("quand"); String texte = o.optString("texte").trim();
      if (texte.isEmpty()) texte = o.optBoolean("minuteur") ? "Minuteur terminé." : "Rappel.";
      if (texte.length() > 300) texte = texte.substring(0, 300);
      if (quand < System.currentTimeMillis() + 20000) return "Cette heure est déjà passée.";
      if (quand > System.currentTimeMillis() + 400L * 864e5) return "Je ne garde pas de rappel au-delà d'un an.";
      String id = "r" + System.currentTimeMillis();
      JSONArray l = liste(c); l.put(new JSONObject().put("id", id).put("quand", quand).put("texte", texte).put("minuteur", o.optBoolean("minuteur"))); mettre(c, l);
      programmer(c, quand, alarme(c, id)); Widget.actualiser(c);
      return (o.optBoolean("minuteur") ? "Minuteur réglé : il sonnera à " : "C’est noté : je vous le rappellerai ") + jour(quand) + Avis.heure(quand) + (o.optBoolean("minuteur") ? "." : " : " + texte);
    } catch (Exception e) { return "Rappel illisible."; }
  }
  static String jour(long t) {
    Calendar k = Calendar.getInstance(Avis.PARIS), n = Calendar.getInstance(Avis.PARIS); k.setTimeInMillis(t);
    int d = (int) ((k.get(Calendar.YEAR) * 400 + k.get(Calendar.DAY_OF_YEAR)) - (n.get(Calendar.YEAR) * 400 + n.get(Calendar.DAY_OF_YEAR)));
    if (d == 0) return "aujourd’hui à "; if (d == 1) return "demain à ";
    String[] j = { "", "dimanche", "lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi" };
    String[] m = { "janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre" };
    return j[k.get(Calendar.DAY_OF_WEEK)] + " " + k.get(Calendar.DAY_OF_MONTH) + " " + m[k.get(Calendar.MONTH)] + " à ";
  }
  static void retirer(Context c, String id) {
    JSONArray l = liste(c), r = new JSONArray();
    for (int i = 0; i < l.length(); i++) if (!id.equals(l.optJSONObject(i).optString("id"))) r.put(l.optJSONObject(i));
    mettre(c, r); c.getSystemService(AlarmManager.class).cancel(alarme(c, id)); Widget.actualiser(c);
  }
  /** Prochain rappel du jour, pour le widget. */
  static JSONObject prochainAujourdhui(Context c) {
    JSONArray l = liste(c); JSONObject r = null; long t = System.currentTimeMillis();
    for (int i = 0; i < l.length(); i++) { JSONObject x = l.optJSONObject(i); long q = x.optLong("quand"); if (q > t && jour(q).startsWith("aujourd") && (r == null || q < r.optLong("quand"))) r = x; }
    return r;
  }

  /** L'heure est venue. Le rappel sonne même en heures calmes : vous l'avez demandé à cette heure-là. */
  static void sonner(Context c, String id) {
    JSONArray l = liste(c); JSONObject x = null;
    for (int i = 0; i < l.length(); i++) if (id.equals(l.optJSONObject(i).optString("id"))) x = l.optJSONObject(i);
    if (x == null) return;
    retirer(c, id); Avis.canaux(c);
    String texte = (x.optBoolean("minuteur") ? "⏱ " : "⏰ ") + x.optString("texte");
    Intent ouvrir = new Intent(c, Accueil.class).setAction("rappel" + id).putExtra("lire_message", texte).putExtra("jeton", Avis.jeton(c)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    Notification n = new Notification.Builder(c, Avis.RAPPELS).setSmallIcon(R.drawable.ic_notif).setColor(0xFFE8B15A).setContentTitle("Balthazar, rappel").setContentText(texte)
      .setLargeIcon(BitmapFactory.decodeResource(c.getResources(), R.drawable.visage)).setStyle(new Notification.BigTextStyle().bigText(texte)).setCategory(Notification.CATEGORY_REMINDER)
      .setAutoCancel(true).setWhen(x.optLong("quand")).setShowWhen(true).setVisibility(Notification.VISIBILITY_PRIVATE)
      .setContentIntent(PendingIntent.getActivity(c, id.hashCode(), ouvrir, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
      .addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_notif), "Écouter", PendingIntent.getActivity(c, id.hashCode() + 1, ouvrir, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build()).build();
    c.getSystemService(NotificationManager.class).notify(Math.abs(id.hashCode() % 100000) + 20000, n);
    Alertes.ajouter(c, "Rappel", texte);
  }
  /** Après un redémarrage : les rappels manqués sonnent tout de suite, les autres sont reprogrammés. */
  static void reprendre(Context c) {
    JSONArray l = liste(c); long t = System.currentTimeMillis();
    for (int i = 0; i < l.length(); i++) { JSONObject x = l.optJSONObject(i); if (x.optLong("quand") <= t) sonner(c, x.optString("id")); else programmer(c, x.optLong("quand"), alarme(c, x.optString("id"))); }
    programmerBrief(c);
  }

  // ---------------------------------------------------------------- brief du matin : 7 h 30, du lundi au vendredi
  static boolean briefVoulu(Context c) { return p(c).getBoolean("brief", true); }
  static void briefActiver(Context c, boolean v) { p(c).edit().putBoolean("brief", v).apply(); programmerBrief(c); }
  private static PendingIntent briefAlarme(Context c) { return PendingIntent.getBroadcast(c, 41, new Intent(c, Recepteur.class).setAction("brief"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE); }
  static long prochainBrief(long t) {
    Calendar k = Calendar.getInstance(Avis.PARIS); k.setTimeInMillis(t); k.set(Calendar.HOUR_OF_DAY, 7); k.set(Calendar.MINUTE, 30); k.set(Calendar.SECOND, 0); k.set(Calendar.MILLISECOND, 0);
    while (k.getTimeInMillis() <= t || k.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY || k.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) k.add(Calendar.DAY_OF_MONTH, 1);
    return k.getTimeInMillis();
  }
  static void programmerBrief(Context c) {
    if (!briefVoulu(c)) { c.getSystemService(AlarmManager.class).cancel(briefAlarme(c)); return; }
    programmer(c, prochainBrief(System.currentTimeMillis()), briefAlarme(c));
  }
  /** Rédigé par le téléphone, sans IA : cours de la dernière clôture, rappels du jour, alertes de la nuit. */
  static String brief(Context c) {
    StringBuilder b = new StringBuilder("Bonjour. ");
    JSONObject r = Cours.lire(); JSONArray l = r.optJSONArray("cours");
    if (l != null && l.length() > 0) {
      b.append("Dernière cotation : ");
      for (int i = 0; i < l.length(); i++) { JSONObject q = l.optJSONObject(i); b.append(i > 0 ? ", " : "").append(q.optString("nom")).append(" ").append(Avis.nombre(q.optDouble("prix"))).append(q.optString("cle").equals("sp500") ? "" : " $").append(" (").append(Avis.pct(q.optDouble("variation"))).append(")"); }
      b.append(". ");
    } else b.append("Cours indisponibles ce matin. ");
    JSONArray a = Alertes.liste(c); int nuit = 0; long t = System.currentTimeMillis();
    for (int i = 0; i < a.length(); i++) if (t - a.optJSONObject(i).optLong("quand") < 11 * 3600000L && !"Rappel".equals(a.optJSONObject(i).optString("source"))) nuit++;
    if (nuit > 0) b.append(nuit == 1 ? "Une alerte depuis hier soir. " : nuit + " alertes depuis hier soir. ");
    b.append(Calendrier.resume(c));
    JSONArray ag = Agenda.aujourdhui(c);
    for (int i = 0; i < ag.length(); i++) { JSONObject e = ag.optJSONObject(i); if (Agenda.instant(e) > t) b.append(i == 0 ? "Annonce du jour : " : " ; ").append(Avis.heure(Agenda.instant(e))).append(", ").append(Agenda.court(e)).append(i == ag.length() - 1 ? ". " : ""); }
    JSONArray rp = liste(c); int n = 0; StringBuilder s = new StringBuilder();
    for (int i = 0; i < rp.length(); i++) { JSONObject x = rp.optJSONObject(i); if (jour(x.optLong("quand")).startsWith("aujourd")) { n++; if (n <= 3) s.append(n > 1 ? " ; " : "").append(Avis.heure(x.optLong("quand"))).append(", ").append(x.optString("texte")); } }
    b.append(n == 0 ? "Aucun rappel aujourd’hui." : "Rappels du jour : " + s + (n > 3 ? " ; et " + (n - 3) + " autres." : "."));
    return b.toString();
  }
  static void envoyerBrief(Context c) {
    programmerBrief(c); Agenda.actualiser(c);
    String t = brief(c); Avis.canaux(c);
    Intent lire = new Intent(c, Accueil.class).setAction("brief" + System.currentTimeMillis()).putExtra("lire_message", t).putExtra("jeton", Avis.jeton(c)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    PendingIntent pi = PendingIntent.getActivity(c, 42, lire, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    Notification pub = new Notification.Builder(c, Avis.RAPPELS).setSmallIcon(R.drawable.ic_notif).setContentTitle("Balthazar").setContentText("Brief du matin").build();
    Notification n = new Notification.Builder(c, Avis.calme(c) ? Avis.CALME : Avis.RAPPELS).setSmallIcon(R.drawable.ic_notif).setColor(0xFFE8B15A).setContentTitle("Balthazar, brief du matin").setContentText(t)
      .setLargeIcon(BitmapFactory.decodeResource(c.getResources(), R.drawable.visage)).setStyle(new Notification.BigTextStyle().bigText(t)).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(pub)
      .setContentIntent(pi).addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_notif), "Écouter", pi).build()).build();
    c.getSystemService(NotificationManager.class).notify(43, n);
  }
}
