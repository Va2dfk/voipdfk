package com.voipdfk.phone.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TypingTest {
    private val d = "pbx.voipdfk.com"
    private fun t(from: String?, state: String?, hasBody: Boolean = false) =
        Messages.typingOf(from, state, hasBody, me = "9090", domain = d)

    @Test fun composingMeansTyping() = assertEquals("1000" to true, t("1000@$d/phone", "composing"))
    @Test fun pausedStopsTyping() = assertEquals("1000" to false, t("1000@$d/phone", "paused"))
    @Test fun goneStopsTyping() = assertEquals("1000" to false, t("1000@$d", "gone"))
    @Test fun aMessageStopsTyping() = assertEquals("1000" to false, t("1000@$d", null, hasBody = true))
    @Test fun nothingToSay() = assertNull(t("1000@$d", null))
    @Test fun myOwnOtherDeviceIsIgnored() = assertNull(t("9090@$d/other", "composing"))
    @Test fun otherDomainIsIgnored() = assertNull(t("1000@evil.example", "composing"))
    @Test fun noSenderIsIgnored() = assertNull(t(null, "composing"))
}
