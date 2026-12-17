package com.example.alarm

import java.util.Calendar
import java.util.Locale
import java.util.UUID

enum class WakeMissionType(
    val id: String,
    val title: String,
    val subtitle: String,
    val xpReward: Int
) {
    NONE("none", "Quick Dismiss", "Tap to dismiss without a puzzle", 10),
    MATH("math", "Math Equations", "Solve arithmetic puzzles to shut off", 25),
    SHAKE_STEPS("shake", "Shake Wake", "Shake phone physically to wake your body", 25),
    MEMORY_GRID("memory", "Memory Matrix", "Remember and tap the glowing tile pattern", 30),
    TYPING("typing", "Focus Typing", "Type a morning focus pledge accurately", 25),
    PHOTO_DESK("photo", "Out-of-Bed Snap", "Snap a bright camera photo at your desk", 35);

    companion object {
        fun fromId(raw: String?): WakeMissionType =
            entries.firstOrNull { it.id == raw } ?: MATH
    }
}

enum class MissionDifficulty(val id: String, val label: String) {
    EASY("easy", "Easy"),
    MEDIUM("medium", "Medium"),
    HARD("hard", "Hard");

    companion object {
        fun fromId(raw: String?): MissionDifficulty =
            entries.firstOrNull { it.id == raw } ?: MEDIUM
    }
}

data class RiseAlarm(
    val id: String = "alm_${UUID.randomUUID().toString().replace("-", "").take(8)}",
    val hour24: Int = 5,
    val minute: Int = 45,
    val label: String = "Morning Deep Study",
    val enabled: Boolean = true,
    /** Calendar.SUNDAY(1)..Calendar.SATURDAY(7); empty means next occurrence once */
    val daysOfWeek: Set<Int> = setOf(
        Calendar.MONDAY,
        Calendar.TUESDAY,
        Calendar.WEDNESDAY,
        Calendar.THURSDAY,
        Calendar.FRIDAY,
        Calendar.SATURDAY
    ),
    val missionType: WakeMissionType = WakeMissionType.MATH,
    val difficulty: MissionDifficulty = MissionDifficulty.MEDIUM,
    val gentleRampSeconds: Int = 20,
    val vibrate: Boolean = true,
    val snoozeLimit: Int = 1,
    val snoozeMinutes: Int = 5,
    val soundId: String = "mr_jane"
) {
    fun repeatSummary(): String {
        if (daysOfWeek.isEmpty()) return "One-time"
        val weekdays = setOf(
            Calendar.MONDAY,
            Calendar.TUESDAY,
            Calendar.WEDNESDAY,
            Calendar.THURSDAY,
            Calendar.FRIDAY
        )
        val everyday = setOf(
            Calendar.SUNDAY,
            Calendar.MONDAY,
            Calendar.TUESDAY,
            Calendar.WEDNESDAY,
            Calendar.THURSDAY,
            Calendar.FRIDAY,
            Calendar.SATURDAY
        )
        return when {
            daysOfWeek.containsAll(everyday) -> "Every day"
            daysOfWeek == weekdays -> "Weekdays"
            daysOfWeek == setOf(Calendar.SATURDAY, Calendar.SUNDAY) -> "Weekends"
            else -> {
                val ordered = listOf(
                    Calendar.MONDAY to "Mon",
                    Calendar.TUESDAY to "Tue",
                    Calendar.WEDNESDAY to "Wed",
                    Calendar.THURSDAY to "Thu",
                    Calendar.FRIDAY to "Fri",
                    Calendar.SATURDAY to "Sat",
                    Calendar.SUNDAY to "Sun"
                )
                ordered.filter { it.first in daysOfWeek }.joinToString(", ") { it.second }
            }
        }
    }
}

data class SleepGoalConfig(
    val bedtimeHour24: Int = 22,
    val bedtimeMinute: Int = 45,
    val wakeHour24: Int = 5,
    val wakeMinute: Int = 45,
    val bedtimeReminderEnabled: Boolean = false,
    val selectedSoundscapeId: String = "warm_rain",
    val sleepTimerMinutes: Int = 30
)

data class WakeEventRecord(
    val id: String,
    val timestampMs: Long,
    val alarmLabel: String,
    val missionTitle: String,
    val snoozedCount: Int,
    val xpEarned: Int
)

data class AlarmWakeStats(
    val wakeStreakDays: Int = 0,
    val lastWakeDateIso: String = "",
    val missionsClearedTotal: Int = 0,
    val totalWakeXpEarned: Long = 0L,
    val recentWakeEvents: List<WakeEventRecord> = emptyList()
)

data class SleepCycleSuggestion(
    val cycles: Int,
    val durationHoursLabel: String,
    val bedtimeHour24: Int,
    val bedtimeMinute: Int,
    val badge: String
)

fun defaultStarterAlarms(): List<RiseAlarm> = listOf(
    RiseAlarm(
        id = "alm_early_study",
        hour24 = 5,
        minute = 30,
        label = "Early Study Sprint",
        enabled = false,
        daysOfWeek = setOf(
            Calendar.MONDAY,
            Calendar.TUESDAY,
            Calendar.WEDNESDAY,
            Calendar.THURSDAY,
            Calendar.FRIDAY,
            Calendar.SATURDAY
        ),
        missionType = WakeMissionType.MATH,
        difficulty = MissionDifficulty.MEDIUM,
        gentleRampSeconds = 20,
        snoozeLimit = 1
    ),
    RiseAlarm(
        id = "alm_morning_recall",
        hour24 = 6,
        minute = 15,
        label = "Revision & Hydration",
        enabled = false,
        daysOfWeek = emptySet(),
        missionType = WakeMissionType.MEMORY_GRID,
        difficulty = MissionDifficulty.EASY,
        gentleRampSeconds = 15,
        snoozeLimit = 2
    )
)

fun formatAlarmTime12h(hour24: Int, minute: Int): String {
    val h = hour24.coerceIn(0, 23)
    val m = minute.coerceIn(0, 59)
    val period = if (h < 12) "AM" else "PM"
    val h12 = when {
        h == 0 -> 12
        h > 12 -> h - 12
        else -> h
    }
    return String.format(Locale.US, "%d:%02d %s", h12, m, period)
}

fun formatAlarmDigitsOnly(hour24: Int, minute: Int): Pair<String, String> {
    val h = hour24.coerceIn(0, 23)
    val m = minute.coerceIn(0, 59)
    val period = if (h < 12) "AM" else "PM"
    val h12 = when {
        h == 0 -> 12
        h > 12 -> h - 12
        else -> h
    }
    return String.format(Locale.US, "%d:%02d", h12, m) to period
}

fun computeNextTriggerMillis(alarm: RiseAlarm, fromMs: Long = System.currentTimeMillis()): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = fromMs
        set(Calendar.HOUR_OF_DAY, alarm.hour24.coerceIn(0, 23))
        set(Calendar.MINUTE, alarm.minute.coerceIn(0, 59))
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    if (cal.timeInMillis <= fromMs) {
        cal.add(Calendar.DAY_OF_YEAR, 1)
    }
    if (alarm.daysOfWeek.isEmpty()) {
        return cal.timeInMillis
    }
    repeat(8) {
        if (cal.get(Calendar.DAY_OF_WEEK) in alarm.daysOfWeek) {
            return cal.timeInMillis
        }
        cal.add(Calendar.DAY_OF_YEAR, 1)
    }
    return cal.timeInMillis
}

fun formatTimeUntilAlarm(triggerMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    val diffMs = (triggerMs - nowMs).coerceAtLeast(0L)
    val totalMinutes = (diffMs / 60_000L).toInt()
    val days = totalMinutes / (24 * 60)
    val hours = (totalMinutes % (24 * 60)) / 60
    val mins = totalMinutes % 60
    return when {
        days > 0 -> "${days}d ${hours}h ${mins}m"
        hours > 0 -> "${hours}h ${mins}m"
        mins > 0 -> "${mins} min"
        else -> "< 1 min"
    }
}

fun computeSleepCycleSuggestions(wakeHour24: Int, wakeMinute: Int): List<SleepCycleSuggestion> {
    val fallAsleepMinutes = 15
    val totalWakeMins = wakeHour24 * 60 + wakeMinute
    return listOf(
        Triple(6, "9 hrs", "Peak Recall"),
        Triple(5, "7.5 hrs", "Recommended"),
        Triple(4, "6 hrs", "Minimum")
    ).map { (cycles, label, badge) ->
        val sleepMins = cycles * 90 + fallAsleepMinutes
        var bedMins = (totalWakeMins - sleepMins) % (24 * 60)
        if (bedMins < 0) bedMins += 24 * 60
        SleepCycleSuggestion(
            cycles = cycles,
            durationHoursLabel = label,
            bedtimeHour24 = bedMins / 60,
            bedtimeMinute = bedMins % 60,
            badge = badge
        )
    }
}
