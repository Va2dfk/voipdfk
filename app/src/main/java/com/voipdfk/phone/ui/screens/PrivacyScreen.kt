package com.voipdfk.phone.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.voipdfk.phone.R
import com.voipdfk.phone.ui.theme.StatusRinging
import com.voipdfk.phone.ui.theme.Turquoise

/** Adresse officielle : la présentation intégrée n'en est qu'un résumé. */
private const val PRIVACY_URL = "https://voipdfk.com/confidentialite-android.php"

/**
 * Résumé intégré (hors ligne, FR/EN) de la politique de confidentialité publiée.
 * Le texte vit dans strings.xml : à mettre à jour en même temps que la page web.
 */
@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    fun open(intent: Intent) = try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.privacy_no_app, Toast.LENGTH_LONG).show()
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.privacy_back))
            }
            Text(stringResource(R.string.privacy_title), style = MaterialTheme.typography.titleLarge)
        }
        Column(
            // Largeur bornée pour la lecture sur tablette ; défilement pour les petits écrans.
            Modifier.fillMaxSize().wrapContentWidth().widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PolicyCard(Icons.Filled.Shield, R.string.privacy_brief_title, R.string.privacy_brief, highlight = true)
            PolicyCard(Icons.Filled.Key, R.string.privacy_sip_title, R.string.privacy_sip)
            PolicyCard(Icons.Filled.Mic, R.string.privacy_voice_title, R.string.privacy_voice)
            PolicyCard(Icons.AutoMirrored.Filled.Chat, R.string.privacy_messages_title, R.string.privacy_messages)
            PolicyCard(Icons.Filled.Contacts, R.string.privacy_directory_title, R.string.privacy_directory)
            PolicyCard(Icons.Filled.Lock, R.string.privacy_security_title, R.string.privacy_security) {
                Text(
                    stringResource(R.string.privacy_security_warning),
                    color = StatusRinging, style = MaterialTheme.typography.bodyMedium,
                )
            }
            PolicyCard(Icons.Filled.DeleteOutline, R.string.privacy_data_title, R.string.privacy_data)

            Button(onClick = { open(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_URL))) }, Modifier.fillMaxWidth()) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.privacy_open_full))
            }
            Text(
                stringResource(R.string.privacy_updated),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 16.dp),
            )
        }
    }
}

@Composable
private fun PolicyCard(
    icon: ImageVector,
    @StringRes title: Int,
    @StringRes body: Int,
    highlight: Boolean = false,
    extra: @Composable () -> Unit = {},
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = if (highlight) BorderStroke(1.dp, Turquoise) else null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = Turquoise, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            // Puces « • » avec retrait suspendu, lisible sur petit écran.
            stringResource(body).lines().forEach { line ->
                if (line.startsWith("• ")) Row {
                    Text("•", color = Turquoise, modifier = Modifier.width(14.dp))
                    Text(line.removePrefix("• "), style = MaterialTheme.typography.bodyMedium)
                } else Text(line, style = MaterialTheme.typography.bodyMedium)
            }
            extra()
        }
    }
}
