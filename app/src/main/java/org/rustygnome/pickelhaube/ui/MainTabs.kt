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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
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
    val titles = listOfNotNull(
        R.string.tab_keypad, R.string.picker_tab_recent, R.string.speed_dial, R.string.phone_books,
        R.string.picker_tab_internal.takeIf { showInternal },
    )
    TitledTabRow(index, titles, lines) { size ->
        PickerTabItem(selected == null, R.string.tab_keypad, DialpadIcon, { onSelect(null) }, lines = lines, fontSize = size)
        PickerTabItem(selected == PickerTab.RECENT, R.string.picker_tab_recent, HistoryIcon, { onSelect(PickerTab.RECENT) }, newMissedCalls, lines, size)
        PickerTabItem(selected == PickerTab.SPEED_DIALS, R.string.speed_dial, Icons.Default.Star, { onSelect(PickerTab.SPEED_DIALS) }, lines = lines, fontSize = size)
        PickerTabItem(selected == PickerTab.PHONEBOOKS, R.string.phone_books, ContactsIcon, { onSelect(PickerTab.PHONEBOOKS) }, lines = lines, fontSize = size)
        if (showInternal) {
            PickerTabItem(selected == PickerTab.INTERNAL, R.string.picker_tab_internal, Icons.Default.Home, { onSelect(PickerTab.INTERNAL) }, lines = lines, fontSize = size)
        }
    }
}

/**
 * A row of tabs with [titles], all of them in one size: the largest at which each fits its tab on
 * up to [lines] lines, no word broken (a long translation, a large font) – rather than each tab
 * shrinking on its own, which looks uneven. [tabs] gets that size.
 */
@Composable
internal fun TitledTabRow(
    selectedTabIndex: Int,
    @StringRes titles: List<Int>,
    lines: Int,
    tabs: @Composable (TextUnit) -> Unit,
) {
    val texts = titles.map { stringResource(it) }
    val style = MaterialTheme.typography.labelSmall
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val room = with(density) { (maxWidth / titles.size - TITLE_PADDING * 2).roundToPx() }.coerceAtLeast(1)
        // With a large system font, smaller than the usual floor if it must be – down to text about 9 dp
        // high on the screen, still legible – rather than words broken in the middle.
        val floor = minOf(MIN_TITLE_SP, MIN_TITLE_DP / density.fontScale)
        val size = remember(texts, room, lines, style, floor) {
            fun fits(sp: Float): Boolean = texts.all { text ->
                val at = style.copy(fontSize = sp.sp, lineHeight = (sp * 1.2f).sp)
                val whole = measurer.measure(text, at, maxLines = lines, softWrap = lines > 1, constraints = Constraints(maxWidth = room))
                // No word wider than the tab: it would be broken in the middle.
                !whole.hasVisualOverflow && text.split(' ').all { word ->
                    measurer.measure(word, at, maxLines = 1, softWrap = false).size.width <= room
                }
            }
            generateSequence(style.fontSize.value) { it - 0.5f }
                .takeWhile { it >= floor }
                .firstOrNull(::fits)
                ?: floor
        }.sp
        PrimaryTabRow(selectedTabIndex = selectedTabIndex) { tabs(size) }
    }
}

/** Left and right of a tab's title. */
private val TITLE_PADDING = 4.dp

/** Tab titles get no smaller than this, as a rule. */
private const val MIN_TITLE_SP = 8f

/** …and with a large system font no smaller than text this high on the screen (dp). */
private const val MIN_TITLE_DP = 9f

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
    /** The size of all the row's titles (see [TitledTabRow]); unspecified: this one's own fit. */
    fontSize: TextUnit = TextUnit.Unspecified,
) {
    // At least the height a finger needs, with the small titles too.
    Tab(selected = selected, onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) {
        // The whole height of the row, from the top: the icons in one line, whether a title below takes
        // one line or two.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top,
            modifier = Modifier
                .fillMaxHeight()
                .padding(vertical = 4.dp),
        ) {
            BadgedBox(badge = { if (badge > 0) Badge { Text(badge.coerceAtMost(99).toString()) } }) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            }
            val style = MaterialTheme.typography.labelSmall
            BasicText(
                stringResource(title),
                style = style.copy(color = LocalContentColor.current, textAlign = TextAlign.Center).let {
                    // Lines as close as the smaller size asks for, not the usual size's spacing.
                    if (fontSize.isSpecified) it.copy(fontSize = fontSize, lineHeight = fontSize * 1.2f) else it
                },
                maxLines = lines,
                // On one line the whole title, smaller – not just its first word.
                softWrap = lines > 1,
                // Still too long at the smallest size (a very large system font): "…" rather than cut.
                overflow = TextOverflow.Ellipsis,
                autoSize = if (fontSize.isSpecified) null else TextAutoSize.StepBased(minFontSize = MIN_TITLE_SP.sp, maxFontSize = style.fontSize),
                modifier = Modifier.padding(top = 2.dp, start = TITLE_PADDING, end = TITLE_PADDING),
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
