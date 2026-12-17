package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.MainActivity
import java.util.Calendar

object AlarmScheduler {

    const val ACTION_TRIGGER_ALARM = "com.example.alarm.ACTION_TRIGGER_RISE_ALARM"
    const val ACTION_BEDTIME_REMINDER = "com.example.alarm.ACTION_BEDTIME_REMINDER"

    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_SNOOZE_COUNT = "extra_snooze_count"
    const val EXTRA_TEST_MODE = "extra_test_mode"

    private const val REQ_BEDTIME = 79_001

    private fun requestCodeFor(alarmId: String): Int =
        70_000 + (alarmId.hashCode() and 0x1FFF)

    fun canScheduleExact(context: Context): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
    }

    fun syncAllAlarms(
        context: Context,
        alarms: List<RiseAlarm>,
        sleepGoal: SleepGoalConfig
    ) {
        alarms.forEach { alarm ->
            if (alarm.enabled) {
                scheduleAlarm(context, alarm)
            } else {
                cancelAlarm(context, alarm.id)
            }
        }
        if (sleepGoal.bedtimeReminderEnabled) {
            scheduleBedtimeReminder(context, sleepGoal.bedtimeHour24, sleepGoal.bedtimeMinute)
        } else {
            cancelBedtimeReminder(context)
        }
    }

    fun scheduleAlarm(context: Context, alarm: RiseAlarm) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerMs = computeNextTriggerMillis(alarm)
        val firePi = buildAlarmPendingIntent(context, alarm.id, snoozeCount = 0)
        val showPi = PendingIntent.getActivity(
            context,
            requestCodeFor(alarm.id) + 500,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_TAB, "ALARM")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (canScheduleExact(context)) {
            runCatching {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerMs, showPi), firePi)
                return
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, firePi)
        } else {
            am.set(AlarmManager.RTC_WAKEUP, triggerMs, firePi)
        }
    }

    fun scheduleSnooze(
        context: Context,
        alarmId: String,
        snoozeMinutes: Int,
        nextSnoozeCount: Int
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerMs = System.currentTimeMillis() + snoozeMinutes.coerceIn(1, 30) * 60_000L
        val pi = buildAlarmPendingIntent(context, alarmId, snoozeCount = nextSnoozeCount)
        if (canScheduleExact(context)) {
            runCatching {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
                return
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
        } else {
            am.set(AlarmManager.RTC_WAKEUP, triggerMs, pi)
        }
    }

    fun cancelAlarm(context: Context, alarmId: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(buildAlarmPendingIntent(context, alarmId, snoozeCount = 0))
    }

    fun scheduleBedtimeReminder(context: Context, hour24: Int, minute: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour24.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        val pi = buildBedtimePendingIntent(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        } else {
            am.set(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        }
    }

    fun cancelBedtimeReminder(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(buildBedtimePendingIntent(context))
    }

    fun findNextEnabledAlarm(alarms: List<RiseAlarm>, nowMs: Long = System.currentTimeMillis()): Pair<RiseAlarm, Long>? {
        return alarms
            .filter { it.enabled }
            .map { it to computeNextTriggerMillis(it, nowMs) }
            .minByOrNull { it.second }
    }

    private fun buildAlarmPendingIntent(
        context: Context,
        alarmId: String,
        snoozeCount: Int
    ): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_ALARM
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_SNOOZE_COUNT, snoozeCount)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCodeFor(alarmId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildBedtimePendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_BEDTIME_REMINDER
        }
        return PendingIntent.getBroadcast(
            context,
            REQ_BEDTIME,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
