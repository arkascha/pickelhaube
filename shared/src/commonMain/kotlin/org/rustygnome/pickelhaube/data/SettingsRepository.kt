package org.rustygnome.pickelhaube.data

import org.rustygnome.pickelhaube.platform.Preferences
import org.rustygnome.pickelhaube.platform.logWarning
import org.rustygnome.pickelhaube.tr064.BoxInfo
import org.rustygnome.pickelhaube.tr064.DemoBox
import org.rustygnome.pickelhaube.tr064.DialingCodes
import org.rustygnome.pickelhaube.tr064.FritzConfig
import org.rustygnome.pickelhaube.tr064.UserRights
import org.rustygnome.pickelhaube.json.JSONArray
import org.rustygnome.pickelhaube.json.JSONException
import org.rustygnome.pickelhaube.json.JSONObject
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * One configured FritzBox.
 *
 * [deviceId] is the box' UPnP device id (UDN from its public `tr64desc.xml`). It is learned when
 * the connection is saved and used to recognise the box of the current network automatically.
 * [phonebooksEnabled], [callListEnabled] and [speedDialsEnabled] switch, for this box, whether its
 * phone books, its call list and the speed dials set up in its phone books are used (on by default);
 * [internalCallsEnabled] whether its phones are offered for internal calls (off by default:
 * only of use with several phones).
 * [model], [softwareVersion] and [serialNumber] are what the box last said about itself (see [BoxInfo]);
 * [dialingCodes] its country and area code, for comparing numbers; [userRights] what the box said
 * the configured user may do; [callMonitor] whether the box accepted a call monitor connection the
 * last time one was tried (null: not tried yet).
 */
data class BoxProfile(
    val id: String = newProfileId(),
    val name: String,
    val config: FritzConfig,
    val deviceId: String? = null,
    val model: String? = null,
    val softwareVersion: String? = null,
    val serialNumber: String? = null,
    val dialingCodes: DialingCodes? = null,
    val userRights: UserRights? = null,
    val phonebooksEnabled: Boolean = true,
    val callListEnabled: Boolean = true,
    val speedDialsEnabled: Boolean = true,
    val internalCallsEnabled: Boolean = false,
    val callMonitor: Boolean? = null,
) {
    val info: BoxInfo get() = BoxInfo(model, softwareVersion, serialNumber)

    /**
     * The box that exists only inside the app ([DemoBox]). It answers from any network, so it is never
     * taken for the box of the network the phone is in: it is used only when chosen by hand.
     */
    val isDemo: Boolean get() = DemoBox.isDemo(config.host)
}

/** Whether a call forwarding is switched on, and where it forwards to. */
data class DeflectionState(val enabled: Boolean, val toNumber: String)

/** A new random id for a connection. */
@OptIn(ExperimentalUuidApi::class)
fun newProfileId(): String = Uuid.random().toString()

/**
 * Persists the FritzBox connections (passwords encrypted) and the app options, in [prefs] (the app's
 * preferences "pickelhaube_settings", see [SETTINGS_NAME]). [callLogAvailable]: this build can read
 * the phone's own call log at all (Android, not the "play" flavour).
 */
class SettingsRepository(private val prefs: Preferences, private val callLogAvailable: Boolean = false) {

    init {
        migrateSingleConnection()
    }

    // --- FritzBox connections ---------------------------------------------------------

    /**
     * The stored connections. Decoded (passwords decrypted with the Keystore) only when the stored
     * text changed since the last time, by any instance in this process.
     */
    fun profiles(): List<BoxProfile> {
        val json = prefs.getString(KEY_PROFILES, null) ?: return emptyList()
        return profileCache.get(json)
    }

    /** Inserts or replaces (by id) a connection. */
    fun saveProfile(profile: BoxProfile) {
        val list = profiles().toMutableList()
        val index = list.indexOfFirst { it.id == profile.id }
        if (index >= 0) list[index] = profile else list += profile
        writeProfiles(list)
    }

    fun deleteProfile(id: String) {
        writeProfiles(profiles().filterNot { it.id == id })
        prefs.edit { remove(KEY_MISSED_SEEN + id) }
        if (activeProfileId == id) activeProfileId = profiles().firstOrNull()?.id
    }

    /**
     * Up to when (ms since the epoch) the call list of box [id] was last looked at in "Recent": its
     * missed calls after that count as new. Null before the first look.
     */
    fun missedSeenUntil(id: String): Long? = prefs.getLong(KEY_MISSED_SEEN + id, -1).takeIf { it >= 0 }

    fun setMissedSeenUntil(id: String, time: Long) = prefs.edit { putLong(KEY_MISSED_SEEN + id, time) }

    /** Changes only the trusted certificate of a stored connection (null = forget). */
    fun updateTrustedCert(id: String, certDer: String?) =
        updateProfile(id) { it.copy(config = it.config.copy(trustedCertDer = certDer)) }

    /** Stores the learned device id of a connection. */
    fun updateDeviceId(id: String, deviceId: String, model: String?) =
        updateProfile(id) { it.copy(deviceId = deviceId, model = model ?: it.model) }

    /** Stores what the box of a connection reported about itself; unknown values are kept. */
    fun updateBoxInfo(id: String, info: BoxInfo) = updateProfile(id) {
        it.copy(
            model = info.model ?: it.model,
            softwareVersion = info.softwareVersion ?: it.softwareVersion,
            serialNumber = info.serialNumber ?: it.serialNumber,
        )
    }

    /** Stores the country and area code of a connection's box. */
    fun updateDialingCodes(id: String, codes: DialingCodes) = updateProfile(id) { it.copy(dialingCodes = codes) }

    /** Stores the rights of a connection's user. */
    fun updateUserRights(id: String, rights: UserRights) = updateProfile(id) { it.copy(userRights = rights) }

    /** Stores whether a connection's box accepted a call monitor connection. */
    fun updateCallMonitor(id: String, available: Boolean) = updateProfile(id) { it.copy(callMonitor = available) }

    /** Changes the stored connection [id] (if there is one), saved only if that changed anything. */
    private inline fun updateProfile(id: String, change: (BoxProfile) -> BoxProfile) {
        val profile = profiles().firstOrNull { it.id == id } ?: return
        val updated = change(profile)
        if (updated != profile) saveProfile(updated)
    }

    var activeProfileId: String?
        get() = activeIn(profiles())?.id
        set(value) = prefs.edit { if (value != null) putString(KEY_ACTIVE, value) else remove(KEY_ACTIVE) }

    fun activeProfile(): BoxProfile? = activeIn(profiles())

    /** The chosen connection among [list], else its first. */
    private fun activeIn(list: List<BoxProfile>): BoxProfile? =
        prefs.getString(KEY_ACTIVE, null)?.let { id -> list.firstOrNull { it.id == id } } ?: list.firstOrNull()

    fun isConfigured(): Boolean = profiles().isNotEmpty()

    // --- app options ------------------------------------------------------------------

    /** Optional feature: also show the phone's own contacts (needs READ_CONTACTS). Off by default. */
    var deviceContactsEnabled: Boolean
        get() = prefs.getBoolean(KEY_DEVICE_CONTACTS, false)
        set(value) = prefs.edit { putBoolean(KEY_DEVICE_CONTACTS, value) }

    /** The user chose "Don't ask again" (or switched the feature off in the settings). */
    var deviceContactsNeverAsk: Boolean
        get() = prefs.getBoolean(KEY_DEVICE_CONTACTS_NEVER_ASK, false)
        set(value) = prefs.edit { putBoolean(KEY_DEVICE_CONTACTS_NEVER_ASK, value) }

    /**
     * Optional feature: also offer the numbers dialled with the phone's own telephony app (needs
     * READ_CALL_LOG). Off by default; only switched on once reading the call log actually worked.
     * Always off in a build without it (see [callLogAvailable]).
     */
    var callLogEnabled: Boolean
        get() = callLogAvailable && prefs.getBoolean(KEY_CALL_LOG, false)
        set(value) = prefs.edit { putBoolean(KEY_CALL_LOG, value) }

    /** Optional feature: this phone's own speed dials 1–9 (valid with every box). On by default. */
    var phoneSpeedDialsEnabled: Boolean
        get() = prefs.getBoolean(KEY_PHONE_SPEED_DIALS_ENABLED, true)
        set(value) = prefs.edit { putBoolean(KEY_PHONE_SPEED_DIALS_ENABLED, value) }

    /** Optional: the keypad plays a tone for each key. Off by default. */
    var keyTonesEnabled: Boolean
        get() = prefs.getBoolean(KEY_KEY_TONES, false)
        set(value) = prefs.edit { putBoolean(KEY_KEY_TONES, value) }

    /** Optional feature: follow the calls placed on the box' call monitor. On by default. */
    var callStatusEnabled: Boolean
        get() = prefs.getBoolean(KEY_CALL_STATUS, true)
        set(value) = prefs.edit { putBoolean(KEY_CALL_STATUS, value) }

    /** This phone's speed dials: name and number are stored as copies, so they work everywhere. */
    var phoneSpeedDials: List<SpeedDial>
        get() {
            val array = readArray(prefs.getString(KEY_PHONE_SPEED_DIALS, null) ?: return emptyList(), "speed dials")
            // One that cannot be read is left out, not all of them.
            return array.readEach({ i, e -> logWarning(TAG, "speed dial $i unreadable", e) }, ::speedDialFromJson).sortedBy { it.slot }
        }
        set(value) = prefs.edit { putString(KEY_PHONE_SPEED_DIALS, value.toJson().toString()) }

    /** The number dialled last (with any box), for the "Redial" tile; null before the first call. */
    var lastDialledNumber: String?
        get() = prefs.getString(KEY_LAST_DIALLED, null)
        set(value) = prefs.edit { if (value != null) putString(KEY_LAST_DIALLED, value) else remove(KEY_LAST_DIALLED) }

    /**
     * The version code the app last ran as, for the "What's new" note (see [WhatsNew]); null before it
     * was first recorded. Belongs to this installation: not exported.
     */
    var lastSeenVersion: Int?
        get() = if (prefs.contains(KEY_LAST_SEEN_VERSION)) prefs.getInt(KEY_LAST_SEEN_VERSION, 0) else null
        set(value) = prefs.edit { if (value != null) putInt(KEY_LAST_SEEN_VERSION, value) else remove(KEY_LAST_SEEN_VERSION) }

    /** Whose number [lastDialledNumber] is, as the phone books said then; null if they did not know. */
    var lastDialledName: String?
        get() = prefs.getString(KEY_LAST_DIALLED_NAME, null)
        set(value) = prefs.edit { if (value != null) putString(KEY_LAST_DIALLED_NAME, value) else remove(KEY_LAST_DIALLED_NAME) }

    /** The call forwarding the launcher shortcut switches, as last read; null: not known, or none set up. */
    var shortcutDeflection: DeflectionState?
        get() = prefs.getString(KEY_SHORTCUT_DEFLECTION, null)?.let { DeflectionState(it.startsWith("1"), it.drop(2)) }
        set(value) = prefs.edit {
            if (value != null) putString(KEY_SHORTCUT_DEFLECTION, (if (value.enabled) "1:" else "0:") + value.toNumber)
            else remove(KEY_SHORTCUT_DEFLECTION)
        }

    /**
     * The box the launcher shortcut says is reachable, as last looked for: its name, "" for none;
     * null: not looked for yet.
     */
    var shortcutBox: String?
        get() = prefs.getString(KEY_SHORTCUT_BOX, null)
        set(value) = prefs.edit { if (value != null) putString(KEY_SHORTCUT_BOX, value) else remove(KEY_SHORTCUT_BOX) }

    /**
     * Whether a quick settings tile (by its key) is in the quick settings, as its service last
     * learned; Android offers no way to ask.
     */
    fun isTileAdded(tile: String): Boolean = prefs.getBoolean(KEY_TILE_ADDED + tile, false)

    fun setTileAdded(tile: String, added: Boolean) = prefs.edit { putBoolean(KEY_TILE_ADDED + tile, added) }

    /** The call deflection (its id on the box) the "Call forwarding" tile switches for box [profileId]; null: not chosen. */
    fun tileDeflection(profileId: String): Int? = prefs.getInt(KEY_TILE_DEFLECTION + profileId, -1).takeIf { it >= 0 }

    fun setTileDeflection(profileId: String, id: Int) = prefs.edit { putInt(KEY_TILE_DEFLECTION + profileId, id) }

    // --- export and import ------------------------------------------------------------

    /** Everything to take to another installation: the connections (with passwords) and the options. */
    fun backup(language: String?): SettingsBackup {
        val profiles = profiles()
        return SettingsBackup(
            profiles = profiles,
            activeProfileId = activeProfileId,
            options = AppOptions(
                deviceContactsEnabled = deviceContactsEnabled,
                callLogEnabled = callLogEnabled,
                phoneSpeedDialsEnabled = phoneSpeedDialsEnabled,
                phoneSpeedDials = phoneSpeedDials,
                callStatusEnabled = callStatusEnabled,
                tileDeflections = profiles.mapNotNull { p -> tileDeflection(p.id)?.let { p.id to it } }.toMap(),
                language = language,
                keyTonesEnabled = keyTonesEnabled,
            ),
        )
    }

    /**
     * Replaces the connections and options by [backup] (all but the language, which needs the
     * activity). A connection imported without its password keeps the one stored for it here, if any.
     */
    fun restore(backup: SettingsBackup) {
        val known = profiles().associateBy { it.id }
        writeProfiles(
            backup.profiles.map { p ->
                val password = p.config.password.ifEmpty { known[p.id]?.config?.password.orEmpty() }
                p.copy(config = p.config.copy(password = password))
            },
        )
        prefs.edit {
            if (backup.activeProfileId != null) putString(KEY_ACTIVE, backup.activeProfileId) else remove(KEY_ACTIVE)
            prefs.keys.filter { it.startsWith(KEY_TILE_DEFLECTION) }.forEach { remove(it) }
            backup.options.tileDeflections.forEach { (id, deflection) -> putInt(KEY_TILE_DEFLECTION + id, deflection) }
        }
        deviceContactsEnabled = backup.options.deviceContactsEnabled
        callLogEnabled = backup.options.callLogEnabled
        phoneSpeedDialsEnabled = backup.options.phoneSpeedDialsEnabled
        phoneSpeedDials = backup.options.phoneSpeedDials
        callStatusEnabled = backup.options.callStatusEnabled
        keyTonesEnabled = backup.options.keyTonesEnabled
    }

    // --- storage ----------------------------------------------------------------------

    private fun writeProfiles(list: List<BoxProfile>) {
        val array = JSONArray()
        list.forEach { array.put(toJson(it)) }
        prefs.edit { putString(KEY_PROFILES, array.toString()) }
    }

    // The password is stored encrypted with a key of the system's key store (see [SecretCipher]).
    private fun toJson(p: BoxProfile) = p.toJson(storedPassword = SecretCipher.encrypt(p.config.password))

    /** Earlier versions stored a single connection in separate keys: turn it into the first entry. */
    private fun migrateSingleConnection() {
        if (prefs.contains(KEY_PROFILES) || !prefs.contains(LEGACY_HOST)) return
        val config = FritzConfig(
            host = prefs.getString(LEGACY_HOST, null) ?: FritzConfig().host,
            port = prefs.getInt(LEGACY_PORT, FritzConfig.HTTP_PORT),
            username = prefs.getString(LEGACY_USER, null).orEmpty(),
            password = prefs.getString(LEGACY_PASSWORD, null)?.let(SecretCipher::decrypt).orEmpty(),
            useHttps = prefs.getBoolean(LEGACY_HTTPS, false),
            trustedCertDer = prefs.getString(LEGACY_CERT, null),
        )
        val profile = BoxProfile(name = config.host, config = config)
        writeProfiles(listOf(profile))
        prefs.edit {
            putString(KEY_ACTIVE, profile.id)
            listOf(LEGACY_HOST, LEGACY_PORT, LEGACY_USER, LEGACY_PASSWORD, LEGACY_HTTPS, LEGACY_CERT)
                .forEach { remove(it) }
        }
    }

    companion object {
        /** The name of the app's preferences these settings are kept in. */
        const val SETTINGS_NAME = "pickelhaube_settings"

        /** Shared by all instances: the view model, tiles, shortcuts and widgets read the same connections. */
        private val profileCache = DecodedCache { json ->
            // One connection that cannot be read is left out, not all of them: saving the next one
            // would otherwise write the list without the others.
            readArray(json, "connections").readEach({ i, e -> logWarning(TAG, "stored connection $i unreadable", e) }) { o ->
                boxProfileFromJson(o, o.optString("password").takeIf { it.isNotEmpty() }?.let(SecretCipher::decrypt).orEmpty())
            }
        }

        private const val TAG = "SettingsRepository"

        /** The stored [json] as an array; empty (and logged) if it is none at all. */
        private fun readArray(json: String, what: String): JSONArray = try {
            JSONArray(json)
        } catch (e: JSONException) {
            logWarning(TAG, "stored $what unreadable", e)
            JSONArray()
        }

        private const val KEY_PROFILES = "boxes"
        private const val KEY_ACTIVE = "active_box"
        private const val KEY_DEVICE_CONTACTS = "device_contacts_enabled"
        private const val KEY_DEVICE_CONTACTS_NEVER_ASK = "device_contacts_never_ask"
        private const val KEY_CALL_LOG = "call_log_enabled"
        private const val KEY_PHONE_SPEED_DIALS_ENABLED = "phone_speed_dials_enabled"
        private const val KEY_PHONE_SPEED_DIALS = "phone_speed_dials"
        private const val KEY_CALL_STATUS = "call_status_enabled"
        private const val KEY_KEY_TONES = "key_tones_enabled"
        private const val KEY_LAST_DIALLED = "last_dialled_number"
        private const val KEY_LAST_SEEN_VERSION = "last_seen_version"
        /** Followed by a connection's id. */
        private const val KEY_MISSED_SEEN = "missed_seen_"
        private const val KEY_LAST_DIALLED_NAME = "last_dialled_name"
        private const val KEY_TILE_ADDED = "tile_added_"
        private const val KEY_SHORTCUT_DEFLECTION = "shortcut_deflection"
        private const val KEY_SHORTCUT_BOX = "shortcut_box"
        private const val KEY_TILE_DEFLECTION = "tile_deflection_"

        // single-connection keys of earlier versions (migrated)
        private const val LEGACY_HOST = "host"
        private const val LEGACY_PORT = "port"
        private const val LEGACY_USER = "username"
        private const val LEGACY_PASSWORD = "password_enc"
        private const val LEGACY_HTTPS = "use_https"
        private const val LEGACY_CERT = "trusted_cert_der"
    }
}

/** A connection as JSON; [storedPassword] is the password as stored (encrypted), null to leave it out. */
internal fun BoxProfile.toJson(storedPassword: String?): JSONObject {
    val p = this
    return JSONObject().apply {
        put("id", p.id)
        put("name", p.name)
        put("host", p.config.host)
        put("port", p.config.port)
        put("user", p.config.username)
        storedPassword?.let { put("password", it) }
        put("https", p.config.useHttps)
        p.config.trustedCertDer?.let { put("cert", it) }
        p.deviceId?.let { put("deviceId", it) }
        p.model?.let { put("model", it) }
        p.softwareVersion?.let { put("softwareVersion", it) }
        p.serialNumber?.let { put("serialNumber", it) }
        p.userRights?.let { r ->
            put(
                "userRights",
                JSONObject().apply {
                    r.username?.let { put("user", it) }
                    put("access", JSONObject(r.access))
                },
            )
        }
        p.dialingCodes?.let { c ->
            put(
                "dialingCodes",
                JSONObject().put("country", c.countryCode).put("international", c.internationalPrefix)
                    .put("national", c.nationalPrefix).apply { c.areaCode?.let { put("area", it) } },
            )
        }
        put("phonebooks", p.phonebooksEnabled)
        put("callList", p.callListEnabled)
        put("speedDials", p.speedDialsEnabled)
        put("internalCalls", p.internalCallsEnabled)
        p.callMonitor?.let { put("callMonitor", it) }
    }
}

/** A connection from its JSON, with [password] (stored separately, as the caller has it). */
internal fun boxProfileFromJson(o: JSONObject, password: String) = BoxProfile(
    id = o.getString("id"),
    name = o.optString("name"),
    config = FritzConfig(
        host = o.optString("host", FritzConfig().host),
        port = o.optInt("port", FritzConfig.HTTP_PORT),
        username = o.optString("user"),
        password = password,
        useHttps = o.optBoolean("https", false),
        trustedCertDer = o.optString("cert").takeIf { it.isNotEmpty() },
    ),
    deviceId = o.optString("deviceId").takeIf { it.isNotEmpty() },
    model = o.optString("model").takeIf { it.isNotEmpty() },
    softwareVersion = o.optString("softwareVersion").takeIf { it.isNotEmpty() },
    serialNumber = o.optString("serialNumber").takeIf { it.isNotEmpty() },
    userRights = o.optJSONObject("userRights")?.let { r ->
        val access = r.optJSONObject("access")
        UserRights(
            username = r.optString("user").takeIf { it.isNotEmpty() },
            access = access?.keys()?.asSequence()?.associateWith { access.getString(it) }.orEmpty(),
        )
    },
    dialingCodes = o.optJSONObject("dialingCodes")?.let { c ->
        DialingCodes(
            countryCode = c.getString("country"),
            internationalPrefix = c.optString("international", "00"),
            areaCode = c.optString("area").takeIf { it.isNotEmpty() },
            nationalPrefix = c.optString("national", "0"),
        )
    },
    // Connections saved before these options existed keep using both.
    phonebooksEnabled = o.optBoolean("phonebooks", true),
    callListEnabled = o.optBoolean("callList", true),
    speedDialsEnabled = o.optBoolean("speedDials", true),
    internalCallsEnabled = o.optBoolean("internalCalls", false),
    callMonitor = if (o.has("callMonitor")) o.optBoolean("callMonitor") else null,
)

internal fun List<SpeedDial>.toJson(): JSONArray = JSONArray().also { array ->
    forEach { array.put(JSONObject().put("slot", it.slot).put("name", it.name).put("number", it.number)) }
}

internal fun speedDialsFromJson(array: JSONArray): List<SpeedDial> =
    (0 until array.length()).map { i -> speedDialFromJson(array.getJSONObject(i)) }.sortedBy { it.slot }

internal fun speedDialFromJson(o: JSONObject) = SpeedDial(o.getString("slot"), o.optString("name"), o.getString("number"))
