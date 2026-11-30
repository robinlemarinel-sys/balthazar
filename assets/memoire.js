// Mémoire consultable : ce que Balthazar sait de vous (la fiche), ce qu'il propose de retenir, sauvegarde chiffrée et effacement.
// Tout reste sur le téléphone ; la fiche n'est transmise qu'aux IA que vous y avez autorisées.
export function analyserMemoire(x) {
  const t = String(x || '').trim().replace(/[.!]+$/, ''); let m;
  if ((m = t.match(/^(?:retene?z|retiens|souvenez-vous|souviens-toi|note[sz]?|n’oublie[sz]? pas|n'oublie[sz]? pas|mémorise[sz]?)\s+(?:bien\s+)?(?:que|qu’|qu')\s*(.+)$/i))) return { k: 'retenir', fait: m[1] };
  if ((m = t.match(/^(?:oublie[sz]?|efface[sz]? de (?:ta|votre) mémoire)\s+(?:que\s+|qu’|qu')?(.+)$/i)) && !/^(?:ça|cela|le partage|l’image|l'image|ce document)$/i.test(m[1])) return { k: 'oublier', fait: m[1] };
  if (/^(?:que|qu’est-ce que|qu'est-ce que) (?:savez-vous|sais-tu|vous savez|tu sais|retenez-vous|retiens-tu) (?:de|sur) moi\s*\??$|^(?:que|qu’est-ce que|qu'est-ce que) (?:vous retenez|tu retiens)\s*\??$|^ma fiche\s*\??$/i.test(t)) return { k: 'lister' };
  return null;
}
const propre = s => s.trim().replace(/^[-–•]\s*/, '');
const mots = s => new Set(s.toLowerCase().normalize('NFD').replace(/\p{M}/gu, '').split(/[^a-z0-9]+/).filter(w => w.length > 3));

export function creerMemoire({ N, E, J, quand }) {
  const lignes = () => (N.fiche?.() || '').split('\n').map(l => l.trimEnd()).filter(l => l.trim());
  const ecrire = l => N.ficheMettre?.(l.join('\n'));
  function retenir(fait) {
    const f = propre(fait).replace(/^je\s/i, 'Je '); if (!f) return 'Je n’ai rien à retenir.';
    if (/mot de passe|code secret|\bcode pin\b|identifiant|carte bancaire|iban/i.test(f)) return 'Je ne retiens ni mot de passe, ni code, ni identifiant.';
    const l = lignes(); if (l.some(x => propre(x).toLowerCase() === f.toLowerCase())) return 'Je le savais déjà.';
    l.push('- ' + f[0].toUpperCase() + f.slice(1)); ecrire(l); return `C’est retenu : ${f[0].toLowerCase() + f.slice(1)}. Vous le retrouverez dans les réglages, rubrique Mémoire.`;
  }
  function oublier(fait) {
    const l = lignes(), q = mots(fait); if (!l.length) return 'Je ne retiens rien sur vous pour l’instant.';
    const notes = l.map((x, i) => ({ i, n: [...mots(x)].filter(w => q.has(w)).length })).filter(x => x.n > 0).sort((a, b) => b.n - a.n);
    if (!notes.length) return 'Je ne trouve rien de tel dans ce que je retiens.';
    const [x] = notes, txt = propre(l[x.i]); l.splice(x.i, 1); ecrire(l); return `C’est oublié : ${txt}.`;
  }
  function lister() { const l = lignes(); return l.length ? `Je retiens ${l.length} élément${l.length > 1 ? 's' : ''} : ` + l.slice(0, 8).map(x => propre(x).replace(/[.;]\s*$/, '')).join(' ; ') + (l.length > 8 ? ' ; et d’autres, visibles dans les réglages.' : '.') : 'Je ne retiens rien sur vous pour l’instant. Dites « Retenez que… » pour me confier quelque chose.'; }
  function commande(c) { return c.k === 'retenir' ? retenir(c.fait) : c.k === 'oublier' ? oublier(c.fait) : lister(); }
  /** « À retenir : … » en fin de réponse : proposé, jamais enregistré sans vous. */
  const proposition = t => { const m = String(t || '').match(/(?:^|\n)\s*À retenir\s*:\s*(.+?)\s*$/i); return m ? m[1].replace(/^[«"“]\s*|\s*[»"”]$/g, '') : null; };

  let message = '', confirmer = 0;
  function carte(peindre) {
    const e = J(N.etat(), {}), l = lignes(), ias = J(N.ias?.() || '', null), dit = t => { message = t; peindre(); };
    const nouveau = E('input', { type: 'text', placeholder: 'Ajouter : je préfère les réponses courtes…', 'aria-label': 'Fait à retenir' });
    const phrase = E('input', { type: 'password', placeholder: 'Phrase secrète, dix caractères au moins', 'aria-label': 'Phrase secrète', autocomplete: 'new-password' });
    const ligne = (t, b) => E('div', { class: 'etape' }, E('span', { texte: t }), b);
    return E('section', { class: 'carte' }, E('b', { texte: 'Mémoire et sauvegarde' }),
      E('p', { class: 'note', texte: 'Ce que je sais de vous (votre fiche). Je ne l’envoie qu’aux IA que vous y avez autorisées.' }),
      ...(l.length ? l.map((x, i) => ligne(propre(x), E('button', { texte: 'Oublier', onclick: () => { const m = lignes(); m.splice(i, 1); ecrire(m); peindre(); } }))) : [E('p', { class: 'note', texte: 'Rien pour l’instant.' })]),
      E('div', { class: 'ligneChamp' }, nouveau, E('button', { texte: 'Retenir', onclick: () => { if (nouveau.value.trim()) dit(retenir(nouveau.value)); } })),
      ligne(`Historique importé : ${(ias?.historique || 0).toLocaleString('fr-FR')} messages`, E('button', { texte: 'Effacer', onclick: () => { N.historiqueEffacer(); dit('Historique importé effacé.'); } })),
      ligne(`Alertes gardées : ${J(N.alertes(), []).length}`, E('button', { texte: 'Effacer', onclick: () => { N.alertesEffacer?.(); dit('Alertes effacées.'); } })),
      E('b', { texte: 'Sauvegarde chiffrée', style: 'display:block;margin-top:12px' }),
      E('p', { class: 'note', texte: 'Réglages, IA et clés, fiche, portefeuille, liste suivie, seuils, rappels et alertes, chiffrés par votre phrase secrète, dans un fichier que vous rangez où vous voulez. La phrase n’est gardée nulle part : perdue, la sauvegarde est illisible. L’historique importé n’y est pas.' }),
      phrase, E('div', { class: 'actions', style: 'margin-top:8px' }, E('button', { texte: 'Sauvegarder', onclick: () => { N.sauvegarder?.(phrase.value); phrase.value = ''; } }), E('button', { texte: 'Restaurer', onclick: () => { N.restaurer?.(phrase.value); phrase.value = ''; } })),
      message ? E('p', { class: 'dit', texte: message, 'aria-live': 'polite' }) : null,
      E('div', { class: 'actions', style: 'margin-top:12px' }, E('button', { texte: Date.now() - confirmer < 6000 ? 'Confirmer : tout effacer' : 'Tout effacer', onclick: () => { if (Date.now() - confirmer < 6000) { N.toutEffacer?.(); message = 'Effacement…'; } else { confirmer = Date.now(); message = 'Réglages, IA et clés, fiche, portefeuille, historique, alertes et rappels seront effacés de ce téléphone. Touchez à nouveau pour confirmer. La connexion à Claude reste.'; setTimeout(peindre, 6100); } peindre(); } })),
      E('p', { class: 'note', texte: e.maj?.nouvelle ? `Version ${e.maj.derniere} disponible.` : `Mises à jour : ${e.maj?.erreur ? e.maj.erreur : e.maj?.derniere ? 'vous avez la dernière version' : 'pas encore vérifiées'}${e.maj?.lu ? ', vérifié ' + quand(e.maj.lu) : ''}.` }),
      E('div', { class: 'actions' }, E('button', { texte: 'Vérifier les mises à jour', onclick: () => N.majVerifier?.() }), e.maj?.nouvelle && e.maj.lien ? E('button', { texte: 'Ouvrir la page de la version', onclick: () => N.ouvrir(e.maj.lien) }) : null));
  }
  return { commande, proposition, retenir, carte, recu(m) { message = m; } };
}
