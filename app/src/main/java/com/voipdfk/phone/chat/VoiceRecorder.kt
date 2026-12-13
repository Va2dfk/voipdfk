package com.voipdfk.phone.chat

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import java.io.File
import java.util.UUID

/** Message vocal : AAC mono 16 kHz, 32 kbit/s, arrêt automatique à [Messages.VOICE_MAX_MS]. */
class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L
    private var limitReached = false

    val elapsedMs: Long get() = if (recorder == null) 0 else SystemClock.elapsedRealtime() - startedAt

    /** false si le micro est indisponible. [onLimit] est appelé quand la durée maximale est atteinte. */
    fun start(onLimit: () -> Unit): Boolean {
        cancel()
        val f = File(File(context.cacheDir, "voice").apply { mkdirs() }, "${UUID.randomUUID()}.m4a")
        @Suppress("DEPRECATION")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
        return try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(16_000)
            r.setAudioEncodingBitRate(32_000)
            r.setMaxDuration(Messages.VOICE_MAX_MS)
            r.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) { limitReached = true; onLimit() }
            }
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            recorder = r; file = f; startedAt = SystemClock.elapsedRealtime(); limitReached = false
            true
        } catch (e: Exception) {
            r.release(); f.delete()
            false
        }
    }

    /** Fichier enregistré, ou null s'il fait moins d'une seconde ou si l'enregistrement a échoué. */
    fun stop(): File? {
        val r = recorder ?: return null
        val f = file
        val long = elapsedMs >= 1_000
        // Après l'arrêt automatique, stop() peut échouer alors que le fichier est complet.
        val ok = runCatching { r.stop() }.isSuccess || limitReached
        r.release()
        recorder = null; file = null
        return if (ok && long) f else { f?.delete(); null }
    }

    fun cancel() { stop()?.delete() }
}
