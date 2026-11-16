package com.voipdfk.phone.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.voipdfk.phone.BuildConfig
import com.voipdfk.phone.R
import com.voipdfk.phone.ui.theme.StatusBusy
import com.voipdfk.phone.update.UpdateUi

/** Fenêtre de mise à jour : proposition → téléchargement → installation (confirmée par Android). */
@Composable
fun UpdateDialog(ui: UpdateUi, onUpdate: () -> Unit, onInstall: () -> Unit, onDismiss: () -> Unit) {
    val downloading = ui is UpdateUi.Downloading
    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        properties = DialogProperties(dismissOnClickOutside = !downloading),
        title = { Text(stringResource(R.string.update_title)) },
        text = {
            Column {
                Text(stringResource(R.string.update_message, ui.info.versionName, BuildConfig.VERSION_NAME))
                if (ui.info.notes.isNotBlank()) Text(ui.info.notes, Modifier.padding(top = 8.dp))
                when (ui) {
                    is UpdateUi.Downloading -> {
                        val p = ui.progress
                        Text(
                            if (p >= 0) stringResource(R.string.update_downloading, (p * 100).toInt())
                            else stringResource(R.string.update_downloading_unknown),
                            Modifier.padding(top = 16.dp),
                        )
                        if (p >= 0) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                        else LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                    }
                    is UpdateUi.Ready -> {
                        Text(stringResource(R.string.update_ready), Modifier.padding(top = 16.dp))
                        Text(
                            stringResource(R.string.update_permission_hint), Modifier.padding(top = 8.dp),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    is UpdateUi.Failed -> Text(
                        stringResource(
                            R.string.update_failed,
                            if (ui.corrupted) stringResource(R.string.update_corrupted)
                            else ui.message ?: stringResource(R.string.error_network),
                        ),
                        Modifier.padding(top = 16.dp), color = StatusBusy,
                    )
                    is UpdateUi.Available -> Unit
                }
            }
        },
        confirmButton = {
            when (ui) {
                is UpdateUi.Available -> TextButton(onClick = onUpdate) { Text(stringResource(R.string.update_download)) }
                is UpdateUi.Failed -> TextButton(onClick = onUpdate) { Text(stringResource(R.string.update_retry)) }
                is UpdateUi.Ready -> TextButton(onClick = onInstall) { Text(stringResource(R.string.update_install)) }
                is UpdateUi.Downloading -> Unit
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(if (downloading) R.string.cancel_download else R.string.update_later))
            }
        },
    )
}
