# VoipDFK Phone — conventions et décisions

App Android SIP pour les radioamateurs du réseau VOIPDFK. Package `com.voipdfk.phone`.

## Build
- JDK : celui d'Android Studio. En ligne de commande :
  `JAVA_HOME="/c/Program Files/Android/Android Studio/jbr" ./gradlew assembleDebug testDebugUnitTest`
- AGP 9.4.1 (Kotlin intégré, seul le plugin `kotlin.compose` est appliqué), Gradle 9.6, compile/target SDK 37, min SDK 24.
- Google Play : `./gradlew bundlePlay` (type de build `play` = release sans auto-mise à jour) ; clé d'importation hors projet, voir `docs/PUBLICATION_PLAY.md`.
- Versions dans `gradle/libs.versions.toml`. Ne pas ajouter de dépendance pour quelques lignes.

## Paramètres serveur
- Centralisés dans `app/build.gradle.kts` (`buildConfigField`), surchargeables par propriétés Gradle :
  `voipdfk.sipDomain`, `voipdfk.sipPort`, `voipdfk.sipTransport`, `voipdfk.directoryJsonUrl`, `voipdfk.directoryCsvUrl`.
- `SIP_DOMAIN` = `pbx.voipdfk.com`, port UDP 4560 (confirmé par l'administrateur le 2026-11-15). Pas d'enregistrement DNS SRV : toujours indiquer le port. TLS : non confirmé. Ne jamais inventer d'hôte, d'IP, de mot de passe.
- L'utilisateur peut surcharger domaine/port dans Paramètres → Paramètres SIP avancés.

## Architecture (MVVM, injection manuelle)
- `VoipDfkApp.kt` : `AppContainer` = graphe d'objets unique.
- `sip/` : `SipEngine` (interface), `UnavailableSipEngine` (défaut, aucun faux appel), `DemoSipEngine` (SIMULATION, debug seulement), `SessionManager`.
- `security/CredentialStore` : AES-256-GCM, clé Android Keystore non exportable ; fichier `voipdfk_secure` exclu des sauvegardes.
- `data/PreferencesRepository` : DataStore (préférences non sensibles, BLF, favoris, alias, cache annuaire, historique).
- `contacts/` : annuaire (JSON proposé → repli CSV existant). Contrat : `docs/API_ANNUAIRE.md`.
- `blf/` : plafond 10, `BlfSubscriptionManager` fait le diff abonnements actifs/souhaités.
- `viewmodel/`, `navigation/`, `ui/` : Compose, thème sombre VOIPDFK unique.
- `telecom/` : `TelecomBridge` reflète l'appel du moteur dans Android Telecom (self-managed, Android 8+) pour Android Auto/montres/casques ; le moteur reste la source de vérité. Route audio : `TelecomBridge.routeAudio` (Core-Telecom `requestEndpointChange`), puis sur Android 12+ secours `setCommunicationDevice` si l'appareil réellement actif (`audio.communicationDevice`) n'est pas le bon après 1 s : l'app possède le mode audio, donc Android ignore la demande de Telecom (vérifié sur S20+, Android 13, 2026-11-17). Sans appel déclaré : `setCommunicationDevice` (12+) ou AudioManager.
- Dossier `di/` du plan initial : non créé tant qu'il serait vide.

## Règles
- Distribution : **Google Play seulement** depuis la 0.3.7 (décision du 2026-11-16, test fermé Alpha). L'APK de prov.va2dfk.com reste figé en 0.3.6 ; ne plus le mettre à jour sauf demande. S'il fallait le refaire : variante `release` signée avec la clé VOIPDFK (fichier `D:\cles`, hors projet), jamais `app-debug.apk` (`docs/MISE_A_JOUR.md`).
- Jamais de mot de passe dans les logs, le code, Git ou un fichier non chiffré. `toString()` des objets d'identifiants masque le mot de passe.
- Le mode démo doit toujours afficher le bandeau « SIMULATION ». Aucune fausse implémentation SIP présentée comme réelle.
- Ne jamais toucher au serveur FreePBX/Asterisk ni au pare-feu.
- App bilingue : tout texte affiché va dans `res/values/strings.xml` (français, défaut) **et** `res/values-en/strings.xml` (mêmes clés). Aucun texte UI en dur dans le code.
- Choix de langue : `settings/AppLanguage` (Android 13+ : API système par app ; 7–12 : `attachBaseContext` de l'activité et du service).
- Licence : GPLv2 ou ultérieure (GPL-2.0-or-later, `LICENSE` ; GPL imposée par PJSIP, décision du 2026-11-16 ; « ou ultérieure » depuis le 2026-12-13, compatible Apache-2.0 de Smack via GPLv3). Le code de chaque version distribuée doit être publié sur GitHub. Détails : `docs/PJSIP.md`.
- Avancement : `PROGRESS.md`.
