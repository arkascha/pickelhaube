package org.rustygnome.pickelhaube.ui

import android.telephony.PhoneNumberUtils

internal actual fun e164(number: String, countryIso: String): String? = PhoneNumberUtils.formatNumberToE164(number, countryIso)

internal actual fun formatPhoneNumber(number: String, international: String?, countryIso: String): String? =
    PhoneNumberUtils.formatNumber(number, international, countryIso)
