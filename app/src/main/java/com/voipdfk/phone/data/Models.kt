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

/** Sections de numéros rapides de l'onglet Contacts (ce ne sont pas des BLF). */
enum class QuickDialGroup(@StringRes val title: Int) {
    CONFERENCE(R.string.conferences), ALLSTAR(R.string.allstar_nodes), RADIO(R.string.radio),
}

/** Numéro rapide modifiable par l'utilisateur ; [label] vide = libellé par défaut ou numéro seul. */
data class QuickDial(val group: QuickDialGroup, val number: String, val label: String = "")

object QuickDials {
    // Numéros fournis par VOIPDFK, proposés tant que l'utilisateur n'a rien modifié.
    val defaults = listOf(
        QuickDial(QuickDialGroup.CONFERENCE, "302245"),
        QuickDial(QuickDialGroup.CONFERENCE, "3022"),
        QuickDial(QuickDialGroup.CONFERENCE, "1911"),
        QuickDial(QuickDialGroup.ALLSTAR, "572870"),
        QuickDial(QuickDialGroup.RADIO, "1981"),
    )

    /** Libellés traduits des numéros par défaut, quand l'utilisateur n'a pas donné de nom. */
    val defaultLabels = mapOf(
        "302245" to R.string.conf_main,
        "3022" to R.string.conf_secondary,
        "1911" to R.string.conf_emergency,
    )

    /** Chiffres, * et # seulement (ce qu'on peut composer). */
    fun cleanNumber(raw: String) = raw.filter { it.isDigit() || it == '*' || it == '#' }

    /** Ajoute ([old] null), modifie sur place, ou supprime ([new] null). */
    fun replace(list: List<QuickDial>, old: QuickDial?, new: QuickDial?): List<QuickDial> {
        val i = if (old == null) -1 else list.indexOf(old)
        return when {
            new == null -> list.filterNot { it == old }
            i >= 0 -> list.toMutableList().also { it[i] = new }
            else -> list + new
        }
    }

    fun toJson(list: List<QuickDial>): String = org.json.JSONArray(list.map {
        org.json.JSONObject().put("g", it.group.name).put("n", it.number).put("l", it.label)
    }).toString()

    /** null si absent ou illisible : on retombe alors sur [defaults]. */
    fun parseJson(raw: String?): List<QuickDial>? = raw?.let {
        runCatching {
            val arr = org.json.JSONArray(it)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                QuickDial(QuickDialGroup.valueOf(o.getString("g")), o.getString("n"), o.optString("l"))
            }
        }.getOrNull()
    }
}
