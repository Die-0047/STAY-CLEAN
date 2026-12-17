package com.example.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ServiceCompat
import com.example.data.DevicePreferencesRepository
import com.example.shield.ShieldRuntimeBridge
import com.example.timer.FocusTimerController
import com.example.timer.FocusTimerService
import com.example.widget.AspectScheduleWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar

private const val KEEP_ALIVE_TAG = "AspectKeepAliveService"

/**
 * Persistent foreground service managed via [ForegroundServiceNotificationManager].
 * Keeps Focus Timers, continuous Streak tracking & midnight rollovers, Focus Shield
 * auto-block monitoring, Home Screen Widget updates, and Daily Schedule work-time
 * change alarms running reliably even when Aspect Tracker is swiped away or after reboot.
 */
class AspectKeepAliveService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null

    @Volatile
    private var keepAliveRequested: Boolean = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ReminderChannels.ensureCreated(this)

        if (intent?.action == ACTION_STOP) {
            stopRequestedByUser = true
            keepAliveRequested = false
            _isRunning.value = false
            monitorJob?.cancel()
            ForegroundServiceNotificationManager.resetSignature()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        stopRequestedByUser = false
        keepAliveRequested = true
        ShieldRuntimeBridge.ensureInitialized(this)
        promoteToForeground()
        _isRunning.value = true

        // Restore any active Focus Timer if Android restarted the process after swipe-away
        FocusTimerService.restoreIfRunning(this)
        // Always ensure the midnight streak rollover alarm is armed
        BackgroundStreakTracker.scheduleMidnightRolloverAlarm(this)

        startMonitoringLoop()
        return START_STICKY
    }

    private fun startMonitoringLoop() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            val prefsRepo = DevicePreferencesRepository(applicationContext)
            var lastDailySyncStamp = ""
            var tickCounter = 0

            while (isActive) {
                try {
                    var prefs = prefsRepo.getSnapshot()
                    val masterDisabled = com.example.shield.ShieldPreferencesRepository(applicationContext)
                        .getSnapshot()
                        .masterAppDisabled
                    keepAliveRequested = prefs.keepAliveEnabled && !masterDisabled
                    if (!prefs.keepAliveEnabled || masterDisabled) {
                        if (masterDisabled && com.example.shield.AspectAdultDnsVpnService.isRunning.value) {
                            com.example.shield.AspectAdultDnsVpnService.stop(applicationContext)
                        }
                        stopRequestedByUser = true
                        _isRunning.value = false
                        ForegroundServiceNotificationManager.resetSignature()
                        ServiceCompat.stopForeground(
                            this@AspectKeepAliveService,
                            ServiceCompat.STOP_FOREGROUND_REMOVE
                        )
                        stopSelf()
                        break
                    }

                    // 1. Keep daily reminders & midnight streak rollover synced each day
                    val cal = Calendar.getInstance()
                    val dayStamp = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
                    if (lastDailySyncStamp != dayStamp) {
                        lastDailySyncStamp = dayStamp
                        DailyReminderScheduler.syncReminders(
                            context = applicationContext,
                            enable6Pm = prefs.reminder6PmEnabled,
                            enable8Pm = prefs.reminder8PmEnabled,
                            customReminders = prefs.customDailyReminders
                        )
                        BackgroundStreakTracker.scheduleMidnightRolloverAlarm(applicationContext)
                        BackgroundStreakTracker.syncAndCheckMidnightRollover(applicationContext)
                        // Re-read preferences in case midnight rollover updated streak or freeze tokens
                        prefs = prefsRepo.getSnapshot()
                    }

                    // 2. Detect daily schedule work-time transitions & notify immediately when block changes
                    val currentSlot = ScheduleTransitionMonitor.checkTransitionAndScheduleNext(
                        context = applicationContext,
                        prefs = prefs,
                        fromBoundaryAlarm = false
                    )

                    // 3. Keep Focus Shield synced with active Study / No-Screen blocks 24/7
                    val activeBlock = currentSlot.activeBlock
                    val isStudyOrNoScreen = activeBlock != null &&
                        (activeBlock.blockType == "study" || activeBlock.blockType == "noscreen")
                    ShieldRuntimeBridge.updateActiveScheduleBlock(
                        isStudyOrNoScreen = isStudyOrNoScreen,
                        blockTitle = activeBlock?.title.orEmpty()
                    )

                    // 4. Evening Streak Safeguard (alerts after 9 PM if <4/6 habits completed)
                    ScheduleTransitionMonitor.checkEveningStreakSafeguard(applicationContext, prefs)

                    // 5. Ensure any persisted Focus Timer stays alive
                    if (!FocusTimerController.state.value.running) {
                        FocusTimerService.restoreIfRunning(applicationContext)
                    }

                    // 6. Update persistent foreground notification via centralized manager
                    val snapshot = PersistentMonitorSnapshot(
                        timerState = FocusTimerController.state.value,
                        currentSlot = currentSlot,
                        streakCount = prefs.cachedStreakCount,
                        completedHabitsToday = prefs.cachedTodayCompletedHabits,
                        totalHabitsToday = prefs.cachedTodayTotalHabits.coerceAtLeast(1),
                        freezeTokens = prefs.streakFreezeTokens,
                        shieldAutoBlockActive = isStudyOrNoScreen,
                        scheduleAlertsEnabled = prefs.scheduleTransitionAlertsEnabled
                    )
                    ForegroundServiceNotificationManager.updatePersistentIfChanged(
                        context = applicationContext,
                        snapshot = snapshot
                    )

                    // 7. Keep Home Screen Widget fresh every ~30s (every 2nd tick)
                    if (tickCounter % 2 == 0) {
                        AspectScheduleWidgetProvider.requestUpdateAll(applicationContext)
                    }

                    // 8. Intelligent 10-Min Time-Waste Detector & Random Check-In Sync
                    val shieldRepo = com.example.shield.ShieldPreferencesRepository(applicationContext)
                    val shieldCfg = shieldRepo.getSnapshot()
                    val discRepo = com.example.discipline.DisciplineRepository(applicationContext)
                    com.example.discipline.TimeWasteDetector.evaluateTick(
                        context = applicationContext,
                        shieldConfig = shieldCfg,
                        disciplineRepo = discRepo
                    )
                    if (tickCounter == 0 || tickCounter % 8 == 0) {
                        com.example.discipline.DisciplineCheckScheduler.scheduleNextRandomCheck(applicationContext)
                    }
                    tickCounter++
                } catch (e: Exception) {
                    Log.w(KEEP_ALIVE_TAG, "Monitor tick error", e)
                }

                delay(15_000L)
            }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // When user swipes Aspect Tracker out of Recents, schedule an immediate clean restart
        // so timers, continuous streak tracking, schedule alarms, and Shield continue uninterrupted.
        if (keepAliveRequested && !stopRequestedByUser) {
            scheduleRestartBroadcast(applicationContext, delayMs = 1_500L)
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        _isRunning.value = false
        monitorJob?.cancel()
        serviceScope.cancel()
        if (keepAliveRequested && !stopRequestedByUser) {
            scheduleRestartBroadcast(applicationContext, delayMs = 2_000L)
        }
        super.onDestroy()
    }

    private fun promoteToForeground() {
        val notification = ForegroundServiceNotificationManager.buildBootstrapPersistentNotification(this)
        ForegroundServiceNotificationManager.resetSignature()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                ForegroundServiceNotificationManager.NOTIF_PERSISTENT_SERVICE_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(ForegroundServiceNotificationManager.NOTIF_PERSISTENT_SERVICE_ID, notification)
        }
    }

    companion object {
        const val ACTION_START = "com.example.reminders.ACTION_KEEP_ALIVE_START"
        const val ACTION_STOP = "com.example.reminders.ACTION_KEEP_ALIVE_STOP"

        private const val REQ_RESTART_BROADCAST = 5109

        @Volatile
        private var stopRequestedByUser: Boolean = false

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context): Boolean {
            stopRequestedByUser = false
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, AspectKeepAliveService::class.java).apply {
                action = ACTION_START
            }
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appCtx.startForegroundService(intent)
                } else {
                    appCtx.startService(intent)
                }
                true
            } catch (t: Throwable) {
                Log.w(KEEP_ALIVE_TAG, "Unable to start keep-alive FGS right now", t)
                false
            }
        }

        fun stop(context: Context) {
            stopRequestedByUser = true
            val appCtx = context.applicationContext
            cancelScheduledRestart(appCtx)
            ForegroundServiceNotificationManager.resetSignature()
            try {
                appCtx.stopService(Intent(appCtx, AspectKeepAliveService::class.java))
            } catch (_: Throwable) {
                // Ignore if already stopped
            }
            _isRunning.value = false
        }

        fun scheduleRestartBroadcast(context: Context, delayMs: Long = 1_500L) {
            val appCtx = context.applicationContext
            val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = buildRestartPendingIntent(appCtx)
            val triggerAt = SystemClock.elapsedRealtime() + delayMs
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
            } else {
                alarmManager.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
            }
        }

        private fun cancelScheduledRestart(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmManager.cancel(buildRestartPendingIntent(context))
        }

        private fun buildRestartPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, KeepAliveRestartReceiver::class.java)
            return PendingIntent.getBroadcast(
                context,
                REQ_RESTART_BROADCAST,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}

class KeepAliveRestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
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
                    ScheduleTransitionMonitor.scheduleNextBoundaryAlarm(
                        context,
                        prefs.cachedAllScheduleWindows
                    )
                }
                if (prefs.keepAliveEnabled) {
                    AspectKeepAliveService.start(context)
                }
                FocusTimerService.restoreIfRunning(context)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
