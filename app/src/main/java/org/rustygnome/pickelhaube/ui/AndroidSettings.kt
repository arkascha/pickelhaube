package org.rustygnome.pickelhaube.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource as androidString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import org.rustygnome.pickelhaube.contacts.ContactActions
import org.rustygnome.pickelhaube.data.PhoneContacts
import org.rustygnome.pickelhaube.resources.Res
import org.rustygnome.pickelhaube.resources.*
import org.rustygnome.pickelhaube.tile.PickelhaubeTile
import org.rustygnome.pickelhaube.tile.TileAddResult
import org.rustygnome.pickelhaube.tile.canRequestAddTile
import org.rustygnome.pickelhaube.tile.isTileAdded
import org.rustygnome.pickelhaube.tile.requestAddTile
import org.rustygnome.pickelhaube.ui.theme.TextRoles

// The settings of what the app offers elsewhere in Android: its quick settings tiles and its rows in the
// contacts app (see AndroidPlatform.integrations).

/**
 * The quick settings tiles: each one already there is shown as such; for the others, from Android 13
 * on, a button which lets Android ask whether to add it; before that (and if adding fails) how to add
 * them by hand.
 */
@Composable
fun TilesSetting() {
    val context = LocalContext.current
    // The outcome of the last request, shown under the buttons.
    var result by remember { mutableStateOf<Pair<PickelhaubeTile, TileAddResult>?>(null) }
    // The tiles in the quick settings; checked again on returning (one may have been removed meanwhile).
    var added by remember { mutableStateOf(PickelhaubeTile.entries.filter { isTileAdded(context, it) }.toSet()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        added = PickelhaubeTile.entries.filter { isTileAdded(context, it) }.toSet()
    }
    PickelhaubeTile.entries.filter { it in added }.forEach { tile ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                "  " + stringResource(Res.string.settings_tile_already_added, androidString(tile.label)),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    if (canRequestAddTile) {
        PickelhaubeTile.entries.filter { it !in added }.forEach { tile ->
            OutlinedButton(
                onClick = {
                    result = null
                    requestAddTile(context, tile) { outcome ->
                        result = tile to outcome
                        added = PickelhaubeTile.entries.filter { isTileAdded(context, it) }.toSet()
                    }
                },
            ) {
                Icon(painterResource(tile.icon), contentDescription = null, modifier = Modifier.size(18.dp))
                Text("  " + stringResource(Res.string.settings_tile_add, androidString(tile.label)))
            }
        }
    }
    // An "already there" is shown by the list above.
    result?.takeIf { it.first !in added }?.let { (tile, outcome) ->
        val name = androidString(tile.label)
        Text(
            when (outcome) {
                TileAddResult.ADDED -> stringResource(Res.string.settings_tile_added, name)
                TileAddResult.ALREADY_ADDED -> stringResource(Res.string.settings_tile_already_added, name)
                TileAddResult.NOT_ADDED -> stringResource(Res.string.settings_tile_not_added, name)
                TileAddResult.FAILED -> stringResource(Res.string.settings_tile_failed, name)
            },
            style = TextRoles.finding,
            color = if (outcome == TileAddResult.FAILED) MaterialTheme.colorScheme.error else Color.Unspecified,
        )
    }
    if (added.size < PickelhaubeTile.entries.size && (!canRequestAddTile || result?.second == TileAddResult.FAILED)) {
        Text(
            stringResource(Res.string.settings_tiles_by_hand),
            style = TextRoles.hint,
        )
    }
}

/**
 * Switch for "Call via FRITZ!Box" rows in the phone's contacts app ([ContactActions]). Turning it on
 * asks Android for reading and changing the contacts; it is on while Pickelhaube's account exists.
 */
@Composable
fun ContactActionsSetting() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(ContactActions.isEnabled(context)) }
    var allowed by remember { mutableStateOf(ContactActions.hasPermission(context)) }
    var denied by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    fun switch(on: Boolean) {
        busy = true
        scope.launch {
            withContext(Dispatchers.IO) { if (on) ContactActions.enable(context) else ContactActions.disable(context) }
            enabled = ContactActions.isEnabled(context)
            busy = false
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        allowed = ContactActions.hasPermission(context)
        denied = !allowed
        if (allowed) switch(true)
    }
    // Re-check when coming back from Android's settings (the account may have been removed there).
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        allowed = ContactActions.hasPermission(context)
        enabled = ContactActions.isEnabled(context)
        if (allowed) denied = false
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        OptionTitle(
            stringResource(Res.string.settings_contact_actions),
            listOf(stringResource(Res.string.settings_contact_actions_hint)),
            Modifier.weight(1f),
        )
        Switch(
            modifier = Modifier.labelled(stringResource(Res.string.settings_contact_actions)),
            checked = enabled && allowed,
            enabled = !busy,
            onCheckedChange = { on ->
                when {
                    !on -> switch(false)
                    allowed -> switch(true)
                    else -> launcher.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS))
                }
            },
        )
    }
    if (denied || (enabled && !allowed)) {
        Text(
            stringResource(Res.string.settings_contact_actions_denied),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
        OutlinedButton(onClick = { context.startActivity(PhoneContacts.appSettingsIntent(context)) }) {
            Text(stringResource(Res.string.app_settings))
        }
    }
}

