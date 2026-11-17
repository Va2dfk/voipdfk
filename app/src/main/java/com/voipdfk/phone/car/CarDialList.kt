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

    /** Jamais de faux appel : moteur réel présent et enregistré. */
    fun canCall(state: RegistrationState, engineAvailable: Boolean) =
        engineAvailable && state == RegistrationState.Registered
}
