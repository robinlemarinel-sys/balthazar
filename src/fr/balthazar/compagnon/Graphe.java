package fr.balthazar.compagnon;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import org.json.JSONArray;
import org.json.JSONObject;

/** Graphique dessiné par le téléphone pour les notifications : cours, clôture de la veille, heure de la dernière donnée et source. */
final class Graphe {
  private static final int FOND = 0xFF0D1120, GRILLE = 0xFF262D42, TEXTE = 0xFFECE6DB, DISCRET = 0xFFA3ADC2, HAUSSE = 0xFF6FD6A0, BAISSE = 0xFFFF8678;

  private Graphe() { }

  static Bitmap dessiner(JSONObject h, int w, int ht) throws Exception {
    JSONArray t = h.getJSONArray("t"), c = h.getJSONArray("c"); int n = c.length();
    double veille = h.optDouble("veille", Double.NaN), dernier = c.getDouble(n - 1), ref = Double.isNaN(veille) ? c.getDouble(0) : veille, lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
    for (int i = 0; i < n; i++) { lo = Math.min(lo, c.getDouble(i)); hi = Math.max(hi, c.getDouble(i)); }
    if (!Double.isNaN(veille) && veille > lo * .9 && veille < hi * 1.1) { lo = Math.min(lo, veille); hi = Math.max(hi, veille); }
    double marge = Math.max((hi - lo) * .08, hi * .001); lo -= marge; hi += marge;
    Bitmap b = Bitmap.createBitmap(w, ht, Bitmap.Config.RGB_565); Canvas k = new Canvas(b); k.drawColor(FOND);
    Paint titre = new Paint(Paint.ANTI_ALIAS_FLAG), petit = new Paint(Paint.ANTI_ALIAS_FLAG), trait = new Paint(Paint.ANTI_ALIAS_FLAG);
    titre.setColor(TEXTE); titre.setTextSize(ht * .085f); titre.setTypeface(Typeface.DEFAULT_BOLD);
    petit.setColor(DISCRET); petit.setTextSize(ht * .052f);
    float g = w * .03f, d = w * .15f, haut = ht * .2f, bas = ht * .86f;
    String u = Avis.unite(h); double var = (dernier / ref - 1) * 100; int couleur = var >= 0 ? HAUSSE : BAISSE;
    k.drawText(h.optString("nom", h.optString("symbole")) + "   " + Avis.nombre(h.optDouble("prix", dernier)) + u + "   " + Avis.pct(var), g, ht * .11f, titre);
    trait.setColor(GRILLE); trait.setStrokeWidth(2);
    for (int i = 0; i <= 3; i++) { float y = haut + (bas - haut) * i / 3; k.drawLine(g, y, w - d, y, trait); k.drawText(Avis.nombre(hi - (hi - lo) * i / 3), w - d + 10, y + petit.getTextSize() * .35f, petit); }
    if (!Double.isNaN(veille)) {
      Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(DISCRET); p.setStrokeWidth(2); p.setPathEffect(new DashPathEffect(new float[] { 10, 8 }, 0));
      float y = (float) (bas - (veille - lo) / (hi - lo) * (bas - haut)); k.drawLine(g, y, w - d, y, p);
    }
    Path ligne = new Path(), aire = new Path();
    for (int i = 0; i < n; i++) {
      float x = g + (w - d - g) * (n == 1 ? 1 : i / (float) (n - 1)), y = (float) (bas - (c.getDouble(i) - lo) / (hi - lo) * (bas - haut));
      if (i == 0) { ligne.moveTo(x, y); aire.moveTo(x, bas); } ligne.lineTo(x, y); aire.lineTo(x, y);
      if (i == n - 1) { aire.lineTo(x, bas); aire.close(); }
    }
    Paint remplir = new Paint(Paint.ANTI_ALIAS_FLAG); remplir.setColor((couleur & 0x00FFFFFF) | 0x26000000); k.drawPath(aire, remplir);
    Paint courbe = new Paint(Paint.ANTI_ALIAS_FLAG); courbe.setColor(couleur); courbe.setStrokeWidth(4); courbe.setStyle(Paint.Style.STROKE); courbe.setStrokeJoin(Paint.Join.ROUND); k.drawPath(ligne, courbe);
    k.drawText(Avis.heure(t.getLong(0)), g, ht * .95f, petit);
    String fin = "Dernière donnée " + Avis.heure(h.optLong("heure", t.getLong(n - 1))) + " (Paris) · " + h.optString("source"); k.drawText(fin, w - d - petit.measureText(fin), ht * .95f, petit);
    return b;
  }
  /** Barres horizontales de performance (bilan) : vert en hausse, rouge en baisse, valeur écrite au bout de chaque barre. */
  static Bitmap barres(JSONArray l, String titre, int w, int ht) throws Exception {
    Bitmap b = Bitmap.createBitmap(w, ht, Bitmap.Config.RGB_565); Canvas k = new Canvas(b); k.drawColor(FOND);
    Paint t = new Paint(Paint.ANTI_ALIAS_FLAG), p = new Paint(Paint.ANTI_ALIAS_FLAG), z = new Paint(); t.setColor(TEXTE); t.setTextSize(ht * .06f); z.setColor(GRILLE); z.setStrokeWidth(2);
    Paint gros = new Paint(t); gros.setTextSize(ht * .08f); gros.setTypeface(Typeface.DEFAULT_BOLD); k.drawText(titre, w * .03f, ht * .11f, gros);
    int n = Math.min(l.length(), 8); double m = .5; for (int i = 0; i < n; i++) m = Math.max(m, Math.abs(l.getJSONObject(i).getDouble("v")));
    float g = w * .30f, d = w * .97f, x0 = g + (d - g) / 2, haut = ht * .18f, pas = (ht * .95f - haut) / Math.max(1, n);
    k.drawLine(x0, haut - 4, x0, haut + pas * n, z);
    for (int i = 0; i < n; i++) {
      JSONObject o = l.getJSONObject(i); double v = o.getDouble("v"); float y = haut + pas * i, hb = Math.min(pas * .62f, ht * .07f), lg = (float) (v / m * (d - g) / 2 * .78);
      p.setColor(v >= 0 ? HAUSSE : BAISSE); k.drawRoundRect(Math.min(x0, x0 + lg), y + (pas - hb) / 2, Math.max(x0, x0 + lg), y + (pas + hb) / 2, 6, 6, p);
      String nom = o.optString("nom"); if (nom.length() > 16) nom = nom.substring(0, 15) + "…";
      k.drawText(nom, w * .03f, y + pas / 2 + t.getTextSize() * .35f, t);
      String s = Avis.pct(v); float tx = v >= 0 ? x0 + lg + 8 : x0 + lg - 8 - t.measureText(s); k.drawText(s, Math.max(g, Math.min(d - t.measureText(s), tx)), y + pas / 2 + t.getTextSize() * .35f, t);
    }
    return b;
  }
  /** Vignette carrée pour la notification repliée. */
  static Bitmap vignette(Bitmap b) { int s = Math.min(b.getWidth(), b.getHeight()); return Bitmap.createScaledBitmap(Bitmap.createBitmap(b, (b.getWidth() - s) / 2, 0, s, s), 192, 192, true); }
}
