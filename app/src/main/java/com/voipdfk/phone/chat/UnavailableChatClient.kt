package com.voipdfk.phone.chat

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.UUID

/** Build sans moteur SIP réel : la messagerie reste indisponible, rien n'est simulé. */
class UnavailableChatClient : ChatClient {
    override val isSimulated = false
    override val state = MutableStateFlow<ChatState>(ChatState.Disconnected)
    override val events = MutableSharedFlow<ChatEvent>()
    override val typing = MutableStateFlow(emptySet<String>())

    override fun connect(ext: String, password: String, domain: String, port: Int, lastArchiveId: String?) {
        state.value = ChatState.Unavailable("no engine")
    }
    override fun disconnect() { state.value = ChatState.Disconnected }
    override fun send(to: String, body: String, wizz: Boolean) = UUID.randomUUID().toString()
    override suspend fun upload(file: java.io.File, mime: String): String? = null
    override fun sendTyping(to: String, composing: Boolean) = Unit
    override fun markRead(peer: String, lastId: String) = Unit
    override fun setActive(foreground: Boolean) = Unit
    override fun block(ext: String) = Unit
    override fun onNetworkChanged() = Unit
}
