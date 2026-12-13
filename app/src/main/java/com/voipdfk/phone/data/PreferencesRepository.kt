package com.voipdfk.phone.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.voipdfk.phone.chat.Messages
import com.voipdfk.phone.chat.TextMessage
import com.voipdfk.phone.contacts.DirectoryParsers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore by preferencesDataStore("voipdfk_prefs")

/** Préférences NON sensibles (aucun mot de passe ici : voir security/CredentialStore). */
data class UserSettings(
    val rememberCredentials: Boolean = true,
    val autoConnect: Boolean = true,
    val notifications: Boolean = true,
    val demoMode: Boolean = false,
    val sipDomainOverride: String = "",
    val sipPortOverride: Int = 0,
    val xmppDomainOverride: String = "",
    val xmppPortOverride: Int = 0,
)

class PreferencesRepository(private val context: Context) {
    private val store get() = context.dataStore

    val settings: Flow<UserSettings> = store.data.map {
        UserSettings(
            rememberCredentials = it[REMEMBER] ?: true,
            autoConnect = it[AUTO_CONNECT] ?: true,
            notifications = it[NOTIFICATIONS] ?: true,
            demoMode = it[DEMO] ?: false,
            sipDomainOverride = it[DOMAIN_OVERRIDE] ?: "",
            sipPortOverride = it[PORT_OVERRIDE] ?: 0,
            xmppDomainOverride = it[XMPP_DOMAIN_OVERRIDE] ?: "",
            xmppPortOverride = it[XMPP_PORT_OVERRIDE] ?: 0,
        )
    }

    suspend fun currentSettings() = settings.first()

    suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        store.edit {
            val s = transform(UserSettings(
                it[REMEMBER] ?: true, it[AUTO_CONNECT] ?: true, it[NOTIFICATIONS] ?: true,
                it[DEMO] ?: false, it[DOMAIN_OVERRIDE] ?: "", it[PORT_OVERRIDE] ?: 0,
                it[XMPP_DOMAIN_OVERRIDE] ?: "", it[XMPP_PORT_OVERRIDE] ?: 0,
            ))
            it[REMEMBER] = s.rememberCredentials
            it[AUTO_CONNECT] = s.autoConnect
            it[NOTIFICATIONS] = s.notifications
            it[DEMO] = s.demoMode
            it[DOMAIN_OVERRIDE] = s.sipDomainOverride
            it[PORT_OVERRIDE] = s.sipPortOverride
            it[XMPP_DOMAIN_OVERRIDE] = s.xmppDomainOverride
            it[XMPP_PORT_OVERRIDE] = s.xmppPortOverride
        }
    }

    // --- BLF : liste ordonnée, plafonnée à BlfLimits.MAX ---
    val blfExtensions: Flow<List<String>> =
        store.data.map { p -> p[BLF]?.split(',')?.filter { it.isNotBlank() } ?: emptyList() }

    suspend fun setBlfExtensions(list: List<String>) {
        store.edit { it[BLF] = list.take(com.voipdfk.phone.blf.BlfLimits.MAX).joinToString(",") }
    }

    // --- Favoris et alias (personnalisation locale uniquement) ---
    val favorites: Flow<Set<String>> = store.data.map { it[FAVORITES] ?: emptySet() }

    suspend fun toggleFavorite(extension: String) {
        store.edit {
            val cur = it[FAVORITES] ?: emptySet()
            it[FAVORITES] = if (extension in cur) cur - extension else cur + extension
        }
    }

    val aliases: Flow<Map<String, String>> = store.data.map { p ->
        val json = JSONObject(p[ALIASES] ?: "{}")
        json.keys().asSequence().associateWith { json.getString(it) }
    }

    suspend fun setAlias(extension: String, alias: String?) {
        store.edit {
            val json = JSONObject(it[ALIASES] ?: "{}")
            if (alias.isNullOrBlank()) json.remove(extension) else json.put(extension, alias.trim())
            it[ALIASES] = json.toString()
        }
    }

    /** Sonnerie choisie par extension (URI de RingtoneManager) ; absente = sonnerie du téléphone. */
    val ringtones: Flow<Map<String, String>> = store.data.map { p ->
        val json = JSONObject(p[RINGTONES] ?: "{}")
        json.keys().asSequence().associateWith { json.getString(it) }
    }

    suspend fun setRingtone(extension: String, uri: String?) {
        store.edit {
            val json = JSONObject(it[RINGTONES] ?: "{}")
            if (uri.isNullOrBlank()) json.remove(extension) else json.put(extension, uri)
            it[RINGTONES] = json.toString()
        }
    }

    // --- Numéros rapides (conférences, nodes AllStar, radio) : modifiables, défauts VOIPDFK sinon ---
    val quickDials: Flow<List<QuickDial>> =
        store.data.map { QuickDials.parseJson(it[QUICK_DIALS]) ?: QuickDials.defaults }

    suspend fun setQuickDials(list: List<QuickDial>) = store.edit { it[QUICK_DIALS] = QuickDials.toJson(list) }

    // --- Cache de l'annuaire ---
    val cachedDirectory: Flow<Pair<List<DirectoryEntry>, Long>> = store.data.map { p ->
        DirectoryParsers.parseJson(p[DIRECTORY_CACHE] ?: "") to (p[DIRECTORY_TIME] ?: 0L)
    }

    suspend fun cacheDirectory(entries: List<DirectoryEntry>) {
        store.edit {
            it[DIRECTORY_CACHE] = DirectoryParsers.toJson(entries)
            it[DIRECTORY_TIME] = System.currentTimeMillis()
        }
    }

    // --- Historique ---
    // shortcut: historique en JSON dans DataStore, plafonné à 200 entrées ; passer à Room si filtrage/pagination requis.
    val history: Flow<List<HistoryEntry>> = store.data.map { p -> parseHistory(p[HISTORY] ?: "[]") }

    suspend fun addHistory(entry: HistoryEntry) {
        store.edit {
            val list = listOf(entry) + parseHistory(it[HISTORY] ?: "[]")
            it[HISTORY] = JSONArray(list.take(200).map { h ->
                JSONObject().put("n", h.number).put("nm", h.name ?: "").put("t", h.type.name)
                    .put("s", h.startedAtMillis).put("d", h.durationSeconds)
            }).toString()
        }
    }

    suspend fun clearHistory() = store.edit { it.remove(HISTORY) }

    // --- Messages texte (XMPP) ---
    // shortcut: messages en JSON dans DataStore, plafonnés (Messages.capMessages) ; passer à Room si recherche requise.
    val messages: Flow<List<TextMessage>> = store.data.map { Messages.fromJson(it[MESSAGES] ?: "[]") }

    suspend fun updateMessages(transform: (List<TextMessage>) -> List<TextMessage>) {
        store.edit { it[MESSAGES] = Messages.toJson(Messages.capMessages(transform(Messages.fromJson(it[MESSAGES] ?: "[]")))) }
    }

    /** Les messages stockés appartiennent à un seul poste : un autre poste qui se connecte part de zéro. */
    suspend fun claimMessages(owner: String) = store.edit {
        if (it[MESSAGES_OWNER] != owner) { it.remove(MESSAGES); it.remove(LAST_MAM_ID); it[MESSAGES_OWNER] = owner }
    }

    /** Dernier stanza-id d'archive (MAM) reçu : point de départ du rattrapage. */
    suspend fun lastMamId(): String? = store.data.first()[LAST_MAM_ID]
    suspend fun setLastMamId(id: String) = store.edit { it[LAST_MAM_ID] = id }

    /** Efface aussi l'extension mémorisée, l'état de connexion et les messages (pas l'annuaire en cache). */
    suspend fun clearUserData() = store.edit {
        it.remove(AUTO_CONNECT); it.remove(REMEMBER); it.remove(MESSAGES); it.remove(LAST_MAM_ID); it.remove(MESSAGES_OWNER)
    }

    private fun parseHistory(raw: String): List<HistoryEntry> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            HistoryEntry(
                o.getString("n"), o.optString("nm").ifBlank { null },
                HistoryType.valueOf(o.getString("t")), o.getLong("s"), o.getLong("d"),
            )
        }
    }.getOrDefault(emptyList())

    private companion object {
        val REMEMBER = booleanPreferencesKey("remember")
        val AUTO_CONNECT = booleanPreferencesKey("auto_connect")
        val NOTIFICATIONS = booleanPreferencesKey("notifications")
        val DEMO = booleanPreferencesKey("demo_mode")
        val DOMAIN_OVERRIDE = stringPreferencesKey("sip_domain_override")
        val PORT_OVERRIDE = intPreferencesKey("sip_port_override")
        val BLF = stringPreferencesKey("blf")
        val FAVORITES = stringSetPreferencesKey("favorites")
        val ALIASES = stringPreferencesKey("aliases")
        val DIRECTORY_CACHE = stringPreferencesKey("directory_cache")
        val DIRECTORY_TIME = longPreferencesKey("directory_time")
        val HISTORY = stringPreferencesKey("history")
        val QUICK_DIALS = stringPreferencesKey("quick_dials")
        val RINGTONES = stringPreferencesKey("ringtones")
        val XMPP_DOMAIN_OVERRIDE = stringPreferencesKey("xmpp_domain_override")
        val XMPP_PORT_OVERRIDE = intPreferencesKey("xmpp_port_override")
        val MESSAGES = stringPreferencesKey("messages")
        val LAST_MAM_ID = stringPreferencesKey("chat_last_mam_id")
        val MESSAGES_OWNER = stringPreferencesKey("messages_owner")
    }
}
