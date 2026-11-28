package org.rustygnome.pickelhaube.ui

import java.text.Collator
import java.text.Normalizer

internal actual fun decomposed(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)

@Suppress("UNCHECKED_CAST")
internal actual fun localeCollator(): Comparator<String> = Collator.getInstance() as Comparator<String>
