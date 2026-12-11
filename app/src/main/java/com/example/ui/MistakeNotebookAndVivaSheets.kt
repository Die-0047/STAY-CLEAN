package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ai.MistakeAnalysisResult
import com.example.ai.MistakeScanUiState
import com.example.ai.VivaUiState
import com.example.data.MistakeCard
import com.example.data.StudyStampPhotoStore
import com.example.data.subjectAccentHex
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import java.util.Locale

private val MISTAKE_SUBJECTS = listOf("Maths", "Science", "SST", "English", "Hindi")

private data class VivaPracticePrompt(
    val subject: String,
    val prompt: String
)

private val QUICK_VIVA_PROMPTS = listOf(
    VivaPracticePrompt("Science", "State Ohm's Law and mention the physical condition required."),
    VivaPracticePrompt("Science", "Distinguish between aerobic and anaerobic respiration in 3 points."),
    VivaPracticePrompt("SST", "Explain three key features of federalism in India."),
    VivaPracticePrompt("Maths", "Explain the discriminant conditions for roots of a quadratic equation."),
    VivaPracticePrompt("Science", "What is a homologous series? Give two properties.")
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MistakeNotebookSheet(
    cards: List<MistakeCard>,
    scanState: MistakeScanUiState,
    onAnalyzePhoto: (imageUri: Uri, subjectHint: String, note: String) -> Unit,
    onClearScan: () -> Unit,
    onSaveMistake: (MistakeAnalysisResult) -> Unit,
    onReviewCard: (cardId: String, recalledCorrectly: Boolean) -> Unit,
    onDeleteCard: (cardId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val extras = LocalAspectColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedSubject by remember { mutableStateOf("Maths") }
    var studentNote by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("due") }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val takePhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            onAnalyzePhoto(uri, selectedSubject, studentNote)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = StudyStampPhotoStore.createTempCaptureUri(context)
            pendingCameraUri = uri
            if (uri != null) takePhotoLauncher.launch(uri)
        }
    }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAnalyzePhoto(uri, selectedSubject, studentNote)
        }
    }

    val nowMs = System.currentTimeMillis()
    val dueCards = remember(cards, nowMs) { cards.filter { it.isDueForReview(nowMs) } }
    val activeCards = remember(cards) { cards.filter { !it.isMastered } }
    val masteredCards = remember(cards) { cards.filter { it.isMastered } }
    val shownCards = when (filterMode) {
        "due" -> dueCards.ifEmpty { activeCards }
        "mastered" -> masteredCards
        else -> cards
    }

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
                    Icon(Icons.Default.BugReport, contentDescription = null, tint = extras.roseAccent)
                    Column {
                        Text(
                            text = "AI Mistake Notebook",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Snap wrong mock-test answers \u2022 Auto-quizzed at 3d & 7d on Shield",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.mutedText
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close mistake notebook")
                }
            }

            // Capture & Scan Box
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = extras.inputSurface,
                border = BorderStroke(1.dp, extras.glassBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MISTAKE_SUBJECTS.forEach { subj ->
                            val selected = selectedSubject == subj
                            val accent = Color(subjectAccentHex(subj))
                            Surface(
                                onClick = { selectedSubject = subj },
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) accent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, if (selected) accent else extras.glassBorder)
                            ) {
                                Text(
                                    text = subj,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = studentNote,
                        onValueChange = { studentNote = it.take(140) },
                        label = { Text("Optional note (e.g. mixed up sign convention)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    val uri = StudyStampPhotoStore.createTempCaptureUri(context)
                                    pendingCameraUri = uri
                                    if (uri != null) takePhotoLauncher.launch(uri)
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = extras.roseAccent,
                                contentColor = Slate950
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mistake_snap_camera_btn")
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Snap Question", style = MaterialTheme.typography.labelLarge)
                        }

                        OutlinedButton(
                            onClick = {
                                pickPhotoLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mistake_pick_gallery_btn")
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Gallery", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    when (scanState) {
                        is MistakeScanUiState.Loading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = extras.cyanAccent
                                )
                                Text(
                                    text = "Diagnosing wrong answer & crafting fix...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extras.cyanAccent
                                )
                            }
                        }

                        is MistakeScanUiState.Error -> {
                            Text(
                                text = scanState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.roseAccent
                            )
                        }

                        is MistakeScanUiState.Success -> {
                            val res = scanState.result
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = extras.emeraldAccent.copy(alpha = 0.1f),
                                border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${res.subject} \u2022 ${res.topic}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = extras.emeraldAccent,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Mistake Trap: ${res.mistakeMade}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = extras.amberAccent
                                    )
                                    Text(
                                        text = "Fix: ${res.conceptFix}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                onSaveMistake(res)
                                                studentNote = ""
                                                onClearScan()
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = extras.emeraldAccent,
                                                contentColor = Slate950
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("save_mistake_card_btn")
                                        ) {
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Save (Quiz +3d & +7d)")
                                        }
                                        TextButton(onClick = onClearScan) {
                                            Text("Discard")
                                        }
                                    }
                                }
                            }
                        }

                        MistakeScanUiState.Idle -> Unit
                    }
                }
            }

            // Filter Pills
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "due" to "Due (${dueCards.size})",
                    "all" to "All (${cards.size})",
                    "mastered" to "Mastered (${masteredCards.size})"
                ).forEach { (key, label) ->
                    val active = filterMode == key
                    Surface(
                        onClick = { filterMode = key },
                        shape = RoundedCornerShape(999.dp),
                        color = if (active) extras.cyanAccent.copy(alpha = 0.2f) else extras.inputSurface,
                        border = BorderStroke(1.dp, if (active) extras.cyanAccent else extras.glassBorder)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) extras.cyanAccent else MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            if (shownCards.isEmpty()) {
                Text(
                    text = "No mistakes saved yet. Snap any wrong mock-test question above to schedule 3-day and 7-day Quick Recall checks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    items(shownCards, key = { it.id }) { card ->
                        MistakeCardItem(
                            card = card,
                            onGotIt = { onReviewCard(card.id, true) },
                            onRetry = { onReviewCard(card.id, false) },
                            onDelete = { onDeleteCard(card.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MistakeCardItem(
    card: MistakeCard,
    onGotIt: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit
) {
    val extras = LocalAspectColors.current
    var showAnswer by remember(card.id) { mutableStateOf(false) }
    val accent = Color(subjectAccentHex(card.subject))

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = extras.inputSurface,
        border = BorderStroke(1.dp, extras.glassBorder),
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
                    text = "${card.subject} \u2022 ${card.topic}",
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (card.isMastered) extras.emeraldAccent.copy(alpha = 0.18f) else extras.amberAccent.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = card.reviewStatusLabel(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (card.isMastered) extras.emeraldAccent else extras.amberAccent,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Delete mistake card",
                        tint = extras.mutedText,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Text(
                text = card.recallQuestion.ifBlank { card.questionSummary },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )

            if (showAnswer) {
                HorizontalDivider(color = extras.glassBorder)
                Text(
                    text = "Trap: ${card.mistakeMade}",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.roseAccent
                )
                Text(
                    text = "Fix: ${card.conceptFix}",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.emeraldAccent
                )
                if (!card.isMastered) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onGotIt,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = extras.emeraldAccent,
                                contentColor = Slate950
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (card.reviewStage == 0) "Got It (+7d)" else "Mastered!",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        OutlinedButton(
                            onClick = onRetry,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Review Tomorrow", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            } else {
                TextButton(
                    onClick = { showAnswer = true },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) {
                    Text("Reveal Fix & Quiz Self", color = extras.cyanAccent)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VoiceVivaSheet(
    vivaState: VivaUiState,
    onEvaluateViva: (subject: String, question: String, spokenAnswer: String) -> Unit,
    onClearViva: () -> Unit,
    onDismiss: () -> Unit
) {
    val extras = LocalAspectColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedSubject by remember { mutableStateOf("Science") }
    var questionText by remember { mutableStateOf(QUICK_VIVA_PROMPTS.first().prompt) }
    var answerText by remember { mutableStateOf("") }
    var voiceHint by remember { mutableStateOf<String?>(null) }

    // Zero-permission Android system speech recognition intent (Google Play policy compliant)
    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim()
            if (!spoken.isNullOrEmpty()) {
                answerText = if (answerText.isBlank()) spoken else "$answerText $spoken"
                voiceHint = "Captured spoken answer. Tap Grade Viva!"
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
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
                    Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = extras.amberAccent)
                    Column {
                        Text(
                            text = "Voice Viva Examiner",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Speak aloud \u2022 Checked against CBSE marking-scheme keywords",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.mutedText
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close voice viva")
                }
            }

            // Quick Viva Topics
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QUICK_VIVA_PROMPTS.forEachIndexed { idx, item ->
                    val selected = questionText == item.prompt
                    Surface(
                        onClick = {
                            selectedSubject = item.subject
                            questionText = item.prompt
                            answerText = ""
                            voiceHint = null
                            onClearViva()
                        },
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) extras.amberAccent.copy(alpha = 0.2f) else extras.inputSurface,
                        border = BorderStroke(1.dp, if (selected) extras.amberAccent else extras.glassBorder),
                        modifier = Modifier.testTag("viva_prompt_$idx")
                    ) {
                        Text(
                            text = "${item.subject}: ${item.prompt.take(28)}...",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) extras.amberAccent else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = questionText,
                onValueChange = { questionText = it.take(220) },
                label = { Text("Viva Question (or enter your own)") },
                modifier = Modifier.fillMaxWidth()
            )

            // Big Mic Speak Button
            Button(
                onClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                        )
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your CBSE viva answer...")
                    }
                    runCatching {
                        speechLauncher.launch(intent)
                    }.onFailure {
                        voiceHint = "Voice dictation unavailable on this device; type your answer below."
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = extras.amberAccent,
                    contentColor = Slate950
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("viva_speak_mic_button")
            ) {
                Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Tap to Speak Your Answer", style = MaterialTheme.typography.labelLarge)
            }

            if (!voiceHint.isNullOrBlank()) {
                Text(
                    text = voiceHint!!,
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.cyanAccent
                )
            }

            OutlinedTextField(
                value = answerText,
                onValueChange = { answerText = it.take(700) },
                label = { Text("Spoken transcript (editable)") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("viva_answer_input")
            )

            Button(
                onClick = { onEvaluateViva(selectedSubject, questionText, answerText) },
                enabled = questionText.isNotBlank() && answerText.isNotBlank() && vivaState !is VivaUiState.Loading,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = extras.cyanAccent,
                    contentColor = Slate950
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("viva_grade_button")
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Grade Against Marking Scheme", style = MaterialTheme.typography.labelLarge)
            }

            when (vivaState) {
                is VivaUiState.Loading -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = extras.cyanAccent
                        )
                        Text(
                            text = "Checking CBSE marking-scheme keywords...",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.cyanAccent
                        )
                    }
                }

                is VivaUiState.Error -> {
                    Text(
                        text = vivaState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.roseAccent
                    )
                }

                is VivaUiState.Success -> {
                    val res = vivaState.result
                    val scoreColor = when (res.scoreOutOf3) {
                        3 -> extras.emeraldAccent
                        2 -> extras.amberAccent
                        else -> extras.roseAccent
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = extras.inputSurface,
                        border = BorderStroke(1.dp, scoreColor.copy(alpha = 0.55f)),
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
                                    text = "CBSE VIVA SCORE",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = extras.mutedText,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = scoreColor.copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        text = "${res.scoreOutOf3} / 3 Marks",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = scoreColor,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            if (res.matchedKeywords.isNotEmpty()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = extras.emeraldAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Matched Keywords",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = extras.emeraldAccent,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    res.matchedKeywords.forEach { kw ->
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = extras.emeraldAccent.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = kw,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = extras.emeraldAccent,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (res.missingOneMarkPoints.isNotEmpty()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Default.WarningAmber,
                                        contentDescription = null,
                                        tint = extras.roseAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Missing 1-Mark Points",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = extras.roseAccent,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                res.missingOneMarkPoints.forEach { miss ->
                                    Text(
                                        text = "\u2022 $miss",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = extras.roseAccent
                                    )
                                }
                            }

                            HorizontalDivider(color = extras.glassBorder)
                            Text(
                                text = "Marking-Scheme Model Answer",
                                style = MaterialTheme.typography.labelMedium,
                                color = extras.cyanAccent,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = res.modelAnswer,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "Tip: ${res.coachTip}",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.amberAccent
                            )
                        }
                    }
                }

                VivaUiState.Idle -> Unit
            }
        }
    }
}
