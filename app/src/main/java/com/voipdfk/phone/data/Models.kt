package com.voipdfk.phone.data

import androidx.annotation.StringRes
import com.voipdfk.phone.R

/** Entrée officielle de l'annuaire VOIPDFK (jamais modifiée localement). */
data class DirectoryEntry(
    val extension: String,
    val callsign: String,
    val name: String,
)

/** Entrée enrichie des personnalisations locales de l'utilisateur. */
data class Contact(
    val entry: DirectoryEntry,
    val alias: String?,
    val favorite: Boolean,
    val blf: Boolean,
) {
    val displayName get() = alias?.takeIf { it.isNotBlank() } ?: entry.name
}

enum class HistoryType { INCOMING, OUTGOING, MISSED }

data class HistoryEntry(
    val number: String,
    val name: String?,
    val type: HistoryType,
    val startedAtMillis: Long,
    val durationSeconds: Long,
)

data class Conference(val number: String, @StringRes val labelRes: Int)

object VoipDfkConferences {
    // Numéros fournis par VOIPDFK. Affichés à part : ce ne sont pas des BLF.
    val all = listOf(
        Conference("302245", R.string.conf_main),
        Conference("3022", R.string.conf_secondary),
        Conference("1911", R.string.conf_emergency),
    )
}
