package fr.balthazar.compagnon;

import android.content.Context;
import android.content.res.AssetManager;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.util.Log;
import com.k2fsa.sherpa.onnx.GeneratedAudio;
import com.k2fsa.sherpa.onnx.OfflineTts;
import com.k2fsa.sherpa.onnx.OfflineTtsConfig;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Voix française embarquée (UPMC Pierre, CC BY-SA 4.0). Synthèse sur le téléphone, sans réseau. */
final class Timbre {
  interface Suivi { void debut(); void fin(); }
  private final Context c; private final ExecutorService synthese = Executors.newSingleThreadExecutor(), lecture = Executors.newSingleThreadExecutor();
  private final AtomicInteger tour = new AtomicInteger(); private OfflineTts tts; private volatile AudioTrack piste; volatile boolean pret, echec;

  private static Timbre seul;
  /** Une seule voix en mémoire, même si Android recrée l'écran. */
  static synchronized Timbre de(Context c) { if (seul == null) seul = new Timbre(c); return seul; }
  private Timbre(Context c) { this.c = c.getApplicationContext(); synthese.execute(this::charger); }

  private void charger() {
    long t0 = System.currentTimeMillis();
    try {
      effacer(new File(c.getFilesDir(), "voix-1"));
      File base = new File(c.getFilesDir(), "voix-2");
      if (!new File(base, "complet").exists()) { copier(c.getAssets(), "voix/espeak-ng-data", new File(base, "espeak-ng-data")); if (!new File(base, "complet").createNewFile()) throw new IOException("copie"); }
      OfflineTtsConfig k = new OfflineTtsConfig();
      k.getModel().getVits().setModel("voix/modele.onnx");
      k.getModel().getVits().setTokens("voix/tokens.txt");
      k.getModel().getVits().setDataDir(new File(base, "espeak-ng-data").getAbsolutePath());
      k.getModel().getVits().setNoiseScale(.38f); k.getModel().getVits().setNoiseScaleW(.5f); k.getModel().getVits().setLengthScale(.99f);
      k.getModel().setNumThreads(4);
      tts = new OfflineTts(c.getAssets(), k);
      pret = true;
      Log.i("Balthazar", "voix embarquée prête en " + (System.currentTimeMillis() - t0) + " ms, " + tts.numSpeakers() + " locuteurs, " + tts.sampleRate() + " Hz");
    } catch (Throwable e) { echec = true; Log.w("Balthazar", "voix embarquée indisponible : " + e); }
  }
  private static void effacer(File f) { File[] l = f.listFiles(); if (l != null) for (File x : l) effacer(x); f.delete(); }
  private static void copier(AssetManager a, String de, File vers) throws IOException {
    String[] l = a.list(de);
    if (l == null || l.length == 0) {
      try (InputStream i = a.open(de); OutputStream o = new FileOutputStream(vers)) { byte[] b = new byte[65536]; for (int n; (n = i.read(b)) > 0;) o.write(b, 0, n); }
      return;
    }
    if (!vers.isDirectory() && !vers.mkdirs()) throw new IOException("dossier " + vers.getName());
    for (String n : l) copier(a, de + "/" + n, new File(vers, n));
  }

  /** Ce que la synthèse doit prononcer : signes, sigles et heures écrits comme on les dit. */
  static String oral(String t) {
    return t.replaceAll("https?://\\S+", "").replaceAll("(?<=\\d)[\\u00A0\\u202F](?=\\d)", "").replace("S&P 500", "S et P 500").replaceAll("(?i)\\b(NVDA|NVIDIA)\\b", "Ènvidia").replaceAll("\\bANT\\b", "Anthropic")
      .replaceAll("\\bBCE\\b", "B C E").replaceAll("\\bFOMC\\b", "F O M C").replaceAll("\\bRAS\\b", "rien à signaler").replaceAll("\\bvs\\b\\.?", "contre")
      .replaceAll("\\bMds? ?\\$", "milliards de dollars").replaceAll("\\bMds? ?€", "milliards d’euros").replaceAll("(?<=\\d) ?pts\\b", " points")
      .replaceAll("(?<=\\d),(?=\\d)", " virgule ").replaceAll("[−-](?=\\d)", "moins ").replaceAll("\\+(?=\\d)", "plus ").replaceAll("\\s*%", " pour cent").replaceAll("\\s*\\$", " dollars").replaceAll("(\\d{1,2}) ?h ?(\\d{2})\\b", "$1 heures $2").replace(" heures 00", " heures")
      .replaceAll("[🔴🟢📄•*_#`«»\"|]", " ").replace("·", ",").replaceAll("\\s+", " ").trim();
  }

  /** Timbre robotique : modulation en anneau, peigne court et légère saturation ; la voix reste intelligible. */
  static float[] robot(float[] x, int hz) {
    float[] y = new float[x.length]; int d1 = (int) (hz * .0058), d2 = (int) (hz * .0137); double w = 2 * Math.PI * 62 / hz; float max = .05f;
    for (int i = 0; i < x.length; i++) {
      float c = x[i] + (i >= d1 ? .52f * y[i - d1] : 0);
      y[i] = c;
    }
    float[] z = new float[x.length];
    for (int i = 0; i < x.length; i++) {
      float anneau = x[i] * (float) Math.sin(w * i), v = .5f * x[i] + .34f * y[i] + .34f * anneau + (i >= d2 ? .16f * x[i - d2] : 0);
      z[i] = (float) Math.tanh(1.5 * v); max = Math.max(max, Math.abs(z[i]));
    }
    for (int i = 0; i < z.length; i++) z[i] *= .82f / max;
    return z;
  }
  /** Garde 25 ms de silence avant et un souffle court après, quel que soit le modèle. */
  static float[] rogner(float[] x, int hz, String t) {
    int a = 0, b = x.length; while (a < b && Math.abs(x[a]) < .012f) a++; while (b > a && Math.abs(x[b - 1]) < .012f) b--;
    if (b <= a) return new float[0];
    a = Math.max(0, a - hz / 40); b = Math.min(x.length, b + hz / 50);
    char f = t.isEmpty() ? '.' : t.charAt(t.length() - 1); int souffle = f == ',' || f == ';' || f == ':' ? hz * 9 / 100 : hz * 17 / 100;
    float[] y = new float[b - a + souffle]; System.arraycopy(x, a, y, 0, b - a); return y;
  }
  private final AtomicInteger attente = new AtomicInteger(); private int ecrit; volatile boolean robotique = true; volatile float vitesse = 1f; private volatile long finPrecedente;

  void parler(String texte, Suivi s) {
    final int mien = tour.get(); final String t = oral(texte); attente.incrementAndGet();
    synthese.execute(() -> {
      if (mien != tour.get() || !pret || t.isEmpty()) { attente.decrementAndGet(); s.fin(); return; }
      float[] brut; int hz0; long t0 = System.currentTimeMillis();
      try { GeneratedAudio g = tts.generate(t, Math.min(1, tts.numSpeakers() - 1), vitesse); brut = g.getSamples(); hz0 = g.getSampleRate(); } catch (Throwable e) { Log.w("Balthazar", "synthèse : " + e); attente.decrementAndGet(); s.fin(); return; }
      Log.i("Balthazar", "synthèse " + t.length() + " signes, " + brut.length * 1000L / Math.max(1, hz0) + " ms de voix en " + (System.currentTimeMillis() - t0) + " ms");
      final float[] x = rogner(robotique ? robot(brut, hz0) : brut, hz0, t); final int hz = robotique ? hz0 * 95 / 100 : hz0;
      temoin(x, hz);
      lecture.execute(() -> {
        if (mien == tour.get()) { s.debut(); try { jouer(x, hz, mien); } catch (RuntimeException e) { Log.w("Balthazar", "lecture : " + e); fermer(); } }
        else attente.decrementAndGet();
        s.fin();
      });
    });
  }
  /** Une seule piste pour toutes les phrases : aucune ne repart de zéro. */
  private void jouer(float[] x, int hz, int mien) {
    AudioTrack p = piste;
    if (p == null || p.getSampleRate() != hz) {
      fermer(); int min = AudioTrack.getMinBufferSize(hz, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT);
      p = new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .setAudioFormat(new AudioFormat.Builder().setSampleRate(hz).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setBufferSizeInBytes((Math.max(min, hz) + 3) / 4 * 4).setTransferMode(AudioTrack.MODE_STREAM).build();
      ecrit = 0; piste = p; p.play();
    } else if (finPrecedente > 0) Log.i("Balthazar", "écart entre deux phrases " + (System.currentTimeMillis() - finPrecedente) + " ms");
    for (int i = 0; i < x.length && mien == tour.get();) { int n = p.write(x, i, Math.min(1024, x.length - i), AudioTrack.WRITE_BLOCKING); if (n <= 0) break; i += n; ecrit += n; }
    boolean derniere = attente.decrementAndGet() == 0; finPrecedente = System.currentTimeMillis();
    long limite = System.currentTimeMillis() + Math.max(0, ecrit - p.getPlaybackHeadPosition()) * 1000L / hz + 250;
    // Après la dernière phrase seulement : laisser finir le son. Une phrase qui arrive entre-temps s'enchaîne aussitôt.
    while (derniere && mien == tour.get() && attente.get() == 0 && p.getPlaybackHeadPosition() < ecrit && System.currentTimeMillis() < limite) try { Thread.sleep(15); } catch (InterruptedException e) { break; }
    if (mien != tour.get() || attente.get() == 0) fermer();
  }
  private void fermer() { AudioTrack p = piste; piste = null; finPrecedente = 0; if (p != null) try { p.pause(); p.flush(); p.release(); } catch (RuntimeException ignore) { } }
  void taire() { tour.incrementAndGet(); AudioTrack p = piste; if (p != null) try { p.pause(); p.flush(); } catch (RuntimeException ignore) { } }

  /** Essai seulement : garde la dernière phrase pour la contrôler. Désactivé dans la version livrée. */
  static final boolean TEMOIN = false;
  private void temoin(float[] x, int hz) {
    if (!TEMOIN) return;
    File d = c.getExternalFilesDir(null); if (d == null) return;
    try (OutputStream o = new FileOutputStream(new File(d, "voix-" + System.currentTimeMillis() + "-" + hz + ".raw"))) { byte[] b = new byte[x.length * 2]; for (int i = 0; i < x.length; i++) { int v = (int) (Math.max(-1, Math.min(1, x[i])) * 32767); b[2 * i] = (byte) v; b[2 * i + 1] = (byte) (v >> 8); } o.write(b); } catch (IOException ignore) { }
  }
}
