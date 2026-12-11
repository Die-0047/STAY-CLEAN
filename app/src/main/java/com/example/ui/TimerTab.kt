package com.example.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.AssignmentTurnedIn
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CustomDailyReminder
import com.example.data.DevicePreferences
import com.example.data.SoundOption
import com.example.data.StudyStamp
import com.example.data.TimerPreset
import com.example.data.formatTimerMMSS
import com.example.timer.AmbientSoundscape
import com.example.timer.AmbientSoundscapePlayer
import com.example.timer.FocusTimerState
import com.example.timer.SoundAlertPlayer
import com.example.timer.TimerPhase
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimerTab(
    timerState: FocusTimerState,
    eyeRestEnabled: Boolean,
    devicePrefs: DevicePreferences,
    onSelectPreset: (TimerPreset) -> Unit,
    onStartOrPause: () -> Unit,
    onReset: () -> Unit,
    onToggleEyeRest: () -> Unit,
    onSelectSound: (String) -> Unit,
    onAddCustomSound: (id: String, title: String, uri: String) -> Unit,
    onRemoveCustomSound: (String) -> Unit,
    onToggle6PmReminder: (Boolean) -> Unit,
    onToggle8PmReminder: (Boolean) -> Unit,
    onAddCustomDailyReminder: (title: String, message: String, hour24: Int, minute: Int) -> Unit,
    onToggleCustomDailyReminder: (id: String, enabled: Boolean) -> Unit,
    onDeleteCustomDailyReminder: (id: String) -> Unit,
    onTestCustomDailyReminder: (CustomDailyReminder) -> Unit,
    onToggleKeepAlive: (Boolean) -> Unit,
    onToggleAutoStartOnBoot: (Boolean) -> Unit,
    onToggleScheduleTransitionAlerts: (Boolean) -> Unit,
    onTestScheduleTransitionAlert: () -> Unit,
    onSelectAmbientSoundscape: (String) -> Unit,
    onTestSoundAlert: () -> Unit,
    studyStamps: List<StudyStamp> = emptyList(),
    habitStreakDays: Long = 0L,
    hasTodayReflection: Boolean = false,
    onSnapStudyStamp: () -> Unit = {},
    onOpenStampBook: () -> Unit = {},
    onOpenReflection: (() -> Unit)? = null,
    onTriggerPanicLock: () -> Unit = {},
    onOpenBoardSimulator: () -> Unit = {}
) {
    val context = LocalContext.current
    val extras = LocalAspectColors.current
    var showAddReminderDialog by remember { mutableStateOf(false) }

    // Zero-permission Storage Access Framework Audio Picker (Google Play policy compliant)
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Some providers grant temporary read access without persistable flag
            }
            val displayName = resolveAudioFileName(context, uri)
            val id = "custom_${UUID.randomUUID().toString().replace("-", "").take(10)}"
            onAddCustomSound(id, displayName, uri.toString())
        }
    }

    val animatedProgress by animateFloatAsState(
        targetValue = timerState.progress,
        label = "timerRingProgress"
    )

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1-Tap Panic Lock Rescue + 3-Hr CBSE Board Paper Simulator Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onTriggerPanicLock,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = extras.roseAccent,
                    contentColor = Slate950
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("timer_panic_lock_button")
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Panic Lock 30m",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedButton(
                onClick = onOpenBoardSimulator,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.2.dp, extras.amberAccent.copy(alpha = 0.7f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("timer_board_simulator_button")
            ) {
                Icon(
                    imageVector = Icons.Default.AssignmentTurnedIn,
                    contentDescription = null,
                    tint = extras.amberAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "3-Hr Board Exam",
                    style = MaterialTheme.typography.labelLarge,
                    color = extras.amberAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Main Focus Timer Card
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            activeGlow = timerState.running,
            contentPadding = PaddingValues(18.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TimerPreset.entries.forEach { preset ->
                        val selected = timerState.preset == preset
                        Surface(
                            onClick = { onSelectPreset(preset) },
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) extras.cyanAccent.copy(alpha = 0.2f) else extras.inputSurface,
                            border = BorderStroke(
                                1.dp,
                                if (selected) extras.cyanAccent else extras.glassBorder
                            ),
                            modifier = Modifier.testTag("timer_preset_${preset.id}")
                        ) {
                            Text(
                                text = preset.chipLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) extras.cyanAccent else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                // Circular Progress Ring + Tabular Countdown
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(216.dp)
                ) {
                    val trackColor = extras.glassBorder
                    val activeColor = if (timerState.phase == TimerPhase.WORK) extras.cyanAccent else extras.amberAccent
                    Canvas(modifier = Modifier.size(204.dp)) {
                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = activeColor,
                            startAngle = -90f,
                            sweepAngle = 360f * animatedProgress,
                            useCenter = false,
                            style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) {
                        Text(
                            text = if (timerState.phase == TimerPhase.WORK) {
                                timerState.preset.phaseLabel.uppercase()
                            } else {
                                "BREAK / BLIND RECALL"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.amberAccent,
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = formatTimerMMSS(timerState.secondsLeft),
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("timer_display_text")
                        )
                    }
                }

                Text(
                    text = timerState.preset.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText,
                    textAlign = TextAlign.Center
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onStartOrPause,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.cyanAccent,
                            contentColor = Slate950
                        ),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                        modifier = Modifier.testTag("timer_start_pause_button")
                    ) {
                        Icon(
                            imageVector = if (timerState.running) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (timerState.running) "Pause" else "Start",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    OutlinedButton(
                        onClick = onReset,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                        modifier = Modifier.testTag("timer_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Reset", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Study Stamp Book & Quick Snap Card
        StudyStampEntryCard(
            stamps = studyStamps,
            habitStreakDays = habitStreakDays,
            hasTodayReflection = hasTodayReflection,
            onSnapStamp = onSnapStudyStamp,
            onOpenStampBook = onOpenStampBook,
            onOpenReflection = onOpenReflection,
            testTagPrefix = "timer_stamp"
        )

        // Ambient Focus Soundscape Card (Soft Rain, Brown Noise, Study Hum)
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ambient_soundscape_card")
        ) {
            val activeScape = AmbientSoundscape.fromId(devicePrefs.ambientSoundscapeId)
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
                            imageVector = Icons.Default.Spa,
                            contentDescription = null,
                            tint = extras.emeraldAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "Ambient Focus Soundscape",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Auto-plays during Focus work blocks & stops for break alerts",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.mutedText
                            )
                        }
                    }
                    Row {
                        IconButton(
                            onClick = { AmbientSoundscapePlayer.start(activeScape) },
                            enabled = activeScape != AmbientSoundscape.OFF,
                            modifier = Modifier.testTag("preview_ambient_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.VolumeUp,
                                contentDescription = "Preview ambient soundscape",
                                tint = if (activeScape != AmbientSoundscape.OFF) extras.emeraldAccent else extras.mutedText
                            )
                        }
                        IconButton(
                            onClick = { AmbientSoundscapePlayer.stop() },
                            modifier = Modifier.testTag("stop_ambient_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Stop,
                                contentDescription = "Stop ambient soundscape",
                                tint = extras.mutedText
                            )
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AmbientSoundscape.entries.forEach { scape ->
                        val selected = activeScape == scape
                        Surface(
                            onClick = { onSelectAmbientSoundscape(scape.id) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) extras.emeraldAccent.copy(alpha = 0.2f) else extras.inputSurface,
                            border = BorderStroke(
                                1.dp,
                                if (selected) extras.emeraldAccent else extras.glassBorder
                            ),
                            modifier = Modifier.testTag("ambient_chip_${scape.id}")
                        ) {
                            Text(
                                text = scape.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) extras.emeraldAccent else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        // Focus Completion Sound Picker Card
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = extras.amberAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "Focus Completion Sound",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Plays on lock screen when focus finishes",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.mutedText
                            )
                        }
                    }

                    IconButton(
                        onClick = { SoundAlertPlayer.stop() },
                        modifier = Modifier.testTag("stop_sound_preview_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = "Stop sound",
                            tint = extras.mutedText
                        )
                    }
                }

                devicePrefs.allSounds().forEach { sound ->
                    SoundOptionRow(
                        sound = sound,
                        selected = devicePrefs.selectedSoundId == sound.id,
                        onSelect = { onSelectSound(sound.id) },
                        onPreview = {
                            SoundAlertPlayer.playSound(context, sound, vibrate = false)
                        },
                        onDelete = if (sound.custom) {
                            { onRemoveCustomSound(sound.id) }
                        } else null
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_phone_sound_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = extras.cyanAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Add Sound from Phone",
                            style = MaterialTheme.typography.labelLarge,
                            color = extras.cyanAccent
                        )
                    }

                    Button(
                        onClick = onTestSoundAlert,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.amberAccent,
                            contentColor = Slate950
                        ),
                        modifier = Modifier.testTag("test_chime_button")
                    ) {
                        Text("Test Alert", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Eye-Rest & Native Daily Reminders Card
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.RemoveRedEye,
                            contentDescription = null,
                            tint = extras.cyanAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "20-20-20 Eye-Rest Ping",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Pings every 25 min during active study sessions",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.mutedText
                            )
                        }
                    }
                    Switch(
                        checked = eyeRestEnabled,
                        onCheckedChange = { onToggleEyeRest() },
                        colors = SwitchDefaults.colors(checkedTrackColor = extras.cyanAccent),
                        modifier = Modifier.testTag("eye_rest_switch")
                    )
                }

                HorizontalDivider(color = extras.glassBorder)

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
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = extras.amberAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Native Daily Notifications",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    OutlinedButton(
                        onClick = { showAddReminderDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("add_custom_daily_reminder_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = extras.amberAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Add",
                            style = MaterialTheme.typography.labelMedium,
                            color = extras.amberAccent
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "6:00 PM \u2014 No-Screen Hour",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Daily offline reminder to rest eyes before revision",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }
                    Switch(
                        checked = devicePrefs.reminder6PmEnabled,
                        onCheckedChange = onToggle6PmReminder,
                        colors = SwitchDefaults.colors(checkedTrackColor = extras.amberAccent),
                        modifier = Modifier.testTag("reminder_6pm_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "8:00 PM \u2014 Workout & Boxing",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Daily reminder with 7m knee warm-up cue",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }
                    Switch(
                        checked = devicePrefs.reminder8PmEnabled,
                        onCheckedChange = onToggle8PmReminder,
                        colors = SwitchDefaults.colors(checkedTrackColor = extras.amberAccent),
                        modifier = Modifier.testTag("reminder_8pm_switch")
                    )
                }

                if (devicePrefs.customDailyReminders.isNotEmpty()) {
                    HorizontalDivider(color = extras.glassBorder)
                    Text(
                        text = "Custom Daily Reminders (${devicePrefs.customDailyReminders.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = extras.amberAccent,
                        fontWeight = FontWeight.Bold
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        devicePrefs.customDailyReminders.forEach { reminder ->
                            CustomDailyReminderRow(
                                reminder = reminder,
                                onToggle = { enabled -> onToggleCustomDailyReminder(reminder.id, enabled) },
                                onTest = { onTestCustomDailyReminder(reminder) },
                                onDelete = { onDeleteCustomDailyReminder(reminder.id) }
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Tap + Add to schedule unlimited extra native daily notifications with your chosen alert sound.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText
                    )
                }
            }
        }

        BackgroundProtectionCard(
            keepAliveEnabled = devicePrefs.keepAliveEnabled,
            autoStartOnBootEnabled = devicePrefs.autoStartOnBootEnabled,
            scheduleTransitionAlertsEnabled = devicePrefs.scheduleTransitionAlertsEnabled,
            onToggleKeepAlive = onToggleKeepAlive,
            onToggleAutoStartOnBoot = onToggleAutoStartOnBoot,
            onToggleScheduleTransitionAlerts = onToggleScheduleTransitionAlerts,
            onTestScheduleTransitionAlert = onTestScheduleTransitionAlert
        )
    }

    if (showAddReminderDialog) {
        AddCustomDailyReminderDialog(
            onDismiss = { showAddReminderDialog = false },
            onSave = { title, message, h, m ->
                onAddCustomDailyReminder(title, message, h, m)
            }
        )
    }
}

@Composable
private fun SoundOptionRow(
    sound: SoundOption,
    selected: Boolean,
    onSelect: () -> Unit,
    onPreview: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val extras = LocalAspectColors.current
    Surface(
        onClick = onSelect,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) extras.cyanAccent.copy(alpha = 0.14f) else extras.inputSurface,
        border = BorderStroke(
            1.dp,
            if (selected) extras.cyanAccent.copy(alpha = 0.7f) else extras.glassBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sound_option_${sound.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                contentDescription = if (selected) "Selected" else "Not selected",
                tint = if (selected) extras.cyanAccent else extras.mutedText,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = sound.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onPreview,
                modifier = Modifier.testTag("preview_sound_${sound.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.VolumeUp,
                    contentDescription = "Preview ${sound.title}",
                    tint = extras.amberAccent,
                    modifier = Modifier.size(20.dp)
                )
            }
            if (onDelete != null) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_sound_${sound.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Remove ${sound.title}",
                        tint = extras.roseAccent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

private fun resolveAudioFileName(context: Context, uri: Uri): String {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val raw = cursor.getString(0) ?: "Custom Audio"
                    raw.substringBeforeLast(".").ifBlank { raw }
                } else {
                    "Custom Audio"
                }
            } ?: "Custom Audio"
    } catch (_: Exception) {
        "Custom Audio"
    }
}
