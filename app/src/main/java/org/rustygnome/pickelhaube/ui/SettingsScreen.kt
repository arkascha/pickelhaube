package org.rustygnome.pickelhaube.ui

import androidx.compose.runtime.remember
import android.net.Uri
import androidx.compose.runtime.LaunchedEffect
import org.rustygnome.pickelhaube.data.BackupRecord
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.res.pluralStringResource
import org.rustygnome.pickelhaube.tile.isTileAdded
import org.rustygnome.pickelhaube.tile.PickelhaubeTile
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import android.content.ClipboardManager
import android.content.ClipData
import org.rustygnome.pickelhaube.BuildConfig
import org.rustygnome.pickelhaube.ui.theme.TextRoles
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ListItem
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.sp
import org.rustygnome.pickelhaube.R
import org.rustygnome.pickelhaube.data.WhatsNew
import org.rustygnome.pickelhaube.data.AppLanguage
import org.rustygnome.pickelhaube.data.BoxProfile
import org.rustygnome.pickelhaube.data.SettingsFileInfo
import org.rustygnome.pickelhaube.data.DeviceCallLog

/**
 * Settings overview: the configured FritzBoxes (the one in use marked, each with whether it is in
 * this network; tap to edit), "Add FritzBox"; the dialling options – live call status as an entry with
 * its state, speed dials and key tones as switches –; and the other parts as entries showing their state,
 * each opening a page of its own ([section]). The
 * box in use follows the network; only when none of them is found here can one be chosen by hand
 * (tap its circle). The flag in the top bar opens the language screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    /** The part of the settings shown on a page of its own; null: the settings page itself. */
    section: SettingsSection?,
    onOpenSection: (SettingsSection) -> Unit,
    onCloseSection: () -> Unit,
    /** The settings page's scroll position, kept while a page opened from it is shown. */
    scroll: ScrollState,
    profiles: List<BoxProfile>,
    activeProfileId: String?,
    /** Shown on the box in use: it was not found in this network, or the last request failed. */
    activeIssue: ActiveBoxIssue?,
    /** The boxes (ids) that answered the last detection; null before the first one. */
    boxesSeen: Set<String>?,
    /** Whether a box can be asked about its call monitor now (see [boxesToAsk]). */
    callMonitorBoxes: Set<String>,
    /** Not even the box in use is reachable: then none counts as in use, all can be chosen. */
    noBoxReachable: Boolean,
    /** A request to the box is running – e.g. trying the one just chosen by hand. */
    busy: Boolean,
    networkNotice: UiText?,
    onEditProfile: (String) -> Unit,
    onActivateProfile: (String) -> Unit,
    onAddProfile: () -> Unit,
    /** Starts the welcome tour again: a guided way to add another box. */
    onStartWelcomeTour: () -> Unit,
    /** Shows the "What's new" note of this version again. */
    onShowWhatsNew: () -> Unit,
    onBack: () -> Unit,
    onOpenLanguage: () -> Unit,
    deviceContactsEnabled: Boolean,
    onDeviceContactsChange: (Boolean) -> Unit,
    callLogEnabled: Boolean,
    callLogProblem: UiText?,
    /** Android's answer to the call log permission: try reading it, enable the feature if that works. */
    onEnableCallLog: (granted: Boolean) -> Unit,
    onDisableCallLog: () -> Unit,
    phoneSpeedDialsEnabled: Boolean,
    onPhoneSpeedDialsChange: (Boolean) -> Unit,
    keyTonesEnabled: Boolean,
    onKeyTonesChange: (Boolean) -> Unit,
    callStatusEnabled: Boolean,
    onCallStatusChange: (Boolean) -> Unit,
    checkingCallMonitors: Boolean,
    /** Asks the boxes reachable now whether their call monitor is on. */
    onCheckCallMonitors: () -> Unit,
    monitorSwitchBox: String?,
    monitorSwitch: MonitorSwitch?,
    callUnderway: Boolean,
    onSwitchCallMonitor: (Boolean) -> Unit,
    onMonitorSwitchSeen: () -> Unit,
    transferBusy: Boolean,
    pendingImport: SettingsFileInfo?,
    importError: UiText?,
    onExportSettings: (Uri, CharArray?) -> Unit,
    onOpenSettingsFile: (Uri) -> Unit,
    onImportSettings: (CharArray?) -> Unit,
    onCancelImport: () -> Unit,
    backups: List<BackupRecord>,
    backupsMissing: Set<String>,
    backupsChanged: Boolean,
    onRestoreBackup: (String) -> Unit,
    onForgetBackup: (String) -> Unit,
    /** Reads the backups anew: whether their files are there, whether the settings changed since. */
    onRefreshBackups: () -> Unit,
) {
    // On opening, and whenever a setting shown here changes.
    LaunchedEffect(profiles, deviceContactsEnabled, callLogEnabled, phoneSpeedDialsEnabled, keyTonesEnabled, callStatusEnabled, section) {
        onRefreshBackups()
    }
    if (section != null) {
        SectionPage(section, onCloseSection) {
            when (section) {
                SettingsSection.CALL_STATUS -> CallStatusSetting(
                    enabled = callStatusEnabled,
                    onChange = onCallStatusChange,
                    profiles = profiles,
                    activeProfileId = activeProfileId,
                    reachable = callMonitorBoxes,
                    checking = checkingCallMonitors,
                    onCheck = onCheckCallMonitors,
                    switchable = monitorSwitchBox,
                    switching = monitorSwitch,
                    callUnderway = callUnderway,
                    busy = busy,
                    onSwitch = onSwitchCallMonitor,
                    onSwitchSeen = onMonitorSwitchSeen,
                )
                SettingsSection.CONTACTS -> {
                    SectionHeading(stringResource(R.string.phone_books))
                    DeviceContactsSetting(enabled = deviceContactsEnabled, onChange = onDeviceContactsChange)
                    ContactActionsSetting()
                    // Only the phone's calls, which the Google Play build leaves out.
                    if (DeviceCallLog.available) {
                        SectionHeading(stringResource(R.string.settings_recents))
                        CallLogSetting(
                            enabled = callLogEnabled,
                            problem = callLogProblem,
                            onEnable = onEnableCallLog,
                            onDisable = onDisableCallLog,
                        )
                    }
                }
                SettingsSection.SHORTCUTS -> {
                    SectionHeading(stringResource(R.string.settings_tiles))
                    TilesSetting()
                    SectionHeading(stringResource(R.string.settings_shortcuts_more))
                    Text(stringResource(R.string.settings_shortcuts_widget), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.settings_shortcuts_icon), style = MaterialTheme.typography.bodyMedium)
                }
                SettingsSection.TRANSFER -> SettingsTransferSetting(
                    busy = transferBusy,
                    pendingImport = pendingImport,
                    importError = importError,
                    onExport = onExportSettings,
                    onOpenImport = onOpenSettingsFile,
                    onImport = onImportSettings,
                    onCancelImport = onCancelImport,
                    backups = backups,
                    missing = backupsMissing,
                    changed = backupsChanged,
                    onRestore = onRestoreBackup,
                    onForget = onForgetBackup,
                )
                SettingsSection.ABOUT -> AboutSection(onStartWelcomeTour, onShowWhatsNew)
            }
        }
        return
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    // The national flag of the language chosen, as an emoji (a globe for "Auto"), and what it is.
                    val context = LocalContext.current
                    val flag = if (AppLanguage.current(context) == null) AppLanguage.AUTO_SYMBOL
                    else AppLanguage.flag(LocalConfiguration.current.locales[0])
                    TextButton(onClick = onOpenLanguage) {
                        Text(flag, fontSize = 20.sp)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_language), maxLines = 1)
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(scroll),
        ) {
            Text(
                stringResource(R.string.settings_connections),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
            )
            Text(
                stringResource(R.string.settings_connections_hint),
                style = TextRoles.hint,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            networkNotice?.let {
                Text(
                    it.asString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            // Chosen automatically; by hand only when none of the boxes is in this network.
            val canChoose = boxesSeen?.isEmpty() == true
            profiles.forEach { profile ->
                ProfileRow(
                    profile = profile,
                    active = profile.id == activeProfileId && !noBoxReachable,
                    // Chosen by hand while none is reachable: being tried right now.
                    trying = busy && noBoxReachable && profile.id == activeProfileId,
                    seen = boxesSeen?.contains(profile.id),
                    canChoose = canChoose,
                    busy = busy,
                    issue = activeIssue,
                    onEdit = { onEditProfile(profile.id) },
                    onActivate = { onActivateProfile(profile.id) },
                )
            }
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_add_box)) },
                // The "+" under the boxes' check marks, an empty place where they have the router icon:
                // the text starts where the boxes' names do.
                leadingContent = {
                    Row {
                        MarkSlot { Icon(Icons.Default.Add, contentDescription = null) }
                        Spacer(Modifier.width(24.dp))
                    }
                },
                modifier = Modifier.clickable(onClick = onAddProfile),
            )

            HorizontalDivider()
            GroupHeading(stringResource(R.string.settings_group_dialling))
            val active = profiles.firstOrNull { it.id == activeProfileId }
            SectionEntry(
                stringResource(R.string.settings_call_status),
                when {
                    !callStatusEnabled -> stringResource(R.string.settings_call_status_off)
                    active?.callMonitor == true -> stringResource(R.string.settings_call_status_reporting, active.name)
                    active?.callMonitor == false -> stringResource(R.string.settings_call_status_not_reporting, active.name)
                    else -> stringResource(R.string.settings_call_status_on)
                },
                alert = callStatusEnabled && active?.callMonitor == false,
            ) { onOpenSection(SettingsSection.CALL_STATUS) }
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BoxFeatureSetting(
                    title = stringResource(R.string.settings_phone_speed_dials),
                    hint = stringResource(R.string.settings_phone_speed_dials_hint),
                    enabled = phoneSpeedDialsEnabled,
                    onChange = onPhoneSpeedDialsChange,
                )
                BoxFeatureSetting(
                    title = stringResource(R.string.settings_key_tones),
                    hint = stringResource(R.string.settings_key_tones_hint),
                    enabled = keyTonesEnabled,
                    onChange = onKeyTonesChange,
                )
            }

            HorizontalDivider()
            GroupHeading(stringResource(R.string.settings_group_more))
            val calls = callLogEnabled && DeviceCallLog.available
            SectionEntry(
                stringResource(if (DeviceCallLog.available) R.string.settings_section_contacts else R.string.settings_section_contacts_play),
                when {
                    callLogProblem != null -> callLogProblem.asString()
                    deviceContactsEnabled && calls -> stringResource(R.string.settings_contacts_uses_both)
                    deviceContactsEnabled -> stringResource(R.string.settings_contacts_uses_contacts)
                    calls -> stringResource(R.string.settings_contacts_uses_calls)
                    else -> stringResource(R.string.settings_contacts_box_only)
                },
                alert = callLogProblem != null,
            ) { onOpenSection(SettingsSection.CONTACTS) }
            val context = LocalContext.current
            val tiles = remember(section) { PickelhaubeTile.entries.count { isTileAdded(context, it) } }
            SectionEntry(
                stringResource(R.string.settings_section_shortcuts),
                pluralStringResource(R.plurals.settings_shortcuts_tiles, PickelhaubeTile.entries.size, tiles, PickelhaubeTile.entries.size),
            ) { onOpenSection(SettingsSection.SHORTCUTS) }
            val latest = backups.firstOrNull()
            SectionEntry(
                stringResource(R.string.settings_transfer),
                when {
                    latest == null -> stringResource(R.string.settings_backup_none)
                    backupsChanged -> stringResource(R.string.settings_backup_changed, backupDate(latest.time))
                    else -> stringResource(R.string.settings_backup_last, backupDate(latest.time))
                },
                alert = backupsChanged,
            ) { onOpenSection(SettingsSection.TRANSFER) }
            SectionEntry(
                stringResource(R.string.settings_section_about),
                stringResource(R.string.settings_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
            ) { onOpenSection(SettingsSection.ABOUT) }
        }
    }
}

/** A part of the settings on a page of its own: its title, "back", and [content] in a scrolling column. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SectionPage(section: SettingsSection, onBack: () -> Unit, content: @Composable () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(section.title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { content() }
    }
}

private val SettingsSection.title: Int
    get() = when (this) {
        SettingsSection.CALL_STATUS -> R.string.settings_call_status
        SettingsSection.CONTACTS -> if (DeviceCallLog.available) R.string.settings_section_contacts else R.string.settings_section_contacts_play
        SettingsSection.SHORTCUTS -> R.string.settings_section_shortcuts
        SettingsSection.TRANSFER -> R.string.settings_transfer
        SettingsSection.ABOUT -> R.string.settings_section_about
    }

/** A group of entries on the settings page. */
@Composable
private fun GroupHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
    )
}

/** A heading within a part's own page. */
@Composable
private fun SectionHeading(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp).semantics { heading() })
}

/**
 * One part of the settings on a page of its own: its title and, below, its state as it is now – red
 * when something is in the way ([alert]) – and a tap opens it.
 */
@Composable
private fun SectionEntry(title: String, summary: String?, alert: Boolean = false, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = summary?.let {
            {
                Text(
                    it,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = if (alert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

/** Help and about: the welcome tour again, what this version is, and where the guide and the source are. */
@Composable
private fun AboutSection(onStartWelcomeTour: () -> Unit, onShowWhatsNew: () -> Unit) {
    Text(stringResource(R.string.settings_welcome_tour), style = MaterialTheme.typography.bodyLarge)
    Text(stringResource(R.string.settings_welcome_tour_hint), style = TextRoles.hint)
    OutlinedButton(onClick = onStartWelcomeTour) {
        Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.settings_welcome_tour_start))
    }
    HorizontalDivider()
    // As on the page before: the version, its notes, the guide, the source; the trademarks.
    // Across the page's margins, edge to edge like its other rows (each keeps 16 dp inside).
    Column(Modifier.acrossMargins(16.dp)) { VersionInfo(onShowWhatsNew) }
    Text(stringResource(R.string.trademark_notice), style = TextRoles.hint)
}

/**
 * The column in front of the boxes: as wide as a touch target, so the check mark, the circle to tap
 * and the "Add" icon line up.
 */
@Composable
private fun MarkSlot(content: @Composable () -> Unit) {
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { content() }
}

/**
 * One configured box: check mark when in use, else – only when [canChoose] – a circle to tap to
 * switch to it, and a progress indicator while it is being [trying]; then its name and whether it
 * is reachable ([seen]; null = not detected yet). Tapping the line opens its connection page (also
 * to delete it).
 */
@Composable
private fun ProfileRow(
    profile: BoxProfile,
    active: Boolean,
    trying: Boolean,
    seen: Boolean?,
    canChoose: Boolean,
    busy: Boolean,
    issue: ActiveBoxIssue?,
    onEdit: () -> Unit,
    onActivate: () -> Unit,
) {
    val presence = when {
        trying -> stringResource(R.string.status_connecting, profile.config.host)
        // It answers everywhere: never found in a network, only chosen by hand.
        profile.isDemo -> stringResource(R.string.settings_box_demo)
        // Recognised only by its device id, learned once logged in to it.
        profile.deviceId == null -> stringResource(R.string.settings_box_never_recognised)
        seen == true -> stringResource(R.string.settings_box_here)
        seen == false -> stringResource(R.string.settings_box_not_here)
        else -> null
    }
    ListItem(
        // The name and where the box is; the details are on the connection page.
        headlineContent = { Text(profile.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        // What was found out about the box; red when it is not there.
        supportingContent = presence?.let {
            {
                Text(
                    // The demo box' note is longer: it says why it is never chosen on its own – whole, however
                    // large the font. The others in at most two lines (a long host name, a large font).
                    it, maxLines = if (profile.isDemo) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
                    color = if (seen == false && !trying && !profile.isDemo) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                )
            }
        },
        leadingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MarkSlot {
                    if (trying) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    } else if (active && issue != null) {
                        // In use, but not as expected: a warning instead of the check mark.
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = stringResource(
                                when (issue) {
                                    ActiveBoxIssue.NOT_FOUND -> R.string.settings_in_use_not_found
                                    ActiveBoxIssue.NOT_WORKING -> R.string.settings_in_use_not_working
                                }
                            ),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    } else if (active) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = stringResource(R.string.settings_in_use),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    } else if (canChoose) {
                        // Only one attempt at a time (a second tap would otherwise be ignored silently).
                        IconButton(onClick = onActivate, enabled = !busy) {
                            Icon(
                                CircleOutlineIcon,
                                contentDescription = stringResource(R.string.settings_use_box_now, profile.name),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Icon(
                    RouterIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    // The glyph's weight (the box) sits low, under thin antenna arcs: lift it to look centred.
                    modifier = Modifier.offset(y = (-2).dp),
                )
            }
        },
        modifier = Modifier.clickable(onClick = onEdit),
    )
}

/**
 * Which version this is, as the build says – a long press copies it, for reporting a problem – and
 * what to open from here: what's new, the web page's feedback form, guide and privacy policy, the source code.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VersionInfo(onShowWhatsNew: () -> Unit) {
    val context = LocalContext.current
    val version = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
    // A long press copies the version (for a bug report) – and the helmet spins once, just for fun.
    val spin = rememberHelmetSpin()
    // Above the version.
    HelmetSpinPopup(spin, Alignment.TopCenter, offsetY = (-120).dp)
    Column(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = {}, onLongClick = {
                spin.start()
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(
                    ClipData.newPlainText(version, "$version, ${BuildConfig.FLAVOR}")
                )
            })
            .padding(start = 16.dp, end = 16.dp, top = 16.dp),
    ) {
        Text(version, style = MaterialTheme.typography.bodyMedium)
        Text(
            stringResource(if (BuildConfig.CALL_LOG) R.string.settings_build_full else R.string.settings_build_play),
            style = TextRoles.hint,
        )
    }
    // Then what to open from here, a full row each – easy to hit, each with its chevron.
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        // The note shown after updating, again – if this version has one.
        if (WhatsNew.latest(BuildConfig.VERSION_CODE) != null) {
            LinkRow(stringResource(R.string.settings_whats_new), onShowWhatsNew)
        }
        // The web page: the feedback form, help beyond the app's own explanations, the privacy policy.
        WebLink(stringResource(R.string.web_feedback), WebPages.FEEDBACK)
        WebLink(stringResource(R.string.web_guide), WebPages.GUIDE)
        WebLink(stringResource(R.string.web_privacy_policy), WebPages.PRIVACY_POLICY)
        WebLink(stringResource(R.string.settings_source_code), WebPages.SOURCE_CODE)
    }
}

/** A link to [url], opened in the browser. */
@Composable
private fun WebLink(text: String, url: String) {
    val uriHandler = LocalUriHandler.current
    LinkRow(text) { uriHandler.openUri(url) }
}

/** Wider by [margin] at either side than the room given: for rows that reach to the page's edges. */
private fun Modifier.acrossMargins(margin: Dp): Modifier = layout { measurable, constraints ->
    val extra = (margin * 2).roundToPx()
    val placeable = measurable.measure(
        constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra),
    )
    layout(placeable.width - extra, placeable.height) { placeable.place(-extra / 2, 0) }
}

/** One thing to open: [text] across the row, a chevron at its end – the whole row (48 dp at least) is the target. */
@Composable
private fun LinkRow(text: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}
