package com.voipdfk.phone.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voipdfk.phone.BuildConfig
import com.voipdfk.phone.AppContainer
import com.voipdfk.phone.blf.toggleBlf
import com.voipdfk.phone.chat.Messages
import com.voipdfk.phone.chat.TextMessage
import com.voipdfk.phone.contacts.SyncResult
import com.voipdfk.phone.data.Contact
import com.voipdfk.phone.data.QuickDial
import com.voipdfk.phone.data.QuickDials
import com.voipdfk.phone.data.UserSettings
import com.voipdfk.phone.update.UpdateChecker
import com.voipdfk.phone.settings.AppLanguage
import com.voipdfk.phone.update.CorruptedApkException
import com.voipdfk.phone.update.UpdateInstaller
import com.voipdfk.phone.update.UpdateUi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import com.voipdfk.phone.sip.AudioRoute
import com.voipdfk.phone.sip.CallStatus
import com.voipdfk.phone.sip.DemoSipEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private fun <T> ViewModel.state(flow: kotlinx.coroutines.flow.Flow<T>, initial: T): StateFlow<T> =
    flow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

class SessionViewModel(private val c: AppContainer) : ViewModel() {
    val registration = c.session.state
    val extension = c.session.extension
    val isSimulated = c.engine.isSimulated
    val settings = state(c.prefs.settings, UserSettings())
    fun savedExtension() = c.session.savedExtension()

    fun connect(ext: String, pwd: String, remember: Boolean, auto: Boolean) =
        c.session.connect(ext.trim(), pwd, remember, auto)
    fun disconnect() = c.session.disconnect()
    fun reconnect() = c.session.reconnect()
    fun forgetCredentials() = c.session.forgetCredentials()

    fun update(transform: (UserSettings) -> UserSettings) =
        viewModelScope.launch { c.prefs.updateSettings(transform) }

    /** Mise à jour : vérifiée une fois à l'ouverture, téléchargée et installée depuis l'app. */
    val update = MutableStateFlow<UpdateUi?>(null)
    private var downloadJob: Job? = null
    init { viewModelScope.launch { update.value = UpdateChecker.check(AppLanguage.effective(c.app) == "en")?.let { UpdateUi.Available(it) } } }

    fun startUpdate() {
        val info = update.value?.info ?: return
        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            update.value = UpdateUi.Downloading(info, 0f)
            update.value = try {
                val apk = UpdateInstaller.download(c.app, info) { p -> update.value = UpdateUi.Downloading(info, p) }
                UpdateUi.Ready(info, apk).also { installUpdate(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UpdateUi.Failed(info, e.message, corrupted = e is CorruptedApkException)
            }
        }
    }

    /** Ouvre l'installateur, ou d'abord le réglage « installer des applis inconnues » (une seule fois). */
    fun installUpdate(ready: UpdateUi.Ready? = update.value as? UpdateUi.Ready) {
        ready ?: return
        if (UpdateInstaller.canInstall(c.app)) UpdateInstaller.install(c.app, ready.apk)
        else UpdateInstaller.openInstallPermissionSettings(c.app)
    }

    fun dismissUpdate() {
        downloadJob?.cancel()
        update.value = null
    }
}

class PhoneViewModel(private val c: AppContainer) : ViewModel() {
    private val engine = c.engine
    val call = engine.currentCall
    val voicemail = engine.voicemail
    val history = state(c.prefs.history, emptyList())

    fun dial(number: String) {
        val n = number.filter { it.isDigit() || it == '*' || it == '#' }
        if (n.isNotEmpty()) engine.makeCall(n)
    }
    fun answer() = engine.answer()
    fun reject() = engine.reject()
    fun hangup() = engine.hangup()
    fun toggleMute() = call.value?.let { engine.setMuted(!it.muted) }
    fun toggleHold() = call.value?.let { engine.setHold(it.status != CallStatus.ON_HOLD) }
    fun setRoute(route: AudioRoute) = engine.setAudioRoute(route)
    fun dtmf(digit: Char) = engine.sendDtmf(digit)
    fun transfer(target: String) = engine.transfer(target)
    fun clearHistory() = viewModelScope.launch { c.prefs.clearHistory() }

    /** Disponible seulement avec le moteur de démonstration. */
    val canSimulateIncoming = engine is DemoSipEngine
    fun simulateIncoming() = (engine as? DemoSipEngine)?.simulateIncoming("1001", "VE2VB Benoît")
}

class DirectoryViewModel(private val c: AppContainer) : ViewModel() {
    private val _syncStatus = MutableStateFlow<SyncResult?>(null)
    val syncStatus: StateFlow<SyncResult?> = _syncStatus
    val syncing = MutableStateFlow(false)
    val blfStates = c.engine.blfStates
    val blfSelection = state(c.prefs.blfExtensions, emptyList())
    val lastSync = state(c.directory.cached.map { it.second }, 0L)
    val quickDials = state(c.prefs.quickDials, QuickDials.defaults)

    val contacts: StateFlow<List<Contact>> = state(c.contacts, emptyList())

    init {
        viewModelScope.launch {
            val (entries, time) = c.directory.cached.first()
            if (entries.isEmpty() || System.currentTimeMillis() - time > AUTO_REFRESH_MS) sync()
        }
    }

    fun sync() {
        if (syncing.value) return
        viewModelScope.launch {
            syncing.value = true
            _syncStatus.value = c.directory.sync()
            syncing.value = false
        }
    }

    fun toggleFavorite(ext: String) = viewModelScope.launch { c.prefs.toggleFavorite(ext) }
    fun setAlias(ext: String, alias: String?) = viewModelScope.launch { c.prefs.setAlias(ext, alias) }
    val ringtones = state(c.prefs.ringtones, emptyMap())
    fun setRingtone(ext: String, uri: String?) = viewModelScope.launch { c.prefs.setRingtone(ext, uri) }
    /** Ajoute, modifie ou supprime un numéro rapide (voir [QuickDials.replace]). */
    fun saveQuickDial(old: QuickDial?, new: QuickDial?) = viewModelScope.launch {
        c.prefs.setQuickDials(QuickDials.replace(c.prefs.quickDials.first(), old, new))
    }
    fun toggleBlf(ext: String) = viewModelScope.launch {
        c.prefs.setBlfExtensions(toggleBlf(c.prefs.blfExtensions.first(), ext))
    }

    private companion object {
        const val AUTO_REFRESH_MS = 24 * 60 * 60 * 1000L
    }
}

class MessagesViewModel(private val c: AppContainer) : ViewModel() {
    val chatState = c.chat.state
    val isSimulated = c.chat.isSimulated
    val messages = state(c.prefs.messages, emptyList())
    val conversations = state(c.prefs.messages.map { Messages.conversations(it) }, emptyList())
    val unread = state(c.prefs.messages.map { Messages.unreadCount(it) }, 0)
    /** Conversation demandée par une notification (consommée par la navigation). */
    val openRequest = c.messages.openRequest

    val typing = c.chat.typing
    val voiceUpload = c.messages.voiceUpload
    val domain = state(c.prefs.settings.map { it.xmppDomainOverride.ifBlank { BuildConfig.XMPP_DOMAIN } }, BuildConfig.XMPP_DOMAIN)
    fun sendVoice(peer: String, file: java.io.File) = c.messages.sendVoice(peer, file)
    fun clearVoiceError() = c.messages.clearVoiceError()
    fun send(peer: String, text: String) = c.messages.send(peer, text)
    val wizz = c.messages.wizz
    val wizzCooldown = c.messages.wizzCooldown
    fun sendWizz(peer: String) = c.messages.sendWizz(peer)
    fun setTyping(peer: String, composing: Boolean) = c.chat.sendTyping(peer, composing)
    fun resend(msg: TextMessage) = c.messages.resend(msg)
    fun setVisible(peer: String, visible: Boolean) =
        if (visible) c.messages.openConversation(peer) else c.messages.closeConversation(peer)
    fun delete(peer: String) = c.messages.deleteConversation(peer)
    fun block(peer: String) = c.messages.block(peer)
}
