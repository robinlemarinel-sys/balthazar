# Balthazar

Assistant personnel pour Android, en français : un majordome en 3D qui suit NVIDIA, Anthropic et le S&P 500, lit les cours, prévient des mouvements, répond à la voix avec l'IA de votre choix (votre propre compte, votre propre clé, ou une IA locale).

Cette page contient la **version partageable** : elle ne contient les données de personne. Chacun y branche sa propre IA ; aucun compte Balthazar, aucun serveur commun.

## Installer

1. Sur le téléphone Android, ouvrez la page **Releases** de ce dépôt et téléchargez `Balthazar-x.y-partage.apk`.
2. Ouvrez le fichier ; Android demande d'autoriser l'installation depuis votre navigateur ou votre gestionnaire de fichiers.
3. Au premier lancement, choisissez l'IA qui répond dans les réglages (⚙, Connexions).

Android 10 ou plus récent. L'application est signée toujours avec la même clé : une nouvelle version s'installe par-dessus la précédente sans effacer vos données. Une fois par jour, l'application regarde si une version plus récente est publiée ici ; elle n'installe jamais rien seule.

## Ce qu'elle fait

- Cours en direct, graphiques (1 jour à « tout »), comparaison en base 100, liste de valeurs à suivre, seuils (« Prévenez-moi si NVIDIA passe sous 140 »).
- Surveillance pendant les heures de cotation, notifications avec graphique, brief du matin, bilan du samedi, agenda des annonces (Fed, inflation, emploi).
- « Pourquoi ça bouge ? » : cours et titres récents remis à votre IA, avec sources et niveau de fiabilité.
- Voix française embarquée, sans réseau ; reconnaissance vocale du téléphone.
- Widget avec le buste, tuile des réglages rapides, rappels et minuteurs, partage de textes, liens, photos et PDF.
- Mémoire consultable, sauvegarde chiffrée par phrase secrète (AES-256-GCM, PBKDF2), « Tout effacer ».

Aucun conseil d'achat ou de vente, aucun ordre de bourse.

## Vie privée

Clés, fiche, portefeuille, historique et rappels restent sur le téléphone (clés et fiche chiffrées par le magasin de clés Android). L'IA que vous choisissez reçoit vos questions selon ses propres règles. Les cours et les titres viennent de sources publiques (Yahoo Finance, CNBC, Nasdaq, Google Actualités, Réserve fédérale).

## Construire depuis le code

Il faut le SDK Android (build-tools 34 ou plus, plateforme 34 à 36), un JDK 17, `curl`, `zip`, `python3` et `npm`.

```
ANDROID_HOME=/chemin/vers/le/sdk bash construire.sh
```

Le script télécharge les dépendances aux versions exactes (three.js 0.170.0, sherpa-onnx 1.13.8, voix vits-piper-fr_FR-upmc-medium) et produit `sortie/balthazar-partage-non-signe.apk`, à signer avec votre propre clé (`apksigner`, ou `outils/Signer.java`). `outils/essai.sh` lance l'essai sur un téléphone simulé.

Sans le fichier `assets/page.txt` (non publié), l'application n'a pas de page Claude préconfigurée : c'est la version partageable.

## Licences

Le code de Balthazar est publié sous **GNU GPL version 3** (fichier `LICENSE`), parce que l'application embarque espeak-ng, lui-même sous GPL 3.

Composants tiers, voir `TIERS.md` : espeak-ng (GPL 3), sherpa-onnx (Apache 2.0), voix UPMC Pierre (CC BY-SA 4.0), three.js (MIT), Kotlin standard library (Apache 2.0).
