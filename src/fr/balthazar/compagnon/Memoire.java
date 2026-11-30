package fr.balthazar.compagnon;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.JsonReader;
import android.util.JsonToken;
import java.io.BufferedInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.json.JSONArray;
import org.json.JSONObject;

/** Historique importé par l'utilisateur (export ChatGPT ou Claude), indexé et cherché sur ce téléphone seulement. */
final class Memoire extends SQLiteOpenHelper {
  private static Memoire seule;
  static synchronized Memoire de(Context c) { if (seule == null) seule = new Memoire(c.getApplicationContext()); return seule; }
  private Memoire(Context c) { super(c, "historique.db", null, 1); }
  @Override public void onCreate(SQLiteDatabase d) { d.execSQL("CREATE VIRTUAL TABLE m USING fts4(titre, texte, qui, quand, source, notindexed=qui, notindexed=quand, notindexed=source, tokenize=unicode61 \"remove_diacritics=1\")"); d.execSQL("CREATE TABLE vu(cle TEXT PRIMARY KEY)"); }
  @Override public void onUpgrade(SQLiteDatabase d, int a, int b) { }

  interface Avance { void dit(int conversations, int messages); }
  private int conv, mess;

  /** Archive ZIP ou fichier JSON. Rend le nombre de messages ajoutés ; un second import n'ajoute que le nouveau. */
  synchronized int importer(InputStream brut, Avance av) throws Exception {
    conv = mess = 0; BufferedInputStream i = new BufferedInputStream(brut, 65536); i.mark(8); int a = i.read(), b = i.read(); i.reset();
    SQLiteDatabase d = getWritableDatabase(); d.beginTransaction();
    try {
      if (a == 'P' && b == 'K') {
        ZipInputStream z = new ZipInputStream(i); boolean vu = false;
        for (ZipEntry e; (e = z.getNextEntry()) != null;) { String n = e.getName().replaceFirst("^.*/", ""); if (n.startsWith("conversations") && n.endsWith(".json")) { vu = true; lire(d, new FilterInputStream(z) { @Override public void close() { } }, av); } }
        if (!vu) throw new IOException("aucune conversation dans cette archive");
      } else lire(d, i, av);
      d.setTransactionSuccessful();
    } finally { d.endTransaction(); }
    return mess;
  }
  private void lire(SQLiteDatabase d, InputStream i, Avance av) throws Exception {
    JsonReader r = new JsonReader(new InputStreamReader(i, "UTF-8")); r.setLenient(true);
    if (r.peek() != JsonToken.BEGIN_ARRAY) throw new IOException("format inconnu");
    r.beginArray();
    while (r.hasNext()) { Object o = valeur(r, 0); if (o instanceof JSONObject) conversation(d, (JSONObject) o); if (++conv % 25 == 0) av.dit(conv, mess); }
    r.endArray(); av.dit(conv, mess);
  }
  private static Object valeur(JsonReader r, int p) throws Exception {
    if (p > 40) { r.skipValue(); return JSONObject.NULL; }
    switch (r.peek()) {
      case BEGIN_OBJECT: { JSONObject o = new JSONObject(); r.beginObject(); while (r.hasNext()) { String n = r.nextName(); o.put(n, valeur(r, p + 1)); } r.endObject(); return o; }
      case BEGIN_ARRAY: { JSONArray o = new JSONArray(); r.beginArray(); while (r.hasNext()) o.put(valeur(r, p + 1)); r.endArray(); return o; }
      case STRING: return r.nextString();
      case NUMBER: return r.nextString();
      case BOOLEAN: return r.nextBoolean();
      default: r.nextNull(); return JSONObject.NULL;
    }
  }
  private void conversation(SQLiteDatabase d, JSONObject c) {
    JSONObject map = c.optJSONObject("mapping"); JSONArray l = c.optJSONArray("chat_messages");
    String titre = c.optString(map != null ? "title" : "name", "Sans titre");
    if (map != null) for (java.util.Iterator<String> k = map.keys(); k.hasNext();) {
      String id = k.next(); JSONObject n = map.optJSONObject(id), m = n == null ? null : n.optJSONObject("message"); if (m == null) continue;
      JSONObject au = m.optJSONObject("author"), co = m.optJSONObject("content"); String role = au == null ? "" : au.optString("role"); if (!role.equals("user") && !role.equals("assistant") || co == null) continue;
      StringBuilder t = new StringBuilder(); JSONArray ps = co.optJSONArray("parts"); for (int x = 0; ps != null && x < ps.length(); x++) if (ps.opt(x) instanceof String) t.append(ps.optString(x)).append('\n');
      ajouter(d, "g" + id, titre, t.toString(), role.equals("user") ? "vous" : "IA", date(m.optString("create_time", c.optString("create_time"))), "ChatGPT");
    }
    for (int x = 0; l != null && x < l.length(); x++) {
      JSONObject m = l.optJSONObject(x); if (m == null) continue; StringBuilder t = new StringBuilder(m.optString("text")); JSONArray ct = m.optJSONArray("content");
      if (t.length() == 0) for (int y = 0; ct != null && y < ct.length(); y++) { JSONObject b = ct.optJSONObject(y); if (b != null && "text".equals(b.optString("type"))) t.append(b.optString("text")).append('\n'); }
      ajouter(d, "c" + m.optString("uuid", c.optString("uuid") + x), titre, t.toString(), "human".equals(m.optString("sender")) ? "vous" : "IA", m.optString("created_at", c.optString("created_at")).split("T")[0], "Claude");
    }
  }
  private static String date(String s) { try { return new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new java.util.Date((long) (Double.parseDouble(s) * 1000))); } catch (Exception e) { return ""; } }
  private void ajouter(SQLiteDatabase d, String cle, String titre, String texte, String qui, String quand, String source) {
    texte = texte.trim(); if (texte.isEmpty()) return;
    ContentValues u = new ContentValues(); u.put("cle", cle); if (d.insertWithOnConflict("vu", null, u, SQLiteDatabase.CONFLICT_IGNORE) < 0) return;
    ContentValues v = new ContentValues(); v.put("titre", titre); v.put("texte", texte.length() > 6000 ? texte.substring(0, 6000) : texte); v.put("qui", qui); v.put("quand", quand); v.put("source", source); d.insert("m", null, v); mess++;
  }
  int nombre() { try (Cursor c = getReadableDatabase().rawQuery("SELECT count(*) FROM vu", null)) { return c.moveToFirst() ? c.getInt(0) : 0; } }
  synchronized void effacer() { SQLiteDatabase d = getWritableDatabase(); d.execSQL("DELETE FROM m"); d.execSQL("DELETE FROM vu"); d.execSQL("VACUUM"); }

  private static final String VIDES = " pour avec dans plus cette cela avoir etre faire comment pourquoi quand quel quelle quels quelles est-ce nous vous moi mon mes ton tes son ses les des une que qui sur par pas sont mais donc aussi bien tout tous toute peux peut dire ";
  static String plat(String s) { return Normalizer.normalize(s.toLowerCase(Locale.FRENCH), Normalizer.Form.NFD).replaceAll("\\p{M}", ""); }
  /** Extraits les plus proches de la question, bornés en taille. */
  String extraits(String question, int max) {
    Set<String> mots = new LinkedHashSet<>(); for (String w : plat(question).split("[^a-z0-9]+")) if (w.length() >= 4 && !VIDES.contains(" " + w + " ") && mots.size() < 10) mots.add(w);
    if (mots.isEmpty()) return "";
    StringBuilder q = new StringBuilder(); for (String w : mots) q.append(q.length() > 0 ? " OR " : "").append(w).append(w.length() > 5 ? "*" : "");
    List<Object[]> l = new ArrayList<>();
    try (Cursor c = getReadableDatabase().rawQuery("SELECT titre, texte, qui, quand, source FROM m WHERE m MATCH ? LIMIT 400", new String[] { q.toString() })) {
      while (c.moveToNext()) { String p = plat(c.getString(0) + " " + c.getString(1)); int n = 0; for (String w : mots) if (p.contains(w)) n += 3; if (c.getString(2).equals("vous")) n++; l.add(new Object[] { n, c.getString(3) == null ? "" : c.getString(3), c.getString(0), c.getString(1), c.getString(2), c.getString(4) }); }
    } catch (RuntimeException e) { return ""; }
    l.sort((x, y) -> { int n = (Integer) y[0] - (Integer) x[0]; return n != 0 ? n : ((String) y[1]).compareTo((String) x[1]); });
    StringBuilder o = new StringBuilder();
    for (int k = 0; k < l.size() && k < 7 && o.length() < max; k++) {
      Object[] x = l.get(k); String t = (String) x[3]; int ou = -1; String p = plat(t); for (String w : mots) { int z = p.indexOf(w); if (z >= 0 && (ou < 0 || z < ou)) ou = z; }
      int d = Math.max(0, Math.min(ou < 0 ? 0 : ou - 160, Math.max(0, t.length() - 1))); o.append("- [").append(x[5]).append(", ").append(x[1]).append(", « ").append(x[2]).append(" », ").append(x[4]).append("] ").append(t.substring(d, Math.min(t.length(), d + 520)).replaceAll("\\s+", " ")).append('\n');
    }
    return o.length() > max ? o.substring(0, max) : o.toString();
  }
}
