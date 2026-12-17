package com.example.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.data.AspectTrackerRepository
import com.example.data.DevicePreferencesRepository
import com.example.data.todayIsoDate
import com.example.widget.AspectScheduleWidgetProvider
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

private const val STREAK_BG_TAG = "BackgroundStreakTracker"

/**
 * Ensures continuous streak tracking, automatic midnight rollover, Streak Freeze protection,
 * and 7-day token awards keep working reliably even when Aspect Tracker has been swiped away.
 */
object BackgroundStreakTracker {
    private const val PREFS_NAME = "aspect_bg_streak_prefs"
    private const val KEY_LAST_CHECKED_DATE = "last_rollover_checked_date"
    private const val REQ_MIDNIGHT_ROLLOVER = 7490

    suspend fun syncAndCheckMidnightRollover(context: Context, forceCheck: Boolean = false) {
        val appCtx = context.applicationContext
        val todayKey = todayIsoDate()
        val sp = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        if (!forceCheck && sp.getString(KEY_LAST_CHECKED_DATE, null) == todayKey) {
            return
        }

        val uid = Firebase.auth.currentUser?.uid ?: return
        val repo = AspectTrackerRepository(appCtx)
        val prefsRepo = DevicePreferencesRepository(appCtx)

        val tracker = runCatching { repo.fetchTrackerState(uid) }.getOrNull() ?: return
        val prefs = prefsRepo.getSnapshot()

        val totalHabits = prefs.totalHabitsCount().coerceAtLeast(1)
        val requiredCount = com.example.data.requiredHabitsForStreak(totalHabits)

        if (tracker.lastActiveDate.isNotBlank() && tracker.lastActiveDate != todayKey) {
            val doneCount = if (prefs.customHabits.isNotEmpty()) {
                maxOf(prefs.completedHabitsCount(tracker.lastActiveDate), tracker.completedHabitCount())
            } else {
                tracker.completedHabitCount()
            }
            val freezeProtected = doneCount < requiredCount &&
                tracker.streakCount > 0L &&
                prefs.autoUseStreakFreeze &&
                prefs.streakFreezeTokens > 0 &&
                prefsRepo.consumeStreakFreezeToken(todayKey)

            val nextStreak = when {
                doneCount >= requiredCount -> tracker.streakCount + 1L
                freezeProtected -> tracker.streakCount
                else -> 0L
            }

            val result = repo.updateHabitsState(
                userId = uid,
                fields = mapOf(
                    "streakCount" to nextStreak,
                    "lastActiveDate" to todayKey,
                    "waterMl" to 0L,
                    "check1Done" to false,
                    "check2Done" to false,
                    "check3Done" to false,
                    "check4Done" to false,
                    "check5Done" to false,
                    "check6Done" to false
                )
            )

            if (result.isSuccess) {
                sp.edit().putString(KEY_LAST_CHECKED_DATE, todayKey).apply()
                prefsRepo.clearAllCustomHabitChecks()

                prefsRepo.updateWidgetMirror(
                    allWindows = prefs.cachedAllScheduleWindows,
                    countdownTitle = tracker.countdownTitle,
                    countdownDateIso = tracker.countdownDateIso,
                    streakCount = nextStreak,
                    completedHabitsToday = 0,
                    totalHabitsToday = totalHabits
                )
                AspectScheduleWidgetProvider.requestUpdateAll(appCtx)

                when {
                    doneCount >= requiredCount -> {
                        val earnedFreeze = prefsRepo.awardStreakFreezeIfEligible(nextStreak)
                        val bonus = if (earnedFreeze) " You earned +1 Streak Freeze token!" else ""
                        ForegroundServiceNotificationManager.postStreakNotification(
                            context = appCtx,
                            title = "Streak Extended: $nextStreak Days!",
                            body = "Yesterday's $doneCount/$totalHabits habits locked in automatically.$bonus Ready for today's targets."
                        )
                    }
                    freezeProtected -> {
                        ForegroundServiceNotificationManager.postStreakNotification(
                            context = appCtx,
                            title = "Streak Freeze Protected Your $nextStreak-Day Streak",
                            body = "Only $doneCount/$totalHabits habits were checked yesterday, so 1 Streak Freeze token kept your streak alive."
                        )
                    }
                    else -> {
                        ForegroundServiceNotificationManager.postStreakNotification(
                            context = appCtx,
                            title = "Fresh Day — Start a New Streak!",
                            body = "Yesterday finished at $doneCount/$totalHabits habits. Hit $requiredCount/$totalHabits today to rebuild momentum."
                        )
                    }
                }
            } else {
                Log.w(STREAK_BG_TAG, "Background streak rollover update failed", result.exceptionOrNull())
            }
        } else {
            // Already on today's date; keep local mirror aligned with cloud truth
            sp.edit().putString(KEY_LAST_CHECKED_DATE, todayKey).apply()
            val todayDone = if (prefs.customHabits.isNotEmpty()) {
                prefs.completedHabitsCount(todayKey)
            } else {
                tracker.completedHabitCount()
            }
            prefsRepo.updateWidgetMirror(
                allWindows = prefs.cachedAllScheduleWindows,
                countdownTitle = tracker.countdownTitle,
                countdownDateIso = tracker.countdownDateIso,
                streakCount = tracker.streakCount,
                completedHabitsToday = todayDone,
                totalHabitsToday = totalHabits
            )
            AspectScheduleWidgetProvider.requestUpdateAll(appCtx)
        }
    }

    fun scheduleMidnightRolloverAlarm(context: Context) {
        val appCtx = context.applicationContext
        val cal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 1)
            set(Calendar.SECOND, 5)
            set(Calendar.MILLISECOND, 0)
        }

        val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            appCtx,
            REQ_MIDNIGHT_ROLLOVER,
            Intent(appCtx, MidnightStreakRolloverReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        } else {
            alarmManager.set(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        }
    }
}

class MidnightStreakRolloverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                BackgroundStreakTracker.syncAndCheckMidnightRollover(context, forceCheck = true)
                BackgroundStreakTracker.scheduleMidnightRolloverAlarm(context)

                val prefs = DevicePreferencesRepository(context).getSnapshot()
                if (prefs.scheduleTransitionAlertsEnabled) {
                    ScheduleTransitionMonitor.scheduleNextBoundaryAlarm(context, prefs.cachedAllScheduleWindows)
                }
                if (prefs.keepAliveEnabled && !AspectKeepAliveService.isRunning.value) {
                    AspectKeepAliveService.start(context)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
