// Scène du buste : modèle articulé, éclairage, gestes. Tout échec ici laisse le portrait fixe en place.
import * as THREE from 'three';
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';

const LACET_REPOS = .5;

function toileCanvas(w, h, dessin) {
  const c = document.createElement('canvas'); c.width = w; c.height = h;
  dessin(c.getContext('2d'), w, h);
  return c;
}
function motifEtoffe() {           // rinceaux discrets, ton sur ton
  const c = toileCanvas(256, 256, (g, w) => {
    g.fillStyle = '#101017'; g.fillRect(0, 0, w, w);
    let a = 7;
    const alea = () => { a = (a * 16807) % 2147483647; return a / 2147483647; };
    g.lineCap = 'round';
    for (let n = 0; n < 46; n++) {
      let x = alea() * w, y = alea() * w, t = alea() * 6.28;
      g.strokeStyle = alea() > .5 ? 'rgba(70,72,92,.55)' : 'rgba(44,46,60,.7)';
      g.lineWidth = .8 + alea() * .9;
      for (const [dx, dy] of [[0, 0], [w, 0], [-w, 0], [0, w], [0, -w]]) {
        let px = x + dx, py = y + dy, tt = t;
        g.beginPath(); g.moveTo(px, py);
        for (let k = 0; k < 9; k++) { tt += Math.sin(n + k * .8) * .55; px += Math.cos(tt) * 6; py += Math.sin(tt) * 6; g.lineTo(px, py); }
        g.stroke();
        g.beginPath(); g.ellipse(px, py, 3.2, 1.4, tt, 0, 6.3); g.stroke();
      }
    }
  });
  const t = new THREE.CanvasTexture(c);
  t.wrapS = t.wrapT = THREE.RepeatWrapping; t.repeat.set(4, 4); t.colorSpace = THREE.SRGBColorSpace; t.anisotropy = 4;
  return t;
}
function halo(couleur) {
  return new THREE.CanvasTexture(toileCanvas(128, 128, (g, w) => {
    const r = g.createRadialGradient(64, 64, 0, 64, 64, 64);
    r.addColorStop(0, couleur + ',.9)'); r.addColorStop(.25, couleur + ',.35)'); r.addColorStop(1, couleur + ',0)');
    g.fillStyle = r; g.fillRect(0, 0, w, w);
  }));
}
function haloAnneau() {
  return new THREE.CanvasTexture(toileCanvas(256, 256, (g) => {
    const r = g.createRadialGradient(128, 128, 30, 128, 128, 126);
    r.addColorStop(0, 'rgba(255,150,40,0)'); r.addColorStop(.36, 'rgba(255,165,60,.10)'); r.addColorStop(.47, 'rgba(255,190,100,.85)'); r.addColorStop(.58, 'rgba(255,160,50,.22)'); r.addColorStop(1, 'rgba(255,140,30,0)');
    g.fillStyle = r; g.fillRect(0, 0, 256, 256);
  }));
}

export async function creerScene(hote, { reduit = false, surToucher = () => {} } = {}) {
  const reponse = await fetch('modele.json');
  if (!reponse.ok) throw new Error('modèle indisponible');
  const { b64 } = await reponse.json();
  const brut = atob(b64), octets = new Uint8Array(brut.length);
  for (let i = 0; i < brut.length; i++) octets[i] = brut.charCodeAt(i);
  const gltf = await new GLTFLoader().parseAsync(octets.buffer, '');

  const rendu = new THREE.WebGLRenderer({ antialias: true, alpha: true, powerPreference: 'low-power' });
  rendu.setPixelRatio(Math.min(devicePixelRatio || 1, 2));
  rendu.toneMapping = THREE.ACESFilmicToneMapping;
  rendu.toneMappingExposure = 1.12;
  rendu.setClearColor(0, 0);
  hote.append(rendu.domElement);
  rendu.domElement.setAttribute('aria-hidden', 'true');

  const monde = new THREE.Scene();
  const camera = new THREE.PerspectiveCamera(26, 1, .1, 60);

  // environnement réfléchi : cercle d'or, panneau bleu, panneau chaud, clé douce
  const env = new THREE.Scene();
  env.background = new THREE.Color(.010, .013, .026);
  const pan = (coul, f, w, h, p, v) => {
    const m = new THREE.Mesh(new THREE.PlaneGeometry(w, h), new THREE.MeshBasicMaterial({ color: new THREE.Color(coul).multiplyScalar(f), side: THREE.DoubleSide }));
    m.position.set(...p); m.lookAt(...(v || [0, 0, 0])); env.add(m);
  };
  pan('#fff1df', 3.4, 2.6, 3.4, [3.4, 4.2, 5]);
  pan('#3d7bff', 9, 2.2, 7, [-6.5, 1, -2.2]);
  pan('#ff9a3d', 7, 2, 6, [6.5, .4, -2.6]);
  pan('#9fc0ff', 1.6, 5, 2, [0, 7, 0]);
  const cercle = new THREE.Mesh(new THREE.TorusGeometry(4.2, .10, 8, 80), new THREE.MeshBasicMaterial({ color: new THREE.Color('#ffb350').multiplyScalar(12) }));
  cercle.position.set(0, .4, 6.4); env.add(cercle);
  const pmrem = new THREE.PMREMGenerator(rendu);
  monde.environment = pmrem.fromScene(env, .02).texture;
  pmrem.dispose();

  const lampe = (c, i, x, y, z) => { const l = new THREE.DirectionalLight(c, i); l.position.set(x, y, z); monde.add(l); return l; };
  lampe('#fff0dd', 1.25, 1.8, 3.2, 5);
  lampe('#4d86ff', 2.6, -5, 2.4, -2.6);
  lampe('#ff9a3d', 2.2, 5, 1.6, -2.8);

  const pivot = new THREE.Group();
  monde.add(pivot);
  pivot.add(gltf.scene);
  const motif = motifEtoffe();
  let oeil = null, anneau = null;
  gltf.scene.traverse(o => {
    if (!o.isMesh) return;
    o.frustumCulled = false;
    const m = o.material;
    if (m.name === 'Etoffe' || m.name === 'Gilet') { m.map = motif; m.color.set('#ffffff'); m.roughness = .72; m.envMapIntensity = .9; m.bumpMap = motif; m.bumpScale = .6; }
    if (m.name === 'Revers') { m.map = motif; m.color.set('#e6e6f2'); m.roughness = .4; }
    if (m.name === 'Noeud') { m.roughness = .34; }
    if (m.name === 'Visiere') { m.envMapIntensity = .22; m.clearcoatRoughness = .12; }
    if (m.name === 'Oeil') { oeil = m; m.toneMapped = false; m.color.set('#000000'); m.emissive.set('#63b1ff'); m.emissiveIntensity = 1; }
    if (m.name === 'Anneau') { anneau = m; m.toneMapped = false; m.color.set('#000000'); m.emissive.set('#ffbe6a'); m.emissiveIntensity = 1; }
    if (m.name === 'Or') { m.envMapIntensity = 1.35; }
    m.needsUpdate = true;
  });
  const os = n => gltf.scene.getObjectByName(n);
  const tex = halo('rgba(70,150,255');
  const halos = ['oeilG', 'oeilD'].map(n => {
    const s = new THREE.Sprite(new THREE.SpriteMaterial({ map: tex, blending: THREE.AdditiveBlending, depthWrite: false, depthTest: false, transparent: true, opacity: .9 }));
    s.scale.set(.48, .30, 1); s.renderOrder = 5;
    const b = os(n); if (b) { s.position.set(0, .03, 0); b.add(s); }
    return s;
  });
  const texA = haloAnneau(), tete = os('tete');
  if (tete) for (const k of [1, -1]) {
    const p = new THREE.Mesh(new THREE.PlaneGeometry(.72, .72), new THREE.MeshBasicMaterial({ map: texA, blending: THREE.AdditiveBlending, transparent: true, depthWrite: false, side: THREE.FrontSide }));
    p.rotation.y = k * Math.PI / 2; p.position.set(k * .57, .66, .03); tete.add(p);
  }

  const mix = new THREE.AnimationMixer(gltf.scene);
  const act = Object.fromEntries(gltf.animations.map(a => [a.name, mixer(a)]));
  function mixer(a) { const x = mix.clipAction(a); if (!['Repos', 'MainSurCoeur'].includes(a.name)) { x.setLoop(THREE.LoopOnce); x.clampWhenFinished = true; } return x; }
  let fixe = reduit, courant = null, tenu = false, eclat = 1, eclatVise = 1, parle = false, souffle = 0;
  function poser() {                    // pose immobile : mouvements réduits
    mix.stopAllAction();
    const a = act.MainSurCoeur; a.reset().play(); mix.setTime(.04); courant = a;
  }
  function jouer(nom, options = {}) {
    if (!act[nom] || fixe) { eveiller(); return; }
    const a = act[nom];
    if (a === courant && nom !== 'Repos' && a.isRunning()) return;
    a.reset(); a.enabled = true; a.setEffectiveWeight(1); a.setEffectiveTimeScale(1); a.play();
    if (courant && courant !== a) courant.crossFadeTo(a, options.fondu ?? .35, false);
    courant = a; tenu = !!options.tenir;
    eveiller();
  }
  mix.addEventListener('finished', e => { if (e.action === courant && !tenu) jouer('Repos', { fondu: .55 }); });
  if (fixe) poser(); else { courant = act.Repos; courant.play(); }

  const vA = new THREE.Vector3(), vB = new THREE.Vector3(), vC = new THREE.Vector3(), qA = new THREE.Quaternion();
  let lacet = LACET_REPOS, vise = LACET_REPOS, tang = 0, tangV = 0, decal = 0, elan = 0, dernierContact = 0;
  function cadrer() {
    const w = hote.clientWidth || 1, h = hote.clientHeight || 1;
    rendu.setSize(w, h, false);
    camera.aspect = w / h;
    const t = Math.tan(THREE.MathUtils.degToRad(camera.fov / 2));
    const d = Math.max(3.55 / (2 * t), 2.95 / (2 * t * camera.aspect));
    camera.position.set(0, 2.42, d + .3);
    camera.lookAt(0, 2.13, 0);
    camera.updateProjectionMatrix();
    eveiller();
  }
  new ResizeObserver(cadrer).observe(hote);

  // glisser = pivoter, toucher = converser
  let p0 = null;
  hote.addEventListener('pointerdown', e => { p0 = { x: e.clientX, y: e.clientY, t: performance.now(), l: vise, a: tangV, b: false }; hote.setPointerCapture?.(e.pointerId); });
  hote.addEventListener('pointermove', e => {
    if (!p0) return;
    const dx = e.clientX - p0.x, dy = e.clientY - p0.y;
    if (Math.hypot(dx, dy) > 7) p0.b = true;
    if (p0.b) { elan = (p0.l + dx * .011) - vise; vise = p0.l + dx * .011; tangV = Math.max(-.22, Math.min(.22, p0.a + dy * .003)); dernierContact = performance.now(); eveiller(); }
  });
  const fin = e => { if (!p0) return; const c = !p0.b && performance.now() - p0.t < 450 && e.type === 'pointerup'; p0 = null; if (c) surToucher(); };
  hote.addEventListener('pointerup', fin);
  hote.addEventListener('pointercancel', fin);
  hote.addEventListener('keydown', e => {
    if (e.key === 'ArrowLeft' || e.key === 'ArrowRight') { tourner(e.key === 'ArrowLeft' ? -1 : 1); e.preventDefault(); }
    else if (e.key === 'ArrowUp' || e.key === 'ArrowDown') { tangV = Math.max(-.22, Math.min(.22, tangV + (e.key === 'ArrowUp' ? -.08 : .08))); dernierContact = performance.now(); eveiller(); e.preventDefault(); }
    else if (e.key === 'Enter' || e.key === ' ') { surToucher(); e.preventDefault(); }
    else if (e.key === 'Home') { vise = LACET_REPOS; tangV = 0; eveiller(); e.preventDefault(); }
  });
  function tourner(s) { vise += s * .42; dernierContact = performance.now(); eveiller(); }

  let actif = true, visible = true, masque = false, boucle = 0, avant = 0, reste = 0;
  function tourneT() { return actif && visible && !masque; }
  function eveiller() { if (!boucle && tourneT()) { avant = performance.now(); boucle = requestAnimationFrame(image); } else reste = Math.max(reste, 4); }
  function image(t) {
    boucle = 0;
    if (!tourneT()) return;
    const dt = Math.min(.08, (t - avant) / 1000);
    const bouge = p0 || Math.abs(vise - lacet) > .002 || Math.abs(tangV - tang) > .002 || parle || souffle > .02 || (courant !== act.Repos && courant !== act.MainSurCoeur);
    if (!bouge && !fixe && t - avant < 31) { boucle = requestAnimationFrame(image); return; }   // 30 images/s au repos
    avant = t;
    if (!p0) {
      vise += elan; elan *= .9; if (Math.abs(elan) < .0005) elan = 0;
      if (dernierContact && performance.now() - dernierContact > 9000) { const tour = Math.round((vise - LACET_REPOS) / (2 * Math.PI)) * 2 * Math.PI; vise += (LACET_REPOS + tour - vise) * .04; tangV *= .95; }
    }
    lacet += (vise - lacet) * Math.min(1, dt * 12); tang += (tangV - tang) * Math.min(1, dt * 10);
    pivot.rotation.set(tang, lacet + decal, 0);
    if (!fixe) mix.update(dt);
    // parole : l'éclat des yeux suit le débit, la tête accompagne à peine
    souffle += ((parle ? 1 : 0) - souffle) * Math.min(1, dt * 8);
    const debit = souffle > .01 ? souffle * (.5 + .5 * Math.sin(t * .019)) * (.6 + .4 * Math.sin(t * .0071 + 1)) : 0;
    if (tete && souffle > .01 && !fixe) { tete.rotation.x += .022 * debit; tete.rotation.y += .012 * souffle * Math.sin(t * .0023); }
    eclat += (eclatVise + .55 * debit - eclat) * Math.min(1, dt * (souffle > .01 ? 14 : 5));
    if (oeil) oeil.emissiveIntensity = .85 + .25 * eclat;
    if (anneau) anneau.emissiveIntensity = .75 + .25 * eclat;
    halos.forEach((h, i) => {                 // le halo s'éteint quand l'œil se détourne de la caméra
      h.getWorldPosition(vA); h.parent.getWorldQuaternion(qA); vB.set(i ? -.28 : .28, 1, 0).normalize().applyQuaternion(qA);
      const f = Math.max(0, vB.dot(vC.copy(camera.position).sub(vA).normalize()));
      h.material.opacity = Math.min(1, 1.15 * eclat * f); h.visible = f > .08;
    });
    rendu.render(monde, camera);
    if (fixe && !bouge && reste-- <= 0) { reste = 0; return; }       // immobile : on n'anime plus
    boucle = requestAnimationFrame(image);
  }
  document.addEventListener('visibilitychange', () => { actif = !document.hidden; eveiller(); });
  new IntersectionObserver(e => { visible = e[0].isIntersecting; eveiller(); }).observe(hote);
  rendu.domElement.addEventListener('webglcontextlost', e => { e.preventDefault(); hote.dispatchEvent(new CustomEvent('scene-perdue', { bubbles: true })); });
  cadrer();
  rendu.render(monde, camera);
  reste = 4; eveiller();

  return {
    animations: Object.keys(act),
    tourner,
    masquer(v) { masque = v; if (!v) { cadrer(); reste = 6; eveiller(); } },
    reduire(v) { fixe = v; mix.stopAllAction(); if (v) poser(); else { courant = act.Repos; courant.reset().setEffectiveWeight(1).play(); } reste = 6; eveiller(); },
    saluer() { jouer('Salut'); },
    ecouter() { eclatVise = 1.1; jouer('Ecoute', { tenir: true }); },
    chercher() { eclatVise = 1.25; jouer('Recherche'); },
    alerter() { eclatVise = 1.7; setTimeout(() => { eclatVise = 1; eveiller(); }, 1800); jouer('Alerte'); },
    montrer() { jouer('Graphe', { tenir: true }); setTimeout(() => { if (courant === act.Graphe) jouer('Repos', { fondu: .8 }); }, 4500); },
    acquiescer() { eclatVise = 1; jouer('Acquiesce'); },
    reverence() { jouer('Reverence'); }, ajuster() { jouer('NoeudPapillon'); }, presenter() { eclatVise = 1.1; jouer('Presente'); }, montre() { jouer('Montre'); }, excuser() { eclatVise = .8; jouer('Excuse'); setTimeout(() => { eclatVise = 1; eveiller(); }, 2600); }, reflechir() { eclatVise = 1.2; jouer('Reflexion', { tenir: true }); },
    parole(v) { parle = !!v; eveiller(); },
    repos() { eclatVise = 1; if (courant !== act.Repos) jouer('Repos', { fondu: .5 }); },
    etat() { return { animation: Object.keys(act).find(k => act[k] === courant), anime: !!boucle, lacet, visible, actif, masque, fixe }; },
  };
}
