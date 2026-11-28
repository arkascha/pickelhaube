@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package org.rustygnome.pickelhaube.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import org.rustygnome.pickelhaube.data.DeviceContacts
import org.rustygnome.pickelhaube.data.NetworkKind
import org.rustygnome.pickelhaube.tr064.Phonebook
import org.rustygnome.pickelhaube.tr064.PhonebookContact
import org.rustygnome.pickelhaube.tr064.PhonebookNumber
import org.rustygnome.pickelhaube.tr064.RecentCall
import org.rustygnome.pickelhaube.ui.KeyTonePlayer
import platform.AudioToolbox.AudioServicesPlaySystemSound
import platform.Contacts.CNAuthorizationStatusAuthorized
import platform.Contacts.CNContact
import platform.Contacts.CNContactFamilyNameKey
import platform.Contacts.CNContactFetchRequest
import platform.Contacts.CNContactFormatter
import platform.Contacts.CNContactFormatterStyle
import platform.Contacts.CNContactGivenNameKey
import platform.Contacts.CNContactOrganizationNameKey
import platform.Contacts.CNContactPhoneNumbersKey
import platform.Contacts.CNContactStore
import platform.Contacts.CNEntityType
import platform.Contacts.CNLabelHome
import platform.Contacts.CNLabelOther
import platform.Contacts.CNLabelPhoneNumberMobile
import platform.Contacts.CNLabelPhoneNumberWorkFax
import platform.Contacts.CNLabelPhoneNumberiPhone
import platform.Contacts.CNLabelWork
import platform.Contacts.CNLabeledValue
import platform.Contacts.CNMutableContact
import platform.Contacts.CNPhoneNumber
import platform.ContactsUI.CNContactViewController
import platform.ContactsUI.CNContactViewControllerDelegateProtocol
import platform.Foundation.NSBundle
import platform.Foundation.NSLocale
import platform.Foundation.NSLocaleCountryCode
import platform.Foundation.NSURL
import platform.Foundation.currentLocale
import platform.Foundation.preferredLanguages
import platform.Network.nw_interface_type_cellular
import platform.Network.nw_interface_type_other
import platform.Network.nw_interface_type_wifi
import platform.Network.nw_interface_type_wired
import platform.Network.nw_path_get_status
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.Network.nw_path_status_satisfied
import platform.Network.nw_path_t
import platform.Network.nw_path_uses_interface_type
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UINavigationController
import platform.UIKit.UIPasteboard
import platform.UIKit.UIViewController
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_queue_create
import platform.darwin.freeifaddrs
import platform.darwin.getifaddrs
import platform.darwin.ifaddrs
import platform.posix.AF_INET
import platform.posix.sockaddr_in
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.toKString

/**
 * iOS, for the shared code (see [AppPlatform]). What iOS does not let apps do is left out: the phone's
 * own call list, the app elsewhere in the system (no tiles, shortcuts or widgets yet), a language of
 * the app's own (iOS chooses it in the system's settings of the app).
 */
class IosPlatform : AppPlatform {

    // --- the app ----------------------------------------------------------------------

    private fun info(key: String): String? = NSBundle.mainBundle.objectForInfoDictionaryKey(key) as? String

    override val versionName: String = info("CFBundleShortVersionString") ?: "?"
    override val versionCode: Int = info("CFBundleVersion")?.toIntOrNull() ?: 0
    override val buildKind = null
    override val buildTag: String = "ios"

    // --- the phone --------------------------------------------------------------------

    override fun deviceCountryIso(): String =
        (NSLocale.currentLocale.objectForKey(NSLocaleCountryCode) as? String)?.uppercase()?.takeIf { it.length == 2 }.orEmpty()

    override fun newKeyTonePlayer(): KeyTonePlayer = object : KeyTonePlayer {
        override fun play(key: Char) {
            // iOS' own DTMF sounds, as its phone app's keypad plays them: 1200–1209 the digits, then * and #.
            val sound = when (key) {
                in '0'..'9' -> 1200 + (key - '0')
                '*' -> 1210
                '#' -> 1211
                else -> return
            }
            AudioServicesPlaySystemSound(sound.toUInt())
        }

        override fun release() {}
    }

    override val animationsEnabled: Boolean get() = !UIAccessibilityIsReduceMotionEnabled()

    override fun copyToClipboard(label: String, text: String) {
        UIPasteboard.generalPasteboard.string = text
    }

    override fun clipboardText(): String? = UIPasteboard.generalPasteboard.string

    override val announcesCopies: Boolean = false

    /** The note shown over the app now (see [ToastOverlay]); null: none. */
    internal val toast = mutableStateOf<Pair<String, Boolean>?>(null)

    override fun showToast(text: String, long: Boolean) {
        onMain { toast.value = text to long }
    }

    override fun openAppSettings() {
        val url = NSURL.URLWithString(UIApplicationOpenSettingsURLString) ?: return
        UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any>(), completionHandler = null)
    }

    /** iOS does not let apps open its network settings: the app's settings are as close as it gets. */
    override fun openNetworkSettings(vpn: Boolean) = openAppSettings()

    // --- permissions ------------------------------------------------------------------

    override fun hasPermission(permission: Permission): Boolean = when (permission) {
        // Authorized, or – from iOS 18 on – limited to the contacts chosen (CNAuthorizationStatusLimited, 4).
        Permission.CONTACTS -> CNContactStore.authorizationStatusForEntityType(CNEntityType.CNEntityTypeContacts).let {
            it == CNAuthorizationStatusAuthorized || it.toLong() == 4L
        }
        Permission.CALL_LOG -> false
    }

    @Composable
    override fun rememberPermissionRequest(permission: Permission, onResult: (Boolean) -> Unit): () -> Unit {
        val result = remember { ResultHolder(onResult) }
        result.onResult = onResult
        return remember(permission) {
            {
                when (permission) {
                    Permission.CONTACTS -> CNContactStore().requestAccessForEntityType(CNEntityType.CNEntityTypeContacts) { granted, _ ->
                        onMain { result.onResult(granted) }
                    }
                    Permission.CALL_LOG -> onMain { result.onResult(false) }
                }
            }
        }
    }

    private class ResultHolder(var onResult: (Boolean) -> Unit)

    // --- the phone's own contacts and calls ------------------------------------------

    override fun loadDeviceContacts(): Phonebook {
        if (!hasPermission(Permission.CONTACTS)) return Phonebook(DeviceContacts.BOOK_ID, DeviceContacts.BOOK_NAME, emptyList())
        val keys = listOf(
            CNContactFormatter.descriptorForRequiredKeysForStyle(CNContactFormatterStyle.CNContactFormatterStyleFullName),
            CNContactGivenNameKey, CNContactFamilyNameKey, CNContactOrganizationNameKey, CNContactPhoneNumbersKey,
        )
        val request = CNContactFetchRequest(keysToFetch = keys)
        val contacts = mutableListOf<PhonebookContact>()
        CNContactStore().enumerateContactsWithFetchRequest(request, error = null) { contact, _ ->
            contact ?: return@enumerateContactsWithFetchRequest
            val numbers = mutableListOf<PhonebookNumber>()
            contact.phoneNumbers.forEach { item ->
                val labelled = item as? CNLabeledValue ?: return@forEach
                val number = (labelled.value as? CNPhoneNumber)?.stringValue?.trim().orEmpty()
                if (number.isEmpty()) return@forEach
                // The same number is often stored twice (e.g. synced from two accounts).
                val digits = number.filter { it.isDigit() || it == '+' }
                if (numbers.none { n -> n.number.filter { it.isDigit() || it == '+' } == digits }) {
                    numbers += PhonebookNumber(number, numberType(labelled.label))
                }
            }
            if (numbers.isEmpty()) return@enumerateContactsWithFetchRequest
            val name = CNContactFormatter.stringFromContact(contact, CNContactFormatterStyle.CNContactFormatterStyleFullName)
                ?.trim()?.takeIf { it.isNotEmpty() } ?: contact.organizationName.trim()
            contacts += PhonebookContact(name.ifBlank { numbers.first().number }, numbers, DeviceContacts.BOOK_NAME)
        }
        return Phonebook(DeviceContacts.BOOK_ID, DeviceContacts.BOOK_NAME, contacts.sortedBy { it.name.lowercase() })
    }

    /** The kinds the box knows by its tags, so both are labelled alike; others by iOS' label for them. */
    private fun numberType(label: String?): String = when (label) {
        CNLabelHome -> "home"
        CNLabelPhoneNumberMobile, CNLabelPhoneNumberiPhone -> "mobile"
        CNLabelWork -> "work"
        CNLabelPhoneNumberWorkFax -> "fax_work"
        CNLabelOther, null -> "other"
        else -> CNLabeledValue.localizedStringForLabel(label)
    }

    private fun boxTypeLabel(type: String): String = when (type.lowercase()) {
        "home" -> CNLabelHome
        "mobile" -> CNLabelPhoneNumberMobile
        "work" -> CNLabelWork
        "fax_work", "fax" -> CNLabelPhoneNumberWorkFax
        else -> CNLabelOther
    }!!

    /** Keeps the delegate of the contact sheet shown while it is shown. */
    private var contactSheet: NSObject? = null

    override fun addToDeviceContacts(contact: PhonebookContact): Boolean {
        val presenter = topViewController() ?: return false
        val new = CNMutableContact().apply {
            // A contact without a name is shown by its number: then leave the name to fill in.
            if (contact.numbers.none { it.number == contact.name }) setGivenName(contact.name)
            setPhoneNumbers(
                contact.numbers.map { n ->
                    CNLabeledValue.labeledValueWithLabel(boxTypeLabel(n.type), CNPhoneNumber.phoneNumberWithStringValue(n.number))
                },
            )
        }
        val sheet = CNContactViewController.viewControllerForNewContact(new)
        val delegate = object : NSObject(), CNContactViewControllerDelegateProtocol {
            override fun contactViewController(viewController: CNContactViewController, didCompleteWithContact: CNContact?) {
                viewController.dismissViewControllerAnimated(true, completion = null)
                contactSheet = null
            }
        }
        contactSheet = delegate
        sheet.delegate = delegate
        presenter.presentViewController(UINavigationController(rootViewController = sheet), animated = true, completion = null)
        return true
    }

    /** iOS lets no app read the phone's call list. */
    override val callLogAvailable: Boolean = false

    override fun loadCallLog(): List<RecentCall> = throw PermissionDeniedException("iOS has no call log for apps")

    // --- the network ------------------------------------------------------------------

    /**
     * iOS tells apps no gateway: taken to be the first address of the Wi-Fi's (or cable's) IPv4
     * network, as for a FRITZ!Box (192.168.178.1) – the box is asked by its name "fritz.box" too.
     */
    override suspend fun currentGateway(): String? = withContext(Dispatchers.IO) { guessedGateway() }

    private fun guessedGateway(): String? = memScoped {
        val list = alloc<CPointerVar<ifaddrs>>()
        if (getifaddrs(list.ptr) != 0) return@memScoped null
        try {
            var entry = list.value
            while (entry != null) {
                val a = entry.pointed
                val name = a.ifa_name?.toKString().orEmpty()
                val address = a.ifa_addr
                val mask = a.ifa_netmask
                if ((name.startsWith("en")) && address != null && mask != null && address.pointed.sa_family.toInt() == AF_INET) {
                    val ip = address.reinterpret<sockaddr_in>().pointed.sin_addr.s_addr
                    val netmask = mask.reinterpret<sockaddr_in>().pointed.sin_addr.s_addr
                    // In network byte order: the first byte in the lowest bits.
                    val network = ip and netmask
                    val first = network.toLong().let { n ->
                        val bytes = listOf(n and 0xff, (n shr 8) and 0xff, (n shr 16) and 0xff, (n shr 24) and 0xff)
                        bytes.dropLast(1) + (bytes.last() + 1)
                    }
                    if (first[0] != 169L && first[0] != 0L) return@memScoped first.joinToString(".")
                }
                entry = a.ifa_next
            }
            null
        } finally {
            freeifaddrs(list.value)
        }
    }

    private val lock = SynchronizedObject()
    private var path: nw_path_t = null
    private val listeners = mutableListOf<() -> Unit>()

    init {
        val monitor = nw_path_monitor_create()
        nw_path_monitor_set_queue(monitor, dispatch_queue_create("pickelhaube.network", null))
        nw_path_monitor_set_update_handler(monitor) { newPath ->
            val changed = synchronized(lock) {
                val first = path == null
                path = newPath
                if (first) emptyList() else listeners.toList()
            }
            changed.forEach { it() }
        }
        nw_path_monitor_start(monitor)
    }

    override fun networkKind(): NetworkKind {
        val current = synchronized(lock) { path } ?: return NetworkKind.LOCAL
        val connected = nw_path_get_status(current) == nw_path_status_satisfied
        // A VPN's tunnel counts as an interface of the kind "other".
        val vpn = nw_path_uses_interface_type(current, nw_interface_type_other)
        val cellularOnly = nw_path_uses_interface_type(current, nw_interface_type_cellular) &&
            !nw_path_uses_interface_type(current, nw_interface_type_wifi) &&
            !nw_path_uses_interface_type(current, nw_interface_type_wired)
        return NetworkKind.of(connected, vpn, cellularOnly)
    }

    override fun watchNetwork(onChange: () -> Unit): AutoCloseable {
        val listener = { onMain(onChange) }
        synchronized(lock) { listeners += listener }
        return AutoCloseable { synchronized(lock) { listeners -= listener } }
    }

    // --- the app's language -----------------------------------------------------------

    /** iOS chooses an app's language in the system's settings of the app (see [openAppSettings]). */
    override val languageChoice: Boolean = false

    override fun currentLanguage(): String? = null

    override fun setLanguage(tag: String?) = openAppSettings()

    override fun shownLocale(): Pair<String, String> {
        val tag = (NSLocale.preferredLanguages.firstOrNull() as? String).orEmpty()
        val parts = tag.split('-', '_')
        return parts.first() to (parts.drop(1).firstOrNull { it.length == 2 && it.all(Char::isLetter) } ?: "")
    }

    // --- settings files ---------------------------------------------------------------

    @Composable
    override fun rememberCreateFile(onChosen: (FileRef?) -> Unit): (String) -> Unit = rememberSaveFile(onChosen)

    @Composable
    override fun rememberOpenFile(onChosen: (FileRef?) -> Unit): () -> Unit = rememberPickFile(onChosen)

    // --- the app elsewhere in the system ----------------------------------------------

    override val integrations: Integrations = Integrations.None

    companion object {
        internal fun onMain(block: () -> Unit) {
            dispatch_async(dispatch_get_main_queue()) { block() }
        }

        /** The view controller shown on top, to present a sheet over. */
        internal fun topViewController(): UIViewController? {
            @Suppress("DEPRECATION")
            var top = UIApplication.sharedApplication.keyWindow?.rootViewController ?: return null
            while (true) top = top.presentedViewController ?: return top
        }
    }
}

/** A file that could not be read or written. */
internal class FileException(message: String) : IOException(message)
