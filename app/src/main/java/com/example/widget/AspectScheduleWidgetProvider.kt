package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.DevicePreferencesRepository
import com.example.data.StudyStamp
import com.example.data.StudyStampPhotoStore
import com.example.data.StudyStampRepository
import com.example.data.daysUntilIsoDate
import com.example.data.format12h
import com.example.data.parseMinutes
import com.example.data.subjectAccentHex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.min

/**
 * Live Study Stamp & Focus Home Screen Widget:
 *  - Shows your latest perforated desk Study Stamp thumbnail (rendered strictly on-device)
 *  - Displays live NOW schedule block, Board Exam countdown, and active streak flame
 *  - 1-tap "Start Focus" button immediately launches & starts the Focus Timer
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
        const val NAV_START_FOCUS_NOW = "START_FOCUS_NOW"
        const val NAV_OPEN_STAMP_BOOK = "OPEN_STAMP_BOOK"

        fun requestUpdateAll(context: Context) {
            runCatching {
                val appCtx = context.applicationContext
                val manager = AppWidgetManager.getInstance(appCtx)
                val ids = manager.getAppWidgetIds(
                    ComponentName(appCtx, AspectScheduleWidgetProvider::class.java)
                )
                if (ids.isEmpty()) return
                CoroutineScope(Dispatchers.IO).launch {
                    runCatching {
                        updateWidgetsInternal(appCtx, manager, ids)
                    }
                }
            }
        }

        private suspend fun updateWidgetsInternal(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val prefs = DevicePreferencesRepository(context).getSnapshot()
            val latestStamp = runCatching {
                StudyStampRepository(context).stampsFlow.first().firstOrNull()
            }.getOrNull()

            val stampBitmap = renderPerforatedWidgetStamp(context, latestStamp)
            val stampMeta = latestStamp?.let { "${it.subject.take(8)} \u2022 ${it.durationMinutes}m" }
                ?: "Snap Stamp"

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
            val streakLabel = "\uD83D\uDD25 ${prefs.cachedStreakCount}d streak"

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

            val startFocusPi = PendingIntent.getActivity(
                context,
                6202,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(MainActivity.EXTRA_OPEN_TAB, NAV_START_FOCUS_NOW)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val openStampBookPi = PendingIntent.getActivity(
                context,
                6204,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(MainActivity.EXTRA_OPEN_TAB, NAV_OPEN_STAMP_BOOK)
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
                    setTextViewText(R.id.tv_widget_stamp_meta, stampMeta)
                    setImageViewBitmap(R.id.iv_widget_stamp_thumb, stampBitmap)
                    setOnClickPendingIntent(R.id.widget_root, openAppPi)
                    setOnClickPendingIntent(R.id.ll_widget_stamp_box, openStampBookPi)
                    setOnClickPendingIntent(R.id.btn_widget_timer, startFocusPi)
                    setOnClickPendingIntent(R.id.btn_widget_refresh, refreshPi)
                }
                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }

        private fun renderPerforatedWidgetStamp(context: Context, stamp: StudyStamp?): Bitmap {
            val w = 168
            val h = 196
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)

            // Cream postage stamp paper
            val paperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FFFDF7")
            }
            val cardRect = RectF(6f, 6f, w - 6f, h - 6f)
            canvas.drawRoundRect(cardRect, 10f, 10f, paperPaint)

            // Perforated scalloped dots along edges
            val notchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
            }
            val notchRadius = 5f
            var x = 18f
            while (x <= w - 18f) {
                canvas.drawCircle(x, 6f, notchRadius, notchPaint)
                canvas.drawCircle(x, h - 6f, notchRadius, notchPaint)
                x += 18f
            }
            var y = 20f
            while (y <= h - 20f) {
                canvas.drawCircle(6f, y, notchRadius, notchPaint)
                canvas.drawCircle(w - 6f, y, notchRadius, notchPaint)
                y += 18f
            }

            val accentInt = if (stamp != null) {
                subjectAccentHex(stamp.subject).toInt()
            } else {
                Color.parseColor("#22D3EE")
            }

            // Inner photo frame
            val photoRect = RectF(16f, 18f, w - 16f, h - 42f)
            val photoBmp = stamp?.let {
                StudyStampPhotoStore.loadStampBitmap(context, it.photoFileName, maxDim = 220)
            }
            if (photoBmp != null && !photoBmp.isRecycled && photoBmp.width > 0 && photoBmp.height > 0) {
                val srcSize = min(photoBmp.width, photoBmp.height)
                val sx = (photoBmp.width - srcSize) / 2
                val sy = (photoBmp.height - srcSize) / 2
                canvas.drawBitmap(
                    photoBmp,
                    Rect(sx, sy, sx + srcSize, sy + srcSize),
                    photoRect,
                    Paint(Paint.FILTER_BITMAP_FLAG)
                )
            } else {
                val fallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#1E293B")
                }
                canvas.drawRoundRect(photoRect, 6f, 6f, fallbackPaint)
                val iconTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accentInt
                    textSize = 42f
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("\uD83D\uDCEE", w / 2f, photoRect.centerY() + 14f, iconTextPaint)
            }

            // Subject color accent ribbon at top of photo
            val ribbonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentInt }
            canvas.drawRect(photoRect.left, photoRect.top, photoRect.right, photoRect.top + 8f, ribbonPaint)

            // Bottom ink postmark date caption
            val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 17f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val caption = stamp?.dateIso?.takeLast(5)?.replace("-", "/") ?: "STAMP"
            canvas.drawText(caption, w / 2f, h - 18f, captionPaint)

            return out
        }
    }
}
