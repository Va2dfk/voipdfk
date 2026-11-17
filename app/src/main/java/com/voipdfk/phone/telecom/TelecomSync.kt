package com.voipdfk.phone.telecom

import com.voipdfk.phone.sip.CallInfo
import com.voipdfk.phone.sip.CallStatus

/** Ce que le pont doit faire côté Android Telecom quand l'état du moteur change. */
enum class TelecomAction { ADD, SET_ACTIVE, SET_INACTIVE, DISCONNECT_LOCAL, DISCONNECT_REMOTE }

/** Demande venant d'Android (voiture, montre, casque, appel GSM). */
enum class RemoteRequest { ANSWER, DISCONNECT, SET_ACTIVE, SET_INACTIVE }

/** Commande à transmettre au moteur SIP en réponse à une [RemoteRequest]. */
enum class EngineCommand { ANSWER, REJECT, HANGUP, HOLD, UNHOLD }

/** Logique pure (sans Android) du pont Telecom, testée dans TelecomSyncTest. */
object TelecomSync {
    /** [previous] null = pas encore déclaré. DISCONNECT_LOCAL est choisi par le pont, jamais ici. */
    fun actions(previous: CallStatus?, next: CallStatus?): List<TelecomAction> = when {
        next == null || next == previous -> emptyList()
        previous == null -> if (next == CallStatus.ENDED) emptyList() else listOf(TelecomAction.ADD)
        next == CallStatus.ENDED -> listOf(TelecomAction.DISCONNECT_REMOTE)
        next == CallStatus.CONNECTED -> listOf(TelecomAction.SET_ACTIVE)
        next == CallStatus.ON_HOLD -> listOf(TelecomAction.SET_INACTIVE)
        else -> emptyList()
    }

    /** Le mode démo ne doit jamais passer pour un vrai appel, même sur l'écran de la voiture. */
    fun displayName(info: CallInfo, simulated: Boolean): String {
        val name = info.remoteName ?: info.remoteNumber
        return if (simulated) "SIMULATION – $name" else name
    }

    fun engineCommandFor(request: RemoteRequest, ringing: Boolean): EngineCommand = when (request) {
        RemoteRequest.ANSWER -> EngineCommand.ANSWER
        RemoteRequest.DISCONNECT -> if (ringing) EngineCommand.REJECT else EngineCommand.HANGUP
        RemoteRequest.SET_ACTIVE -> EngineCommand.UNHOLD
        RemoteRequest.SET_INACTIVE -> EngineCommand.HOLD
    }
}
