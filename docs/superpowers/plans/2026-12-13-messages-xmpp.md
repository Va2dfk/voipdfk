# Messages texte entre postes par XMPP — plan d'implémentation

> **Pour les agents :** sous-skill requis : superpowers:subagent-driven-development (recommandé) ou superpowers:executing-plans, tâche par tâche. Les étapes utilisent des cases `- [ ]`.
> **Remplace** `2026-12-13-messages-texte.md` (version SIP MESSAGE), décision de l'administrateur du 2026-12-13.

**But :** messages texte 1:1 entre extensions VOIPDFK dans l'app : livrés même si le destinataire est hors ligne, historique retrouvé à la reconnexion, accusés « Livré » et « Lu », émojis, notification et badge de non-lus.

**Architecture :** serveur **Prosody** sur servervoip (`docs/XMPP_PROSODY.md`, installé par l'administrateur), JID = `<extension>@pbx.voipdfk.com`, même mot de passe que SIP. Dans l'app, un client XMPP **séparé du moteur SIP** : interface `chat/ChatClient`, implémentation `XmppChatClient` (Smack), `DemoChatClient` (SIMULATION), `UnavailableChatClient`. `SessionManager` connecte le chat avec les mêmes identifiants après la connexion SIP et le déconnecte avec elle ; le service de premier plan existant garde les deux connexions en arrière-plan. Un `MessageRecorder` enregistre tout localement.

**Pile :** Kotlin, coroutines/Flow, DataStore + `org.json`. **Nouvelles dépendances (justifiées) :** Smack (`smack-android-extensions`, `smack-tcp`, `smack-experimental`, même version, la dernière 4.4.x stable vérifiée sur Maven Central et notée dans `libs.versions.toml`, avec l'exclusion `xpp3` documentée par Smack) et `androidx.emoji2:emoji2-bundled`.

**XEP utilisés :** 0198 (gestion de flux/reprise), 0184 (accusé de livraison), 0333 (marqueur « lu »), 0313 (MAM, rattrapage de l'historique), 0280 (carbons : plusieurs appareils), 0352 (CSI : arrière-plan), 0191 (blocage).

## Contraintes globales

- Règles de `CLAUDE.md` : textes UI FR **et** EN ; aucun mot de passe dans le code, les logs, Git ; le mot de passe vient de `CredentialStore` ; mode démo marqué « SIMULATION » ; ne jamais toucher au serveur.
- Hôte : `BuildConfig.XMPP_DOMAIN` = `pbx.voipdfk.com`, port 5222, **TLS obligatoire** avec vérification normale du certificat (jamais de `TrustManager` permissif). Surchargeables par propriétés Gradle (`voipdfk.xmppDomain`, `voipdfk.xmppPort`) et dans Paramètres SIP avancés, comme le SIP.
- Smack journalise beaucoup : **désactiver le débogage Smack en release**, et ne jamais logguer le corps des messages ni le flux XML (journal de diagnostic = logcat de l'app). Étendre `maskSecrets()` aux éléments `<auth>` SASL si un log de debug les montre.
- Échec d'authentification XMPP : **arrêter** les tentatives (comme `AuthFailed` SIP), pour ne pas déclencher fail2ban, qui bannirait aussi le SIP de la même IP.
- Toute opération Smack hors du thread principal (Dispatchers.IO) ; les écouteurs Smack ne font que publier dans des flux.
- Corps : 4000 caractères max, coupés sur une frontière de graphème (`BreakIterator`), jamais au milieu d'un émoji. Émojis saisis par la touche du clavier du téléphone.
- Stockage local : 200 messages par conversation, 2000 au total ; `clearUserData` efface les messages.
- Petits écrans et tablettes comme les autres écrans. Maquette de référence : canevas « VoipDFK – écrans Messages » (PNG `VoipDFK-Messages-maquette.png`).

## Points à surveiller

1. **Connexion SIP OK, XMPP refusé** (serveur pas encore installé, port fermé) : les appels ne doivent jamais être touchés ; l'onglet Messages affiche « Messagerie indisponible » et réessaie avec un délai croissant (30 s → 15 min), sauf refus d'authentification (arrêt).
2. **Changement de réseau** Wi-Fi ↔ cellulaire : reprise XEP-0198, sinon reconnexion ; aucun message en double (déduplication par `stanza-id`/`origin-id`).
3. **Rattrapage MAM** à chaque connexion : depuis le dernier `stanza-id` connu ; sans doublons ; ne notifier que les messages réellement nouveaux et non lus.
4. **Arrière-plan / écran verrouillé / Doze** : message reçu, enregistré, notifié. Vérifier sur le S20+.
5. **Conversation ouverte** : pas de notification ; marqueur « lu » envoyé.
6. **Destinataire inexistant** (poste supprimé) : Prosody renvoie une erreur `service-unavailable`/`item-not-found` → statut « Échec ».

---

### Task 1 : modèle, stockage, logique pure (TDD)

**Fichiers :** nouveau `chat/Messages.kt`, `data/PreferencesRepository.kt`, test `app/src/test/.../chat/MessagesTest.kt`

- [ ] `data class TextMessage(id: String /* origin-id ou stanza-id */, peer: String, body: String, outgoing: Boolean, time: Long, status: MsgStatus, read: Boolean)` ; `enum class MsgStatus { SENDING, SENT, DELIVERED, READ, FAILED, RECEIVED }` (un statut ne recule jamais : `READ` > `DELIVERED` > `SENT`).
- [ ] Pures et testées d'abord : `cleanMessage(raw)` (trim, contrôles retirés sauf `\n`, ZWJ et U+FE0F gardés, coupe à 4000 sur frontière de graphème ; tests : accents, 👍, 👨‍👩‍👧, 🇨🇦, 👍🏽), `jidOf(ext, domain)` / `extOf(jid)` (rejette tout JID d'un autre domaine ou non numérique), `merge(local, incoming)` (déduplication par id, statut le plus avancé), `capMessages`, `conversations`, `unreadCount`, JSON aller-retour.
- [ ] `PreferencesRepository` : clé `messages`, plus `chat_last_mam_id` ; `clearUserData` les efface.

### Task 2 : interface du client et mode démo

**Fichiers :** nouveaux `chat/ChatClient.kt`, `chat/DemoChatClient.kt`, `chat/UnavailableChatClient.kt`, `VoipDfkApp.kt`

- [ ] `interface ChatClient { val state: StateFlow<ChatState>; val events: SharedFlow<ChatEvent>; fun connect(ext, password, domain, port); fun disconnect(); fun send(to: String, body: String): String /* id */; fun markRead(peer: String, lastId: String); fun setActive(foreground: Boolean) }`.
- [ ] `ChatState { Disconnected, Connecting, Connected, AuthFailed, Unavailable(reason) }` ; `ChatEvent { Received(msg), Status(id, status), History(list) }`.
- [ ] `DemoChatClient` : connecté, « Livré » après 300 ms, « Lu » après 1 s, réponse « SIMULATION — reçu : … » après 1,5 s. Tests `runTest`.
- [ ] `AppContainer` choisit Demo / Xmpp / Unavailable comme pour le moteur SIP.

### Task 3 : client XMPP (Smack)

**Fichiers :** `gradle/libs.versions.toml`, `app/build.gradle.kts`, nouveau `chat/XmppChatClient.kt`

- [ ] Dépendances Smack + exclusion `xpp3` ; vérifier que l'APK compile et que R8 garde ce qu'il faut (règles ProGuard fournies par Smack, sinon les ajouter).
- [ ] Connexion `XMPPTCPConnection` : domaine/port, `SecurityMode.required`, ressource `VoipDFK-Phone-<id appareil court>`, reprise XEP-0198 activée, `ReconnectionManager` avec délai croissant ; `AuthFailed` → arrêt sans nouvelle tentative.
- [ ] Envoi : message `chat` avec `origin-id`, demande d'accusé XEP-0184 et marqueur XEP-0333 `markable`. `SENT` quand le serveur confirme (XEP-0198 ack), `DELIVERED` à l'accusé, `READ` au marqueur `displayed`, `FAILED` sur erreur de stanza.
- [ ] Réception : `IncomingChatMessageListener` ; ignorer les messages sans corps (états de saisie, marqueurs), les JID hors domaine et non numériques ; répondre à la demande d'accusé (XEP-0184 automatique).
- [ ] Après connexion : activer carbons, puis rattrapage MAM depuis `chat_last_mam_id` (pages de 50, au plus 500 messages par connexion).
- [ ] `setActive(false)` quand l'app passe en arrière-plan (CSI) ; `true` au retour.
- [ ] Test d'intégration manuel contre le vrai serveur seulement (Task 7) ; tests unitaires sur la conversion stanza → `TextMessage` (fonction pure séparée).

### Task 4 : session, enregistreur, notification

**Fichiers :** `sip/SessionManager.kt`, nouveau `chat/MessageRecorder.kt`, `service/SipForegroundService.kt`

- [ ] `SessionManager` : quand le SIP passe à `Registered` la première fois, `chat.connect(...)` avec les mêmes identifiants (déjà en mémoire, jamais relus du disque en clair) ; `disconnect()`/Quitter/oubli des identifiants → `chat.disconnect()`. Un échec XMPP ne change jamais l'état SIP affiché.
- [ ] `MessageRecorder` (portée de l'app) : fusionne événements et historique dans le stockage ; `openConversation` pour savoir quoi marquer lu ; `send(peer, text)`.
- [ ] Notification canal `messages_v1` (IMPORTANCE_HIGH), une par pair, titre = `chatTitle()` (nom + indicatif), aperçu masqué sur écran verrouillé, clic → conversation, retirée à la lecture.
- [ ] `onNetworkChanged` existant : prévenir aussi le client de chat.

### Task 5 : écrans

**Fichiers :** nouveau `ui/screens/MessagesScreens.kt`, `navigation/AppNavigation.kt`, `viewmodel/ViewModels.kt`, `ui/screens/BlfHistoryScreens.kt`, `ui/screens/DirectoryScreen.kt`, `res/values*/strings.xml`

- [ ] **Identité affichée** (liste, en-tête de conversation, notification) : résolue depuis l'annuaire existant (`DirectoryEntry` : indicatif + nom, alias local prioritaire via `Contact.displayName`). Ligne 1 : `displayName` ; ligne 2 : `indicatif · extension` (ex. « VE2XXX · 1001 »). Poste absent de l'annuaire : l'extension seule. Une fonction pure testée `chatTitle(ext, contacts)` sert aux trois endroits ; jamais le nom envoyé par l'autre client (non fiable).
- [ ] Selon la maquette : onglet **Messages** (entre Contacts et Annuaire) avec badge ; liste des conversations (état BLF du poste, extrait, heure, non-lus) ; bouton « Nouveau message ».
- [ ] Conversation `messages/{peer}` : bulles, heure, statut (Envoi…, Envoyé, Livré, Lu, Échec → appui pour renvoyer), champ multiligne (compteur visible seulement au-delà de 3500), Envoyer désactivé si vide ou chat non connecté, bouton Appeler.
- [ ] Bandeau « Messagerie indisponible » selon `ChatState` ; « SIMULATION » en mode démo.
- [ ] Points d'entrée : icône message sur les cartes Contacts et les entrées de l'Annuaire.
- [ ] Menu d'une conversation : Supprimer (local), Bloquer ce poste (XEP-0191, exigence Google Play pour du contenu créé par les utilisateurs).

### Task 6 : police d'émojis intégrée

- [ ] `androidx.emoji2:emoji2-bundled` ; initialiseur automatique laissé retiré ; `EmojiCompat.init(BundledEmojiCompatConfig(...).setReplaceAll(false))` dans `VoipDfkApp.onCreate` ; aucun réseau.
- [ ] Vérifier les émojis récents sur émulateur API 26–28. Mesurer la taille de l'APK/AAB avant/après (Smack + police) dans `PROGRESS.md`.

### Task 7 : vérification, confidentialité, version

- [ ] `./gradlew assembleDebug testDebugUnitTest` vert.
- [ ] Émulateur en démo : tous les écrans, notification, badge.
- [ ] **Après installation de Prosody** (`docs/XMPP_PROSODY.md`) : émulateur (9090) ↔ S20+ (1000) ; message vers un poste hors ligne puis connexion (livré) ; « Livré » puis « Lu » ; changement Wi-Fi ↔ cellulaire pendant l'envoi ; app tuée puis relancée (historique rattrapé, pas de doublons) ; mauvais mot de passe (une seule tentative, pas de bannissement fail2ban) ; émojis 👨‍👩‍👧 🇨🇦.
- [ ] Confidentialité : nouvel hôte contacté = `pbx.voipdfk.com:5222` (déjà connu pour SIP) ; mettre à jour le résumé de `PrivacyScreen` et signaler à l'administrateur la page web https://voipdfk.com/confidentialite-android.php (messages conservés 3 mois sur le serveur). Formulaire Sécurité des données de Google Play : « messages dans l'app » collectés/transmis.
- [ ] Version **0.3.13** (versionCode 18, dans `app/build.gradle.kts`), publiée avec la sonnerie par contact déjà commitée ; `PROGRESS.md` : section « Messages (XMPP) », vérifié / non vérifié.
- [ ] Commits par tâche (`feat(messages): …`).
