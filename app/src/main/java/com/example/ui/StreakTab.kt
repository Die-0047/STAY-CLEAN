package com.example.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DAILY_HABITS
import com.example.data.StudyStamp
import com.example.data.TrackerStateDoc
import com.example.shield.ShieldConfig
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950

@Composable
fun StreakTab(
    tracker: TrackerStateDoc,
    daysToTarget: Int,
    shieldConfig: ShieldConfig,
    freezeTokens: Int,
    autoUseStreakFreeze: Boolean,
    lastFreezeUsedDate: String,
    onToggleAutoUseStreakFreeze: (Boolean) -> Unit,
    onAskGeminiWeeklyPlan: () -> Unit,
    onEditCountdownClick: () -> Unit,
    onCompleteDay: () -> Unit,
    onUpdateTopTarget: (index: Int, value: String) -> Unit,
    onAdjustWater: (deltaMl: Long) -> Unit,
    onToggleHabit: (habitIndex: Int, done: Boolean) -> Unit,
    studyStamps: List<StudyStamp> = emptyList(),
    hasTodayReflection: Boolean = false,
    onSnapStudyStamp: () -> Unit = {},
    onOpenStampBook: () -> Unit = {},
    onOpenReflection: (() -> Unit)? = null,
    syllabusReadinessPct: Int = 0,
    dueMistakesCount: Int = 0,
    onOpenSyllabusTracker: () -> Unit = {},
    onOpenMistakeNotebook: () -> Unit = {},
    onOpenVoiceViva: () -> Unit = {},
    onOpenWeeklyWrap: () -> Unit = {}
) {
    val extras = LocalAspectColors.current
    val doneCount = tracker.completedHabitCount()
    val waterFraction = (tracker.waterMl.toFloat() / 3500f).coerceIn(0f, 1f)
    val animatedWater by animateFloatAsState(targetValue = waterFraction, label = "waterBar")

    var top1Draft by remember { mutableStateOf(tracker.top1) }
    var top2Draft by remember { mutableStateOf(tracker.top2) }
    var top3Draft by remember { mutableStateOf(tracker.top3) }

    LaunchedEffect(tracker.top1, tracker.top2, tracker.top3) {
        if (top1Draft.isEmpty() && tracker.top1.isNotEmpty()) top1Draft = tracker.top1
        if (top2Draft.isEmpty() && tracker.top2.isNotEmpty()) top2Draft = tracker.top2
        if (top3Draft.isEmpty() && tracker.top3.isNotEmpty()) top3Draft = tracker.top3
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Streak & Countdown KPI Strip Card
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    KpiStatTile(
                        value = tracker.streakCount.toString(),
                        label = "Day Streak",
                        valueColor = extras.amberAccent,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("kpi_streak_count")
                    )
                    KpiStatTile(
                        value = daysToTarget.toString(),
                        label = "Days to ${tracker.countdownTitle}",
                        valueColor = extras.cyanAccent,
                        onClick = onEditCountdownClick,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("kpi_days_to_target")
                    )
                    KpiStatTile(
                        value = "$doneCount/6",
                        label = "Today (4+ Streak)",
                        valueColor = extras.emeraldAccent,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("kpi_today_score")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Auto-resets at midnight (4/6+ keeps streak)",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    Button(
                        onClick = onCompleteDay,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.emeraldAccent,
                            contentColor = Slate950
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("complete_day_button")
                    ) {
                        Text("Complete Day", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Streak Freeze Safeguard Card
        StreakFreezeCard(
            streakCount = tracker.streakCount,
            freezeTokens = freezeTokens,
            autoUseFreeze = autoUseStreakFreeze,
            lastFreezeUsedDate = lastFreezeUsedDate,
            onToggleAutoUse = onToggleAutoUseStreakFreeze
        )

        // Study Stamp Book Visual Calendar Card
        StudyStampEntryCard(
            stamps = studyStamps,
            habitStreakDays = tracker.streakCount,
            hasTodayReflection = hasTodayReflection,
            onSnapStamp = onSnapStudyStamp,
            onOpenStampBook = onOpenStampBook,
            onOpenReflection = onOpenReflection,
            testTagPrefix = "history_stamp"
        )

        // CBSE Class 10 Study & AI Hub (Syllabus + Mistake Notebook + Voice Viva)
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cbse_prep_hub_card")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "CBSE CLASS 10 PREP HUB",
                    style = MaterialTheme.typography.titleSmall,
                    color = extras.cyanAccent,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = onOpenSyllabusTracker,
                        shape = RoundedCornerShape(14.dp),
                        color = extras.emeraldAccent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_syllabus_tracker_btn")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.MenuBook, contentDescription = null, tint = extras.emeraldAccent, modifier = Modifier.size(20.dp))
                            Text("Syllabus", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "$syllabusReadinessPct% ready",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.emeraldAccent
                            )
                        }
                    }

                    Surface(
                        onClick = onOpenMistakeNotebook,
                        shape = RoundedCornerShape(14.dp),
                        color = extras.roseAccent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, extras.roseAccent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_mistake_notebook_btn")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.BugReport, contentDescription = null, tint = extras.roseAccent, modifier = Modifier.size(20.dp))
                            Text("Mistakes", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (dueMistakesCount > 0) "$dueMistakesCount due" else "AI Snap",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.roseAccent
                            )
                        }
                    }

                    Surface(
                        onClick = onOpenVoiceViva,
                        shape = RoundedCornerShape(14.dp),
                        color = extras.amberAccent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_voice_viva_btn")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = extras.amberAccent, modifier = Modifier.size(20.dp))
                            Text("Voice Viva", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "CBSE 3M",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.amberAccent
                            )
                        }
                    }
                }

                // Sunday Night Weekly Wrap Story Trigger
                val isSunday = remember {
                    java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK) == java.util.Calendar.SUNDAY
                }
                Button(
                    onClick = onOpenWeeklyWrap,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSunday) extras.roseAccent else extras.cyanAccent,
                        contentColor = Slate950
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_weekly_wrap_story_btn")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isSunday) "Sunday Night Weekly Wrap Ready! (4-Card Story)" else "Watch Weekly Wrap (4-Card Story)",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        // Weekly Discipline Report & 1-Tap Gemini Plan
        WeeklyDisciplineReportCard(
            shieldConfig = shieldConfig,
            tracker = tracker,
            onAskGeminiWeeklyPlan = onAskGeminiWeeklyPlan
        )

        // Today's Top 3 Targets
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "TODAY'S TOP 3 TARGETS",
                    style = MaterialTheme.typography.titleSmall,
                    color = extras.roseAccent
                )
                TopTargetField(
                    value = top1Draft,
                    placeholder = "1. Priority target (e.g. Maths Ch. 6 proofs)",
                    tag = "top_target_1",
                    onValueChange = {
                        top1Draft = it.take(200)
                        onUpdateTopTarget(1, top1Draft)
                    }
                )
                TopTargetField(
                    value = top2Draft,
                    placeholder = "2. Chemistry equations / valencies recall",
                    tag = "top_target_2",
                    onValueChange = {
                        top2Draft = it.take(200)
                        onUpdateTopTarget(2, top2Draft)
                    }
                )
                TopTargetField(
                    value = top3Draft,
                    placeholder = "3. SST / Language revision",
                    tag = "top_target_3",
                    onValueChange = {
                        top3Draft = it.take(200)
                        onUpdateTopTarget(3, top3Draft)
                    }
                )
            }
        }

        // Water Intake Tracker
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WaterDrop,
                            contentDescription = null,
                            tint = extras.cyanAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Water Intake",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Text(
                        text = "${tracker.waterMl} / 3500 ml",
                        style = MaterialTheme.typography.titleMedium,
                        color = extras.cyanAccent,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.testTag("water_intake_text")
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(extras.inputSurface)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedWater)
                            .height(12.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(extras.cyanAccent)
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = { onAdjustWater(250L) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.cyanAccent.copy(alpha = 0.22f),
                            contentColor = extras.cyanAccent
                        ),
                        border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_water_button")
                    ) {
                        Text("+250 ml", style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = { onAdjustWater(-250L) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("sub_water_button")
                    ) {
                        Text("-250 ml", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // 6 Daily Checkboxes
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "DAILY CHECKBOXES",
                    style = MaterialTheme.typography.titleSmall,
                    color = extras.mutedText
                )

                DAILY_HABITS.forEach { habit ->
                    val checked = when (habit.index) {
                        1 -> tracker.check1Done
                        2 -> tracker.check2Done
                        3 -> tracker.check3Done
                        4 -> tracker.check4Done
                        5 -> tracker.check5Done
                        else -> tracker.check6Done
                    }
                    Surface(
                        onClick = { onToggleHabit(habit.index, !checked) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (checked) extras.emeraldAccent.copy(alpha = 0.14f) else extras.inputSurface,
                        border = BorderStroke(
                            1.dp,
                            if (checked) extras.emeraldAccent.copy(alpha = 0.6f) else extras.glassBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("habit_row_${habit.index}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { onToggleHabit(habit.index, it) },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = extras.cyanAccent,
                                    checkmarkColor = Slate950
                                )
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = habit.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None,
                                color = if (checked) {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiStatTile(
    value: String,
    label: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val extras = LocalAspectColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = extras.inputSurface,
        border = BorderStroke(1.dp, extras.glassBorder),
        modifier = modifier.then(
            if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
        )
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = valueColor,
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = extras.mutedText,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TopTargetField(
    value: String,
    placeholder: String,
    tag: String,
    onValueChange: (String) -> Unit
) {
    val extras = LocalAspectColors.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, style = MaterialTheme.typography.bodySmall) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = extras.inputSurface,
            unfocusedContainerColor = extras.inputSurface,
            focusedBorderColor = extras.cyanAccent,
            unfocusedBorderColor = extras.glassBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
    )
}
