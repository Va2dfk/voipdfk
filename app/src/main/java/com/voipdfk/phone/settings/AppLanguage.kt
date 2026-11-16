package com.voipdfk.phone.settings

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * Langue choisie dans l'app : "" (langue du téléphone), "fr" ou "en".
 * Android 13+ : API système par application (persistée par Android, appliquée partout).
 * Android 7–12 : mémorisée ici et appliquée via [wrap] dans attachBaseContext.
 */
object AppLanguage {
    val supported = listOf("fr", "en")
    private const val PREFS = "voipdfk_language"
    private const val KEY = "tag"

    fun current(context: Context): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags()
                .substringBefore(',').substringBefore('-')
        } else {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "") ?: ""
        }

    /** Langue effectivement affichée (choix de l'app, sinon celle du téléphone). */
    fun effective(context: Context): String = current(context).ifBlank { Locale.getDefault().language }

    fun set(activity: Activity, tag: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Android recrée lui-même l'activité.
            activity.getSystemService(LocaleManager::class.java).applicationLocales =
                if (tag.isBlank()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        } else {
            activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, tag).apply()
            activity.recreate()
        }
    }

    /** Android 7–12 : contexte avec la langue choisie (à appeler dans attachBaseContext). */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        val tag = current(base).ifBlank { return base }
        val config = Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
        return base.createConfigurationContext(config)
    }
}
