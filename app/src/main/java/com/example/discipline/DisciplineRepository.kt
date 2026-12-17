package com.example.discipline

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.todayIsoDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.disciplinePrefsStore: DataStore<Preferences> by preferencesDataStore(
    name = "aspect_discipline_engine"
)

/**
 * Coordinates in-memory live state between background detection services and UI.
 */
object DisciplineRuntimeBus {
    private val _timeWasteState = MutableStateFlow(TimeWasteRuntimeState())
    val timeWasteState: StateFlow<TimeWasteRuntimeState> = _timeWasteState.asStateFlow()

    private val _pendingPrompt = MutableStateFlow<String?>(null)
    val pendingPrompt: StateFlow<String?> = _pendingPrompt.asStateFlow()

    @Volatile
    private var lastBlockEventRecordedMs: Long = 0L

    @Volatile
    private var lastBlockEventCategory: String = ""

    fun updateTimeWasteState(transform: (TimeWasteRuntimeState) -> TimeWasteRuntimeState) {
        _timeWasteState.value = transform(_timeWasteState.value)
    }

    fun requestPrompt(promptKey: String) {
        _pendingPrompt.value = promptKey
    }

    fun consumePrompt() {
        _pendingPrompt.value = null
    }

    /**
     * Deduplicates burst DNS/Accessibility hits for the same category within 3 seconds
     * so one webpage load does not spam attempt counters.
     */
    fun shouldRecordBlockEvent(category: String): Boolean {
        val now = System.currentTimeMillis()
        if (category == lastBlockEventCategory && (now - lastBlockEventRecordedMs) < 3_000L) {
            return false
        }
        lastBlockEventCategory = category
        lastBlockEventRecordedMs = now
        return true
    }

    @Volatile
    private var lastAccountabilityCallMs: Long = 0L

    fun shouldTriggerAccountabilityCall(cooldownMs: Long = 30_000L): Boolean {
        val now = System.currentTimeMillis()
        if ((now - lastAccountabilityCallMs) < cooldownMs) return false
        lastAccountabilityCallMs = now
        return true
    }

    const val PROMPT_CHECK_IN = "DISCIPLINE_CHECK_IN"
    const val PROMPT_DASHBOARD = "DISCIPLINE_DASHBOARD"
    const val PROMPT_URGE_RESET = "DISCIPLINE_URGE_RESET"
}

class DisciplineRepository(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val RANDOM_CHECKIN_ENABLED = booleanPreferencesKey("random_checkin_enabled")
        val WAKING_START = stringPreferencesKey("waking_start_hhmm")
        val WAKING_END = stringPreferencesKey("waking_end_hhmm")
        val TIME_WASTE_ENABLED = booleanPreferencesKey("time_waste_detector_enabled")
        val PRODUCTIVE_WHITELIST = stringSetPreferencesKey("productive_whitelist_pkgs")
        val WHITELIST_INIT = booleanPreferencesKey("productive_whitelist_init")
        val DNS_VPN_ENABLED = booleanPreferencesKey("dns_safesearch_vpn_enabled")
        val URGE_SLEEP_REMINDER = booleanPreferencesKey("urge_sleep_reminder_enabled")
        val NEXT_CHECKIN_MS = longPreferencesKey("next_checkin_at_ms")
        val LAST_CHECKIN_SENT_MS = longPreferencesKey("last_checkin_sent_ms")
        val ADAPTIVE_MULTIPLIER = floatPreferencesKey("adaptive_checkin_multiplier")

        val STATS_DATE_ISO = stringPreferencesKey("stats_date_iso")
        val TOTAL_XP = longPreferencesKey("total_xp")
        val FOCUS_SESSIONS_TODAY = intPreferencesKey("focus_sessions_today")
        val FOCUS_MINUTES_TODAY = intPreferencesKey("focus_minutes_today")
        val INTERVENTIONS_TODAY = intPreferencesKey("interventions_today")
        val INTERVENTIONS_WON_TODAY = intPreferencesKey("interventions_won_today")
        val ADULT_BLOCKED_TODAY = intPreferencesKey("adult_blocked_today")
        val ADULT_BLOCKED_TOTAL = intPreferencesKey("adult_blocked_total")
        val URGE_RESETS_TOTAL = intPreferencesKey("urge_resets_total")
        val URGE_RESETS_TODAY = intPreferencesKey("urge_resets_today")
        val LAST_URGE_RESET_MS = longPreferencesKey("last_urge_reset_ms")
        val PRODUCTIVE_MIN_TODAY = intPreferencesKey("productive_min_today")
        val RECREATIONAL_MIN_TODAY = intPreferencesKey("recreational_min_today")
        val BLOCK_EVENTS_JSON = stringPreferencesKey("private_block_events_json")
        val CHECKINS_JSON = stringPreferencesKey("discipline_checkins_json")
        val WEEKLY_HISTORY_JSON = stringPreferencesKey("weekly_discipline_history_json")
        val MISSIONS_CLAIMED = stringSetPreferencesKey("missions_claimed_today")
        val PROTECTION_STOPPED_ALERT = booleanPreferencesKey("protection_stopped_alert")
        val ACCOUNTABILITY_CALL_ENABLED = booleanPreferencesKey("accountability_call_enabled")
        val ACCOUNTABILITY_CONTACT_NAME = stringPreferencesKey("accountability_contact_name")
        val ACCOUNTABILITY_PHONE_NUMBER = stringPreferencesKey("accountability_phone_number")
        val ACCOUNTABILITY_AUTO_DIAL = booleanPreferencesKey("accountability_auto_launch_dialer")
        val ACCOUNTABILITY_LAST_TRIGGERED_MS = longPreferencesKey("accountability_last_triggered_ms")
    }

    val configFlow: Flow<DisciplineConfig> = appContext.disciplinePrefsStore.data.map { prefs ->
        val wlInit = prefs[Keys.WHITELIST_INIT] ?: false
        val whitelist = if (wlInit) {
            prefs[Keys.PRODUCTIVE_WHITELIST] ?: DEFAULT_PRODUCTIVE_APP_PACKAGES
        } else {
            DEFAULT_PRODUCTIVE_APP_PACKAGES
        }
        DisciplineConfig(
            randomCheckInEnabled = prefs[Keys.RANDOM_CHECKIN_ENABLED] ?: true,
            wakingStartHHmm = prefs[Keys.WAKING_START] ?: "07:00",
            wakingEndHHmm = prefs[Keys.WAKING_END] ?: "22:30",
            timeWasteDetectorEnabled = prefs[Keys.TIME_WASTE_ENABLED] ?: true,
            productiveWhitelistPackages = whitelist,
            dnsSafeSearchVpnEnabled = prefs[Keys.DNS_VPN_ENABLED] ?: false,
            urgeReminderSleepEnabled = prefs[Keys.URGE_SLEEP_REMINDER] ?: true,
            nextCheckInAtMs = prefs[Keys.NEXT_CHECKIN_MS] ?: 0L,
            lastCheckInSentMs = prefs[Keys.LAST_CHECKIN_SENT_MS] ?: 0L,
            adaptiveIntervalMultiplier = (prefs[Keys.ADAPTIVE_MULTIPLIER] ?: 1.0f).coerceIn(0.6f, 1.5f),
            accountabilityCallEnabled = prefs[Keys.ACCOUNTABILITY_CALL_ENABLED] ?: false,
            accountabilityContactName = prefs[Keys.ACCOUNTABILITY_CONTACT_NAME] ?: "",
            accountabilityPhoneNumber = prefs[Keys.ACCOUNTABILITY_PHONE_NUMBER] ?: "",
            accountabilityAutoLaunchDialer = prefs[Keys.ACCOUNTABILITY_AUTO_DIAL] ?: true,
            accountabilityLastTriggeredMs = prefs[Keys.ACCOUNTABILITY_LAST_TRIGGERED_MS] ?: 0L
        )
    }

    val progressFlow: Flow<DisciplineProgressState> = appContext.disciplinePrefsStore.data.map { prefs ->
        val today = todayIsoDate()
        val storedDate = prefs[Keys.STATS_DATE_ISO] ?: today
        val sameDay = storedDate == today

        val focusSessions = if (sameDay) prefs[Keys.FOCUS_SESSIONS_TODAY] ?: 0 else 0
        val focusMinutes = if (sameDay) prefs[Keys.FOCUS_MINUTES_TODAY] ?: 0 else 0
        val interventions = if (sameDay) prefs[Keys.INTERVENTIONS_TODAY] ?: 0 else 0
        val interventionsWon = if (sameDay) prefs[Keys.INTERVENTIONS_WON_TODAY] ?: 0 else 0
        val adultToday = if (sameDay) prefs[Keys.ADULT_BLOCKED_TODAY] ?: 0 else 0
        val urgeToday = if (sameDay) prefs[Keys.URGE_RESETS_TODAY] ?: 0 else 0
        val productiveMin = if (sameDay) prefs[Keys.PRODUCTIVE_MIN_TODAY] ?: 0 else 0
        val recreationalMin = if (sameDay) prefs[Keys.RECREATIONAL_MIN_TODAY] ?: 0 else 0

        val checkIns = prefs[Keys.CHECKINS_JSON]?.let { parseCheckIns(it) } ?: emptyList()
        val productiveChecksToday = checkIns.count {
            it.productive && java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                .format(java.util.Date(it.timestampMs)) == today
        }

        val score = computeDailyDisciplineScore(
            focusMinutesToday = focusMinutes,
            focusSessionsToday = focusSessions,
            interventionsWonToday = interventionsWon,
            urgeResetsCompletedToday = urgeToday,
            productiveCheckInsToday = productiveChecksToday,
            recreationalMinutesToday = recreationalMin
        )

        DisciplineProgressState(
            statsDateIso = today,
            totalXp = prefs[Keys.TOTAL_XP] ?: 120L,
            dailyScore = score,
            focusSessionsToday = focusSessions,
            focusMinutesToday = focusMinutes,
            interventionsToday = interventions,
            interventionsWonToday = interventionsWon,
            blockedAdultAttemptsToday = adultToday,
            blockedAdultAttemptsTotal = prefs[Keys.ADULT_BLOCKED_TOTAL] ?: 0,
            urgeResetsCompleted = prefs[Keys.URGE_RESETS_TOTAL] ?: 0,
            lastUrgeResetMs = prefs[Keys.LAST_URGE_RESET_MS] ?: 0L,
            productiveMinutesToday = productiveMin,
            recreationalMinutesToday = recreationalMin,
            recentPrivateBlockEvents = prefs[Keys.BLOCK_EVENTS_JSON]?.let { parseBlockEvents(it) } ?: emptyList(),
            recentCheckIns = checkIns,
            weeklyHistory = prefs[Keys.WEEKLY_HISTORY_JSON]?.let { parseWeeklyHistory(it) } ?: emptyList(),
            missionsClaimedToday = if (sameDay) prefs[Keys.MISSIONS_CLAIMED] ?: emptySet() else emptySet(),
            protectionServiceStoppedAlert = prefs[Keys.PROTECTION_STOPPED_ALERT] ?: false
        )
    }

    suspend fun getConfigSnapshot(): DisciplineConfig = configFlow.first()
    suspend fun getProgressSnapshot(): DisciplineProgressState = progressFlow.first()

    suspend fun setRandomCheckInEnabled(enabled: Boolean) {
        appContext.disciplinePrefsStore.edit { it[Keys.RANDOM_CHECKIN_ENABLED] = enabled }
    }

    suspend fun setWakingWindow(startHHmm: String, endHHmm: String) {
        appContext.disciplinePrefsStore.edit {
            it[Keys.WAKING_START] = startHHmm
            it[Keys.WAKING_END] = endHHmm
        }
    }

    suspend fun setTimeWasteDetectorEnabled(enabled: Boolean) {
        appContext.disciplinePrefsStore.edit { it[Keys.TIME_WASTE_ENABLED] = enabled }
    }

    suspend fun setDnsSafeSearchVpnEnabled(enabled: Boolean) {
        appContext.disciplinePrefsStore.edit {
            it[Keys.DNS_VPN_ENABLED] = enabled
            if (enabled) it[Keys.PROTECTION_STOPPED_ALERT] = false
        }
    }

    suspend fun setProtectionServiceStoppedAlert(stopped: Boolean) {
        appContext.disciplinePrefsStore.edit { it[Keys.PROTECTION_STOPPED_ALERT] = stopped }
    }

    suspend fun setUrgeSleepReminderEnabled(enabled: Boolean) {
        appContext.disciplinePrefsStore.edit { it[Keys.URGE_SLEEP_REMINDER] = enabled }
    }

    suspend fun setAccountabilityCallConfig(
        enabled: Boolean,
        contactName: String,
        phoneNumber: String,
        autoLaunchDialer: Boolean
    ) {
        appContext.disciplinePrefsStore.edit { prefs ->
            prefs[Keys.ACCOUNTABILITY_CALL_ENABLED] = enabled
            prefs[Keys.ACCOUNTABILITY_CONTACT_NAME] = contactName.trim().take(40)
            prefs[Keys.ACCOUNTABILITY_PHONE_NUMBER] = phoneNumber.trim().take(24)
            prefs[Keys.ACCOUNTABILITY_AUTO_DIAL] = autoLaunchDialer
        }
    }

    suspend fun recordAccountabilityCallTriggered() {
        appContext.disciplinePrefsStore.edit { prefs ->
            prefs[Keys.ACCOUNTABILITY_LAST_TRIGGERED_MS] = System.currentTimeMillis()
        }
    }

    suspend fun toggleProductiveWhitelist(packageName: String) {
        appContext.disciplinePrefsStore.edit { prefs ->
            val initialized = prefs[Keys.WHITELIST_INIT] ?: false
            val current = if (initialized) {
                prefs[Keys.PRODUCTIVE_WHITELIST] ?: DEFAULT_PRODUCTIVE_APP_PACKAGES
            } else {
                DEFAULT_PRODUCTIVE_APP_PACKAGES
            }
            val next = current.toMutableSet()
            if (!next.add(packageName)) {
                next.remove(packageName)
            }
            prefs[Keys.WHITELIST_INIT] = true
            prefs[Keys.PRODUCTIVE_WHITELIST] = next
        }
    }

    suspend fun saveNextCheckInSchedule(nextAtMs: Long, sentNowMs: Long? = null) {
        appContext.disciplinePrefsStore.edit {
            it[Keys.NEXT_CHECKIN_MS] = nextAtMs
            if (sentNowMs != null) it[Keys.LAST_CHECKIN_SENT_MS] = sentNowMs
        }
    }

    suspend fun updateScreenTimeBuckets(productiveMin: Int, recreationalMin: Int) {
        appContext.disciplinePrefsStore.edit { prefs ->
            ensureDailyRollover(prefs)
            prefs[Keys.PRODUCTIVE_MIN_TODAY] = productiveMin.coerceAtLeast(0)
            prefs[Keys.RECREATIONAL_MIN_TODAY] = recreationalMin.coerceAtLeast(0)
        }
    }

    suspend fun recordFocusSessionCompleted(minutes: Int) {
        val xpEarned = (minutes / 2).coerceIn(10, 60)
        appContext.disciplinePrefsStore.edit { prefs ->
            ensureDailyRollover(prefs)
            prefs[Keys.FOCUS_SESSIONS_TODAY] = (prefs[Keys.FOCUS_SESSIONS_TODAY] ?: 0) + 1
            prefs[Keys.FOCUS_MINUTES_TODAY] = (prefs[Keys.FOCUS_MINUTES_TODAY] ?: 0) + minutes.coerceAtLeast(1)
            prefs[Keys.TOTAL_XP] = (prefs[Keys.TOTAL_XP] ?: 120L) + xpEarned
        }
    }

    suspend fun recordHabitCompletedXp(xp: Int = 10) {
        appContext.disciplinePrefsStore.edit { prefs ->
            ensureDailyRollover(prefs)
            prefs[Keys.TOTAL_XP] = (prefs[Keys.TOTAL_XP] ?: 120L) + xp.coerceAtLeast(1)
        }
    }

    suspend fun recordUrgeResetCompleted() {
        appContext.disciplinePrefsStore.edit { prefs ->
            ensureDailyRollover(prefs)
            prefs[Keys.URGE_RESETS_TOTAL] = (prefs[Keys.URGE_RESETS_TOTAL] ?: 0) + 1
            prefs[Keys.URGE_RESETS_TODAY] = (prefs[Keys.URGE_RESETS_TODAY] ?: 0) + 1
            prefs[Keys.LAST_URGE_RESET_MS] = System.currentTimeMillis()
            prefs[Keys.TOTAL_XP] = (prefs[Keys.TOTAL_XP] ?: 120L) + 25L
        }
    }

    /**
     * Records a blocked attempt strictly WITHOUT storing URLs, site names, or search keywords.
     */
    suspend fun recordPrivateBlockEvent(category: String, source: String, isAdultCategory: Boolean) {
        if (!DisciplineRuntimeBus.shouldRecordBlockEvent(category)) return
        appContext.disciplinePrefsStore.edit { prefs ->
            ensureDailyRollover(prefs)
            if (isAdultCategory) {
                prefs[Keys.ADULT_BLOCKED_TODAY] = (prefs[Keys.ADULT_BLOCKED_TODAY] ?: 0) + 1
                prefs[Keys.ADULT_BLOCKED_TOTAL] = (prefs[Keys.ADULT_BLOCKED_TOTAL] ?: 0) + 1
            }
            val current = prefs[Keys.BLOCK_EVENTS_JSON]?.let { parseBlockEvents(it) } ?: emptyList()
            val entry = PrivateBlockEvent(
                id = UUID.randomUUID().toString().take(8),
                timestampMs = System.currentTimeMillis(),
                category = category,
                source = source
            )
            prefs[Keys.BLOCK_EVENTS_JSON] = encodeBlockEvents((listOf(entry) + current).take(40))
            prefs[Keys.TOTAL_XP] = (prefs[Keys.TOTAL_XP] ?: 120L) + 5L
        }
    }

    suspend fun recordDisciplineCheckResponse(
        response: CheckInResponse,
        foregroundLabel: String,
        switchesLast5Min: Int
    ) {
        appContext.disciplinePrefsStore.edit { prefs ->
            ensureDailyRollover(prefs)
            val current = prefs[Keys.CHECKINS_JSON]?.let { parseCheckIns(it) } ?: emptyList()
            val entry = DisciplineCheckRecord(
                id = UUID.randomUUID().toString().take(8),
                timestampMs = System.currentTimeMillis(),
                responseId = response.id,
                responseLabel = response.label,
                productive = response.productive,
                foregroundLabel = foregroundLabel.take(40),
                switchesLast5Min = switchesLast5Min
            )
            prefs[Keys.CHECKINS_JSON] = encodeCheckIns((listOf(entry) + current).take(30))
            prefs[Keys.TOTAL_XP] = (prefs[Keys.TOTAL_XP] ?: 120L) + response.xpBonus.toLong()
            val oldMult = prefs[Keys.ADAPTIVE_MULTIPLIER] ?: 1.0f
            val nextMult = if (response.productive) {
                (oldMult + 0.12f).coerceAtMost(1.45f)
            } else {
                (oldMult - 0.15f).coerceAtLeast(0.65f)
            }
            prefs[Keys.ADAPTIVE_MULTIPLIER] = nextMult
        }
    }

    suspend fun recordTimeWasteIntervention(won: Boolean) {
        appContext.disciplinePrefsStore.edit { prefs ->
            ensureDailyRollover(prefs)
            prefs[Keys.INTERVENTIONS_TODAY] = (prefs[Keys.INTERVENTIONS_TODAY] ?: 0) + 1
            if (won) {
                prefs[Keys.INTERVENTIONS_WON_TODAY] = (prefs[Keys.INTERVENTIONS_WON_TODAY] ?: 0) + 1
                prefs[Keys.TOTAL_XP] = (prefs[Keys.TOTAL_XP] ?: 120L) + 20L
            }
        }
    }

    suspend fun claimMissionReward(mission: DailyMission) {
        if (!mission.completed) return
        appContext.disciplinePrefsStore.edit { prefs ->
            ensureDailyRollover(prefs)
            val claimed = prefs[Keys.MISSIONS_CLAIMED] ?: emptySet()
            if (mission.id !in claimed) {
                prefs[Keys.MISSIONS_CLAIMED] = claimed + mission.id
                prefs[Keys.TOTAL_XP] = (prefs[Keys.TOTAL_XP] ?: 120L) + mission.xpReward.toLong()
            }
        }
    }

    suspend fun clearPrivateLogs() {
        appContext.disciplinePrefsStore.edit { prefs ->
            prefs.remove(Keys.BLOCK_EVENTS_JSON)
            prefs.remove(Keys.CHECKINS_JSON)
            prefs[Keys.ADULT_BLOCKED_TODAY] = 0
        }
    }

    private fun ensureDailyRollover(prefs: androidx.datastore.preferences.core.MutablePreferences) {
        val today = todayIsoDate()
        val storedDate = prefs[Keys.STATS_DATE_ISO] ?: today
        if (storedDate == today) return

        val prevFocusSessions = prefs[Keys.FOCUS_SESSIONS_TODAY] ?: 0
        val prevFocusMin = prefs[Keys.FOCUS_MINUTES_TODAY] ?: 0
        val prevWon = prefs[Keys.INTERVENTIONS_WON_TODAY] ?: 0
        val prevAdult = prefs[Keys.ADULT_BLOCKED_TODAY] ?: 0
        val prevUrgeToday = prefs[Keys.URGE_RESETS_TODAY] ?: 0
        val prevProd = prefs[Keys.PRODUCTIVE_MIN_TODAY] ?: 0
        val prevRec = prefs[Keys.RECREATIONAL_MIN_TODAY] ?: 0

        val prevScore = computeDailyDisciplineScore(
            focusMinutesToday = prevFocusMin,
            focusSessionsToday = prevFocusSessions,
            interventionsWonToday = prevWon,
            urgeResetsCompletedToday = prevUrgeToday,
            productiveCheckInsToday = 0,
            recreationalMinutesToday = prevRec
        )

        val history = (prefs[Keys.WEEKLY_HISTORY_JSON]?.let { parseWeeklyHistory(it) } ?: emptyList())
            .filterNot { it.dateIso == storedDate }
            .toMutableList()
        history.add(
            DailyDisciplineDay(
                dateIso = storedDate,
                score = prevScore,
                focusMinutes = prevFocusMin,
                productiveMinutes = prevProd,
                recreationalMinutes = prevRec,
                interventionsWon = prevWon,
                adultBlockedCount = prevAdult
            )
        )
        prefs[Keys.WEEKLY_HISTORY_JSON] = encodeWeeklyHistory(history.takeLast(7))
        prefs[Keys.STATS_DATE_ISO] = today
        prefs[Keys.FOCUS_SESSIONS_TODAY] = 0
        prefs[Keys.FOCUS_MINUTES_TODAY] = 0
        prefs[Keys.INTERVENTIONS_TODAY] = 0
        prefs[Keys.INTERVENTIONS_WON_TODAY] = 0
        prefs[Keys.ADULT_BLOCKED_TODAY] = 0
        prefs[Keys.URGE_RESETS_TODAY] = 0
        prefs[Keys.PRODUCTIVE_MIN_TODAY] = 0
        prefs[Keys.RECREATIONAL_MIN_TODAY] = 0
        prefs[Keys.MISSIONS_CLAIMED] = emptySet()
    }

    private fun parseBlockEvents(json: String): List<PrivateBlockEvent> = runCatching {
        val arr = JSONArray(json)
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            PrivateBlockEvent(
                id = o.optString("id", "b_$i"),
                timestampMs = o.optLong("ts", 0L),
                category = o.optString("cat", "Content Guard"),
                source = o.optString("src", "guard")
            )
        }
    }.getOrDefault(emptyList())

    private fun encodeBlockEvents(list: List<PrivateBlockEvent>): String {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("ts", e.timestampMs)
                put("cat", e.category)
                put("src", e.source)
            })
        }
        return arr.toString()
    }

    private fun parseCheckIns(json: String): List<DisciplineCheckRecord> = runCatching {
        val arr = JSONArray(json)
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            DisciplineCheckRecord(
                id = o.optString("id", "c_$i"),
                timestampMs = o.optLong("ts", 0L),
                responseId = o.optString("rid", "studying"),
                responseLabel = o.optString("lbl", "Studying"),
                productive = o.optBoolean("prod", true),
                foregroundLabel = o.optString("fg", ""),
                switchesLast5Min = o.optInt("sw", 0)
            )
        }
    }.getOrDefault(emptyList())

    private fun encodeCheckIns(list: List<DisciplineCheckRecord>): String {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(JSONObject().apply {
                put("id", c.id)
                put("ts", c.timestampMs)
                put("rid", c.responseId)
                put("lbl", c.responseLabel)
                put("prod", c.productive)
                put("fg", c.foregroundLabel)
                put("sw", c.switchesLast5Min)
            })
        }
        return arr.toString()
    }

    private fun parseWeeklyHistory(json: String): List<DailyDisciplineDay> = runCatching {
        val arr = JSONArray(json)
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            DailyDisciplineDay(
                dateIso = o.optString("date", ""),
                score = o.optInt("score", 70),
                focusMinutes = o.optInt("focusMin", 0),
                productiveMinutes = o.optInt("prodMin", 0),
                recreationalMinutes = o.optInt("recMin", 0),
                interventionsWon = o.optInt("won", 0),
                adultBlockedCount = o.optInt("adult", 0)
            )
        }.filter { it.dateIso.isNotBlank() }
    }.getOrDefault(emptyList())

    private fun encodeWeeklyHistory(list: List<DailyDisciplineDay>): String {
        val arr = JSONArray()
        list.forEach { d ->
            arr.put(JSONObject().apply {
                put("date", d.dateIso)
                put("score", d.score)
                put("focusMin", d.focusMinutes)
                put("prodMin", d.productiveMinutes)
                put("recMin", d.recreationalMinutes)
                put("won", d.interventionsWon)
                put("adult", d.adultBlockedCount)
            })
        }
        return arr.toString()
    }
}
