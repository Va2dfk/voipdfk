package com.voipdfk.phone.telecom

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import com.voipdfk.phone.chat.callerName
import com.voipdfk.phone.data.Contact
import android.os.Build
import android.telecom.DisconnectCause
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.telecom.CallAttributesCompat
import androidx.core.telecom.CallControlResult
import androidx.core.telecom.CallControlScope
import androidx.core.telecom.CallEndpointCompat
import androidx.core.telecom.CallsManager
import com.voipdfk.phone.sip.AudioRoute
import com.voipdfk.phone.sip.CallDirection
import com.voipdfk.phone.sip.CallInfo
import com.voipdfk.phone.sip.CallStatus
import com.voipdfk.phone.sip.SipEngine
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Déclare chaque appel SIP au système d'appels d'Android via Core-Telecom (Android 8+).
 * Android Auto, les montres et les casques Bluetooth voient alors l'appel et peuvent répondre,
 * raccrocher ou mettre en attente ; Android met aussi notre appel en attente si un appel GSM arrive.
 * Le moteur SIP reste la seule source de vérité : ce pont ne fait que refléter son état.
 * Construit seulement sur Android 8+ (voir AppContainer).
 */
@RequiresApi(Build.VERSION_CODES.O)
class TelecomBridge(
    private val context: Context,
    private val engine: SipEngine,
    private val scope: CoroutineScope,
    private val contacts: StateFlow<List<Contact>>,
) {
    private lateinit var calls: CallsManager
    private var current: Declared? = null

    /** Un appel déclaré à Telecom ; [control] est null tant qu'Android ne l'a pas accepté. */
    private class Declared(val id: String) {
        @Volatile var control: CallControlScope? = null
        @Volatile var endpoints: List<CallEndpointCompat> = emptyList()
        var told: CallStatus? = null // dernier état transmis à Telecom
        var endedByAndroid = false
    }

    @SuppressLint("MissingPermission") // MANAGE_OWN_CALLS : permission normale, déclarée au manifeste.
    fun start() {
        try {
            calls = CallsManager(context).apply { registerAppWithTelecom(CallsManager.CAPABILITY_BASELINE) }
        } catch (e: Exception) {
            Log.w(TAG, "Telecom indisponible : ${e.javaClass.simpleName}")
            return
        }
        scope.launch { engine.currentCall.collect { sync(it) } }
    }

    private fun sync(info: CallInfo?) {
        if (info?.id != current?.id) {
            current?.let { update(it) } // l'ancien appel n'est plus celui du moteur : fin
            current = info?.let { Declared(it.id) }
        }
        current?.let { update(it) }
    }

    /** L'appel du moteur s'il s'agit toujours de [c] ; null = terminé pour Telecom. */
    private fun wanted(c: Declared) = engine.currentCall.value?.takeIf { it.id == c.id }

    private fun update(c: Declared) {
        val info = wanted(c)
        val ctl = c.control
        // Ajout en cours : rattrapé dès qu'Android rend le CallControlScope.
        if (ctl == null && c.told != null) return
        val previous = c.told
        val next = info?.status ?: CallStatus.ENDED
        val actions = TelecomSync.actions(previous, next)
        c.told = next
        for (action in actions) {
            if (action == TelecomAction.ADD) { add(c, info ?: return); continue }
            val s = ctl ?: return
            // Fin demandée par Android (onDisconnect) : c'est le pont qui choisit LOCAL.
            val a = if (action == TelecomAction.DISCONNECT_REMOTE && c.endedByAndroid) TelecomAction.DISCONNECT_LOCAL else action
            s.launch {
                when (a) {
                    // Un appel entrant se « répond », il ne s'active pas (règle Telecom).
                    TelecomAction.SET_ACTIVE ->
                        if (previous == CallStatus.RINGING_IN) s.answer(CallAttributesCompat.CALL_TYPE_AUDIO_CALL) else s.setActive()
                    TelecomAction.SET_INACTIVE -> s.setInactive()
                    TelecomAction.DISCONNECT_LOCAL -> s.disconnect(DisconnectCause(DisconnectCause.LOCAL))
                    TelecomAction.DISCONNECT_REMOTE -> s.disconnect(DisconnectCause(DisconnectCause.REMOTE))
                    TelecomAction.ADD -> Unit
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun add(c: Declared, info: CallInfo) {
        val attributes = CallAttributesCompat(
            // Nom de l'annuaire (alias compris) : Android Auto affiche « VA2IX test » plutôt que « 1012 ».
            TelecomSync.displayName(info.copy(remoteName = callerName(info.remoteNumber, info.remoteName, contacts.value)), engine.isSimulated),
            Uri.fromParts("sip", info.remoteNumber, null),
            if (info.direction == CallDirection.INCOMING) CallAttributesCompat.DIRECTION_INCOMING else CallAttributesCompat.DIRECTION_OUTGOING,
            CallAttributesCompat.CALL_TYPE_AUDIO_CALL,
            CallAttributesCompat.SUPPORTS_SET_INACTIVE,
        )
        // Échec de l'ajout, ou exception renvoyée par Telecom après un ordre impossible : journaliser, sans planter.
        val onError = CoroutineExceptionHandler { _, e ->
            // L'appel SIP continue sans Telecom (pas d'Android Auto pour cet appel).
            Log.w(TAG, "Appel non déclaré à Telecom : ${e.javaClass.simpleName}")
        }
        scope.launch(onError) {
            try {
                // Demandes d'Android : relayées au moteur sans attendre le réseau (limite de 5 s).
                calls.addCall(
                    attributes,
                    onAnswer = { obey(c, RemoteRequest.ANSWER) },
                    onDisconnect = { c.endedByAndroid = true; obey(c, RemoteRequest.DISCONNECT) },
                    onSetActive = { obey(c, RemoteRequest.SET_ACTIVE) },
                    onSetInactive = { obey(c, RemoteRequest.SET_INACTIVE) },
                ) {
                    c.control = this
                    active = c
                    launch { currentCallEndpoint.collect { if (active === c) _audioRoute.value = it.toRoute() } }
                    launch { availableEndpoints.collect { c.endpoints = it } }
                    launch {
                        isMuted.collect { muted ->
                            // Seulement si différent : évite la boucle moteur ↔ Telecom.
                            val info = wanted(c)
                            if (info != null && info.muted != muted) engine.setMuted(muted)
                        }
                    }
                    update(c) // rattrape les changements survenus pendant l'ajout
                }
            } finally {
                c.control = null
                if (active === c) { active = null; _audioRoute.value = null }
            }
        }
    }

    /** Telecom attend une exception si la commande ne peut pas être exécutée. */
    private fun obey(c: Declared, request: RemoteRequest) {
        // Raccrocher un appel déjà terminé réussit ; le reste est impossible.
        val info = wanted(c) ?: if (request == RemoteRequest.DISCONNECT) return else error("Appel SIP déjà terminé")
        when (TelecomSync.engineCommandFor(request, ringing = info.status == CallStatus.RINGING_IN)) {
            EngineCommand.ANSWER -> engine.answer()
            EngineCommand.REJECT -> engine.reject()
            EngineCommand.HANGUP -> engine.hangup()
            EngineCommand.HOLD -> engine.setHold(true)
            EngineCommand.UNHOLD -> engine.setHold(false)
        }
    }

    companion object {
        private const val TAG = "TelecomBridge"

        @Volatile private var active: Declared? = null
        private val _audioRoute = MutableStateFlow<AudioRoute?>(null)
        /** Route audio réelle choisie par Android ; null sans appel déclaré. */
        val audioRoute: StateFlow<AudioRoute?> = _audioRoute.asStateFlow()

        /**
         * Avec un appel déclaré, le routage audio doit passer par Telecom, pas par AudioManager.
         * Retourne true dès qu'un appel est déclaré (même si l'appareil demandé manque : la route reste
         * alors inchangée, l'appelant ne doit pas toucher à AudioManager). Retourne false sans appel
         * déclaré : l'appelant route alors lui-même.
         */
        fun routeAudio(route: AudioRoute): Boolean {
            val c = active ?: return false
            val ctl = c.control ?: return false
            val type = when (route) {
                AudioRoute.EARPIECE -> CallEndpointCompat.TYPE_EARPIECE
                AudioRoute.SPEAKER -> CallEndpointCompat.TYPE_SPEAKER
                AudioRoute.BLUETOOTH -> CallEndpointCompat.TYPE_BLUETOOTH
            }
            val ep = c.endpoints.firstOrNull { it.type == type }
                ?: c.endpoints.firstOrNull { route == AudioRoute.EARPIECE && it.type == CallEndpointCompat.TYPE_WIRED_HEADSET }
                ?: run { Log.w(TAG, "Route audio indisponible : $route"); return true }
            ctl.launch {
                val r = ctl.requestEndpointChange(ep)
                if (r is CallControlResult.Error) Log.w(TAG, "Changement de route refusé : ${r.errorCode}")
            }
            return true
        }

        private fun CallEndpointCompat.toRoute() = when (type) {
            CallEndpointCompat.TYPE_SPEAKER -> AudioRoute.SPEAKER
            CallEndpointCompat.TYPE_BLUETOOTH -> AudioRoute.BLUETOOTH
            CallEndpointCompat.TYPE_EARPIECE, CallEndpointCompat.TYPE_WIRED_HEADSET -> AudioRoute.EARPIECE
            else -> null
        }
    }
}
