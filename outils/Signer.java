import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.*;

/** Signe un APK (schéma v2, RSA et SHA-256) avec une clé gardée sur cet ordinateur.   java Signer.java entrée.apk sortie.apk clé.p12 fichier-mot-de-passe */
public class Signer {
  static byte[] le(byte[]... p) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(); for (byte[] x : p) { o.write(i32(x.length)); o.write(x); } return o.toByteArray(); }
  static byte[] i32(int v) { return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array(); }
  static byte[] i64(long v) { return ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(v).array(); }
  static byte[] cat(byte[]... p) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(); for (byte[] x : p) o.write(x); return o.toByteArray(); }

  public static void main(String[] a) throws Exception {
    byte[] apk = Files.readAllBytes(Path.of(a[0]));
    char[] mdp = Files.readString(Path.of(a[3])).trim().toCharArray();
    KeyStore ks = KeyStore.getInstance("PKCS12"); try (InputStream i = new FileInputStream(a[2])) { ks.load(i, mdp); }
    String al = ks.aliases().nextElement(); PrivateKey cle = (PrivateKey) ks.getKey(al, mdp); X509Certificate cert = (X509Certificate) ks.getCertificate(al);
    int e = apk.length - 22; while (e >= 0 && !(apk[e] == 0x50 && apk[e + 1] == 0x4b && apk[e + 2] == 5 && apk[e + 3] == 6)) e--;
    if (e < 0) throw new IOException("fin de zip introuvable");
    int cd = ByteBuffer.wrap(apk, e + 16, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
    byte[] entrees = Arrays.copyOfRange(apk, 0, cd), central = Arrays.copyOfRange(apk, cd, e), fin = Arrays.copyOfRange(apk, e, apk.length);
    // Empreinte par morceaux de 1 Mio ; la fin de zip est prise avec le décalage du bloc de signature, égal à cd.
    MessageDigest sha = MessageDigest.getInstance("SHA-256"); List<byte[]> l = new ArrayList<>();
    for (byte[] s : new byte[][] { entrees, central, fin }) for (int o = 0; o < s.length; o += 1 << 20) { int n = Math.min(1 << 20, s.length - o); sha.update((byte) 0xa5); sha.update(i32(n)); sha.update(s, o, n); l.add(sha.digest()); }
    sha.update((byte) 0x5a); sha.update(i32(l.size())); for (byte[] x : l) sha.update(x); byte[] emp = sha.digest();
    byte[] algo = i32(0x0103), donnees = cat(le(le(cat(algo, le(emp)))), le(le(cert.getEncoded())), le(new byte[0]));
    Signature sg = Signature.getInstance("SHA256withRSA"); sg.initSign(cle); sg.update(donnees);
    byte[] signataire = cat(le(donnees), le(le(cat(algo, le(sg.sign())))), le(cert.getPublicKey().getEncoded()));
    byte[] v2 = le(le(signataire)), paire = cat(i64(v2.length + 4), i32(0x7109871a), v2);
    long taille = paire.length + 8 + 16;
    byte[] bloc = cat(i64(taille), paire, i64(taille), "APK Sig Block 42".getBytes("US-ASCII"));
    ByteBuffer.wrap(fin).order(ByteOrder.LITTLE_ENDIAN).putInt(16, cd + bloc.length);
    Files.write(Path.of(a[1]), cat(entrees, bloc, central, fin));
    System.out.println("signé : " + a[1] + ", " + (entrees.length + bloc.length + central.length + fin.length) / 1024 + " Ko, empreinte du certificat " + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(cert.getEncoded())).substring(0, 16) + "…");
  }
}
