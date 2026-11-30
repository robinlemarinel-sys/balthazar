// Rappels et minuteurs dits ou écrits en français : « Rappelez-moi demain à 9 h d’appeler le garage », « dans 20 minutes », « minuteur de 10 minutes ».
// La phrase est comprise sur le téléphone ; l'alarme est posée par Android.
const JOURS = ['dimanche', 'lundi', 'mardi', 'mercredi', 'jeudi', 'vendredi', 'samedi'];
const NB = { un: 1, une: 1, deux: 2, trois: 3, quatre: 4, cinq: 5, six: 6, sept: 7, huit: 8, neuf: 9, dix: 10, onze: 11, douze: 12, quinze: 15, vingt: 20, 'vingt-cinq': 25, trente: 30, quarante: 40, 'quarante-cinq': 45, cinquante: 50 };
const nb = s => s in NB ? NB[s] : +s;
const NOMBRE = '(\\d+|une?|deux|trois|quatre|cinq|six|sept|huit|neuf|dix|onze|douze|quinze|vingt(?:-cinq)?|trente|quarante(?:-cinq)?|cinquante)';

/** Durée : « 10 minutes », « une heure et demie », « 2 h 30 », « 90 secondes ». En millisecondes, ou 0. */
export function duree(s) {
  const t = String(s || '').toLowerCase(); let ms = 0, m;
  const re = new RegExp(NOMBRE + '\\s*(heures?|h|minutes?|min|mn|secondes?|s|jours?)\\b', 'g');
  while ((m = re.exec(t))) { const n = nb(m[1]), u = m[2]; ms += n * (u.startsWith('h') ? 36e5 : u.startsWith('j') ? 864e5 : u.startsWith('s') ? 1e3 : 6e4); }
  if (/\bheures? et demie\b/.test(t)) ms += 18e5; if (/\bheures? et quart\b/.test(t)) ms += 9e5;
  if ((m = t.match(/\b(\d+)\s*(?:h|heures?)\s*(\d{1,2})\b(?!\s*(?:min|s))/))) ms = (+m[1] * 60 + +m[2]) * 6e4;
  return ms;
}

/** Commande de rappel, ou null. Rend { quand, texte, minuteur } ou { question }. */
export function analyserRappel(x, maintenant = new Date()) {
  const t = String(x || '').trim().replace(/\s+/g, ' ').replace(/[.!?]+$/, ''); let m;
  if ((m = t.match(/^(?:(?:mets?|mettez|lance[sz]?|règle[sz]?|programme[sz]?)(?:[- ]moi)? )?(?:un )?minuteur (?:de |d’|d')?(.+)$/i))) {
    const d = duree(m[1]); return d ? { quand: maintenant.getTime() + d, texte: `Minuteur de ${m[1].trim()} terminé.`, minuteur: true } : { question: 'Pour combien de temps, le minuteur ?' };
  }
  if (!(m = t.match(/^(?:rappelle[sz]?[- ]moi|rappelez[- ]moi|fai(?:s|tes)[- ]moi penser|pense[sz]? à me rappeler|n’oublie[sz]? pas de me rappeler)\s+(.+)$/i))) return null;
  let reste = ' ' + m[1] + ' ', quand = null, jour = null, h = null, mi = 0;
  const enlever = re => { const r = reste.match(re); if (r) reste = reste.replace(r[0], ' '); return r; };
  let r = enlever(new RegExp('\\s(?:dans|d’ici) ' + NOMBRE + '\\s*(minutes?|min|heures?|h|jours?)(?:\\s+(?:et\\s+)?(demie|quart|\\d+))?\\s', 'i'));
  if (r) { let d = nb(r[1].toLowerCase()) * (r[2].startsWith('h') ? 36e5 : r[2].startsWith('j') ? 864e5 : 6e4); if (r[3]) d += r[3] === 'demie' ? 18e5 : r[3] === 'quart' ? 9e5 : +r[3] * 6e4; quand = maintenant.getTime() + d; }
  else {
    const base = new Date(maintenant); base.setSeconds(0, 0);
    if ((r = enlever(/\s(après-demain|apres-demain|demain|aujourd’hui|aujourd'hui|ce soir|ce matin|cet après-midi|cette nuit)\s/i))) {
      const k = r[1].toLowerCase(); jour = new Date(base); if (k.startsWith('apr')) jour.setDate(jour.getDate() + 2); else if (k === 'demain') jour.setDate(jour.getDate() + 1);
      if (k === 'ce soir') h = 19; else if (k === 'ce matin') h = 9; else if (k === 'cet après-midi') h = 14; else if (k === 'cette nuit') h = 22;
    } else if ((r = enlever(new RegExp('\\s(?:ce |le |la semaine prochaine, |)?(' + JOURS.join('|') + ')(?: prochain)?\\s', 'i')))) {
      jour = new Date(base); const cible = JOURS.indexOf(r[1].toLowerCase()); let d = (cible - jour.getDay() + 7) % 7; if (d === 0) d = 7; jour.setDate(jour.getDate() + d);
    }
    if ((r = enlever(/\s(?:à|a|vers|pour)\s+(midi|minuit)(?:\s+et\s+(demie|quart))?\s/i))) { h = r[1] === 'midi' ? 12 : 0; mi = r[2] === 'demie' ? 30 : r[2] === 'quart' ? 15 : 0; }
    else if ((r = enlever(/\s(?:à|a|vers|pour)\s+(\d{1,2})\s*(?:h|heures?|:)\s*(\d{1,2})?(?:\s+(?:et\s+)?(demie|quart))?(?:\s+(du matin|du soir|de l’après-midi))?\s/i))) {
      h = +r[1]; mi = r[2] ? +r[2] : r[3] === 'demie' ? 30 : r[3] === 'quart' ? 15 : 0; if (r[4] && !/matin/.test(r[4]) && h < 12) h += 12;
    }
    if (h === null && !jour) return { question: 'À quelle heure dois-je vous le rappeler ?' };
    const d = jour || new Date(base); d.setHours(h === null ? 9 : h, mi, 0, 0);
    if (d.getTime() <= maintenant.getTime()) { if (jour && jour.toDateString() === maintenant.toDateString()) return { question: 'Cette heure est déjà passée. À quelle heure dois-je vous le rappeler ?' }; if (!jour) d.setDate(d.getDate() + 1); }
    quand = d.getTime();
  }
  let texte = reste.trim().replace(/^(?:de |d’|d'|du |que |qu’|qu'|à |pour |le |la )/i, '').replace(/\s+,/g, ',').replace(/^,\s*/, '').trim();
  if (!texte) texte = 'Rappel';
  return { quand, texte: texte[0].toUpperCase() + texte.slice(1) };
}

export function creerRappels({ N, E, J, quand }) {
  const liste = () => J(N.rappels?.() || '[]', []).sort((a, b) => a.quand - b.quand);
  function commande(x) {
    const t = x.trim();
    if (/^(?:quels sont |liste[sz]? |montre[sz]?(?:-moi)? |lis(?:ez)?(?:-moi)? )?(?:mes |les )rappels\b/i.test(t) || /^mes rappels/i.test(t)) {
      const l = liste(); return l.length ? `${l.length} rappel${l.length > 1 ? 's' : ''} : ` + l.slice(0, 5).map(r => `${quand(r.quand)}, ${r.texte}`).join(' ; ') + '.' : 'Aucun rappel en attente.';
    }
    if (/^(?:annule[sz]?|supprime[sz]?|retire[sz]?|efface[sz]?) (?:tous )?(?:le |mon |les |mes )?(?:dernier |prochain )?(?:rappels?|minuteurs?)/i.test(t)) {
      const l = liste(); if (!l.length) return 'Aucun rappel à annuler.';
      if (/tous|les rappels|mes rappels/i.test(t)) { l.forEach(r => N.rappelRetirer(r.id)); return `${l.length} rappel${l.length > 1 ? 's' : ''} annulé${l.length > 1 ? 's' : ''}.`; }
      const cible = /dernier/i.test(t) ? l.reduce((a, b) => (a.id > b.id ? a : b)) : l[0]; N.rappelRetirer(cible.id); return `Rappel annulé : ${cible.texte}.`;
    }
    const r = analyserRappel(t); if (!r) return null;
    if (r.question) return r.question;
    return N.rappelAjouter?.(JSON.stringify(r)) || 'Les rappels ne sont pas disponibles ici.';
  }
  function carte(peindre) {
    const l = liste(), e = J(N.etat(), {});
    return E('section', { class: 'carte' }, E('b', { texte: 'Rappels et brief du matin' }),
      ...(l.length ? l.map(r => E('div', { class: 'etape' }, E('span', {}, r.texte, E('small', { texte: quand(r.quand) + (r.minuteur ? ' · minuteur' : '') })), E('button', { texte: 'Annuler', onclick: () => { N.rappelRetirer(r.id); peindre(); } }))) : [E('p', { class: 'note', texte: 'Aucun rappel. Dites par exemple : « Rappelez-moi demain à 9 h d’appeler le garage ».' })]),
      E('div', { class: 'etape' }, E('span', {}, 'Brief du matin', E('small', { texte: '7 h 30, du lundi au vendredi : cours, alertes de la nuit, rappels du jour. Notification avec « Écouter ».' })),
        E('button', { texte: e.brief ? 'Désactiver' : 'Activer', onclick: () => { N.briefMettre(!e.brief); peindre(); } })),
      E('div', { class: 'actions' }, E('button', { texte: 'Recevoir le brief maintenant', onclick: () => N.briefEssai() })));
  }
  return { commande, carte, reconnait: x => !!commande.length && (/^(?:quels sont |liste[sz]? |montre[sz]?(?:-moi)? |lis(?:ez)?(?:-moi)? )?(?:mes |les )rappels\b|^mes rappels|^(?:annule[sz]?|supprime[sz]?|retire[sz]?|efface[sz]?) (?:tous )?(?:le |mon |les |mes )?(?:dernier |prochain )?(?:rappels?|minuteurs?)/i.test(x.trim()) || !!analyserRappel(x)) };
}
