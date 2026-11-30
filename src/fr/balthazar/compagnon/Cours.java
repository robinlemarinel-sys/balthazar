package fr.balthazar.compagnon;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** Cours du moment, lus par le téléphone : CNBC pour les trois actifs, Nasdaq en contrôle pour les deux actions. Aucun cours n'est déduit. */
final class Cours {
  private static final String[][] ACTIFS = { { "nvda", "NVDA", "NVDA" }, { "anthropic", "ANT", "ANT" }, { "sp500", ".SPX", "S&P 500" } };
  /** Contexte de l'application, pour garder la dernière lecture à l'intention du widget. */
  static volatile android.content.Context appli;
  private static JSONObject dernier; private static long lu, psp5Lu, psp5Heure; private static double psp5;

  private Cours() { }

  private static String http(String u) throws Exception {
    HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
    c.setConnectTimeout(8000); c.setReadTimeout(8000);
    c.setRequestProperty("User-Agent", "Mozilla/5.0 (compatible; BalthazarVeille/1.0; usage personnel)");
    c.setRequestProperty("Accept", "application/json");
    try {
      if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
      ByteArrayOutputStream o = new ByteArrayOutputStream(); InputStream i = c.getInputStream(); byte[] b = new byte[8192];
      for (int n; (n = i.read(b)) > 0 && o.size() < 400000;) o.write(b, 0, n);
      return o.toString("UTF-8");
    } finally { c.disconnect(); }
  }
  private static double nb(String s) {
    try { return Double.parseDouble(s.replaceAll("[^0-9.\\-]", "")); } catch (Exception e) { return Double.NaN; }
  }
  private static String phase(String s) {
    return "REG_MKT".equals(s) ? "séance" : "PRE_MKT".equals(s) ? "pré-marché" : "POST_MKT".equals(s) ? "après clôture" : "fermé";
  }

  /** Appelé hors du fil principal. Réponse gardée quinze secondes. */
  static synchronized JSONObject lire() {
    if (dernier != null && System.currentTimeMillis() - lu < 15000) return dernier;
    JSONObject r = new JSONObject();
    try {
      r.put("lu", System.currentTimeMillis());
      JSONArray out = new JSONArray(), l = new JSONObject(http("https://quote.cnbc.com/quote-html-webservice/restQuote/symbolType/symbol?symbols=NVDA%7CANT%7C.SPX%7CEUR%3D&requestMethod=itv&noform=1&partnerId=2&fund=1&exthrs=1&output=json"))
        .getJSONObject("FormattedQuoteResult").getJSONArray("FormattedQuote");
      for (String[] a : ACTIFS) for (int i = 0; i < l.length(); i++) {
        JSONObject q = l.getJSONObject(i);
        if (!a[1].equals(q.optString("symbol"))) continue;
        double p = nb(q.optString("last")), v = nb(q.optString("previous_day_closing"));
        if (!(p > 0) || !(v > 0)) continue;
        JSONObject o = new JSONObject().put("cle", a[0]).put("nom", a[2]).put("prix", p).put("veille", v).put("variation", Math.round((p / v - 1) * 10000) / 100.0)
          .put("heure", q.optString("last_time", q.optString("last_timedate"))).put("phase", phase(q.optString("curmktstatus"))).put("temps_reel", "true".equals(q.optString("realTime"))).put("source", "CNBC");
        JSONObject e = q.optJSONObject("ExtendedMktQuote");
        if (e != null && e.optString("last").length() > 0) o.put("hors_seance", new JSONObject().put("phase", phase(e.optString("type"))).put("prix", nb(e.optString("last"))).put("heure", e.optString("last_time", e.optString("last_timedate"))));
        if (!a[0].equals("sp500")) try {
          JSONObject d = new JSONObject(http("https://api.nasdaq.com/api/quote/" + a[1] + "/info?assetclass=stocks")).getJSONObject("data").getJSONObject("primaryData");
          double c = nb(d.optString("lastSalePrice"));
          if (c > 0) o.put("controle", new JSONObject().put("source", "Nasdaq").put("prix", c).put("temps_reel", d.optBoolean("isRealTime")).put("ecart_pct", Math.round(Math.abs(p / c - 1) * 10000) / 100.0));
        } catch (Exception ignore) { }
        out.put(o);
      }
      for (int i = 0; i < l.length(); i++) if ("EUR=".equals(l.getJSONObject(i).optString("symbol"))) { double v = nb(l.getJSONObject(i).optString("last")); if (v > .5 && v < 2) r.put("eurusd", v); double w = nb(l.getJSONObject(i).optString("previous_day_closing")); if (w > .5 && w < 2) r.put("eurusd_veille", w); }
      if (System.currentTimeMillis() - psp5Lu > 300000) try { JSONObject m = new JSONObject(http("https://query1.finance.yahoo.com/v8/finance/chart/PSP5.PA?interval=1d&range=1d")).getJSONObject("chart").getJSONArray("result").getJSONObject(0).getJSONObject("meta"); psp5 = m.getDouble("regularMarketPrice"); psp5Heure = m.getLong("regularMarketTime") * 1000; psp5Lu = System.currentTimeMillis(); } catch (Exception ignore) { }
      if (psp5 > 0) r.put("psp5", psp5).put("psp5_heure", psp5Heure);
      r.put("cours", out);
      dernier = r; lu = System.currentTimeMillis();
      if (out.length() > 0 && appli != null) { appli.getSharedPreferences("balthazar", 0).edit().putString("cours_widget", r.toString()).apply(); Widget.actualiser(appli); }
    } catch (Exception e) {
      try { r.put("erreur", String.valueOf(e.getMessage()).toLowerCase(Locale.FRENCH)); if (dernier != null) r.put("dernier", dernier); } catch (Exception ignore) { }
    }
    return r;
  }
}
