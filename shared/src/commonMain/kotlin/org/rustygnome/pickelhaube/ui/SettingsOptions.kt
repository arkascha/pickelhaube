package org.rustygnome.pickelhaube.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.Color
import org.rustygnome.pickelhaube.ui.theme.TextRoles
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import org.rustygnome.pickelhaube.resources.Res
import org.rustygnome.pickelhaube.resources.*
import org.rustygnome.pickelhaube.data.BoxProfile
import org.rustygnome.pickelhaube.platform.LocalAppPlatform
import org.rustygnome.pickelhaube.platform.Permission

/**
 * Switch for following the calls on the box' call monitor and, while on, whether each box has its
 * monitor on – asked when the settings open (the boxes reachable from here), and again on request,
 * e.g. right after switching it on at the box.
 */
@Composable
internal fun CallStatusSetting(
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
    profiles: List<BoxProfile>,
    checking: Boolean,
    canCheck: Boolean,
    onCheck: () -> Unit,
) {
    LaunchedEffect(Unit) { if (enabled) onCheck() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OptionTitle(
            stringResource(Res.string.settings_call_status_switch),
            listOf(stringResource(Res.string.settings_call_status_hint), stringResource(Res.string.settings_call_status_privacy)),
            Modifier.weight(1f),
        )
        Switch(checked = enabled, onCheckedChange = onChange, modifier = Modifier.labelled(stringResource(Res.string.settings_call_status_switch)))
    }
    if (!enabled) return
    profiles.forEach { profile ->
        Text(
            when (profile.callMonitor) {
                true -> stringResource(Res.string.settings_call_monitor_on, profile.name)
                false -> stringResource(Res.string.settings_call_monitor_off, profile.name)
                null -> stringResource(Res.string.settings_call_monitor_unknown, profile.name)
            },
            style = TextRoles.finding,
            color = if (profile.callMonitor == false) MaterialTheme.colorScheme.error else Color.Unspecified,
        )
    }
    if (canCheck) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onCheck, enabled = !checking) {
                Text(stringResource(Res.string.settings_call_monitor_check))
            }
            if (checking) {
                Spacer(Modifier.width(12.dp))
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        }
    }
}

/** Switch for an optional source (phone books, call list, speed dials); [hint] behind a question mark. */
@Composable
internal fun BoxFeatureSetting(title: String, hint: String, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        OptionTitle(title, listOf(hint), Modifier.weight(1f))
        Switch(checked = enabled, onCheckedChange = onChange, modifier = Modifier.labelled(title))
    }
}

/**
 * Switch for the optional "this phone's contacts" feature. Turning it on asks Android for the
 * contacts permission; the feature is only enabled once that is granted.
 */
@Composable
internal fun DeviceContactsSetting(enabled: Boolean, onChange: (Boolean) -> Unit) {
    val platform = LocalAppPlatform.current
    var allowed by remember { mutableStateOf(platform.hasPermission(Permission.CONTACTS)) }
    var denied by remember { mutableStateOf(false) }
    val ask = platform.rememberPermissionRequest(Permission.CONTACTS) { granted ->
        allowed = granted
        denied = !granted
        if (granted) onChange(true)
    }
    // Re-check when coming back from the system's app settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        allowed = platform.hasPermission(Permission.CONTACTS)
        if (allowed) denied = false
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        OptionTitle(
            stringResource(Res.string.settings_device_contacts),
            listOf(stringResource(Res.string.settings_device_contacts_hint)),
            Modifier.weight(1f),
        )
        Switch(
            modifier = Modifier.labelled(stringResource(Res.string.settings_device_contacts)),
            checked = enabled && allowed,
            onCheckedChange = { on ->
                when {
                    !on -> onChange(false)
                    allowed -> onChange(true)
                    else -> ask()
                }
            },
        )
    }
    if (denied || (enabled && !allowed)) {
        Text(
            stringResource(Res.string.settings_device_contacts_denied),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
        OutlinedButton(onClick = platform::openAppSettings) {
            Text(stringResource(Res.string.app_settings))
        }
    }
}

/**
 * Switch for the optional "this phone's calls" feature. Turning it on asks Android for the call log
 * permission and then tries to read the call log; only if that works the feature is enabled,
 * otherwise it stays off and [problem] says why.
 */
@Composable
internal fun CallLogSetting(
    enabled: Boolean,
    problem: UiText?,
    onEnable: (granted: Boolean) -> Unit,
    onDisable: () -> Unit,
) {
    val platform = LocalAppPlatform.current
    val ask = platform.rememberPermissionRequest(Permission.CALL_LOG, onEnable)

    Row(verticalAlignment = Alignment.CenterVertically) {
        OptionTitle(
            stringResource(Res.string.settings_call_log),
            listOf(stringResource(Res.string.settings_call_log_hint), stringResource(Res.string.settings_call_log_play)),
            Modifier.weight(1f),
        )
        Switch(
            modifier = Modifier.labelled(stringResource(Res.string.settings_call_log)),
            checked = enabled,
            onCheckedChange = { on ->
                when {
                    !on -> onDisable()
                    platform.hasPermission(Permission.CALL_LOG) -> onEnable(true)
                    else -> ask()
                }
            },
        )
    }
    if (problem != null) {
        Text(problem.asString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        OutlinedButton(onClick = platform::openAppSettings) {
            Text(stringResource(Res.string.app_settings))
        }
    }
}
