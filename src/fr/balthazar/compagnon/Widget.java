package fr.balthazar.compagnon;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Widget d'écran d'accueil : Balthazar présente ce qu'il y a de nouveau.
 * Android n'accepte pas de 3D animée dans un widget : le buste est une suite d'images rendues dans Blender, que le lanceur fait défiler.
 * Priorité : alerte de moins de six heures, puis rappel du jour, puis « rien de neuf ». Cours en pourcentage, jamais de montant.
 */
public class Widget extends AppWidgetProvider {
  public static final class Moyen extends Widget { }
  public static final class Grand extends Widget { }

  @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
    Cours.appli = c.getApplicationContext(); actualiser(c, true);
    // Toutes les trente minutes : relire les cours, hors du fil principal.
    PendingResult fin = goAsync();
    new Thread(() -> { try { Cours.lire(); actualiser(c); } finally { fin.finish(); } }).start();
  }

  private static int img(Context c, String n) { return c.getResources().getIdentifier("b_" + n, "drawable", c.getPackageName()); }
  /** Le geste, puis une longue pause au repos avec un clignement : un mouvement toutes les sept secondes environ. */
  private static void buste(Context c, RemoteViews v, String geste, int nb) {
    v.removeAllViews(R.id.buste);
    java.util.List<String> suite = new java.util.ArrayList<>();
    for (int i = 0; i < nb; i++) suite.add(geste + "_" + (i < 10 ? "0" : "") + i);
    for (int i = 0; i < 28; i++) suite.add(i == 20 ? "repos_01" : "repos_00");
    for (String s : suite) { int r = img(c, s); if (r == 0) continue; RemoteViews f = new RemoteViews(c.getPackageName(), R.layout.widget_image); f.setImageViewResource(R.id.image, r); v.addView(R.id.buste, f); }
  }

  private static String dernier = ""; private static long dernierQuand;
  static void actualiser(Context c) { actualiser(c, false); }
  /** Au plus une mise à jour par minute si rien ne change : le lanceur redémarre l'animation à chaque fois. */
  static synchronized void actualiser(Context c, boolean force) {
    try {
      AppWidgetManager m = AppWidgetManager.getInstance(c);
      int[] moyens = m.getAppWidgetIds(new ComponentName(c, Moyen.class)), grands = m.getAppWidgetIds(new ComponentName(c, Grand.class));
      if (moyens.length + grands.length == 0) return;
      long t = System.currentTimeMillis();
      String cle = contenu(c)[0] + coursCourts(c);
      if (!force && cle.equals(dernier) && t - dernierQuand < 600000) return;
      dernier = cle; dernierQuand = t;
      if (moyens.length > 0) m.updateAppWidget(moyens, vue(c, false));
      if (grands.length > 0) m.updateAppWidget(grands, vue(c, true));
    } catch (Exception e) { android.util.Log.w("Balthazar", "widget : " + e); }
  }
  /** Bulle, geste et nombre d'images : alerte de moins de six heures, puis rappel du jour, puis « rien de neuf ». */
  static String[] contenu(Context c) {
    long t = System.currentTimeMillis(); JSONArray a = Alertes.liste(c); JSONObject al = a.length() > 0 ? a.optJSONObject(0) : null, rp = Rappels.prochainAujourdhui(c);
    if (al != null && t - al.optLong("quand") < 6 * 3600000L && !"Rappel".equals(al.optString("source"))) return new String[] { court(al.optString("texte")), "alerte", "7" };
    JSONArray ag = Agenda.aujourdhui(c);
    for (int i = 0; i < ag.length(); i++) { JSONObject e = ag.optJSONObject(i); if (Agenda.instant(e) > t) return new String[] { "Aujourd’hui à " + Avis.heure(Agenda.instant(e)) + " : " + Agenda.court(e) + ".", "presente", "7" }; }
    if (rp != null) return new String[] { "Rappel à " + Avis.heure(rp.optLong("quand")) + " : " + court(rp.optString("texte")), "mainsurcoeur", "4" };
    return new String[] { "Rien de neuf à signaler.", "salut", "8" };
  }
  /** Vue complète d'un widget ; sert aussi à l'essai, qui l'affiche dans l'application. */
  static RemoteViews vue(Context c, boolean grand) {
    String[] k = contenu(c); String cours = coursCourts(c); long t = System.currentTimeMillis();
    Intent i = new Intent(c, Accueil.class).setAction("widget").putExtra("presenter", k[0] + (cours.isEmpty() ? "" : " " + cours.replace("  ·  ", ", ") + ".")).putExtra("jeton", Avis.jeton(c)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    RemoteViews v = new RemoteViews(c.getPackageName(), grand ? R.layout.widget_grand : R.layout.widget_moyen);
    buste(c, v, k[1], Integer.parseInt(k[2]));
    v.setTextViewText(R.id.bulle, k[0]); v.setTextViewText(R.id.cours, cours.isEmpty() ? "Cours non lus pour l’instant" : cours);
    v.setTextViewText(R.id.heure, "Mis à jour à " + Avis.heure(t));
    v.setOnClickPendingIntent(R.id.racine, PendingIntent.getActivity(c, 51, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
    return v;
  }
  private static String court(String s) { s = Alertes.corps(s).split("\n", 2)[0].trim(); return s.length() > 140 ? s.substring(0, 139) + "…" : s; }
  /** Dernière lecture des cours gardée par Cours : pourcentages seulement. */
  static String coursCourts(Context c) {
    try {
      JSONArray l = new JSONObject(c.getSharedPreferences("balthazar", Context.MODE_PRIVATE).getString("cours_widget", "{}")).optJSONArray("cours"); StringBuilder b = new StringBuilder();
      for (int i = 0; l != null && i < l.length(); i++) { JSONObject q = l.getJSONObject(i); b.append(i > 0 ? "  ·  " : "").append(q.optString("nom")).append(" ").append(Avis.pct(q.optDouble("variation"))); }
      return b.toString();
    } catch (Exception e) { return ""; }
  }
}
