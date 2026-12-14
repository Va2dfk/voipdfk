package com.voipdfk.phone.chat

import org.jivesoftware.smack.packet.Message
import org.jivesoftware.smack.packet.StandardExtensionElement
import org.jivesoftware.smack.packet.StanzaBuilder
import org.jivesoftware.smackx.chatstates.ChatState
import org.jivesoftware.smackx.chatstates.packet.ChatStateExtension
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Régression : getExtension(ChatStateExtension::class.java) lève une exception et perdait chaque message reçu. */
class ChatStateParseTest {
    private fun msg() = StanzaBuilder.buildMessage("x").ofType(Message.Type.chat)

    @Test fun composing() =
        assertEquals("composing", XmppChatClient.chatStateOf(msg().addExtension(ChatStateExtension(ChatState.composing)).build()))

    @Test fun pausedNotParsedByAProvider() =
        assertEquals("paused", XmppChatClient.chatStateOf(msg().addExtension(StandardExtensionElement.builder("paused", ChatStateExtension.NAMESPACE).build()).build()))

    @Test fun plainMessageHasNoState() = assertNull(XmppChatClient.chatStateOf(msg().setBody("salut").build()))
}
