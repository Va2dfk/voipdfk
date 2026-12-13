package com.voipdfk.phone.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.unit.dp
import com.voipdfk.phone.R
import com.voipdfk.phone.blf.BlfLimits
import com.voipdfk.phone.contacts.SyncResult
import com.voipdfk.phone.data.Contact
import com.voipdfk.phone.ui.theme.StatusBusy
import com.voipdfk.phone.ui.theme.StatusRinging
import com.voipdfk.phone.ui.theme.Turquoise

@Composable
fun DirectoryScreen(
    contacts: List<Contact>,
    syncing: Boolean,
    syncStatus: SyncResult?,
    blfCount: Int,
    onRefresh: () -> Unit,
    onCall: (String) -> Unit,
    onMessage: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onToggleBlf: (String) -> Unit,
    onSetAlias: (String, String?) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var favOnly by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Contact?>(null) }
    val q = query.trim().lowercase()
    val shown = contacts.filter { c ->
        (!favOnly || c.favorite) && (q.isEmpty() || listOf(c.displayName, c.entry.name, c.entry.callsign, c.entry.extension)
            .any { it.lowercase().contains(q) })
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                query, { query = it }, singleLine = true, modifier = Modifier.weight(1f),
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                placeholder = { Text(stringResource(R.string.search)) },
            )
            IconButton(onClick = onRefresh, enabled = !syncing) {
                Icon(Icons.Filled.Refresh, stringResource(R.string.refresh))
            }
        }
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(favOnly, { favOnly = !favOnly }, label = { Text(stringResource(R.string.favorites_only)) })
            Text(
                "  " + stringResource(R.string.blf_title, blfCount),
                color = if (blfCount >= BlfLimits.MAX) StatusRinging else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        if (syncing) LinearProgressIndicator(Modifier.fillMaxWidth())
        when (syncStatus) {
            is SyncResult.Ok -> Text(
                stringResource(R.string.directory_synced, syncStatus.count, syncStatus.source),
                Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.labelSmall,
            )
            is SyncResult.Failed, SyncResult.Empty -> Text(
                stringResource(
                    R.string.directory_failed,
                    when (syncStatus) {
                        is SyncResult.Failed -> syncStatus.message ?: stringResource(R.string.error_network)
                        else -> stringResource(R.string.directory_empty_result)
                    },
                ),
                Modifier.padding(horizontal = 16.dp), color = StatusBusy, style = MaterialTheme.typography.labelSmall,
            )
            null -> Unit
        }
        if (contacts.isEmpty() && !syncing) {
            Text(stringResource(R.string.directory_empty), Modifier.padding(24.dp))
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(shown, key = { it.entry.extension }) { c ->
                Row(
                    Modifier.fillMaxWidth().clickable { editing = c }.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = c.blf,
                        onCheckedChange = { onToggleBlf(c.entry.extension) },
                        enabled = c.blf || blfCount < BlfLimits.MAX,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(c.displayName, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${c.entry.extension} · ${c.entry.callsign}",
                            color = Turquoise, style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    IconButton(onClick = { onToggleFavorite(c.entry.extension) }) {
                        Icon(if (c.favorite) Icons.Filled.Star else Icons.Filled.StarBorder, stringResource(R.string.favorites_only))
                    }
                    IconButton(onClick = { onMessage(c.entry.extension) }) {
                        Icon(Icons.AutoMirrored.Filled.Chat, stringResource(R.string.write_message))
                    }
                    IconButton(onClick = { onCall(c.entry.extension) }) {
                        Icon(Icons.Filled.Call, stringResource(R.string.call))
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        }
    }

    editing?.let { c ->
        var alias by remember(c) { mutableStateOf(c.alias.orEmpty()) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("${c.entry.extension} · ${c.entry.name}") },
            text = {
                OutlinedTextField(
                    alias, { alias = it.take(40) }, singleLine = true,
                    label = { Text(stringResource(R.string.alias)) },
                    supportingText = { Text(stringResource(R.string.alias_hint)) },
                )
            },
            confirmButton = {
                TextButton(onClick = { onSetAlias(c.entry.extension, alias); editing = null }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
