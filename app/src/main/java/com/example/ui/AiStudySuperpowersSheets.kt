package com.example.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.FeynmanTurn
import com.example.ai.FeynmanUiState
import com.example.ai.TopperAuditResult
import com.example.ai.TopperAuditUiState
import com.example.data.StudyStampPhotoStore
import com.example.ui.theme.LocalAspectColors
import java.util.Locale

private val TOPPER_SUBJECTS = listOf("Science", "Maths", "SST", "English", "Hindi")

private val FEYNMAN_STARTER_TOPICS = listOf(
    "Ohm's Law & Resistance",
    "Double Circulation in Human Heart",
    "Quadratic Formula & Discriminant",
    "Power Sharing & Federalism",
    "Refraction & Lens Formula",
    "Covalent Bonding in Carbon"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TopperPresentationGraderSheet(
    state: TopperAuditUiState,
    onGradePhoto: (uri: Uri, subject: String, marksType: Int) -> Unit,
    onClearResult: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val extras = LocalAspectColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedSubject by remember { mutableStateOf("Science") }
    var marksType by remember { mutableIntStateOf(5) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok ->
        val uri = pendingCameraUri
        if (ok && uri != null) {
            onGradePhoto(uri, selectedSubject, marksType)
        }
    }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onGradePhoto(uri, selectedSubject, marksType)
        }
    }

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
                    Icon(
                        imageVector = Icons.Default.FactCheck,
                        contentDescription = null,
                        tint = extras.amberAccent
                    )
                    Column {
                        Text(
                            text = "Topper Presentation Grader",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Snap a handwritten 3M or 5M answer for CBSE audit",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.mutedText
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_topper_grader_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }

            // Subject & Mark Weightage Pickers
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TOPPER_SUBJECTS.forEach { subj ->
                    FilterChip(
                        selected = selectedSubject == subj,
                        onClick = { selectedSubject = subj },
                        label = { Text(subj, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(3, 5).forEach { m ->
                    FilterChip(
                        selected = marksType == m,
                        onClick = { marksType = m },
                        label = { Text("${m}-Mark Board Answer") }
                    )
                }
            }

            // Capture / Pick Actions
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = {
                        val uri = StudyStampPhotoStore.createTempCaptureUri(context)
                        if (uri != null) {
                            pendingCameraUri = uri
                            takePictureLauncher.launch(uri)
                        }
                    },
                    enabled = state !is TopperAuditUiState.Loading,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extras.amberAccent,
                        contentColor = Color(0xFF0F172A)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("topper_snap_sheet_button")
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Snap Sheet", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        pickPhotoLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = state !is TopperAuditUiState.Loading,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = extras.cyanAccent),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("topper_pick_sheet_button")
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Gallery", fontWeight = FontWeight.Bold)
                }
            }

            when (state) {
                TopperAuditUiState.Idle -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = extras.inputSurface,
                        border = BorderStroke(1.dp, extras.glassBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Text(
                                text = "What Gemini audits like a CBSE Board Examiner:",
                                style = MaterialTheme.typography.labelLarge,
                                color = extras.cyanAccent
                            )
                            Text(
                                text = "• Underlined NCERT keywords & sub-headings\n• Boxed final numerical answer with SI units\n• Clean step-marking & balanced equations\n• Neat labeled diagrams or structured bullet points",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.mutedText
                            )
                        }
                    }
                }

                TopperAuditUiState.Loading -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = extras.amberAccent.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            CircularProgressIndicator(
                                color = extras.amberAccent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Inspecting handwriting, keywords, units & topper presentation...",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }

                is TopperAuditUiState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = extras.roseAccent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, extras.roseAccent.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = extras.roseAccent,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                is TopperAuditUiState.Success -> {
                    TopperAuditResultCard(
                        result = state.result,
                        onReset = onClearResult
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopperAuditResultCard(
    result: TopperAuditResult,
    onReset: () -> Unit
) {
    val extras = LocalAspectColors.current

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Dual Score Header
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            ScoreBadgeBox(
                title = "CONTENT ACCURACY",
                score = "${result.contentScoreOutOf5}/5",
                accent = extras.cyanAccent,
                modifier = Modifier.weight(1f)
            )
            ScoreBadgeBox(
                title = "TOPPER PRESENTATION",
                score = "${result.presentationScoreOutOf5}/5",
                accent = extras.amberAccent,
                modifier = Modifier.weight(1f)
            )
        }

        // 4-Point CBSE Presentation Checklist
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PresentationCheckPill("Keywords Underlined", result.keywordsUnderlined)
            PresentationCheckPill("Final Answer Boxed", result.finalAnswerBoxed)
            PresentationCheckPill("SI Units & Steps", result.siUnitsAndStepsClean)
            PresentationCheckPill("Diagram / Structure", result.diagramOrLabelingPresent)
        }

        if (result.strengths.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = extras.emeraldAccent.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Text(
                        text = "WHAT LOOKS BOARD-READY",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.emeraldAccent,
                        fontWeight = FontWeight.Bold
                    )
                    result.strengths.forEach { s ->
                        Text(text = "✓ $s", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        if (result.presentationFixes.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = extras.roseAccent.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, extras.roseAccent.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Text(
                        text = "PRESENTATION FIXES (+0.5 TO +1 MARK)",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.roseAccent,
                        fontWeight = FontWeight.Bold
                    )
                    result.presentationFixes.forEach { fix ->
                        Text(text = "• $fix", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = extras.amberAccent.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(12.dp)
            ) {
                Text(
                    text = "99% TOPPER FORMATTING TIP",
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.amberAccent,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = result.topperRewriteTip,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        OutlinedButton(
            onClick = onReset,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Grade Another Answer Sheet")
        }
    }
}

@Composable
private fun ScoreBadgeBox(
    title: String,
    score: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = score,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
        }
    }
}

@Composable
private fun PresentationCheckPill(label: String, passed: Boolean) {
    val extras = LocalAspectColors.current
    val tint = if (passed) extras.emeraldAccent else extras.roseAccent
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.4f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Icon(
                imageVector = if (passed) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FeynmanTeachBackSheet(
    turns: List<FeynmanTurn>,
    clarityScore: Int,
    mastered: Boolean,
    state: FeynmanUiState,
    onStartTopic: (String) -> Unit,
    onSendExplanation: (topic: String, explanation: String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val extras = LocalAspectColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var activeTopic by remember { mutableStateOf(FEYNMAN_STARTER_TOPICS.first()) }
    var customTopicInput by remember { mutableStateOf("") }
    var draftExplanation by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (turns.isEmpty()) {
            onStartTopic(activeTopic)
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim()
            if (!spoken.isNullOrBlank()) {
                draftExplanation = if (draftExplanation.isBlank()) spoken else "$draftExplanation $spoken"
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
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
                    Icon(
                        imageVector = Icons.Default.Psychology,
                        contentDescription = null,
                        tint = extras.cyanAccent
                    )
                    Column {
                        Text(
                            text = "Teach-Me-Back (Feynman)",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Explain aloud to a curious Class 8 junior until 0 gaps remain",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.mutedText
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_feynman_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }

            // Starter Topic Chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FEYNMAN_STARTER_TOPICS.take(4).forEach { topic ->
                    FilterChip(
                        selected = activeTopic == topic,
                        onClick = {
                            activeTopic = topic
                            onStartTopic(topic)
                        },
                        label = { Text(topic, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = customTopicInput,
                    onValueChange = { customTopicInput = it.take(80) },
                    placeholder = { Text("Or type any NCERT chapter/topic...", style = MaterialTheme.typography.bodySmall) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = {
                        val next = customTopicInput.trim()
                        if (next.isNotEmpty()) {
                            activeTopic = next
                            customTopicInput = ""
                            onStartTopic(next)
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(52.dp)
                ) {
                    Text("Teach")
                }
            }

            // Clarity Meter
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (mastered) "★ ZERO-GAP MASTERY REACHED!" else "Concept Clarity Meter: $clarityScore/10",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (mastered) extras.emeraldAccent else extras.cyanAccent
                    )
                    if (turns.size > 1) {
                        OutlinedButton(
                            onClick = {
                                onReset()
                                onStartTopic(activeTopic)
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text("Restart", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                LinearProgressIndicator(
                    progress = { (clarityScore / 10f).coerceIn(0f, 1f) },
                    color = if (mastered) extras.emeraldAccent else extras.cyanAccent,
                    trackColor = extras.inputSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
            }

            // Conversation Feed
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 170.dp, max = 270.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(extras.inputSurface)
                    .padding(10.dp)
            ) {
                items(turns) { turn ->
                    val bubbleBg = if (turn.fromJunior) {
                        extras.amberAccent.copy(alpha = 0.14f)
                    } else {
                        extras.cyanAccent.copy(alpha = 0.18f)
                    }
                    val borderTint = if (turn.fromJunior) {
                        extras.amberAccent.copy(alpha = 0.4f)
                    } else {
                        extras.cyanAccent.copy(alpha = 0.45f)
                    }
                    Column(
                        horizontalAlignment = if (turn.fromJunior) Alignment.Start else Alignment.End,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = bubbleBg,
                            border = BorderStroke(1.dp, borderTint),
                            modifier = Modifier.fillMaxWidth(0.92f)
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(10.dp)
                            ) {
                                Text(
                                    text = if (turn.fromJunior) "CLASS 8 JUNIOR" else "YOU (TEACHING)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (turn.fromJunior) extras.amberAccent else extras.cyanAccent
                                )
                                Text(
                                    text = turn.text,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                if (!turn.gapNote.isNullOrBlank()) {
                                    Text(
                                        text = "Gap spotted: ${turn.gapNote}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extras.roseAccent,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
                if (state is FeynmanUiState.Thinking) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(6.dp)
                        ) {
                            CircularProgressIndicator(
                                color = extras.amberAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Junior is thinking of a follow-up question...",
                                style = MaterialTheme.typography.labelMedium,
                                color = extras.mutedText
                            )
                        }
                    }
                }
            }

            if (state is FeynmanUiState.Error) {
                Text(
                    text = state.message,
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.roseAccent
                )
            }

            // Voice + Text Explanation Input
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    onClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(
                                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                            )
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Explain $activeTopic simply...")
                        }
                        runCatching { speechLauncher.launch(intent) }
                    },
                    shape = CircleShape,
                    color = extras.amberAccent.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("feynman_mic_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Speak explanation",
                            tint = extras.amberAccent
                        )
                    }
                }

                OutlinedTextField(
                    value = draftExplanation,
                    onValueChange = { draftExplanation = it.take(800) },
                    placeholder = { Text("Explain in simple words...", style = MaterialTheme.typography.bodySmall) },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = extras.inputSurface,
                        unfocusedContainerColor = extras.inputSurface
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("feynman_explanation_input")
                )

                Surface(
                    onClick = {
                        val msg = draftExplanation.trim()
                        if (msg.isNotEmpty() && state !is FeynmanUiState.Thinking) {
                            draftExplanation = ""
                            onSendExplanation(activeTopic, msg)
                        }
                    },
                    shape = CircleShape,
                    color = extras.cyanAccent,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("feynman_send_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send explanation",
                            tint = Color(0xFF0F172A)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}
