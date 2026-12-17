package com.example.alarm

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.reminders.ReminderChannels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private const val NOTIF_BEDTIME_ID = 79_200

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val store = DeviceAlarmStore(context)
                when (action) {
                    AlarmScheduler.ACTION_TRIGGER_ALARM -> {
                        val alarmId = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID) ?: return@launch
                        val snoozeCount = intent.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_COUNT, 0)
                        val alarm = store.getAlarmsSnapshot().firstOrNull { it.id == alarmId }
                            ?: RiseAlarm(id = alarmId, label = "Aspect Wake Alarm")

                        if (snoozeCount == 0) {
                            if (alarm.daysOfWeek.isEmpty()) {
                                store.toggleAlarm(alarm.id, false)
                            } else {
                                AlarmScheduler.scheduleAlarm(context, alarm)
                            }
                        }

                        AlarmRingingService.startRinging(
                            context = context,
                            alarmId = alarm.id,
                            snoozeCount = snoozeCount,
                            testMode = false
                        )
                    }

                    AlarmScheduler.ACTION_BEDTIME_REMINDER -> {
                        val sleepGoal = store.getSleepGoalSnapshot()
                        postBedtimeReminderNotification(context, sleepGoal)
                        if (sleepGoal.bedtimeReminderEnabled) {
                            AlarmScheduler.scheduleBedtimeReminder(
                                context = context,
                                hour24 = sleepGoal.bedtimeHour24,
                                minute = sleepGoal.bedtimeMinute
                            )
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postBedtimeReminderNotification(context: Context, goal: SleepGoalConfig) {
        ReminderChannels.ensureCreated(context)
        val openIntent = PendingIntent.getActivity(
            context,
            NOTIF_BEDTIME_ID,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_TAB, "ALARM")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val wakeStr = formatAlarmTime12h(goal.wakeHour24, goal.wakeMinute)
        val notif = NotificationCompat.Builder(context, ReminderChannels.CHANNEL_DAILY_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_aspect)
            .setContentTitle("Wind-Down Time • Protect Tomorrow's Study")
            .setContentText("Sleep now for full REM recovery before your $wakeStr wake-up.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()

        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || nm.areNotificationsEnabled()) {
            runCatching { nm.notify(NOTIF_BEDTIME_ID, notif) }
        }
    }
}
