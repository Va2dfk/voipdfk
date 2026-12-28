package com.voipdfk.phone.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.runtime.LaunchedEffect
import com.voipdfk.phone.chat.callerName
import com.voipdfk.phone.chat.chatTitle
import com.voipdfk.phone.ui.screens.ConversationScreen
import com.voipdfk.phone.ui.screens.MessagesScreen
import com.voipdfk.phone.viewmodel.MessagesViewModel
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.voipdfk.phone.R
import com.voipdfk.phone.sip.CallStatus
import com.voipdfk.phone.ui.components.SimulationBanner
import com.voipdfk.phone.ui.components.StatusBanner
import com.voipdfk.phone.ui.screens.BlfScreen
import com.voipdfk.phone.ui.screens.DialerScreen
import com.voipdfk.phone.ui.screens.DirectoryScreen
import com.voipdfk.phone.ui.screens.HistoryScreen
import com.voipdfk.phone.ui.screens.InCallScreen
import com.voipdfk.phone.ui.screens.IncomingCallScreen
import com.voipdfk.phone.ui.screens.LoginScreen
import com.voipdfk.phone.ui.screens.PrivacyScreen
import com.voipdfk.phone.ui.screens.DiagnosticsScreen
import com.voipdfk.phone.ui.screens.SettingsScreen
import com.voipdfk.phone.ui.screens.UpdateDialog
import com.voipdfk.phone.ui.screens.isCompactHeight
import com.voipdfk.phone.sip.RegistrationState
import com.voipdfk.phone.viewmodel.DirectoryViewModel
import com.voipdfk.phone.viewmodel.PhoneViewModel
import com.voipdfk.phone.viewmodel.SessionViewModel

/** Route d'une conversation : « chat/{extension} ». */
private const val CHAT = "chat"

private enum class Tab(val route: String, @StringRes val label: Int, val icon: ImageVector) {
    PHONE("phone", R.string.tab_phone, Icons.Filled.Dialpad),
    BLF("blf", R.string.tab_blf, Icons.Filled.GridView),
    MESSAGES("messages", R.string.messages, Icons.AutoMirrored.Filled.Chat),
    DIRECTORY("directory", R.string.tab_directory, Icons.Filled.Contacts),
    HISTORY("history", R.string.tab_history, Icons.Filled.History),
    SETTINGS("settings", R.string.tab_settings, Icons.Filled.Settings),
}

@Composable
fun VoipDfkRoot(
    session: SessionViewModel,
    phone: PhoneViewModel,
    directory: DirectoryViewModel,
    messages: MessagesViewModel,
    onDemoModeChange: (Boolean) -> Unit,
) {
    val state by session.registration.collectAsStateWithLifecycle()
    val extension by session.extension.collectAsStateWithLifecycle()
    val settings by session.settings.collectAsStateWithLifecycle()
    val call by phone.call.collectAsStateWithLifecycle()
    val callContacts by directory.contacts.collectAsStateWithLifecycle()
    val update by session.update.collectAsStateWithLifecycle()
    update?.let { UpdateDialog(it, session::startUpdate, { session.installUpdate() }, session::dismissUpdate) }
    // Accessible connecté ou non ; un appel en cours passe toujours devant.
    var showPrivacy by rememberSaveable { mutableStateOf(false) }
    var showDiagnostics by rememberSaveable { mutableStateOf(false) }

    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (session.isSimulated) SimulationBanner()
            val current = call?.let { it.copy(remoteName = callerName(it.remoteNumber, it.remoteName, callContacts)) }
            Box(Modifier.weight(1f)) {
            Column {
            when {
                current != null && current.status == CallStatus.RINGING_IN ->
                    IncomingCallScreen(current, phone::answer, phone::reject)
                current != null -> InCallScreen(
                    current, phone::hangup, { phone.toggleMute() }, { phone.toggleHold() },
                    phone::setRoute, phone::dtmf, phone::transfer,
                )
                extension == null || state == RegistrationState.AuthFailed -> LoginScreen(
                    state = state,
                    initialExtension = extension ?: session.savedExtension().orEmpty(),
                    initialRemember = settings.rememberCredentials,
                    initialAuto = settings.autoConnect,
                    demoMode = settings.demoMode,
                    onConnect = session::connect,
                    onDemoModeChange = onDemoModeChange,
                    onShowPrivacy = { showPrivacy = true },
                )
                else -> {
                    StatusBanner(state, extension)
                    MainTabs(session, phone, directory, messages, onDemoModeChange, { showPrivacy = true }) { showDiagnostics = true }
                }
            }
            }
            // Superposée (et non à la place) : l'onglet ouvert et la saisie de connexion sont conservés au retour.
            // Un appel passe toujours devant.
            if (showPrivacy && current == null) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { PrivacyScreen(onBack = { showPrivacy = false }) }
            }
            if (showDiagnostics && current == null) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { DiagnosticsScreen(onBack = { showDiagnostics = false }) }
            }
            }
        }
    }
}

@Composable
private fun MainTabs(
    session: SessionViewModel,
    phone: PhoneViewModel,
    directory: DirectoryViewModel,
    messages: MessagesViewModel,
    onDemoModeChange: (Boolean) -> Unit,
    onShowPrivacy: () -> Unit,
    onShowDiagnostics: () -> Unit,
) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val contacts by directory.contacts.collectAsStateWithLifecycle()
    val blfSelection by directory.blfSelection.collectAsStateWithLifecycle()
    val syncing by directory.syncing.collectAsStateWithLifecycle()
    val dial: (String) -> Unit = phone::dial
    val unread by messages.unread.collectAsStateWithLifecycle()
    val chatState by messages.chatState.collectAsStateWithLifecycle()
    val openChat: (String) -> Unit = { peer -> nav.navigate("$CHAT/$peer") { launchSingleTop = true } }
    // Clic sur une notification de message.
    val requested by messages.openRequest.collectAsStateWithLifecycle()
    LaunchedEffect(requested) {
        requested?.let { openChat(it); messages.openRequest.value = null }
    }
    val route = backStack?.destination?.route

    // Le Scaffold racine applique déjà les marges système : ne pas les compter deux fois.
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            // Dans une conversation, la place va au champ de saisie et au clavier.
            if (route?.startsWith("$CHAT/") == true) return@Scaffold
            // Petit écran : barre basse et icônes seules pour laisser la place au clavier.
            val compact = isCompactHeight()
            NavigationBar(if (compact) Modifier.height(52.dp) else Modifier, windowInsets = WindowInsets(0)) {
                Tab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = route == tab.route,
                        onClick = {
                            nav.navigate(tab.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            BadgedBox(badge = { if (tab == Tab.MESSAGES && unread > 0) Badge { Text("$unread") } }) {
                                Icon(tab.icon, if (compact) stringResource(tab.label) else null)
                            }
                        },
                        label = if (compact) null else ({ Text(stringResource(tab.label), maxLines = 1) }),
                    )
                }
            }
        },
    ) { inner ->
        NavHost(nav, Tab.PHONE.route, Modifier.padding(inner)) {
            composable(Tab.PHONE.route) {
                val voicemail by phone.voicemail.collectAsStateWithLifecycle()
                DialerScreen(dial, voicemail, phone.canSimulateIncoming, phone::simulateIncoming)
            }
            composable(Tab.BLF.route) {
                val states by directory.blfStates.collectAsStateWithLifecycle()
                val quickDials by directory.quickDials.collectAsStateWithLifecycle()
                val ringtones by directory.ringtones.collectAsStateWithLifecycle()
                BlfScreen(blfSelection, contacts, states, quickDials, dial, directory::saveQuickDial, ringtones, directory::setRingtone, openChat)
            }
            composable(Tab.MESSAGES.route) {
                val conversations by messages.conversations.collectAsStateWithLifecycle()
                val states by directory.blfStates.collectAsStateWithLifecycle()
                val domain by messages.domain.collectAsStateWithLifecycle()
                MessagesScreen(conversations, contacts, states, chatState, messages.isSimulated, domain, openChat)
            }
            composable("$CHAT/{peer}") { entry ->
                val peer = entry.arguments?.getString("peer").orEmpty().filter { it.isDigit() }
                val all by messages.messages.collectAsStateWithLifecycle()
                val typing by messages.typing.collectAsStateWithLifecycle()
                val domain by messages.domain.collectAsStateWithLifecycle()
                val wizzCooldown by messages.wizzCooldown.collectAsStateWithLifecycle()
                val voiceUpload by messages.voiceUpload.collectAsStateWithLifecycle()
                ConversationScreen(
                    chatTitle(peer, contacts), peer, all.filter { it.peer == peer }, chatState, messages.isSimulated,
                    typing = peer in typing,
                    domain = domain,
                    voiceUpload = voiceUpload,
                    wizz = messages.wizz,
                    canWizz = peer !in wizzCooldown,
                    onWizz = { messages.sendWizz(peer) },
                    onSend = { messages.send(peer, it) },
                    onTyping = { messages.setTyping(peer, it) },
                    onSendVoice = { messages.sendVoice(peer, it) },
                    onClearVoiceError = messages::clearVoiceError,
                    onResend = messages::resend,
                    onCall = { dial(peer) },
                    onDelete = { messages.delete(peer); nav.popBackStack() },
                    onBlock = { messages.block(peer); nav.popBackStack() },
                    onBack = { nav.popBackStack() },
                    onVisible = { messages.setVisible(peer, it) },
                )
            }
            composable(Tab.DIRECTORY.route) {
                val status by directory.syncStatus.collectAsStateWithLifecycle()
                DirectoryScreen(
                    contacts, syncing, status, blfSelection.size,
                    onRefresh = directory::sync, onCall = dial, onMessage = openChat,
                    onToggleFavorite = { directory.toggleFavorite(it) },
                    onToggleBlf = { directory.toggleBlf(it) },
                    onSetAlias = { e, a -> directory.setAlias(e, a) },
                )
            }
            composable(Tab.HISTORY.route) {
                val history by phone.history.collectAsStateWithLifecycle()
                HistoryScreen(history, dial) { phone.clearHistory() }
            }
            composable(Tab.SETTINGS.route) {
                val state by session.registration.collectAsStateWithLifecycle()
                val ext by session.extension.collectAsStateWithLifecycle()
                val settings by session.settings.collectAsStateWithLifecycle()
                val lastSync by directory.lastSync.collectAsStateWithLifecycle()
                SettingsScreen(
                    ext, state, settings, blfSelection.size, lastSync, syncing,
                    onSync = directory::sync,
                    onUpdate = { session.update(it) },
                    onDemoModeChange = onDemoModeChange,
                    onLogout = session::disconnect,
                    onLogin = session::reconnect,
                    onForget = session::forgetCredentials,
                    onPrivacy = onShowPrivacy,
                    onDiagnostics = onShowDiagnostics,
                )
            }
        }
    }
}

