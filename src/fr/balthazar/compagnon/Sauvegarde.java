package fr.balthazar.compagnon;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import java.security.SecureRandom;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import org.json.JSONObject;

/**
 * Sauvegarde chiffrée, pour changer de téléphone : réglages, IA et clés, fiche, portefeuille, liste suivie, seuils, rappels, alertes.
 * Chiffrement AES-256-GCM, clé tirée de votre phrase secrète (PBKDF2, 210 000 tours). La phrase n'est gardée nulle part : perdue, la sauvegarde est illisible.
 * L'historique importé n'y est pas : réimportez l'archive de ChatGPT ou de Claude.
 */
final class Sauvegarde {
  private Sauvegarde() { }
  static final String ENTETE = "BALTHAZAR-SAUVEGARDE-1";
  /** Préférences gardées ; le jeton des notifications est propre à chaque téléphone. */
  private static final String[] PREFS = { "ia", "marches", "rappels", "avis", "veilleur", "balthazar", "agenda" };

  private static byte[] cle(String phrase, byte[] sel) throws Exception {
    return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec(phrase.toCharArray(), sel, 210000, 256)).getEncoded();
  }
  static String verifierPhrase(String phrase) { return phrase == null || phrase.trim().length() < 10 ? "Choisissez une phrase secrète d’au moins dix caractères." : null; }

  static byte[] exporter(Context c, String phrase) throws Exception {
    JSONObject d = new JSONObject().put("format", 1).put("version", Accueil.VERSION).put("quand", System.currentTimeMillis()), prefs = new JSONObject(), coffre = new JSONObject();
    for (String n : PREFS) {
      JSONObject p = new JSONObject();
      for (Map.Entry<String, ?> e : c.getSharedPreferences(n, Context.MODE_PRIVATE).getAll().entrySet()) {
        if (n.equals("avis") && e.getKey().equals("jeton")) continue;
        Object v = e.getValue(); String t = v instanceof Boolean ? "b" : v instanceof Integer ? "i" : v instanceof Long ? "l" : v instanceof Float ? "f" : v instanceof String ? "s" : null;
        if (t != null) p.put(e.getKey(), new JSONObject().put("t", t).put("v", v));
      }
      prefs.put(n, p);
    }
    for (String k : c.getSharedPreferences("coffre", Context.MODE_PRIVATE).getAll().keySet()) { String v = Coffre.lire(c, k); if (!v.isEmpty()) coffre.put(k, v); }
    d.put("prefs", prefs).put("coffre", coffre);
    byte[] sel = new byte[16], iv = new byte[12]; SecureRandom r = new SecureRandom(); r.nextBytes(sel); r.nextBytes(iv);
    Cipher x = Cipher.getInstance("AES/GCM/NoPadding"); x.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(cle(phrase, sel), "AES"), new GCMParameterSpec(128, iv));
    x.updateAAD(ENTETE.getBytes("UTF-8"));
    String f = ENTETE + "\n" + Base64.encodeToString(sel, Base64.NO_WRAP) + "\n" + Base64.encodeToString(iv, Base64.NO_WRAP) + "\n" + Base64.encodeToString(x.doFinal(d.toString().getBytes("UTF-8")), Base64.NO_WRAP) + "\n";
    return f.getBytes("UTF-8");
  }

  /** Rend un message pour l'utilisateur. Une phrase fausse ou un fichier abîmé ne change rien sur le téléphone. */
  static String importer(Context c, byte[] f, String phrase) {
    JSONObject d;
    try {
      String[] l = new String(f, "UTF-8").trim().split("\n");
      if (l.length < 4 || !l[0].trim().equals(ENTETE)) return "Ce fichier n’est pas une sauvegarde de Balthazar.";
      Cipher x = Cipher.getInstance("AES/GCM/NoPadding");
      x.init(Cipher.DECRYPT_MODE, new SecretKeySpec(cle(phrase, Base64.decode(l[1].trim(), Base64.NO_WRAP)), "AES"), new GCMParameterSpec(128, Base64.decode(l[2].trim(), Base64.NO_WRAP)));
      x.updateAAD(ENTETE.getBytes("UTF-8"));
      d = new JSONObject(new String(x.doFinal(Base64.decode(l[3].trim(), Base64.NO_WRAP)), "UTF-8"));
    } catch (javax.crypto.AEADBadTagException e) { return "Phrase secrète incorrecte, ou fichier modifié. Rien n’a été changé."; }
    catch (Exception e) { return "Sauvegarde illisible : " + e.getMessage() + ". Rien n’a été changé."; }
    try {
      JSONObject prefs = d.getJSONObject("prefs"), coffre = d.getJSONObject("coffre");
      for (String n : PREFS) {
        JSONObject p = prefs.optJSONObject(n); if (p == null) continue;
        SharedPreferences.Editor e = c.getSharedPreferences(n, Context.MODE_PRIVATE).edit();
        for (java.util.Iterator<String> it = p.keys(); it.hasNext();) {
          String k = it.next(); JSONObject v = p.getJSONObject(k);
          switch (v.getString("t")) { case "b": e.putBoolean(k, v.getBoolean("v")); break; case "i": e.putInt(k, v.getInt("v")); break; case "l": e.putLong(k, v.getLong("v")); break; case "f": e.putFloat(k, (float) v.getDouble("v")); break; default: e.putString(k, v.getString("v")); }
        }
        e.commit();
      }
      for (java.util.Iterator<String> it = coffre.keys(); it.hasNext();) { String k = it.next(); Coffre.mettre(c, k, coffre.getString(k)); }
      Rappels.reprendre(c); Bilan.programmer(c); Veilleur.demarrer(c);
      return "Sauvegarde restaurée (faite " + Rappels.jour(d.optLong("quand")) + Avis.heure(d.optLong("quand")) + ", version " + d.optString("version") + "). L’historique importé n’en fait pas partie : réimportez votre archive si besoin.";
    } catch (Exception e) { return "Restauration interrompue : " + e.getMessage(); }
  }

  /** Tout effacer : réglages, IA et clés, fiche, portefeuille, historique, alertes, rappels. La connexion à Claude reste. */
  static void toutEffacer(Context c) {
    Veilleur.activer(c, false);
    for (String id : new String[] { "rappels" }) { org.json.JSONArray l = Rappels.liste(c); for (int i = 0; i < l.length(); i++) Rappels.retirer(c, l.optJSONObject(i).optString("id")); }
    for (String n : PREFS) c.getSharedPreferences(n, Context.MODE_PRIVATE).edit().clear().commit();
    c.getSharedPreferences("coffre", Context.MODE_PRIVATE).edit().clear().commit();
    Memoire.de(c).effacer();
    c.getSystemService(android.app.NotificationManager.class).cancelAll();
    Widget.actualiser(c, true);
  }
}
