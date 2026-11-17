package com.voipdfk.phone.car

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator
import com.voipdfk.phone.BuildConfig

/** Point d'entrée Android Auto (catégorie CALLING) : l'écran de l'auto pour lancer un appel. */
class VoipCarAppService : CarAppService() {
    // Debug : tout hôte (DHU) ; release/play : hôtes Google signés seulement (liste fournie par la lib).
    override fun createHostValidator(): HostValidator =
        if (BuildConfig.DEBUG) HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        else HostValidator.Builder(applicationContext)
            .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample).build()

    override fun onCreateSession() = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen = CallListScreen(carContext)
    }
}
