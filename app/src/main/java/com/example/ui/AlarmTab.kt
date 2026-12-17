package com.example.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.MorningBriefingUiState
import com.example.alarm.AlarmScheduler
import com.example.alarm.AlarmWakeStats
import com.example.alarm.RiseAlarm
import com.example.alarm.SleepGoalConfig
import com.example.alarm.WakeMissionType
import com.example.alarm.computeSleepCycleSuggestions
import com.example.alarm.formatAlarmDigitsOnly
import com.example.alarm.formatAlarmTime12h
import com.example.alarm.formatTimeUntilAlarm
import com.example.sleep.SLEEP_AUDIO_TRACKS
import com.example.sleep.SleepAudioState
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AlarmSubTab(val label: String) {
    ALARMS("Wake Gate"),
    SLEEP("Night Drift"),
    MORNING("First Light")
}

@Composable
fun AlarmTab(
    alarms: List<RiseAlarm>,
    sleepGoal: SleepGoalConfig,
    wakeStats: AlarmWakeStats,
    sleepAudioState: SleepAudioState,
    exactAlarmAllowed: Boolean,
    clockTickMs: Long,
    morningBriefingState: MorningBriefingUiState,
    onCreateAlarm: () -> Unit,
    onEditAlarm: (RiseAlarm) -> Unit,
    onToggleAlarm: (String, Boolean) -> Unit,
    onDeleteAlarm: (String) -> Unit,
    onTestMission: (RiseAlarm) -> Unit,
    onQuickPowerNap: () -> Unit,
    onUpdateSleepGoal: (SleepGoalConfig, Boolean, String) -> Unit,
    onStartSleepSound: (String, Int) -> Unit,
    onStopSleepSound: () -> Unit,
    onGenerateMorningBriefing: () -> Unit
) {
    val extras = LocalAspectColors.current
    val context = LocalContext.current
    var subTab by remember { mutableStateOf(AlarmSubTab.ALARMS) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("alarm_tab_root"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 3-Way Sub-Tab Pill Switcher (Alarms | Sleep | Morning)
        Surface(
            shape = RoundedCornerShape(16.dp),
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
                AlarmSubTab.entries.forEach { tab ->
                    val selected = subTab == tab
                    Surface(
                        onClick = { subTab = tab },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) extras.cyanAccent else extras.inputSurface.copy(alpha = 0f),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("alarm_subtab_${tab.name.lowercase()}")
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = when (tab) {
                                    AlarmSubTab.ALARMS -> Icons.Default.Alarm
                                    AlarmSubTab.SLEEP -> Icons.Default.Bedtime
                                    AlarmSubTab.MORNING -> Icons.Default.WbSunny
                                },
                                contentDescription = null,
                                tint = if (selected) Slate950 else extras.mutedText,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Slate950 else extras.mutedText
                            )
                        }
                    }
                }
            }
        }

        when (subTab) {
            AlarmSubTab.ALARMS -> {
                // Exact Alarm permission banner on Android 12+
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !exactAlarmAllowed) {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = extras.amberAccent
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Allow Exact Alarms for Punctual Wake-Ups",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = extras.amberAccent
                                )
                                Text(
                                    text = "Android 12+ delays background alarms unless Alarms & Reminders access is enabled.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.mutedText
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                    runCatching { context.startActivity(intent) }
                                },
                                border = BorderStroke(1.dp, extras.amberAccent),
                                modifier = Modifier.testTag("grant_exact_alarm_btn")
                            ) {
                                Text("Allow", color = extras.amberAccent)
                            }
                        }
                    }
                }

                // Hero Next Alarm Card
                val nextPair = remember(alarms, clockTickMs) {
                    AlarmScheduler.findNextEnabledAlarm(alarms, clockTickMs)
                }
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("next_alarm_hero_card"),
                    activeGlow = nextPair != null,
                    contentPadding = PaddingValues(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "RISEQUEST ALARM ENGINE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.cyanAccent,
                                    fontWeight = FontWeight.Bold
                                )
                                if (nextPair != null) {
                                    val (nextAlarm, triggerMs) = nextPair
                                    Text(
                                        text = "Rings in ${formatTimeUntilAlarm(triggerMs, clockTickMs)}",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "${formatAlarmTime12h(nextAlarm.hour24, nextAlarm.minute)} • ${nextAlarm.label} • ${nextAlarm.missionType.title}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = extras.mutedText,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else {
                                    Text(
                                        text = "No Active Alarm",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "Enable an alarm below or start a 20m Power Nap with Shake Wake.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = extras.mutedText
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = extras.amberAccent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.4f))
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LocalFireDepartment,
                                        contentDescription = null,
                                        tint = extras.amberAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "${wakeStats.wakeStreakDays}d",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = extras.amberAccent
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onCreateAlarm,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = extras.cyanAccent,
                                    contentColor = Slate950
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .testTag("add_alarm_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("New Alarm", fontWeight = FontWeight.ExtraBold)
                            }

                            OutlinedButton(
                                onClick = onQuickPowerNap,
                                border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.55f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("power_nap_20m_button")
                            ) {
                                Icon(
                                    Icons.Default.Bolt,
                                    contentDescription = null,
                                    tint = extras.amberAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("20m Nap", color = extras.amberAccent, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Alarms List
                if (alarms.isEmpty()) {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No alarms added yet. Tap 'New Alarm' above to create your first mission-locked wake alarm.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = extras.mutedText
                        )
                    }
                } else {
                    alarms.forEach { alarm ->
                        RiseAlarmCard(
                            alarm = alarm,
                            onEdit = { onEditAlarm(alarm) },
                            onToggle = { enabled -> onToggleAlarm(alarm.id, enabled) },
                            onDelete = { onDeleteAlarm(alarm.id) },
                            onTestMission = { onTestMission(alarm) }
                        )
                    }
                }
            }

            AlarmSubTab.SLEEP -> {
                SleepTabSection(
                    sleepGoal = sleepGoal,
                    sleepAudioState = sleepAudioState,
                    onUpdateSleepGoal = onUpdateSleepGoal,
                    onStartSleepSound = onStartSleepSound,
                    onStopSleepSound = onStopSleepSound
                )
            }

            AlarmSubTab.MORNING -> {
                MorningTabSection(
                    wakeStats = wakeStats,
                    morningBriefingState = morningBriefingState,
                    onGenerateMorningBriefing = onGenerateMorningBriefing
                )
            }
        }
    }
}

@Composable
private fun RiseAlarmCard(
    alarm: RiseAlarm,
    onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onTestMission: () -> Unit
) {
    val extras = LocalAspectColors.current
    val (digits, amPm) = formatAlarmDigitsOnly(alarm.hour24, alarm.minute)

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("alarm_card_${alarm.id}"),
        activeGlow = alarm.enabled,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = digits,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Black,
                        color = if (alarm.enabled) MaterialTheme.colorScheme.onSurface else extras.mutedText
                    )
                    Text(
                        text = amPm,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (alarm.enabled) extras.cyanAccent else extras.mutedText,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }

                Switch(
                    checked = alarm.enabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("alarm_switch_${alarm.id}")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = alarm.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = alarm.repeatSummary(),
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.mutedText
                    )
                }
            }

            // Mission badge + Quick Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = extras.cyanAccent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.35f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = missionIcon(alarm.missionType),
                            contentDescription = null,
                            tint = extras.cyanAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        val diffTag = if (alarm.missionType != WakeMissionType.NONE &&
                            alarm.missionType != WakeMissionType.PHOTO_DESK
                        ) {
                            " • ${alarm.difficulty.label}"
                        } else {
                            ""
                        }
                        Text(
                            text = "${alarm.missionType.title}$diffTag",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.cyanAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = onTestMission,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.55f)),
                        modifier = Modifier.testTag("alarm_test_btn_${alarm.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = extras.amberAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text("Test", style = MaterialTheme.typography.labelSmall, color = extras.amberAccent)
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("alarm_edit_btn_${alarm.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit alarm ${alarm.label}"
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("alarm_delete_btn_${alarm.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete alarm ${alarm.label}",
                            tint = extras.roseAccent
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SleepTabSection(
    sleepGoal: SleepGoalConfig,
    sleepAudioState: SleepAudioState,
    onUpdateSleepGoal: (SleepGoalConfig, Boolean, String) -> Unit,
    onStartSleepSound: (String, Int) -> Unit,
    onStopSleepSound: () -> Unit
) {
    val extras = LocalAspectColors.current
    var selectedMinutes by remember(sleepGoal.sleepTimerMinutes) {
        mutableIntStateOf(sleepGoal.sleepTimerMinutes)
    }

    val cycleSuggestions = remember(sleepGoal.wakeHour24, sleepGoal.wakeMinute) {
        computeSleepCycleSuggestions(sleepGoal.wakeHour24, sleepGoal.wakeMinute)
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // REM Sleep Cycle Planner
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            activeGlow = sleepGoal.bedtimeReminderEnabled,
            contentPadding = PaddingValues(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "REM Sleep Cycle Calculator",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Pick your wake-up time to align 90-min sleep cycles (+15m fall-asleep buffer)",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.mutedText
                        )
                    }
                }

                // Target Wake Stepper
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = extras.inputSurface,
                    border = BorderStroke(1.dp, extras.glassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Target Wake-Up",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.mutedText
                            )
                            Text(
                                text = formatAlarmTime12h(sleepGoal.wakeHour24, sleepGoal.wakeMinute),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Black,
                                color = extras.cyanAccent
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val total = (sleepGoal.wakeHour24 * 60 + sleepGoal.wakeMinute - 15 + 1440) % 1440
                                    onUpdateSleepGoal(
                                        sleepGoal.copy(wakeHour24 = total / 60, wakeMinute = total % 60),
                                        false,
                                        ""
                                    )
                                },
                                modifier = Modifier.testTag("sleep_wake_minus_btn")
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "15 minutes earlier")
                            }
                            Text("15m", style = MaterialTheme.typography.labelSmall, color = extras.mutedText)
                            IconButton(
                                onClick = {
                                    val total = (sleepGoal.wakeHour24 * 60 + sleepGoal.wakeMinute + 15) % 1440
                                    onUpdateSleepGoal(
                                        sleepGoal.copy(wakeHour24 = total / 60, wakeMinute = total % 60),
                                        false,
                                        ""
                                    )
                                },
                                modifier = Modifier.testTag("sleep_wake_plus_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "15 minutes later")
                            }
                        }
                    }
                }

                // Cycle cards
                cycleSuggestions.forEach { cycle ->
                    val isSelectedBedtime =
                        sleepGoal.bedtimeHour24 == cycle.bedtimeHour24 && sleepGoal.bedtimeMinute == cycle.bedtimeMinute
                    Surface(
                        onClick = {
                            val bedTimeFormatted = formatAlarmTime12h(cycle.bedtimeHour24, cycle.bedtimeMinute)
                            onUpdateSleepGoal(
                                sleepGoal.copy(
                                    bedtimeHour24 = cycle.bedtimeHour24,
                                    bedtimeMinute = cycle.bedtimeMinute,
                                    bedtimeReminderEnabled = true
                                ),
                                true,
                                "Bedtime wind-down set for $bedTimeFormatted (${cycle.cycles} REM cycles)"
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelectedBedtime) extras.cyanAccent.copy(alpha = 0.14f) else extras.inputSurface,
                        border = BorderStroke(
                            if (isSelectedBedtime) 1.5.dp else 1.dp,
                            if (isSelectedBedtime) extras.cyanAccent else extras.glassBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sleep_cycle_${cycle.cycles}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = formatAlarmTime12h(cycle.bedtimeHour24, cycle.bedtimeMinute),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "${cycle.cycles} REM Cycles • ${cycle.durationHoursLabel} sleep",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.mutedText
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (cycle.cycles >= 5) extras.emeraldAccent.copy(alpha = 0.16f) else extras.amberAccent.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = if (isSelectedBedtime) "Active Bedtime" else cycle.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (cycle.cycles >= 5) extras.emeraldAccent else extras.amberAccent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Bedtime Notification Switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Bedtime Wind-Down Alert (${formatAlarmTime12h(sleepGoal.bedtimeHour24, sleepGoal.bedtimeMinute)})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Daily reminder notification so late scrolling never eats your sleep",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.mutedText
                        )
                    }
                    Switch(
                        checked = sleepGoal.bedtimeReminderEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateSleepGoal(
                                sleepGoal.copy(bedtimeReminderEnabled = enabled),
                                true,
                                if (enabled) "Bedtime reminder enabled" else "Bedtime reminder paused"
                            )
                        },
                        modifier = Modifier.testTag("bedtime_reminder_switch")
                    )
                }
            }
        }

        // Sleep Soundscapes Card
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sleep_soundscape_card"),
            activeGlow = sleepAudioState.isPlaying,
            contentPadding = PaddingValues(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = extras.cyanAccent
                        )
                        Column {
                            Text(
                                text = "Sleep Soundscapes & Auto-Stop",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Procedural rain, brown noise & delta hum generated locally",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.mutedText
                            )
                        }
                    }
                }

                // Timer chips
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    listOf(15, 30, 60).forEach { mins ->
                        FilterChip(
                            selected = selectedMinutes == mins,
                            onClick = { selectedMinutes = mins },
                            label = { Text("${mins}m timer") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = extras.cyanAccent.copy(alpha = 0.2f),
                                selectedLabelColor = extras.cyanAccent
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (sleepAudioState.isPlaying) {
                    val remM = sleepAudioState.remainingSeconds / 60
                    val remS = sleepAudioState.remainingSeconds % 60
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = extras.emeraldAccent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Playing • Auto-off in %d:%02d".format(Locale.US, remM, remS),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = extras.emeraldAccent,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                val trackName = SLEEP_AUDIO_TRACKS.firstOrNull { it.id == sleepAudioState.playingTrackId }?.title ?: "Soundscape"
                                Text(
                                    text = trackName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.mutedText
                                )
                            }
                            Button(
                                onClick = onStopSleepSound,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = extras.roseAccent,
                                    contentColor = Slate950
                                ),
                                modifier = Modifier.testTag("stop_sleep_sound_btn")
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Stop", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                SLEEP_AUDIO_TRACKS.forEach { track ->
                    val isThisPlaying = sleepAudioState.playingTrackId == track.id
                    Surface(
                        onClick = {
                            if (isThisPlaying) onStopSleepSound() else onStartSleepSound(track.id, selectedMinutes)
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isThisPlaying) extras.cyanAccent.copy(alpha = 0.14f) else extras.inputSurface,
                        border = BorderStroke(1.dp, if (isThisPlaying) extras.cyanAccent else extras.glassBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sleep_track_${track.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = track.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.mutedText
                                )
                            }
                            Icon(
                                imageVector = if (isThisPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = if (isThisPlaying) "Stop ${track.title}" else "Play ${track.title}",
                                tint = if (isThisPlaying) extras.roseAccent else extras.cyanAccent
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MorningTabSection(
    wakeStats: AlarmWakeStats,
    morningBriefingState: MorningBriefingUiState,
    onGenerateMorningBriefing: () -> Unit
) {
    val extras = LocalAspectColors.current

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Wake Stats Tiles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            listOf(
                Triple("Wake Streak", "${wakeStats.wakeStreakDays}d", extras.amberAccent),
                Triple("Missions Won", "${wakeStats.missionsClearedTotal}", extras.cyanAccent),
                Triple("Wake XP", "+${wakeStats.totalWakeXpEarned}", extras.emeraldAccent)
            ).forEach { (label, value, color) ->
                GlassCard(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = color
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.mutedText
                    )
                }
            }
        }

        // Gemini AI Morning Launch Briefing Card
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_morning_briefing_card"),
            activeGlow = morningBriefingState is MorningBriefingUiState.Success,
            contentPadding = PaddingValues(16.dp)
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
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = extras.amberAccent
                        )
                        Column {
                            Text(
                                text = "AI Morning Launch Briefing",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Personalized from your schedule, weak chapters & wake streak",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.mutedText
                            )
                        }
                    }
                }

                when (morningBriefingState) {
                    is MorningBriefingUiState.Idle -> {
                        Button(
                            onClick = onGenerateMorningBriefing,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = extras.cyanAccent,
                                contentColor = Slate950
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("generate_morning_briefing_btn")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Generate Morning Briefing", fontWeight = FontWeight.ExtraBold)
                        }
                    }

                    is MorningBriefingUiState.Loading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = extras.cyanAccent)
                            Text(
                                text = "Preparing your custom morning sprint plan...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = extras.mutedText
                            )
                        }
                    }

                    is MorningBriefingUiState.Error -> {
                        Text(
                            text = morningBriefingState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.roseAccent
                        )
                        OutlinedButton(
                            onClick = onGenerateMorningBriefing,
                            border = BorderStroke(1.dp, extras.roseAccent),
                            modifier = Modifier.testTag("retry_morning_briefing_btn")
                        ) {
                            Text("Retry Briefing", color = extras.roseAccent)
                        }
                    }

                    is MorningBriefingUiState.Success -> {
                        val b = morningBriefingState.result
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = extras.inputSurface,
                            border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Text(
                                    text = b.headline,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = extras.cyanAccent
                                )
                                Text(
                                    text = "First 20m Sprint: ${b.firstSprintPlan}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "Body & Focus Tip: ${b.energyTip}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extras.emeraldAccent
                                )
                                Text(
                                    text = "\"${b.dailyRallyLine}\"",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = extras.amberAccent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onGenerateMorningBriefing,
                            border = BorderStroke(1.dp, extras.glassBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("refresh_morning_briefing_btn")
                        ) {
                            Text("Refresh Briefing")
                        }
                    }
                }
            }
        }

        // Recent Wake-Up History
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Recent Mission Clears",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (wakeStats.recentWakeEvents.isEmpty()) {
                    Text(
                        text = "Complete a Wake-Up Mission when an alarm fires to build your morning streak log.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText
                    )
                } else {
                    val fmt = remember { SimpleDateFormat("MMM d • h:mm a", Locale.US) }
                    wakeStats.recentWakeEvents.take(6).forEach { ev ->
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
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = extras.emeraldAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column {
                                    Text(
                                        text = "${ev.alarmLabel} (${ev.missionTitle})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${fmt.format(Date(ev.timestampMs))} • Snoozes: ${ev.snoozedCount}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extras.mutedText
                                    )
                                }
                            }
                            Text(
                                text = "+${ev.xpEarned} XP",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = extras.amberAccent
                            )
                        }
                    }
                }
            }
        }
    }
}
