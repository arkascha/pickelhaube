package org.rustygnome.pickelhaube.ui

import platform.Foundation.NSString
import platform.Foundation.decomposedStringWithCanonicalMapping
import platform.Foundation.localizedStandardCompare

@Suppress("CAST_NEVER_SUCCEEDS")
internal actual fun decomposed(text: String): String = (text as NSString).decomposedStringWithCanonicalMapping

@Suppress("CAST_NEVER_SUCCEEDS")
internal actual fun localeCollator(): Comparator<String> = Comparator { a, b ->
    (a as NSString).localizedStandardCompare(b).toInt()
}
