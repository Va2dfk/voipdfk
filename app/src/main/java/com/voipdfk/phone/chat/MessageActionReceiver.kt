package com.voipdfk.phone.chat

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.voipdfk.phone.VoipDfkApp

/**
 * Actions de la notification de message, utilisées par Android Auto (et la montre) :
 * réponse dictée et « marquer comme lu ». Récepteur non exporté : seules nos notifications l'atteignent.
 */
class MessageActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val peer = intent.getStringExtra(EXTRA_PEER) ?: return
        val recorder = (context.applicationContext as VoipDfkApp).container.messages
        when (intent.action) {
            ACTION_REPLY -> {
                val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_REPLY)?.toString() ?: return
                recorder.send(peer, text)
                recorder.markRead(peer)
            }
            ACTION_MARK_READ -> recorder.markRead(peer)
        }
    }

    companion object {
        const val ACTION_REPLY = "com.voipdfk.phone.action.MESSAGE_REPLY"
        const val ACTION_MARK_READ = "com.voipdfk.phone.action.MESSAGE_MARK_READ"
        const val EXTRA_PEER = "peer"
        const val KEY_REPLY = "reply"
    }
}
