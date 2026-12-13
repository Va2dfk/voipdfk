package com.voipdfk.phone.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StanzaConversionTest {
    private val d = "pbx.voipdfk.com"
    private fun f(from: String?, to: String? = "9090@$d/VoipDFK-Phone-a", body: String? = null, origin: String? = null,
                  sid: String? = null, id: String? = "x1", receipt: String? = null, displayed: String? = null,
                  error: Boolean = false) =
        StanzaFields(from, to, body, origin, sid, id, receipt, displayed, error, 42L)

    @Test fun incoming_body_uses_origin_id() {
        val e = stanzaToEvents(f("1001@$d/x", body = " Salut 👍 ", origin = "o1", sid = "s1"), "9090", d)
        assertEquals(listOf(ChatEvent.Received(TextMessage("o1", "1001", "Salut 👍", false, 42L, MsgStatus.RECEIVED, false))), e)
    }

    @Test fun id_falls_back_to_server_stanza_id() {
        val m = (stanzaToEvents(f("1001@$d", body = "a", sid = "s1"), "9090", d).single() as ChatEvent.Received).msg
        assertEquals("s1", m.id)
    }

    @Test fun carbon_of_own_message_is_outgoing_and_read() {
        val m = (stanzaToEvents(f("9090@$d/autre", to = "1001@$d", body = "a", origin = "o2"), "9090", d)
            .single() as ChatEvent.Received).msg
        assertEquals("1001", m.peer)
        assertTrue(m.outgoing && m.read)
        assertEquals(MsgStatus.SENT, m.status)
    }

    @Test fun receipt_and_displayed_markers() {
        assertEquals(listOf(ChatEvent.Status("o1", MsgStatus.DELIVERED, "1001")),
            stanzaToEvents(f("1001@$d/x", receipt = "o1"), "9090", d))
        assertEquals(listOf(ChatEvent.Status("o1", MsgStatus.READ, "1001")),
            stanzaToEvents(f("1001@$d/x", displayed = "o1"), "9090", d))
    }

    @Test fun error_marks_failed_for_that_peer_only() {
        assertEquals(listOf(ChatEvent.Status("o9", MsgStatus.FAILED, "1234")),
            stanzaToEvents(f("1234@$d", id = "o9", error = true), "9090", d))
        assertEquals(listOf(ChatEvent.Status("o9", MsgStatus.FAILED, null)), // erreur du serveur lui-même
            stanzaToEvents(f(d, id = "o9", error = true), "9090", d))
        assertEquals(emptyList<ChatEvent>(), stanzaToEvents(f("1234@evil.example", id = "o9", error = true), "9090", d))
    }

    @Test fun future_timestamp_is_clamped() {
        val m = (stanzaToEvents(f("1001@$d", body = "a").copy(time = Long.MAX_VALUE), "9090", d).single() as ChatEvent.Received).msg
        assertTrue(m.time <= System.currentTimeMillis())
    }

    @Test fun ignores_foreign_domain_non_numeric_and_empty() {
        assertEquals(emptyList<ChatEvent>(), stanzaToEvents(f("1001@evil.example", body = "spam"), "9090", d))
        assertEquals(emptyList<ChatEvent>(), stanzaToEvents(f("bot@$d", body = "spam"), "9090", d))
        assertEquals(emptyList<ChatEvent>(), stanzaToEvents(f("1001@$d", body = "  \u0007 "), "9090", d))
        assertEquals(emptyList<ChatEvent>(), stanzaToEvents(f("1001@$d"), "9090", d)) // état de saisie
    }
}
