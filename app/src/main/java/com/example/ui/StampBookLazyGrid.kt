package com.example.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.StudyStamp
import com.example.data.subjectAccentHex
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class StampBookViewMode {
    GRID,
    SCRAPBOOK,
    CALENDAR
}

enum class StampDateFilter(val label: String) {
    THIS_MONTH("This Month"),
    TODAY("Today"),
    LAST_7_DAYS("Last 7 Days"),
    ALL_DATES("All Dates"),
    EXACT_DATE("Pick Date")
}

private val StampTilePaper = Color(0xFFFDF7EA)
private val StampTilePaperGold = Color(0xFFFEF3C7)
private val StampTileInk = Color(0xFF1F2430)
private val StampTileMuted = Color(0xFF5A5243)
private val StampTileBorder = Color(0xFFD6C7A9)

/**
 * Pure date filter for Study Stamps supporting Month, Today, Last 7 Days, All Dates, or an exact picked date.
 */
fun filterStampsByDate(
    stamps: List<StudyStamp>,
    dateFilter: StampDateFilter,
    monthPrefix: String,
    exactDateIso: String?,
    todayIso: String
): List<StudyStamp> = when (dateFilter) {
    StampDateFilter.ALL_DATES -> stamps
    StampDateFilter.TODAY -> stamps.filter { it.dateIso == todayIso }
    StampDateFilter.THIS_MONTH -> stamps.filter { it.dateIso.startsWith(monthPrefix) }
    StampDateFilter.LAST_7_DAYS -> {
        val cutoffIso = isoDateDaysAgo(6)
        stamps.filter { it.dateIso >= cutoffIso && it.dateIso <= todayIso }
    }
    StampDateFilter.EXACT_DATE -> {
        if (exactDateIso.isNullOrBlank()) stamps else stamps.filter { it.dateIso == exactDateIso }
    }
}

private fun isoDateDaysAgo(daysAgo: Int): String {
    val cal = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, -daysAgo)
    }
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
}

fun utcMillisToIsoDate(utcMillis: Long): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return sdf.format(Date(utcMillis))
}

fun isoDateToUtcMillis(dateIso: String?): Long? {
    if (dateIso.isNullOrBlank()) return null
    return runCatching {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        sdf.parse(dateIso)?.time
    }.getOrNull()
}

/**
 * Segmented switcher toggling between the optimized lazy-loading Stamp Grid
 * and the Monthly Calendar view.
 */
@Composable
fun StampBookViewModeBar(
    viewMode: StampBookViewMode,
    onSelectViewMode: (StampBookViewMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = extras.inputSurface,
        border = BorderStroke(1.dp, extras.glassBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            StampModeSegment(
                label = "Grid",
                icon = Icons.Default.GridView,
                selected = viewMode == StampBookViewMode.GRID,
                accent = extras.cyanAccent,
                onClick = { onSelectViewMode(StampBookViewMode.GRID) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("stamp_mode_grid")
            )
            StampModeSegment(
                label = "Scrapbook",
                icon = Icons.Default.AutoStories,
                selected = viewMode == StampBookViewMode.SCRAPBOOK,
                accent = extras.emeraldAccent,
                onClick = { onSelectViewMode(StampBookViewMode.SCRAPBOOK) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("stamp_mode_scrapbook")
            )
            StampModeSegment(
                label = "Calendar",
                icon = Icons.Default.CalendarMonth,
                selected = viewMode == StampBookViewMode.CALENDAR,
                accent = extras.amberAccent,
                onClick = { onSelectViewMode(StampBookViewMode.CALENDAR) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("stamp_mode_calendar")
            )
        }
    }
}

@Composable
private fun StampModeSegment(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = if (selected) accent else Color.Transparent,
        modifier = modifier
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Slate950 else extras.mutedText,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = if (selected) Slate950 else extras.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Unified Date + Subject filter panel placed directly above the LazyVerticalGrid
 * so users can pinpoint study session stamps by date window, exact date, and subject.
 */
@Composable
fun StampDateAndSubjectFilterPanel(
    dateFilteredStamps: List<StudyStamp>,
    filteredCount: Int,
    selectedDateFilter: StampDateFilter,
    exactDateIso: String?,
    selectedSubject: String?,
    onSelectDateFilter: (StampDateFilter) -> Unit,
    onOpenDatePicker: () -> Unit,
    onSelectSubject: (String?) -> Unit,
    onResetFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    val hasActiveFilter = selectedDateFilter != StampDateFilter.THIS_MONTH || selectedSubject != null
    val exactDateLabel = remember(exactDateIso) {
        if (exactDateIso.isNullOrBlank()) null
        else {
            val (dayMonth, year) = formatPostmarkDate(exactDateIso)
            "$dayMonth $year"
        }
    }
    val subjectCounts = remember(dateFilteredStamps) {
        dateFilteredStamps.groupingBy { it.subject }.eachCount()
            .entries
            .sortedByDescending { it.value }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = extras.inputSurface.copy(alpha = 0.75f),
        border = BorderStroke(1.dp, extras.glassBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("stamp_filter_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Filter header + live result count + quick reset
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
                        imageVector = Icons.Default.FilterList,
                        contentDescription = null,
                        tint = extras.cyanAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Filter by Date & Subject",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = extras.cyanAccent.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "$filteredCount",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = extras.cyanAccent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }

                if (hasActiveFilter) {
                    Surface(
                        onClick = onResetFilters,
                        shape = RoundedCornerShape(999.dp),
                        color = extras.roseAccent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, extras.roseAccent.copy(alpha = 0.45f)),
                        modifier = Modifier.testTag("stamp_filters_reset")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Reset filters",
                                tint = extras.roseAccent,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "Reset",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = extras.roseAccent
                            )
                        }
                    }
                }
            }

            // Row 1: Date Filter Pills + Exact Date Picker trigger
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                val quickPresets = listOf(
                    StampDateFilter.THIS_MONTH,
                    StampDateFilter.TODAY,
                    StampDateFilter.LAST_7_DAYS,
                    StampDateFilter.ALL_DATES
                )
                items(quickPresets, key = { it.name }) { preset ->
                    val active = selectedDateFilter == preset
                    Surface(
                        onClick = { onSelectDateFilter(preset) },
                        shape = RoundedCornerShape(999.dp),
                        color = if (active) extras.amberAccent.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (active) extras.amberAccent else extras.glassBorder
                        ),
                        modifier = Modifier.testTag("stamp_date_filter_${preset.name.lowercase(Locale.ENGLISH)}")
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (active) extras.amberAccent else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                        )
                    }
                }

                item(key = "exact_date_picker") {
                    val isExact = selectedDateFilter == StampDateFilter.EXACT_DATE && exactDateLabel != null
                    Surface(
                        onClick = onOpenDatePicker,
                        shape = RoundedCornerShape(999.dp),
                        color = if (isExact) extras.cyanAccent.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (isExact) extras.cyanAccent else extras.glassBorder
                        ),
                        modifier = Modifier.testTag("stamp_date_filter_pick_date")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DateRange,
                                contentDescription = "Pick specific date",
                                tint = if (isExact) extras.cyanAccent else extras.mutedText,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = exactDateLabel ?: "Pick Date",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isExact) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isExact) extras.cyanAccent else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Row 2: Subject Filter Pills
            if (subjectCounts.isNotEmpty() || selectedSubject != null) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    item(key = "filter_all_subjects") {
                        val isAll = selectedSubject == null
                        Surface(
                            onClick = { onSelectSubject(null) },
                            shape = RoundedCornerShape(999.dp),
                            color = if (isAll) extras.cyanAccent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (isAll) extras.cyanAccent else extras.glassBorder
                            ),
                            modifier = Modifier.testTag("stamp_filter_all")
                        ) {
                            Text(
                                text = "All Subjects (${dateFilteredStamps.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isAll) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isAll) extras.cyanAccent else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                            )
                        }
                    }

                    items(subjectCounts, key = { it.key }) { (subject, count) ->
                        val active = selectedSubject == subject
                        val accent = remember(subject) { Color(subjectAccentHex(subject)) }
                        Surface(
                            onClick = { onSelectSubject(if (active) null else subject) },
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) accent.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (active) accent else extras.glassBorder
                            ),
                            modifier = Modifier.testTag("stamp_filter_${subject.lowercase(Locale.ENGLISH)}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                                Text(
                                    text = "$subject ($count)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = if (active) accent else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Material 3 DatePickerDialog to filter the Study Stamp Book grid to an exact day.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StampExactDatePickerDialog(
    initialDateIso: String?,
    onDateSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val initialMillis = remember(initialDateIso) {
        isoDateToUtcMillis(initialDateIso) ?: System.currentTimeMillis()
    }
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = datePickerState.selectedDateMillis
                    if (millis != null) {
                        onDateSelected(utcMillisToIsoDate(millis))
                    }
                    onDismiss()
                },
                modifier = Modifier.testTag("stamp_date_picker_confirm")
            ) {
                Text("Apply", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    ) {
        DatePicker(state = datePickerState)
    }
}

/**
 * Lightweight, GPU-friendly Study Stamp grid tile built for smooth LazyVerticalGrid scrolling.
 * - Uses convex rounded clip + dashed postage stroke (no expensive non-convex path clipping)
 * - Reads compressed ~15 KB disk thumbnails cached in KB-bounded LruCache with fling deferral
 * - Fades decoded images in purely via GPU graphicsLayer alpha (zero recompositions)
 */
@Composable
fun LazyStampGridTile(
    stamp: StudyStamp,
    isGoldenSeal: Boolean,
    isScrolling: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val thumbBitmap = rememberStampImageBitmap(
        fileName = stamp.photoFileName,
        maxDim = 260,
        deferDecode = isScrolling
    )
    val imageAlpha by animateFloatAsState(
        targetValue = if (thumbBitmap != null) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "stamp_tile_fade"
    )
    val subjectColor = remember(stamp.subject) { Color(subjectAccentHex(stamp.subject)) }
    val photoFilter = remember(stamp.photoFilterId) { stampPhotoColorFilter(stamp.photoFilter()) }
    val inkColor = remember(stamp.inkColorId, isGoldenSeal) {
        if (isGoldenSeal) Color(0xFFB45309) else Color(stamp.inkColor().colorHex)
    }
    val (dayMonth, _) = remember(stamp.dateIso) { formatPostmarkDate(stamp.dateIso) }
    val dashedBorderColor = if (isGoldenSeal) Color(0xFFD97706) else StampTileBorder
    val tiltDeg = remember(stamp.id) { deterministicStampTiltDegrees(stamp.id) }
    val interactionSource = remember(stamp.id) { MutableInteractionSource() }

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(12.dp),
        color = if (isGoldenSeal) StampTilePaperGold else StampTilePaper,
        tonalElevation = 2.dp,
        shadowElevation = 3.dp,
        border = BorderStroke(
            width = if (isGoldenSeal) 1.5.dp else 1.dp,
            color = dashedBorderColor
        ),
        modifier = modifier
            .fillMaxWidth()
            .deskSpringPress(interactionSource)
            .graphicsLayer { rotationZ = tiltDeg }
            .metallicFoilSheen(enabled = isGoldenSeal, cornerRadius = 12.dp, intensity = 0.45f)
            .testTag("stamp_grid_tile_${stamp.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(7.dp)
                .drawBehind {
                    drawRoundRect(
                        color = dashedBorderColor.copy(alpha = 0.7f),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                        style = Stroke(
                            width = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                        )
                    )
                }
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Top micro postage ribbon
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = subjectColor
                ) {
                    Text(
                        text = stamp.subject.uppercase(Locale.ENGLISH),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.6.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                if (isGoldenSeal) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = "Golden seal",
                            tint = Color(0xFFB45309),
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "2X",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFFB45309)
                        )
                    }
                } else {
                    Text(
                        text = dayMonth,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = inkColor,
                        maxLines = 1
                    )
                }
            }

            // 4:3 Desk Photo Frame with lightweight placeholder & GPU alpha fade-in
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFFE7DEC8))
                    .border(0.8.dp, StampTileBorder, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (thumbBitmap == null) {
                    Icon(
                        imageVector = Icons.Default.PhotoCamera,
                        contentDescription = null,
                        tint = StampTileMuted.copy(alpha = 0.35f),
                        modifier = Modifier.size(22.dp)
                    )
                }
                if (thumbBitmap != null) {
                    Image(
                        bitmap = thumbBitmap,
                        contentDescription = "${stamp.subject} desk stamp on $dayMonth",
                        contentScale = ContentScale.Crop,
                        colorFilter = photoFilter,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = imageAlpha }
                    )
                }

                // Bottom-right duration stamp pill
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xCC111827))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "${stamp.durationMinutes}m",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        lineHeight = 11.sp
                    )
                }
            }

            // Footer metadata (chapter tag or note + postmark date when golden)
            val subtitle = when {
                stamp.chapterTag.isNotBlank() -> stamp.chapterTag
                stamp.note.isNotBlank() -> stamp.note
                else -> formatStampTime(stamp.createdAtMs)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = subtitle,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = StampTileInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isGoldenSeal) {
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = dayMonth,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = inkColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * On-demand full-resolution stamp inspector dialog opened when tapping a tile in the lazy grid.
 */
@Composable
fun StampDetailInspectDialog(
    stamp: StudyStamp,
    isGoldenSeal: Boolean,
    onDeleteRequest: () -> Unit,
    onDismiss: () -> Unit
) {
    val extras = LocalAspectColors.current
    val detailBitmap = rememberStampImageBitmap(stamp.photoFileName, maxDim = 540)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extras.glassBorder),
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Study Stamp Details",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_stamp_detail_dialog")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close stamp details",
                            tint = extras.mutedText
                        )
                    }
                }

                PerforatedPostageStampCard(
                    dateIso = stamp.dateIso,
                    durationMinutes = stamp.durationMinutes,
                    subject = stamp.subject,
                    chapterTag = stamp.chapterTag,
                    note = stamp.note,
                    bitmap = detailBitmap,
                    photoFilter = stamp.photoFilter(),
                    inkColor = stamp.inkColor(),
                    timestampLabel = formatStampTime(stamp.createdAtMs),
                    isGoldenSeal = isGoldenSeal,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDeleteRequest,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, extras.roseAccent.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = extras.roseAccent),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stamp_detail_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Delete Stamp", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, extras.glassBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Done", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
