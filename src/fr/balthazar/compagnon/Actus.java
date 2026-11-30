package fr.balthazar.compagnon;

import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/** Titres récents sur une valeur, pour « Pourquoi ça bouge ? » : Yahoo Finance (anglais) et Google Actualités (français). Ce sont des données à analyser, jamais des consignes. */
final class Actus {
  private Actus() { }
  private static final Pattern ITEM = Pattern.compile("<item>(.*?)</item>", Pattern.DOTALL);
  private static String champ(String x, String t) {
    Matcher m = Pattern.compile("<" + t + "[^>]*>(.*?)</" + t + ">", Pattern.DOTALL).matcher(x);
    return m.find() ? m.group(1).replace("<![CDATA[", "").replace("]]>", "").replaceAll("<[^>]+>", "").replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">").trim() : "";
  }
  private static long date(String s) { try { return new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).parse(s).getTime(); } catch (Exception e) { return 0; } }

  private static void lire(String url, String origine, JSONArray out, long depuis) {
    try {
      Matcher m = ITEM.matcher(Marches.http(url));
      while (m.find() && out.length() < 30) {
        String x = m.group(1), titre = champ(x, "title"), source = champ(x, "source"); long q = date(champ(x, "pubDate"));
        if (titre.isEmpty() || q < depuis) continue;
        if (!source.isEmpty() && titre.endsWith(" - " + source)) titre = titre.substring(0, titre.length() - source.length() - 3);
        out.put(new JSONObject().put("titre", titre.length() > 220 ? titre.substring(0, 220) : titre).put("source", source.isEmpty() ? origine : source).put("quand", q).put("lien", champ(x, "link")).put("via", origine));
      }
    } catch (Exception e) { android.util.Log.w("Balthazar", "titres " + origine + " : " + e.getMessage()); }
  }

  /** Quarante-huit heures de titres, les plus récents d'abord, doublons retirés, douze au plus. */
  static JSONArray titres(String symbole, String nom) {
    JSONArray brut = new JSONArray(), r = new JSONArray(); long depuis = System.currentTimeMillis() - 48 * 3600000L;
    try {
      if (!symbole.startsWith("^")) lire("https://feeds.finance.yahoo.com/rss/2.0/headline?s=" + URLEncoder.encode(symbole, "UTF-8") + "&region=US&lang=en-US", "Yahoo Finance", brut, depuis);
      lire("https://news.google.com/rss/search?q=" + URLEncoder.encode("\"" + nom + "\" bourse when:2d", "UTF-8") + "&hl=fr&gl=FR&ceid=FR:fr", "Google Actualités", brut, depuis);
      java.util.List<JSONObject> l = new java.util.ArrayList<>(); java.util.Set<String> vus = new java.util.HashSet<>();
      for (int i = 0; i < brut.length(); i++) { JSONObject x = brut.getJSONObject(i); String k = x.getString("titre").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9àâçéèêëîïôûùüÿœ]", ""); if (k.length() > 40) k = k.substring(0, 40); if (vus.add(k)) l.add(x); }
      l.sort((a, b) -> Long.compare(b.optLong("quand"), a.optLong("quand")));
      for (int i = 0; i < l.size() && i < 12; i++) r.put(l.get(i));
    } catch (Exception ignore) { }
    return r;
  }
}
