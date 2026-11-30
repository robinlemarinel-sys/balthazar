package fr.balthazar.compagnon;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Données privées de l'utilisateur, chiffrées par une clé que le téléphone ne laisse pas sortir. */
final class Coffre {
  private static final String NOM = "balthazar-1";
  private Coffre() { }
  private static SecretKey cle() throws Exception {
    KeyStore k = KeyStore.getInstance("AndroidKeyStore"); k.load(null);
    if (k.containsAlias(NOM)) return (SecretKey) k.getKey(NOM, null);
    KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
    g.init(new KeyGenParameterSpec.Builder(NOM, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
    return g.generateKey();
  }
  private static SharedPreferences p(Context c) { return c.getSharedPreferences("coffre", Context.MODE_PRIVATE); }
  static synchronized void mettre(Context c, String n, String v) throws Exception {
    if (v == null || v.isEmpty()) { p(c).edit().remove(n).apply(); return; }
    Cipher x = Cipher.getInstance("AES/GCM/NoPadding"); x.init(Cipher.ENCRYPT_MODE, cle());
    p(c).edit().putString(n, Base64.encodeToString(x.getIV(), Base64.NO_WRAP) + ":" + Base64.encodeToString(x.doFinal(v.getBytes("UTF-8")), Base64.NO_WRAP)).apply();
  }
  static synchronized String lire(Context c, String n) {
    try {
      String s = p(c).getString(n, null); if (s == null) return ""; String[] m = s.split(":");
      Cipher x = Cipher.getInstance("AES/GCM/NoPadding"); x.init(Cipher.DECRYPT_MODE, cle(), new GCMParameterSpec(128, Base64.decode(m[0], Base64.NO_WRAP)));
      return new String(x.doFinal(Base64.decode(m[1], Base64.NO_WRAP)), "UTF-8");
    } catch (Exception e) { return ""; }
  }
  static boolean a(Context c, String n) { return p(c).contains(n); }
}
