package com.example.ui

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.DailyReflection
import com.example.data.StampPhotoFilter
import com.example.data.StudyStamp
import com.example.data.StudyStampPhotoStore
import com.example.data.TrackerStateDoc
import com.example.data.subjectAccentHex
import com.example.data.todayIsoDate
import com.example.shield.ShieldConfig
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

/**
 * Stop-motion Desk Photo Time-Lapse Flipbook inside the Stamp Book.
 * Plays all private on-device desk photos chronologically with adjustable speed (1x / 2x / 3x).
 */
@Composable
fun DeskFlipbookDialog(
    monthTitle: String,
    stamps: List<StudyStamp>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val extras = LocalAspectColors.current
    val ordered = remember(stamps) { stamps.sortedBy { it.createdAtMs } }

    var frameIndex by remember(ordered) { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var speedMultiplier by remember { mutableIntStateOf(2) } // 1x = 900ms, 2x = 450ms, 3x = 220ms

    val intervalMs = when (speedMultiplier) {
        1 -> 900L
        3 -> 220L
        else -> 450L
    }

    LaunchedEffect(isPlaying, ordered.size, intervalMs) {
        if (!isPlaying || ordered.size <= 1) return@LaunchedEffect
        while (isPlaying) {
            delay(intervalMs)
            frameIndex = (frameIndex + 1) % ordered.size
        }
    }

    val currentStamp = ordered.getOrNull(frameIndex)
    val frameBitmap by produceState<Bitmap?>(initialValue = null, currentStamp?.photoFileName) {
        val fileName = currentStamp?.photoFileName ?: return@produceState
        value = withContext(Dispatchers.IO) {
            StudyStampPhotoStore.loadStampBitmap(context, fileName, maxDim = 900)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extras.glassBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .testTag("desk_flipbook_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Movie, contentDescription = null, tint = extras.amberAccent)
                        Column {
                            Text(
                                text = "Desk Time-Lapse Flipbook",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "$monthTitle \u2022 ${ordered.size} desk frame${if (ordered.size == 1) "" else "s"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.mutedText
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close flipbook")
                    }
                }

                if (currentStamp == null) {
                    Text(
                        text = "Snap at least 1 desk photo in $monthTitle to play your stop-motion flipbook!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = extras.mutedText
                    )
                } else {
                    val subjectColor = Color(subjectAccentHex(currentStamp.subject))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF0F172A))
                    ) {
                        Crossfade(
                            targetState = frameBitmap,
                            label = "flipbookFrame"
                        ) { bmp ->
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Study desk frame ${frameIndex + 1}",
                                    contentScale = ContentScale.Crop,
                                    colorFilter = flipbookColorFilter(currentStamp.photoFilter()),
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = currentStamp.subject,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color.White.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        }

                        // Filmstrip top overlay badge
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                                    )
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = subjectColor.copy(alpha = 0.9f)
                            ) {
                                Text(
                                    text = "${currentStamp.subject} \u2022 ${currentStamp.durationMinutes}m",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = "FRAME ${frameIndex + 1}/${ordered.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        // Bottom date & chapter caption
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                                    )
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = currentStamp.dateIso,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            if (currentStamp.chapterTag.isNotBlank()) {
                                Text(
                                    text = currentStamp.chapterTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    LinearProgressIndicator(
                        progress = { ((frameIndex + 1).toFloat() / ordered.size.coerceAtLeast(1).toFloat()) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = extras.amberAccent,
                        trackColor = extras.glassBorder
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            IconButton(
                                onClick = {
                                    isPlaying = false
                                    frameIndex = if (frameIndex > 0) frameIndex - 1 else ordered.lastIndex
                                }
                            ) {
                                Icon(Icons.Default.SkipPrevious, contentDescription = "Previous frame")
                            }
                            Button(
                                onClick = { isPlaying = !isPlaying },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = extras.amberAccent,
                                    contentColor = Slate950
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("flipbook_play_pause_btn")
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (isPlaying) "Pause" else "Play")
                            }
                            IconButton(
                                onClick = {
                                    isPlaying = false
                                    frameIndex = (frameIndex + 1) % ordered.size
                                }
                            ) {
                                Icon(Icons.Default.SkipNext, contentDescription = "Next frame")
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(1, 2, 3).forEach { sp ->
                                val active = speedMultiplier == sp
                                Surface(
                                    onClick = { speedMultiplier = sp },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (active) extras.cyanAccent.copy(alpha = 0.22f) else extras.inputSurface,
                                    border = BorderStroke(1.dp, if (active) extras.cyanAccent else extras.glassBorder)
                                ) {
                                    Text(
                                        text = "${sp}x",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) extras.cyanAccent else MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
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

private fun flipbookColorFilter(filter: StampPhotoFilter): ColorFilter? = when (filter) {
    StampPhotoFilter.ORIGINAL -> null
    StampPhotoFilter.WARM_FILM -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                1.08f, 0.04f, 0f, 0f, 10f,
                0f, 1.02f, 0.02f, 0f, 4f,
                0f, 0f, 0.88f, 0f, -6f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
    StampPhotoFilter.SEPIA_JOURNAL -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.393f, 0.769f, 0.189f, 0f, 0f,
                0.349f, 0.686f, 0.168f, 0f, 0f,
                0.272f, 0.534f, 0.131f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
    StampPhotoFilter.CRISP_BW -> ColorFilter.colorMatrix(
        ColorMatrix().apply { setToSaturation(0f) }
    )
}

/**
 * Sunday Night "Weekly Wrap" 4-Card Interactive Story Recap:
 * Card 1: Week's Desk Stamps & Hours
 * Card 2: Top Subject & Chapters Stamped
 * Card 3: Evening Mood Trend & Distractions Defeated
 * Card 4: Next Week's AI Focus Goal CTA
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeeklyWrapStoryDialog(
    stamps: List<StudyStamp>,
    reflections: Map<String, DailyReflection>,
    shieldConfig: ShieldConfig,
    tracker: TrackerStateDoc,
    onAskAiNextWeekGoal: (prompt: String) -> Unit,
    onDismiss: () -> Unit
) {
    val extras = LocalAspectColors.current
    var cardIndex by remember { mutableIntStateOf(0) }

    val last7Dates = remember {
        val cal = Calendar.getInstance()
        (0..6).map { offset ->
            val c = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -offset) }
            todayIsoDate(c)
        }.toSet()
    }

    val weekStamps = remember(stamps, last7Dates) {
        stamps.filter { it.dateIso in last7Dates }
    }
    val weekMinutes = remember(weekStamps) { weekStamps.sumOf { it.durationMinutes } }
    val weekHoursLabel = remember(weekMinutes) {
        String.format(Locale.US, "%.1fh", weekMinutes / 60f)
    }
    val subjectTotals = remember(weekStamps) {
        weekStamps.groupBy { it.subject }
            .mapValues { (_, list) -> list.sumOf { it.durationMinutes } }
            .toList()
            .sortedByDescending { it.second }
    }
    val topSubject = subjectTotals.firstOrNull()?.first ?: "Maths"
    val weekChapters = remember(weekStamps) {
        weekStamps.mapNotNull { it.chapterTag.trim().takeIf { c -> c.isNotEmpty() } }.distinct().take(5)
    }
    val weekReflections = remember(reflections, last7Dates) {
        reflections.values.filter { it.dateIso in last7Dates }.sortedBy { it.dateIso }
    }

    val cardAccents = listOf(
        extras.cyanAccent,
        extras.amberAccent,
        extras.emeraldAccent,
        extras.roseAccent
    )
    val activeAccent = cardAccents[cardIndex]

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, activeAccent.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .testTag("weekly_wrap_story_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Top 4-segment story progress bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    repeat(4) { idx ->
                        Surface(
                            onClick = { cardIndex = idx },
                            shape = RoundedCornerShape(999.dp),
                            color = if (idx <= cardIndex) activeAccent else extras.glassBorder,
                            modifier = Modifier
                                .weight(1f)
                                .height(5.dp)
                        ) {}
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SUNDAY WEEKLY WRAP \u2022 ${cardIndex + 1}/4",
                        style = MaterialTheme.typography.labelMedium,
                        color = activeAccent,
                        fontWeight = FontWeight.ExtraBold
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close weekly wrap")
                    }
                }

                // Story Card Body
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = activeAccent.copy(alpha = 0.09f),
                    border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (cardIndex) {
                            0 -> {
                                Text(
                                    text = "THIS WEEK'S STAMPS",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = extras.cyanAccent,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${weekStamps.size}",
                                    style = MaterialTheme.typography.displayLarge,
                                    color = extras.cyanAccent,
                                    fontWeight = FontWeight.Black
                                )
                                Text(
                                    text = "$weekHoursLabel of focused desk time logged across the past 7 days.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center
                                )
                                if (weekStamps.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                                    ) {
                                        weekStamps.take(3).forEach { st ->
                                            MiniWrapStampPreview(stamp = st)
                                        }
                                    }
                                }
                            }

                            1 -> {
                                Text(
                                    text = "TOP SUBJECT CROWN",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = extras.amberAccent,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = topSubject,
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = Color(subjectAccentHex(topSubject)),
                                    fontWeight = FontWeight.Black
                                )
                                if (subjectTotals.isEmpty()) {
                                    Text(
                                        text = "Snap your first desk stamp this week to unlock subject rankings!",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = extras.mutedText,
                                        textAlign = TextAlign.Center
                                    )
                                } else {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        subjectTotals.take(4).forEach { (subj, mins) ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = subj,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "${mins}m",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = Color(subjectAccentHex(subj)),
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                            }
                                        }
                                    }
                                }
                                if (weekChapters.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        weekChapters.forEach { ch ->
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = extras.inputSurface
                                            ) {
                                                Text(
                                                    text = ch,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            2 -> {
                                Text(
                                    text = "MOOD & SHIELD WINS",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = extras.emeraldAccent,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = extras.inputSurface,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Icon(Icons.Default.Shield, contentDescription = null, tint = extras.emeraldAccent)
                                            Text(
                                                text = "${shieldConfig.weeklyDistractionsBlocked}",
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = extras.emeraldAccent
                                            )
                                            Text(
                                                text = "Distractions Defeated",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = extras.mutedText,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = extras.inputSurface,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                text = "\uD83D\uDD25",
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            Text(
                                                text = "${tracker.streakCount}d",
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = extras.amberAccent
                                            )
                                            Text(
                                                text = "Active Habit Streak",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = extras.mutedText,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }

                                if (weekReflections.isNotEmpty()) {
                                    Text(
                                        text = "Evening Moods: " + weekReflections.joinToString(" ") { it.mood().emoji },
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    weekReflections.lastOrNull()?.winText?.takeIf { it.isNotBlank() }?.let { win ->
                                        Text(
                                            text = "Latest Win: \"$win\"",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = extras.mutedText,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "Log a 30-second evening reflection before 11 PM to see your mood trend here!",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = extras.mutedText,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }

                            else -> {
                                Text(
                                    text = "NEXT WEEK'S FOCUS GOAL",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = extras.roseAccent,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Ready for an even stronger Monday?",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Let your AI Study Coach turn this week's ${weekStamps.size} stamps ($weekHoursLabel, top subject: $topSubject) and ${shieldConfig.weeklyDistractionsBlocked} Shield blocks into a crisp 3-point target for Monday.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extras.mutedText,
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = {
                                        val prompt = "Build a crisp 3-point CBSE Class 10 focus goal for next week based on my Sunday Weekly Wrap: " +
                                            "${weekStamps.size} study stamps ($weekHoursLabel total), top subject: $topSubject, " +
                                            "habit streak: ${tracker.streakCount} days, distractions defeated: ${shieldConfig.weeklyDistractionsBlocked}. " +
                                            "Keep it motivating and actionable for Monday morning."
                                        onDismiss()
                                        onAskAiNextWeekGoal(prompt)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = extras.roseAccent,
                                        contentColor = Slate950
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("weekly_wrap_ai_goal_btn")
                                ) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Generate 1-Tap AI Goal for Next Week")
                                }
                            }
                        }
                    }
                }

                // Story Back / Next Navigation
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    OutlinedButton(
                        onClick = { if (cardIndex > 0) cardIndex -= 1 },
                        enabled = cardIndex > 0
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Back")
                    }
                    if (cardIndex < 3) {
                        Button(
                            onClick = { cardIndex += 1 },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = activeAccent,
                                contentColor = Slate950
                            ),
                            modifier = Modifier.testTag("weekly_wrap_next_btn")
                        ) {
                            Text("Next")
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    } else {
                        OutlinedButton(onClick = onDismiss) {
                            Text("Done")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniWrapStampPreview(stamp: StudyStamp) {
    val context = LocalContext.current
    val bmp by produceState<Bitmap?>(initialValue = null, stamp.photoFileName) {
        value = withContext(Dispatchers.IO) {
            StudyStampPhotoStore.loadStampBitmap(context, stamp.photoFileName, maxDim = 240)
        }
    }
    val accent = Color(subjectAccentHex(stamp.subject))
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFFFFDF7),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.7f)),
        modifier = Modifier.width(86.dp)
    ) {
        Column(
            modifier = Modifier.padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF1E293B)),
                contentAlignment = Alignment.Center
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp!!.asImageBitmap(),
                        contentDescription = stamp.subject,
                        contentScale = ContentScale.Crop,
                        colorFilter = flipbookColorFilter(stamp.photoFilter()),
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = stamp.subject.take(4),
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Text(
                text = "${stamp.subject.take(7)} ${stamp.durationMinutes}m",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF0F172A),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
