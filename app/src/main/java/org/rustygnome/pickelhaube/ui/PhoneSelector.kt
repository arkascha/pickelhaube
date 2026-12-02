package org.rustygnome.pickelhaube.ui

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.Call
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
            ExposedDropdownMenu(
                expanded = expanded && canOpen,
                onDismissRequest = { expanded = false },
                scrollState = scroll,
                shape = ChoiceMenuShape,
                containerColor = choiceMenuColor(),
                shadowElevation = CHOICE_MENU_SHADOW,
                border = choiceMenuBorder(),
                modifier = Modifier.choiceMenuScrollHints(scroll),
            ) {
                phones.forEach { phone ->
                    ChoiceMenuItem(
                        FritzDialer.displayName(phone),
                        chosen = phone == selected,
                        icon = Icons.Default.Call,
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


