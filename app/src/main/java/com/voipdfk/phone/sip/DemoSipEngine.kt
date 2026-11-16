package com.voipdfk.phone.sip

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * SIMULATION — aucun paquet réseau n'est émis. Sert uniquement à parcourir l'interface
 * (builds debug, option « Mode démonstration »). L'UI affiche un bandeau SIMULATION.
 */
class DemoSipEngine(private val scope: CoroutineScope) : SipEngine {
    override val isAvailable = true
    override val isSimulated = true
    private val _registration = MutableStateFlow<RegistrationState>(RegistrationState.Unregistered)
    override val registration: StateFlow<RegistrationState> = _registration
    private val _call = MutableStateFlow<CallInfo?>(null)
    override val currentCall: StateFlow<CallInfo?> = _call
    private val _blf = MutableStateFlow<Map<String, BlfState>>(emptyMap())
    override val blfStates: StateFlow<Map<String, BlfState>> = _blf
    private var callJob: Job? = null

    override fun register(account: SipAccount) {
        scope.launch {
            _registration.value = RegistrationState.Registering
            delay(800)
            _registration.value = RegistrationState.Registered
        }
    }

    override fun unregister() {
        hangup()
        _registration.value = RegistrationState.Unregistered
        _blf.value = emptyMap()
    }

    override fun onNetworkChanged() = Unit

    override fun makeCall(number: String) {
        if (_call.value != null) return
        _call.value = CallInfo(newId(), number, null, CallDirection.OUTGOING, CallStatus.CALLING)
        callJob = scope.launch {
            delay(1500)
            _call.update { it?.copy(status = CallStatus.CONNECTED, connectedAtMillis = System.currentTimeMillis()) }
        }
    }

    /** Déclenche un faux appel entrant (bouton de démonstration). */
    fun simulateIncoming(number: String, name: String?) {
        if (_call.value != null) return
        _call.value = CallInfo(newId(), number, name, CallDirection.INCOMING, CallStatus.RINGING_IN)
    }

    override fun answer() {
        _call.update { it?.copy(status = CallStatus.CONNECTED, connectedAtMillis = System.currentTimeMillis()) }
    }

    override fun reject() = end()
    override fun hangup() = end()

    private fun end() {
        callJob?.cancel()
        _call.value = null
    }

    override fun setMuted(muted: Boolean) = _call.update { it?.copy(muted = muted) }
    override fun setHold(onHold: Boolean) =
        _call.update { it?.copy(status = if (onHold) CallStatus.ON_HOLD else CallStatus.CONNECTED) }
    override fun setAudioRoute(route: AudioRoute) = _call.update { it?.copy(audioRoute = route) }
    override fun sendDtmf(digit: Char) = Unit
    override fun transfer(target: String) = end()

    override fun subscribeBlf(extension: String) {
        val fake = BlfState.entries[(extension.hashCode() and 0x7fffffff) % 4 + 1]
        _blf.update { it + (extension to fake) }
    }

    override fun unsubscribeBlf(extension: String) = _blf.update { it - extension }

    private fun newId() = System.nanoTime().toString()
}
