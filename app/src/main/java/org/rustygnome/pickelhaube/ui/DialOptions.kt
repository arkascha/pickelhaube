package org.rustygnome.pickelhaube.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import org.rustygnome.pickelhaube.R
import org.rustygnome.pickelhaube.tr064.OwnNumber

/**
 * How a number from a list can be dialled besides its call button – as the green button's menu offers it:
 * with the own number withheld, or [from] one of the box' internet numbers. [dial] places the call.
 */
class DialOptions(
    val from: List<OwnNumber>,
    val dial: (number: String, withhold: Boolean, from: OwnNumber?) -> Unit,
)

/** The lists' dial options; null while nothing is called from them (picking a number, no box reachable). */
internal val LocalDialOptions = staticCompositionLocalOf<DialOptions?> { null }

/**
 * The entries a long-pressed number's menu starts with, as the green button's does: "Dial", "Dial, but hide
 * my number" and "Dial from …" each of the box' numbers. Null when nothing is dialled from here ([callable]
 * false, or no [LocalDialOptions]).
 */
@Composable
internal fun rememberDialActions(callable: Boolean): ((String) -> List<NumberAction>)? {
    val options = LocalDialOptions.current?.takeIf { callable } ?: return null
    val show = LocalNumberDisplay.current
    val dialLabel = stringResource(R.string.dialer_dial)
    val hiddenLabel = stringResource(R.string.dialer_dial_hidden)
    val fromLabels = options.from.map { own ->
        val number = unbroken(show(own.number))
        stringResource(R.string.dialer_dial_from, if (own.name.isBlank()) number else "${own.name} ($number)")
    }
    return { number ->
        listOf(
            NumberAction(dialLabel) { options.dial(number, false, null) },
            NumberAction(hiddenLabel) { options.dial(number, true, null) },
        ) + options.from.zip(fromLabels).map { (own, label) -> NumberAction(label) { options.dial(number, false, own) } }
    }
}
