package com.example.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Shield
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
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CustomDailyReminder
import com.example.data.format12h
import com.example.data.isValidHHmm
import com.example.reminders.AspectKeepAliveService
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950

@Composable
fun BackgroundProtectionCard(
    keepAliveEnabled: Boolean,
    autoStartOnBootEnabled: Boolean,
    scheduleTransitionAlertsEnabled: Boolean,
    onToggleKeepAlive: (Boolean) -> Unit,
    onToggleAutoStartOnBoot: (Boolean) -> Unit,
    onToggleScheduleTransitionAlerts: (Boolean) -> Unit,
    onTestScheduleTransitionAlert: () -> Unit,
    modifier: Modifier = Modifier,
    showBatteryRow: Boolean = true
) {
    val context = LocalContext.current
    val extras = LocalAspectColors.current
    val isServiceRunning by AspectKeepAliveService.isRunning.collectAsStateWithLifecycle()
    var isUnrestrictedBattery by remember { mutableStateOf(checkIgnoringBatteryOptimizations(context)) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        isUnrestrictedBattery = checkIgnoringBatteryOptimizations(context)
    }

    val openBatterySettings = {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        } else {
            Intent(Settings.ACTION_SETTINGS)
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
        Unit
    }

    GlassCard(
        activeGlow = keepAliveEnabled && isServiceRunning,
        modifier = modifier
            .fillMaxWidth()
            .testTag("background_protection_card")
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
                        imageVector = Icons.Default.PowerSettingsNew,
                        contentDescription = null,
                        tint = if (keepAliveEnabled) extras.emeraldAccent else extras.amberAccent,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Persistent Foreground Service",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Keeps timers, streaks, schedule alerts & Shield alive when swiped away",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }
                }

                val badgeColor = if (keepAliveEnabled && isServiceRunning) {
                    extras.emeraldAccent
                } else if (keepAliveEnabled) {
                    extras.cyanAccent
                } else {
                    extras.amberAccent
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = badgeColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = when {
                            keepAliveEnabled && isServiceRunning -> "ACTIVE"
                            keepAliveEnabled -> "ARMED"
                            else -> "PAUSED"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Keep Running in Background",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Auto-restarts if removed from recent apps so every feature keeps working",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText
                    )
                }
                Switch(
                    checked = keepAliveEnabled,
                    onCheckedChange = onToggleKeepAlive,
                    colors = SwitchDefaults.colors(checkedTrackColor = extras.emeraldAccent),
                    modifier = Modifier.testTag("keep_alive_switch")
                )
            }

            HorizontalDivider(color = extras.glassBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Auto-Start on Phone Power On",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Automatically turns protection & daily notifications back on after reboot",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText
                    )
                }
                Switch(
                    checked = autoStartOnBootEnabled,
                    onCheckedChange = onToggleAutoStartOnBoot,
                    colors = SwitchDefaults.colors(checkedTrackColor = extras.cyanAccent),
                    modifier = Modifier.testTag("auto_start_boot_switch")
                )
            }

            HorizontalDivider(color = extras.glassBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Notify on Every Schedule Change",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Notifies with sound every time your daily schedule switches to the next work or break block",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onTestScheduleTransitionAlert,
                        modifier = Modifier.testTag("test_schedule_transition_alert_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = "Test schedule change notification",
                            tint = extras.amberAccent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Switch(
                        checked = scheduleTransitionAlertsEnabled,
                        onCheckedChange = onToggleScheduleTransitionAlerts,
                        colors = SwitchDefaults.colors(checkedTrackColor = extras.amberAccent),
                        modifier = Modifier.testTag("schedule_transition_alerts_switch")
                    )
                }
            }

            if (showBatteryRow) {
                HorizontalDivider(color = extras.glassBorder)

                Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.BatteryChargingFull,
                        contentDescription = null,
                        tint = if (isUnrestrictedBattery) extras.emeraldAccent else extras.amberAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = if (isUnrestrictedBattery) {
                                "Battery: Unrestricted"
                            } else {
                                "Prevent OEM Background Kill"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isUnrestrictedBattery) {
                                "Android won't pause Aspect Tracker in deep sleep"
                            } else {
                                "Set Aspect Tracker to Unrestricted in Battery settings"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }
                }

                OutlinedButton(
                    onClick = openBatterySettings,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isUnrestrictedBattery) extras.emeraldAccent.copy(alpha = 0.5f)
                        else extras.amberAccent.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier.testTag("battery_optimization_button")
                ) {
                    Text(
                        text = if (isUnrestrictedBattery) "Manage" else "Allow",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isUnrestrictedBattery) extras.emeraldAccent else extras.amberAccent
                    )
                }
            }
            }
        }
    }
}

@Composable
fun CustomDailyReminderRow(
    reminder: CustomDailyReminder,
    onToggle: (Boolean) -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit
) {
    val extras = LocalAspectColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = extras.inputSurface,
        border = BorderStroke(
            1.dp,
            if (reminder.enabled) extras.amberAccent.copy(alpha = 0.4f) else extras.glassBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("custom_reminder_row_${reminder.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = extras.amberAccent.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = format12h(reminder.time24h()),
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.amberAccent,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = reminder.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (reminder.message.isNotBlank()) {
                    Text(
                        text = reminder.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onTest,
                modifier = Modifier.testTag("test_custom_reminder_${reminder.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = "Test ${reminder.title} notification",
                    tint = extras.cyanAccent,
                    modifier = Modifier.size(19.dp)
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_custom_reminder_${reminder.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete ${reminder.title}",
                    tint = extras.roseAccent,
                    modifier = Modifier.size(19.dp)
                )
            }

            Switch(
                checked = reminder.enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(checkedTrackColor = extras.amberAccent),
                modifier = Modifier.testTag("toggle_custom_reminder_${reminder.id}")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddCustomDailyReminderDialog(
    onDismiss: () -> Unit,
    onSave: (title: String, message: String, hour24: Int, minute: Int) -> Unit
) {
    val extras = LocalAspectColors.current
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var timeInput by remember { mutableStateOf("07:30") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val quickTimes = listOf("06:30", "07:30", "14:00", "21:30", "22:30")

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.NotificationsActive,
                contentDescription = null,
                tint = extras.amberAccent,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = "Add Daily Notification",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        errorText = null
                    },
                    label = { Text("Notification Title") },
                    placeholder = { Text("e.g., Morning Formula Recall") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_reminder_title_input")
                )

                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("Message (Optional)") },
                    placeholder = { Text("e.g., Review key notes before starting") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_reminder_message_input")
                )

                OutlinedTextField(
                    value = timeInput,
                    onValueChange = {
                        timeInput = it.trim()
                        errorText = null
                    },
                    label = { Text("Daily Time (24h HH:mm)") },
                    supportingText = {
                        Text(
                            text = if (isValidHHmm(timeInput)) {
                                "Repeats every day at ${format12h(timeInput)}"
                            } else {
                                "Use 24-hour format like 07:30 or 21:15"
                            },
                            color = if (isValidHHmm(timeInput)) extras.cyanAccent else extras.mutedText
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_reminder_time_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    quickTimes.forEach { preset ->
                        val selected = timeInput == preset
                        Surface(
                            onClick = {
                                timeInput = preset
                                errorText = null
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) extras.amberAccent.copy(alpha = 0.22f) else extras.inputSurface,
                            border = BorderStroke(
                                1.dp,
                                if (selected) extras.amberAccent else extras.glassBorder
                            )
                        ) {
                            Text(
                                text = format12h(preset),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) extras.amberAccent else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.labelMedium,
                        color = extras.roseAccent
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedTitle = title.trim()
                    if (trimmedTitle.isEmpty()) {
                        errorText = "Enter a notification title."
                        return@Button
                    }
                    if (!isValidHHmm(timeInput)) {
                        errorText = "Enter a valid 24h time (e.g., 07:30 or 22:15)."
                        return@Button
                    }
                    val parts = timeInput.split(":")
                    val h = parts[0].toInt()
                    val m = parts[1].toInt()
                    onSave(trimmedTitle, message.trim(), h, m)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = extras.amberAccent,
                    contentColor = Slate950
                ),
                modifier = Modifier.testTag("save_custom_reminder_button")
            ) {
                Text("Save Daily Alert")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun checkIgnoringBatteryOptimizations(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
    return runCatching {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        pm.isIgnoringBatteryOptimizations(context.packageName)
    }.getOrDefault(false)
}
