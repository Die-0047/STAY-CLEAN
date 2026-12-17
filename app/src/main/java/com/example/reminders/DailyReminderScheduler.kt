package com.example.reminders

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.CustomDailyReminder
import com.example.data.DevicePreferencesRepository
import com.example.data.format12h
import com.example.shield.ShieldRuntimeBridge
import com.example.timer.SoundAlertPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

object ReminderChannels {
    const val CHANNEL_TIMER_ONGOING = "aspect_timer_ongoing"
    const val CHANNEL_KEEP_ALIVE = "aspect_keep_alive_persistent_v2"
    const val CHANNEL_ALERTS = "aspect_focus_alerts"
    const val CHANNEL_DAILY_REMINDERS = "aspect_daily_reminders"
    const val CHANNEL_SCHEDULE_TRANSITIONS = "aspect_schedule_transitions"
    const val CHANNEL_SHIELD_ALERTS = "aspect_shield_alerts"
    const val CHANNEL_DISCIPLINE_CHECK = "aspect_discipline_checkin"
    const val CHANNEL_TIME_WASTE = "aspect_time_waste_alerts"
    const val CHANNEL_ALARM_RING = "aspect_alarm_ring_v1"

    fun ensureCreated(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val ongoing = NotificationChannel(
            CHANNEL_TIMER_ONGOING,
            "Active Focus Timer",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows your live focus countdown on the lock screen."
            setShowBadge(false)
        }

        val keepAlive = NotificationChannel(
            CHANNEL_KEEP_ALIVE,
            "Persistent Background Monitor",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Persistent status notification keeping timers, streaks, schedule alerts, and Focus Shield running reliably."
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }

        val alerts = NotificationChannel(
            CHANNEL_ALERTS,
            "Focus Complete & Eye-Rest Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "High-priority alerts when a focus block finishes or eye rest is due."
            enableVibration(true)
        }

        val daily = NotificationChannel(
            CHANNEL_DAILY_REMINDERS,
            "Daily Schedule & Custom Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Native daily notifications for 6:00 PM No-Screen Hour, 8:00 PM Workout, Streak Safeguard, and your custom reminders."
            enableVibration(true)
        }

        val scheduleTransitions = NotificationChannel(
            CHANNEL_SCHEDULE_TRANSITIONS,
            "Daily Schedule Time Changes",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifies every time your daily schedule transitions to a new study, work, or break block."
            enableVibration(true)
        }

        val shield = NotificationChannel(
            CHANNEL_SHIELD_ALERTS,
            "Focus Shield Limits & Schedules",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifies when approaching or exceeding app limits, blocking short-form feeds, or when a blocking schedule is about to end."
            enableVibration(true)
        }

        val checkIn = NotificationChannel(
            CHANNEL_DISCIPLINE_CHECK,
            "AI Discipline Check-Ins",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Randomized mindful check-ins asking what you are doing right now."
            enableVibration(true)
        }

        val timeWaste = NotificationChannel(
            CHANNEL_TIME_WASTE,
            "10-Min Time-Waste Detector",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts when continuous non-productive screen use crosses 10 minutes."
            enableVibration(true)
        }

        val alarmRing = NotificationChannel(
            CHANNEL_ALARM_RING,
            "Wake-Up Alarm Ring",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Full-screen wake-up alarm alerts with interactive dismiss missions."
            setSound(null, null)
            enableVibration(false)
        }

        manager.createNotificationChannel(ongoing)
        manager.createNotificationChannel(keepAlive)
        manager.createNotificationChannel(alerts)
        manager.createNotificationChannel(daily)
        manager.createNotificationChannel(scheduleTransitions)
        manager.createNotificationChannel(shield)
        manager.createNotificationChannel(checkIn)
        manager.createNotificationChannel(timeWaste)
        manager.createNotificationChannel(alarmRing)
    }
}

object DailyReminderScheduler {
    const val EXTRA_REMINDER_TYPE = "extra_reminder_type"
    const val EXTRA_CUSTOM_ID = "extra_custom_id"
    const val TYPE_NO_SCREEN_6PM = "no_screen_6pm"
    const val TYPE_WORKOUT_8PM = "workout_8pm"
    const val TYPE_CUSTOM = "custom_daily"

    private const val REQ_6PM = 6001
    private const val REQ_8PM = 8001

    fun customRequestCode(id: String): Int = 10_000 + (id.hashCode() and 0x7FFF)
    private fun customNotifId(id: String): Int = 20_000 + (id.hashCode() and 0x7FFF)

    fun syncReminders(
        context: Context,
        enable6Pm: Boolean,
        enable8Pm: Boolean,
        customReminders: List<CustomDailyReminder> = emptyList()
    ) {
        ReminderChannels.ensureCreated(context)
        if (enable6Pm) {
            scheduleNextDaily(context, TYPE_NO_SCREEN_6PM, 18, 0, REQ_6PM)
        } else {
            cancelReminder(context, TYPE_NO_SCREEN_6PM, REQ_6PM)
        }

        if (enable8Pm) {
            scheduleNextDaily(context, TYPE_WORKOUT_8PM, 20, 0, REQ_8PM)
        } else {
            cancelReminder(context, TYPE_WORKOUT_8PM, REQ_8PM)
        }

        customReminders.forEach { reminder ->
            val reqCode = customRequestCode(reminder.id)
            if (reminder.enabled) {
                scheduleNextDaily(
                    context = context,
                    type = TYPE_CUSTOM,
                    hour24 = reminder.hour24,
                    minute = reminder.minute,
                    requestCode = reqCode,
                    customId = reminder.id
                )
            } else {
                cancelReminder(context, TYPE_CUSTOM, reqCode, customId = reminder.id)
            }
        }
    }

    fun cancelCustomReminder(context: Context, customId: String) {
        cancelReminder(
            context = context,
            type = TYPE_CUSTOM,
            requestCode = customRequestCode(customId),
            customId = customId
        )
    }

    fun scheduleNextDaily(
        context: Context,
        type: String,
        hour24: Int,
        minute: Int,
        requestCode: Int,
        customId: String? = null
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour24.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        val pi = buildPendingIntent(context, type, requestCode, customId)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerCal.timeInMillis, pi)
        } else {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerCal.timeInMillis, pi)
        }
    }

    private fun cancelReminder(
        context: Context,
        type: String,
        requestCode: Int,
        customId: String? = null
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(buildPendingIntent(context, type, requestCode, customId))
    }

    private fun buildPendingIntent(
        context: Context,
        type: String,
        requestCode: Int,
        customId: String? = null
    ): PendingIntent {
        val intent = Intent(context, DailyReminderReceiver::class.java).apply {
            putExtra(EXTRA_REMINDER_TYPE, type)
            if (!customId.isNullOrBlank()) {
                putExtra(EXTRA_CUSTOM_ID, customId)
            }
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun postReminderNotification(context: Context, type: String) {
        val (title, body, notifId) = when (type) {
            TYPE_NO_SCREEN_6PM -> Triple(
                "6:00 PM \u2014 No-Screen Hour",
                "Rest your eyes and step offline before light revision & workout.",
                6101
            )
            else -> Triple(
                "8:00 PM \u2014 Workout & Boxing Time",
                "Start with a 7-minute knee warm-up, then boxing/strength and stretch!",
                8101
            )
        }
        postRawNotification(context, notifId, title, body)
    }

    fun postCustomReminderNotification(context: Context, reminder: CustomDailyReminder) {
        val timeLabel = format12h(reminder.time24h())
        val title = "$timeLabel \u2014 ${reminder.title}"
        val body = reminder.message.ifBlank { "Scheduled daily reminder from Aspect Tracker." }
        postRawNotification(context, customNotifId(reminder.id), title, body)
    }

    private fun postRawNotification(context: Context, notifId: Int, title: String, body: String) {
        ReminderChannels.ensureCreated(context)
        val openIntent = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, ReminderChannels.CHANNEL_DAILY_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_aspect)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(notifId, notification)
    }
}

class DailyReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val type = intent.getStringExtra(DailyReminderScheduler.EXTRA_REMINDER_TYPE) ?: return
        val customId = intent.getStringExtra(DailyReminderScheduler.EXTRA_CUSTOM_ID)
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = DevicePreferencesRepository(context).getSnapshot()
                when (type) {
                    DailyReminderScheduler.TYPE_NO_SCREEN_6PM -> {
                        if (prefs.reminder6PmEnabled) {
                            DailyReminderScheduler.postReminderNotification(context, type)
                            SoundAlertPlayer.playSound(context, prefs.activeSound(), vibrate = true, strongVibration = true)
                            DailyReminderScheduler.scheduleNextDaily(
                                context, DailyReminderScheduler.TYPE_NO_SCREEN_6PM, 18, 0, 6001
                            )
                        }
                    }

                    DailyReminderScheduler.TYPE_WORKOUT_8PM -> {
                        if (prefs.reminder8PmEnabled) {
                            DailyReminderScheduler.postReminderNotification(context, type)
                            SoundAlertPlayer.playSound(context, prefs.activeSound(), vibrate = true, strongVibration = true)
                            DailyReminderScheduler.scheduleNextDaily(
                                context, DailyReminderScheduler.TYPE_WORKOUT_8PM, 20, 0, 8001
                            )
                        }
                    }

                    DailyReminderScheduler.TYPE_CUSTOM -> {
                        val reminder = prefs.customDailyReminders.firstOrNull { it.id == customId }
                        if (reminder != null && reminder.enabled) {
                            DailyReminderScheduler.postCustomReminderNotification(context, reminder)
                            SoundAlertPlayer.playSound(context, prefs.activeSound(), vibrate = true, strongVibration = true)
                            DailyReminderScheduler.scheduleNextDaily(
                                context = context,
                                type = DailyReminderScheduler.TYPE_CUSTOM,
                                hour24 = reminder.hour24,
                                minute = reminder.minute,
                                requestCode = DailyReminderScheduler.customRequestCode(reminder.id),
                                customId = reminder.id
                            )
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val isTimeEvent = action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        val validAction = action == Intent.ACTION_BOOT_COMPLETED ||
            action == "android.intent.action.QUICKBOOT_POWERON" ||
            action == "com.htc.intent.action.QUICKBOOT_POWERON" ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            isTimeEvent
        if (!validAction) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = DevicePreferencesRepository(context).getSnapshot()
                ShieldRuntimeBridge.ensureInitialized(context)
                DailyReminderScheduler.syncReminders(
                    context = context,
                    enable6Pm = prefs.reminder6PmEnabled,
                    enable8Pm = prefs.reminder8PmEnabled,
                    customReminders = prefs.customDailyReminders
                )
                BackgroundStreakTracker.scheduleMidnightRolloverAlarm(context)
                BackgroundStreakTracker.syncAndCheckMidnightRollover(context)
                if (prefs.scheduleTransitionAlertsEnabled) {
                    ScheduleTransitionMonitor.scheduleNextBoundaryAlarm(context, prefs.cachedAllScheduleWindows)
                }
                val shouldStartKeepAlive = if (isTimeEvent) {
                    prefs.keepAliveEnabled && !AspectKeepAliveService.isRunning.value
                } else {
                    prefs.keepAliveEnabled && prefs.autoStartOnBootEnabled
                }
                if (shouldStartKeepAlive) {
                    AspectKeepAliveService.start(context)
                }
                com.example.discipline.DisciplineCheckScheduler.scheduleNextRandomCheck(context)
                val alarmStore = com.example.alarm.DeviceAlarmStore(context)
                com.example.alarm.AlarmScheduler.syncAllAlarms(
                    context = context,
                    alarms = alarmStore.getAlarmsSnapshot(),
                    sleepGoal = alarmStore.getSleepGoalSnapshot()
                )
                com.example.timer.FocusTimerService.restoreIfRunning(context)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
