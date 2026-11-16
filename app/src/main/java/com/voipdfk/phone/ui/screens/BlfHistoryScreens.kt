package com.voipdfk.phone.ui.screens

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
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voipdfk.phone.R
import com.voipdfk.phone.data.Contact
import com.voipdfk.phone.data.HistoryEntry
import com.voipdfk.phone.data.HistoryType
import com.voipdfk.phone.data.VoipDfkConferences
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
    onCall: (String) -> Unit,
) {
    val byExt = contacts.associateBy { it.entry.extension }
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
        item(span = { GridItemSpan(2) }) {
            Text(stringResource(R.string.conferences), style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp))
        }
        items(VoipDfkConferences.all, key = { "conf" + it.number }) { conf ->
            Card(onClick = { onCall(conf.number) }) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Groups, null, tint = Turquoise)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(conf.number, fontWeight = FontWeight.Bold)
                        Text(stringResource(conf.labelRes), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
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
