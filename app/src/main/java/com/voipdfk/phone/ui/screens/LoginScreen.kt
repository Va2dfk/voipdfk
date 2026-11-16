package com.voipdfk.phone.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.voipdfk.phone.BuildConfig
import com.voipdfk.phone.R
import com.voipdfk.phone.sip.RegistrationState
import com.voipdfk.phone.ui.components.LanguageToggle
import com.voipdfk.phone.ui.components.VoipDfkLogo
import com.voipdfk.phone.ui.components.registrationColor
import com.voipdfk.phone.ui.components.registrationLabel
import com.voipdfk.phone.ui.theme.ElectricBlue

@Composable
fun LoginScreen(
    state: RegistrationState,
    initialExtension: String,
    initialRemember: Boolean,
    initialAuto: Boolean,
    demoMode: Boolean,
    onConnect: (ext: String, pwd: String, remember: Boolean, auto: Boolean) -> Unit,
    onDemoModeChange: (Boolean) -> Unit,
    onShowPrivacy: () -> Unit,
) {
    var ext by rememberSaveable { mutableStateOf(initialExtension) }
    // Mot de passe volontairement non sauvegardé dans le Bundle d'état.
    var pwd by androidx.compose.runtime.remember { mutableStateOf("") }
    var showPwd by rememberSaveable { mutableStateOf(false) }
    var remember by rememberSaveable { mutableStateOf(initialRemember) }
    var auto by rememberSaveable { mutableStateOf(initialAuto) }
    val busy = state == RegistrationState.Registering

    Column(
        // Centré et borné en largeur pour les tablettes.
        Modifier.fillMaxSize().wrapContentWidth().widthIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LanguageToggle(Modifier.align(Alignment.End))
        VoipDfkLogo()
        Text(stringResource(R.string.slogan), color = ElectricBlue, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = ext, onValueChange = { v -> ext = v.filter { it.isDigit() }.take(8) },
            label = { Text(stringResource(R.string.login_extension)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = pwd, onValueChange = { pwd = it },
            label = { Text(stringResource(R.string.login_password)) }, singleLine = true,
            visualTransformation = if (showPwd) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            trailingIcon = {
                IconButton(onClick = { showPwd = !showPwd }) {
                    Icon(
                        if (showPwd) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        stringResource(R.string.login_show_password),
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        CheckRow(stringResource(R.string.login_remember), remember) { remember = it; if (!it) auto = false }
        CheckRow(stringResource(R.string.login_auto), auto, enabled = remember) { auto = it }
        if (BuildConfig.DEBUG) CheckRow(stringResource(R.string.login_demo), demoMode) { onDemoModeChange(it) }

        Button(
            onClick = { onConnect(ext, pwd, remember, auto) },
            enabled = !busy && ext.isNotBlank() && (pwd.isNotEmpty() || demoMode),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text(stringResource(R.string.login_button)) }

        if (state != RegistrationState.Unregistered) {
            Text(registrationLabel(state), color = registrationColor(state), style = MaterialTheme.typography.bodyMedium)
        }
        TextButton(onClick = onShowPrivacy) { Text(stringResource(R.string.privacy_title)) }
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onChange, enabled = enabled)
        Text(label)
    }
}
