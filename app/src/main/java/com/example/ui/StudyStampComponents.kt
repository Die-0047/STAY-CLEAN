package com.example.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Verified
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.data.STUDY_STAMP_DURATIONS
import com.example.data.STUDY_STAMP_SUBJECTS
import com.example.data.SUBJECT_CHAPTER_SUGGESTIONS
import com.example.data.StampInkColor
import com.example.data.StampMilestoneEvaluator
import com.example.data.StampPhotoFilter
import com.example.data.StudyStamp
import com.example.data.StudyStampPhotoStore
import com.example.data.subjectAccentHex
import com.example.data.todayIsoDate
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val StampPaperColor = Color(0xFFFDF7EA)
private val StampPaperBorder = Color(0xFFD6C7A9)
private val StampInkDark = Color(0xFF1F2430)
private val StampInkMuted = Color(0xFF5A5243)

/**
 * Returns a Compose ColorFilter implementing cozy vintage film, sepia journal, or crisp B&W filters.
 */
fun stampPhotoColorFilter(filter: StampPhotoFilter): ColorFilter? = when (filter) {
    StampPhotoFilter.ORIGINAL -> null
    StampPhotoFilter.WARM_FILM -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                1.10f, 0.05f, 0.00f, 0f, 10f,
                0.02f, 1.03f, 0.00f, 0f, 4f,
                0.00f, 0.00f, 0.88f, 0f, -6f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
    StampPhotoFilter.SEPIA_JOURNAL -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.393f, 0.769f, 0.189f, 0f, 6f,
                0.349f, 0.686f, 0.168f, 0f, 2f,
                0.272f, 0.534f, 0.131f, 0f, -4f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
    StampPhotoFilter.CRISP_BW -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.33f, 0.59f, 0.11f, 0f, -8f,
                0.33f, 0.59f, 0.11f, 0f, -8f,
                0.33f, 0.59f, 0.11f, 0f, -8f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
}

/**
 * Triggers a crisp, tactile ink-stamp "thump" vibration on Android devices.
 */
private fun triggerStampThumpHaptic(context: Context) {
    runCatching {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator == null || !vibrator.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val effect = if (vibrator.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(longArrayOf(0L, 40L, 24L, 18L), intArrayOf(0, 220, 0, 110), -1)
            } else {
                VibrationEffect.createOneShot(40L, VibrationEffect.DEFAULT_AMPLITUDE)
            }
            vibrator.vibrate(effect)
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(40L)
        }
    }
}

/**
 * Custom perforated postage stamp silhouette built as a single direct perimeter Path
 * (avoids expensive CPU PathOperation.Difference boolean ops).
 */
class PerforatedPostageStampShape(
    private val holeRadiusDp: Dp = 4.dp,
    private val holeSpacingDp: Dp = 13.dp
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val w = size.width
        val h = size.height
        val radius = with(density) { holeRadiusDp.toPx() }.coerceAtLeast(1.5f)
        val spacing = with(density) { holeSpacingDp.toPx() }.coerceAtLeast(radius * 2.6f)

        if (w <= radius * 4f || h <= radius * 4f) {
            return Outline.Rectangle(Rect(0f, 0f, w, h))
        }

        val hCount = ((w - spacing) / spacing).toInt().coerceIn(2, 24)
        val hStep = w / (hCount + 1)
        val vCount = ((h - spacing) / spacing).toInt().coerceIn(2, 24)
        val vStep = h / (vCount + 1)

        val path = Path().apply {
            moveTo(0f, 0f)

            // Top edge (left -> right)
            for (i in 1..hCount) {
                val cx = i * hStep
                lineTo((cx - radius).coerceAtLeast(0f), 0f)
                arcTo(
                    rect = Rect(cx - radius, -radius, cx + radius, radius),
                    startAngleDegrees = 180f,
                    sweepAngleDegrees = -180f,
                    forceMoveTo = false
                )
            }
            lineTo(w, 0f)

            // Right edge (top -> bottom)
            for (i in 1..vCount) {
                val cy = i * vStep
                lineTo(w, (cy - radius).coerceAtLeast(0f))
                arcTo(
                    rect = Rect(w - radius, cy - radius, w + radius, cy + radius),
                    startAngleDegrees = 270f,
                    sweepAngleDegrees = -180f,
                    forceMoveTo = false
                )
            }
            lineTo(w, h)

            // Bottom edge (right -> left)
            for (i in hCount downTo 1) {
                val cx = i * hStep
                lineTo((cx + radius).coerceAtMost(w), h)
                arcTo(
                    rect = Rect(cx - radius, h - radius, cx + radius, h + radius),
                    startAngleDegrees = 0f,
                    sweepAngleDegrees = -180f,
                    forceMoveTo = false
                )
            }
            lineTo(0f, h)

            // Left edge (bottom -> top)
            for (i in vCount downTo 1) {
                val cy = i * vStep
                lineTo(0f, (cy + radius).coerceAtMost(h))
                arcTo(
                    rect = Rect(-radius, cy - radius, radius, cy + radius),
                    startAngleDegrees = 90f,
                    sweepAngleDegrees = -180f,
                    forceMoveTo = false
                )
            }
            close()
        }
        return Outline.Generic(path)
    }
}

@Composable
fun rememberStampImageBitmap(
    fileName: String,
    maxDim: Int = 540,
    deferDecode: Boolean = false
): ImageBitmap? {
    val context = LocalContext.current
    var bitmap by remember(fileName, maxDim) {
        mutableStateOf(
            if (fileName.isBlank()) null
            else StudyStampPhotoStore.getCachedStampBitmap(fileName, maxDim)?.asImageBitmap()
        )
    }
    LaunchedEffect(fileName, maxDim, deferDecode) {
        if (fileName.isBlank()) {
            bitmap = null
            return@LaunchedEffect
        }
        if (bitmap != null) return@LaunchedEffect
        if (deferDecode) return@LaunchedEffect
        val loaded = StudyStampPhotoStore.loadStampBitmapAsync(context, fileName, maxDim)
        bitmap = loaded?.asImageBitmap()
    }
    return bitmap
}

@Composable
fun rememberPreviewUriBitmap(uri: Uri?): ImageBitmap? {
    val context = LocalContext.current
    var bitmap by remember(uri) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(uri) {
        bitmap = if (uri == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                StudyStampPhotoStore.loadPreviewBitmap(context, uri, maxDim = 540)?.asImageBitmap()
            }
        }
    }
    return bitmap
}

fun formatPostmarkDate(dateIso: String): Pair<String, String> {
    val parts = dateIso.split("-")
    if (parts.size != 3) return "TODAY" to "2026"
    val cal = Calendar.getInstance().apply {
        set(Calendar.YEAR, parts[0].toIntOrNull() ?: 2026)
        set(Calendar.MONTH, ((parts[1].toIntOrNull() ?: 1) - 1).coerceIn(0, 11))
        set(Calendar.DAY_OF_MONTH, (parts[2].toIntOrNull() ?: 1).coerceIn(1, 31))
    }
    val dayMonth = SimpleDateFormat("dd MMM", Locale.ENGLISH).format(cal.time).uppercase(Locale.ENGLISH)
    val year = parts[0]
    return dayMonth to year
}

fun formatStampTime(epochMs: Long): String {
    return SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date(epochMs))
}

@Composable
fun PerforatedPostageStampCard(
    dateIso: String,
    durationMinutes: Int,
    subject: String,
    note: String,
    bitmap: ImageBitmap?,
    modifier: Modifier = Modifier,
    chapterTag: String = "",
    photoFilter: StampPhotoFilter = StampPhotoFilter.ORIGINAL,
    inkColor: StampInkColor = StampInkColor.CRIMSON,
    timestampLabel: String? = null,
    isGoldenSeal: Boolean = false,
    onDelete: (() -> Unit)? = null
) {
    val shape = remember { PerforatedPostageStampShape(holeRadiusDp = 4.5.dp, holeSpacingDp = 14.dp) }
    val (dayMonth, year) = remember(dateIso) { formatPostmarkDate(dateIso) }
    val sealColor = remember(inkColor, isGoldenSeal) {
        if (isGoldenSeal) Color(0xFFB45309) else Color(inkColor.colorHex)
    }
    val subjectColor = remember(subject) { Color(subjectAccentHex(subject)) }
    val imageColorFilter = remember(photoFilter) { stampPhotoColorFilter(photoFilter) }

    Box(
        modifier = modifier
            .shadow(elevation = 4.dp, shape = RoundedCornerShape(4.dp), clip = false)
            .clip(shape)
            .background(if (isGoldenSeal) Color(0xFFFEF3C7) else StampPaperColor)
            .metallicFoilSheen(
                enabled = isGoldenSeal,
                cornerRadius = 4.dp,
                intensity = 0.46f
            )
            .padding(11.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = if (isGoldenSeal) 2.dp else 1.dp,
                    color = if (isGoldenSeal) Color(0xFFD97706) else StampPaperBorder,
                    shape = RoundedCornerShape(4.dp)
                )
        ) {
            // Color-coded subject corner triangle stripe at top-left
            Canvas(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .size(22.dp)
            ) {
                val cornerPath = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(size.width, 0f)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(cornerPath, color = subjectColor)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                // Top micro-postage bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isGoldenSeal) "★ 2X GOLDEN DESK SEAL" else "ASPECT STUDY POST",
                        fontSize = 9.sp,
                        letterSpacing = 1.3.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isGoldenSeal) Color(0xFFB45309) else StampInkMuted,
                        modifier = Modifier.padding(start = 10.dp)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (!timestampLabel.isNullOrBlank()) {
                            Text(
                                text = timestampLabel,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = StampInkMuted
                            )
                        }
                        if (onDelete != null) {
                            IconButton(
                                onClick = onDelete,
                                modifier = Modifier
                                    .size(24.dp)
                                    .testTag("delete_study_stamp_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Delete study stamp",
                                    tint = Color(0xFFB91C1C).copy(alpha = 0.85f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Desk Photo Frame + Circular Ink Postmark Overlay
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFFE7DEC8))
                        .border(1.dp, StampPaperBorder, RoundedCornerShape(4.dp))
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = "Study desk photo for $subject",
                            contentScale = ContentScale.Crop,
                            colorFilter = imageColorFilter,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddAPhoto,
                                contentDescription = null,
                                tint = StampInkMuted.copy(alpha = 0.65f),
                                modifier = Modifier.size(34.dp)
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Snap or pick your study desk",
                                style = MaterialTheme.typography.labelMedium,
                                color = StampInkMuted
                            )
                        }
                    }

                    // Authentic Circular Ink Postmark Seal in chosen ink color
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(64.dp)
                            .rotate(-12f),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeOuter = Stroke(width = 2.2.dp.toPx())
                            val strokeInner = Stroke(
                                width = 1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)
                            )
                            drawCircle(color = StampPaperColor.copy(alpha = 0.90f))
                            drawCircle(color = sealColor.copy(alpha = 0.92f), style = strokeOuter)
                            drawCircle(
                                color = sealColor.copy(alpha = 0.72f),
                                radius = size.minDimension * 0.39f,
                                style = strokeInner
                            )
                            if (inkColor == StampInkColor.GOLD_FOIL) {
                                drawCircle(
                                    color = Color(0xFFFDE047).copy(alpha = 0.45f),
                                    radius = size.minDimension * 0.44f,
                                    style = Stroke(width = 1.dp.toPx())
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = dayMonth,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = sealColor,
                                lineHeight = 11.sp
                            )
                            Text(
                                text = year,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = sealColor.copy(alpha = 0.85f),
                                lineHeight = 9.sp
                            )
                        }
                    }
                }

                // Postage Value (Minutes) + Color-Coded Subject Pill + Chapter Tag
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = subjectColor
                        ) {
                            Text(
                                text = subject.uppercase(Locale.ENGLISH),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }

                        if (chapterTag.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = subjectColor.copy(alpha = 0.14f),
                                border = BorderStroke(0.8.dp, subjectColor.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = chapterTag,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = StampInkDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "$durationMinutes",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            color = StampInkDark
                        )
                        Text(
                            text = "MIN",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = StampInkMuted,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                }

                if (note.isNotBlank()) {
                    Text(
                        text = "\"$note\"",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = StampInkMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Compact Entry Card shown in BOTH Focus Timer Tab and Streak/History Tab.
 */
@Composable
fun StudyStampEntryCard(
    stamps: List<StudyStamp>,
    habitStreakDays: Long = 0L,
    hasTodayReflection: Boolean = false,
    onSnapStamp: () -> Unit,
    onOpenStampBook: () -> Unit,
    onOpenReflection: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "stamp_entry"
) {
    val extras = LocalAspectColors.current
    val currentMonthPrefix = remember { todayIsoDate().take(7) }
    val monthStamps = remember(stamps, currentMonthPrefix) {
        stamps.filter { it.dateIso.startsWith(currentMonthPrefix) }
    }
    val monthDays = remember(monthStamps) { monthStamps.map { it.dateIso }.distinct().size }
    val monthMins = remember(monthStamps) { monthStamps.sumOf { it.durationMinutes } }
    val recentStamps = remember(stamps) { stamps.take(5) }
    val milestoneSummary = remember(stamps, habitStreakDays) {
        StampMilestoneEvaluator.evaluate(stamps, habitStreakDays)
    }
    val earnedStickers = milestoneSummary.unlockedBadges

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_card")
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
                    Icon(
                        imageVector = Icons.Default.AutoStories,
                        contentDescription = null,
                        tint = extras.amberAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Study Stamp Book",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (monthStamps.isEmpty()) {
                                "Snap your desk after studying • ${earnedStickers.size}/${milestoneSummary.badges.size} stickers"
                            } else {
                                "${monthStamps.size} stamps • $monthDays days • ${monthMins}m • ${earnedStickers.size} stickers"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = extras.emeraldAccent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.45f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = extras.emeraldAccent,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "On-Device",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = extras.emeraldAccent
                        )
                    }
                }
            }

            if (recentStamps.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(recentStamps, key = { it.id }) { stamp ->
                        MiniPostageStampTile(
                            stamp = stamp,
                            onClick = onOpenStampBook
                        )
                    }
                }
            } else {
                Surface(
                    onClick = onSnapStamp,
                    shape = RoundedCornerShape(12.dp),
                    color = extras.inputSurface,
                    border = BorderStroke(1.dp, extras.glassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(PerforatedPostageStampShape(2.5.dp, 8.dp))
                                .background(StampPaperColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = null,
                                tint = StampInkDark,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Collect Your First Study Stamp",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Each desk photo turns into a dated postage stamp stored privately on your phone.",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.mutedText
                            )
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onSnapStamp,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extras.amberAccent,
                        contentColor = Slate950
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${testTagPrefix}_snap_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("Snap Stamp", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }

                OutlinedButton(
                    onClick = onOpenStampBook,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${testTagPrefix}_book_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoStories,
                        contentDescription = null,
                        tint = extras.cyanAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Book (${stamps.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = extras.cyanAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (onOpenReflection != null) {
                    OutlinedButton(
                        onClick = onOpenReflection,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (hasTodayReflection) extras.emeraldAccent.copy(alpha = 0.6f)
                            else extras.amberAccent.copy(alpha = 0.55f)
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("${testTagPrefix}_reflect_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.NightsStay,
                            contentDescription = "Evening 30-second reflection",
                            tint = if (hasTodayReflection) extras.emeraldAccent else extras.amberAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPostageStampTile(
    stamp: StudyStamp,
    onClick: () -> Unit
) {
    val bmp = rememberStampImageBitmap(stamp.photoFileName, maxDim = 240)
    val shape = remember { PerforatedPostageStampShape(holeRadiusDp = 2.8.dp, holeSpacingDp = 9.dp) }
    val (dayMonth, _) = remember(stamp.dateIso) { formatPostmarkDate(stamp.dateIso) }
    val subjColor = remember(stamp.subject) { Color(subjectAccentHex(stamp.subject)) }
    val filter = remember(stamp.photoFilterId) { stampPhotoColorFilter(stamp.photoFilter()) }
    val inkColor = remember(stamp.inkColorId) { Color(stamp.inkColor().colorHex) }

    Box(
        modifier = Modifier
            .width(88.dp)
            .clip(shape)
            .background(StampPaperColor)
            .clickable(onClick = onClick)
            .padding(6.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(subjColor)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFFE5DAC2))
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = "${stamp.subject} desk stamp",
                        contentScale = ContentScale.Crop,
                        colorFilter = filter,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Text(
                text = "${stamp.durationMinutes}m • ${stamp.subject}",
                fontSize = 8.sp,
                fontWeight = FontWeight.ExtraBold,
                color = StampInkDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = dayMonth,
                fontSize = 7.sp,
                fontWeight = FontWeight.Bold,
                color = inkColor,
                maxLines = 1
            )
        }
    }
}

/**
 * Dialog for snapping a desk photo, selecting vintage filter, postmark ink color,
 * duration, subject & chapter tag, previewing live, and feeling an animated
 * ink-stamp press + haptic thump when saving!
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SnapStudyStampDialog(
    initialDurationMinutes: Int?,
    completedSessionLabel: String?,
    initialSubject: String? = null,
    initialChapterTag: String? = null,
    isGoldenSealEarned: Boolean = false,
    onSaveStamp: (
        photoUri: Uri,
        durationMinutes: Int,
        subject: String,
        chapterTag: String,
        note: String,
        photoFilterId: String,
        inkColorId: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val extras = LocalAspectColors.current

    var selectedPhotoUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var photoHintMessage by remember { mutableStateOf<String?>(null) }

    val selectedPhotoUri = remember(selectedPhotoUriString) {
        selectedPhotoUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
    }

    var selectedDuration by remember(initialDurationMinutes) {
        mutableIntStateOf((initialDurationMinutes ?: 50).coerceIn(5, 300))
    }
    var selectedSubject by remember(initialSubject) {
        mutableStateOf(initialSubject?.takeIf { it.isNotBlank() } ?: "Revision")
    }
    var chapterTagDraft by remember(initialChapterTag) {
        mutableStateOf(initialChapterTag?.take(48).orEmpty())
    }
    var noteDraft by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(StampPhotoFilter.WARM_FILM) }
    var selectedInkColor by remember(isGoldenSealEarned) {
        mutableStateOf(if (isGoldenSealEarned) StampInkColor.GOLD_FOIL else StampInkColor.CRIMSON)
    }

    // Ink Press tactile animation states (driven purely via GPU graphicsLayer)
    var isStamping by remember { mutableStateOf(false) }
    val stampScale = remember { Animatable(1f) }
    val stampTilt = remember { Animatable(0f) }
    val inkFlashAlpha = remember { Animatable(0f) }

    val previewBitmap = rememberPreviewUriBitmap(selectedPhotoUri)
    val todayKey = remember { todayIsoDate() }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val captured = pendingCameraUriString
        if (success && !captured.isNullOrBlank()) {
            selectedPhotoUriString = captured
            photoHintMessage = null
        }
    }

    fun launchCameraCapture() {
        val uri = StudyStampPhotoStore.createTempCaptureUri(context)
        if (uri == null) {
            photoHintMessage = "Could not prepare camera file. Try Choose Photo instead."
            return
        }
        pendingCameraUriString = uri.toString()
        val launched = runCatching { takePictureLauncher.launch(uri) }.isSuccess
        if (!launched) {
            photoHintMessage = "No camera app available right now. Use Choose Photo instead."
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            photoHintMessage = null
            launchCameraCapture()
        } else {
            photoHintMessage = "Camera access was declined. You can still pick a desk photo with Choose Photo."
        }
    }

    // Zero-permission Android Photo Picker (Google Play policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedPhotoUriString = uri.toString()
            photoHintMessage = null
        }
    }

    val durationOptions = remember(initialDurationMinutes) {
        if (initialDurationMinutes != null && initialDurationMinutes !in STUDY_STAMP_DURATIONS) {
            (STUDY_STAMP_DURATIONS + initialDurationMinutes).sorted()
        } else {
            STUDY_STAMP_DURATIONS
        }
    }

    val chapterSuggestions = remember(selectedSubject) {
        SUBJECT_CHAPTER_SUGGESTIONS[selectedSubject].orEmpty()
    }

    Dialog(
        onDismissRequest = { if (!isStamping) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extras.glassBorder),
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp)
                .heightIn(max = 780.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        if (!completedSessionLabel.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = extras.emeraldAccent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Verified,
                                        contentDescription = null,
                                        tint = extras.emeraldAccent,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "SESSION COMPLETE • ${initialDurationMinutes ?: 50}M",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = extras.emeraldAccent
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                        Text(
                            text = "Snap a Study Stamp",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = if (!completedSessionLabel.isNullOrBlank()) {
                                "Capture your study desk to commemorate $completedSessionLabel!"
                            } else {
                                "Customize filter, ink color, chapter tag & stamp your desk."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }

                    IconButton(
                        onClick = { if (!isStamping) onDismiss() },
                        modifier = Modifier.testTag("close_snap_stamp_dialog")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = extras.mutedText
                        )
                    }
                }

                // Live Perforated Postage Stamp Preview with GPU-Accelerated Tactile Ink-Press Animation
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.84f)
                            .graphicsLayer {
                                scaleX = stampScale.value
                                scaleY = stampScale.value
                                rotationZ = stampTilt.value
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        PerforatedPostageStampCard(
                            dateIso = todayKey,
                            durationMinutes = selectedDuration,
                            subject = selectedSubject,
                            chapterTag = chapterTagDraft.trim(),
                            note = noteDraft.trim(),
                            bitmap = previewBitmap,
                            photoFilter = selectedFilter,
                            inkColor = selectedInkColor,
                            isGoldenSeal = isGoldenSealEarned,
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Celebratory Ink-Press Overlay Ring on Save (animated on GPU layer)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(selectedInkColor.colorHex).copy(alpha = 0.18f),
                            border = BorderStroke(3.dp, Color(selectedInkColor.colorHex)),
                            modifier = Modifier.graphicsLayer {
                                alpha = inkFlashAlpha.value
                                rotationZ = -10f
                            }
                        ) {
                            Text(
                                text = "STAMPED!",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 2.4.sp,
                                color = Color(selectedInkColor.colorHex),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Camera + Photo Picker Row
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = {
                            val hasCam = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasCam) {
                                launchCameraCapture()
                            } else {
                                runCatching {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }.onFailure {
                                    photoHintMessage = "Could not request camera permission. Try Choose Photo."
                                }
                            }
                        },
                        enabled = !isStamping,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.cyanAccent,
                            contentColor = Slate950
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stamp_take_photo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Take Photo", style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = {
                            val launched = runCatching {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }.isSuccess
                            if (!launched) {
                                photoHintMessage = "Photo picker is unavailable on this device."
                            }
                        },
                        enabled = !isStamping,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stamp_pick_photo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = null,
                            tint = extras.amberAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Choose Photo",
                            style = MaterialTheme.typography.labelLarge,
                            color = extras.amberAccent
                        )
                    }
                }

                photoHintMessage?.let { hint ->
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.amberAccent
                    )
                }

                // Cozy Vintage Photo Filter Selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "VINTAGE PHOTO FILTER",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.mutedText,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StampPhotoFilter.entries.forEach { filter ->
                            val selected = selectedFilter == filter
                            Surface(
                                onClick = { selectedFilter = filter },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) extras.amberAccent.copy(alpha = 0.2f) else extras.inputSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) extras.amberAccent else extras.glassBorder
                                ),
                                modifier = Modifier.testTag("stamp_filter_${filter.id}")
                            ) {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) extras.amberAccent else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                // Custom Postmark Ink Color Swatches
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "POSTMARK INK COLOR",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.mutedText,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        StampInkColor.entries.forEach { ink ->
                            val selected = selectedInkColor == ink
                            val swatchColor = Color(ink.colorHex)
                            Surface(
                                onClick = { selectedInkColor = ink },
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) swatchColor.copy(alpha = 0.18f) else extras.inputSurface,
                                border = BorderStroke(
                                    if (selected) 1.8.dp else 1.dp,
                                    if (selected) swatchColor else extras.glassBorder
                                ),
                                modifier = Modifier.testTag("stamp_ink_${ink.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(swatchColor),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(10.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = ink.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                // Duration Selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "SESSION DURATION",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.mutedText,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        durationOptions.forEach { mins ->
                            val selected = selectedDuration == mins
                            Surface(
                                onClick = { selectedDuration = mins },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) extras.cyanAccent.copy(alpha = 0.2f) else extras.inputSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) extras.cyanAccent else extras.glassBorder
                                ),
                                modifier = Modifier.testTag("stamp_duration_$mins")
                            ) {
                                Text(
                                    text = "${mins}m",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) extras.cyanAccent else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                // Subject Selector (Color-Coded)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "SUBJECT TAG (COLOR-CODED)",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.mutedText,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        STUDY_STAMP_SUBJECTS.forEach { subject ->
                            val selected = selectedSubject == subject
                            val subjColor = Color(subjectAccentHex(subject))
                            Surface(
                                onClick = { selectedSubject = subject },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) subjColor.copy(alpha = 0.22f) else extras.inputSurface,
                                border = BorderStroke(
                                    if (selected) 1.5.dp else 1.dp,
                                    if (selected) subjColor else extras.glassBorder
                                ),
                                modifier = Modifier.testTag("stamp_subject_${subject.lowercase(Locale.ENGLISH)}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(subjColor)
                                    )
                                    Text(
                                        text = subject,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) subjColor else MaterialTheme.colorScheme.onSurface,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }

                // Chapter Tag + Quick Subject Suggestions
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "CHAPTER / TOPIC TAG (OPTIONAL)",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.mutedText,
                        fontWeight = FontWeight.Bold
                    )
                    if (chapterSuggestions.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            chapterSuggestions.forEach { ch ->
                                val active = chapterTagDraft.equals(ch, ignoreCase = true)
                                Surface(
                                    onClick = { chapterTagDraft = if (active) "" else ch },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (active) extras.cyanAccent.copy(alpha = 0.18f) else extras.inputSurface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (active) extras.cyanAccent else extras.glassBorder
                                    )
                                ) {
                                    Text(
                                        text = ch,
                                        fontSize = 11.sp,
                                        color = if (active) extras.cyanAccent else extras.mutedText,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = chapterTagDraft,
                        onValueChange = { chapterTagDraft = it.take(40) },
                        placeholder = { Text("e.g. Ch. 8 Trigonometry or Electricity") },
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
                            .testTag("stamp_chapter_input")
                    )
                }

                // Optional 1-line note
                OutlinedTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it.take(80) },
                    label = { Text("Optional desk note (max 80 chars)") },
                    placeholder = { Text("e.g. Solved 15 NCERT board proofs") },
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
                        .testTag("stamp_note_input")
                )

                // On-device privacy note
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = extras.emeraldAccent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Private & On-Device Only: Desk photos are saved locally and never uploaded.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText
                    )
                }

                // Save CTA with Crisp GPU Stamp-Press Animation & Haptic Thump
                Button(
                    onClick = {
                        val photo = selectedPhotoUri ?: return@Button
                        if (isStamping) return@Button
                        isStamping = true

                        // Start saving immediately in the background so there is zero wait after animation
                        onSaveStamp(
                            photo,
                            selectedDuration,
                            selectedSubject,
                            chapterTagDraft.trim(),
                            noteDraft.trim(),
                            selectedFilter.id,
                            selectedInkColor.id
                        )

                        scope.launch {
                            // Crisp ~260ms GPU thump animation
                            val liftJob = launch { stampScale.animateTo(1.06f, animationSpec = tween(65)) }
                            val tiltJob = launch { stampTilt.animateTo(-3f, animationSpec = tween(65)) }
                            liftJob.join()
                            tiltJob.join()

                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            triggerStampThumpHaptic(context)

                            val slamJob = launch { stampScale.animateTo(0.95f, animationSpec = tween(70)) }
                            val flashJob = launch { inkFlashAlpha.animateTo(1f, animationSpec = tween(70)) }
                            slamJob.join()
                            flashJob.join()

                            val settleScale = launch { stampScale.animateTo(1.0f, animationSpec = tween(110)) }
                            val settleTilt = launch { stampTilt.animateTo(0f, animationSpec = tween(110)) }
                            settleScale.join()
                            settleTilt.join()

                            delay(50L)
                            onDismiss()
                        }
                    },
                    enabled = selectedPhotoUri != null && !isStamping,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extras.emeraldAccent,
                        contentColor = Slate950
                    ),
                    contentPadding = PaddingValues(vertical = 13.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stamp_save_button")
                ) {
                    Text(
                        text = when {
                            isStamping -> "Pressing Ink Stamp..."
                            selectedPhotoUri != null -> "Stamp It into My Stamp Book!"
                            else -> "Take or Choose a Desk Photo First"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}
