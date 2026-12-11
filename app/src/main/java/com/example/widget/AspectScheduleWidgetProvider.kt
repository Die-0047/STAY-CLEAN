package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.DevicePreferencesRepository
import com.example.data.daysUntilIsoDate
import com.example.data.format12h
import com.example.data.parseMinutes
import com.example.shield.PauseOverlayController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Live Schedule & Exam Countdown Home Screen Widget.
 * Displays the current NOW schedule block, minutes remaining, next block,
 * days left until target exam date, and active streak with 1-tap Focus Timer launch.
 */
class AspectScheduleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateWidgetsInternal(context, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_WIDGET_REFRESH) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val manager = AppWidgetManager.getInstance(context)
                    val ids = manager.getAppWidgetIds(
                        ComponentName(context, AspectScheduleWidgetProvider::class.java)
                    )
                    if (ids.isNotEmpty()) {
                        updateWidgetsInternal(context, manager, ids)
                    }
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    companion object {
        const val ACTION_WIDGET_REFRESH = "com.example.widget.ACTION_WIDGET_REFRESH"

        fun requestUpdateAll(context: Context) {
            val appCtx = context.applicationContext
            val manager = AppWidgetManager.getInstance(appCtx)
            val ids = manager.getAppWidgetIds(
                ComponentName(appCtx, AspectScheduleWidgetProvider::class.java)
            )
            if (ids.isEmpty()) return
            CoroutineScope(Dispatchers.IO).launch {
                updateWidgetsInternal(appCtx, manager, ids)
            }
        }

        private suspend fun updateWidgetsInternal(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val prefs = DevicePreferencesRepository(context).getSnapshot()
            val cal = Calendar.getInstance()
            val nowMins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            val windows = prefs.cachedAllScheduleWindows.sortedBy { parseMinutes(it.startTime) }

            val activeIdx = windows.indexOfFirst { w ->
                nowMins in parseMinutes(w.startTime) until parseMinutes(w.endTime)
            }

            val timeRangeText: String
            val activeTitle: String
            val remainingText: String
            val nextText: String

            if (activeIdx != -1) {
                val active = windows[activeIdx]
                val rem = (parseMinutes(active.endTime) - nowMins).coerceAtLeast(1)
                val next = windows.getOrNull(activeIdx + 1)
                timeRangeText = "${format12h(active.startTime)} \u2013 ${format12h(active.endTime)}"
                activeTitle = active.title
                remainingText = "${rem}m"
                nextText = next?.let { "Next: ${format12h(it.startTime)} \u2014 ${it.title}" }
                    ?: "Final block of the day"
            } else {
                val upcoming = windows.firstOrNull { parseMinutes(it.startTime) > nowMins }
                if (upcoming != null) {
                    val until = (parseMinutes(upcoming.startTime) - nowMins).coerceAtLeast(1)
                    timeRangeText = "Between blocks"
                    activeTitle = "Transition / Free Time"
                    remainingText = "${until}m"
                    nextText = "Next: ${format12h(upcoming.startTime)} \u2014 ${upcoming.title}"
                } else if (windows.isEmpty()) {
                    timeRangeText = "Aspect Tracker"
                    activeTitle = "Open app to sync schedule"
                    remainingText = "--"
                    nextText = "Live study blocks appear here"
                } else {
                    timeRangeText = "After schedule"
                    activeTitle = "Rest & Sleep (<11 PM)"
                    remainingText = "Zzz"
                    nextText = "Checkboxes auto-reset at midnight"
                }
            }

            val daysLeft = daysUntilIsoDate(prefs.cachedCountdownDateIso)
            val countdownLabel = "${daysLeft}d to ${prefs.cachedCountdownTitle}"
            val streakLabel = "${prefs.cachedStreakCount}d streak"

            val openAppPi = PendingIntent.getActivity(
                context,
                6201,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val openTimerPi = PendingIntent.getActivity(
                context,
                6202,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(MainActivity.EXTRA_OPEN_TAB, PauseOverlayController.DETOUR_TIMER)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val refreshPi = PendingIntent.getBroadcast(
                context,
                6203,
                Intent(context, AspectScheduleWidgetProvider::class.java).apply {
                    action = ACTION_WIDGET_REFRESH
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            appWidgetIds.forEach { widgetId ->
                val views = RemoteViews(context.packageName, R.layout.widget_aspect_schedule).apply {
                    setTextViewText(R.id.tv_widget_time_range, timeRangeText)
                    setTextViewText(R.id.tv_widget_countdown, countdownLabel)
                    setTextViewText(R.id.tv_widget_active_title, activeTitle)
                    setTextViewText(R.id.tv_widget_next_block, nextText)
                    setTextViewText(R.id.tv_widget_remaining, remainingText)
                    setTextViewText(R.id.tv_widget_streak, streakLabel)
                    setOnClickPendingIntent(R.id.widget_root, openAppPi)
                    setOnClickPendingIntent(R.id.btn_widget_timer, openTimerPi)
                    setOnClickPendingIntent(R.id.btn_widget_refresh, refreshPi)
                }
                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }
}
