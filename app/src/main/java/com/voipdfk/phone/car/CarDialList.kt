package com.voipdfk.phone.car

import com.voipdfk.phone.data.Contact
import com.voipdfk.phone.data.QuickDial
import com.voipdfk.phone.data.QuickDialGroup
import com.voipdfk.phone.sip.RegistrationState

/** Ligne de l'écran d'auto ; [section] null = contact BLF. */
data class CarDialItem(val number: String, val title: String?, val section: QuickDialGroup?)

/** Logique pure de l'écran d'auto (testée sans Android). */
object CarDialList {
    /** Contacts BLF d'abord, puis les numéros rapides groupés dans l'ordre des sections. */
    fun items(quickDials: List<QuickDial>, blf: List<Contact>): List<CarDialItem> =
        blf.map { CarDialItem(it.entry.extension, it.displayName.ifBlank { null }, null) } +
            quickDials.sortedBy { it.group.ordinal }.map { CarDialItem(it.number, it.label.ifBlank { null }, it.group) }

    /** Contacts suggérés au clavier de l'auto : poste qui commence par le texte, ou indicatif/nom qui le contient. */
    fun matches(contacts: List<Contact>, text: String, max: Int): List<Contact> {
        val q = text.trim()
        if (q.isEmpty()) return emptyList()
        return contacts.filter {
            it.entry.extension.startsWith(q) || it.entry.callsign.contains(q, true) || it.displayName.contains(q, true)
        }.take(max)
    }

    /** Jamais de faux appel : moteur réel présent et enregistré. */
    fun canCall(state: RegistrationState, engineAvailable: Boolean) =
        engineAvailable && state == RegistrationState.Registered
}
