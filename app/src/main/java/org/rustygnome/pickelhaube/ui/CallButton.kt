package org.rustygnome.pickelhaube.ui

import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.ui.res.stringResource
import org.rustygnome.pickelhaube.R

/**
 * Calls [number] right away, from a row of the number picker – green, like the dialer's button; a tap
 * on the row itself only puts the number into the dialer. Greyed out while no box is there to call
 * through – unless none is reachable at all: then it hands the number to the phone's own dialer instead,
 * with the signal bars on it, as the dialer's green button does. [name]: whose it is, for accessibility
 * services ("Call Anna").
 */
@Composable
internal fun CallButton(
    number: String,
    name: String?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onCall: () -> Unit,
) {
    val mobile = rememberMobileNetworkCall()
    val viaMobile = !enabled && LocalNoBoxReachable.current && mobile?.number(number) != null
    val whose = name?.takeIf { it.isNotBlank() } ?: number
    val active = enabled || viaMobile
    IconButton(
        onClick = if (viaMobile) {
            { mobile?.call(number); Unit }
        } else onCall,
        enabled = active,
        modifier = modifier,
        colors = IconButtonDefaults.iconButtonColors(contentColor = CallGreen),
    ) {
        CallIcon(
            contentDescription = stringResource(if (viaMobile) R.string.picker_call_mobile_instead else R.string.picker_call, whose),
            viaMobile = viaMobile,
            tint = if (active) CallGreen else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            modifier = Modifier.size(24.dp),
        )
    }
}
