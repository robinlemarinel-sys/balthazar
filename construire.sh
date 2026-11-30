#!/usr/bin/env bash
# Construit l'APK non signé. Outils : SDK Android du poste de construction, sans Gradle.
set -euo pipefail
cd "$(dirname "$0")"
BT=$(ls -d "$ANDROID_HOME"/build-tools/3[4-9]* | sort -V | tail -1)
PF=$(ls -d "$ANDROID_HOME"/platforms/android-3[4-6] | sort -V | tail -1)
echo "outils $(basename "$BT"), plateforme $(basename "$PF"), $(javac -version 2>&1)"
VARIANTE=$(cat variante.txt 2>/dev/null || echo complete); echo "variante $VARIANTE"
if [ "$VARIANTE" = sans_reprise ]; then python3 - <<'PY'
import re, os
t = open('AndroidManifest.xml', encoding='utf-8').read()
t2 = re.sub(r'\s*<service android:name="\.Ecoute".*?</service>', '', t, flags=re.S); t2 = re.sub(r'\s*<package android:name="[^"]*" />', '', t2)
assert t2 != t and 'LISTENER' not in t2
open('AndroidManifest.xml', 'w', encoding='utf-8').write(t2); os.remove('src/fr/balthazar/compagnon/Ecoute.java')
PY
fi
rm -rf tmp sortie && mkdir -p tmp/gen tmp/classes tmp/dex sortie
# Agenda des annonces : calendrier officiel relevé par GitHub (branche donnees), figé dans cette version.
if [ -n "${GH_TOKEN:-}" ] && curl -sSf -H "Authorization: Bearer $GH_TOKEN" -H "Accept: application/vnd.github.raw" "https://api.github.com/repos/${GITHUB_REPOSITORY}/contents/releve.json?ref=donnees" -o tmp/releve.json; then
  python3 -c "import json; l=json.load(open('tmp/releve.json')).get('echeances',{}).get('liste',[]); json.dump([{k:e.get(k) for k in ('id','quand','titre','nature','source','url','points')} for e in l], open('assets/agenda.json','w'), ensure_ascii=False); print('agenda :', len(l), 'annonces')"
else echo "agenda : relevé indisponible, version précédente gardée"; [ -f assets/agenda.json ] || echo "[]" > assets/agenda.json; fi
# three.js, version exacte, embarqué : l'accueil ne dépend d'aucun réseau
( cd tmp && npm pack three@0.170.0 --silent >/dev/null && tar xzf three-0.170.0.tgz )
mkdir -p assets/lib/addons/loaders assets/lib/addons/utils
cp tmp/package/build/three.module.min.js assets/lib/
cp tmp/package/examples/jsm/loaders/GLTFLoader.js assets/lib/addons/loaders/
cp tmp/package/examples/jsm/utils/BufferGeometryUtils.js assets/lib/addons/utils/
# voix embarquée : moteur sherpa-onnx et voix française UPMC Pierre
SO=1.13.8; KT=1.9.24; V=vits-piper-fr_FR-upmc-medium; mkdir -p tmp/aar assets/voix
curl -sSfL -o tmp/so.aar "https://github.com/k2-fsa/sherpa-onnx/releases/download/v$SO/sherpa-onnx-$SO.aar"; unzip -q tmp/so.aar -d tmp/aar
curl -sSfL -o tmp/kt.jar "https://repo1.maven.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/$KT/kotlin-stdlib-$KT.jar"
curl -sSfL "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/$V.tar.bz2" | tar xj -C tmp
cp tmp/$V/*.onnx assets/voix/modele.onnx; cp tmp/$V/tokens.txt assets/voix/; rm -rf assets/voix/espeak-ng-data; mkdir -p assets/voix/espeak-ng-data/lang
# en_dict : sans lui, espeak épelle lettre par lettre les mots anglais (trading, cloud, Google).
for f in phontab phonindex phondata intonations fr_dict en_dict; do cp tmp/$V/espeak-ng-data/$f assets/voix/espeak-ng-data/; done; cp -r tmp/$V/espeak-ng-data/lang/roa assets/voix/espeak-ng-data/lang/
sha256sum tmp/so.aar tmp/kt.jar assets/voix/modele.onnx | cut -c1-24,65-; ls tmp/aar/jni; javap -cp tmp/aar/classes.jar com.k2fsa.sherpa.onnx.OfflineTts | grep -E "OfflineTts\(|generate\(|numSpeakers|sampleRate" | head
ABIS="arm64-v8a ${ABI_PLUS:-}"; CP="$PF/android.jar:tmp/aar/classes.jar:tmp/kt.jar"
"$BT/aapt2" compile --dir res -o tmp/res.zip
"$BT/aapt2" link -o tmp/base.apk -I "$PF/android.jar" --manifest AndroidManifest.xml --java tmp/gen -A assets -0 onnx tmp/res.zip
javac -encoding UTF-8 -source 11 -target 11 -Xlint:-options -nowarn -classpath "$CP" -d tmp/classes $(find src tmp/gen -name '*.java')
"$BT/d8" --release --min-api 29 --lib "$PF/android.jar" --output tmp/dex $(find tmp/classes -name '*.class') tmp/aar/classes.jar tmp/kt.jar 2>&1 | grep -v "^Warning\|^Info" || true; ls tmp/dex
cp tmp/base.apk tmp/assemble.apk && ( cd tmp/dex && zip -q ../assemble.apk classes*.dex )
for A in $ABIS; do mkdir -p tmp/lib/$A; cp tmp/aar/jni/$A/*.so tmp/lib/$A/; done; ( cd tmp && zip -q -r assemble.apk lib )
"$BT/zipalign" -f -p 4 tmp/assemble.apk sortie/balthazar-non-signe.apk
cp tmp/assemble.apk tmp/partage.apk && zip -q -d tmp/partage.apk assets/page.txt && "$BT/zipalign" -f -p 4 tmp/partage.apk sortie/balthazar-partage-non-signe.apk
"$BT/aapt2" dump badging sortie/balthazar-non-signe.apk | head -3
ls -la sortie
