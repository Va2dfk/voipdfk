package com.voipdfk.phone.chat

import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread
import org.jivesoftware.smack.ConnectionConfiguration.SecurityMode
import org.jivesoftware.smack.tcp.XMPPTCPConnection
import org.jivesoftware.smack.tcp.XMPPTCPConnectionConfiguration
import org.jivesoftware.smack.util.stringencoder.Base64
import org.jivesoftware.smack.xml.SmackXmlParser
import org.jivesoftware.smack.xml.stax.StaxXmlPullParserFactory
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ligne coupée, puis un essai raté : Smack reste « connecté » pour toujours (bandeau rouge jusqu'à une reconnexion manuelle). */
class DeadConnectionTest {
    @Volatile private var refuse = false
    @Volatile private var client: Socket? = null

    /** Serveur XMPP minimal : authentification, bind et reprise de session (XEP-0198) valable 1 s. */
    private fun serve(socket: Socket) {
        val out = socket.getOutputStream()
        fun send(s: String) { out.write(s.toByteArray()); out.flush() }
        var authenticated = false
        val buf = ByteArray(8192)
        while (true) {
            val n = socket.getInputStream().read(buf)
            if (n < 0) return
            val s = String(buf, 0, n)
            if ("<stream:stream" in s) send(
                "<?xml version='1.0'?><stream:stream xmlns='jabber:client' xmlns:stream='http://etherx.jabber.org/streams' from='localhost' id='s' version='1.0'><stream:features>" +
                    (if (authenticated) "<bind xmlns='urn:ietf:params:xml:ns:xmpp-bind'/><sm xmlns='urn:xmpp:sm:3'/>"
                    else "<mechanisms xmlns='urn:ietf:params:xml:ns:xmpp-sasl'><mechanism>PLAIN</mechanism></mechanisms>") + "</stream:features>")
            if (refuse && "<auth" in s) return socket.close()
            if ("<auth" in s) { authenticated = true; send("<success xmlns='urn:ietf:params:xml:ns:xmpp-sasl'/>") }
            if ("xmpp-bind" in s) {
                val id = Regex("id=['\"]([^'\"]+)").find(s)!!.groupValues[1]
                send("<iq type='result' id='$id'><bind xmlns='urn:ietf:params:xml:ns:xmpp-bind'><jid>9999@localhost/t</jid></bind></iq>")
            }
            if ("<enable" in s) send("<enabled xmlns='urn:xmpp:sm:3' id='sm' resume='true' max='1'/>")
        }
    }

    /** android.util.Base64 n'est qu'un stub sur PC. */
    private object JvmBase64 : Base64.Encoder {
        override fun decode(string: String): ByteArray = java.util.Base64.getDecoder().decode(string)
        override fun encodeToString(input: ByteArray): String = java.util.Base64.getEncoder().encodeToString(input)
        override fun encodeToStringWithoutPadding(input: ByteArray): String = java.util.Base64.getEncoder().withoutPadding().encodeToString(input)
        override fun encode(input: ByteArray): ByteArray = java.util.Base64.getEncoder().encode(input)
    }

    @Test fun a_failed_attempt_after_a_cut_does_not_block_the_next_ones() = ServerSocket(0, 5, InetAddress.getLoopbackAddress()).use { server ->
        SmackXmlParser.setXmlPullParserFactory(StaxXmlPullParserFactory())
        thread(isDaemon = true) {
            runCatching {
                while (true) server.accept().let { s -> client = s; thread(isDaemon = true) { runCatching { serve(s) } } }
            }
        }
        fun open() = XMPPTCPConnection(XMPPTCPConnectionConfiguration.builder().setXmppDomain("localhost")
            .setHostAddress(InetAddress.getLoopbackAddress()).setPort(server.localPort)
            .setSecurityMode(SecurityMode.disabled).setUsernameAndPassword("9999", "x").build())
        val first = open()
        Base64.setEncoder(JvmBase64) // après l'initialisation de Smack, qui pose celui d'Android
        val c = first
        c.connect().login()
        assertTrue("reprise de session active", c.isSmResumptionPossible)

        refuse = true
        client!!.close()
        val end = System.currentTimeMillis() + 5_000
        while (c.isConnected && System.currentTimeMillis() < end) Thread.sleep(20)
        assertFalse("coupure vue", c.isConnected)
        assertTrue(runCatching { c.connect().login() }.isFailure)
        Thread.sleep(1_200) // reprise expirée : comme un téléphone au repos

        refuse = false
        val next = if (XmppChatClient.reusable(c)) c else open()
        if (!next.isConnected) next.connect()
        next.login()
        assertTrue(next.isAuthenticated)
        next.instantShutdown()
    }
}
