package com.voipdfk.phone.service

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.voipdfk.phone.MainActivity
import com.voipdfk.phone.R
import com.voipdfk.phone.VoipDfkApp
import com.voipdfk.phone.settings.AppLanguage
import com.voipdfk.phone.sip.CallInfo
import com.voipdfk.phone.sip.CallStatus
import com.voipdfk.phone.sip.RegistrationState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Garde le processus (et donc l'enregistrement SIP PJSIP) actif en arrière-plan,
 * avec l'icône permanente dans la barre d'état, et affiche les appels entrants.
 * Démarré/arrêté par AppContainer selon l'état de la session.
 */
class SipForegroundService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(AppLanguage.wrap(newBase))

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannels(this)
        // startForeground doit être appelé vite après startForegroundService.
        promote(statusNotification(getString(R.string.state_registering), null), withMic = false)
        val c = (application as VoipDfkApp).container
        scope.launch {
            combine(c.session.state, c.session.extension, c.engine.currentCall) { s, e, call -> Triple(s, e, call) }
                .collect { (state, ext, call) -> render(state, ext, call) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_EXIT) exitApp()
        return START_STICKY
    }

    /** « Quitter » : désenregistrement SIP, fermeture des écrans ; le service s'arrête avec la session. */
    private fun exitApp() {
        (application as VoipDfkApp).container.session.disconnect()
        getSystemService(ActivityManager::class.java).appTasks.forEach { it.finishAndRemoveTask() }
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        getSystemService(NotificationManager::class.java).cancel(CALL_ID)
        super.onDestroy()
    }

    private fun render(state: RegistrationState, ext: String?, call: CallInfo?) {
        val nm = getSystemService(NotificationManager::class.java)
        val status = when (state) {
            RegistrationState.Registered -> getString(R.string.service_connected, ext ?: "")
            RegistrationState.Registering -> getString(R.string.state_registering)
            RegistrationState.ServerUnreachable -> getString(R.string.service_reconnecting)
            else -> getString(R.string.state_unregistered)
        }
        val inCall = call != null && call.status != CallStatus.RINGING_IN
        // Le micro en arrière-plan exige le type « microphone » ; Android ne l'autorise que si
        // l'app est visible à ce moment (c'est le cas quand l'utilisateur répond ou compose).
        promote(statusNotification(status, call.takeIf { inCall }), withMic = inCall)

        if (call?.status == CallStatus.RINGING_IN) nm.notify(CALL_ID, incomingNotification(call))
        else nm.cancel(CALL_ID)
    }

    private fun promote(notification: Notification, withMic: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            startForeground(STATUS_ID, notification)
            return
        }
        var type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        if (withMic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        try {
            startForeground(STATUS_ID, notification, type)
        } catch (e: Exception) {
            // Type micro refusé (app en arrière-plan) : rester au minimum plutôt que planter.
            if (withMic) promote(notification, withMic = false) else throw e
        }
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun exitIntent(): PendingIntent = PendingIntent.getService(
        this, 1, Intent(this, SipForegroundService::class.java).setAction(ACTION_EXIT),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun statusNotification(status: String, call: CallInfo?): Notification =
        NotificationCompat.Builder(this, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_stat_voipdfk)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(call?.let { getString(R.string.service_in_call, it.remoteName ?: it.remoteNumber) } ?: status)
            .setContentIntent(openAppIntent())
            .addAction(R.drawable.ic_stat_voipdfk, getString(R.string.action_exit), exitIntent())
            .setOngoing(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setOnlyAlertOnce(true)
            .build()

    private fun incomingNotification(call: CallInfo): Notification =
        NotificationCompat.Builder(this, CHANNEL_CALLS)
            .setSmallIcon(R.drawable.ic_stat_voipdfk)
            .setContentTitle(getString(R.string.incoming_call))
            .setContentText(call.remoteName?.let { "$it (${call.remoteNumber})" } ?: call.remoteNumber)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setContentIntent(openAppIntent())
            // Écran verrouillé/éteint : ouvre directement l'écran d'appel entrant.
            .setFullScreenIntent(openAppIntent(), true)
            .setOngoing(true)
            .setAutoCancel(false)
            .build()

    companion object {
        private const val STATUS_ID = 1
        private const val ACTION_EXIT = "com.voipdfk.phone.action.EXIT"
        private const val CALL_ID = 2
        // v2 : importance normale pour que l'icône apparaisse dans la barre d'état (un canal « LOW » est masqué).
        private const val CHANNEL_STATUS = "sip_status_v2"
        private const val CHANNEL_CALLS = "incoming_calls_v1"

        fun createChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.deleteNotificationChannel("sip_status")
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_STATUS, context.getString(R.string.channel_status), NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { setShowBadge(false); setSound(null, null); enableVibration(false) }
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_CALLS, context.getString(R.string.channel_calls), NotificationManager.IMPORTANCE_HIGH)
            )
        }

        fun start(context: Context) {
            val i = Intent(context, SipForegroundService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(i) else context.startService(i)
            } catch (e: IllegalStateException) {
                // Démarrage refusé depuis l'arrière-plan (Android 12+) : il sera relancé à la prochaine ouverture.
            }
        }

        fun stop(context: Context) = context.stopService(Intent(context, SipForegroundService::class.java))
    }
}
