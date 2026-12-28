package com.voipdfk.phone.chat

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import com.voipdfk.phone.R
import com.voipdfk.phone.service.RingAction
import com.voipdfk.phone.service.currentRingAction
import com.voipdfk.phone.service.vibrate

/** Son et vibration d'un Wizz : joués par l'app si la conversation est à l'écran, sinon par le canal de notification. */
object WizzAlert {
    val PATTERN = longArrayOf(0, 120, 60, 120, 60, 120, 60, 250)
    val ATTRS: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    /** Référence gardée : sinon le ramasse-miettes peut couper le son. */
    private var player: MediaPlayer? = null

    /** Par nom et non par numéro : Android garde l'adresse dans le canal, et le numéro change d'une version à l'autre. */
    fun soundUri(context: Context): Uri = Uri.parse("android.resource://${context.packageName}/raw/wizz")

    fun play(context: Context) {
        val action = currentRingAction(context)
        if (action == RingAction.NONE) return
        vibrate(context, PATTERN, -1, ATTRS)
        if (action != RingAction.RING_AND_VIBRATE) return
        player?.release()
        player = MediaPlayer.create(context, R.raw.wizz, ATTRS, 0)?.apply { start() }
    }
}
