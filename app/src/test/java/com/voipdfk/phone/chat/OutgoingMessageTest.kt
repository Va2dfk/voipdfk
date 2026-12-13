package com.voipdfk.phone.chat

import org.jivesoftware.smackx.sid.element.OriginIdElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class OutgoingMessageTest {
    @Test fun messageCarriesTheIdReturnedBySendAsStanzaIdAndOriginId() {
        val id = "abc-123"
        val m = XmppChatClient.chatMessage("1000@pbx.voipdfk.com", "salut", id)
        assertEquals(id, m.stanzaId)
        assertEquals(id, OriginIdElement.getOriginId(m).id)
        assertEquals("salut", m.body)
        assertNotNull(m.getExtensionElement("request", "urn:xmpp:receipts"))
        assertNotNull(m.getExtensionElement("markable", "urn:xmpp:chat-markers:0"))
    }
}
