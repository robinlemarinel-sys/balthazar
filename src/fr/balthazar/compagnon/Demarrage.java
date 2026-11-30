package fr.balthazar.compagnon;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Après un redémarrage du téléphone ou une mise à jour : la surveillance reprend ou se programme. */
public final class Demarrage extends BroadcastReceiver {
  @Override public void onReceive(Context c, Intent i) {
    String a = String.valueOf(i.getAction());
    if (a.equals(Intent.ACTION_BOOT_COMPLETED) || a.equals(Intent.ACTION_MY_PACKAGE_REPLACED)) Veilleur.demarrer(c); Rappels.reprendre(c); Bilan.programmer(c); Widget.actualiser(c);
      PendingResult fin = goAsync(); new Thread(() -> { try { Agenda.actualiser(c); } finally { fin.finish(); } }).start();
  }
}
