package com.voipdfk.phone.contacts

import com.voipdfk.phone.data.DirectoryEntry
import org.json.JSONArray
import org.json.JSONObject

object DirectoryParsers {

    /**
     * Export existant : https://services.voipdfk.com/export.php?format=csv
     * En-tête observé : Extension,Indicatif,Nom,Composer (BOM UTF-8 possible).
     */
    fun parseCsv(csv: String): List<DirectoryEntry> {
        val lines = csv.removePrefix("\uFEFF").lineSequence().filter { it.isNotBlank() }.toList()
        if (lines.isEmpty()) return emptyList()
        val header = splitCsvLine(lines.first()).map { it.trim().lowercase() }
        val iExt = header.indexOf("extension")
        val iCall = header.indexOf("indicatif")
        val iName = header.indexOf("nom")
        require(iExt >= 0) { "Colonne Extension absente" }
        return lines.drop(1).mapNotNull { line ->
            val cols = splitCsvLine(line)
            val ext = cols.getOrNull(iExt)?.trim().orEmpty()
            if (!ext.all { it.isDigit() } || ext.isEmpty()) return@mapNotNull null
            DirectoryEntry(
                extension = ext,
                callsign = cols.getOrNull(iCall)?.trim().orEmpty(),
                name = cols.getOrNull(iName)?.trim().orEmpty(),
            )
        }.distinctBy { it.extension }
    }

    /** RFC 4180 minimal : guillemets, "" échappé, virgules dans les champs entre guillemets. */
    internal fun splitCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                quoted && c == '"' && line.getOrNull(i + 1) == '"' -> { cur.append('"'); i++ }
                c == '"' -> quoted = !quoted
                c == ',' && !quoted -> { out += cur.toString(); cur.clear() }
                c != '\r' -> cur.append(c)
            }
            i++
        }
        out += cur.toString()
        return out
    }

    /** Format JSON proposé (docs/API_ANNUAIRE.md) — sert aussi au cache local. */
    fun parseJson(json: String): List<DirectoryEntry> {
        if (json.isBlank()) return emptyList()
        val trimmed = json.trim()
        val arr = if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed).getJSONArray("entries")
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val ext = o.optString("extension")
            if (ext.isBlank()) null
            else DirectoryEntry(ext, o.optString("callsign"), o.optString("name"))
        }
    }

    fun toJson(entries: List<DirectoryEntry>): String = JSONArray(entries.map {
        JSONObject().put("extension", it.extension).put("callsign", it.callsign).put("name", it.name)
    }).toString()
}
