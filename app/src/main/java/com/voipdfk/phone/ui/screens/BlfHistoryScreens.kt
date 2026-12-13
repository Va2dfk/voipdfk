package com.voipdfk.phone.ui.screens

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Radio
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voipdfk.phone.R
import com.voipdfk.phone.data.Contact
import com.voipdfk.phone.data.HistoryEntry
import com.voipdfk.phone.data.HistoryType
import com.voipdfk.phone.data.QuickDial
import com.voipdfk.phone.data.QuickDialGroup
import com.voipdfk.phone.data.QuickDials
import com.voipdfk.phone.sip.BlfState
import com.voipdfk.phone.ui.components.StatusDot
import com.voipdfk.phone.ui.components.blfColor
import com.voipdfk.phone.ui.components.blfLabel
import com.voipdfk.phone.ui.theme.StatusBusy
import com.voipdfk.phone.ui.theme.Turquoise
import java.text.DateFormat
import java.util.Date

@Composable
fun BlfScreen(
    selection: List<String>,
    contacts: List<Contact>,
    states: Map<String, BlfState>,
    quickDials: List<QuickDial>,
    onCall: (String) -> Unit,
    onSaveQuickDial: (old: QuickDial?, new: QuickDial?) -> Unit,
    ringtones: Map<String, String>,
    onSetRingtone: (ext: String, uri: String?) -> Unit,
    onMessage: (String) -> Unit,
) {
    val byExt = contacts.associateBy { it.entry.extension }
    // Extension dont on choisit la sonnerie (gardée pendant le sélecteur d'Android).
    var pickingFor by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val ext = pickingFor ?: return@rememberLauncherForActivityResult
        pickingFor = null
        if (r.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        @Suppress("DEPRECATION")
        val picked = r.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        // « Par défaut » = sonnerie du téléphone : on retire le choix plutôt que de figer l'URI par défaut.
        onSetRingtone(ext, picked?.takeIf { it != Settings.System.DEFAULT_RINGTONE_URI }?.toString())
    }
    val pickTitle = stringResource(R.string.ringtone_for)
    fun pickRingtone(ext: String) {
        pickingFor = ext
        picker.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, ringtones[ext]?.let(Uri::parse) ?: Settings.System.DEFAULT_RINGTONE_URI)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "$pickTitle $ext"))
    }
    var editing by remember { mutableStateOf<Pair<QuickDialGroup, QuickDial?>?>(null) }
    var editGroup by remember { mutableStateOf<QuickDialGroup?>(null) }
    LazyVerticalGrid(
        GridCells.Fixed(2), Modifier.fillMaxSize().padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(2) }) {
            Text(stringResource(R.string.blf_title, selection.size), style = MaterialTheme.typography.titleMedium)
        }
        if (selection.isEmpty()) item(span = { GridItemSpan(2) }) { Text(stringResource(R.string.blf_empty)) }
        items(selection, key = { it }) { ext ->
            val c = byExt[ext]
            val st = states[ext] ?: BlfState.UNKNOWN
            Card(
                onClick = { onCall(ext) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(ext, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        // Note pleine (turquoise) = sonnerie personnalisée ; contour = sonnerie du téléphone.
                        IconButton(onClick = { pickRingtone(ext) }, Modifier.size(32.dp)) {
                            if (ext in ringtones) Icon(Icons.Filled.MusicNote, stringResource(R.string.ringtone), tint = Turquoise)
                            else Icon(Icons.Outlined.MusicNote, stringResource(R.string.ringtone))
                        }
                        IconButton(onClick = { onMessage(ext) }, Modifier.size(32.dp)) {
                            Icon(Icons.AutoMirrored.Filled.Chat, stringResource(R.string.write_message))
                        }
                        Icon(Icons.Filled.Call, stringResource(R.string.call), tint = Turquoise)
                    }
                    Text(c?.entry?.callsign ?: "", color = Turquoise)
                    Text(c?.displayName ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(blfColor(st))
                        Spacer(Modifier.width(6.dp))
                        Text(blfLabel(st), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        QuickDialGroup.entries.forEach { group ->
            item(span = { GridItemSpan(2) }, key = "head" + group.name) {
                Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(group.title), style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f))
                    IconButton(onClick = { editing = group to null }) {
                        Icon(Icons.Filled.Add, stringResource(R.string.quick_add))
                    }
                    val editMode = editGroup == group
                    IconButton(onClick = { editGroup = if (editMode) null else group }) {
                        if (editMode) Icon(Icons.Filled.Check, stringResource(R.string.quick_done), tint = Turquoise)
                        else Icon(Icons.Filled.Edit, stringResource(R.string.quick_edit))
                    }
                }
            }
            items(quickDials.filter { it.group == group }) { q ->
                // En mode modification (crayon de l'en-tête), toucher la salle l'ouvre au lieu de l'appeler.
                val editMode = editGroup == group
                Card(onClick = { if (editMode) editing = group to q else onCall(q.number) }) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(group.icon(), null, tint = Turquoise)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
                            Text(q.number, fontWeight = FontWeight.Bold)
                            quickDialLabel(q)?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 2,
                                    overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (editMode) Icon(Icons.Filled.Edit, stringResource(R.string.quick_edit), tint = Turquoise)
                    }
                }
            }
        }
    }
    editing?.let { (group, q) ->
        QuickDialDialog(group, q, onDismiss = { editing = null }) { new ->
            onSaveQuickDial(q, new)
            editing = null
        }
    }
}

private fun QuickDialGroup.icon() = when (this) {
    QuickDialGroup.CONFERENCE -> Icons.Filled.Groups
    QuickDialGroup.ALLSTAR -> Icons.Filled.CellTower
    QuickDialGroup.RADIO -> Icons.Filled.Radio
}

@Composable
private fun quickDialLabel(q: QuickDial): String? =
    q.label.ifBlank { null } ?: QuickDials.defaultLabels[q.number]?.let { stringResource(it) }

/** Ajout ([initial] null) ou modification/suppression d'un numéro rapide ; onSave(null) = supprimer. */
@Composable
private fun QuickDialDialog(
    group: QuickDialGroup,
    initial: QuickDial?,
    onDismiss: () -> Unit,
    onSave: (QuickDial?) -> Unit,
) {
    var number by rememberSaveable { mutableStateOf(initial?.number ?: "") }
    val shownLabel = initial?.let { quickDialLabel(it) } ?: ""
    var label by rememberSaveable { mutableStateOf(shownLabel) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(group.title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    number, { number = QuickDials.cleanNumber(it).take(20) }, singleLine = true,
                    label = { Text(stringResource(R.string.quick_number)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )
                OutlinedTextField(
                    label, { label = it.take(40) }, singleLine = true,
                    label = { Text(stringResource(R.string.quick_label)) },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(QuickDial(group, number, label.trim())) }, enabled = number.isNotEmpty()) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = {
            Row {
                if (initial != null) TextButton(onClick = { onSave(null) }) {
                    Text(stringResource(R.string.quick_delete), color = StatusBusy)
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

@Composable
fun HistoryScreen(history: List<HistoryEntry>, onCall: (String) -> Unit, onClear: () -> Unit) {
    val fmt = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
    Column(Modifier.fillMaxSize()) {
        if (history.isEmpty()) Text(stringResource(R.string.history_empty), Modifier.padding(24.dp))
        else TextButton(onClick = onClear, modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(R.string.history_clear))
        }
        LazyColumn {
            items(history) { h ->
                val (icon, label) = when (h.type) {
                    HistoryType.INCOMING -> Icons.AutoMirrored.Filled.CallReceived to R.string.history_incoming
                    HistoryType.OUTGOING -> Icons.AutoMirrored.Filled.CallMade to R.string.history_outgoing
                    HistoryType.MISSED -> Icons.AutoMirrored.Filled.CallMissed to R.string.history_missed
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, stringResource(label), tint = if (h.type == HistoryType.MISSED) StatusBusy else Turquoise)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(h.name ?: h.number, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${h.number} · ${fmt.format(Date(h.startedAtMillis))} · ${formatDuration(h.durationSeconds)}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    IconButton(onClick = { onCall(h.number) }) { Icon(Icons.Filled.Call, stringResource(R.string.call)) }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}
