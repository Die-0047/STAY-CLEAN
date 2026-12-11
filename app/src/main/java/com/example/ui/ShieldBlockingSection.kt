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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SlowMotionVideo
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
import com.example.shield.isScheduleActiveNow
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShieldBlockingSection(
    config: ShieldConfig,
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
    onSaveCustomSchedule: (CustomBlockingSchedule) -> Unit,
    onDeleteCustomSchedule: (String) -> Unit,
    onSetScheduleAlertsEnabled: (Boolean) -> Unit
) {
    val extras = LocalAspectColors.current
    var showAddLimitDialog by remember { mutableStateOf(false) }
    var showAddScheduleDialog by remember { mutableStateOf(false) }
    var websiteInput by remember { mutableStateOf("") }
    var keywordInput by remember { mutableStateOf("") }
    var lectureTopicInput by remember { mutableStateOf(lectureGuardState.chapterTopic.ifBlank { "" }) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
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
                            text = "Intercepts distracting URLs & search keywords in Chrome, Brave, Edge, Firefox & Samsung Internet",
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
                    config.blockedWebsites.forEach { domain ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = extras.roseAccent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, extras.roseAccent.copy(alpha = 0.4f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                            ) {
                                Text(
                                    text = domain,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = extras.roseAccent
                                )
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

                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Blocked Address-Bar Keywords",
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
                    config.blockedBrowserKeywords.forEach { kw ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = extras.amberAccent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.45f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                            ) {
                                Text(
                                    text = "#$kw",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = extras.amberAccent
                                )
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove keyword $kw",
                                    tint = extras.amberAccent,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { onRemoveBlockedKeyword(kw) }
                                )
                            }
                        }
                    }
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
