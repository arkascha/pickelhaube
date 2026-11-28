package org.rustygnome.pickelhaube.ui

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Text the ViewModel hands to the UI (status, errors, notes). It is only turned into a string when
 * shown, in the language in use then – so switching the language also changes texts already on screen.
 * Arguments may be [UiText] themselves (e.g. "your phone" inside "Pick up %1$s …"). Only the UI turns
 * them into text ([asString]): outside of it, Compose resources know the system's language only, not the app's.
 */
sealed interface UiText {
    data class Str(val id: StringResource, val args: List<Any> = emptyList()) : UiText
    data class Plural(val id: PluralStringResource, val count: Int, val args: List<Any> = listOf(count)) : UiText
    /** Text that is not ours to translate: from the router, the system or an exception. */
    data class Raw(val text: String) : UiText
}

fun uiText(id: StringResource, vararg args: Any): UiText = UiText.Str(id, args.toList())

@Composable
fun UiText.asString(): String = when (this) {
    is UiText.Str -> stringResource(id, *args.map { it.argString() }.toTypedArray())
    is UiText.Plural -> pluralStringResource(id, count, *args.map { it.argString() }.toTypedArray())
    is UiText.Raw -> text
}

@Composable
private fun Any.argString(): Any = if (this is UiText) asString() else this
