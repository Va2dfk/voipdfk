package com.voipdfk.phone.sip

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Compte SIP de l'utilisateur. Le mot de passe ne doit jamais être journalisé. */
class SipAccount(
    val extension: String,
    val password: String,
    val domain: String,
    val port: Int,
    val transport: String,
) {
    override fun toString() = "SipAccount($extension@$domain:$port;$transport)"
}

sealed interface RegistrationState {
    data object Unregistered : RegistrationState
    data object Registering : RegistrationState
    data object Registered : RegistrationState
    data object AuthFailed : RegistrationState
    data object ServerUnreachable : RegistrationState
    data object NotConfigured : RegistrationState
    /** Aucun moteur SIP natif n'est intégré au build (PJSIP absent). */
    data object EngineUnavailable : RegistrationState
    data class Error(val reason: String) : RegistrationState
}

enum class CallDirection { INCOMING, OUTGOING }

enum class CallStatus { RINGING_IN, CALLING, CONNECTED, ON_HOLD, ENDED }

enum class AudioRoute { EARPIECE, SPEAKER, BLUETOOTH }

data class CallInfo(
    val id: String,
    val remoteNumber: String,
    val remoteName: String?,
    val direction: CallDirection,
    val status: CallStatus,
    val muted: Boolean = false,
    val audioRoute: AudioRoute = AudioRoute.EARPIECE,
    val connectedAtMillis: Long? = null,
    val startedAtMillis: Long = System.currentTimeMillis(),
)

/** Code FreePBX de sa propre boîte vocale (le serveur demande le NIP). */
const val VOICEMAIL_NUMBER = "*97"

private val NO_MWI: StateFlow<Int?> = MutableStateFlow(null)
private val VOICE_MESSAGE = Regex("(?im)^Voice-Message:\\s*(\\d+)/")
private val WAITING = Regex("(?im)^Messages-Waiting:\\s*(yes|no)")

/** Pur (testé) : nombre de nouveaux messages d'un NOTIFY message-summary (RFC 3842), null si illisible. */
fun parseMwi(message: String): Int? =
    VOICE_MESSAGE.find(message)?.groupValues?.get(1)?.toIntOrNull()
        ?: WAITING.find(message)?.groupValues?.get(1)?.let { if (it.equals("yes", true)) 1 else 0 }

/** États d'extension Asterisk (hints) tels que reçus via SUBSCRIBE/NOTIFY. */
enum class BlfState { UNKNOWN, IDLE, RINGING, BUSY, OFFLINE }

/**
 * Frontière entre l'application et le moteur SIP natif (PJSUA2 visé).
 * Une seule communication active à la fois pour cette version.
 */
interface SipEngine {
    /** false si le moteur natif n'est pas présent dans ce build. */
    val isAvailable: Boolean
    /** true pour le moteur de démonstration : l'UI doit afficher « SIMULATION ». */
    val isSimulated: Boolean

    val registration: StateFlow<RegistrationState>
    val currentCall: StateFlow<CallInfo?>
    val blfStates: StateFlow<Map<String, BlfState>>
    /** Nouveaux messages vocaux (MWI du serveur) ; null tant que le serveur n'a rien indiqué. */
    val voicemail: StateFlow<Int?> get() = NO_MWI

    fun register(account: SipAccount)
    fun unregister()
    /** À appeler lors d'un changement de réseau (Wi-Fi ↔ cellulaire) pour ré-enregistrer. */
    fun onNetworkChanged()

    fun makeCall(number: String)
    fun answer()
    fun reject()
    fun hangup()
    fun setMuted(muted: Boolean)
    fun setHold(onHold: Boolean)
    fun setAudioRoute(route: AudioRoute)
    fun sendDtmf(digit: Char)
    /** Transfert aveugle (REFER). */
    fun transfer(target: String)

    fun subscribeBlf(extension: String)
    fun unsubscribeBlf(extension: String)
}
