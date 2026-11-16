package com.voipdfk.phone.contacts

import com.voipdfk.phone.BuildConfig
import com.voipdfk.phone.data.PreferencesRepository
import com.voipdfk.phone.data.httpsGet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface SyncResult {
    data class Ok(val count: Int, val source: String) : SyncResult
    /** message : détail technique (ex. « HTTP 404 »), ou null pour « erreur réseau ». */
    data class Failed(val message: String?) : SyncResult
    data object Empty : SyncResult
}

/**
 * Source : endpoint JSON proposé d'abord ; s'il n'existe pas (404, etc.), export CSV existant.
 * Le dernier annuaire valide reste en cache (DataStore) et sert hors ligne.
 */
class DirectoryRepository(private val prefs: PreferencesRepository) {

    val cached = prefs.cachedDirectory

    suspend fun sync(): SyncResult = withContext(Dispatchers.IO) {
        val fromJson = runCatching { DirectoryParsers.parseJson(httpsGet(BuildConfig.DIRECTORY_JSON_URL)) }
            .getOrNull()?.takeIf { it.isNotEmpty() }
        val (entries, source) = if (fromJson != null) fromJson to "JSON" else {
            val csv = runCatching { DirectoryParsers.parseCsv(httpsGet(BuildConfig.DIRECTORY_CSV_URL)) }
            csv.getOrElse { return@withContext SyncResult.Failed(it.message) } to "CSV"
        }
        if (entries.isEmpty()) return@withContext SyncResult.Empty
        prefs.cacheDirectory(entries.sortedBy { it.extension.toIntOrNull() ?: Int.MAX_VALUE })
        SyncResult.Ok(entries.size, source)
    }
}
