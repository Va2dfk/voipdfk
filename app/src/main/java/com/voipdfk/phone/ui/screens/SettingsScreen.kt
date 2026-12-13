package com.voipdfk.phone.ui.screens

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.os.Build
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.voipdfk.phone.BuildConfig
import com.voipdfk.phone.R
import com.voipdfk.phone.data.UserSettings
import com.voipdfk.phone.sip.RegistrationState
import com.voipdfk.phone.ui.components.LanguagePicker
import com.voipdfk.phone.ui.components.registrationColor
import com.voipdfk.phone.ui.components.registrationLabel
import com.voipdfk.phone.ui.theme.StatusBusy
import com.voipdfk.phone.ui.theme.StatusRinging
import com.voipdfk.phone.ui.theme.Turquoise
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import java.text.DateFormat
import java.util.Date

@Composable
fun SettingsScreen(
    extension: String?,
    state: RegistrationState,
    settings: UserSettings,
    blfCount: Int,
    lastSync: Long,
    syncing: Boolean,
    onSync: () -> Unit,
    onUpdate: ((UserSettings) -> UserSettings) -> Unit,
    onDemoModeChange: (Boolean) -> Unit,
    onLogout: () -> Unit,
    onLogin: () -> Unit,
    onForget: () -> Unit,
    onPrivacy: () -> Unit,
    onDiagnostics: () -> Unit,
) {
    var confirmForget by remember { mutableStateOf(false) }
    var advanced by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Section(stringResource(R.string.settings_account))
        Info(stringResource(R.string.settings_extension), extension ?: stringResource(R.string.none))
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Text(stringResource(R.string.settings_state), Modifier.weight(1f))
            Text(registrationLabel(state), Modifier.weight(1.5f), color = registrationColor(state))
        }
        Info(stringResource(R.string.settings_version), BuildConfig.VERSION_NAME)
        SwitchRow(stringResource(R.string.login_auto), settings.autoConnect, enabled = settings.rememberCredentials) { v ->
            onUpdate { it.copy(autoConnect = v) }
        }
        SwitchRow(stringResource(R.string.settings_notifications), settings.notifications) { v ->
            onUpdate { it.copy(notifications = v) }
        }
        BatteryRow()
        FullScreenRow()
        LanguageRow()
        HorizontalDivider(Modifier.padding(vertical = 8.dp))

        Info(stringResource(R.string.settings_blf), stringResource(R.string.settings_blf_summary, blfCount))
        Info(
            stringResource(R.string.settings_directory),
            stringResource(
                R.string.settings_last_sync,
                if (lastSync == 0L) stringResource(R.string.settings_never)
                else DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(lastSync)),
            ),
        )
        OutlinedButton(onClick = onSync, enabled = !syncing) { Text(stringResource(R.string.refresh)) }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))

        val online = state == RegistrationState.Registered || state == RegistrationState.Registering
        Button(onClick = if (online) onLogout else onLogin, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(if (online) R.string.settings_logout else R.string.login_button))
        }
        OutlinedButton(
            onClick = { confirmForget = true }, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusBusy),
        ) { Text(stringResource(R.string.settings_forget)) }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))

        Row(
            Modifier.fillMaxWidth().clickable(onClick = onPrivacy).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.PrivacyTip, null, tint = Turquoise)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(stringResource(R.string.privacy_title), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.privacy_settings_summary),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
        }
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onDiagnostics).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.BugReport, null, tint = Turquoise)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(stringResource(R.string.diag_title), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.diag_settings_summary),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))

        Row(
            Modifier.fillMaxWidth().clickable { advanced = !advanced }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.settings_advanced), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Icon(if (advanced) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null)
        }
        if (advanced) {
            Info(
                stringResource(R.string.settings_voipdfk_domain),
                BuildConfig.SIP_DOMAIN.ifBlank { stringResource(R.string.settings_not_configured) },
            )
            Info(stringResource(R.string.settings_port_transport), "${BuildConfig.SIP_PORT} / ${BuildConfig.SIP_TRANSPORT}")
            Text(
                stringResource(R.string.settings_transport_warning, BuildConfig.SIP_TRANSPORT),
                color = StatusRinging, style = MaterialTheme.typography.bodySmall,
            )
            var domain by remember { mutableStateOf(settings.sipDomainOverride) }
            var port by remember { mutableStateOf(if (settings.sipPortOverride > 0) settings.sipPortOverride.toString() else "") }
            var xmppDomain by remember { mutableStateOf(settings.xmppDomainOverride) }
            var xmppPort by remember { mutableStateOf(if (settings.xmppPortOverride > 0) settings.xmppPortOverride.toString() else "") }
            OutlinedTextField(
                domain, { domain = it.trim() }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.settings_domain)) },
            )
            OutlinedTextField(
                port, { v -> port = v.filter { it.isDigit() }.take(5) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.settings_port)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Info(stringResource(R.string.settings_xmpp_server), "${BuildConfig.XMPP_DOMAIN}:${BuildConfig.XMPP_PORT} (TLS)")
            OutlinedTextField(
                xmppDomain, { xmppDomain = it.trim() }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.settings_xmpp_domain)) },
            )
            OutlinedTextField(
                xmppPort, { v -> xmppPort = v.filter { it.isDigit() }.take(5) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.settings_xmpp_port)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            OutlinedButton(onClick = {
                val p = port.toIntOrNull()?.takeIf { it in 1..65535 } ?: 0
                val xp = xmppPort.toIntOrNull()?.takeIf { it in 1..65535 } ?: 0
                onUpdate { it.copy(sipDomainOverride = domain, sipPortOverride = p, xmppDomainOverride = xmppDomain, xmppPortOverride = xp) }
            }) { Text(stringResource(R.string.ok)) }
            if (BuildConfig.DEBUG) {
                SwitchRow(stringResource(R.string.login_demo), settings.demoMode) { onDemoModeChange(it) }
                Text(stringResource(R.string.settings_demo_restart), style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    if (confirmForget) AlertDialog(
        onDismissRequest = { confirmForget = false },
        text = { Text(stringResource(R.string.settings_forget_confirm)) },
        confirmButton = { TextButton(onClick = { confirmForget = false; onForget() }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = { confirmForget = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun Section(title: String) =
    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 8.dp))

@Composable
private fun Info(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, Modifier.weight(1f))
        Text(value, Modifier.weight(1.5f), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onChange, enabled = enabled)
    }
}

/** Sans exemption, Android peut couper le réseau de l'app en veille : appels entrants manqués. */
@Composable
private fun BatteryRow() {
    val context = LocalContext.current
    val power = context.getSystemService(PowerManager::class.java)
    var exempt by remember { mutableStateOf(power.isIgnoringBatteryOptimizations(context.packageName)) }
    LifecycleResumeEffect(Unit) {
        exempt = power.isIgnoringBatteryOptimizations(context.packageName)
        onPauseOrDispose { }
    }
    Text(stringResource(R.string.settings_battery), Modifier.padding(top = 8.dp))
    if (exempt) {
        Text(stringResource(R.string.settings_battery_ok), color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        OutlinedButton(onClick = {
            @SuppressLint("BatteryLife") // App VoIP : exemption nécessaire pour recevoir les appels.
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
            context.startActivity(intent)
        }) { Text(stringResource(R.string.settings_battery_fix)) }
    }
}

/** Android 14+ : l'autorisation « plein écran » peut être retirée (fréquent sur Samsung). */
@Composable
private fun FullScreenRow() {
    if (Build.VERSION.SDK_INT < 34) return
    val context = LocalContext.current
    val nm = context.getSystemService(NotificationManager::class.java)
    var allowed by remember { mutableStateOf(nm.canUseFullScreenIntent()) }
    LifecycleResumeEffect(Unit) {
        allowed = nm.canUseFullScreenIntent()
        onPauseOrDispose { }
    }
    Text(stringResource(R.string.settings_fullscreen), Modifier.padding(top = 8.dp))
    if (allowed) {
        Text(stringResource(R.string.settings_fullscreen_ok), color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        OutlinedButton(onClick = {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}"))
            )
        }) { Text(stringResource(R.string.settings_fullscreen_fix)) }
    }
}

@Composable
private fun LanguageRow() {
    Text(stringResource(R.string.settings_language), Modifier.padding(top = 8.dp))
    LanguagePicker(Modifier.padding(top = 4.dp))
}
