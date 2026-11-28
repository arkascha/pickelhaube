package org.rustygnome.pickelhaube.data

import kotlinx.io.IOException
import org.rustygnome.pickelhaube.json.JSONArray
import org.rustygnome.pickelhaube.json.JSONException
import org.rustygnome.pickelhaube.json.JSONObject
import org.rustygnome.pickelhaube.platform.AuthenticationTagException
import org.rustygnome.pickelhaube.platform.aesGcmDecrypt
import org.rustygnome.pickelhaube.platform.aesGcmEncrypt
import org.rustygnome.pickelhaube.platform.pbkdf2HmacSha256
import org.rustygnome.pickelhaube.platform.secureRandomBytes
import org.rustygnome.pickelhaube.platform.Base64

/** The app options a settings file carries besides the connections. */
data class AppOptions(
    val deviceContactsEnabled: Boolean,
    val callLogEnabled: Boolean,
    val phoneSpeedDialsEnabled: Boolean,
    val phoneSpeedDials: List<SpeedDial>,
    /** Follow the calls placed on the box' call monitor. */
    val callStatusEnabled: Boolean = true,
    /** Per connection (id) the call deflection the quick settings tile switches. */
    val tileDeflections: Map<String, Int>,
    /** The chosen language tag; null for the system language. */
    val language: String?,
    /** The keypad plays a tone for each key. */
    val keyTonesEnabled: Boolean = false,
)

/**
 * The app's connections and options, as written to or read from a settings file. The passwords of
 * [profiles] are empty when the file did not carry them (or they were not unlocked).
 */
data class SettingsBackup(val profiles: List<BoxProfile>, val activeProfileId: String?, val options: AppOptions)

/** What a settings file holds, before it is imported: how many connections, and whether passwords. */
data class SettingsFileInfo(val boxes: Int, val withPasswords: Boolean)

/** Not a settings file of this app (or one of a newer version). */
class InvalidSettingsFileException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** The passphrase does not unlock the passwords of a settings file. */
class WrongPassphraseException : IOException("Wrong passphrase")

/**
 * Settings files: JSON, to take the settings to another installation – e.g. after the app's package
 * name changed, which leaves the passwords' key in the Android Keystore behind. Passwords are only
 * written on request, then encrypted with a passphrase (PBKDF2 → AES-GCM); everything else is in
 * clear text, none of it secret.
 */
object SettingsFile {

    private const val FORMAT = "pickelhaube-settings"
    private const val VERSION = 1
    private const val KDF = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 600_000

    /** [backup] as a file's text; with [passphrase] including the passwords, encrypted with it. */
    fun write(backup: SettingsBackup, passphrase: CharArray?, iterations: Int = ITERATIONS): String {
        val o = JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("boxes", JSONArray().apply { backup.profiles.forEach { put(it.toJson(storedPassword = null)) } })
        backup.activeProfileId?.let { o.put("activeBox", it) }
        o.put("options", optionsToJson(backup.options))
        if (passphrase != null) {
            val passwords = JSONObject()
            backup.profiles.forEach { passwords.put(it.id, it.config.password) }
            o.put("passwords", encrypt(passwords.toString(), passphrase, iterations))
        }
        return o.toString(2)
    }

    @Throws(InvalidSettingsFileException::class)
    fun inspect(text: String): SettingsFileInfo {
        val o = parse(text)
        return SettingsFileInfo(o.getJSONArray("boxes").length(), o.has("passwords"))
    }

    /**
     * The settings in [text]; the passwords only with the [passphrase] they were encrypted with
     * (without, they stay empty).
     */
    @Throws(InvalidSettingsFileException::class, WrongPassphraseException::class)
    fun read(text: String, passphrase: CharArray?): SettingsBackup {
        val o = parse(text)
        val passwords = o.optJSONObject("passwords")
            ?.takeIf { passphrase != null }
            ?.let { JSONObject(decrypt(it, passphrase!!)) }
        return try {
            val boxes = o.getJSONArray("boxes")
            SettingsBackup(
                profiles = (0 until boxes.length()).map { i ->
                    val box = boxes.getJSONObject(i)
                    boxProfileFromJson(box, passwords?.optString(box.getString("id")).orEmpty())
                },
                activeProfileId = o.optString("activeBox").takeIf { it.isNotEmpty() },
                options = optionsFromJson(o.optJSONObject("options") ?: JSONObject()),
            )
        } catch (e: JSONException) {
            throw InvalidSettingsFileException("Unreadable settings file", e)
        }
    }

    private fun parse(text: String): JSONObject {
        val o = try {
            JSONObject(text)
        } catch (e: JSONException) {
            throw InvalidSettingsFileException("Not JSON", e)
        }
        if (o.optString("format") != FORMAT || !o.has("boxes")) throw InvalidSettingsFileException("Not a settings file")
        if (o.optInt("version") > VERSION) throw InvalidSettingsFileException("Settings file of a newer version")
        return o
    }

    private fun optionsToJson(options: AppOptions) = JSONObject().apply {
        put("deviceContacts", options.deviceContactsEnabled)
        put("callLog", options.callLogEnabled)
        put("phoneSpeedDials", options.phoneSpeedDialsEnabled)
        put("speedDials", options.phoneSpeedDials.toJson())
        put("callStatus", options.callStatusEnabled)
        put("tileDeflections", JSONObject(options.tileDeflections))
        options.language?.let { put("language", it) }
        put("keyTones", options.keyTonesEnabled)
    }

    private fun optionsFromJson(o: JSONObject): AppOptions {
        val deflections = o.optJSONObject("tileDeflections")
        return AppOptions(
            deviceContactsEnabled = o.optBoolean("deviceContacts", false),
            callLogEnabled = o.optBoolean("callLog", false),
            phoneSpeedDialsEnabled = o.optBoolean("phoneSpeedDials", true),
            phoneSpeedDials = o.optJSONArray("speedDials")?.let(::speedDialsFromJson).orEmpty(),
            callStatusEnabled = o.optBoolean("callStatus", true),
            tileDeflections = deflections?.keys()?.asSequence()?.associateWith { deflections.getInt(it) }.orEmpty(),
            language = o.optString("language").takeIf { it.isNotEmpty() },
            keyTonesEnabled = o.optBoolean("keyTones", false),
        )
    }

    private fun encrypt(plain: String, passphrase: CharArray, iterations: Int): JSONObject {
        val salt = secureRandomBytes(16)
        val iv = secureRandomBytes(12)
        val data = aesGcmEncrypt(key(passphrase, salt, iterations), iv, FORMAT.encodeToByteArray(), plain.encodeToByteArray())
        return JSONObject()
            .put("kdf", KDF)
            .put("iterations", iterations)
            .put("salt", Base64.encode(salt))
            .put("iv", Base64.encode(iv))
            .put("data", Base64.encode(data))
    }

    private fun decrypt(o: JSONObject, passphrase: CharArray): String = try {
        val key = key(passphrase, Base64.decode(o.getString("salt")), o.getInt("iterations"))
        aesGcmDecrypt(key, Base64.decode(o.getString("iv")), FORMAT.encodeToByteArray(), Base64.decode(o.getString("data")))
            .decodeToString()
    } catch (_: AuthenticationTagException) {
        throw WrongPassphraseException()
    } catch (e: JSONException) {
        throw InvalidSettingsFileException("Passwords not readable", e)
    } catch (e: IllegalArgumentException) {
        throw InvalidSettingsFileException("Passwords not readable", e)
    } catch (e: Exception) {
        // A key or data the platform's crypto refuses (GeneralSecurityException on Android).
        if (e is IOException) throw e
        throw InvalidSettingsFileException("Passwords not readable", e)
    }

    private fun key(passphrase: CharArray, salt: ByteArray, iterations: Int): ByteArray =
        pbkdf2HmacSha256(passphrase, salt, iterations, 32)
}
