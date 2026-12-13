package com.voipdfk.phone.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MessagesOwnerTest {
    @Test fun realOwnerIsTheJid() =
        assertEquals("9090@pbx.voipdfk.com", Messages.ownerOf("9090", "pbx.voipdfk.com", simulated = false))

    @Test fun demoAndRealMessagesOfTheSameExtensionAreKeptApart() =
        assertNotEquals(
            Messages.ownerOf("9090", "pbx.voipdfk.com", simulated = true),
            Messages.ownerOf("9090", "pbx.voipdfk.com", simulated = false),
        )
}
