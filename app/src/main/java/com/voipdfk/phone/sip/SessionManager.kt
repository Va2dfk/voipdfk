package com.voipdfk.phone.sip

import com.voipdfk.phone.BuildConfig
import com.voipdfk.phone.chat.ChatClient
import com.voipdfk.phone.chat.Messages
import com.voipdfk.phone.data.PreferencesRepository
import com.voipdfk.phone.security.CredentialStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Orchestration connexion / connexion automatique / déconnexion. */
class SessionManager(
    private val engine: SipEngine,
    private val chat: ChatClient,
    private val prefs: PreferencesRepository,
    private val credentials: CredentialStore,
    private val scope: CoroutineScope,
) {
    /** Identifiants du chat gardés en mémoire jusqu'au premier enregistrement SIP réussi. */
    private var pendingChat: (() -> Unit)? = null

    init {
        // Le chat suit le SIP : connecté après le premier « Registered », jamais l'inverse.
        scope.launch {
            engine.registration.collect { if (it == RegistrationState.Registered) pendingChat?.also { pendingChat = null }?.invoke() }
        }
    }

    private val localError = MutableStateFlow<RegistrationState?>(null)
    private val _extension = MutableStateFlow<String?>(null)
    val extension: StateFlow<String?> = _extension

    val state: StateFlow<RegistrationState> =
        combine(engine.registration, localError) { reg, err -> err ?: reg }
            .stateIn(scope, SharingStarted.Eagerly, RegistrationState.Unregistered)

    /** Extension mémorisée, pour préremplir l'écran de connexion. */
    fun savedExtension(): String? = credentials.load()?.extension

    fun autoConnectIfEnabled() {
        scope.launch {
            val s = prefs.currentSettings()
            val saved = credentials.load()
            if (s.autoConnect && s.rememberCredentials && saved != null && saved.password.isNotEmpty()) {
                connect(saved.extension, saved.password, remember = true, autoConnect = true)
            }
        }
    }

    fun connect(extension: String, password: String, remember: Boolean, autoConnect: Boolean) {
        scope.launch {
            // Un mot de passe vide n'est jamais envoyé au vrai serveur (évite les échecs répétés / fail2ban).
            if (!engine.isSimulated && password.isEmpty()) {
                localError.value = RegistrationState.AuthFailed
                return@launch
            }
            prefs.updateSettings { it.copy(rememberCredentials = remember, autoConnect = autoConnect && remember) }
            // Le mode démo ne mémorise rien : ses identifiants factices ne doivent pas servir au vrai moteur.
            if (remember && !engine.isSimulated) credentials.save(CredentialStore.Credentials(extension, password))
            else if (!remember) credentials.clear()
            val s = prefs.currentSettings()
            val domain = s.sipDomainOverride.ifBlank { BuildConfig.SIP_DOMAIN }
            val port = if (s.sipPortOverride > 0) s.sipPortOverride else BuildConfig.SIP_PORT
            _extension.value = extension
            if (domain.isBlank() && !engine.isSimulated) {
                localError.value = RegistrationState.NotConfigured
                return@launch
            }
            localError.value = null
            val xmppDomain = s.xmppDomainOverride.ifBlank { BuildConfig.XMPP_DOMAIN }
            val xmppPort = if (s.xmppPortOverride > 0) s.xmppPortOverride else BuildConfig.XMPP_PORT
            prefs.claimMessages(Messages.ownerOf(extension, xmppDomain, chat.isSimulated))
            val lastArchive = prefs.lastMamId()
            chat.disconnect()
            pendingChat = { chat.connect(extension, password, xmppDomain, xmppPort, lastArchive) }
            engine.register(SipAccount(extension, password, domain, port, BuildConfig.SIP_TRANSPORT))
        }
    }

    // La préférence « Connexion automatique » n'est modifiée que par l'utilisateur (Paramètres).
    fun disconnect() {
        localError.value = null
        pendingChat = null
        chat.disconnect()
        engine.unregister()
    }

    /** Reconnexion avec les identifiants mémorisés ; sinon retour à l'écran de connexion. */
    fun reconnect() {
        val saved = credentials.load()
        if (saved != null && saved.password.isNotEmpty()) {
            scope.launch {
                val s = prefs.currentSettings()
                connect(saved.extension, saved.password, remember = true, autoConnect = s.autoConnect)
            }
        } else {
            localError.value = null
            _extension.value = null
        }
    }

    /** Efface identifiants (Keystore inclus) et préférences de connexion. */
    fun forgetCredentials() {
        disconnect()
        credentials.clear()
        _extension.value = null
        scope.launch { prefs.clearUserData() }
    }
}
