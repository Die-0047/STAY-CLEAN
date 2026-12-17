package com.example.discipline

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.parseMinutes
import com.example.reminders.ReminderChannels
import com.example.shield.ShieldPreferencesRepository
import com.example.shield.UsageStatsHelper
import com.example.timer.FocusTimerController
import com.example.timer.TimerPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.random.Random

/**
 * Schedules randomized, non-predictable AI discipline check-ins during configured waking hours.
 */
object DisciplineCheckScheduler {

    private const val REQ_RANDOM_CHECKIN = 9401
    private const val NOTIF_CHECKIN_ID = 9402
    const val ACTION_TRIGGER_CHECKIN = "com.example.discipline.ACTION_TRIGGER_CHECKIN"
    const val ACTION_QUICK_RESPONSE = "com.example.discipline.ACTION_QUICK_RESPONSE"
    const val EXTRA_RESPONSE_ID = "extra_response_id"

    suspend fun scheduleNextRandomCheck(context: Context, forceReschedule: Boolean = false) {
        val appCtx = context.applicationContext
        val repo = DisciplineRepository(appCtx)
        val config = repo.getConfigSnapshot()
        val shield = ShieldPreferencesRepository(appCtx).getSnapshot()

        val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = buildTriggerPendingIntent(appCtx)

        if (shield.masterAppDisabled || !config.randomCheckInEnabled) {
            alarmManager.cancel(pi)
            repo.saveNextCheckInSchedule(0L)
            return
        }

        val nowMs = System.currentTimeMillis()
        if (!forceReschedule && config.nextCheckInAtMs > nowMs + 60_000L) {
            return
        }

        // Randomized 38..92 minute interval scaled by adaptive multiplier
        val baseMin = Random.nextInt(38, 93)
        val jitteredMin = (baseMin * config.adaptiveIntervalMultiplier).toInt().coerceIn(25, 120)
        var targetCal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            add(Calendar.MINUTE, jitteredMin)
            add(Calendar.SECOND, Random.nextInt(5, 55))
        }

        if (!isWithinWakingWindow(config.wakingStartHHmm, config.wakingEndHHmm, targetCal)) {
            // Advance cleanly to next waking window start + random 15..50 minute jitter
            val startMin = parseMinutes(config.wakingStartHHmm)
            val startH = startMin / 60
            val startM = startMin % 60
            targetCal = Calendar.getInstance().apply {
                timeInMillis = nowMs
                set(Calendar.HOUR_OF_DAY, startH)
                set(Calendar.MINUTE, startM)
                set(Calendar.SECOND, 0)
                if (timeInMillis <= nowMs) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
                add(Calendar.MINUTE, Random.nextInt(15, 51))
            }
        }

        val targetMs = targetCal.timeInMillis
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetMs, pi)
        } else {
            alarmManager.set(AlarmManager.RTC_WAKEUP, targetMs, pi)
        }
        repo.saveNextCheckInSchedule(targetMs)
    }

    fun postDisciplineCheckNotification(
        context: Context,
        insight: RecentBehaviorInsight
    ) {
        if (!UsageStatsHelper.hasNotificationPermission(context)) return
        ReminderChannels.ensureCreated(context)

        val openDialogIntent = PendingIntent.getActivity(
            context,
            NOTIF_CHECKIN_ID,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_TAB, DisciplineRuntimeBus.PROMPT_CHECK_IN)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val studyingAction = PendingIntent.getBroadcast(
            context,
            9410,
            Intent(context, DisciplineCheckReceiver::class.java).apply {
                action = ACTION_QUICK_RESPONSE
                putExtra(EXTRA_RESPONSE_ID, CheckInResponse.STUDYING.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val wastingAction = PendingIntent.getBroadcast(
            context,
            9411,
            Intent(context, DisciplineCheckReceiver::class.java).apply {
                action = ACTION_QUICK_RESPONSE
                putExtra(EXTRA_RESPONSE_ID, CheckInResponse.WASTING_TIME.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val bodyText = buildString {
            append(insight.summaryNote)
            append(" — Tap to log what you're doing (+XP, zero judgment).")
        }

        val notification = NotificationCompat.Builder(context, ReminderChannels.CHANNEL_DISCIPLINE_CHECK)
            .setSmallIcon(R.drawable.ic_stat_aspect)
            .setContentTitle("DISCIPLINE CHECK: What are you doing right now?")
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openDialogIntent)
            .addAction(0, "Studying", studyingAction)
            .addAction(0, "Just wasting time", wastingAction)
            .addAction(0, "Choose...", openDialogIntent)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_CHECKIN_ID, notification)
    }

    fun dismissCheckNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIF_CHECKIN_ID)
    }

    private fun buildTriggerPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, DisciplineCheckReceiver::class.java).apply {
            action = ACTION_TRIGGER_CHECKIN
        }
        return PendingIntent.getBroadcast(
            context,
            REQ_RANDOM_CHECKIN,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

class DisciplineCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = DisciplineRepository(context)
                val shield = ShieldPreferencesRepository(context).getSnapshot()
                if (intent.action == DisciplineCheckScheduler.ACTION_QUICK_RESPONSE) {
                    val responseId = intent.getStringExtra(DisciplineCheckScheduler.EXTRA_RESPONSE_ID)
                    val response = CheckInResponse.fromId(responseId)
                    val insight = UsageStatsHelper.analyzeRecentBehavior(context, shield.guardedAppPackages)
                    repo.recordDisciplineCheckResponse(
                        response = response,
                        foregroundLabel = insight.topRecentLabel,
                        switchesLast5Min = insight.switchesLast5Min
                    )
                    DisciplineCheckScheduler.dismissCheckNotification(context)
                    if (!response.productive) {
                        DisciplineRuntimeBus.requestPrompt(DisciplineRuntimeBus.PROMPT_URGE_RESET)
                    }
                    DisciplineCheckScheduler.scheduleNextRandomCheck(context, forceReschedule = true)
                    return@launch
                }

                val discConfig = repo.getConfigSnapshot()
                if (shield.masterAppDisabled || !discConfig.randomCheckInEnabled) return@launch

                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                val interactive = pm?.isInteractive ?: true
                val timerRunningWork = FocusTimerController.state.value.let {
                    it.running && it.phase == TimerPhase.WORK
                }
                val inCall = TimeWasteDetector.isCallActive(context)
                val wakingNow = isWithinWakingWindow(discConfig.wakingStartHHmm, discConfig.wakingEndHHmm)

                if (interactive && !inCall && !timerRunningWork && wakingNow) {
                    val insight = UsageStatsHelper.analyzeRecentBehavior(context, shield.guardedAppPackages)
                    val fgPkg = insight.topRecentPackage
                    if (fgPkg !in ESSENTIAL_SYSTEM_PACKAGES) {
                        DisciplineCheckScheduler.postDisciplineCheckNotification(context, insight)
                        repo.saveNextCheckInSchedule(0L, sentNowMs = System.currentTimeMillis())
                    }
                }
                DisciplineCheckScheduler.scheduleNextRandomCheck(context, forceReschedule = true)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
