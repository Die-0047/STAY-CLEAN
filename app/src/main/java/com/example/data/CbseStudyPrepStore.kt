package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

private val Context.cbsePrepDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aspect_cbse_prep_prefs"
)

enum class ChapterMastery(
    val level: Int,
    val label: String,
    val accentHex: Long
) {
    NOT_STARTED(0, "Not Started", 0xFF64748BL),
    REVISED(1, "Revised", 0xFFF59E0BL),
    BOARD_READY(2, "Board-Ready", 0xFF10B981L);

    fun next(): ChapterMastery = when (this) {
        NOT_STARTED -> REVISED
        REVISED -> BOARD_READY
        BOARD_READY -> NOT_STARTED
    }

    companion object {
        fun fromLevel(level: Int): ChapterMastery =
            entries.firstOrNull { it.level == level } ?: NOT_STARTED
    }
}

data class SyllabusChapter(
    val id: String,
    val subject: String,
    val chapterNumber: String,
    val title: String,
    val mastery: ChapterMastery = ChapterMastery.NOT_STARTED,
    val stampedSessions: Int = 0
)

/**
 * Rationalized CBSE Class 10 (2026-2027) Chapter Checklist across Maths, Science, SST, English, Hindi.
 */
val DEFAULT_CBSE_CLASS_10_CHAPTERS: List<SyllabusChapter> = listOf(
    // Maths
    SyllabusChapter("m1", "Maths", "Ch.1", "Real Numbers"),
    SyllabusChapter("m2", "Maths", "Ch.2", "Polynomials"),
    SyllabusChapter("m3", "Maths", "Ch.3", "Pair of Linear Equations"),
    SyllabusChapter("m4", "Maths", "Ch.4", "Quadratic Equations"),
    SyllabusChapter("m5", "Maths", "Ch.5", "Arithmetic Progressions"),
    SyllabusChapter("m6", "Maths", "Ch.6", "Triangles"),
    SyllabusChapter("m7", "Maths", "Ch.7", "Coordinate Geometry"),
    SyllabusChapter("m8", "Maths", "Ch.8", "Introduction to Trigonometry"),
    SyllabusChapter("m9", "Maths", "Ch.9", "Applications of Trigonometry"),
    SyllabusChapter("m10", "Maths", "Ch.10", "Circles"),
    SyllabusChapter("m11", "Maths", "Ch.11", "Areas Related to Circles"),
    SyllabusChapter("m12", "Maths", "Ch.12", "Surface Areas and Volumes"),
    SyllabusChapter("m13", "Maths", "Ch.13", "Statistics"),
    SyllabusChapter("m14", "Maths", "Ch.14", "Probability"),
    // Science
    SyllabusChapter("s1", "Science", "Ch.1", "Chemical Reactions & Equations"),
    SyllabusChapter("s2", "Science", "Ch.2", "Acids, Bases and Salts"),
    SyllabusChapter("s3", "Science", "Ch.3", "Metals and Non-Metals"),
    SyllabusChapter("s4", "Science", "Ch.4", "Carbon and Its Compounds"),
    SyllabusChapter("s5", "Science", "Ch.5", "Life Processes"),
    SyllabusChapter("s6", "Science", "Ch.6", "Control and Coordination"),
    SyllabusChapter("s7", "Science", "Ch.7", "How Do Organisms Reproduce"),
    SyllabusChapter("s8", "Science", "Ch.8", "Heredity"),
    SyllabusChapter("s9", "Science", "Ch.9", "Light \u2013 Reflection & Refraction"),
    SyllabusChapter("s10", "Science", "Ch.10", "Human Eye & Colourful World"),
    SyllabusChapter("s11", "Science", "Ch.11", "Electricity"),
    SyllabusChapter("s12", "Science", "Ch.12", "Magnetic Effects of Electric Current"),
    SyllabusChapter("s13", "Science", "Ch.13", "Our Environment"),
    // SST
    SyllabusChapter("sst1", "SST", "Hist 1", "Rise of Nationalism in Europe"),
    SyllabusChapter("sst2", "SST", "Hist 2", "Nationalism in India"),
    SyllabusChapter("sst3", "SST", "Hist 3", "Print Culture & Modern World"),
    SyllabusChapter("sst4", "SST", "Geo 1", "Resources and Development"),
    SyllabusChapter("sst5", "SST", "Geo 4", "Agriculture"),
    SyllabusChapter("sst6", "SST", "Geo 6", "Manufacturing Industries"),
    SyllabusChapter("sst7", "SST", "Civ 1", "Power Sharing"),
    SyllabusChapter("sst8", "SST", "Civ 2", "Federalism"),
    SyllabusChapter("sst9", "SST", "Civ 4", "Political Parties"),
    SyllabusChapter("sst10", "SST", "Eco 1", "Development"),
    SyllabusChapter("sst11", "SST", "Eco 2", "Sectors of Indian Economy"),
    SyllabusChapter("sst12", "SST", "Eco 3", "Money and Credit"),
    // English
    SyllabusChapter("e1", "English", "Prose", "First Flight \u2013 Prose"),
    SyllabusChapter("e2", "English", "Poetry", "First Flight \u2013 Poetry"),
    SyllabusChapter("e3", "English", "Suppl.", "Footprints Without Feet"),
    SyllabusChapter("e4", "English", "Write", "Grammar & Analytical Paragraph"),
    // Hindi
    SyllabusChapter("h1", "Hindi", "Gadya", "Kshitij \u2013 Gadya Khand"),
    SyllabusChapter("h2", "Hindi", "Kavya", "Kshitij \u2013 Kavya Khand"),
    SyllabusChapter("h3", "Hindi", "Suppl.", "Kritika Bhag 2"),
    SyllabusChapter("h4", "Hindi", "Write", "Vyakaran & Rachnatmak Lekhan")
)

/**
 * Spaced-repetition AI Mistake Notebook card.
 * reviewStage:
 *  - 0: First review scheduled +3 days after creation
 *  - 1: Second review scheduled +7 days after first recall pass
 *  - 2: Mastered!
 */
data class MistakeCard(
    val id: String = "mist_${UUID.randomUUID().toString().replace("-", "").take(10)}",
    val subject: String,
    val topic: String,
    val questionSummary: String,
    val mistakeMade: String,
    val conceptFix: String,
    val recallQuestion: String,
    val recallAnswer: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val nextReviewAtMs: Long = System.currentTimeMillis() + THREE_DAYS_MS,
    val reviewStage: Int = 0
) {
    val isMastered: Boolean get() = reviewStage >= 2

    fun isDueForReview(nowMs: Long = System.currentTimeMillis()): Boolean =
        !isMastered && nowMs >= nextReviewAtMs

    fun reviewStatusLabel(nowMs: Long = System.currentTimeMillis()): String {
        if (isMastered) return "Mastered"
        val diffMs = nextReviewAtMs - nowMs
        if (diffMs <= 0L) return if (reviewStage == 0) "Due (3-Day Quiz)" else "Due (7-Day Quiz)"
        val daysLeft = ((diffMs + DAY_MS - 1L) / DAY_MS).coerceAtLeast(1L)
        val stageLabel = if (reviewStage == 0) "3d review" else "7d review"
        return "$stageLabel in ${daysLeft}d"
    }

    fun toQuickRecallFlashcard(): SavedFlashcard = SavedFlashcard(
        id = "mistake_$id",
        subject = "Mistake Fix \u2022 $subject",
        question = recallQuestion.ifBlank { questionSummary },
        answer = recallAnswer.ifBlank { conceptFix }
    )

    companion object {
        const val DAY_MS: Long = 24L * 60L * 60L * 1000L
        const val THREE_DAYS_MS: Long = 3L * DAY_MS
        const val SEVEN_DAYS_MS: Long = 7L * DAY_MS
    }
}

class CbseStudyPrepRepository(private val context: Context) {

    private object Keys {
        val SYLLABUS_PROGRESS_JSON = stringPreferencesKey("syllabus_progress_json")
        val MISTAKE_CARDS_JSON = stringPreferencesKey("mistake_cards_json")
    }

    val chaptersFlow: Flow<List<SyllabusChapter>> = context.cbsePrepDataStore.data.map { prefs ->
        val progressMap = decodeProgressMap(prefs[Keys.SYLLABUS_PROGRESS_JSON])
        DEFAULT_CBSE_CLASS_10_CHAPTERS.map { base ->
            val saved = progressMap[base.id]
            if (saved != null) {
                base.copy(
                    mastery = ChapterMastery.fromLevel(saved.first),
                    stampedSessions = saved.second
                )
            } else {
                base
            }
        }
    }

    val mistakeCardsFlow: Flow<List<MistakeCard>> = context.cbsePrepDataStore.data.map { prefs ->
        decodeMistakeCards(prefs[Keys.MISTAKE_CARDS_JSON])
            .sortedWith(
                compareBy<MistakeCard>(
                    { it.isMastered },
                    { it.nextReviewAtMs },
                    { -it.createdAtMs }
                )
            )
    }

    suspend fun setChapterMastery(chapterId: String, mastery: ChapterMastery) {
        context.cbsePrepDataStore.edit { prefs ->
            val map = decodeProgressMap(prefs[Keys.SYLLABUS_PROGRESS_JSON]).toMutableMap()
            val currentStamps = map[chapterId]?.second ?: 0
            map[chapterId] = mastery.level to currentStamps
            prefs[Keys.SYLLABUS_PROGRESS_JSON] = encodeProgressMap(map)
        }
    }

    /**
     * Automatically syncs a newly snapped Study Stamp's subject + chapterTag with the matching
     * Class 10 syllabus chapter, incrementing its stamp counter and auto-advancing mastery:
     *  - 1st stamp on Not Started -> Revised
     *  - 3rd+ stamp on Revised -> Board-Ready
     * Returns the matched chapter title if synced, or null if no specific chapter matched.
     */
    suspend fun recordStampForChapter(subject: String, chapterTag: String): String? {
        val cleanTag = chapterTag.trim()
        if (cleanTag.isBlank()) return null

        val normSubject = normalizeSubject(subject)
        val normTag = cleanTag.lowercase(Locale.US)
        val candidates = DEFAULT_CBSE_CLASS_10_CHAPTERS.filter {
            normSubject.isBlank() || it.subject.equals(normSubject, ignoreCase = true)
        }
        val matched = candidates.firstOrNull { ch ->
            val t = ch.title.lowercase(Locale.US)
            val num = ch.chapterNumber.lowercase(Locale.US)
            normTag.contains(t) ||
                t.contains(normTag) ||
                (num.isNotBlank() && normTag.contains(num)) ||
                t.split(" ", "\u2013", "-", "&", ",")
                    .filter { it.length >= 4 }
                    .any { word -> normTag.contains(word) }
        } ?: return null

        context.cbsePrepDataStore.edit { prefs ->
            val map = decodeProgressMap(prefs[Keys.SYLLABUS_PROGRESS_JSON]).toMutableMap()
            val existing = map[matched.id] ?: (ChapterMastery.NOT_STARTED.level to 0)
            val nextStamps = existing.second + 1
            val nextLevel = when {
                existing.first == ChapterMastery.NOT_STARTED.level -> ChapterMastery.REVISED.level
                existing.first == ChapterMastery.REVISED.level && nextStamps >= 3 -> ChapterMastery.BOARD_READY.level
                else -> existing.first
            }
            map[matched.id] = nextLevel to nextStamps
            prefs[Keys.SYLLABUS_PROGRESS_JSON] = encodeProgressMap(map)
        }
        return "${matched.subject} \u2022 ${matched.title}"
    }

    suspend fun addMistakeCard(card: MistakeCard) {
        context.cbsePrepDataStore.edit { prefs ->
            val existing = decodeMistakeCards(prefs[Keys.MISTAKE_CARDS_JSON]).toMutableList()
            existing.add(0, card)
            prefs[Keys.MISTAKE_CARDS_JSON] = encodeMistakeCards(existing.take(200))
        }
    }

    suspend fun advanceMistakeReview(cardId: String, recalledCorrectly: Boolean) {
        val now = System.currentTimeMillis()
        context.cbsePrepDataStore.edit { prefs ->
            val updated = decodeMistakeCards(prefs[Keys.MISTAKE_CARDS_JSON]).map { card ->
                if (card.id != cardId) {
                    card
                } else if (recalledCorrectly) {
                    when (card.reviewStage) {
                        0 -> card.copy(
                            reviewStage = 1,
                            nextReviewAtMs = now + MistakeCard.SEVEN_DAYS_MS
                        )
                        else -> card.copy(
                            reviewStage = 2,
                            nextReviewAtMs = Long.MAX_VALUE
                        )
                    }
                } else {
                    card.copy(
                        reviewStage = 0,
                        nextReviewAtMs = now + MistakeCard.DAY_MS
                    )
                }
            }
            prefs[Keys.MISTAKE_CARDS_JSON] = encodeMistakeCards(updated)
        }
    }

    suspend fun deleteMistakeCard(cardId: String) {
        context.cbsePrepDataStore.edit { prefs ->
            val remaining = decodeMistakeCards(prefs[Keys.MISTAKE_CARDS_JSON])
                .filterNot { it.id == cardId }
            prefs[Keys.MISTAKE_CARDS_JSON] = encodeMistakeCards(remaining)
        }
    }

    /**
     * Returns due Mistake Notebook cards (or active unmastered mistakes if due) as SavedFlashcard
     * items so Focus Shield Quick Recall automatically quizzes them during app intercepts!
     */
    suspend fun getDueMistakeFlashcardsSnapshot(nowMs: Long = System.currentTimeMillis()): List<SavedFlashcard> {
        val cards = runCatching { mistakeCardsFlow.first() }.getOrDefault(emptyList())
        val due = cards.filter { it.isDueForReview(nowMs) }
        return due.map { it.toQuickRecallFlashcard() }
    }

    private fun normalizeSubject(subject: String): String {
        val lower = subject.trim().lowercase(Locale.US)
        return when {
            lower.contains("math") -> "Maths"
            lower.contains("sci") || lower.contains("phys") || lower.contains("chem") || lower.contains("bio") -> "Science"
            lower.contains("sst") || lower.contains("social") || lower.contains("hist") || lower.contains("geo") || lower.contains("civ") || lower.contains("eco") -> "SST"
            lower.contains("eng") -> "English"
            lower.contains("hin") -> "Hindi"
            else -> ""
        }
    }

    private fun decodeProgressMap(raw: String?): Map<String, Pair<Int, Int>> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val result = mutableMapOf<String, Pair<Int, Int>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val obj = root.optJSONObject(id) ?: continue
                result[id] = obj.optInt("level", 0) to obj.optInt("stamps", 0)
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun encodeProgressMap(map: Map<String, Pair<Int, Int>>): String {
        val root = JSONObject()
        map.forEach { (id, pair) ->
            root.put(
                id,
                JSONObject().apply {
                    put("level", pair.first)
                    put("stamps", pair.second)
                }
            )
        }
        return root.toString()
    }

    private fun decodeMistakeCards(raw: String?): List<MistakeCard> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val q = obj.optString("questionSummary").trim()
                    val fix = obj.optString("conceptFix").trim()
                    if (id.isNotEmpty() && (q.isNotEmpty() || fix.isNotEmpty())) {
                        add(
                            MistakeCard(
                                id = id,
                                subject = obj.optString("subject", "Maths"),
                                topic = obj.optString("topic", "CBSE Class 10"),
                                questionSummary = q,
                                mistakeMade = obj.optString("mistakeMade", ""),
                                conceptFix = fix,
                                recallQuestion = obj.optString("recallQuestion", q),
                                recallAnswer = obj.optString("recallAnswer", fix),
                                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                                nextReviewAtMs = obj.optLong("nextReviewAtMs", System.currentTimeMillis() + MistakeCard.THREE_DAYS_MS),
                                reviewStage = obj.optInt("reviewStage", 0)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeMistakeCards(list: List<MistakeCard>): String {
        val arr = JSONArray()
        list.forEach { card ->
            arr.put(
                JSONObject().apply {
                    put("id", card.id)
                    put("subject", card.subject)
                    put("topic", card.topic)
                    put("questionSummary", card.questionSummary)
                    put("mistakeMade", card.mistakeMade)
                    put("conceptFix", card.conceptFix)
                    put("recallQuestion", card.recallQuestion)
                    put("recallAnswer", card.recallAnswer)
                    put("createdAtMs", card.createdAtMs)
                    put("nextReviewAtMs", card.nextReviewAtMs)
                    put("reviewStage", card.reviewStage)
                }
            )
        }
        return arr.toString()
    }
}
