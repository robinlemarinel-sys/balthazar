# Composants tiers inclus dans l'application

| Composant | Version | Licence | Source |
|---|---|---|---|
| espeak-ng (données `assets/voix/espeak-ng-data` et code compilé dans la bibliothèque de sherpa-onnx) | celle de sherpa-onnx 1.13.8 | GNU GPL 3 | version exacte compilée par sherpa-onnx 1.13.8 : https://github.com/csukuangfj/espeak-ng/archive/ed530aa113046142eb5115cf2fc9157854d0ffe1.zip (copie jointe à chaque version publiée ici, `espeak-ng-source.zip`) ; projet d'origine : https://github.com/espeak-ng/espeak-ng |
| sherpa-onnx (synthèse vocale hors ligne, bibliothèques Android) | 1.13.8 | Apache 2.0 | https://github.com/k2-fsa/sherpa-onnx/tree/v1.13.8 |
| Voix française « UPMC Pierre » (vits-piper-fr_FR-upmc-medium) | modèle publié par sherpa-onnx | CC BY-SA 4.0 | https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models |
| ONNX Runtime (inclus dans les bibliothèques de sherpa-onnx) | celle de sherpa-onnx 1.13.8 | MIT | https://github.com/microsoft/onnxruntime |
| three.js et ses modules GLTFLoader, BufferGeometryUtils | 0.170.0 | MIT | https://github.com/mrdoob/three.js/tree/r170 |
| Kotlin standard library | 1.9.24 | Apache 2.0 | https://github.com/JetBrains/kotlin |

`construire.sh` télécharge exactement ces versions. Le code source correspondant d'espeak-ng est joint à chaque version publiée (`espeak-ng-source.zip`), pour qu'il reste disponible au même endroit que l'application.

Données publiques lues par l'application : Yahoo Finance, CNBC, Nasdaq, Google Actualités, Réserve fédérale des États-Unis. Leurs conditions d'usage s'appliquent.
