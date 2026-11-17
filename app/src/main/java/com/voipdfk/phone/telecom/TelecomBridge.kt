package com.voipdfk.phone.telecom

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.OutcomeReceiver
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.Connection
import android.telecom.DisconnectCause
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.util.Log
import androidx.annotation.RequiresApi
import com.voipdfk.phone.R
import com.voipdfk.phone.sip.AudioRoute
import com.voipdfk.phone.sip.CallDirection
import com.voipdfk.phone.sip.CallInfo
import com.voipdfk.phone.sip.CallStatus
import com.voipdfk.phone.sip.SipEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Déclare chaque appel SIP au système d'appels d'Android (Telecom, mode « self-managed », Android 8+).
 * Android Auto, les montres et les casques Bluetooth voient alors l'appel et peuvent répondre,
 * raccrocher ou mettre en attente ; Android met aussi notre appel en attente si un appel GSM arrive.
 * Le moteur SIP reste la seule source de vérité : ce pont ne fait que refléter son état.
 * Construit seulement sur Android 8+ (voir AppContainer).
 */
@RequiresApi(Build.VERSION_CODES.O)
class TelecomBridge(private val context: Context, private val engine: SipEngine, private val scope: CoroutineScope) {
    private var trackedId: String? = null

    fun start() {
        // FEATURE_CONNECTION_SERVICE est remplacé par FEATURE_TELECOM depuis Android 13.
        val feature = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) PackageManager.FEATURE_TELECOM
        else @Suppress("DEPRECATION") PackageManager.FEATURE_CONNECTION_SERVICE
        if (!context.packageManager.hasSystemFeature(feature)) return
        try {
            telecom().registerPhoneAccount(
                PhoneAccount.builder(handle(), context.getString(R.string.app_name))
                    .setCapabilities(PhoneAccount.CAPABILITY_SELF_MANAGED)
                    .addSupportedUriScheme(PhoneAccount.SCHEME_SIP)
                    .build()
            )
        } catch (e: Exception) {
            Log.w(TAG, "Telecom indisponible : ${e.javaClass.simpleName}")
            return
        }
        scope.launch { engine.currentCall.collect { sync(it) } }
    }

    private fun sync(info: CallInfo?) {
        if (info?.id != trackedId) {
            connection?.end()
            trackedId = info?.id
            if (info != null) declare(info)
        }
        if (info != null) connection?.sync(info)
    }

    @SuppressLint("MissingPermission") // MANAGE_OWN_CALLS suffit (permission normale) ; SecurityException capturée.
    private fun declare(info: CallInfo) {
        val address = Uri.fromParts(PhoneAccount.SCHEME_SIP, info.remoteNumber, null)
        try {
            if (info.direction == CallDirection.INCOMING) {
                telecom().addNewIncomingCall(handle(), Bundle().apply {
                    putParcelable(TelecomManager.EXTRA_INCOMING_CALL_ADDRESS, address)
                })
            } else {
                telecom().placeCall(address, Bundle().apply {
                    putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle())
                })
            }
        } catch (e: Exception) {
            // L'appel SIP continue sans Telecom (pas d'Android Auto pour cet appel).
            Log.w(TAG, "Appel non déclaré à Telecom : ${e.javaClass.simpleName}")
        }
    }

    /** Appelé par [VoipConnectionService] quand Android accepte l'appel déclaré. */
    fun createConnection(): Connection {
        val info = engine.currentCall.value
        if (info == null || info.id != trackedId) return Connection.createFailedConnection(DisconnectCause(DisconnectCause.LOCAL))
        return VoipConnection(info).also { connection = it; it.sync(info) }
    }

    private fun telecom() = context.getSystemService(TelecomManager::class.java)
    private fun handle() = PhoneAccountHandle(ComponentName(context, VoipConnectionService::class.java), "voipdfk")

    private inner class VoipConnection(info: CallInfo) : Connection() {
        private var endedHere = false

        init {
            connectionProperties = PROPERTY_SELF_MANAGED
            connectionCapabilities = CAPABILITY_HOLD or CAPABILITY_SUPPORT_HOLD or CAPABILITY_MUTE
            audioModeIsVoip = true
            setAddress(Uri.fromParts(PhoneAccount.SCHEME_SIP, info.remoteNumber, null), TelecomManager.PRESENTATION_ALLOWED)
            val name = info.remoteName ?: info.remoteNumber
            // Le mode démo ne doit jamais passer pour un vrai appel, même sur l'écran de la voiture.
            setCallerDisplayName(if (engine.isSimulated) "SIMULATION – $name" else name, TelecomManager.PRESENTATION_ALLOWED)
        }

        fun sync(info: CallInfo) {
            when (info.status) {
                CallStatus.RINGING_IN -> if (state != STATE_RINGING) setRinging()
                CallStatus.CALLING -> if (state != STATE_DIALING) setDialing()
                CallStatus.CONNECTED -> if (state != STATE_ACTIVE) setActive()
                CallStatus.ON_HOLD -> if (state != STATE_HOLDING) setOnHold()
                CallStatus.ENDED -> end()
            }
        }

        fun end() {
            if (connection === this) connection = null
            if (state == STATE_DISCONNECTED) return
            setDisconnected(DisconnectCause(if (endedHere) DisconnectCause.LOCAL else DisconnectCause.REMOTE))
            destroy()
        }

        // Actions venant d'Android (voiture, montre, casque, appel GSM entrant).
        override fun onAnswer() = engine.answer()
        override fun onReject() { endedHere = true; engine.reject() }
        override fun onDisconnect() { endedHere = true; engine.hangup() }
        override fun onAbort() { endedHere = true; engine.hangup() }
        override fun onHold() = engine.setHold(true)
        override fun onUnhold() = engine.setHold(false)
        override fun onPlayDtmfTone(c: Char) = engine.sendDtmf(c)

        @Volatile var endpoints: List<CallEndpoint> = emptyList()
        @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        override fun onAvailableCallEndpointsChanged(list: List<CallEndpoint>) { endpoints = list }
    }

    companion object {
        private const val TAG = "TelecomBridge"

        @Volatile private var connection: TelecomBridge.VoipConnection? = null

        /**
         * Avec Telecom, le routage audio doit passer par la connexion, pas par AudioManager.
         * Retourne false si aucun appel n'est déclaré : l'appelant route alors lui-même.
         */
        fun routeAudio(route: AudioRoute): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val c = connection ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                // Android 14+ : setAudioRoute est souvent ignoré, il faut demander un « endpoint ».
                val type = when (route) {
                    AudioRoute.EARPIECE -> CallEndpoint.TYPE_EARPIECE
                    AudioRoute.SPEAKER -> CallEndpoint.TYPE_SPEAKER
                    AudioRoute.BLUETOOTH -> CallEndpoint.TYPE_BLUETOOTH
                }
                val ep = c.endpoints.firstOrNull { it.endpointType == type }
                    ?: c.endpoints.firstOrNull { route == AudioRoute.EARPIECE && it.endpointType == CallEndpoint.TYPE_WIRED_HEADSET }
                if (ep != null) {
                    c.requestCallEndpointChange(ep, Runnable::run, object : OutcomeReceiver<Void, CallEndpointException> {
                        override fun onResult(r: Void?) = Unit
                        override fun onError(e: CallEndpointException) { Log.w(TAG, "Route audio refusée : ${e.code}") }
                    })
                    return true
                }
            }
            @Suppress("DEPRECATION") // requestCallEndpointChange (API 34) n'existe pas sur 8–13.
            c.setAudioRoute(
                when (route) {
                    AudioRoute.EARPIECE -> CallAudioState.ROUTE_WIRED_OR_EARPIECE
                    AudioRoute.SPEAKER -> CallAudioState.ROUTE_SPEAKER
                    AudioRoute.BLUETOOTH -> CallAudioState.ROUTE_BLUETOOTH
                }
            )
            return true
        }
    }
}
