package org.rustygnome.pickelhaube.ui

/** [text] in Unicode's canonical decomposition (NFD): "é" as "e" and its accent. */
internal expect fun decomposed(text: String): String

/** Compares names as the language in use sorts them ("Ärzte" with A, not after Z). */
internal expect fun localeCollator(): Comparator<String>

/** As Java's Map.putIfAbsent: [value] for [key] unless it has one. */
internal fun <K, V> MutableMap<K, V>.putIfAbsentCompat(key: K, value: V) {
    if (key !in this) put(key, value)
}
