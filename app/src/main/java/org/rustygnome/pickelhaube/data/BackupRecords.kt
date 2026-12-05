package org.rustygnome.pickelhaube.data

import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject

/**
 * A settings file this phone wrote ("Back up and transfer"): where it is ([uri], readable again through
 * the permission kept for it), its [name], when, whether it holds the passwords, and the [fingerprint] of
 * the settings it holds – to tell whether they have changed since. Kept on this phone only, not
 * exported: on another phone the files would not be there.
 */
data class BackupRecord(
    val uri: String,
    val name: String,
    val time: Long,
    val withPasswords: Boolean,
    val fingerprint: String,
)

object BackupRecords {

    /** How many backups are remembered, the newest first. */
    const val KEPT = 5

    /**
     * What of [backup] someone set – the connections' entries and switches, the app's options – as a
     * short hash; not what the app found out about the boxes on its own (model, rights, area code, …),
     * nor which box is in use, which follows the network. The passwords only [withPasswords]: a backup
     * without them is not outdated by a new password.
     */
    fun fingerprint(backup: SettingsBackup, withPasswords: Boolean): String {
        val text = buildString {
            backup.profiles.sortedBy { it.id }.forEach { p ->
                val c = p.config
                append("box|").append(p.id).append('|').append(p.name).append('|').append(c.host).append('|').append(c.port)
                append('|').append(c.username).append('|').append(c.useHttps).append('|').append(c.trustedCertDer.orEmpty())
                append('|').append(p.phonebooksEnabled).append('|').append(p.callListEnabled)
                append('|').append(p.speedDialsEnabled).append('|').append(p.internalCallsEnabled)
                if (withPasswords) append('|').append(c.password)
                append('\n')
            }
            val o = backup.options
            append("options|").append(o.deviceContactsEnabled).append('|').append(o.callLogEnabled)
            append('|').append(o.phoneSpeedDialsEnabled).append('|').append(o.callStatusEnabled)
            append('|').append(o.keyTonesEnabled).append('|').append(o.language.orEmpty()).append('\n')
            o.phoneSpeedDials.sortedBy { it.slot }.forEach { append("dial|").append(it.slot).append('|').append(it.name).append('|').append(it.number).append('\n') }
            o.tileDeflections.toSortedMap().forEach { (id, n) -> append("tile|").append(id).append('|').append(n).append('\n') }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.take(16).joinToString("") { "%02x".format(it) }
    }

    /** [record] first, then the others – without an older record of the same file –, at most [KEPT]. */
    fun adding(records: List<BackupRecord>, record: BackupRecord): List<BackupRecord> =
        (listOf(record) + records.filter { it.uri != record.uri }).take(KEPT)

    fun toJson(records: List<BackupRecord>): String = JSONArray().apply {
        records.forEach {
            put(
                JSONObject().put("uri", it.uri).put("name", it.name).put("time", it.time)
                    .put("passwords", it.withPasswords).put("fingerprint", it.fingerprint),
            )
        }
    }.toString()

    /** The records in [json]; none from a broken text (they are only a convenience). */
    fun fromJson(json: String?): List<BackupRecord> = runCatching {
        val array = JSONArray(json ?: return emptyList())
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            BackupRecord(o.getString("uri"), o.optString("name"), o.getLong("time"), o.optBoolean("passwords"), o.optString("fingerprint"))
        }
    }.getOrDefault(emptyList())
}
