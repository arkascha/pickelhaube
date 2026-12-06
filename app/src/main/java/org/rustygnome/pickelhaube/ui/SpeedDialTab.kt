package org.rustygnome.pickelhaube.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.Alignment
import org.rustygnome.pickelhaube.R
import org.rustygnome.pickelhaube.data.SpeedDial
import org.rustygnome.pickelhaube.data.SpeedDials

/**
 * The number picker's "Speed dial" tab, in two parts that never collide: this phone's own speed
 * dials 1–9 (valid with every box; free slots can be set up from the phone books, a long press on
 * a set one changes or removes it), and the two-digit ones set up in the phone books of the box in
 * use (while the box is there: a new one from the phone books, a long press on one changes or
 * removes it). Tapping one puts its number into the dialer; its call button calls it right away.
 */
@Composable
fun SpeedDialTab(
    /** What is typed into the number field: only the speed dials matching it (see [entryMatches]). */
    filter: String = "",
    /** This phone's speed dials; null when switched off in the settings. */
    phoneSpeedDials: List<SpeedDial>?,
    /** The speed dials of the box in use; null when switched off for it. */
    boxSpeedDials: List<SpeedDial>?,
    /** Name of the box in use (as in the settings). */
    boxName: String?,
    /** The box' phone books (which hold its speed dials) have been read. */
    boxLoaded: Boolean,
    busy: Boolean,
    onPick: (SpeedDial) -> Unit,
    /** Calls a speed dial right away; null: no call buttons (picking for a widget). */
    onCall: ((SpeedDial) -> Unit)?,
    /** A box to call through is there: the call buttons work. */
    callEnabled: Boolean,
    /** Choose a number from the phone books for this phone's speed dial slot. */
    onAssign: (String) -> Unit,
    onRemove: (String) -> Unit,
    /** The box' speed dials can be changed now (the box is there and its phone books are read). */
    boxEditable: Boolean,
    /** Choose a number from the phone books for the box' speed dial slot (null: a new one). */
    onAssignBox: (String?) -> Unit,
    onRemoveBox: (String) -> Unit,
    /** Entries of the box' own phone books that copy a contact of an online one: these may be deleted. */
    onlineCopies: List<OnlineCopy>,
    onDeleteCopy: (OnlineCopy) -> Unit,
) {
    if (phoneSpeedDials == null && boxSpeedDials == null) {
        Message(stringResource(R.string.speed_dial_none_enabled), MascotPose.CLIPBOARD)
        return
    }
    // Searching: just the speed dials that match – no free slots, nothing to set up.
    val context = LocalContext.current
    val countryIso = remember { deviceCountryIso(context) }
    val searching = filter.isNotBlank()
    val matching = { dials: List<SpeedDial>? ->
        dials?.filter { entryMatches(filter, it.name, listOf(it.number), key = { n -> numberKey(n, countryIso, null) }) }
    }
    val phoneFound = if (searching) matching(phoneSpeedDials) else phoneSpeedDials
    val boxFound = if (searching) matching(boxSpeedDials) else boxSpeedDials
    if (searching && phoneFound.isNullOrEmpty() && boxFound.isNullOrEmpty()) {
        Message(stringResource(R.string.list_no_match, filter.trim()), MascotPose.SEARCHING, stringResource(R.string.phonebook_no_match_headline))
        return
    }
    // This phone's free slots shown one by one (to set one up), or folded into one row.
    var showFree by rememberSaveable { mutableStateOf(false) }
    val phoneTitle = stringResource(R.string.this_phone)
    val boxTitle = boxName ?: stringResource(R.string.fritzbox)
    LazyColumn(Modifier.fillMaxSize(), state = rememberLazyListState()) {
        if (searching) {
            listOf(Triple(phoneFound, phoneTitle, true), Triple(boxFound, boxTitle, false)).forEach { (found, title, phone) ->
                if (found.isNullOrEmpty()) return@forEach
                item { SectionTitle(title, emptyList()) }
                items(found, key = { "${if (phone) "phone" else "box"}-${it.slot}" }) { speedDial ->
                    if (phone) {
                        PhoneSlotRow(
                            slot = speedDial.slot,
                            speedDial = speedDial,
                            onPick = onPick,
                            onCall = onCall,
                            callEnabled = callEnabled,
                            onAssign = { onAssign(speedDial.slot) },
                            onRemove = { onRemove(speedDial.slot) },
                        )
                    } else {
                        val copy = onlineCopies.firstOrNull { c -> c.entry.numbers.any { it.speedDial == speedDial.slot } }
                        BoxSlotRow(
                            speedDial = speedDial,
                            editable = boxEditable,
                            onPick = onPick,
                            onCall = onCall,
                            callEnabled = callEnabled,
                            onChange = { onAssignBox(speedDial.slot) },
                            onRemove = { onRemoveBox(speedDial.slot) },
                            onDeleteCopy = copy?.let { { onDeleteCopy(it) } },
                        )
                    }
                    HorizontalDivider()
                }
            }
            return@LazyColumn
        }
        if (phoneSpeedDials != null) {
            item {
                SectionTitle(
                    stringResource(R.string.this_phone),
                    listOf(stringResource(R.string.speed_dial_phone_help)),
                )
            }
            // The free slots folded into one row, so the speed dials in use – the box' ones too – come first.
            val free = SpeedDials.PHONE_SLOTS.filter { slot -> phoneSpeedDials.none { it.slot == slot } }
            val shown = if (showFree) SpeedDials.PHONE_SLOTS else SpeedDials.PHONE_SLOTS - free.toSet()
            items(shown, key = { "phone-$it" }) { slot ->
                PhoneSlotRow(
                    slot = slot,
                    speedDial = phoneSpeedDials.firstOrNull { it.slot == slot },
                    onPick = onPick,
                    onCall = onCall,
                    callEnabled = callEnabled,
                    onAssign = { onAssign(slot) },
                    onRemove = { onRemove(slot) },
                )
                HorizontalDivider()
            }
            if (free.isNotEmpty()) {
                item(key = "phone-free") {
                    FreeSlotsRow(count = free.size, expanded = showFree, onToggle = { showFree = !showFree })
                    HorizontalDivider()
                }
            }
        }
        if (boxSpeedDials != null) {
            item {
                SectionTitle(
                    boxName ?: stringResource(R.string.fritzbox),
                    listOf(stringResource(R.string.speed_dial_box_help)),
                )
            }
            when {
                boxSpeedDials.isEmpty() && busy -> item { Message(stringResource(R.string.phonebook_loading), MascotPose.SEARCHING) }
                boxSpeedDials.isEmpty() && !boxLoaded -> item { Message(stringResource(R.string.speed_dial_box_failed), MascotPose.PUZZLED) }
                boxSpeedDials.isEmpty() -> item { Message(stringResource(R.string.speed_dial_box_none), MascotPose.WAVING, stringResource(R.string.speed_dial_box_none_headline)) }
                else -> items(boxSpeedDials, key = { "box-${it.slot}" }) { speedDial ->
                    val copy = onlineCopies.firstOrNull { c -> c.entry.numbers.any { it.speedDial == speedDial.slot } }
                    BoxSlotRow(
                        speedDial = speedDial,
                        editable = boxEditable,
                        onPick = onPick,
                        onCall = onCall,
                        callEnabled = callEnabled,
                        onChange = { onAssignBox(speedDial.slot) },
                        onRemove = { onRemoveBox(speedDial.slot) },
                        onDeleteCopy = copy?.let { { onDeleteCopy(it) } },
                    )
                    HorizontalDivider()
                }
            }
            if (boxEditable) {
                item(key = "box-new") {
                    ListItem(
                        leadingContent = { ActionColumn { Icon(Icons.Default.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary) } },
                        headlineContent = { Text(stringResource(R.string.speed_dial_box_add)) },
                        modifier = Modifier.clickable { onAssignBox(null) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String, help: List<String>) {
    OptionTitle(
        title,
        help,
        Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp),
        style = MaterialTheme.typography.titleSmall.copy(color = MaterialTheme.colorScheme.primary),
        atEnd = false,
    )
}

/** The slot number in front of a speed dial, in a fixed width so the names line up. */
@Composable
private fun SlotLabel(slot: String) {
    // At the row's right end, where the other lists say when or from which book: the key to hold.
    Text(
        slot,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(8.dp))
            .widthIn(min = 32.dp)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** The column at a row's start for its action – a call button's width, so the "+" of other rows stands in line. */
@Composable
private fun ActionColumn(content: @Composable () -> Unit) {
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { content() }
}

/**
 * The start of a speed dial's row, as in the other lists: what a tap there does – call ([call]), or set a
 * free slot up ([setUp]) – in a column of its own (empty while neither: picking for a widget), then whose
 * it is ([name]; null: a free slot, an empty dashed circle).
 */
@Composable
private fun SlotLeading(name: String?, call: (@Composable () -> Unit)?, setUp: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ActionColumn {
            when {
                call != null -> call()
                setUp -> Icon(Icons.Default.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
        if (name != null) {
            InitialsCircle(name)
        } else {
            val outline = MaterialTheme.colorScheme.outline
            Box(
                Modifier
                    .size(INITIALS_CIRCLE_SIZE)
                    .drawBehind {
                        val stroke = 1.5.dp.toPx()
                        drawCircle(
                            outline,
                            radius = (size.minDimension - stroke) / 2,
                            style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                        )
                    },
            )
        }
    }
}

/**
 * This phone's free slots, folded: how many there are – a tap shows them, one by one, to set one up;
 * shown, the same row folds them again.
 */
@Composable
private fun FreeSlotsRow(count: Int, expanded: Boolean, onToggle: () -> Unit) {
    val text = if (expanded) stringResource(R.string.speed_dial_hide_free)
    else pluralStringResource(R.plurals.speed_dial_free_slots, count, count)
    ListItem(
        leadingContent = { ActionColumn { Icon(Icons.Default.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary) } },
        headlineContent = { Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        trailingContent = {
            Icon(if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null)
        },
        modifier = Modifier.clickable(
            onClickLabel = stringResource(if (expanded) R.string.speed_dial_hide_free else R.string.speed_dial_show_free),
            onClick = onToggle,
        ),
    )
}

/** One of the box' speed dials: tap to use; long press – while the box is there – to replace or remove. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BoxSlotRow(
    speedDial: SpeedDial,
    editable: Boolean,
    onPick: (SpeedDial) -> Unit,
    onCall: ((SpeedDial) -> Unit)?,
    callEnabled: Boolean,
    onChange: () -> Unit,
    onRemove: () -> Unit,
    /** Deletes the entry, a copy of an online contact; null when it is none. */
    onDeleteCopy: (() -> Unit)?,
) {
    var menu by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    Box {
        ListItem(
            leadingContent = {
                SlotLeading(
                    speedDial.name,
                    call = onCall?.let { call -> { CallButton(speedDial.number, speedDial.name, enabled = callEnabled) { call(speedDial) } } },
                    setUp = false,
                )
            },
            headlineContent = { Text(speedDial.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = { Text(LocalNumberDisplay.current(speedDial.number), maxLines = 1) },
            trailingContent = { SlotLabel(speedDial.slot) },
            modifier = Modifier.combinedClickable(
                onClick = { onPick(speedDial) },
                onLongClickLabel = stringResource(R.string.speed_dial_replace_or_remove).takeIf { editable },
                onLongClick = if (editable) {
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        menu = true
                    }
                } else null,
            ),
        )
        SlotMenu(
            expanded = menu,
            onDismiss = { menu = false },
            onChange = onChange,
            onRemove = onRemove,
            onDeleteCopy = onDeleteCopy,
            name = speedDial.name,
            number = speedDial.number,
            callable = onCall != null,
        )
    }
}

/** Replace or remove a speed dial – and for a box entry copying an online contact, delete that entry. */
@Composable
private fun SlotMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onChange: () -> Unit,
    onRemove: () -> Unit,
    onDeleteCopy: (() -> Unit)? = null,
    /** Whose the speed dial is: named in the menu's first line, above the number. */
    name: String,
    /** The speed dial's number, offered to be copied. */
    number: String,
    /** Whether it may be called from here – not while a number is picked (for a widget, a speed dial). */
    callable: Boolean,
) {
    val context = LocalContext.current
    val viaMobile = rememberMobileNetworkCall()?.takeIf { callable }?.action(number)
    // First, as in the green button's menu: dial, dial hiding the own number, dial from one of the box' numbers.
    val dialActions = rememberDialActions(callable)?.invoke(number).orEmpty()
    val show = LocalNumberDisplay.current
    AppDropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        MenuHeader(title = name.ifBlank { show(number) }, subtitle = show(number).takeIf { name.isNotBlank() })
        dialActions.forEach {
            MenuEntry(
                text = { Text(it.label) },
                onClick = { onDismiss(); it.onClick() },
            )
        }
        viaMobile?.let {
            MenuEntry(
                text = { Text(it.label) },
                onClick = { onDismiss(); it.onClick() },
            )
        }
        MenuEntry(
            text = { Text(stringResource(R.string.number_copy)) },
            onClick = { onDismiss(); copyNumber(context, number) },
        )
        MenuEntry(
            text = { Text(stringResource(R.string.speed_dial_replace)) },
            onClick = { onDismiss(); onChange() },
        )
        MenuEntry(
            text = { Text(stringResource(R.string.speed_dial_remove), color = MaterialTheme.colorScheme.error) },
            onClick = { onDismiss(); onRemove() },
        )
        onDeleteCopy?.let {
            MenuEntry(
                text = { Text(stringResource(R.string.copy_delete), color = MaterialTheme.colorScheme.error) },
                onClick = { onDismiss(); it() },
            )
        }
    }
}

/** One of this phone's slots: tap to use (or, when free, to set up); long press to replace or remove. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhoneSlotRow(
    slot: String,
    speedDial: SpeedDial?,
    onPick: (SpeedDial) -> Unit,
    onCall: ((SpeedDial) -> Unit)?,
    callEnabled: Boolean,
    onAssign: () -> Unit,
    onRemove: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    Box {
        ListItem(
            leadingContent = {
                SlotLeading(
                    speedDial?.name,
                    call = if (speedDial != null && onCall != null) {
                        { CallButton(speedDial.number, speedDial.name, enabled = callEnabled) { onCall(speedDial) } }
                    } else null,
                    setUp = speedDial == null,
                )
            },
            headlineContent = {
                if (speedDial != null) {
                    Text(speedDial.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else {
                    Text(stringResource(R.string.speed_dial_free), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            supportingContent = speedDial?.let { { Text(LocalNumberDisplay.current(it.number), maxLines = 1) } },
            trailingContent = { SlotLabel(slot) },
            modifier = if (speedDial != null) {
                Modifier.combinedClickable(
                    onClick = { onPick(speedDial) },
                    onLongClickLabel = stringResource(R.string.speed_dial_replace_or_remove),
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        menu = true
                    },
                )
            } else {
                Modifier.combinedClickable(
                    onClickLabel = stringResource(R.string.speed_dial_set_up),
                    onClick = onAssign,
                )
            },
        )
        if (speedDial != null) {
            SlotMenu(
                expanded = menu,
                onDismiss = { menu = false },
                onChange = onAssign,
                onRemove = onRemove,
                name = speedDial.name,
                number = speedDial.number,
                callable = onCall != null,
            )
        }
    }
}
