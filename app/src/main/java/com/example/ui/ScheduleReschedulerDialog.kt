package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.example.ai.HabitRebalanceUiState
import com.example.ai.RebalancedHabitProposal
import com.example.ai.RescheduleUiState
import com.example.ai.RescheduledBlockProposal
import com.example.data.CustomHabitItem
import com.example.data.format12h
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import java.util.UUID

private val QUICK_RESCHEDULE_REASONS = listOf(
    "Fell behind schedule today — compress remaining study blocks",
    "Extra Study Marathon — push 8h+ deep study with smart breaks",
    "Rest & Recharge Day — light review, hobbies, and full recovery",
    "Unexpected test tomorrow — prioritize weakest Science & Maths chapters"
)

private val HABIT_REBALANCE_MODES = listOf(
    "Extra Study Marathon",
    "Exam Crunch",
    "Balanced Discipline",
    "Rest & Recharge"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleReschedulerDialog(
    dayMode: String,
    customPresetLabel: String = "",
    state: RescheduleUiState,
    onGenerate: (reason: String) -> Unit,
    onRemoveProposalAt: (Int) -> Unit = {},
    onApply: (List<RescheduledBlockProposal>) -> Unit,
    onDismiss: () -> Unit
) {
    val extras = LocalAspectColors.current
    var reason by remember { mutableStateOf("") }
    val modeName = when (dayMode) {
        "sunday" -> "Sunday Mock"
        "custom" -> if (customPresetLabel.isNotBlank()) "Custom ($customPresetLabel)" else "Custom Day"
        else -> "Weekday"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = extras.amberAccent,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = "AI Schedule Rebalancer",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Gemini rebalances your $modeName blocks using your weak chapters & Top 3 Targets while protecting fixed anchors.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QUICK_RESCHEDULE_REASONS.forEach { preset ->
                        Surface(
                            onClick = { reason = preset },
                            shape = RoundedCornerShape(10.dp),
                            color = if (reason == preset) extras.cyanAccent.copy(alpha = 0.2f) else extras.inputSurface,
                            border = BorderStroke(
                                1.dp,
                                if (reason == preset) extras.cyanAccent else extras.glassBorder
                            )
                        ) {
                            Text(
                                text = preset.substringBefore(" —"),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (reason == preset) extras.cyanAccent else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it.take(180) },
                    label = { Text("What do you want today?") },
                    placeholder = { Text("e.g. Study extra Maths or take a lighter afternoon") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_reschedule_reason_input")
                )

                when (state) {
                    RescheduleUiState.Idle -> {
                        Button(
                            onClick = { onGenerate(reason) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = extras.amberAccent,
                                contentColor = Slate950
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_reschedule_generate_btn")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Rebalance With Gemini", fontWeight = FontWeight.Bold)
                        }
                    }

                    RescheduleUiState.Loading -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = extras.cyanAccent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Rebalancing around your fixed anchors...",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.cyanAccent
                            )
                        }
                    }

                    is RescheduleUiState.Error -> {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        Button(
                            onClick = { onGenerate(reason) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Retry")
                        }
                    }

                    is RescheduleUiState.Success -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = extras.emeraldAccent.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.emeraldAccent,
                                modifier = Modifier.padding(10.dp)
                            )
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 210.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(state.blocks) { idx, blk ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = extras.inputSurface,
                                    border = BorderStroke(1.dp, extras.glassBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${format12h(blk.startTime)} \u2013 ${format12h(blk.endTime)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = extras.cyanAccent
                                            )
                                            Text(
                                                text = blk.title,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        if (state.blocks.size > 1) {
                                            IconButton(
                                                onClick = { onRemoveProposalAt(idx) },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.DeleteOutline,
                                                    contentDescription = "Remove proposed block",
                                                    tint = extras.roseAccent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (state is RescheduleUiState.Success) {
                Button(
                    onClick = { onApply(state.blocks) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extras.emeraldAccent,
                        contentColor = Slate950
                    ),
                    modifier = Modifier.testTag("ai_reschedule_apply_btn")
                ) {
                    Text("Apply Schedule", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitRebalancerDialog(
    state: HabitRebalanceUiState,
    onGenerate: (goalMode: String, customNote: String) -> Unit,
    onApply: (List<CustomHabitItem>) -> Unit,
    onDismiss: () -> Unit
) {
    val extras = LocalAspectColors.current
    var selectedMode by remember { mutableStateOf(HABIT_REBALANCE_MODES.first()) }
    var customNote by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = extras.amberAccent,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = "AI Rebalance Daily Checkboxes",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Pick today's focus rhythm and Gemini will tailor your daily checkboxes to match your energy and goals.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HABIT_REBALANCE_MODES.forEach { mode ->
                        val active = selectedMode == mode
                        Surface(
                            onClick = { selectedMode = mode },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) extras.amberAccent.copy(alpha = 0.2f) else extras.inputSurface,
                            border = BorderStroke(1.dp, if (active) extras.amberAccent else extras.glassBorder)
                        ) {
                            Text(
                                text = mode,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) extras.amberAccent else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = customNote,
                    onValueChange = { customNote = it.take(160) },
                    label = { Text("Optional focus note") },
                    placeholder = { Text("e.g. Heavy Maths practice + knee recovery") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_habit_rebalance_note_input")
                )

                when (state) {
                    HabitRebalanceUiState.Idle -> {
                        Button(
                            onClick = { onGenerate(selectedMode, customNote) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = extras.amberAccent,
                                contentColor = Slate950
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_habit_rebalance_generate_btn")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Generate Habits With Gemini", fontWeight = FontWeight.Bold)
                        }
                    }

                    HabitRebalanceUiState.Loading -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(
                                color = extras.cyanAccent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Crafting your personalized daily habits...",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.cyanAccent
                            )
                        }
                    }

                    is HabitRebalanceUiState.Error -> {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        Button(
                            onClick = { onGenerate(selectedMode, customNote) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Retry")
                        }
                    }

                    is HabitRebalanceUiState.Success -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = extras.emeraldAccent.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.emeraldAccent,
                                modifier = Modifier.padding(10.dp)
                            )
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 200.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(state.habits) { _, proposal: RebalancedHabitProposal ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = extras.inputSurface,
                                    border = BorderStroke(1.dp, extras.glassBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = proposal.category.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = extras.cyanAccent,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = proposal.label,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (proposal.rationale.isNotBlank()) {
                                            Text(
                                                text = proposal.rationale,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = extras.mutedText
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (state is HabitRebalanceUiState.Success) {
                Button(
                    onClick = {
                        val items = state.habits.map { p ->
                            CustomHabitItem(
                                id = "hab_ai_${UUID.randomUUID().toString().replace("-", "").take(8)}",
                                label = p.label,
                                category = p.category,
                                doneDateIso = ""
                            )
                        }
                        onApply(items)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extras.emeraldAccent,
                        contentColor = Slate950
                    ),
                    modifier = Modifier.testTag("ai_habit_rebalance_apply_btn")
                ) {
                    Text("Apply Habits", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
