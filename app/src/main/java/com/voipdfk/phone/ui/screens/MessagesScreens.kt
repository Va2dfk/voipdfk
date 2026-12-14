package com.voipdfk.phone.ui.screens

import androidx.compose.foundation.layout.height
import androidx.emoji2.emojipicker.EmojiPickerView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.filled.Keyboard
import androidx.activity.compose.BackHandler
import android.text.format.DateUtils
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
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
                            Text(conv.last.body, maxLines = 1, overflow = TextOverflow.Ellipsis,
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
    onSend: (String) -> Unit,
    onTyping: (Boolean) -> Unit,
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
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("")) }
    val text = field.text
    // « écrit » à la frappe, « a arrêté » après TYPING_PAUSE_MS sans frappe, champ vidé ou écran quitté.
    LaunchedEffect(text) {
        if (text.isBlank()) onTyping(false) else { onTyping(true); delay(TYPING_PAUSE_MS); onTyping(false) }
    }
    DisposableEffect(peer) { onDispose { onTyping(false) } }
    var emojis by rememberSaveable { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    BackHandler(emojis) { emojis = false }
    var menu by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().consumeWindowInsets(WindowInsets.navigationBars).imePadding()) {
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
            items(messages.asReversed(), key = { it.id }) { m -> Bubble(m, onResend) }
        }
        if (typing) Text(stringResource(R.string.typing, title.name), Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            color = Turquoise, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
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
            val canSend = text.isNotBlank() && state == ChatState.Connected
            IconButton(onClick = { onSend(text); field = TextFieldValue("") }, enabled = canSend) {
                Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.send), tint = if (canSend) Turquoise else MutedText)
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
private fun Bubble(m: TextMessage, onResend: (TextMessage) -> Unit) {
    val failed = m.status == MsgStatus.FAILED
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (m.outgoing) Alignment.End else Alignment.Start) {
        Text(
            m.body,
            Modifier.widthIn(max = 320.dp)
                .background(if (m.outgoing) Turquoise.copy(alpha = 0.25f) else SurfaceBlue, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
        )
        val status = if (m.outgoing) statusLabel(m.status) else null
        Text(
            listOfNotNull(shortTime(m.time), status).joinToString(" · "),
            Modifier.then(if (failed) Modifier.clickable { onResend(m) } else Modifier).padding(horizontal = 4.dp),
            color = if (failed) StatusBusy else MutedText,
            style = MaterialTheme.typography.labelSmall,
        )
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
