package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

private val Context.uniqueUpgradesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aspect_unique_upgrades_prefs"
)

enum class MorningEnergyLevel(
    val id: String,
    val label: String,
    val emoji: String,
    val recommendedSubjects: List<String>,
    val studyFocusTip: String
) {
    HIGH(
        id = "high",
        label = "High",
        emoji = "\u26A1",
        recommendedSubjects = listOf("Maths Numericals", "Physics Optics & Electricity", "Timed Mock Qs"),
        studyFocusTip = "Peak brainpower! Attack tough derivations, Trigonometry & Electricity numericals now."
    ),
    STEADY(
        id = "steady",
        label = "Steady",
        emoji = "\uD83C\uDF24\uFE0F",
        recommendedSubjects = listOf("Chemistry Equations", "SST Case Studies", "NCERT Back Qs"),
        studyFocusTip = "Balanced focus — great for writing 3-mark structured answers & balancing reactions."
    ),
    LOW(
        id = "low",
        label = "Low",
        emoji = "\uD83D\uDD0B",
        recommendedSubjects = listOf("Bio Diagrams & Maps", "English / Hindi", "Quick Recall MCQs"),
        studyFocusTip = "Keep momentum effortless: label NCERT diagrams, revise flashcards, or polish language."
    );

    companion object {
        fun fromId(id: String?): MorningEnergyLevel? =
            entries.firstOrNull { it.id == id }
    }
}

data class CravingInterceptEvent(
    val timestampMs: Long,
    val hourOfDay: Int,
    val packageName: String,
    val appLabel: String
)

data class DangerZoneSummary(
    val hourOfDay: Int,
    val totalCount: Int,
    val topAppName: String,
    val topPackageName: String
) {
    fun formattedHourWindow(): String {
        val start = formatHourLabel(hourOfDay)
        val end = formatHourLabel((hourOfDay + 1) % 24)
        return "$start \u2013 $end"
    }

    fun startHHmm(): String = String.format(Locale.US, "%02d:00", hourOfDay.coerceIn(0, 23))

    fun endHHmm(): String = String.format(Locale.US, "%02d:59", hourOfDay.coerceIn(0, 23))

    private fun formatHourLabel(hour24: Int): String {
        val h = ((hour24 % 24) + 24) % 24
        val amPm = if (h < 12) "AM" else "PM"
        val h12 = when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }
        return "$h12 $amPm"
    }
}

data class PhoenixQuestState(
    val active: Boolean = false,
    val lostStreakCount: Long = 0L,
    val targetRestoreValue: Long = 0L,
    val questDateIso: String = "",
    val completed: Boolean = false
) {
    fun isAvailableToday(todayIso: String = todayIsoDate()): Boolean =
        active && !completed && targetRestoreValue > 0L &&
            (questDateIso.isBlank() || questDateIso >= todayIso)
}

data class UniqueUpgradesSnapshot(
    val lowDopamineDimmerEnabled: Boolean = true,
    val phoneDownDeskModeEnabled: Boolean = true,
    val energyDateIso: String = "",
    val energyLevelId: String = "",
    val cravingEvents: List<CravingInterceptEvent> = emptyList(),
    val goldenStampIds: Set<String> = emptySet(),
    val phoenixQuest: PhoenixQuestState = PhoenixQuestState()
) {
    fun todayEnergyLevel(todayIso: String = todayIsoDate()): MorningEnergyLevel? =
        if (energyDateIso == todayIso) MorningEnergyLevel.fromId(energyLevelId) else null

    fun hourlyInterceptCounts(): List<Int> {
        val buckets = IntArray(24)
        cravingEvents.forEach { ev ->
            if (ev.hourOfDay in 0..23) {
                buckets[ev.hourOfDay]++
            }
        }
        return buckets.toList()
    }

    fun topDangerZones(limit: Int = 2): List<DangerZoneSummary> {
        if (cravingEvents.isEmpty()) return emptyList()
        return cravingEvents
            .groupBy { it.hourOfDay }
            .map { (hour, events) ->
                val topAppGroup = events.groupBy { it.packageName }
                    .maxByOrNull { it.value.size }
                val sample = topAppGroup?.value?.firstOrNull()
                DangerZoneSummary(
                    hourOfDay = hour,
                    totalCount = events.size,
                    topAppName = sample?.appLabel?.ifBlank { "Guarded App" } ?: "Guarded App",
                    topPackageName = sample?.packageName.orEmpty()
                )
            }
            .sortedByDescending { it.totalCount }
            .take(limit)
    }
}

/**
 * True during 6:00–7:00 PM No-Screen Hour or late-night wind-down (10:30 PM – 5:00 AM).
 */
fun isLowDopamineWindowNow(nowMs: Long = System.currentTimeMillis()): Boolean {
    val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
    val mins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    val inNoScreenHour = mins in (18 * 60) until (19 * 60)
    val inLateWindDown = mins >= (22 * 60 + 30) || mins < (5 * 60)
    return inNoScreenHour || inLateWindDown
}

/**
 * True during the 2-Minute Pre-Sleep Memory Lock launch window (10:30 PM – 11:30 PM).
 */
fun isPreSleepMemoryLockWindow(nowMs: Long = System.currentTimeMillis()): Boolean {
    val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
    val mins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    return mins in (22 * 60 + 30)..(23 * 60 + 30)
}

class UniqueUpgradesRepository(context: Context) {
    private val dataStore = context.applicationContext.uniqueUpgradesDataStore

    private object Keys {
        val LOW_DOPAMINE_DIMMER = booleanPreferencesKey("low_dopamine_dimmer_enabled")
        val PHONE_DOWN_DESK_MODE = booleanPreferencesKey("phone_down_desk_mode_enabled")
        val ENERGY_DATE_ISO = stringPreferencesKey("morning_energy_date_iso")
        val ENERGY_LEVEL_ID = stringPreferencesKey("morning_energy_level_id")
        val CRAVING_EVENTS_JSON = stringPreferencesKey("craving_intercept_events_json")
        val GOLDEN_STAMP_IDS_JSON = stringPreferencesKey("golden_stamp_ids_json")
        val PHOENIX_QUEST_JSON = stringPreferencesKey("phoenix_quest_json")
    }

    val snapshotFlow: Flow<UniqueUpgradesSnapshot> = dataStore.data.map { prefs ->
        UniqueUpgradesSnapshot(
            lowDopamineDimmerEnabled = prefs[Keys.LOW_DOPAMINE_DIMMER] ?: true,
            phoneDownDeskModeEnabled = prefs[Keys.PHONE_DOWN_DESK_MODE] ?: true,
            energyDateIso = prefs[Keys.ENERGY_DATE_ISO].orEmpty(),
            energyLevelId = prefs[Keys.ENERGY_LEVEL_ID].orEmpty(),
            cravingEvents = decodeCravingEvents(prefs[Keys.CRAVING_EVENTS_JSON]),
            goldenStampIds = decodeStringSet(prefs[Keys.GOLDEN_STAMP_IDS_JSON]),
            phoenixQuest = decodePhoenixQuest(prefs[Keys.PHOENIX_QUEST_JSON])
        )
    }

    suspend fun recordCravingIntercept(packageName: String, appLabel: String) {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val cleanLabel = appLabel.trim().ifBlank { packageName.substringAfterLast('.') }
        dataStore.edit { prefs ->
            val current = decodeCravingEvents(prefs[Keys.CRAVING_EVENTS_JSON]).toMutableList()
            current.add(
                CravingInterceptEvent(
                    timestampMs = now,
                    hourOfDay = hour,
                    packageName = packageName,
                    appLabel = cleanLabel
                )
            )
            // Retain last 240 intercepts (sliding history)
            val trimmed = if (current.size > 240) current.takeLast(240) else current
            prefs[Keys.CRAVING_EVENTS_JSON] = encodeCravingEvents(trimmed)
        }
    }

    suspend fun setLowDopamineDimmerEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.LOW_DOPAMINE_DIMMER] = enabled }
    }

    suspend fun setPhoneDownDeskModeEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.PHONE_DOWN_DESK_MODE] = enabled }
    }

    suspend fun setTodayEnergyLevel(level: MorningEnergyLevel, todayIso: String = todayIsoDate()) {
        dataStore.edit { prefs ->
            prefs[Keys.ENERGY_DATE_ISO] = todayIso
            prefs[Keys.ENERGY_LEVEL_ID] = level.id
        }
    }

    suspend fun markGoldenStamp(stampId: String) {
        if (stampId.isBlank()) return
        dataStore.edit { prefs ->
            val current = decodeStringSet(prefs[Keys.GOLDEN_STAMP_IDS_JSON]).toMutableSet()
            current.add(stampId)
            prefs[Keys.GOLDEN_STAMP_IDS_JSON] = encodeStringSet(current)
        }
    }

    suspend fun armPhoenixComebackQuest(lostStreakCount: Long, questDateIso: String = todayIsoDate()) {
        if (lostStreakCount < 2L) return
        val restoreVal = (lostStreakCount / 2L).coerceAtLeast(1L)
        dataStore.edit { prefs ->
            val state = PhoenixQuestState(
                active = true,
                lostStreakCount = lostStreakCount,
                targetRestoreValue = restoreVal,
                questDateIso = questDateIso,
                completed = false
            )
            prefs[Keys.PHOENIX_QUEST_JSON] = encodePhoenixQuest(state)
        }
    }

    suspend fun completePhoenixQuest() {
        dataStore.edit { prefs ->
            val existing = decodePhoenixQuest(prefs[Keys.PHOENIX_QUEST_JSON])
            prefs[Keys.PHOENIX_QUEST_JSON] = encodePhoenixQuest(
                existing.copy(active = false, completed = true)
            )
        }
    }

    suspend fun dismissPhoenixQuest() {
        dataStore.edit { prefs ->
            prefs[Keys.PHOENIX_QUEST_JSON] = encodePhoenixQuest(PhoenixQuestState())
        }
    }

    private fun decodeCravingEvents(raw: String?): List<CravingInterceptEvent> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val hour = obj.optInt("h", -1)
                    if (hour in 0..23) {
                        add(
                            CravingInterceptEvent(
                                timestampMs = obj.optLong("t", 0L),
                                hourOfDay = hour,
                                packageName = obj.optString("p", ""),
                                appLabel = obj.optString("l", "App")
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeCravingEvents(events: List<CravingInterceptEvent>): String {
        val arr = JSONArray()
        events.forEach { ev ->
            arr.put(
                JSONObject().apply {
                    put("t", ev.timestampMs)
                    put("h", ev.hourOfDay)
                    put("p", ev.packageName)
                    put("l", ev.appLabel)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeStringSet(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i).trim()
                    if (s.isNotEmpty()) add(s)
                }
            }
        }.getOrDefault(emptySet())
    }

    private fun encodeStringSet(set: Set<String>): String {
        val arr = JSONArray()
        set.forEach { arr.put(it) }
        return arr.toString()
    }

    private fun decodePhoenixQuest(raw: String?): PhoenixQuestState {
        if (raw.isNullOrBlank()) return PhoenixQuestState()
        return runCatching {
            val obj = JSONObject(raw)
            PhoenixQuestState(
                active = obj.optBoolean("active", false),
                lostStreakCount = obj.optLong("lost", 0L),
                targetRestoreValue = obj.optLong("restore", 0L),
                questDateIso = obj.optString("date", ""),
                completed = obj.optBoolean("done", false)
            )
        }.getOrDefault(PhoenixQuestState())
    }

    private fun encodePhoenixQuest(state: PhoenixQuestState): String =
        JSONObject().apply {
            put("active", state.active)
            put("lost", state.lostStreakCount)
            put("restore", state.targetRestoreValue)
            put("date", state.questDateIso)
            put("done", state.completed)
        }.toString()
}
