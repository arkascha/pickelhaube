package org.rustygnome.pickelhaube

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.telephony.TelephonyManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.core.content.ContextCompat
import org.rustygnome.pickelhaube.data.AppLanguage
import org.rustygnome.pickelhaube.data.BoxProfile
import org.rustygnome.pickelhaube.data.DeviceCallLog
import org.rustygnome.pickelhaube.data.NetworkKind
import org.rustygnome.pickelhaube.data.PhoneContacts
import org.rustygnome.pickelhaube.platform.AppPlatform
import org.rustygnome.pickelhaube.platform.FileRef
import org.rustygnome.pickelhaube.platform.Integrations
import org.rustygnome.pickelhaube.platform.Permission
import org.rustygnome.pickelhaube.platform.PermissionDeniedException
import org.rustygnome.pickelhaube.resources.Res
import org.rustygnome.pickelhaube.resources.settings_build_full
import org.rustygnome.pickelhaube.resources.settings_build_play
import org.rustygnome.pickelhaube.shortcut.LauncherShortcuts
import org.rustygnome.pickelhaube.tile.DeflectionTileService
import org.rustygnome.pickelhaube.tile.RedialTileService
import org.rustygnome.pickelhaube.tr064.BoxDiscovery
import org.rustygnome.pickelhaube.tr064.CallDeflection
import org.rustygnome.pickelhaube.tr064.Phonebook
import org.rustygnome.pickelhaube.tr064.PhonebookContact
import org.rustygnome.pickelhaube.tr064.RecentCall
import org.rustygnome.pickelhaube.tr064.currentGateway
import org.rustygnome.pickelhaube.ui.ContactActionsSetting
import org.rustygnome.pickelhaube.ui.KeyTonePlayer
import org.rustygnome.pickelhaube.ui.KeyTones
import org.rustygnome.pickelhaube.ui.TilesSetting
import org.rustygnome.pickelhaube.widget.DialWidget
import org.rustygnome.pickelhaube.widget.WidgetList
import org.rustygnome.pickelhaube.widget.WidgetLists
import java.lang.ref.WeakReference
import java.util.Locale

/**
 * Android, for the shared code (see [AppPlatform]): one for the app's process, made by [of]. What
 * needs an activity (the language, leaving the widget setup) goes to the one shown, [activity].
 */
class AndroidPlatform private constructor(private val app: Application) : AppPlatform {

    /** The activity shown now, if any (set by MainActivity). */
    @Volatile
    var activity: WeakReference<Activity>? = null

    private val shown: Activity? get() = activity?.get()

    /** Where to start an activity from: the one shown, else the app – in a task of its own then. */
    private fun start(intent: Intent) {
        val from = shown
        if (from != null) from.startActivity(intent) else app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // --- the app ----------------------------------------------------------------------

    override val versionName: String = BuildConfig.VERSION_NAME
    override val versionCode: Int = BuildConfig.VERSION_CODE
    override val buildKind = if (BuildConfig.CALL_LOG) Res.string.settings_build_full else Res.string.settings_build_play
    override val buildTag: String = BuildConfig.FLAVOR

    // --- the phone --------------------------------------------------------------------

    override fun deviceCountryIso(): String {
        val tm = app.getSystemService(TelephonyManager::class.java)
        return listOfNotNull(tm?.simCountryIso, tm?.networkCountryIso, Locale.getDefault().country)
            .map { it.uppercase(Locale.ROOT) }
            .firstOrNull { it.length == 2 }
            .orEmpty()
    }

    override fun newKeyTonePlayer(): KeyTonePlayer = KeyTones(app)

    override val animationsEnabled: Boolean
        get() = Settings.Global.getFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f

    override fun copyToClipboard(label: String, text: String) {
        app.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    override fun clipboardText(): String? {
        val clip = app.getSystemService(ClipboardManager::class.java)?.primaryClip ?: return null
        return clip.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(shown ?: app)?.toString()
    }

    override val announcesCopies: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    override fun showToast(text: String, long: Boolean) {
        Toast.makeText(shown ?: app, text, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
    }

    override fun openAppSettings() = start(PhoneContacts.appSettingsIntent(app))

    override fun openNetworkSettings(vpn: Boolean) {
        val intent = when {
            vpn -> Intent(Settings.ACTION_VPN_SETTINGS)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
            else -> Intent(Settings.ACTION_WIRELESS_SETTINGS)
        }
        // Not every device has that page: then at least its settings.
        runCatching { start(intent) }.recoverCatching { start(Intent(Settings.ACTION_SETTINGS)) }
    }

    // --- permissions ------------------------------------------------------------------

    private fun Permission.manifestName(): String = when (this) {
        Permission.CONTACTS -> Manifest.permission.READ_CONTACTS
        Permission.CALL_LOG -> Manifest.permission.READ_CALL_LOG
    }

    override fun hasPermission(permission: Permission): Boolean =
        ContextCompat.checkSelfPermission(app, permission.manifestName()) == PackageManager.PERMISSION_GRANTED

    @Composable
    override fun rememberPermissionRequest(permission: Permission, onResult: (Boolean) -> Unit): () -> Unit {
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), onResult)
        val name = permission.manifestName()
        return { launcher.launch(name) }
    }

    // --- the phone's own contacts and calls ------------------------------------------

    override fun loadDeviceContacts(): Phonebook = PhoneContacts.load(app)

    override fun addToDeviceContacts(contact: PhonebookContact): Boolean = try {
        start(PhoneContacts.insertIntent(contact))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

    override val callLogAvailable: Boolean = DeviceCallLog.available

    override fun loadCallLog(): List<RecentCall> = try {
        DeviceCallLog.load(app)
    } catch (e: SecurityException) {
        throw PermissionDeniedException(e.message ?: "No permission to read the call log")
    }

    // --- the network ------------------------------------------------------------------

    override suspend fun currentGateway(): String? = BoxDiscovery.currentGateway(app)

    override fun networkKind(): NetworkKind = currentNetworkKind(app)

    override fun watchNetwork(onChange: () -> Unit): AutoCloseable {
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return AutoCloseable {}
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = onChange()
            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) = onChange()
        }
        runCatching { cm.registerDefaultNetworkCallback(callback) }
        return AutoCloseable { runCatching { cm.unregisterNetworkCallback(callback) } }
    }

    // --- the app's language -----------------------------------------------------------

    override val languageChoice: Boolean = true

    override fun currentLanguage(): String? = AppLanguage.current(app)

    override fun setLanguage(tag: String?) {
        shown?.let { AppLanguage.set(it, tag) }
    }

    override fun shownLocale(): Pair<String, String> {
        val locale = (shown ?: app).resources.configuration.locales[0]
        return locale.language to locale.country
    }

    // --- settings files ---------------------------------------------------------------

    /**
     * A document chosen in the system's file picker. The app it comes from may refuse it (Android's
     * SecurityException): that is no other file, but one not to be read.
     */
    private inner class DocumentFile(private val uri: Uri) : FileRef {
        private inline fun <T> permitted(block: () -> T): T = try {
            block()
        } catch (e: SecurityException) {
            throw PermissionDeniedException(e.message ?: "Not permitted: $uri")
        }

        override fun readBytes(limit: Int): ByteArray = permitted {
            val input = app.contentResolver.openInputStream(uri) ?: throw java.io.IOException("Not readable: $uri")
            return input.use { stream ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (out.size() < limit) {
                    val n = stream.read(buffer, 0, minOf(buffer.size, limit - out.size()))
                    if (n < 0) break
                    out.write(buffer, 0, n)
                }
                out.toByteArray()
            }
        }

        override fun writeText(text: String) = permitted {
            val out = app.contentResolver.openOutputStream(uri, "wt") ?: throw java.io.IOException("Not writable: $uri")
            out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        }
    }

    @Composable
    override fun rememberCreateFile(onChosen: (FileRef?) -> Unit): (String) -> Unit {
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            onChosen(uri?.let(::DocumentFile))
        }
        return { name -> launcher.launch(name) }
    }

    @Composable
    override fun rememberOpenFile(onChosen: (FileRef?) -> Unit): () -> Unit {
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            onChosen(uri?.let(::DocumentFile))
        }
        // Android does not know a type for JSON files everywhere: offer all, the content decides.
        return { launcher.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }
    }

    // --- the app elsewhere in the system ----------------------------------------------

    override val integrations: Integrations = object : Integrations {
        override fun refreshAll() {
            DeflectionTileService.refresh(app)
            RedialTileService.refresh(app)
            LauncherShortcuts.removeAll(app)
            LauncherShortcuts.publish(app)
        }

        override fun dialled(number: String, name: String?) {
            RedialTileService.refresh(app)
            LauncherShortcuts.updateRedial(app, number, name)
        }

        override fun deflectionChanged(deflection: CallDeflection?) = LauncherShortcuts.updateDeflection(app, deflection)

        override fun deflectionsChanged() = DeflectionTileService.refresh(app)

        override fun reachableBoxChanged(box: BoxProfile?) = LauncherShortcuts.updateBox(app, box)

        override fun boxesChanged() = LauncherShortcuts.publish(app)

        override fun allBoxesGone() = LauncherShortcuts.removeAll(app)

        override val canPinCall: Boolean get() = LauncherShortcuts.canPin(app)

        override fun pinCall(number: String, name: String?) = LauncherShortcuts.pinCall(app, number, name)

        override fun widgetList(id: Int): WidgetList = WidgetLists.get(app, id)

        override fun saveWidgetList(id: Int, list: WidgetList) {
            WidgetLists.set(app, id, list)
            DialWidget.update(app, id)
        }

        override fun leaveWidgetSetup() {
            shown?.moveTaskToBack(true)
        }

        override val tilesSetting: @Composable () -> Unit = { TilesSetting() }

        override val contactActionsSetting: @Composable () -> Unit = { ContactActionsSetting() }
    }

    companion object {
        @Volatile
        private var instance: AndroidPlatform? = null

        /** The app's one platform. */
        fun of(context: Context): AndroidPlatform = instance ?: synchronized(this) {
            instance ?: AndroidPlatform(context.applicationContext as Application).also { instance = it }
        }

        /** The phone's network now (the default network, which a VPN takes over while on). */
        fun currentNetworkKind(context: Context): NetworkKind {
            val cm = context.getSystemService(ConnectivityManager::class.java) ?: return NetworkKind.NONE
            val caps = runCatching { cm.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
            return NetworkKind.of(
                connected = caps != null,
                vpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true,
                cellularOnly = caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET),
            )
        }
    }
}
