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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import com.example.ai.RescheduleUiState
import com.example.ai.RescheduledBlockProposal
import com.example.data.format12h
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950

private val QUICK_RESCHEDULE_REASONS = listOf(
    "Fell behind schedule today — compress remaining study blocks",
    "Unexpected CBSE Class 10 test tomorrow — prioritize Science & Maths",
    "Low energy today — lighter evening with shorter focus blocks",
    "Extra tuition/coaching today from 16:00 to 17:30"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleReschedulerDialog(
    dayMode: String,
    state: RescheduleUiState,
    onGenerate: (reason: String) -> Unit,
    onApply: (List<RescheduledBlockProposal>) -> Unit,
    onDismiss: () -> Unit
) {
    val extras = LocalAspectColors.current
    var reason by remember { mutableStateOf("") }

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
                text = "One-Tap AI Schedule Rescheduler",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Gemini rebalances your remaining ${if (dayMode == "sunday") "Sunday" else "weekday"} blocks while protecting your 6 PM No-Screen Hour, 8 PM Workout, and 11 PM Bedtime.",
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
                    label = { Text("What changed today?") },
                    placeholder = { Text("e.g. Surprise Maths test tomorrow") },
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
                                .heightIn(max = 200.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(state.blocks) { blk ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = extras.inputSurface,
                                    border = BorderStroke(1.dp, extras.glassBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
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
