package com.voipdfk.phone.chat

import org.jivesoftware.smackx.sid.element.OriginIdElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
        assertNull(m.getExtensionElement("x", "jabber:x:oob"))
    }

    @Test fun wizzCarriesAttentionAndReadableBody() {
        val m = XmppChatClient.chatMessage("1000@pbx.voipdfk.com", Messages.WIZZ_BODY, "id-2", wizz = true)
        assertEquals(Messages.WIZZ_BODY, m.body)
        assertNotNull(m.getExtensionElement("attention", "urn:xmpp:attention:0"))
        assertNull(XmppChatClient.chatMessage("1000@pbx.voipdfk.com", Messages.WIZZ_BODY, "id-3").getExtensionElement("attention", "urn:xmpp:attention:0"))
    }

    @Test fun voiceMessageAnnouncesItsLinkToOtherClients() {
        val url = "https://pbx.voipdfk.com:5281/file_share/a/voix.m4a"
        val m = XmppChatClient.chatMessage("1000@pbx.voipdfk.com", url, "id-1", oobUrl = url)
        assertEquals(url, m.body)
        assertTrue(m.getExtensionElement("x", "jabber:x:oob").toXML().toString().contains("<url>$url</url>"))
    }
}
