package com.voipdfk.phone.sip

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Moteur utilisé tant que PJSIP n'est pas compilé dans l'APK (voir docs/PJSIP.md).
 * Il ne simule rien : toute tentative d'enregistrement renvoie EngineUnavailable.
 */
class UnavailableSipEngine : SipEngine {
    override val isAvailable = false
    override val isSimulated = false
    private val _registration = MutableStateFlow<RegistrationState>(RegistrationState.Unregistered)
    override val registration: StateFlow<RegistrationState> = _registration
    override val currentCall: StateFlow<CallInfo?> = MutableStateFlow(null)
    override val blfStates: StateFlow<Map<String, BlfState>> = MutableStateFlow(emptyMap())

    override fun register(account: SipAccount) { _registration.value = RegistrationState.EngineUnavailable }
    override fun unregister() { _registration.value = RegistrationState.Unregistered }
    override fun onNetworkChanged() = Unit
    override fun makeCall(number: String) = Unit
    override fun answer() = Unit
    override fun reject() = Unit
    override fun hangup() = Unit
    override fun setMuted(muted: Boolean) = Unit
    override fun setHold(onHold: Boolean) = Unit
    override fun setAudioRoute(route: AudioRoute) = Unit
    override fun sendDtmf(digit: Char) = Unit
    override fun transfer(target: String) = Unit
    override fun subscribeBlf(extension: String) = Unit
    override fun unsubscribeBlf(extension: String) = Unit
}
