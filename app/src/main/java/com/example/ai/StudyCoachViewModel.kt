package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "StudyCoachVM"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val VISION_PRIMARY_TIMEOUT_MS = 35_000L
private const val VISION_FALLBACK_TIMEOUT_MS = 45_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

sealed interface CoachUiState {
    data object Idle : CoachUiState
    data object Loading : CoachUiState
    data class Streaming(val text: String) : CoachUiState
    data class Success(val text: String) : CoachUiState
    data class Error(val message: String) : CoachUiState
}

data class GeneratedFlashcard(
    val subject: String,
    val question: String,
    val answer: String
)

sealed interface FlashcardUiState {
    data object Idle : FlashcardUiState
    data object Loading : FlashcardUiState
    data class Success(val cards: List<GeneratedFlashcard>) : FlashcardUiState
    data class Error(val message: String) : FlashcardUiState
}

data class RescheduledBlockProposal(
    val startTime: String,
    val endTime: String,
    val title: String,
    val blockType: String
)

sealed interface RescheduleUiState {
    data object Idle : RescheduleUiState
    data object Loading : RescheduleUiState
    data class Success(
        val summary: String,
        val blocks: List<RescheduledBlockProposal>
    ) : RescheduleUiState
    data class Error(val message: String) : RescheduleUiState
}

data class MistakeAnalysisResult(
    val subject: String,
    val topic: String,
    val questionSummary: String,
    val mistakeMade: String,
    val conceptFix: String,
    val recallQuestion: String,
    val recallAnswer: String
)

sealed interface MistakeScanUiState {
    data object Idle : MistakeScanUiState
    data object Loading : MistakeScanUiState
    data class Success(val result: MistakeAnalysisResult) : MistakeScanUiState
    data class Error(val message: String) : MistakeScanUiState
}

data class VivaEvaluationResult(
    val scoreOutOf3: Int,
    val matchedKeywords: List<String>,
    val missingOneMarkPoints: List<String>,
    val modelAnswer: String,
    val coachTip: String
)

sealed interface VivaUiState {
    data object Idle : VivaUiState
    data object Loading : VivaUiState
    data class Success(val result: VivaEvaluationResult) : VivaUiState
    data class Error(val message: String) : VivaUiState
}

class StudyCoachViewModel : ViewModel() {

    private val flashcardSchema: Schema = Schema.obj(
        mapOf(
            "cards" to Schema.array(
                Schema.obj(
                    mapOf(
                        "subject" to Schema.string("Short CBSE Class 10 subject & chapter tag, e.g. Maths Ch.4 or Science Ch.1"),
                        "question" to Schema.string("Crisp blind-recall board exam question"),
                        "answer" to Schema.string("Accurate concise CBSE Class 10 board-exam answer or formula")
                    )
                )
            )
        )
    )

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are the Aspect Tracker Study Coach for a focused Class 10 CBSE (2026–2027 rationalized syllabus) student. " +
                        "Be crisp, motivating, accurate, and concise. Use short bullet points, clear formulas, " +
                        "and active-recall questions. Stay strictly within the Class 10 CBSE 2026–2027 rationalized NCERT syllabus " +
                        "(avoid deleted chapters like Euclid's Division Lemma, Periodic Classification of Elements, Sources of Energy, " +
                        "Management of Natural Resources, Constructions, Frustum of Cone, Democracy & Diversity, Challenges to Democracy). " +
                        "Never output overly long essays."
                )
            }
        )

    private fun createFlashcardModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = flashcardSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You extract high-yield active-recall flashcards from textbook or notebook photos strictly aligned " +
                        "to the Class 10 CBSE 2026–2027 rationalized syllabus. Output valid JSON matching the schema only."
                )
            }
        )

    private val rescheduleSchema: Schema = Schema.obj(
        mapOf(
            "summary" to Schema.string("1-2 concise sentences explaining how the remaining schedule was rebalanced"),
            "blocks" to Schema.array(
                Schema.obj(
                    mapOf(
                        "startTime" to Schema.string("24-hour HH:mm start time, e.g. 16:00"),
                        "endTime" to Schema.string("24-hour HH:mm end time, e.g. 17:30"),
                        "title" to Schema.string("Clear concise activity title (max 70 chars)"),
                        "blockType" to Schema.enumeration(
                            listOf("routine", "study", "break", "games", "noscreen", "workout", "sleep"),
                            "Category of this schedule block"
                        )
                    )
                )
            )
        )
    )

    private fun createRescheduleModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = rescheduleSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are the Aspect Tracker AI Schedule Rescheduler for a Class 10 CBSE student. " +
                        "Rebalance the full day's schedule blocks cleanly while strictly preserving fixed anchors: " +
                        "School hours (on weekdays), 18:00-19:00 No-Screen Hour (blockType='noscreen'), " +
                        "20:00-21:00 Workout & Boxing (blockType='workout'), and 23:00 Bedtime (blockType='sleep'). " +
                        "Keep completed blocks earlier in the day intact, rebalance remaining slots sensibly with zero overlaps, " +
                        "strictly increasing 24-hour HH:mm times (startTime < endTime), and output valid JSON matching the schema."
                )
            }
        )

    private val primaryModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val primaryFlashcardModel by lazy {
        createFlashcardModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackFlashcardModel by lazy {
        createFlashcardModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val mistakeSchema: Schema = Schema.obj(
        mapOf(
            "subject" to Schema.enumeration(
                listOf("Maths", "Science", "SST", "English", "Hindi"),
                "CBSE Class 10 subject"
            ),
            "topic" to Schema.string("Chapter or concept name, e.g. Electricity - Ohm's Law"),
            "questionSummary" to Schema.string("Short summary of the mock-test question shown"),
            "mistakeMade" to Schema.string("What error or misconception happened (or common pitfall in this question)"),
            "conceptFix" to Schema.string("Exact step-by-step fix or formula to get full CBSE board marks"),
            "recallQuestion" to Schema.string("Short crisp 1-sentence quiz question for 3-day and 7-day spaced repetition"),
            "recallAnswer" to Schema.string("Concise 1-2 line answer/formula for Quick Recall")
        )
    )

    private fun createMistakeModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = mistakeSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are a CBSE Class 10 (2026-2027 rationalized syllabus) exam error analyst. " +
                        "Inspect photos of mock-test questions or wrong student solutions, diagnose the exact mistake, " +
                        "give the crisp NCERT-accurate fix, and craft a sharp Quick Recall quiz Q&A. Output valid JSON only."
                )
            }
        )

    private val vivaSchema: Schema = Schema.obj(
        mapOf(
            "scoreOutOf3" to Schema.integer("Integer CBSE marking-scheme score from 0 to 3"),
            "matchedKeywords" to Schema.array(
                Schema.string("Key NCERT/CBSE marking-scheme keyword or point the student got right")
            ),
            "missingOneMarkPoints" to Schema.array(
                Schema.string("Specific 1-mark point, keyword, unit, or condition missing from the student's spoken answer")
            ),
            "modelAnswer" to Schema.string("Crisp 3-point CBSE marking-scheme model answer"),
            "coachTip" to Schema.string("One motivating 1-sentence viva delivery tip")
        )
    )

    private fun createVivaModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = vivaSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are a strict yet encouraging CBSE Class 10 Board Viva Examiner (2026-2027 rationalized syllabus). " +
                        "Grade spoken answers against official NCERT & CBSE marking-scheme keywords out of 3 marks. " +
                        "Flag every missing 1-mark keyword, SI unit, condition (like 'at constant temperature' for Ohm's Law), or example. " +
                        "Output valid JSON matching the schema only."
                )
            }
        )

    private val primaryRescheduleModel by lazy {
        createRescheduleModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackRescheduleModel by lazy {
        createRescheduleModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val primaryMistakeModel by lazy {
        createMistakeModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackMistakeModel by lazy {
        createMistakeModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val primaryVivaModel by lazy {
        createVivaModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackVivaModel by lazy {
        createVivaModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val _uiState = MutableStateFlow<CoachUiState>(CoachUiState.Idle)
    val uiState: StateFlow<CoachUiState> = _uiState.asStateFlow()

    private val _flashcardState = MutableStateFlow<FlashcardUiState>(FlashcardUiState.Idle)
    val flashcardState: StateFlow<FlashcardUiState> = _flashcardState.asStateFlow()

    private val _rescheduleState = MutableStateFlow<RescheduleUiState>(RescheduleUiState.Idle)
    val rescheduleState: StateFlow<RescheduleUiState> = _rescheduleState.asStateFlow()

    private val _mistakeScanState = MutableStateFlow<MistakeScanUiState>(MistakeScanUiState.Idle)
    val mistakeScanState: StateFlow<MistakeScanUiState> = _mistakeScanState.asStateFlow()

    private val _vivaState = MutableStateFlow<VivaUiState>(VivaUiState.Idle)
    val vivaState: StateFlow<VivaUiState> = _vivaState.asStateFlow()

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryModel,
        fallback: GenerativeModel = fallbackModel,
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        fallbackTimeoutMs: Long = FALLBACK_TIMEOUT_MS,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(primaryTimeoutMs) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${primaryTimeoutMs}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(fallbackTimeoutMs) { block(fallback) }
    }

    fun askCoach(prompt: String) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return

        viewModelScope.launch {
            _uiState.value = CoachUiState.Loading
            try {
                val fullText = runWithFallback { model ->
                    _uiState.value = CoachUiState.Loading
                    val accumulated = StringBuilder()
                    model.generateContentStream(trimmed).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            accumulated.append(delta)
                            _uiState.value = CoachUiState.Streaming(accumulated.toString())
                        }
                    }
                    accumulated.toString()
                }
                if (fullText.isNotBlank()) {
                    _uiState.value = CoachUiState.Success(fullText)
                } else {
                    _uiState.value = CoachUiState.Error("Gemini returned an empty response. Try asking again.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Study coach streaming timed out after fallback", e)
                _uiState.value = CoachUiState.Error("Request timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Study coach streaming failed", e)
                _uiState.value = CoachUiState.Error(
                    e.localizedMessage ?: "Unable to reach Gemini right now."
                )
            }
        }
    }

    fun generateFlashcardsFromPhoto(context: Context, imageUri: Uri) {
        val appCtx = context.applicationContext
        viewModelScope.launch {
            _flashcardState.value = FlashcardUiState.Loading
            try {
                val bitmap = withContext(Dispatchers.IO) {
                    decodeAndNormalizeBitmap(appCtx, imageUri, maxDimension = 1024)
                }
                if (bitmap == null) {
                    _flashcardState.value = FlashcardUiState.Error("Could not read that photo. Please try a clearer image.")
                    return@launch
                }

                val promptContent = content {
                    image(bitmap)
                    text(
                        "Analyze this study page or handwritten notes photo and create exactly 5 crisp blind-recall " +
                            "flashcards tailored strictly to the Class 10 CBSE 2026–2027 rationalized syllabus. " +
                            "Focus on key NCERT definitions, chemical equations, maths formulas, diagrams, or dates shown in the image. " +
                            "Keep every question and answer concise and exam-ready."
                    )
                }

                val jsonRaw = runWithFallback(
                    primary = primaryFlashcardModel,
                    fallback = fallbackFlashcardModel,
                    primaryTimeoutMs = VISION_PRIMARY_TIMEOUT_MS,
                    fallbackTimeoutMs = VISION_FALLBACK_TIMEOUT_MS
                ) { model ->
                    val sb = StringBuilder()
                    model.generateContentStream(promptContent).collect { chunk ->
                        chunk.text?.let { sb.append(it) }
                    }
                    sb.toString()
                }

                val cards = parseFlashcardsJson(jsonRaw)
                if (cards.isEmpty()) {
                    _flashcardState.value = FlashcardUiState.Error(
                        "Could not extract flashcards from this image. Try a clearer photo of text or formulas."
                    )
                } else {
                    _flashcardState.value = FlashcardUiState.Success(cards)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Photo flashcard generation timed out", e)
                _flashcardState.value = FlashcardUiState.Error("Photo scan timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Photo flashcard generation failed", e)
                _flashcardState.value = FlashcardUiState.Error(
                    e.localizedMessage ?: "Unable to scan photo right now."
                )
            }
        }
    }

    fun generateRebalancedSchedule(
        dayMode: String,
        currentBlocks: List<com.example.data.ScheduleBlockDoc>,
        currentTimeHHmm: String,
        reason: String
    ) {
        val cleanReason = reason.trim().ifBlank { "My day went off-track; rebalance remaining study slots." }
        viewModelScope.launch {
            _rescheduleState.value = RescheduleUiState.Loading
            try {
                val scheduleText = currentBlocks.joinToString("\n") { b ->
                    "- ${b.startTime} to ${b.endTime} [${b.blockType}] ${b.title}"
                }.ifBlank { "(Empty schedule)" }

                val prompt = buildString {
                    appendLine("Day mode: $dayMode")
                    appendLine("Current local time: $currentTimeHHmm")
                    appendLine("Student's situation: $cleanReason")
                    appendLine("Current schedule blocks:")
                    appendLine(scheduleText)
                    appendLine()
                    appendLine("Return the full updated day schedule (keeping already-finished blocks before $currentTimeHHmm unchanged, rebalancing remaining blocks around fixed anchors: School if weekday, 18:00-19:00 No-Screen Hour, 20:00-21:00 Workout, and 23:00 Bedtime). Ensure every block has valid HH:mm startTime < endTime and valid blockType.")
                }

                val rawJson = runWithFallback(
                    primary = primaryRescheduleModel,
                    fallback = fallbackRescheduleModel
                ) { model ->
                    val sb = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        chunk.text?.let { sb.append(it) }
                    }
                    sb.toString()
                }

                val parsed = parseRescheduleJson(rawJson)
                if (parsed == null || parsed.second.isEmpty()) {
                    _rescheduleState.value = RescheduleUiState.Error(
                        "Gemini couldn't build a valid schedule from that request. Try again with a shorter note."
                    )
                } else {
                    _rescheduleState.value = RescheduleUiState.Success(
                        summary = parsed.first,
                        blocks = parsed.second
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI Schedule rescheduler timed out", e)
                _rescheduleState.value = RescheduleUiState.Error("Rescheduler timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Schedule rescheduler failed", e)
                _rescheduleState.value = RescheduleUiState.Error(
                    e.localizedMessage ?: "Unable to rebalance schedule right now."
                )
            }
        }
    }

    fun analyzeWrongAnswerPhoto(
        context: Context,
        imageUri: Uri,
        subjectHint: String,
        studentNote: String = ""
    ) {
        val appCtx = context.applicationContext
        viewModelScope.launch {
            _mistakeScanState.value = MistakeScanUiState.Loading
            try {
                val bitmap = withContext(Dispatchers.IO) {
                    decodeAndNormalizeBitmap(appCtx, imageUri, maxDimension = 1024)
                }
                if (bitmap == null) {
                    _mistakeScanState.value = MistakeScanUiState.Error(
                        "Could not read that question photo. Please try a clearer shot."
                    )
                    return@launch
                }

                val noteLine = studentNote.trim().takeIf { it.isNotEmpty() }
                    ?.let { "Student note about what went wrong: $it\n" }
                    ?: ""

                val promptContent = content {
                    image(bitmap)
                    text(
                        "Subject hint: $subjectHint\n$noteLine" +
                            "Inspect this Class 10 CBSE mock-test question or wrong attempt. " +
                            "Identify the exact mistake or trap, write the crisp NCERT-accurate fix, and generate a sharp " +
                            "1-line recallQuestion + recallAnswer so the app can quiz the student 3 and 7 days later."
                    )
                }

                val rawJson = runWithFallback(
                    primary = primaryMistakeModel,
                    fallback = fallbackMistakeModel,
                    primaryTimeoutMs = VISION_PRIMARY_TIMEOUT_MS,
                    fallbackTimeoutMs = VISION_FALLBACK_TIMEOUT_MS
                ) { model ->
                    val sb = StringBuilder()
                    model.generateContentStream(promptContent).collect { chunk ->
                        chunk.text?.let { sb.append(it) }
                    }
                    sb.toString()
                }

                val parsed = parseMistakeJson(rawJson, subjectHint)
                if (parsed == null) {
                    _mistakeScanState.value = MistakeScanUiState.Error(
                        "Could not diagnose that photo cleanly. Try cropping closer to the question."
                    )
                } else {
                    _mistakeScanState.value = MistakeScanUiState.Success(parsed)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Mistake photo scan timed out", e)
                _mistakeScanState.value = MistakeScanUiState.Error("Analysis timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Mistake photo scan failed", e)
                _mistakeScanState.value = MistakeScanUiState.Error(
                    e.localizedMessage ?: "Unable to analyze wrong answer right now."
                )
            }
        }
    }

    fun evaluateVoiceViva(
        subject: String,
        question: String,
        spokenAnswer: String
    ) {
        val cleanQuestion = question.trim()
        val cleanAnswer = spokenAnswer.trim()
        if (cleanQuestion.isEmpty() || cleanAnswer.isEmpty()) return

        viewModelScope.launch {
            _vivaState.value = VivaUiState.Loading
            try {
                val prompt = buildString {
                    appendLine("Subject: CBSE Class 10 $subject")
                    appendLine("Viva Question: $cleanQuestion")
                    appendLine("Student's Spoken Answer Transcript:")
                    appendLine(cleanAnswer)
                    appendLine()
                    appendLine(
                        "Grade this strictly against CBSE Class 10 marking-scheme keywords out of 3 marks. " +
                            "List matched keywords, flag every missing 1-mark point (conditions, units, examples, dates), " +
                            "and provide a crisp 3-bullet model answer."
                    )
                }

                val rawJson = runWithFallback(
                    primary = primaryVivaModel,
                    fallback = fallbackVivaModel
                ) { model ->
                    val sb = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        chunk.text?.let { sb.append(it) }
                    }
                    sb.toString()
                }

                val parsed = parseVivaJson(rawJson)
                if (parsed == null) {
                    _vivaState.value = VivaUiState.Error("Couldn't grade that viva response. Try again.")
                } else {
                    _vivaState.value = VivaUiState.Success(parsed)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Voice Viva timed out", e)
                _vivaState.value = VivaUiState.Error("Viva check timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice Viva failed", e)
                _vivaState.value = VivaUiState.Error(
                    e.localizedMessage ?: "Unable to evaluate viva answer right now."
                )
            }
        }
    }

    fun clearMistakeScan() {
        _mistakeScanState.value = MistakeScanUiState.Idle
    }

    fun clearViva() {
        _vivaState.value = VivaUiState.Idle
    }

    fun clearReschedule() {
        _rescheduleState.value = RescheduleUiState.Idle
    }

    fun clearFlashcardScan() {
        _flashcardState.value = FlashcardUiState.Idle
    }

    fun clearResponse() {
        _uiState.value = CoachUiState.Idle
    }

    private fun parseMistakeJson(raw: String, fallbackSubject: String): MistakeAnalysisResult? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return runCatching {
            val obj = JSONObject(trimmed)
            val questionSummary = obj.optString("questionSummary").trim()
            val conceptFix = obj.optString("conceptFix").trim()
            if (questionSummary.isEmpty() && conceptFix.isEmpty()) return null
            MistakeAnalysisResult(
                subject = obj.optString("subject", fallbackSubject).trim().ifBlank { fallbackSubject },
                topic = obj.optString("topic", "CBSE Class 10").trim().ifBlank { "CBSE Class 10" },
                questionSummary = questionSummary.ifBlank { "Mock Test Question" },
                mistakeMade = obj.optString("mistakeMade", "Watch out for the common exam trap here.").trim(),
                conceptFix = conceptFix.ifBlank { obj.optString("recallAnswer").trim() },
                recallQuestion = obj.optString("recallQuestion", questionSummary).trim(),
                recallAnswer = obj.optString("recallAnswer", conceptFix).trim()
            )
        }.getOrNull()
    }

    private fun parseVivaJson(raw: String): VivaEvaluationResult? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return runCatching {
            val obj = JSONObject(trimmed)
            val score = obj.optInt("scoreOutOf3", 0).coerceIn(0, 3)
            val matchedArr = obj.optJSONArray("matchedKeywords")
            val missingArr = obj.optJSONArray("missingOneMarkPoints")
            val matched = buildList {
                if (matchedArr != null) {
                    for (i in 0 until matchedArr.length()) {
                        val s = matchedArr.optString(i).trim()
                        if (s.isNotEmpty()) add(s)
                    }
                }
            }
            val missing = buildList {
                if (missingArr != null) {
                    for (i in 0 until missingArr.length()) {
                        val s = missingArr.optString(i).trim()
                        if (s.isNotEmpty()) add(s)
                    }
                }
            }
            val modelAnswer = obj.optString("modelAnswer").trim()
            if (modelAnswer.isEmpty() && matched.isEmpty() && missing.isEmpty()) return null
            VivaEvaluationResult(
                scoreOutOf3 = score,
                matchedKeywords = matched,
                missingOneMarkPoints = missing,
                modelAnswer = modelAnswer,
                coachTip = obj.optString("coachTip", "Lead with the definition and key condition first!").trim()
            )
        }.getOrNull()
    }

    private fun parseRescheduleJson(raw: String): Pair<String, List<RescheduledBlockProposal>>? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val validTypes = setOf("routine", "study", "break", "games", "noscreen", "workout", "sleep")
        return runCatching {
            val root = JSONObject(trimmed)
            val summary = root.optString("summary", "Schedule rebalanced around your fixed anchors.").trim()
            val arr = root.optJSONArray("blocks") ?: return null
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val start = obj.optString("startTime").trim()
                    val end = obj.optString("endTime").trim()
                    val title = obj.optString("title").trim().take(100)
                    val type = obj.optString("blockType", "study").trim().lowercase()
                    if (com.example.data.isValidHHmm(start) &&
                        com.example.data.isValidHHmm(end) &&
                        com.example.data.parseMinutes(end) > com.example.data.parseMinutes(start) &&
                        title.isNotEmpty()
                    ) {
                        add(
                            RescheduledBlockProposal(
                                startTime = start,
                                endTime = end,
                                title = title,
                                blockType = if (type in validTypes) type else "study"
                            )
                        )
                    }
                }
            }.sortedBy { com.example.data.parseMinutes(it.startTime) }
            summary to list
        }.getOrNull()
    }

    private fun parseFlashcardsJson(raw: String): List<GeneratedFlashcard> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        return runCatching {
            val root = JSONObject(trimmed)
            val arr = root.optJSONArray("cards") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val q = obj.optString("question").trim()
                    val a = obj.optString("answer").trim()
                    val subj = obj.optString("subject", "CBSE 10th").trim().ifEmpty { "CBSE 10th" }
                    if (q.isNotEmpty() && a.isNotEmpty()) {
                        add(GeneratedFlashcard(subject = subj, question = q, answer = a))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun decodeAndNormalizeBitmap(context: Context, uri: Uri, maxDimension: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while ((bounds.outWidth / sampleSize) > maxDimension * 2 ||
                (bounds.outHeight / sampleSize) > maxDimension * 2
            ) {
                sampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: return null

            val rotationDeg = context.contentResolver.openInputStream(uri)?.use { stream ->
                when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f

            val maxSide = maxOf(decoded.width, decoded.height)
            val scale = if (maxSide > maxDimension) maxDimension.toFloat() / maxSide.toFloat() else 1f
            if (rotationDeg == 0f && scale == 1f) return decoded

            val matrix = Matrix().apply {
                if (scale < 1f) postScale(scale, scale)
                if (rotationDeg != 0f) postRotate(rotationDeg)
            }
            val normalized = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (normalized !== decoded) decoded.recycle()
            normalized
        }.getOrNull()
    }
}
