package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ChapterMastery
import com.example.data.DangerZoneSummary
import com.example.data.MistakeCard
import com.example.data.MorningEnergyLevel
import com.example.data.PhoenixQuestState
import com.example.data.SavedFlashcard
import com.example.data.StudyStamp
import com.example.data.SyllabusChapter
import com.example.data.UniqueUpgradesSnapshot
import com.example.data.subjectAccentHex
import com.example.data.todayIsoDate
import com.example.ui.theme.LocalAspectColors

private data class MemoryLockCard(
    val tag: String,
    val frontPrompt: String,
    val backAnswer: String
)

private val FALLBACK_MEMORY_LOCK_CARDS = listOf(
    MemoryLockCard(
        tag = "Science • Electricity",
        frontPrompt = "State Joule's Law of Heating & SI unit of electrical power.",
        backAnswer = "H = I²Rt (heat is proportional to square of current, resistance & time). SI unit of Power is Watt (1 W = 1 J/s)."
    ),
    MemoryLockCard(
        tag = "Maths • Quadratics",
        frontPrompt = "When does ax² + bx + c = 0 have two equal real roots?",
        backAnswer = "When discriminant D = b² - 4ac = 0; both roots equal -b / 2a."
    ),
    MemoryLockCard(
        tag = "Science • Optics",
        frontPrompt = "Write Mirror Formula and Linear Magnification (m) for spherical mirrors.",
        backAnswer = "1/f = 1/v + 1/u  |  m = h'/h = -v/u (negative m = real & inverted)."
    ),
    MemoryLockCard(
        tag = "SST • Federalism",
        frontPrompt = "Name the 3 legislative lists in the Indian Constitution.",
        backAnswer = "Union List (Defence, Banking), State List (Police, Agriculture), Concurrent List (Education, Forests)."
    ),
    MemoryLockCard(
        tag = "Science • Life Processes",
        frontPrompt = "Where does complete digestion of carbohydrates, proteins & fats happen?",
        backAnswer = "Small Intestine (using bile from liver to emulsify fats, pancreatic enzymes, and intestinal juice; absorbed via villi)."
    )
)

@Composable
fun PreSleepMemoryLockDialog(
    stamps: List<StudyStamp>,
    mistakeCards: List<MistakeCard>,
    savedFlashcards: List<SavedFlashcard>,
    onDismiss: () -> Unit
) {
    val todayIso = remember { todayIsoDate() }
    val deck = remember(stamps, mistakeCards, savedFlashcards, todayIso) {
        val list = mutableListOf<MemoryLockCard>()
        stamps.filter { it.dateIso == todayIso }.take(3).forEach { stamp ->
            val chapterLabel = stamp.chapterTag.ifBlank { stamp.subject }
            list.add(
                MemoryLockCard(
                    tag = "Today's Stamp • ${stamp.subject}",
                    frontPrompt = "Recall 2 key concepts, formulas, or NCERT keywords from \"$chapterLabel\" (${stamp.durationMinutes}m stamped today).",
                    backAnswer = stamp.note.ifBlank {
                        "Say the main formula, SI unit, and 1 board-exam exception aloud softly before closing your eyes."
                    }
                )
            )
        }
        mistakeCards.filterNot { it.isMastered }.take(3).forEach { m ->
            if (list.size < 5) {
                list.add(
                    MemoryLockCard(
                        tag = "Mistake Fix • ${m.subject}",
                        frontPrompt = m.recallQuestion.ifBlank { m.questionSummary },
                        backAnswer = m.recallAnswer.ifBlank { m.conceptFix }
                    )
                )
            }
        }
        savedFlashcards.take(3).forEach { fc ->
            if (list.size < 5) {
                list.add(
                    MemoryLockCard(
                        tag = "Saved Card • ${fc.subject}",
                        frontPrompt = fc.question,
                        backAnswer = fc.answer
                    )
                )
            }
        }
        FALLBACK_MEMORY_LOCK_CARDS.forEach { fallback ->
            if (list.size < 5) list.add(fallback)
        }
        list.take(5)
    }

    var currentIndex by remember { mutableIntStateOf(0) }
    var answerRevealed by remember { mutableStateOf(false) }
    var completed by remember { mutableStateOf(false) }

    val oledBlack = Color(0xFF050507)
    val warmAmber = Color(0xFFF59E0B)
    val softParchment = Color(0xFFFDE68A)
    val dimMuted = Color(0xFFA8A29E)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(oledBlack)
                .padding(22.dp)
                .testTag("pre_sleep_memory_lock_dialog")
        ) {
            Column(
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.NightsStay, contentDescription = null, tint = warmAmber)
                        Column {
                            Text(
                                text = "2-MIN MEMORY LOCK",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = softParchment,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = "Ultra-dim OLED pre-sleep consolidation",
                                style = MaterialTheme.typography.labelSmall,
                                color = dimMuted
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_memory_lock_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close Memory Lock", tint = dimMuted)
                    }
                }

                if (completed) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color(0xFF100E09),
                        border = BorderStroke(1.dp, warmAmber.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bedtime,
                                contentDescription = null,
                                tint = warmAmber,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = "5/5 Memories Locked In",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = softParchment
                            )
                            Text(
                                text = "Your hippocampus consolidates what you review right before sleep. Put your phone face-down and protect your Sleep <11 PM streak.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = dimMuted,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = onDismiss,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = warmAmber,
                                    contentColor = oledBlack
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Goodnight & Sleep <11 PM", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    val card = deck[currentIndex]
                    Column(
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            deck.indices.forEach { i ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (i <= currentIndex) warmAmber else Color(0xFF292524)
                                        )
                                )
                            }
                        }

                        Text(
                            text = "CARD ${currentIndex + 1} OF ${deck.size} \u2022 ${card.tag.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = warmAmber,
                            fontWeight = FontWeight.Bold
                        )

                        Surface(
                            onClick = { answerRevealed = !answerRevealed },
                            shape = RoundedCornerShape(24.dp),
                            color = Color(0xFF100E09),
                            border = BorderStroke(1.dp, warmAmber.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("memory_lock_card")
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.padding(22.dp)
                            ) {
                                Text(
                                    text = card.frontPrompt,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = softParchment,
                                    lineHeight = 28.sp
                                )

                                if (answerRevealed) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = warmAmber.copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, warmAmber.copy(alpha = 0.3f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = card.backAnswer,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = softParchment.copy(alpha = 0.92f),
                                            modifier = Modifier.padding(14.dp)
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "Tap card to reveal answer quietly...",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = dimMuted
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = { answerRevealed = true },
                            border = BorderStroke(1.dp, warmAmber.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = softParchment),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text(if (answerRevealed) "Revealed" else "Reveal")
                        }

                        Button(
                            onClick = {
                                if (currentIndex + 1 >= deck.size) {
                                    completed = true
                                } else {
                                    currentIndex += 1
                                    answerRevealed = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = warmAmber,
                                contentColor = oledBlack
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("memory_lock_next_button")
                        ) {
                            Text(
                                text = if (currentIndex + 1 >= deck.size) "Lock Memory ✓" else "Next Card",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubjectPassportSheet(
    chapters: List<SyllabusChapter>,
    stamps: List<StudyStamp>,
    goldenStampIds: Set<String>,
    onDismiss: () -> Unit
) {
    val extras = LocalAspectColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val subjects = listOf("Maths", "Science", "SST", "English", "Hindi")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.MilitaryTech, contentDescription = null, tint = extras.amberAccent)
                    Column {
                        Text(
                            text = "CBSE Subject Passports",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Hit 100% Board-Ready to emboss a metallic Mastery Seal",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.mutedText
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_subject_passport_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close Passports")
                }
            }

            subjects.forEach { subj ->
                val subjChapters = chapters.filter { it.subject.equals(subj, ignoreCase = true) }
                val totalCount = subjChapters.size.coerceAtLeast(1)
                val boardReadyCount = subjChapters.count { it.mastery == ChapterMastery.BOARD_READY }
                val revisedCount = subjChapters.count { it.mastery == ChapterMastery.REVISED }
                val readinessPct = ((boardReadyCount * 100 + revisedCount * 50) / totalCount).coerceIn(0, 100)
                val conquered = subjChapters.isNotEmpty() && boardReadyCount == subjChapters.size

                val subjStamps = stamps.filter { it.subject.equals(subj, ignoreCase = true) }
                val stampedMinutes = subjStamps.sumOf { it.durationMinutes }
                val goldenCount = subjStamps.count { it.id in goldenStampIds }
                val accent = Color(subjectAccentHex(subj))

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (conquered) Color(0xFF1A1508) else extras.inputSurface,
                    border = BorderStroke(
                        width = if (conquered) 2.dp else 1.dp,
                        color = if (conquered) Color(0xFFF59E0B) else accent.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                                Text(
                                    text = "$subj Passport",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (goldenCount > 0) {
                                    Text(
                                        text = "★ ${goldenCount} Gold",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extras.amberAccent,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Text(
                                text = "$boardReadyCount/$totalCount Board-Ready \u2022 $revisedCount Revised \u2022 ${stampedMinutes}m stamped",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.mutedText
                            )
                            LinearProgressIndicator(
                                progress = { readinessPct / 100f },
                                color = if (conquered) Color(0xFFF59E0B) else accent,
                                trackColor = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .fillMaxWidth(0.92f)
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )
                        }

                        Spacer(Modifier.width(10.dp))

                        // Embossed Metallic Seal
                        val sealBrush = if (conquered) {
                            Brush.linearGradient(
                                listOf(Color(0xFFFDE68A), Color(0xFFF59E0B), Color(0xFFB45309))
                            )
                        } else {
                            Brush.linearGradient(
                                listOf(accent.copy(alpha = 0.25f), accent.copy(alpha = 0.12f))
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(sealBrush)
                                .metallicFoilSheen(
                                    enabled = true,
                                    cornerRadius = 36.dp,
                                    sheenTint = if (conquered) Color(0xFFFFFBEB) else Color.White,
                                    intensity = if (conquered) 0.56f else 0.30f
                                )
                                .border(
                                    width = 2.dp,
                                    color = if (conquered) Color(0xFFFEF3C7) else accent.copy(alpha = 0.5f),
                                    shape = CircleShape
                                )
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = if (conquered) Icons.Default.Verified else Icons.Default.MilitaryTech,
                                    contentDescription = null,
                                    tint = if (conquered) Color(0xFF451A03) else accent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = if (conquered) "CONQUERED" else "$readinessPct%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = if (conquered) 8.sp else 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (conquered) Color(0xFF451A03) else accent
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
fun CravingHeatmapCard(
    snapshot: UniqueUpgradesSnapshot,
    onAutoArmDangerZone: (DangerZoneSummary) -> Unit,
    onToggleLowDopamineDimmer: (Boolean) -> Unit
) {
    val extras = LocalAspectColors.current
    val hourlyCounts = remember(snapshot.cravingEvents) { snapshot.hourlyInterceptCounts() }
    val maxCount = (hourlyCounts.maxOrNull() ?: 1).coerceAtLeast(1)
    val dangerZones = remember(snapshot.cravingEvents) { snapshot.topDangerZones(2) }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Whatshot, contentDescription = null, tint = extras.roseAccent)
                Column {
                    Text(
                        text = "Distraction Craving Heatmap",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tracks exact hours & apps when Shield intercepts you",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.mutedText
                    )
                }
            }

            // 24-Hour Visual Bar Chart
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(extras.inputSurface)
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .testTag("craving_heatmap_chart")
            ) {
                val barCount = 24
                val gap = 4f
                val barW = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(3f)
                hourlyCounts.forEachIndexed { hour, count ->
                    val frac = if (count == 0) 0.08f else (count.toFloat() / maxCount.toFloat()).coerceIn(0.18f, 1f)
                    val barH = size.height * frac
                    val barColor = when {
                        count == 0 -> Color(0xFF475569).copy(alpha = 0.35f)
                        count == maxCount -> Color(0xFFF43F5E)
                        count >= (maxCount * 0.6f) -> Color(0xFFF59E0B)
                        else -> Color(0xFF22D3EE)
                    }
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(hour * (barW + gap), size.height - barH),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("12a", "6a", "12p", "6p", "11p").forEach { label ->
                    Text(label, style = MaterialTheme.typography.labelSmall, color = extras.mutedText)
                }
            }

            if (dangerZones.isEmpty()) {
                Text(
                    text = "No Shield intercepts logged yet. As Focus Shield catches distracting app opens, your peak Danger Zones will appear here with 1-tap Strict Lock.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    dangerZones.forEach { dz ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = extras.roseAccent.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, extras.roseAccent.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Danger Zone: ${dz.formattedHourWindow()}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = extras.roseAccent
                                    )
                                    Text(
                                        text = "${dz.totalCount} intercepts \u2022 Peak app: ${dz.topAppName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extras.mutedText
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onAutoArmDangerZone(dz) },
                                    border = BorderStroke(1.dp, extras.roseAccent.copy(alpha = 0.65f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = extras.roseAccent),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("auto_arm_danger_zone_${dz.hourOfDay}")
                                ) {
                                    Icon(Icons.Default.LockClock, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Auto-Arm", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Low-Dopamine Bedtime Dimmer Toggle
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = extras.amberAccent.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.NightsStay,
                            contentDescription = null,
                            tint = extras.amberAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Low-Dopamine Bedtime Dimmer",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Calm monochrome amber during 6 PM No-Screen & after 10:30 PM",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.mutedText
                            )
                        }
                    }
                    Switch(
                        checked = snapshot.lowDopamineDimmerEnabled,
                        onCheckedChange = onToggleLowDopamineDimmer,
                        modifier = Modifier.testTag("low_dopamine_dimmer_switch")
                    )
                }
            }
        }
    }
}

@Composable
fun PhoenixComebackCard(
    quest: PhoenixQuestState,
    todayCompletedHabits: Int,
    todayStampCount: Int,
    onClaimComeback: () -> Unit,
    onDismissQuest: () -> Unit
) {
    val extras = LocalAspectColors.current
    val habitsMet = todayCompletedHabits >= 5
    val stampsMet = todayStampCount >= 2
    val readyToClaim = habitsMet && stampsMet

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = extras.amberAccent.copy(alpha = 0.14f),
        border = BorderStroke(1.5.dp, extras.amberAccent.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("phoenix_comeback_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.LocalFireDepartment, contentDescription = null, tint = extras.amberAccent)
                    Column {
                        Text(
                            text = "Phoenix Comeback Quest",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = extras.amberAccent
                        )
                        Text(
                            text = "Recover +${quest.targetRestoreValue}d of your ${quest.lostStreakCount}d streak today — zero guilt!",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.mutedText
                        )
                    }
                }
                TextButton(onClick = onDismissQuest) {
                    Text("Skip", style = MaterialTheme.typography.labelSmall, color = extras.mutedText)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PhoenixRequirementPill(
                    label = "Habits: ${todayCompletedHabits.coerceAtMost(5)}/5",
                    met = habitsMet,
                    modifier = Modifier.weight(1f)
                )
                PhoenixRequirementPill(
                    label = "Stamps: ${todayStampCount.coerceAtMost(2)}/2",
                    met = stampsMet,
                    modifier = Modifier.weight(1f)
                )
            }

            Button(
                onClick = onClaimComeback,
                enabled = readyToClaim,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = extras.amberAccent,
                    contentColor = Color(0xFF0F172A)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("phoenix_claim_button")
            ) {
                Text(
                    text = if (readyToClaim) {
                        "Claim Phoenix Comeback (+${quest.targetRestoreValue}d Streak!)"
                    } else {
                        "Complete 5/6 Habits & 2 Study Stamps to Restore"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun PhoenixRequirementPill(
    label: String,
    met: Boolean,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    val tint = if (met) extras.emeraldAccent else extras.mutedText
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(vertical = 7.dp, horizontal = 8.dp)
        ) {
            if (met) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(label, style = MaterialTheme.typography.labelMedium, color = tint, fontWeight = FontWeight.Bold)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MorningEnergyMatcherCard(
    selectedEnergy: MorningEnergyLevel?,
    onSelectEnergy: (MorningEnergyLevel) -> Unit
) {
    val extras = LocalAspectColors.current
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("morning_energy_matcher_card"),
        contentPadding = PaddingValues(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        imageVector = Icons.Default.Bolt,
                        contentDescription = null,
                        tint = extras.amberAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Energy Matcher",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = selectedEnergy?.let { "${it.emoji} ${it.label} Energy" } ?: "Tap current energy",
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.cyanAccent
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MorningEnergyLevel.entries.forEach { level ->
                    val isSelected = selectedEnergy == level
                    Surface(
                        onClick = { onSelectEnergy(level) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) extras.cyanAccent.copy(alpha = 0.2f) else extras.inputSurface,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) extras.cyanAccent else extras.glassBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("energy_pill_${level.id}")
                    ) {
                        Text(
                            text = "${level.emoji} ${level.label}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) extras.cyanAccent else MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }
            }

            if (selectedEnergy != null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    selectedEnergy.recommendedSubjects.forEach { subj ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = extras.emeraldAccent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = "Best now: $subj",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.emeraldAccent,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                Text(
                    text = selectedEnergy.studyFocusTip,
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText
                )
            }
        }
    }
}
