package com.voipdfk.phone.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WizzTest {
    private val d = "pbx.voipdfk.com"
    private fun received(body: String?, attention: Boolean) = (stanzaToEvents(
        StanzaFields("1001@$d/x", "9090@$d", body, "o1", null, "x1", null, null, false, 42L, attention), "9090", d,
    ).single() as ChatEvent.Received).msg

    @Test fun attentionIsAWizz() = assertTrue(received(Messages.WIZZ_BODY, true).wizz)
    @Test fun theWordAloneIsNot() = assertFalse(received(Messages.WIZZ_BODY, false).wizz)
    @Test fun attentionWithoutBodyIsStillAWizz() = assertEquals(Messages.WIZZ_BODY, received(null, true).body)

    @Test fun textJoinedByAnotherClientStaysVisible() {
        assertEquals("Wizz de Jean", Messages.wizzText(received(null, true), "Wizz de Jean"))
        assertEquals("Wizz de Jean\nréponds !", Messages.wizzText(received("réponds !", true), "Wizz de Jean"))
    }

    @Test fun alertsOncePerTenSeconds() {
        assertTrue(Messages.wizzAlerts(100_000, null, 100_000))
        assertFalse(Messages.wizzAlerts(109_999, 100_000, 109_999))
        assertTrue(Messages.wizzAlerts(110_000, 100_000, 110_000))
    }

    @Test fun lateWizzDoesNotAlert() = assertFalse(Messages.wizzAlerts(0, null, 60_000))
    @Test fun clockSetBackDoesNotMuteWizzes() = assertTrue(Messages.wizzAlerts(5_000, 100_000, 5_000))

    @Test fun survivesStorageAndOldMessagesAreNotWizzes() {
        val m = received(null, true)
        assertEquals(listOf(m), Messages.fromJson(Messages.toJson(listOf(m))))
        val old = """[{"i":"a","p":"1001","b":"salut","o":false,"t":1,"s":"RECEIVED","r":true}]"""
        assertFalse(Messages.fromJson(old).single().wizz)
    }
}
