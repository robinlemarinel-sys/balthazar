package fr.balthazar.compagnon;

import android.content.pm.ActivityInfo;
import android.webkit.JavascriptInterface;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/** Ce que les pages peuvent demander au téléphone. Aucune méthode ne donne accès à un compte, un cookie ou un fichier. */
public final class Pont {
  private static final ExecutorService FOND = Executors.newSingleThreadExecutor(), MARCHES = Executors.newFixedThreadPool(3);
  private final Accueil a; final String nom; private final ConcurrentLinkedQueue<String> file = new ConcurrentLinkedQueue<>();

  Pont(Accueil a, String nom) { this.a = a; this.nom = nom; }

  void evenement(String j) { if (file.size() > 200) file.poll(); file.add(j); a.pousser(this); }

  /** Événements en attente, puis file vidée. */
  @JavascriptInterface public String evenements() {
    StringBuilder b = new StringBuilder("["); String x;
    while ((x = file.poll()) != null) { if (b.length() > 1) b.append(','); b.append(x); }
    return b.append(']').toString();
  }
  @JavascriptInterface public String version() { return Accueil.VERSION; }
  @JavascriptInterface public void pret(String etat) { a.pagePrete(this, etat); }
  @JavascriptInterface public void ecouter() { a.voix.ecouter(this); }
  @JavascriptInterface public void arreter() { a.voix.arreter(); }
  @JavascriptInterface public void annuler() { a.voix.annuler(); }
  @JavascriptInterface public void parler(String t) { a.voix.parler(this, t == null ? "" : t.substring(0, Math.min(1500, t.length()))); }
  @JavascriptInterface public void taire() { a.voix.taire(); }
  @JavascriptInterface public void cours(String id) {
    FOND.execute(() -> { try { evenement(new JSONObject().put("t", "cours").put("id", id).put("r", Cours.lire()).toString()); } catch (Exception ignore) { } });
  }
  @JavascriptInterface public String alertes() { JSONArray l = Alertes.liste(a); return l.toString(); }
  @JavascriptInterface public void fiches(String j) { FOND.execute(() -> Alertes.fiches(a, j)); }
  /** Accueil : question de l'utilisateur, transmise à sa page privée, restée ouverte derrière. */
  @JavascriptInterface public void demander(String j) {
    if (this != a.accueil()) return;
    FOND.execute(() -> { String x = j; try { JSONObject o = new JSONObject(j), p = Ia.trouver(a, "page"); if (o.optString("t").equals("demande") && p != null) x = o.put("contexte", Ia.contexte(a, p, o.optString("x"), "", o.optString("portefeuille"))).toString(); } catch (Exception ignore) { } final String y = x; a.runOnUiThread(() -> a.demander(y)); });
  }
  private boolean ici() { return this == a.accueil(); }
  private String vide(boolean b, String s) { return b ? s : ""; }
  /** Question à une IA par clé ou locale. */
  @JavascriptInterface public void interroger(String j) {
    if (!ici()) return;
    new Thread(() -> {
      try {
        JSONObject o = new JSONObject(j), ia = Ia.trouver(a, Ia.actif(a)); String id = o.getString("id"), al = "";
        if (o.has("alerte") && !o.isNull("alerte")) { JSONArray l = Alertes.liste(a); for (int k = 0; k < l.length(); k++) if (String.valueOf(l.getJSONObject(k).getInt("id")).equals(o.getString("alerte"))) al = l.getJSONObject(k).getString("texte"); }
        if (ia == null) { evenement(new JSONObject().put("t", "reponse").put("id", id).put("texte", "Choisissez d'abord une IA dans les réglages.").put("fin", true).put("erreur", true).toString()); return; }
        Ia.interroger(a, ia, o.getJSONArray("tours"), Ia.contexte(a, ia, o.optString("x"), al, o.optString("portefeuille")), Partage.images(o.optString("images", null)), (t, f, e) -> { try { evenement(new JSONObject().put("t", "reponse").put("id", id).put("texte", t).put("fin", f).put("erreur", e).toString()); } catch (Exception ignore) { } if (f && !e) absent(t); });
      } catch (Exception ignore) { }
    }).start();
  }
  @JavascriptInterface public void iaArreter() { if (ici()) Ia.arreter(); }
  @JavascriptInterface public String ias() { return vide(ici(), ici() ? Ia.liste(a) : ""); }
  @JavascriptInterface public String iaEnregistrer(String j) { return ici() ? Ia.enregistrer(a, j) : ""; }
  @JavascriptInterface public void iaRetirer(String id) { if (ici()) Ia.retirer(a, id); }
  @JavascriptInterface public void iaChoisir(String id) { if (ici()) { Ia.choisir(a, id); if (id.equals("page")) a.runOnUiThread(a::relancerPage); } }
  @JavascriptInterface public void iaModeles(String id) { if (ici()) FOND.execute(() -> { try { evenement(new JSONObject(Ia.modeles(a, id)).put("t", "modeles").toString()); } catch (Exception ignore) { } }); }
  private String prompt(String n) { try { return Ia.texte(a.getAssets().open(n + ".txt")); } catch (java.io.IOException e) { return ""; } }
  private String question(String q) { try { JSONObject p = Ia.trouver(a, "partage"); return q.equals("appairage") ? prompt("appairage") : prompt("persona") + "\nContexte :\n" + Ia.contexte(a, p, q, "", "") + "Cours du moment : " + Cours.lire() + "\n\nQuestion : " + q; } catch (Exception e) { return q; } }
  @JavascriptInterface public void copier(String q) { if (ici()) FOND.execute(() -> { String t = question(q); a.runOnUiThread(() -> a.copier(t)); }); }
  @JavascriptInterface public void partager(String q) { if (ici()) FOND.execute(() -> { String t = question(q); a.runOnUiThread(() -> a.partager(t)); }); }
  @JavascriptInterface public String presse() { return ici() ? a.presse() : ""; }
  @JavascriptInterface public String fiche() { return ici() ? Coffre.lire(a, "fiche") : ""; }
  @JavascriptInterface public void ficheMettre(String t) { if (ici()) try { Coffre.mettre(a, "fiche", t.trim().substring(0, Math.min(8000, t.trim().length()))); } catch (Exception ignore) { } }
  @JavascriptInterface public void importer() { if (ici()) a.runOnUiThread(a::importer); }
  @JavascriptInterface public void historiqueEffacer() { if (ici()) Memoire.de(a).effacer(); }
  @JavascriptInterface public String portefeuille() { return ici() ? Coffre.lire(a, "portefeuille") : ""; }
  /** Saisie : les cours du moment servent de référence à l'estimation. */
  @JavascriptInterface public String portefeuilleMettre(String j) { if (!ici()) return ""; try { if (j.isEmpty()) { Coffre.mettre(a, "portefeuille", ""); return ""; } JSONObject r = Cours.lire(); if (!r.has("cours")) return "Cours indisponibles : réessayez dans un instant."; Coffre.mettre(a, "portefeuille", new JSONObject(j).put("quand", new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", java.util.Locale.US).format(new java.util.Date())).put("ref", r).toString()); return ""; } catch (Exception e) { return "Enregistrement impossible."; } }
  /** Page privée de l'utilisateur : valeurs qu'il y a déjà confiées, reprises une seule fois. */
  @JavascriptInterface public void portefeuilleInitial(String j) { if (this == a.salon() && !Coffre.a(a, "portefeuille") && !a.getSharedPreferences("ia", 0).getBoolean("repris", false)) try { new JSONObject(j).getJSONObject("ref"); Coffre.mettre(a, "portefeuille", j); a.getSharedPreferences("ia", 0).edit().putBoolean("repris", true).apply(); a.accueil().evenement("{\"t\":\"portefeuille\"}"); } catch (Exception ignore) { } }
  @JavascriptInterface public boolean robot() { return a.voix.robot(); }
  @JavascriptInterface public void robotMettre(boolean v) { if (ici()) a.voix.robot(v); }
  @JavascriptInterface public double vitesse() { return a.voix.vitesse(); }
  @JavascriptInterface public void vitesseMettre(double v) { if (ici()) a.voix.vitesse((float) v); }
  /** Page de Balthazar : réponse au fil de l'eau. */
  @JavascriptInterface public void reponse(String j) {
    if (this != a.salon()) return;
    a.accueil().evenement(j);
    try { JSONObject o = new JSONObject(j); if ("reponse".equals(o.optString("t")) && o.optBoolean("fin") && !o.optBoolean("erreur")) absent(o.optString("texte")); } catch (Exception ignore) { }
  }
  /** Réponse terminée alors que l'application n'est pas à l'écran : notification. */
  private void absent(String t) { if (!Accueil.aLEcran() && t != null && !t.trim().isEmpty()) Avis.message(a, t.trim()); }
  // ---------------------------------------------------------------- marchés
  private void marche(String id, String t, Object r) { try { evenement(new JSONObject().put("t", t).put("id", id).put("r", r).toString()); } catch (Exception ignore) { } }
  @JavascriptInterface public void historique(String id, String sym, String per) { if (ici()) MARCHES.execute(() -> marche(id, "historique", Marches.historique(sym, per))); }
  @JavascriptInterface public void chercher(String id, String q) { if (ici()) MARCHES.execute(() -> { try { marche(id, "recherche", Marches.chercher(q)); } catch (Exception e) { try { evenement(new JSONObject().put("t", "recherche").put("id", id).put("erreur", "Recherche indisponible.").toString()); } catch (Exception ignore) { } } }); }
  @JavascriptInterface public String marches() { return ici() ? Marches.liste(a) : "[]"; }
  @JavascriptInterface public void marchesMettre(String j) { if (ici()) Marches.listeMettre(a, j); }
  @JavascriptInterface public String seuils() { return ici() ? Marches.seuils(a).toString() : "[]"; }
  @JavascriptInterface public void seuilAjouter(String id, String j) { if (ici()) MARCHES.execute(() -> { String m; try { m = Marches.seuilAjouter(a, new JSONObject(j)); } catch (Exception e) { m = "Seuil illisible."; } try { evenement(new JSONObject().put("t", "seuil").put("id", id).put("m", m).toString()); } catch (Exception ignore) { } }); }
  @JavascriptInterface public void seuilRetirer(String id) { if (ici()) Marches.seuilRetirer(a, id); }
  @JavascriptInterface public String surveillance() { return ici() ? Veilleur.etat(a).toString() : "{}"; }
  @JavascriptInterface public void surveillanceMettre(boolean v) { if (ici()) Veilleur.activer(a, v); }
  @JavascriptInterface public void grapheNotifier(String sym, String per, String texte) { if (ici()) MARCHES.execute(() -> Avis.marche(a, texte.substring(0, Math.min(300, texte.length())), Marches.historique(sym, per), sym, false)); }
  @JavascriptInterface public String rappels() { return ici() ? Rappels.liste(a).toString() : "[]"; }
  @JavascriptInterface public String rappelAjouter(String j) { try { return ici() ? Rappels.ajouter(a, new JSONObject(j)) : ""; } catch (Exception e) { return "Rappel illisible."; } }
  @JavascriptInterface public void rappelRetirer(String id) { if (ici()) Rappels.retirer(a, id); }
  @JavascriptInterface public void briefMettre(boolean v) { if (ici()) Rappels.briefActiver(a, v); }
  @JavascriptInterface public void briefEssai() { if (ici()) MARCHES.execute(() -> Rappels.envoyerBrief(a)); }
  @JavascriptInterface public void actus(String id, String sym, String nom) { if (ici()) MARCHES.execute(() -> marche(id, "actus", Actus.titres(sym, nom))); }
  @JavascriptInterface public String agenda() { return ici() ? Agenda.liste(a).toString() : "[]"; }
  @JavascriptInterface public void bilanEssai() { if (ici()) MARCHES.execute(() -> Bilan.envoyer(a)); }
  @JavascriptInterface public void partageLire(String id) { if (ici()) MARCHES.execute(() -> { try { evenement(Partage.lireLien(id).put("t", "partageTexte").toString()); } catch (Exception ignore) { } }); }
  /** Images d'un partage, pour la page Claude qui répond : base 64, jamais écrites sur le disque. */
  @JavascriptInterface public String partageImages(String id) { return this == a.salon() || ici() ? Partage.images(id).toString() : "[]"; }
  @JavascriptInterface public String calendrier(int decalage, int jours) { return ici() ? Calendrier.jour(a, decalage, jours).toString() : "[]"; }
  @JavascriptInterface public void sauvegarder(String phrase) { if (ici()) a.runOnUiThread(() -> a.sauvegarder(phrase, false)); }
  @JavascriptInterface public void restaurer(String phrase) { if (ici()) a.runOnUiThread(() -> a.sauvegarder(phrase, true)); }
  @JavascriptInterface public void toutEffacer() { if (ici()) MARCHES.execute(() -> { Sauvegarde.toutEffacer(a); a.runOnUiThread(a::recreate); }); }
  @JavascriptInterface public void majVerifier() { if (ici()) MARCHES.execute(() -> { try { evenement(Maj.verifier(a, true).put("t", "maj").toString()); } catch (Exception ignore) { } }); }
  @JavascriptInterface public String alertesEffacer() { if (ici()) a.getSharedPreferences("balthazar", 0).edit().remove("alertes").apply(); return ""; }
  @JavascriptInterface public void silence() { if (ici()) Avis.silence(a, 3600000); }
  @JavascriptInterface public void paysage(boolean v) { if (ici()) a.runOnUiThread(() -> a.setRequestedOrientation(v ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)); }
  @JavascriptInterface public boolean enSalon() { return a.enSalon; }
  @JavascriptInterface public String etat() { return a.etat(); }
  @JavascriptInterface public void regler(String quoi) { a.runOnUiThread(() -> a.regler(quoi)); }
  @JavascriptInterface public void vue(String v, String commande) { a.runOnUiThread(() -> a.montrer(v, commande)); }
  @JavascriptInterface public void origine(int id) { a.runOnUiThread(() -> a.origine(id)); }
  @JavascriptInterface public void ouvrir(String u) { a.runOnUiThread(() -> a.dehors(u)); }
  @JavascriptInterface public void essai() { a.runOnUiThread(() -> Alertes.montrer(a, "Essai", "ESSAI. Voici comment Balthazar vous écrira. Aucune donnée réelle.", null, false)); }
}
