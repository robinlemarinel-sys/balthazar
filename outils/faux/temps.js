// Heures de Paris et de New York, séances de Bourse. Aucun service externe.
const FMT = new Map();
export function local(ms, tz) {
  let f = FMT.get(tz);
  if (!f) FMT.set(tz, f = new Intl.DateTimeFormat('en-US', { timeZone: tz, hourCycle: 'h23', year: 'numeric', month: 'numeric', day: 'numeric', hour: 'numeric', minute: 'numeric', second: 'numeric' }));
  const o = {};
  for (const p of f.formatToParts(ms)) if (p.type !== 'literal') o[p.type] = +p.value;
  return { a: o.year, m: o.month, j: o.day, h: o.hour % 24, mi: o.minute, s: o.second, js: new Date(Date.UTC(o.year, o.month - 1, o.day)).getUTCDay() };
}
/** Heure locale -> époque (ms), changement d'heure compris. */
export function instant(a, m, j, h, mi, tz) {
  const vise = Date.UTC(a, m - 1, j, h, mi);
  let t = vise;
  for (let i = 0; i < 3; i++) { const l = local(t, tz); t += vise - Date.UTC(l.a, l.m - 1, l.j, l.h, l.mi); }
  return t;
}
export const PARIS = 'Europe/Paris', NY = 'America/New_York';
const jour = (a, m, j) => new Date(Date.UTC(a, m - 1, j));
const cle = d => (d.getUTCMonth() + 1) * 100 + d.getUTCDate();
export function paques(a) {
  const g = a % 19, c = Math.floor(a / 100), h = (c - Math.floor(c / 4) - Math.floor((8 * c + 13) / 25) + 19 * g + 15) % 30;
  const i = h - Math.floor(h / 28) * (1 - Math.floor(29 / (h + 1)) * Math.floor((21 - g) / 11));
  const jj = (a + Math.floor(a / 4) + i + 2 - c + Math.floor(c / 4)) % 7, l = i - jj;
  const m = 3 + Math.floor((l + 40) / 44);
  return jour(a, m, l + 28 - 31 * Math.floor(m / 4));
}
const decale = (d, n) => new Date(d.getTime() + n * 864e5);
const nieme = (a, m, js, n) => { const d = jour(a, m, 1); return decale(d, (js - d.getUTCDay() + 7) % 7 + 7 * (n - 1)); };
const dernier = (a, m, js) => { const d = jour(a, m + 1, 0); return decale(d, -((d.getUTCDay() - js + 7) % 7)); };
const CACHE = new Map();
function feries(place, a) {
  const k = place + a;
  if (CACHE.has(k)) return CACHE.get(k);
  const P = paques(a), demi = new Map();
  let plein;
  if (place === 'paris') {
    plein = new Set([101, cle(decale(P, -2)), cle(decale(P, 1)), 501, 1225, 1226]);
    demi.set(1224, [14, 5]); demi.set(1231, [14, 5]);
  } else {
    const obs = d => d.getUTCDay() === 6 ? decale(d, -1) : d.getUTCDay() === 0 ? decale(d, 1) : d;
    const an = jour(a, 1, 1), tg = nieme(a, 11, 4, 4);
    plein = new Set([...(an.getUTCDay() === 6 ? [] : [cle(obs(an))]), cle(nieme(a, 1, 1, 3)), cle(nieme(a, 2, 1, 3)), cle(decale(P, -2)), cle(dernier(a, 5, 1)), cle(obs(jour(a, 6, 19))), cle(obs(jour(a, 7, 4))), cle(nieme(a, 9, 1, 1)), cle(tg), cle(obs(jour(a, 12, 25)))]);
    demi.set(cle(decale(tg, 1)), [13, 0]); demi.set(1224, [13, 0]); demi.set(703, [13, 0]);
  }
  const r = { plein, demi };
  CACHE.set(k, r);
  return r;
}
const HOR = { paris: { tz: PARIS, o: [9, 0], f: [17, 35] }, ny: { tz: NY, o: [9, 30], f: [16, 0] } };
function jourDeBourse(place, a, m, j) {
  const js = jour(a, m, j).getUTCDay(), c = m * 100 + j, F = feries(place, a);
  if (js === 0 || js === 6 || F.plein.has(c)) return null;
  const H = HOR[place];
  return { o: instant(a, m, j, ...H.o, H.tz), f: instant(a, m, j, ...(F.demi.get(c) || H.f), H.tz) };
}
/** { ouvert, ferme, prochaine, derniere } en époque (ms). Horaires du marché au comptant, jours fériés compris. */
export function seance(place, ms) {
  const H = HOR[place], l = local(ms, H.tz), base = jour(l.a, l.m, l.j);
  const le = n => { const d = decale(base, n); return jourDeBourse(place, d.getUTCFullYear(), d.getUTCMonth() + 1, d.getUTCDate()); };
  const auj = le(0);
  const ouvert = !!auj && ms >= auj.o && ms < auj.f;
  let prochaine = null, derniere = null;
  for (let n = 0; n < 12 && prochaine === null; n++) { const s = le(n); if (s && s.o > ms) prochaine = s.o; }
  for (let n = 0; n < 12 && derniere === null; n++) { const s = le(-n); if (s && s.f <= ms) derniere = s.f; }
  return { ouvert, ferme: ouvert ? auj.f : null, prochaine, derniere };
}
const JOURS = ['dimanche', 'lundi', 'mardi', 'mercredi', 'jeudi', 'vendredi', 'samedi'];
const MOIS = ['janvier', 'février', 'mars', 'avril', 'mai', 'juin', 'juillet', 'août', 'septembre', 'octobre', 'novembre', 'décembre'];
const deux = n => String(n).padStart(2, '0');
export const heure = ms => { const l = local(ms, PARIS); return `${l.h} h ${deux(l.mi)}`; };
/** « aujourd'hui à 22 h 20 », « lundi 23 novembre à 14 h 55 », heure de Paris. */
export function quand(ms, ref) {
  const l = local(ms, PARIS), r = local(ref, PARIS);
  const d = Math.round((Date.UTC(l.a, l.m - 1, l.j) - Date.UTC(r.a, r.m - 1, r.j)) / 864e5);
  const q = d === 0 ? "aujourd'hui" : d === -1 ? 'hier' : d === 1 ? 'demain' : `${JOURS[l.js]} ${l.j === 1 ? '1er' : l.j} ${MOIS[l.m - 1]}${l.a !== r.a ? ' ' + l.a : ''}`;
  return `${q} à ${heure(ms)}`;
}
/** Phrases exactes sur Paris et New York, sans inventer de cours. */
export function etatMarches(ms) {
  const p = seance('paris', ms), n = seance('ny', ms);
  return {
    paris: p, ny: n,
    phraseParis: p.ouvert ? `La séance parisienne est ouverte jusqu'à ${heure(p.ferme)}.` : `La séance parisienne est terminée. Prochaine ouverture ${quand(p.prochaine, ms)}.`,
    phraseNY: n.ouvert ? `New York est ouvert jusqu'à ${heure(n.ferme)}, heure de Paris.` : `New York est fermé. Prochaine ouverture ${quand(n.prochaine, ms)}, heure de Paris.`,
  };
}
