package com.voipdfk.phone.service

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log

/** Ce que l'appel entrant doit faire selon le mode sonnerie et « Ne pas déranger ». */
enum class RingAction { NONE, VIBRATE, RING_AND_VIBRATE }

/** Pur (testé) : silencieux ou « Ne pas déranger » actif → rien ; vibreur → vibration ; sinon sonnerie + vibration. */
fun ringAction(ringerMode: Int, interruptionFilter: Int): RingAction = when {
    // shortcut: en mode « Priorité », on ne sonne pas (pas de contacts favoris côté SIP), à revoir si demandé.
    interruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL -> RingAction.NONE
    ringerMode == AudioManager.RINGER_MODE_SILENT -> RingAction.NONE
    ringerMode == AudioManager.RINGER_MODE_VIBRATE -> RingAction.VIBRATE
    else -> RingAction.RING_AND_VIBRATE
}

/** [ringAction] pour l'état actuel du téléphone. */
fun currentRingAction(context: Context): RingAction = ringAction(
    context.getSystemService(AudioManager::class.java).ringerMode,
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
        context.getSystemService(NotificationManager::class.java).currentInterruptionFilter
    else NotificationManager.INTERRUPTION_FILTER_ALL,
)

/** [repeat] : index de reprise en boucle, -1 = une seule fois. Null si le téléphone ne vibre pas. */
@Suppress("DEPRECATION")
fun vibrate(context: Context, pattern: LongArray, repeat: Int, attrs: AudioAttributes): Vibrator? {
    val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        context.getSystemService(VibratorManager::class.java).defaultVibrator
    else context.getSystemService(Vibrator::class.java)
    if (v == null || !v.hasVibrator()) return null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) v.vibrate(VibrationEffect.createWaveform(pattern, repeat), attrs)
    else v.vibrate(pattern, repeat)
    return v
}

/**
 * Sonnerie d'appel entrant : une app d'appel « self-managed » doit sonner elle-même (Android ne le fait pas).
 * Sonnerie choisie pour l'appelant (onglet Contacts) ou celle du téléphone, en boucle, sur le flux sonnerie, et vibration.
 */
class IncomingRinger(private val context: Context) {
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null

    /** [custom] : sonnerie choisie pour cet appelant ; null ou illisible → sonnerie du téléphone. */
    fun start(custom: Uri? = null) {
        if (player != null || vibrator != null) return
        val action = currentRingAction(context)
        if (action == RingAction.RING_AND_VIBRATE) {
            player = custom?.let(::play)
                ?: play(RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE)
                    ?: Settings.System.DEFAULT_RINGTONE_URI)
        }
        if (action != RingAction.NONE) vibrator = vibrate(context, PATTERN, 0, ATTRS)
    }

    fun stop() {
        player?.runCatching { stop(); release() }
        player = null
        vibrator?.cancel()
        vibrator = null
    }

    private fun play(uri: Uri): MediaPlayer? =
        try {
            MediaPlayer().apply {
                setAudioAttributes(ATTRS)
                setDataSource(context, uri)
                isLooping = true
                prepare()
                start()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Sonnerie impossible : ${e.javaClass.simpleName}")
            null
        }

    private companion object {
        const val TAG = "IncomingRinger"
        val PATTERN = longArrayOf(0, 1000, 1000) // 1 s de vibration, 1 s de pause, en boucle
        val ATTRS: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
    }
}
