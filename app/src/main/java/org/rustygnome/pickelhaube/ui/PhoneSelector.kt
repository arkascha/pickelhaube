package org.rustygnome.pickelhaube.ui

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Call
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected as isSelected
import androidx.compose.foundation.layout.padding
import org.rustygnome.pickelhaube.R
import org.rustygnome.pickelhaube.tr064.FritzDialer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PhoneSelector(
    phones: List<String>,
    selected: String?,
    busy: Boolean,
    onSelect: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val canOpen = !busy && phones.isNotEmpty()
    val shown = selected?.let(FritzDialer::displayName)
        ?: stringResource(if (phones.isEmpty()) R.string.dialer_no_phones else R.string.dialer_choose_phone)
    BoxWithConstraints {
        // Where it is narrow (beside the buttons of a phone turned) the name gets smaller to fit, down to
        // a size still readable; only then is it cut short with "…".
        val measurer = rememberTextMeasurer()
        val base = LocalTextStyle.current
        val density = LocalDensity.current
        val room = with(density) { (maxWidth - FIELD_PADDING - TRAILING_ICONS).toPx() }
        // With a large system font smaller than that if it must be, down to text about 10 dp high.
        val floor = minOf(MIN_FONT_SP, MIN_FONT_DP / density.fontScale)
        val textStyle = remember(shown, room, base, floor) {
            generateSequence(base.fontSize.value) { it - 1f }
                .takeWhile { it >= floor }
                .map { base.copy(fontSize = it.sp) }
                .firstOrNull { measurer.measure(shown, it, maxLines = 1).size.width <= room }
                ?: base.copy(fontSize = floor.sp)
        }
        ExposedDropdownMenuBox(
            expanded = expanded && canOpen,
            onExpandedChange = { if (canOpen) expanded = it },
        ) {
            OutlinedTextField(
                value = shown,
                onValueChange = {},
                textStyle = textStyle,
                readOnly = true,
                // One line – cut short with "…" where it is narrow (beside the buttons of a phone turned).
                singleLine = true,
                enabled = !busy,
                label = { Text(stringResource(R.string.dialer_ring_phone)) },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Reloads the list from the router. The menu anchor sees the same tap and would
                        // toggle the list open, so it is explicitly kept closed here.
                        IconButton(
                            onClick = {
                                expanded = false
                                onRefresh()
                            },
                            enabled = !busy,
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.dialer_reload_phones))
                        }
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && canOpen)
                        Spacer(Modifier.size(8.dp))
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, canOpen),
            )
            // Where the list is longer than the room for it (a phone turned): faded edges and a slim bar say
            // that there is more above or below.
            val scroll = rememberScrollState()
            // The app's own surface, rounded and edged like its cards – not the plain grey of a bare menu.
            val menuColor = MaterialTheme.colorScheme.surfaceContainerLow
            ExposedDropdownMenu(
                expanded = expanded && canOpen,
                onDismissRequest = { expanded = false },
                scrollState = scroll,
                shape = RoundedCornerShape(16.dp),
                containerColor = menuColor,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.scrollHints(
                    scroll,
                    fade = menuColor,
                    bar = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                ),
            ) {
                // A screen this low (a phone turned): the entries closer together, so more of them fit.
                val compact = LocalConfiguration.current.screenHeightDp < COMPACT_SCREEN_HEIGHT
                phones.forEach { phone ->
                    val chosen = phone == selected
                    // The phone ringing now: marked, on a tinted pill.
                    DropdownMenuItem(
                        text = {
                            Text(
                                FritzDialer.displayName(phone),
                                fontWeight = if (chosen) FontWeight.SemiBold else null,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                if (chosen) Icons.Default.Check else Icons.Default.Call,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        colors = MenuDefaults.itemColors(
                            textColor = if (chosen) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                            leadingIconColor = if (chosen) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        modifier = Modifier
                            .then(if (compact) Modifier.height(COMPACT_ITEM_HEIGHT) else Modifier)
                            .padding(horizontal = 6.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .then(if (chosen) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)
                            .semantics { isSelected = chosen },
                        onClick = {
                            expanded = false
                            onSelect(phone)
                        },
                    )
                }
            }
        }
    }
}

/** The field's own room left of the name. */
private val FIELD_PADDING = 16.dp

/** Reload, the arrow and the space after it, right of the name. */
private val TRAILING_ICONS = 48.dp + 24.dp + 8.dp + 16.dp

/** The name gets no smaller than this; past it, it is cut short. */
private const val MIN_FONT_SP = 11f

/** …and with a large system font no smaller than text this high on the screen (dp). */
private const val MIN_FONT_DP = 10f

/**
 * Shows that what [scroll] scrolls goes on: its edges fade where there is more beyond them, and a slim
 * bar at the right says where in the whole the shown part is. Nothing while it all fits.
 */
internal fun Modifier.scrollHints(scroll: ScrollState, fade: Color, bar: Color): Modifier = drawWithContent {
    drawContent()
    val more = scroll.maxValue
    if (more <= 0 || more == Int.MAX_VALUE) return@drawWithContent
    val edge = FADE_HEIGHT.toPx()
    if (scroll.value > 0) {
        drawRect(Brush.verticalGradient(listOf(fade, Color.Transparent), startY = 0f, endY = edge), size = Size(size.width, edge))
    }
    if (scroll.value < more) {
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, fade), startY = size.height - edge, endY = size.height),
            topLeft = Offset(0f, size.height - edge),
            size = Size(size.width, edge),
        )
    }
    val width = BAR_WIDTH.toPx()
    val thumb = (size.height * size.height / (size.height + more)).coerceAtLeast(width * 6)
    val top = (size.height - thumb) * scroll.value / more
    drawRoundRect(
        bar,
        topLeft = Offset(size.width - width - BAR_INSET.toPx(), top),
        size = Size(width, thumb),
        cornerRadius = CornerRadius(width / 2),
    )
}

/** How high the faded edge of a list that scrolls on. */
private val FADE_HEIGHT = 24.dp

private val BAR_WIDTH = 3.dp
private val BAR_INSET = 3.dp

/** A screen less high than this (dp; a phone turned): the list's entries closer together. */
private const val COMPACT_SCREEN_HEIGHT = 480

/** An entry's height there, instead of 48 dp. */
private val COMPACT_ITEM_HEIGHT = 36.dp
