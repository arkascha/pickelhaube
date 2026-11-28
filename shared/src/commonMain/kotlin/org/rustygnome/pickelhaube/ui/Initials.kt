package org.rustygnome.pickelhaube.ui

/** "Anna Becker" → "AB", "Mum" → "M", "Dr. Weber, dentist" → "DW"; null: no letter in it (a number). */
fun initials(name: String): String? =
    name.split(' ', ',', '-', '.').filter { word -> word.firstOrNull()?.isLetter() == true }
        .take(2).joinToString("") { it.first().uppercase() }.takeIf { it.isNotEmpty() }
