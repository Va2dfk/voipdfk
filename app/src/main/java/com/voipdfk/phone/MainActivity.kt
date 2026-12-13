package com.voipdfk.phone

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.voipdfk.phone.navigation.VoipDfkRoot
import com.voipdfk.phone.settings.AppLanguage
import com.voipdfk.phone.sip.CallStatus
import com.voipdfk.phone.ui.theme.VoipDFKPhoneTheme
import com.voipdfk.phone.viewmodel.DirectoryViewModel
import com.voipdfk.phone.viewmodel.MessagesViewModel
import com.voipdfk.phone.chat.MessageRecorder
import com.voipdfk.phone.viewmodel.PhoneViewModel
import com.voipdfk.phone.viewmodel.SessionViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(AppLanguage.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Thème toujours sombre : icônes système claires quel que soit le thème du téléphone.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        val container = (application as VoipDfkApp).container
        requestCallPermissions()
        openChatFrom(intent)
        // Appel entrant : afficher l'écran d'appel par-dessus le verrouillage et allumer l'écran,
        // seulement pendant la sonnerie (sinon l'annuaire serait visible sans déverrouiller).
        lifecycleScope.launch {
            container.engine.currentCall.collect { showOverLockScreen(it?.status == CallStatus.RINGING_IN) }
        }
        setContent {
            VoipDFKPhoneTheme {
                VoipDfkRoot(
                    session = viewModel { SessionViewModel(container) },
                    phone = viewModel { PhoneViewModel(container) },
                    directory = viewModel { DirectoryViewModel(container) },
                    messages = viewModel { MessagesViewModel(container) },
                    onDemoModeChange = { enabled -> setDemoModeAndRestart(enabled) },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openChatFrom(intent)
    }

    /** Clic sur une notification de message : ouvrir la conversation (extension seulement, chiffres). */
    private fun openChatFrom(intent: Intent?) {
        if (intent?.getStringExtra(MessageRecorder.EXTRA_TOKEN) != MessageRecorder.TOKEN) return
        val peer = intent?.getStringExtra(MessageRecorder.EXTRA_PEER)?.takeIf { p -> p.isNotEmpty() && p.all { it.isDigit() } } ?: return
        (application as VoipDfkApp).container.messages.openRequest.value = peer
    }

    // XEP-0352 : le serveur retient les stanzas non urgentes tant que l'app est en arrière-plan.
    override fun onStart() { super.onStart(); (application as VoipDfkApp).container.chat.setActive(true) }
    override fun onStop() { (application as VoipDfkApp).container.chat.setActive(false); super.onStop() }

    private fun showOverLockScreen(on: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(on)
            setTurnScreenOn(on)
        } else {
            @Suppress("DEPRECATION")
            val flags = WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            if (on) window.addFlags(flags) else window.clearFlags(flags)
        }
    }

    /** Micro (obligatoire pour parler), Bluetooth (casques, Android 12+), notifications (Android 13+). */
    private fun requestCallPermissions() {
        val wanted = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(Manifest.permission.BLUETOOTH_CONNECT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        }.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (wanted.isNotEmpty()) registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
            .launch(wanted.toTypedArray())
    }

    /** Le moteur SIP est choisi au démarrage : on relance le processus après le changement. */
    private fun setDemoModeAndRestart(enabled: Boolean) {
        val container = (application as VoipDfkApp).container
        lifecycleScope.launch {
            container.engine.unregister()
            container.prefs.updateSettings { it.copy(demoMode = enabled) }
            val intent = packageManager.getLaunchIntentForPackage(packageName)!!
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            startActivity(intent)
            Runtime.getRuntime().exit(0)
        }
    }
}
