package fr.balthazar.compagnon;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Tuile des réglages rapides : un appui, Balthazar s'ouvre et écoute. */
public final class Tuile extends TileService {
  @Override public void onStartListening() { Tile t = getQsTile(); if (t != null) { t.setState(Tile.STATE_INACTIVE); t.setLabel("Balthazar"); t.updateTile(); } }
  @Override public void onClick() {
    Intent i = new Intent(this, Accueil.class).setAction("tuile").putExtra("ecouter", "1").putExtra("jeton", Avis.jeton(this)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 61, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
    else startActivityAndCollapse(i);
  }
}
