package com.example.discipline

import com.example.data.parseMinutes
import com.example.data.todayIsoDate
import java.util.Calendar
import java.util.Locale

enum class CheckInResponse(
    val id: String,
    val label: String,
    val productive: Boolean,
    val xpBonus: Int
) {
    STUDYING("studying", "Studying", true, 20),
    LEARNING("learning", "Learning something useful", true, 15),
    PLANNED_BREAK("planned_break", "Taking a planned break", true, 10),
    GAMING("gaming", "Gaming", false, 8),
    SOCIAL_MEDIA("social_media", "Social media", false, 8),
    WASTING_TIME("wasting_time", "Just wasting time", false, 12);

    companion object {
        fun fromId(raw: String?): CheckInResponse =
            entries.firstOrNull { it.id == raw } ?: STUDYING
    }
}

enum class TimeWasteStage(val minMinutes: Int, val label: String) {
    MONITOR(0, "Monitoring"),
    WARN_10M(10, "10-Min Warning"),
    STRONG_15M(15, "15-Min Intervention"),
    RESTRICT_20M(20, "20-Min Restriction")
}

enum class TimeWasteAction(val id: String, val label: String) {
    START_STUDY("start_study", "Start studying"),
    PHYSICAL_BREAK("physical_break", "Take a physical break"),
    PLANNED_BREAK_5M("planned_break_5m", "Start a five-minute planned break"),
    OPEN_PRODUCTIVE_APP("open_productive", "Open a productive application"),
    CONTINUE_CONFIRMED("continue_confirmed", "Continue legitimate activity")
}

/**
 * Privacy-first blocked attempt log.
 * Stores ONLY timestamp, safe category label, and detection source.
 * NEVER stores URLs, domain strings, search terms, or explicit content.
 */
data class PrivateBlockEvent(
    val id: String,
    val timestampMs: Long,
    val category: String,
    val source: String
)

data class DisciplineCheckRecord(
    val id: String,
    val timestampMs: Long,
    val responseId: String,
    val responseLabel: String,
    val productive: Boolean,
    val foregroundLabel: String,
    val switchesLast5Min: Int
)

data class DailyDisciplineDay(
    val dateIso: String,
    val score: Int,
    val focusMinutes: Int,
    val productiveMinutes: Int,
    val recreationalMinutes: Int,
    val interventionsWon: Int,
    val adultBlockedCount: Int
)

data class DailyMission(
    val id: String,
    val title: String,
    val progress: Int,
    val target: Int,
    val xpReward: Int
) {
    val completed: Boolean get() = progress >= target
}

data class DisciplineBadge(
    val id: String,
    val title: String,
    val subtitle: String,
    val unlocked: Boolean
)

data class DisciplineLevelInfo(
    val level: Int,
    val title: String,
    val currentLevelXp: Int,
    val nextLevelXp: Int,
    val totalXp: Long
) {
    val progressFraction: Float
        get() = (currentLevelXp.toFloat() / nextLevelXp.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
}

val DEFAULT_PRODUCTIVE_APP_PACKAGES: Set<String> = setOf(
    "com.google.android.calculator",
    "com.android.calculator2",
    "com.sec.android.app.popupcalculator",
    "com.google.android.keep",
    "com.google.android.apps.docs",
    "com.google.android.apps.docs.editors.docs",
    "com.google.android.apps.classroom",
    "org.khanacademy.android",
    "com.ichi2.anki",
    "notion.id",
    "com.google.android.deskclock",
    "com.android.deskclock",
    "com.sec.android.app.clockpackage"
)

val ESSENTIAL_SYSTEM_PACKAGES: Set<String> = setOf(
    "com.android.systemui",
    "android",
    "com.android.settings",
    "com.android.phone",
    "com.google.android.dialer",
    "com.samsung.android.dialer",
    "com.android.contacts",
    "com.google.android.contacts",
    "com.google.android.apps.maps",
    "com.waze",
    "com.android.camera",
    "com.android.camera2",
    "com.google.android.GoogleCamera",
    "com.sec.android.app.camera",
    "com.android.emergency",
    "com.google.android.apps.messaging",
    "com.android.mms"
)

val KNOWN_RECREATIONAL_PACKAGES: Set<String> = setOf(
    "com.instagram.android",
    "com.zhiliaoapp.musically",
    "com.ss.android.ugc.trill",
    "com.facebook.katana",
    "com.snapchat.android",
    "com.reddit.frontpage",
    "com.twitter.android",
    "com.x.android",
    "com.netflix.mediaclient",
    "com.amazon.avod.thirdpartyclient",
    "in.startv.hotstar",
    "com.pubg.imobile",
    "com.tencent.ig",
    "com.dts.freefireth",
    "com.supercell.clashroyale",
    "com.supercell.brawlstars",
    "com.roblox.client",
    "com.mojang.minecraftpe",
    "com.activision.callofduty.shooter",
    "com.miHoYo.GenshinImpact"
)

data class DisciplineConfig(
    val randomCheckInEnabled: Boolean = true,
    val wakingStartHHmm: String = "07:00",
    val wakingEndHHmm: String = "22:30",
    val timeWasteDetectorEnabled: Boolean = true,
    val productiveWhitelistPackages: Set<String> = DEFAULT_PRODUCTIVE_APP_PACKAGES,
    val dnsSafeSearchVpnEnabled: Boolean = false,
    val urgeReminderSleepEnabled: Boolean = true,
    val nextCheckInAtMs: Long = 0L,
    val lastCheckInSentMs: Long = 0L,
    val adaptiveIntervalMultiplier: Float = 1.0f,
    val accountabilityCallEnabled: Boolean = false,
    val accountabilityContactName: String = "",
    val accountabilityPhoneNumber: String = "",
    val accountabilityAutoLaunchDialer: Boolean = true,
    val accountabilityLastTriggeredMs: Long = 0L
) {
    val hasValidAccountabilityNumber: Boolean
        get() = accountabilityPhoneNumber.count { it.isDigit() } >= 6

    fun displayContactLabel(): String =
        accountabilityContactName.trim().ifBlank { "Accountability Contact" }
}

data class TimeWasteRuntimeState(
    val activePackage: String = "",
    val activeLabel: String = "",
    val continuousSeconds: Int = 0,
    val stage: TimeWasteStage = TimeWasteStage.MONITOR,
    val plannedBreakUntilMs: Long = 0L,
    val confirmedLegitimateUntilMs: Long = 0L,
    val confirmedPurpose: String = "",
    val warning10mNotifiedForPkg: String = "",
    val strong15mShownForPkg: String = "",
    val restrict20mShownForPkg: String = ""
)

data class RecentBehaviorInsight(
    val switchesLast5Min: Int = 0,
    val topRecentPackage: String = "",
    val topRecentLabel: String = "",
    val recreationalBurstDetected: Boolean = false,
    val lateNightActive: Boolean = false,
    val summaryNote: String = "Steady focus pattern"
)

data class ScreenTimeBreakdown(
    val totalMinutes: Int = 0,
    val productiveMinutes: Int = 0,
    val recreationalMinutes: Int = 0,
    val neutralMinutes: Int = 0,
    val lateNightMinutes: Int = 0
)

data class DisciplineProgressState(
    val statsDateIso: String = todayIsoDate(),
    val totalXp: Long = 120L,
    val dailyScore: Int = 75,
    val focusSessionsToday: Int = 0,
    val focusMinutesToday: Int = 0,
    val interventionsToday: Int = 0,
    val interventionsWonToday: Int = 0,
    val blockedAdultAttemptsToday: Int = 0,
    val blockedAdultAttemptsTotal: Int = 0,
    val urgeResetsCompleted: Int = 0,
    val lastUrgeResetMs: Long = 0L,
    val productiveMinutesToday: Int = 0,
    val recreationalMinutesToday: Int = 0,
    val recentPrivateBlockEvents: List<PrivateBlockEvent> = emptyList(),
    val recentCheckIns: List<DisciplineCheckRecord> = emptyList(),
    val weeklyHistory: List<DailyDisciplineDay> = emptyList(),
    val missionsClaimedToday: Set<String> = emptySet(),
    val protectionServiceStoppedAlert: Boolean = false
) {
    fun levelInfo(): DisciplineLevelInfo = computeLevelInfo(totalXp)

    fun dailyMissions(): List<DailyMission> = listOf(
        DailyMission(
            id = "mission_focus",
            title = "Complete 2 Focus study sessions",
            progress = focusSessionsToday.coerceAtMost(2),
            target = 2,
            xpReward = 40
        ),
        DailyMission(
            id = "mission_checkin",
            title = "Respond to 2 Mindful Check-Ins",
            progress = recentCheckIns.count { isSameDay(it.timestampMs, statsDateIso) }.coerceAtMost(2),
            target = 2,
            xpReward = 25
        ),
        DailyMission(
            id = "mission_win",
            title = "Win 1 Distraction Intervention",
            progress = interventionsWonToday.coerceAtMost(1),
            target = 1,
            xpReward = 35
        )
    )

    fun badges(streakDays: Long): List<DisciplineBadge> = listOf(
        DisciplineBadge(
            id = "badge_first_win",
            title = "Impulse Breaker",
            subtitle = "Turned away from a distraction or won an intervention",
            unlocked = interventionsWonToday > 0 || totalXp >= 160L
        ),
        DisciplineBadge(
            id = "badge_calm_mind",
            title = "Calm Wave",
            subtitle = "Completed a 60s urge & breathing reset",
            unlocked = urgeResetsCompleted >= 1
        ),
        DisciplineBadge(
            id = "badge_deep_focus",
            title = "Deep Work Cadet",
            subtitle = "Logged 60+ minutes of focused study in one day",
            unlocked = focusMinutesToday >= 60 || weeklyHistory.any { it.focusMinutes >= 60 }
        ),
        DisciplineBadge(
            id = "badge_guardian",
            title = "Clean Shield",
            subtitle = "Armed adult-content & safe-domain guard",
            unlocked = blockedAdultAttemptsTotal >= 0 && totalXp >= 120L
        ),
        DisciplineBadge(
            id = "badge_streak_7",
            title = "Week of Steel",
            subtitle = "Maintained a 7-day discipline streak",
            unlocked = streakDays >= 7L
        )
    )
}

fun computeLevelInfo(totalXp: Long): DisciplineLevelInfo {
    val safeXp = totalXp.coerceAtLeast(0L)
    var remaining = safeXp
    var level = 1
    while (true) {
        val needed = (400 + (level - 1) * 75).coerceAtMost(1000)
        if (remaining < needed) {
            val title = when {
                level <= 2 -> "Apprentice"
                level <= 5 -> "Scholar"
                level <= 9 -> "Deep Worker"
                level <= 14 -> "Focus Warrior"
                level <= 19 -> "Board Strategist"
                else -> "Discipline Master"
            }
            return DisciplineLevelInfo(
                level = level,
                title = title,
                currentLevelXp = remaining.toInt(),
                nextLevelXp = needed,
                totalXp = safeXp
            )
        }
        remaining -= needed
        level++
    }
}

fun computeDailyDisciplineScore(
    focusMinutesToday: Int,
    focusSessionsToday: Int,
    interventionsWonToday: Int,
    urgeResetsCompletedToday: Int,
    productiveCheckInsToday: Int,
    recreationalMinutesToday: Int
): Int {
    val base = 60
    val focusGain = (focusMinutesToday / 4).coerceAtMost(22) + (focusSessionsToday * 4).coerceAtMost(12)
    val defenseGain = (interventionsWonToday * 5).coerceAtMost(15) +
        (urgeResetsCompletedToday * 6).coerceAtMost(12) +
        (productiveCheckInsToday * 4).coerceAtMost(10)
    val recreationalPenalty = ((recreationalMinutesToday - 20).coerceAtLeast(0) / 5).coerceAtMost(30)
    return (base + focusGain + defenseGain - recreationalPenalty).coerceIn(10, 100)
}

fun isWithinWakingWindow(
    startHHmm: String,
    endHHmm: String,
    now: Calendar = Calendar.getInstance()
): Boolean {
    val nowMins = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
    val startMin = parseMinutes(startHHmm)
    val endMin = parseMinutes(endHHmm)
    return if (startMin <= endMin) {
        nowMins in startMin until endMin
    } else {
        nowMins >= startMin || nowMins < endMin
    }
}

fun isLateNightHours(now: Calendar = Calendar.getInstance()): Boolean {
    val h = now.get(Calendar.HOUR_OF_DAY)
    val m = now.get(Calendar.MINUTE)
    val mins = h * 60 + m
    return mins >= 22 * 60 + 30 || mins < 5 * 60
}

private fun isSameDay(timestampMs: Long, targetIso: String): Boolean {
    if (timestampMs <= 0L) return false
    val cal = Calendar.getInstance().apply { timeInMillis = timestampMs }
    val iso = String.format(
        Locale.US,
        "%04d-%02d-%02d",
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH) + 1,
        cal.get(Calendar.DAY_OF_MONTH)
    )
    return iso == targetIso
}
