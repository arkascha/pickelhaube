package org.rustygnome.pickelhaube.tr064

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.rustygnome.pickelhaube.platform.HttpRequest
import org.rustygnome.pickelhaube.platform.HttpTimeouts
import org.rustygnome.pickelhaube.platform.newHttpTransport
import org.rustygnome.pickelhaube.platform.XmlPullParser
import org.rustygnome.pickelhaube.platform.newXmlPullParser

/** What a FritzBox says about itself in its public TR-064 device description. */
data class BoxIdentity(
    /** Unique device id, e.g. "uuid:739f2409-bccb-40e7-8e6c-…". */
    val udn: String,
    val friendlyName: String?,
    val modelName: String?,
    /** The host the box answered on. */
    val host: String,
    /** Raw FRITZ!OS version, e.g. "256.08.25" (see [BoxInfo.softwareVersion]). */
    val softwareVersion: String? = null,
    /** The box' MAC address without separators, e.g. "487F80226DA8" (see [BoxInfo.serialNumber]). */
    val serialNumber: String? = null,
) {
    /** The device details as the description tells them – for anyone, without login or rights. */
    val info: BoxInfo get() = BoxInfo(modelName, softwareVersion, serialNumber)
}

/**
 * Finds out which FritzBox is reachable in the current network.
 *
 * Every FritzBox serves `http://<box>:49000/tr64desc.xml` without login (when "Allow access for
 * applications" is enabled). Its device id identifies the box unambiguously – even when every box
 * answers to the same name "fritz.box".
 */
object BoxDiscovery {

    private val http = newHttpTransport(HttpTimeouts(connectMillis = 1500, readMillis = 2000, callMillis = 3000), pooled = false)

    /** Asks all [hosts] in parallel; returns those that answered with a device description. */
    suspend fun identifyAll(hosts: Collection<String>): List<BoxIdentity> = coroutineScope {
        hosts.distinct().map { host -> async(Dispatchers.IO) { identify(host) } }
            .awaitAll()
            .filterNotNull()
    }

    /** Reads the device description of [host], or null if no FritzBox answers there. */
    fun identify(host: String): BoxIdentity? = runCatching {
        if (DemoBox.isDemo(host)) return if (DemoBox.answering) parse(DemoBox.description(), host) else null
        val response = http.execute(HttpRequest("GET", "http://${hostForUrl(host)}:${FritzConfig.HTTP_PORT}/tr64desc.xml"))
        if (!response.isSuccessful) return null
        parse(response.body, host)
    }.getOrNull()

    /**
     * The port on which the box at [host] talks HTTPS (TR-064 `DeviceInfo` `GetSecurityPort`, usually
     * 49443). Asked over plain HTTP without login, as the box allows; null if no box answers.
     */
    fun securityPort(host: String): Int? = runCatching {
        Tr064Client(FritzConfig(host = host, port = FritzConfig.HTTP_PORT))
            .call(FritzDialer.DEVICE_INFO_SERVICE_TYPE, FritzDialer.DEVICE_INFO_CONTROL_URL, "GetSecurityPort")["NewSecurityPort"]
            ?.trim()?.toIntOrNull()?.takeIf { it in 1..65535 }
    }.getOrNull()

    /** Takes the root device's values: the first UDN / friendlyName / modelName / … in the file. */
    internal fun parse(xml: String, host: String): BoxIdentity? {
        val parser = newXmlPullParser(xml)
        val values = HashMap<String, String>()
        var current: String? = null
        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> current = parser.name
                XmlPullParser.TEXT -> current?.let { tag ->
                    if (tag in WANTED && tag !in values) {
                        parser.text.trim().takeIf { it.isNotEmpty() }?.let { values[tag] = it }
                    }
                }
                XmlPullParser.END_TAG -> current = null
            }
            parser.next()
        }
        val udn = values["UDN"] ?: return null
        return BoxIdentity(
            udn, values["friendlyName"], values["modelName"], host,
            // The version is the system version's "Display"; the serial number a MAC with colons.
            softwareVersion = values["Display"],
            serialNumber = values["serialNumber"]?.filter(Char::isLetterOrDigit)?.uppercase()?.takeIf { it.isNotEmpty() },
        )
    }

    private val WANTED = setOf("UDN", "friendlyName", "modelName", "Display", "serialNumber")

    private fun hostForUrl(host: String) = if (':' in host && !host.startsWith("[")) "[$host]" else host
}
