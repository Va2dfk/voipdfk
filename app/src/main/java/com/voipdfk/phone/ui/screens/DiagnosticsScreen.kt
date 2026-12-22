package com.voipdfk.phone.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voipdfk.phone.R
import com.voipdfk.phone.VoipDfkApp
import com.voipdfk.phone.diag.DiagnosticLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Journal de diagnostic : à lire ou copier pour signaler un problème ; rien n'est envoyé automatiquement. */
@Composable
fun DiagnosticsScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var report by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(refresh) {
        report = null
        report = withContext(Dispatchers.IO) { DiagnosticLog.report(context, (context.applicationContext as VoipDfkApp).container.chat.state.value) }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.privacy_back)) }
            Text(stringResource(R.string.diag_title), style = MaterialTheme.typography.titleLarge)
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val text = report ?: return@Button
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("VoipDFK", text))
                // Android 13+ confirme déjà la copie.
                if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, R.string.diag_copied, Toast.LENGTH_SHORT).show()
            }, enabled = report != null) { Text(stringResource(R.string.diag_copy)) }
            OutlinedButton(onClick = { refresh++ }) { Text(stringResource(R.string.refresh)) }
        }
        Text(
            stringResource(R.string.diag_summary), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp, 8.dp),
        )
        SelectionContainer(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text(report ?: stringResource(R.string.diag_loading), fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 14.sp)
        }
    }
}
