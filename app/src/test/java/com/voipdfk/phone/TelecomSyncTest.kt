package com.voipdfk.phone

import com.voipdfk.phone.sip.CallDirection
import com.voipdfk.phone.sip.CallInfo
import com.voipdfk.phone.sip.CallStatus
import com.voipdfk.phone.telecom.EngineCommand
import com.voipdfk.phone.telecom.RemoteRequest
import com.voipdfk.phone.telecom.TelecomAction
import com.voipdfk.phone.telecom.TelecomAction.ADD
import com.voipdfk.phone.telecom.TelecomAction.DISCONNECT_REMOTE
import com.voipdfk.phone.telecom.TelecomAction.SET_ACTIVE
import com.voipdfk.phone.telecom.TelecomAction.SET_INACTIVE
import com.voipdfk.phone.telecom.TelecomSync
import org.junit.Assert.assertEquals
import org.junit.Test

class TelecomSyncTest {
    @Test fun newCallIsAdded() = assertEquals(listOf(ADD), TelecomSync.actions(null, CallStatus.CALLING))
    @Test fun incomingRingingIsAdded() = assertEquals(listOf(ADD), TelecomSync.actions(null, CallStatus.RINGING_IN))
    @Test fun connectedSetsActive() = assertEquals(listOf(SET_ACTIVE), TelecomSync.actions(CallStatus.CALLING, CallStatus.CONNECTED))
    @Test fun holdSetsInactive() = assertEquals(listOf(SET_INACTIVE), TelecomSync.actions(CallStatus.CONNECTED, CallStatus.ON_HOLD))
    @Test fun unholdSetsActive() = assertEquals(listOf(SET_ACTIVE), TelecomSync.actions(CallStatus.ON_HOLD, CallStatus.CONNECTED))
    @Test fun endedDisconnects() = assertEquals(listOf(DISCONNECT_REMOTE), TelecomSync.actions(CallStatus.CONNECTED, CallStatus.ENDED))
    @Test fun sameStatusDoesNothing() = assertEquals(emptyList<TelecomAction>(), TelecomSync.actions(CallStatus.CONNECTED, CallStatus.CONNECTED))
    @Test fun demoNameIsMarked() = assertEquals("SIMULATION – VE2VB Benoît",
        TelecomSync.displayName(CallInfo("1", "1001", "VE2VB Benoît", CallDirection.INCOMING, CallStatus.RINGING_IN), simulated = true))
    @Test fun numberUsedWhenNoName() = assertEquals("1981",
        TelecomSync.displayName(CallInfo("1", "1981", null, CallDirection.OUTGOING, CallStatus.CALLING), simulated = false))

    @Test fun remoteInactiveHoldsNotHangsUp() = assertEquals(EngineCommand.HOLD, TelecomSync.engineCommandFor(RemoteRequest.SET_INACTIVE, ringing = false))
    @Test fun remoteActiveUnholds() = assertEquals(EngineCommand.UNHOLD, TelecomSync.engineCommandFor(RemoteRequest.SET_ACTIVE, ringing = false))
    @Test fun disconnectWhileRingingRejects() = assertEquals(EngineCommand.REJECT, TelecomSync.engineCommandFor(RemoteRequest.DISCONNECT, ringing = true))
    @Test fun disconnectInCallHangsUp() = assertEquals(EngineCommand.HANGUP, TelecomSync.engineCommandFor(RemoteRequest.DISCONNECT, ringing = false))
}
