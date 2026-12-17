package com.example.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CustomHabitItem
import com.example.data.PhoenixQuestState
import com.example.data.StudyStamp
import com.example.data.TrackerStateDoc
import com.example.data.defaultCustomHabits
import com.example.data.requiredHabitsForStreak
import com.example.data.todayIsoDate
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
    customHabits: List<CustomHabitItem> = defaultCustomHabits(),
    onToggleCustomHabit: (habitId: String, done: Boolean) -> Unit = { _, _ -> },
    onAddCustomHabit: (label: String, category: String) -> Unit = { _, _ -> },
    onUpdateCustomHabit: (habitId: String, label: String, category: String) -> Unit = { _, _, _ -> },
    onDeleteCustomHabit: (habitId: String) -> Unit = {},
    onResetCustomHabits: () -> Unit = {},
    onOpenAiHabitRebalance: () -> Unit = {},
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
    onOpenWeeklyWrap: () -> Unit = {},
    phoenixQuest: PhoenixQuestState = PhoenixQuestState(),
    todayStampCount: Int = 0,
    onClaimPhoenixComeback: () -> Unit = {},
    onDismissPhoenixComeback: () -> Unit = {},
    onOpenTopperGrader: () -> Unit = {},
    onOpenFeynmanMode: () -> Unit = {},
    onOpenDiagramLabeller: () -> Unit = {},
    onOpenMemoryLock: () -> Unit = {},
    onOpenSubjectPassports: () -> Unit = {},
    urgeResetsCompleted: Int = 0,
    onOpenUrgeToolkit: () -> Unit = {}
) {
    val extras = LocalAspectColors.current
    val todayKey = remember { todayIsoDate() }
    val totalHabits = customHabits.size.coerceAtLeast(1)
    val doneCount = customHabits.count { it.isDoneToday(todayKey) }
    val requiredCount = requiredHabitsForStreak(totalHabits)
    val waterFraction = (tracker.waterMl.toFloat() / 3500f).coerceIn(0f, 1f)
    val animatedWater by animateFloatAsState(targetValue = waterFraction, label = "waterBar")

    var isEditHabitsMode by remember { mutableStateOf(false) }
    var editingHabit by remember { mutableStateOf<CustomHabitItem?>(null) }
    var showAddHabitDialog by remember { mutableStateOf(false) }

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
                        value = "$doneCount/$totalHabits",
                        label = "Today ($requiredCount+ Streak)",
                        valueColor = extras.emeraldAccent,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("kpi_today_score")
                    )
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Auto-resets at midnight ($requiredCount/$totalHabits+ keeps streak)",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText
                    )
                    HoldToSealButton(
                        label = "Seal & Complete Day",
                        holdingPrompt = "Sealing Streak...",
                        accentColor = extras.emeraldAccent,
                        contentColor = Slate950,
                        icon = Icons.Default.Verified,
                        testTagName = "complete_day_button",
                        onSealed = onCompleteDay,
                        modifier = Modifier.fillMaxWidth()
                    )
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

        if (phoenixQuest.isAvailableToday()) {
            PhoenixComebackCard(
                quest = phoenixQuest,
                todayCompletedHabits = doneCount,
                todayStampCount = todayStampCount,
                onClaimComeback = onClaimPhoenixComeback,
                onDismissQuest = onDismissPhoenixComeback
            )
        }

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

                // Row 2: Topper Presentation Grader, Feynman Teach-Back & NCERT Diagram/Map Labeller
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = onOpenTopperGrader,
                        shape = RoundedCornerShape(14.dp),
                        color = extras.cyanAccent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_topper_grader_btn")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.FactCheck, contentDescription = null, tint = extras.cyanAccent, modifier = Modifier.size(20.dp))
                            Text("Topper AI", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "3M/5M Audit",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.cyanAccent
                            )
                        }
                    }

                    Surface(
                        onClick = onOpenFeynmanMode,
                        shape = RoundedCornerShape(14.dp),
                        color = extras.amberAccent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_feynman_mode_btn")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Psychology, contentDescription = null, tint = extras.amberAccent, modifier = Modifier.size(20.dp))
                            Text("Feynman", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Teach Back",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.amberAccent
                            )
                        }
                    }

                    Surface(
                        onClick = onOpenDiagramLabeller,
                        shape = RoundedCornerShape(14.dp),
                        color = extras.emeraldAccent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_diagram_labeller_btn")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Map, contentDescription = null, tint = extras.emeraldAccent, modifier = Modifier.size(20.dp))
                            Text("NCERT Map", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Pin Recall",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.emeraldAccent
                            )
                        }
                    }
                }

                // Compact row: Subject Passports + 2-Min Pre-Sleep Memory Lock
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenSubjectPassports,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.55f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_subject_passports_btn")
                    ) {
                        Icon(
                            Icons.Default.MilitaryTech,
                            contentDescription = null,
                            tint = extras.amberAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Passports",
                            style = MaterialTheme.typography.labelMedium,
                            color = extras.amberAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = onOpenMemoryLock,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.55f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_memory_lock_btn")
                    ) {
                        Icon(
                            Icons.Default.NightsStay,
                            contentDescription = null,
                            tint = extras.cyanAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Memory Lock",
                            style = MaterialTheme.typography.labelMedium,
                            color = extras.cyanAccent,
                            fontWeight = FontWeight.Bold
                        )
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

        // Private, Zero-Shame Urge & Focus Reset Sanctuary
        UrgeSupportQuickCard(
            urgeResetsCompleted = urgeResetsCompleted,
            onOpenUrgeToolkit = onOpenUrgeToolkit
        )

        // Editable Daily Checkboxes + AI Habit Rebalance
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "DAILY CHECKBOXES ($doneCount/$totalHabits)",
                            style = MaterialTheme.typography.titleSmall,
                            color = extras.mutedText
                        )
                        Text(
                            text = "Edit freely or let Gemini rebalance for your day",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.mutedText.copy(alpha = 0.8f)
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isEditHabitsMode) {
                            OutlinedButton(
                                onClick = onOpenAiHabitRebalance,
                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp),
                                border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.65f)),
                                modifier = Modifier.testTag("ai_rebalance_habits_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = extras.amberAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "AI",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = extras.amberAccent
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { isEditHabitsMode = !isEditHabitsMode },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                            border = BorderStroke(1.dp, if (isEditHabitsMode) extras.cyanAccent else extras.glassBorder),
                            modifier = Modifier.testTag("edit_habits_toggle_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = null,
                                tint = if (isEditHabitsMode) extras.cyanAccent else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (isEditHabitsMode) "Done" else "Edit",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isEditHabitsMode) extras.cyanAccent else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                if (isEditHabitsMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showAddHabitDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = extras.cyanAccent,
                                contentColor = Slate950
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("add_habit_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Add Habit", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onOpenAiHabitRebalance,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.65f)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = extras.amberAccent,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("AI Rebalance", style = MaterialTheme.typography.labelMedium, color = extras.amberAccent)
                        }
                        OutlinedButton(
                            onClick = onResetCustomHabits,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            border = BorderStroke(1.dp, extras.roseAccent.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("reset_habits_button")
                        ) {
                            Icon(
                                Icons.Default.Restore,
                                contentDescription = "Reset default habits",
                                tint = extras.roseAccent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                customHabits.forEachIndexed { idx, habit ->
                    val checked = habit.isDoneToday(todayKey)
                    val rowInteraction = remember(habit.id) { MutableInteractionSource() }
                    var burstTrigger by remember(habit.id) { mutableIntStateOf(0) }

                    Box(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            onClick = {
                                if (isEditHabitsMode) {
                                    editingHabit = habit
                                } else {
                                    val next = !checked
                                    if (next) burstTrigger++
                                    onToggleCustomHabit(habit.id, next)
                                }
                            },
                            interactionSource = rowInteraction,
                            shape = RoundedCornerShape(12.dp),
                            color = if (checked && !isEditHabitsMode) extras.emeraldAccent.copy(alpha = 0.14f) else extras.inputSurface,
                            border = BorderStroke(
                                1.dp,
                                when {
                                    isEditHabitsMode -> extras.cyanAccent.copy(alpha = 0.35f)
                                    checked -> extras.emeraldAccent.copy(alpha = 0.6f)
                                    else -> extras.glassBorder
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .deskSpringPress(rowInteraction)
                                .testTag("habit_row_${idx + 1}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!isEditHabitsMode) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { next ->
                                            if (next) burstTrigger++
                                            onToggleCustomHabit(habit.id, next)
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = extras.cyanAccent,
                                            checkmarkColor = Slate950
                                        )
                                    )
                                    Spacer(Modifier.width(4.dp))
                                } else {
                                    Spacer(Modifier.width(6.dp))
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = habit.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        textDecoration = if (checked && !isEditHabitsMode) TextDecoration.LineThrough else TextDecoration.None,
                                        color = if (checked && !isEditHabitsMode) {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                    Text(
                                        text = habit.category.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extras.cyanAccent.copy(alpha = 0.8f)
                                    )
                                }

                                if (isEditHabitsMode) {
                                    IconButton(
                                        onClick = { editingHabit = habit },
                                        modifier = Modifier.testTag("edit_habit_${habit.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Edit habit",
                                            tint = extras.cyanAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteCustomHabit(habit.id) },
                                        enabled = customHabits.size > 1,
                                        modifier = Modifier.testTag("delete_habit_${habit.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Delete habit",
                                            tint = if (customHabits.size > 1) extras.roseAccent else extras.mutedText.copy(alpha = 0.4f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Lightweight 450ms Ink-Splatter / Wax-Seal completion burst
                        WaxSealCompletionBurst(
                            burstTrigger = burstTrigger,
                            accentColor = extras.emeraldAccent,
                            secondaryColor = extras.amberAccent,
                            modifier = Modifier.matchParentSize()
                        )
                    }
                }
            }
        }
    }

    if (showAddHabitDialog) {
        HabitEditorDialog(
            dialogTitle = "Add Daily Checkbox",
            initialLabel = "",
            initialCategory = "Study",
            onDismiss = { showAddHabitDialog = false },
            onConfirm = { label, cat ->
                onAddCustomHabit(label, cat)
                showAddHabitDialog = false
            }
        )
    }

    editingHabit?.let { target ->
        HabitEditorDialog(
            dialogTitle = "Edit Daily Checkbox",
            initialLabel = target.label,
            initialCategory = target.category,
            onDismiss = { editingHabit = null },
            onConfirm = { label, cat ->
                onUpdateCustomHabit(target.id, label, cat)
                editingHabit = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HabitEditorDialog(
    dialogTitle: String,
    initialLabel: String,
    initialCategory: String,
    onDismiss: () -> Unit,
    onConfirm: (label: String, category: String) -> Unit
) {
    val categories = listOf("Study", "Health", "Focus", "Fitness", "Sleep", "Rest")
    var label by remember { mutableStateOf(initialLabel) }
    var category by remember { mutableStateOf(initialCategory.ifBlank { "Study" }) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(80); errorMsg = null },
                    label = { Text("Habit Label") },
                    placeholder = { Text("e.g. Solve 20 Maths PYQs on paper") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("habit_label_input")
                )
                Text(
                    text = "Category",
                    style = MaterialTheme.typography.labelMedium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = category.equals(cat, ignoreCase = true),
                            onClick = { category = cat },
                            label = { Text(cat, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
                if (errorMsg != null) {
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
                    val trimmed = label.trim()
                    if (trimmed.isEmpty()) {
                        errorMsg = "Please enter a habit title."
                    } else {
                        onConfirm(trimmed, category)
                    }
                },
                modifier = Modifier.testTag("save_habit_button")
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
