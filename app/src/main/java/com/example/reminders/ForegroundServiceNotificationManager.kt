package com.example.reminders

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.DevicePreferences
import com.example.data.DevicePreferencesRepository
import com.example.data.format12h
import com.example.data.formatTimerMMSS
import com.example.data.parseMinutes
import com.example.shield.PauseOverlayController
import com.example.timer.FocusTimerState
import com.example.timer.SoundAlertPlayer
import com.example.timer.TimerPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

data class PersistentMonitorSnapshot(
    val timerState: FocusTimerState,
    val currentSlot: ResolvedScheduleSlot,
    val streakCount: Long,
    val completedHabitsToday: Int,
    val totalHabitsToday: Int = 6,
    val freezeTokens: Int,
    val shieldAutoBlockActive: Boolean,
    val scheduleAlertsEnabled: Boolean
)

/**
 * Centralized notification manager for Aspect Tracker's persistent foreground service,
 * daily schedule work-time transitions, and continuous background streak tracking.
 */
object ForegroundServiceNotificationManager {
    const val NOTIF_PERSISTENT_SERVICE_ID = 5101
    const val NOTIF_SCHEDULE_CHANGE_ID = 7410
    const val NOTIF_STREAK_UPDATE_ID = 7411

    const val ACTION_RESTORE_PERSISTENT = "com.example.reminders.ACTION_RESTORE_PERSISTENT_NOTIF"

    private const val REQ_OPEN_APP = 5101
    private const val REQ_OPEN_TIMER = 5102
    private const val REQ_OPEN_STREAK = 5103
    private const val REQ_OPEN_SCHEDULE = 5104
    private const val REQ_DELETE_RESTORE = 5105

    @Volatile
    private var lastPersistentSignature: String = ""

    fun buildBootstrapPersistentNotification(context: Context): Notification {
        val appCtx = context.applicationContext
        ReminderChannels.ensureCreated(appCtx)
        return buildPersistentNotificationInternal(
            context = appCtx,
            title = "Aspect Tracker Active",
            body = "Continuous streak tracking, schedule alarms & Focus Shield monitor armed"
        )
    }

    fun buildPersistentMonitorNotification(
        context: Context,
        snapshot: PersistentMonitorSnapshot
    ): Pair<String, Notification> {
        val appCtx = context.applicationContext
        ReminderChannels.ensureCreated(appCtx)

        val timer = snapshot.timerState
        val activeBlock = snapshot.currentSlot.activeBlock
        val nextBlock = snapshot.currentSlot.nextBlock

        val title = when {
            timer.running -> {
                val phase = if (timer.phase == TimerPhase.WORK) {
                    timer.preset.phaseLabel
                } else {
                    "Break / Recall"
                }
                "$phase \u2022 ${formatTimerMMSS(timer.secondsLeft)}"
            }
            activeBlock != null -> {
                "NOW: ${activeBlock.title} (${snapshot.currentSlot.remainingMinutes}m left)"
            }
            nextBlock != null -> {
                "Next ${format12h(nextBlock.startTime)}: ${nextBlock.title}"
            }
            else -> "Aspect Tracker Monitor Active"
        }

        val shieldTag = when {
            snapshot.shieldAutoBlockActive -> "Shield Auto-Block ON"
            timer.running && timer.phase == TimerPhase.WORK -> "Focus Shield Locked"
            else -> "Shield Armed"
        }

        val alarmTag = if (snapshot.scheduleAlertsEnabled && nextBlock != null) {
            " \u2022 Next alarm ${format12h(nextBlock.startTime)}"
        } else {
            ""
        }

        val freezeTag = if (snapshot.freezeTokens > 0) " \u2022 ${snapshot.freezeTokens}\u2744" else ""
        val totalHabits = snapshot.totalHabitsToday.coerceAtLeast(1)
        val body = "Streak ${snapshot.streakCount}d (${snapshot.completedHabitsToday}/$totalHabits$freezeTag) \u2022 $shieldTag$alarmTag"
        val signature = "$title|$body"

        val notification = buildPersistentNotificationInternal(appCtx, title, body)
        return signature to notification
    }

    fun updatePersistentIfChanged(
        context: Context,
        snapshot: PersistentMonitorSnapshot,
        force: Boolean = false
    ) {
        val (signature, notification) = buildPersistentMonitorNotification(context, snapshot)
        if (!force && signature == lastPersistentSignature) return
        lastPersistentSignature = signature
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIF_PERSISTENT_SERVICE_ID, notification)
    }

    fun resetSignature() {
        lastPersistentSignature = ""
    }

    fun postScheduleTransitionNotification(
        context: Context,
        slot: ResolvedScheduleSlot,
        prefs: DevicePreferences,
        isTestPreview: Boolean = false
    ) {
        val appCtx = context.applicationContext
        ReminderChannels.ensureCreated(appCtx)

        val active = slot.activeBlock
        val next = slot.nextBlock
        val isStudyOrNoScreen = active != null && (active.blockType == "study" || active.blockType == "noscreen")

        val title: String
        val body: String

        if (active != null) {
            val startLabel = format12h(active.startTime)
            val endLabel = format12h(active.endTime)
            val durationMin = (parseMinutes(active.endTime) - parseMinutes(active.startTime)).coerceAtLeast(1)
            val prefix = if (isTestPreview) "Preview \u2022 " else "Now Starting \u2022 "
            title = "$prefix${active.title}"
            body = when (active.blockType) {
                "study" -> "$startLabel \u2013 $endLabel (${durationMin}m). Time for focused study \u2014 Shield Auto-Block is active."
                "noscreen" -> "$startLabel \u2013 $endLabel (${durationMin}m). No-Screen block active \u2014 rest your eyes & step offline."
                else -> "$startLabel \u2013 $endLabel (${durationMin}m) is now active on your daily schedule."
            }
        } else if (next != null) {
            title = if (isTestPreview) "Preview \u2022 Schedule Transition" else "Schedule Block Complete"
            body = "Transition time (${slot.remainingMinutes}m). Next up at ${format12h(next.startTime)}: ${next.title}."
        } else {
            title = if (isTestPreview) "Preview \u2022 Daily Schedule Done" else "Daily Schedule Complete"
            body = "All scheduled blocks finished for today. Wind down calmly before 11 PM."
        }

        val openScheduleIntent = PendingIntent.getActivity(
            appCtx,
            NOTIF_SCHEDULE_CHANGE_ID,
            Intent(appCtx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_TAB, "SCHEDULE")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(appCtx, ReminderChannels.CHANNEL_SCHEDULE_TRANSITIONS)
            .setSmallIcon(R.drawable.ic_stat_aspect)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(openScheduleIntent)

        if (isStudyOrNoScreen) {
            val openTimerIntent = PendingIntent.getActivity(
                appCtx,
                NOTIF_SCHEDULE_CHANGE_ID + 1,
                Intent(appCtx, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(MainActivity.EXTRA_OPEN_TAB, PauseOverlayController.DETOUR_TIMER)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Open Focus Timer", openTimerIntent)
        }

        val manager = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIF_SCHEDULE_CHANGE_ID, builder.build())

        SoundAlertPlayer.playSound(appCtx, prefs.activeSound(), vibrate = true, strongVibration = false)
    }

    fun postStreakNotification(
        context: Context,
        title: String,
        body: String
    ) {
        val appCtx = context.applicationContext
        ReminderChannels.ensureCreated(appCtx)

        val openStreakIntent = PendingIntent.getActivity(
            appCtx,
            NOTIF_STREAK_UPDATE_ID,
            Intent(appCtx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_TAB, "STREAK")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appCtx, ReminderChannels.CHANNEL_DAILY_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_aspect)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(openStreakIntent)
            .build()

        val manager = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIF_STREAK_UPDATE_ID, notification)
    }

    private fun buildPersistentNotificationInternal(
        context: Context,
        title: String,
        body: String
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            context,
            REQ_OPEN_APP,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openTimerIntent = PendingIntent.getActivity(
            context,
            REQ_OPEN_TIMER,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_TAB, PauseOverlayController.DETOUR_TIMER)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openStreakIntent = PendingIntent.getActivity(
            context,
            REQ_OPEN_STREAK,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_TAB, "STREAK")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openScheduleIntent = PendingIntent.getActivity(
            context,
            REQ_OPEN_SCHEDULE,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_TAB, "SCHEDULE")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // On Android 14+, ongoing notifications can be dismissed by user swipe;
        // re-anchor cleanly while Keep-Alive protection remains enabled.
        val restoreDeleteIntent = PendingIntent.getBroadcast(
            context,
            REQ_DELETE_RESTORE,
            Intent(context, PersistentNotificationActionReceiver::class.java).apply {
                action = ACTION_RESTORE_PERSISTENT
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, ReminderChannels.CHANNEL_KEEP_ALIVE)
            .setSmallIcon(R.drawable.ic_stat_aspect)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openAppIntent)
            .setDeleteIntent(restoreDeleteIntent)
            .addAction(0, "Timer", openTimerIntent)
            .addAction(0, "Streak", openStreakIntent)
            .addAction(0, "Schedule", openScheduleIntent)
            .build()
    }
}

class PersistentNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ForegroundServiceNotificationManager.ACTION_RESTORE_PERSISTENT) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = DevicePreferencesRepository(context).getSnapshot()
                if (prefs.keepAliveEnabled) {
                    ForegroundServiceNotificationManager.resetSignature()
                    AspectKeepAliveService.start(context)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
