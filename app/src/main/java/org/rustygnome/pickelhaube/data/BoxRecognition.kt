package org.rustygnome.pickelhaube.data

import android.content.Context
import org.rustygnome.pickelhaube.tr064.BoxDiscovery
import org.rustygnome.pickelhaube.tr064.currentGateway
import org.rustygnome.pickelhaube.tr064.BoxIdentity

/** What a look around the current network found. */
class Recognition(
    /** The boxes that answered, with their device ids. */
    val found: List<BoxIdentity>,
    /** The network's gateway, normally its FritzBox; null without network. */
    val gateway: String?,
    /** The configured box of this network, if any (see [BoxRecognition.recognise]). */
    val match: BoxProfile?,
)

/** Recognises which of the configured FritzBoxes is reachable from the current network. */
object BoxRecognition {

    /** The name every FritzBox answers to in its own network. */
    private const val LOCAL_BOX_NAME = "fritz.box"

    /**
     * Asks the gateway of the current network, "fritz.box" and the hosts of [profiles] for their
     * device id. The box of this very network wins; one that only answers at its configured host
     * (through a VPN, or at its MyFRITZ address) is taken only when this network has none of them.
     * Connections without device id are not matched: any box answering at their host – even one in a
     * foreign network – would be taken for them.
     */
    suspend fun recognise(context: Context, profiles: List<BoxProfile>): Recognition {
        val gateway = BoxDiscovery.currentGateway(context)
        val local = listOfNotNull(gateway, LOCAL_BOX_NAME)
        val found = BoxDiscovery.identifyAll(local + profiles.map { it.config.host })
        return Recognition(found, gateway, match(found, local, profiles))
    }

    /**
     * The configured box among the [found] ones, by device id: one answering at a [local] host (the
     * gateway, "fritz.box") wins over one answering only at its configured host. Never the demo box: it
     * answers everywhere, and would stand in for the real one whenever that is out of reach.
     */
    internal fun match(found: List<BoxIdentity>, local: List<String>, profiles: List<BoxProfile>): BoxProfile? {
        val real = profiles.filterNot { it.isDemo }
        fun matchIn(boxes: List<BoxIdentity>) =
            boxes.firstNotNullOfOrNull { identity -> real.firstOrNull { it.deviceId == identity.udn } }
        return matchIn(found.filter { it.host in local }) ?: matchIn(found)
    }

    /**
     * The configured box reachable from the current network, looked for as the app does: by device id,
     * or – for a connection without one, or the demo box chosen by hand – the box in use when its host
     * answered. For the quick settings tiles and the launcher shortcuts, which work without the app running.
     */
    suspend fun reachableBox(context: Context, settings: SettingsRepository): BoxProfile? {
        val profiles = settings.profiles()
        if (profiles.isEmpty()) return null
        val recognition = recognise(context, profiles)
        return recognition.match ?: settings.activeProfile()?.takeIf { p ->
            (p.deviceId == null || p.isDemo) && recognition.found.any { box -> box.host.equals(p.config.host, ignoreCase = true) }
        }
    }
}
