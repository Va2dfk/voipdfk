# Mises à jour de l'application

> **2026-11-16 : distribution par Google Play seulement.** L'APK du site est figé en 0.3.6 ; cette procédure ne sert plus que si on relance la distribution par le site.

À chaque ouverture, l'app lit `version.json` (URL : `BuildConfig.UPDATE_URL`,
par défaut `https://prov.va2dfk.com/version.json`, modifiable par
`-Pvoipdfk.updateUrl=...`). Si `versionCode` est plus grand que celui de l'app installée,
une fenêtre « Mise à jour disponible » propose « Mettre à jour » : l'app télécharge l'APK elle-même
(barre de progression), vérifie son SHA-256 s'il est fourni, puis ouvre la confirmation Android
« Mettre à jour cette application ? ». La première fois seulement, Android demande d'autoriser
VoipDFK Phone à installer des applications (réglage ouvert automatiquement).
Fichier absent, réseau coupé ou JSON invalide : rien ne s'affiche.

## Format de version.json

```json
{
  "versionCode": 2,
  "versionName": "0.1.1",
  "apkUrl": "https://prov.va2dfk.com/VoipDFK-Phone.apk",
  "sha256": "empreinte SHA-256 de l'APK en hexadécimal (optionnel mais recommandé)",
  "notes": "Texte court affiché à l'utilisateur (français).",
  "notes_en": "Short text shown to the user (English, optional)."
}
```

- `versionCode` : entier, doit **augmenter** à chaque publication (voir `app/build.gradle.kts`).
- `apkUrl` : HTTPS obligatoire (sinon la mise à jour est ignorée).
- `notes_en` : affiché si l'app est en anglais (sinon `notes`).
- `sha256` : si présent, un APK dont l'empreinte diffère est rejeté (fichier corrompu ou remplacé).
- Le serveur doit servir les `.apk` avec `Content-Type: application/vnd.android.package-archive`.

## Publier une nouvelle version

1. Dans `app/build.gradle.kts`, augmenter `versionCode` (+1) et `versionName`.
2. Compiler la version **release signée avec la clé VOIPDFK** (fichier `D:\cles`, hors projet) :
   Android Studio → Build → Generate Signed App Bundle or APK → **APK** → clé existante → variante **release**
   (sortie : `app/release/app-release.apk`). Depuis la 0.3.6, ne plus publier l'APK de débogage.
   Copier l'APK dans `release/VoipDFK-Phone.apk` et mettre son SHA-256 dans `version.json`.
3. Envoyer sur le site **d'abord** l'APK, **ensuite** `version.json` mis à jour
   (sinon les utilisateurs seraient avertis avant que le fichier soit disponible).

## Limites

- Android exige que chaque mise à jour soit **signée avec la même clé** que la version installée.
  Toujours signer avec la clé VOIPDFK : un APK signé avec une autre clé (par exemple `app-debug.apk`)
  obligerait tous les membres à désinstaller puis réinstaller l'application.
- Android impose toujours une confirmation « Mettre à jour » : pas d'installation silencieuse.
