package com.voipdfk.phone.data

import com.voipdfk.phone.BuildConfig
import java.net.HttpURLConnection
import java.net.URL

/** GET HTTPS bloquant (à appeler hors du thread principal). Erreur si statut ≠ 200. */
fun httpsGet(url: String): String {
    require(url.startsWith("https://")) { "HTTPS obligatoire" }
    val conn = URL(url).openConnection() as HttpURLConnection
    try {
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.useCaches = false
        conn.setRequestProperty("User-Agent", "VoipDFK-Phone/${BuildConfig.VERSION_NAME}")
        if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
        return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    } finally {
        conn.disconnect()
    }
}
