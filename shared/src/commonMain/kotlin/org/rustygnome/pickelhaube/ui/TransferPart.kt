package org.rustygnome.pickelhaube.ui

import kotlinx.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.rustygnome.pickelhaube.resources.Res
import org.rustygnome.pickelhaube.resources.*
import org.rustygnome.pickelhaube.data.InvalidSettingsFileException
import org.rustygnome.pickelhaube.data.SettingsBackup
import org.rustygnome.pickelhaube.data.SettingsFile
import org.rustygnome.pickelhaube.data.WrongPassphraseException
import org.rustygnome.pickelhaube.platform.FileRef
import org.rustygnome.pickelhaube.platform.Permission
import org.rustygnome.pickelhaube.platform.PermissionDeniedException
import org.jetbrains.compose.resources.StringResource

/** Bigger than any settings file (they take a few kilobytes): such a file is not read. */
private const val MAX_SETTINGS_FILE = 1_000_000

/** Export and import of the settings (*Settings › Back up and transfer*, and *Restore backup…* on first start). */
internal class TransferPart(private val host: DialerHost) {

    private val state get() = host.state
    private val settings get() = host.settings

    /** Writes the settings to [file]; with [passphrase] the passwords too, encrypted with it. */
    fun export(file: FileRef, passphrase: CharArray?) {
        val platform = host.platform
        state.update { it.copy(transferBusy = true) }
        host.scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val text = SettingsFile.write(settings.backup(platform.currentLanguage()), passphrase)
                    file.writeText(text)
                }
            }
            passphrase?.fill('\u0000')
            state.update { it.copy(transferBusy = false) }
            toast(if (result.isSuccess) Res.string.settings_exported else Res.string.settings_export_failed)
        }
    }

    /** The text of the settings file waiting for [import]. */
    private var importText: String? = null

    /** Opens the settings [file] for import: says what it holds, so the import can be confirmed. */
    fun openFile(file: FileRef) {
        state.update { it.copy(transferBusy = true) }
        host.scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    // A settings file is a few kilobytes; anything far bigger is something else.
                    val bytes = file.readBytes(MAX_SETTINGS_FILE + 1)
                    if (bytes.size > MAX_SETTINGS_FILE) throw InvalidSettingsFileException("Too big")
                    val text = bytes.decodeToString()
                    text to SettingsFile.inspect(text)
                }
            }
            val (text, info) = result.getOrNull() ?: (null to null)
            importText = text
            state.update { it.copy(transferBusy = false, pendingImport = info, importError = null) }
            if (info == null) {
                // Not readable at all (the file gone, the app it came from refusing it), or not a settings file.
                val error = result.exceptionOrNull()
                val unreadable = (error is IOException && error !is InvalidSettingsFileException) || error is PermissionDeniedException
                toast(if (unreadable) Res.string.settings_file_unreadable else Res.string.settings_file_invalid)
            }
        }
    }

    /**
     * Imports the opened settings file, replacing all connections and options; with [passphrase]
     * its passwords as well. [onLanguage] then gets the file's language, for the activity to switch.
     */
    fun import(passphrase: CharArray?, onLanguage: (String?) -> Unit) {
        val text = importText ?: return
        state.update { it.copy(transferBusy = true, importError = null) }
        host.scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { SettingsFile.read(text, passphrase) } }
            passphrase?.fill('\u0000')
            val backup = result.getOrElse { error ->
                val message = if (error is WrongPassphraseException) Res.string.settings_wrong_passphrase else Res.string.settings_file_invalid
                state.update { it.copy(transferBusy = false, importError = uiText(message)) }
                return@launch
            }
            importText = null
            apply(backup)
            state.update { it.copy(transferBusy = false, pendingImport = null) }
            toast(Res.string.settings_imported)
            onLanguage(backup.options.language)
        }
    }

    fun cancelImport() {
        importText = null
        state.update { it.copy(pendingImport = null, importError = null) }
    }

    /**
     * Stores [backup] and starts over with it, as on a fresh start. The phone's contacts and call
     * log stay off unless Android already grants reading them here.
     */
    private fun apply(backup: SettingsBackup) {
        val platform = host.platform
        settings.restore(
            backup.limitedTo(
                platform.hasPermission(Permission.CONTACTS),
                platform.callLogAvailable && platform.hasPermission(Permission.CALL_LOG),
            ),
        )
        host.startOver()
    }

    private fun toast(message: StringResource) = host.toast(uiText(message))
}

/**
 * The backup with the phone's contacts and call log switched off unless reading them is granted
 * here ([contactsGranted], [callLogGranted]) – Android's permissions do not come along with a file.
 */
internal fun SettingsBackup.limitedTo(contactsGranted: Boolean, callLogGranted: Boolean): SettingsBackup = copy(
    options = options.copy(
        deviceContactsEnabled = options.deviceContactsEnabled && contactsGranted,
        callLogEnabled = options.callLogEnabled && callLogGranted,
    ),
)
