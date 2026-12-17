package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.format12h
import com.example.data.isValidHHmm
import com.example.shield.AppUsageSummary
import com.example.shield.CustomBlockingSchedule
import com.example.shield.InstalledAppInfo
import com.example.shield.LectureGuardState
import com.example.shield.ShieldConfig
import com.example.shield.ShieldPermissionStatus
import com.example.shield.ShieldSyncSnapshot
import com.example.shield.isScheduleActiveNow
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShieldBlockingSection(
    config: ShieldConfig,
    permissions: ShieldPermissionStatus = ShieldPermissionStatus(),
    syncState: ShieldSyncSnapshot = ShieldSyncSnapshot(),
    strictLockEngaged: Boolean = false,
    installedApps: List<InstalledAppInfo>,
    usageSummaries: List<AppUsageSummary>,
    lectureGuardState: LectureGuardState = LectureGuardState(),
    onStartYouTubeLectureGuard: (topic: String) -> Unit = {},
    onStopYouTubeLectureGuard: () -> Unit = {},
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
    onSetWhitelistOnly: (Boolean) -> Unit = {},
    onSetWhitelistAutoWithFocus: (Boolean) -> Unit = {},
    onToggleWhitelistedPackage: (String) -> Unit = {},
    onSetSettingsTamperGuard: (Boolean) -> Unit = {},
    onSetSplitScreenGuard: (Boolean) -> Unit = {},
    onSetSilenceNotifications: (Boolean) -> Unit = {},
    onOpenSettingsPermissions: () -> Unit = {},
    dnsVpnRunning: Boolean = false,
    blockedAdultAttemptsToday: Int = 0,
    disciplineConfig: com.example.discipline.DisciplineConfig = com.example.discipline.DisciplineConfig(),
    onRequestDnsVpnStart: () -> Unit = {},
    onStopDnsVpn: () -> Unit = {},
    onSaveAccountabilityCall: (enabled: Boolean, contactName: String, phoneNumber: String, autoLaunchDialer: Boolean) -> Unit = { _, _, _, _ -> },
    onTestAccountabilityCall: (phoneNumber: String) -> Unit = {}
) {
    val extras = LocalAspectColors.current
    var showAddLimitDialog by remember { mutableStateOf(false) }
    var showAddScheduleDialog by remember { mutableStateOf(false) }
    var websiteInput by remember { mutableStateOf("") }
    var keywordInput by remember { mutableStateOf("") }
    var permanentBlockInput by remember { mutableStateOf("") }
    var pendingPermanentTarget by remember { mutableStateOf<String?>(null) }
    var showConfirmAdultPermanent by remember { mutableStateOf(false) }
    var lectureTopicInput by remember { mutableStateOf(lectureGuardState.chapterTopic.ifBlank { "" }) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 0. Whitelist-Only Study Sanctuary (Shield 2.0)
        WhitelistSanctuaryCard(
            config = config,
            syncState = syncState,
            installedApps = installedApps,
            strictLockEngaged = strictLockEngaged,
            onSetWhitelistOnly = onSetWhitelistOnly,
            onSetWhitelistAutoWithFocus = onSetWhitelistAutoWithFocus,
            onToggleWhitelistedPackage = onToggleWhitelistedPackage
        )

        // 0.5. Settings Tamper Guard, Split-Screen Guard & Focus Notification Silencer
        AntiBypassAndSilencerCard(
            config = config,
            permissions = permissions,
            syncState = syncState,
            strictLockEngaged = strictLockEngaged,
            onSetSettingsTamperGuard = onSetSettingsTamperGuard,
            onSetSplitScreenGuard = onSetSplitScreenGuard,
            onSetSilenceNotifications = onSetSilenceNotifications,
            onOpenSettingsPermissions = onOpenSettingsPermissions
        )

        // 1. Reels & Shorts Blocking
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("shield_reels_shorts_card")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.SlowMotionVideo, contentDescription = null, tint = extras.roseAccent)
                    Column {
                        Text(
                            text = "Reels & Shorts Blocking",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Closes short-form feeds while keeping DMs, search & full videos usable",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }
                }

                ShortToggleRow(
                    label = "YouTube Shorts",
                    checked = config.blockYoutubeShorts,
                    onCheckedChange = { onSetShortsBlocking(it, null, null, null) },
                    testTag = "block_yt_shorts_switch"
                )
                ShortToggleRow(
                    label = "Instagram Reels",
                    checked = config.blockInstagramReels,
                    onCheckedChange = { onSetShortsBlocking(null, it, null, null) },
                    testTag = "block_ig_reels_switch"
                )
                ShortToggleRow(
                    label = "Facebook Reels",
                    checked = config.blockFacebookReels,
                    onCheckedChange = { onSetShortsBlocking(null, null, it, null) },
                    testTag = "block_fb_reels_switch"
                )
                ShortToggleRow(
                    label = "Snapchat Spotlight",
                    checked = config.blockSnapchatSpotlight,
                    onCheckedChange = { onSetShortsBlocking(null, null, null, it) },
                    testTag = "block_snap_spotlight_switch"
                )
            }
        }

        // 1.5. YouTube "Lecture Guard" 10-Min Check-In Mode
        GlassCard(
            activeGlow = lectureGuardState.active,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("youtube_lecture_guard_card")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.OndemandVideo,
                        contentDescription = null,
                        tint = if (lectureGuardState.active) extras.emeraldAccent else extras.cyanAccent
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "YouTube \"Lecture Guard\"",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Allow YouTube for 1 chapter while popping a 10m check-in (\"Still on lecture, or did Shorts grab you?\")",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }
                }

                if (lectureGuardState.active) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = extras.emeraldAccent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "GUARDING: ${lectureGuardState.chapterTopic}",
                                style = MaterialTheme.typography.labelLarge,
                                color = extras.emeraldAccent,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Next check-in in ~${lectureGuardState.minutesUntilCheckIn()}m \u2022 Shorts remain blocked",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.mutedText
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onStopYouTubeLectureGuard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stop_lecture_guard_btn")
                    ) {
                        Text("End YouTube Lecture Mode")
                    }
                } else {
                    OutlinedTextField(
                        value = lectureTopicInput,
                        onValueChange = { lectureTopicInput = it.take(70) },
                        label = { Text("Chapter or Lecture Topic (e.g. Electricity Ch.11)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lecture_guard_topic_input")
                    )
                    Button(
                        onClick = {
                            onStartYouTubeLectureGuard(
                                lectureTopicInput.ifBlank { "CBSE Class 10 Lecture" }
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.cyanAccent,
                            contentColor = Slate950
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("start_lecture_guard_btn")
                    ) {
                        Text("Start Lecture Guard (10m Check-Ins)")
                    }
                }
            }
        }

        // 2. Daily App Limits
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("shield_app_limits_card")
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
                        Icon(Icons.Default.HourglassBottom, contentDescription = null, tint = extras.amberAccent)
                        Column {
                            Text(
                                text = "Daily App Limits",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Notifies at 80% and auto-blocks at 100%",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.mutedText
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { showAddLimitDialog = true },
                        modifier = Modifier.testTag("add_app_limit_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add")
                    }
                }

                if (config.appDailyLimits.isEmpty()) {
                    Text(
                        text = "No daily caps yet. Tap Add to set a time cap on any installed app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText
                    )
                } else {
                    config.appDailyLimits.forEach { (pkg, limitMin) ->
                        val summary = usageSummaries.firstOrNull { it.packageName == pkg }
                        val appLabel = summary?.appName
                            ?: installedApps.firstOrNull { it.packageName == pkg }?.label
                            ?: pkg.substringAfterLast('.')
                        val usedMin = summary?.usedMinutesToday ?: 0
                        val progress = (usedMin.toFloat() / limitMin.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                        val barColor = when {
                            usedMin >= limitMin -> extras.roseAccent
                            progress >= 0.8f -> extras.amberAccent
                            else -> extras.cyanAccent
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, extras.glassBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = appLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${usedMin}m / ${limitMin}m used today",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = barColor
                                        )
                                    }
                                    IconButton(
                                        onClick = { onSetAppDailyLimit(pkg, null) },
                                        modifier = Modifier.testTag("remove_limit_$pkg")
                                    ) {
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            contentDescription = "Remove limit",
                                            tint = extras.mutedText
                                        )
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { progress },
                                    color = barColor,
                                    trackColor = extras.glassBorder,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Browser Websites & Keyword Blocker
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("shield_websites_card")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Language, contentDescription = null, tint = extras.cyanAccent)
                    Column {
                        Text(
                            text = "Browser Website & Keyword Blocker",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Intercepts distracting URLs & search keywords across 14+ browsers (Chrome, Brave, Edge, Firefox, Opera, Vivaldi, Kiwi, DuckDuckGo, Mi/Samsung) & in-app browsers",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }
                }

                // Permanent Adult Shield + Permanent Block Anything by Name or Website
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = extras.roseAccent.copy(alpha = 0.11f),
                    border = BorderStroke(1.dp, extras.roseAccent.copy(alpha = 0.42f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("permanent_web_block_panel")
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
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
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = extras.roseAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = "Permanent Web & Adult Blocker",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = extras.roseAccent,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "Type \"adult\" or just the name of any thing/site to block it permanently (cannot be removed).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extras.mutedText
                                    )
                                }
                            }
                        }

                        // One-Tap Permanent Adult Content Shield
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (config.permanentAdultBlockEnabled) {
                                extras.emeraldAccent.copy(alpha = 0.15f)
                            } else {
                                extras.inputSurface
                            },
                            border = BorderStroke(
                                1.dp,
                                if (config.permanentAdultBlockEnabled) {
                                    extras.emeraldAccent.copy(alpha = 0.55f)
                                } else {
                                    extras.roseAccent.copy(alpha = 0.45f)
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (config.permanentAdultBlockEnabled) Icons.Default.Shield else Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = if (config.permanentAdultBlockEnabled) extras.emeraldAccent else extras.roseAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = if (config.permanentAdultBlockEnabled) {
                                                "Adult Content Permanently Blocked"
                                            } else {
                                                "Adult Content Shield (18+)"
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (config.permanentAdultBlockEnabled) extras.emeraldAccent else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (config.permanentAdultBlockEnabled) {
                                                "Locked permanently across all browsers & search queries"
                                            } else {
                                                "Blocks adult websites & 18+ searches forever"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = extras.mutedText
                                        )
                                    }
                                }

                                if (config.permanentAdultBlockEnabled) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = extras.emeraldAccent.copy(alpha = 0.2f),
                                        border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.5f))
                                    ) {
                                        Text(
                                            text = "LOCKED",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = extras.emeraldAccent,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                } else {
                                    Button(
                                        onClick = { showConfirmAdultPermanent = true },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = extras.roseAccent,
                                            contentColor = Slate950
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("lock_adult_permanently_button")
                                    ) {
                                        Text("Lock Forever", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        // System-Wide Local DNS SafeSearch VPN Control
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (dnsVpnRunning) extras.emeraldAccent.copy(alpha = 0.14f) else extras.inputSurface,
                            border = BorderStroke(
                                1.dp,
                                if (dnsVpnRunning) extras.emeraldAccent.copy(alpha = 0.5f) else extras.glassBorder
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (dnsVpnRunning) "SafeSearch DNS VPN: ARMED" else "SafeSearch DNS VPN",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (dnsVpnRunning) extras.emeraldAccent else MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "On-device DNS filter (1.1.1.3) • $blockedAdultAttemptsToday adult attempts blocked today",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extras.mutedText
                                    )
                                }
                                Switch(
                                    checked = dnsVpnRunning,
                                    onCheckedChange = { wantOn ->
                                        if (wantOn) onRequestDnsVpnStart() else onStopDnsVpn()
                                    },
                                    modifier = Modifier.testTag("blocking_dns_vpn_switch")
                                )
                            }
                        }

                        // Accountability Call on Adult Content Detection
                        var accEnabledDraft by remember(disciplineConfig.accountabilityCallEnabled) {
                            mutableStateOf(disciplineConfig.accountabilityCallEnabled)
                        }
                        var accNameDraft by remember(disciplineConfig.accountabilityContactName) {
                            mutableStateOf(disciplineConfig.accountabilityContactName)
                        }
                        var accPhoneDraft by remember(disciplineConfig.accountabilityPhoneNumber) {
                            mutableStateOf(disciplineConfig.accountabilityPhoneNumber)
                        }
                        var accAutoDialDraft by remember(disciplineConfig.accountabilityAutoLaunchDialer) {
                            mutableStateOf(disciplineConfig.accountabilityAutoLaunchDialer)
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (disciplineConfig.accountabilityCallEnabled && disciplineConfig.hasValidAccountabilityNumber) {
                                extras.roseAccent.copy(alpha = 0.12f)
                            } else {
                                extras.inputSurface
                            },
                            border = BorderStroke(
                                1.dp,
                                if (disciplineConfig.accountabilityCallEnabled && disciplineConfig.hasValidAccountabilityNumber) {
                                    extras.roseAccent.copy(alpha = 0.55f)
                                } else {
                                    extras.glassBorder
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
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
                                            imageVector = Icons.Default.Call,
                                            contentDescription = null,
                                            tint = if (accEnabledDraft) extras.roseAccent else extras.mutedText,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column {
                                            Text(
                                                text = "Accountability Call if Adult Content Caught",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = if (disciplineConfig.accountabilityCallEnabled && disciplineConfig.hasValidAccountabilityNumber) {
                                                    "Armed -> Calls ${disciplineConfig.displayContactLabel()} (${disciplineConfig.accountabilityPhoneNumber})"
                                                } else {
                                                    "Opens phone dialer to your trusted contact when adult shield catches a block"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = extras.mutedText
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = accEnabledDraft,
                                        onCheckedChange = { next ->
                                            accEnabledDraft = next
                                            if (!next || com.example.discipline.AccountabilityCallHelper.isValidPhoneNumber(accPhoneDraft)) {
                                                onSaveAccountabilityCall(next, accNameDraft, accPhoneDraft, accAutoDialDraft)
                                            }
                                        },
                                        modifier = Modifier.testTag("accountability_call_switch")
                                    )
                                }

                                OutlinedTextField(
                                    value = accNameDraft,
                                    onValueChange = { accNameDraft = it.take(40) },
                                    label = { Text("Trusted Contact Name") },
                                    placeholder = { Text("e.g. Dad, Mentor, Accountability Buddy") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("accountability_contact_name_input")
                                )

                                OutlinedTextField(
                                    value = accPhoneDraft,
                                    onValueChange = { accPhoneDraft = it.take(20) },
                                    label = { Text("Selected Phone Number") },
                                    placeholder = { Text("e.g. +919876543210") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("accountability_phone_input")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Auto-open dialer immediately on catch",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = extras.mutedText,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Switch(
                                        checked = accAutoDialDraft,
                                        onCheckedChange = { accAutoDialDraft = it },
                                        modifier = Modifier.testTag("accountability_autodial_switch")
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            onSaveAccountabilityCall(
                                                accEnabledDraft,
                                                accNameDraft,
                                                accPhoneDraft,
                                                accAutoDialDraft
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = extras.cyanAccent,
                                            contentColor = Slate950
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("save_accountability_call_button")
                                    ) {
                                        Text("Save Number", fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = { onTestAccountabilityCall(accPhoneDraft) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("test_accountability_call_button")
                                    ) {
                                        Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Test Call")
                                    }
                                }
                            }
                        }

                        // Permanent Block by Name, Topic, or Website
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = permanentBlockInput,
                                onValueChange = { permanentBlockInput = it.take(60) },
                                placeholder = { Text("Name or site e.g. adult, betting, gaming") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("permanent_web_block_input")
                            )
                            Button(
                                onClick = {
                                    val clean = permanentBlockInput.trim()
                                    if (clean.length >= 2) {
                                        pendingPermanentTarget = clean
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = extras.roseAccent,
                                    contentColor = Slate950
                                ),
                                modifier = Modifier.testTag("permanent_web_block_button")
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Lock", fontWeight = FontWeight.Bold)
                            }
                        }

                        // Quick 1-tap permanent block suggestions
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Adult 18+", "Betting", "Gaming", "Anime", "Movies").forEach { preset ->
                                Surface(
                                    onClick = {
                                        if (preset == "Adult 18+") {
                                            if (!config.permanentAdultBlockEnabled) showConfirmAdultPermanent = true
                                        } else {
                                            pendingPermanentTarget = preset.lowercase()
                                        }
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    color = extras.inputSurface,
                                    border = BorderStroke(1.dp, extras.roseAccent.copy(alpha = 0.35f))
                                ) {
                                    Text(
                                        text = "+ $preset",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extras.roseAccent,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = websiteInput,
                        onValueChange = { websiteInput = it.take(80) },
                        placeholder = { Text("Website e.g. reddit.com or youtube.com/shorts") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("blocked_website_input")
                    )
                    Button(
                        onClick = {
                            if (websiteInput.isNotBlank()) {
                                onAddBlockedWebsite(websiteInput)
                                websiteInput = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.cyanAccent,
                            contentColor = Slate950
                        ),
                        modifier = Modifier.testTag("add_blocked_website_button")
                    ) {
                        Text("Block")
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val allWebsites = (config.permanentBlockedWebsites + config.blockedWebsites).distinct()
                    allWebsites.forEach { domain ->
                        val isPerm = config.permanentBlockedWebsites.any { it.equals(domain, ignoreCase = true) }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = extras.roseAccent.copy(alpha = if (isPerm) 0.24f else 0.14f),
                            border = BorderStroke(
                                if (isPerm) 1.4.dp else 1.dp,
                                extras.roseAccent.copy(alpha = if (isPerm) 0.75f else 0.4f)
                            )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
                            ) {
                                Text(
                                    text = domain,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isPerm) FontWeight.Bold else FontWeight.Medium,
                                    color = extras.roseAccent
                                )
                                if (isPerm) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = "Permanently blocked $domain",
                                        tint = extras.roseAccent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove $domain",
                                        tint = extras.roseAccent,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable { onRemoveBlockedWebsite(domain) }
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Blocked Address-Bar Keywords & Topics",
                    style = MaterialTheme.typography.labelLarge,
                    color = extras.amberAccent,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = keywordInput,
                        onValueChange = { keywordInput = it.take(40) },
                        placeholder = { Text("Keyword e.g. reels, shorts, gaming") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("blocked_keyword_input")
                    )
                    Button(
                        onClick = {
                            if (keywordInput.trim().length >= 2) {
                                onAddBlockedKeyword(keywordInput.trim())
                                keywordInput = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.amberAccent,
                            contentColor = Slate950
                        ),
                        modifier = Modifier.testTag("add_blocked_keyword_button")
                    ) {
                        Text("Add")
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val allKeywords = (config.permanentBlockedKeywords + config.blockedBrowserKeywords).distinct()
                    allKeywords.forEach { kw ->
                        val isPerm = config.permanentBlockedKeywords.any { it.equals(kw, ignoreCase = true) }
                        val chipColor = if (isPerm) extras.roseAccent else extras.amberAccent
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = chipColor.copy(alpha = if (isPerm) 0.22f else 0.14f),
                            border = BorderStroke(
                                if (isPerm) 1.4.dp else 1.dp,
                                chipColor.copy(alpha = if (isPerm) 0.75f else 0.45f)
                            )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
                            ) {
                                Text(
                                    text = "#$kw",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isPerm) FontWeight.Bold else FontWeight.Medium,
                                    color = chipColor
                                )
                                if (isPerm) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = "Permanently blocked topic $kw",
                                        tint = chipColor,
                                        modifier = Modifier.size(14.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove keyword $kw",
                                        tint = chipColor,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable { onRemoveBlockedKeyword(kw) }
                                    )
                                }
                            }
                        }
                    }
                }

                if (showConfirmAdultPermanent) {
                    AlertDialog(
                        onDismissRequest = { showConfirmAdultPermanent = false },
                        icon = { Icon(Icons.Default.Lock, contentDescription = null, tint = extras.roseAccent) },
                        title = { Text("Lock Adult Content Permanently?", fontWeight = FontWeight.Bold) },
                        text = {
                            Text(
                                "Held Back will permanently block adult websites, 18+ domains, and adult search queries across all supported browsers. Once locked, this protection cannot be turned off."
                            )
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showConfirmAdultPermanent = false
                                    onEnablePermanentAdultBlock()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = extras.roseAccent,
                                    contentColor = Slate950
                                )
                            ) {
                                Text("Lock Permanently", fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showConfirmAdultPermanent = false }) {
                                Text("Cancel")
                            }
                        }
                    )
                }

                pendingPermanentTarget?.let { target ->
                    AlertDialog(
                        onDismissRequest = { pendingPermanentTarget = null },
                        icon = { Icon(Icons.Default.Lock, contentDescription = null, tint = extras.roseAccent) },
                        title = { Text("Block \"$target\" Permanently?", fontWeight = FontWeight.Bold) },
                        text = {
                            Text(
                                "Held Back will permanently block \"$target\" (matching websites, address-bar searches, and browser pages). Once locked, this rule cannot be deleted."
                            )
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    onAddPermanentWebBlock(target)
                                    permanentBlockInput = ""
                                    pendingPermanentTarget = null
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = extras.roseAccent,
                                    contentColor = Slate950
                                )
                            ) {
                                Text("Lock Forever", fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { pendingPermanentTarget = null }) {
                                Text("Cancel")
                            }
                        }
                    )
                }
            }
        }

        // 4. Custom Blocking Schedules & Notifications
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("shield_schedules_card")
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
                        Icon(Icons.Default.Schedule, contentDescription = null, tint = extras.emeraldAccent)
                        Column {
                            Text(
                                text = "Custom Blocking Schedules",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Time-of-day blocks with ending-soon alerts",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.mutedText
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { showAddScheduleDialog = true },
                        modifier = Modifier.testTag("add_blocking_schedule_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New")
                    }
                }

                ShortToggleRow(
                    label = "Notify 5m before schedule ends",
                    checked = config.scheduleEndingAlertsEnabled,
                    onCheckedChange = onSetScheduleAlertsEnabled,
                    testTag = "schedule_alerts_switch"
                )

                config.customSchedules.forEach { schedule ->
                    val liveNow = isScheduleActiveNow(schedule)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (liveNow) extras.emeraldAccent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                        border = BorderStroke(
                            1.dp,
                            if (liveNow) extras.emeraldAccent.copy(alpha = 0.45f) else extras.glassBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = schedule.name + if (liveNow) " (LIVE)" else "",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (liveNow) extras.emeraldAccent else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${format12h(schedule.startTime)} \u2013 ${format12h(schedule.endTime)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extras.mutedText
                                )
                            }
                            Switch(
                                checked = schedule.enabled,
                                onCheckedChange = { enabled ->
                                    onSaveCustomSchedule(schedule.copy(enabled = enabled))
                                }
                            )
                            IconButton(onClick = { onDeleteCustomSchedule(schedule.id) }) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "Delete schedule",
                                    tint = extras.mutedText
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddLimitDialog) {
        AddAppLimitDialog(
            installedApps = installedApps,
            onDismiss = { showAddLimitDialog = false },
            onSave = { pkg, mins ->
                onSetAppDailyLimit(pkg, mins)
                showAddLimitDialog = false
            }
        )
    }

    if (showAddScheduleDialog) {
        AddBlockingScheduleDialog(
            defaultPackages = config.guardedAppPackages,
            onDismiss = { showAddScheduleDialog = false },
            onSave = { sched ->
                onSaveCustomSchedule(sched)
                showAddScheduleDialog = false
            }
        )
    }
}

@Composable
private fun ShortToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun AddAppLimitDialog(
    installedApps: List<InstalledAppInfo>,
    onDismiss: () -> Unit,
    onSave: (String, Int) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedPkg by remember { mutableStateOf(installedApps.firstOrNull()?.packageName ?: "") }
    var limitMinutes by remember { mutableIntStateOf(30) }

    val filtered = remember(installedApps, query) {
        if (query.isBlank()) installedApps
        else installedApps.filter { it.label.contains(query, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set Daily App Limit", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Filter apps...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        val active = app.packageName == selectedPkg
                        Surface(
                            onClick = { selectedPkg = app.packageName },
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) LocalAspectColors.current.cyanAccent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Text("Daily Cap: ${limitMinutes}m", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(15, 30, 45, 60, 90).forEach { mins ->
                        val sel = limitMinutes == mins
                        Surface(
                            onClick = { limitMinutes = mins },
                            shape = RoundedCornerShape(8.dp),
                            color = if (sel) LocalAspectColors.current.cyanAccent else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "${mins}m",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (sel) Slate950 else MaterialTheme.colorScheme.onSurface,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (selectedPkg.isNotBlank()) onSave(selectedPkg, limitMinutes) },
                enabled = selectedPkg.isNotBlank()
            ) {
                Text("Save Limit")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AddBlockingScheduleDialog(
    defaultPackages: Set<String>,
    onDismiss: () -> Unit,
    onSave: (CustomBlockingSchedule) -> Unit
) {
    var name by remember { mutableStateOf("Evening Deep Work") }
    var startTime by remember { mutableStateOf("18:00") }
    var endTime by remember { mutableStateOf("21:00") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Blocking Schedule", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40); errorText = null },
                    label = { Text("Schedule Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startTime,
                        onValueChange = { startTime = it.take(5); errorText = null },
                        label = { Text("Start (HH:mm)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endTime,
                        onValueChange = { endTime = it.take(5); errorText = null },
                        label = { Text("End (HH:mm)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Applies to your ${defaultPackages.size} guarded apps every day.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalAspectColors.current.mutedText
                )
                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    if (cleanName.isBlank()) {
                        errorText = "Enter a schedule name."
                    } else if (!isValidHHmm(startTime.trim()) || !isValidHHmm(endTime.trim())) {
                        errorText = "Use 24-hour HH:mm format (e.g. 18:00)."
                    } else {
                        onSave(
                            CustomBlockingSchedule(
                                id = "sched_${UUID.randomUUID().toString().take(8)}",
                                name = cleanName,
                                startTime = startTime.trim(),
                                endTime = endTime.trim(),
                                daysOfWeek = setOf(1, 2, 3, 4, 5, 6, 7),
                                packages = defaultPackages,
                                enabled = true
                            )
                        )
                    }
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
