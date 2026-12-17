package com.example.alarm

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.todayIsoDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.riseAlarmDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aspect_rise_alarms"
)

class DeviceAlarmStore(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val ALARMS_JSON = stringPreferencesKey("rise_alarms_json")
        val ALARMS_INIT = booleanPreferencesKey("rise_alarms_init")
        val BEDTIME_H = intPreferencesKey("sleep_bed_h")
        val BEDTIME_M = intPreferencesKey("sleep_bed_m")
        val WAKE_H = intPreferencesKey("sleep_wake_h")
        val WAKE_M = intPreferencesKey("sleep_wake_m")
        val BEDTIME_REMINDER = booleanPreferencesKey("sleep_bedtime_reminder")
        val SOUNDSCAPE_ID = stringPreferencesKey("sleep_soundscape_id")
        val SLEEP_TIMER_MIN = intPreferencesKey("sleep_timer_minutes")
        val WAKE_STREAK_DAYS = intPreferencesKey("wake_streak_days")
        val LAST_WAKE_DATE = stringPreferencesKey("last_wake_date_iso")
        val MISSIONS_CLEARED = intPreferencesKey("missions_cleared_total")
        val TOTAL_WAKE_XP = longPreferencesKey("total_wake_xp")
        val WAKE_EVENTS_JSON = stringPreferencesKey("wake_events_json")
    }

    val alarmsFlow: Flow<List<RiseAlarm>> = appContext.riseAlarmDataStore.data.map { prefs ->
        val initialized = prefs[Keys.ALARMS_INIT] ?: false
        if (!initialized) {
            defaultStarterAlarms()
        } else {
            prefs[Keys.ALARMS_JSON]?.let { parseAlarms(it) } ?: emptyList()
        }
    }

    val sleepGoalFlow: Flow<SleepGoalConfig> = appContext.riseAlarmDataStore.data.map { prefs ->
        SleepGoalConfig(
            bedtimeHour24 = prefs[Keys.BEDTIME_H] ?: 22,
            bedtimeMinute = prefs[Keys.BEDTIME_M] ?: 45,
            wakeHour24 = prefs[Keys.WAKE_H] ?: 5,
            wakeMinute = prefs[Keys.WAKE_M] ?: 45,
            bedtimeReminderEnabled = prefs[Keys.BEDTIME_REMINDER] ?: false,
            selectedSoundscapeId = prefs[Keys.SOUNDSCAPE_ID] ?: "warm_rain",
            sleepTimerMinutes = prefs[Keys.SLEEP_TIMER_MIN] ?: 30
        )
    }

    val wakeStatsFlow: Flow<AlarmWakeStats> = appContext.riseAlarmDataStore.data.map { prefs ->
        AlarmWakeStats(
            wakeStreakDays = prefs[Keys.WAKE_STREAK_DAYS] ?: 0,
            lastWakeDateIso = prefs[Keys.LAST_WAKE_DATE] ?: "",
            missionsClearedTotal = prefs[Keys.MISSIONS_CLEARED] ?: 0,
            totalWakeXpEarned = prefs[Keys.TOTAL_WAKE_XP] ?: 0L,
            recentWakeEvents = prefs[Keys.WAKE_EVENTS_JSON]?.let { parseWakeEvents(it) } ?: emptyList()
        )
    }

    suspend fun getAlarmsSnapshot(): List<RiseAlarm> = alarmsFlow.first()
    suspend fun getSleepGoalSnapshot(): SleepGoalConfig = sleepGoalFlow.first()

    suspend fun upsertAlarm(alarm: RiseAlarm): List<RiseAlarm> {
        var result: List<RiseAlarm> = emptyList()
        appContext.riseAlarmDataStore.edit { prefs ->
            val current = currentList(prefs).toMutableList()
            val idx = current.indexOfFirst { it.id == alarm.id }
            if (idx >= 0) {
                current[idx] = alarm
            } else {
                current.add(alarm)
            }
            val sorted = current.sortedWith(compareBy<RiseAlarm> { it.hour24 }.thenBy { it.minute })
            prefs[Keys.ALARMS_INIT] = true
            prefs[Keys.ALARMS_JSON] = encodeAlarms(sorted)
            result = sorted
        }
        return result
    }

    suspend fun toggleAlarm(alarmId: String, enabled: Boolean): List<RiseAlarm> {
        var result: List<RiseAlarm> = emptyList()
        appContext.riseAlarmDataStore.edit { prefs ->
            val updated = currentList(prefs).map {
                if (it.id == alarmId) it.copy(enabled = enabled) else it
            }
            prefs[Keys.ALARMS_INIT] = true
            prefs[Keys.ALARMS_JSON] = encodeAlarms(updated)
            result = updated
        }
        return result
    }

    suspend fun deleteAlarm(alarmId: String): List<RiseAlarm> {
        var result: List<RiseAlarm> = emptyList()
        appContext.riseAlarmDataStore.edit { prefs ->
            val updated = currentList(prefs).filterNot { it.id == alarmId }
            prefs[Keys.ALARMS_INIT] = true
            prefs[Keys.ALARMS_JSON] = encodeAlarms(updated)
            result = updated
        }
        return result
    }

    suspend fun updateSleepGoal(config: SleepGoalConfig) {
        appContext.riseAlarmDataStore.edit { prefs ->
            prefs[Keys.BEDTIME_H] = config.bedtimeHour24.coerceIn(0, 23)
            prefs[Keys.BEDTIME_M] = config.bedtimeMinute.coerceIn(0, 59)
            prefs[Keys.WAKE_H] = config.wakeHour24.coerceIn(0, 23)
            prefs[Keys.WAKE_M] = config.wakeMinute.coerceIn(0, 59)
            prefs[Keys.BEDTIME_REMINDER] = config.bedtimeReminderEnabled
            prefs[Keys.SOUNDSCAPE_ID] = config.selectedSoundscapeId
            prefs[Keys.SLEEP_TIMER_MIN] = config.sleepTimerMinutes.coerceIn(5, 120)
        }
    }

    suspend fun recordWakeMissionCleared(
        alarmLabel: String,
        missionType: WakeMissionType,
        snoozedCount: Int
    ) {
        val today = todayIsoDate()
        val xpEarned = (missionType.xpReward - snoozedCount * 5).coerceAtLeast(5)
        appContext.riseAlarmDataStore.edit { prefs ->
            val lastDate = prefs[Keys.LAST_WAKE_DATE] ?: ""
            val oldStreak = prefs[Keys.WAKE_STREAK_DAYS] ?: 0
            val nextStreak = if (lastDate == today) {
                oldStreak.coerceAtLeast(1)
            } else {
                oldStreak + 1
            }
            prefs[Keys.LAST_WAKE_DATE] = today
            prefs[Keys.WAKE_STREAK_DAYS] = nextStreak
            prefs[Keys.MISSIONS_CLEARED] = (prefs[Keys.MISSIONS_CLEARED] ?: 0) + 1
            prefs[Keys.TOTAL_WAKE_XP] = (prefs[Keys.TOTAL_WAKE_XP] ?: 0L) + xpEarned.toLong()

            val existing = prefs[Keys.WAKE_EVENTS_JSON]?.let { parseWakeEvents(it) } ?: emptyList()
            val record = WakeEventRecord(
                id = UUID.randomUUID().toString().take(8),
                timestampMs = System.currentTimeMillis(),
                alarmLabel = alarmLabel,
                missionTitle = missionType.title,
                snoozedCount = snoozedCount,
                xpEarned = xpEarned
            )
            prefs[Keys.WAKE_EVENTS_JSON] = encodeWakeEvents((listOf(record) + existing).take(20))
        }
    }

    private fun currentList(prefs: Preferences): List<RiseAlarm> {
        val initialized = prefs[Keys.ALARMS_INIT] ?: false
        return if (!initialized) {
            defaultStarterAlarms()
        } else {
            prefs[Keys.ALARMS_JSON]?.let { parseAlarms(it) } ?: emptyList()
        }
    }

    private fun parseAlarms(json: String): List<RiseAlarm> = runCatching {
        val arr = JSONArray(json)
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            val daysArr = o.optJSONArray("days")
            val days = buildSet {
                if (daysArr != null) {
                    for (j in 0 until daysArr.length()) {
                        add(daysArr.optInt(j))
                    }
                }
            }
            RiseAlarm(
                id = o.optString("id", "alm_$i"),
                hour24 = o.optInt("h", 6).coerceIn(0, 23),
                minute = o.optInt("m", 0).coerceIn(0, 59),
                label = o.optString("lbl", "Morning Alarm"),
                enabled = o.optBoolean("en", true),
                daysOfWeek = days,
                missionType = WakeMissionType.fromId(o.optString("mType", "math")),
                difficulty = MissionDifficulty.fromId(o.optString("diff", "medium")),
                gentleRampSeconds = o.optInt("ramp", 20),
                vibrate = o.optBoolean("vib", true),
                snoozeLimit = o.optInt("sLim", 1),
                snoozeMinutes = o.optInt("sMin", 5),
                soundId = o.optString("snd", "mr_jane")
            )
        }
    }.getOrDefault(defaultStarterAlarms())

    private fun encodeAlarms(list: List<RiseAlarm>): String {
        val arr = JSONArray()
        list.forEach { a ->
            arr.put(JSONObject().apply {
                put("id", a.id)
                put("h", a.hour24)
                put("m", a.minute)
                put("lbl", a.label)
                put("en", a.enabled)
                put("days", JSONArray(a.daysOfWeek.toList()))
                put("mType", a.missionType.id)
                put("diff", a.difficulty.id)
                put("ramp", a.gentleRampSeconds)
                put("vib", a.vibrate)
                put("sLim", a.snoozeLimit)
                put("sMin", a.snoozeMinutes)
                put("snd", a.soundId)
            })
        }
        return arr.toString()
    }

    private fun parseWakeEvents(json: String): List<WakeEventRecord> = runCatching {
        val arr = JSONArray(json)
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            WakeEventRecord(
                id = o.optString("id", "we_$i"),
                timestampMs = o.optLong("ts", 0L),
                alarmLabel = o.optString("lbl", "Alarm"),
                missionTitle = o.optString("mTitle", "Mission"),
                snoozedCount = o.optInt("snz", 0),
                xpEarned = o.optInt("xp", 10)
            )
        }
    }.getOrDefault(emptyList())

    private fun encodeWakeEvents(list: List<WakeEventRecord>): String {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("ts", e.timestampMs)
                put("lbl", e.alarmLabel)
                put("mTitle", e.missionTitle)
                put("snz", e.snoozedCount)
                put("xp", e.xpEarned)
            })
        }
        return arr.toString()
    }
}
