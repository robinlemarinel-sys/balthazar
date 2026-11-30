package fr.balthazar.compagnon;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Message;
import android.os.PowerManager;
import android.provider.Settings;
import android.speech.SpeechRecognizer;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup.LayoutParams;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.ByteArrayInputStream;
import java.lang.ref.WeakReference;
import java.util.Collections;
import org.json.JSONObject;

/** Deux vues : l'accueil local (buste, cours, alertes) et la page privée de Balthazar sur claude.ai, où se tient la conversation. */
public class Accueil extends Activity {
  static final String VERSION = "1.9";
  private static String page;
  /** Page privée Claude, si cette version en contient une. La version partageable n'en a pas. */
  static synchronized String page(android.content.Context c) {
    if (page == null) try (java.io.InputStream i = c.getAssets().open("page.txt")) { page = Ia.texte(i).trim(); } catch (java.io.IOException e) { page = ""; }
    return page;
  }
  private static final String LOCAL = "https://balthazar.local/";
  private static WeakReference<Accueil> vivante = new WeakReference<>(null);

  Voix voix; private WebView local, claude; private LinearLayout salon; private TextView hote; private Pont pLocal, pClaude;
  private boolean claudePret, claudeCharge; volatile boolean enSalon; private String question; private static boolean visible; private String commande = "", claudeEtat = "attente";

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    vivante = new WeakReference<>(this);
    Alertes.canal(this); Avis.canaux(this); Cours.appli = getApplicationContext(); Rappels.programmerBrief(this); Bilan.programmer(this);
    new Thread(() -> { Agenda.actualiser(getApplicationContext()); Maj.verifier(getApplicationContext(), false); }).start();
    voix = new Voix(this); pLocal = new Pont(this, "local"); pClaude = new Pont(this, "claude");
    FrameLayout racine = new FrameLayout(this); racine.setBackgroundColor(0xFF07080D); racine.setFitsSystemWindows(true);

    salon = new LinearLayout(this); salon.setOrientation(LinearLayout.VERTICAL);
    LinearLayout barre = new LinearLayout(this); barre.setGravity(Gravity.CENTER_VERTICAL); barre.setBackgroundColor(0xFF0C0E16);
    TextView retour = texte("‹  Accueil", 0xFFE8B15A), dehors = texte("↗", 0xFF9AA4BF); hote = texte("", 0xFF9AA4BF);
    retour.setOnClickListener(v -> montrer("accueil", "")); dehors.setOnClickListener(v -> dehors(page(this))); dehors.setContentDescription("Ouvrir dans le navigateur");
    hote.setGravity(Gravity.CENTER); hote.setTextSize(12);
    barre.addView(retour); barre.addView(hote, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1)); barre.addView(dehors);
    claude = vue(pClaude); claude.setWebViewClient(new Salon()); claude.setWebChromeClient(new Bord());
    CookieManager.getInstance().setAcceptCookie(true); CookieManager.getInstance().setAcceptThirdPartyCookies(claude, true);
    salon.addView(barre, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    salon.addView(claude, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));

    local = vue(pLocal); local.setWebViewClient(new Maison());
    racine.addView(salon, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    racine.addView(local, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    setContentView(racine);
    local.loadUrl(LOCAL + "index.html");
    local.postDelayed(this::chargerClaude, 1800);
    if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, 5);
    Veilleur.demarrer(this); Widget.actualiser(this);
    recevoir(getIntent());
  }
  private TextView texte(String t, int c) {
    TextView v = new TextView(this); int d = (int) (getResources().getDisplayMetrics().density * 12);
    v.setText(t); v.setTextColor(c); v.setTextSize(15); v.setPadding(d, d, d, d); return v;
  }
  @SuppressLint({ "SetJavaScriptEnabled", "AddJavascriptInterface" })
  private WebView vue(Pont p) {
    WebView w = new WebView(this); WebSettings s = w.getSettings();
    s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setDatabaseEnabled(true); s.setMediaPlaybackRequiresUserGesture(false);
    s.setAllowFileAccess(false); s.setAllowContentAccess(false); s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW); s.setSupportMultipleWindows(p == pClaude);
    s.setTextZoom(100); w.setBackgroundColor(Color.TRANSPARENT); w.setOverScrollMode(View.OVER_SCROLL_NEVER);
    w.addJavascriptInterface(p, "BalthazarNatif");
    return w;
  }
  private void chargerClaude() { if (!claudeCharge && !page(this).isEmpty()) { claudeCharge = true; claude.loadUrl(page(this)); } }

  // ---------------------------------------------------------------- échanges avec les pages
  /** L'accueil reçoit aussitôt ; la page de Claude, qui vit dans un cadre, vient lire sa file. */
  void pousser(Pont p) { if (p == pLocal) runOnUiThread(() -> { if (local != null) local.evaluateJavascript("window.natif&&natif.lire()", null); }); }
  Pont accueil() { return pLocal; }
  Pont salon() { return pClaude; }
  void demander(String j) {
    chargerClaude();
    if (claudePret) pClaude.evenement(j);
    else { question = j; if ("connexion".equals(claudeEtat) || "hors_ligne".equals(claudeEtat)) claudeEtat(claudeEtat); }
  }
  static boolean aLEcran() { return visible; }
  static void signaler() { Accueil a = vivante.get(); if (a != null) a.pLocal.evenement("{\"t\":\"alertes\"}"); }
  void pagePrete(Pont p, String etat) { if (p == pClaude) { claudePret = true; claudeEtat(etat == null || etat.isEmpty() ? "pret" : etat); runOnUiThread(() -> { if (question != null) { pClaude.evenement(question); question = null; } if (!commande.isEmpty()) { pClaude.evenement(ordre(commande)); commande = ""; } }); } }
  private void claudeEtat(String e) { claudeEtat = e; pLocal.evenement("{\"t\":\"claude\",\"e\":" + JSONObject.quote(e) + "}"); }
  private static String ordre(String c) { return "{\"t\":\"commande\",\"c\":" + JSONObject.quote(c) + "}"; }

  void montrer(String v, String c) {
    boolean s = "claude".equals(v);
    if (s && page(this).isEmpty()) { Toast.makeText(this, "Cette version n'a pas de page Claude.", Toast.LENGTH_SHORT).show(); return; }
    if (s) { if (!claudeCharge) { claudeCharge = true; claude.loadUrl(page(this)); } if (c != null && !c.isEmpty()) { if (claudePret) pClaude.evenement(ordre(c)); else commande = c; } } else voix.taire();
    android.util.Log.i("Balthazar", "vue " + v + (c == null || c.isEmpty() ? "" : ", " + c.split(":")[0]));
    enSalon = s;
    pClaude.evenement("{\"t\":\"vue\",\"salon\":" + s + "}");
    local.animate().cancel();
    if (s) { local.animate().alpha(0).setDuration(200).withEndAction(() -> { if (enSalon) { local.setVisibility(View.GONE); local.onPause(); claude.requestFocus(); } }); }
    else { local.onResume(); local.setVisibility(View.VISIBLE); local.setAlpha(1); local.requestFocus(); local.evaluateJavascript("window.natif&&natif.retour()", null); }
  }
  void origine(int id) {
    PendingIntent p = Alertes.ORIGINES.get(id);
    try { if (p != null) { p.send(); return; } } catch (PendingIntent.CanceledException ignore) { }
    Intent i = getPackageManager().getLaunchIntentForPackage("com.anthropic.claude"); if (i != null) startActivity(i); else dehors("https://claude.ai/code/routines");
  }
  void dehors(String u) {
    if (u == null || !u.startsWith("https://")) return;
    try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (RuntimeException e) { Toast.makeText(this, "Aucune application ne peut ouvrir ce lien.", Toast.LENGTH_SHORT).show(); }
  }
  String etat() {
    JSONObject o = new JSONObject();
    try {
      String l = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
      o.put("version", VERSION).put("notifications", getSystemService(NotificationManager.class).areNotificationsEnabled())
        .put("micro", checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED).put("reconnaissance", SpeechRecognizer.isRecognitionAvailable(this))
        .put("batterie", getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName())).put("voix", voix.voix()).put("claude", claudeEtat)
        .put("alarmes", Veilleur.alarmesExactes(this)).put("surveillance", Veilleur.etat(this)).put("ia", Ia.actif(this)).put("calme", Avis.calme(this)).put("brief", Rappels.briefVoulu(this)).put("agenda", Calendrier.permis(this)).put("maj", new JSONObject(getSharedPreferences("balthazar", 0).getString("maj", "{}"))).put("maj_depot", Maj.DEPOT).put("agenda_lu", Agenda.fraicheur(this)).put("agenda_erreur", Agenda.erreur(this)).put("agenda_nb", Agenda.liste(this).length());
      // La reprise des notifications n'existe que dans la version qui déclare ce service.
      try { getPackageManager().getServiceInfo(new ComponentName(getPackageName(), getPackageName() + ".Ecoute"), 0); o.put("reprise", l != null && l.contains(getPackageName() + "/")); } catch (PackageManager.NameNotFoundException ignore) { }
    } catch (Exception ignore) { }
    return o.toString();
  }
  void regler(String quoi) {
    Intent i; Uri moi = Uri.parse("package:" + getPackageName());
    switch (quoi) {
      case "reprise": i = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS); break;
      case "notifications": i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()); break;
      case "batterie": i = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS); break;
      case "demarrage": i = new Intent().setComponent(new ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")); break;
      case "agenda": requestPermissions(new String[] { Manifest.permission.READ_CALENDAR }, 8); return;
      case "alarmes": i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, moi); break;
      case "micro": requestPermissions(new String[] { Manifest.permission.RECORD_AUDIO }, 6); return;
      default: i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, moi);
    }
    try { startActivity(i); } catch (RuntimeException e) { try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, moi)); } catch (RuntimeException ignore) { } }
  }

  void relancerPage() { chargerClaude(); }
  // ---------------------------------------------------------------- fichiers, presse-papiers, partage
  void importer() {
    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, new String[] { "application/zip", "application/json", "application/octet-stream" });
    try { startActivityForResult(i, 21); } catch (RuntimeException e) { Toast.makeText(this, "Aucun sélecteur de fichiers.", Toast.LENGTH_SHORT).show(); }
  }
  // ---------------------------------------------------------------- sauvegarde chiffrée
  private String phrase;
  void sauvegarder(String p, boolean restaurer) {
    String e = Sauvegarde.verifierPhrase(p); if (e != null) { sauvegardeDit(e); return; }
    phrase = p;
    Intent i = restaurer ? new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
      : new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, "balthazar-" + new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.FRANCE).format(new java.util.Date()) + ".balthazar");
    try { startActivityForResult(i, restaurer ? 23 : 22); } catch (RuntimeException x) { phrase = null; sauvegardeDit("Aucun sélecteur de fichiers."); }
  }
  private void sauvegardeDit(String m) { pLocal.evenement("{\"t\":\"sauvegarde\",\"m\":" + JSONObject.quote(m) + "}"); }
  @Override protected void onActivityResult(int q, int r, Intent d) {
    super.onActivityResult(q, r, d);
    if (q == 22 || q == 23) {
      final String p = phrase; phrase = null;
      if (r != RESULT_OK || d == null || d.getData() == null || p == null) { sauvegardeDit("Annulé."); return; }
      final Uri u = d.getData(); sauvegardeDit(q == 22 ? "Chiffrement…" : "Lecture…");
      new Thread(() -> {
        try {
          if (q == 22) { try (java.io.OutputStream o = getContentResolver().openOutputStream(u, "wt")) { o.write(Sauvegarde.exporter(this, p)); } sauvegardeDit("Sauvegarde chiffrée enregistrée. Gardez-la avec votre phrase secrète : sans elle, elle est illisible."); }
          else { byte[] b; try (java.io.InputStream i = getContentResolver().openInputStream(u)) { java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] t = new byte[16384]; for (int n; (n = i.read(t)) > 0 && o.size() < 5000000;) o.write(t, 0, n); b = o.toByteArray(); }
            String m = Sauvegarde.importer(this, b, p); sauvegardeDit(m); if (m.contains("restaurée")) runOnUiThread(() -> local.postDelayed(this::recreate, 2500)); }
        } catch (Exception e) { sauvegardeDit("Échec : " + e.getMessage()); }
      }).start();
      return;
    }
    if (q != 21 || r != RESULT_OK || d == null || d.getData() == null) return;
    Uri u = d.getData();
    new Thread(() -> { try (java.io.InputStream i = getContentResolver().openInputStream(u)) { lireHistorique(i); } catch (Exception e) { importDit("Import impossible : " + e.getMessage(), true); } }).start();
  }
  void lireHistorique(java.io.InputStream i) {
    try { importDit("Lecture…", false); int n = Memoire.de(this).importer(i, (c, m) -> importDit(c + " conversations, " + m + " messages…", false)); importDit(n + " messages ajoutés, " + Memoire.de(this).nombre() + " en tout.", true); }
    catch (Exception e) { importDit("Import impossible : " + e.getMessage(), true); }
  }
  private void importDit(String m, boolean fin) { pLocal.evenement("{\"t\":\"import\",\"fin\":" + fin + ",\"m\":" + JSONObject.quote(m) + "}"); }
  void copier(String t) { getSystemService(android.content.ClipboardManager.class).setPrimaryClip(android.content.ClipData.newPlainText("Balthazar", t)); }
  String presse() { try { android.content.ClipData c = getSystemService(android.content.ClipboardManager.class).getPrimaryClip(); return c == null || c.getItemCount() == 0 ? "" : String.valueOf(c.getItemAt(0).coerceToText(this)); } catch (RuntimeException e) { return ""; } }
  void partager(String t) { try { startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), "Envoyer à votre IA")); } catch (RuntimeException ignore) { } }

  // ---------------------------------------------------------------- vie de l'application
  private void recevoir(Intent i) {
    if (i == null) return;
    // Menu Partager d'une autre application : on lit, on montre, rien ne part sans votre geste.
    if (Intent.ACTION_SEND.equals(i.getAction()) || Intent.ACTION_SEND_MULTIPLE.equals(i.getAction())) {
      final Intent x = i; setIntent(new Intent(this, Accueil.class)); montrer("accueil", "");
      new Thread(() -> { String e = Partage.recevoir(getApplicationContext(), x); pLocal.evenement(e != null ? e : "{\"t\":\"partage\",\"erreur\":true}"); }).start();
      return;
    }
    // Nos notifications portent un jeton : une autre application ne peut pas faire parler ou questionner Balthazar.
    if (Avis.jeton(this).equals(i.getStringExtra("jeton"))) {
      Bundle r = android.app.RemoteInput.getResultsFromIntent(i); CharSequence x = r == null ? null : r.getCharSequence("reponse"); String q = null;
      if (x != null && x.toString().trim().length() > 0) { getSystemService(NotificationManager.class).cancel(i.getIntExtra("nid", 0)); q = "{\"t\":\"repondre\",\"x\":" + JSONObject.quote(x.toString().trim()) + "}"; }
      else if (i.hasExtra("graphe")) q = "{\"t\":\"graphe\",\"s\":" + JSONObject.quote(i.getStringExtra("graphe")) + "}";
      else if (i.hasExtra("message")) q = "{\"t\":\"message\",\"lire\":false,\"x\":" + JSONObject.quote(i.getStringExtra("message")) + "}";
      else if (i.hasExtra("presenter")) q = "{\"t\":\"presenter\",\"lire\":" + (getSystemService(android.media.AudioManager.class).getRingerMode() == android.media.AudioManager.RINGER_MODE_NORMAL) + ",\"x\":" + JSONObject.quote(i.getStringExtra("presenter")) + "}";
      else if (i.hasExtra("ecouter")) q = "{\"t\":\"ecouter\"}";
      else if (i.hasExtra("lire_message")) q = "{\"t\":\"message\",\"lire\":true,\"x\":" + JSONObject.quote(i.getStringExtra("lire_message")) + "}";
      setIntent(new Intent(this, Accueil.class));
      if (q != null) { montrer("accueil", ""); pLocal.evenement(q); }
      return;
    }
    if (!i.hasExtra("alerte")) return;
    montrer("accueil", "");
    pLocal.evenement("{\"t\":\"alerte\",\"id\":" + i.getIntExtra("alerte", 0) + ",\"lire\":" + i.getBooleanExtra("lire", false) + "}");
  }
  @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); recevoir(i); }
  @Override protected void onResume() { super.onResume(); visible = true; if (!enSalon) local.onResume(); claude.onResume(); pLocal.evenement("{\"t\":\"reveil\"}"); }
  @Override protected void onPause() { super.onPause(); visible = false; voix.annuler(); local.onPause(); }
  @Override protected void onDestroy() { voix.fermer(); local.destroy(); claude.destroy(); super.onDestroy(); }
  @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) {
    boolean oui = g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED;
    if (r == 7) voix.permission(oui);
    pLocal.evenement("{\"t\":\"reveil\"}");
  }
  @Override public void onBackPressed() { if (enSalon) montrer("accueil", ""); else local.evaluateJavascript("!!(window.natif&&natif.arriere&&natif.arriere())", r -> { if (!"true".equals(r)) moveTaskToBack(true); }); }
  /** La page web ne doit pas retenir la touche Retour. */
  @Override public boolean dispatchKeyEvent(android.view.KeyEvent e) {
    if (e.getKeyCode() == android.view.KeyEvent.KEYCODE_BACK && enSalon) { if (e.getAction() == android.view.KeyEvent.ACTION_UP && !e.isCanceled()) montrer("accueil", ""); return true; }
    return super.dispatchKeyEvent(e);
  }

  // ---------------------------------------------------------------- pages
  /** Accueil : fichiers embarqués seulement, aucun réseau. */
  private final class Maison extends WebViewClient {
    @Override public WebResourceResponse shouldInterceptRequest(WebView w, WebResourceRequest r) {
      Uri u = r.getUrl();
      if (u.toString().startsWith("data:") || u.toString().startsWith("blob:")) return null;
      String p = u.getPath() == null ? "" : u.getPath().replaceFirst("^/+", "");
      if ("balthazar.local".equals(u.getHost()) && !p.contains("..")) try {
        String m = p.endsWith(".html") ? "text/html" : p.endsWith(".js") ? "text/javascript" : p.endsWith(".json") ? "application/json" : p.endsWith(".css") ? "text/css" : p.endsWith(".webp") ? "image/webp" : "application/octet-stream";
        return new WebResourceResponse(m, "utf-8", 200, "OK", Collections.singletonMap("Cache-Control", "no-store"), getAssets().open(p.isEmpty() ? "index.html" : p));
      } catch (java.io.IOException ignore) { }
      return new WebResourceResponse("text/plain", "utf-8", 404, "Absent", Collections.<String, String>emptyMap(), new ByteArrayInputStream(new byte[0]));
    }
    @Override public boolean onRenderProcessGone(WebView w, android.webkit.RenderProcessGoneDetail d) { android.util.Log.w("Balthazar", "moteur de page arrêté, accueil"); recreate(); return true; }
    @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) { if (!"balthazar.local".equals(r.getUrl().getHost())) { dehors(r.getUrl().toString()); return true; } return false; }
  }
  private static boolean permis(String h) {
    if (h == null) return false;
    for (String s : new String[] { "claude.ai", "claude.com", "anthropic.com", "claudeusercontent.com" }) if (h.equals(s) || h.endsWith("." + s)) return true;
    return false;
  }
  private boolean refusee(String h) {
    if (!h.endsWith("google.com") && !h.endsWith("apple.com")) return false;
    Toast.makeText(this, "Google refuse la connexion dans une application. Choisissez votre adresse électronique, puis saisissez le code reçu.", Toast.LENGTH_LONG).show(); return true;
  }
  /** Page privée de Balthazar : claude.ai seulement, l'adresse reste visible. */
  private final class Salon extends WebViewClient {
    @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) {
      if (!r.isForMainFrame() || permis(r.getUrl().getHost())) return false;
      String h = String.valueOf(r.getUrl().getHost());
      if (refusee(h)) return true;
      dehors(r.getUrl().toString()); return true;
    }
    @Override public void onPageStarted(WebView w, String u, android.graphics.Bitmap f) { hote.setText("🔒 " + Uri.parse(u).getHost()); claudePret = false; }
    @Override public void doUpdateVisitedHistory(WebView w, String u, boolean r) { String p = String.valueOf(Uri.parse(u).getPath()); hote.setText("🔒 " + Uri.parse(u).getHost()); if (p.startsWith("/login") || p.startsWith("/signup")) claudeEtat("connexion"); else if (p.equals("/") || p.equals("/new") || p.equals("/recents")) w.post(() -> w.loadUrl(page(Accueil.this))); else if (!claudePret) claudeEtat("charge"); CookieManager.getInstance().flush(); }
    /** Si la page de Balthazar ne s'est pas annoncée, c'est qu'une connexion est demandée. */
    @Override public void onPageFinished(WebView w, String u) { w.postDelayed(() -> { if (!claudePret && !"hors_ligne".equals(claudeEtat)) claudeEtat("connexion"); }, 9000); }
    @Override public void onReceivedError(WebView w, WebResourceRequest r, WebResourceError e) { if (r.isForMainFrame()) { claudeCharge = false; claudeEtat("hors_ligne"); } }
    @Override public boolean onRenderProcessGone(WebView w, android.webkit.RenderProcessGoneDetail d) { android.util.Log.w("Balthazar", "moteur de page arrêté, salon"); recreate(); return true; }
  }
  private final class Bord extends WebChromeClient {
    @Override public void onPermissionRequest(PermissionRequest q) {
      boolean micro = permis(q.getOrigin().getHost()) && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
      for (String r : q.getResources()) if (micro && r.equals(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) { q.grant(new String[] { r }); return; }
      q.deny();
    }
    @Override public boolean onCreateWindow(WebView w, boolean d, boolean g, Message m) {
      WebView t = new WebView(Accueil.this);
      t.setWebViewClient(new WebViewClient() { @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { if (!refusee(String.valueOf(r.getUrl().getHost()))) dehors(r.getUrl().toString()); v.destroy(); return true; } });
      ((WebView.WebViewTransport) m.obj).setWebView(t); m.sendToTarget(); return true;
    }
  }
}
