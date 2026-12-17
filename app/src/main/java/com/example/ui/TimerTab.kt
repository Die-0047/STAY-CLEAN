package com.example.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.GraphicEq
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CustomDailyReminder
import com.example.data.DevicePreferences
import com.example.data.SoundOption
import com.example.data.StudyStamp
import com.example.data.TimerPreset
import androidx.compose.material.icons.filled.ScreenLockPortrait
import androidx.compose.material.icons.filled.Stars
import com.example.timer.AmbientSoundscape
import com.example.timer.AmbientSoundscapePlayer
import com.example.timer.FocusTimerState
import com.example.timer.PhoneDownDeskState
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
    onSetCustomDurationMinutes: (Int) -> Unit = {},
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
    onChangeAmbientVolume: (Float) -> Unit = {},
    onTestSoundAlert: () -> Unit,
    studyStamps: List<StudyStamp> = emptyList(),
    habitStreakDays: Long = 0L,
    hasTodayReflection: Boolean = false,
    onSnapStudyStamp: () -> Unit = {},
    onOpenStampBook: () -> Unit = {},
    onOpenReflection: (() -> Unit)? = null,
    onTriggerPanicLock: () -> Unit = {},
    onOpenBoardSimulator: () -> Unit = {},
    phoneDownDeskModeEnabled: Boolean = true,
    phoneDownState: PhoneDownDeskState = PhoneDownDeskState(),
    onTogglePhoneDownDeskMode: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val extras = LocalAspectColors.current
    val ambientPlayerState by AmbientSoundscapePlayer.state.collectAsStateWithLifecycle()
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

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Hold-to-Seal Panic Lock Rescue + 3-Hr CBSE Board Paper Simulator Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HoldToSealButton(
                label = "Panic Lock 30m",
                holdingPrompt = "Sealing Shield...",
                accentColor = extras.roseAccent,
                contentColor = Slate950,
                icon = Icons.Default.Lock,
                testTagName = "timer_panic_lock_button",
                onSealed = onTriggerPanicLock,
                modifier = Modifier.weight(1.1f)
            )

            OutlinedButton(
                onClick = onOpenBoardSimulator,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.2.dp, extras.amberAccent.copy(alpha = 0.7f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                modifier = Modifier
                    .weight(0.9f)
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

                // Interactive Rotary Brass / Neon Focus Dial (5–180m in 5m steps; locked live arc while running)
                RadialFocusDial(
                    timerState = timerState,
                    onDurationMinutesChanged = onSetCustomDurationMinutes
                )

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

        // Phone-Down Desk Mode (Golden 2x Stamp) Accelerometer Card
        GlassCard(
            activeGlow = phoneDownDeskModeEnabled && (phoneDownState.isFaceDown || phoneDownState.goldenSealEarned),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("phone_down_desk_mode_card")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            imageVector = if (phoneDownState.goldenSealEarned) Icons.Default.Stars else Icons.Default.ScreenLockPortrait,
                            contentDescription = null,
                            tint = extras.amberAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "Phone-Down Desk Mode (2x Gold Seal)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = when {
                                    !phoneDownDeskModeEnabled -> "Turn on to earn Golden Seal Study Stamps by flipping phone face-down"
                                    !phoneDownState.sensorAvailable -> "Accelerometer not available on this device"
                                    phoneDownState.goldenSealEarned -> "★ Golden 2x Seal unlocked for this block! (${phoneDownState.faceDownSeconds}s face-down)"
                                    phoneDownState.isFaceDown -> "Face-down detected (${phoneDownState.faceDownSeconds}s) • Keep studying!"
                                    phoneDownState.goldenBonusPaused -> "Golden bonus paused (picked up ${phoneDownState.pickupInterruptions}x) — place face-down to resume"
                                    timerState.running -> "Flip phone face-down on your desk for 30s+ to earn a Golden Seal!"
                                    else -> "Start timer & flip phone face-down on your desk for a Golden 2x Stamp"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (phoneDownState.goldenSealEarned || phoneDownState.isFaceDown) {
                                    extras.amberAccent
                                } else {
                                    extras.mutedText
                                }
                            )
                        }
                    }
                    Switch(
                        checked = phoneDownDeskModeEnabled,
                        onCheckedChange = onTogglePhoneDownDeskMode,
                        colors = SwitchDefaults.colors(checkedTrackColor = extras.amberAccent),
                        modifier = Modifier.testTag("phone_down_mode_switch")
                    )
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

        // Built-in Ambient Study Sound Generator (Lo-Fi Beats, White Noise, Soft Rain, Brown Noise, Study Hum)
        val activeScape = AmbientSoundscape.fromId(devicePrefs.ambientSoundscapeId)
        val isGeneratorPlaying = ambientPlayerState.isPlaying && ambientPlayerState.activeSoundscape != AmbientSoundscape.OFF
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ambient_soundscape_card"),
            activeGlow = isGeneratorPlaying
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                            imageVector = if (isGeneratorPlaying) Icons.Default.GraphicEq else Icons.Default.Spa,
                            contentDescription = null,
                            tint = extras.emeraldAccent,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Ambient Study Sound",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isGeneratorPlaying) {
                                        extras.emeraldAccent.copy(alpha = 0.20f)
                                    } else {
                                        extras.inputSurface
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (isGeneratorPlaying) extras.emeraldAccent.copy(alpha = 0.55f) else extras.glassBorder
                                    )
                                ) {
                                    Text(
                                        text = if (isGeneratorPlaying) {
                                            "LIVE • ${ambientPlayerState.activeSoundscape.label.uppercase()}"
                                        } else {
                                            "SYNTH READY"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isGeneratorPlaying) extras.emeraldAccent else extras.mutedText,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Built-in real-time Lo-Fi Beats & White Noise generator • auto-plays with Focus Timer",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.mutedText
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                if (isGeneratorPlaying) {
                                    AmbientSoundscapePlayer.stop()
                                } else {
                                    val target = if (activeScape == AmbientSoundscape.OFF) {
                                        onSelectAmbientSoundscape(AmbientSoundscape.LOFI_BEATS.id)
                                        AmbientSoundscape.LOFI_BEATS
                                    } else {
                                        activeScape
                                    }
                                    AmbientSoundscapePlayer.start(target, volume = devicePrefs.ambientVolume)
                                }
                            },
                            modifier = Modifier.testTag("preview_ambient_button")
                        ) {
                            Icon(
                                imageVector = if (isGeneratorPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isGeneratorPlaying) "Pause study sound" else "Play study sound",
                                tint = extras.emeraldAccent
                            )
                        }
                        if (isGeneratorPlaying) {
                            IconButton(
                                onClick = { AmbientSoundscapePlayer.stop() },
                                modifier = Modifier.testTag("stop_ambient_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Stop,
                                    contentDescription = "Stop study sound",
                                    tint = extras.roseAccent
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = isGeneratorPlaying) {
                    val eqTransition = rememberInfiniteTransition(label = "study_sound_eq")
                    val eqBar1 by eqTransition.animateFloat(
                        initialValue = 0.25f,
                        targetValue = 0.95f,
                        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
                        label = "eq1"
                    )
                    val eqBar2 by eqTransition.animateFloat(
                        initialValue = 0.85f,
                        targetValue = 0.30f,
                        animationSpec = infiniteRepeatable(tween(340), RepeatMode.Reverse),
                        label = "eq2"
                    )
                    val eqBar3 by eqTransition.animateFloat(
                        initialValue = 0.35f,
                        targetValue = 1.0f,
                        animationSpec = infiniteRepeatable(tween(510), RepeatMode.Reverse),
                        label = "eq3"
                    )
                    val eqBar4 by eqTransition.animateFloat(
                        initialValue = 0.70f,
                        targetValue = 0.20f,
                        animationSpec = infiniteRepeatable(tween(390), RepeatMode.Reverse),
                        label = "eq4"
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = extras.emeraldAccent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.height(18.dp)
                            ) {
                                listOf(eqBar1, eqBar2, eqBar3, eqBar4, eqBar2).forEach { frac ->
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .height((18f * frac).dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(extras.emeraldAccent)
                                    )
                                }
                            }
                            Text(
                                text = "Generating ${ambientPlayerState.activeSoundscape.label} (${ambientPlayerState.activeSoundscape.subtitle})",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.emeraldAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 10.dp)
                            )
                        }
                    }
                }

                // Sound Mode Grid (2 columns on compact screens)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AmbientSoundscape.entries.chunked(2).forEach { rowItems ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            rowItems.forEach { scape ->
                                val selected = activeScape == scape
                                Surface(
                                    onClick = { onSelectAmbientSoundscape(scape.id) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) extras.emeraldAccent.copy(alpha = 0.18f) else extras.inputSurface,
                                    border = BorderStroke(
                                        if (selected) 1.5.dp else 1.dp,
                                        if (selected) extras.emeraldAccent else extras.glassBorder
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ambient_chip_${scape.id}")
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = scape.label,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (selected) extras.emeraldAccent else MaterialTheme.colorScheme.onSurface,
                                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (scape.badge.isNotBlank()) {
                                                Text(
                                                    text = scape.badge,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (selected) extras.emeraldAccent else extras.mutedText,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        Text(
                                            text = scape.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = extras.mutedText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (rowItems.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                // Live Volume Slider
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extras.inputSurface,
                    border = BorderStroke(1.dp, extras.glassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VolumeUp,
                            contentDescription = "Generator Volume",
                            tint = extras.emeraldAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Slider(
                            value = devicePrefs.ambientVolume,
                            onValueChange = onChangeAmbientVolume,
                            valueRange = 0.05f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = extras.emeraldAccent,
                                activeTrackColor = extras.emeraldAccent,
                                inactiveTrackColor = extras.glassBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ambient_volume_slider")
                        )
                        Text(
                            text = "${(devicePrefs.ambientVolume * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = extras.emeraldAccent,
                            fontWeight = FontWeight.Bold
                        )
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
