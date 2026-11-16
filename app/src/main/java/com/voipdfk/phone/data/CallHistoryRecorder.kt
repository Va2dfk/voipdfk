package com.voipdfk.phone.data

import com.voipdfk.phone.sip.CallDirection
import com.voipdfk.phone.sip.CallInfo
import com.voipdfk.phone.sip.SipEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Écrit une entrée d'historique quand l'appel courant disparaît (fin d'appel). */
class CallHistoryRecorder(
    private val engine: SipEngine,
    private val prefs: PreferencesRepository,
    private val scope: CoroutineScope,
) {
    fun start() {
        scope.launch {
            var last: CallInfo? = null
            engine.currentCall.collect { call ->
                val ended = last
                if (ended != null && (call == null || call.id != ended.id)) prefs.addHistory(toEntry(ended))
                last = call
            }
        }
    }

    companion object {
        fun toEntry(call: CallInfo, now: Long = System.currentTimeMillis()): HistoryEntry {
            val connected = call.connectedAtMillis
            val type = when {
                call.direction == CallDirection.OUTGOING -> HistoryType.OUTGOING
                connected == null -> HistoryType.MISSED
                else -> HistoryType.INCOMING
            }
            val duration = if (connected == null) 0 else (now - connected) / 1000
            return HistoryEntry(call.remoteNumber, call.remoteName, type, call.startedAtMillis, duration)
        }
    }
}
