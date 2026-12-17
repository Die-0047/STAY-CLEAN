package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DailyReflection
import com.example.data.StampAchievementBadge
import com.example.data.StampMilestoneEvaluator
import com.example.data.StudyStamp
import com.example.data.subjectAccentHex
import com.example.data.todayIsoDate
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private val WEEKDAY_HEADERS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private val StampPaperTileBg = Color(0xFFFDF7EA)

/**
 * Optimized Study Stamp Book powered by a single virtualized LazyVerticalGrid:
 * - Adaptive multi-column lazy-loading Stamp Grid (default) with subject filtering, fling-safe async
 *   thumbnails, and on-demand full-resolution inspection dialog
 * - 1-tap toggle to Monthly Calendar view with multi-session stacking & daily evening reflections
 * - Lazy-loaded Monthly Subject Breakdown chart and Collectible Milestone Sticker Vault
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StampBookSheet(
    stamps: List<StudyStamp>,
    habitStreakDays: Long = 0L,
    pinnedStickerIds: List<String> = emptyList(),
    reflectionsByDate: Map<String, DailyReflection> = emptyMap(),
    onTogglePinSticker: (String) -> Unit = {},
    onSaveReflection: (dateIso: String, moodId: String, winText: String) -> Unit = { _, _, _ -> },
    onDeleteReflection: (dateIso: String) -> Unit = {},
    onPosterToast: (message: String, accentAmber: Boolean) -> Unit = { _, _ -> },
    onSnapNewStamp: () -> Unit,
    onDeleteStamp: (String) -> Unit,
    goldenStampIds: Set<String> = emptySet(),
    onOpenSubjectPassports: (() -> Unit)? = null,
    onOpenWeeklyWrap: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val extras = LocalAspectColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val gridState = rememberLazyGridState()
    val isGridScrolling by remember(gridState) {
        derivedStateOf { gridState.isScrollInProgress }
    }

    val todayIso = remember { todayIsoDate() }
    val initCal = remember { Calendar.getInstance() }
    var displayYear by remember { mutableIntStateOf(initCal.get(Calendar.YEAR)) }
    var displayMonth by remember { mutableIntStateOf(initCal.get(Calendar.MONTH)) } // 0-indexed
    var selectedDateIso by remember { mutableStateOf(todayIso) }

    var viewMode by remember { mutableStateOf(StampBookViewMode.GRID) }
    var dateFilter by remember { mutableStateOf(StampDateFilter.THIS_MONTH) }
    var exactFilterDateIso by remember { mutableStateOf<String?>(null) }
    var selectedSubjectFilter by remember { mutableStateOf<String?>(null) }
    var showDatePickerDialog by remember { mutableStateOf(false) }

    var inspectedStamp by remember { mutableStateOf<StudyStamp?>(null) }
    var stampPendingDelete by remember { mutableStateOf<StudyStamp?>(null) }
    var inspectedBadge by remember { mutableStateOf<StampAchievementBadge?>(null) }
    var showPosterDialog by remember { mutableStateOf(false) }
    var showFlipbookDialog by remember { mutableStateOf(false) }
    var editingReflectionForDate by remember { mutableStateOf<String?>(null) }

    val milestoneSummary = remember(stamps, habitStreakDays) {
        StampMilestoneEvaluator.evaluate(stamps, habitStreakDays)
    }
    val decoratedPageStickers = remember(milestoneSummary, pinnedStickerIds) {
        val unlockedById = milestoneSummary.unlockedBadges.associateBy { it.id }
        val pinnedUnlocked = pinnedStickerIds.mapNotNull { unlockedById[it] }
        if (pinnedUnlocked.isNotEmpty()) {
            pinnedUnlocked.take(3)
        } else {
            milestoneSummary.unlockedBadges.takeLast(3)
        }
    }

    val stampsByDate = remember(stamps) {
        stamps.groupBy { it.dateIso }
    }

    val monthPrefix = remember(displayYear, displayMonth) {
        String.format(Locale.US, "%04d-%02d", displayYear, displayMonth + 1)
    }
    val monthStamps = remember(stamps, monthPrefix) {
        stamps.filter { it.dateIso.startsWith(monthPrefix) }
    }
    val monthStudiedDays = remember(monthStamps) {
        monthStamps.map { it.dateIso }.distinct().size
    }

    val dateFilteredGridStamps = remember(stamps, dateFilter, monthPrefix, exactFilterDateIso, todayIso) {
        filterStampsByDate(
            stamps = stamps,
            dateFilter = dateFilter,
            monthPrefix = monthPrefix,
            exactDateIso = exactFilterDateIso,
            todayIso = todayIso
        )
    }
    val filteredGridStamps = remember(dateFilteredGridStamps, selectedSubjectFilter) {
        if (selectedSubjectFilter == null) {
            dateFilteredGridStamps
        } else {
            dateFilteredGridStamps.filter { it.subject == selectedSubjectFilter }
        }
    }

    LaunchedEffect(dateFilteredGridStamps) {
        if (selectedSubjectFilter != null && dateFilteredGridStamps.none { it.subject == selectedSubjectFilter }) {
            selectedSubjectFilter = null
        }
    }

    val monthTitle = remember(displayYear, displayMonth) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, displayYear)
            set(Calendar.MONTH, displayMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(cal.time)
    }

    val calendarCells = remember(displayYear, displayMonth) {
        buildMonthCalendarCells(displayYear, displayMonth)
    }

    val selectedDayStamps = remember(stampsByDate, selectedDateIso) {
        stampsByDate[selectedDateIso].orEmpty().sortedByDescending { it.createdAtMs }
    }
    val selectedDayReflection = reflectionsByDate[selectedDateIso]

    val isDarkSheetTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("stamp_book_sheet")
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 152.dp),
            state = gridState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .archivalPaperBackdrop(isDarkTheme = isDarkSheetTheme)
                .navigationBarsPadding()
                .testTag("stamp_book_lazy_grid")
        ) {
            // 1. Top Header + Poster Export & Quick Snap Actions
            item(
                key = "header",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "header"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Study Stamp Book",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = extras.emeraldAccent,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "Desk photos stay privately on your device",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.mutedText
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { showPosterDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("stamp_book_export_poster_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Export monthly stamp poster",
                                tint = extras.cyanAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Poster", style = MaterialTheme.typography.labelLarge, color = extras.cyanAccent)
                        }

                        Button(
                            onClick = onSnapNewStamp,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = extras.amberAccent,
                                contentColor = Slate950
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("stamp_book_snap_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text("Snap", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // 2. Flipbook Time-Lapse + Passports + Weekly Wrap Strip
            item(
                key = "quick_actions",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "toolbar"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showFlipbookDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stamp_book_flipbook_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Movie,
                            contentDescription = null,
                            tint = extras.amberAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Play Flipbook (${monthStamps.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = extras.amberAccent
                        )
                    }

                    if (onOpenSubjectPassports != null) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenSubjectPassports()
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stamp_book_passports_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MilitaryTech,
                                contentDescription = null,
                                tint = extras.emeraldAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Passports",
                                style = MaterialTheme.typography.labelMedium,
                                color = extras.emeraldAccent
                            )
                        }
                    }

                    if (onOpenWeeklyWrap != null) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenWeeklyWrap()
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, extras.roseAccent.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stamp_book_weekly_wrap_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = extras.roseAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Wrap",
                                style = MaterialTheme.typography.labelMedium,
                                color = extras.roseAccent
                            )
                        }
                    }
                }
            }

            // 3. Month Navigator (shown for Calendar & This-Month Grid)
            if (viewMode == StampBookViewMode.CALENDAR || dateFilter == StampDateFilter.THIS_MONTH) {
                item(
                    key = "month_nav",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "month_nav"
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = extras.inputSurface,
                        border = BorderStroke(1.dp, extras.glassBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    if (displayMonth == 0) {
                                        displayMonth = 11
                                        displayYear -= 1
                                    } else {
                                        displayMonth -= 1
                                    }
                                },
                                modifier = Modifier.testTag("stamp_book_prev_month")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Previous month",
                                    tint = extras.cyanAccent
                                )
                            }

                            Text(
                                text = monthTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )

                            IconButton(
                                onClick = {
                                    if (displayMonth == 11) {
                                        displayMonth = 0
                                        displayYear += 1
                                    } else {
                                        displayMonth += 1
                                    }
                                },
                                modifier = Modifier.testTag("stamp_book_next_month")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Next month",
                                    tint = extras.cyanAccent
                                )
                            }
                        }
                    }
                }
            }

            // 4. Decorative Pinned Stickers + Month Status Stamp
            item(
                key = "stickers_banner",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "banner"
            ) {
                StampBookPageStickersBanner(
                    decoratedStickers = decoratedPageStickers,
                    studiedDaysInMonth = monthStudiedDays,
                    onStickerClick = { inspectedBadge = it }
                )
            }

            // 5. KPI Pills (reflects active filtered stamps in Grid mode, or Month in Calendar mode)
            item(
                key = "kpi_row",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "kpi"
            ) {
                val activeList = if (viewMode != StampBookViewMode.CALENDAR) filteredGridStamps else monthStamps
                val activeDays = remember(activeList) { activeList.map { it.dateIso }.distinct().size }
                val activeMins = remember(activeList) { activeList.sumOf { it.durationMinutes } }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    StampBookKpiPill(
                        value = activeList.size.toString(),
                        label = "Stamps",
                        accent = extras.amberAccent,
                        modifier = Modifier.weight(1f)
                    )
                    StampBookKpiPill(
                        value = activeDays.toString(),
                        label = "Days",
                        accent = extras.emeraldAccent,
                        modifier = Modifier.weight(1f)
                    )
                    StampBookKpiPill(
                        value = "${milestoneSummary.effectiveBestStreak}d",
                        label = "Streak",
                        accent = extras.roseAccent,
                        modifier = Modifier.weight(1f)
                    )
                    StampBookKpiPill(
                        value = formatMinutesAsHoursMins(activeMins),
                        label = "Focus",
                        accent = extras.cyanAccent,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 6. View Mode Switcher (Lazy Stamp Grid vs Monthly Calendar)
            item(
                key = "mode_bar",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "mode_bar"
            ) {
                StampBookViewModeBar(
                    viewMode = viewMode,
                    onSelectViewMode = { viewMode = it }
                )
            }

            if (viewMode == StampBookViewMode.GRID || viewMode == StampBookViewMode.SCRAPBOOK) {
                // 7a. Date & Subject Filtering Controls directly above the Stamp Grid / Scrapbook Pages
                item(
                    key = "date_subject_filters",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "filter_panel"
                ) {
                    StampDateAndSubjectFilterPanel(
                        dateFilteredStamps = dateFilteredGridStamps,
                        filteredCount = filteredGridStamps.size,
                        selectedDateFilter = dateFilter,
                        exactDateIso = exactFilterDateIso,
                        selectedSubject = selectedSubjectFilter,
                        onSelectDateFilter = { chosen ->
                            dateFilter = chosen
                            if (chosen != StampDateFilter.EXACT_DATE) {
                                exactFilterDateIso = null
                            }
                        },
                        onOpenDatePicker = { showDatePickerDialog = true },
                        onSelectSubject = { selectedSubjectFilter = it },
                        onResetFilters = {
                            dateFilter = StampDateFilter.THIS_MONTH
                            exactFilterDateIso = null
                            selectedSubjectFilter = null
                        }
                    )
                }

                // 7b. Virtualized Lazy-Loading Stamp Grid OR 3D Page-Curl Scrapbook Pager
                if (filteredGridStamps.isEmpty()) {
                    item(
                        key = "empty_grid",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "empty"
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = extras.inputSurface,
                            border = BorderStroke(1.dp, extras.glassBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(22.dp)
                            ) {
                                Text(
                                    text = if (stamps.isNotEmpty()) {
                                        "No study stamps match this date & subject filter."
                                    } else {
                                        "Your Stamp Book grid is ready! Snap a desk photo after any study session to start collecting."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extras.mutedText,
                                    textAlign = TextAlign.Center
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (stamps.isNotEmpty()) {
                                        OutlinedButton(
                                            onClick = {
                                                dateFilter = StampDateFilter.ALL_DATES
                                                exactFilterDateIso = null
                                                selectedSubjectFilter = null
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.6f))
                                        ) {
                                            Text("Show All (${stamps.size})", color = extras.amberAccent)
                                        }
                                    }
                                    Button(
                                        onClick = onSnapNewStamp,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = extras.cyanAccent,
                                            contentColor = Slate950
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CameraAlt,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Snap Stamp")
                                    }
                                }
                            }
                        }
                    }
                } else if (viewMode == StampBookViewMode.SCRAPBOOK) {
                    item(
                        key = "scrapbook_3d_pager",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "scrapbook_pager"
                    ) {
                        StampBookScrapbookPager(
                            stamps = filteredGridStamps,
                            goldenStampIds = goldenStampIds,
                            reflectionsByDate = reflectionsByDate,
                            isDarkTheme = isDarkSheetTheme,
                            onInspectStamp = { inspectedStamp = it },
                            onDeleteStampRequest = { stampPendingDelete = it }
                        )
                    }
                } else {
                    items(
                        items = filteredGridStamps,
                        key = { it.id },
                        contentType = { "stamp_grid_tile" }
                    ) { stamp ->
                        FlippableScrapbookStampCard(
                            stamp = stamp,
                            isGoldenSeal = stamp.id in goldenStampIds,
                            isScrolling = isGridScrolling,
                            dayReflection = reflectionsByDate[stamp.dateIso],
                            onInspectFull = { inspectedStamp = stamp },
                            onDeleteRequest = { stampPendingDelete = stamp }
                        )
                    }
                }
            } else {
                // 7c. Calendar Mode (lazily composed inside the same grid)
                item(
                    key = "calendar_grid",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "calendar"
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            WEEKDAY_HEADERS.forEach { dayName ->
                                Text(
                                    text = dayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.mutedText,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            calendarCells.chunked(7).forEach { weekRow ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    weekRow.forEach { cell ->
                                        if (cell == null) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        } else {
                                            val dayStamps = stampsByDate[cell.dateIso].orEmpty()
                                            CalendarStampCell(
                                                dayNumber = cell.dayNumber,
                                                dateIso = cell.dateIso,
                                                stamps = dayStamps,
                                                reflection = reflectionsByDate[cell.dateIso],
                                                isToday = cell.dateIso == todayIso,
                                                isSelected = cell.dateIso == selectedDateIso,
                                                isScrolling = isGridScrolling,
                                                onClick = { selectedDateIso = cell.dateIso },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item(
                    key = "selected_day_header",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "day_header"
                ) {
                    val (selDayMonth, selYear) = remember(selectedDateIso) { formatPostmarkDate(selectedDateIso) }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        HorizontalDivider(color = extras.glassBorder)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$selDayMonth $selYear",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = when (selectedDayStamps.size) {
                                    0 -> "No stamps yet"
                                    1 -> "1 session stamped"
                                    else -> "${selectedDayStamps.size} sessions stacked"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selectedDayStamps.isNotEmpty()) extras.amberAccent else extras.mutedText
                            )
                        }
                        DayReflectionCard(
                            dateIso = selectedDateIso,
                            reflection = selectedDayReflection,
                            isToday = selectedDateIso == todayIso,
                            onEditReflection = { editingReflectionForDate = selectedDateIso }
                        )
                    }
                }

                if (selectedDayStamps.isEmpty()) {
                    item(
                        key = "empty_day",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "empty"
                    ) {
                        val (selDayMonth, selYear) = remember(selectedDateIso) { formatPostmarkDate(selectedDateIso) }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = extras.inputSurface,
                            border = BorderStroke(1.dp, extras.glassBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(18.dp)
                            ) {
                                Text(
                                    text = if (selectedDateIso == todayIso) {
                                        "Your page for today is open! Finish a focus session or tap Snap to stamp your desk."
                                    } else {
                                        "No study stamps were logged on $selDayMonth $selYear."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extras.mutedText,
                                    textAlign = TextAlign.Center
                                )
                                if (selectedDateIso == todayIso) {
                                    Button(
                                        onClick = onSnapNewStamp,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = extras.cyanAccent,
                                            contentColor = Slate950
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CameraAlt,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Snap Today's Stamp")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(
                        items = selectedDayStamps,
                        key = { "day_${it.id}" },
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = { "full_stamp_card" }
                    ) { stamp ->
                        val bmp = rememberStampImageBitmap(
                            fileName = stamp.photoFileName,
                            maxDim = 540,
                            deferDecode = isGridScrolling
                        )
                        PerforatedPostageStampCard(
                            dateIso = stamp.dateIso,
                            durationMinutes = stamp.durationMinutes,
                            subject = stamp.subject,
                            chapterTag = stamp.chapterTag,
                            note = stamp.note,
                            bitmap = bmp,
                            photoFilter = stamp.photoFilter(),
                            inkColor = stamp.inkColor(),
                            timestampLabel = formatStampTime(stamp.createdAtMs),
                            isGoldenSeal = stamp.id in goldenStampIds,
                            onDelete = { stampPendingDelete = stamp },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // 8. Lazy-loaded Insights & Collectible Stickers Vault (only composed when scrolled down)
            item(
                key = "insights_divider",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "divider"
            ) {
                HorizontalDivider(
                    color = extras.glassBorder,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            item(
                key = "subject_breakdown",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "chart"
            ) {
                MonthlySubjectBreakdownCard(
                    monthStamps = monthStamps,
                    monthTitle = monthTitle
                )
            }

            item(
                key = "sticker_vault",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "vault"
            ) {
                StampBookStickerVaultCard(
                    summary = milestoneSummary,
                    pinnedStickerIds = pinnedStickerIds,
                    onSelectBadge = { inspectedBadge = it }
                )
            }
        }
    }

    if (showDatePickerDialog) {
        StampExactDatePickerDialog(
            initialDateIso = exactFilterDateIso ?: todayIso,
            onDateSelected = { chosenIso ->
                exactFilterDateIso = chosenIso
                dateFilter = StampDateFilter.EXACT_DATE
            },
            onDismiss = { showDatePickerDialog = false }
        )
    }

    inspectedStamp?.let { target ->
        StampDetailInspectDialog(
            stamp = target,
            isGoldenSeal = target.id in goldenStampIds,
            onDeleteRequest = {
                inspectedStamp = null
                stampPendingDelete = target
            },
            onDismiss = { inspectedStamp = null }
        )
    }

    if (showPosterDialog) {
        MonthlyPosterExportDialog(
            year = displayYear,
            monthZeroIndexed = displayMonth,
            monthTitle = monthTitle,
            monthStamps = monthStamps,
            pinnedStickers = decoratedPageStickers,
            effectiveStreakDays = milestoneSummary.effectiveBestStreak,
            onResultToast = onPosterToast,
            onDismiss = { showPosterDialog = false }
        )
    }

    editingReflectionForDate?.let { targetDate ->
        EveningReflectionDialog(
            dateIso = targetDate,
            existing = reflectionsByDate[targetDate],
            onSave = { moodId, winText ->
                onSaveReflection(targetDate, moodId, winText)
            },
            onDelete = {
                onDeleteReflection(targetDate)
            },
            onDismiss = { editingReflectionForDate = null }
        )
    }

    inspectedBadge?.let { current ->
        val freshBadge = milestoneSummary.badges.firstOrNull { it.id == current.id } ?: current
        StampBadgeDetailDialog(
            badge = freshBadge,
            isPinned = freshBadge.id in pinnedStickerIds,
            onTogglePin = { onTogglePinSticker(freshBadge.id) },
            onDismiss = { inspectedBadge = null }
        )
    }

    stampPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { stampPendingDelete = null },
            title = { Text("Delete Study Stamp?") },
            text = {
                Text(
                    "Remove this ${target.durationMinutes}m ${target.subject} stamp and its local desk photo from your Stamp Book?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteStamp(target.id)
                        stampPendingDelete = null
                    }
                ) {
                    Text("Delete", color = extras.roseAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { stampPendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showFlipbookDialog) {
        DeskFlipbookDialog(
            monthTitle = monthTitle,
            stamps = monthStamps,
            onDismiss = { showFlipbookDialog = false }
        )
    }
}

private data class CalendarDayCellData(
    val dayNumber: Int,
    val dateIso: String
)

private fun buildMonthCalendarCells(year: Int, monthZeroIndexed: Int): List<CalendarDayCellData?> {
    val cal = Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, monthZeroIndexed)
        set(Calendar.DAY_OF_MONTH, 1)
    }
    val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
    val leadingBlanks = (firstDayOfWeek + 5) % 7
    val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

    val list = mutableListOf<CalendarDayCellData?>()
    repeat(leadingBlanks) { list.add(null) }
    for (day in 1..maxDay) {
        val iso = String.format(Locale.US, "%04d-%02d-%02d", year, monthZeroIndexed + 1, day)
        list.add(CalendarDayCellData(dayNumber = day, dateIso = iso))
    }
    while (list.size % 7 != 0) {
        list.add(null)
    }
    return list
}

@Composable
private fun CalendarStampCell(
    dayNumber: Int,
    dateIso: String,
    stamps: List<StudyStamp>,
    reflection: DailyReflection?,
    isToday: Boolean,
    isSelected: Boolean,
    isScrolling: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    val latestStamp = stamps.firstOrNull()
    val thumbBitmap = rememberStampImageBitmap(
        fileName = latestStamp?.photoFileName.orEmpty(),
        maxDim = 160,
        deferDecode = isScrolling
    )

    Box(
        modifier = modifier
            .aspectRatio(0.84f)
            .clip(RoundedCornerShape(8.dp))
            .then(
                if (isSelected) {
                    Modifier.border(2.dp, extras.cyanAccent, RoundedCornerShape(8.dp))
                } else if (isToday) {
                    Modifier.border(1.5.dp, extras.amberAccent.copy(alpha = 0.75f), RoundedCornerShape(8.dp))
                } else {
                    Modifier.border(0.8.dp, extras.glassBorder, RoundedCornerShape(8.dp))
                }
            )
            .background(
                if (latestStamp != null) Color.Transparent else extras.inputSurface.copy(alpha = 0.65f)
            )
            .clickable(onClick = onClick)
            .padding(2.dp)
            .testTag("stamp_cal_day_$dateIso"),
        contentAlignment = Alignment.Center
    ) {
        if (latestStamp != null) {
            val subjColor = remember(latestStamp.subject) { Color(subjectAccentHex(latestStamp.subject)) }
            val filter = remember(latestStamp.photoFilterId) { stampPhotoColorFilter(latestStamp.photoFilter()) }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(6.dp))
                    .background(StampPaperTileBg)
                    .padding(3.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Color-coded subject accent bar along top edge of mini stamp
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(subjColor)
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (thumbBitmap != null) {
                            Image(
                                bitmap = thumbBitmap,
                                contentDescription = "Stamp on day $dayNumber",
                                contentScale = ContentScale.Crop,
                                colorFilter = filter,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(bottomStart = 2.dp, bottomEnd = 2.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(subjColor.copy(alpha = 0.25f))
                            )
                        }
                    }
                }

                // Day number chip in bottom-left
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0xCC111827))
                        .padding(horizontal = 3.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = dayNumber.toString(),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        lineHeight = 9.sp
                    )
                }

                // Subtle mood indicator in bottom-right if Evening Reflection logged
                if (reflection != null) {
                    Text(
                        text = reflection.mood().emoji,
                        fontSize = 9.sp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(1.dp)
                    )
                }
            }

            // Stacked sessions count badge in top-right when > 1 session on this day
            if (stamps.size > 1) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(extras.amberAccent)
                        .border(1.dp, Slate950, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${stamps.size}",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        color = Slate950,
                        lineHeight = 10.sp
                    )
                }
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = dayNumber.toString(),
                    fontSize = 11.sp,
                    fontWeight = if (isToday) FontWeight.ExtraBold else FontWeight.Medium,
                    color = if (isToday) extras.amberAccent else extras.mutedText
                )
                if (reflection != null) {
                    Text(text = reflection.mood().emoji, fontSize = 9.sp)
                }
            }
        }
    }
}

@Composable
private fun StampBookKpiPill(
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = extras.inputSurface,
        border = BorderStroke(1.dp, extras.glassBorder),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = extras.mutedText,
                maxLines = 1
            )
        }
    }
}
