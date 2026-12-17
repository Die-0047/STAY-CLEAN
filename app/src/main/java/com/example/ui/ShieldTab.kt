package com.example.ui

import android.net.Uri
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
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Shield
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
import com.example.data.DangerZoneSummary
import com.example.data.UniqueUpgradesSnapshot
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
    onOpenSettingsPermissions: () -> Unit,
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
    onEnablePermanentAdultBlock: () -> Unit = {},
    onAddPermanentWebBlock: (String) -> Unit = {},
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
    onStopYouTubeLectureGuard: () -> Unit = {},
    uniqueUpgrades: UniqueUpgradesSnapshot = UniqueUpgradesSnapshot(),
    onAutoArmDangerZone: (DangerZoneSummary) -> Unit = {},
    onToggleLowDopamineDimmer: (Boolean) -> Unit = {},
    onSetWhitelistOnly: (Boolean) -> Unit = {},
    onSetWhitelistAutoWithFocus: (Boolean) -> Unit = {},
    onToggleWhitelistedPackage: (String) -> Unit = {},
    onSetSettingsTamperGuard: (Boolean) -> Unit = {},
    onSetSplitScreenGuard: (Boolean) -> Unit = {},
    onSetSilenceNotifications: (Boolean) -> Unit = {},
    onClearSilencedDigest: () -> Unit = {},
    onRequestTurnOffAll: () -> Unit = {},
    onTurnBackOnAll: () -> Unit = {},
    dnsVpnRunning: Boolean = false,
    blockedAdultAttemptsToday: Int = 0,
    disciplineConfig: com.example.discipline.DisciplineConfig = com.example.discipline.DisciplineConfig(),
    onRequestDnsVpnStart: () -> Unit = {},
    onStopDnsVpn: () -> Unit = {},
    onSaveAccountabilityCall: (enabled: Boolean, contactName: String, phoneNumber: String, autoLaunchDialer: Boolean) -> Unit = { _, _, _, _ -> },
    onTestAccountabilityCall: (phoneNumber: String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val extras = LocalAspectColors.current
    var activeSubTab by remember { mutableStateOf(ShieldSubTab.FRICTION) }

    LaunchedEffect(requestedSubTab) {
        if (requestedSubTab != null) {
            activeSubTab = requestedSubTab
            onSubTabRequestConsumed()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onRefreshSystemState()
    }

    val allCorePermissionsReady =
        permissions.accessibilityEnabled && permissions.usageAccessGranted && permissions.overlayEnabled

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Clean Focus Shield Engine Status Card (all permission controls live in Settings)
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
                                text = "Held Back \u2022 Focus Shield",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (allCorePermissionsReady) {
                                    "Anti-Time-Waste Blocker Armed \u2022 100% On-Device"
                                } else {
                                    "Complete permission setup in Settings to arm Held Back"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.mutedText
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = when {
                            config.masterAppDisabled -> extras.roseAccent.copy(alpha = 0.18f)
                            allCorePermissionsReady -> extras.emeraldAccent.copy(alpha = 0.18f)
                            else -> extras.amberAccent.copy(alpha = 0.18f)
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                config.masterAppDisabled -> extras.roseAccent.copy(alpha = 0.45f)
                                allCorePermissionsReady -> extras.emeraldAccent.copy(alpha = 0.45f)
                                else -> extras.amberAccent.copy(alpha = 0.45f)
                            }
                        )
                    ) {
                        Text(
                            text = when {
                                config.masterAppDisabled -> "OFF"
                                allCorePermissionsReady -> "ARMED"
                                else -> "SETUP"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                config.masterAppDisabled -> extras.roseAccent
                                allCorePermissionsReady -> extras.emeraldAccent
                                else -> extras.amberAccent
                            },
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                // Master 1-Click Power Switch (with 1-minute reflection timer + reason prompt)
                MasterAppPowerSwitchCard(
                    masterAppDisabled = config.masterAppDisabled,
                    lastOffReason = config.masterOffReason,
                    onRequestTurnOff = onRequestTurnOffAll,
                    onTurnBackOn = onTurnBackOnAll
                )

                if (!allCorePermissionsReady) {
                    val missing = buildList {
                        if (!permissions.accessibilityEnabled) add("Accessibility")
                        if (!permissions.overlayEnabled) add("Overlay")
                        if (!permissions.usageAccessGranted) add("Usage Access")
                    }.joinToString(", ")
                    MissingPermissionBanner(
                        title = "Held Back permissions needed",
                        subtitle = "Enable $missing in Settings to activate instant time-waste blocking.",
                        onOpenSettings = onOpenSettingsPermissions,
                        modifier = Modifier.testTag("shield_missing_perms_banner")
                    )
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
                    permissions = permissions,
                    syncState = syncState,
                    strictLockEngaged = strictLockEngaged,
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
                    onEnablePermanentAdultBlock = onEnablePermanentAdultBlock,
                    onAddPermanentWebBlock = onAddPermanentWebBlock,
                    onSaveCustomSchedule = onSaveCustomSchedule,
                    onDeleteCustomSchedule = onDeleteCustomSchedule,
                    onSetScheduleAlertsEnabled = onSetScheduleAlertsEnabled,
                    onSetWhitelistOnly = onSetWhitelistOnly,
                    onSetWhitelistAutoWithFocus = onSetWhitelistAutoWithFocus,
                    onToggleWhitelistedPackage = onToggleWhitelistedPackage,
                    onSetSettingsTamperGuard = onSetSettingsTamperGuard,
                    onSetSplitScreenGuard = onSetSplitScreenGuard,
                    onSetSilenceNotifications = onSetSilenceNotifications,
                    onOpenSettingsPermissions = onOpenSettingsPermissions,
                    dnsVpnRunning = dnsVpnRunning,
                    blockedAdultAttemptsToday = blockedAdultAttemptsToday,
                    disciplineConfig = disciplineConfig,
                    onRequestDnsVpnStart = onRequestDnsVpnStart,
                    onStopDnsVpn = onStopDnsVpn,
                    onSaveAccountabilityCall = onSaveAccountabilityCall,
                    onTestAccountabilityCall = onTestAccountabilityCall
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
                    onOpenSettingsPermissions = onOpenSettingsPermissions,
                    onSetAppDailyLimit = onSetAppDailyLimit,
                    onClearLocalHistory = onClearLocalHistory,
                    onClearSilencedDigest = onClearSilencedDigest,
                    uniqueUpgrades = uniqueUpgrades,
                    onAutoArmDangerZone = onAutoArmDangerZone,
                    onToggleLowDopamineDimmer = onToggleLowDopamineDimmer
                )
            }
        }
    }
}
