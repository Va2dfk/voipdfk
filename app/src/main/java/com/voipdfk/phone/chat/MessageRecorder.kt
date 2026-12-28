package com.voipdfk.phone.chat

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import com.voipdfk.phone.BuildConfig
import com.voipdfk.phone.MainActivity
import com.voipdfk.phone.R
import com.voipdfk.phone.data.Contact
import com.voipdfk.phone.data.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

enum class VoiceUpload { IDLE, SENDING, FAILED }

/**
 * Enregistre localement tous les messages (portée de l'application), marque « lu » la conversation
 * à l'écran et notifie les autres. Un seul verrou : un statut n'arrive jamais avant son message.
 */
class MessageRecorder(
    private val app: Application,
    private val chat: ChatClient,
    private val prefs: PreferencesRepository,
    private val contacts: Flow<List<Contact>>,
    private val scope: CoroutineScope,
) {
    private val lock = Mutex()
    /** Conversation à ouvrir, demandée par un clic sur une notification. */
    val openRequest = MutableStateFlow<String?>(null)
    val voiceUpload = MutableStateFlow(VoiceUpload.IDLE)
    /** Wizz à montrer dans la conversation ouverte (poste). */
    val wizz = MutableSharedFlow<String>(extraBufferCapacity = 1)
    /** Postes à qui on vient d'envoyer un Wizz : bouton grisé. */
    val wizzCooldown = MutableStateFlow(emptySet<String>())
    /** Dernier Wizz signalé par poste ; sous [lock]. */
    private val lastWizz = mutableMapOf<String, Long>()
    /** Conversation visible (écran au premier plan), null sinon. */
    private var openPeer: String? = null

    fun start() {
        createChannel(app)
        scope.launch { chat.events.collect { lock.withLock { handle(it) } } }
    }

    private suspend fun handle(e: ChatEvent) {
        when (e) {
            is ChatEvent.Received -> {
                store(listOf(e.msg), live = true)
                e.archiveId?.let { prefs.setLastMamId(it) }
            }
            is ChatEvent.History -> {
                store(e.list)
                e.lastArchiveId?.let { prefs.setLastMamId(it) }
            }
            is ChatEvent.Status -> prefs.updateMessages { list ->
                list.map {
                    val fromPeer = e.peer == null || e.peer == it.peer
                    if (it.id == e.id && fromPeer && e.status.rank > it.status.rank) it.copy(status = e.status) else it
                }
            }
        }
    }

    /** Fusionne ; seuls les messages reçus vraiment nouveaux sont marqués lus ou notifiés. */
    private suspend fun store(incoming: List<TextMessage>, live: Boolean = false) {
        var fresh = emptyList<TextMessage>()
        prefs.updateMessages { local ->
            val known = local.mapTo(HashSet()) { it.id }
            fresh = incoming.filter { !it.outgoing && !it.read && it.id !in known }
            Messages.merge(local, incoming)
        }
        for ((peer, list) in fresh.groupBy { it.peer }) {
            val wizzes = list.filter { it.wizz }
            val now = System.currentTimeMillis()
            val alert = live && wizzes.any { Messages.wizzAlerts(it.time, lastWizz[peer], now) }
            if (alert) lastWizz[peer] = now
            if (peer == openPeer) {
                markPeerRead(peer)
                if (alert) { wizz.tryEmit(peer); WizzAlert.play(app) }
            } else notifyPeer(peer, wizz = alert, silent = live && !alert && wizzes.isNotEmpty())
        }
    }

    /** Sans effet pendant [Messages.WIZZ_COOLDOWN_MS] après le précédent au même poste. */
    fun sendWizz(peer: String) {
        if (peer in wizzCooldown.value) return
        wizzCooldown.update { it + peer }
        scope.launch { delay(Messages.WIZZ_COOLDOWN_MS); wizzCooldown.update { it - peer } }
        send(peer, Messages.WIZZ_BODY, wizz = true)
    }

    fun send(peer: String, text: String, wizz: Boolean = false) {
        val body = Messages.cleanMessage(text)
        if (body.isEmpty()) return
        scope.launch {
            lock.withLock {
                val id = chat.send(peer, body, wizz)
                prefs.updateMessages {
                    Messages.merge(it, listOf(TextMessage(id, peer, body, true, System.currentTimeMillis(), MsgStatus.SENDING, true, wizz)))
                }
            }
        }
    }

    /** Dépose le fichier sur le serveur, puis envoie son lien comme un message ; le fichier local est effacé. */
    fun sendVoice(peer: String, file: File) {
        scope.launch {
            voiceUpload.value = VoiceUpload.SENDING
            val url = chat.upload(file, Messages.VOICE_MIME)
            file.delete()
            if (url == null) { voiceUpload.value = VoiceUpload.FAILED; return@launch }
            voiceUpload.value = VoiceUpload.IDLE
            send(peer, url)
        }
    }

    fun clearVoiceError() { if (voiceUpload.value == VoiceUpload.FAILED) voiceUpload.value = VoiceUpload.IDLE }

    /** Échec → appui : le message est retiré puis renvoyé (nouvel id). */
    fun resend(msg: TextMessage) {
        if (msg.wizz && msg.peer in wizzCooldown.value) return
        scope.launch {
            lock.withLock { prefs.updateMessages { list -> list.filterNot { it.id == msg.id } } }
            if (msg.wizz) sendWizz(msg.peer) else send(msg.peer, msg.body)
        }
    }

    /** Conversation affichée (écran au premier plan) : tout est lu, plus de notification. */
    fun openConversation(peer: String) {
        openPeer = peer
        scope.launch { lock.withLock { markPeerRead(peer) } }
    }

    fun closeConversation(peer: String) {
        if (openPeer == peer) openPeer = null
    }

    fun deleteConversation(peer: String) {
        scope.launch { lock.withLock { prefs.updateMessages { list -> list.filterNot { it.peer == peer } } } }
        cancelNotification(peer)
    }

    fun block(peer: String) {
        chat.block(peer)
        deleteConversation(peer)
    }

    /** « Marquer comme lu » d'Android Auto ou de la montre (notification). */
    fun markRead(peer: String) {
        scope.launch { lock.withLock { markPeerRead(peer) } }
    }

    /** Le marqueur « lu » est toujours envoyé (aucun réglage pour le désactiver). */
    private suspend fun markPeerRead(peer: String) {
        var lastUnread: TextMessage? = null
        prefs.updateMessages { list ->
            lastUnread = list.filter { it.peer == peer && !it.outgoing && !it.read }.maxByOrNull { it.time }
            list.map { if (it.peer == peer && !it.outgoing && !it.read) it.copy(read = true) else it }
        }
        lastUnread?.let { chat.markRead(peer, it.id) }
        cancelNotification(peer)
    }

    private suspend fun notifyPeer(peer: String, wizz: Boolean, silent: Boolean) {
        if (Build.VERSION.SDK_INT >= 33 &&
            app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val unread = prefs.messages.first().filter { it.peer == peer && !it.outgoing && !it.read }.sortedBy { it.time }
        if (unread.isEmpty()) return
        val title = chatTitle(peer, contacts.first())
        val sender = Person.Builder().setName(title.name).setKey(peer).build()
        val style = NotificationCompat.MessagingStyle(Person.Builder().setName(app.getString(R.string.me)).build())
        if (chat.isSimulated) style.setConversationTitle(app.getString(R.string.chat_simulation))
        val domain = prefs.settings.first().xmppDomainOverride.ifBlank { BuildConfig.XMPP_DOMAIN }
        unread.takeLast(6).forEach {
            val text = when {
                it.wizz -> Messages.wizzText(it, app.getString(R.string.wizz_notification))
                Messages.isVoice(it.body, domain) -> app.getString(R.string.voice_message)
                else -> it.body
            }
            style.addMessage(text, it.time, sender)
        }
        // Écran verrouillé : ni l'expéditeur ni le texte.
        val channel = if (wizz) WIZZ_CHANNEL else CHANNEL
        val public = NotificationCompat.Builder(app, channel)
            .setSmallIcon(R.drawable.ic_stat_voipdfk)
            .setContentTitle(app.getString(R.string.messages_new_public))
            .build()
        val n = NotificationCompat.Builder(app, channel)
            .setSmallIcon(R.drawable.ic_stat_voipdfk)
            .setStyle(style)
            .setSubText(title.detail)
            .setNumber(unread.size)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setContentIntent(openIntent(app, peer))
            // Android Auto lit le message à voix haute et propose ces deux actions (réponse dictée).
            .addAction(replyAction(app, peer))
            .addInvisibleAction(markReadAction(app, peer))
            .setAutoCancel(true)
            .setSilent(silent)
            // Android 7 : pas de canal, le son et la vibration vont sur la notification.
            .apply { if (wizz) setSound(WizzAlert.soundUri(app), AudioManager.STREAM_NOTIFICATION).setVibrate(WizzAlert.PATTERN) }
            .build()
        app.getSystemService(NotificationManager::class.java).notify(peer, NOTIFICATION_ID, n)
    }

    private fun cancelNotification(peer: String) =
        app.getSystemService(NotificationManager::class.java).cancel(peer, NOTIFICATION_ID)

    companion object {
        const val CHANNEL = "messages_v1"
        const val WIZZ_CHANNEL = "wizz_v1"
        private const val NOTIFICATION_ID = 100
        /** Extra de MainActivity : conversation à ouvrir (clic sur la notification). */
        const val EXTRA_PEER = "com.voipdfk.phone.extra.CHAT_PEER"
        const val EXTRA_TOKEN = "com.voipdfk.phone.extra.CHAT_TOKEN"
        /** Jeton propre au processus : seule notre notification peut ouvrir une conversation (activité exportée). */
        // shortcut: après la mort du processus, une ancienne notification ouvre l'app sans la conversation ; jeton persistant si gênant.
        val TOKEN: String = java.util.UUID.randomUUID().toString()

        private fun openIntent(context: Context, peer: String): PendingIntent = PendingIntent.getActivity(
            context, peer.hashCode(),
            Intent(context, MainActivity::class.java).putExtra(EXTRA_PEER, peer).putExtra(EXTRA_TOKEN, TOKEN)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        private fun actionIntent(context: Context, peer: String, action: String, mutable: Boolean): PendingIntent =
            PendingIntent.getBroadcast(
                context, (action + peer).hashCode(),
                Intent(context, MessageActionReceiver::class.java).setAction(action).putExtra(MessageActionReceiver.EXTRA_PEER, peer),
                // La réponse doit être modifiable (Android y ajoute le texte dicté) ; l'intent reste explicite.
                PendingIntent.FLAG_UPDATE_CURRENT or if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE,
            )

        private fun replyAction(context: Context, peer: String) = NotificationCompat.Action.Builder(
            R.drawable.ic_stat_voipdfk, context.getString(R.string.messages_reply),
            actionIntent(context, peer, MessageActionReceiver.ACTION_REPLY, mutable = true),
        )
            .addRemoteInput(RemoteInput.Builder(MessageActionReceiver.KEY_REPLY).setLabel(context.getString(R.string.messages_reply)).build())
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setShowsUserInterface(false)
            .setAllowGeneratedReplies(true)
            .build()

        private fun markReadAction(context: Context, peer: String) = NotificationCompat.Action.Builder(
            R.drawable.ic_stat_voipdfk, context.getString(R.string.messages_mark_read),
            actionIntent(context, peer, MessageActionReceiver.ACTION_MARK_READ, mutable = false),
        )
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .setShowsUserInterface(false)
            .build()

        fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(WIZZ_CHANNEL, context.getString(R.string.wizz), NotificationManager.IMPORTANCE_HIGH).apply {
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
                    setSound(WizzAlert.soundUri(context), WizzAlert.ATTRS)
                    vibrationPattern = WizzAlert.PATTERN
                    enableVibration(true)
                }
            )
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.messages), NotificationManager.IMPORTANCE_HIGH)
                    .apply { lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE }
            )
        }
    }
}
