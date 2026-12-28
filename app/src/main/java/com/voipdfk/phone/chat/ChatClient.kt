package com.voipdfk.phone.chat

import java.io.File
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

sealed interface ChatState {
    data object Disconnected : ChatState
    data object Connecting : ChatState
    data object Connected : ChatState
    /** Mot de passe refusé : plus aucune tentative (fail2ban bannirait aussi le SIP). */
    data object AuthFailed : ChatState
    /** Serveur injoignable ou refus autre que l'authentification ; nouvel essai automatique. */
    data class Unavailable(val reason: String) : ChatState
}

sealed interface ChatEvent {
    /** [archiveId] = stanza-id du serveur, nouveau point de départ du rattrapage MAM. */
    data class Received(val msg: TextMessage, val archiveId: String? = null) : ChatEvent
    /** [peer] = poste qui a émis l'accusé/l'erreur ; null = statut local ou du serveur. Appliqué seulement à un message de ce poste. */
    data class Status(val id: String, val status: MsgStatus, val peer: String? = null) : ChatEvent
    /** Rattrapage de l'archive serveur (MAM) ; [lastArchiveId] = point de départ du prochain rattrapage. */
    data class History(val list: List<TextMessage>, val lastArchiveId: String?) : ChatEvent
}

/** Messages texte 1:1 par XMPP, séparés du moteur SIP. Le mot de passe n'est jamais journalisé. */
interface ChatClient {
    /** true pour le client de démonstration : l'UI affiche « SIMULATION ». */
    val isSimulated: Boolean
    val state: StateFlow<ChatState>
    val events: SharedFlow<ChatEvent>
    /** Postes en train d'écrire (XEP-0085). */
    val typing: StateFlow<Set<String>>

    fun connect(ext: String, password: String, domain: String, port: Int, lastArchiveId: String? = null)
    fun disconnect()
    /** Envoie [body] (déjà nettoyé) au poste [to] ; renvoie l'id du message (origin-id). */
    fun send(to: String, body: String, wizz: Boolean = false): String
    /** Dépose [file] sur le serveur (XEP-0363) ; renvoie le lien de téléchargement, ou null en cas d'échec. */
    suspend fun upload(file: File, mime: String): String?
    /** Prévient [to] qu'on écrit ([composing]) ou qu'on a arrêté ; n'envoie que les changements. */
    fun sendTyping(to: String, composing: Boolean)
    /** Marqueur « lu » (XEP-0333) jusqu'au message [lastId] du poste [peer]. */
    fun markRead(peer: String, lastId: String)
    /** Application au premier plan ou non (XEP-0352). */
    fun setActive(foreground: Boolean)
    /** Bloque le poste [ext] sur le serveur (XEP-0191). */
    fun block(ext: String)
    fun onNetworkChanged()
}
