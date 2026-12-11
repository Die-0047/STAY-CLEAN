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

    private val primaryRescheduleModel by lazy {
        createRescheduleModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackRescheduleModel by lazy {
        createRescheduleModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val _uiState = MutableStateFlow<CoachUiState>(CoachUiState.Idle)
    val uiState: StateFlow<CoachUiState> = _uiState.asStateFlow()

    private val _flashcardState = MutableStateFlow<FlashcardUiState>(FlashcardUiState.Idle)
    val flashcardState: StateFlow<FlashcardUiState> = _flashcardState.asStateFlow()

    private val _rescheduleState = MutableStateFlow<RescheduleUiState>(RescheduleUiState.Idle)
    val rescheduleState: StateFlow<RescheduleUiState> = _rescheduleState.asStateFlow()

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

    fun clearReschedule() {
        _rescheduleState.value = RescheduleUiState.Idle
    }

    fun clearFlashcardScan() {
        _flashcardState.value = FlashcardUiState.Idle
    }

    fun clearResponse() {
        _uiState.value = CoachUiState.Idle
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
