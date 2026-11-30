package fr.balthazar.compagnon;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONArray;
import org.json.JSONObject;

/** Historiques et recherche de valeurs (Yahoo Finance, gratuit, sans compte), liste suivie et seuils, gardés sur le téléphone. Aucun point n'est inventé. */
final class Marches {
  static final String SOURCE = "Yahoo Finance";
  private static final Map<String, Object[]> CACHE = new ConcurrentHashMap<>();
  static volatile long dernierSucces, dernierEchec; static volatile String erreur = ""; static final AtomicInteger REQUETES = new AtomicInteger();
  /** Période affichée, plage et pas demandés. */
  private static final String[][] PERIODES = { { "1j", "1d", "5m" }, { "5j", "5d", "15m" }, { "1m", "1mo", "60m" }, { "6m", "6mo", "1d" }, { "1a", "1y", "1d" }, { "5a", "5y", "1wk" }, { "tout", "max", "1wk" } };
  static final String DEFAUT = "[{\"symbole\":\"NVDA\",\"nom\":\"NVIDIA\",\"possede\":true},{\"symbole\":\"ANT\",\"nom\":\"Anthropic\",\"possede\":true},"
    + "{\"symbole\":\"PSP5.PA\",\"nom\":\"Amundi PEA S&P 500\",\"possede\":true},{\"symbole\":\"^GSPC\",\"nom\":\"S&P 500\",\"possede\":false}]";

  private Marches() { }

  static String http(String u) throws Exception {
    REQUETES.incrementAndGet();
    HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
    c.setConnectTimeout(8000); c.setReadTimeout(10000);
    c.setRequestProperty("User-Agent", "Mozilla/5.0 (compatible; BalthazarVeille/1.0; usage personnel)"); c.setRequestProperty("Accept", "application/json");
    try {
      if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
      ByteArrayOutputStream o = new ByteArrayOutputStream(); InputStream i = c.getInputStream(); byte[] b = new byte[16384];
      for (int n; (n = i.read(b)) > 0;) { o.write(b, 0, n); if (o.size() > 3000000) throw new Exception("réponse trop longue"); }
      return o.toString("UTF-8");
    } finally { c.disconnect(); }
  }
  private static String enc(String s) { try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return ""; } }
  private static void num(JSONObject o, String k, double v) throws Exception { if (!Double.isNaN(v) && !Double.isInfinite(v)) o.put(k, v); }

  /** Historique d'une valeur. Le jour est gardé vingt secondes, le reste dix minutes ; en cas d'échec, la dernière lecture est rendue marquée « perime ». */
  static JSONObject historique(String sym, String per) {
    String[] p = PERIODES[0]; for (String[] x : PERIODES) if (x[0].equals(per)) p = x;
    String cle = sym + "|" + p[0]; Object[] x = CACHE.get(cle); long ttl = p[0].equals("1j") ? 20000 : 600000, t = System.currentTimeMillis();
    if (x != null && t - (long) x[0] < ttl) return (JSONObject) x[1];
    try {
      JSONObject r = lire(sym, p[1], p[2]);
      if (r.getJSONArray("t").length() < 12 && !p[2].endsWith("m")) r = lire(sym, p[1], "1d");
      r.put("periode", p[0]); CACHE.put(cle, new Object[] { t, r }); dernierSucces = t; return r;
    } catch (Exception e) {
      dernierEchec = t; erreur = sym + " : " + e.getMessage();
      try { return x != null ? new JSONObject(x[1].toString()).put("perime", true) : new JSONObject().put("symbole", sym).put("erreur", "Données indisponibles (" + e.getMessage() + ")."); } catch (Exception ignore) { return new JSONObject(); }
    }
  }
  private static JSONObject lire(String sym, String range, String iv) throws Exception {
    JSONObject res = new JSONObject(http("https://query1.finance.yahoo.com/v8/finance/chart/" + enc(sym) + "?range=" + range + "&interval=" + iv)).getJSONObject("chart").getJSONArray("result").getJSONObject(0);
    JSONObject m = res.getJSONObject("meta"), q = res.getJSONObject("indicators").getJSONArray("quote").getJSONObject(0);
    JSONArray ts = res.optJSONArray("timestamp"), T = new JSONArray(), O = new JSONArray(), H = new JSONArray(), L = new JSONArray(), C = new JSONArray(), V = new JSONArray();
    JSONArray o = q.optJSONArray("open"), h = q.optJSONArray("high"), l = q.optJSONArray("low"), c = q.optJSONArray("close"), v = q.optJSONArray("volume");
    for (int i = 0; ts != null && c != null && i < ts.length(); i++) {
      if (c.isNull(i)) continue;
      double fe = c.getDouble(i);
      T.put(ts.getLong(i) * 1000); C.put(fe);
      O.put(o == null || o.isNull(i) ? fe : o.getDouble(i)); H.put(h == null || h.isNull(i) ? fe : h.getDouble(i)); L.put(l == null || l.isNull(i) ? fe : l.getDouble(i)); V.put(v == null || v.isNull(i) ? 0 : v.getLong(i));
    }
    JSONObject r = new JSONObject().put("symbole", m.optString("symbol", sym)).put("nom", m.optString("shortName", m.optString("longName", sym))).put("devise", m.optString("currency"))
      .put("place", m.optString("fullExchangeName", m.optString("exchangeName"))).put("type", m.optString("instrumentType")).put("heure", m.optLong("regularMarketTime") * 1000)
      .put("fuseau", m.optString("exchangeTimezoneName")).put("source", SOURCE).put("lu", System.currentTimeMillis()).put("t", T).put("o", O).put("h", H).put("l", L).put("c", C).put("v", V);
    num(r, "prix", m.optDouble("regularMarketPrice"));
    num(r, "veille", range.equals("1d") ? m.optDouble("previousClose", m.optDouble("chartPreviousClose")) : m.optDouble("chartPreviousClose"));
    JSONObject tp = m.optJSONObject("currentTradingPeriod"); JSONObject reg = tp == null ? null : tp.optJSONObject("regular");
    if (reg != null) r.put("seance_debut", reg.optLong("start") * 1000).put("seance_fin", reg.optLong("end") * 1000);
    return r;
  }

  /** Recherche par nom ou symbole : actions, ETF, indices, devises, cryptomonnaies. */
  static JSONArray chercher(String q) throws Exception {
    JSONArray l = new JSONObject(http("https://query2.finance.yahoo.com/v1/finance/search?q=" + enc(q) + "&quotesCount=8&newsCount=0&lang=fr-FR&region=FR")).optJSONArray("quotes"), r = new JSONArray();
    for (int i = 0; l != null && i < l.length(); i++) {
      JSONObject x = l.getJSONObject(i); String ty = x.optString("quoteType");
      if (!ty.matches("EQUITY|ETF|INDEX|CURRENCY|CRYPTOCURRENCY|MUTUALFUND|FUTURE")) continue;
      r.put(new JSONObject().put("symbole", x.optString("symbol")).put("nom", x.optString("shortname", x.optString("longname", x.optString("symbol")))).put("place", x.optString("exchDisp")).put("type", ty));
    }
    return r;
  }

  // ---------------------------------------------------------------- liste suivie et seuils, sur le téléphone seulement
  private static SharedPreferences pr(Context c) { return c.getSharedPreferences("marches", Context.MODE_PRIVATE); }
  static String liste(Context c) { return pr(c).getString("liste", DEFAUT); }
  static void listeMettre(Context c, String j) {
    try {
      JSONArray l = new JSONArray(j), r = new JSONArray();
      for (int i = 0; i < l.length() && r.length() < 30; i++) {
        JSONObject x = l.getJSONObject(i); String s = x.optString("symbole");
        if (!s.matches("[A-Za-z0-9.^=\\-]{1,20}")) continue;
        JSONObject y = new JSONObject().put("symbole", s).put("nom", x.optString("nom", s).substring(0, Math.min(60, x.optString("nom", s).length()))).put("possede", x.optBoolean("possede"));
        if (x.optDouble("revient", 0) > 0) y.put("revient", x.getDouble("revient"));
        r.put(y);
      }
      pr(c).edit().putString("liste", r.toString()).apply();
    } catch (Exception ignore) { }
  }
  static JSONArray seuils(Context c) { try { return new JSONArray(pr(c).getString("seuils", "[]")); } catch (Exception e) { return new JSONArray(); } }
  static void seuilsMettre(Context c, JSONArray l) { pr(c).edit().putString("seuils", l.toString()).apply(); }
  /** Seuil à usage unique. Refusé s'il est déjà atteint : il ne dirait rien de neuf. */
  static String seuilAjouter(Context c, JSONObject s) {
    try {
      String sym = s.getString("symbole"), sens = "sous".equals(s.optString("sens")) ? "sous" : "dessus"; double niveau = s.getDouble("prix");
      if (!sym.matches("[A-Za-z0-9.^=\\-]{1,20}") || !(niveau > 0)) return "Seuil illisible.";
      JSONObject h = historique(sym, "1j"); double p = h.optDouble("prix"); String nom = s.optString("nom", sym), u = Avis.unite(h);
      if (p > 0 && (sens.equals("sous") ? p <= niveau : p >= niveau)) return nom + " est déjà " + (sens.equals("sous") ? "sous " : "au-dessus de ") + Avis.nombre(niveau) + u + " (" + Avis.nombre(p) + u + "). Aucun seuil créé.";
      JSONArray l = seuils(c);
      l.put(new JSONObject().put("id", "s" + System.currentTimeMillis()).put("symbole", sym).put("nom", nom).put("sens", sens).put("prix", niveau).put("cree", System.currentTimeMillis()));
      seuilsMettre(c, l);
      Veilleur.demarrer(c);
      return "C’est noté : je vous préviens une fois si " + nom + " passe " + (sens.equals("sous") ? "sous " : "au-dessus de ") + Avis.nombre(niveau) + u + "." + (p > 0 ? " Cours actuel : " + Avis.nombre(p) + u + "." : "")
        + (Veilleur.ouvert(System.currentTimeMillis()) ? "" : " La surveillance reprendra à l’ouverture.");
    } catch (Exception e) { return "Seuil illisible."; }
  }
  static void seuilRetirer(Context c, String id) {
    JSONArray l = seuils(c), r = new JSONArray();
    for (int i = 0; i < l.length(); i++) if (!id.equals(l.optJSONObject(i).optString("id"))) r.put(l.optJSONObject(i));
    seuilsMettre(c, r);
  }
}
