package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ChapterMastery
import com.example.data.SyllabusChapter
import com.example.data.subjectAccentHex
import com.example.ui.theme.LocalAspectColors

private val SYLLABUS_SUBJECT_FILTERS = listOf("All", "Maths", "Science", "SST", "English", "Hindi")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SyllabusTrackerSheet(
    chapters: List<SyllabusChapter>,
    onCycleMastery: (chapterId: String, nextMastery: ChapterMastery) -> Unit,
    onDismiss: () -> Unit
) {
    val extras = LocalAspectColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedSubject by remember { mutableStateOf("All") }

    val filtered = remember(chapters, selectedSubject) {
        if (selectedSubject == "All") chapters else chapters.filter { it.subject == selectedSubject }
    }

    val totalPoints = (filtered.size * 2).coerceAtLeast(1)
    val earnedPoints = filtered.sumOf { it.mastery.level }
    val readinessFraction = (earnedPoints.toFloat() / totalPoints.toFloat()).coerceIn(0f, 1f)
    val readinessPct = (readinessFraction * 100f).toInt()
    val boardReadyCount = filtered.count { it.mastery == ChapterMastery.BOARD_READY }
    val revisedCount = filtered.count { it.mastery == ChapterMastery.REVISED }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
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
                    Icon(Icons.Default.MenuBook, contentDescription = null, tint = extras.cyanAccent)
                    Column {
                        Text(
                            text = "Class 10 Syllabus Tracker",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Auto-syncs whenever you tag a Study Stamp",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.mutedText
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close syllabus tracker")
                }
            }

            // Progress Overview Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = extras.inputSurface,
                border = BorderStroke(1.dp, extras.glassBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$selectedSubject Readiness",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$readinessPct%",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = extras.emeraldAccent
                        )
                    }
                    LinearProgressIndicator(
                        progress = { readinessFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = extras.emeraldAccent,
                        trackColor = extras.glassBorder
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "$boardReadyCount Board-Ready \u2022 $revisedCount Revised",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.mutedText
                        )
                        Text(
                            text = "${filtered.size} chapters",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.cyanAccent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Subject Filter Pills
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                SYLLABUS_SUBJECT_FILTERS.forEach { subj ->
                    val selected = selectedSubject == subj
                    val accent = if (subj == "All") extras.cyanAccent else Color(subjectAccentHex(subj))
                    Surface(
                        onClick = { selectedSubject = subj },
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) accent.copy(alpha = 0.2f) else extras.inputSurface,
                        border = BorderStroke(1.dp, if (selected) accent else extras.glassBorder),
                        modifier = Modifier.testTag("syllabus_filter_$subj")
                    ) {
                        Text(
                            text = subj,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            Text(
                text = "Tap any chapter badge to cycle: Not Started \u2192 Revised \u2192 Board-Ready",
                style = MaterialTheme.typography.labelSmall,
                color = extras.mutedText
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                items(filtered, key = { it.id }) { chapter ->
                    SyllabusChapterRow(
                        chapter = chapter,
                        onCycle = { onCycleMastery(chapter.id, chapter.mastery.next()) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SyllabusChapterRow(
    chapter: SyllabusChapter,
    onCycle: () -> Unit
) {
    val extras = LocalAspectColors.current
    val masteryColor = Color(chapter.mastery.accentHex)
    val subjectColor = Color(subjectAccentHex(chapter.subject))
    val statusIcon = when (chapter.mastery) {
        ChapterMastery.NOT_STARTED -> Icons.Default.RadioButtonUnchecked
        ChapterMastery.REVISED -> Icons.Default.CheckCircle
        ChapterMastery.BOARD_READY -> Icons.Default.Verified
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = extras.inputSurface,
        border = BorderStroke(
            1.dp,
            if (chapter.mastery == ChapterMastery.BOARD_READY) masteryColor.copy(alpha = 0.45f) else extras.glassBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCycle)
            .testTag("syllabus_row_${chapter.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = subjectColor.copy(alpha = 0.16f)
            ) {
                Text(
                    text = chapter.chapterNumber,
                    style = MaterialTheme.typography.labelSmall,
                    color = subjectColor,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = chapter.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = chapter.subject,
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.mutedText
                    )
                    if (chapter.stampedSessions > 0) {
                        Text(
                            text = "\u2022 ${chapter.stampedSessions} stamp${if (chapter.stampedSessions == 1) "" else "s"} synced",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.cyanAccent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = masteryColor.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, masteryColor.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = null,
                        tint = masteryColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = chapter.mastery.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = masteryColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
