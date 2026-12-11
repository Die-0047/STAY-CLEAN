package com.example.ui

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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BLOCK_TYPES
import com.example.data.ScheduleBlockDoc
import com.example.data.TimerPreset
import com.example.data.format12h
import com.example.data.isValidHHmm
import com.example.data.parseMinutes
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950

@Composable
fun ScheduleTab(
    blocks: List<ScheduleBlockDoc>,
    activeBlockId: String?,
    dayMode: String,
    onLaunchTimer: (TimerPreset) -> Unit,
    onOpenAiRescheduler: () -> Unit,
    onSaveBlock: (existingId: String?, start: String, end: String, title: String, type: String) -> Unit,
    onDeleteBlock: (String) -> Unit,
    onResetDefault: () -> Unit
) {
    val extras = LocalAspectColors.current
    var isEditMode by remember { mutableStateOf(false) }
    var editingBlock by remember { mutableStateOf<ScheduleBlockDoc?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (dayMode == "sunday") "SUNDAY MOCK SCHEDULE" else "DAILY SCHEDULE",
                style = MaterialTheme.typography.titleSmall,
                color = extras.mutedText
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isEditMode) {
                    OutlinedButton(
                        onClick = onResetDefault,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        border = BorderStroke(1.dp, extras.roseAccent.copy(alpha = 0.55f)),
                        modifier = Modifier.testTag("reset_schedule_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Restore,
                            contentDescription = null,
                            tint = extras.roseAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Reset",
                            style = MaterialTheme.typography.labelMedium,
                            color = extras.roseAccent
                        )
                    }
                    Button(
                        onClick = { showAddDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.cyanAccent,
                            contentColor = Slate950
                        ),
                        modifier = Modifier.testTag("add_block_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Add", style = MaterialTheme.typography.labelMedium)
                    }
                }

                if (!isEditMode) {
                    OutlinedButton(
                        onClick = onOpenAiRescheduler,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.65f)),
                        modifier = Modifier.testTag("ai_rescheduler_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = extras.amberAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "AI Rebalance",
                            style = MaterialTheme.typography.labelMedium,
                            color = extras.amberAccent
                        )
                    }
                }

                OutlinedButton(
                    onClick = { isEditMode = !isEditMode },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    border = BorderStroke(1.dp, if (isEditMode) extras.cyanAccent else extras.glassBorder),
                    modifier = Modifier.testTag("edit_schedule_toggle_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        tint = if (isEditMode) extras.cyanAccent else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (isEditMode) "Done" else "Edit",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isEditMode) extras.cyanAccent else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        if (blocks.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "No schedule blocks yet",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Tap Edit to add blocks or restore the default routine.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText
                    )
                    OutlinedButton(onClick = onResetDefault) {
                        Text("Restore Default Schedule")
                    }
                }
            }
        } else {
            blocks.forEach { block ->
                val isActive = block.id == activeBlockId
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("schedule_block_${block.id}"),
                    activeGlow = isActive,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "${format12h(block.startTime)} \u2013 ${format12h(block.endTime)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isActive) extras.cyanAccent else extras.cyanAccent.copy(alpha = 0.85f)
                                )
                                if (isActive) {
                                    Box(
                                        modifier = Modifier
                                            .background(
                                                extras.cyanAccent.copy(alpha = 0.2f),
                                                RoundedCornerShape(6.dp)
                                            )
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "ACTIVE",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = extras.cyanAccent
                                        )
                                    }
                                }
                            }
                            Text(
                                text = block.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (isEditMode) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(
                                    onClick = { editingBlock = block },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("edit_block_${block.id}")
                                ) {
                                    Text("Edit", style = MaterialTheme.typography.labelMedium)
                                }
                                IconButton(
                                    onClick = { onDeleteBlock(block.id) },
                                    modifier = Modifier.testTag("delete_block_${block.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete block",
                                        tint = extras.roseAccent
                                    )
                                }
                            }
                        } else if (block.blockType == "study" || block.blockType == "workout") {
                            Surface(
                                onClick = {
                                    if (block.blockType == "workout") {
                                        onLaunchTimer(TimerPreset.WORKOUT)
                                    } else {
                                        onLaunchTimer(TimerPreset.DEEP_FOCUS)
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = extras.cyanAccent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.35f)),
                                modifier = Modifier.testTag("focus_launch_${block.id}")
                            ) {
                                Text(
                                    text = if (block.blockType == "workout") "8 PM Timer" else "Focus",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = extras.cyanAccent,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (editingBlock != null) {
        val target = editingBlock!!
        ScheduleBlockEditorDialog(
            dialogTitle = "Edit Schedule Block",
            initialStart = target.startTime,
            initialEnd = target.endTime,
            initialTitle = target.title,
            initialType = target.blockType,
            onDismiss = { editingBlock = null },
            onConfirm = { s, e, t, type ->
                onSaveBlock(target.id, s, e, t, type)
                editingBlock = null
            }
        )
    }

    if (showAddDialog) {
        ScheduleBlockEditorDialog(
            dialogTitle = "Add Schedule Block",
            initialStart = "16:00",
            initialEnd = "17:00",
            initialTitle = "",
            initialType = "study",
            onDismiss = { showAddDialog = false },
            onConfirm = { s, e, t, type ->
                onSaveBlock(null, s, e, t, type)
                showAddDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleBlockEditorDialog(
    dialogTitle: String,
    initialStart: String,
    initialEnd: String,
    initialTitle: String,
    initialType: String,
    onDismiss: () -> Unit,
    onConfirm: (start: String, end: String, title: String, type: String) -> Unit
) {
    var startTime by remember { mutableStateOf(initialStart) }
    var endTime by remember { mutableStateOf(initialEnd) }
    var title by remember { mutableStateOf(initialTitle) }
    var blockType by remember { mutableStateOf(initialType) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = startTime,
                        onValueChange = { startTime = it.take(5); errorMsg = null },
                        label = { Text("Start (24h)") },
                        placeholder = { Text("08:00") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("block_start_input")
                    )
                    OutlinedTextField(
                        value = endTime,
                        onValueChange = { endTime = it.take(5); errorMsg = null },
                        label = { Text("End (24h)") },
                        placeholder = { Text("09:30") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("block_end_input")
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(100); errorMsg = null },
                    label = { Text("Activity Title") },
                    placeholder = { Text("e.g. Physics Derivations") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("block_title_input")
                )

                Text(
                    text = "Category",
                    style = MaterialTheme.typography.labelMedium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    BLOCK_TYPES.forEach { (typeKey, label) ->
                        FilterChip(
                            selected = blockType == typeKey,
                            onClick = { blockType = typeKey },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }

                if (errorMsg != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val s = startTime.trim()
                    val e = endTime.trim()
                    val t = title.trim()
                    when {
                        !isValidHHmm(s) || !isValidHHmm(e) ->
                            errorMsg = "Enter valid 24-hour times like 08:00 and 09:30."
                        parseMinutes(e) <= parseMinutes(s) ->
                            errorMsg = "End time must be after start time."
                        t.isEmpty() ->
                            errorMsg = "Please enter an activity title."
                        else -> onConfirm(s, e, t, blockType)
                    }
                },
                modifier = Modifier.testTag("save_block_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
