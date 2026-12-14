package com.voipdfk.phone.chat

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoChatClientTest {
    @Test fun send_goes_delivered_then_read_then_simulated_reply() = runBlocking {
        val client = DemoChatClient(this)
        val events = mutableListOf<ChatEvent>()
        val job = launch(start = CoroutineStart.UNDISPATCHED) { client.events.collect { events += it } }
        client.connect("9090", "x", "pbx.voipdfk.com", 5222)
        assertEquals(ChatState.Connected, client.state.value)
        val id = client.send("1001", "Salut 👍")
        delay(1500)
        assertTrue("la démo « écrit » avant de répondre", "1001" in client.typing.value)
        delay(1300)
        assertTrue(client.typing.value.isEmpty())
        val statuses = events.filterIsInstance<ChatEvent.Status>()
        assertEquals(listOf(MsgStatus.SENT, MsgStatus.DELIVERED, MsgStatus.READ), statuses.map { it.status })
        assertTrue(statuses.all { it.id == id })
        val reply = events.filterIsInstance<ChatEvent.Received>().single().msg
        assertEquals("1001", reply.peer)
        assertTrue(reply.body.startsWith("SIMULATION") && reply.body.endsWith("Salut 👍"))
        client.disconnect()
        assertEquals(ChatState.Disconnected, client.state.value)
        job.cancel()
    }
}
