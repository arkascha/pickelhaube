package org.rustygnome.pickelhaube.ui

import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.rustygnome.pickelhaube.R

/**
 * Picks a number for a widget's list (the main screen has these lists as its tabs, see DialerScreen): tab "Recent" (calls from the box' call list and the phone's call
 * log), tab "Speed dial", tab "Phone books" and tab "Internal" (the box' phones). Reload refreshes them all.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NumberPickerScreen(
    /** The tab shown; kept in the view model, as setting up a speed dial switches tabs. */
    tab: PickerTab,
    onTabChange: (PickerTab) -> Unit,
    busy: Boolean,
    onReload: () -> Unit,
    onBack: () -> Unit,
    recents: @Composable () -> Unit,
    phonebooks: @Composable () -> Unit,
    speedDials: @Composable () -> Unit,
    internal: @Composable () -> Unit,
    /** The tab "Internal" is there: switched on for the box in use. */
    showInternal: Boolean,
    /** Something just removed, offered to be put back; null: nothing. */
    undoOffer: UndoOffer?,
    onUndo: () -> Unit,
    /** The offer (its serial) went by without "Undo". */
    onUndoGone: (Long) -> Unit,
    /** A failure likely to pass ([UiState.quietError]): a bar with "Try again" rather than a dialog. */
    quietError: BoxError?,
    onRetry: () -> Unit,
    onQuietErrorGone: () -> Unit,
) {
    val snackbars = remember { SnackbarHostState() }
    ListSnackbars(snackbars, undoOffer, onUndo, onUndoGone, quietError, onRetry, onQuietErrorGone)
    val shown = if (tab == PickerTab.INTERNAL && !showInternal) PickerTab.RECENT else tab
    // Edge to edge, the window no longer shrinks for the keyboard: the content makes room for it
    // itself, so fields further down can be scrolled to (and are, when tapped).
    Scaffold(
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.union(WindowInsets.ime),
        snackbarHost = { SnackbarHost(snackbars) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.picker_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = onReload, enabled = !busy) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.picker_reload))
                    }
                },
            )
        },
    ) { padding ->
        // On a wide screen no wider than this, in the middle: a name and its time stay within one glance.
        Box(
            Modifier
                .padding(padding)
                .fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                Modifier
                    .widthIn(max = PICKER_MAX_WIDTH)
                    .fillMaxSize()
            ) {
                val titles = listOfNotNull(
                    R.string.picker_tab_recent, R.string.speed_dial, R.string.phone_books,
                    R.string.picker_tab_internal.takeIf { showInternal },
                )
                TitledTabRow(shown.ordinal, titles, lines = 2) { size ->
                    PickerTabItem(shown == PickerTab.RECENT, R.string.picker_tab_recent, HistoryIcon, { onTabChange(PickerTab.RECENT) }, fontSize = size)
                    PickerTabItem(shown == PickerTab.SPEED_DIALS, R.string.speed_dial, Icons.Default.Star, { onTabChange(PickerTab.SPEED_DIALS) }, fontSize = size)
                    PickerTabItem(shown == PickerTab.PHONEBOOKS, R.string.phone_books, ContactsIcon, { onTabChange(PickerTab.PHONEBOOKS) }, fontSize = size)
                    if (showInternal) {
                        PickerTabItem(shown == PickerTab.INTERNAL, R.string.picker_tab_internal, Icons.Default.Home, { onTabChange(PickerTab.INTERNAL) }, fontSize = size)
                    }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                ) {
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                when (shown) {
                    PickerTab.RECENT -> recents()
                    PickerTab.SPEED_DIALS -> speedDials()
                    PickerTab.PHONEBOOKS -> phonebooks()
                    PickerTab.INTERNAL -> internal()
                }
            }
        }
    }
}
