package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.alarm.MissionDifficulty
import com.example.alarm.RiseAlarm
import com.example.alarm.WakeMissionType
import com.example.alarm.formatAlarmDigitsOnly
import com.example.data.SoundOption
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import java.util.Calendar

private val EDITOR_WEEK_DAYS = listOf(
    Calendar.MONDAY to "M",
    Calendar.TUESDAY to "T",
    Calendar.WEDNESDAY to "W",
    Calendar.THURSDAY to "T",
    Calendar.FRIDAY to "F",
    Calendar.SATURDAY to "S",
    Calendar.SUNDAY to "S"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlarmEditorSheet(
    initialAlarm: RiseAlarm?,
    availableSounds: List<SoundOption>,
    onPreviewMission: (RiseAlarm) -> Unit,
    onSave: (RiseAlarm) -> Unit,
    onDismiss: () -> Unit
) {
    val extras = LocalAspectColors.current
    val base = remember(initialAlarm) { initialAlarm ?: RiseAlarm() }

    var hour24 by remember(base.id) { mutableIntStateOf(base.hour24) }
    var minute by remember(base.id) { mutableIntStateOf(base.minute) }
    var label by remember(base.id) { mutableStateOf(base.label) }
    var daysOfWeek by remember(base.id) { mutableStateOf(base.daysOfWeek) }
    var missionType by remember(base.id) { mutableStateOf(base.missionType) }
    var difficulty by remember(base.id) { mutableStateOf(base.difficulty) }
    var gentleRampSeconds by remember(base.id) { mutableIntStateOf(base.gentleRampSeconds) }
    var vibrate by remember(base.id) { mutableStateOf(base.vibrate) }
    var snoozeLimit by remember(base.id) { mutableIntStateOf(base.snoozeLimit) }
    var snoozeMinutes by remember(base.id) { mutableIntStateOf(base.snoozeMinutes) }
    var soundId by remember(base.id) {
        mutableStateOf(
            availableSounds.firstOrNull { it.id == base.soundId }?.id
                ?: availableSounds.firstOrNull()?.id
                ?: "mr_jane"
        )
    }

    fun buildCurrentAlarm(): RiseAlarm = base.copy(
        hour24 = hour24.coerceIn(0, 23),
        minute = minute.coerceIn(0, 59),
        label = label.trim().ifBlank { "Morning Wake Alarm" },
        enabled = true,
        daysOfWeek = daysOfWeek,
        missionType = missionType,
        difficulty = difficulty,
        gentleRampSeconds = gentleRampSeconds,
        vibrate = vibrate,
        snoozeLimit = snoozeLimit,
        snoozeMinutes = snoozeMinutes,
        soundId = soundId
    )

    val (digitsStr, amPmStr) = formatAlarmDigitsOnly(hour24, minute)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 580.dp)
                    .testTag("alarm_editor_dialog"),
                activeGlow = true,
                contentPadding = PaddingValues(18.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (initialAlarm == null) "New Wake-Up Alarm" else "Edit Alarm & Mission",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Pair a physical or brain mission to stop oversleeping",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.mutedText
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("alarm_editor_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close alarm editor"
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Time Stepper Card
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = extras.inputSurface,
                        border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = digitsStr,
                                    fontSize = 42.sp,
                                    fontWeight = FontWeight.Black,
                                    color = extras.cyanAccent
                                )
                                Surface(
                                    onClick = {
                                        hour24 = (hour24 + 12) % 24
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = extras.amberAccent.copy(alpha = 0.2f),
                                    border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.55f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("alarm_editor_ampm_toggle")
                                ) {
                                    Text(
                                        text = amPmStr,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = extras.amberAccent,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Hour steppers
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { hour24 = (hour24 + 23) % 24 },
                                        modifier = Modifier.testTag("alarm_hour_minus_btn")
                                    ) {
                                        Icon(Icons.Default.Remove, contentDescription = "Decrease hour")
                                    }
                                    Text("Hour", style = MaterialTheme.typography.labelMedium, color = extras.mutedText)
                                    IconButton(
                                        onClick = { hour24 = (hour24 + 1) % 24 },
                                        modifier = Modifier.testTag("alarm_hour_plus_btn")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Increase hour")
                                    }
                                }

                                // Minute steppers
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { minute = (minute + 55) % 60 },
                                        modifier = Modifier.testTag("alarm_min_minus_btn")
                                    ) {
                                        Icon(Icons.Default.Remove, contentDescription = "Decrease 5 minutes")
                                    }
                                    Text("5 Min", style = MaterialTheme.typography.labelMedium, color = extras.mutedText)
                                    IconButton(
                                        onClick = { minute = (minute + 5) % 60 },
                                        modifier = Modifier.testTag("alarm_min_plus_btn")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Increase 5 minutes")
                                    }
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                listOf(
                                    Triple("5:30 AM", 5, 30),
                                    Triple("6:00 AM", 6, 0),
                                    Triple("6:30 AM", 6, 30)
                                ).forEach { (chipLabel, h, m) ->
                                    val selected = hour24 == h && minute == m
                                    FilterChip(
                                        selected = selected,
                                        onClick = { hour24 = h; minute = m },
                                        label = { Text(chipLabel, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it.take(40) },
                        label = { Text("Alarm Label") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("alarm_label_input")
                    )

                    // Repeat schedule
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Repeat Days",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = daysOfWeek.isEmpty(),
                                    onClick = { daysOfWeek = emptySet() },
                                    label = { Text("Once", style = MaterialTheme.typography.labelSmall) }
                                )
                                FilterChip(
                                    selected = daysOfWeek == setOf(
                                        Calendar.MONDAY,
                                        Calendar.TUESDAY,
                                        Calendar.WEDNESDAY,
                                        Calendar.THURSDAY,
                                        Calendar.FRIDAY
                                    ),
                                    onClick = {
                                        daysOfWeek = setOf(
                                            Calendar.MONDAY,
                                            Calendar.TUESDAY,
                                            Calendar.WEDNESDAY,
                                            Calendar.THURSDAY,
                                            Calendar.FRIDAY
                                        )
                                    },
                                    label = { Text("Mon–Fri", style = MaterialTheme.typography.labelSmall) }
                                )
                                FilterChip(
                                    selected = daysOfWeek.size == 7,
                                    onClick = {
                                        daysOfWeek = setOf(
                                            Calendar.MONDAY,
                                            Calendar.TUESDAY,
                                            Calendar.WEDNESDAY,
                                            Calendar.THURSDAY,
                                            Calendar.FRIDAY,
                                            Calendar.SATURDAY,
                                            Calendar.SUNDAY
                                        )
                                    },
                                    label = { Text("Daily", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            EDITOR_WEEK_DAYS.forEach { (calDay, letter) ->
                                val active = calDay in daysOfWeek
                                Surface(
                                    shape = CircleShape,
                                    color = if (active) extras.cyanAccent else extras.inputSurface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (active) extras.cyanAccent else extras.glassBorder
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(38.dp)
                                        .clickable {
                                            daysOfWeek = if (active) daysOfWeek - calDay else daysOfWeek + calDay
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = letter,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (active) Slate950 else extras.mutedText
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Wake-Up Mission selector
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Wake-Up Mission (Dismiss Challenge)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        WakeMissionType.entries.forEach { type ->
                            val selected = missionType == type
                            Surface(
                                onClick = { missionType = type },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) extras.cyanAccent.copy(alpha = 0.14f) else extras.inputSurface,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) extras.cyanAccent else extras.glassBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("mission_option_${type.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = missionIcon(type),
                                        contentDescription = null,
                                        tint = if (selected) extras.cyanAccent else extras.mutedText,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = type.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = type.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = extras.mutedText
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = extras.amberAccent.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = "+${type.xpReward} XP",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = extras.amberAccent,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (missionType != WakeMissionType.NONE && missionType != WakeMissionType.PHOTO_DESK) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Mission Difficulty",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                MissionDifficulty.entries.forEach { diff ->
                                    FilterChip(
                                        selected = difficulty == diff,
                                        onClick = { difficulty = diff },
                                        label = { Text(diff.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = extras.cyanAccent.copy(alpha = 0.2f),
                                            selectedLabelColor = extras.cyanAccent
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // Sound & Snooze settings
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Alarm Sound & Gentle Wake",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            availableSounds.forEach { snd ->
                                FilterChip(
                                    selected = soundId == snd.id,
                                    onClick = { soundId = snd.id },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.MusicNote,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(snd.title, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        Text(
                            text = "Gentle Volume Ramp",
                            style = MaterialTheme.typography.labelMedium,
                            color = extras.mutedText
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0 to "Off", 15 to "15 sec", 30 to "30 sec").forEach { (secs, txt) ->
                                FilterChip(
                                    selected = gentleRampSeconds == secs,
                                    onClick = { gentleRampSeconds = secs },
                                    label = { Text(txt, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Vibrate with alarm", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = vibrate,
                                onCheckedChange = { vibrate = it },
                                modifier = Modifier.testTag("alarm_vibrate_switch")
                            )
                        }

                        Text(
                            text = "Snooze Limit & Interval",
                            style = MaterialTheme.typography.labelMedium,
                            color = extras.mutedText
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(0 to "No Snooze", 1 to "1×", 2 to "2×").forEach { (lim, txt) ->
                                FilterChip(
                                    selected = snoozeLimit == lim,
                                    onClick = { snoozeLimit = lim },
                                    label = { Text(txt, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                            if (snoozeLimit > 0) {
                                listOf(5, 10).forEach { mins ->
                                    FilterChip(
                                        selected = snoozeMinutes == mins,
                                        onClick = { snoozeMinutes = mins },
                                        label = { Text("${mins}m", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val built = buildCurrentAlarm()
                            onPreviewMission(built)
                        },
                        border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("alarm_editor_preview_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = extras.amberAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Preview", color = extras.amberAccent, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            onSave(buildCurrentAlarm())
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.cyanAccent,
                            contentColor = Slate950
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("alarm_editor_save_btn")
                    ) {
                        Text("Save Alarm", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

internal fun missionIcon(type: WakeMissionType): ImageVector = when (type) {
    WakeMissionType.NONE -> Icons.Default.NotificationsOff
    WakeMissionType.MATH -> Icons.Default.Calculate
    WakeMissionType.SHAKE_STEPS -> Icons.Default.Vibration
    WakeMissionType.MEMORY_GRID -> Icons.Default.GridView
    WakeMissionType.TYPING -> Icons.Default.Keyboard
    WakeMissionType.PHOTO_DESK -> Icons.Default.PhotoCamera
}
