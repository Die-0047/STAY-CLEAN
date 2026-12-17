package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Psychology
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.CoachChatMessage
import com.example.ai.FlashcardUiState
import com.example.ai.GeneratedFlashcard
import com.example.ai.StudentLiveContext
import com.example.data.SavedFlashcard
import com.example.data.TrackerStateDoc
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StudyCoachSheet(
    chatMessages: List<CoachChatMessage>,
    chatSending: Boolean,
    chatError: String?,
    deepReasoningEnabled: Boolean,
    liveContext: StudentLiveContext,
    flashcardState: FlashcardUiState,
    savedFlashcards: List<SavedFlashcard>,
    tracker: TrackerStateDoc,
    daysToTarget: Int,
    onToggleDeepReasoning: (Boolean) -> Unit,
    onSendMessage: (prompt: String, imageUri: Uri?) -> Unit,
    onClearChat: () -> Unit,
    onScanPhoto: (Uri) -> Unit,
    onSaveFlashcards: (List<GeneratedFlashcard>) -> Unit,
    onDeleteSavedFlashcard: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val extras = LocalAspectColors.current
    var promptText by remember { mutableStateOf("") }
    var attachedChatPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var showFlashcardScanner by remember { mutableStateOf(false) }
    var showSavedDeck by remember { mutableStateOf(false) }
    val flippedScanCards = remember { mutableStateMapOf<Int, Boolean>() }
    val flippedSavedCards = remember { mutableStateMapOf<String, Boolean>() }
    val sheetScrollState = rememberScrollState()
    val chatScrollState = rememberScrollState()

    // Auto-scroll chat log to bottom when new messages or streaming chunks arrive
    LaunchedEffect(chatMessages.size, chatMessages.lastOrNull()?.text?.length) {
        if (chatMessages.isNotEmpty()) {
            chatScrollState.animateScrollTo(chatScrollState.maxValue)
        }
    }

    // Zero-permission Android Photo Picker for Flashcard Scanner
    val flashcardPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            flippedScanCards.clear()
            showFlashcardScanner = true
            onScanPhoto(uri)
        }
    }

    // Zero-permission Android Photo Picker for inline Coach Chat doubt photos
    val chatPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            attachedChatPhotoUri = uri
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
                .padding(horizontal = 18.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Deep Reasoning Toggle + Clear Chat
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
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = if (deepReasoningEnabled) extras.amberAccent else extras.cyanAccent
                    )
                    Column {
                        Text(
                            text = "Scholar AI",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = if (deepReasoningEnabled) {
                                "Deep Reasoning ON • Multi-step STEM & proofs"
                            } else {
                                "Live-context memory • Photo doubts & flashcards"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (deepReasoningEnabled) extras.amberAccent else extras.mutedText
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        onClick = { onToggleDeepReasoning(!deepReasoningEnabled) },
                        shape = RoundedCornerShape(999.dp),
                        color = if (deepReasoningEnabled) {
                            extras.amberAccent.copy(alpha = 0.22f)
                        } else {
                            extras.inputSurface
                        },
                        border = BorderStroke(
                            1.dp,
                            if (deepReasoningEnabled) extras.amberAccent else extras.glassBorder
                        ),
                        modifier = Modifier.testTag("ai_deep_reasoning_toggle")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Psychology,
                                contentDescription = "Toggle Deep Reasoning",
                                tint = if (deepReasoningEnabled) extras.amberAccent else extras.mutedText,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (deepReasoningEnabled) "Deep" else "Fast",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (deepReasoningEnabled) extras.amberAccent else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    if (chatMessages.isNotEmpty()) {
                        IconButton(
                            onClick = onClearChat,
                            modifier = Modifier.testTag("ai_clear_chat_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = "Clear chat memory",
                                tint = extras.mutedText
                            )
                        }
                    }
                }
            }

            // Live App Context Awareness Strip
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = extras.emeraldAccent.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.32f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = buildString {
                        append("Live Context Synced: ")
                        append(liveContext.dayMode.replaceFirstChar { it.uppercase() })
                        append(" • ")
                        append("${liveContext.habitsDone}/${liveContext.habitsTotal} habits")
                        append(" • ")
                        append("${liveContext.streakCount}d streak")
                        if (liveContext.weakChapters.isNotEmpty()) {
                            append(" • Focus: ${liveContext.weakChapters.first()}")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.emeraldAccent,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }

            // Multi-Turn Chat Stream Box
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = extras.inputSurface,
                border = BorderStroke(1.dp, extras.glassBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 190.dp, max = 330.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(chatScrollState)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (chatMessages.isEmpty()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(4.dp)
                        ) {
                            Text(
                                text = "Ask follow-up doubts, attach a textbook photo, or turn on Deep Reasoning for tough Maths & Science derivations.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = extras.mutedText
                            )
                            Text(
                                text = "Gemini remembers your full conversation and sees your live schedule, habits, and weak chapters automatically.",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.cyanAccent
                            )
                        }
                    } else {
                        chatMessages.forEach { msg ->
                            CoachChatBubble(message = msg)
                        }
                    }

                    if (chatError != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = extras.roseAccent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, extras.roseAccent.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = chatError,
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.roseAccent,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .padding(10.dp)
                                    .testTag("ai_coach_error_text")
                            )
                        }
                    }
                }
            }

            // Quick Smart Prompt Chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QuickCoachChip(
                    label = "Quiz my Top 3",
                    onClick = {
                        val topic = topTargetsSummary.ifBlank { "CBSE Class 10 Maths proofs, Chemistry equations, and History revision" }
                        onSendMessage(
                            "Create 3 crisp blind-recall board exam questions (put short answers at the bottom) covering: $topic.",
                            null
                        )
                    }
                )
                QuickCoachChip(
                    label = "Fix Weakest Chapter",
                    onClick = {
                        val weak = liveContext.weakChapters.firstOrNull() ?: "my toughest Maths/Science chapter"
                        onSendMessage(
                            "Give me a crisp 20-minute high-yield attack plan + 2 key formulas/concepts to master $weak today.",
                            null
                        )
                    }
                )
                QuickCoachChip(
                    label = "Check Scratch Notes",
                    onClick = {
                        val notes = tracker.scratchNotes.trim()
                        val prompt = if (notes.isNotBlank()) {
                            "Check these recall notes for accuracy, highlight any mistakes or missing points, and ask 2 follow-up questions:\n\n$notes"
                        } else {
                            "Give me a 5-minute blind recall checklist for high-scoring Maths & Science formulas."
                        }
                        onSendMessage(prompt, null)
                    }
                )
                QuickCoachChip(
                    label = "${daysToTarget}d Plan",
                    onClick = {
                        onSendMessage(
                            "Based on my live snapshot ($daysToTarget days left until ${tracker.countdownTitle}, ${tracker.streakCount}d streak), give me a crisp 4-bullet game plan for today.",
                            null
                        )
                    }
                )
            }

            // Pending Attached Photo Chip (when user picks an image to ask in chat)
            if (attachedChatPhotoUri != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extras.cyanAccent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        UriThumbnailPreview(
                            uri = attachedChatPhotoUri!!,
                            contentDescription = "Attached doubt photo preview",
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Doubt photo attached",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = extras.cyanAccent
                            )
                            Text(
                                text = "Type your question or tap Send for instant step-by-step solve",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.mutedText
                            )
                        }
                        IconButton(
                            onClick = { attachedChatPhotoUri = null },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Remove attached photo",
                                tint = extras.mutedText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Multimodal Chat Composer (Attach Photo + Text Input + Send)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    onClick = {
                        chatPhotoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = if (attachedChatPhotoUri != null) {
                        extras.cyanAccent.copy(alpha = 0.2f)
                    } else {
                        extras.inputSurface
                    },
                    border = BorderStroke(
                        1.dp,
                        if (attachedChatPhotoUri != null) extras.cyanAccent else extras.glassBorder
                    ),
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("ai_chat_attach_photo_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.AddPhotoAlternate,
                            contentDescription = "Attach doubt photo",
                            tint = if (attachedChatPhotoUri != null) extras.cyanAccent else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = promptText,
                    onValueChange = { promptText = it.take(1200) },
                    placeholder = {
                        Text(
                            if (attachedChatPhotoUri != null) "Add note or tap Send..."
                            else "Ask a doubt or follow-up..."
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_coach_prompt_input")
                )

                Button(
                    onClick = {
                        if (promptText.isNotBlank() || attachedChatPhotoUri != null) {
                            val photo = attachedChatPhotoUri
                            val text = promptText
                            promptText = ""
                            attachedChatPhotoUri = null
                            onSendMessage(text, photo)
                        }
                    },
                    enabled = (promptText.isNotBlank() || attachedChatPhotoUri != null) && !chatSending,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (deepReasoningEnabled) extras.amberAccent else extras.cyanAccent,
                        contentColor = Slate950
                    ),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("ai_coach_send_button")
                ) {
                    if (chatSending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Slate950,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send to Gemini Coach",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Collapsible Photo-to-Recall Flashcards Card (preserves full existing functionality)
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showFlashcardScanner = !showFlashcardScanner },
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
                                    text = "Scan textbook notes \u2192 5 flip flashcards (${savedFlashcards.size} saved)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.mutedText
                                )
                            }
                        }
                        Icon(
                            imageVector = if (showFlashcardScanner) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "Toggle flashcard scanner",
                            tint = extras.mutedText
                        )
                    }

                    if (showFlashcardScanner || flashcardState !is FlashcardUiState.Idle) {
                        Button(
                            onClick = {
                                flashcardPickerLauncher.launch(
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
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun CoachChatBubble(message: CoachChatMessage) {
    val extras = LocalAspectColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 14.dp,
                topEnd = 14.dp,
                bottomStart = if (message.isUser) 14.dp else 4.dp,
                bottomEnd = if (message.isUser) 4.dp else 14.dp
            ),
            color = if (message.isUser) {
                extras.cyanAccent.copy(alpha = 0.18f)
            } else {
                MaterialTheme.colorScheme.surface
            },
            border = BorderStroke(
                1.dp,
                when {
                    message.isUser -> extras.cyanAccent.copy(alpha = 0.45f)
                    message.usedDeepReasoning -> extras.amberAccent.copy(alpha = 0.55f)
                    else -> extras.glassBorder
                }
            ),
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!message.isUser && message.usedDeepReasoning) {
                    Text(
                        text = "DEEP REASONING",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = extras.amberAccent
                    )
                }

                if (message.attachedImageUri != null) {
                    UriThumbnailPreview(
                        uri = message.attachedImageUri,
                        contentDescription = "Attached study photo",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                }

                if (message.isStreaming && message.text.isEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = if (message.usedDeepReasoning) extras.amberAccent else extras.cyanAccent,
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = if (message.usedDeepReasoning) "Reasoning step-by-step..." else "Thinking with Gemini...",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (message.usedDeepReasoning) extras.amberAccent else extras.cyanAccent
                        )
                    }
                } else {
                    Text(
                        text = if (message.isStreaming) "${message.text} \u258C" else message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag(
                            if (message.isUser) "ai_user_msg_${message.id}" else "ai_coach_response_text"
                        )
                    )
                }
            }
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

@Composable
private fun UriThumbnailPreview(
    uri: Uri,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val extras = LocalAspectColors.current
    val thumbnail by produceState<ImageBitmap?>(initialValue = null, key1 = uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                var sampleSize = 1
                while (maxDim / sampleSize > 512) {
                    sampleSize *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)?.asImageBitmap()
                }
            }.getOrNull()
        }
    }

    val bmp = thumbnail
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Surface(
            color = extras.inputSurface,
            modifier = modifier
        ) {}
    }
}
