package org.rustygnome.pickelhaube.ui

/** [number] in E.164 form ("+4930123456"), read in [countryIso]; null if the system cannot tell. */
internal expect fun e164(number: String, countryIso: String): String?

/**
 * [number] grouped as numbers are written in [countryIso] (as the phone's own dialer does),
 * [international] its international form, if known; null where the system does not do that.
 */
internal expect fun formatPhoneNumber(number: String, international: String?, countryIso: String): String?
