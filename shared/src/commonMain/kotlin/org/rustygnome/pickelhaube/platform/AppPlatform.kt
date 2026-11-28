package org.rustygnome.pickelhaube.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import org.jetbrains.compose.resources.StringResource
import org.rustygnome.pickelhaube.data.BoxProfile
import org.rustygnome.pickelhaube.data.NetworkKind
import org.rustygnome.pickelhaube.tr064.CallDeflection
import org.rustygnome.pickelhaube.tr064.Phonebook
import org.rustygnome.pickelhaube.tr064.PhonebookContact
import org.rustygnome.pickelhaube.tr064.RecentCall
import org.rustygnome.pickelhaube.widget.WidgetList

/** What the app may ask the user to allow. */
enum class Permission { CONTACTS, CALL_LOG }

/**
 * What the app needs of the system it runs on, beyond what Compose offers – given by the app around
 * the shared code (on Android the app module, on iOS the iosMain source set). Where a system offers
 * something not at all, its part says so (e.g. [callLogAvailable]) and the UI leaves it out.
 */
interface AppPlatform {

    // --- the app ----------------------------------------------------------------------

    /** The app's version, e.g. "1.14.1", and its version code (build number). */
    val versionName: String
    val versionCode: Int

    /** Which kind of build this is, as the settings name it (e.g. "Google Play version"); null: none to name. */
    val buildKind: StringResource?

    /** The build's flavour, for a bug report: "full", "play", "ios". */
    val buildTag: String

    // --- the phone --------------------------------------------------------------------

    /** Country of the phone (SIM / network, else region), used to read national numbers like "030…". */
    fun deviceCountryIso(): String

    /** The keypad's tones; null where there are none. */
    fun newKeyTonePlayer(): org.rustygnome.pickelhaube.ui.KeyTonePlayer?

    /** Whether the system's animations are on (Android lets them be switched off). */
    val animationsEnabled: Boolean

    /** Puts [text] on the clipboard; [label] says what it is (Android shows it). */
    fun copyToClipboard(label: String, text: String)

    /** The text on the clipboard, if any. */
    fun clipboardText(): String?

    /**
     * Whether the system tells by itself that something was copied (Android 13 and later); if not,
     * the app does.
     */
    val announcesCopies: Boolean

    /** A short message over the app, gone after a while ([long]: a little longer). */
    fun showToast(text: String, long: Boolean = false)

    /** The system's settings page of this app (permissions, language). */
    fun openAppSettings()

    /** The system's settings for the network: [vpn] those of a VPN, else Wi-Fi's. */
    fun openNetworkSettings(vpn: Boolean)

    // --- permissions ------------------------------------------------------------------

    fun hasPermission(permission: Permission): Boolean

    /** A way to ask for [permission]; [onResult] tells whether it was granted. */
    @Composable
    fun rememberPermissionRequest(permission: Permission, onResult: (Boolean) -> Unit): () -> Unit

    // --- the phone's own contacts and calls ------------------------------------------

    /** The phone's contacts with a number, as a phone book. Off the main thread; needs [Permission.CONTACTS]. */
    fun loadDeviceContacts(): Phonebook

    /**
     * Opens the phone's contacts app with [contact] filled in, to be saved there; false if there is
     * none to open.
     */
    fun addToDeviceContacts(contact: PhonebookContact): Boolean

    /** Whether this build can read the phone's own calls at all. */
    val callLogAvailable: Boolean

    /** The phone's own recent calls, newest first. Off the main thread; throws without [Permission.CALL_LOG]. */
    fun loadCallLog(): List<RecentCall>

    // --- the network ------------------------------------------------------------------

    /** The gateway (IPv4 address) of the current network – normally the FRITZ!Box itself; null if unknown. */
    suspend fun currentGateway(): String?

    /** The kind of network the phone is in now. */
    fun networkKind(): NetworkKind

    /** Calls [onChange] whenever the network changes, until closed. */
    fun watchNetwork(onChange: () -> Unit): AutoCloseable

    // --- the app's language -----------------------------------------------------------

    /** Whether the app has a language of its own to choose (else it follows the system's). */
    val languageChoice: Boolean

    /** The language chosen for the app (a tag such as "de"); null for the system's. */
    fun currentLanguage(): String?

    /** Switches the app to [tag] (null: the system's language). */
    fun setLanguage(tag: String?)

    /** The language and region the app is shown in now, e.g. "de" and "AT" (region possibly empty). */
    fun shownLocale(): Pair<String, String>

    // --- settings files ---------------------------------------------------------------

    /**
     * A way to choose where a settings file is written: called with a suggested file name, it lets the
     * user choose and hands the file to [onChosen] (null: none chosen).
     */
    @Composable
    fun rememberCreateFile(onChosen: (FileRef?) -> Unit): (suggestedName: String) -> Unit

    /** A way to choose a settings file to read; [onChosen] gets it (null: none chosen). */
    @Composable
    fun rememberOpenFile(onChosen: (FileRef?) -> Unit): () -> Unit

    // --- the app elsewhere in the system ----------------------------------------------

    /** Quick settings tiles, launcher shortcuts, home screen widgets (Android); nothing of it elsewhere. */
    val integrations: Integrations
}

/** A file the user chose, to be read or written once (blocking, off the main thread). */
interface FileRef {
    /** Up to [limit] bytes of the file. */
    fun readBytes(limit: Int): ByteArray

    /** Replaces what the file holds by [text] (UTF-8). */
    fun writeText(text: String)
}

/**
 * Where the app shows up elsewhere in the system, besides its own screen: on Android quick settings
 * tiles, the launcher icon's shortcuts, home screen widgets and rows in the contacts app. Kept up to
 * date by the app as things change; all of it does nothing where there is none of that ([None]).
 */
interface Integrations {
    /** Everything shown elsewhere anew, e.g. after the settings were imported. */
    fun refreshAll() {}

    /** After a call was placed: redial offers [number] (written as dialled), whose number it is ([name]). */
    fun dialled(number: String, name: String?) {}

    /** The call deflection to show, as last read, or none. */
    fun deflectionChanged(deflection: CallDeflection?) {}

    /** The deflections were switched or read anew: whatever shows one reads it again. */
    fun deflectionsChanged() {}

    /** The box reachable now ([box]; null: none). */
    fun reachableBoxChanged(box: BoxProfile?) {}

    /** The connections changed (added, renamed, deleted): what names them anew. */
    fun boxesChanged() {}

    /** All connections are gone. */
    fun allBoxesGone() {}

    /** Whether a call can be put on the home screen ([pinCall]). */
    val canPinCall: Boolean get() = false

    /** Puts a shortcut calling [number] on the home screen. */
    fun pinCall(number: String, name: String?) {}

    /** The numbers home screen widget [id] offers. */
    fun widgetList(id: Int): WidgetList = WidgetList()

    /** Stores what widget [id] offers, and redraws it. */
    fun saveWidgetList(id: Int, list: WidgetList) {}

    /** The widget's setup is done (or cancelled): back to where it was opened from. */
    fun leaveWidgetSetup() {}

    /** The settings for quick settings tiles; null where there are none. */
    val tilesSetting: (@Composable () -> Unit)? get() = null

    /** The setting for rows of the app in the contacts app; null where there are none. */
    val contactActionsSetting: (@Composable () -> Unit)? get() = null

    /** Nothing of the app elsewhere. */
    object None : Integrations
}

/** The platform, for the UI. */
val LocalAppPlatform = staticCompositionLocalOf<AppPlatform> { error("No AppPlatform provided") }

/** The system did not allow what was asked (e.g. reading the call log without the permission). */
class PermissionDeniedException(message: String) : Exception(message)
