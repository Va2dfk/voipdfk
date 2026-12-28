# Publication Google Play

## Version Play
- Type de build `play` (`./gradlew bundlePlay`) : identique à `release`, mais **sans auto-mise à jour**.
  La règle Google Play interdit à une app de se mettre à jour hors du Play Store :
  `UPDATE_URL` est vide et `src/play/AndroidManifest.xml` retire `REQUEST_INSTALL_PACKAGES`.
- La version distribuée sur prov.va2dfk.com est l'APK **release** signé avec la clé VOIPDFK (avec auto-mise à jour) : voir `docs/MISE_A_JOUR.md`.
- Fichier à téléverser : `app/build/outputs/bundle/play/app-play.aab`.
- Une app installée depuis prov.va2dfk.com (clé VOIPDFK) ne peut pas être mise à jour par la version Play,
  signée par Google avec sa propre clé d'application : il faut la désinstaller avant d'installer la version Play
  (sauf si, à la création de l'app dans la Play Console, la clé VOIPDFK est fournie comme clé d'application).
- `versionCode` doit augmenter à chaque envoi sur Play **et** sur le site (même numérotation).

## Clé d'importation (une seule fois)
La clé et ses mots de passe restent **hors du projet**. Créer la clé (les mots de passe sont demandés au clavier) :

```powershell
& "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -v -keystore "$env:USERPROFILE\.android\voipdfk-upload.jks" -alias upload -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=VOIPDFK, C=CA"
```

Puis ajouter dans `%USERPROFILE%\.gradle\gradle.properties` (fichier personnel, hors projet) :

```properties
voipdfk.upload.storeFile=C:/Users/<utilisateur>/.android/voipdfk-upload.jks
voipdfk.upload.storePassword=<mot de passe>
voipdfk.upload.keyAlias=upload
voipdfk.upload.keyPassword=<mot de passe>
```

La clé réellement créée (assistant Android Studio, 2026-11-16) est le fichier `D:\cles`. Sauvegarder ce fichier et ses mots de passe en lieu sûr. Avec la signature d'application Google Play
(par défaut), une clé d'importation perdue peut être remplacée via le support Google, mais cela prend du temps.

Vérifier la signature : `jarsigner -verify app/build/outputs/bundle/play/app-play.aab`.

## Déclarations Play Console attendues
- Service de premier plan `specialUse` et `microphone` (maintien de l'enregistrement SIP, appel en cours).
- Service de premier plan `phoneCall` (depuis la 0.3.9 : appel en cours déclaré à Android Telecom, Android Auto).
- Android Auto (catégorie CALLING, en bêta chez Google) : test fermé ou interne seulement.
- `USE_FULL_SCREEN_INTENT` (appels entrants : usage permis pour une app d'appels).
- `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (réception des appels VoIP en veille).
- Politique de confidentialité : https://voipdfk.com/confidentialite-android.php
- **Licence PJSIP (GPLv2)** : voir `docs/PJSIP.md`, décision à prendre avant toute distribution publique.

> Messages vocaux (quand ils seront publiés) : Sécurité des données → **Audio → Enregistrements vocaux ou sonores**, collectés, partagés avec le destinataire, chiffrés en transit, conservés 3 mois sur le serveur VOIPDFK. Le texte de la page de confidentialité doit le dire aussi.

## Notes de version (« Quoi de neuf », 500 caractères max par langue)

### 0.3.16

Code 27 = Alpha (avec Android Auto) ; code 26 = public, sans Android Auto (branche `release/0.3.16-play`). Mêmes notes pour les deux ; elles reprennent le correctif de la 0.3.15, au cas où la 24 n'aurait pas été publiée.

`<fr-CA>`
Nouveau : le Wizz ! Dans une conversation, un bouton fait trembler et vibrer le téléphone de votre contact, comme dans le bon vieux temps (un Wizz par 10 secondes).
Si l'application n'est pas à l'écran, le Wizz arrive en notification avec son propre son.
Correctif : après une coupure de réseau, la messagerie se reconnecte toute seule.
`</fr-CA>`

`<en-US>`
New: nudges! In a conversation, a button shakes and vibrates your contact's phone, just like the good old days (one nudge every 10 seconds).
If the app is not on screen, the nudge arrives as a notification with its own sound.
Fix: after a network drop, messaging reconnects on its own.
`</en-US>`

### 0.3.15

Code 25 = Alpha (avec Android Auto) ; code 24 = public, sans Android Auto (branche `release/0.3.15-play`). Mêmes notes pour les deux.

`<fr-CA>`
Correctif : après une coupure de réseau, la messagerie pouvait rester « indisponible » jusqu'à une déconnexion manuelle. Elle se reconnecte maintenant toute seule.
`</fr-CA>`

`<en-US>`
Fix: after a network drop, messaging could stay "unavailable" until you signed out and back in. It now reconnects on its own.
`</en-US>`

### 0.3.14

Code 23 = Alpha (avec Android Auto) ; code 22 = public, sans Android Auto (branche `release/0.3.14-play`). La 0.3.13 publique (20) est restée en brouillon : les notes publiques reprennent donc ses nouveautés.

Alpha (23) :

`<fr-CA>`
Correctif : la messagerie se reconnecte dès que vous ouvrez l'application, au lieu de rester « indisponible » plusieurs minutes.
La messagerie utilise maintenant le DNS du téléphone, pour mieux fonctionner sur les réseaux Wi-Fi restrictifs.
Journal de diagnostic plus clair : l'état de la messagerie et la cause d'une panne sont affichés en haut.
`</fr-CA>`

`<en-US>`
Fix: messaging reconnects as soon as you open the app, instead of staying "unavailable" for several minutes.
Messaging now uses the phone's DNS, to work better on restrictive Wi-Fi networks.
Clearer diagnostic log: the messaging status and the cause of a problem are shown at the top.
`</en-US>`

Public (22) :

`<fr-CA>`
Nouveau : messages texte et vocaux (2 min) entre membres VOIPDFK, avec accusés « Livré » et « Lu » et émojis.
Sonnerie au choix pour chaque contact.
Pendant un appel, le nom du contact de l'annuaire s'affiche au lieu du seul numéro.
Correctif : raccrocher un appel ne ferme plus l'application.
Journal de diagnostic plus clair.
Licence : GPLv2 ou ultérieure, code source sur GitHub.
`</fr-CA>`

`<en-US>`
New: text and voice messages (2 min) between VOIPDFK members, with "Delivered" and "Read" receipts and emojis.
Custom ringtone for each contact.
During a call, the contact's directory name is shown instead of the number alone.
Fix: hanging up no longer closes the app.
Clearer diagnostic log.
License: GPLv2 or later, source code on GitHub.
`</en-US>`

### 0.3.13

`<fr-CA>`
Nouveau : messages texte et vocaux (2 min) entre membres VOIPDFK, avec accusés « Livré » et « Lu » et émojis.
Android Auto : clavier pour composer, couleurs, messages lus à voix haute et réponse dictée.
Sonnerie au choix pour chaque contact.
Pendant un appel, le nom du contact de l'annuaire s'affiche au lieu du seul numéro.
Correctif : raccrocher un appel ne ferme plus l'application.
Licence : GPLv2 ou ultérieure, code source sur GitHub.
`</fr-CA>`

`<en-US>`
New: text and voice messages (2 min) between VOIPDFK members, with "Delivered" and "Read" receipts and emojis.
Android Auto: keypad to dial, colors, messages read aloud and voice reply.
Custom ringtone for each contact.
During a call, the contact's directory name is shown instead of the number alone.
Fix: hanging up no longer closes the app.
License: GPLv2 or later, source code on GitHub.
`</en-US>`
