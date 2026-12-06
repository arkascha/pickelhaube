package org.rustygnome.pickelhaube.ui

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.rustygnome.pickelhaube.data.NumberText
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.AnimatedContent
import androidx.compose.ui.layout.Layout
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import org.rustygnome.pickelhaube.tr064.OwnNumber
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.awaitCancellation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import android.content.ClipboardManager
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.background
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import org.rustygnome.pickelhaube.R
import org.rustygnome.pickelhaube.tr064.FritzDialer

/**
 * The app's main screen: tabs for the keypad and the lists a number is taken from – recent calls,
 * speed dials, phone books and, while switched on for the box, its own phones ([tab]; null: the keypad).
 * The keypad's tab is a single, non-scrolling screen: number, dial pad, phone selector and call
 * buttons; the dial pad takes whatever height is left and sizes its keys to fit.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialerScreen(
    state: UiState,
    /** The list shown; null: the keypad. */
    tab: PickerTab?,
    /** A tab was tapped: a list, or (null) the keypad. */
    onSelectTab: (PickerTab?) -> Unit,
    /** The tab "Internal" is there: switched on for the box in use. */
    showInternal: Boolean,
    /** The list of a tab. */
    lists: @Composable (PickerTab) -> Unit,
    /** The lists' reload button: recent calls and phone books read anew. */
    onReload: () -> Unit,
    /** Something just removed, offered to be put back; null: nothing. */
    undoOffer: UndoOffer?,
    onUndo: () -> Unit,
    /** The offer (its serial) went by without "Undo". */
    onUndoGone: (Long) -> Unit,
    /** On a list, a failure likely to pass ([UiState.quietError]) went by without "Try again". */
    onQuietErrorGone: () -> Unit,
    onNumberChange: (String) -> Unit,
    /** The number field itself: the cursor set or a selection made (start, end), or its text changed. */
    onFieldChange: (String, Int, Int) -> Unit,
    /** The quiet note about a failure likely to pass ([UiState.quietError]) was tapped: try again. */
    onRetry: () -> Unit,
    onDigit: (Char) -> Unit,
    /** Long press on a digit: speed dial, else like a tap ("0": "+"). */
    onLongDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onDial: () -> Unit,
    onHangup: () -> Unit,
    onSelectPhone: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    /** The line about new missed calls was tapped: "Recent" with just the missed calls. */
    onShowMissedCalls: () -> Unit,
    /** The clipboard's text, for the phone number in it. */
    onPaste: (String) -> Unit,
    onChooseNumber: (String) -> Unit,
    onDismissNumberChoice: () -> Unit,
    /** Opens the call forwarding of the box in use. */
    onOpenDeflections: () -> Unit,
    /** Places the call with the own number withheld (long press on the green button). */
    onDialHidden: () -> Unit,
    /** Asks the box again whether its numbers are registered (tap on the warning). */
    onCheckLines: () -> Unit,
    /** Places the call from another own number of the box (long press on the green button). */
    onDialFrom: (OwnNumber) -> Unit,
    /** The note that the call monitor is off was tapped: to where it is switched on. */
    onMonitorOff: () -> Unit,
    onSuggestion: (Suggestion) -> Unit,
    /** Pulled down: read everything the tab shows from the box anew. */
    onPullRefresh: () -> Unit,
) {
    // Pull to refresh: how far the dialer is pulled down (1: letting go refreshes) – shown by the helmet.
    val pull = remember { Animatable(0f) }
    val pullScope = rememberCoroutineScope()
    val pullHaptics = LocalHapticFeedback.current
    val pullDistance = with(LocalDensity.current) { PULL_DISTANCE_DP.dp.toPx() }
    val refreshLabel = stringResource(R.string.dialer_refresh)
    state.numberChoice?.let { NumberChoiceDialog(it, onChooseNumber, onDismissNumberChoice) }
    // While no box is reachable, a tap on the title's note (or on the one above the call buttons) says why
    // and what helps (Wi-Fi at home, a VPN).
    var explainNoBox by rememberSaveable { mutableStateOf(false) }
    if (explainNoBox && state.noBoxReachable) {
        NotAtHomeDialog(state.networkKind, onSearchAgain = onPullRefresh, onDismiss = { explainNoBox = false })
    }
    val snackbars = remember { SnackbarHostState() }
    ListSnackbars(snackbars, undoOffer, onUndo, onUndoGone, state.quietError.takeIf { tab != null }, onRetry, onQuietErrorGone)
    Scaffold(
        snackbarHost = { SnackbarHost(snackbars) },
        // Pulled down anywhere – the title included – the dialer reads the box anew.
        modifier = Modifier.pullToRefresh(pull, pullDistance, pullScope, pullHaptics, onPullRefresh),
        topBar = {
            TopAppBar(
                // A little lower than usual: more room for the keypad, the number field closer to it – lower
                // still on a phone turned, where height is shortest.
                expandedHeight = if (LocalConfiguration.current.screenHeightDp < LOW_SCREEN_HEIGHT) 48.dp else 56.dp,
                title = {
                    // The helmet and the FritzBox in use – the helmet stands for the app's name.
                    // The helmet rocks while the app talks to the box; a long press on the title spins it (just for fun).
                    val box = state.profiles.firstOrNull { it.id == state.activeProfileId }?.name
                    val spin = rememberHelmetSpin()
                    val haptics = LocalHapticFeedback.current
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.pointerInput(Unit) {
                            detectTapGestures(onLongPress = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                spin.start()
                            })
                        },
                    ) {
                        TitleHelmet(
                            busy = state.busy,
                            spin = spin,
                            pull = pull.value,
                            // The app's name, no longer written beside it: for accessibility services.
                            description = stringResource(R.string.app_name),
                            number = state.number,
                            connectedSince = (state.callProgress as? CallProgress.Connected)?.since,
                            rest = helmetRest(state),
                        )
                        Spacer(Modifier.width(12.dp))
                        // The box in use as the title, centred beside the helmet – or, in its place, a note
                        // about the network (smaller, in up to two lines, as it is longer).
                        val notice = state.networkNotice?.asString()
                            ?: if (state.noBoxReachable) noBoxNotice(state.networkKind) else null
                        if (notice != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = if (state.noBoxReachable) {
                                    Modifier.clickable(onClickLabel = stringResource(R.string.not_at_home_what_now)) { explainNoBox = true }
                                } else {
                                    Modifier
                                },
                            ) {
                                Text(
                                    notice,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (state.noBoxReachable) {
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        Icons.Outlined.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        } else {
                            Text(box ?: stringResource(R.string.app_name), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                },
                actions = {
                    if (tab != null) {
                        IconButton(onClick = onReload, enabled = !state.busy) {
                            Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.picker_reload))
                        }
                    }
                    // Call forwarding: only for a reachable box that has some set up. While one is on, the
                    // button is filled (a badge would sit right on the icon's arrow); while none is, greyed
                    // out like a disabled one – but it still opens the page.
                    val deflections = state.deflections?.takeIf { it.isNotEmpty() && !state.noBoxReachable }
                    if (deflections != null) {
                        val on = deflections.any { it.enabled }
                        val description = stringResource(if (on) R.string.deflections_on else R.string.deflections_off)
                        if (on) {
                            FilledTonalIconButton(onClick = onOpenDeflections) {
                                Icon(PhoneForwardedIcon, contentDescription = description)
                            }
                        } else {
                            IconButton(onClick = onOpenDeflections) {
                                Icon(
                                    PhoneForwardedIcon,
                                    contentDescription = description,
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                                )
                            }
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.settings))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                // The gesture's way for accessibility services.
                .semantics {
                    customActions = listOf(CustomAccessibilityAction(refreshLabel) { onPullRefresh(); true })
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Activity indicator over what lies below it, taking no room of its own: the layout never jumps,
            // and the number field stays close to the bar above.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(0.dp)
                    .zIndex(1f)
            ) {
                if (state.busy) {
                    LinearProgressIndicator(
                        Modifier
                            .fillMaxWidth()
                            .wrapContentHeight(Alignment.Top, unbounded = true),
                    )
                }
            }

            // The demo box in use: its contacts are made up and its calls ring nowhere – say so all along.
            if (state.activeProfile?.isDemo == true) DemoStrip()

            // [compact]: a phone turned – a smaller number, so the left side fits without scrolling.
            val numberField: @Composable (compact: Boolean) -> Unit = { compact ->
                // Input comes from the dial pad, at the cursor: a tap in the field sets it (to fix a typo
                // in the middle), but no keyboard comes up – the field's requests for one are held back.
                val onSurface = MaterialTheme.colorScheme.onSurface
                val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
                // When ⌫ was last tapped (or held), so a tap too many does not reach the paste button in its place.
                var lastDeletion by remember { mutableLongStateOf(0L) }
                // Grouped as numbers are written in the box' country, to be read at a glance.
                val fieldContext = LocalContext.current
                val codes = state.activeProfile?.dialingCodes
                val grouping = remember(codes) { NumberGrouping(phoneNumberFormat(deviceCountryIso(fieldContext), codes)) }
                val cursor = state.cursor
                // Another tab: the cursor (and the keyboard of a list's search) let go of.
                val focus = LocalFocusManager.current
                LaunchedEffect(tab) { focus.clearFocus() }
                // On the keypad its keys type into the field, so no keyboard comes up; with a list shown the
                // field is that list's search, typed on the keyboard.
                val searching by rememberUpdatedState(tab != null)
                InterceptPlatformTextInput(interceptor = { request, next -> if (searching) next.startInputMethod(request) else awaitCancellation() }) {
                    OutlinedTextField(
                        value = TextFieldValue(state.number, TextRange(cursor.first, cursor.last)),
                        onValueChange = { onFieldChange(it.text, it.selection.min, it.selection.max) },
                        // Told apart from a list's search field below it in the tests.
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(NUMBER_FIELD_TAG),
                        singleLine = true,
                        visualTransformation = grouping,
                        // Never on two lines (long translation, large font): rather cut off with "…".
                        // After a speed dial it says which one, and whose number it is.
                        // With a list shown: what the field is for there.
                        leadingIcon = if (tab != null) {
                            { Icon(Icons.Default.Search, contentDescription = null) }
                        } else null,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                        label = {
                            Text(
                                // With a list shown, empty or typed into: its search.
                                if (tab != null && (state.number.isEmpty() || state.number == state.typedNumber)) {
                                    stringResource(R.string.phonebook_search)
                                } else {
                                    state.numberLabel?.asString() ?: state.matchedName ?: stringResource(R.string.dialer_number_label)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        textStyle = (if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall).copy(textAlign = TextAlign.Center),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedTextColor = onSurface,
                            unfocusedLabelColor = onSurfaceVariant,
                            unfocusedTrailingIconColor = onSurfaceVariant,
                            focusedTrailingIconColor = onSurfaceVariant,
                        ),
                        trailingIcon = {
                            if (state.number.isNotEmpty()) {
                                BackspaceButton(
                                    onBackspace = { lastDeletion = SystemClock.uptimeMillis(); onBackspace() },
                                    onClear = { lastDeletion = SystemClock.uptimeMillis(); onNumberChange("") },
                                )
                            } else {
                                // An empty field offers the clipboard instead: read only when tapped.
                                val context = LocalContext.current
                                IconButton(onClick = {
                                    // ⌫ tapped in a row, once too often: that tap is not meant for the clipboard,
                                    // which has taken its place just now.
                                    if (SystemClock.uptimeMillis() - lastDeletion < PASTE_AFTER_DELETION_MILLIS) return@IconButton
                                    val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
                                    onPaste(clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty())
                                }) {
                                    Icon(PasteIcon, contentDescription = stringResource(R.string.dialer_paste))
                                }
                            }
                        },
                    )
                }
            }
            // Below the number field: the keypad and the lists a number is taken from.
            val tabs: @Composable (oneLine: Boolean) -> Unit = { oneLine ->
                MainTabs(tab, onSelectTab, showInternal, state.newMissedCalls, oneLine)
            }
            // A list, in the keypad's place – on a wide screen no wider than this, in the middle: a name and
            // its time stay within one glance.
            val listPane: @Composable (PickerTab) -> Unit = { shownTab ->
                Column(
                    Modifier
                        .widthIn(max = PICKER_MAX_WIDTH)
                        .fillMaxSize()
                ) { lists(shownTab) }
            }
            // Swiping sideways goes from tab to tab, in their order: the keypad first, then the lists.
            val tabOrder: List<PickerTab?> = listOf(null, PickerTab.RECENT, PickerTab.SPEED_DIALS, PickerTab.PHONEBOOKS) +
                listOfNotNull(PickerTab.INTERNAL.takeIf { showInternal })
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            val swipe = Modifier.swipeBetweenTabs(tab, tabOrder, rtl, onSelectTab)

            // Wide and low (a phone turned, a tablet across): the keypad beside the rest, which scrolls if it must.
            // Otherwise one column – on a tablet held upright no wider than a phone's, the keys a little larger.
            BoxWithConstraints(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                val wide = maxWidth - SIDE_PADDING * 2 >= WIDE_MIN_WIDTH && maxWidth - SIDE_PADDING * 2 > maxHeight - 8.dp
                // What is left inside the side-by-side row's padding (8 dp below).
                val paneHeight = maxHeight - 8.dp
                val low = paneHeight < LOW_MAX_HEIGHT
                // Side by side: two panes of the same width, together in the middle.
                val paneWidth = min((maxWidth - SIDE_PADDING * 2 - PANE_GAP) / 2, PANE_MAX_WIDTH)
                val maxKey = if (LocalConfiguration.current.smallestScreenWidthDp >= 600) 96.dp else 80.dp

                // While a number typed by hand has suggestions, they take the tabs' place; until there are any
                // (a key or two, nothing that fits) the tabs stay, the lists one tap away. A number from elsewhere
                // (a list, a suggestion, a speed dial) needs none.
                val typing = tab == null && state.number.isNotEmpty() && state.number == state.typedNumber && state.suggestions.isNotEmpty()
                val suggestionsOrTabs: @Composable () -> Unit = {
                    Spacer(Modifier.height(FIELD_GAP))
                    // Both take the same room – the taller one's –, so the keypad below never jumps.
                    OneOfTwo(
                        showFirst = typing,
                        first = { SuggestionRow(state.suggestions, onSuggestion) },
                        // A phone turned: the titles on one line, so the left side fits its height.
                        second = { tabs(wide && low) },
                    )
                }

                val tones = rememberKeyTones(state.keyTonesEnabled)
                val keypad: @Composable (Modifier) -> Unit = { modifier ->
                    DialPad(
                        onDigit = { tones?.play(it); onDigit(it) },
                        onLongDigit = { tones?.play(it); onLongDigit(it) },
                        speedDials = state.usablePhoneSpeedDials,
                        maxKey = maxKey,
                        modifier = modifier,
                    )
                }
                val phoneSelector: @Composable () -> Unit = {
                    PhoneSelector(
                        phones = state.phones,
                        selected = state.selectedPhone,
                        busy = state.busy,
                        onSelect = onSelectPhone,
                        onRefresh = onRefresh,
                    )
                }
                val mobileCall = rememberMobileNetworkCall()
                // No box to call through (away from home): the green button hands the number to the phone's
                // own dialer instead – with a badge on it, and a note in the status line.
                val mobileInstead = state.noBoxReachable && state.callProgress == null &&
                    mobileCall?.number(state.number) != null
                val statusLine: @Composable () -> Unit = {
                    // Its room stays reserved while the feature is on, so the layout does not jump with each call.
                    // Numbers not registered are warned about even without it.
                    val linesDown = state.linesDown
                    if (state.callStatusEnabled || linesDown.isNotEmpty() || state.quietError != null || mobileInstead) {
                        // A phone turned: closer, so it fits below the phone to ring without scrolling.
                        Spacer(Modifier.height(if (wide && low) 2.dp else 8.dp))
                        CallStatusLine(
                            state.callProgress,
                            FritzDialer.splitExtension(state.number),
                            state.newMissedCalls,
                            linesDown,
                            allLinesDown = linesDown.size == state.lines.size,
                            state.activeProfile?.name ?: stringResource(R.string.fritzbox),
                            onShowMissedCalls,
                            onCheckLines,
                            state.quietError,
                            onRetry,
                            // Only for the number of the call that failed, still in the field.
                            onDial.takeIf {
                                val dialled = state.redialNumber?.let { FritzDialer.splitExtension(it).number }
                                dialled != null && FritzDialer.splitExtension(state.number).number == dialled &&
                                    !state.busy && !state.noBoxReachable
                            },
                            mobileInstead,
                            { explainNoBox = true },
                            onMonitorOff,
                        )
                    }
                }
                val actionButtons: @Composable () -> Unit = {
                    val redial = state.number.isEmpty() && state.redialNumber != null
                    // Side by side – beside the phone to ring of a phone turned, closer together and smaller.
                    val buttonSize = if (wide && low) 56.dp else 68.dp
                    val iconSize = if (wide && low) 26.dp else 30.dp
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(if (wide && low) 12.dp else 32.dp),
                        verticalArrangement = Arrangement.spacedBy(24.dp),
                        maxItemsInEachRow = 2,
                    ) {
                        val show = LocalNumberDisplay.current
                        RoundActionButton(
                            onClick = if (mobileInstead) {
                                { mobileCall?.call(state.number); Unit }
                            } else onDial,
                            // A long press offers the call with the own number withheld.
                            // and, with several internet numbers on the box, the call from one of them.
                            // Not for an empty field, whose tap only brings the last number back.
                            // Not via the mobile network either: the box' codes mean nothing there.
                            menu = if (redial || state.noBoxReachable) emptyList() else listOf(
                                stringResource(R.string.dialer_dial) to onDial,
                                stringResource(R.string.dialer_dial_hidden) to onDialHidden,
                            ) + state.dialFromNumbers.map { own ->
                                // Grouped as everywhere else, and kept whole in the menu's line.
                                val number = unbroken(show(own.number))
                                val label = if (own.name.isBlank()) number else "${own.name} ($number)"
                                stringResource(R.string.dialer_dial_from, label) to { onDialFrom(own) }
                            } + listOfNotNull(
                                // Also with a box at hand – its lines may be down, or the call cheaper that way.
                                mobileCall?.takeIf { it.number(state.number) != null }?.let { it.label to { it.call(state.number) } },
                            ),
                            // Only when there is something dialable (same check the dial action uses).
                            // No box to dial through: entering a number still works, dialling does not.
                            // Not for the number of the call under way: dialling it again would only ring the phone again.
                            // An empty field: it brings back the number dialled last (dialled with the next tap).
                            // No box: the number via the mobile network instead – or, the field empty, the last one back.
                            enabled = mobileInstead || state.noBoxReachable && redial ||
                                !state.busy && !state.noBoxReachable && (
                                redial ||
                                    FritzDialer.sanitizeNumber(state.number).isNotEmpty() &&
                                    // A name searched for ("anna") is nothing to dial.
                                    NumberText.isDialable(state.number) &&
                                    FritzDialer.splitExtension(state.number).number != state.callUnderway
                                ),
                            color = CallGreen,
                            size = buttonSize,
                        ) {
                            CallIcon(
                                contentDescription = stringResource(
                                    when {
                                        mobileInstead -> R.string.dialer_dial_mobile_instead
                                        redial -> R.string.dialer_redial
                                        else -> R.string.dialer_dial
                                    },
                                ),
                                viaMobile = mobileInstead,
                                modifier = Modifier.size(iconSize),
                            )
                        }
                        RoundActionButton(onClick = onHangup, enabled = state.dialActive && !state.busy, color = HangupRed, size = buttonSize) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.dialer_hang_up), modifier = Modifier.size(iconSize))
                        }
                    }
                }

                // The keypad or a list, sliding in from the side of its tab; swiping goes from tab to tab.
                val tabContent: @Composable (Modifier, @Composable (Modifier) -> Unit) -> Unit = { modifier, keys ->
                    AnimatedContent(
                        targetState = tab,
                        modifier = modifier.then(swipe),
                        contentAlignment = Alignment.TopCenter,
                        transitionSpec = {
                            // From the side the new tab is on – to the right of the old one, from the right.
                            val forward = tabOrder.indexOf(targetState) > tabOrder.indexOf(initialState)
                            val sign = (if (forward) 1 else -1) * (if (rtl) -1 else 1)
                            slideInHorizontally { it * sign } togetherWith slideOutHorizontally { -it * sign }
                        },
                        label = "tab",
                    ) { shownTab ->
                        if (shownTab != null) listPane(shownTab) else keys(Modifier.fillMaxSize())
                    }
                }

                if (wide) {
                    // Side by side: on the left all that stays – the number, the tabs, the phone to ring, the
                    // buttons –, beside it the keypad or a list. Swiping changes that side only.
                    Row(
                        Modifier
                            .fillMaxSize()
                            // No room above: the number field's label has its own, as in one column.
                            .padding(start = SIDE_PADDING, end = SIDE_PADDING, bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (low) LOW_PANE_GAP else PANE_GAP, Alignment.CenterHorizontally),
                    ) {
                        Column(
                            Modifier
                                // A phone turned: the left side no wider than it needs, the room for the lists.
                                .width(if (low) min(paneWidth, LOW_LEFT_WIDTH) else paneWidth)
                                // Only if it must (a very large font): scrolls rather than cut off.
                                .verticalScroll(rememberScrollState()),
                            // From the top, level with the keys beside it – not in the middle, far below the top bar.
                            verticalArrangement = Arrangement.Top,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            numberField(low)
                            suggestionsOrTabs()
                            Spacer(Modifier.height(if (low) 4.dp else 12.dp))
                            if (low) {
                                // A phone turned: too low for the buttons below the phone to ring – beside it.
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.weight(1f)) { phoneSelector() }
                                    Spacer(Modifier.width(12.dp))
                                    actionButtons()
                                }
                                statusLine()
                            } else {
                                phoneSelector()
                                statusLine()
                                Spacer(Modifier.height(12.dp))
                                actionButtons()
                            }
                        }
                        if (low) {
                            tabContent(
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            ) { keypad(it) }
                        } else {
                            tabContent(
                                Modifier
                                    .width(paneWidth)
                                    .fillMaxHeight(),
                            ) { keypad(it) }
                        }
                    }
                } else {
                    // One column: the number field and the tabs stay, below them the keypad or a list slides in.
                    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Column(
                            Modifier
                                .widthIn(max = PANE_MAX_WIDTH + SIDE_PADDING * 2)
                                .padding(horizontal = SIDE_PADDING),
                        ) {
                            numberField(false)
                            suggestionsOrTabs()
                        }
                        // In one column the keypad comes with the phone to ring and the buttons below it.
                        tabContent(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        ) { _ ->
                            Column(
                                Modifier
                                    .widthIn(max = PANE_MAX_WIDTH + SIDE_PADDING * 2)
                                    .fillMaxHeight()
                                    .padding(start = SIDE_PADDING, end = SIDE_PADDING, bottom = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                // The keys a little apart from the tabs' line (or the suggestions).
                                Spacer(Modifier.height(8.dp))
                                // Takes all remaining height; keys shrink on small screens.
                                keypad(
                                    Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                )
                                Spacer(Modifier.height(8.dp))
                                phoneSelector()
                                statusLine()
                                Spacer(Modifier.height(8.dp))
                                actionButtons()
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Under the top bar while the demo box is in use: it is no real box. */
@Composable
private fun DemoStrip() {
    Text(
        stringResource(R.string.dialer_demo_strip),
        // Should it wrap (a large font), into two lines of like length – not one word alone on the second.
        style = MaterialTheme.typography.labelLarge.copy(lineBreak = LineBreak.Heading),
        color = MaterialTheme.colorScheme.onTertiaryContainer,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

/** Several numbers in a shared or pasted text: which one goes into the dialer. */
@Composable
private fun NumberChoiceDialog(numbers: List<String>, onChoose: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.number_choice_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                numbers.forEach { number ->
                    Text(
                        number,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onChoose(number) }
                            .padding(vertical = 12.dp),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Material "content_paste" glyph (clipboard, Apache 2.0). */
private val PasteIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ContentPaste",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(
            "M19,2h-4.18C14.4,0.84 13.3,0 12,0c-1.3,0 -2.4,0.84 -2.82,2L5,2c-1.1,0 -2,0.9 -2,2v16c0,1.1 0.9,2 2,2h14" +
                "c1.1,0 2,-0.9 2,-2L21,4c0,-1.1 -0.9,-2 -2,-2zM12,2c0.55,0 1,0.45 1,1s-0.45,1 -1,1 -1,-0.45 -1,-1 0.45,-1 1,-1z" +
                "M19,20L5,20L5,4h2v3h10L17,4h2v16z"
        ),
        fill = SolidColor(Color.Black),
    ).build()
}

/** From this width on, a screen wider than high shows the keypad beside the rest. */
private val WIDE_MIN_WIDTH = 560.dp

/** The dialer's column (or each of its two panes) is at most this wide – on a tablet, too. */
private val PANE_MAX_WIDTH = 480.dp

/** Between the two panes. */
private val PANE_GAP = 32.dp

/** A phone turned: between the left side and the keypad (or a list) – less, to leave the lists more room. */
private val LOW_PANE_GAP = 20.dp

/** A phone turned: the left side at most this wide – the number, the tabs, the phone to ring and the buttons fit. */
private val LOW_LEFT_WIDTH = 360.dp

/** Side by side and lower than this, the call buttons go beside the keys. */
private val LOW_MAX_HEIGHT = 420.dp

/** A screen less high than this (dp; a phone turned): the top bar lower still. */
private const val LOW_SCREEN_HEIGHT = 480

/** How long after the last ⌫ the paste button, in its place once the field is empty, ignores taps. */
private const val PASTE_AFTER_DELETION_MILLIS = 1000L

/** The number field's test tag. */
internal const val NUMBER_FIELD_TAG = "number"

/**
 * [first] or [second], as [showFirst] says, in the room of the taller of the two: both are measured,
 * only the one shown is placed (and so drawn and touched).
 */
@Composable
private fun OneOfTwo(showFirst: Boolean, first: @Composable () -> Unit, second: @Composable () -> Unit) {
    Layout(
        contents = listOf({ Column { first() } }, { Column { second() } }),
    ) { (firsts, seconds), constraints ->
        val loose = constraints.copy(minHeight = 0)
        val a = firsts.map { it.measure(loose) }
        val b = seconds.map { it.measure(loose) }
        val height = (a + b).maxOf { it.height }
        val width = (a + b).maxOf { it.width }
        layout(width, height) {
            // In the middle of that room, should the one shown be the lower.
            (if (showFirst) a else b).forEach { it.place(0, (height - it.height) / 2) }
        }
    }
}

/** Between the number field and the tabs (or the suggestions in their place). */
private val FIELD_GAP = 6.dp

/** Left and right of the dialer's column (or its two panes). */
private val SIDE_PADDING = 24.dp

/** A sideways swipe at least this long goes on to the next tab. */
private val SWIPE_MIN = 56.dp

/**
 * Swiping sideways goes from [tab] to the one beside it in [order] – to the left the next one (the
 * other way round in a right-to-left language). What is swiped on itself (a row swiped away, a list
 * across) comes first.
 */
private fun Modifier.swipeBetweenTabs(
    tab: PickerTab?,
    order: List<PickerTab?>,
    rtl: Boolean,
    onSelect: (PickerTab?) -> Unit,
): Modifier = pointerInput(tab, order, rtl) {
    var dragged = 0f
    detectHorizontalDragGestures(
        onDragStart = { dragged = 0f },
        onDragEnd = {
            val step = when {
                dragged <= -SWIPE_MIN.toPx() -> 1
                dragged >= SWIPE_MIN.toPx() -> -1
                else -> 0
            } * (if (rtl) -1 else 1)
            val next = order.indexOf(tab) + step
            if (step != 0 && next in order.indices) onSelect(order[next])
        },
    ) { change, dx ->
        dragged += dx
        change.consume()
    }
}
