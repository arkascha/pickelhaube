package org.rustygnome.pickelhaube.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.rustygnome.pickelhaube.R

/** The lists are at most this wide – on a tablet across, too. */
internal val PICKER_MAX_WIDTH = 720.dp

/**
 * The main screen's tabs: the keypad first, then the lists a number is taken from ([selected]; null:
 * the keypad). The box' missed calls not looked at yet are counted on "Recent", where they are.
 */
@Composable
internal fun MainTabs(
    selected: PickerTab?,
    onSelect: (PickerTab?) -> Unit,
    showInternal: Boolean,
    newMissedCalls: Int,
    /** Where height is short (a phone turned): each title on one line, smaller if it must be. */
    oneLine: Boolean = false,
) {
    val lines = if (oneLine) 1 else 2
    // The keypad first (index 0), then the lists in their order.
    val index = when (selected) {
        null -> 0
        PickerTab.RECENT -> 1
        PickerTab.SPEED_DIALS -> 2
        PickerTab.PHONEBOOKS -> 3
        PickerTab.INTERNAL -> if (showInternal) 4 else 0
    }
    PrimaryTabRow(selectedTabIndex = index) {
        PickerTabItem(selected == null, R.string.tab_keypad, DialpadIcon, { onSelect(null) }, lines = lines)
        PickerTabItem(selected == PickerTab.RECENT, R.string.picker_tab_recent, HistoryIcon, { onSelect(PickerTab.RECENT) }, newMissedCalls, lines)
        PickerTabItem(selected == PickerTab.SPEED_DIALS, R.string.speed_dial, Icons.Default.Star, { onSelect(PickerTab.SPEED_DIALS) }, lines = lines)
        PickerTabItem(selected == PickerTab.PHONEBOOKS, R.string.phone_books, ContactsIcon, { onSelect(PickerTab.PHONEBOOKS) }, lines = lines)
        if (showInternal) {
            PickerTabItem(selected == PickerTab.INTERNAL, R.string.picker_tab_internal, Icons.Default.Home, { onSelect(PickerTab.INTERNAL) }, lines = lines)
        }
    }
}

/**
 * One tab: icon and title – [badge] a count on the icon. The title is never cut off: it wraps onto up to
 * [lines] lines and, if it still does not fit (long translation, large font), gets smaller.
 */
@Composable
internal fun PickerTabItem(
    selected: Boolean,
    @StringRes title: Int,
    icon: ImageVector,
    onClick: () -> Unit,
    badge: Int = 0,
    lines: Int = 2,
) {
    // At least the height a finger needs, with the small titles too.
    Tab(selected = selected, onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            BadgedBox(badge = { if (badge > 0) Badge { Text(badge.coerceAtMost(99).toString()) } }) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            }
            val style = MaterialTheme.typography.labelSmall
            BasicText(
                stringResource(title),
                style = style.copy(color = LocalContentColor.current, textAlign = TextAlign.Center),
                maxLines = lines,
                // On one line the whole title, smaller – not just its first word.
                softWrap = lines > 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = style.fontSize),
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/**
 * The lists' notes at the bottom: a removal, with "Undo" – in place of asking beforehand –, and a
 * failure likely to pass ([quietError]), with "Try again" rather than a dialog.
 */
@Composable
internal fun ListSnackbars(
    snackbars: SnackbarHostState,
    undoOffer: UndoOffer?,
    onUndo: () -> Unit,
    onUndoGone: (Long) -> Unit,
    quietError: BoxError?,
    onRetry: () -> Unit,
    onQuietErrorGone: () -> Unit,
) {
    val undoMessage = undoOffer?.message?.asString()
    val undoLabel = stringResource(R.string.undo)
    LaunchedEffect(undoOffer?.serial) {
        val offer = undoOffer ?: return@LaunchedEffect
        val result = snackbars.showSnackbar(
            message = undoMessage.orEmpty(),
            actionLabel = undoLabel,
            withDismissAction = true,
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) onUndo() else onUndoGone(offer.serial)
    }
    val quietMessage = quietError?.title?.asString()
    val retryLabel = stringResource(R.string.quiet_error_retry)
    LaunchedEffect(quietError) {
        if (quietError == null) return@LaunchedEffect
        val result = snackbars.showSnackbar(
            message = quietMessage.orEmpty(),
            actionLabel = retryLabel,
            withDismissAction = true,
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) onRetry() else onQuietErrorGone()
    }
}
