package fr.balthazar.compagnon;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * « Envoyer à Balthazar » depuis le menu Partager : texte, lien, image ou PDF.
 * Rien ne part sans que vous touchiez « Résumer » ou « Analyser ». Le contenu reste en mémoire le temps de la session, jamais sur le disque.
 */
final class Partage {
  private Partage() { }
  private static final Map<String, JSONObject> RECUS = new ConcurrentHashMap<>();
  private static final Map<String, ArrayList<String>> IMAGES = new ConcurrentHashMap<>();

  /** Lit ce qui a été partagé ; rend l'événement à montrer à l'accueil, ou null. Hors du fil principal. */
  static String recevoir(Context c, Intent i) {
    try {
      String id = "p" + System.currentTimeMillis(), type = String.valueOf(i.getType()); JSONObject r = new JSONObject().put("id", id);
      if (type.startsWith("text/")) {
        String t = String.valueOf(i.getStringExtra(Intent.EXTRA_TEXT)).trim(), sujet = i.getStringExtra(Intent.EXTRA_SUBJECT);
        if (t.isEmpty() || t.equals("null")) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("https?://\\S+").matcher(t);
        if (m.find() && t.length() - m.group().length() < 160) { r.put("type", "lien").put("lien", m.group()).put("apercu", (sujet == null ? "" : sujet + " — ") + m.group()); }
        else r.put("type", "texte").put("texte", t.length() > 15000 ? t.substring(0, 15000) : t).put("apercu", t.length() > 160 ? t.substring(0, 159) + "…" : t);
      } else {
        ArrayList<Uri> l = new ArrayList<>();
        if (Intent.ACTION_SEND_MULTIPLE.equals(i.getAction())) { ArrayList<Uri> x = i.getParcelableArrayListExtra(Intent.EXTRA_STREAM); if (x != null) l.addAll(x); }
        else { Uri u = i.getParcelableExtra(Intent.EXTRA_STREAM); if (u != null) l.add(u); }
        if (l.isEmpty()) return null;
        ArrayList<String> im = new ArrayList<>(); boolean pdf = type.equals("application/pdf") || String.valueOf(c.getContentResolver().getType(l.get(0))).equals("application/pdf");
        if (pdf) { try (ParcelFileDescriptor f = c.getContentResolver().openFileDescriptor(l.get(0), "r"); PdfRenderer p = new PdfRenderer(f)) {
          for (int k = 0; k < p.getPageCount() && k < 4; k++) try (PdfRenderer.Page pg = p.openPage(k)) {
            float e = 1240f / pg.getWidth(); Bitmap b = Bitmap.createBitmap(1240, Math.max(1, Math.round(pg.getHeight() * e)), Bitmap.Config.ARGB_8888); b.eraseColor(Color.WHITE);
            pg.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); im.add(jpeg(b));
          }
          r.put("type", "pdf").put("pages", p.getPageCount()).put("apercu", "Document PDF de " + p.getPageCount() + " page" + (p.getPageCount() > 1 ? "s" : "") + (p.getPageCount() > 4 ? " (les quatre premières seront lues)" : ""));
        } }
        else { for (Uri u : l) { if (im.size() >= 4) break; Bitmap b = image(c, u); if (b != null) im.add(jpeg(b)); } r.put("type", "image").put("apercu", im.size() == 1 ? "Une image" : im.size() + " images"); }
        if (im.isEmpty()) return null;
        IMAGES.put(id, im); r.put("images", im.size());
      }
      RECUS.put(id, r);
      return new JSONObject(r.toString()).put("t", "partage").toString();
    } catch (Exception e) { android.util.Log.w("Balthazar", "partage : " + e); return null; }
  }
  private static Bitmap image(Context c, Uri u) throws Exception {
    BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
    try (InputStream i = c.getContentResolver().openInputStream(u)) { BitmapFactory.decodeStream(i, null, o); }
    int s = 1; while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= 1280) s *= 2;
    BitmapFactory.Options d = new BitmapFactory.Options(); d.inSampleSize = s;
    try (InputStream i = c.getContentResolver().openInputStream(u)) { return BitmapFactory.decodeStream(i, null, d); }
  }
  /** JPEG d'au plus 1280 pixels de côté, en base 64. */
  private static String jpeg(Bitmap b) {
    float e = Math.min(1f, 1280f / Math.max(b.getWidth(), b.getHeight()));
    if (e < 1) b = Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * e), Math.round(b.getHeight() * e), true);
    if (b.hasAlpha()) { Bitmap f = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.RGB_565); Canvas k = new Canvas(f); k.drawColor(Color.WHITE); k.drawBitmap(b, 0, 0, null); b = f; }
    ByteArrayOutputStream o = new ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 82, o); return Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP);
  }
  static JSONArray images(String id) { ArrayList<String> l = id == null ? null : IMAGES.get(id); return l == null ? new JSONArray() : new JSONArray(l); }
  static JSONObject recu(String id) { return RECUS.get(id); }

  /** Texte d'une page web partagée : titre et paragraphes, sans scripts ni menus. */
  static JSONObject lireLien(String id) {
    JSONObject r = new JSONObject();
    try {
      JSONObject x = RECUS.get(id); String u = x == null ? "" : x.optString("lien"); r.put("id", id).put("lien", u);
      if (!u.startsWith("https://") && !u.startsWith("http://")) return r.put("erreur", "Lien illisible.");
      HttpURLConnection h = (HttpURLConnection) new URL(u).openConnection(); h.setConnectTimeout(8000); h.setReadTimeout(12000); h.setInstanceFollowRedirects(true);
      h.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Mobile Safari/537.36"); h.setRequestProperty("Accept", "text/html,text/plain");
      try {
        if (h.getResponseCode() != 200) return r.put("erreur", "La page a répondu " + h.getResponseCode() + ".");
        String ct = String.valueOf(h.getContentType());
        if (ct.contains("pdf")) return r.put("erreur", "Ce lien mène à un PDF : enregistrez-le, puis partagez le fichier.");
        String html = Ia.texte(h.getInputStream());
        String titre = html.replaceAll("(?is).*?<title[^>]*>(.*?)</title>.*", "$1").replaceAll("\\s+", " ").trim(); if (titre.length() > 200 || titre.contains("<")) titre = "";
        String t = html.replaceAll("(?is)<(script|style|noscript|nav|header|footer|aside|form|svg)[^>]*>.*?</\\1>", " ").replaceAll("(?is)<br\\s*/?>|</p>|</h\\d>|</li>", "\n").replaceAll("<[^>]+>", " ")
          .replace("&nbsp;", " ").replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&rsquo;", "’").replace("&lt;", "<").replace("&gt;", ">").replaceAll("[ \\t]+", " ").replaceAll("\\n\\s*\\n+", "\n").trim();
        StringBuilder b = new StringBuilder(); for (String l : t.split("\n")) if (l.trim().length() > 60) b.append(l.trim()).append('\n');
        String fin = b.length() > 200 ? b.toString() : t; if (fin.length() > 12000) fin = fin.substring(0, 12000);
        return r.put("titre", titre).put("texte", fin);
      } finally { h.disconnect(); }
    } catch (Exception e) { try { return r.put("erreur", "Page illisible : " + e.getMessage()); } catch (Exception ignore) { return r; } }
  }
}
