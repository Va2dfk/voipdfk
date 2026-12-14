package com.voipdfk.phone

import com.voipdfk.phone.car.CarDialList
import com.voipdfk.phone.data.Contact
import com.voipdfk.phone.data.DirectoryEntry
import com.voipdfk.phone.data.QuickDial
import com.voipdfk.phone.data.QuickDialGroup
import com.voipdfk.phone.data.QuickDials
import com.voipdfk.phone.sip.RegistrationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarDialListTest {
    private fun contact(ext: String, name: String) = Contact(DirectoryEntry(ext, "", name), null, false, true)

    @Test fun blfFirstThenSectionsInOrder() {
        val items = CarDialList.items(QuickDials.defaults, listOf(contact("1001", "VE2VB Benoît")))
        assertEquals(listOf("1001", "302245", "3022", "1911", "572870", "1981"), items.map { it.number })
    }
    @Test fun customLabelKept() = assertEquals("Club",
        CarDialList.items(listOf(QuickDial(QuickDialGroup.RADIO, "1981", "Club")), emptyList()).single().title)
    @Test fun matchesByExtensionPrefixOrName() {
        val all = listOf(contact("1001", "VE2VB Benoît"), contact("1012", "VA2AGN Annie"), contact("2100", "Paul"))
        assertEquals(listOf("1001", "1012"), CarDialList.matches(all, "10", 5).map { it.entry.extension })
        assertEquals(listOf("1012"), CarDialList.matches(all, "annie", 5).map { it.entry.extension })
        assertEquals(emptyList<Contact>(), CarDialList.matches(all, " ", 5))
        assertEquals(1, CarDialList.matches(all, "10", 1).size)
    }
    @Test fun cannotCallWhenEngineMissing() = assertFalse(CarDialList.canCall(RegistrationState.Registered, engineAvailable = false))
    @Test fun cannotCallWhenNotRegistered() = assertFalse(CarDialList.canCall(RegistrationState.Unregistered, engineAvailable = true))
    @Test fun canCallWhenRegistered() = assertTrue(CarDialList.canCall(RegistrationState.Registered, engineAvailable = true))

    // Ajouts : un numéro ajouté plus tard reste groupé avec sa section ; BLF sans nom → titre null.
    @Test fun addedQuickDialStaysInItsSection() = assertEquals(listOf("302245", "9999", "1981"),
        CarDialList.items(listOf(QuickDial(QuickDialGroup.CONFERENCE, "302245"), QuickDial(QuickDialGroup.RADIO, "1981"),
            QuickDial(QuickDialGroup.CONFERENCE, "9999")), emptyList()).map { it.number })
    @Test fun blfWithoutNameHasNoTitle() = assertEquals(null, CarDialList.items(emptyList(), listOf(contact("1002", ""))).single().title)
}
