package com.voipdfk.phone.telecom

import android.os.Build
import android.telecom.Connection
import android.telecom.ConnectionRequest
import android.telecom.ConnectionService
import android.telecom.PhoneAccountHandle
import androidx.annotation.RequiresApi
import com.voipdfk.phone.VoipDfkApp

/** Point d'entrée d'Android Telecom : renvoie la connexion qui reflète l'appel SIP en cours. */
@RequiresApi(Build.VERSION_CODES.O)
class VoipConnectionService : ConnectionService() {
    private val bridge get() = (application as VoipDfkApp).container.telecom

    override fun onCreateIncomingConnection(account: PhoneAccountHandle?, request: ConnectionRequest?): Connection =
        bridge!!.createConnection()

    override fun onCreateOutgoingConnection(account: PhoneAccountHandle?, request: ConnectionRequest?): Connection =
        bridge!!.createConnection()
}
