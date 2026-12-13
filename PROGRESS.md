# Avancement — VoipDFK Phone

_Dernière mise à jour : 2026-12-13_

## Ce qui fonctionne réellement
- **Build** : `assembleDebug` OK (AGP 9.4.1, Gradle 9.6, SDK 37, min 24). APK : `app/build/outputs/apk/debug/app-debug.apk`.
- **Tests unitaires** : 5/5 (`CoreLogicTest`) — parseur CSV VOIPDFK, JSON, plafond 10 contacts, diff des abonnements, types d'historique.
- **Annuaire** : téléchargé depuis l'export CSV existant `services.voipdfk.com/export.php?format=csv` (vérifié sur émulateur : 56 entrées), cache hors ligne, recherche, favoris, alias locaux, actualisation auto (> 24 h) et manuelle.
- **Tableau de contacts (BLF)** : sélection de 10 contacts maximum dans l'Annuaire, conservée après redémarrage, affichée en grille ; sections de numéros rapides modifiables (ajout/modification/suppression, enregistrées sur l'appareil) : Conférences (302245, 3022, 1911), Nodes AllStar (572870), Radio (1981). Publié en 0.3.7. En 0.3.8, le crayon est dans l'en-tête de section, à côté du + (mode modification). Vérifié sur émulateur en mode démo.
- **Android Auto (v0.3.9, branche `feature/android-auto`)** : pont Core-Telecom 1.1.0 (remplace le ConnectionService maison), notification d'appel CallStyle + service `phoneCall`, écran d'auto Car App Library 1.7.0 (catégorie CALLING : contacts BLF, conférences, AllStar, radio). **Vérifié le 2026-11-17 sur Galaxy S20+ (Android 13) + DHU** : liste VoipDFK dans l'auto, appel au 1981 lancé depuis l'auto, écran d'appel Android Auto (numéro, durée, attente, micro, raccrocher), micro coupé dans l'auto puis réactivé sur le téléphone, raccrocher depuis l’auto ; **2026-11-18** : appel entrant (9090 → 1000) affiché dans l’auto avec bouton Répondre fonctionnel ; haut-parleur sur le téléphone (secours `setCommunicationDevice`, Android ignore la route Telecom quand l'app possède le mode audio). **Non vérifié** : vraie voiture (Bluetooth), réponse téléphone verrouillé, démarrage de l'app par l'auto, Android 8–11 et 14+. Google : catégorie CALLING en bêta → test fermé/interne seulement. Play Console : déclarer le service de premier plan `phoneCall`.
- **Sonnerie des appels entrants (v0.3.10)** : `service/IncomingRinger` joue la sonnerie par défaut du téléphone en boucle et vibre tant que l'appel sonne (une app « self-managed » doit sonner elle-même ; avant, seul un son de notification bref). Rien en silencieux ou Ne pas déranger (y compris mode Priorité), vibration seule en mode vibreur ; canal `incoming_calls_v2` muet. **Vérifié le 2026-11-20 sur S20+** : sonnerie, arrêt à la réponse, arrêt quand l'appelant raccroche. Non vérifié : modes vibreur/silencieux, Android 8–11.
- **Champ du numéro éditable (v0.3.11)** : l'écran Téléphone accepte la saisie au clavier du téléphone et le collage (appui long) ; `dialable()` garde chiffres, `*`, `#`, `+`, 20 caractères max. Vérifié sur émulateur le 2026-11-20. Non vérifié : collage sur le S20+.
- **Journal de diagnostic (prochaine version)** : Paramètres → Journal de diagnostic (`diag/DiagnosticLog`, `ui/screens/DiagnosticsScreen`). Affiche les 10 dernières fermetures de l'app avec la raison Android (11+ : plantage, mémoire, système/batterie, Quitter, mise à jour…), le dernier plantage (trace enregistrée dans `filesDir/last_crash.txt` par un gestionnaire d'exceptions) et les 500 dernières lignes du journal système de l'app (`logcat -d`, l'app ne voit que les siennes). Rien n'est envoyé ; bouton Copier ; `maskSecrets()` masque Authorization/password/secret (testé). Vérifié sur émulateur (Android 16) le 2026-11-30. Non vérifié : capture d'un vrai plantage, S20+.
- **Messagerie vocale (prochaine version)** : bouton sur l'écran Téléphone qui compose `*97` (FreePBX, NIP demandé par le serveur) ; badge du nombre de nouveaux messages et notification (canal `voicemail_v1`) d'après le MWI non sollicité d'Asterisk (`SipEngine.voicemail`, `parseMwi()` testé, `PjsipEngine.onMwiInfo`). **Vérifié le 2026-12-01 sur émulateur (9090)** : message laissé → badge 1 et notification ; message écouté → badge et notification retirés. Non vérifié : S20+.
- **Sonnerie par contact (0.3.13)** : note de musique sur chaque carte de l'onglet Contacts → sélecteur de sonneries d'Android ; choix par extension dans DataStore (`ringtones`), joué par `IncomingRinger` (repli sur la sonnerie du téléphone si illisible). **Vérifié le 2026-12-09 sur émulateur (9090)** : Sapphire choisie pour 1000, appel de 1000 → l'app joue Sapphire. Non vérifié : S20+. Choix de sonnerie vérifié par VA2DFK le 2026-12-13 (APK de test 0.3.13).
- **Haut-parleur (v0.3.8)** : route audio par `requestCallEndpointChange` (Android 14+) et `setCommunicationDevice` (Android 12+) en plus de Telecom ; le haut-parleur ne s'activait pas sur certains téléphones. Compilé ; non vérifié sur un vrai téléphone.
- **Identifiants** : chiffrés AES-GCM avec une clé Android Keystore, exclus des sauvegardes, effaçables (clé comprise).
- **Connexion automatique** au lancement : vérifiée sur émulateur (après réinstallation, l'extension est retrouvée).
- **Historique** : entrant/sortant/manqué, date, durée, rappel ; persistant (200 entrées max).
- **UI** : connexion, clavier, appel entrant, appel en cours, annuaire, contacts, historique, paramètres (section avancée repliée). Thème VOIPDFK sombre, français.

- **Mise à jour intégrée (v0.2.1)** : vérification de `https://prov.va2dfk.com/version.json`, téléchargement dans l'app avec progression, contrôle SHA-256, installation via la confirmation Android. Cycle complet vérifié sur émulateur (versionCode 2 → 3 depuis le vrai site).
- **Plein écran Android 14+** : bouton dans Paramètres si l'autorisation « notifications plein écran » est retirée (fréquent sur Samsung).
- **Connexion réelle** sur le téléphone de l'administrateur : confirmée (2026-11-15). Déconnexion/reconnexion depuis Paramètres corrigée (v0.1.1).

- **Arrière-plan (v0.2.0)** : service de premier plan (`service/SipForegroundService`) actif tant que la session est connectée/en reconnexion, icône dans la barre d'état, notification d'appel entrant avec ouverture plein écran (écran verrouillé), bouton d'exemption d'optimisation de batterie. Vérifié sur émulateur en mode démo ; **pas encore vérifié sur téléphone réel ni en veille prolongée (Doze)**.

- **Bilingue (v0.3.0)** : français / anglais, choix sur l'écran de connexion et dans Paramètres (Téléphone / Français / English). Vérifié sur émulateur Android 16 ; chemin Android 7–12 (`attachBaseContext`) **non testé sur appareil**.

- **Quitter (v0.3.1)** : bouton « Quitter / Exit » dans la notification (désenregistrement SIP, fermeture de l'app, arrêt du service). Vérifié sur émulateur.

- **v0.3.2** : Raccrocher libère l'écran et l'audio immédiatement, sans attendre la réponse du serveur au BYE (retour testeur : en boîte vocale il fallait attendre ou faire « * »). **À confirmer sur le vrai serveur.** Si le serveur ne reçoit jamais le BYE, la cause est côté serveur (adresse Contact/NAT d'Asterisk), à vérifier dans ses journaux. Tablettes : clavier, écran d'appel et connexion bornés en largeur et centrés. Vérifié sur émulateur en 2560×1600 paysage (format Galaxy Tab S4), mode démo.
- **Signature officielle (v0.3.6)** : l'APK du site est désormais la version release (non débogable, optimisée) signée avec la clé VOIPDFK (`voipdfk-upload.jks`, hors projet, SHA-256 du certificat aba251c4…c091d0). Changement de clé : les testeurs doivent désinstaller une fois. Google Play mis de côté (décision de l'administrateur, 2026-11-16). Vérifié sur émulateur : installation et lancement.
- **Google Play (v0.3.5)** : type de build `play` (`bundlePlay`) sans auto-mise à jour ni `REQUEST_INSTALL_PACKAGES` ; signature lue hors projet (`docs/PUBLICATION_PLAY.md`). AAB signé avec la clé d'importation (CN=VOIPDFK, créée le 2026-11-16 dans Android Studio, hors projet) : `app/play/app-play.aab`. Licence : GPL retenue (voir plus bas).
- **Politique de confidentialité intégrée (v0.3.5)** : écran `ui/screens/PrivacyScreen` avec un résumé court en 6 sections (FR/EN, hors ligne, texte dans strings.xml) et un bouton vers https://voipdfk.com/confidentialite-android.php. Accessible depuis l'écran de connexion et Paramètres ; affiché par-dessus, donc l'onglet ouvert et la saisie sont conservés ; un appel passe devant. Aucune permission ajoutée. Vérifié sur émulateur. **Le résumé est à mettre à jour si la page web change.**
- **Confidentialité (v0.3.4)** : initialiseur EmojiCompat retiré, donc plus de demande de police d'émojis aux Google Play Services. Audit de l'APK : aucune bibliothèque d'analytique ou de suivi ; seuls hôtes contactés : pbx.voipdfk.com, services.voipdfk.com, prov.va2dfk.com.
- **Petits écrans (v0.3.3)** : retour testeur sur radio Inrico, où les touches du clavier se chevauchaient. Sous 560 dp de haut : marges réduites, bouton Appeler sur la ligne du numéro, barre d'onglets à icônes seules, touches dimensionnées selon la hauteur restante. Vérifié sur émulateur en 480×640 à 240 dpi (numéroteur et clavier en appel). Non vérifié sur la radio elle-même.
- **Android Telecom / Android Auto (v0.3.2)** : chaque appel SIP est déclaré à Android en mode « self-managed » (`telecom/TelecomBridge`, `VoipConnectionService`, Android 8+). Android Auto, les montres et les casques peuvent répondre, raccrocher et mettre en attente. Un appel GSM entrant met l'appel SIP en attente. Le routage audio passe par Telecom quand l'appel y est déclaré. Vérifié sur émulateur Android 16 en mode démo : appel entrant décroché puis raccroché avec le bouton du casque, appel sortant raccroché dans l'app. **Non testé dans une vraie voiture ni avec un vrai appel SIP.** Android Auto peut exiger le mode développeur pour une app installée hors Play Store.
- **Messages (XMPP) — 0.3.13** : messages texte 1:1 entre postes par Prosody (`docs/XMPP_PROSODY.md`, à installer par l'administrateur), JID `<extension>@pbx.voipdfk.com`, même mot de passe que SIP. Client `chat/XmppChatClient` (Smack 4.4.8 : TLS obligatoire, reprise XEP-0198, accusés 0184, « Lu » 0333 toujours envoyé, rattrapage MAM 0313, carbons 0280, CSI 0352, blocage 0191), `DemoChatClient` (SIMULATION), `MessageRecorder` (stockage local plafonné 200/conversation et 2000 au total, notifications `messages_v1` par poste, aperçu masqué sur écran verrouillé). Onglet Messages avec badge, conversation (statuts Envoi/Envoyé/Livré/Lu/Échec → renvoyer), icône message sur Contacts et Annuaire, Supprimer/Bloquer. Domaine/port XMPP surchargeables dans Paramètres SIP avancés. Police d'émojis intégrée (`emoji2-bundled`, sans réseau). Taille : AAB Play 12,7 Mo → 23,5 Mo, dont 10,9 Mo pour la police d'émojis (Smack < 1 Mo). Tests unitaires : nettoyage du texte (émojis 👍🏽 👨‍👩‍👧 🇨🇦, coupe à 4000 sur un graphème), JID, fusion/statuts, plafonds, conversion stanza → message (accusés liés au bon poste, stanza-id de notre seul serveur), titre depuis l'annuaire, client démo.
  - **Vérifié le 2026-12-13 sur émulateur (9090, API 36)** : vrai serveur sans Prosody → SIP reste connecté, bandeau « Messagerie indisponible » et nouvel essai ; mode démo → envoi, « Lu », réponse simulée, conservation après redémarrage, notification app en arrière-plan, clic → conversation, notification retirée.
  - **Vérifié le 2026-12-13 avec Prosody 0.12.3 sur servervoip** (émulateur 9090 ↔ Gajim 1000) : TLS 1.3 avec certificat Let's Encrypt, authentification par la vue FreePBX en lecture seule, envoi et réception dans les deux sens, message reçu pendant que l'app était arrêtée puis remis à la reconnexion, émoji composé, nom depuis l'annuaire, statut « Envoyé » (accusé du serveur). Ce test a trouvé un plantage au premier envoi réel (id de stanza nul avec Smack 4.4), corrigé avec un test.
  - **Vérifié par VA2DFK le 2026-12-13, app ↔ app (APK de test 0.3.13 sur son cellulaire ↔ émulateur 9090)** : « Livré » et « Lu » reçus.
  - **Non vérifié** : Wi-Fi ↔ cellulaire, rattrapage MAM sans doublon, mauvais mot de passe (une seule tentative), blocage, S20+ (arrière-plan, Doze), émojis sur Android 8–9, R8 en release avec Smack au moment de l'exécution.
  - Serveur : certificat obtenu à la main (défi DNS chez No-IP), expire le 2027-03-13, renouvellement manuel. fail2ban pour le port 5222 pas encore configuré.
- **Bouton d'émojis (0.3.13)** : bouton 🙂 à gauche du champ de message ; ouvre le sélecteur officiel `androidx.emoji2:emoji2-emojipicker` 1.7.0 sous le champ (catégories, récents), bascule avec le clavier, Retour le ferme ; l'émoji s'insère au curseur (`insertAtCursor`, testé, refusé au-delà de 4000 caractères). Corrige aussi la conversation qui ne défilait pas vers un message ajouté pendant son chargement. AAB Play 23,5 → 24,3 Mo. **Vérifié le 2026-12-13 sur émulateur (9090, API 36)** avec le vrai serveur : choix, insertion, envoi, affichage. Non vérifié : Android 7–9, S20+.
- **Nom de l'appelant (0.3.13)** : les écrans d'appel (entrant, en cours) affichent l'alias ou le nom de l'annuaire au lieu du seul numéro (`callerName`, testé) ; sinon le nom envoyé par le serveur. La notification d'appel, Android Auto et le Bluetooth de la voiture gardent le nom du serveur. Non vérifié sur un vrai appel.
- **Messages du mode démo séparés (0.3.13)** : propriétaire `demo:ext@domaine` (`Messages.ownerOf`, testé) ; passer du mode démo au mode réel efface les messages SIMULATION au lieu de les mêler aux vrais.
  - À faire hors app : page https://voipdfk.com/confidentialite-android.php (messages gardés 3 mois sur le serveur) ; formulaire Sécurité des données Google Play : « Messages dans l'app » collectés et transmis.
- **Licence** : code source publié sous GPL (fichier `LICENSE`, dépôt public GitHub Va2dfk/voipdfk) depuis la 0.3.5 (2026-11-16), comme l'exige PJSIP. Depuis le 2026-12-13 : « GPLv2 ou ultérieure » (GPL-2.0-or-later), pour rester compatible avec Smack (Apache-2.0) ; PJSIP 2.17 est lui-même « version 2 ou ultérieure ».

## Ce qui est simulé
- **Mode démonstration** (builds debug uniquement, case à cocher) : `DemoSipEngine` simule l'enregistrement, les appels et les états des contacts. Bandeau jaune « SIMULATION » sur tous les écrans. `DemoChatClient` simule les messages (Livré, Lu, réponse « SIMULATION — reçu : … »), bandeau « SIMULATION — aucun message réel ».

## Ce qui n'est pas encore intégré
- **Moteur SIP réel (PJSIP 2.17)** : intégré et chargé sur l'émulateur. Un REGISTER réel vers pbx.voipdfk.com:4560 a reçu une réponse (refus d'authentification avec un mot de passe vide, tentative involontaire, corrigée depuis). **Pas encore testés avec de vrais identifiants** : enregistrement réussi, appels, audio, attente, transfert, DTMF, présence des contacts.
- **Hôte SIP** : `pbx.voipdfk.com:4560` (UDP) est préconfiguré. La disponibilité de TLS/SRTP reste à confirmer.
- **Endpoint JSON de l'annuaire** : proposé, il n'existe pas encore → `docs/API_ANNUAIRE.md`.
- **Android Telecom / ConnectionService** (intégration au système d'appel, Bluetooth voiture), sonnerie dédiée, démarrage automatique au redémarrage du téléphone : à faire.
- Audio réel, haut-parleur et Bluetooth (AudioManager / CallEndpoint) : Phase 3.
- Logo officiel : remplacé provisoirement par un logo typographique et une icône de combiné.

## Tests effectués
| Test | Résultat |
|---|---|
| `./gradlew assembleDebug` | OK |
| `./gradlew testDebugUnitTest` | 5/5 OK |
| Émulateur Pixel 9a (API 37) : écran de connexion, mode démo + redémarrage | OK |
| Synchronisation réelle de l'annuaire CSV | OK |
| Cocher 3 contacts → tableau 3/10 | OK |
| Appel simulé → écran d'appel → raccrocher → historique | OK |
| Connexion automatique après réinstallation | OK |
| PJSIP 2.17 : chargement natif + threads pjsua2 sur émulateur x86_64 | OK |
| REGISTER réel vers pbx.voipdfk.com:4560 | Réponse reçue (401/403, mot de passe vide) |
| Connexion avec de vrais identifiants (téléphone Samsung de l'administrateur) | OK (2026-11-15) |
| Appels réels | OK selon l'administrateur (2026-11-15) |
| Tableau de contacts (BLF) sur le vrai serveur | OK selon l'administrateur (2026-11-15) |
| Appareil physique | Samsung (administrateur) : connexion, appels, contacts OK ; batterie, écran verrouillé longue durée et autres modèles **en cours de test** |

## Prochaines étapes
1. Savoir si TLS/SRTP sont disponibles sur pbx.voipdfk.com.
2. Tester la connexion avec un vrai compte (saisi par l'utilisateur), puis un appel vers une autre extension et vers 302245.
3. Phase 3 : ConnectionService autogéré, service de premier plan, notifications, audio.
4. Faire publier l'endpoint JSON côté services.voipdfk.com (facultatif : le CSV suffit).
