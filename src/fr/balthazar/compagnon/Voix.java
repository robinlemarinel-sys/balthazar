package fr.balthazar.compagnon;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Set;

/** Voix du téléphone : reconnaissance et synthèse en français. Aucun enregistrement n'est conservé. */
final class Voix implements RecognitionListener {
  private static final String[] HOMMES = { "fr-fr-x-frd-local", "fr-fr-x-frb-local", "fr-fr-x-frd-network", "fr-fr-x-frb-network" };
  private final Activity a; private final Handler h = new Handler(Looper.getMainLooper());
  private SpeechRecognizer reco; private final TextToSpeech tts; private boolean ttsPret; private int file; private long dernierNiveau;
  private final Timbre timbre; private AudioFocusRequest attention; String nom = ""; Pont cible; boolean ecouteDemandee;

  Voix(Activity a) {
    this.a = a;
    timbre = Timbre.de(a); timbre.robotique = a.getSharedPreferences("ia", 0).getBoolean("robot", true);
    timbre.vitesse = a.getSharedPreferences("ia", 0).getFloat("vitesse", 1f);
    tts = new TextToSpeech(a, s -> { ttsPret = s == TextToSpeech.SUCCESS; if (ttsPret) choisir(); });
    tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
      @Override public void onStart(String id) { evt("{\"t\":\"parole\",\"e\":\"debut\"}"); }
      @Override public void onDone(String id) { suite(); }
      @Override public void onError(String id) { suite(); }
      @Override public void onRangeStart(String id, int d, int f, int x) { evt("{\"t\":\"mot\"}"); }
    });
  }
  private void choisir() {
    tts.setLanguage(Locale.FRANCE);
    tts.setPitch(.86f); tts.setSpeechRate(1.03f * timbre.vitesse);
    tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
    try {
      Set<Voice> l = tts.getVoices();
      for (String n : HOMMES) for (Voice v : l) if (v.getName().equals(n) && !v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) { tts.setVoice(v); nom = n; return; }
      nom = tts.getVoice() == null ? "" : tts.getVoice().getName();
    } catch (RuntimeException e) { nom = ""; }
  }
  private void evt(String j) { Pont p = cible; if (p != null) p.evenement(j); }
  private void suite() { h.post(() -> { if (file <= 0) return; if (--file <= 0) { file = 0; rendre(); evt("{\"t\":\"parole\",\"e\":\"fin\"}"); } }); }
  private void prendre() {
    if (attention != null) return;
    attention = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).build()).build();
    a.getSystemService(AudioManager.class).requestAudioFocus(attention);
  }
  private void rendre() { if (attention != null) { a.getSystemService(AudioManager.class).abandonAudioFocusRequest(attention); attention = null; } }

  void parler(Pont p, String texte) {
    h.post(() -> {
      cible = p;
      if (!texte.trim().isEmpty() && timbre.pret) {
        prendre(); file++;
        timbre.parler(texte, new Timbre.Suivi() { public void debut() { evt("{\"t\":\"parole\",\"e\":\"debut\"}"); } public void fin() { suite(); } });
        return;
      }
      if (!ttsPret || texte.trim().isEmpty()) { if (!ttsPret) evt("{\"t\":\"parole\",\"e\":\"absente\"}"); return; }
      prendre(); file++;
      // La synthèse lit mal quelques signes : on les écrit comme on les dit.
      String t = texte.replace("−", "moins ").replace("S&P 500", "S and P 500").replaceAll("\\bNVDA\\b", "NVIDIA").replaceAll("[🔴🟢📄•*_#`]", " ").replaceAll("https?://\\S+", "");
      if (tts.speak(t, TextToSpeech.QUEUE_ADD, null, "b" + System.nanoTime()) != TextToSpeech.SUCCESS) suite();
    });
  }
  boolean robot() { return timbre.robotique; }
  void robot(boolean v) { timbre.robotique = v; a.getSharedPreferences("ia", 0).edit().putBoolean("robot", v).apply(); }
  float vitesse() { return timbre.vitesse; }
  void vitesse(float v) { float x = Math.max(.8f, Math.min(1.25f, v)); timbre.vitesse = x; a.getSharedPreferences("ia", 0).edit().putFloat("vitesse", x).apply(); h.post(() -> { if (ttsPret) tts.setSpeechRate(1.03f * x); }); }
  String voix() { return timbre.pret ? "Pierre, voix embarquée" : timbre.echec ? (nom.isEmpty() ? "celle du téléphone" : nom) : "en préparation"; }
  void taire() { timbre.taire(); h.post(() -> { file = 0; if (ttsPret) tts.stop(); rendre(); }); }

  void ecouter(Pont p) {
    h.post(() -> {
      cible = p;
      if (a.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { ecouteDemandee = true; a.requestPermissions(new String[] { Manifest.permission.RECORD_AUDIO }, 7); return; }
      if (!SpeechRecognizer.isRecognitionAvailable(a)) { erreur("La reconnaissance vocale n'est pas disponible sur ce téléphone."); return; }
      file = 0; timbre.taire(); if (ttsPret) tts.stop(); rendre();
      if (reco == null) { reco = SpeechRecognizer.createSpeechRecognizer(a); reco.setRecognitionListener(this); } else reco.cancel();
      Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR").putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true).putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, a.getPackageName());
      reco.startListening(i);
    });
  }
  void arreter() { h.post(() -> { if (reco != null) reco.stopListening(); }); }
  void annuler() { h.post(() -> { if (reco != null) reco.cancel(); evt("{\"t\":\"ecoute\",\"e\":\"fin\"}"); }); }
  void permission(boolean oui) { if (!ecouteDemandee) return; ecouteDemandee = false; if (oui) ecouter(cible); else erreur("Le micro n'est pas autorisé. Vous pouvez l'accorder dans les réglages de Balthazar."); }
  void fermer() { if (reco != null) reco.destroy(); timbre.taire(); tts.shutdown(); rendre(); }

  private void erreur(String m) { evt("{\"t\":\"ecoute\",\"e\":\"erreur\",\"m\":" + org.json.JSONObject.quote(m) + "}"); }
  private static String premier(Bundle b) { ArrayList<String> l = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION); return l == null || l.isEmpty() ? "" : l.get(0); }

  @Override public void onReadyForSpeech(Bundle b) { evt("{\"t\":\"ecoute\",\"e\":\"prete\"}"); }
  @Override public void onBeginningOfSpeech() { evt("{\"t\":\"ecoute\",\"e\":\"voix\"}"); }
  @Override public void onRmsChanged(float v) { long t = System.currentTimeMillis(); if (t - dernierNiveau > 90) { dernierNiveau = t; evt("{\"t\":\"niveau\",\"v\":" + Math.round(v * 10) / 10f + "}"); } }
  @Override public void onBufferReceived(byte[] b) { }
  @Override public void onEndOfSpeech() { evt("{\"t\":\"ecoute\",\"e\":\"fin\"}"); }
  @Override public void onPartialResults(Bundle b) { String x = premier(b); if (!x.isEmpty()) evt("{\"t\":\"partiel\",\"x\":" + org.json.JSONObject.quote(x) + "}"); }
  @Override public void onResults(Bundle b) { evt("{\"t\":\"final\",\"x\":" + org.json.JSONObject.quote(premier(b)) + "}"); }
  @Override public void onEvent(int t, Bundle b) { }
  @Override public void onError(int c) {
    switch (c) {
      case SpeechRecognizer.ERROR_NO_MATCH: case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: evt("{\"t\":\"final\",\"x\":\"\"}"); break;
      case SpeechRecognizer.ERROR_NETWORK: case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: erreur("La reconnaissance vocale n'a pas de réseau."); break;
      case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: erreur("Le micro n'est pas autorisé."); break;
      case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: if (reco != null) reco.cancel(); erreur("Le micro est occupé. Réessayez."); break;
      case 12: case 13: erreur("Le français n'est pas installé dans la reconnaissance vocale du téléphone."); break;
      default: erreur("La reconnaissance vocale s'est interrompue (" + c + ").");
    }
  }
}
