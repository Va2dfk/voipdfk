package com.voipdfk.phone.diag

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import com.voipdfk.phone.BuildConfig
import com.voipdfk.phone.R
import com.voipdfk.phone.chat.ChatState
import java.io.File
import java.text.DateFormat
import java.util.Date

private val SECRET = Regex("(?i)(authorization|password|passwd|secret)(\\s*[:=]\\s*).*")

/** Pur (testé) : masque la valeur après « Authorization: », « password= », etc. */
fun maskSecrets(text: String): String = SECRET.replace(text, "$1$2***")

/**
 * Journal de diagnostic affiché dans Paramètres, jamais envoyé ailleurs : l'utilisateur le copie s'il veut.
 * Fermetures récentes (raison donnée par Android 11+), dernier plantage enregistré, journal système de l'app.
 */
object DiagnosticLog {
    private const val CRASH_FILE = "last_crash.txt"
    /** Tout ce que l'app écrit, et seulement les avertissements du système : Samsung y ajoute des centaines de lignes par seconde. */
    private val FILTER = listOf("VoipDfkChat:V", "PjsipEngine:V", "SipFgService:V", "TelecomBridge:V", "IncomingRinger:V", "*:W")

    /** Garde la trace du plantage sur le téléphone, puis laisse Android fermer l'app comme d'habitude. */
    fun installCrashRecorder(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching {
                File(app.filesDir, CRASH_FILE).writeText("${now(System.currentTimeMillis())} [${thread.name}]\n${maskSecrets(e.stackTraceToString())}")
            }
            previous?.uncaughtException(thread, e)
        }
    }

    /** Lit des fichiers et lance logcat : à appeler hors du fil principal. */
    fun report(context: Context, chatState: ChatState): String = buildString {
        appendLine("VoipDFK Phone ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("XMPP : $chatState")
        appendLine()
        appendLine("== ${context.getString(R.string.diag_exits)} ==")
        appendLine(exits(context))
        appendLine("== ${context.getString(R.string.diag_crash)} ==")
        appendLine(File(context.filesDir, CRASH_FILE).takeIf { it.exists() }?.readText() ?: context.getString(R.string.diag_none))
        appendLine()
        appendLine("== ${context.getString(R.string.diag_log)} ==")
        append(logcat())
    }

    private fun exits(context: Context): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return context.getString(R.string.diag_exits_unsupported) + "\n"
        val list = context.getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(context.packageName, 0, 10)
        if (list.isEmpty()) return context.getString(R.string.diag_none) + "\n"
        return list.joinToString("") { "${now(it.timestamp)} · ${reason(context, it.reason)}${it.description?.takeIf { d -> d.isNotBlank() }?.let { d -> " ($d)" } ?: ""}\n" }
    }

    private fun reason(context: Context, code: Int): String = when (code) {
        ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE -> context.getString(R.string.diag_reason_crash)
        ApplicationExitInfo.REASON_ANR -> context.getString(R.string.diag_reason_anr)
        ApplicationExitInfo.REASON_LOW_MEMORY -> context.getString(R.string.diag_reason_memory)
        ApplicationExitInfo.REASON_SIGNALED, ApplicationExitInfo.REASON_FREEZER -> context.getString(R.string.diag_reason_system)
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> context.getString(R.string.diag_reason_battery)
        ApplicationExitInfo.REASON_EXIT_SELF -> context.getString(R.string.diag_reason_self)
        ApplicationExitInfo.REASON_USER_REQUESTED, ApplicationExitInfo.REASON_USER_STOPPED -> context.getString(R.string.diag_reason_user)
        // 16 = REASON_PACKAGE_UPDATED (Android 14+) : installation d'une nouvelle version.
        16 -> context.getString(R.string.diag_reason_updated)
        else -> context.getString(R.string.diag_reason_other, code)
    }

    // Depuis Android 4.1, une app ne voit que ses propres lignes du journal système (aucune permission).
    private fun logcat(): String = runCatching {
        val p = ProcessBuilder(listOf("logcat", "-d", "-v", "time") + FILTER).redirectErrorStream(true).start()
        // Pas de « -t 500 » : logcat compterait les lignes avant le filtre.
        maskSecrets(p.inputStream.bufferedReader().useLines { lines -> lines.toList().takeLast(500).joinToString("\n") })
    }.getOrElse { it.javaClass.simpleName }

    private fun now(millis: Long) = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(Date(millis))
}
