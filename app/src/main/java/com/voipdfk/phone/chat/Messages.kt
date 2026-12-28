package com.voipdfk.phone.chat

import com.voipdfk.phone.data.Contact
import org.json.JSONArray
import org.json.JSONObject
import java.text.BreakIterator

/** Un statut n'est jamais remplacé par un statut de rang inférieur (Lu > Livré > Échec > Envoyé). */
enum class MsgStatus(val rank: Int) { SENDING(0), SENT(1), FAILED(2), DELIVERED(3), READ(4), RECEIVED(0) }

/** [id] = origin-id (envoi) ou stanza-id/id du serveur (réception) : clé de déduplication. */
data class TextMessage(
    val id: String,
    val peer: String,
    val body: String,
    val outgoing: Boolean,
    val time: Long,
    val status: MsgStatus,
    val read: Boolean,
    /** Wizz (XEP-0224) : fait trembler la conversation à la réception. */
    val wizz: Boolean = false,
)

data class Conversation(val peer: String, val last: TextMessage, val unread: Int)

/** Logique pure des messages texte (testée dans MessagesTest). */
object Messages {
    const val MAX_BODY = 4000
    const val PER_PEER = 200
    const val TOTAL = 2000
    /** Durée maximale d'un message vocal : 2 min ≈ 500 Ko en AAC 32 kbit/s. */
    const val VOICE_MAX_MS = 120_000
    /** Texte d'un Wizz pour les applications qui ne connaissent pas XEP-0224 ; la nôtre affiche le sien, traduit. */
    const val WIZZ_BODY = "Wizz !"
    /** Un Wizz par poste pendant ce délai, à l'envoi comme à la réception. */
    const val WIZZ_COOLDOWN_MS = 10_000L
    private const val WIZZ_MAX_AGE_MS = 60_000L
    const val VOICE_MIME = "audio/mp4"
    private val VOICE_EXT = setOf("m4a", "aac", "ogg", "opus", "mp3")

    /** Propriétaire des messages stockés : un autre propriétaire efface la liste.
     *  Le mode démo a le sien, pour que ses messages SIMULATION ne se mêlent jamais aux vrais. */
    fun ownerOf(ext: String, domain: String, simulated: Boolean): String =
        if (simulated) "demo:$ext@$domain" else "$ext@$domain"

    private val BIDI = Regex("[‪-‮⁦-⁩]")

    /** Retire les contrôles (sauf \n) et les forçages bidi, coupe à [MAX_BODY] sans casser un émoji. */
    fun cleanMessage(raw: String): String {
        val s = raw.replace("\r\n", "\n").replace(BIDI, "")
            .filter { it == '\n' || !Character.isISOControl(it) }.trim()
        if (s.length <= MAX_BODY) return s
        val bi = BreakIterator.getCharacterInstance().apply { setText(s) }
        val end = if (bi.isBoundary(MAX_BODY)) MAX_BODY else bi.preceding(MAX_BODY)
        return s.substring(0, end).trimEnd()
    }

    /** Ce Wizz reçu doit-il trembler et sonner ? Non s'il arrive en retard ou trop tôt après le précédent ([last]). */
    fun wizzAlerts(sentAt: Long, last: Long?, now: Long): Boolean =
        now - sentAt < WIZZ_MAX_AGE_MS && (last == null || now - last !in 0 until WIZZ_COOLDOWN_MS)

    /** Texte affiché d'un Wizz : [label], suivi du texte qu'une autre application y aurait joint. */
    fun wizzText(m: TextMessage, label: String) = if (m.body == WIZZ_BODY) label else "$label\n${m.body}"

    fun jidOf(ext: String, domain: String) = "$ext@$domain"

    /** Extension d'un JID de [domain] ; null pour tout autre domaine ou une partie locale non numérique. */
    fun extOf(jid: String, domain: String): String? {
        val bare = jid.substringBefore('/')
        val at = bare.indexOf('@')
        if (at <= 0) return null
        val local = bare.substring(0, at)
        if (!bare.substring(at + 1).equals(domain, ignoreCase = true)) return null
        return local.takeIf { l -> l.all { it in '0'..'9' } }
    }

    /** Message vocal : le texte est seulement un lien de partage de fichier de notre serveur. */
    fun isVoice(body: String, domain: String): Boolean {
        // Seulement notre serveur : lire un lien d'ailleurs révélerait l'adresse IP du téléphone.
        val u = runCatching { java.net.URI(body) }.getOrNull() ?: return false
        val path = u.rawPath.orEmpty()
        return u.scheme == "https" && u.host.equals(domain, ignoreCase = true) &&
            path.startsWith("/file_share/") && path.substringAfterLast('.').lowercase() in VOICE_EXT
    }

    /** « En train d'écrire » (XEP-0085) : (poste, écrit ?) ou null si la stanza n'en dit rien. */
    fun typingOf(from: String?, state: String?, hasBody: Boolean, me: String, domain: String): Pair<String, Boolean>? {
        val peer = from?.let { extOf(it, domain) }?.takeIf { it != me } ?: return null
        return when {
            hasBody -> peer to false // le message est arrivé : il n'écrit plus
            state == null -> null
            else -> peer to (state == "composing")
        }
    }

    /** Fusion sans doublon ; le statut le plus avancé et l'état « lu » l'emportent. Trié par heure. */
    fun merge(local: List<TextMessage>, incoming: List<TextMessage>): List<TextMessage> {
        val byId = LinkedHashMap<String, TextMessage>()
        for (m in local + incoming) {
            val old = byId[m.id]
            byId[m.id] = if (old == null) m else old.copy(
                status = if (m.status.rank > old.status.rank) m.status else old.status,
                read = old.read || m.read,
            )
        }
        return byId.values.sortedBy { it.time }
    }

    /** Garde les plus récents : [perPeer] par conversation, puis [total] en tout. */
    fun capMessages(list: List<TextMessage>, perPeer: Int = PER_PEER, total: Int = TOTAL): List<TextMessage> =
        list.groupBy { it.peer }.values.flatMap { it.sortedBy { m -> m.time }.takeLast(perPeer) }
            .sortedBy { it.time }.takeLast(total)

    /** Conversations, la plus récente d'abord. */
    fun conversations(list: List<TextMessage>): List<Conversation> =
        list.groupBy { it.peer }.map { (peer, ms) ->
            Conversation(peer, ms.maxBy { it.time }, ms.count { !it.outgoing && !it.read })
        }.sortedByDescending { it.last.time }

    fun unreadCount(list: List<TextMessage>) = list.count { !it.outgoing && !it.read }

    fun toJson(list: List<TextMessage>): String = JSONArray(list.map {
        JSONObject().put("i", it.id).put("p", it.peer).put("b", it.body).put("o", it.outgoing)
            .put("t", it.time).put("s", it.status.name).put("r", it.read).put("w", it.wizz)
    }).toString()

    fun fromJson(raw: String): List<TextMessage> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            TextMessage(o.getString("i"), o.getString("p"), o.getString("b"), o.getBoolean("o"),
                o.getLong("t"), MsgStatus.valueOf(o.getString("s")), o.getBoolean("r"), o.optBoolean("w"))
        }
    }.getOrDefault(emptyList())
}

/** Champs utiles d'une stanza « message » XMPP, extraits par XmppChatClient (direct, carbon ou archive). */
data class StanzaFields(
    val from: String?,
    val to: String?,
    val body: String?,
    val originId: String?,
    /** stanza-id posé par le serveur (= id d'archive MAM). */
    val stanzaId: String?,
    val id: String?,
    val receiptFor: String?,
    val displayedFor: String?,
    val isError: Boolean,
    val time: Long,
    val attention: Boolean = false,
)

/** Pur : stanza → événements. Rien pour un autre domaine, une partie locale non numérique ou un message vide. */
fun stanzaToEvents(f: StanzaFields, me: String, domain: String): List<ChatEvent> {
    if (f.isError) {
        val from = f.from ?: return emptyList()
        val peer = Messages.extOf(from, domain)
        if (peer == null && !from.substringBefore('/').equals(domain, ignoreCase = true)) return emptyList()
        return listOfNotNull(f.id?.let { ChatEvent.Status(it, MsgStatus.FAILED, peer) })
    }
    val fromExt = f.from?.let { Messages.extOf(it, domain) } ?: return emptyList()
    val outgoing = fromExt == me
    val peer = if (outgoing) f.to?.let { Messages.extOf(it, domain) } ?: return emptyList() else fromExt
    val events = mutableListOf<ChatEvent>()
    if (!outgoing) {
        f.receiptFor?.let { events += ChatEvent.Status(it, MsgStatus.DELIVERED, fromExt) }
        f.displayedFor?.let { events += ChatEvent.Status(it, MsgStatus.READ, fromExt) }
    }
    val body = f.body?.let { Messages.cleanMessage(it) }.orEmpty()
        .ifEmpty { if (f.attention) Messages.WIZZ_BODY else "" } // d'autres applications envoient le signal seul
    if (body.isNotEmpty()) {
        val id = f.originId ?: f.stanzaId ?: f.id ?: "$peer-${f.time}-${body.hashCode()}"
        // Horodatage <delay> fourni par l'expéditeur : jamais dans le futur.
        events += ChatEvent.Received(TextMessage(id, peer, body, outgoing, minOf(f.time, System.currentTimeMillis()),
            if (outgoing) MsgStatus.SENT else MsgStatus.RECEIVED, read = outgoing, wizz = f.attention))
    }
    return events
}

/** Identité affichée d'un poste : ligne 1 [name], ligne 2 [detail] (« indicatif · extension »). */
data class ChatTitle(val name: String, val detail: String?)

/** Pur : depuis l'annuaire (alias local prioritaire), jamais depuis un nom envoyé par l'autre client. */
/** Nom affiché pendant un appel : alias ou nom de l'annuaire, sinon celui envoyé par le serveur. */
fun callerName(number: String, remoteName: String?, contacts: List<Contact>): String? =
    contacts.firstOrNull { it.entry.extension == number }?.displayName?.ifBlank { null } ?: remoteName

fun chatTitle(ext: String, contacts: List<Contact>): ChatTitle {
    val c = contacts.firstOrNull { it.entry.extension == ext } ?: return ChatTitle(ext, null)
    val detail = listOf(c.entry.callsign, ext).filter { it.isNotBlank() }.joinToString(" · ")
    return ChatTitle(c.displayName.ifBlank { ext }, detail)
}
