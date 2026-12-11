package com.example.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.shield.AppUsageSummary
import com.example.shield.CustomBlockingSchedule
import com.example.shield.InstalledAppInfo
import com.example.shield.OverlayBackgroundStore
import com.example.shield.PauseOverlayController
import com.example.shield.ShieldConfig
import com.example.shield.ShieldInterventionActivity
import com.example.shield.ShieldPermissionStatus
import com.example.shield.ShieldSubTab
import com.example.shield.ShieldSyncSnapshot
import com.example.shield.UsageStatsHelper
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ShieldTab(
    config: ShieldConfig,
    permissions: ShieldPermissionStatus,
    syncState: ShieldSyncSnapshot,
    installedApps: List<InstalledAppInfo>,
    usageSummaries: List<AppUsageSummary>,
    onRefreshSystemState: () -> Unit,
    onRequestNotifications: () -> Unit,
    goalBadgeText: String,
    savedFlashcards: List<com.example.data.SavedFlashcard> = emptyList(),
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
    onSavePerAppStyle: (com.example.shield.PerAppBlockStyle) -> Unit,
    onRemovePerAppStyle: (String) -> Unit,
    onActivateFocusProfile: (String?) -> Unit,
    onSaveFocusProfile: (com.example.shield.FocusModeProfile) -> Unit,
    onDeleteFocusProfile: (String) -> Unit,
    onSetAllowedSessionMinutes: (Int) -> Unit,
    onSetRandomizedPauseMode: (Boolean) -> Unit,
    onSetIntentionsEnabled: (Boolean) -> Unit,
    onSetPeriodicReminderEnabled: (Boolean) -> Unit,
    onSetAutoBlockWithStudyAndTimer: (Boolean) -> Unit,
    onPauseAutoBlock: (Int) -> Unit,
    onResumeAutoBlock: () -> Unit,
    onToggleGuardedApp: (String) -> Unit,
    onSaveCustomOverlayImage: (Uri) -> Unit,
    onSelectWallpaperOverlayBg: (String) -> Unit,
    onResetOverlayBackground: () -> Unit,
    onAddCustomIntention: (String) -> Unit,
    onRemoveCustomIntention: (String) -> Unit,
    onSetShortsBlocking: (Boolean?, Boolean?, Boolean?, Boolean?) -> Unit,
    onSetAppDailyLimit: (String, Int?) -> Unit,
    onAddBlockedWebsite: (String) -> Unit,
    onRemoveBlockedWebsite: (String) -> Unit,
    onAddBlockedKeyword: (String) -> Unit,
    onRemoveBlockedKeyword: (String) -> Unit,
    onSaveCustomSchedule: (CustomBlockingSchedule) -> Unit,
    onDeleteCustomSchedule: (String) -> Unit,
    onSetScheduleAlertsEnabled: (Boolean) -> Unit,
    onStartManualFocus: (Int, String, Set<String>) -> Unit,
    onStopManualFocus: () -> Unit,
    onAddShortcut: (String, String?, String?) -> Unit,
    onRemoveShortcut: (String) -> Unit,
    onAddBookmark: (String, String, String) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onClearLocalHistory: () -> Unit,
    keepAliveEnabled: Boolean,
    autoStartOnBootEnabled: Boolean,
    scheduleTransitionAlertsEnabled: Boolean,
    onToggleKeepAlive: (Boolean) -> Unit,
    onToggleAutoStartOnBoot: (Boolean) -> Unit,
    onToggleScheduleTransitionAlerts: (Boolean) -> Unit,
    onTestScheduleTransitionAlert: () -> Unit,
    strictLockEngaged: Boolean,
    requestedSubTab: ShieldSubTab? = null,
    onSubTabRequestConsumed: () -> Unit = {},
    onSetStrictStudyLock: (Boolean) -> Unit,
    onSetStudyChallenge: (Boolean) -> Unit,
    onSetStudyChallengeSubject: (String) -> Unit,
    onSetBedtimeLock: (Boolean) -> Unit,
    onSetBedtimeWindow: (String, String) -> Unit,
    onSetDopamineDetour: (Boolean) -> Unit,
    onDetourNavigate: (String) -> Unit = {},
    lectureGuardState: com.example.shield.LectureGuardState = com.example.shield.LectureGuardState(),
    onStartYouTubeLectureGuard: (String) -> Unit = {},
    onStopYouTubeLectureGuard: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val extras = LocalAspectColors.current
    var activeSubTab by remember { mutableStateOf(ShieldSubTab.FRICTION) }
    var showPrivacyDisclosure by remember { mutableStateOf(false) }

    LaunchedEffect(requestedSubTab) {
        if (requestedSubTab != null) {
            activeSubTab = requestedSubTab
            onSubTabRequestConsumed()
        }
    }

    // Refresh permissions & usage stats whenever user returns from Android Settings
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onRefreshSystemState()
    }

    val openOverlaySettings = {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
        Unit
    }

    val openUsageSettings = {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
        Unit
    }

    val openAccessibilitySettings = {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
        Unit
    }

    val allCorePermissionsReady =
        permissions.accessibilityEnabled && permissions.usageAccessGranted

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Shield Status & 4-Permission Setup Card
        GlassCard(
            activeGlow = allCorePermissionsReady,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("shield_status_card")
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
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = if (allCorePermissionsReady) extras.emeraldAccent else extras.amberAccent,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "Focus Shield Engine",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (allCorePermissionsReady) {
                                    "4-Step System Overlay Armed \u2022 100% On-Device"
                                } else {
                                    "Grant Overlay, Accessibility & Usage Access below"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.mutedText
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (allCorePermissionsReady) {
                            extras.emeraldAccent.copy(alpha = 0.18f)
                        } else {
                            extras.amberAccent.copy(alpha = 0.18f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (allCorePermissionsReady) {
                                extras.emeraldAccent.copy(alpha = 0.45f)
                            } else {
                                extras.amberAccent.copy(alpha = 0.45f)
                            }
                        )
                    ) {
                        Text(
                            text = if (allCorePermissionsReady) "ARMED" else "SETUP",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (allCorePermissionsReady) extras.emeraldAccent else extras.amberAccent,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                // 2x2 Permission Grid (Overlay, Accessibility, Usage Access, Alerts)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PermissionBadgeButton(
                            title = "Screen Overlay",
                            granted = permissions.overlayEnabled,
                            onClick = openOverlaySettings,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("shield_overlay_setup_button")
                        )
                        PermissionBadgeButton(
                            title = "Accessibility",
                            granted = permissions.accessibilityEnabled,
                            onClick = { showPrivacyDisclosure = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("shield_accessibility_setup_button")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PermissionBadgeButton(
                            title = "Usage Access",
                            granted = permissions.usageAccessGranted,
                            onClick = openUsageSettings,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("shield_usage_setup_button")
                        )
                        PermissionBadgeButton(
                            title = "Notifications",
                            granted = permissions.notificationsGranted,
                            onClick = onRequestNotifications,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("shield_notif_setup_button")
                        )
                    }
                }

                // Live Auto-Block Status Strip
                if (config.autoBlockWithStudyAndTimer && syncState.isAutoBlockEngaged()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = extras.cyanAccent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-Block Engaged",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = extras.cyanAccent,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = syncState.activeReasonLabel(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = { onPauseAutoBlock(15) },
                                modifier = Modifier.testTag("pause_autoblock_15m_button")
                            ) {
                                Text("Pause 15m", color = extras.amberAccent)
                            }
                        }
                    }
                } else if (syncState.autoBlockTemporarilyPausedUntilMs > System.currentTimeMillis()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = extras.amberAccent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Auto-Block temporarily paused",
                                style = MaterialTheme.typography.labelMedium,
                                color = extras.amberAccent
                            )
                            TextButton(onClick = onResumeAutoBlock) {
                                Text("Resume Now", color = extras.cyanAccent)
                            }
                        }
                    }
                }
            }
        }

        // Background Keep-Alive, Swipe-Away Survival, Schedule Alerts & Boot Auto-Start Card
        BackgroundProtectionCard(
            keepAliveEnabled = keepAliveEnabled,
            autoStartOnBootEnabled = autoStartOnBootEnabled,
            scheduleTransitionAlertsEnabled = scheduleTransitionAlertsEnabled,
            onToggleKeepAlive = onToggleKeepAlive,
            onToggleAutoStartOnBoot = onToggleAutoStartOnBoot,
            onToggleScheduleTransitionAlerts = onToggleScheduleTransitionAlerts,
            onTestScheduleTransitionAlert = onTestScheduleTransitionAlert
        )

        // 4 Segmented Sub-Tabs inside Shield
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = extras.glassSurface,
            border = BorderStroke(1.dp, extras.glassBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val tabs = listOf(
                    ShieldSubTab.FRICTION to Icons.Default.SelfImprovement,
                    ShieldSubTab.BLOCKING to Icons.Default.Block,
                    ShieldSubTab.SHORTCUTS to Icons.Default.Bookmarks,
                    ShieldSubTab.USAGE to Icons.Default.Insights
                )
                tabs.forEach { (tab, icon) ->
                    val selected = activeSubTab == tab
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) extras.cyanAccent.copy(alpha = 0.2f) else Color.Transparent,
                        border = if (selected) BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.45f)) else null,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { activeSubTab = tab }
                            .testTag("shield_subtab_${tab.name.lowercase()}")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = tab.label,
                                tint = if (selected) extras.cyanAccent else extras.mutedText,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) extras.cyanAccent else extras.mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // Render active sub-view
        when (activeSubTab) {
            ShieldSubTab.FRICTION -> {
                ShieldFrictionSection(
                    config = config,
                    goalBadgeText = goalBadgeText,
                    overlayPermissionGranted = permissions.overlayEnabled,
                    installedApps = installedApps,
                    onSetPauseEnabled = onSetPauseEnabled,
                    onSetPauseDuration = onSetPauseDuration,
                    onSetPauseType = onSetPauseType,
                    onSelectBlockPalette = onSelectBlockPalette,
                    onSelectBlockIcon = onSelectBlockIcon,
                    onSetBlockHeadline = onSetBlockHeadline,
                    onSetShowGoalBadge = onSetShowGoalBadge,
                    onSetEscalatingFriction = onSetEscalatingFriction,
                    onSetHoldToContinue = onSetHoldToContinue,
                    onSetAutoContextStyling = onSetAutoContextStyling,
                    onSetFloatingRealityPill = onSetFloatingRealityPill,
                    onSavePerAppStyle = onSavePerAppStyle,
                    onRemovePerAppStyle = onRemovePerAppStyle,
                    onActivateFocusProfile = onActivateFocusProfile,
                    onSaveFocusProfile = onSaveFocusProfile,
                    onDeleteFocusProfile = onDeleteFocusProfile,
                    onSetAllowedSessionMinutes = onSetAllowedSessionMinutes,
                    onSetRandomizedPauseMode = onSetRandomizedPauseMode,
                    onSetIntentionsEnabled = onSetIntentionsEnabled,
                    onSetPeriodicReminderEnabled = onSetPeriodicReminderEnabled,
                    onSetAutoBlockWithStudyAndTimer = onSetAutoBlockWithStudyAndTimer,
                    onToggleGuardedApp = onToggleGuardedApp,
                    onSaveCustomOverlayImage = onSaveCustomOverlayImage,
                    onSelectWallpaperOverlayBg = onSelectWallpaperOverlayBg,
                    onResetOverlayBackground = onResetOverlayBackground,
                    onAddCustomIntention = onAddCustomIntention,
                    onRemoveCustomIntention = onRemoveCustomIntention,
                    onStartManualFocus = onStartManualFocus,
                    onStopManualFocus = onStopManualFocus,
                    strictLockEngaged = strictLockEngaged,
                    onSetStrictStudyLock = onSetStrictStudyLock,
                    onSetStudyChallenge = onSetStudyChallenge,
                    onSetStudyChallengeSubject = onSetStudyChallengeSubject,
                    onSetBedtimeLock = onSetBedtimeLock,
                    onSetBedtimeWindow = onSetBedtimeWindow,
                    onSetDopamineDetour = onSetDopamineDetour,
                    onPreviewPauseScreen = {
                        if (UsageStatsHelper.canDrawOverlays(context)) {
                            scope.launch {
                                val bg = withContext(Dispatchers.IO) {
                                    OverlayBackgroundStore.loadOrGetCachedBackground(
                                        context = context,
                                        mode = config.overlayBackgroundMode
                                    )
                                }
                                val launched = PauseOverlayController.launchLivePreview(
                                    context = context,
                                    config = config,
                                    preloadedBackground = bg,
                                    goalBadgeText = goalBadgeText,
                                    savedFlashcards = savedFlashcards,
                                    onDetourSelected = onDetourNavigate
                                )
                                if (!launched) {
                                    ShieldInterventionActivity.launchPreview(context)
                                }
                            }
                        } else {
                            ShieldInterventionActivity.launchPreview(context)
                        }
                    }
                )
            }

            ShieldSubTab.BLOCKING -> {
                ShieldBlockingSection(
                    config = config,
                    installedApps = installedApps,
                    usageSummaries = usageSummaries,
                    lectureGuardState = lectureGuardState,
                    onStartYouTubeLectureGuard = onStartYouTubeLectureGuard,
                    onStopYouTubeLectureGuard = onStopYouTubeLectureGuard,
                    onSetShortsBlocking = onSetShortsBlocking,
                    onSetAppDailyLimit = onSetAppDailyLimit,
                    onAddBlockedWebsite = onAddBlockedWebsite,
                    onRemoveBlockedWebsite = onRemoveBlockedWebsite,
                    onAddBlockedKeyword = onAddBlockedKeyword,
                    onRemoveBlockedKeyword = onRemoveBlockedKeyword,
                    onSaveCustomSchedule = onSaveCustomSchedule,
                    onDeleteCustomSchedule = onDeleteCustomSchedule,
                    onSetScheduleAlertsEnabled = onSetScheduleAlertsEnabled
                )
            }

            ShieldSubTab.SHORTCUTS -> {
                ShieldAlternativesSection(
                    config = config,
                    installedApps = installedApps,
                    onAddShortcut = onAddShortcut,
                    onRemoveShortcut = onRemoveShortcut,
                    onAddBookmark = onAddBookmark,
                    onRemoveBookmark = onRemoveBookmark
                )
            }

            ShieldSubTab.USAGE -> {
                ShieldUsageSection(
                    config = config,
                    permissions = permissions,
                    usageSummaries = usageSummaries,
                    onOpenUsageSettings = openUsageSettings,
                    onOpenAccessibilityDisclosure = { showPrivacyDisclosure = true },
                    onSetAppDailyLimit = onSetAppDailyLimit,
                    onClearLocalHistory = onClearLocalHistory
                )
            }
        }
    }

    if (showPrivacyDisclosure) {
        AccessibilityPrivacyDisclosureDialog(
            isAlreadyEnabled = permissions.accessibilityEnabled,
            onDismiss = { showPrivacyDisclosure = false },
            onOpenSettings = {
                showPrivacyDisclosure = false
                openAccessibilitySettings()
            }
        )
    }
}

@Composable
private fun PermissionBadgeButton(
    title: String,
    granted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    val tint = if (granted) extras.emeraldAccent else extras.amberAccent

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = tint.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (granted) "Enabled" else "Tap Setup",
                    style = MaterialTheme.typography.labelSmall,
                    color = tint,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun AccessibilityPrivacyDisclosureDialog(
    isAlreadyEnabled: Boolean,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val extras = LocalAspectColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.PrivacyTip,
                contentDescription = null,
                tint = extras.cyanAccent,
                modifier = Modifier.size(30.dp)
            )
        },
        title = {
            Text(
                text = "Local-Only Accessibility Disclosure",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Aspect Tracker uses Android's Accessibility Service API solely to power your on-device Focus Shield:",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "\u2022 Detects when you open selected distracting apps to display the 4-step breathing overlay, Intentions prompt, Daily Limits, or Focus Session lock.\n" +
                        "\u2022 Detects Reels & Shorts video feeds inside YouTube, Instagram, Facebook, and Snapchat so it can close only the short-form feed.\n" +
                        "\u2022 Checks the address bar in supported mobile browsers to enforce your Blocked Websites list.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = extras.emeraldAccent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "Privacy Promise: No personal information is collected, no browsing or usage data is uploaded to the cloud, and nothing is shared with third parties. Everything stays strictly on your device.",
                        style = MaterialTheme.typography.labelMedium,
                        color = extras.emeraldAccent,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = extras.amberAccent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "Android 13+ Sideload Tip: If the Accessibility toggle appears grayed out, open Android Settings \u2192 Apps \u2192 Aspect Tracker \u2192 tap the 3-dot menu (\u22EE) at top right \u2192 \"Allow restricted settings\", then return here.",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.amberAccent,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onOpenSettings,
                colors = ButtonDefaults.buttonColors(
                    containerColor = extras.cyanAccent,
                    contentColor = Slate950
                ),
                modifier = Modifier.testTag("confirm_open_accessibility_settings")
            ) {
                Text(if (isAlreadyEnabled) "Manage in Settings" else "Continue to Settings")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Not Now")
            }
        }
    )
}
