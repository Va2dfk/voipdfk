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
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import com.voipdfk.phone.MainActivity
import com.voipdfk.phone.R
import com.voipdfk.phone.VoipDfkApp
import com.voipdfk.phone.chat.callerName
import com.voipdfk.phone.settings.AppLanguage
import com.voipdfk.phone.sip.CallInfo
import com.voipdfk.phone.sip.CallStatus
import com.voipdfk.phone.sip.RegistrationState
import com.voipdfk.phone.telecom.TelecomSync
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
    private val ringer by lazy { IncomingRinger(this) }
    private var ringtones: Map<String, String> = emptyMap()

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(AppLanguage.wrap(newBase))

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        createChannels(this)
        // startForeground doit être appelé vite après startForegroundService.
        promote(STATUS_ID, statusNotification(getString(R.string.state_registering), null), inCall = false, withMic = false)
        val c = (application as VoipDfkApp).container
        scope.launch {
            combine(c.session.state, c.session.extension, c.engine.currentCall) { s, e, call -> Triple(s, e, call) }
                .collect { (state, ext, call) -> render(state, ext, call) }
        }
        scope.launch { c.prefs.ringtones.collect { ringtones = it } }
        scope.launch {
            var last = 0
            c.engine.voicemail.collect { n ->
                val count = n ?: return@collect
                val nm = getSystemService(NotificationManager::class.java)
                if (count > last) nm.notify(VOICEMAIL_ID, voicemailNotification(count))
                else if (count == 0) nm.cancel(VOICEMAIL_ID)
                last = count
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val engine = (application as VoipDfkApp).container.engine
        when (intent?.action) {
            ACTION_EXIT -> exitApp()
            ACTION_ANSWER -> engine.answer()
            ACTION_DECLINE -> engine.reject()
            ACTION_HANGUP -> engine.hangup()
        }
        return START_STICKY
    }

    /** « Quitter » : désenregistrement SIP, fermeture des écrans ; le service s'arrête avec la session. */
    private fun exitApp() {
        (application as VoipDfkApp).container.session.disconnect()
        getSystemService(ActivityManager::class.java).appTasks.forEach { it.finishAndRemoveTask() }
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        ringer.stop()
        scope.cancel()
        super.onDestroy()
    }

    private fun render(state: RegistrationState, ext: String?, call: CallInfo?) {
        val status = when (state) {
            RegistrationState.Registered -> getString(R.string.service_connected, ext ?: "")
            RegistrationState.Registering -> getString(R.string.state_registering)
            RegistrationState.ServerUnreachable -> getString(R.string.service_reconnecting)
            else -> getString(R.string.state_unregistered)
        }
        val live = call != null && call.status != CallStatus.ENDED
        val inCall = call != null && call.status != CallStatus.RINGING_IN
        // Le micro en arrière-plan exige le type « microphone » ; Android ne l'autorise que si
        // l'app est visible à ce moment (c'est le cas quand l'utilisateur répond ou compose).
        // Android impose que le CallStyle en cours d'appel soit la notification du service de premier plan.
        val notification = if (call != null && live) callNotification(call) else statusNotification(status, null)
        // ID distinct par état : le passage à « sonnerie » est ainsi une nouvelle publication qui alerte (son, heads-up) sur CHANNEL_CALLS.
        val id = when { call == null || !live -> STATUS_ID; call.status == CallStatus.RINGING_IN -> RINGING_ID; else -> ONGOING_ID }
        promote(id, notification, inCall = live, withMic = inCall)
        if (live && call?.status == CallStatus.RINGING_IN) ringer.start(ringtones[call.remoteNumber]?.let(Uri::parse))
        else ringer.stop()
    }

    private fun promote(id: Int, notification: Notification, inCall: Boolean, withMic: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            startForeground(id, notification)
            return
        }
        var type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        if (inCall && Build.VERSION.SDK_INT >= 34) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
        if (withMic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        try {
            startForeground(id, notification, type)
        } catch (e: Exception) {
            Log.w(TAG, "FGS type refusé : ${e.javaClass.simpleName}")
            // Type micro/phoneCall refusé (app en arrière-plan) : retirer d'abord le micro, puis phoneCall, plutôt que planter.
            when {
                withMic -> promote(id, notification, inCall, withMic = false)
                inCall -> promote(id, notification, inCall = false, withMic = false)
                else -> throw e
            }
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

    private fun voicemailNotification(count: Int): Notification =
        NotificationCompat.Builder(this, CHANNEL_VOICEMAIL)
            .setSmallIcon(R.drawable.ic_stat_voipdfk)
            .setContentTitle(getString(R.string.voicemail))
            .setContentText(resources.getQuantityString(R.plurals.voicemail_new, count, count))
            .setNumber(count)
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .build()

    private fun actionIntent(code: Int, action: String): PendingIntent = PendingIntent.getService(
        this, code, Intent(this, SipForegroundService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** CallStyle exigé par Android pour un appel déclaré à Telecom ; le nom porte « SIMULATION » en démo. */
    private fun callNotification(call: CallInfo): Notification {
        val sim = (application as VoipDfkApp).container.engine.isSimulated
        val c = (application as VoipDfkApp).container
        val named = call.copy(remoteName = callerName(call.remoteNumber, call.remoteName, c.callContacts.value))
        val person = Person.Builder().setName(TelecomSync.displayName(named, sim)).setImportant(true).build()
        val ringing = call.status == CallStatus.RINGING_IN
        val b = NotificationCompat.Builder(this, if (ringing) CHANNEL_CALLS else CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_stat_voipdfk)
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (ringing) {
            b.setStyle(NotificationCompat.CallStyle.forIncomingCall(person, actionIntent(3, ACTION_DECLINE), actionIntent(4, ACTION_ANSWER)))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                // Écran verrouillé/éteint : ouvre directement l'écran d'appel entrant.
                .setFullScreenIntent(openAppIntent(), true)
        } else {
            b.setStyle(NotificationCompat.CallStyle.forOngoingCall(person, actionIntent(5, ACTION_HANGUP)))
        }
        return b.build()
    }

    companion object {
        private const val TAG = "SipFgService"
        private const val STATUS_ID = 1
        private const val RINGING_ID = 2
        private const val ONGOING_ID = 3
        private const val VOICEMAIL_ID = 4
        private const val CHANNEL_VOICEMAIL = "voicemail_v1"
        private const val ACTION_EXIT = "com.voipdfk.phone.action.EXIT"
        private const val ACTION_ANSWER = "com.voipdfk.phone.action.ANSWER"
        private const val ACTION_DECLINE = "com.voipdfk.phone.action.DECLINE"
        private const val ACTION_HANGUP = "com.voipdfk.phone.action.HANGUP"
        // v2 : importance normale pour que l'icône apparaisse dans la barre d'état (un canal « LOW » est masqué).
        private const val CHANNEL_STATUS = "sip_status_v2"
        // v2 : canal muet, la sonnerie et la vibration viennent d'IncomingRinger (sinon double son).
        private const val CHANNEL_CALLS = "incoming_calls_v2"

        fun createChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.deleteNotificationChannel("sip_status")
            nm.deleteNotificationChannel("incoming_calls_v1")
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_STATUS, context.getString(R.string.channel_status), NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { setShowBadge(false); setSound(null, null); enableVibration(false) }
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_CALLS, context.getString(R.string.channel_calls), NotificationManager.IMPORTANCE_HIGH)
                    .apply { setSound(null, null); enableVibration(false) }
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_VOICEMAIL, context.getString(R.string.voicemail), NotificationManager.IMPORTANCE_DEFAULT)
            )
        }

        /** Vrai entre onCreate et onDestroy (le démarrage peut être refusé en arrière-plan). */
        @Volatile var running = false
            private set

        fun start(context: Context) {
            val i = Intent(context, SipForegroundService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(i) else context.startService(i)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Démarrage du service refusé : ${e.javaClass.simpleName}")
                // Démarrage refusé depuis l'arrière-plan (Android 12+) : il sera relancé à la prochaine ouverture.
            }
        }

        fun stop(context: Context) = context.stopService(Intent(context, SipForegroundService::class.java))
    }
}
