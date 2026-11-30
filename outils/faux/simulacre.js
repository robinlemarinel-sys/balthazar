// Simulacre de window.claude pour les essais locaux : base en mémoire, utilisateur, réponses scénarisées.
(() => {
  const docs = new Map(), abos = new Set(), journal = [];
  const snapD = p => ({ id: p.split('/').pop(), exists: docs.has(p), data: () => docs.get(p), metadata: { fromCache: false, hasPendingWrites: false } });
  const notifier = p => { for (const a of abos) if (a.touche(p)) a.tirer(); };
  const dansCol = (c, p) => p.startsWith(c + '/') && !p.slice(c.length + 1).includes('/');
  const col = (c, opt = {}) => ({
    path: c, orderBy: (f, d) => col(c, { ...opt, f, d }), limit: n => col(c, { ...opt, n }), where: () => col(c, opt),
    doc: id => doc(c + '/' + (id || Math.random().toString(36).slice(2))),
    liste() { let l = [...docs.keys()].filter(p => dansCol(c, p)).map(snapD); if (opt.f) l.sort((a, b) => (opt.d === 'desc' ? -1 : 1) * (String(a.data()[opt.f]) < String(b.data()[opt.f]) ? -1 : 1)); return opt.n ? l.slice(0, opt.n) : l; },
    onSnapshot(f) { let av = new Map(); const tirer = () => { const l = this.liste(); const ch = l.filter(d => av.get(d.id) !== JSON.stringify(d.data())).map(d => ({ type: av.has(d.id) ? 'modified' : 'added', doc: d })); av = new Map(l.map(d => [d.id, JSON.stringify(d.data())])); f({ docs: l, size: l.length, empty: !l.length, docChanges: () => ch, metadata: { fromCache: false } }); }; const a = { touche: p => dansCol(c, p), tirer }; abos.add(a); setTimeout(tirer, 5); return () => abos.delete(a); },
  });
  const doc = p => ({ id: p.split('/').pop(), path: p, get: async () => snapD(p), set: async d => { docs.set(p, structuredClone(d)); journal.push(['set', p, d]); notifier(p); }, update: async d => { docs.set(p, { ...docs.get(p), ...d }); notifier(p); }, delete: async () => { docs.delete(p); journal.push(['delete', p]); notifier(p); }, onSnapshot(f) { const a = { touche: q => q === p, tirer: () => f(snapD(p)) }; abos.add(a); setTimeout(a.tirer, 5); return () => abos.delete(a); } });
  const db = { doc, collection: c => col(c) };
  const user = { id: async () => 'u_essai', me: async () => ({ id: 'u_essai' }), isOwner: async () => true };
  const sample = async (input, o = {}) => {
    const q = input.at(-1).content, brut = input.map(t => t.content).join('\n');
    const outil = n => o.tools?.find(t => t.name === n);
    window.__dernier = { input, outils: (o.tools || []).map(t => t.name) };
    if (window.__erreur) throw { code: window.__erreur, message: 'simulé' };
    let r;
    if (/deux heures/i.test(q)) { const x = await outil('suivre_ou_suspendre').execute({ sujet: 'tout', actif: false, reprise_iso: new Date(Date.now() + 72e5).toISOString() }, {}); r = `La veille est suspendue jusqu'à ${x.reprise}.`; }
    else if (/demain matin/i.test(q)) { const x = await outil('rappeler').execute({ quand_iso: new Date(Date.now() + 5e7).toISOString(), texte: 'Relire la fiche' }, {}); r = `Je vous le rappellerai ${x.heure}.`; }
    else if (/entropie/i.test(q)) r = "L'entropie mesure le nombre de façons dont un système peut s'arranger sans changer d'aspect.";
    else if (/PSP5/.test(q)) r = brut.includes('La séance parisienne est terminée') ? "Paris est fermé : je n'ai pas de nouvelle cotation de PSP5." : 'Paris est ouvert.';
    else if (/point/i.test(q) && outil('cours_en_direct')) { const c = await outil('cours_en_direct').execute({}); r = `NVIDIA cote ${String(c.cours[0].prix).replace('.', ',')} dollars, en baisse de 4,97 %. Pas de cause identifiée pour l'instant ! Souhaitez-vous le détail ?`; }
    else if (/alerte/i.test(q)) r = brut.includes('Alerte ouverte') ? 'Cette alerte signale une baisse de NVIDIA. Le cours vient de la fiche.' : 'Aucune alerte ouverte.';
    else r = 'Réponse simulée.';
    for (let i = 10; i < r.length; i += 10) { o.onText?.({ text: r.slice(0, i), delta: '' }); await new Promise(z => setTimeout(z, 15)); }
    return { text: r, truncated: false, modelTierApplied: 'default' };
  };
  sample.limits = async () => ({ maxPromptBytes: 262144, tools: { maxCount: 32 } });
  window.claude = { use: async n => ({ db, user, sample })[n] ?? null };
  window.__essai = { docs, journal, db };
  if (new URLSearchParams(location.search).has('app')) {          // faux téléphone
    const file = [], dit = [], j = []; let fin; window.__natif = { file, dit, j };
    setInterval(() => window.natif?.lire(), 60);
    window.BalthazarNatif = {
      evenements: () => JSON.stringify(file.splice(0)), version: () => 'essai', pret: e => j.push('pret ' + e), ecouter: () => { j.push('ecouter'); file.push({ t: 'ecoute', e: 'prete' }); }, arreter: () => j.push('arreter'), annuler: () => j.push('annuler'),
      parler: x => { dit.push(x); j.push('parler'); file.push({ t: 'parole', e: 'debut' }); clearTimeout(fin); fin = setTimeout(() => file.push({ t: 'parole', e: 'fin' }), 500); }, taire: () => { j.push('taire'); clearTimeout(fin); },
      cours: id => setTimeout(() => file.push({ t: 'cours', id, r: { lu: Date.now(), cours: [{ cle: 'nvda', nom: 'NVDA', prix: 147.65, variation: -4.97, heure: '2026-11-25T13:44:57.432-0500', phase: 'séance', temps_reel: true }] } }), 60),
      alertes: () => JSON.stringify([{ id: 123, quand: Date.now() - 6e5, source: 'Claude', texte: '🔴 NVDA −5,08 % · 147,48 $ · 20 h 14' }]), etat: () => '{}', regler() { }, vue() { }, origine() { }, ouvrir() { }, essai() { }, enSalon: () => false,
      ias: () => JSON.stringify(window.__ias ||= { actif: 'page', fiche: false, historique: 0, liste: [{ id: 'page', nom: 'Claude, ma page privée', type: 'page', droits: { fiche: true } }, { id: 'partage', nom: 'Copier-coller, sans clé', type: 'partage', droits: {} }] }),
      iaEnregistrer: s => { const o = JSON.parse(s); if (/^http:\/\/(?!192|10)/.test(o.url || '')) return 'Hors de votre réseau privé, l’adresse doit commencer par https.'; o.id ||= 'ia1'; if (o.cle) j.push('cle ' + o.cle.length); o.cle = !!o.cle; const l = __ias.liste, i = l.findIndex(x => x.id === o.id); i < 0 ? l.push(o) : l[i] = o; return 'ok:' + o.id; }, iaRetirer: id => { __ias.liste = __ias.liste.filter(x => x.id !== id); }, iaChoisir: id => { __ias.actif = id; j.push('choix ' + id); }, iaModeles: () => setTimeout(() => file.push({ t: 'modeles', modeles: ['m-un', 'm-deux'] }), 80), iaArreter: () => j.push('iaArreter'),
      interroger: s => { const e = JSON.parse(s); j.push('interroger ' + e.tours.map(x => x.role[0]).join('') + ' pf:' + !!e.portefeuille); setTimeout(() => file.push({ t: 'reponse', id: e.id, texte: 'Réponse par clé.', fin: true }), 150); },
      copier: x => j.push('copier ' + x), partager: x => j.push('partager ' + x), presse: () => 'Réponse collée.', fiche: () => window.__fiche || '', ficheMettre: x => { window.__fiche = x; }, importer: () => setTimeout(() => file.push({ t: 'import', fin: true, m: '12 messages ajoutés.' }), 80), historiqueEffacer() { j.push('efface'); }, portefeuille: () => window.__pf || '', portefeuilleMettre: x => { window.__pf = x && JSON.stringify({ ...JSON.parse(x), quand: new Date().toISOString(), ref: { eurusd: 1.1, psp5: 56, cours: [{ cle: 'nvda', prix: 100, phase: 'séance' }] } }); return ''; }, robot: () => window.__ro !== false, robotMettre: v => { window.__ro = v; }, fiches() { }, reponse() { },
      demander: s => { const e = JSON.parse(s); j.push('demander ' + e.t + ' ' + (e.x || '')); if (e.t !== 'demande' || window.__muet) return; const r = 'Le cours de NVIDIA est de 149,30 dollars. Aucune cause établie.'; [20, 45, r.length].forEach((n, i) => setTimeout(() => file.push({ t: 'reponse', id: e.id, texte: r.slice(0, n), fin: n === r.length }), 120 * (i + 1))); },
    };
  }
})();
