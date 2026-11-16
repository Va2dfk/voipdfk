package com.voipdfk.phone.update

import com.voipdfk.phone.BuildConfig
import com.voipdfk.phone.data.httpsGet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Version publiée sur le site (format : docs/MISE_A_JOUR.md). */
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String,
    /** SHA-256 (hex) de l'APK, optionnel : vérifié après téléchargement s'il est fourni. */
    val sha256: String?,
)

/** États de la fenêtre de mise à jour. */
sealed interface UpdateUi {
    val info: UpdateInfo
    data class Available(override val info: UpdateInfo) : UpdateUi
    /** progress : 0..1, ou -1 si la taille est inconnue. */
    data class Downloading(override val info: UpdateInfo, val progress: Float) : UpdateUi
    data class Ready(override val info: UpdateInfo, val apk: java.io.File) : UpdateUi
    /** message : détail technique ou null (erreur réseau) ; corrupted : SHA-256 différent. */
    data class Failed(override val info: UpdateInfo, val message: String?, val corrupted: Boolean = false) : UpdateUi
}

object UpdateChecker {

    /** null si aucune mise à jour, fichier absent ou réseau indisponible (silencieux). */
    suspend fun check(english: Boolean): UpdateInfo? = withContext(Dispatchers.IO) {
        // Version Google Play : aucune vérification, c'est le Play Store qui met à jour.
        if (BuildConfig.UPDATE_URL.isBlank()) return@withContext null
        runCatching {
            parse(httpsGet(BuildConfig.UPDATE_URL), BuildConfig.VERSION_CODE, english)
        }.getOrNull()
    }

    /** Ne retient que les versions plus récentes avec un lien HTTPS vers un APK. */
    /** [english] : utiliser « notes_en » s'il existe (sinon « notes »). */
    fun parse(json: String, currentVersionCode: Int, english: Boolean = false): UpdateInfo? {
        val o = JSONObject(json)
        val info = UpdateInfo(
            versionCode = o.getInt("versionCode"),
            versionName = o.optString("versionName"),
            apkUrl = o.getString("apkUrl"),
            notes = o.optString("notes_en").takeIf { english && it.isNotBlank() } ?: o.optString("notes"),
            sha256 = o.optString("sha256").trim().lowercase().takeIf { it.matches(Regex("[0-9a-f]{64}")) },
        )
        return info.takeIf { it.versionCode > currentVersionCode && it.apkUrl.startsWith("https://") }
    }
}
