package com.voipdfk.phone.sip

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.voipdfk.phone.BuildConfig
import com.voipdfk.phone.telecom.TelecomBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.pjsip.pjsua2.Account
import org.pjsip.pjsua2.AccountConfig
import org.pjsip.pjsua2.AudioMedia
import org.pjsip.pjsua2.AuthCredInfo
import org.pjsip.pjsua2.Buddy
import org.pjsip.pjsua2.BuddyConfig
import org.pjsip.pjsua2.Call
import org.pjsip.pjsua2.CallOpParam
import org.pjsip.pjsua2.Endpoint
import org.pjsip.pjsua2.EpConfig
import org.pjsip.pjsua2.IpChangeParam
import org.pjsip.pjsua2.OnCallMediaStateParam
import org.pjsip.pjsua2.OnCallStateParam
import org.pjsip.pjsua2.OnIncomingCallParam
import org.pjsip.pjsua2.OnRegStateParam
import org.pjsip.pjsua2.OnMwiInfoParam
import org.pjsip.pjsua2.TransportConfig
import org.pjsip.pjsua2.pjmedia_type
import org.pjsip.pjsua2.pjrpid_activity
import org.pjsip.pjsua2.pjsip_inv_state
import org.pjsip.pjsua2.pjsip_status_code
import org.pjsip.pjsua2.pjsip_transport_type_e
import org.pjsip.pjsua2.pjsua_buddy_status
import org.pjsip.pjsua2.pjsua_call_flag
import org.pjsip.pjsua2.pjsua_call_media_status
import java.util.concurrent.Executors

/**
 * Moteur SIP réel basé sur PJSUA2 (bindings SWIG générés par tools/build-pjsua2.sh).
 * Toutes les opérations PJSUA2 passent par un thread unique enregistré auprès de pjlib ;
 * les callbacks arrivent sur les threads de PJSIP et ne font que publier des StateFlow.
 */
class PjsipEngine(context: Context) : SipEngine {
    override val isAvailable = true
    override val isSimulated = false

    private val _registration = MutableStateFlow<RegistrationState>(RegistrationState.Unregistered)
    override val registration: StateFlow<RegistrationState> = _registration
    private val _call = MutableStateFlow<CallInfo?>(null)
    override val currentCall: StateFlow<CallInfo?> = _call
    private val _blf = MutableStateFlow<Map<String, BlfState>>(emptyMap())
    override val blfStates: StateFlow<Map<String, BlfState>> = _blf
    private val _voicemail = MutableStateFlow<Int?>(null)
    override val voicemail: StateFlow<Int?> = _voicemail

    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val pj = Executors.newSingleThreadExecutor { Thread(it, "pjsua2") }
    private lateinit var ep: Endpoint
    @Volatile private var account: SipAcc? = null
    private var accountDomain = ""
    @Volatile private var call: SipCall? = null
    @Volatile private var callMedia: AudioMedia? = null
    private val buddies = mutableMapOf<String, SipBuddy>()
    // Appels raccrochés en attente de DISCONNECTED : sans référence Java, le GC pourrait détruire l'objet
    // natif (finalize SWIG, hors fil pjlib) avant que PJSIP n'appelle onCallState → plantage natif.
    private val ending: MutableSet<SipCall> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var wantedRoute: AudioRoute? = null

    init {
        // L'icône haut-parleur montre la route réelle choisie par Android, pas la demande.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            scope.launch {
                TelecomBridge.audioRoute.collect { r -> if (r != null) _call.update { it?.copy(audioRoute = r) } }
            }
        }
        pj.execute {
            System.loadLibrary("c++_shared")
            System.loadLibrary("pjsua2")
            ep = Endpoint()
            ep.libCreate()
            val cfg = EpConfig()
            cfg.uaConfig.userAgent = "VoipDFK-Phone/${BuildConfig.VERSION_NAME}"
            cfg.logConfig.level = if (BuildConfig.DEBUG) 4 else 1
            cfg.logConfig.consoleLevel = cfg.logConfig.level
            ep.libInit(cfg)
            ep.transportCreate(pjsip_transport_type_e.PJSIP_TRANSPORT_UDP, TransportConfig().apply { port = 0 })
            ep.libStart()
        }
    }

    private fun onPj(block: () -> Unit) = pj.execute {
        try {
            block()
        } catch (e: Exception) {
            _registration.update { if (it == RegistrationState.Registered) it else RegistrationState.Error(e.message ?: "PJSIP") }
        }
    }

    // ---------- Enregistrement ----------

    override fun register(account: SipAccount) = onPj {
        this.account?.let { it.shutdown(); it.delete() }
        _registration.value = RegistrationState.Registering
        accountDomain = "${account.domain}:${account.port}"
        val cfg = AccountConfig()
        cfg.idUri = "sip:${account.extension}@$accountDomain"
        cfg.regConfig.registrarUri = "sip:$accountDomain"
        cfg.regConfig.retryIntervalSec = 60
        cfg.sipConfig.authCreds.add(AuthCredInfo("digest", "*", account.extension, 0, account.password))
        // Derrière un NAT mobile : réécrire Contact/Via à partir de la réponse du serveur.
        cfg.natConfig.contactRewriteUse = 1
        cfg.natConfig.viaRewriteUse = 1
        cfg.natConfig.sdpNatRewriteUse = 1
        this.account = SipAcc().also { it.create(cfg) }
    }

    override fun unregister() = onPj {
        hangupInternal()
        buddies.values.forEach { it.delete() }
        buddies.clear()
        _blf.value = emptyMap()
        _voicemail.value = null
        account?.let { it.shutdown(); it.delete() }
        account = null
        _registration.value = RegistrationState.Unregistered
    }

    override fun onNetworkChanged() = onPj { if (account != null) ep.handleIpChange(IpChangeParam()) }

    private inner class SipAcc : Account() {
        override fun onRegState(prm: OnRegStateParam) {
            val code = prm.code
            _registration.value = when {
                code / 100 == 2 && prm.expiration > 0 -> RegistrationState.Registered
                code / 100 == 2 -> RegistrationState.Unregistered
                code == 401 || code == 403 || code == 407 -> RegistrationState.AuthFailed
                code == 408 || code == 502 || code == 503 || code == 504 || code == 0 -> RegistrationState.ServerUnreachable
                else -> RegistrationState.Error("SIP $code")
            }
            // Identifiants refusés : arrêter le compte pour ne pas réessayer en boucle (fail2ban côté FreePBX).
            if (_registration.value == RegistrationState.AuthFailed) pj.execute {
                if (account === this) { shutdown(); delete(); account = null }
            }
        }

        // FreePBX envoie le MWI sans abonnement (« mailboxes » du poste) ; PJSIP accepte ces NOTIFY par défaut.
        override fun onMwiInfo(prm: OnMwiInfoParam) {
            parseMwi(prm.rdata.wholeMsg)?.let { _voicemail.value = it }
        }

        override fun onIncomingCall(prm: OnIncomingCallParam) {
            val incoming = SipCall(this, prm.callId)
            if (call != null) {
                incoming.hangup(CallOpParam().apply { statusCode = pjsip_status_code.PJSIP_SC_BUSY_HERE })
                incoming.delete()
                return
            }
            call = incoming
            val (number, name) = parseRemote(incoming.info.remoteUri)
            _call.value = CallInfo(prm.callId.toString(), number, name, CallDirection.INCOMING, CallStatus.RINGING_IN)
            incoming.answer(CallOpParam().apply { statusCode = pjsip_status_code.PJSIP_SC_RINGING })
        }
    }

    // ---------- Appels ----------

    override fun makeCall(number: String) = onPj {
        val acc = account ?: return@onPj
        if (call != null) return@onPj
        val c = SipCall(acc, -1)
        call = c
        _call.value = CallInfo(System.nanoTime().toString(), number, null, CallDirection.OUTGOING, CallStatus.CALLING)
        startAudioMode()
        c.makeCall("sip:$number@$accountDomain", CallOpParam(true))
    }

    override fun answer() = onPj {
        startAudioMode()
        call?.answer(CallOpParam().apply { statusCode = pjsip_status_code.PJSIP_SC_OK })
    }

    override fun reject() = onPj {
        call?.hangup(CallOpParam().apply { statusCode = pjsip_status_code.PJSIP_SC_DECLINE })
    }

    override fun hangup() = onPj { hangupInternal() }

    private fun hangupInternal() {
        val c = call ?: return
        // Libérer l'interface et l'audio tout de suite : sinon l'écran attend la réponse au BYE,
        // qui peut tarder (ex. boîte vocale) jusqu'à ce que le serveur raccroche lui-même.
        ending += c
        endLocally(c)
        try {
            c.hangup(CallOpParam().apply { statusCode = pjsip_status_code.PJSIP_SC_DECLINE })
        } catch (_: Exception) {
            // Appel déjà terminé côté PJSIP : rien à faire, l'état local est déjà nettoyé.
        }
    }

    private fun endLocally(c: SipCall) {
        if (call !== c) return
        callMedia = null
        call = null
        _call.value = null
        stopAudioMode()
    }

    override fun setMuted(muted: Boolean) = onPj {
        val media = callMedia ?: return@onPj
        val mic = ep.audDevManager().captureDevMedia
        if (muted) mic.stopTransmit(media) else mic.startTransmit(media)
        _call.update { it?.copy(muted = muted) }
        // Muet système = isMuted de Core-Telecom : un muet venu de l'auto se lève ainsi depuis le téléphone.
        // Posé après _call : le pont voit déjà le bon état et ne renvoie rien (pas de boucle).
        audio.isMicrophoneMute = muted
    }

    override fun setHold(onHold: Boolean) = onPj {
        val c = call ?: return@onPj
        if (onHold) c.setHold(CallOpParam(true))
        else c.reinvite(CallOpParam(true).apply { opt.flag = pjsua_call_flag.PJSUA_CALL_UNHOLD.toLong() })
        _call.update { it?.copy(status = if (onHold) CallStatus.ON_HOLD else CallStatus.CONNECTED) }
    }

    override fun sendDtmf(digit: Char) = onPj { call?.dialDtmf(digit.toString()) }

    override fun transfer(target: String) = onPj {
        call?.xfer("sip:$target@$accountDomain", CallOpParam(true))
    }

    override fun setAudioRoute(route: AudioRoute) {
        // Appel déclaré à Telecom : lui seul route l'audio (règle Google) ; _call suit TelecomBridge.audioRoute.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && TelecomBridge.routeAudio(route)) {
            // Android 12+ : c'est l'app qui possède le mode audio (MODE_IN_COMMUNICATION), donc la demande de
            // Telecom est ignorée et le son reste à l'écouteur alors que Telecom annonce SPEAKER (vu sur S20+,
            // Android 13). Secours : si l'appareil réellement actif n'est pas le bon après 1 s, on le choisit nous-mêmes.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                wantedRoute = route
                scope.launch {
                    delay(1000)
                    TelecomBridge.audioRoute.value ?: return@launch // appel terminé
                    if (wantedRoute != route || audio.communicationDevice?.type == deviceType(route)) return@launch
                    Log.w(TAG, "Route Telecom non appliquée, secours AudioManager : $route")
                    if (setCommunicationDevice(route)) _call.update { it?.copy(audioRoute = route) }
                }
            }
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!setCommunicationDevice(route)) return
        } else {
            @Suppress("DEPRECATION")
            when (route) {
                AudioRoute.SPEAKER -> { audio.stopBluetoothSco(); audio.isBluetoothScoOn = false; audio.isSpeakerphoneOn = true }
                AudioRoute.BLUETOOTH -> { audio.isSpeakerphoneOn = false; audio.startBluetoothSco(); audio.isBluetoothScoOn = true }
                AudioRoute.EARPIECE -> { audio.stopBluetoothSco(); audio.isBluetoothScoOn = false; audio.isSpeakerphoneOn = false }
            }
        }
        _call.update { it?.copy(audioRoute = route) }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun setCommunicationDevice(route: AudioRoute): Boolean {
        val device = audio.availableCommunicationDevices.firstOrNull { it.type == deviceType(route) } ?: return false
        return audio.setCommunicationDevice(device)
    }

    private fun deviceType(route: AudioRoute) = when (route) {
        AudioRoute.EARPIECE -> AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
        AudioRoute.SPEAKER -> AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        AudioRoute.BLUETOOTH -> AudioDeviceInfo.TYPE_BLUETOOTH_SCO
    }

    private fun startAudioMode() { audio.mode = AudioManager.MODE_IN_COMMUNICATION }

    private fun stopAudioMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) audio.clearCommunicationDevice()
        @Suppress("DEPRECATION") audio.isSpeakerphoneOn = false
        audio.isMicrophoneMute = false // ne pas laisser le micro système coupé après l'appel
        audio.mode = AudioManager.MODE_NORMAL
    }

    private inner class SipCall(acc: Account, callId: Int) : Call(acc, callId) {
        override fun onCallState(prm: OnCallStateParam) {
            val info = info
            when (info.state) {
                pjsip_inv_state.PJSIP_INV_STATE_CONFIRMED -> if (call === this) _call.update {
                    it?.copy(status = CallStatus.CONNECTED, connectedAtMillis = it.connectedAtMillis ?: System.currentTimeMillis())
                }
                pjsip_inv_state.PJSIP_INV_STATE_DISCONNECTED -> {
                    // Déjà nettoyé si on a raccroché nous-mêmes ; ne pas effacer un nouvel appel.
                    endLocally(this)
                    // Libération différée : ne pas détruire l'objet pendant son propre callback.
                    pj.execute { ending -= this; delete() }
                }
                else -> Unit
            }
        }

        override fun onCallMediaState(prm: OnCallMediaStateParam) {
            val info = info
            for (i in 0 until info.media.size) {
                val m = info.media[i]
                if (call === this && m.type == pjmedia_type.PJMEDIA_TYPE_AUDIO && m.status == pjsua_call_media_status.PJSUA_CALL_MEDIA_ACTIVE) {
                    val media = getAudioMedia(i)
                    callMedia = media
                    val mgr = ep.audDevManager()
                    media.startTransmit(mgr.playbackDevMedia)
                    if (_call.value?.muted != true) mgr.captureDevMedia.startTransmit(media)
                }
            }
        }
    }

    // ---------- BLF (présence PIDF sur les hints Asterisk) ----------

    override fun subscribeBlf(extension: String) = onPj {
        val acc = account ?: return@onPj
        if (extension in buddies) return@onPj
        val b = SipBuddy(extension)
        b.create(acc, BuddyConfig().apply { uri = "sip:$extension@$accountDomain"; subscribe = true })
        buddies[extension] = b
    }

    override fun unsubscribeBlf(extension: String) = onPj {
        buddies.remove(extension)?.delete() // delete() envoie SUBSCRIBE Expires: 0
        _blf.update { it - extension }
    }

    private inner class SipBuddy(private val extension: String) : Buddy() {
        override fun onBuddyState() {
            val pres = info.presStatus
            val note = pres.note.lowercase()
            val state = when {
                pres.status == pjsua_buddy_status.PJSUA_BUDDY_STATUS_OFFLINE -> BlfState.OFFLINE
                pres.status == pjsua_buddy_status.PJSUA_BUDDY_STATUS_UNKNOWN -> BlfState.UNKNOWN
                "ring" in note -> BlfState.RINGING
                pres.activity == pjrpid_activity.PJRPID_ACTIVITY_BUSY || "phone" in note || "busy" in note -> BlfState.BUSY
                else -> BlfState.IDLE
            }
            _blf.update { it + (extension to state) }
        }
    }

    companion object {
        private const val TAG = "PjsipEngine"
        /** `"VE2VB Benoît" <sip:1001@pbx:4560>` → ("1001", "VE2VB Benoît"). */
        fun parseRemote(uri: String): Pair<String, String?> {
            val name = Regex("^\\s*\"?([^\"<]*?)\"?\\s*<").find(uri)?.groupValues?.get(1)?.trim()?.ifBlank { null }
            val user = Regex("sips?:([^@;>]+)").find(uri)?.groupValues?.get(1) ?: uri
            return user to name
        }
    }
}
