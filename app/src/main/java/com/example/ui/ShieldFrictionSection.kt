package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.shield.FocusModeProfile
import com.example.shield.InstalledAppInfo
import com.example.shield.PerAppBlockStyle
import com.example.shield.ShieldConfig
import com.example.shield.UsageStatsHelper
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ShieldFrictionSection(
    config: ShieldConfig,
    goalBadgeText: String,
    overlayPermissionGranted: Boolean,
    installedApps: List<InstalledAppInfo>,
    onSetPauseEnabled: (Boolean) -> Unit,
    onSetPauseDuration: (Int) -> Unit,
    onSetPauseType: (String) -> Unit,
    onSelectBlockPalette: (String) -> Unit,
    onSelectBlockIcon: (String) -> Unit,
    onSetBlockHeadline: (String) -> Unit,
    onSetShowGoalBadge: (Boolean) -> Unit,
    onSetEscalatingFriction: (Boolean) -> Unit,
    onSetHoldToContinue: (Boolean) -> Unit,
    onSetAutoContextStyling: (Boolean) -> Unit,
    onSetFloatingRealityPill: (Boolean) -> Unit,
    onSavePerAppStyle: (PerAppBlockStyle) -> Unit,
    onRemovePerAppStyle: (String) -> Unit,
    onActivateFocusProfile: (String?) -> Unit,
    onSaveFocusProfile: (FocusModeProfile) -> Unit,
    onDeleteFocusProfile: (String) -> Unit,
    onSetAllowedSessionMinutes: (Int) -> Unit,
    onSetRandomizedPauseMode: (Boolean) -> Unit,
    onSetIntentionsEnabled: (Boolean) -> Unit,
    onSetPeriodicReminderEnabled: (Boolean) -> Unit,
    onSetAutoBlockWithStudyAndTimer: (Boolean) -> Unit,
    onToggleGuardedApp: (String) -> Unit,
    onSaveCustomOverlayImage: (Uri) -> Unit,
    onSelectWallpaperOverlayBg: (String) -> Unit,
    onResetOverlayBackground: () -> Unit,
    onAddCustomIntention: (String) -> Unit,
    onRemoveCustomIntention: (String) -> Unit,
    onStartManualFocus: (Int, String, Set<String>) -> Unit,
    onStopManualFocus: () -> Unit,
    strictLockEngaged: Boolean,
    onSetStrictStudyLock: (Boolean) -> Unit,
    onSetStudyChallenge: (Boolean) -> Unit,
    onSetStudyChallengeSubject: (String) -> Unit,
    onSetBedtimeLock: (Boolean) -> Unit,
    onSetBedtimeWindow: (String, String) -> Unit,
    onSetDopamineDetour: (Boolean) -> Unit,
    onPreviewPauseScreen: () -> Unit
) {
    val extras = LocalAspectColors.current
    var showGuardedAppsDialog by remember { mutableStateOf(false) }
    var selectedFocusDuration by remember { mutableIntStateOf(45) }
    var newIntentionInput by remember { mutableStateOf("") }

    val manualFocusActive = config.isManualFocusActive()
    val focusMinutesLeft = if (manualFocusActive) {
        (((config.manualFocusSessionEndMs - System.currentTimeMillis()) / 60_000L) + 1).coerceAtLeast(1)
    } else {
        0L
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Dynamic App Picker & 4-Step Overlay Controls
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("shield_pause_exercise_card")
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
                        Icon(Icons.Default.SelfImprovement, contentDescription = null, tint = extras.cyanAccent)
                        Column {
                            Text(
                                text = "4-Step Mindful Overlay",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "10s breathing curtain (5s in / 5s out) \u2192 live screen time \u2192 intention \u2192 1\u201330m auto re-lock",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.mutedText
                            )
                        }
                    }
                    Switch(
                        checked = config.pauseEnabled,
                        onCheckedChange = onSetPauseEnabled,
                        modifier = Modifier.testTag("pause_exercise_switch")
                    )
                }

                // Dynamic Blocked Apps Button showing count
                Button(
                    onClick = { showGuardedAppsDialog = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extras.cyanAccent.copy(alpha = 0.16f),
                        contentColor = extras.cyanAccent
                    ),
                    border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("choose_guarded_apps_button")
                ) {
                    Icon(Icons.Default.Apps, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Select Apps to Block (${config.guardedAppPackages.size} selected)",
                        fontWeight = FontWeight.Bold
                    )
                }

                HorizontalDivider(color = extras.glassBorder)

                FrictionToggleRow(
                    icon = Icons.Default.Psychology,
                    iconTint = extras.cyanAccent,
                    title = "Step 3: Intention Check",
                    subtitle = "Ask \"What's your intention?\" with your custom buttons below",
                    checked = config.intentionsEnabled,
                    onCheckedChange = onSetIntentionsEnabled,
                    testTag = "intentions_switch"
                )

                FrictionToggleRow(
                    icon = Icons.Default.NotificationsActive,
                    iconTint = extras.emeraldAccent,
                    title = "Step 4: Auto Re-Lock Timer",
                    subtitle = "Automatically re-shows the overlay when your 1\u201330m session ends",
                    checked = config.periodicReminderEnabled,
                    onCheckedChange = onSetPeriodicReminderEnabled,
                    testTag = "periodic_reminder_switch"
                )

                FrictionToggleRow(
                    icon = Icons.Default.Sync,
                    iconTint = extras.cyanAccent,
                    title = "Auto-Block with Timer & Study Blocks",
                    subtitle = "Strict-blocks selected apps whenever Focus Timer or a Study/No-Screen block is active",
                    checked = config.autoBlockWithStudyAndTimer,
                    onCheckedChange = onSetAutoBlockWithStudyAndTimer,
                    testTag = "auto_block_sync_switch"
                )

                Button(
                    onClick = onPreviewPauseScreen,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extras.amberAccent,
                        contentColor = Slate950
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("preview_pause_screen_button")
                ) {
                    Text(
                        text = if (overlayPermissionGranted) {
                            "Test Live 4-Step System Overlay"
                        } else {
                            "Preview Pause Screen (Grant Overlay for System Mode)"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 1A. Block Screen Studio (Live Preview, Dual-Tone Swatches, Icon Picker, Pause Types, Per-App Styles, Future-Self Photo)
        BlockScreenStudioCard(
            config = config,
            goalBadgeText = goalBadgeText,
            installedApps = installedApps,
            onSelectPalette = onSelectBlockPalette,
            onSelectIcon = onSelectBlockIcon,
            onSetHeadline = onSetBlockHeadline,
            onSetPauseDuration = onSetPauseDuration,
            onSetPauseType = onSetPauseType,
            onSetRandomAppearance = onSetRandomizedPauseMode,
            onSetShowGoalBadge = onSetShowGoalBadge,
            onSetEscalatingFriction = onSetEscalatingFriction,
            onSetHoldToContinue = onSetHoldToContinue,
            onSetAutoContextStyling = onSetAutoContextStyling,
            onSetFloatingRealityPill = onSetFloatingRealityPill,
            onSavePerAppStyle = onSavePerAppStyle,
            onRemovePerAppStyle = onRemovePerAppStyle,
            onSaveCustomOverlayImage = onSaveCustomOverlayImage,
            onSelectWallpaperOverlayBg = onSelectWallpaperOverlayBg,
            onResetOverlayBackground = onResetOverlayBackground,
            onTestLiveOverlay = onPreviewPauseScreen
        )

        // 1B. Custom Focus Mode Profiles (Study, Exam Crunch, Morning, Sleep + Create New)
        FocusProfilesCard(
            config = config,
            onActivateProfile = onActivateFocusProfile,
            onSaveProfile = onSaveFocusProfile,
            onDeleteProfile = onDeleteFocusProfile
        )

        // 1C. Smart Focus Upgrades (Strict Study Lock, CBSE Class 10 Challenge, Bedtime Lock, Dopamine Detour)
        SmartShieldUpgradesCard(
            config = config,
            strictLockEngaged = strictLockEngaged,
            onSetStrictStudyLock = onSetStrictStudyLock,
            onSetStudyChallenge = onSetStudyChallenge,
            onSetStudyChallengeSubject = onSetStudyChallengeSubject,
            onSetBedtimeLock = onSetBedtimeLock,
            onSetBedtimeWindow = onSetBedtimeWindow,
            onSetDopamineDetour = onSetDopamineDetour
        )

        // 3. Custom Intentions Manager (Add & Delete)
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("shield_custom_intentions_card")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Psychology, contentDescription = null, tint = extras.amberAccent)
                    Column {
                        Text(
                            text = "Custom Intentions Manager",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Shown as clickable buttons in Step 3 of the Pause Overlay",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newIntentionInput,
                        onValueChange = { newIntentionInput = it.take(60) },
                        placeholder = { Text("e.g. Watch 1 Physics lecture") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_intention_input")
                    )
                    Button(
                        onClick = {
                            if (newIntentionInput.isNotBlank()) {
                                onAddCustomIntention(newIntentionInput)
                                newIntentionInput = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.cyanAccent,
                            contentColor = Slate950
                        ),
                        modifier = Modifier.testTag("add_custom_intention_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add")
                    }
                }

                if (config.customIntentions.isEmpty()) {
                    Text(
                        text = "No custom intentions saved — Step 3 will auto-skip cleanly to the timer selector until you add one above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText
                    )
                } else {
                    config.customIntentions.forEach { intention ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.48f),
                            border = BorderStroke(1.dp, extras.glassBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = intention,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                IconButton(
                                    onClick = { onRemoveCustomIntention(intention) },
                                    modifier = Modifier.testTag("delete_intention_${intention.hashCode()}")
                                ) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Delete intention",
                                        tint = extras.roseAccent
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Dedicated Strict Focus Session Card
        GlassCard(
            activeGlow = manualFocusActive,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("shield_focus_session_card")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = if (manualFocusActive) extras.emeraldAccent else extras.cyanAccent
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Strict Focus Session",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (manualFocusActive) {
                                "${config.manualFocusSessionLabel} active \u2022 ${focusMinutesLeft}m remaining"
                            } else {
                                "Temporarily lock out selected apps with zero bypass"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (manualFocusActive) extras.emeraldAccent else extras.mutedText
                        )
                    }
                }

                if (!manualFocusActive) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(25, 45, 60, 90).forEach { mins ->
                            val selected = selectedFocusDuration == mins
                            Surface(
                                onClick = { selectedFocusDuration = mins },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) extras.cyanAccent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) extras.cyanAccent else extras.glassBorder
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "${mins}m",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) extras.cyanAccent else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            onStartManualFocus(
                                selectedFocusDuration,
                                "${selectedFocusDuration}m Deep Focus",
                                config.guardedAppPackages
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.cyanAccent,
                            contentColor = Slate950
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("start_focus_session_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Start ${selectedFocusDuration}m Focus Session (${config.guardedAppPackages.size} apps)")
                    }
                } else {
                    OutlinedButton(
                        onClick = onStopManualFocus,
                        border = BorderStroke(1.dp, extras.roseAccent.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stop_focus_session_button")
                    ) {
                        Icon(
                            Icons.Default.Stop,
                            contentDescription = null,
                            tint = extras.roseAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("End Focus Session Early", color = extras.roseAccent)
                    }
                }
            }
        }

        // 5. Recent Local Intentions Log
        if (config.recentIntentions.isNotEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Recent Check-Ins (On-Device)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    val timeFmt = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
                    config.recentIntentions.take(5).forEach { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${entry.appName} \u2022 ${entry.purpose}",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Unlocked for ${entry.allowedMinutes}m",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.mutedText
                                )
                            }
                            Text(
                                text = timeFmt.format(Date(entry.timestampMs)),
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.cyanAccent
                            )
                        }
                    }
                }
            }
        }
    }

    if (showGuardedAppsDialog) {
        GuardedAppsPickerDialog(
            installedApps = installedApps,
            selectedPackages = config.guardedAppPackages,
            onTogglePackage = onToggleGuardedApp,
            onDismiss = { showGuardedAppsDialog = false }
        )
    }
}

@Composable
private fun FrictionToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val extras = LocalAspectColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            Column {
                Text(text = title, style = MaterialTheme.typography.labelLarge)
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = extras.mutedText)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun GuardedAppsPickerDialog(
    installedApps: List<InstalledAppInfo>,
    selectedPackages: Set<String>,
    onTogglePackage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(installedApps, query) {
        if (query.isBlank()) installedApps
        else installedApps.filter {
            it.label.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Select Apps to Block (${selectedPackages.size})",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search installed apps...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("app_picker_search_input")
                )
                if (filtered.isEmpty()) {
                    Text(
                        text = "No matching launchable apps found.",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 340.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filtered, key = { it.packageName }) { app ->
                            val checked = app.packageName in selectedPackages
                            val iconBitmap = remember(app.packageName) {
                                UsageStatsHelper.loadAppIconBitmap(context, app.packageName)?.asImageBitmap()
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onTogglePackage(app.packageName) }
                                    .padding(horizontal = 4.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (iconBitmap != null) {
                                    Image(
                                        bitmap = iconBitmap,
                                        contentDescription = app.label,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Apps,
                                        contentDescription = null,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (checked) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = app.packageName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LocalAspectColors.current.mutedText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Switch(
                                    checked = checked,
                                    onCheckedChange = { onTogglePackage(app.packageName) }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}
