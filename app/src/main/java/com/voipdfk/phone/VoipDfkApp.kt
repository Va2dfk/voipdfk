package com.voipdfk.phone

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import androidx.emoji2.bundled.BundledEmojiCompatConfig
import androidx.emoji2.text.EmojiCompat
import com.voipdfk.phone.chat.ChatClient
import com.voipdfk.phone.chat.DemoChatClient
import com.voipdfk.phone.chat.MessageRecorder
import com.voipdfk.phone.chat.UnavailableChatClient
import com.voipdfk.phone.chat.XmppChatClient
import com.voipdfk.phone.telecom.TelecomBridge
import com.voipdfk.phone.blf.BlfSubscriptionManager
import com.voipdfk.phone.contacts.DirectoryRepository
import com.voipdfk.phone.data.CallHistoryRecorder
import com.voipdfk.phone.data.PreferencesRepository
import com.voipdfk.phone.security.CredentialStore
import com.voipdfk.phone.service.SipForegroundService
import com.voipdfk.phone.sip.RegistrationState
import com.voipdfk.phone.sip.DemoSipEngine
import com.voipdfk.phone.sip.SessionManager
import com.voipdfk.phone.sip.SipEngine
import com.voipdfk.phone.sip.UnavailableSipEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import com.voipdfk.phone.data.Contact
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** Injection manuelle : un seul graphe d'objets pour toute l'application. */
class AppContainer(val app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val prefs = PreferencesRepository(app)
    val credentials = CredentialStore(app)

    // Le choix du moteur se fait au démarrage ; changer le mode démo redémarre l'application.
    val engine: SipEngine = when {
        BuildConfig.DEBUG && runBlocking { prefs.currentSettings().demoMode } -> DemoSipEngine(scope)
        // PjsipEngine n'existe que si le module :pjsua2 a été généré (src/pjsip) : chargement par réflexion.
        BuildConfig.HAS_PJSIP -> Class.forName("com.voipdfk.phone.sip.PjsipEngine")
            .getConstructor(Context::class.java).newInstance(app) as SipEngine
        else -> UnavailableSipEngine()
    }

    /** Messages texte (XMPP) : même choix que le moteur SIP. */
    val chat: ChatClient = when {
        engine.isSimulated -> DemoChatClient(scope)
        engine.isAvailable -> XmppChatClient(app)
        else -> UnavailableChatClient()
    }

    val session = SessionManager(engine, chat, prefs, credentials, scope)
    val directory = DirectoryRepository(prefs)
    /** Annuaire enrichi des alias, favoris et BLF (onglet Contacts et écran d'auto). */
    val contacts: Flow<List<Contact>> =
        combine(directory.cached, prefs.aliases, prefs.favorites, prefs.blfExtensions) { dir, al, fav, blf ->
            dir.first.map { Contact(it, al[it.extension], it.extension in fav, it.extension in blf) }
        }
    val messages = MessageRecorder(app, chat, prefs, contacts, scope)
    /** Appels visibles par Android Auto, montres et casques (Android 8+). */
    /** Dernier annuaire connu, pour nommer l'appel hors de l'interface (Android Auto, notification). */
    val callContacts: StateFlow<List<Contact>> = contacts.stateIn(scope, SharingStarted.Eagerly, emptyList())
    val telecom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) TelecomBridge(app, engine, scope, callContacts) else null

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) telecom?.start()
        BlfSubscriptionManager(engine, prefs.blfExtensions, scope).start()
        CallHistoryRecorder(engine, prefs, scope).start()
        messages.start()
        session.autoConnectIfEnabled()
        watchNetwork(app)
        keepAliveInBackground(app)
    }

    /** Service de premier plan (icône permanente) tant que la session est active ou en reconnexion. */
    private fun keepAliveInBackground(app: Application) {
        scope.launch {
            session.state.map { it.keepsServiceRunning() }.distinctUntilChanged().collect { run ->
                if (run) SipForegroundService.start(app) else SipForegroundService.stop(app)
            }
        }
        // Processus créé par Android Auto en arrière-plan : le démarrage ci-dessus a pu être refusé.
        // Un appel en cours exige le service (CallStyle, type phoneCall/micro) : nouvel essai.
        scope.launch {
            engine.currentCall.map { it != null }.distinctUntilChanged().collect { inCall ->
                if (inCall && !SipForegroundService.running) SipForegroundService.start(app)
            }
        }
    }

    /** Wi-Fi ↔ cellulaire : demander au moteur et au chat de reprendre sur la nouvelle interface. */
    private fun watchNetwork(app: Application) {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        var first = true
        cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (first) first = false else { engine.onNetworkChanged(); chat.onNetworkChanged() }
            }
        })
    }
}

class VoipDfkApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        com.voipdfk.phone.diag.DiagnosticLog.installCrashRecorder(this)
        // Initialiseur automatique retiré (manifeste) : police intégrée, seulement pour les émojis que le système ne sait pas afficher.
        EmojiCompat.init(BundledEmojiCompatConfig(this).setReplaceAll(false))
        container = AppContainer(this)
    }
}

/** Connecté, en cours de connexion ou en reconnexion automatique (serveur temporairement injoignable). */
fun RegistrationState.keepsServiceRunning() = this == RegistrationState.Registered ||
    this == RegistrationState.Registering || this == RegistrationState.ServerUnreachable ||
    this is RegistrationState.Error
