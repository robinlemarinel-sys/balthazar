// Écran Marchés : graphiques en direct, liste suivie, recherche, seuils, portefeuille et surveillance.
// Données lues par le téléphone (Yahoo Finance) ; aucun point n'est inventé, chaque graphique dit sa source et l'âge de sa dernière donnée.
const MOIS = ['janvier', 'février', 'mars', 'avril', 'mai', 'juin', 'juillet', 'août', 'septembre', 'octobre', 'novembre', 'décembre'];
const NB = { un: 1, une: 1, deux: 2, trois: 3, quatre: 4, cinq: 5, six: 6, sept: 7, huit: 8, neuf: 9, dix: 10, douze: 12 };
export const ALIAS = { nvidia: 'NVDA', nvda: 'NVDA', anthropic: 'ANT', ant: 'ANT', 's&p 500': '^GSPC', 's&p': '^GSPC', 's et p 500': '^GSPC', 's and p 500': '^GSPC', 'sp 500': '^GSPC', sp500: '^GSPC', 'indice s&p 500': '^GSPC',
  'cac 40': '^FCHI', cac: '^FCHI', nasdaq: '^IXIC', 'nasdaq 100': '^NDX', 'dow jones': '^DJI', bitcoin: 'BTC-USD', ethereum: 'ETH-USD', 'euro dollar': 'EURUSD=X', euro: 'EURUSD=X', or: 'GC=F', pétrole: 'CL=F',
  psp5: 'PSP5.PA', 'etf s&p 500': 'PSP5.PA', 'mon etf': 'PSP5.PA', etf: 'PSP5.PA' };
export const PERIODES = [['1j', '1 j'], ['5j', '5 j'], ['1m', '1 mois'], ['6m', '6 mois'], ['1a', '1 an'], ['5a', '5 ans'], ['tout', 'Tout']];
/** Comparaison : ordre fixe (palette validée pour fond sombre), quatre séries au plus. */
const COUL = ['#3987e5', '#d95926', '#199e70', '#c98500'];
export const net = s => String(s || '').toLowerCase().replace(/'/g, '’').replace(/^(?:l’|le |la |les |du |de la |de l’|des |d’|de |mon |ma |mes )/, '').replace(/^(?:action|indice|cours|titre)s? (?:de |d’|du )?/, '').replace(/[.!?]+$/, '').trim();
const choisir = j => j <= 1.2 ? '1j' : j <= 5 ? '5j' : j <= 31 ? '1m' : j <= 183 ? '6m' : j <= 366 ? '1a' : j <= 1830 ? '5a' : 'tout';

/** « sur un an », « sur six mois », « depuis janvier », « depuis 2023 », « depuis le début ». */
export function periode(mot, txt, now = Date.now()) {
  const t = String(txt || '').toLowerCase().trim(); if (!mot || !t) return null;
  if (/début|toujours|introduction|cotation|tout/.test(t)) return { per: 'tout', depuis: 0 };
  if (/journée|séance|aujourd/.test(t)) return { per: '1j', depuis: 0 };
  if (mot === 'depuis') {
    const an = t.match(/\b(?:19|20)\d{2}\b/), mo = MOIS.findIndex(x => t.includes(x)), d = new Date(now);
    if (mo < 0 && !an) return null;
    let y = an ? +an[0] : d.getFullYear(); if (!an && mo > d.getMonth()) y--;
    const depuis = new Date(y, Math.max(0, mo), 1).getTime(); return { per: choisir((now - depuis) / 864e5), depuis };
  }
  const m = t.match(/^(?:les |la |le |l’|l')?(\d+|un|une|deux|trois|quatre|cinq|six|sept|huit|neuf|dix|douze)?\s*(?:derni[eè]re?s? )?(jours?|semaines?|mois|ans?|années?)/);
  if (!m) return null;
  const n = m[1] ? (NB[m[1]] || +m[1]) : 1, u = m[2], j = u.startsWith('jour') ? n : u.startsWith('sem') ? n * 7 : u === 'mois' ? n * 30.5 : n * 365.25;
  const per = choisir(j), exact = { '5j': 5, '1m': 30.5, '6m': 183, '1a': 365.25, '5a': 1826 }[per];
  return { per, depuis: exact && Math.abs(exact - j) / exact < .1 ? 0 : now - j * 864e5 };
}

/** Phrase reconnue comme une commande de l'écran Marchés, sinon null (la question part à l'IA). */
export function analyser(x) {
  const t = String(x || '').trim().replace(/\s+/g, ' ').replace(/[.!?]+$/, ''); let m;
  if ((m = t.match(/^(?:pr[ée]v(?:ien[st]?|enez)|avertis(?:sez)?|alerte[sz]?)[- ]moi\s+(?:si|quand|lorsque|dès que|des que)\s+(.+?)\s+(passe|descend|tombe|chute|baisse|monte|d[ée]passe|franchit|remonte|repasse|atteint|arrive)\s*(sous|en[- ]dessous d[eu]s?|au[- ]dessous d[eu]s?|au[- ]dessus d[eu]s?|au[- ]delà d[eu]s?|à|a)?\s*(?:la barre d[eu]s?\s+|de\s+|des\s+)?(\d[\d  .,]*)/i))) {
    const prix = +m[4].replace(/[\s  ]/g, '').replace(/,(?=\d{1,2}$)/, '.').replace(/,/g, ''); const bas = /descend|tombe|chute|baisse/i.test(m[2]) || /sous|dessous/i.test(m[3] || '');
    return prix > 0 ? { k: 'seuil', qui: m[1], sens: bas ? 'sous' : 'dessus', prix } : null;
  }
  if ((m = t.match(/^(?:envoie[sz]?|envoyez|mets?|mettez)[- ]moi\s+(?:cette image|ce graphique|le graphique|l’image|l'image)(?:\s+d[eu’']\s*(.+?))?\s+en notification/i))) return { k: 'notifier', qui: m[1] || null };
  if ((m = t.match(/^compare[sz]?\s+(.+?)\s+(?:et|avec|à)\s+(.+?)(?:\s+(sur|depuis)\s+(.+))?$/i))) return { k: 'comparer', quis: [...m[1].split(/\s*,\s*/), ...m[2].split(/\s*(?:,|\bet\b)\s*/)].filter(Boolean), p: periode(m[3], m[4]) };
  if ((m = t.match(/^(?:ajoute[sz]?|suive[sz]|suis|surveille[sz]?)\s+(?:à (?:ma|la) liste\s+)?(.+?)(?:\s+à (?:ma|la) liste)?$/i)) && !/^(?:un |une |le seuil|un seuil|rappel|note)/i.test(m[1])) return { k: 'ajouter', qui: m[1] };
  if ((m = t.match(/^(?:retire[sz]?|supprime[sz]?|enl[eè]ve[sz]?)\s+(.+?)(?:\s+de (?:ma|la) liste)?$/i))) return /seuil/i.test(m[1]) ? { k: 'sansSeuil', qui: m[1].replace(/^(?:le |les )?seuils? (?:de |d’|d'|du |sur )?/i, '') } : { k: 'retirer', qui: m[1] };
  if ((m = t.match(/^(?:montre[sz]?|affiche[sz]?|fais voir|faites voir)(?:[- ]moi)?\s+(?:le graphique\s+|le cours\s+|la courbe\s+)?(?:d[e’']\s*|du\s+|des\s+)?(.+?)(?:\s+(sur|depuis)\s+(.+))?$/i))) {
    const p = periode(m[2], m[3]), q = m[1];
    if (p || /graphique|cours|courbe/i.test(t) || ALIAS[net(q)] || /^[A-Z0-9.^]{2,10}$/.test(q)) return { k: 'montrer', qui: q, p };
  }
  return null;
}

export function creerMarches({ N, E, J, $, fr, pct, quand, hm, estimer, pfVisible, dernierCours, parler }) {
  const S = { liste: [], sel: ['NVDA'], per: '1j', type: 'ligne', mm: false, vol: true, comparer: false, don: {}, depuis: 0, curseur: null, choix: null, recherche: null, plein: false, ouvert: false };
  let n = 0, minuteur = 0; const attente = {};
  const appel = (nom, ...a) => new Promise(r => { const id = 'm' + (++n); attente[id] = r; N[nom](id, ...a); setTimeout(() => { if (attente[id]) { delete attente[id]; r(null); } }, 20000); });
  const lireListe = () => { S.liste = J(N.marches?.() || '[]', []); };
  const garder = () => N.marchesMettre?.(JSON.stringify(S.liste));
  const cle = s => s + '|' + S.per;
  const nomDe = s => S.liste.find(x => x.symbole === s)?.nom || S.don[cle(s)]?.nom || s;
  const unite = h => h?.type === 'INDEX' ? '' : h?.devise === 'USD' ? ' $' : h?.devise === 'EUR' ? ' €' : h?.devise ? ' ' + h.devise : '';

  // ---------------------------------------------------------------- données
  async function charger(force) {
    const t = Date.now(), manque = S.sel.filter(s => { const h = S.don[cle(s)]; return force || !h || t - (h.lu || 0) > (S.per === '1j' ? 20000 : 600000); });
    if (!manque.length) { tracer(); return; }
    peindreInfo(true);
    await Promise.all(manque.map(async s => { const r = await appel('historique', s, S.per); if (r) S.don[s + '|' + (r.periode || S.per)] = r; }));
    peindreInfo(); tracer(); peindreDetail();
  }
  async function chercher(q) { const r = await appel('chercher', q); return r || { erreur: 'Recherche indisponible.' }; }
  async function resoudre(qui) {
    const k = net(qui), l = S.liste.find(x => net(x.nom) === k || x.symbole.toLowerCase() === k || (k.length > 3 && net(x.nom).startsWith(k)));
    if (ALIAS[k]) return S.liste.find(x => x.symbole === ALIAS[k]) || { symbole: ALIAS[k], nom: qui.trim() };
    if (l) return l;
    const r = await chercher(qui.trim());
    if (r.erreur || !r.length) return { erreur: r.erreur || `Je ne trouve aucune valeur nommée « ${qui.trim()} ».` };
    S.choix = r.length > 1 ? r : null;
    return r.find(x => x.symbole.toLowerCase() === k) || r[0];
  }

  // ---------------------------------------------------------------- graphique
  function tracer() {
    const cv = $('#mToile'); if (!cv || !S.ouvert) return;
    const boite = cv.parentElement, dpr = devicePixelRatio || 1, W = boite.clientWidth, H = boite.clientHeight;
    cv.width = W * dpr; cv.height = H * dpr; const g = cv.getContext('2d'); g.setTransform(dpr, 0, 0, dpr, 0, 0); g.clearRect(0, 0, W, H);
    const st = getComputedStyle(document.documentElement), V = k => st.getPropertyValue(k).trim();
    const series = S.sel.map((s, i) => ({ s, i, h: S.don[cle(s)] })).filter(x => x.h?.t?.length > 1);
    g.font = '12px system-ui, Roboto, sans-serif'; g.textBaseline = 'middle';
    if (!series.length) { g.fillStyle = V('--cendre'); g.textAlign = 'center'; const e = S.sel.map(s => S.don[cle(s)]?.erreur).find(Boolean); g.fillText(e || 'Lecture des cours…', W / 2, H / 2); return; }
    const comp = series.length > 1;
    for (const x of series) { let a = 0; if (S.depuis) while (a < x.h.t.length - 2 && x.h.t[a] < S.depuis) a++; x.a = a; x.base = x.h.c[a]; }
    const P = { g: 6, d: 62, h: 14, b: 24 }, hv = !comp && S.vol && series[0].h.v.some(v => v > 0) ? (H - P.h - P.b) * .16 : 0, yb = H - P.b - hv;
    const val = (x, i) => comp ? x.h.c[i] / x.base * 100 : x.h.c[i];
    let lo = Infinity, hi = -Infinity;
    for (const x of series) for (let i = x.a; i < x.h.t.length; i++) { const lo1 = comp ? val(x, i) : S.type === 'bougies' ? x.h.l[i] : x.h.c[i], hi1 = comp ? val(x, i) : S.type === 'bougies' ? x.h.h[i] : x.h.c[i]; lo = Math.min(lo, lo1); hi = Math.max(hi, hi1); }
    const un = series[0], lignes = [];
    if (!comp) {
      if (S.per === '1j' && un.h.veille > 0) lignes.push({ v: un.h.veille, t: 'veille', c: V('--cendre'), d: [5, 4] });
      for (const s of J(N.seuils?.() || '[]', []).filter(s => s.symbole === un.s)) lignes.push({ v: s.prix, t: 'seuil', c: V('--or'), d: [7, 4] });
      const rv = S.liste.find(x => x.symbole === un.s)?.revient; if (rv > 0) lignes.push({ v: rv, t: 'prix de revient', c: V('--bleu'), d: [2, 3] });
      for (const l of lignes) if (l.v > lo * .8 && l.v < hi * 1.25) { lo = Math.min(lo, l.v); hi = Math.max(hi, l.v); } else l.hors = true;
    }
    const m = Math.max((hi - lo) * .07, Math.abs(hi) * .0005); lo -= m; hi += m;
    const y = v => P.h + (hi - v) / (hi - lo) * (yb - P.h);
    const t0 = Math.min(...series.map(x => x.h.t[x.a])), t1 = Math.max(...series.map(x => x.h.t.at(-1)));
    const xs = (x, i) => comp ? P.g + (x.h.t[i] - t0) / Math.max(1, t1 - t0) * (W - P.g - P.d) : P.g + (i - x.a) / Math.max(1, x.h.t.length - 1 - x.a) * (W - P.g - P.d);
    // grille discrète et graduations à droite
    g.strokeStyle = V('--filet'); g.lineWidth = 1; g.fillStyle = V('--cendre'); g.textAlign = 'left';
    for (let k = 0; k <= 4; k++) { const v = hi - (hi - lo) * k / 4, yy = y(v); g.beginPath(); g.moveTo(P.g, yy); g.lineTo(W - P.d, yy); g.stroke(); g.fillText(fr(v, Math.abs(v) >= 1000 ? 0 : 2), W - P.d + 6, yy); }
    const etiq = t => { const d = new Date(t), o = { timeZone: 'Europe/Paris' }; return S.per === '1j' ? hm(t) : S.per === '5j' ? d.toLocaleDateString('fr-FR', { ...o, weekday: 'short' }) + ' ' + hm(t) : ['5a', 'tout'].includes(S.per) ? d.toLocaleDateString('fr-FR', { ...o, month: 'short', year: 'numeric' }) : d.toLocaleDateString('fr-FR', { ...o, day: 'numeric', month: 'short' }); };
    g.textBaseline = 'alphabetic';
    for (let k = 0; k < 3; k++) { const i = un.a + Math.round((un.h.t.length - 1 - un.a) * k / 2), xx = xs(un, i); g.textAlign = k === 0 ? 'left' : k === 2 ? 'right' : 'center'; g.fillText(etiq(un.h.t[i]), Math.min(W - P.d, Math.max(P.g, xx)), H - 6); }
    g.textBaseline = 'middle';
    // volumes
    if (hv) { const vm = Math.max(...un.h.v.slice(un.a)); g.fillStyle = V('--filet'); const bw = Math.max(1, (W - P.g - P.d) / (un.h.t.length - un.a) * .7); for (let i = un.a; i < un.h.t.length; i++) { const hh = un.h.v[i] / (vm || 1) * (hv - 4); g.fillRect(xs(un, i) - bw / 2, H - P.b - hh, bw, hh); } }
    // lignes de référence
    for (const l of lignes) if (!l.hors) { g.setLineDash(l.d); g.strokeStyle = l.c; g.lineWidth = 1.5; g.beginPath(); g.moveTo(P.g, y(l.v)); g.lineTo(W - P.d, y(l.v)); g.stroke(); g.setLineDash([]); g.fillStyle = V('--cendre'); g.textAlign = 'left'; g.fillText(l.t, P.g + 4, y(l.v) - 9); }
    // séries
    if (comp) series.forEach(x => { g.strokeStyle = COUL[x.i % 4]; g.lineWidth = 2; g.lineJoin = 'round'; g.beginPath(); for (let i = x.a; i < x.h.t.length; i++) g[i === x.a ? 'moveTo' : 'lineTo'](xs(x, i), y(val(x, i))); g.stroke(); });
    else if (S.type === 'bougies') { const h = un.h, bw = Math.max(1, (W - P.g - P.d) / (h.t.length - un.a) * .6); for (let i = un.a; i < h.t.length; i++) { const c = h.c[i] >= h.o[i] ? V('--vert') : V('--rouge'), xx = xs(un, i); g.strokeStyle = g.fillStyle = c; g.lineWidth = 1; g.beginPath(); g.moveTo(xx, y(h.h[i])); g.lineTo(xx, y(h.l[i])); g.stroke(); const a = y(Math.max(h.o[i], h.c[i])), b = y(Math.min(h.o[i], h.c[i])); g.fillRect(xx - bw / 2, a, bw, Math.max(1, b - a)); } }
    else { const h = un.h, ref = S.per === '1j' && h.veille > 0 ? h.veille : h.c[un.a], c = h.c.at(-1) >= ref ? V('--vert') : V('--rouge'); g.strokeStyle = c; g.lineWidth = 2; g.lineJoin = 'round'; g.beginPath(); for (let i = un.a; i < h.t.length; i++) g[i === un.a ? 'moveTo' : 'lineTo'](xs(un, i), y(h.c[i])); g.stroke(); g.fillStyle = c; g.beginPath(); g.arc(xs(un, h.t.length - 1), y(h.c.at(-1)), 4, 0, 7); g.fill(); }
    if (!comp && S.mm) { const h = un.h, k = 20; g.strokeStyle = V('--ivoire'); g.globalAlpha = .7; g.lineWidth = 1.5; g.beginPath(); let premier = true; for (let i = Math.max(un.a, k - 1); i < h.t.length; i++) { let s = 0; for (let j = i - k + 1; j <= i; j++) s += h.c[j]; g[premier ? 'moveTo' : 'lineTo'](xs(un, i), y(s / k)); premier = false; } g.stroke(); g.globalAlpha = 1; }
    // nouvelles posées sur la courbe : pleines si confirmées, creuses si probables
    if (!comp) for (const a of marqueurs(un.s)) { if (a.quand < un.h.t[un.a] || a.quand > un.h.t.at(-1) + 36e5) continue; let i = un.a; while (i < un.h.t.length - 1 && un.h.t[i + 1] <= a.quand) i++; const xx = xs(un, i), yy = yb - 8; g.beginPath(); g.moveTo(xx, yy - 7); g.lineTo(xx - 6, yy + 4); g.lineTo(xx + 6, yy + 4); g.closePath(); g.strokeStyle = g.fillStyle = V('--or'); g.lineWidth = 1.5; a.confirme ? g.fill() : g.stroke(); }
    // étiquettes directes (comparaison)
    if (comp) series.forEach(x => { const v = val(x, x.h.t.length - 1); g.fillStyle = V('--ivoire'); g.textAlign = 'right'; g.fillText(nomDe(x.s).slice(0, 14), W - P.d - 4, y(v) - 10); });
    // curseur
    if (S.curseur !== null) {
      const xx = Math.max(P.g, Math.min(W - P.d, S.curseur)); let i = un.a, best = Infinity; for (let k = un.a; k < un.h.t.length; k++) { const d = Math.abs(xs(un, k) - xx); if (d < best) { best = d; i = k; } }
      const px = xs(un, i); g.strokeStyle = V('--cendre'); g.lineWidth = 1; g.beginPath(); g.moveTo(px, P.h); g.lineTo(px, yb); g.stroke();
      const lignesTxt = [etiq(un.h.t[i])]; series.forEach(x => { let j = x.a, b2 = Infinity; for (let k = x.a; k < x.h.t.length; k++) { const d = Math.abs(x.h.t[k] - un.h.t[i]); if (d < b2) { b2 = d; j = k; } } lignesTxt.push((comp ? nomDe(x.s).slice(0, 12) + ' ' : '') + (comp ? fr(val(x, j), 1) : fr(x.h.c[j]) + unite(x.h))); g.fillStyle = comp ? COUL[x.i % 4] : V('--ivoire'); g.beginPath(); g.arc(xs(x, j), y(val(x, j)), 4, 0, 7); g.fill(); });
      const bw = Math.max(...lignesTxt.map(t => g.measureText(t).width)) + 16, bh = lignesTxt.length * 17 + 8, bx = px + bw + 12 > W - P.d ? px - bw - 8 : px + 8;
      g.fillStyle = V('--salon'); g.strokeStyle = V('--filet'); g.fillRect(bx, P.h, bw, bh); g.strokeRect(bx, P.h, bw, bh); g.fillStyle = V('--ivoire'); g.textAlign = 'left'; lignesTxt.forEach((t, k) => g.fillText(t, bx + 8, P.h + 13 + k * 17));
    }
  }
  function marqueurs(s) {
    const re = { NVDA: /NVDA|NVIDIA/i, ANT: /\bANT\b|Anthropic/i, '^GSPC': /S&P/i, 'PSP5.PA': /PSP5|S&P/i }[s] || new RegExp(s.replace(/[.^$*+?()[\]{}|\\]/g, '\\$&'), 'i');
    return J(N.alertes(), []).filter(a => re.test(a.texte) && !/rumeur/i.test(a.texte)).map(a => ({ quand: a.quand, confirme: /confirm/i.test(a.texte) }));
  }

  // ---------------------------------------------------------------- écran
  const bouton = (t, f, actif, aria) => E('button', { type: 'button', class: actif ? 'choisi' : null, 'aria-pressed': actif === undefined ? null : String(!!actif), 'aria-label': aria || null, onclick: f }, t);
  function squelette() {
    const h = $('#marches .contenu'); h.replaceChildren(
      E('div', { id: 'mChips', class: 'puces' }), E('p', { id: 'mDit', class: 'dit', 'aria-live': 'polite' }), E('div', { id: 'mInfo', class: 'note', 'aria-live': 'polite' }), E('div', { id: 'mPer', class: 'puces' }),
      E('div', { class: 'graphe' }, E('canvas', { id: 'mToile', role: 'img', 'aria-label': 'Graphique' })), E('div', { id: 'mLegende', class: 'note' }), E('div', { id: 'mOptions', class: 'actions' }),
      E('section', { id: 'mDetail', class: 'carte' }), E('section', { id: 'mAjout', class: 'carte' }), E('section', { id: 'mPf', class: 'carte' }), E('section', { id: 'mSurv', class: 'carte' }));
    const cv = $('#mToile'), bouge = e => { const r = cv.getBoundingClientRect(); S.curseur = e.clientX - r.left; tracer(); };
    cv.addEventListener('pointerdown', bouge); cv.addEventListener('pointermove', e => { if (e.buttons || e.pointerType !== 'mouse') bouge(e); });
    cv.addEventListener('pointerup', () => setTimeout(() => { S.curseur = null; tracer(); }, 2500)); cv.addEventListener('pointerleave', () => { S.curseur = null; tracer(); });
  }
  function peindre() { peindreChips(); peindreInfo(); peindrePer(); peindreOptions(); peindreDetail(); peindreAjout(); peindrePf(); peindreSurv(); tracer(); }
  function peindreChips() {
    const temp = S.sel.filter(s => !S.liste.some(x => x.symbole === s)).map(s => ({ symbole: s, nom: nomDe(s), temp: true }));
    $('#mChips').replaceChildren(...[...S.liste, ...temp].map(x => { const i = S.sel.indexOf(x.symbole); return E('button', { type: 'button', class: 'puce' + (i >= 0 ? ' choisi' : ''), 'aria-pressed': String(i >= 0), onclick: () => choisirSym(x.symbole) }, S.comparer && i >= 0 ? E('i', { class: 'pastille', style: `background:${COUL[i % 4]}` }) : null, (x.possede ? '● ' : '') + x.nom + (x.temp ? ' (non suivie)' : '')); }));
  }
  function choisirSym(s) {
    if (S.comparer) { const i = S.sel.indexOf(s); if (i >= 0 && S.sel.length > 1) S.sel.splice(i, 1); else if (i < 0) { if (S.sel.length >= 4) S.sel.shift(); S.sel.push(s); } }
    else S.sel = [s];
    S.curseur = null; peindre(); charger();
  }
  function etatDonnee(h) {
    if (!h || h.erreur) return h?.erreur || '';
    const t = Date.now(), age = t - h.heure, seance = h.seance_debut && t >= h.seance_debut && t <= h.seance_fin;
    return (h.perime ? 'Source indisponible, données anciennes. ' : '') + (seance ? (age < 5 * 6e4 ? 'En direct' : `Différé ou peu échangé (${Math.round(age / 6e4)} min)`) : 'Marché fermé') + ` · dernière donnée ${quand(h.heure)} · ${h.place || ''} · ${h.devise || ''} · source ${h.source}`;
  }
  function peindreInfo(charge) {
    const h = S.don[cle(S.sel[0])], b = $('#mInfo'); if (!b) return;
    if (S.sel.length > 1) { b.replaceChildren(E('b', { texte: 'Comparaison en base 100' }), E('div', { texte: S.sel.map((s, i) => { const x = S.don[cle(s)]; if (!x?.c) return nomDe(s) + ' …'; let a = 0; if (S.depuis) while (a < x.t.length - 2 && x.t[a] < S.depuis) a++; return `${nomDe(s)} ${pct((x.c.at(-1) / x.c[a] - 1) * 100)}`; }).join(' · ') + (S.depuis ? ` depuis le ${new Date(S.depuis).toLocaleDateString('fr-FR', { day: 'numeric', month: 'long', year: 'numeric' })}` : ' sur la période') }), E('small', { texte: charge ? 'Lecture…' : 'Source Yahoo Finance. Chaque courbe vaut 100 au début de la période.' })); return; }
    if (!h || h.erreur) { b.replaceChildren(E('b', { texte: nomDe(S.sel[0]) }), E('div', { texte: charge ? 'Lecture…' : h?.erreur || '' })); return; }
    const ref = S.per === '1j' ? h.veille : h.c[0], v = ref > 0 ? (h.prix / ref - 1) * 100 : NaN;
    b.replaceChildren(E('b', { texte: `${h.nom} (${h.symbole})` }), E('div', { class: 'gros' }, E('span', { texte: fr(h.prix) + unite(h) + '  ' }), isNaN(v) ? null : E('span', { class: v < 0 ? 'b' : 'h', texte: pct(v) + (S.per === '1j' ? ' sur la séance' : ' sur la période') })), E('small', { texte: (charge ? 'Lecture… ' : '') + etatDonnee(h) }));
  }
  function peindrePer() { $('#mPer').replaceChildren(...PERIODES.map(([k, t]) => bouton(t, () => { S.per = k; S.depuis = 0; S.curseur = null; peindre(); charger(); }, S.per === k))); }
  function peindreOptions() {
    $('#mLegende').textContent = S.sel.length > 1 ? '' : [S.per === '1j' ? 'tirets gris : clôture de la veille' : '', 'tirets or : vos seuils', 'pointillés bleus : prix de revient', '▲ plein : nouvelle confirmée, ▲ creux : probable'].filter(Boolean).join(' · ');
    $('#mOptions').replaceChildren(bouton(S.type === 'bougies' ? 'Chandeliers' : 'Courbe', () => { S.type = S.type === 'bougies' ? 'ligne' : 'bougies'; peindreOptions(); tracer(); }, undefined, 'Changer de type de graphique'),
      bouton('Moyenne 20', () => { S.mm = !S.mm; peindreOptions(); tracer(); }, S.mm), bouton('Volumes', () => { S.vol = !S.vol; peindreOptions(); tracer(); }, S.vol),
      bouton('Comparer', () => { S.comparer = !S.comparer; if (!S.comparer) S.sel = S.sel.slice(0, 1); peindre(); charger(); }, S.comparer),
      bouton(S.plein ? 'Quitter le plein écran' : 'Plein écran', () => plein(!S.plein)),
      bouton('Envoyer en notification', () => { N.grapheNotifier?.(S.sel[0], S.per, `Graphique demandé : ${nomDe(S.sel[0])}, ${PERIODES.find(p => p[0] === S.per)[1]}.`); parler?.('Graphique envoyé en notification.', false); }));
  }
  function peindreDetail() {
    const s = S.sel[0], x = S.liste.find(y => y.symbole === s), h = $('#mDetail'); if (!h) return;
    if (S.sel.length > 1) { h.hidden = true; return; } h.hidden = false;
    const seuils = J(N.seuils?.() || '[]', []).filter(y => y.symbole === s), u = unite(S.don[cle(s)]);
    const niveau = E('input', { type: 'text', inputmode: 'decimal', placeholder: 'Cours', 'aria-label': 'Niveau du seuil' }), revient = E('input', { type: 'text', inputmode: 'decimal', placeholder: 'Prix de revient', 'aria-label': 'Prix de revient', value: x?.revient ? String(x.revient).replace('.', ',') : '' });
    const lu = el => +el.value.replace(/\s/g, '').replace(',', '.');
    h.replaceChildren(E('b', { texte: nomDe(s) }),
      x ? E('div', { class: 'actions' }, bouton(x.possede ? 'Je possède ✓' : 'Je possède', () => { x.possede = !x.possede; garder(); peindre(); }), bouton('Retirer de la liste', () => { S.liste = S.liste.filter(y => y.symbole !== s); garder(); peindre(); })) : E('div', { class: 'actions' }, bouton('Suivre', () => { ajouter({ symbole: s, nom: nomDe(s) }); peindre(); })),
      x?.possede ? E('label', { class: 'champ' }, 'Prix de revient, tracé sur le graphique', E('div', { class: 'ligneChamp' }, revient, bouton('Enregistrer', () => { x.revient = lu(revient) > 0 ? lu(revient) : undefined; garder(); tracer(); }))) : null,
      E('div', { class: 'champ' }, 'Seuils : un message, une seule fois', ...seuils.map(y => E('div', { class: 'etape' }, E('span', { texte: `${y.sens === 'sous' ? 'Sous' : 'Au-dessus de'} ${fr(y.prix)}${u}` }), bouton('Retirer', () => { N.seuilRetirer(y.id); peindreDetail(); tracer(); }))),
        E('div', { class: 'ligneChamp' }, niveau, bouton('Sous', async () => { if (lu(niveau) > 0) { const r = await appel('seuilAjouter', JSON.stringify({ symbole: s, nom: nomDe(s), sens: 'sous', prix: lu(niveau) })); parler?.(r, false); peindreDetail(); tracer(); } }), bouton('Au-dessus', async () => { if (lu(niveau) > 0) { const r = await appel('seuilAjouter', JSON.stringify({ symbole: s, nom: nomDe(s), sens: 'dessus', prix: lu(niveau) })); parler?.(r, false); peindreDetail(); tracer(); } }))));
  }
  function ajouter(v) { if (!S.liste.some(x => x.symbole === v.symbole)) { S.liste.push({ symbole: v.symbole, nom: v.nom, possede: false }); garder(); } }
  function peindreAjout() {
    const q = E('input', { type: 'search', placeholder: 'Nom ou symbole : Apple, LVMH, CAC 40, bitcoin…', 'aria-label': 'Valeur à ajouter' });
    const go = async () => { if (!q.value.trim()) return; S.recherche = { attente: true }; peindreRes(); const r = await chercher(q.value.trim()); S.recherche = r; peindreRes(); };
    q.addEventListener('keydown', e => { if (e.key === 'Enter') { e.preventDefault(); go(); } });
    $('#mAjout').replaceChildren(E('b', { texte: 'Ajouter une valeur' }), E('div', { class: 'ligneChamp' }, q, bouton('Chercher', go)), E('div', { id: 'mRes' }));
    peindreRes();
  }
  function peindreRes() {
    const h = $('#mRes'); if (!h) return; const r = S.recherche || (S.choix ? S.choix : null);
    if (!r) { h.replaceChildren(); return; }
    if (r.attente) { h.replaceChildren(E('p', { class: 'note', texte: 'Recherche…' })); return; }
    if (r.erreur || !r.length) { h.replaceChildren(E('p', { class: 'note', texte: r.erreur || 'Aucune valeur trouvée.' })); return; }
    h.replaceChildren(E('p', { class: 'note', texte: S.recherche ? 'Résultats :' : 'Autres cotations possibles :' }), ...r.map(x => E('div', { class: 'etape' }, E('span', {}, x.nom, E('small', { texte: `${x.symbole} · ${x.place} · ${x.type}` })), bouton(S.liste.some(y => y.symbole === x.symbole) ? 'Afficher' : 'Ajouter', () => { ajouter(x); S.recherche = null; S.choix = null; S.sel = [x.symbole]; peindre(); charger(); }))));
  }
  /** Portefeuille : répartition et effet du dollar sur la journée. Montants en euros seulement si vous les affichez. */
  function peindrePf() {
    const h = $('#mPf'), e = estimer(), c = dernierCours(); if (!h) return;
    if (!e) { h.replaceChildren(E('b', { texte: 'Portefeuille' }), E('p', { class: 'note', texte: 'Aucune valeur saisie. Réglages, Connexions, Portefeuille.' })); return; }
    const N2 = { nvda: 'NVDA', anthropic: 'ANT', psp5: 'PSP5' }, q = k => (c?.cours || []).find(x => x.cle === k), fx = c?.eurusd > 0 && c?.eurusd_veille > 0 ? c.eurusd_veille / c.eurusd : null;
    const psp = S.don['PSP5.PA|1j'];
    const lignes = e.lignes.map(x => {
      const part = x.valeur / e.total * 100, v = x.cle === 'psp5' ? (psp?.veille > 0 ? (psp.prix / psp.veille - 1) * 100 : null) : q(x.cle)?.variation;
      const eur = v === null || v === undefined ? null : x.cle === 'psp5' ? v : fx ? ((1 + v / 100) * fx - 1) * 100 : null;
      return E('div', { class: 'etape' }, E('span', {}, `${N2[x.cle]} · ${fr(part, 1)} % du portefeuille`, E('small', { texte: v === null || v === undefined ? 'Variation du jour indisponible.' : x.cle === 'psp5' ? `Aujourd’hui ${pct(v)} en euros (ETF coté en euros).` : `Aujourd’hui ${pct(v)} en dollars, ${eur === null ? 'en euros : change indisponible' : pct(eur) + ' en euros, effet du dollar ' + (eur - v >= 0 ? '+' : '−') + fr(Math.abs(eur - v), 2) + ' point'}.` })), pfVisible() ? E('span', { class: 'fait', texte: fr(x.valeur) + ' €' }) : null);
    });
    h.replaceChildren(E('b', { texte: 'Portefeuille' }), ...lignes, E('p', { class: 'note', texte: (pfVisible() ? `Estimation : ${fr(e.total)} €. ` : 'Montants masqués : « Afficher » sur l’accueil. ') + 'Gain ou perte : il faut le prix de revient de chaque ligne (bouton « Je possède », puis « Prix de revient »). Concentration : ' + (Math.max(...e.lignes.map(x => x.valeur)) / e.total > .6 ? 'plus de 60 % sur une seule ligne.' : 'aucune ligne au-dessus de 60 %.') }));
    if (!psp) appel('historique', 'PSP5.PA', '1j').then(r => { if (r && !r.erreur) { S.don['PSP5.PA|1j'] = r; peindrePf(); } });
  }
  function peindreSurv() {
    const s = J(N.surveillance?.() || '{}', {}), h = $('#mSurv'); if (!h) return;
    const reveil = s.reveil > Date.now() ? ` Prochaine reprise : ${quand(s.reveil)}.` : '';
    h.replaceChildren(E('b', { texte: 'Surveillance des cours' }),
      E('p', { class: 'note', texte: !s.voulu ? 'Arrêtée.' : s.actif ? `Active : une lecture par minute jusqu’à 22 h 10. Dernière lecture ${s.verif ? hm(s.verif) : '—'}, ${s.verifs || 0} aujourd’hui.` : `Hors des heures de cotation (lundi-vendredi, 9 h - 22 h 10).${reveil}` }),
      E('p', { class: 'note', texte: 'Règles : NVDA ±2 % sur la séance ou ±1 % en une heure ; ANT ±3 % / ±1,5 % ; S&P 500 ±1 % / ±0,5 % ; un nouveau message par palier d’un point. Plus vos seuils. Téléphone éteint, hors ligne ou surveillance arrêtée : aucun message de l’application ; les avis de Claude continuent d’arriver.' }),
      E('div', { class: 'actions' }, bouton(s.voulu ? 'Arrêter la surveillance' : 'Activer la surveillance', () => { N.surveillanceMettre?.(!s.voulu); setTimeout(peindreSurv, 600); })));
  }
  function plein(v) { S.plein = v; $('#marches').classList.toggle('plein', v); N.paysage?.(v); peindreOptions(); setTimeout(tracer, 350); }

  // ---------------------------------------------------------------- commandes
  async function attendreDonnees() { await charger(); return S.sel.map(s => S.don[cle(s)]); }
  async function commande(x) { const r = await executer(x); const d = $('#mDit'); if (d) d.textContent = r || ''; return r; }
  async function executer(x) {
    const c = analyser(x); if (!c) return null;
    if (!S.ouvert) ouvrir();
    if (c.k === 'ajouter' || c.k === 'montrer') {
      const v = await resoudre(c.qui); if (v.erreur) return v.erreur;
      if (c.k === 'ajouter') ajouter(v);
      S.comparer = false; S.sel = [v.symbole]; if (c.p) { S.per = c.p.per; S.depuis = c.p.depuis; } else if (c.k === 'montrer') S.depuis = 0;
      peindre(); const [h] = await attendreDonnees(); peindre();
      const autres = S.choix?.length > 1 ? ' D’autres cotations portent ce nom : elles sont à l’écran.' : '';
      if (!h || h.erreur) return `${v.nom} : ${h?.erreur || 'données indisponibles.'}`;
      let a = 0; if (S.depuis) while (a < h.t.length - 2 && h.t[a] < S.depuis) a++;
      const ref = S.per === '1j' && !S.depuis ? h.veille : h.c[a];
      return (c.k === 'ajouter' ? `${h.nom} ajouté à votre liste (${h.place}, ${h.devise}). ` : '') + `${h.nom} : ${fr(h.prix)}${unite(h)}` + (ref > 0 ? `, ${pct((h.prix / ref - 1) * 100)} ${S.per === '1j' && !S.depuis ? 'sur la séance' : S.depuis ? 'depuis le ' + new Date(S.depuis).toLocaleDateString('fr-FR', { day: 'numeric', month: 'long', year: 'numeric' }) : 'sur la période'}` : '') + '.' + autres;
    }
    if (c.k === 'retirer' || c.k === 'sansSeuil') {
      const k = net(c.qui), v = S.liste.find(y => y.symbole === ALIAS[k] || net(y.nom) === k || y.symbole.toLowerCase() === k || (k.length > 3 && net(y.nom).startsWith(k)));
      if (c.k === 'sansSeuil') { const sym = v?.symbole || ALIAS[k]; const l = J(N.seuils?.() || '[]', []).filter(y => y.symbole === sym); l.forEach(y => N.seuilRetirer(y.id)); peindre(); return l.length ? `${l.length} seuil${l.length > 1 ? 's' : ''} retiré${l.length > 1 ? 's' : ''}.` : 'Aucun seuil à retirer.'; }
      if (!v) return `« ${c.qui} » n’est pas dans votre liste.`;
      S.liste = S.liste.filter(y => y !== v); garder(); if (S.sel.includes(v.symbole) && S.liste.length) S.sel = [S.liste[0].symbole]; peindre(); charger();
      return `${v.nom} retiré de votre liste.`;
    }
    if (c.k === 'comparer') {
      const vs = []; for (const q of c.quis.slice(0, 4)) { const v = await resoudre(q); if (v.erreur) return v.erreur; vs.push(v); }
      S.choix = null; S.comparer = true; S.sel = vs.map(v => v.symbole); S.per = c.p?.per || '1a'; S.depuis = c.p?.depuis || 0; peindre();
      const hs = await attendreDonnees(); peindre();
      const morceaux = hs.map((h, i) => { if (!h?.c) return `${vs[i].nom} indisponible`; let a = 0; if (S.depuis) while (a < h.t.length - 2 && h.t[a] < S.depuis) a++; return `${h.nom} ${pct((h.c.at(-1) / h.c[a] - 1) * 100)}`; });
      return `${S.depuis ? 'Depuis le ' + new Date(S.depuis).toLocaleDateString('fr-FR', { day: 'numeric', month: 'long', year: 'numeric' }) : 'Sur ' + PERIODES.find(p => p[0] === S.per)[1]} : ${morceaux.join(', ')}. Base 100 à l’écran.`;
    }
    if (c.k === 'seuil') {
      const v = await resoudre(c.qui); if (v.erreur) return v.erreur;
      const r = await appel('seuilAjouter', JSON.stringify({ symbole: v.symbole, nom: v.nom, sens: c.sens, prix: c.prix })); S.comparer = false; S.sel = [v.symbole]; S.per = '1j'; S.depuis = 0; peindre(); charger(); return r || 'Le téléphone n’a pas répondu.';
    }
    if (c.k === 'notifier') {
      const v = c.qui ? await resoudre(c.qui) : { symbole: S.sel[0], nom: nomDe(S.sel[0]) }; if (v.erreur) return v.erreur;
      N.grapheNotifier?.(v.symbole, S.per, `Graphique demandé : ${v.nom}, ${PERIODES.find(p => p[0] === S.per)[1]}.`); return 'Graphique envoyé en notification.';
    }
    return null;
  }

  function ouvrir(sym) {
    lireListe(); S.ouvert = true; $('#marches').hidden = false;
    if (sym) { S.comparer = false; S.sel = [sym]; S.per = '1j'; S.depuis = 0; }
    if (!$('#mToile')) squelette(); peindre(); charger();
    clearInterval(minuteur); minuteur = setInterval(() => { if (S.ouvert && !document.hidden && S.per === '1j') { charger(); peindreSurv(); } }, 30000);
  }
  function fermer() { S.ouvert = false; clearInterval(minuteur); if (S.plein) plein(false); $('#marches').hidden = true; }
  addEventListener('resize', () => { if (S.ouvert) tracer(); });
  return {
    ouvrir, fermer, commande, ouvert: () => S.ouvert, reconnait: x => !!analyser(x), resoudre,
    historique: (s, per) => appel('historique', s, per), actus: (s, nom) => appel('actus', s, nom),
    recevoir(e) { if (e.t === 'seuil') { attente[e.id]?.(e.m); delete attente[e.id]; return; } const f = attente[e.id]; if (f) { delete attente[e.id]; f(e.r ?? (e.erreur ? { erreur: e.erreur } : null)); } },
  };
}
