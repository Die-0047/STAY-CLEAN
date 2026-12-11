package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DailyReflection
import com.example.data.ReflectionMood
import com.example.data.StudyStamp
import com.example.data.subjectAccentHex
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import java.util.Locale

private val QUICK_WIN_PROMPTS = listOf(
    "Stayed off Reels & Shorts during study slots",
    "Finished a tough Maths/Science chapter",
    "Completed 4+ daily habits & kept my streak",
    "Revised weak topics before bedtime"
)

data class SubjectMonthStat(
    val subject: String,
    val minutes: Int,
    val stampCount: Int,
    val color: Color,
    val chapters: List<String>
)

fun formatMinutesAsHoursMins(totalMinutes: Int): String {
    if (totalMinutes < 60) return "${totalMinutes}m"
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return if (m == 0) "${h}h" else "${h}h ${m}m"
}

/**
 * Monthly Subject Breakdown Donut & Bar Chart inside StampBookSheet.
 */
@Composable
fun MonthlySubjectBreakdownCard(
    monthStamps: List<StudyStamp>,
    monthTitle: String,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    val totalMinutes = remember(monthStamps) { monthStamps.sumOf { it.durationMinutes } }
    val stats = remember(monthStamps) {
        monthStamps
            .groupBy { it.subject }
            .map { (subject, list) ->
                SubjectMonthStat(
                    subject = subject,
                    minutes = list.sumOf { it.durationMinutes },
                    stampCount = list.size,
                    color = Color(subjectAccentHex(subject)),
                    chapters = list.map { it.chapterTag.trim() }.filter { it.isNotBlank() }.distinct().take(3)
                )
            }
            .sortedByDescending { it.minutes }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = extras.inputSurface,
        border = BorderStroke(1.dp, extras.glassBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("stamp_book_subject_breakdown")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                    Icon(
                        imageVector = Icons.Default.PieChart,
                        contentDescription = null,
                        tint = extras.cyanAccent,
                        modifier = Modifier.size(19.dp)
                    )
                    Column {
                        Text(
                            text = "Subject Focus Breakdown",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Stamped hours across subjects in $monthTitle",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }
                }
            }

            if (stats.isEmpty() || totalMinutes <= 0) {
                Text(
                    text = "Stamp your desk sessions by subject (Maths, Science, SST, English, Hindi) to see your monthly study balance here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Donut Chart
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(96.dp)
                    ) {
                        val trackColor = extras.glassBorder
                        Canvas(modifier = Modifier.size(88.dp)) {
                            val strokeW = 12.dp.toPx()
                            drawArc(
                                color = trackColor,
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = strokeW)
                            )
                            var startAngle = -90f
                            stats.forEach { stat ->
                                val sweep = (stat.minutes.toFloat() / totalMinutes.toFloat()) * 360f
                                val gap = if (stats.size > 1) 3f else 0f
                                drawArc(
                                    color = stat.color,
                                    startAngle = startAngle,
                                    sweepAngle = (sweep - gap).coerceAtLeast(2f),
                                    useCenter = false,
                                    style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                                )
                                startAngle += sweep
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = String.format(Locale.US, "%.1fh", totalMinutes / 60f),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "total",
                                fontSize = 10.sp,
                                color = extras.mutedText
                            )
                        }
                    }

                    // Stacked Color-Coded Subject Bars
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        stats.forEach { stat ->
                            val fraction = (stat.minutes.toFloat() / totalMinutes.toFloat()).coerceIn(0.05f, 1f)
                            val pct = ((stat.minutes * 100f) / totalMinutes).toInt()
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(stat.color)
                                        )
                                        Text(
                                            text = stat.subject,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "${formatMinutesAsHoursMins(stat.minutes)} ($pct%)",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = extras.mutedText
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(extras.glassBorder.copy(alpha = 0.5f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(fraction)
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(stat.color)
                                    )
                                }
                                if (stat.chapters.isNotEmpty()) {
                                    Text(
                                        text = stat.chapters.joinToString(" • "),
                                        fontSize = 10.sp,
                                        color = extras.mutedText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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

/**
 * Tucked inside the selected day's Stamp Book page right alongside desk stamps.
 */
@Composable
fun DayReflectionCard(
    dateIso: String,
    reflection: DailyReflection?,
    isToday: Boolean,
    onEditReflection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (reflection != null) {
            Color(reflection.mood().colorHex).copy(alpha = 0.12f)
        } else {
            extras.inputSurface
        },
        border = BorderStroke(
            1.dp,
            if (reflection != null) {
                Color(reflection.mood().colorHex).copy(alpha = 0.45f)
            } else {
                extras.glassBorder
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("day_reflection_card_$dateIso")
    ) {
        if (reflection != null) {
            val mood = reflection.mood()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(mood.colorHex).copy(alpha = 0.22f),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(text = mood.emoji, fontSize = 18.sp)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "EVENING REFLECTION • ${mood.label.uppercase(Locale.ENGLISH)}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        color = Color(mood.colorHex)
                    )
                    Text(
                        text = if (reflection.winText.isNotBlank()) {
                            "\"${reflection.winText}\""
                        } else {
                            "Logged ${mood.label.lowercase(Locale.ENGLISH)} mood before bedtime."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = onEditReflection,
                    modifier = Modifier.testTag("edit_day_reflection_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit evening reflection",
                        tint = extras.mutedText,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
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
                            text = if (isToday) "30-Second Evening Reflection" else "No reflection logged",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isToday) "Log 1-tap mood + 1 win before 11 PM Bedtime" else "Tap to tuck a quick mood & win onto this day",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }
                }
                OutlinedButton(
                    onClick = onEditReflection,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("add_day_reflection_button")
                ) {
                    Text("Log", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

/**
 * Proactive pre-bedtime prompt banner shown on the main app shell after 9:00 PM
 * until the student logs today's quick mood & 1 win.
 */
@Composable
fun EveningReflectionBannerCard(
    onOpenReflection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    Surface(
        onClick = onOpenReflection,
        shape = RoundedCornerShape(16.dp),
        color = extras.amberAccent.copy(alpha = 0.14f),
        border = BorderStroke(1.2.dp, extras.amberAccent.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("evening_reflection_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.NightsStay,
                contentDescription = null,
                tint = extras.amberAccent,
                modifier = Modifier.size(26.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Before 11 PM Bedtime • 30s Reflection",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = extras.amberAccent
                )
                Text(
                    text = "Tap to log today's mood + 1 win into your Stamp Book.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = extras.amberAccent
            ) {
                Text(
                    text = "Log Win",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Slate950,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

/**
 * Fast 30-Second Evening Reflection Dialog (1-tap Mood + 1 Win from Today).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EveningReflectionDialog(
    dateIso: String,
    existing: DailyReflection?,
    onSave: (moodId: String, winText: String) -> Unit,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val extras = LocalAspectColors.current
    val (dayMonth, year) = remember(dateIso) { formatPostmarkDate(dateIso) }
    var selectedMood by remember(existing) {
        mutableStateOf(existing?.mood() ?: ReflectionMood.PROUD)
    }
    var winDraft by remember(existing) {
        mutableStateOf(existing?.winText.orEmpty())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.NightsStay,
                contentDescription = null,
                tint = extras.amberAccent,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "30-Second Evening Reflection",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "$dayMonth $year • Tucked into your Stamp Book",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "HOW DID TODAY FEEL?",
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.mutedText,
                    fontWeight = FontWeight.Bold
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReflectionMood.entries.forEach { mood ->
                        val selected = selectedMood == mood
                        val color = Color(mood.colorHex)
                        Surface(
                            onClick = { selectedMood = mood },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) color.copy(alpha = 0.22f) else extras.inputSurface,
                            border = BorderStroke(
                                if (selected) 1.6.dp else 1.dp,
                                if (selected) color else extras.glassBorder
                            ),
                            modifier = Modifier.testTag("reflection_mood_${mood.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Text(text = mood.emoji, fontSize = 15.sp)
                                Text(
                                    text = mood.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = if (selected) color else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "1 WIN FROM TODAY",
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.mutedText,
                    fontWeight = FontWeight.Bold
                )

                OutlinedTextField(
                    value = winDraft,
                    onValueChange = { winDraft = it.take(140) },
                    placeholder = { Text("e.g. Solved 20 board numericals without checking Instagram") },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = extras.inputSurface,
                        unfocusedContainerColor = extras.inputSurface,
                        focusedBorderColor = extras.amberAccent,
                        unfocusedBorderColor = extras.glassBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reflection_win_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QUICK_WIN_PROMPTS.forEach { prompt ->
                        Surface(
                            onClick = { winDraft = prompt },
                            shape = RoundedCornerShape(999.dp),
                            color = extras.inputSurface,
                            border = BorderStroke(1.dp, extras.glassBorder)
                        ) {
                            Text(
                                text = "+ $prompt",
                                fontSize = 10.sp,
                                color = extras.mutedText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = extras.emeraldAccent,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Saved privately on this device only.",
                        fontSize = 11.sp,
                        color = extras.mutedText
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(selectedMood.id, winDraft.trim())
                    onDismiss()
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = extras.amberAccent,
                    contentColor = Slate950
                ),
                modifier = Modifier.testTag("save_reflection_button")
            ) {
                Text("Tuck into Stamp Book", fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            Row {
                if (existing != null && onDelete != null) {
                    TextButton(
                        onClick = {
                            onDelete()
                            onDismiss()
                        }
                    ) {
                        Text("Remove", color = extras.roseAccent)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Later")
                }
            }
        }
    )
}
