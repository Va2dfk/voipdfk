package com.voipdfk.phone.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Identifiants SIP chiffrés en AES-256-GCM avec une clé non exportable de l'Android Keystore.
 * Seul le texte chiffré (et l'IV) est stocké dans un fichier de préférences privé,
 * exclu des sauvegardes (res/xml/backup_rules.xml, data_extraction_rules.xml).
 */
class CredentialStore(context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    data class Credentials(val extension: String, val password: String) {
        override fun toString() = "Credentials($extension, ****)"
    }

    fun save(credentials: Credentials) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(credentials.password.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString(K_EXT, credentials.extension)
            .putString(K_IV, b64(cipher.iv))
            .putString(K_PWD, b64(encrypted))
            .apply()
    }

    fun load(): Credentials? {
        val ext = prefs.getString(K_EXT, null) ?: return null
        val iv = prefs.getString(K_IV, null) ?: return null
        val pwd = prefs.getString(K_PWD, null) ?: return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, unb64(iv)))
            Credentials(ext, String(cipher.doFinal(unb64(pwd)), Charsets.UTF_8))
        } catch (e: Exception) {
            // Clé perdue (réinstallation, restauration) : données illisibles, on les efface.
            clear()
            null
        }
    }

    /** Efface les identifiants ET supprime la clé du Keystore. */
    fun clear() {
        prefs.edit().clear().apply()
        runCatching { keyStore().deleteEntry(ALIAS) }
    }

    private fun keyStore() = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private fun key(): SecretKey {
        (keyStore().getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun b64(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)

    private companion object {
        const val FILE = "voipdfk_secure"
        const val ALIAS = "voipdfk_sip_credentials"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val K_EXT = "ext"
        const val K_IV = "iv"
        const val K_PWD = "pwd"
    }
}
