package org.rustygnome.pickelhaube.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.rustygnome.pickelhaube.platform.LocalAppPlatform
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import org.jetbrains.compose.resources.stringResource
import org.rustygnome.pickelhaube.resources.Res
import org.rustygnome.pickelhaube.resources.*

/**
 * The failed request to the box, folded away under "Technical details": unfolded as plain text,
 * selectable and with a button to copy it – for a message to whoever looks into the problem.
 */
@Composable
private fun TechnicalDetailsSection(details: TechnicalDetails) {
    var open by rememberSaveable { mutableStateOf(false) }
    val platform = LocalAppPlatform.current
    val label = stringResource(Res.string.error_technical_details)
    val text = remember(details) { details.asText() }
    TextButton(onClick = { open = !open }, contentPadding = PaddingValues(0.dp), modifier = Modifier.padding(top = 8.dp)) {
        Text(label)
        Icon(if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null)
    }
    if (open) {
        SelectionContainer {
            Text(text, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
        }
        TextButton(
            onClick = {
                platform.copyToClipboard(label, text)
            },
            contentPadding = PaddingValues(0.dp),
        ) { Text(stringResource(Res.string.copy)) }
    }
}

/**
 * Modal error: a failed connection blocks all use of the app, so it is shown on top of
 * whatever screen is open, with the obvious next steps as buttons.
 */
@Composable
fun ErrorDialog(
    error: BoxError,
    canRetry: Boolean,
    /** Offer "Open settings" (only when the error is settings related and the settings are not open). */
    offerSettings: Boolean,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
    /** What the button that closes the dialog says – e.g. where it leads instead of just closing. */
    dismissLabel: String = stringResource(Res.string.close),
) {
    val settingsButton = offerSettings && error.settingsRelated
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { DialogMascot(MascotPose.PUZZLED) },
        title = { DialogTitle(error.title.asString()) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(error.detail.asString())
                // A connection that fails: the guide's answer lists the other causes and what helps.
                if (error.settingsRelated) WebHelpLink(stringResource(Res.string.web_help_connection), WebPages.FAQ_NO_CONNECTION)
                error.technical?.let { TechnicalDetailsSection(it) }
            }
        },
        confirmButton = {
            if (settingsButton && canRetry) {
                // Three buttons do not fit side by side (in German, "Wiederholen" got squeezed into
                // two lines): stacked, the main action first, as Material does for long buttons.
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = onRetry) { Text(stringResource(Res.string.retry)) }
                    TextButton(onClick = onOpenSettings) { Text(stringResource(Res.string.open_settings)) }
                    TextButton(onClick = onDismiss) { Text(dismissLabel) }
                }
            } else {
                when {
                    canRetry -> TextButton(onClick = onRetry) { Text(stringResource(Res.string.retry)) }
                    settingsButton -> TextButton(onClick = onOpenSettings) { Text(stringResource(Res.string.open_settings)) }
                    else -> TextButton(onClick = onDismiss) { Text(dismissLabel) }
                }
            }
        },
        dismissButton = if ((settingsButton && canRetry) || (!canRetry && !settingsButton)) null else {
            { TextButton(onClick = onDismiss) { Text(dismissLabel) } }
        },
    )
}
