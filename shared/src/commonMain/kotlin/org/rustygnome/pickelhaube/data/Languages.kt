package org.rustygnome.pickelhaube.data

/** The languages the app is translated into, and how the settings show them. */
object Languages {

    /** Languages Pickelhaube is translated into, by language tag, named in their own language. */
    val supported: List<Pair<String, String>> = listOf(
        "en" to "English",
        "de" to "Deutsch",
        "nl" to "Nederlands",
        "fr" to "Français",
        "it" to "Italiano",
        "es" to "Español",
        "pl" to "Polski",
    )

    /**
     * Stands for "Auto", the system language: a globe, not the flag of the language that leads to –
     * that one is in the list already, and would change along with a language chosen by hand.
     */
    const val AUTO_SYMBOL = "🌐"

    /** Country whose flag stands for a language when its locale names none (e.g. a chosen "de"). */
    private val flagCountry = mapOf(
        "en" to "GB", "de" to "DE", "nl" to "NL", "fr" to "FR", "it" to "IT", "es" to "ES", "pl" to "PL",
    )

    /**
     * National flag (emoji) for the app shown in [language] with [region]: the region if it has one
     * (de-AT → 🇦🇹), else the language's usual country. A system language Pickelhaube is not
     * translated into is shown in English, so is its flag.
     */
    fun flag(language: String, region: String): String {
        val shown = language.takeIf { l -> supported.any { it.first == l } }
        val country = region.takeIf { shown != null && it.length == 2 && it.all(Char::isLetter) }
            ?: flagCountry.getValue(shown ?: "en")
        // A flag emoji is the country code in "regional indicator" letters (beyond the BMP: two chars each).
        return country.uppercase().map { c ->
            val cp = 0x1F1E6 + (c - 'A') - 0x10000
            charArrayOf((0xD800 + (cp shr 10)).toChar(), (0xDC00 + (cp and 0x3FF)).toChar()).concatToString()
        }.joinToString("")
    }
}
