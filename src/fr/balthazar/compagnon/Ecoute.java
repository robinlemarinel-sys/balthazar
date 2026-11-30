package fr.balthazar.compagnon;

import android.app.Notification;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/** Reprend sous le nom de Balthazar les avis envoyés par Claude ou par le bot Telegram. Les autres notifications ne sont pas lues. */
public class Ecoute extends NotificationListenerService {
  private static String dit(Bundle e, String k) { return Alertes.propre(e.getCharSequence(k)); }

  @Override public void onNotificationPosted(StatusBarNotification n) {
    String p = n.getPackageName();
    boolean claude = p.equals("com.anthropic.claude"), telegram = p.startsWith("org.telegram.") || p.equals("org.thunderdog.challegram");
    if (!claude && !telegram) return;
    Notification o = n.getNotification();
    if ((o.flags & (Notification.FLAG_GROUP_SUMMARY | Notification.FLAG_ONGOING_EVENT | Notification.FLAG_FOREGROUND_SERVICE)) != 0) return;
    Bundle e = o.extras;
    String titre = dit(e, Notification.EXTRA_TITLE), texte = dit(e, Notification.EXTRA_BIG_TEXT);
    if (titre.isEmpty()) titre = dit(e, Notification.EXTRA_CONVERSATION_TITLE);
    if (texte.isEmpty()) texte = dernierMessage(e);
    if (texte.isEmpty()) texte = dit(e, Notification.EXTRA_TEXT);
    if (texte.isEmpty() || !Alertes.concerne(claude, titre, texte)) return;
    texte = Alertes.corps(texte);
    String source = claude ? "Claude" : "Telegram";
    boolean neuve = Alertes.ajouter(this, source, texte);
    Alertes.montrer(this, source, texte, o.contentIntent, !neuve);
    Accueil.signaler();
    try { cancelNotification(n.getKey()); } catch (RuntimeException ignore) { }
  }

  private static String dernierMessage(Bundle e) {
    Parcelable[] l = e.getParcelableArray(Notification.EXTRA_MESSAGES);
    if (l == null || l.length == 0 || !(l[l.length - 1] instanceof Bundle)) return "";
    return Alertes.propre(((Bundle) l[l.length - 1]).getCharSequence("text"));
  }
}
