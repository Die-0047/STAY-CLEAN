package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ai.GuardianAuditUiState
import com.example.discipline.DailyDisciplineDay
import com.example.discipline.DailyMission
import com.example.discipline.DisciplineConfig
import com.example.discipline.DisciplineProgressState
import com.example.discipline.RecentBehaviorInsight
import com.example.discipline.ScreenTimeBreakdown
import com.example.discipline.TimeWasteRuntimeState
import com.example.discipline.TimeWasteStage
import com.example.shield.InstalledAppInfo
import com.example.shield.ShieldConfig
import com.example.shield.ShieldPermissionStatus
import com.example.shield.formatMinutesReadable
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DisciplineHubSubTab(val label: String) {
    OVERVIEW("Command"),
    REPORTS("Chronicle"),
    PROTECTION("Bastion"),
    GUARDIAN("Sentinel")
}

/**
 * Compact 1-row Discipline Pulse strip pinned at top of the Workspace
 * showing Student Level, XP progress, Daily Discipline Score, and 1-tap access
 * to Dashboard, Check-In, and Urge Sanctuary without crowding the bottom capsule dock.
 */
@Composable
fun DisciplinePulseStripCard(
    progress: DisciplineProgressState,
    timeWasteState: TimeWasteRuntimeState,
    dnsVpnRunning: Boolean,
    protectionAlert: Boolean,
    onOpenDashboard: (DisciplineHubSubTab) -> Unit,
    onOpenCheckIn: () -> Unit,
    onOpenUrgeReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    val levelInfo = progress.levelInfo()
    val scoreColor = when {
        progress.dailyScore >= 80 -> extras.emeraldAccent
        progress.dailyScore >= 60 -> extras.cyanAccent
        else -> extras.amberAccent
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("discipline_pulse_strip"),
        activeGlow = protectionAlert,
        contentPadding = PaddingValues(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = extras.amberAccent.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "LV ${levelInfo.level}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Black,
                            color = extras.amberAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${levelInfo.title} • ${levelInfo.currentLevelXp}/${levelInfo.nextLevelXp} XP",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        LinearProgressIndicator(
                            progress = { levelInfo.progressFraction },
                            color = extras.amberAccent,
                            trackColor = extras.glassBorder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 3.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                Surface(
                    onClick = { onOpenDashboard(DisciplineHubSubTab.OVERVIEW) },
                    shape = RoundedCornerShape(12.dp),
                    color = scoreColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, scoreColor.copy(alpha = 0.5f)),
                    modifier = Modifier.testTag("open_discipline_dashboard_btn")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "${progress.dailyScore}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black,
                            color = scoreColor
                        )
                        Text(
                            text = "Score",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.mutedText
                        )
                    }
                }
            }

            if (timeWasteState.continuousSeconds >= 60) {
                Text(
                    text = "Non-productive monitor (${timeWasteState.activeLabel}): ${timeWasteState.continuousSeconds / 60}m • ${timeWasteState.stage.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (timeWasteState.stage != TimeWasteStage.MONITOR) extras.roseAccent else extras.mutedText
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    onClick = { onOpenDashboard(DisciplineHubSubTab.OVERVIEW) },
                    shape = RoundedCornerShape(10.dp),
                    color = extras.cyanAccent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.35f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(vertical = 7.dp, horizontal = 6.dp)
                    ) {
                        Icon(Icons.Default.Insights, contentDescription = null, tint = extras.cyanAccent, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Dashboard", style = MaterialTheme.typography.labelSmall, color = extras.cyanAccent, fontWeight = FontWeight.Bold)
                    }
                }
                Surface(
                    onClick = { onOpenDashboard(DisciplineHubSubTab.PROTECTION) },
                    shape = RoundedCornerShape(10.dp),
                    color = (if (dnsVpnRunning) extras.emeraldAccent else extras.amberAccent).copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, (if (dnsVpnRunning) extras.emeraldAccent else extras.amberAccent).copy(alpha = 0.38f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(vertical = 7.dp, horizontal = 6.dp)
                    ) {
                        Icon(
                            Icons.Default.Shield,
                            contentDescription = null,
                            tint = if (dnsVpnRunning) extras.emeraldAccent else extras.amberAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (dnsVpnRunning) "DNS Guard" else "Protect",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (dnsVpnRunning) extras.emeraldAccent else extras.amberAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Surface(
                    onClick = onOpenUrgeReset,
                    shape = RoundedCornerShape(10.dp),
                    color = extras.emeraldAccent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.35f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(vertical = 7.dp, horizontal = 6.dp)
                    ) {
                        Icon(Icons.Default.Spa, contentDescription = null, tint = extras.emeraldAccent, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Urge Reset", style = MaterialTheme.typography.labelSmall, color = extras.emeraldAccent, fontWeight = FontWeight.Bold)
                    }
                }
                Surface(
                    onClick = onOpenCheckIn,
                    shape = RoundedCornerShape(10.dp),
                    color = extras.inputSurface,
                    border = BorderStroke(1.dp, extras.glassBorder),
                    modifier = Modifier.weight(0.9f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(vertical = 7.dp, horizontal = 6.dp)
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = extras.mutedText, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Check-In", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DisciplineDashboardSheet(
    initialSubTab: DisciplineHubSubTab,
    streakDays: Long,
    shieldConfig: ShieldConfig,
    permissions: ShieldPermissionStatus,
    disciplineConfig: DisciplineConfig,
    progress: DisciplineProgressState,
    breakdown: ScreenTimeBreakdown,
    behaviorInsight: RecentBehaviorInsight,
    installedApps: List<InstalledAppInfo>,
    guardianAuditState: GuardianAuditUiState,
    onRequestDnsVpnStart: () -> Unit,
    onStopDnsVpn: () -> Unit,
    onEnablePermanentAdultBlock: () -> Unit,
    onOpenSettingsPermissions: () -> Unit,
    onToggleRandomCheckIn: (Boolean) -> Unit,
    onTestCheckIn: () -> Unit,
    onToggleTimeWasteDetector: (Boolean) -> Unit,
    onToggleProductiveWhitelist: (String) -> Unit,
    onClaimMission: (DailyMission) -> Unit,
    onOpenUrgeToolkit: () -> Unit,
    onRunGuardianAudit: () -> Unit,
    onClearPrivateLogs: () -> Unit,
    onDismiss: () -> Unit
) {
    val extras = LocalAspectColors.current
    var activeTab by remember(initialSubTab) { mutableStateOf(initialSubTab) }
    val levelInfo = progress.levelInfo()
    var showWhitelistApps by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                Surface(
                    color = extras.barSurface,
                    border = BorderStroke(0.5.dp, extras.barBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.statusBarsPadding()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Insights, contentDescription = null, tint = extras.cyanAccent)
                                Column {
                                    Text(
                                        text = "AI Discipline & Detox Hub",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "LEVEL ${levelInfo.level} — ${levelInfo.title.uppercase(Locale.US)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extras.amberAccent,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Default.Close, contentDescription = "Close Dashboard")
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DisciplineHubSubTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                Surface(
                                    onClick = { activeTab = tab },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (selected) extras.cyanAccent.copy(alpha = 0.2f) else Color.Transparent,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) extras.cyanAccent else extras.glassBorder
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("discipline_subtab_${tab.name.lowercase()}")
                                ) {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                        color = if (selected) extras.cyanAccent else extras.mutedText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (activeTab) {
                    DisciplineHubSubTab.OVERVIEW -> {
                        // Hero Level + Discipline Score Card
                        GlassCard(activeGlow = true, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(88.dp)) {
                                    val sweep = (progress.dailyScore / 100f).coerceIn(0.05f, 1f) * 360f
                                    val ringColor = extras.emeraldAccent
                                    val trackColor = extras.glassBorder
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        drawArc(
                                            color = trackColor,
                                            startAngle = -90f,
                                            sweepAngle = 360f,
                                            useCenter = false,
                                            style = Stroke(width = 16f, cap = StrokeCap.Round)
                                        )
                                        drawArc(
                                            color = ringColor,
                                            startAngle = -90f,
                                            sweepAngle = sweep,
                                            useCenter = false,
                                            style = Stroke(width = 16f, cap = StrokeCap.Round)
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "${progress.dailyScore}",
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Black,
                                            color = extras.emeraldAccent
                                        )
                                        Text("Score", style = MaterialTheme.typography.labelSmall, color = extras.mutedText)
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "LEVEL ${levelInfo.level} — ${levelInfo.title.uppercase(Locale.US)}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Black,
                                        color = extras.amberAccent
                                    )
                                    Text(
                                        text = "${levelInfo.currentLevelXp} / ${levelInfo.nextLevelXp} XP  •  Total ${levelInfo.totalXp} XP",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    LinearProgressIndicator(
                                        progress = { levelInfo.progressFraction },
                                        color = extras.amberAccent,
                                        trackColor = extras.glassBorder,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                    )
                                    Text(
                                        text = "Streak ${streakDays}d • Resets ${progress.urgeResetsCompleted}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extras.mutedText
                                    )
                                }
                            }
                        }

                        // Today's Metrics Grid
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Today's Discipline Metrics", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    DashStatTile(formatMinutesReadable(breakdown.totalMinutes), "Total Screen", extras.cyanAccent, Modifier.weight(1f))
                                    DashStatTile(formatMinutesReadable(breakdown.productiveMinutes), "Productive", extras.emeraldAccent, Modifier.weight(1f))
                                    DashStatTile(formatMinutesReadable(breakdown.recreationalMinutes), "Recreational", extras.roseAccent, Modifier.weight(1f))
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    DashStatTile("${progress.focusSessionsToday} (${progress.focusMinutesToday}m)", "Focus Done", extras.cyanAccent, Modifier.weight(1f))
                                    DashStatTile("${progress.interventionsWonToday}/${progress.interventionsToday}", "Detours Won", extras.amberAccent, Modifier.weight(1f))
                                    DashStatTile("${progress.blockedAdultAttemptsToday}", "Adult Blocked", extras.roseAccent, Modifier.weight(1f))
                                }
                            }
                        }

                        // Daily Missions & Challenges
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = extras.amberAccent)
                                    Text("Daily Discipline Missions", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                }
                                progress.dailyMissions().forEach { mission ->
                                    val claimed = mission.id in progress.missionsClaimedToday
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(mission.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                            Text("${mission.progress}/${mission.target} • +${mission.xpReward} XP", style = MaterialTheme.typography.labelSmall, color = extras.mutedText)
                                        }
                                        if (claimed) {
                                            Text("Claimed", style = MaterialTheme.typography.labelMedium, color = extras.emeraldAccent, fontWeight = FontWeight.Bold)
                                        } else if (mission.completed) {
                                            Button(
                                                onClick = { onClaimMission(mission) },
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = extras.amberAccent, contentColor = Slate950)
                                            ) {
                                                Text("Claim +${mission.xpReward}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                            }
                                        } else {
                                            Text("In progress", style = MaterialTheme.typography.labelSmall, color = extras.mutedText)
                                        }
                                    }
                                }
                            }
                        }

                        // Urge Support Entry
                        UrgeSupportQuickCard(
                            urgeResetsCompleted = progress.urgeResetsCompleted,
                            onOpenUrgeToolkit = onOpenUrgeToolkit
                        )

                        // Time-Waste Detector & Check-In Controls
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Intelligent Engines", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("10-Minute Time-Waste Detector", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                        Text("10m warn → 15m intervention → 20m optional lock", style = MaterialTheme.typography.bodySmall, color = extras.mutedText)
                                    }
                                    Switch(
                                        checked = disciplineConfig.timeWasteDetectorEnabled,
                                        onCheckedChange = onToggleTimeWasteDetector
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Random AI Productivity Check-Ins", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                        Text("Waking hours ${disciplineConfig.wakingStartHHmm}–${disciplineConfig.wakingEndHHmm} • Adaptive jitter", style = MaterialTheme.typography.bodySmall, color = extras.mutedText)
                                    }
                                    Switch(
                                        checked = disciplineConfig.randomCheckInEnabled,
                                        onCheckedChange = onToggleRandomCheckIn
                                    )
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = onTestCheckIn, modifier = Modifier.weight(1f)) {
                                        Text("Run Check-In Now", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(onClick = { showWhitelistApps = !showWhitelistApps }, modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (showWhitelistApps) "Hide Whitelist" else "Productive Apps (${disciplineConfig.productiveWhitelistPackages.size})",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                                if (showWhitelistApps) {
                                    Text(
                                        text = "Excluded from 10-min Time-Waste alerts:",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extras.mutedText
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        installedApps.take(18).forEach { app ->
                                            val whitelisted = app.packageName in disciplineConfig.productiveWhitelistPackages
                                            FilterChip(
                                                selected = whitelisted,
                                                onClick = { onToggleProductiveWhitelist(app.packageName) },
                                                label = { Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Achievement Badges
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Achievement Badges", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    progress.badges(streakDays).forEach { badge ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (badge.unlocked) extras.emeraldAccent.copy(alpha = 0.14f) else extras.inputSurface,
                                            border = BorderStroke(1.dp, if (badge.unlocked) extras.emeraldAccent.copy(alpha = 0.5f) else extras.glassBorder)
                                        ) {
                                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                                Text(
                                                    text = if (badge.unlocked) "✓ ${badge.title}" else badge.title,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (badge.unlocked) extras.emeraldAccent else extras.mutedText
                                                )
                                                Text(badge.subtitle, style = MaterialTheme.typography.labelSmall, color = extras.mutedText)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    DisciplineHubSubTab.REPORTS -> {
                        val todayAsDay = DailyDisciplineDay(
                            dateIso = progress.statsDateIso,
                            score = progress.dailyScore,
                            focusMinutes = progress.focusMinutesToday,
                            productiveMinutes = breakdown.productiveMinutes,
                            recreationalMinutes = breakdown.recreationalMinutes,
                            interventionsWon = progress.interventionsWonToday,
                            adultBlockedCount = progress.blockedAdultAttemptsToday
                        )
                        val daysForChart = (progress.weeklyHistory.filterNot { it.dateIso == progress.statsDateIso } + todayAsDay)
                            .takeLast(7)

                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.Assessment, contentDescription = null, tint = extras.cyanAccent)
                                    Text("7-Day Discipline & Focus Chart", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                }
                                WeeklyDisciplineCanvasChart(days = daysForChart)
                                Text(
                                    text = "Bars show Daily Discipline Score (cyan) and Focus Study Minutes (emerald) across the last 7 days.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.mutedText
                                )
                            }
                        }

                        // Check-In History
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Recent AI Check-Ins", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                if (progress.recentCheckIns.isEmpty()) {
                                    Text("No check-ins logged yet today.", style = MaterialTheme.typography.bodySmall, color = extras.mutedText)
                                } else {
                                    progress.recentCheckIns.take(8).forEach { rec ->
                                        val timeStr = SimpleDateFormat("hh:mm a", Locale.US).format(Date(rec.timestampMs))
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(
                                                text = "${rec.responseLabel}${if (rec.foregroundLabel.isNotBlank()) " (${rec.foregroundLabel})" else ""}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (rec.productive) extras.emeraldAccent else extras.amberAccent,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(timeStr, style = MaterialTheme.typography.labelSmall, color = extras.mutedText)
                                        }
                                    }
                                }
                            }
                        }

                        // Private Blocked-Attempt Log (No URLs or explicit data stored)
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Private Blocked-Attempt Log", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = "Only category & timestamp stored — never URLs, domains, or explicit terms.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = extras.mutedText
                                        )
                                    }
                                    TextButton(onClick = onClearPrivateLogs) {
                                        Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = extras.roseAccent, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Clear", color = extras.roseAccent)
                                    }
                                }
                                if (progress.recentPrivateBlockEvents.isEmpty()) {
                                    Text("Zero blocked events logged yet.", style = MaterialTheme.typography.bodySmall, color = extras.mutedText)
                                } else {
                                    progress.recentPrivateBlockEvents.take(10).forEach { ev ->
                                        val timeStr = SimpleDateFormat("MMM d, hh:mm a", Locale.US).format(Date(ev.timestampMs))
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(ev.category, style = MaterialTheme.typography.bodySmall, color = extras.roseAccent)
                                            Text(timeStr, style = MaterialTheme.typography.labelSmall, color = extras.mutedText)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    DisciplineHubSubTab.PROTECTION -> {
                        if (progress.protectionServiceStoppedAlert || !permissions.accessibilityEnabled) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = extras.roseAccent.copy(alpha = 0.16f),
                                border = BorderStroke(1.2.dp, extras.roseAccent),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(14.dp)
                                ) {
                                    Icon(Icons.Default.Warning, contentDescription = null, tint = extras.roseAccent)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Protection Service Attention Needed", style = MaterialTheme.typography.labelLarge, color = extras.roseAccent, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = if (!permissions.accessibilityEnabled) {
                                                "Accessibility Guard is OFF — browser keyword & app blocking require Accessibility."
                                            } else {
                                                "SafeSearch DNS VPN stopped unexpectedly — tap below to re-arm."
                                            },
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }

                        // SafeSearch DNS VPN Card
                        GlassCard(activeGlow = permissions.dnsSafeSearchVpnRunning, modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.Shield, contentDescription = null, tint = if (permissions.dnsSafeSearchVpnRunning) extras.emeraldAccent else extras.amberAccent)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("System-Wide SafeSearch DNS VPN", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = if (permissions.dnsSafeSearchVpnRunning) {
                                                "ARMED • Routes DNS locally via Cloudflare Family SafeSearch (1.1.1.3)"
                                            } else {
                                                "Inactive • Filters adult & blocked domains across all apps & browsers"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = extras.mutedText
                                        )
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (permissions.dnsSafeSearchVpnRunning) {
                                        OutlinedButton(
                                            onClick = onStopDnsVpn,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("stop_dns_vpn_button")
                                        ) {
                                            Text("Pause SafeSearch DNS VPN")
                                        }
                                    } else {
                                        Button(
                                            onClick = onRequestDnsVpnStart,
                                            colors = ButtonDefaults.buttonColors(containerColor = extras.emeraldAccent, contentColor = Slate950),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("start_dns_vpn_button")
                                        ) {
                                            Text("Arm SafeSearch DNS Guard", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        // Full Protection Status Matrix
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Protection Status Dashboard", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                ProtectionRow("Local DNS SafeSearch VPN", permissions.dnsSafeSearchVpnRunning)
                                ProtectionRow("Accessibility Browser & App Guard", permissions.accessibilityEnabled)
                                ProtectionRow("Permanent Adult Domain Shield", shieldConfig.permanentAdultBlockEnabled)
                                ProtectionRow(
                                    label = if (disciplineConfig.hasValidAccountabilityNumber) {
                                        "Accountability Call (${disciplineConfig.displayContactLabel()})"
                                    } else {
                                        "Accountability Call on Adult Catch"
                                    },
                                    active = disciplineConfig.accountabilityCallEnabled && disciplineConfig.hasValidAccountabilityNumber
                                )
                                ProtectionRow("Settings Tamper Guard", shieldConfig.settingsTamperGuardEnabled)
                                ProtectionRow("Usage Stats (10-Min Detector)", permissions.usageAccessGranted)
                                if (!shieldConfig.permanentAdultBlockEnabled) {
                                    Button(onClick = onEnablePermanentAdultBlock, modifier = Modifier.fillMaxWidth()) {
                                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Lock Permanent Adult Shield")
                                    }
                                }
                                OutlinedButton(onClick = onOpenSettingsPermissions, modifier = Modifier.fillMaxWidth()) {
                                    Icon(Icons.Default.PrivacyTip, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Review Android Permissions")
                                }
                            }
                        }

                        // Honest Android Limitations Card
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = extras.cyanAccent, modifier = Modifier.size(18.dp))
                                    Text("Honest Technical Boundaries", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = extras.cyanAccent)
                                }
                                Text(
                                    text = "No Android app can truthfully guarantee blocking 100% of every new domain, encrypted DNS-over-HTTPS (DoH) lookup, or embedded explicit image. Layering Local DNS SafeSearch + Accessibility Browser Guard + Settings Tamper Guard provides strong multi-layer protection with 100% on-device privacy.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extras.mutedText
                                )
                            }
                        }
                    }

                    DisciplineHubSubTab.GUARDIAN -> {
                        GlassCard(activeGlow = true, modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = extras.amberAccent)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("AI Discipline Guardian", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text("Detects distraction loops, late-night use & adaptive cadence", style = MaterialTheme.typography.bodySmall, color = extras.mutedText)
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = extras.cyanAccent.copy(alpha = 0.1f),
                                    border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Live Telemetry: ${behaviorInsight.summaryNote} • Score ${progress.dailyScore}/100 • Recreational ${formatMinutesReadable(breakdown.recreationalMinutes)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = extras.cyanAccent,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }

                                Button(
                                    onClick = onRunGuardianAudit,
                                    enabled = guardianAuditState !is GuardianAuditUiState.Loading,
                                    colors = ButtonDefaults.buttonColors(containerColor = extras.amberAccent, contentColor = Slate950),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("run_ai_guardian_audit_btn")
                                ) {
                                    if (guardianAuditState is GuardianAuditUiState.Loading) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Slate950)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Analyzing Usage Patterns...", fontWeight = FontWeight.Bold)
                                    } else {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Run AI Pattern Audit", fontWeight = FontWeight.Bold)
                                    }
                                }

                                when (guardianAuditState) {
                                    is GuardianAuditUiState.Error -> {
                                        Text(guardianAuditState.message, style = MaterialTheme.typography.bodySmall, color = extras.roseAccent)
                                    }
                                    is GuardianAuditUiState.Success -> {
                                        val res = guardianAuditState.result
                                        val riskColor = when (res.riskLevel) {
                                            "HIGH" -> extras.roseAccent
                                            "MODERATE" -> extras.amberAccent
                                            else -> extras.emeraldAccent
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = riskColor.copy(alpha = 0.14f),
                                            border = BorderStroke(1.dp, riskColor.copy(alpha = 0.5f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text("DISTRACTION RISK: ${res.riskLevel}", style = MaterialTheme.typography.labelLarge, color = riskColor, fontWeight = FontWeight.Black)
                                                Text(res.summary, style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                        if (res.detectedPatterns.isNotEmpty()) {
                                            Text("Observed Patterns:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                            res.detectedPatterns.forEach { p ->
                                                Text("• $p", style = MaterialTheme.typography.bodySmall, color = extras.mutedText)
                                            }
                                        }
                                        Text("Check-In Cadence Advice:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                        Text(res.adaptiveCheckInAdvice, style = MaterialTheme.typography.bodySmall, color = extras.cyanAccent)
                                        Text("Immediate Next Action:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                        Text(res.nextFocusAction, style = MaterialTheme.typography.bodySmall, color = extras.emeraldAccent)
                                        if (res.lateNightAlert.isNotBlank()) {
                                            Text("Late-Night Note: ${res.lateNightAlert}", style = MaterialTheme.typography.bodySmall, color = extras.amberAccent)
                                        }
                                    }
                                    else -> Unit
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProtectionRow(label: String, active: Boolean) {
    val extras = LocalAspectColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(
                imageVector = if (active) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (active) extras.emeraldAccent else extras.amberAccent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (active) "ARMED" else "OFF",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (active) extras.emeraldAccent else extras.amberAccent
            )
        }
    }
}

@Composable
private fun DashStatTile(
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)
        ) {
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = accent, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, color = extras.mutedText, maxLines = 1)
        }
    }
}

@Composable
private fun WeeklyDisciplineCanvasChart(days: List<DailyDisciplineDay>) {
    val extras = LocalAspectColors.current
    val safeDays = if (days.isEmpty()) {
        listOf(DailyDisciplineDay("Today", 72, 25, 30, 15, 1, 0))
    } else {
        days
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            val slotW = size.width / safeDays.size.coerceAtLeast(1)
            val barW = (slotW * 0.28f).coerceAtLeast(10f)
            val maxFocus = (safeDays.maxOfOrNull { it.focusMinutes } ?: 60).coerceAtLeast(60).toFloat()

            safeDays.forEachIndexed { idx, day ->
                val centerX = slotW * idx + slotW / 2f
                val scoreH = (day.score.coerceIn(5, 100) / 100f) * (size.height - 16f)
                val focusH = (day.focusMinutes.coerceAtLeast(2) / maxFocus).coerceIn(0.05f, 1f) * (size.height - 16f)

                drawRoundRect(
                    color = extras.cyanAccent,
                    topLeft = Offset(centerX - barW - 3f, size.height - scoreH),
                    size = Size(barW, scoreH),
                    cornerRadius = CornerRadius(6f, 6f)
                )
                drawRoundRect(
                    color = extras.emeraldAccent,
                    topLeft = Offset(centerX + 3f, size.height - focusH),
                    size = Size(barW, focusH),
                    cornerRadius = CornerRadius(6f, 6f)
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            safeDays.forEach { day ->
                Text(
                    text = day.dateIso.takeLast(5),
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.mutedText
                )
            }
        }
    }
}
