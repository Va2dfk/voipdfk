package com.voipdfk.phone.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.voipdfk.phone.chat.VoiceRecorder
import com.voipdfk.phone.chat.VoiceUpload
import java.io.File
import androidx.compose.foundation.layout.height
import androidx.emoji2.emojipicker.EmojiPickerView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.filled.Keyboard
import androidx.activity.compose.BackHandler
import android.text.format.DateUtils
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.voipdfk.phone.R
import com.voipdfk.phone.chat.ChatState
import com.voipdfk.phone.chat.ChatTitle
import com.voipdfk.phone.chat.Conversation
import com.voipdfk.phone.chat.Messages
import com.voipdfk.phone.chat.MsgStatus
import com.voipdfk.phone.chat.TextMessage
import com.voipdfk.phone.chat.chatTitle
import com.voipdfk.phone.data.Contact
import com.voipdfk.phone.sip.BlfState
import com.voipdfk.phone.ui.components.StatusDot
import com.voipdfk.phone.ui.components.blfColor
import com.voipdfk.phone.ui.theme.MutedText
import com.voipdfk.phone.ui.theme.NightBlue
import com.voipdfk.phone.ui.theme.StatusBusy
import com.voipdfk.phone.ui.theme.StatusRinging
import com.voipdfk.phone.ui.theme.SurfaceBlue
import com.voipdfk.phone.ui.theme.Turquoise
import java.text.DateFormat

/** Compteur visible seulement près de la limite. */
private const val COUNTER_FROM = 3500
private const val TYPING_PAUSE_MS = 5_000L

/** Insère [s] au curseur (remplace la sélection) ; ignoré si le total dépasse [max]. */
internal fun insertAtCursor(v: TextFieldValue, s: String, max: Int): TextFieldValue {
    val start = minOf(v.selection.start, v.selection.end)
    val end = maxOf(v.selection.start, v.selection.end)
    val text = v.text.substring(0, start) + s + v.text.substring(end)
    return if (text.length > max) v else TextFieldValue(text, TextRange(start + s.length))
}

/** « SIMULATION » en démo ; sinon l'état de la messagerie quand elle n'est pas connectée. */
@Composable
fun ChatBanner(state: ChatState, simulated: Boolean) {
    val (text, color) = when {
        simulated -> stringResource(R.string.chat_simulation) to StatusRinging
        state is ChatState.Unavailable -> stringResource(R.string.chat_unavailable) to StatusBusy
        state == ChatState.AuthFailed -> stringResource(R.string.chat_auth_failed) to StatusBusy
        state == ChatState.Connecting -> stringResource(R.string.chat_connecting) to MutedText
        else -> return
    }
    Text(text, Modifier.fillMaxWidth().background(color).padding(4.dp), color = NightBlue,
        fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
}

@Composable
fun MessagesScreen(
    conversations: List<Conversation>,
    contacts: List<Contact>,
    blfStates: Map<String, BlfState>,
    state: ChatState,
    simulated: Boolean,
    domain: String,
    onOpen: (String) -> Unit,
) {
    var asking by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ChatBanner(state, simulated)
            if (conversations.isEmpty()) Text(stringResource(R.string.no_conversations), Modifier.padding(24.dp))
            LazyColumn(Modifier.fillMaxSize()) {
                items(conversations, key = { it.peer }) { conv ->
                    val title = chatTitle(conv.peer, contacts)
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpen(conv.peer) }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusDot(blfColor(blfStates[conv.peer] ?: BlfState.UNKNOWN))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(title.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            title.detail?.let { Text(it, color = Turquoise, style = MaterialTheme.typography.bodySmall) }
                            Text(when {
                                conv.last.wizz -> wizzLabel(conv.last, title.name)
                                Messages.isVoice(conv.last.body, domain) -> stringResource(R.string.voice_message)
                                else -> conv.last.body
                            }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = MutedText, style = MaterialTheme.typography.bodySmall)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(shortTime(conv.last.time), color = MutedText, style = MaterialTheme.typography.labelSmall)
                            if (conv.unread > 0) Badge { Text("${conv.unread}") }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { asking = true },
            icon = { Icon(Icons.Filled.Add, null) },
            text = { Text(stringResource(R.string.new_message)) },
            containerColor = Turquoise,
            contentColor = NightBlue,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
    if (asking) {
        var ext by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.new_message)) },
            text = {
                OutlinedTextField(
                    ext, { v -> ext = v.filter { it.isDigit() }.take(10) }, singleLine = true,
                    label = { Text(stringResource(R.string.message_extension)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            },
            confirmButton = {
                TextButton(onClick = { asking = false; onOpen(ext) }, enabled = ext.isNotEmpty()) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
fun ConversationScreen(
    title: ChatTitle,
    peer: String,
    messages: List<TextMessage>,
    state: ChatState,
    simulated: Boolean,
    typing: Boolean,
    domain: String,
    voiceUpload: VoiceUpload,
    wizz: Flow<String>,
    canWizz: Boolean,
    onWizz: () -> Unit,
    onSend: (String) -> Unit,
    onTyping: (Boolean) -> Unit,
    onSendVoice: (File) -> Unit,
    onClearVoiceError: () -> Unit,
    onResend: (TextMessage) -> Unit,
    onCall: () -> Unit,
    onDelete: () -> Unit,
    onBlock: () -> Unit,
    onBack: () -> Unit,
    onVisible: (Boolean) -> Unit,
) {
    // Visible seulement au premier plan : c'est là que le « lu » est envoyé.
    LifecycleResumeEffect(peer) {
        onVisible(true)
        onPauseOrDispose { onVisible(false) }
    }
    // Wizz reçu : la conversation tremble environ 1 s (rien si les animations sont coupées dans Android).
    val shake = remember { Animatable(0f) }
    LaunchedEffect(peer) {
        wizz.collect { from ->
            if (from != peer) return@collect
            repeat(12) { shake.animateTo(if (it % 2 == 0) 10f else -10f, tween(70)) }
            shake.animateTo(0f, tween(70))
        }
    }
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("")) }
    val text = field.text
    // « écrit » à la frappe, « a arrêté » après TYPING_PAUSE_MS sans frappe, champ vidé ou écran quitté.
    LaunchedEffect(text) {
        if (text.isBlank()) onTyping(false) else { onTyping(true); delay(TYPING_PAUSE_MS); onTyping(false) }
    }
    DisposableEffect(peer) { onDispose { onTyping(false) } }
    var emojis by rememberSaveable { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val recorder = remember { VoiceRecorder(context) }
    var recording by remember { mutableStateOf(false) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var micError by remember { mutableStateOf(false) }
    // Enregistrement arrêté, en attente d'écoute puis d'envoi ou de suppression.
    var recorded by remember { mutableStateOf<File?>(null) }
    DisposableEffect(Unit) { onDispose { recorder.cancel(); recorded?.delete() } }
    LaunchedEffect(recording) { while (recording) { elapsed = recorder.elapsedMs; delay(200) } }
    fun stopVoice() { recording = false; recorded = recorder.stop() }
    fun startVoice() {
        onClearVoiceError(); emojis = false; keyboard?.hide()
        recording = recorder.start(onLimit = { stopVoice() })
        micError = !recording
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) startVoice() else micError = true }
    BackHandler(emojis) { emojis = false }
    var menu by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().graphicsLayer { translationX = shake.value.dp.toPx() }.consumeWindowInsets(WindowInsets.navigationBars).imePadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.privacy_back)) }
            Column(Modifier.weight(1f)) {
                Text(title.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                title.detail?.let { Text(it, color = Turquoise, style = MaterialTheme.typography.bodySmall) }
            }
            IconButton(onClick = onCall) { Icon(Icons.Filled.Call, stringResource(R.string.call), tint = Turquoise) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more_options)) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text(stringResource(R.string.delete_conversation)) }, { menu = false; onDelete() })
                    DropdownMenuItem({ Text(stringResource(R.string.block_extension)) }, { menu = false; confirmBlock = true })
                }
            }
        }
        ChatBanner(state, simulated)
        // LazyColumn garde sa position sur l'ancien premier élément : sans ça, un message ajouté
        // (envoyé, reçu ou rattrapé au chargement) reste caché sous le bord de l'écran.
        val listState = rememberLazyListState()
        val newest = messages.lastOrNull()?.id
        LaunchedEffect(newest) { if (newest != null) listState.scrollToItem(0) }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
            state = listState,
            reverseLayout = true,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom),
        ) {
            items(messages.asReversed(), key = { it.id }) { m -> Bubble(m, title.name, onResend, domain) }
        }
        if (typing) Text(stringResource(R.string.typing, title.name), Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            color = Turquoise, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val voiceNote = when {
            micError -> R.string.voice_mic_unavailable
            voiceUpload == VoiceUpload.SENDING -> R.string.voice_sending
            voiceUpload == VoiceUpload.FAILED -> R.string.voice_send_failed
            else -> null
        }
        voiceNote?.let {
            Text(stringResource(it), Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                color = if (it == R.string.voice_sending) MutedText else StatusBusy, style = MaterialTheme.typography.labelMedium)
        }
        if (recording) Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { recording = false; recorder.cancel() }) { Icon(Icons.Filled.Close, stringResource(R.string.cancel)) }
            Text("● " + formatDuration(elapsed / 1000) + " / " + formatDuration(Messages.VOICE_MAX_MS / 1000L),
                Modifier.weight(1f), color = StatusBusy, fontWeight = FontWeight.SemiBold)
            IconButton(onClick = { stopVoice() }) { Icon(Icons.Filled.Stop, stringResource(R.string.voice_stop), tint = StatusBusy) }
        } else if (recorded != null) Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val file = recorded!!
            IconButton(onClick = { file.delete(); recorded = null }) { Icon(Icons.Filled.Delete, stringResource(R.string.voice_delete)) }
            VoicePlayer(file.absolutePath, Modifier.weight(1f))
            IconButton(onClick = { recorded = null; onSendVoice(file) }) {
                Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.send), tint = Turquoise)
            }
        } else Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            // Bouton émojis ↔ clavier : un seul des deux panneaux ouvert à la fois.
            IconButton(onClick = {
                if (emojis) { emojis = false; keyboard?.show() } else { keyboard?.hide(); emojis = true }
            }) {
                if (emojis) Icon(Icons.Filled.Keyboard, stringResource(R.string.keyboard))
                else Icon(Icons.Outlined.EmojiEmotions, stringResource(R.string.emojis))
            }
            OutlinedTextField(
                field, { field = if (it.text.length > Messages.MAX_BODY) field else it },
                Modifier.weight(1f).onFocusChanged { if (it.isFocused) emojis = false },
                placeholder = { Text(stringResource(R.string.write_message)) },
                label = { Text(stringResource(R.string.message_hint)) },
                maxLines = 5,
                supportingText = if (text.length > COUNTER_FROM) {
                    { Text(stringResource(R.string.message_counter, text.length, Messages.MAX_BODY)) }
                } else null,
            )
            val connected = state == ChatState.Connected
            if (text.isBlank()) {
                IconButton(onClick = onWizz, enabled = connected && canWizz) {
                    Icon(Icons.Filled.Vibration, stringResource(R.string.wizz_send), tint = if (connected && canWizz) Turquoise else MutedText)
                }
                // Champ vide : le bouton d'envoi devient le micro (message vocal).
                val canRecord = connected && voiceUpload != VoiceUpload.SENDING
                IconButton(onClick = {
                    if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startVoice()
                    else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                }, enabled = canRecord) {
                    Icon(Icons.Filled.Mic, stringResource(R.string.voice_record), tint = if (canRecord) Turquoise else MutedText)
                }
            } else IconButton(onClick = { onSend(text); field = TextFieldValue("") }, enabled = connected) {
                Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.send), tint = if (connected) Turquoise else MutedText)
            }
        }
        if (emojis) AndroidView(
            factory = { ctx ->
                EmojiPickerView(ctx).apply {
                    setOnEmojiPickedListener { field = insertAtCursor(field, it.emoji, Messages.MAX_BODY) }
                }
            },
            modifier = Modifier.fillMaxWidth().height(300.dp),
        )
    }
    if (confirmBlock) AlertDialog(
        onDismissRequest = { confirmBlock = false },
        title = { Text(stringResource(R.string.block_extension)) },
        text = { Text(stringResource(R.string.block_confirm, peer)) },
        confirmButton = { TextButton(onClick = { confirmBlock = false; onBlock() }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = { confirmBlock = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun wizzLabel(m: TextMessage, name: String) = Messages.wizzText(m,
    if (m.outgoing) stringResource(R.string.wizz_sent) else stringResource(R.string.wizz_received, name))

@Composable
private fun Bubble(m: TextMessage, name: String, onResend: (TextMessage) -> Unit, domain: String) {
    val failed = m.status == MsgStatus.FAILED
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (m.outgoing) Alignment.End else Alignment.Start) {
        val shape = Modifier.widthIn(max = 320.dp)
            .background(if (m.outgoing) Turquoise.copy(alpha = 0.25f) else SurfaceBlue, RoundedCornerShape(12.dp))
        if (m.wizz) Text(wizzLabel(m, name), shape.padding(horizontal = 12.dp, vertical = 8.dp), fontStyle = FontStyle.Italic)
        else if (Messages.isVoice(m.body, domain)) VoicePlayer(m.body, shape.padding(end = 12.dp))
        else Text(m.body, shape.padding(horizontal = 12.dp, vertical = 8.dp))
        val status = if (m.outgoing) statusLabel(m.status) else null
        Text(
            listOfNotNull(shortTime(m.time), status).joinToString(" · "),
            Modifier.then(if (failed) Modifier.clickable { onResend(m) } else Modifier).padding(horizontal = 4.dp),
            color = if (failed) StatusBusy else MutedText,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

/** Lecteur d'un message vocal : téléchargé seulement quand on appuie sur Lecture. */
@Composable
private fun VoicePlayer(url: String, modifier: Modifier) {
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var position by remember { mutableIntStateOf(0) }
    var duration by remember { mutableIntStateOf(0) }
    DisposableEffect(url) { onDispose { player?.release(); player = null } }
    LaunchedEffect(playing) { while (playing) { position = player?.currentPosition ?: 0; delay(250) } }
    fun fail(mp: MediaPlayer) { mp.release(); player = null; playing = false; loading = false; failed = true }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = {
            val p = player
            when {
                p == null -> {
                    failed = false; loading = true
                    val mp = MediaPlayer()
                    player = mp
                    try {
                        mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                        mp.setDataSource(url)
                        mp.setOnPreparedListener { duration = it.duration; loading = false; it.start(); playing = true }
                        mp.setOnCompletionListener { playing = false; position = 0; it.seekTo(0) }
                        mp.setOnErrorListener { e, _, _ -> fail(e); true }
                        mp.prepareAsync()
                    } catch (e: Exception) { fail(mp) }
                }
                playing -> { p.pause(); playing = false }
                !loading -> { p.start(); playing = true }
            }
        }) {
            Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                stringResource(if (playing) R.string.voice_pause else R.string.voice_play), tint = Turquoise)
        }
        val time = if (duration > 0) " · " + formatDuration((if (playing || position > 0) position else duration) / 1000L) else ""
        Text(if (failed) stringResource(R.string.voice_play_failed) else stringResource(R.string.voice_message) + time,
            color = if (failed) StatusBusy else Color.Unspecified)
    }
}

@Composable
private fun statusLabel(s: MsgStatus): String = stringResource(
    when (s) {
        MsgStatus.SENDING -> R.string.status_sending
        MsgStatus.SENT -> R.string.status_sent
        MsgStatus.DELIVERED -> R.string.status_delivered
        MsgStatus.READ -> R.string.status_read
        MsgStatus.FAILED, MsgStatus.RECEIVED -> R.string.status_failed
    }
)

private fun shortTime(t: Long): String =
    DateUtils.formatSameDayTime(t, System.currentTimeMillis(), DateFormat.SHORT, DateFormat.SHORT).toString()
