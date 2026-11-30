package fr.balthazar.compagnon;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/** Boutons des notifications et réveil de la surveillance. Non exporté : seule l'application peut l'appeler. */
public final class Recepteur extends BroadcastReceiver {
  @Override public void onReceive(Context c, Intent i) {
    Cours.appli = c.getApplicationContext(); String a = String.valueOf(i.getAction());
    if (a.equals("silence")) { Avis.silence(c, 3600000); Toast.makeText(c, "Balthazar : notifications sans son pendant une heure.", Toast.LENGTH_SHORT).show(); }
    else if (a.equals("arreter")) { Veilleur.activer(c, false); Toast.makeText(c, "Surveillance des cours arrêtée. Vous pouvez la relancer depuis l'écran Marchés.", Toast.LENGTH_LONG).show(); }
    else if (a.equals("reveil")) Veilleur.demarrer(c);
    else if (a.equals("annonce")) Agenda.sonner(c, String.valueOf(i.getStringExtra("id")));
    else if (a.equals("bilan")) { PendingResult fin = goAsync(); new Thread(() -> { try { Bilan.envoyer(c); } finally { fin.finish(); } }).start(); }
    else if (a.equals("rappel")) Rappels.sonner(c, String.valueOf(i.getStringExtra("id")));
    else if (a.equals("brief")) { PendingResult fin = goAsync(); new Thread(() -> { try { Rappels.envoyerBrief(c); } finally { fin.finish(); } }).start(); }
  }
}
