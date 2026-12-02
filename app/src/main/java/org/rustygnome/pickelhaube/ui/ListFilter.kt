package org.rustygnome.pickelhaube.ui

/**
 * Whether an entry of a list – [name] (null: none known) and its [numbers] – matches what was typed
 * into the number field ([filter]): a name containing the text, a number containing its digits (however
 * either is written), or – digits only – a name whose letters are on those keys ("2662" → "Anna").
 * An empty filter matches all.
 */
internal fun entryMatches(filter: String, name: String?, numbers: List<String>, key: (String) -> String): Boolean {
    val q = filter.trim()
    if (q.isEmpty()) return true
    if (name != null && name.contains(q, ignoreCase = true)) return true
    if (name != null && q.all { it in '2'..'9' } && nameMatches(name, q)) return true
    return numbers.any { numberMatches(it, q, key) }
}
