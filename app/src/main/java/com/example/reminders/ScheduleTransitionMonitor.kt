package com.example.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.DevicePreferences
import com.example.data.DevicePreferencesRepository
import com.example.data.LocalScheduleWindow
import com.example.data.parseMinutes
import com.example.data.todayIsoDate
import com.example.shield.ShieldRuntimeBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

data class ResolvedScheduleSlot(
    val slotKey: String,
    val activeBlock: LocalScheduleWindow?,
    val nextBlock: LocalScheduleWindow?,
    val remainingMinutes: Int
)

/**
 * Monitors daily schedule time transitions reliably (both from AspectKeepAliveService
 * and from exact AlarmManager boundary wakeups in Doze mode) and notifies the user
 * whenever the active daily schedule work/study/break block changes.
 */
object ScheduleTransitionMonitor {
    private const val PREFS_NAME = "aspect_schedule_transition_prefs"
    private const val KEY_LAST_OBSERVED_SLOT = "last_observed_slot"
    private const val KEY_LAST_NOTIFIED_SLOT = "last_notified_slot"
    private const val KEY_LAST_STREAK_NUDGE_DATE = "last_streak_nudge_date"

    private const val REQ_NEXT_BOUNDARY_ALARM = 7401

    fun resolveCurrentSlot(
        windows: List<LocalScheduleWindow>,
        cal: Calendar = Calendar.getInstance()
    ): ResolvedScheduleSlot {
        val sorted = windows.sortedBy { parseMinutes(it.startTime) }
        val nowMins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

        val activeIdx = sorted.indexOfFirst { block ->
            val s = parseMinutes(block.startTime)
            val e = parseMinutes(block.endTime)
            nowMins in s until e
        }

        return if (activeIdx != -1) {
            val active = sorted[activeIdx]
            val rem = (parseMinutes(active.endTime) - nowMins).coerceAtLeast(1)
            val next = sorted.getOrNull(activeIdx + 1)
            ResolvedScheduleSlot(
                slotKey = "block:${active.startTime}-${active.endTime}:${active.title}",
                activeBlock = active,
                nextBlock = next,
                remainingMinutes = rem
            )
        } else {
            val upcoming = sorted.firstOrNull { parseMinutes(it.startTime) > nowMins }
            if (upcoming != null) {
                val until = (parseMinutes(upcoming.startTime) - nowMins).coerceAtLeast(1)
                ResolvedScheduleSlot(
                    slotKey = "free_before:${upcoming.startTime}:${upcoming.title}",
                    activeBlock = null,
                    nextBlock = upcoming,
                    remainingMinutes = until
                )
            } else {
                ResolvedScheduleSlot(
                    slotKey = "after_schedule",
                    activeBlock = null,
                    nextBlock = null,
                    remainingMinutes = 0
                )
            }
        }
    }

    /**
     * Evaluates whether the daily schedule has transitioned into a new block/slot.
     * Fires a high-priority notification with alert sound on every real transition
     * (never double-firing for the same date+slot), and arms the next boundary alarm.
     */
    fun checkTransitionAndScheduleNext(
        context: Context,
        prefs: DevicePreferences,
        fromBoundaryAlarm: Boolean = false
    ): ResolvedScheduleSlot {
        val appCtx = context.applicationContext
        val cal = Calendar.getInstance()
        val today = todayIsoDate(cal)
        val windows = prefs.cachedAllScheduleWindows
        val currentSlot = resolveCurrentSlot(windows, cal)

        if (windows.isEmpty()) {
            cancelNextBoundaryAlarm(appCtx)
            return currentSlot
        }

        val sp = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val datedKey = "$today|${currentSlot.slotKey}"
        val lastObserved = sp.getString(KEY_LAST_OBSERVED_SLOT, null)
        val lastNotified = sp.getString(KEY_LAST_NOTIFIED_SLOT, null)

        val slotChanged = lastObserved != null && lastObserved != datedKey
        val shouldNotify = prefs.scheduleTransitionAlertsEnabled &&
            (slotChanged || fromBoundaryAlarm) &&
            lastNotified != datedKey

        sp.edit().putString(KEY_LAST_OBSERVED_SLOT, datedKey).apply()

        if (shouldNotify) {
            sp.edit().putString(KEY_LAST_NOTIFIED_SLOT, datedKey).apply()
            postScheduleTransitionNotification(appCtx, currentSlot, prefs)
        }

        if (prefs.scheduleTransitionAlertsEnabled) {
            scheduleNextBoundaryAlarm(appCtx, windows, cal)
        } else {
            cancelNextBoundaryAlarm(appCtx)
        }

        return currentSlot
    }

    /**
     * Checks evening streak safeguard (after 9:00 PM) so users never lose their streak
     * even when the app has been swiped away all evening.
     */
    fun checkEveningStreakSafeguard(context: Context, prefs: DevicePreferences) {
        val appCtx = context.applicationContext
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        if (hour < 21) return
        val totalHabits = prefs.cachedTodayTotalHabits.coerceAtLeast(1)
        val requiredCount = com.example.data.requiredHabitsForStreak(totalHabits)
        if (prefs.cachedTodayCompletedHabits >= requiredCount) return

        val today = todayIsoDate(cal)
        val sp = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (sp.getString(KEY_LAST_STREAK_NUDGE_DATE, null) == today) return

        sp.edit().putString(KEY_LAST_STREAK_NUDGE_DATE, today).apply()
        val needed = (requiredCount - prefs.cachedTodayCompletedHabits).coerceAtLeast(1)
        val streakText = if (prefs.cachedStreakCount > 0L) {
            "Protect your ${prefs.cachedStreakCount}-day streak!"
        } else {
            "Start your new study streak today!"
        }
        val freezeHint = if (prefs.streakFreezeTokens > 0 && prefs.autoUseStreakFreeze) {
            " (${prefs.streakFreezeTokens} Streak Freeze token ready as backup.)"
        } else {
            ""
        }
        val body = "Complete $needed more daily habit${if (needed == 1) "" else "s"} before midnight (${prefs.cachedTodayCompletedHabits}/$totalHabits done).$freezeHint"

        ForegroundServiceNotificationManager.postStreakNotification(
            context = appCtx,
            title = streakText,
            body = body
        )
    }

    fun postScheduleTransitionNotification(
        context: Context,
        slot: ResolvedScheduleSlot,
        prefs: DevicePreferences,
        isTestPreview: Boolean = false
    ) {
        ForegroundServiceNotificationManager.postScheduleTransitionNotification(
            context = context,
            slot = slot,
            prefs = prefs,
            isTestPreview = isTestPreview
        )
    }

    fun scheduleNextBoundaryAlarm(
        context: Context,
        windows: List<LocalScheduleWindow>,
        nowCal: Calendar = Calendar.getInstance()
    ) {
        if (windows.isEmpty()) {
            cancelNextBoundaryAlarm(context)
            return
        }

        val boundaries = windows
            .flatMap { listOf(parseMinutes(it.startTime), parseMinutes(it.endTime)) }
            .filter { it in 0 until 1440 }
            .distinct()
            .sorted()

        if (boundaries.isEmpty()) return

        val nowMins = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE)
        val nextToday = boundaries.firstOrNull { it > nowMins }

        val targetCal = Calendar.getInstance().apply {
            timeInMillis = nowCal.timeInMillis
            set(Calendar.SECOND, 2) // 2s past the minute so minute-comparison is cleanly inside new slot
            set(Calendar.MILLISECOND, 0)
            if (nextToday != null) {
                set(Calendar.HOUR_OF_DAY, nextToday / 60)
                set(Calendar.MINUTE, nextToday % 60)
            } else {
                add(Calendar.DAY_OF_YEAR, 1)
                val firstTomorrow = boundaries.first()
                set(Calendar.HOUR_OF_DAY, firstTomorrow / 60)
                set(Calendar.MINUTE, firstTomorrow % 60)
            }
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = buildBoundaryPendingIntent(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetCal.timeInMillis, pi)
        } else {
            alarmManager.set(AlarmManager.RTC_WAKEUP, targetCal.timeInMillis, pi)
        }
    }

    fun cancelNextBoundaryAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(buildBoundaryPendingIntent(context))
    }

    private fun buildBoundaryPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ScheduleTransitionReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            REQ_NEXT_BOUNDARY_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

class ScheduleTransitionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = DevicePreferencesRepository(context).getSnapshot()
                ShieldRuntimeBridge.ensureInitialized(context)

                val slot = ScheduleTransitionMonitor.checkTransitionAndScheduleNext(
                    context = context,
                    prefs = prefs,
                    fromBoundaryAlarm = true
                )

                val active = slot.activeBlock
                val isStudyOrNoScreen = active != null &&
                    (active.blockType == "study" || active.blockType == "noscreen")
                ShieldRuntimeBridge.updateActiveScheduleBlock(
                    isStudyOrNoScreen = isStudyOrNoScreen,
                    blockTitle = active?.title.orEmpty()
                )

                if (prefs.keepAliveEnabled && !AspectKeepAliveService.isRunning.value) {
                    AspectKeepAliveService.start(context)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
