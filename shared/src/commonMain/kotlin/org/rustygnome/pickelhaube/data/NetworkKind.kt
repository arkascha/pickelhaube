package org.rustygnome.pickelhaube.data

/** What kind of network the phone is in: to say why no FRITZ!Box answers, and what may help. */
enum class NetworkKind {
    /** No network at all. */
    NONE,

    /** Mobile data only: away from home, and no VPN. */
    MOBILE,

    /** A Wi-Fi or a cable – at home it would be the box' own; here none of the boxes answered in it. */
    LOCAL,

    /** A VPN is on: the boxes are only reached if it leads into their network. */
    VPN;

    companion object {
        /** A VPN counts before the network beneath it: through it, the box may well be reached. */
        fun of(connected: Boolean, vpn: Boolean, cellularOnly: Boolean): NetworkKind = when {
            !connected -> NONE
            vpn -> VPN
            cellularOnly -> MOBILE
            else -> LOCAL
        }
    }
}
