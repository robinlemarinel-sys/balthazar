package fr.balthazar.compagnon;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;
import java.util.Calendar;
import org.json.JSONArray;
import org.json.JSONObject;

/** Votre agenda, en lecture seule et sur autorisation : titres et heures seulement, jamais les lieux ni les participants. Rien n'est envoyé à une IA. */
final class Calendrier {
  private Calendrier() { }
  static boolean permis(Context c) { return c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED; }

  /** Rendez-vous d'un jour : 0 aujourd'hui, 1 demain ; 7 pour les sept prochains jours. */
  static JSONArray jour(Context c, int decalage, int nbJours) {
    JSONArray r = new JSONArray(); if (!permis(c)) return r;
    Calendar k = Calendar.getInstance(Avis.PARIS); k.set(Calendar.HOUR_OF_DAY, 0); k.set(Calendar.MINUTE, 0); k.set(Calendar.SECOND, 0); k.set(Calendar.MILLISECOND, 0); k.add(Calendar.DAY_OF_MONTH, decalage);
    long debut = k.getTimeInMillis(); k.add(Calendar.DAY_OF_MONTH, Math.max(1, nbJours)); long fin = k.getTimeInMillis();
    Uri.Builder b = CalendarContract.Instances.CONTENT_URI.buildUpon(); ContentUris.appendId(b, debut); ContentUris.appendId(b, fin);
    String[] champs = { CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.SELF_ATTENDEE_STATUS };
    try (Cursor q = c.getContentResolver().query(b.build(), champs, CalendarContract.Instances.VISIBLE + " = 1", null, CalendarContract.Instances.BEGIN + " ASC")) {
      while (q != null && q.moveToNext() && r.length() < 40) {
        if (q.getInt(4) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED) continue;
        String t = q.getString(0); if (t == null || t.trim().isEmpty()) t = "(sans titre)";
        r.put(new JSONObject().put("titre", t.trim()).put("debut", q.getLong(1)).put("fin", q.getLong(2)).put("journee", q.getInt(3) == 1));
      }
    } catch (Exception e) { android.util.Log.w("Balthazar", "agenda personnel : " + e); }
    return r;
  }
  /** Une phrase, pour le brief du matin. */
  static String resume(Context c) {
    if (!permis(c)) return "";
    JSONArray l = jour(c, 0, 1); if (l.length() == 0) return "Rien dans votre agenda aujourd’hui. ";
    StringBuilder s = new StringBuilder("Votre journée : ");
    for (int i = 0; i < l.length() && i < 5; i++) { JSONObject e = l.optJSONObject(i); s.append(i > 0 ? " ; " : "").append(e.optBoolean("journee") ? "toute la journée" : Avis.heure(e.optLong("debut"))).append(", ").append(e.optString("titre")); }
    return s.append(l.length() > 5 ? " ; et " + (l.length() - 5) + " autres. " : ". ").toString();
  }
}
