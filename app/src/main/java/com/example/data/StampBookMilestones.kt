package com.example.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class StickerVisualStyle {
    WAX_SEAL,
    STARBURST_STICKER,
    RUBBER_STAMP,
    SHIELD_CREST
}

enum class StickerIconKind {
    SPARK,
    FLAME,
    LAUREL,
    SHIELD,
    CROWN,
    STACK,
    HOURGLASS,
    COMPASS
}

data class StampAchievementBadge(
    val id: String,
    val title: String,
    val stampCode: String,
    val subtitle: String,
    val requirementText: String,
    val visualStyle: StickerVisualStyle,
    val iconKind: StickerIconKind,
    val primaryColorHex: Long,
    val accentColorHex: Long,
    val tiltDegrees: Float,
    val currentValue: Int,
    val targetValue: Int
) {
    val unlocked: Boolean get() = currentValue >= targetValue
    val progressFraction: Float
        get() = if (targetValue <= 0) 1f else (currentValue.toFloat() / targetValue.toFloat()).coerceIn(0f, 1f)
}

data class StampBookProgressSummary(
    val currentStampStreak: Int,
    val bestStampStreak: Int,
    val effectiveBestStreak: Int,
    val totalStamps: Int,
    val totalMinutes: Int,
    val maxSessionsInSingleDay: Int,
    val distinctSubjects: Int,
    val badges: List<StampAchievementBadge>
) {
    val unlockedBadges: List<StampAchievementBadge> get() = badges.filter { it.unlocked }
}

/**
 * Evaluates milestone streaks and Stamp Book achievement badges purely on-device.
 */
object StampMilestoneEvaluator {

    fun evaluate(
        stamps: List<StudyStamp>,
        habitStreakDays: Long
    ): StampBookProgressSummary {
        val uniqueDates = stamps.map { it.dateIso }.distinct().sorted()
        val (currentStampStreak, bestStampStreak) = computeDateStreaks(uniqueDates)
        val effectiveStreak = maxOf(
            currentStampStreak,
            bestStampStreak,
            habitStreakDays.toInt().coerceAtLeast(0)
        )

        val totalStamps = stamps.size
        val totalMinutes = stamps.sumOf { it.durationMinutes }
        val maxInOneDay = stamps.groupBy { it.dateIso }.values.maxOfOrNull { it.size } ?: 0
        val distinctSubjects = stamps.map { it.subject.trim().lowercase(Locale.ENGLISH) }
            .filter { it.isNotBlank() }
            .distinct()
            .size

        val badges = listOf(
            StampAchievementBadge(
                id = "badge_first_stamp",
                title = "First Impression",
                stampCode = "FIRST STAMP",
                subtitle = "Captured your very first study desk stamp.",
                requirementText = "Collect 1 Study Stamp",
                visualStyle = StickerVisualStyle.RUBBER_STAMP,
                iconKind = StickerIconKind.SPARK,
                primaryColorHex = 0xFF0F766E,
                accentColorHex = 0xFF5EEAD4,
                tiltDegrees = -7f,
                currentValue = totalStamps.coerceAtMost(1),
                targetValue = 1
            ),
            StampAchievementBadge(
                id = "badge_streak_3",
                title = "3-Day Spark",
                stampCode = "3D STREAK",
                subtitle = "Three straight days of showing up at your desk.",
                requirementText = "Reach a 3-day study or habit streak",
                visualStyle = StickerVisualStyle.STARBURST_STICKER,
                iconKind = StickerIconKind.FLAME,
                primaryColorHex = 0xFFD97706,
                accentColorHex = 0xFFFDE68A,
                tiltDegrees = 8f,
                currentValue = effectiveStreak.coerceAtMost(3),
                targetValue = 3
            ),
            StampAchievementBadge(
                id = "badge_streak_7",
                title = "Iron Week",
                stampCode = "7-DAY SEAL",
                subtitle = "A full 7-day unbroken streak of focus.",
                requirementText = "Reach a 7-day study or habit streak",
                visualStyle = StickerVisualStyle.WAX_SEAL,
                iconKind = StickerIconKind.LAUREL,
                primaryColorHex = 0xFF047857,
                accentColorHex = 0xFFA7F3D0,
                tiltDegrees = -6f,
                currentValue = effectiveStreak.coerceAtMost(7),
                targetValue = 7
            ),
            StampAchievementBadge(
                id = "badge_streak_14",
                title = "Fortnight Focus",
                stampCode = "14D CREST",
                subtitle = "Two consecutive weeks of serious board prep.",
                requirementText = "Reach a 14-day study or habit streak",
                visualStyle = StickerVisualStyle.SHIELD_CREST,
                iconKind = StickerIconKind.SHIELD,
                primaryColorHex = 0xFF4338CA,
                accentColorHex = 0xFFC7D2FE,
                tiltDegrees = 6f,
                currentValue = effectiveStreak.coerceAtMost(14),
                targetValue = 14
            ),
            StampAchievementBadge(
                id = "badge_streak_30",
                title = "30-Day Board Legend",
                stampCode = "30D GOLD",
                subtitle = "A full month of unstoppable discipline.",
                requirementText = "Reach a 30-day study or habit streak",
                visualStyle = StickerVisualStyle.WAX_SEAL,
                iconKind = StickerIconKind.CROWN,
                primaryColorHex = 0xFFB45309,
                accentColorHex = 0xFFFEF08A,
                tiltDegrees = -5f,
                currentValue = effectiveStreak.coerceAtMost(30),
                targetValue = 30
            ),
            StampAchievementBadge(
                id = "badge_double_stack",
                title = "Double Stacker",
                stampCode = "2X STACK",
                subtitle = "Stacked multiple study stamps on the same day.",
                requirementText = "Stamp 2+ sessions in a single day",
                visualStyle = StickerVisualStyle.STARBURST_STICKER,
                iconKind = StickerIconKind.STACK,
                primaryColorHex = 0xFFBE123C,
                accentColorHex = 0xFFFECDD3,
                tiltDegrees = -9f,
                currentValue = maxInOneDay.coerceAtMost(2),
                targetValue = 2
            ),
            StampAchievementBadge(
                id = "badge_focus_5h",
                title = "5-Hour Scholar",
                stampCode = "300 MIN",
                subtitle = "Logged over 5 hours of stamped desk sessions.",
                requirementText = "Stamp 300+ total focus minutes",
                visualStyle = StickerVisualStyle.RUBBER_STAMP,
                iconKind = StickerIconKind.HOURGLASS,
                primaryColorHex = 0xFF0369A1,
                accentColorHex = 0xFFBAE6FD,
                tiltDegrees = 5f,
                currentValue = totalMinutes.coerceAtMost(300),
                targetValue = 300
            ),
            StampAchievementBadge(
                id = "badge_polymath_4",
                title = "CBSE All-Rounder",
                stampCode = "4 SUBJECTS",
                subtitle = "Stamped desk sessions across 4 different subjects.",
                requirementText = "Stamp 4+ distinct subjects",
                visualStyle = StickerVisualStyle.SHIELD_CREST,
                iconKind = StickerIconKind.COMPASS,
                primaryColorHex = 0xFF9333EA,
                accentColorHex = 0xFFE9D5FF,
                tiltDegrees = -6f,
                currentValue = distinctSubjects.coerceAtMost(4),
                targetValue = 4
            )
        )

        return StampBookProgressSummary(
            currentStampStreak = currentStampStreak,
            bestStampStreak = bestStampStreak,
            effectiveBestStreak = effectiveStreak,
            totalStamps = totalStamps,
            totalMinutes = totalMinutes,
            maxSessionsInSingleDay = maxInOneDay,
            distinctSubjects = distinctSubjects,
            badges = badges
        )
    }

    private fun computeDateStreaks(sortedUniqueIsoDates: List<String>): Pair<Int, Int> {
        if (sortedUniqueIsoDates.isEmpty()) return 0 to 0
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val dayNumbers = sortedUniqueIsoDates.mapNotNull { iso ->
            runCatching {
                val parsed = sdf.parse(iso) ?: return@runCatching null
                val cal = Calendar.getInstance().apply {
                    time = parsed
                    set(Calendar.HOUR_OF_DAY, 12)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                (cal.timeInMillis / 86_400_000L).toInt()
            }.getOrNull()
        }.distinct().sorted()

        if (dayNumbers.isEmpty()) return 0 to 0

        var bestRun = 1
        var run = 1
        for (i in 1 until dayNumbers.size) {
            if (dayNumbers[i] == dayNumbers[i - 1] + 1) {
                run += 1
                if (run > bestRun) bestRun = run
            } else {
                run = 1
            }
        }

        val todayDayNum = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.let { (it.timeInMillis / 86_400_000L).toInt() }

        val lastStampedDay = dayNumbers.last()
        val currentRun = if (todayDayNum - lastStampedDay <= 1) {
            var c = 1
            for (i in dayNumbers.lastIndex downTo 1) {
                if (dayNumbers[i] == dayNumbers[i - 1] + 1) {
                    c += 1
                } else {
                    break
                }
            }
            c
        } else {
            0
        }

        return currentRun to bestRun
    }
}
