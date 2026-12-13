# VOIPDFK Phone

Application Android de téléphonie SIP pour les radioamateurs du réseau [VOIPDFK](https://voipdfk.com).
*Android SIP phone app for amateur radio operators on the VOIPDFK network.*

- Connexion SIP (extension et mot de passe fournis par l'administrateur du réseau VOIPDFK)
- Clavier, appels entrants et sortants, attente, transfert, DTMF, haut-parleur, Bluetooth
- Annuaire VOIPDFK, favoris, alias personnels
- Tableau de contacts (BLF, jusqu'à 10) et conférences
- Historique local, fonctionnement en arrière-plan, Android Auto (Telecom)
- Français / English, téléphones, tablettes et petits écrans

L'application ne sert qu'aux membres disposant d'une extension sur le serveur VOIPDFK.

## Compilation

Prérequis : Android Studio (JDK intégré), SDK Android 37.

```bash
JAVA_HOME="/c/Program Files/Android/Android Studio/jbr" ./gradlew assembleDebug testDebugUnitTest
```

Le moteur d'appels [PJSIP](https://www.pjsip.org) n'est pas inclus dans ce dépôt (binaires volumineux).
Il se génère avec `tools/build-pjsua2.sh` (WSL Ubuntu, NDK, SWIG) : voir [docs/PJSIP.md](docs/PJSIP.md).
Sans lui, l'application compile mais n'émet aucun appel réel.

Autres documents : [docs/MISE_A_JOUR.md](docs/MISE_A_JOUR.md) (mises à jour par le site),
[docs/PUBLICATION_PLAY.md](docs/PUBLICATION_PLAY.md) (Google Play), [docs/API_ANNUAIRE.md](docs/API_ANNUAIRE.md).

## Confidentialité

https://voipdfk.com/confidentialite-android.php

## Licence

GNU General Public License, version 2 ou (à votre choix) toute version ultérieure (GPL-2.0-or-later) — voir [LICENSE](LICENSE). L'application intègre PJSIP, distribué sous GPLv2 ou ultérieure.
