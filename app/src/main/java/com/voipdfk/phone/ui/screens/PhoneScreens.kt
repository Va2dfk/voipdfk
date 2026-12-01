package com.voipdfk.phone.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import com.voipdfk.phone.sip.VOICEMAIL_NUMBER
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhoneForwarded
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voipdfk.phone.R
import com.voipdfk.phone.sip.AudioRoute
import com.voipdfk.phone.sip.CallInfo
import com.voipdfk.phone.sip.CallStatus
import com.voipdfk.phone.ui.theme.NightBlue
import com.voipdfk.phone.ui.theme.StatusAvailable
import com.voipdfk.phone.ui.theme.StatusBusy
import com.voipdfk.phone.ui.theme.Turquoise
import kotlinx.coroutines.delay

private val KEYS = listOf("123", "456", "789", "*0#").map { it.toList() }

/** Garde seulement ce qui se compose (chiffres, * # +), 20 caractères max : « 514-555 1234 » collé → « 5145551234 ». */
fun dialable(text: String): String = text.filter { it.isDigit() || it in "*#+" }.take(20)

@Composable
fun Keypad(onKey: (Char) -> Unit, modifier: Modifier = Modifier) {
    // Largeur bornée (tablettes) et hauteur des touches réduite si l'écran est court (radios Inrico, etc.) :
    // l'appelant donne au clavier l'espace restant avec weight(fill = false).
    BoxWithConstraints(Modifier.widthIn(max = 360.dp).then(modifier)) {
        val gap = if (maxHeight < 320.dp) 6.dp else 10.dp
        val byWidth = (maxWidth - gap * 2) / 3 / 1.6f
        val keyHeight = if (maxHeight == Dp.Infinity) byWidth else minOf(byWidth, (maxHeight - gap * 3) / 4)
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            KEYS.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { key ->
                        Surface(
                            onClick = { onKey(key) },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.weight(1f).height(keyHeight),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(key.toString(), fontSize = if (keyHeight < 48.dp) 20.sp else 28.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Petit écran (radios Android, vieux téléphones) : marges et boutons réduits. */
@Composable
fun isCompactHeight() = LocalConfiguration.current.screenHeightDp < 560

@Composable
fun DialerScreen(
    onCall: (String) -> Unit,
    voicemail: Int?,
    canSimulateIncoming: Boolean,
    onSimulateIncoming: () -> Unit,
) {
    var number by rememberSaveable { mutableStateOf("") }
    val compact = isCompactHeight()
    Column(
        Modifier.fillMaxSize().padding(if (compact) 8.dp else 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 16.dp),
    ) {
        val callButton = @Composable {
            FilledIconButton(
                onClick = { onCall(number) }, enabled = number.isNotEmpty(),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = StatusAvailable),
                modifier = Modifier.size(if (compact) 44.dp else 72.dp),
            ) { Icon(Icons.Filled.Call, stringResource(R.string.call), Modifier.size(if (compact) 22.dp else 32.dp)) }
        }
        // Messagerie vocale (*97), avec le nombre de nouveaux messages signalé par le serveur.
        val voicemailButton = @Composable {
            IconButton(onClick = { onCall(VOICEMAIL_NUMBER) }) {
                BadgedBox(badge = { if ((voicemail ?: 0) > 0) Badge { Text(voicemail.toString()) } }) {
                    Icon(Icons.Filled.Voicemail, stringResource(R.string.voicemail), tint = Turquoise)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Champ éditable : clavier du téléphone ou appui long → Coller ; le clavier de l'app reste utilisable.
            val size = if (compact) 24.sp else 36.sp
            BasicTextField(
                value = number,
                onValueChange = { number = dialable(it) },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = size, textAlign = TextAlign.Center),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                cursorBrush = SolidColor(Turquoise),
                modifier = Modifier.weight(1f),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.Center) {
                        if (number.isEmpty()) Text(
                            stringResource(R.string.dial_hint), fontSize = size, textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(),
                        )
                        field()
                    }
                },
            )
            if (number.isNotEmpty()) IconButton(onClick = { number = number.dropLast(1) }) {
                Icon(Icons.AutoMirrored.Filled.Backspace, stringResource(R.string.erase))
            }
            // Petit écran : bouton Appeler sur la ligne du numéro pour laisser la hauteur au clavier.
            if (compact) { voicemailButton(); callButton() }
        }
        Keypad({ number = dialable(number + it) },Modifier.fillMaxWidth().weight(1f, fill = false))
        // Bouton Appeler centré, messagerie à sa gauche (l'espace à droite équilibre la rangée).
        if (!compact) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            voicemailButton()
            callButton()
            Spacer(Modifier.size(48.dp))
        }
        if (canSimulateIncoming) TextButton(onClick = onSimulateIncoming) {
            Text(stringResource(R.string.simulate_incoming))
        }
    }
}

@Composable
fun IncomingCallScreen(call: CallInfo, onAnswer: () -> Unit, onDecline: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(48.dp))
            Text(stringResource(R.string.incoming_call), color = Turquoise)
            Spacer(Modifier.height(16.dp))
            Text(call.remoteName ?: call.remoteNumber, fontSize = 32.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(call.remoteNumber, fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RoundAction(Icons.Filled.CallEnd, stringResource(R.string.decline), StatusBusy, onDecline)
            RoundAction(Icons.Filled.Call, stringResource(R.string.answer), StatusAvailable, onAnswer)
        }
    }
}

@Composable
fun InCallScreen(
    call: CallInfo,
    onHangup: () -> Unit,
    onMute: () -> Unit,
    onHold: () -> Unit,
    onRoute: (AudioRoute) -> Unit,
    onDtmf: (Char) -> Unit,
    onTransfer: (String) -> Unit,
) {
    var showKeypad by remember { mutableStateOf(false) }
    var showTransfer by remember { mutableStateOf(false) }
    var dtmfShown by remember { mutableStateOf("") }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(call.status) { while (true) { now = System.currentTimeMillis(); delay(1000) } }

    val status = when (call.status) {
        CallStatus.CALLING -> stringResource(R.string.calling)
        CallStatus.ON_HOLD -> stringResource(R.string.on_hold)
        else -> call.connectedAtMillis?.let { formatDuration((now - it) / 1000) } ?: ""
    }

    val compact = isCompactHeight()
    Column(
        Modifier.fillMaxSize().padding(if (compact) 8.dp else 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (!compact) Spacer(Modifier.height(32.dp))
            Text(call.remoteName ?: call.remoteNumber, fontSize = if (compact) 22.sp else 30.sp, fontWeight = FontWeight.Bold)
            if (call.remoteName != null) Text(call.remoteNumber, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(status, color = Turquoise)
            if (dtmfShown.isNotEmpty()) Text(dtmfShown, fontSize = 22.sp)
        }
        if (showKeypad) {
            Keypad({ dtmfShown += it; onDtmf(it) }, Modifier.fillMaxWidth().weight(1f, fill = false).padding(vertical = 4.dp))
        } else {
            val connected = call.status == CallStatus.CONNECTED || call.status == CallStatus.ON_HOLD
            Column(Modifier.widthIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Toggle(if (call.muted) Icons.Filled.MicOff else Icons.Filled.Mic, stringResource(R.string.mute), call.muted, onClick = onMute)
                    Toggle(Icons.AutoMirrored.Filled.VolumeUp, stringResource(R.string.speaker), call.audioRoute == AudioRoute.SPEAKER) {
                        onRoute(if (call.audioRoute == AudioRoute.SPEAKER) AudioRoute.EARPIECE else AudioRoute.SPEAKER)
                    }
                    Toggle(Icons.Filled.Bluetooth, stringResource(R.string.bluetooth), call.audioRoute == AudioRoute.BLUETOOTH) {
                        onRoute(if (call.audioRoute == AudioRoute.BLUETOOTH) AudioRoute.EARPIECE else AudioRoute.BLUETOOTH)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Toggle(Icons.Filled.Pause, stringResource(R.string.hold), call.status == CallStatus.ON_HOLD, enabled = connected, onClick = onHold)
                    Toggle(Icons.Filled.PhoneForwarded, stringResource(R.string.transfer), false, enabled = connected) { showTransfer = true }
                    Toggle(Icons.Filled.Dialpad, stringResource(R.string.keypad), false) { showKeypad = true }
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (showKeypad) TextButton(onClick = { showKeypad = false }) { Text(stringResource(R.string.cancel)) }
            RoundAction(Icons.Filled.CallEnd, stringResource(R.string.hangup), StatusBusy, onHangup)
        }
    }

    if (showTransfer) {
        var target by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTransfer = false },
            title = { Text(stringResource(R.string.transfer_to)) },
            text = {
                OutlinedTextField(target, { v -> target = v.filter { it.isDigit() } }, singleLine = true,
                    label = { Text(stringResource(R.string.dial_hint)) })
            },
            confirmButton = {
                TextButton(enabled = target.isNotEmpty(), onClick = { showTransfer = false; onTransfer(target) }) {
                    Text(stringResource(R.string.transfer))
                }
            },
            dismissButton = { TextButton(onClick = { showTransfer = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun Toggle(icon: ImageVector, label: String, active: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledIconButton(
            onClick = onClick, enabled = enabled, modifier = Modifier.size(if (isCompactHeight()) 44.dp else 64.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = if (active) Turquoise else MaterialTheme.colorScheme.surface,
                contentColor = if (active) NightBlue else Color.White,
            ),
        ) { Icon(icon, label) }
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun RoundAction(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledIconButton(
            onClick = onClick, modifier = Modifier.size(if (isCompactHeight()) 56.dp else 76.dp),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = color, contentColor = Color.White),
        ) { Icon(icon, label, Modifier.size(34.dp)) }
        Text(label)
    }
}

fun formatDuration(seconds: Long): String = "%d:%02d".format(seconds / 60, seconds % 60)

