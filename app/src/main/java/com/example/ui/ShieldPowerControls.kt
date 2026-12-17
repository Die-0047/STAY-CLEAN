package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.shield.InstalledAppInfo
import com.example.shield.ShieldConfig
import com.example.shield.ShieldPermissionStatus
import com.example.shield.ShieldSyncSnapshot
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhitelistSanctuaryCard(
    config: ShieldConfig,
    syncState: ShieldSyncSnapshot,
    installedApps: List<InstalledAppInfo>,
    strictLockEngaged: Boolean,
    onSetWhitelistOnly: (Boolean) -> Unit,
    onSetWhitelistAutoWithFocus: (Boolean) -> Unit,
    onToggleWhitelistedPackage: (String) -> Unit
) {
    val extras = LocalAspectColors.current
    var showAppPicker by remember { mutableStateOf(false) }
    val whitelistActiveNow = config.isWhitelistActiveNow(syncState)

    val allowedNames = remember(config.whitelistedAppPackages, installedApps) {
        val labelMap = installedApps.associate { it.packageName to it.label }
        config.whitelistedAppPackages.mapNotNull { pkg ->
            labelMap[pkg]
        }.sorted()
    }

    GlassCard(
        activeGlow = whitelistActiveNow,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shield_whitelist_sanctuary_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = if (whitelistActiveNow) extras.emeraldAccent else extras.cyanAccent
                    )
                    Column {
                        Text(
                            text = "Whitelist-Only Study Sanctuary",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Blocks every non-study app instantly via unskippable overlay + auto-Home",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }
                }
                if (whitelistActiveNow) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = extras.emeraldAccent.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "ACTIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.emeraldAccent,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Arm Whitelist-Only Mode Now",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (strictLockEngaged && config.whitelistOnlyEnabled) {
                            "Locked ON until your current Strict Study block finishes"
                        } else {
                            "Allow only your chosen Study Apps, Phone & Clock"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (strictLockEngaged && config.whitelistOnlyEnabled) extras.amberAccent else extras.mutedText
                    )
                }
                Switch(
                    checked = config.whitelistOnlyEnabled,
                    onCheckedChange = onSetWhitelistOnly,
                    modifier = Modifier.testTag("whitelist_only_master_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-Enable During Focus & Study Blocks",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Engages Study Sanctuary automatically when your timer or study slot runs",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.mutedText
                    )
                }
                Switch(
                    checked = config.whitelistAutoWithFocus,
                    onCheckedChange = onSetWhitelistAutoWithFocus,
                    modifier = Modifier.testTag("whitelist_auto_focus_switch")
                )
            }

            if (allowedNames.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allowedNames.take(6).forEach { name ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = extras.emeraldAccent.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = name,
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.emeraldAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                    if (allowedNames.size > 6) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = extras.glassSurface,
                            border = BorderStroke(1.dp, extras.glassBorder)
                        ) {
                            Text(
                                text = "+${allowedNames.size - 6} more",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.mutedText,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { showAppPicker = true },
                border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("whitelist_pick_apps_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Apps,
                    contentDescription = null,
                    tint = extras.cyanAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Pick Allowed Study Apps (${config.whitelistedAppPackages.size})",
                    color = extras.cyanAccent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    if (showAppPicker) {
        WhitelistStudyAppsDialog(
            installedApps = installedApps,
            whitelistedPackages = config.whitelistedAppPackages,
            onTogglePackage = onToggleWhitelistedPackage,
            onDismiss = { showAppPicker = false }
        )
    }
}

@Composable
private fun WhitelistStudyAppsDialog(
    installedApps: List<InstalledAppInfo>,
    whitelistedPackages: Set<String>,
    onTogglePackage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val extras = LocalAspectColors.current
    var query by remember { mutableStateOf("") }

    val sortedFiltered = remember(installedApps, whitelistedPackages, query) {
        installedApps
            .filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }
            .sortedWith(
                compareByDescending<InstalledAppInfo> { it.packageName in whitelistedPackages }
                    .thenBy { it.label.lowercase() }
            )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Allowed Study Apps",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Checked apps stay open during Whitelist-Only Mode. Aspect Tracker, Phone Calls, Clock, and Keyboard are always allowed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(40) },
                    placeholder = { Text("Search installed apps...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("whitelist_search_input")
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(sortedFiltered, key = { it.packageName }) { app ->
                        val allowed = app.packageName in whitelistedPackages
                        Surface(
                            onClick = { onTogglePackage(app.packageName) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (allowed) {
                                extras.emeraldAccent.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("whitelist_app_row_${app.packageName}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (allowed) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = app.packageName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extras.mutedText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Checkbox(
                                    checked = allowed,
                                    onCheckedChange = { onTogglePackage(app.packageName) }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = extras.cyanAccent,
                    contentColor = Slate950
                ),
                modifier = Modifier.testTag("whitelist_picker_done_button")
            ) {
                Text("Done")
            }
        }
    )
}

@Composable
fun AntiBypassAndSilencerCard(
    config: ShieldConfig,
    permissions: ShieldPermissionStatus,
    syncState: ShieldSyncSnapshot,
    strictLockEngaged: Boolean,
    onSetSettingsTamperGuard: (Boolean) -> Unit,
    onSetSplitScreenGuard: (Boolean) -> Unit,
    onSetSilenceNotifications: (Boolean) -> Unit,
    onOpenSettingsPermissions: () -> Unit
) {
    val extras = LocalAspectColors.current
    val tamperArmedNow = config.isTamperProtectionArmed(syncState)
    val silencerActiveNow = config.isNotificationSilencingActiveNow(syncState) &&
        permissions.notificationListenerEnabled

    GlassCard(
        activeGlow = tamperArmedNow || silencerActiveNow,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shield_antibypass_silencer_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    tint = extras.amberAccent
                )
                Column {
                    Text(
                        text = "Anti-Bypass & Focus Protection",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Hardens Shield against Settings tampering, Split-Screen cheats, and notification pings",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText
                    )
                }
            }

            // 1. Settings Tamper Guard
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.AdminPanelSettings,
                        contentDescription = null,
                        tint = if (tamperArmedNow) extras.roseAccent else extras.amberAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Settings Tamper Guard",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (strictLockEngaged && config.settingsTamperGuardEnabled) {
                                "Armed & locked — blocks Force-Stop, Uninstall & Accessibility edits"
                            } else {
                                "Blocks Force-Stop, Uninstall, Accessibility & Time changes during Focus (Wi-Fi & Sound stay usable)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (tamperArmedNow) extras.roseAccent else extras.mutedText
                        )
                    }
                }
                Switch(
                    checked = config.settingsTamperGuardEnabled,
                    onCheckedChange = onSetSettingsTamperGuard,
                    modifier = Modifier.testTag("settings_tamper_guard_switch")
                )
            }

            // 2. Split-Screen & Quick-Switch Window Guard
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Splitscreen,
                        contentDescription = null,
                        tint = extras.cyanAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Split-Screen & Quick-Switch Guard",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Scans every visible window & catches rapid app-switching bypasses",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.mutedText
                        )
                    }
                }
                Switch(
                    checked = config.splitScreenGuardEnabled,
                    onCheckedChange = onSetSplitScreenGuard,
                    modifier = Modifier.testTag("split_screen_guard_switch")
                )
            }

            // 3. Focus Notification Silencer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsOff,
                        contentDescription = null,
                        tint = if (silencerActiveNow) extras.emeraldAccent else extras.cyanAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Silence Distracting Notifications",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Mutes pings during Focus & Bedtime (calls, alarms & study apps stay unaffected)",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.mutedText
                        )
                    }
                }
                Switch(
                    checked = config.silenceNotificationsDuringFocus,
                    onCheckedChange = onSetSilenceNotifications,
                    modifier = Modifier.testTag("silence_notifications_switch")
                )
            }

            if (config.silenceNotificationsDuringFocus && !permissions.notificationListenerEnabled) {
                MissingPermissionBanner(
                    title = "Notification Access needed",
                    subtitle = "Enable Focus Silencer in Settings to mute distracting alerts.",
                    onOpenSettings = onOpenSettingsPermissions,
                    modifier = Modifier.testTag("grant_notification_listener_button")
                )
            } else if (config.silenceNotificationsDuringFocus && permissions.notificationListenerEnabled) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = extras.emeraldAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (silencerActiveNow) {
                            "Notification Silencer LIVE right now (${config.silencedNotificationsToday} muted today)"
                        } else {
                            "Notification Silencer ready — auto-engages during Focus, Whitelist & Bedtime"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.emeraldAccent
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SilencedNotificationsDigestCard(
    config: ShieldConfig,
    notificationListenerEnabled: Boolean,
    onOpenSettingsPermissions: () -> Unit,
    onClearDigest: () -> Unit
) {
    val extras = LocalAspectColors.current

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shield_silenced_digest_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsOff,
                        contentDescription = null,
                        tint = extras.cyanAccent
                    )
                    Column {
                        Text(
                            text = "Silenced Alerts Digest",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${config.silencedNotificationsToday} distracting notifications muted today (100% local)",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }
                }
                if (config.silencedDigest.isNotEmpty()) {
                    TextButton(
                        onClick = onClearDigest,
                        modifier = Modifier.testTag("clear_silenced_digest_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ClearAll,
                            contentDescription = "Clear silenced alerts digest",
                            tint = extras.mutedText,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Clear", color = extras.mutedText)
                    }
                }
            }

            if (!notificationListenerEnabled) {
                MissingPermissionBanner(
                    title = "Notification Silencer inactive",
                    subtitle = "Grant Notification Access in Settings to track and mute focus alerts.",
                    onOpenSettings = onOpenSettingsPermissions,
                    modifier = Modifier.testTag("digest_enable_notif_listener_button")
                )
            } else if (config.silencedDigest.isEmpty()) {
                Text(
                    text = "Zero distracting alerts silenced yet today. When Focus or Whitelist Mode is active, muted app counts appear here cleanly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    config.silencedDigest.forEach { entry ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = extras.cyanAccent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "${entry.appName} \u2022 ${entry.count}",
                                style = MaterialTheme.typography.labelMedium,
                                color = extras.cyanAccent,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
