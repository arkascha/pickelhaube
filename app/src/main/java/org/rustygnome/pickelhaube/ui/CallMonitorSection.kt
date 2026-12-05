package org.rustygnome.pickelhaube.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.rustygnome.pickelhaube.R
import org.rustygnome.pickelhaube.data.BoxProfile
import org.rustygnome.pickelhaube.tr064.CallMonitor
import org.rustygnome.pickelhaube.ui.theme.TextRoles

/**
 * Switching the call monitor of box [profileId] ([boxName]) [on] or off by its code, sent through the
 * dial help, and how far that got.
 */
data class MonitorSwitch(val profileId: String, val boxName: String, val on: Boolean, val phase: Phase) {
    enum class Phase {
        /** The code is sent; waiting for the box' port to open or close. */
        WORKING,

        /** Switched on: said once. (Switched off needs no word: the line above says it.) */
        DONE,

        /** The port stayed as it was: what to do by hand. */
        FAILED,
    }
}

/**
 * "Live call status": the app's own switch – whether the dialer shows how a call goes –, and below it,
 * as things outside the app, a card for each box: whether it reports its calls (its call monitor), with
 * a button that changes that on the box itself, asked first either way. The cards stay with the app's
 * switch off: the boxes keep reporting regardless. Asked when the settings open (the boxes reachable
 * from here), and again on request.
 */
@Composable
internal fun CallStatusSetting(
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
    profiles: List<BoxProfile>,
    activeProfileId: String?,
    /** The boxes that can be asked now (see [boxesToAsk]). */
    reachable: Set<String>,
    checking: Boolean,
    onCheck: () -> Unit,
    /** The box whose monitor can be switched from here (see [monitorSwitchBox]); null: none. */
    switchable: String?,
    switching: MonitorSwitch?,
    /** A call is being set up: another code through the dial help would get in its way. */
    callUnderway: Boolean,
    busy: Boolean,
    onSwitch: (Boolean) -> Unit,
    onSwitchSeen: () -> Unit,
) {
    LaunchedEffect(Unit) { onCheck() }
    val title = stringResource(R.string.settings_call_status_switch)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            OptionTitle(
                title,
                listOf(stringResource(R.string.settings_call_status_hint), stringResource(R.string.settings_call_status_privacy)),
            )
            Text(stringResource(R.string.settings_call_status_subtitle), style = TextRoles.hint)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = enabled, onCheckedChange = onChange, modifier = Modifier.labelled(title))
    }
    if (profiles.isEmpty()) return
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.call_monitor_boxes),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                if (checking) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    IconButton(onClick = onCheck, enabled = reachable.isNotEmpty()) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.settings_call_monitor_check))
                    }
                }
            }
        }
        Text(stringResource(R.string.call_monitor_boxes_hint), style = TextRoles.hint)
    }
    // Asked before anything is changed on a box: which one, and to what.
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    var askingOn by rememberSaveable { mutableStateOf(true) }
    profiles.forEach { profile ->
        val here = profile.id in reachable
        val active = profile.id == activeProfileId
        val working = switching?.profileId == profile.id && switching.phase == MonitorSwitch.Phase.WORKING
        // Why there is no button, for a box that cannot be changed now.
        val reason = when {
            working -> null
            !here -> R.string.call_monitor_connect
            profile.callMonitor == null -> null
            profile.id == switchable -> R.string.call_monitor_after_call.takeIf { callUnderway }
            active -> R.string.call_monitor_no_phones
            else -> R.string.call_monitor_not_in_use
        }
        BoxCard(
            profile = profile,
            inUse = active && here,
            reachable = here,
            used = enabled,
            reason = reason?.let { stringResource(it) },
            working = working,
            canChange = profile.id == switchable && !callUnderway,
            enabled = !busy && switching?.phase != MonitorSwitch.Phase.WORKING,
            onChange = { on -> asking = profile.id; askingOn = on },
        )
    }
    profiles.firstOrNull { it.id == asking && it.id == switchable }?.let { profile ->
        ConfirmMonitorDialog(profile.name, askingOn, onConfirm = { asking = null; onSwitch(askingOn) }, onDismiss = { asking = null })
    }
    if (switching != null && switching.phase != MonitorSwitch.Phase.WORKING) MonitorOutcomeDialog(switching, onSwitchSeen)
}

/**
 * One box: a router with a mark – told apart by shape, not colour alone –, its name, in words whether
 * it reports its calls, and the button that changes that on it, or why there is none.
 */
@Composable
private fun BoxCard(
    profile: BoxProfile,
    inUse: Boolean,
    reachable: Boolean,
    /** The app's own switch is on. */
    used: Boolean,
    reason: String?,
    working: Boolean,
    canChange: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val monitor = profile.callMonitor
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    OutlinedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = if (canChange || working) 2.dp else 10.dp)) {
            Box(Modifier.size(32.dp)) {
                Icon(RouterIcon, contentDescription = null, tint = grey, modifier = Modifier.size(26.dp).align(Alignment.TopStart))
                Icon(
                    when (monitor) {
                        true -> Icons.Default.CheckCircle
                        false -> MonitorOffIcon
                        null -> HelpOutlineIcon
                    },
                    // The words beside it say the same.
                    contentDescription = null,
                    tint = when {
                        !reachable || !used || monitor == null -> grey
                        monitor -> CallGreen
                        else -> MaterialTheme.colorScheme.error
                    },
                    modifier = Modifier
                        .size(18.dp)
                        .align(Alignment.BottomEnd)
                        .background(MaterialTheme.colorScheme.surface, CircleShape),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                // The name, and at the end of its line where the box stands; what it reports below.
                Row {
                    Text(
                        profile.name,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f).alignByBaseline(),
                    )
                    val standing = when {
                        inUse -> R.string.call_monitor_in_use
                        !reachable -> R.string.call_monitor_state_away
                        else -> null
                    }
                    standing?.let {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(it),
                            style = MaterialTheme.typography.labelMedium,
                            color = grey,
                            modifier = Modifier.alignByBaseline(),
                        )
                    }
                }
                Text(
                    stringResource(
                        when {
                            !reachable && monitor == true -> R.string.call_monitor_state_away_on
                            !reachable && monitor == false -> R.string.call_monitor_state_away_off
                            monitor == null -> R.string.call_monitor_state_unknown
                            monitor && used -> R.string.call_monitor_state_on
                            monitor -> R.string.call_monitor_state_on_unused
                            else -> R.string.call_monitor_state_off
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = grey,
                )
                reason?.let { Text(it, style = TextRoles.hint) }
            }
        }
        val footer = Modifier.align(Alignment.End).padding(end = 4.dp)
        if (working) {
            Row(footer.padding(end = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.call_monitor_working), style = TextRoles.hint, modifier = Modifier.weight(1f, fill = false))
            }
        } else if (canChange && monitor != null) {
            TextButton(onClick = { onChange(!monitor) }, enabled = enabled, modifier = footer) {
                Text(stringResource(if (monitor) R.string.call_monitor_stop else R.string.call_monitor_start))
            }
        }
    }
}

/**
 * Asked before a box is changed: on, as it lets every device in the home network follow the calls;
 * off, as other apps and devices there may rely on it.
 */
@Composable
private fun ConfirmMonitorDialog(boxName: String, on: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val code = if (on) CallMonitor.SWITCH_ON_CODE else CallMonitor.SWITCH_OFF_CODE
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { DialogMascot(MascotPose.CLIPBOARD) },
        title = { DialogTitle(stringResource(if (on) R.string.call_monitor_confirm_title else R.string.call_monitor_confirm_off_title)) },
        text = {
            Text(stringResource(if (on) R.string.call_monitor_confirm_text else R.string.call_monitor_confirm_off_text, boxName, code))
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(if (on) R.string.call_monitor_switch_on else R.string.call_monitor_switch_off))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** How switching went: said once when it came on, and when the box did not follow. */
@Composable
private fun MonitorOutcomeDialog(switching: MonitorSwitch, onSwitchSeen: () -> Unit) {
    val done = switching.phase == MonitorSwitch.Phase.DONE
    AlertDialog(
        onDismissRequest = onSwitchSeen,
        icon = { DialogMascot(if (done) MascotPose.CHEERING else MascotPose.PUZZLED) },
        title = {
            DialogTitle(
                stringResource(
                    when {
                        done -> R.string.call_monitor_done_title
                        switching.on -> R.string.call_monitor_still_off_title
                        else -> R.string.call_monitor_still_on_title
                    },
                ),
            )
        },
        text = {
            Text(
                when {
                    done -> stringResource(R.string.call_monitor_done_text)
                    switching.on -> stringResource(R.string.call_monitor_failed_on, switching.boxName)
                    else -> stringResource(R.string.call_monitor_failed_off, switching.boxName)
                },
            )
        },
        confirmButton = { TextButton(onClick = onSwitchSeen) { Text(stringResource(R.string.close)) } },
    )
}

/** An empty circle struck through: a call monitor that is off. */
private val MonitorOffIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "MonitorOff",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        // Material "block" glyph (Apache 2.0).
        pathData = addPathNodes(
            "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2z" +
                "M4,12c0,-4.42 3.58,-8 8,-8 1.85,0 3.55,0.63 4.9,1.69L5.69,16.9C4.63,15.55 4,13.85 4,12z" +
                "M12,20c-1.85,0 -3.55,-0.63 -4.9,-1.69L18.31,7.1C19.37,8.45 20,10.15 20,12c0,4.42 -3.58,8 -8,8z",
        ),
        fill = SolidColor(Color.Black),
    ).build()
}
