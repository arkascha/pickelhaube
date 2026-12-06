package org.rustygnome.pickelhaube.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.material3.DropdownMenu
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/*
 * The app's menus and choice lists – which phone rings, which phone book is shown, what to do with a
 * number, the suggestions: on the app's own surface, rounded and edged like its cards (not the plain
 * grey of a bare menu), each entry on a rounded pill, the current choice marked.
 */

/** A choice list's shape. */
internal val ChoiceMenuShape = RoundedCornerShape(16.dp)

/** A choice list's shadow. */
internal val CHOICE_MENU_SHADOW = 6.dp

/** A choice list's background. */
@Composable
internal fun choiceMenuColor(): Color = MaterialTheme.colorScheme.surfaceContainerLow

/** A choice list's edge. */
@Composable
internal fun choiceMenuBorder(): BorderStroke = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)

/** Where a choice list scrolls: faded edges in its own colour, and a slim bar (see [scrollHints]). */
@Composable
internal fun Modifier.choiceMenuScrollHints(scroll: ScrollState): Modifier =
    scrollHints(scroll, fade = choiceMenuColor(), bar = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))

/** A menu in the app's style (see above), with hints where it scrolls. */
@Composable
internal fun AppDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        scrollState = scroll,
        shape = ChoiceMenuShape,
        containerColor = choiceMenuColor(),
        shadowElevation = CHOICE_MENU_SHADOW,
        border = choiceMenuBorder(),
        modifier = Modifier.choiceMenuScrollHints(scroll),
        content = content,
    )
}

/**
 * A menu's first line, saying what it is about: [title] (a name, or the number) and below it [subtitle]
 * (the number, when the title is a name). Not an entry – nothing happens on a tap; a heading for screen readers.
 */
@Composable
internal fun MenuHeader(title: String, subtitle: String?) {
    Column(
        Modifier
            .padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 8.dp)
            .semantics(mergeDescendants = true) { heading() },
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        subtitle?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    HorizontalDivider(Modifier.padding(bottom = 4.dp))
}

/** An entry's pill inside the menu's edge – tinted while [highlighted] (the current choice). */
@Composable
internal fun Modifier.menuEntry(highlighted: Boolean = false): Modifier = this
    .padding(horizontal = 6.dp)
    .clip(RoundedCornerShape(12.dp))
    .then(if (highlighted) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)

/** One entry of an [AppDropdownMenu]: [text], with an optional [leadingIcon]. */
@Composable
internal fun MenuEntry(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    DropdownMenuItem(text = text, onClick = onClick, leadingIcon = leadingIcon, modifier = Modifier.menuEntry())
}

/**
 * One entry of a choice list: [icon] and [text]; the current one ([chosen]) with a check instead, in
 * bold, on a tinted pill – and said to be selected. On a low screen (a phone turned) the entries stand
 * closer together, so more of them fit.
 */
@Composable
internal fun ChoiceMenuItem(text: String, chosen: Boolean, icon: ImageVector, onClick: () -> Unit) {
    val compact = LocalConfiguration.current.screenHeightDp < COMPACT_SCREEN_HEIGHT
    DropdownMenuItem(
        text = {
            Text(
                text,
                fontWeight = if (chosen) FontWeight.SemiBold else null,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = {
            Icon(if (chosen) Icons.Default.Check else icon, contentDescription = null, modifier = Modifier.size(20.dp))
        },
        colors = MenuDefaults.itemColors(
            textColor = if (chosen) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
            leadingIconColor = if (chosen) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        modifier = Modifier
            .then(if (compact) Modifier.height(COMPACT_ITEM_HEIGHT) else Modifier)
            .menuEntry(highlighted = chosen)
            .semantics { selected = chosen },
        onClick = onClick,
    )
}

/** A screen less high than this (dp; a phone turned): the list's entries closer together. */
private const val COMPACT_SCREEN_HEIGHT = 480

/** An entry's height there, instead of 48 dp. */
private val COMPACT_ITEM_HEIGHT = 36.dp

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
