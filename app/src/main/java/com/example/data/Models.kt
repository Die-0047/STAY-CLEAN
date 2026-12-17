package com.example.data

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import androidx.annotation.RawRes
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max

@Keep
@IgnoreExtraProperties
data class TrackerStateDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dayMode: String = "weekday",
    val themeMode: String = "dark",
    val countdownTitle: String = "17 Feb",
    val countdownDateIso: String = defaultCountdownIsoDate(),
    val streakCount: Long = 0L,
    val lastActiveDate: String = todayIsoDate(),
    val waterMl: Long = 0L,
    val top1: String = "",
    val top2: String = "",
    val top3: String = "",
    val check1Done: Boolean = false,
    val check2Done: Boolean = false,
    val check3Done: Boolean = false,
    val check4Done: Boolean = false,
    val check5Done: Boolean = false,
    val check6Done: Boolean = false,
    val eyeRestEnabled: Boolean = true,
    val scratchNotes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun completedHabitCount(): Int = listOf(
        check1Done, check2Done, check3Done, check4Done, check5Done, check6Done
    ).count { it }
}

@Keep
@IgnoreExtraProperties
data class ScheduleBlockDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dayMode: String = "weekday",
    val startTime: String = "08:00",
    val endTime: String = "09:00",
    val title: String = "",
    val blockType: String = "study",
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StrokePoint(
    val x: Double = 0.0,
    val y: Double = 0.0
)

@Keep
@IgnoreExtraProperties
data class ScratchStrokeDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val colorHex: String = "#22D3EE",
    val strokeWidth: Double = 4.0,
    val eraser: Boolean = false,
    val orderIndex: Long = 0L,
    val points: List<Map<String, Double>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class AppTab(val label: String) {
    SCHEDULE("Flow"),
    TIMER("Pulse"),
    ALARM("Dawn"),
    SHIELD("Held back"),
    SCRATCH("Slate"),
    STREAK("Forge")
}

enum class TimerPreset(
    val id: String,
    val chipLabel: String,
    val workSeconds: Int,
    val restSeconds: Int,
    val phaseLabel: String,
    val subtitle: String
) {
    DEEP_FOCUS(
        id = "40-10",
        chipLabel = "40/10 Deep Focus",
        workSeconds = 40 * 60,
        restSeconds = 10 * 60,
        phaseLabel = "Deep Focus (40/10)",
        subtitle = "DND on, 1 tab open, solve & recall on paper"
    ),
    BLIND_RECALL(
        id = "25-5",
        chipLabel = "25/5 Blind Recall",
        workSeconds = 25 * 60,
        restSeconds = 5 * 60,
        phaseLabel = "Read & Blind Recall (25/5)",
        subtitle = "25m read/solve \u2192 5m blind written recall"
    ),
    WORKOUT(
        id = "60-workout",
        chipLabel = "8\u20139 PM Workout (60m)",
        workSeconds = 60 * 60,
        restSeconds = 0,
        phaseLabel = "8\u20139 PM Workout Timer",
        subtitle = "7m knee warm-up \u2192 Boxing/Strength \u2192 8m stretch"
    ),
    PANIC_LOCK(
        id = "30-panic",
        chipLabel = "30m Panic Lock",
        workSeconds = 30 * 60,
        restSeconds = 0,
        phaseLabel = "Panic Lock Rescue (30m)",
        subtitle = "Brown Noise + Strict Lock \u2014 instant rescue from doomscroll"
    ),
    MOCK_EXAM(
        id = "180-mock",
        chipLabel = "3h Mock Exam",
        workSeconds = 180 * 60,
        restSeconds = 0,
        phaseLabel = "3h Board Mock Exam",
        subtitle = "Full timed exam simulation \u2014 no notes"
    );

    companion object {
        fun fromId(id: String): TimerPreset = entries.firstOrNull { it.id == id } ?: DEEP_FOCUS
    }
}

data class WallpaperOption(
    val id: String,
    val title: String,
    @DrawableRes val drawableRes: Int?
)

val BUILT_IN_WALLPAPERS = listOf(
    WallpaperOption("none", "Clean Theme", null),
    WallpaperOption("so_am_i", "So Am I", R.drawable.bg_so_am_i),
    WallpaperOption("until_you_win", "Until You Win", R.drawable.bg_until_you_win),
    WallpaperOption("keep_going", "Keep Going", R.drawable.bg_keep_going),
    WallpaperOption("sunny_meadow", "Sunny Meadow", R.drawable.bg_sunny_meadow)
)

data class SoundOption(
    val id: String,
    val title: String,
    @RawRes val rawRes: Int? = null,
    val uriString: String? = null,
    val custom: Boolean = false
)

val BUNDLED_SOUNDS = listOf(
    SoundOption(id = "mr_jane", title = "Mr. Jane (Uploaded)", rawRes = R.raw.sound_mr_jane),
    SoundOption(id = "focus_chime", title = "Crystal Focus Chime", rawRes = R.raw.sound_focus_chime),
    SoundOption(id = "zen_bell", title = "Zen Study Bell", rawRes = R.raw.sound_zen_bell)
)

data class HabitDefinition(
    val index: Int,
    val label: String
)

data class CustomHabitItem(
    val id: String,
    val label: String,
    val category: String = "Study",
    val doneDateIso: String = ""
) {
    fun isDoneToday(todayIso: String = todayIsoDate()): Boolean = doneDateIso == todayIso
}

val DAILY_HABITS = listOf(
    HabitDefinition(1, "6h Study (DND + 1 Tab + Paper)"),
    HabitDefinition(2, "3\u20133.5L Water"),
    HabitDefinition(3, "Protein in Meals"),
    HabitDefinition(4, "1h No-Screen Before Workout"),
    HabitDefinition(5, "Knee Warm-up + Stretch"),
    HabitDefinition(6, "Sleep Before 11 PM")
)

fun defaultCustomHabits(): List<CustomHabitItem> = listOf(
    CustomHabitItem("hab_1", "6h Study (DND + 1 Tab + Paper)", "Study"),
    CustomHabitItem("hab_2", "3\u20133.5L Water", "Health"),
    CustomHabitItem("hab_3", "Protein in Meals", "Health"),
    CustomHabitItem("hab_4", "1h No-Screen Before Workout", "Focus"),
    CustomHabitItem("hab_5", "Knee Warm-up + Stretch", "Fitness"),
    CustomHabitItem("hab_6", "Sleep Before 11 PM", "Sleep")
)

fun requiredHabitsForStreak(totalHabits: Int): Int {
    if (totalHabits <= 0) return 1
    return kotlin.math.ceil(totalHabits * 0.65).toInt().coerceIn(1, totalHabits)
}

enum class CustomDayPreset(
    val id: String,
    val label: String,
    val tagline: String
) {
    EXTRA_STUDY(
        id = "extra_study",
        label = "Extra Study",
        tagline = "8h+ Deep Marathon & Recall"
    ),
    REST_DAY(
        id = "rest_day",
        label = "Rest Day",
        tagline = "Light Review & Full Recharge"
    ),
    DIY_CUSTOM(
        id = "diy_custom",
        label = "DIY Custom",
        tagline = "Build or AI-Rebalance Freely"
    );

    companion object {
        fun fromId(id: String): CustomDayPreset =
            entries.firstOrNull { it.id == id } ?: EXTRA_STUDY
    }
}

val BLOCK_TYPES = listOf(
    "study" to "Study",
    "workout" to "Workout",
    "routine" to "Routine",
    "break" to "Break",
    "games" to "Games",
    "noscreen" to "No-Screen",
    "sleep" to "Sleep"
)

data class DefaultBlockTemplate(
    val id: String,
    val dayMode: String,
    val startTime: String,
    val endTime: String,
    val title: String,
    val blockType: String,
    val sortOrder: Long
)

object DefaultSchedules {
    val weekday = listOf(
        DefaultBlockTemplate("w1", "weekday", "07:00", "08:00", "Water, Stretch, Breakfast", "routine", 1),
        DefaultBlockTemplate("w2", "weekday", "08:00", "09:30", "Study (Paper Recall)", "study", 2),
        DefaultBlockTemplate("w3", "weekday", "09:30", "10:15", "Bath + Break", "break", 3),
        DefaultBlockTemplate("w4", "weekday", "10:15", "12:00", "Study (Written Practice)", "study", 4),
        DefaultBlockTemplate("w5", "weekday", "12:00", "13:00", "Lunch + Rest", "break", 5),
        DefaultBlockTemplate("w6", "weekday", "13:00", "14:30", "Study (Active Recall)", "study", 6),
        DefaultBlockTemplate("w7", "weekday", "14:30", "14:45", "Break + Water", "break", 7),
        DefaultBlockTemplate("w8", "weekday", "14:45", "16:00", "Study (Review & Wrap-Up)", "study", 8),
        DefaultBlockTemplate("w9", "weekday", "16:00", "18:00", "Games (2 hrs)", "games", 9),
        DefaultBlockTemplate("w10", "weekday", "18:00", "19:00", "No-Screen Hour", "noscreen", 10),
        DefaultBlockTemplate("w11", "weekday", "19:00", "19:50", "Light Revision", "study", 11),
        DefaultBlockTemplate("w12", "weekday", "20:00", "21:00", "Exercise / Boxing + Knee Stretch", "workout", 12),
        DefaultBlockTemplate("w13", "weekday", "22:30", "23:00", "Sleep (<11 PM)", "sleep", 13)
    )

    val sunday = listOf(
        DefaultBlockTemplate("s1", "sunday", "07:30", "08:45", "Water, Stretch, Breakfast", "routine", 1),
        DefaultBlockTemplate("s2", "sunday", "09:00", "12:00", "Timed 3h Board Mock Test", "study", 2),
        DefaultBlockTemplate("s3", "sunday", "12:00", "12:30", "Mock Error Check & Analysis", "study", 3),
        DefaultBlockTemplate("s4", "sunday", "12:30", "14:00", "Lunch + Long Rest", "break", 4),
        DefaultBlockTemplate("s5", "sunday", "14:00", "16:00", "Weak-Topic Fix (Paper Recall)", "study", 5),
        DefaultBlockTemplate("s6", "sunday", "16:00", "18:00", "Games (2 hrs)", "games", 6),
        DefaultBlockTemplate("s7", "sunday", "18:00", "19:00", "No-Screen Hour", "noscreen", 7),
        DefaultBlockTemplate("s8", "sunday", "19:00", "19:50", "Light Formula & Valency Review", "study", 8),
        DefaultBlockTemplate("s9", "sunday", "20:00", "21:00", "Exercise / Mobility + Stretch", "workout", 9),
        DefaultBlockTemplate("s10", "sunday", "22:30", "23:00", "Sleep (<11 PM)", "sleep", 10)
    )

    val customExtraStudy = listOf(
        DefaultBlockTemplate("ce1", "custom", "06:30", "07:15", "Early Wake, Water & Breakfast", "routine", 1),
        DefaultBlockTemplate("ce2", "custom", "07:15", "09:15", "Marathon Block 1: Hard Maths / Science", "study", 2),
        DefaultBlockTemplate("ce3", "custom", "09:15", "09:45", "Bath + Eye Rest Break", "break", 3),
        DefaultBlockTemplate("ce4", "custom", "09:45", "11:45", "Marathon Block 2: Written PYQ Practice", "study", 4),
        DefaultBlockTemplate("ce5", "custom", "11:45", "12:45", "Lunch + Power Nap (20m)", "break", 5),
        DefaultBlockTemplate("ce6", "custom", "12:45", "14:45", "Marathon Block 3: Weak Chapter Fix", "study", 6),
        DefaultBlockTemplate("ce7", "custom", "14:45", "15:15", "Hydration + Walk Break", "break", 7),
        DefaultBlockTemplate("ce8", "custom", "15:15", "17:00", "Marathon Block 4: NCERT & Mistake Drill", "study", 8),
        DefaultBlockTemplate("ce9", "custom", "17:00", "18:00", "Controlled Unwind / Games (1h)", "games", 9),
        DefaultBlockTemplate("ce10", "custom", "18:00", "19:00", "No-Screen Hour (Brain Reset)", "noscreen", 10),
        DefaultBlockTemplate("ce11", "custom", "19:00", "19:50", "Rapid Formula & Flashcard Recall", "study", 11),
        DefaultBlockTemplate("ce12", "custom", "20:00", "21:00", "Workout + Knee Mobility", "workout", 12),
        DefaultBlockTemplate("ce13", "custom", "22:30", "23:00", "Sleep (<11 PM Recovery)", "sleep", 13)
    )

    val customRestDay = listOf(
        DefaultBlockTemplate("cr1", "custom", "08:00", "09:30", "Slow Morning, Hydration & Breakfast", "routine", 1),
        DefaultBlockTemplate("cr2", "custom", "09:30", "10:45", "Light Flashcard & Formula Glance", "study", 2),
        DefaultBlockTemplate("cr3", "custom", "10:45", "12:30", "Hobby / Reading / Family Recharge", "break", 3),
        DefaultBlockTemplate("cr4", "custom", "12:30", "14:30", "Lunch + Guilt-Free Rest", "break", 4),
        DefaultBlockTemplate("cr5", "custom", "14:30", "15:45", "Plan Next Week & Tidy Study Desk", "study", 5),
        DefaultBlockTemplate("cr6", "custom", "16:00", "18:00", "Games / Outdoor Fun", "games", 6),
        DefaultBlockTemplate("cr7", "custom", "18:00", "19:00", "No-Screen Sunset Walk", "noscreen", 7),
        DefaultBlockTemplate("cr8", "custom", "20:00", "20:45", "Light Mobility & Stretching", "workout", 8),
        DefaultBlockTemplate("cr9", "custom", "22:15", "23:00", "Early Deep Sleep (<11 PM)", "sleep", 9)
    )
}

fun todayIsoDate(now: Calendar = Calendar.getInstance()): String {
    val y = now.get(Calendar.YEAR)
    val m = now.get(Calendar.MONTH) + 1
    val d = now.get(Calendar.DAY_OF_MONTH)
    return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
}

fun defaultCountdownIsoDate(now: Calendar = Calendar.getInstance()): String {
    val todayMidnight = (now.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val target = Calendar.getInstance().apply {
        set(todayMidnight.get(Calendar.YEAR), Calendar.FEBRUARY, 17, 0, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }
    if (todayMidnight.after(target)) {
        target.add(Calendar.YEAR, 1)
    }
    return todayIsoDate(target)
}

fun daysUntilIsoDate(isoDate: String, now: Calendar = Calendar.getInstance()): Int {
    val parts = isoDate.split("-")
    if (parts.size != 3) return 0
    val y = parts[0].toIntOrNull() ?: return 0
    val m = (parts[1].toIntOrNull() ?: return 0) - 1
    val d = parts[2].toIntOrNull() ?: return 0
    val todayMidnight = (now.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val target = Calendar.getInstance().apply {
        set(y, m, d, 0, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val diffMs = target.timeInMillis - todayMidnight.timeInMillis
    val dayMs = 1000L * 60L * 60L * 24L
    return max(0, ((diffMs + dayMs - 1L) / dayMs).toInt())
}

fun parseMinutes(hhmm: String): Int {
    val parts = hhmm.split(":")
    if (parts.size != 2) return 0
    val h = parts[0].toIntOrNull() ?: 0
    val m = parts[1].toIntOrNull() ?: 0
    return h * 60 + m
}

fun format12h(hhmm: String): String {
    val parts = hhmm.split(":")
    if (parts.size != 2) return hhmm
    val h = parts[0].toIntOrNull() ?: 0
    val m = parts[1].toIntOrNull() ?: 0
    val suffix = if (h >= 12) "PM" else "AM"
    val h12 = if (h % 12 == 0) 12 else h % 12
    return String.format(Locale.US, "%d:%02d %s", h12, m, suffix)
}

fun formatLiveClock(date: Date = Date()): String {
    val dateFmt = SimpleDateFormat("EEE, d MMM", Locale.getDefault())
    val timeFmt = SimpleDateFormat("hh:mm a", Locale.getDefault())
    return "${dateFmt.format(date)} \u2022 ${timeFmt.format(date)}"
}

fun formatTimerMMSS(totalSeconds: Int): String {
    val safe = max(0, totalSeconds)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

fun isValidHHmm(value: String): Boolean =
    Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$").matches(value)

fun isValidIsoDateString(value: String): Boolean =
    Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(value)
