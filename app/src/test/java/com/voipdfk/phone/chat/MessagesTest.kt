package com.voipdfk.phone.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessagesTest {
    private fun msg(id: String, peer: String = "1001", t: Long = 0, out: Boolean = false,
                    s: MsgStatus = MsgStatus.RECEIVED, read: Boolean = false) =
        TextMessage(id, peer, "x$id", out, t, s, read)

    @Test fun clean_keeps_accents_and_emojis() {
        val s = "  Été 👍 👨‍👩‍👧 🇨🇦 👍🏽 ❤️  "
        assertEquals("Été 👍 👨‍👩‍👧 🇨🇦 👍🏽 ❤️", Messages.cleanMessage(s))
    }

    @Test fun clean_removes_controls_but_keeps_newlines() =
        assertEquals("a\nb c", Messages.cleanMessage("a\r\nb\u0007 ‮c"))

    @Test fun clean_cuts_on_grapheme_boundary() {
        val family = "👨‍👩‍👧"
        val raw = "a".repeat(Messages.MAX_BODY - 3) + family
        val out = Messages.cleanMessage(raw)
        assertEquals("a".repeat(Messages.MAX_BODY - 3), out) // l'émoji entier est retiré, pas coupé
        assertEquals(Messages.MAX_BODY, Messages.cleanMessage("b".repeat(5000)).length)
    }

    @Test fun jid_round_trip_and_rejects() {
        assertEquals("1001@pbx.voipdfk.com", Messages.jidOf("1001", "pbx.voipdfk.com"))
        assertEquals("1001", Messages.extOf("1001@pbx.voipdfk.com/VoipDFK-Phone-ab", "pbx.voipdfk.com"))
        assertEquals("1001", Messages.extOf("1001@PBX.voipdfk.com", "pbx.voipdfk.com"))
        assertNull(Messages.extOf("1001@evil.example", "pbx.voipdfk.com"))
        assertNull(Messages.extOf("bob@pbx.voipdfk.com", "pbx.voipdfk.com"))
        assertNull(Messages.extOf("pbx.voipdfk.com", "pbx.voipdfk.com"))
    }

    @Test fun merge_dedups_and_status_never_goes_back() {
        val local = listOf(msg("a", out = true, s = MsgStatus.READ, t = 2), msg("b", t = 1, read = true))
        val incoming = listOf(msg("a", out = true, s = MsgStatus.DELIVERED, t = 2), msg("b", t = 1), msg("c", t = 3))
        val m = Messages.merge(local, incoming)
        assertEquals(listOf("b", "a", "c"), m.map { it.id })
        assertEquals(MsgStatus.READ, m[1].status)
        assertTrue(m[0].read) // déjà lu localement : reste lu
        val failedAfterSent = Messages.merge(listOf(msg("d", out = true, s = MsgStatus.SENT)),
            listOf(msg("d", out = true, s = MsgStatus.FAILED)))
        assertEquals(MsgStatus.FAILED, failedAfterSent.single().status)
    }

    @Test fun cap_per_peer_and_total() {
        val many = (1..250).map { msg("p$it", "1001", t = it.toLong()) } + msg("q", "1002", t = 0)
        val capped = Messages.capMessages(many, perPeer = 200, total = 150)
        assertEquals(150, capped.size)
        assertEquals("p250", capped.last().id) // les plus récents restent
        assertEquals(200, Messages.capMessages(many).count { it.peer == "1001" })
    }

    @Test fun conversations_and_unread() {
        val list = listOf(msg("1", "1001", 1), msg("2", "1002", 5, read = true),
            msg("3", "1001", 3), msg("4", "1001", 4, out = true, s = MsgStatus.SENT))
        val conv = Messages.conversations(list)
        assertEquals(listOf("1002", "1001"), conv.map { it.peer })
        assertEquals("4", conv[1].last.id)
        assertEquals(2, conv[1].unread)
        assertEquals(2, Messages.unreadCount(list))
    }

    @Test fun json_round_trip() {
        val list = listOf(msg("a", out = true, s = MsgStatus.DELIVERED, t = 9), msg("b", read = true))
        assertEquals(list, Messages.fromJson(Messages.toJson(list)))
        assertEquals(emptyList<TextMessage>(), Messages.fromJson("garbage"))
    }
}
