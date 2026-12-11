package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.format12h
import com.example.data.isValidHHmm
import com.example.shield.FocusModeProfile
import com.example.shield.ProfileStrictness
import com.example.shield.ShieldConfig
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import java.util.UUID

/**
 * Custom Focus Mode Profiles (Study Mode, Board Exam Crunch, Morning Routine, Sleep Wind-Down,
 * plus custom user-created profiles) with 1-tap activation and optional auto-schedule windows.
 */
@Composable
fun FocusProfilesCard(
    config: ShieldConfig,
    onActivateProfile: (String?) -> Unit,
    onSaveProfile: (FocusModeProfile) -> Unit,
    onDeleteProfile: (String) -> Unit
) {
    val extras = LocalAspectColors.current
    val resolvedActive = config.resolveActiveFocusProfile()
    var showCreateDialog by remember { mutableStateOf(false) }

    GlassCard(
        activeGlow = resolvedActive != null,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("focus_profiles_card")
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
                    Icon(Icons.Default.Tune, contentDescription = null, tint = extras.emeraldAccent)
                    Column {
                        Text(
                            text = "Focus Mode Profiles",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = resolvedActive?.let { "Active now: ${it.name} (${it.strictness().label})" }
                                ?: "Switchable presets for Study, Exam Crunch, Morning & Sleep",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (resolvedActive != null) extras.emeraldAccent else extras.mutedText
                        )
                    }
                }
                OutlinedButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("create_focus_profile_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New")
                }
            }

            config.focusProfiles.forEach { profile ->
                val isManuallyActive = config.activeFocusProfileId == profile.id
                val isCurrentlyActive = resolvedActive?.id == profile.id
                val strictness = profile.strictness()

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isCurrentlyActive) {
                        extras.emeraldAccent.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isCurrentlyActive) extras.emeraldAccent.copy(alpha = 0.55f) else extras.glassBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("focus_profile_${profile.id}")
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCurrentlyActive) extras.emeraldAccent else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = profile.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extras.mutedText
                                )
                            }
                            if (!profile.builtIn) {
                                IconButton(onClick = { onDeleteProfile(profile.id) }) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Delete profile",
                                        tint = extras.mutedText
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${strictness.label} \u2022 ${profile.pauseDurationSec}s pause",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.cyanAccent
                                )
                                Text(
                                    text = if (profile.autoScheduleEnabled) {
                                        "Auto-scheduled: ${format12h(profile.startHHmm)} \u2013 ${format12h(profile.endHHmm)}"
                                    } else {
                                        "Auto-schedule off (${format12h(profile.startHHmm)} \u2013 ${format12h(profile.endHHmm)})"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.mutedText
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = {
                                        onSaveProfile(profile.copy(autoScheduleEnabled = !profile.autoScheduleEnabled))
                                    }
                                ) {
                                    Text(
                                        text = if (profile.autoScheduleEnabled) "Auto ON" else "Auto",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (profile.autoScheduleEnabled) extras.amberAccent else extras.mutedText
                                    )
                                }
                                Button(
                                    onClick = {
                                        onActivateProfile(if (isManuallyActive) null else profile.id)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isManuallyActive) extras.roseAccent else extras.cyanAccent,
                                        contentColor = Slate950
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("toggle_profile_${profile.id}")
                                ) {
                                    Text(
                                        text = if (isManuallyActive) "Stop" else "Activate",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateFocusProfileDialog(
            defaultPackages = config.guardedAppPackages,
            onDismiss = { showCreateDialog = false },
            onSave = {
                onSaveProfile(it)
                showCreateDialog = false
            }
        )
    }
}

@Composable
private fun CreateFocusProfileDialog(
    defaultPackages: Set<String>,
    onDismiss: () -> Unit,
    onSave: (FocusModeProfile) -> Unit
) {
    var name by remember { mutableStateOf("Homework Sprint") }
    var description by remember { mutableStateOf("Focused study with distraction blocking.") }
    var strictness by remember { mutableStateOf(ProfileStrictness.CHALLENGE) }
    var pauseSec by remember { mutableIntStateOf(10) }
    var autoSchedule by remember { mutableStateOf(false) }
    var startHHmm by remember { mutableStateOf("16:30") }
    var endHHmm by remember { mutableStateOf("18:00") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Focus Mode Profile", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(36); errorMsg = null },
                    label = { Text("Profile Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(90) },
                    label = { Text("Short Description") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Strictness Level", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProfileStrictness.entries.forEach { level ->
                        val sel = strictness == level
                        Surface(
                            onClick = { strictness = level },
                            shape = RoundedCornerShape(8.dp),
                            color = if (sel) LocalAspectColors.current.cyanAccent else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = when (level) {
                                    ProfileStrictness.STANDARD -> "Pause"
                                    ProfileStrictness.CHALLENGE -> "CBSE"
                                    ProfileStrictness.STRICT_LOCK -> "Strict"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (sel) Slate950 else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }
                Text("Pause Length: ${pauseSec}s", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(5, 10, 15, 20).forEach { s ->
                        val sel = pauseSec == s
                        Surface(
                            onClick = { pauseSec = s },
                            shape = RoundedCornerShape(8.dp),
                            color = if (sel) LocalAspectColors.current.cyanAccent else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "${s}s",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (sel) Slate950 else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 7.dp)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-Schedule Daily", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = autoSchedule, onCheckedChange = { autoSchedule = it })
                }
                if (autoSchedule) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = startHHmm,
                            onValueChange = { startHHmm = it.take(5); errorMsg = null },
                            label = { Text("Start") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = endHHmm,
                            onValueChange = { endHHmm = it.take(5); errorMsg = null },
                            label = { Text("End") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (errorMsg != null) {
                    Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = name.trim()
                    if (clean.isBlank()) {
                        errorMsg = "Enter a profile name."
                    } else if (autoSchedule && (!isValidHHmm(startHHmm.trim()) || !isValidHHmm(endHHmm.trim()))) {
                        errorMsg = "Use HH:mm format (e.g. 16:30)."
                    } else {
                        onSave(
                            FocusModeProfile(
                                id = "prof_${UUID.randomUUID().toString().take(8)}",
                                name = clean,
                                description = description.trim().ifBlank { "Custom focus guard profile." },
                                blockedPackages = defaultPackages,
                                allowedStudyPackages = emptySet(),
                                pauseDurationSec = pauseSec,
                                strictnessId = strictness.id,
                                autoScheduleEnabled = autoSchedule,
                                startHHmm = startHHmm.trim(),
                                endHHmm = endHHmm.trim(),
                                builtIn = false
                            )
                        )
                    }
                }
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
