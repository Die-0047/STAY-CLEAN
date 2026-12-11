package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.CoachUiState
import com.example.ai.FlashcardUiState
import com.example.ai.GeneratedFlashcard
import com.example.data.SavedFlashcard
import com.example.data.TrackerStateDoc
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StudyCoachSheet(
    coachState: CoachUiState,
    flashcardState: FlashcardUiState,
    savedFlashcards: List<SavedFlashcard>,
    tracker: TrackerStateDoc,
    daysToTarget: Int,
    onAskPrompt: (String) -> Unit,
    onScanPhoto: (Uri) -> Unit,
    onSaveFlashcards: (List<GeneratedFlashcard>) -> Unit,
    onDeleteSavedFlashcard: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val extras = LocalAspectColors.current
    var promptText by remember { mutableStateOf("") }
    var showSavedDeck by remember { mutableStateOf(false) }
    val flippedScanCards = remember { mutableStateMapOf<Int, Boolean>() }
    val flippedSavedCards = remember { mutableStateMapOf<String, Boolean>() }
    val sheetScrollState = rememberScrollState()
    val responseScrollState = rememberScrollState()

    // Zero-permission Android Photo Picker (Google Play policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            flippedScanCards.clear()
            onScanPhoto(uri)
        }
    }

    val topTargetsSummary = listOf(tracker.top1, tracker.top2, tracker.top3)
        .filter { it.isNotBlank() }
        .joinToString("; ")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(sheetScrollState)
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = extras.amberAccent
                )
                Column {
                    Text(
                        text = "Gemini Study Coach",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "CBSE Class 10 (2026–27) quizzes, photo flashcards & exam strategy",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText
                    )
                }
            }

            // Photo-to-Recall CBSE Class 10 Flashcard Scanner Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = extras.cyanAccent.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = null,
                                tint = extras.cyanAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Photo-to-Recall Flashcards",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Pick a photo of NCERT pages or notes \u2192 5 CBSE Class 10 cards",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extras.mutedText
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = flashcardState !is FlashcardUiState.Loading,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.cyanAccent,
                            contentColor = Slate950
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scan_notes_flashcards_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (flashcardState is FlashcardUiState.Loading) {
                                "Scanning Notes with Gemini..."
                            } else {
                                "Scan Notes \u2192 5 CBSE Recall Cards"
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    when (flashcardState) {
                        is FlashcardUiState.Idle -> Unit
                        is FlashcardUiState.Loading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = extras.cyanAccent,
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = "Extracting CBSE Class 10 active-recall cards...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extras.cyanAccent
                                )
                            }
                        }
                        is FlashcardUiState.Error -> {
                            Text(
                                text = flashcardState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.roseAccent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        is FlashcardUiState.Success -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Tap any card to flip Question \u2194 Answer:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.amberAccent
                                )
                                flashcardState.cards.forEachIndexed { idx, card ->
                                    val revealed = flippedScanCards[idx] == true
                                    FlipFlashcardItem(
                                        subject = card.subject,
                                        question = card.question,
                                        answer = card.answer,
                                        revealed = revealed,
                                        onToggleFlip = { flippedScanCards[idx] = !revealed },
                                        onDelete = null
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onSaveFlashcards(flashcardState.cards) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.6f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("save_all_flashcards_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.BookmarkAdded,
                                        contentDescription = null,
                                        tint = extras.emeraldAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Save All ${flashcardState.cards.size} to Weak-Topic Deck",
                                        color = extras.emeraldAccent,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }

                    if (savedFlashcards.isNotEmpty()) {
                        HorizontalDivider(color = extras.glassBorder)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showSavedDeck = !showSavedDeck }
                                .padding(vertical = 4.dp)
                                .testTag("toggle_saved_flashcard_deck"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Style,
                                    contentDescription = null,
                                    tint = extras.amberAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Saved Weak-Topic Deck (${savedFlashcards.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = extras.amberAccent
                                )
                            }
                            Icon(
                                imageVector = if (showSavedDeck) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (showSavedDeck) "Collapse deck" else "Expand deck",
                                tint = extras.mutedText
                            )
                        }

                        if (showSavedDeck) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                savedFlashcards.take(20).forEach { saved ->
                                    val revealed = flippedSavedCards[saved.id] == true
                                    FlipFlashcardItem(
                                        subject = saved.subject,
                                        question = saved.question,
                                        answer = saved.answer,
                                        revealed = revealed,
                                        onToggleFlip = { flippedSavedCards[saved.id] = !revealed },
                                        onDelete = { onDeleteSavedFlashcard(saved.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickCoachChip(
                    label = "Quiz my Top 3",
                    onClick = {
                        val topic = topTargetsSummary.ifBlank { "CBSE Class 10 Maths proofs, Chemistry equations, and History revision" }
                        onAskPrompt(
                            "Create 3 crisp blind-recall CBSE Class 10 (2026-27 syllabus) exam questions (put short answers at the bottom) covering: $topic."
                        )
                    }
                )
                QuickCoachChip(
                    label = "Check my Scratch Notes",
                    onClick = {
                        val notes = tracker.scratchNotes.trim()
                        val prompt = if (notes.isNotBlank()) {
                            "Check these CBSE Class 10 recall notes for accuracy, highlight any mistakes or missing key points, and give 2 follow-up recall questions:\n\n$notes"
                        } else {
                            "Give me a 5-minute blind recall checklist for high-scoring CBSE Class 10 (2026-27) Maths & Science formulas."
                        }
                        onAskPrompt(prompt)
                    }
                )
                QuickCoachChip(
                    label = "${daysToTarget}d Countdown Plan",
                    onClick = {
                        onAskPrompt(
                            "I have $daysToTarget days left until ${tracker.countdownTitle} (Class 10 CBSE 2026-27) and my current streak is ${tracker.streakCount} days. Give me a crisp 4-bullet revision strategy to maximize marks using 40/10 deep focus blocks."
                        )
                    }
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = promptText,
                    onValueChange = { promptText = it.take(1000) },
                    placeholder = { Text("Ask a CBSE 10th formula, concept, or doubt...") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_coach_prompt_input")
                )
                Button(
                    onClick = {
                        if (promptText.isNotBlank()) {
                            onAskPrompt(promptText)
                            promptText = ""
                        }
                    },
                    enabled = promptText.isNotBlank() && coachState !is CoachUiState.Loading,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extras.cyanAccent,
                        contentColor = Slate950
                    ),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("ai_coach_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Ask Gemini",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = extras.inputSurface,
                border = BorderStroke(1.dp, extras.glassBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 300.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(responseScrollState)
                        .padding(14.dp)
                ) {
                    when (coachState) {
                        is CoachUiState.Idle -> {
                            Text(
                                text = "Tap a quick study chip above, scan a photo of your notes, or ask any CBSE Class 10 doubt to start.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = extras.mutedText
                            )
                        }
                        is CoachUiState.Loading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = extras.cyanAccent,
                                    strokeWidth = 2.5.dp
                                )
                                Text(
                                    text = "Thinking with Gemini...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = extras.cyanAccent
                                )
                            }
                        }
                        is CoachUiState.Streaming -> {
                            Text(
                                text = coachState.text,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.testTag("ai_coach_response_text")
                            )
                        }
                        is CoachUiState.Success -> {
                            Text(
                                text = coachState.text,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.testTag("ai_coach_response_text")
                            )
                        }
                        is CoachUiState.Error -> {
                            Text(
                                text = coachState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = extras.roseAccent,
                                modifier = Modifier.testTag("ai_coach_error_text")
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun FlipFlashcardItem(
    subject: String,
    question: String,
    answer: String,
    revealed: Boolean,
    onToggleFlip: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val extras = LocalAspectColors.current
    Surface(
        onClick = onToggleFlip,
        shape = RoundedCornerShape(12.dp),
        color = if (revealed) extras.emeraldAccent.copy(alpha = 0.12f) else extras.inputSurface,
        border = BorderStroke(
            1.dp,
            if (revealed) extras.emeraldAccent.copy(alpha = 0.5f) else extras.glassBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (revealed) "$subject \u2022 ANSWER" else "$subject \u2022 TAP TO REVEAL",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (revealed) extras.emeraldAccent else extras.cyanAccent,
                    fontWeight = FontWeight.Bold
                )
                if (onDelete != null) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete flashcard",
                            tint = extras.roseAccent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            Text(
                text = if (revealed) answer else question,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (revealed) FontWeight.Medium else FontWeight.SemiBold
            )
            if (revealed) {
                Text(
                    text = "Q: $question",
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.mutedText
                )
            }
        }
    }
}

@Composable
private fun QuickCoachChip(
    label: String,
    onClick: () -> Unit
) {
    val extras = LocalAspectColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = extras.cyanAccent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.4f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = extras.cyanAccent,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}
