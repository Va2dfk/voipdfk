package com.voipdfk.phone.chat

import java.io.IOException
import java.net.UnknownHostException
import org.jivesoftware.smack.ConnectionConfiguration.DnssecMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.minidns.dnsname.DnsName

class ConnectionTest {
    // « localhost » n'existe que pour le DNS du système : un résolveur qui interroge le port 53 ne le trouve pas.
    @Test fun host_is_resolved_by_the_system() =
        assertTrue(SystemDnsResolver.lookupHostAddress(DnsName.from("localhost"), mutableListOf(), DnssecMode.disabled).any { it.isLoopbackAddress })

    @Test fun reason_names_causes_without_their_messages() = assertEquals(
        "IOException ← UnknownHostException",
        XmppChatClient.reasonOf(IOException("password=x", UnknownHostException("y"))),
    )
}
