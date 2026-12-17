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
private const val DEEP_PRIMARY_TIMEOUT_MS = 35_000L
private const val DEEP_FALLBACK_TIMEOUT_MS = 45_000L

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

data class StudentLiveContext(
    val studentName: String = "",
    val examTarget: String = "CBSE Class 10 Boards",
    val daysToTarget: Int = 0,
    val dayMode: String = "weekday",
    val customPresetLabel: String = "",
    val activeBlockSummary: String = "",
    val todayScheduleSummary: String = "",
    val streakCount: Long = 0L,
    val habitsDone: Int = 0,
    val habitsTotal: Int = 6,
    val habitLabels: List<String> = emptyList(),
    val topTargets: List<String> = emptyList(),
    val weakChapters: List<String> = emptyList(),
    val dueMistakesCount: Int = 0
) {
    fun toCompactContextBlock(): String = buildString {
        appendLine("[STUDENT LIVE SNAPSHOT]")
        if (studentName.isNotBlank()) appendLine("- Name: $studentName")
        appendLine("- Target: $examTarget ($daysToTarget days left)")
        val modeLabel = if (dayMode == "custom" && customPresetLabel.isNotBlank()) {
            "custom ($customPresetLabel)"
        } else {
            dayMode
        }
        appendLine("- Day Mode: $modeLabel | Streak: ${streakCount}d | Habits Today: $habitsDone/$habitsTotal")
        if (activeBlockSummary.isNotBlank()) appendLine("- Active Block: $activeBlockSummary")
        if (topTargets.isNotEmpty()) appendLine("- Top 3 Targets: ${topTargets.joinToString("; ")}")
        if (weakChapters.isNotEmpty()) appendLine("- Weak/Due Syllabus Chapters: ${weakChapters.take(5).joinToString(", ")}")
        if (dueMistakesCount > 0) appendLine("- Mistake Notebook Cards Due: $dueMistakesCount")
        if (todayScheduleSummary.isNotBlank()) appendLine("- Today's Schedule: $todayScheduleSummary")
        appendLine("[/STUDENT LIVE SNAPSHOT]")
    }
}

data class CoachChatMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val attachedImageUri: Uri? = null,
    val usedDeepReasoning: Boolean = false,
    val isStreaming: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

data class RebalancedHabitProposal(
    val label: String,
    val category: String,
    val rationale: String
)

sealed interface HabitRebalanceUiState {
    data object Idle : HabitRebalanceUiState
    data object Loading : HabitRebalanceUiState
    data class Success(
        val summary: String,
        val habits: List<RebalancedHabitProposal>
    ) : HabitRebalanceUiState
    data class Error(val message: String) : HabitRebalanceUiState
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

data class TopperAuditResult(
    val contentScoreOutOf5: Int,
    val presentationScoreOutOf5: Int,
    val keywordsUnderlined: Boolean,
    val finalAnswerBoxed: Boolean,
    val siUnitsAndStepsClean: Boolean,
    val diagramOrLabelingPresent: Boolean,
    val strengths: List<String>,
    val presentationFixes: List<String>,
    val topperRewriteTip: String
)

sealed interface TopperAuditUiState {
    data object Idle : TopperAuditUiState
    data object Loading : TopperAuditUiState
    data class Success(val result: TopperAuditResult) : TopperAuditUiState
    data class Error(val message: String) : TopperAuditUiState
}

data class FeynmanTurn(
    val fromJunior: Boolean,
    val text: String,
    val gapNote: String? = null
)

sealed interface FeynmanUiState {
    data object Idle : FeynmanUiState
    data object Thinking : FeynmanUiState
    data class Error(val message: String) : FeynmanUiState
}

sealed interface HandwritingCheckUiState {
    data object Idle : HandwritingCheckUiState
    data object Loading : HandwritingCheckUiState
    data class Streaming(val text: String) : HandwritingCheckUiState
    data class Success(val text: String) : HandwritingCheckUiState
    data class Error(val message: String) : HandwritingCheckUiState
}

data class GuardianAuditResult(
    val riskLevel: String,
    val summary: String,
    val detectedPatterns: List<String>,
    val adaptiveCheckInAdvice: String,
    val nextFocusAction: String,
    val lateNightAlert: String
)

sealed interface GuardianAuditUiState {
    data object Idle : GuardianAuditUiState
    data object Loading : GuardianAuditUiState
    data class Success(val result: GuardianAuditResult) : GuardianAuditUiState
    data class Error(val message: String) : GuardianAuditUiState
}

data class MorningBriefingResult(
    val headline: String,
    val firstSprintPlan: String,
    val energyTip: String,
    val dailyRallyLine: String
)

sealed interface MorningBriefingUiState {
    data object Idle : MorningBriefingUiState
    data object Loading : MorningBriefingUiState
    data class Success(val result: MorningBriefingResult) : MorningBriefingUiState
    data class Error(val message: String) : MorningBriefingUiState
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

    private val primaryDeepModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.MEDIUM)
    }

    private val fallbackDeepModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.LOW)
    }

    private val habitRebalanceSchema: Schema = Schema.obj(
        mapOf(
            "summary" to Schema.string("1-2 crisp sentences explaining why this rebalanced habit list fits the student's current goal and day mode"),
            "habits" to Schema.array(
                Schema.obj(
                    mapOf(
                        "label" to Schema.string("Short actionable daily checkbox habit (max 60 chars)"),
                        "category" to Schema.enumeration(
                            listOf("Study", "Health", "Focus", "Fitness", "Sleep", "Rest"),
                            "Habit category"
                        ),
                        "rationale" to Schema.string("Short 1-sentence reason why this habit helps today")
                    )
                )
            )
        )
    )

    private fun createHabitRebalanceModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = habitRebalanceSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are the Aspect Tracker AI Habit Coach. Craft 5 to 7 crisp, realistic, measurable daily checkbox habits " +
                        "tailored to the student's requested day intensity (Extra Study, Exam Crunch, Balanced, Rest & Recharge, or custom note) " +
                        "and live progress. Always include hydration and sleep/recovery habits alongside focused study targets. " +
                        "Output valid JSON matching the schema only."
                )
            }
        )

    private val primaryHabitModel by lazy {
        createHabitRebalanceModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackHabitModel by lazy {
        createHabitRebalanceModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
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

    private val topperAuditSchema: Schema = Schema.obj(
        mapOf(
            "contentScoreOutOf5" to Schema.integer("Integer CBSE content accuracy score from 0 to 5"),
            "presentationScoreOutOf5" to Schema.integer("Integer CBSE topper presentation score from 0 to 5"),
            "keywordsUnderlined" to Schema.boolean("True if key NCERT/CBSE keywords or headings are visibly underlined"),
            "finalAnswerBoxed" to Schema.boolean("True if final numerical answer or conclusion is boxed or clearly highlighted"),
            "siUnitsAndStepsClean" to Schema.boolean("True if SI units, step-marking structure, and balanced symbols are clean"),
            "diagramOrLabelingPresent" to Schema.boolean("True if neat diagram/flowchart/bullet layout or proper labels are present"),
            "strengths" to Schema.array(Schema.string("Short strength noticed in the handwritten answer")),
            "presentationFixes" to Schema.array(Schema.string("Actionable fix to gain +0.5 to +1 extra mark in CBSE boards")),
            "topperRewriteTip" to Schema.string("One concrete 1-2 sentence topper layout or opening-line tip")
        )
    )

    private fun createTopperAuditModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = topperAuditSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are a CBSE Class 10 Board Exam Head Examiner evaluating handwritten 3-mark and 5-mark answer sheets. " +
                        "Inspect both factual NCERT accuracy AND visual CBSE Topper Presentation: underlined keywords, boxed final answers, " +
                        "clear SI units & step-marking, spacing, and neat diagram labels. Output valid JSON matching the schema only."
                )
            }
        )

    private val feynmanSchema: Schema = Schema.obj(
        mapOf(
            "juniorReply" to Schema.string("Curious Class 8 junior response asking a sharp 'Wait, why does that happen?' follow-up, or celebrating once 100% clear"),
            "clarityScore" to Schema.integer("Integer 0 to 100 reflecting how completely and simply the student explained the concept"),
            "gapNote" to Schema.string("Short description of the remaining concept gap, or empty string if zero gaps remain"),
            "mastered" to Schema.boolean("True only when the explanation has zero conceptual gaps and clarityScore >= 90")
        )
    )

    private fun createFeynmanModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = feynmanSchema
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You roleplay a smart, curious Class 8 junior learning a CBSE Class 10 topic from the user (Feynman Technique). " +
                        "Stay friendly and concise (2-3 sentences max). If the explanation skips a cause, formula condition, or uses unexplained jargon, " +
                        "ask a sharp 'Wait, why does that happen?' question and name the gap in gapNote. " +
                        "Once every gap is closed clearly in simple words, set clarityScore >= 92, mastered = true, gapNote = '', and congratulate them! " +
                        "Output valid JSON matching the schema only."
                )
            }
        )

    private val primaryTopperModel by lazy {
        createTopperAuditModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackTopperModel by lazy {
        createTopperAuditModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val primaryFeynmanModel by lazy {
        createFeynmanModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackFeynmanModel by lazy {
        createFeynmanModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val guardianAuditSchema: Schema = Schema.obj(
        mapOf(
            "riskLevel" to Schema.enumeration(
                listOf("LOW", "MODERATE", "HIGH"),
                "Current distraction / focus drift risk level based on today's usage metrics"
            ),
            "summary" to Schema.string("Supportive, non-judgmental 2-sentence audit of today's focus vs distraction balance"),
            "detectedPatterns" to Schema.array(Schema.string("Crisp 1-sentence pattern observation e.g. app switching, late-night use, or strong focus window")),
            "adaptiveCheckInAdvice" to Schema.string("1 concise recommendation for random AI check-in cadence and distraction boundaries"),
            "nextFocusAction" to Schema.string("Concrete 1-sentence next study or reset action for the student right now"),
            "lateNightAlert" to Schema.string("Short late-night/sleep protection reminder if late-night risk exists, otherwise empty string")
        )
    )

    private fun createGuardianAuditModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = guardianAuditSchema
                maxOutputTokens = 1536
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are the Aspect Tracker AI Discipline Guardian for a student user. " +
                        "Analyze focus sessions, screen time breakdown (productive vs recreational), distraction interventions, " +
                        "recent check-in logs, late-night usage, and unfinished daily targets. " +
                        "Always keep a calm, supportive, zero-shame coaching tone. Never use moralizing or shaming language. " +
                        "Output valid JSON matching the schema only."
                )
            }
        )

    private val primaryGuardianModel by lazy {
        createGuardianAuditModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackGuardianModel by lazy {
        createGuardianAuditModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val morningBriefingSchema: Schema = Schema.obj(
        mapOf(
            "headline" to Schema.string("Crisp 5-8 word energizing morning opener"),
            "firstSprintPlan" to Schema.string("Exact first 20-minute study step based on schedule and weak chapters"),
            "energyTip" to Schema.string("Quick hydration, sunlight, or posture wake-up tip"),
            "dailyRallyLine" to Schema.string("One motivating sentence tied to exam countdown")
        )
    )

    private fun createMorningBriefingModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = morningBriefingSchema
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are the Aspect Tracker Morning Launch Coach for a student user. " +
                        "Deliver a crisp, practical, uplifting morning launch plan grounded in today's schedule, " +
                        "weak chapters, and wake streak. Output valid JSON matching the schema only."
                )
            }
        )

    private val primaryMorningBriefingModel by lazy {
        createMorningBriefingModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackMorningBriefingModel by lazy {
        createMorningBriefingModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val _uiState = MutableStateFlow<CoachUiState>(CoachUiState.Idle)
    val uiState: StateFlow<CoachUiState> = _uiState.asStateFlow()

    private val _deepReasoningEnabled = MutableStateFlow(false)
    val deepReasoningEnabled: StateFlow<Boolean> = _deepReasoningEnabled.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<CoachChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<CoachChatMessage>> = _chatMessages.asStateFlow()

    private val _chatSending = MutableStateFlow(false)
    val chatSending: StateFlow<Boolean> = _chatSending.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    private val modelChatHistory = mutableListOf<com.google.firebase.ai.type.Content>()

    private val _habitRebalanceState = MutableStateFlow<HabitRebalanceUiState>(HabitRebalanceUiState.Idle)
    val habitRebalanceState: StateFlow<HabitRebalanceUiState> = _habitRebalanceState.asStateFlow()

    private val _flashcardState = MutableStateFlow<FlashcardUiState>(FlashcardUiState.Idle)
    val flashcardState: StateFlow<FlashcardUiState> = _flashcardState.asStateFlow()

    private val _rescheduleState = MutableStateFlow<RescheduleUiState>(RescheduleUiState.Idle)
    val rescheduleState: StateFlow<RescheduleUiState> = _rescheduleState.asStateFlow()

    private val _mistakeScanState = MutableStateFlow<MistakeScanUiState>(MistakeScanUiState.Idle)
    val mistakeScanState: StateFlow<MistakeScanUiState> = _mistakeScanState.asStateFlow()

    private val _vivaState = MutableStateFlow<VivaUiState>(VivaUiState.Idle)
    val vivaState: StateFlow<VivaUiState> = _vivaState.asStateFlow()

    private val _topperAuditState = MutableStateFlow<TopperAuditUiState>(TopperAuditUiState.Idle)
    val topperAuditState: StateFlow<TopperAuditUiState> = _topperAuditState.asStateFlow()

    private val _feynmanState = MutableStateFlow<FeynmanUiState>(FeynmanUiState.Idle)
    val feynmanState: StateFlow<FeynmanUiState> = _feynmanState.asStateFlow()

    private val _feynmanTurns = MutableStateFlow<List<FeynmanTurn>>(emptyList())
    val feynmanTurns: StateFlow<List<FeynmanTurn>> = _feynmanTurns.asStateFlow()

    private val _feynmanClarityScore = MutableStateFlow(0)
    val feynmanClarityScore: StateFlow<Int> = _feynmanClarityScore.asStateFlow()

    private val _feynmanMastered = MutableStateFlow(false)
    val feynmanMastered: StateFlow<Boolean> = _feynmanMastered.asStateFlow()

    private val _handwritingState = MutableStateFlow<HandwritingCheckUiState>(HandwritingCheckUiState.Idle)
    val handwritingState: StateFlow<HandwritingCheckUiState> = _handwritingState.asStateFlow()

    private val _guardianAuditState = MutableStateFlow<GuardianAuditUiState>(GuardianAuditUiState.Idle)
    val guardianAuditState: StateFlow<GuardianAuditUiState> = _guardianAuditState.asStateFlow()

    private val _morningBriefingState = MutableStateFlow<MorningBriefingUiState>(MorningBriefingUiState.Idle)
    val morningBriefingState: StateFlow<MorningBriefingUiState> = _morningBriefingState.asStateFlow()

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

    fun setDeepReasoningEnabled(enabled: Boolean) {
        _deepReasoningEnabled.value = enabled
    }

    fun clearChatHistory() {
        modelChatHistory.clear()
        _chatMessages.value = emptyList()
        _chatError.value = null
        _chatSending.value = false
    }

    fun dismissChatError() {
        _chatError.value = null
    }

    fun sendCoachMessage(
        context: Context,
        prompt: String,
        imageUri: Uri? = null,
        liveContext: StudentLiveContext? = null
    ) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty() && imageUri == null) return
        if (_chatSending.value) return

        val appCtx = context.applicationContext
        val useDeep = _deepReasoningEnabled.value
        val displayPrompt = trimmed.ifEmpty { "Solve and explain the attached photo step by step." }
        val userMsg = CoachChatMessage(
            isUser = true,
            text = displayPrompt,
            attachedImageUri = imageUri,
            usedDeepReasoning = useDeep
        )
        val assistantMsgId = java.util.UUID.randomUUID().toString()
        val placeholderAssistant = CoachChatMessage(
            id = assistantMsgId,
            isUser = false,
            text = "",
            usedDeepReasoning = useDeep,
            isStreaming = true
        )

        _chatError.value = null
        _chatSending.value = true
        _chatMessages.value = _chatMessages.value + userMsg + placeholderAssistant

        viewModelScope.launch {
            try {
                val decodedBitmap = if (imageUri != null) {
                    withContext(Dispatchers.IO) {
                        decodeAndNormalizeBitmap(appCtx, imageUri, maxDimension = 1024)
                    }
                } else {
                    null
                }

                if (imageUri != null && decodedBitmap == null) {
                    _chatMessages.value = _chatMessages.value.filterNot { it.id == assistantMsgId }
                    _chatError.value = "Could not read that photo. Try picking a clearer image."
                    _chatSending.value = false
                    return@launch
                }

                val enrichedPrompt = buildString {
                    if (liveContext != null) {
                        appendLine(liveContext.toCompactContextBlock())
                    }
                    if (useDeep) {
                        appendLine("[MODE: DEEP REASONING — show crystal-clear step-by-step derivations, formulas, SI units, and verify every sign/calculation.]")
                    }
                    append(displayPrompt)
                }

                val turnContent = content("user") {
                    if (decodedBitmap != null) {
                        image(decodedBitmap)
                    }
                    text(enrichedPrompt)
                }

                val historySnapshot = modelChatHistory.takeLast(16).toList()
                val primary = if (useDeep) primaryDeepModel else primaryModel
                val fallback = if (useDeep) fallbackDeepModel else fallbackModel
                val pTimeout = when {
                    useDeep -> DEEP_PRIMARY_TIMEOUT_MS
                    decodedBitmap != null -> VISION_PRIMARY_TIMEOUT_MS
                    else -> PRIMARY_TIMEOUT_MS
                }
                val fTimeout = when {
                    useDeep -> DEEP_FALLBACK_TIMEOUT_MS
                    decodedBitmap != null -> VISION_FALLBACK_TIMEOUT_MS
                    else -> FALLBACK_TIMEOUT_MS
                }

                val fullText = runWithFallback(
                    primary = primary,
                    fallback = fallback,
                    primaryTimeoutMs = pTimeout,
                    fallbackTimeoutMs = fTimeout
                ) { model ->
                    val chat = model.startChat(history = historySnapshot)
                    val acc = StringBuilder()
                    chat.sendMessageStream(turnContent).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            acc.append(delta)
                            val snapshot = acc.toString()
                            _chatMessages.value = _chatMessages.value.map { m ->
                                if (m.id == assistantMsgId) m.copy(text = snapshot, isStreaming = true) else m
                            }
                        }
                    }
                    acc.toString()
                }

                if (fullText.isNotBlank()) {
                    _chatMessages.value = _chatMessages.value.map { m ->
                        if (m.id == assistantMsgId) m.copy(text = fullText, isStreaming = false) else m
                    }
                    val historyUserSummary = if (decodedBitmap != null) {
                        "[Attached study photo] $displayPrompt"
                    } else {
                        displayPrompt
                    }
                    modelChatHistory.add(content("user") { text(historyUserSummary) })
                    modelChatHistory.add(content("model") { text(fullText) })
                    while (modelChatHistory.size > 20) {
                        modelChatHistory.removeAt(0)
                    }
                } else {
                    _chatMessages.value = _chatMessages.value.filterNot { it.id == assistantMsgId }
                    _chatError.value = "Gemini returned an empty reply. Please try again."
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Multi-turn coach timed out after fallback", e)
                _chatMessages.value = _chatMessages.value.filterNot { it.id == assistantMsgId }
                _chatError.value = "Request timed out. Try again or switch to Fast mode."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Multi-turn coach failed", e)
                _chatMessages.value = _chatMessages.value.filterNot { it.id == assistantMsgId }
                _chatError.value = e.localizedMessage ?: "Unable to reach Gemini right now."
            } finally {
                _chatSending.value = false
            }
        }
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
        reason: String,
        customPresetLabel: String = "",
        liveContext: StudentLiveContext? = null
    ) {
        val cleanReason = reason.trim().ifBlank { "My day went off-track; rebalance remaining study slots." }
        viewModelScope.launch {
            _rescheduleState.value = RescheduleUiState.Loading
            try {
                val scheduleText = currentBlocks.joinToString("\n") { b ->
                    "- ${b.startTime} to ${b.endTime} [${b.blockType}] ${b.title}"
                }.ifBlank { "(Empty schedule)" }

                val modeGuidance = when {
                    dayMode == "custom" && customPresetLabel.contains("Rest", ignoreCase = true) ->
                        "This is a Custom REST & RECHARGE Day — prioritize genuine mental recovery, light 1-2h stress-free revision, hydration, outdoor/hobby time, and early sleep (<11 PM)."
                    dayMode == "custom" ->
                        "This is a Custom EXTRA STUDY / DIY Day — maximize high-focus written recall blocks with structured 15-30m eye-rest breaks, 18:00-19:00 No-Screen Hour, 20:00-21:00 Workout, and 23:00 Bedtime."
                    dayMode == "sunday" ->
                        "This is Sunday Mock Day — preserve a timed mock or deep error analysis alongside 18:00-19:00 No-Screen Hour, 20:00-21:00 Workout, and 23:00 Bedtime."
                    else ->
                        "This is a Weekday — preserve fixed anchors (School if present, 18:00-19:00 No-Screen Hour, 20:00-21:00 Workout, and 23:00 Bedtime)."
                }

                val prompt = buildString {
                    appendLine("Day mode: $dayMode ${if (customPresetLabel.isNotBlank()) "($customPresetLabel)" else ""}")
                    appendLine("Current local time: $currentTimeHHmm")
                    appendLine("Student's request: $cleanReason")
                    appendLine("Guidance: $modeGuidance")
                    if (liveContext != null && liveContext.weakChapters.isNotEmpty()) {
                        appendLine("Weak syllabus chapters to prioritize in study blocks: ${liveContext.weakChapters.take(4).joinToString(", ")}")
                    }
                    if (liveContext != null && liveContext.topTargets.isNotEmpty()) {
                        appendLine("Student's Top 3 Targets today: ${liveContext.topTargets.joinToString("; ")}")
                    }
                    appendLine("Current schedule blocks:")
                    appendLine(scheduleText)
                    appendLine()
                    appendLine("Return the full updated day schedule (keeping already-finished blocks before $currentTimeHHmm intact unless the student asked for a full-day redesign). Ensure zero overlaps, strictly increasing 24-hour HH:mm times (startTime < endTime), and valid blockType.")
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

    fun removeRescheduleProposalAt(index: Int) {
        val current = _rescheduleState.value as? RescheduleUiState.Success ?: return
        if (current.blocks.size <= 1 || index !in current.blocks.indices) return
        val updated = current.blocks.toMutableList().apply { removeAt(index) }
        _rescheduleState.value = current.copy(blocks = updated)
    }

    fun generateRebalancedHabits(
        goalMode: String,
        customNote: String,
        currentHabits: List<com.example.data.CustomHabitItem>,
        liveContext: StudentLiveContext? = null
    ) {
        viewModelScope.launch {
            _habitRebalanceState.value = HabitRebalanceUiState.Loading
            try {
                val existingSummary = currentHabits.joinToString("\n") { "- [${it.category}] ${it.label}" }
                    .ifBlank { "(Default 6 habits)" }
                val prompt = buildString {
                    appendLine("Requested Habit Balance Mode: $goalMode")
                    if (customNote.isNotBlank()) appendLine("Student note: ${customNote.trim()}")
                    if (liveContext != null) appendLine(liveContext.toCompactContextBlock())
                    appendLine("Current daily checkboxes:")
                    appendLine(existingSummary)
                    appendLine()
                    appendLine("Design 5 to 7 crisp, realistic, high-impact daily checkbox habits for this mode. Keep labels concise (under 55 chars) so they fit cleanly on mobile checkboxes.")
                }

                val rawJson = runWithFallback(
                    primary = primaryHabitModel,
                    fallback = fallbackHabitModel
                ) { model ->
                    val sb = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        chunk.text?.let { sb.append(it) }
                    }
                    sb.toString()
                }

                val parsed = parseHabitRebalanceJson(rawJson)
                if (parsed == null || parsed.second.isEmpty()) {
                    _habitRebalanceState.value = HabitRebalanceUiState.Error(
                        "Couldn't build a habit plan right now. Please try again."
                    )
                } else {
                    _habitRebalanceState.value = HabitRebalanceUiState.Success(
                        summary = parsed.first,
                        habits = parsed.second
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI Habit rebalance timed out", e)
                _habitRebalanceState.value = HabitRebalanceUiState.Error("Habit rebalancer timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Habit rebalance failed", e)
                _habitRebalanceState.value = HabitRebalanceUiState.Error(
                    e.localizedMessage ?: "Unable to rebalance daily habits right now."
                )
            }
        }
    }

    fun clearHabitRebalance() {
        _habitRebalanceState.value = HabitRebalanceUiState.Idle
    }

    private fun parseHabitRebalanceJson(raw: String): Pair<String, List<RebalancedHabitProposal>>? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val validCats = setOf("Study", "Health", "Focus", "Fitness", "Sleep", "Rest")
        return runCatching {
            val root = JSONObject(trimmed)
            val summary = root.optString("summary", "Rebalanced daily checklist for today's rhythm.").trim()
            val arr = root.optJSONArray("habits") ?: return null
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val label = obj.optString("label").trim().take(80)
                    val cat = obj.optString("category", "Study").trim()
                    val rationale = obj.optString("rationale", "").trim()
                    if (label.isNotEmpty()) {
                        add(
                            RebalancedHabitProposal(
                                label = label,
                                category = if (cat in validCats) cat else "Study",
                                rationale = rationale
                            )
                        )
                    }
                }
            }
            summary to list
        }.getOrNull()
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

    fun gradeHandwrittenAnswerSheet(
        context: Context,
        imageUri: Uri,
        subject: String,
        marksType: Int
    ) {
        val appCtx = context.applicationContext
        viewModelScope.launch {
            _topperAuditState.value = TopperAuditUiState.Loading
            try {
                val bitmap = withContext(Dispatchers.IO) {
                    decodeAndNormalizeBitmap(appCtx, imageUri, maxDimension = 1200)
                }
                if (bitmap == null) {
                    _topperAuditState.value = TopperAuditUiState.Error(
                        "Could not read that answer sheet photo. Try a brighter, focused shot."
                    )
                    return@launch
                }

                val promptContent = content {
                    image(bitmap)
                    text(
                        "Audit this handwritten CBSE Class 10 $subject ${marksType}-mark answer sheet. " +
                            "Score content accuracy (0-5) and CBSE Topper Presentation (0-5). " +
                            "Check specifically for underlined keywords, boxed final answer, clean SI units/step-marking, " +
                            "and diagram/structure labeling. Provide crisp strengths, presentationFixes, and one topperRewriteTip."
                    )
                }

                val rawJson = runWithFallback(
                    primary = primaryTopperModel,
                    fallback = fallbackTopperModel,
                    primaryTimeoutMs = VISION_PRIMARY_TIMEOUT_MS,
                    fallbackTimeoutMs = VISION_FALLBACK_TIMEOUT_MS
                ) { model ->
                    val sb = StringBuilder()
                    model.generateContentStream(promptContent).collect { chunk ->
                        chunk.text?.let { sb.append(it) }
                    }
                    sb.toString()
                }

                val parsed = parseTopperAuditJson(rawJson)
                if (parsed == null) {
                    _topperAuditState.value = TopperAuditUiState.Error(
                        "Couldn't read the handwritten sheet clearly. Try capturing closer in good light."
                    )
                } else {
                    _topperAuditState.value = TopperAuditUiState.Success(parsed)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Topper presentation grader timed out", e)
                _topperAuditState.value = TopperAuditUiState.Error("Audit timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Topper presentation grader failed", e)
                _topperAuditState.value = TopperAuditUiState.Error(
                    e.localizedMessage ?: "Unable to audit answer sheet right now."
                )
            }
        }
    }

    fun clearTopperAudit() {
        _topperAuditState.value = TopperAuditUiState.Idle
    }

    fun startFeynmanSession(topic: String) {
        val cleanTopic = topic.trim().ifBlank { "Ohm's Law & Resistance" }
        _feynmanClarityScore.value = 0
        _feynmanMastered.value = false
        _feynmanState.value = FeynmanUiState.Idle
        _feynmanTurns.value = listOf(
            FeynmanTurn(
                fromJunior = true,
                text = "Hey senior! I'm stuck on \"$cleanTopic\". Can you explain it to me in super simple words like I'm in Class 8?"
            )
        )
    }

    fun sendFeynmanExplanation(topic: String, explanation: String) {
        val cleanExplanation = explanation.trim()
        if (cleanExplanation.isEmpty()) return
        val cleanTopic = topic.trim().ifBlank { "CBSE Class 10 Topic" }

        val updatedHistory = _feynmanTurns.value + FeynmanTurn(fromJunior = false, text = cleanExplanation)
        _feynmanTurns.value = updatedHistory
        _feynmanState.value = FeynmanUiState.Thinking

        viewModelScope.launch {
            try {
                val transcript = updatedHistory.takeLast(8).joinToString("\n") { t ->
                    val role = if (t.fromJunior) "Junior" else "Senior"
                    "$role: ${t.text}"
                }
                val prompt = buildString {
                    appendLine("Topic: CBSE Class 10 - $cleanTopic")
                    appendLine("Conversation so far:")
                    appendLine(transcript)
                    appendLine()
                    appendLine(
                        "Respond as the curious Class 8 junior. Ask one probing 'Wait, why does that happen?' question " +
                            "if any concept gap, missing condition, or unexplained jargon remains. If the explanation is completely clear and accurate, mark mastered=true."
                    )
                }

                val rawJson = runWithFallback(
                    primary = primaryFeynmanModel,
                    fallback = fallbackFeynmanModel
                ) { model ->
                    val sb = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        chunk.text?.let { sb.append(it) }
                    }
                    sb.toString()
                }

                val obj = runCatching { JSONObject(rawJson.trim()) }.getOrNull()
                if (obj == null) {
                    _feynmanState.value = FeynmanUiState.Error("Couldn't parse junior's reply. Try explaining again.")
                    return@launch
                }

                val reply = obj.optString("juniorReply").trim()
                    .ifBlank { "Wait, could you explain why that happens with a quick example?" }
                val score = obj.optInt("clarityScore", (_feynmanClarityScore.value + 20).coerceAtMost(95)).coerceIn(0, 100)
                val gapNote = obj.optString("gapNote").trim().ifBlank { null }
                val mastered = obj.optBoolean("mastered", false) || score >= 92

                _feynmanClarityScore.value = score
                _feynmanMastered.value = mastered
                _feynmanTurns.value = _feynmanTurns.value + FeynmanTurn(
                    fromJunior = true,
                    text = reply,
                    gapNote = if (mastered) null else gapNote
                )
                _feynmanState.value = FeynmanUiState.Idle
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Feynman mode timed out", e)
                _feynmanState.value = FeynmanUiState.Error("Timed out waiting for reply. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Feynman mode failed", e)
                _feynmanState.value = FeynmanUiState.Error(
                    e.localizedMessage ?: "Unable to continue Feynman session right now."
                )
            }
        }
    }

    fun resetFeynman() {
        _feynmanTurns.value = emptyList()
        _feynmanClarityScore.value = 0
        _feynmanMastered.value = false
        _feynmanState.value = FeynmanUiState.Idle
    }

    fun checkScratchpadHandwriting(bitmap: Bitmap) {
        viewModelScope.launch {
            _handwritingState.value = HandwritingCheckUiState.Loading
            try {
                val promptContent = content {
                    image(bitmap)
                    text(
                        "Read this handwritten Class 10 CBSE scratchpad canvas carefully (it may contain a Maths derivation, " +
                            "quadratic/trigonometry step, physics numerical, or chemical equation). " +
                            "1) Transcribe what you see cleanly in 1 line. " +
                            "2) Check for any sign flip, algebra slip, missing unit, or unbalanced chemical atoms. " +
                            "3) Show the corrected step or balanced equation concisely in crisp bullet points."
                    )
                }

                val fullText = runWithFallback(
                    primary = primaryModel,
                    fallback = fallbackModel,
                    primaryTimeoutMs = VISION_PRIMARY_TIMEOUT_MS,
                    fallbackTimeoutMs = VISION_FALLBACK_TIMEOUT_MS
                ) { model ->
                    val acc = StringBuilder()
                    model.generateContentStream(promptContent).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            acc.append(delta)
                            _handwritingState.value = HandwritingCheckUiState.Streaming(acc.toString())
                        }
                    }
                    acc.toString()
                }

                if (fullText.isNotBlank()) {
                    _handwritingState.value = HandwritingCheckUiState.Success(fullText)
                } else {
                    _handwritingState.value = HandwritingCheckUiState.Error(
                        "Could not read the handwriting clearly. Try writing a little larger on the canvas."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Handwriting check timed out", e)
                _handwritingState.value = HandwritingCheckUiState.Error("Handwriting check timed out. Try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Handwriting check failed", e)
                _handwritingState.value = HandwritingCheckUiState.Error(
                    e.localizedMessage ?: "Unable to check handwriting right now."
                )
            }
        }
    }

    fun clearHandwritingCheck() {
        _handwritingState.value = HandwritingCheckUiState.Idle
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

    fun clearGuardianAudit() {
        _guardianAuditState.value = GuardianAuditUiState.Idle
    }

    fun analyzeDisciplinePatterns(
        liveContext: StudentLiveContext,
        progress: com.example.discipline.DisciplineProgressState,
        breakdown: com.example.discipline.ScreenTimeBreakdown,
        behaviorInsight: com.example.discipline.RecentBehaviorInsight
    ) {
        viewModelScope.launch {
            _guardianAuditState.value = GuardianAuditUiState.Loading
            try {
                val recentChecksSummary = progress.recentCheckIns.take(6).joinToString(" | ") { c ->
                    "${c.responseLabel} (switches=${c.switchesLast5Min})"
                }.ifBlank { "No recent check-ins logged today" }

                val prompt = buildString {
                    appendLine(liveContext.toCompactContextBlock())
                    appendLine()
                    appendLine("[DIGITAL DETOX TELEMETRY]")
                    appendLine("- Daily Discipline Score: ${progress.dailyScore}/100 | Level ${progress.levelInfo().level} (${progress.levelInfo().title})")
                    appendLine("- Focus Completed Today: ${progress.focusSessionsToday} sessions (${progress.focusMinutesToday}m)")
                    appendLine("- Screen Time Breakdown: Total=${breakdown.totalMinutes}m | Productive=${breakdown.productiveMinutes}m | Recreational=${breakdown.recreationalMinutes}m | LateNight=${breakdown.lateNightMinutes}m")
                    appendLine("- Distraction Interventions: ${progress.interventionsToday} triggered, ${progress.interventionsWonToday} won | Urge Resets: ${progress.urgeResetsCompleted}")
                    appendLine("- Recent 5m Behavior: ${behaviorInsight.summaryNote} (switches=${behaviorInsight.switchesLast5Min}, lateNight=${behaviorInsight.lateNightActive})")
                    appendLine("- Recent Check-Ins: $recentChecksSummary")
                    appendLine("[/DIGITAL DETOX TELEMETRY]")
                    appendLine()
                    appendLine(
                        "Audit my current discipline pattern, flag repeated distraction loops or late-night risk without shaming, " +
                            "and give me one practical immediate action to protect my study goals."
                    )
                }

                val rawJson = runWithFallback(
                    primary = primaryGuardianModel,
                    fallback = fallbackGuardianModel
                ) { model ->
                    val sb = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        chunk.text?.let { sb.append(it) }
                    }
                    sb.toString()
                }

                val parsed = parseGuardianAuditJson(rawJson)
                if (parsed != null) {
                    _guardianAuditState.value = GuardianAuditUiState.Success(parsed)
                } else {
                    _guardianAuditState.value = GuardianAuditUiState.Error("Couldn't parse Guardian audit. Please retry.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Guardian audit timed out", e)
                _guardianAuditState.value = GuardianAuditUiState.Error("AI Guardian audit timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Guardian audit failed", e)
                _guardianAuditState.value = GuardianAuditUiState.Error(
                    e.localizedMessage ?: "Unable to run AI Guardian audit right now."
                )
            }
        }
    }

    private fun parseGuardianAuditJson(raw: String): GuardianAuditResult? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return runCatching {
            val obj = JSONObject(trimmed)
            val arr = obj.optJSONArray("detectedPatterns")
            val patterns = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i).trim()
                        if (s.isNotEmpty()) add(s)
                    }
                }
            }
            val summary = obj.optString("summary").trim()
            if (summary.isEmpty()) return null
            GuardianAuditResult(
                riskLevel = obj.optString("riskLevel", "LOW").trim().uppercase(),
                summary = summary,
                detectedPatterns = patterns,
                adaptiveCheckInAdvice = obj.optString("adaptiveCheckInAdvice", "Keep random check-ins active during study hours.").trim(),
                nextFocusAction = obj.optString("nextFocusAction", "Start one 25-minute focus sprint now.").trim(),
                lateNightAlert = obj.optString("lateNightAlert", "").trim()
            )
        }.getOrNull()
    }

    private fun parseTopperAuditJson(raw: String): TopperAuditResult? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return runCatching {
            val obj = JSONObject(trimmed)
            val strengthsArr = obj.optJSONArray("strengths")
            val fixesArr = obj.optJSONArray("presentationFixes")
            val strengths = buildList {
                if (strengthsArr != null) {
                    for (i in 0 until strengthsArr.length()) {
                        val s = strengthsArr.optString(i).trim()
                        if (s.isNotEmpty()) add(s)
                    }
                }
            }
            val fixes = buildList {
                if (fixesArr != null) {
                    for (i in 0 until fixesArr.length()) {
                        val s = fixesArr.optString(i).trim()
                        if (s.isNotEmpty()) add(s)
                    }
                }
            }
            TopperAuditResult(
                contentScoreOutOf5 = obj.optInt("contentScoreOutOf5", 3).coerceIn(0, 5),
                presentationScoreOutOf5 = obj.optInt("presentationScoreOutOf5", 3).coerceIn(0, 5),
                keywordsUnderlined = obj.optBoolean("keywordsUnderlined", false),
                finalAnswerBoxed = obj.optBoolean("finalAnswerBoxed", false),
                siUnitsAndStepsClean = obj.optBoolean("siUnitsAndStepsClean", false),
                diagramOrLabelingPresent = obj.optBoolean("diagramOrLabelingPresent", false),
                strengths = strengths,
                presentationFixes = fixes,
                topperRewriteTip = obj.optString(
                    "topperRewriteTip",
                    "Underline 2 NCERT keywords per point and box your final answer with SI units."
                ).trim()
            )
        }.getOrNull()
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

    fun clearMorningBriefing() {
        _morningBriefingState.value = MorningBriefingUiState.Idle
    }

    fun generateMorningBriefing(
        liveContext: StudentLiveContext,
        wakeStats: com.example.alarm.AlarmWakeStats
    ) {
        viewModelScope.launch {
            _morningBriefingState.value = MorningBriefingUiState.Loading
            try {
                val prompt = buildString {
                    appendLine(liveContext.toCompactContextBlock())
                    appendLine()
                    appendLine("[WAKE STATS]")
                    appendLine("- Wake-Up Streak: ${wakeStats.wakeStreakDays} days")
                    appendLine("- Wake Missions Cleared: ${wakeStats.missionsClearedTotal}")
                    appendLine("- Wake XP: ${wakeStats.totalWakeXpEarned}")
                    appendLine()
                    appendLine("Generate a focused, energizing morning launch briefing in JSON.")
                }

                val rawJson = runWithFallback(
                    primary = primaryMorningBriefingModel,
                    fallback = fallbackMorningBriefingModel
                ) { model ->
                    val sb = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        chunk.text?.let { sb.append(it) }
                    }
                    sb.toString()
                }

                val obj = JSONObject(rawJson.trim())
                _morningBriefingState.value = MorningBriefingUiState.Success(
                    MorningBriefingResult(
                        headline = obj.optString("headline", "Fresh Morning, Fresh Lead").ifBlank { "Fresh Morning, Fresh Lead" },
                        firstSprintPlan = obj.optString(
                            "firstSprintPlan",
                            "Open your notebook for a clean 25-minute focus sprint."
                        ).ifBlank { "Open your notebook for a clean 25-minute focus sprint." },
                        energyTip = obj.optString(
                            "energyTip",
                            "Drink a full glass of water and step near daylight for 2 minutes."
                        ).ifBlank { "Drink a full glass of water and step near daylight for 2 minutes." },
                        dailyRallyLine = obj.optString(
                            "dailyRallyLine",
                            "One strong morning sets up your whole day."
                        ).ifBlank { "One strong morning sets up your whole day." }
                    )
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Morning briefing timed out", e)
                _morningBriefingState.value = MorningBriefingUiState.Error(
                    "Morning briefing timed out. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Morning briefing failed", e)
                _morningBriefingState.value = MorningBriefingUiState.Error(
                    e.localizedMessage ?: "Could not generate morning briefing right now."
                )
            }
        }
    }
}
