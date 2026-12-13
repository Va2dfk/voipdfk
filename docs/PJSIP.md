# Intégration PJSIP / PJSUA2 — procédure (Phase 2)

**État (2026-11-15) : PJSIP 2.17 compilé et intégré.** Build reproductible :
`bash tools/build-pjsua2.sh` dans WSL Ubuntu (en root ou avec sudo). Le résultat (`pjsua2/src/main/java`,
`jniLibs`) n'est pas versionné ; Gradle active le module `:pjsua2` et `app/src/pjsip/java/.../PjsipEngine.kt`
seulement s'il est présent. Sans lui, l'app utilise `UnavailableSipEngine` (aucun faux appel).
Le message `UnsatisfiedLinkError: libopenh264.so` au démarrage est attendu (vidéo désactivée) et sans effet.

## Prérequis à installer (absents de cette machine au 2026-11-15)

- Android NDK (SDK Manager → SDK Tools → NDK (Side by side)), et CMake
- SWIG ≥ 4.x (`swig` dans le PATH)
- Un environnement Unix pour `configure-android` : WSL2 Ubuntu recommandé sous Windows
- Optionnel : OpenSSL Android (TLS), Opus (codec)

## Compilation (référence : https://docs.pjsip.org/en/latest/get-started/android/build_instructions.html)

Dans WSL :

```bash
git clone https://github.com/pjsip/pjproject.git && cd pjproject
git checkout <dernière version stable 2.x>
cat > pjlib/include/pj/config_site.h <<'EOF'
#define PJ_CONFIG_ANDROID 1
#include <pj/config_site_sample.h>
#define PJMEDIA_HAS_VIDEO 0
EOF
export ANDROID_NDK_ROOT=/chemin/vers/ndk
TARGET_ABI=arm64-v8a APP_PLATFORM=android-24 ./configure-android --use-ndk-cflags
make dep && make clean && make
cd pjsip-apps/src/swig && make
```

Répéter pour `armeabi-v7a` et `x86_64` (émulateur). Récupérer :
- `pjsip-apps/src/swig/java/android/pjsua2/src/main/java/org/pjsip/pjsua2/*.java`
- `pjsip-apps/src/swig/java/android/pjsua2/src/main/jniLibs/<abi>/libpjsua2.so` (+ `libc++_shared.so`)

## Intégration dans ce projet

1. Créer un module Gradle `:pjsua2` (bibliothèque Android) contenant les sources Java et `jniLibs`.
2. `include(":pjsua2")` dans `settings.gradle.kts`, `implementation(project(":pjsua2"))` dans `app`.
3. Écrire `sip/PjsipEngine.kt` implémentant `SipEngine` :
   - `Endpoint.libCreate/libInit` (EpConfig, `uaConfig.userAgent`), transport UDP sur le port
     local éphémère ; serveur `sip:<domaine>:4560`.
   - `Account` : `AccountConfig.idUri = "sip:<ext>@<domaine>"`, `regConfig.registrarUri`,
     `sipConfig.authCreds` (AuthCredInfo "digest", "*", ext, 0, mot de passe).
     `onRegState` → `RegistrationState` (401/403 → AuthFailed, 408/503/timeout → ServerUnreachable).
   - `Call` : `onCallState`, `onCallMediaState` (connecter `AudioMedia` à la capture/lecture),
     `dialDtmf`, `setHold` / `reinvite(unhold)`, `xfer` (REFER).
   - BLF : `Buddy` par extension (max 10, géré par `BlfSubscriptionManager`).
     Asterisk 22 accepte `Event: presence` (PIDF, `application/pidf+xml`) et `Event: dialog`
     (`application/dialog-info+xml`) sur les hints d'extension. Vérifier que les hints
     `exten => 10XX,hint,PJSIP/10XX` existent (FreePBX les génère par défaut) — **ne pas modifier le serveur**.
     Mapper : dialog `confirmed`→BUSY, `early`→RINGING, `terminated`→IDLE ; PIDF `closed`→OFFLINE.
   - Thread : tous les appels PJSUA2 depuis un thread enregistré (`libRegisterThread`) ;
     un `HandlerThread` dédié est recommandé.
4. Dans `AppContainer`, remplacer `UnavailableSipEngine()` par `PjsipEngine(...)`.

## Licence

PJSIP est sous **GPLv2 ou ultérieure** (ou licence commerciale Teluu) : les en-têtes des sources
2.17 disent « either version 2 of the License, or (at your option) any later version » (vérifié le
2026-12-13). Distribuer un APK lié à PJSIP impose de publier le code source complet de l'application
sous une licence compatible GPL, ou d'acheter une licence commerciale. **Décision (2026-11-16, version
0.3.5)** : code source de l'application publié sous GPL (fichier `LICENSE`, dépôt public
https://github.com/Va2dfk/voipdfk). **Décision (2026-12-13)** : « GPLv2 ou ultérieure »
(GPL-2.0-or-later), comme pour la future app Windows. Raison : Smack (messages XMPP, depuis la
0.3.13) est sous Apache-2.0, incompatible avec « GPLv2 seulement » mais compatible avec la GPLv3 ;
l'ensemble se distribue donc sous GPLv3. Chaque version distribuée (Google Play) doit avoir son code
source correspondant publié dans ce dépôt.

## Sécurité du transport

Le serveur est annoncé en **UDP 4560** : la signalisation (dont l'extension) et l'audio RTP
circulent **en clair**. Le mot de passe n'est pas transmis en clair (digest MD5), mais le digest
reste attaquable hors ligne si le mot de passe est faible. Activer TLS + SRTP dès que le serveur
les propose (`SIP_TRANSPORT=TLS`, `AccountConfig.mediaConfig.srtpUse`).
