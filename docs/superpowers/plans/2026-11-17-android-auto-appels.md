# Appels VoipDFK dans Android Auto — plan d'implémentation

> **Pour les agents :** sous-skill requis : superpowers:subagent-driven-development (recommandé) ou superpowers:executing-plans, tâche par tâche. Les étapes utilisent des cases `- [ ]`.

**But :** les appels VoipDFK s'affichent et se contrôlent sur l'écran d'Android Auto (répondre, raccrocher, couper le micro), et on peut lancer un appel vers une conférence, un node AllStar, la radio ou un contact depuis l'écran de l'auto.

**Architecture :** le moteur SIP reste la seule source de vérité. `TelecomBridge` (ConnectionService maison) est remplacé par un pont **Core-Telecom** (`CallsManager.addCall`) qui reflète `SipEngine.currentCall` et renvoie les commandes d'Android (voiture, montre, casque) au moteur. Une petite app d'auto (**Car App Library**, catégorie `CALLING`) affiche les numéros rapides et les contacts BLF ; un appui appelle `SipEngine.makeCall`. Pendant l'appel, Android Auto affiche son propre écran d'appel à partir de Core-Telecom.

**Pile :** Kotlin, `androidx.core:core-telecom`, `androidx.car.app:app`, coroutines/StateFlow déjà en place.

**Spec :** la demande de l'administrateur (2026-11-17), le test DHU du même jour (appel actif dans Telecom mais invisible dans Android Auto) et la doc Google :
- https://developer.android.com/training/cars/communication/calling
- https://developer.android.com/develop/connectivity/telecom/voip-app/telecom (section « Remote Surface support »)
- https://developer.android.com/training/cars/apps/library/set-up-project

## Contraintes globales

- Règles de `CLAUDE.md` : textes UI dans `values/strings.xml` **et** `values-en/strings.xml` ; aucun mot de passe dans le code, les logs ou Git ; mode démo toujours marqué « SIMULATION », y compris sur l'écran de l'auto ; ne jamais toucher au serveur FreePBX ni au pare-feu.
- minSdk de l'app reste 24. Tout le code Telecom/Car reste derrière `Build.VERSION.SDK_INT >= O` (26), comme `AppContainer` le fait déjà. Si `core-telecom` exige plus que 26, relever ce test, pas le minSdk.
- Google : les apps d'appels Android Auto sont **en bêta**, publiables seulement en **test interne ou fermé**. Notre piste Alpha (test fermé) convient ; **ne pas** passer en production avec la catégorie `CALLING` sans accès anticipé.
- Google : l'intégration Telecom doit servir **tout le temps**, pas seulement quand Android Auto est branché.
- Google : les callbacks distants (`onAnswer`, `onDisconnect`, `onSetActive`, `onSetInactive`) répondent en moins de **5 s** ; lever une exception si la commande est impossible.
- Google : avec Core-Telecom, **ne pas** utiliser `AudioManager.setCommunicationDevice` ni `startBluetoothSco` pendant un appel déclaré ; router par `requestEndpointChange`.
- Google : notification `NotificationCompat.CallStyle` publiée dans les **5 s** qui suivent `addCall`.
- Versions : `core-telecom` 1.0.0 au minimum (doc) ; `car-app` : dernière stable de https://developer.android.com/jetpack/androidx/releases/car-app, notée dans `gradle/libs.versions.toml`. Seules ces deux dépendances sont ajoutées.

## Points à surveiller (non couverts par les tests automatiques)

1. **Appel commencé avant de brancher l'auto** : il doit apparaître dès qu'Android Auto se connecte (exigence qualité CF-1 de Google). Vérifié au DHU, tâche 5.
2. **Appel GSM entrant pendant un appel VoipDFK** : Android met notre appel en attente (`onSetInactive`) ; le moteur doit passer en attente, pas raccrocher. Test unitaire dans la tâche 1.
3. **Engine sans PJSIP ou non connecté** (`UnavailableSipEngine`, état non enregistré) : un appui sur l'écran de l'auto ne doit ni planter ni prétendre appeler ; afficher le message d'état existant. Test dans la tâche 4.
4. **Mode démo dans l'auto** : nom affiché préfixé « SIMULATION – » (déjà fait dans `TelecomBridge`, à conserver) et titre de l'écran de l'auto marqué SIMULATION. Test dans les tâches 1 et 4.
5. **Haut-parleur sans Android Auto** : après migration, le bouton Haut-parleur du téléphone doit toujours marcher (bug corrigé en 0.3.8). Vérifié sur le S20+, tâche 5.

---

### Tâche 1 : pont Core-Telecom à la place du ConnectionService

**Fichiers :**
- Modifier : `gradle/libs.versions.toml`, `app/build.gradle.kts` (dépendance `core-telecom`)
- Créer : `app/src/main/java/com/voipdfk/phone/telecom/TelecomSync.kt` (logique pure, testable)
- Réécrire : `app/src/main/java/com/voipdfk/phone/telecom/TelecomBridge.kt` (même rôle, Core-Telecom)
- Supprimer : `app/src/main/java/com/voipdfk/phone/telecom/VoipConnectionService.kt` et son `<service>` dans `AndroidManifest.xml` (Core-Telecom fournit le sien)
- Test : `app/src/test/java/com/voipdfk/phone/TelecomSyncTest.kt`

**Interfaces :**
- Produit : `TelecomSync.actions(previous: CallStatus?, next: CallStatus?): List<TelecomAction>` avec `enum class TelecomAction { ADD, SET_ACTIVE, SET_INACTIVE, DISCONNECT_LOCAL, DISCONNECT_REMOTE }`.
- Produit : `TelecomSync.displayName(info: CallInfo, simulated: Boolean): String` (« SIMULATION – » + nom ou numéro si simulé).
- Produit : `TelecomSync.engineCommandFor(request: RemoteRequest, ringing: Boolean): EngineCommand` avec `enum class RemoteRequest { ANSWER, DISCONNECT, SET_ACTIVE, SET_INACTIVE }` et `enum class EngineCommand { ANSWER, REJECT, HANGUP, HOLD, UNHOLD }`.
- Produit : `TelecomBridge.routeAudio(route: AudioRoute): Boolean` (même nom qu'aujourd'hui, utilisé par `PjsipEngine`) et `TelecomBridge.audioRoute: StateFlow<AudioRoute?>` (route réelle d'Android, `null` sans appel déclaré).
- Conserve : `TelecomBridge(context, engine, scope)` et `start()`, construits par `AppContainer` (`VoipDfkApp.kt:46-49`).

- [ ] **Étape 1 : écrire les tests qui échouent**

```kotlin
@Test fun newCallIsAdded() = assertEquals(listOf(ADD), TelecomSync.actions(null, CallStatus.CALLING))
@Test fun incomingRingingIsAdded() = assertEquals(listOf(ADD), TelecomSync.actions(null, CallStatus.RINGING_IN))
@Test fun connectedSetsActive() = assertEquals(listOf(SET_ACTIVE), TelecomSync.actions(CallStatus.CALLING, CallStatus.CONNECTED))
@Test fun holdSetsInactive() = assertEquals(listOf(SET_INACTIVE), TelecomSync.actions(CallStatus.CONNECTED, CallStatus.ON_HOLD))
@Test fun unholdSetsActive() = assertEquals(listOf(SET_ACTIVE), TelecomSync.actions(CallStatus.ON_HOLD, CallStatus.CONNECTED))
@Test fun endedDisconnects() = assertEquals(listOf(DISCONNECT_REMOTE), TelecomSync.actions(CallStatus.CONNECTED, CallStatus.ENDED))
@Test fun sameStatusDoesNothing() = assertEquals(emptyList<TelecomAction>(), TelecomSync.actions(CallStatus.CONNECTED, CallStatus.CONNECTED))
@Test fun demoNameIsMarked() = assertEquals("SIMULATION – VE2VB Benoît",
    TelecomSync.displayName(CallInfo("1", "1001", "VE2VB Benoît", CallDirection.INCOMING, CallStatus.RINGING_IN), simulated = true))
@Test fun numberUsedWhenNoName() = assertEquals("1981",
    TelecomSync.displayName(CallInfo("1", "1981", null, CallDirection.OUTGOING, CallStatus.CALLING), simulated = false))
```

`DISCONNECT_LOCAL` sert quand c'est Android qui a demandé la fin (`onDisconnect`) : le pont le choisit lui-même, `actions()` ne renvoie que `DISCONNECT_REMOTE` pour un `ENDED` venu du moteur.

- [ ] **Étape 2 : lancer les tests, vérifier l'échec**

`JAVA_HOME="/c/Program Files/Android/Android Studio/jbr" ./gradlew testDebugUnitTest --tests "*TelecomSyncTest*"` → échec de compilation (`TelecomSync` absent).

- [ ] **Étape 3 : implémenter `TelecomSync` (objet pur, sans Android)**

- [ ] **Étape 4 : réécrire `TelecomBridge` avec Core-Telecom**

- `start()` : `CallsManager(context).registerAppWithTelecom(CallsManager.CAPABILITY_BASELINE)` dans un `try` (comme aujourd'hui : en cas d'échec, log sans détail et pas de Telecom).
- Collecte `engine.currentCall` ; pour chaque `TelecomAction` : `ADD` lance dans `scope` un `callsManager.addCall(CallAttributesCompat(displayName, Uri.fromParts("sip", number, null), direction, CALL_TYPE_AUDIO_CALL, SUPPORTS_SET_INACTIVE), onAnswer, onDisconnect, onSetActive, onSetInactive) { … }`, puis les autres actions appellent `setActive()`, `setInactive()` ou `disconnect(DisconnectCause(REMOTE|LOCAL))` sur le `CallControlScope` gardé.
- Callbacks distants → moteur via `TelecomSync.engineCommandFor`, sans attendre le réseau (limite 5 s).
- Dans le bloc du scope : collecter `currentCallEndpoint` vers `audioRoute` et garder `availableEndpoints` ; `routeAudio()` cherche l'endpoint du bon type (`TYPE_EARPIECE` / `TYPE_SPEAKER` / `TYPE_BLUETOOTH`, repli `TYPE_WIRED_HEADSET` pour l'écouteur) et appelle `requestEndpointChange` ; retourne `false` sans appel déclaré.
- Collecter `isMuted` → `engine.setMuted()` seulement si la valeur diffère de `currentCall.muted` (évite la boucle).

- [ ] **Étape 5 : test de l'action distante « attente » (point 2)**

Ajouter dans `TelecomSyncTest`, puis implémenter `engineCommandFor` :

```kotlin
@Test fun remoteInactiveHoldsNotHangsUp() = assertEquals(EngineCommand.HOLD, TelecomSync.engineCommandFor(RemoteRequest.SET_INACTIVE, ringing = false))
@Test fun remoteActiveUnholds() = assertEquals(EngineCommand.UNHOLD, TelecomSync.engineCommandFor(RemoteRequest.SET_ACTIVE, ringing = false))
@Test fun disconnectWhileRingingRejects() = assertEquals(EngineCommand.REJECT, TelecomSync.engineCommandFor(RemoteRequest.DISCONNECT, ringing = true))
@Test fun disconnectInCallHangsUp() = assertEquals(EngineCommand.HANGUP, TelecomSync.engineCommandFor(RemoteRequest.DISCONNECT, ringing = false))
```

- [ ] **Étape 6 : compiler et lancer tous les tests**

`./gradlew assembleDebug testDebugUnitTest` → BUILD SUCCESSFUL.

- [ ] **Étape 7 : commit** — `feat(telecom): pont Core-Telecom à la place du ConnectionService`

---

### Tâche 2 : route audio par Core-Telecom

**Fichiers :**
- Modifier : `app/src/pjsip/java/com/voipdfk/phone/sip/PjsipEngine.kt:210-237` (`setAudioRoute`, `stopAudioMode`)
- Modifier : `CLAUDE.md` (ligne `telecom/`)

**Interfaces :**
- Consomme : `TelecomBridge.routeAudio(route): Boolean`, `TelecomBridge.audioRoute: StateFlow<AudioRoute?>`.

- [ ] **Étape 1 : `setAudioRoute`** : si `TelecomBridge.routeAudio(route)` renvoie `true`, ne **plus** appeler `setCommunicationDevice` (règle Google). Garder le chemin `setCommunicationDevice` / ancien `AudioManager` seulement quand aucun appel n'est déclaré (Android 7, ou Telecom indisponible).
- [ ] **Étape 2 :** `CallInfo.audioRoute` suit `TelecomBridge.audioRoute` quand il n'est pas `null` : l'icône Haut-parleur montre la route réelle, pas la demande.
- [ ] **Étape 3 :** `./gradlew assembleDebug testDebugUnitTest` → BUILD SUCCESSFUL.
- [ ] **Étape 4 :** mettre à jour `CLAUDE.md` : « Route audio : `TelecomBridge.routeAudio` (Core-Telecom `requestEndpointChange`) ; `setCommunicationDevice` seulement sans appel déclaré. »
- [ ] **Étape 5 : commit** — `fix(audio): route audio par Core-Telecom`

---

### Tâche 3 : service d'appel et notification CallStyle

**Fichiers :**
- Modifier : `app/src/main/AndroidManifest.xml` (permission `FOREGROUND_SERVICE_PHONE_CALL`, type `phoneCall` ajouté à `SipForegroundService`)
- Modifier : `app/src/main/java/com/voipdfk/phone/service/SipForegroundService.kt:90-140`
- Modifier : `res/values/strings.xml`, `res/values-en/strings.xml` (libellés des actions de la notification si nouveaux)

- [ ] **Étape 1 :** pendant un appel, `startForeground(…, FOREGROUND_SERVICE_TYPE_PHONE_CALL or MICROPHONE)` (API 34+) ; hors appel, type actuel `specialUse`.
- [ ] **Étape 2 :** notification d'appel en `NotificationCompat.CallStyle` : `forIncomingCall(person, declineIntent, answerIntent)` qui sonne, `forOngoingCall(person, hangUpIntent)` en cours. `Person` = `TelecomSync.displayName(...)`. Publiée dès que `currentCall` change (donc < 5 s après `addCall`). Garder `setFullScreenIntent`.
- [ ] **Étape 3 :** `./gradlew assembleDebug` puis sur l'émulateur en démo : appel simulé entrant → notification avec Répondre/Refuser et bandeau SIMULATION ; `adb shell dumpsys activity services com.voipdfk.phone | grep foregroundServiceType` montre `phoneCall` pendant l'appel.
- [ ] **Étape 4 : commit** — `feat(service): notification CallStyle et service phoneCall`

**À faire dans Play Console (administrateur) :** déclarer le nouveau type de service de premier plan `phoneCall` (Contenu de l'appli → Services de premier plan) avant d'envoyer la version.

---

### Tâche 4 : écran d'auto (Car App Library, catégorie CALLING)

**Fichiers :**
- Modifier : `gradle/libs.versions.toml`, `app/build.gradle.kts` (dépendance `car-app`)
- Créer : `app/src/main/java/com/voipdfk/phone/car/VoipCarAppService.kt` (`CarAppService` + `Session`)
- Créer : `app/src/main/java/com/voipdfk/phone/car/CarDialList.kt` (logique pure)
- Créer : `app/src/main/java/com/voipdfk/phone/car/CallListScreen.kt` (`Screen` → `ListTemplate`)
- Modifier : `AndroidManifest.xml` (`<service android:name=".car.VoipCarAppService" android:exported="true">` avec `<action android:name="androidx.car.app.CarAppService"/>` et `<category android:name="androidx.car.app.category.CALLING"/>` ; `<meta-data android:name="androidx.car.app.minCarApiLevel" android:value="1"/>`)
- Modifier : `res/values/strings.xml`, `res/values-en/strings.xml`
- Test : `app/src/test/java/com/voipdfk/phone/CarDialListTest.kt`

**Interfaces :**
- Consomme : `PreferencesRepository.quickDials: Flow<List<QuickDial>>`, `PreferencesRepository.blfExtensions: Flow<List<String>>`, les contacts de l'annuaire (comme `DirectoryViewModel`), `SipEngine.registration`, `SipEngine.isAvailable`, `SipEngine.makeCall(number)`.
- Produit : `CarDialList.items(quickDials: List<QuickDial>, blf: List<Contact>): List<CarDialItem>` avec `data class CarDialItem(val number: String, val title: String?, val section: QuickDialGroup?)` (`section == null` pour un contact BLF).
- Produit : `CarDialList.canCall(state: RegistrationState, engineAvailable: Boolean): Boolean`.

- [ ] **Étape 1 : tests qui échouent**

```kotlin
@Test fun blfFirstThenSectionsInOrder() {
    val items = CarDialList.items(QuickDials.defaults, listOf(contact("1001", "VE2VB Benoît")))
    assertEquals(listOf("1001", "302245", "3022", "1911", "572870", "1981"), items.map { it.number })
}
@Test fun customLabelKept() = assertEquals("Club",
    CarDialList.items(listOf(QuickDial(QuickDialGroup.RADIO, "1981", "Club")), emptyList()).single().title)
@Test fun cannotCallWhenEngineMissing() = assertFalse(CarDialList.canCall(RegistrationState.Registered, engineAvailable = false))
@Test fun cannotCallWhenNotRegistered() = assertFalse(CarDialList.canCall(RegistrationState.Unregistered, engineAvailable = true))
@Test fun canCallWhenRegistered() = assertTrue(CarDialList.canCall(RegistrationState.Registered, engineAvailable = true))
```

(`contact(ext, name)` = petit helper du test qui construit un `Contact(DirectoryEntry(ext, "", name), null, false, true)`.)

- [ ] **Étape 2 :** `./gradlew testDebugUnitTest --tests "*CarDialListTest*"` → échec (classe absente).
- [ ] **Étape 3 : implémenter `CarDialList`** ; les titres par défaut (302245, 3022, 1911) sont résolus par l'écran avec `QuickDials.defaultLabels`, pas par `items()`.
- [ ] **Étape 4 : `CallListScreen`** : un `ListTemplate` avec une `SectionedItemList` par groupe (titres `R.string.blf_title`… déjà traduits) ; chaque `Row` : numéro + nom, `setOnClickListener { if (canCall) engine.makeCall(number) else CarToast.makeText(carContext, R.string.state_..., LENGTH_LONG).show() }`. Titre de l'écran : nom de l'app, ou `R.string.simulation_banner` si `engine.isSimulated`. Respecter la limite de lignes du template (`ConstraintManager.getContentLimit(CONTENT_LIMIT_TYPE_LIST)`). `invalidate()` quand les flows changent.
- [ ] **Étape 5 : `VoipCarAppService`** : `createHostValidator()` = `HostValidator.ALLOW_ALL_HOSTS_VALIDATOR` en debug, liste d'hôtes Google en release (`R.array.hosts_allowlist_sample` de la lib) ; `onCreateSession()` → `Session` qui renvoie `CallListScreen`.
- [ ] **Étape 6 :** `./gradlew assembleDebug testDebugUnitTest` → BUILD SUCCESSFUL.
- [ ] **Étape 7 : commit** — `feat(car): écran d'appels Android Auto (catégorie CALLING)`

---

### Tâche 5 : vérification au DHU et sur le téléphone, puis version

**Fichiers :** `app/build.gradle.kts` (versionCode 14, versionName 0.3.9), `PROGRESS.md`

- [ ] **Étape 1 : préparer le DHU** : Android Auto en mode développeur sur le S20+ (fait le 2026-11-17), « Sources inconnues » activé dans ses paramètres développeur (app installée hors Play), `adb forward tcp:5277 tcp:5277`, `desktop-head-unit.exe -c config/default_720p.ini` (sans `-c`, le DHU se déconnecte après la poignée de main).
- [ ] **Étape 2 :** installer le debug sur le téléphone, ouvrir l'écran VoipDFK dans le lanceur de l'auto → liste visible ; toucher **1981** → l'appel démarre et l'écran d'appel d'Android Auto s'affiche avec le nom ; **raccrocher depuis l'auto** coupe l'appel SIP.
- [ ] **Étape 3 : appel entrant** (depuis l'émulateur avec l'extension 9090) → Android Auto sonne ; répondre depuis l'auto → audio établi.
- [ ] **Étape 4 : point 1** : lancer un appel, *puis* brancher le DHU → l'appel apparaît.
- [ ] **Étape 5 : point 5** : DHU débranché, bouton Haut-parleur sur le S20+ pendant un appel au 1981 → le son passe au haut-parleur, et l'icône suit.
- [ ] **Étape 6 :** mode démo → l'écran de l'auto et le nom d'appel portent « SIMULATION ».
- [ ] **Étape 7 :** versionCode 14 / 0.3.9, `PROGRESS.md` à jour (ce qui est vérifié et ce qui ne l'est pas), commit `chore: version 0.3.9 (Android Auto)`.
- [ ] **Étape 8 (administrateur) :** AAB signé (`D:\cles`), déclaration `phoneCall` dans Play Console, envoi sur **Tests fermés – Alpha** seulement.
