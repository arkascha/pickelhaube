package org.rustygnome.pickelhaube.data

import org.rustygnome.pickelhaube.tr064.DialingCodes
import org.rustygnome.pickelhaube.tr064.FritzDialer

/**
 * A number handed to the phone's own dialer, to be called through the mobile network instead of the
 * FRITZ!Box ("Call via mobile network").
 */
object MobileNetwork {

    /**
     * [raw] as the mobile network is to dial it, with what follows a pause ("030 1234567,42#": the
     * phone's dialer sends those tones itself once connected); null for what only the box understands
     * – internal numbers and its codes (`**610`, `*31#…`, `#96*5*`) – and for a name searched for.
     *
     * A local number – dialled on the box without area code – gets the box' area code ([codes]): the
     * mobile network has no area of its own. Short numbers and those starting with 1 are left alone,
     * as service and emergency numbers (110, 112, 116117, 118…) mostly are.
     */
    fun number(raw: String, codes: DialingCodes?): String? {
        if (!NumberText.isDialable(raw)) return null
        val split = FritzDialer.splitExtension(raw)
        val number = split.number
        val first = number.firstOrNull() ?: return null
        if (!first.isDigit() && first != '+') return null
        return split.copy(number = withAreaCode(number, codes)).written
    }

    private fun withAreaCode(number: String, codes: DialingCodes?): String {
        val area = codes?.areaCode ?: return number
        val local = codes.nationalPrefix.isNotEmpty() &&
            number.length >= MIN_LOCAL_LENGTH &&
            number.all(Char::isDigit) &&
            !number.startsWith('1') &&
            !number.startsWith(codes.nationalPrefix) &&
            !number.startsWith(codes.internationalPrefix)
        return if (local) codes.nationalPrefix + area + number else number
    }

    /** Shorter numbers without area code are service numbers rather than local ones. */
    private const val MIN_LOCAL_LENGTH = 5
}
