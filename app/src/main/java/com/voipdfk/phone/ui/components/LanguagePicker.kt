package com.voipdfk.phone.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.voipdfk.phone.R
import com.voipdfk.phone.settings.AppLanguage

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

/** Paramètres : langue du téléphone / Français / English. */
@Composable
fun LanguagePicker(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val current = AppLanguage.current(context)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("" to stringResource(R.string.language_system), "fr" to "Français", "en" to "English").forEach { (tag, label) ->
            FilterChip(
                selected = current == tag,
                onClick = { if (current != tag) context.activity()?.let { AppLanguage.set(it, tag) } },
                label = { Text(label) },
            )
        }
    }
}

/** Écran de connexion : bascule rapide vers l'autre langue (affichée dans cette autre langue). */
@Composable
fun LanguageToggle(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val english = AppLanguage.effective(context) == "en"
    TextButton(onClick = { context.activity()?.let { AppLanguage.set(it, if (english) "fr" else "en") } }, modifier = modifier) {
        Text(if (english) "Français" else "English")
    }
}
