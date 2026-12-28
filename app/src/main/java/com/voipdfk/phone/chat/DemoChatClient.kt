package com.voipdfk.phone.chat

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/** SIMULATION — aucun paquet réseau. Chaque message est « livré », « lu », puis reçoit une réponse factice. */
class DemoChatClient(private val scope: CoroutineScope) : ChatClient {
    override val isSimulated = true
    override val state = MutableStateFlow<ChatState>(ChatState.Disconnected)
    override val events = MutableSharedFlow<ChatEvent>(extraBufferCapacity = 64)
    override val typing = MutableStateFlow(emptySet<String>())

    override fun connect(ext: String, password: String, domain: String, port: Int, lastArchiveId: String?) {
        state.value = ChatState.Connected
    }

    override fun disconnect() { state.value = ChatState.Disconnected }

    override fun send(to: String, body: String, wizz: Boolean): String {
        val id = UUID.randomUUID().toString()
        scope.launch {
            events.emit(ChatEvent.Status(id, MsgStatus.SENT))
            delay(300); events.emit(ChatEvent.Status(id, MsgStatus.DELIVERED))
            delay(700); events.emit(ChatEvent.Status(id, MsgStatus.READ))
            typing.value += to; delay(1500); typing.value -= to
            events.emit(ChatEvent.Received(TextMessage(UUID.randomUUID().toString(), to,
                if (wizz) body else "SIMULATION — reçu : $body", false, System.currentTimeMillis(), MsgStatus.RECEIVED, false, wizz)))
        }
        return id
    }

    override suspend fun upload(file: java.io.File, mime: String): String? = null
    override fun sendTyping(to: String, composing: Boolean) = Unit
    override fun markRead(peer: String, lastId: String) = Unit
    override fun setActive(foreground: Boolean) = Unit
    override fun block(ext: String) = Unit
    override fun onNetworkChanged() = Unit
}
