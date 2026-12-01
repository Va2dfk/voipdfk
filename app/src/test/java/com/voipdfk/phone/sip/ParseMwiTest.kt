package com.voipdfk.phone.sip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ParseMwiTest {
    private fun notify(body: String) =
        "NOTIFY sip:1000@10.0.0.2:5060 SIP/2.0\r\nEvent: message-summary\r\nContent-Type: application/simple-message-summary\r\n\r\n$body"

    @Test fun asterisk_two_new() = assertEquals(2, parseMwi(notify("Messages-Waiting: yes\r\nMessage-Account: sip:*97@pbx\r\nVoice-Message: 2/5 (0/0)\r\n")))
    @Test fun none_waiting() = assertEquals(0, parseMwi(notify("Messages-Waiting: no\r\nVoice-Message: 0/3 (0/0)\r\n")))
    @Test fun waiting_without_count() = assertEquals(1, parseMwi(notify("Messages-Waiting: yes\r\n")))
    @Test fun unreadable() = assertNull(parseMwi("SIP/2.0 200 OK\r\n\r\n"))
}
