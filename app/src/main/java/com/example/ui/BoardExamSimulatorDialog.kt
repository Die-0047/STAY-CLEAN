package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AssignmentTurnedIn
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.DevicePreferences
import com.example.data.subjectAccentHex
import com.example.timer.SoundAlertPlayer
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import kotlinx.coroutines.delay
import java.util.Locale

private data class BoardExamStage(
    val id: String,
    val title: String,
    val minutes: Int,
    val pacingCue: String
)

private val CBSE_BOARD_STAGES = listOf(
    BoardExamStage("read", "15m Reading Time", 15, "Read all questions, plan internal choices. No writing yet."),
    BoardExamStage("sec_a", "Section A \u2022 MCQs & Assertion (20M)", 25, "Keep pace ~1 min per MCQ; underline key negatives."),
    BoardExamStage("sec_b", "Section B \u2022 Very Short 2M (10M)", 25, "Write crisp 2-point answers with SI units / formulas."),
    BoardExamStage("sec_c", "Section C \u2022 Short 3M (18M)", 40, "3 clear bullet points + neat labelled diagrams."),
    BoardExamStage("sec_d", "Section D \u2022 Long 5M (20M)", 45, "Show every step, box final answers & derivations."),
    BoardExamStage("sec_e", "Section E \u2022 Case Studies & Revision (12M)", 45, "Solve 3 case studies + reserve last 15m to verify units.")
)

private val BOARD_EXAM_SUBJECTS = listOf("Maths", "Science", "SST", "English", "Hindi")

/**
 * 3-Hour CBSE Class 10 Board Paper Simulator:
 *  - 15m Reading Time -> Sections A to E pacing cues (195 min total)
 *  - Auto-engages strict Focus Shield lock while active
 *  - Prompts a special Mock Paper Study Stamp when finished
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoardExamSimulatorDialog(
    devicePrefs: DevicePreferences,
    onStartStrictExamLock: (subject: String, totalMinutes: Int) -> Unit,
    onStopStrictExamLock: () -> Unit,
    onCompleteAndPromptMockStamp: (subject: String, elapsedMinutes: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val extras = LocalAspectColors.current

    var selectedSubject by remember { mutableStateOf("Maths") }
    var stageIndex by remember { mutableIntStateOf(0) }
    var stageSecondsLeft by remember { mutableIntStateOf(CBSE_BOARD_STAGES.first().minutes * 60) }
    var totalElapsedSeconds by remember { mutableIntStateOf(0) }
    var isRunning by remember { mutableStateOf(false) }
    var examStarted by remember { mutableStateOf(false) }
    var examFinished by remember { mutableStateOf(false) }

    val currentStage = CBSE_BOARD_STAGES[stageIndex]
    val totalExamSeconds = remember { CBSE_BOARD_STAGES.sumOf { it.minutes * 60 } }
    val completedPriorSeconds = remember(stageIndex) {
        CBSE_BOARD_STAGES.take(stageIndex).sumOf { it.minutes * 60 }
    }
    val stageElapsed = (currentStage.minutes * 60 - stageSecondsLeft).coerceAtLeast(0)
    val overallProgress = ((completedPriorSeconds + stageElapsed).toFloat() / totalExamSeconds.toFloat())
        .coerceIn(0f, 1f)

    LaunchedEffect(isRunning, stageIndex) {
        if (!isRunning || examFinished) return@LaunchedEffect
        while (isRunning && !examFinished) {
            delay(1_000L)
            totalElapsedSeconds += 1
            if (stageSecondsLeft > 1) {
                stageSecondsLeft -= 1
            } else {
                SoundAlertPlayer.playSound(context, devicePrefs.activeSound())
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (stageIndex + 1 < CBSE_BOARD_STAGES.size) {
                    stageIndex += 1
                    stageSecondsLeft = CBSE_BOARD_STAGES[stageIndex].minutes * 60
                } else {
                    stageSecondsLeft = 0
                    isRunning = false
                    examFinished = true
                    onStopStrictExamLock()
                }
            }
        }
    }

    Dialog(
        onDismissRequest = {
            if (!isRunning) onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extras.glassBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .testTag("board_exam_simulator_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                            imageVector = Icons.Default.AssignmentTurnedIn,
                            contentDescription = null,
                            tint = extras.amberAccent
                        )
                        Column {
                            Text(
                                text = "3-Hr CBSE Board Simulator",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "15m Reading + Sections A\u2013E \u2022 Auto-Locks Distractions",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.mutedText
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            if (examStarted && !examFinished) {
                                onStopStrictExamLock()
                            }
                            onDismiss()
                        }
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close board exam simulator")
                    }
                }

                // Subject Picker (editable before start)
                if (!examStarted) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BOARD_EXAM_SUBJECTS.forEach { subj ->
                            val selected = selectedSubject == subj
                            val accent = Color(subjectAccentHex(subj))
                            Surface(
                                onClick = { selectedSubject = subj },
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) accent.copy(alpha = 0.22f) else extras.inputSurface,
                                border = BorderStroke(1.dp, if (selected) accent else extras.glassBorder),
                                modifier = Modifier.testTag("board_sim_subject_$subj")
                            ) {
                                Text(
                                    text = subj,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Live Section Timer Hero
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = extras.inputSurface,
                    border = BorderStroke(
                        1.dp,
                        if (isRunning) extras.amberAccent.copy(alpha = 0.7f) else extras.glassBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = extras.amberAccent.copy(alpha = 0.16f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = if (examFinished) Icons.Default.CheckCircle else Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = if (examFinished) extras.emeraldAccent else extras.amberAccent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (examFinished) {
                                        "PAPER COMPLETE \u2022 READY TO STAMP"
                                    } else {
                                        "$selectedSubject PAPER \u2022 STAGE ${stageIndex + 1}/${CBSE_BOARD_STAGES.size}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (examFinished) extras.emeraldAccent else extras.amberAccent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Text(
                            text = currentStage.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = formatHoursMinutesSeconds(stageSecondsLeft),
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Black,
                            color = if (stageIndex == 0) extras.cyanAccent else extras.amberAccent
                        )

                        Text(
                            text = currentStage.pacingCue,
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText,
                            textAlign = TextAlign.Center
                        )

                        LinearProgressIndicator(
                            progress = { overallProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = extras.amberAccent,
                            trackColor = extras.glassBorder
                        )
                    }
                }

                // Stage Timeline Checklist
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CBSE_BOARD_STAGES.forEachIndexed { idx, stage ->
                        val isDone = idx < stageIndex || examFinished
                        val isCurrent = idx == stageIndex && !examFinished
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                isCurrent -> extras.amberAccent.copy(alpha = 0.14f)
                                isDone -> extras.emeraldAccent.copy(alpha = 0.1f)
                                else -> extras.inputSurface
                            },
                            border = BorderStroke(
                                1.dp,
                                when {
                                    isCurrent -> extras.amberAccent.copy(alpha = 0.6f)
                                    isDone -> extras.emeraldAccent.copy(alpha = 0.4f)
                                    else -> extras.glassBorder
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stage.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isDone) extras.emeraldAccent else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${stage.minutes}m",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.mutedText,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Primary Controls
                if (examFinished) {
                    Button(
                        onClick = {
                            val mins = (totalElapsedSeconds / 60).coerceAtLeast(180)
                            onCompleteAndPromptMockStamp(selectedSubject, mins)
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.emeraldAccent,
                            contentColor = Slate950
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("board_sim_snap_mock_stamp_btn")
                    ) {
                        Text("Snap Mock Paper Study Stamp", style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (!examStarted) {
                                    examStarted = true
                                    onStartStrictExamLock(selectedSubject, 195)
                                }
                                isRunning = !isRunning
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = extras.amberAccent,
                                contentColor = Slate950
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("board_sim_start_pause_btn")
                        ) {
                            Icon(
                                imageVector = if (isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when {
                                    isRunning -> "Pause"
                                    examStarted -> "Resume"
                                    else -> "Start Exam + Lock"
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        if (examStarted && stageIndex + 1 < CBSE_BOARD_STAGES.size) {
                            OutlinedButton(
                                onClick = {
                                    stageIndex += 1
                                    stageSecondsLeft = CBSE_BOARD_STAGES[stageIndex].minutes * 60
                                },
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                            ) {
                                Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Next Sec")
                            }
                        }
                    }

                    if (examStarted) {
                        OutlinedButton(
                            onClick = {
                                isRunning = false
                                examFinished = true
                                onStopStrictExamLock()
                                val mins = (totalElapsedSeconds / 60).coerceAtLeast(30)
                                onCompleteAndPromptMockStamp(selectedSubject, mins)
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("board_sim_finish_early_btn")
                        ) {
                            Text("Finish Paper & Snap Mock Stamp")
                        }
                    }
                }
            }
        }
    }
}

private fun formatHoursMinutesSeconds(totalSec: Int): String {
    val safe = totalSec.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
