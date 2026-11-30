package fr.balthazar.compagnon;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Surveillance des cours pendant les heures de cotation (lundi-vendredi, 9 h - 22 h 10, heure de Paris), une lecture par minute.
 * Règles de Balthazar : NVDA ±2 % sur la séance ou ±1 % en une heure, ANT ±3 % / ±1,5 %, S&P 500 ±1 % / ±0,5 % ; un nouveau message seulement par palier d'un point.
 * Plus les seuils demandés par l'utilisateur, chacun servi une fois. Notification permanente discrète, avec un bouton pour arrêter.
 */
public final class Veilleur extends Service {
  static final int ID = 4242;
  private static final String[][] REGLES = { { "NVDA", "NVDA", "2", "1" }, { "ANT", "ANT", "3", "1.5" }, { "^GSPC", "S&P 500", "1", ".5" } };
  private static volatile boolean actif; private Thread fil; private PowerManager.WakeLock eveil;

  static SharedPreferences p(Context c) { return c.getSharedPreferences("veilleur", Context.MODE_PRIVATE); }
  static boolean voulu(Context c) { return p(c).getBoolean("voulu", true); }
  static void activer(Context c, boolean v) {
    p(c).edit().putBoolean("voulu", v).apply();
    if (v) demarrer(c); else { actif = false; c.stopService(new Intent(c, Veilleur.class)); alarme(c).cancel(reveil(c)); }
  }

  private static Calendar paris(long t) { Calendar k = Calendar.getInstance(Avis.PARIS); k.setTimeInMillis(t); return k; }
  static boolean ouvert(long t) {
    Calendar k = paris(t); int j = k.get(Calendar.DAY_OF_WEEK), m = k.get(Calendar.HOUR_OF_DAY) * 60 + k.get(Calendar.MINUTE);
    return j != Calendar.SATURDAY && j != Calendar.SUNDAY && m >= 540 && m < 1330;
  }
  static long prochaineOuverture(long t) {
    Calendar k = paris(t); k.set(Calendar.HOUR_OF_DAY, 9); k.set(Calendar.MINUTE, 0); k.set(Calendar.SECOND, 0); k.set(Calendar.MILLISECOND, 0);
    while (k.getTimeInMillis() <= t || k.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY || k.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) k.add(Calendar.DAY_OF_MONTH, 1);
    return k.getTimeInMillis();
  }
  private static AlarmManager alarme(Context c) { return c.getSystemService(AlarmManager.class); }
  private static PendingIntent reveil(Context c) { return PendingIntent.getBroadcast(c, 31, new Intent(c, Recepteur.class).setAction("reveil"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE); }
  static boolean alarmesExactes(Context c) { return Build.VERSION.SDK_INT < 31 || alarme(c).canScheduleExactAlarms(); }

  /** Lance la surveillance si c'est l'heure ; sinon programme le réveil de la prochaine ouverture. */
  static void demarrer(Context c) {
    if (!voulu(c)) return;
    long t = System.currentTimeMillis();
    if (ouvert(t)) {
      if (actif) return;
      try { c.startForegroundService(new Intent(c, Veilleur.class)); return; } catch (RuntimeException e) { Log.w("Balthazar", "surveillance refusée par Android : " + e); programmer(c, t + 60000); return; }
    }
    programmer(c, prochaineOuverture(t));
  }
  static void programmer(Context c, long quand) {
    AlarmManager a = alarme(c);
    if (alarmesExactes(c)) a.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quand, reveil(c)); else a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quand, reveil(c));
    p(c).edit().putLong("reveil", quand).apply();
  }

  @Override public IBinder onBind(Intent i) { return null; }
  @Override public int onStartCommand(Intent i, int f, int id) {
    Cours.appli = getApplicationContext(); Notification n = permanente(this, "Surveillance des cours en route.");
    if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE); else startForeground(ID, n);
    if (fil == null) {
      actif = true; p(this).edit().putLong("debut", System.currentTimeMillis()).apply();
      // Écran éteint, Android endormirait le processeur entre deux lectures : il reste éveillé jusqu'à la fermeture, au plus 14 heures.
      eveil = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Balthazar:surveillance"); eveil.acquire(14 * 3600000L);
      fil = new Thread(this::boucle, "surveillance"); fil.start();
    }
    return START_STICKY;
  }
  @Override public void onDestroy() { actif = false; if (fil != null) fil.interrupt(); fil = null; if (eveil != null && eveil.isHeld()) eveil.release(); super.onDestroy(); }

  private void boucle() {
    while (actif) {
      if (!ouvert(System.currentTimeMillis())) { programmer(this, prochaineOuverture(System.currentTimeMillis())); actif = false; stopSelf(); break; }
      try { verifier(this); } catch (Throwable e) { Log.w("Balthazar", "surveillance : " + e); }
      try { Thread.sleep(60000); } catch (InterruptedException e) { break; }
    }
  }

  static Notification permanente(Context c, String texte) {
    Avis.canaux(c);
    PendingIntent stop = PendingIntent.getBroadcast(c, 32, new Intent(c, Recepteur.class).setAction("arreter"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    PendingIntent ouvrir = PendingIntent.getActivity(c, 33, new Intent(c, Accueil.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    return new Notification.Builder(c, Avis.SURVEILLANCE).setSmallIcon(R.drawable.ic_notif).setColor(0xFFE8B15A).setContentTitle("Balthazar surveille vos cours").setContentText(texte)
      .setOngoing(true).setShowWhen(false).setContentIntent(ouvrir).setVisibility(Notification.VISIBILITY_PUBLIC)
      .addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_notif), "Arrêter", stop).build()).build();
  }

  private static String jour(long t) { Calendar k = paris(t); return k.get(Calendar.YEAR) + "-" + k.get(Calendar.DAY_OF_YEAR); }

  /** Une lecture : règles de Balthazar, puis seuils de l'utilisateur. */
  static void verifier(Context c) throws Exception {
    long t = System.currentTimeMillis(); SharedPreferences s = p(c); SharedPreferences.Editor e = s.edit();
    Map<String, JSONObject> lus = new LinkedHashMap<>();
    for (String[] r : REGLES) {
      JSONObject h = Marches.historique(r[0], "1j"); lus.put(r[0], h);
      if (!h.has("prix") || !h.has("veille") || h.optBoolean("perime")) continue;
      long debut = h.optLong("seance_debut"), fin = h.optLong("seance_fin"), heure = h.optLong("heure");
      if (t < debut || t > fin + 300000 || t - heure > 900000) continue;
      double prix = h.getDouble("prix"), var = (prix / h.getDouble("veille") - 1) * 100, seuil = Double.parseDouble(r[2]), seuilHeure = Double.parseDouble(r[3]);
      String u = Avis.unite(h), sens = var < 0 ? "b" : "h", cle = "palier:" + r[0] + ":" + jour(t) + ":" + sens;
      if (Math.abs(var) >= seuil) {
        int palier = (int) Math.floor(Math.abs(var) - seuil) + 1;
        if (palier > s.getInt(cle, 0)) {
          e.putInt(cle, palier).apply();
          annoncer(c, (var < 0 ? "🔴 " : "🟢 ") + r[1] + " " + Avis.pct(var) + " sur la séance, " + Avis.nombre(prix) + u + " à " + Avis.heure(heure) + ".\nCause non recherchée par le téléphone : touchez « En parler » dans l’application.", h, r[0], heure);
        }
      }
      JSONArray tt = h.getJSONArray("t"), cc = h.getJSONArray("c"); int i = tt.length() - 1;
      while (i > 0 && tt.getLong(tt.length() - 1) - tt.getLong(i) < 3600000) i--;
      if (i >= 0 && tt.getLong(tt.length() - 1) - tt.getLong(i) >= 3300000) {
        double v1 = (prix / cc.getDouble(i) - 1) * 100;
        if (Math.abs(v1) >= seuilHeure && t - s.getLong("heure:" + r[0], 0) > 3600000) {
          e.putLong("heure:" + r[0], t).apply();
          annoncer(c, (v1 < 0 ? "🔴 " : "🟢 ") + r[1] + " " + Avis.pct(v1) + " en une heure, " + Avis.nombre(prix) + u + " à " + Avis.heure(heure) + " (" + Avis.pct(var) + " sur la séance).\nCause non recherchée par le téléphone : touchez « En parler » dans l’application.", h, r[0], heure);
        }
      }
    }
    JSONArray seuils = Marches.seuils(c);
    for (int k = 0; k < seuils.length(); k++) {
      JSONObject x = seuils.getJSONObject(k); String sym = x.getString("symbole");
      JSONObject h = lus.containsKey(sym) ? lus.get(sym) : Marches.historique(sym, "1j"); lus.put(sym, h);
      double prix = h.optDouble("prix", Double.NaN), niveau = x.getDouble("prix"); boolean sous = "sous".equals(x.optString("sens"));
      if (Double.isNaN(prix) || h.optBoolean("perime") || t - h.optLong("heure") > 900000) continue;
      if (sous ? prix <= niveau : prix >= niveau) {
        Marches.seuilRetirer(c, x.getString("id"));
        String u = Avis.unite(h);
        annoncer(c, (sous ? "🔴 " : "🟢 ") + x.optString("nom", sym) + " passe " + (sous ? "sous " : "au-dessus de ") + Avis.nombre(niveau) + u + " : " + Avis.nombre(prix) + u + " à " + Avis.heure(h.optLong("heure")) + ".\nSeuil servi, puis retiré.", h, sym, h.optLong("heure"));
      }
    }
    Widget.actualiser(c);
    e.putLong("verif", t).putInt("verifs:" + jour(t), s.getInt("verifs:" + jour(t), 0) + 1).apply();
    c.getSystemService(NotificationManager.class).notify(ID, permanente(c, "Dernière lecture à " + Avis.heure(t) + ". Jusqu’à 22 h 10."));
  }
  private static void annoncer(Context c, String texte, JSONObject h, String sym, long heureDonnee) {
    Avis.marche(c, texte, h, sym, true);
    p(c).edit().putLong("latence", System.currentTimeMillis() - heureDonnee).putLong("annonce", System.currentTimeMillis()).apply();
  }

  /** Ce que l'écran « État » affiche. */
  static JSONObject etat(Context c) {
    SharedPreferences s = p(c); JSONObject o = new JSONObject(); long t = System.currentTimeMillis();
    try {
      o.put("voulu", voulu(c)).put("actif", actif).put("ouvert", ouvert(t)).put("verif", s.getLong("verif", 0)).put("verifs", s.getInt("verifs:" + jour(t), 0)).put("latence", s.getLong("latence", -1))
        .put("annonce", s.getLong("annonce", 0)).put("reveil", s.getLong("reveil", 0)).put("alarmes", alarmesExactes(c)).put("requetes", Marches.REQUETES.get())
        .put("succes", Marches.dernierSucces).put("echec", Marches.dernierEchec).put("erreur", Marches.erreur).put("seuils", Marches.seuils(c).length());
    } catch (Exception ignore) { }
    return o;
  }
}
