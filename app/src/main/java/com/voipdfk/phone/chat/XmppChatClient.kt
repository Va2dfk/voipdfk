package com.voipdfk.phone.chat

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jivesoftware.smack.ConnectionConfiguration
import org.jivesoftware.smack.ConnectionListener
import org.jivesoftware.smack.Smack
import org.jivesoftware.smack.SmackConfiguration
import org.jivesoftware.smack.SmackException
import org.jivesoftware.smack.XMPPConnection
import org.jivesoftware.smack.android.AndroidSmackInitializer
import org.jivesoftware.smack.filter.StanzaTypeFilter
import org.jivesoftware.smack.packet.Message
import org.jivesoftware.smack.packet.StandardExtensionElement
import org.jivesoftware.smack.packet.StanzaBuilder
import org.jivesoftware.smack.sasl.SASLErrorException
import org.jivesoftware.smack.tcp.XMPPTCPConnection
import org.jivesoftware.smack.tcp.XMPPTCPConnectionConfiguration
import org.jivesoftware.smack.util.DNSUtil
import org.jivesoftware.smack.util.dns.DNSResolver
import org.jivesoftware.smack.util.rce.RemoteConnectionEndpointLookupFailure
import org.jivesoftware.smackx.blocking.BlockingCommandManager
import org.jivesoftware.smackx.attention.packet.AttentionExtension
import org.jivesoftware.smackx.carbons.CarbonManager
import org.jivesoftware.smackx.chatstates.ChatState as XmppChatState
import org.jivesoftware.smackx.chatstates.packet.ChatStateExtension
import org.jivesoftware.smackx.chat_markers.element.ChatMarkersElements
import org.jivesoftware.smackx.csi.ClientStateIndicationManager
import org.jivesoftware.smackx.delay.DelayInformationManager
import org.jivesoftware.smackx.httpfileupload.HttpFileUploadManager
import org.jivesoftware.smackx.mam.MamManager
import org.jivesoftware.smackx.receipts.DeliveryReceipt
import org.jivesoftware.smackx.receipts.DeliveryReceiptManager
import org.jivesoftware.smackx.receipts.DeliveryReceiptRequest
import org.jivesoftware.smackx.sid.element.OriginIdElement
import org.jivesoftware.smackx.sid.element.StanzaIdElement
import org.jxmpp.jid.impl.JidCreate
import org.minidns.dnsname.DnsName
import org.minidns.record.SRV
import java.io.File
import java.net.HttpURLConnection
import java.util.UUID
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.math.min

/**
 * DNS du téléphone (InetAddress, implémentation de base de Smack). Par défaut Smack interroge lui-même des serveurs
 * sur le port 53 : échec sur un réseau qui le bloque, alors que le reste de l'app fonctionne.
 */
internal object SystemDnsResolver : DNSResolver(false) {
    fun install() {
        Smack.ensureInitialized() // sinon cette initialisation, faite à la première connexion, remet le résolveur de Smack
        DNSUtil.setDNSResolver(this)
    }

    // Hôte et port toujours fournis : pas d'enregistrement SRV.
    override fun lookupSrvRecords0(
        name: DnsName, failures: MutableList<RemoteConnectionEndpointLookupFailure>, mode: ConnectionConfiguration.DnssecMode,
    ): Collection<SRV> = emptyList()
}

/**
 * Client XMPP réel (Smack) : TLS obligatoire avec vérification normale du certificat.
 * Toutes les opérations Smack passent par un seul fil d'E/S ; les écouteurs ne font que publier.
 * Jamais de corps de message, de flux XML ni de mot de passe dans les journaux.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class XmppChatClient(private val context: Context) : ChatClient {
    override val isSimulated = false
    override val state = MutableStateFlow<ChatState>(ChatState.Disconnected)
    override val events = MutableSharedFlow<ChatEvent>(extraBufferCapacity = 256)
    override val typing = MutableStateFlow(emptySet<String>())

    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private var conn: XMPPTCPConnection? = null
    private var newConnection: (() -> XMPPTCPConnection)? = null
    private var me = ""
    private var domain = ""
    private var lastArchiveId: String? = null
    private var foreground = true
    private var retryJob: Job? = null
    private var failures = 0
    /** Postes à qui on a signalé « écrit » ; fil d'E/S seulement. */
    private val composingTo = mutableSetOf<String>()
    /** Sans « a arrêté » (réseau coupé), l'indicateur s'efface seul. */
    private val typingExpiry = mutableMapOf<String, Job>()

    init {
        SmackConfiguration.DEBUG = false // le débogueur afficherait le flux XML, authentification SASL comprise
        QUIET_LOGGERS.forEach { it.level = Level.OFF }
        AndroidSmackInitializer.initialize(context)
        SystemDnsResolver.install()
        DeliveryReceiptManager.setDefaultAutoReceiptMode(DeliveryReceiptManager.AutoReceiptMode.always)
    }

    override fun connect(ext: String, password: String, domain: String, port: Int, lastArchiveId: String?) {
        io.launch {
            close()
            me = ext
            this@XmppChatClient.domain = domain
            this@XmppChatClient.lastArchiveId = lastArchiveId
            failures = 0
            newConnection = { build(ext, password, domain, port) }
            conn = newConnection?.invoke()
            attempt()
        }
    }

    override fun disconnect() {
        io.launch { close(); state.value = ChatState.Disconnected }
    }

    private fun close() {
        composingTo.clear()
        typingExpiry.values.forEach { it.cancel() }
        typingExpiry.clear()
        typing.value = emptySet()
        retryJob?.cancel()
        retryJob = null
        conn?.let { c -> runCatching { c.disconnect() } }
        conn = null
        newConnection = null
    }

    @SuppressLint("HardwareIds")
    private fun build(ext: String, password: String, domain: String, port: Int): XMPPTCPConnection {
        val device = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty().take(6)
        val config = XMPPTCPConnectionConfiguration.builder()
            .setXmppDomain(domain).setHost(domain).setPort(port)
            .setSecurityMode(ConnectionConfiguration.SecurityMode.required)
            .setUsernameAndPassword(ext, password)
            .setResource("VoipDFK-Phone-$device")
            .build()
        val c = XMPPTCPConnection(config)
        return c.apply {
            setUseStreamManagement(true)
            setUseStreamManagementResumption(true)
            addAsyncStanzaListener({ onStanza(it as Message, archiveId = null) }, StanzaTypeFilter.MESSAGE)
            addConnectionListener(object : ConnectionListener {
                // Une ancienne connexion (remplacée par connect()) ne doit plus rien déclencher.
                override fun authenticated(connection: XMPPConnection, resumed: Boolean) {
                    io.launch { if (conn === c) onLoggedIn(resumed) }
                }
                override fun connectionClosedOnError(e: Exception) {
                    io.launch { if (conn === c && !c.isAuthenticated) scheduleRetry(reasonOf(e)) }
                }
            })
            CarbonManager.getInstanceFor(this).addCarbonCopyReceivedListener { _, carbon, _ ->
                onStanza(carbon, archiveId = null)
            }
        }
    }

    /** Une tentative de connexion ; refus du mot de passe = arrêt définitif (fail2ban). */
    private suspend fun attempt() {
        var c = conn ?: return
        state.value = ChatState.Connecting
        try {
            if (!reusable(c)) {
                // Session neuve : les messages manqués reviennent par l'archive (catchUp).
                Log.i(TAG, "XMPP : connexion morte remplacée")
                c = newConnection?.invoke() ?: return
                conn = c
            }
            if (!c.isConnected) c.connect()
            if (!c.isAuthenticated) c.login()
        } catch (e: SASLErrorException) {
            Log.w(TAG, "XMPP : authentification refusée, plus de tentative")
            close()
            state.value = ChatState.AuthFailed
        } catch (e: Exception) {
            Log.w(TAG, "XMPP : connexion impossible (${reasonOf(e)})")
            scheduleRetry(reasonOf(e))
        }
    }

    /** Délai croissant 30 s → 15 min. */
    private fun scheduleRetry(reason: String) {
        if (conn == null || state.value == ChatState.AuthFailed) return
        state.value = ChatState.Unavailable(reason)
        val wait = min(30_000L shl min(failures, 5), 15 * 60_000L)
        failures++
        retryJob?.cancel()
        retryJob = io.launch { delay(wait); attempt() }
    }

    private suspend fun onLoggedIn(resumed: Boolean) {
        val c = conn ?: return
        failures = 0
        state.value = ChatState.Connected
        Log.i(TAG, "XMPP connecté (reprise : $resumed)")
        applyActive(c)
        if (resumed) return // XEP-0198 : les stanzas en attente sont renvoyées par le serveur
        CarbonManager.getInstanceFor(c).enableCarbonsAsync(null)
        catchUp(c)
    }

    /** Rattrapage MAM depuis le dernier id connu (sinon la dernière page) : pages de 50, au plus 500. */
    private suspend fun catchUp(c: XMPPTCPConnection) {
        // Premier rattrapage sur cet appareil : l'historique est déjà vu ailleurs, pas de notification.
        val initial = lastArchiveId == null
        val history = mutableListOf<TextMessage>()
        val statuses = mutableListOf<ChatEvent>()
        runCatching {
            val args = MamManager.MamQueryArgs.builder().setResultPageSizeTo(PAGE).apply {
                val last = lastArchiveId
                if (last != null) afterUid(last) else queryLastPage()
            }.build()
            val query = MamManager.getInstanceFor(c).queryArchive(args)
            var fetched = 0
            while (true) {
                for (r in query.mamResultExtensions) {
                    val fwd = r.forwarded
                    val time = fwd.delayInformation?.stamp?.time ?: System.currentTimeMillis()
                    for (e in stanzaToEvents(fields(fwd.forwardedStanza, time, r.id), me, domain)) {
                        if (e is ChatEvent.Received) history += if (initial) e.msg.copy(read = true) else e.msg
                        else statuses += e
                    }
                    lastArchiveId = r.id
                }
                fetched += query.mamResultExtensions.size
                if (query.isComplete || fetched >= MAX_CATCH_UP) break
                query.pageNext(PAGE)
            }
        }.onFailure { Log.w(TAG, "XMPP : rattrapage MAM impossible (${it.javaClass.simpleName})") }
        // Messages d'abord, puis leurs accusés ; emit attend l'enregistreur (pas de perte au-delà du tampon).
        if (history.isNotEmpty() || statuses.isNotEmpty()) events.emit(ChatEvent.History(history, lastArchiveId))
        statuses.forEach { events.emit(it) }
    }

    private fun onStanza(m: Message, archiveId: String?) {
        // L'indicateur « écrit » ne doit jamais empêcher la réception d'un message.
        runCatching { Messages.typingOf(m.from?.toString(), chatStateOf(m), m.body != null, me, domain) }
            .getOrNull()?.let { (peer, on) -> io.launch { setTyping(peer, on) } }
        val time = DelayInformationManager.getDelayTimestamp(m)?.time ?: System.currentTimeMillis()
        // stanza-id accepté seulement s'il est posé par notre propre archive (XEP-0359, attribut « by »).
        val serverId = archiveId ?: m.getExtensions(StanzaIdElement::class.java)
            .firstOrNull { it.by.equals(Messages.jidOf(me, domain), ignoreCase = true) }?.id
        for (e in stanzaToEvents(fields(m, time, serverId), me, domain)) {
            if (e is ChatEvent.Received && serverId != null) {
                lastArchiveId = serverId
                events.tryEmit(e.copy(archiveId = serverId))
            } else events.tryEmit(e)
        }
    }

    private fun fields(m: Message, time: Long, serverId: String?) = StanzaFields(
        from = m.from?.toString(), to = m.to?.toString(), body = m.body,
        originId = OriginIdElement.getOriginId(m)?.id, stanzaId = serverId, id = m.stanzaId,
        receiptFor = DeliveryReceipt.from(m)?.id,
        displayedFor = ChatMarkersElements.DisplayedExtension.from(m)?.id,
        isError = m.type == Message.Type.error, time = time,
        attention = m.extensions.any { it.namespace == AttentionExtension.NAMESPACE },
    )

    override fun send(to: String, body: String, wizz: Boolean): String {
        val id = UUID.randomUUID().toString()
        val c = conn ?: return id.also { failLater(it) }
        io.launch {
            composingTo -= to // le message lui-même met fin à « écrit » chez l'autre
            try {
                val m = chatMessage(Messages.jidOf(to, domain), body, id, oobUrl = body.takeIf { Messages.isVoice(it, domain) }, wizz = wizz)
                if (c.isSmEnabled) c.addStanzaIdAcknowledgedListener(id) { events.tryEmit(ChatEvent.Status(id, MsgStatus.SENT)) }
                c.sendStanza(m)
                if (!c.isSmEnabled) events.tryEmit(ChatEvent.Status(id, MsgStatus.SENT))
            } catch (e: Exception) {
                Log.w(TAG, "XMPP : envoi impossible (${e.javaClass.simpleName})")
                events.tryEmit(ChatEvent.Status(id, MsgStatus.FAILED))
            }
        }
        return id
    }

    private fun setTyping(peer: String, on: Boolean) {
        typingExpiry.remove(peer)?.cancel()
        if (on) typingExpiry[peer] = io.launch { delay(TYPING_TIMEOUT_MS); typingExpiry.remove(peer); typing.value -= peer }
        typing.value = if (on) typing.value + peer else typing.value - peer
    }

    override fun sendTyping(to: String, composing: Boolean) {
        io.launch {
            val c = conn?.takeIf { it.isAuthenticated } ?: return@launch
            if (composing == (to in composingTo)) return@launch
            if (composing) composingTo += to else composingTo -= to
            runCatching {
                c.sendStanza(c.stanzaFactory.buildMessageStanza()
                    .to(JidCreate.entityBareFrom(Messages.jidOf(to, domain))).ofType(Message.Type.chat)
                    .addExtension(ChatStateExtension(if (composing) XmppChatState.composing else XmppChatState.paused)).build())
            }
        }
    }

    // Hors du fil d'E/S unique : un dépôt lent ne doit pas retarder les messages.
    override suspend fun upload(file: File, mime: String): String? = withContext(Dispatchers.IO) {
        val c = conn?.takeIf { it.isAuthenticated } ?: return@withContext null
        try {
            val manager = HttpFileUploadManager.getInstanceFor(c)
            if (!manager.isUploadServiceDiscovered && !manager.discoverUploadService()) {
                Log.w(TAG, "XMPP : pas de service de dépôt de fichiers sur le serveur")
                return@withContext null
            }
            val slot = manager.requestSlot(file.name, file.length(), mime)
            // PUT à la main : le type annoncé doit être celui du créneau (Prosody le vérifie).
            val http = slot.putUrl.openConnection() as HttpURLConnection
            try {
                http.requestMethod = "PUT"
                http.doOutput = true
                http.connectTimeout = 15_000
                http.readTimeout = 60_000
                http.setFixedLengthStreamingMode(file.length())
                http.setRequestProperty("Content-Type", mime)
                slot.headers.forEach { (k, v) -> http.setRequestProperty(k, v) }
                file.inputStream().use { input -> http.outputStream.use { input.copyTo(it) } }
                if (http.responseCode !in 200..299) {
                    Log.w(TAG, "XMPP : dépôt refusé (HTTP ${http.responseCode})")
                    return@withContext null
                }
            } finally { http.disconnect() }
            slot.getUrl.toString()
        } catch (e: Exception) {
            Log.w(TAG, "XMPP : dépôt impossible (${e.javaClass.simpleName})")
            null
        }
    }

    private fun failLater(id: String) { io.launch { events.tryEmit(ChatEvent.Status(id, MsgStatus.FAILED)) } }

    override fun markRead(peer: String, lastId: String) {
        io.launch {
            val c = conn?.takeIf { it.isAuthenticated } ?: return@launch
            runCatching {
                c.sendStanza(c.stanzaFactory.buildMessageStanza()
                    .to(JidCreate.entityBareFrom(Messages.jidOf(peer, domain))).ofType(Message.Type.chat)
                    .addExtension(ChatMarkersElements.DisplayedExtension(lastId)).build())
            }
        }
    }

    override fun setActive(foreground: Boolean) {
        io.launch {
            this@XmppChatClient.foreground = foreground
            conn?.let { applyActive(it) }
            // L'utilisateur regarde l'app : ne pas le faire attendre la fin du délai (jusqu'à 15 min).
            if (foreground && state.value is ChatState.Unavailable) {
                retryJob?.cancel()
                attempt()
            }
        }
    }

    private fun applyActive(c: XMPPTCPConnection) {
        if (!c.isAuthenticated || !ClientStateIndicationManager.isSupported(c)) return
        runCatching { if (foreground) ClientStateIndicationManager.active(c) else ClientStateIndicationManager.inactive(c) }
    }

    override fun block(ext: String) {
        io.launch {
            val c = conn?.takeIf { it.isAuthenticated } ?: return@launch
            runCatching { BlockingCommandManager.getInstanceFor(c).blockContacts(listOf(JidCreate.from(Messages.jidOf(ext, domain)))) }
                .onFailure { Log.w(TAG, "XMPP : blocage impossible (${it.javaClass.simpleName})") }
        }
    }

    /** Wi-Fi ↔ cellulaire : couper l'ancien socket et reprendre la session (XEP-0198) tout de suite. */
    override fun onNetworkChanged() {
        io.launch {
            val c = conn ?: return@launch
            if (state.value == ChatState.AuthFailed) return@launch
            retryJob?.cancel()
            if (c.isConnected) c.instantShutdown()
            failures = 0
            attempt()
        }
    }

    companion object {
        /**
         * Ferme un essai resté à moitié ouvert ; faux si [c] est inutilisable. Smack 4.4.8 : après une coupure avec
         * reprise prévue (XEP-0198), un essai raté laisse isConnected à vrai pour toujours, même après instantShutdown().
         */
        internal fun reusable(c: XMPPTCPConnection): Boolean {
            if (c.isConnected && !c.isAuthenticated) c.instantShutdown()
            return !c.isConnected || c.isAuthenticated
        }

        /** Cause courte pour le journal ; le détail (hôte, port, erreur réseau) seulement si le serveur est injoignable. */
        internal fun reasonOf(e: Throwable): String =
            if (e is SmackException.EndpointConnectionException) "${e.javaClass.simpleName} : ${e.message}".take(300)
            else generateSequence(e) { it.cause }.take(4).joinToString(" ← ") { it.javaClass.simpleName }

        /** État XEP-0085 (« composing », « paused »…) ou null. */
        internal fun chatStateOf(m: Message): String? =
            // Pas getExtension(Class) : ChatStateExtension n'a pas de QNAME et Smack lève une exception.
            m.extensions.firstOrNull { it.namespace == ChatStateExtension.NAMESPACE }?.elementName

        /** Message 1:1 : id de stanza = origin-id = id renvoyé par send(), marquable, accusé demandé. */
        internal fun chatMessage(toJid: String, body: String, id: String, oobUrl: String? = null, wizz: Boolean = false): Message {
            val builder = StanzaBuilder.buildMessage(id)
                .to(JidCreate.entityBareFrom(toJid)).ofType(Message.Type.chat).setBody(body)
                .addExtension(OriginIdElement(id)).addExtension(ChatMarkersElements.MarkableExtension.INSTANCE)
            // XEP-0066 : les autres applications (Gajim, Conversations) affichent le fichier.
            if (oobUrl != null) builder.addExtension(StandardExtensionElement.builder("x", "jabber:x:oob").addElement("url", oobUrl).build())
            if (wizz) builder.addExtension(AttentionExtension())
            DeliveryReceiptRequest.addTo(builder)
            return builder.build()
        }

        private const val TAG = "VoipDfkChat"
        private const val PAGE = 50
        private const val MAX_CATCH_UP = 500
        private const val TYPING_TIMEOUT_MS = 30_000L
        // Références fortes : java.util.logging ne garde les loggers que faiblement.
        private val QUIET_LOGGERS: List<Logger> = listOf("org.jivesoftware", "org.jxmpp", "org.minidns").map { Logger.getLogger(it) }
    }
}
