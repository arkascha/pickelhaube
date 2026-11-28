package org.rustygnome.pickelhaube.ui

// iOS has no phone number library for apps: numbers are compared by the box' dialing codes (see
// numberKey), and shown as they are written.

internal actual fun e164(number: String, countryIso: String): String? =
    number.takeIf { it.startsWith('+') && it.drop(1).all(Char::isDigit) }

internal actual fun formatPhoneNumber(number: String, international: String?, countryIso: String): String? = null
