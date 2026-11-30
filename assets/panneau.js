// Connexions : IA, appairage, historique, portefeuille, voix. Tout reste sur ce téléphone.
export function creer({ N, E, J, $, fr, quand, surChange, estimer, geste }) {
  const P = $('#panneau'), MODELES = [
    ['OpenAI (ChatGPT), clé d’API', 'openai', 'https://api.openai.com/v1'], ['Anthropic (Claude), clé d’API', 'anthropic', 'https://api.anthropic.com'], ['Google Gemini, clé d’API', 'openai', 'https://generativelanguage.googleapis.com/v1beta/openai'],
    ['Mistral, clé d’API', 'openai', 'https://api.mistral.ai/v1'], ['OpenRouter, clé d’API', 'openai', 'https://openrouter.ai/api/v1'], ['Ollama, sur mon réseau', 'openai', 'http://192.168.1.10:11434/v1'], ['LM Studio, sur mon réseau', 'openai', 'http://192.168.1.10:1234/v1'], ['Autre IA compatible', 'openai', 'https://'],
  ];
  const DROITS = [['fiche', 'Ma fiche d’appairage'], ['historique', 'Extraits de mon historique importé'], ['portefeuille', 'Mon portefeuille']];
  const lire = () => J(N.ias(), { liste: [] });
  const b = (t, f, c) => E('button', { texte: t, type: 'button', class: c, onclick: f });
  const bloc = (t, ...e) => E('section', { class: 'carte' }, E('b', { texte: t }), ...e);
  const note = t => E('p', { class: 'note', texte: t });
  let message = '', edition = null;
  const dire = t => { message = t; peindre(); };

  function formulaire(o) {
    const ch = (id, lab, v, p = {}) => E('label', { class: 'champ' }, lab, Object.assign(E('input', { id: 'f-' + id, autocomplete: 'off', autocapitalize: 'off', spellcheck: 'false', ...p }), { value: v || '' }));
    const sel = E('select', { id: 'f-modeles', hidden: true }); sel.addEventListener('change', () => { $('#f-modele').value = sel.value; });
    const val = () => ({ ...o, nom: $('#f-nom').value.trim() || 'Mon IA', url: $('#f-url').value.trim(), modele: $('#f-modele').value.trim(), cle: $('#f-cle').value, droits: o.droits || {} });
    const garder = () => { const r = N.iaEnregistrer(JSON.stringify(val())); if (!r.startsWith('ok:')) { $('#f-dit').textContent = r; return null; } o = { ...val(), id: r.slice(3), cle: undefined }; $('#f-cle').value = ''; return o.id; };
    return bloc(o.id ? 'Modifier cette IA' : 'Ajouter une IA', ch('nom', 'Nom', o.nom), ch('url', 'Adresse', o.url, { inputmode: 'url' }), ch('cle', o.id ? 'Clé (laisser vide pour la garder)' : 'Clé d’API, si cette IA en demande une', '', { type: 'password' }), ch('modele', 'Modèle', o.modele, { placeholder: 'touchez « Voir les modèles »' }), sel,
      note('La clé est chiffrée par le téléphone et n’est envoyée qu’à l’adresse ci-dessus. Elle peut être facturée par son fournisseur.'), E('p', { class: 'note', id: 'f-dit', role: 'status' }),
      E('div', { class: 'actions' }, b('Voir les modèles', () => { const id = garder(); if (!id) return; $('#f-dit').textContent = 'Lecture…'; N.iaModeles(id); }), b('Enregistrer et utiliser', () => { const id = garder(); if (!id) return; if (!o.modele) { $('#f-dit').textContent = 'Choisissez un modèle.'; return; } N.iaChoisir(id); edition = null; surChange(); dire('Balthazar répondra avec « ' + o.nom + ' ».'); }), b('Annuler', () => { edition = null; peindre(); })));
  }
  function peindre() {
    const e = lire(), h = P.querySelector('.contenu'); h.replaceChildren();
    if (message) h.append(E('p', { class: 'note dit', role: 'status', texte: message })); message = '';
    if (edition) { h.append(formulaire(edition)); return; }
    h.append(bloc('L’IA qui répond', ...e.liste.map(o => E('div', { class: 'ligne' }, E('label', { class: 'choix' }, Object.assign(E('input', { type: 'radio', name: 'ia' }), { checked: o.id === e.actif, onchange: () => { if ((o.type === 'openai' || o.type === 'anthropic') && !o.modele) { edition = o; peindre(); return; } N.iaChoisir(o.id); surChange(); dire('Balthazar répondra avec « ' + o.nom + ' ».'); } }), E('span', {}, o.nom, E('small', { texte: o.type === 'page' ? 'Compte Claude de cette page, sans clé.' : o.type === 'partage' ? 'Balthazar prépare la question, vous collez la réponse.' : `${o.modele || 'modèle à choisir'}${o.cle ? ' · clé enregistrée' : ''}` }))),
      E('div', { class: 'droits' }, ...DROITS.map(([k, n]) => E('label', {}, Object.assign(E('input', { type: 'checkbox' }), { checked: !!o.droits?.[k], onchange: ev => { N.iaEnregistrer(JSON.stringify({ ...o, cle: undefined, droits: { ...(o.droits || {}), [k]: ev.target.checked } })); } }), ' ' + n))),
      o.type === 'openai' || o.type === 'anthropic' ? E('div', { class: 'actions' }, b('Modifier', () => { edition = o; peindre(); }), b('Retirer', () => { N.iaRetirer(o.id); surChange(); dire('Cette IA et sa clé sont effacées du téléphone.'); })) : null)),
      note('Cochez ce que chaque IA peut recevoir. Rien d’autre ne lui est transmis, hormis votre question, les cours et les alertes.')));
    const s = E('select', {}, E('option', { texte: 'Ajouter une IA…', value: '' }), ...MODELES.map((m, i) => E('option', { texte: m[0], value: i }))); s.addEventListener('change', () => { const m = MODELES[s.value]; if (m) { edition = { nom: m[0].replace(/, (clé d’API|sur mon réseau)/, ''), type: m[1], url: m[2], droits: {} }; peindre(); } }); h.append(bloc('Une autre IA', s));
    const zone = Object.assign(E('textarea', { rows: 5, placeholder: 'Collez ici la fiche rédigée par votre IA' }), { value: N.fiche() });
    h.append(bloc('Appairage', note('1. Envoyez le prompt à votre IA habituelle. 2. Relisez sa fiche. 3. Collez-la ici : Balthazar la transmettra aux IA que vous autorisez.'), E('div', { class: 'actions' }, b('Copier le prompt', () => { N.copier('appairage'); dire('Prompt copié. Collez-le dans votre IA.'); }), b('Envoyer à une application', () => N.partager('appairage'))), zone, E('div', { class: 'actions' }, b('Coller', () => { zone.value = N.presse(); }), b('Enregistrer la fiche', () => { N.ficheMettre(zone.value); dire(zone.value.trim() ? 'Fiche enregistrée sur ce téléphone.' : 'Fiche effacée.'); }))));
    h.append(bloc('Historique', note(e.historique ? `${e.historique.toLocaleString('fr-FR')} messages indexés sur ce téléphone.` : 'Importez l’archive que ChatGPT ou Claude vous envoie (Paramètres, Données, Exporter). Balthazar y cherche les passages utiles à votre question.'), E('p', { class: 'note', id: 'importEtat', role: 'status' }), E('div', { class: 'actions' }, b('Importer une archive', () => N.importer()), e.historique ? b('Tout effacer', () => { if (P.dataset.sur) { delete P.dataset.sur; N.historiqueEffacer(); dire('Historique effacé du téléphone.'); } else { P.dataset.sur = 1; dire('Touchez encore « Tout effacer » pour confirmer.'); } }) : null)));
    const pf = J(N.portefeuille(), { lignes: [] }), L = [['nvda', 'NVIDIA'], ['anthropic', 'Anthropic'], ['psp5', 'S&P 500, PSP5']], est = estimer();
    h.append(bloc('Portefeuille', note('Indiquez la valeur en euros affichée par votre courtier. Balthazar la fait évoluer avec les cours : c’est une estimation, votre courtier fait foi.'), ...L.map(([k, n]) => E('label', { class: 'champ' }, n + ' (€)', Object.assign(E('input', { id: 'p-' + k, inputmode: 'decimal' }), { value: (pf.lignes.find(l => l.cle === k)?.valeur ?? '').toString().replace('.', ',') }))), est ? note(`Valeurs saisies ${quand(Date.parse(pf.quand))}. Estimation actuelle : ${fr(est.total)} €.`) : null,
      E('div', { class: 'actions' }, b('Enregistrer', () => { const l = L.map(([k]) => ({ cle: k, valeur: Number($('#p-' + k).value.replace(/\s/g, '').replace(',', '.')) || 0 })).filter(x => x.valeur > 0); const r = N.portefeuilleMettre(JSON.stringify({ lignes: l })); surChange(); dire(r || 'Portefeuille enregistré sur ce téléphone.'); }), b('Effacer', () => { N.portefeuilleMettre(''); surChange(); dire('Portefeuille effacé.'); }))));
    const ro = N.robot(); h.append(bloc('Voix', E('div', { class: 'actions' }, b(ro ? 'Robotique ✓' : 'Robotique', () => { N.robotMettre(true); peindre(); N.taire(); N.parler('Timbre robotique. Je suis à votre écoute.'); }), b(ro ? 'Naturelle' : 'Naturelle ✓', () => { N.robotMettre(false); peindre(); N.taire(); N.parler('Timbre naturel. Je suis à votre écoute.'); })),
      E('div', { class: 'actions' }, [['Lente', .88], ['Normale', 1], ['Rapide', 1.12]].map(([n, v]) => b(Math.abs(N.vitesse() - v) < .02 ? n + ' ✓' : n, () => { N.vitesseMettre(v); peindre(); N.taire(); N.parler('Vitesse ' + n.toLowerCase() + '. Je suis à votre écoute.'); })))));
    h.append(bloc('Confidentialité', note('Aucun compte Balthazar, aucun serveur commun : deux téléphones ne peuvent pas lire les données l’un de l’autre. Clés, fiche, historique et portefeuille restent ici ; la sauvegarde chiffrée (Réglages, Mémoire et sauvegarde) n’est lisible qu’avec votre phrase secrète. L’IA choisie reçoit vos questions selon ses propres règles. Désinstaller efface tout.')));
  }
  return {
    ouvrir() { P.hidden = false; message = ''; edition = null; peindre(); P.querySelector('.contenu').scrollTop = 0; }, fermer() { P.hidden = true; }, ouvert: () => !P.hidden,
    recevoir(e) {
      if (e.t === 'modeles') { const d = $('#f-dit'); if (!d) return; if (e.erreur) { d.textContent = e.erreur; return; } const s = $('#f-modeles'); s.replaceChildren(E('option', { texte: `${e.modeles.length} modèles`, value: '' }), ...e.modeles.map(m => E('option', { texte: m, value: m }))); s.hidden = false; d.textContent = 'Choisissez un modèle.'; }
      if (e.t === 'import') { const d = $('#importEtat'); if (e.fin) dire(e.m); else if (d) d.textContent = e.m; }
    },
  };
}
