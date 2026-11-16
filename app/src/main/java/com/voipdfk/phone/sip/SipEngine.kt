package com.voipdfk.phone.sip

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
