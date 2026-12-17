package com.example.timer

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.data.DevicePreferencesRepository
import com.example.data.TimerPreset
import com.example.data.formatTimerMMSS
import com.example.reminders.AspectKeepAliveService
import com.example.reminders.ReminderChannels
import com.example.shield.PauseOverlayController
import com.example.shield.ShieldRuntimeBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Persists active Focus Timer deadline to SharedPreferences so an active countdown
 * survives swipe-away, process death, and device restart cleanly.
 */
object FocusTimerPersistence {
    private const val PREFS_NAME = "aspect_focus_timer_state"
    private const val KEY_RUNNING = "running"
    private const val KEY_PRESET_ID = "preset_id"
    private const val KEY_PHASE = "phase"
    private const val KEY_PHASE_END_WALL_MS = "phase_end_wall_ms"
    private const val KEY_TOTAL_PHASE_SEC = "total_phase_sec"
    private const val KEY_EYE_REST = "eye_rest"
    private const val KEY_CUSTOM_LABEL = "custom_label"

    data class PersistedTimer(
        val preset: TimerPreset,
        val phase: TimerPhase,
        val phaseEndWallMs: Long,
        val totalPhaseSeconds: Int,
        val eyeRestEnabled: Boolean,
        val customSessionLabel: String?
    )

    fun saveRunning(
        context: Context,
        state: FocusTimerState,
        phaseEndWallMs: Long
    ) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_RUNNING, true)
            .putString(KEY_PRESET_ID, state.preset.id)
            .putString(KEY_PHASE, state.phase.name)
            .putLong(KEY_PHASE_END_WALL_MS, phaseEndWallMs)
            .putInt(KEY_TOTAL_PHASE_SEC, state.totalPhaseSeconds)
            .putBoolean(KEY_EYE_REST, state.eyeRestEnabled)
            .apply {
                if (state.customSessionLabel != null) {
                    putString(KEY_CUSTOM_LABEL, state.customSessionLabel)
                } else {
                    remove(KEY_CUSTOM_LABEL)
                }
            }
            .apply()
    }

    fun clearRunning(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_RUNNING, false)
            .remove(KEY_PHASE_END_WALL_MS)
            .remove(KEY_CUSTOM_LABEL)
            .apply()
    }

    fun loadRunning(context: Context): PersistedTimer? {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!sp.getBoolean(KEY_RUNNING, false)) return null
        val endMs = sp.getLong(KEY_PHASE_END_WALL_MS, 0L)
        if (endMs <= 0L) return null
        val preset = TimerPreset.fromId(sp.getString(KEY_PRESET_ID, TimerPreset.DEEP_FOCUS.id) ?: TimerPreset.DEEP_FOCUS.id)
        val phaseName = sp.getString(KEY_PHASE, TimerPhase.WORK.name)
        val phase = runCatching { TimerPhase.valueOf(phaseName ?: TimerPhase.WORK.name) }.getOrDefault(TimerPhase.WORK)
        val total = sp.getInt(KEY_TOTAL_PHASE_SEC, preset.workSeconds).coerceAtLeast(1)
        val eyeRest = sp.getBoolean(KEY_EYE_REST, true)
        val customLabel = sp.getString(KEY_CUSTOM_LABEL, null)?.takeIf { it.isNotBlank() }
        return PersistedTimer(preset, phase, endMs, total, eyeRest, customLabel)
    }
}

class FocusTimerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickJob: Job? = null
    private var phaseEndRealtimeMs: Long = 0L
    private var studySecondsAccumulated: Int = 0
    private var lastEyePingMark: Int = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ReminderChannels.ensureCreated(this)

        when (intent?.action) {
            ACTION_START_OR_RESUME -> {
                val eyeRest = intent.getBooleanExtra(EXTRA_EYE_REST, FocusTimerController.state.value.eyeRestEnabled)
                FocusTimerController.updateState { it.copy(eyeRestEnabled = eyeRest) }
                startOrResumeTimer()
                return START_STICKY
            }
            ACTION_RESTORE_IF_RUNNING, null -> {
                val restored = restorePersistedTimerIfAny()
                return if (restored) START_STICKY else {
                    stopSelf()
                    START_NOT_STICKY
                }
            }
            ACTION_PAUSE -> {
                pauseTimer()
                return START_NOT_STICKY
            }
            ACTION_RESET -> {
                val presetId = intent.getStringExtra(EXTRA_PRESET_ID)
                val preset = presetId?.let { TimerPreset.fromId(it) } ?: FocusTimerController.state.value.preset
                resetTimer(preset)
                return START_NOT_STICKY
            }
            ACTION_SET_EYE_REST -> {
                val enabled = intent.getBooleanExtra(EXTRA_EYE_REST, true)
                FocusTimerController.updateState { it.copy(eyeRestEnabled = enabled) }
                return if (FocusTimerController.state.value.running) START_STICKY else START_NOT_STICKY
            }
            ACTION_STOP_SOUND -> {
                SoundAlertPlayer.stop()
                return if (FocusTimerController.state.value.running) START_STICKY else START_NOT_STICKY
            }
        }
        return if (FocusTimerController.state.value.running) START_STICKY else START_NOT_STICKY
    }

    private fun restorePersistedTimerIfAny(): Boolean {
        if (FocusTimerController.state.value.running && tickJob?.isActive == true) {
            promoteToForeground(FocusTimerController.state.value)
            return true
        }
        val persisted = FocusTimerPersistence.loadRunning(this) ?: return false
        val remainingMs = persisted.phaseEndWallMs - System.currentTimeMillis()
        val remainingSec = ((remainingMs + 999L) / 1000L).toInt().coerceAtLeast(0)

        val restoredEndRealtime = if (remainingSec > 0) {
            SystemClock.elapsedRealtime() + remainingMs
        } else {
            0L
        }
        val restoredState = FocusTimerState(
            preset = persisted.preset,
            phase = persisted.phase,
            secondsLeft = remainingSec,
            totalPhaseSeconds = persisted.totalPhaseSeconds,
            running = true,
            eyeRestEnabled = persisted.eyeRestEnabled,
            endElapsedRealtimeMs = restoredEndRealtime,
            customSessionLabel = persisted.customSessionLabel
        )
        FocusTimerController.updateState { restoredState }
        promoteToForeground(restoredState)

        if (remainingSec <= 0) {
            serviceScope.launch { handlePhaseFinished(restoredState) }
        } else {
            phaseEndRealtimeMs = restoredEndRealtime
            ShieldRuntimeBridge.updateFocusTimerStatus(
                isWorkRunning = restoredState.phase == TimerPhase.WORK,
                label = restoredState.activeTitle
            )
            startTickLoop()
        }
        return true
    }

    private fun startOrResumeTimer() {
        val current = FocusTimerController.state.value
        val remaining = if (current.secondsLeft <= 0) current.preset.workSeconds else current.secondsLeft
        val total = if (current.secondsLeft <= 0) current.preset.workSeconds else current.totalPhaseSeconds

        phaseEndRealtimeMs = SystemClock.elapsedRealtime() + remaining * 1000L
        val phaseEndWallMs = System.currentTimeMillis() + remaining * 1000L

        FocusTimerController.updateState {
            it.copy(
                secondsLeft = remaining,
                totalPhaseSeconds = total,
                running = true,
                endElapsedRealtimeMs = phaseEndRealtimeMs
            )
        }

        val started = FocusTimerController.state.value
        FocusTimerPersistence.saveRunning(this, started, phaseEndWallMs)
        ShieldRuntimeBridge.updateFocusTimerStatus(
            isWorkRunning = started.running && started.phase == TimerPhase.WORK,
            label = started.activeTitle
        )
        SoundAlertPlayer.playStartCue(this)
        promoteToForeground(started)

        // Start user-selected Ambient Focus Soundscape during WORK blocks
        serviceScope.launch {
            val prefs = DevicePreferencesRepository(this@FocusTimerService).getSnapshot()
            val scape = AmbientSoundscape.fromId(prefs.ambientSoundscapeId)
            if (started.phase == TimerPhase.WORK && scape != AmbientSoundscape.OFF) {
                AmbientSoundscapePlayer.start(scape, volume = prefs.ambientVolume)
            } else {
                AmbientSoundscapePlayer.stop()
            }
        }

        startTickLoop()
    }

    private fun startTickLoop() {
        tickJob?.cancel()
        tickJob = serviceScope.launch {
            while (true) {
                delay(500L)
                val st = FocusTimerController.state.value
                if (!st.running) break

                val msLeft = phaseEndRealtimeMs - SystemClock.elapsedRealtime()
                val secLeft = ((msLeft + 999L) / 1000L).toInt().coerceAtLeast(0)

                if (secLeft != st.secondsLeft) {
                    val delta = (st.secondsLeft - secLeft).coerceAtLeast(0)
                    if (st.eyeRestEnabled && st.phase == TimerPhase.WORK && st.preset != TimerPreset.WORKOUT) {
                        studySecondsAccumulated += delta
                        val eyeInterval = 25 * 60
                        val currentMark = studySecondsAccumulated / eyeInterval
                        if (currentMark > lastEyePingMark) {
                            lastEyePingMark = currentMark
                            triggerEyeRestPing()
                        }
                    }

                    if (secLeft <= 0) {
                        handlePhaseFinished(st)
                    } else {
                        val updated = st.copy(secondsLeft = secLeft)
                        FocusTimerController.updateState { updated }
                        updateOngoingNotification(updated)
                    }
                }
            }
        }
    }

    private suspend fun handlePhaseFinished(current: FocusTimerState) {
        AmbientSoundscapePlayer.stop()
        val prefs = DevicePreferencesRepository(this).getSnapshot()
        val selectedSound = prefs.activeSound()

        val completedWorkMinutes = (current.totalPhaseSeconds / 60).coerceAtLeast(1)

        if (current.phase == TimerPhase.WORK) {
            runCatching {
                com.example.discipline.DisciplineRepository(this)
                    .recordFocusSessionCompleted(completedWorkMinutes)
            }
        }

        if (current.phase == TimerPhase.WORK && current.preset.restSeconds > 0) {
            SoundAlertPlayer.playSound(this, selectedSound, vibrate = true, strongVibration = true)
            postCompletionNotification(
                title = "Focus Complete — Break / Blind Recall",
                body = "${current.activeTitle} finished! Switching to ${current.preset.restSeconds / 60}m recovery."
            )
            FocusTimerController.emitEvent(
                "Focus block complete! Switch to Break / Blind Recall.",
                accentAmber = true
            )
            FocusTimerController.emitWorkSessionCompleted(
                durationMinutes = completedWorkMinutes,
                presetLabel = current.activeTitle
            )

            val restSec = current.preset.restSeconds
            phaseEndRealtimeMs = SystemClock.elapsedRealtime() + restSec * 1000L
            val nextState = current.copy(
                phase = TimerPhase.REST,
                secondsLeft = restSec,
                totalPhaseSeconds = restSec,
                running = true,
                endElapsedRealtimeMs = phaseEndRealtimeMs
            )
            FocusTimerController.updateState { nextState }
            FocusTimerPersistence.saveRunning(this, nextState, System.currentTimeMillis() + restSec * 1000L)
            ShieldRuntimeBridge.updateFocusTimerStatus(isWorkRunning = false, label = "")
            updateOngoingNotification(nextState)
            startTickLoop()
        } else {
            tickJob?.cancel()
            FocusTimerPersistence.clearRunning(this)
            SoundAlertPlayer.playSound(this, selectedSound, vibrate = true, strongVibration = true)
            postCompletionNotification(
                title = "Aspect Tracker — Session Complete!",
                body = "${current.activeTitle} is done. Great discipline!"
            )
            FocusTimerController.emitEvent("Timer complete! Great session.", accentAmber = false)
            if (current.phase == TimerPhase.WORK) {
                FocusTimerController.emitWorkSessionCompleted(
                    durationMinutes = completedWorkMinutes,
                    presetLabel = current.activeTitle
                )
            }

            FocusTimerController.updateState {
                it.copy(
                    phase = TimerPhase.WORK,
                    secondsLeft = it.preset.workSeconds,
                    totalPhaseSeconds = it.preset.workSeconds,
                    running = false,
                    endElapsedRealtimeMs = 0L,
                    customSessionLabel = null
                )
            }
            ShieldRuntimeBridge.updateFocusTimerStatus(isWorkRunning = false, label = "")
            studySecondsAccumulated = 0
            lastEyePingMark = 0
            stopForegroundCompat()
            stopSelf()
        }
    }

    private fun triggerEyeRestPing() {
        SoundAlertPlayer.playStartCue(this)
        postCompletionNotification(
            title = "20-20-20 Eye Break",
            body = "Look 20 feet away for 20 seconds to keep your eyes fresh.",
            notifId = NOTIF_EYE_REST_ID
        )
        FocusTimerController.emitEvent(
            "20-20-20 Eye Break! Look 20 ft away for 20 seconds.",
            accentAmber = true
        )
    }

    private fun pauseTimer() {
        tickJob?.cancel()
        AmbientSoundscapePlayer.stop()
        FocusTimerPersistence.clearRunning(this)
        val st = FocusTimerController.state.value
        val updated = st.copy(running = false, endElapsedRealtimeMs = 0L)
        FocusTimerController.updateState { updated }
        ShieldRuntimeBridge.updateFocusTimerStatus(isWorkRunning = false, label = "")
        stopForegroundCompat()
        stopSelf()
    }

    private fun resetTimer(preset: TimerPreset) {
        tickJob?.cancel()
        AmbientSoundscapePlayer.stop()
        SoundAlertPlayer.stop()
        FocusTimerPersistence.clearRunning(this)
        studySecondsAccumulated = 0
        lastEyePingMark = 0
        FocusTimerController.updateState {
            it.copy(
                preset = preset,
                phase = TimerPhase.WORK,
                secondsLeft = preset.workSeconds,
                totalPhaseSeconds = preset.workSeconds,
                running = false,
                endElapsedRealtimeMs = 0L,
                customSessionLabel = null
            )
        }
        ShieldRuntimeBridge.updateFocusTimerStatus(isWorkRunning = false, label = "")
        stopForegroundCompat()
        stopSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (FocusTimerController.state.value.running) {
            AspectKeepAliveService.scheduleRestartBroadcast(applicationContext, delayMs = 1_500L)
        }
        super.onTaskRemoved(rootIntent)
    }

    private fun promoteToForeground(state: FocusTimerState) {
        val notification = buildOngoingNotification(state)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIF_ONGOING_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIF_ONGOING_ID, notification)
        }
    }

    private fun updateOngoingNotification(state: FocusTimerState) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIF_ONGOING_ID, buildOngoingNotification(state))
    }

    private fun buildOngoingNotification(state: FocusTimerState): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_TAB, PauseOverlayController.DETOUR_TIMER)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, FocusTimerService::class.java).apply { action = ACTION_PAUSE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val resetIntent = PendingIntent.getService(
            this,
            102,
            Intent(this, FocusTimerService::class.java).apply {
                action = ACTION_RESET
                putExtra(EXTRA_PRESET_ID, state.preset.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val phaseTitle = if (state.phase == TimerPhase.WORK) {
            state.activeTitle
        } else {
            "Break / Blind Recall"
        }

        return NotificationCompat.Builder(this, ReminderChannels.CHANNEL_TIMER_ONGOING)
            .setSmallIcon(R.drawable.ic_stat_aspect)
            .setContentTitle("$phaseTitle \u2022 ${formatTimerMMSS(state.secondsLeft)}")
            .setContentText(state.preset.subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openIntent)
            .addAction(0, "Pause", pauseIntent)
            .addAction(0, "Reset", resetIntent)
            .build()
    }

    private fun postCompletionNotification(
        title: String,
        body: String,
        notifId: Int = NOTIF_COMPLETE_ID
    ) {
        val openIntent = PendingIntent.getActivity(
            this,
            200 + notifId,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_TAB, PauseOverlayController.DETOUR_TIMER)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopSoundIntent = PendingIntent.getService(
            this,
            300 + notifId,
            Intent(this, FocusTimerService::class.java).apply { action = ACTION_STOP_SOUND },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, ReminderChannels.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_aspect)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .addAction(0, "Stop Sound", stopSoundIntent)
            .build()

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(notifId, notification)
    }

    private fun stopForegroundCompat() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        tickJob?.cancel()
        AmbientSoundscapePlayer.stop()
        ShieldRuntimeBridge.updateFocusTimerStatus(isWorkRunning = false, label = "")
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START_OR_RESUME = "com.example.timer.ACTION_START_OR_RESUME"
        const val ACTION_RESTORE_IF_RUNNING = "com.example.timer.ACTION_RESTORE_IF_RUNNING"
        const val ACTION_PAUSE = "com.example.timer.ACTION_PAUSE"
        const val ACTION_RESET = "com.example.timer.ACTION_RESET"
        const val ACTION_SET_EYE_REST = "com.example.timer.ACTION_SET_EYE_REST"
        const val ACTION_STOP_SOUND = "com.example.timer.ACTION_STOP_SOUND"
        const val EXTRA_PRESET_ID = "extra_preset_id"
        const val EXTRA_EYE_REST = "extra_eye_rest"

        private const val NOTIF_ONGOING_ID = 4101
        private const val NOTIF_COMPLETE_ID = 4102
        private const val NOTIF_EYE_REST_ID = 4103

        fun startOrResume(context: Context, eyeRestEnabled: Boolean) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_START_OR_RESUME
                putExtra(EXTRA_EYE_REST, eyeRestEnabled)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun restoreIfRunning(context: Context) {
            if (FocusTimerPersistence.loadRunning(context) == null) return
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, FocusTimerService::class.java).apply {
                action = ACTION_RESTORE_IF_RUNNING
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appCtx.startForegroundService(intent)
                } else {
                    appCtx.startService(intent)
                }
            }
        }

        fun pause(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_PAUSE
            }
            context.startService(intent)
        }

        fun reset(context: Context, preset: TimerPreset) {
            FocusTimerPersistence.clearRunning(context)
            FocusTimerController.updateState {
                it.copy(
                    preset = preset,
                    phase = TimerPhase.WORK,
                    secondsLeft = preset.workSeconds,
                    totalPhaseSeconds = preset.workSeconds,
                    running = false,
                    endElapsedRealtimeMs = 0L,
                    customSessionLabel = null
                )
            }
            SoundAlertPlayer.stop()
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_RESET
                putExtra(EXTRA_PRESET_ID, preset.id)
            }
            context.startService(intent)
        }

        /**
         * Updates the idle timer duration to a custom 5–180 minute setting from the Radial Focus Dial.
         * No-ops if a session is actively running so accidental dial touches cannot disrupt live focus.
         */
        fun setCustomDurationMinutes(minutes: Int, customLabel: String? = null) {
            val current = FocusTimerController.state.value
            if (current.running) return
            val clampedMin = minutes.coerceIn(5, 180)
            val totalSec = clampedMin * 60
            val matchedPreset = TimerPreset.entries.firstOrNull { it.workSeconds == totalSec }
                ?: current.preset
            FocusTimerController.updateState {
                it.copy(
                    preset = matchedPreset,
                    phase = TimerPhase.WORK,
                    secondsLeft = totalSec,
                    totalPhaseSeconds = totalSec,
                    running = false,
                    endElapsedRealtimeMs = 0L,
                    customSessionLabel = customLabel ?: if (matchedPreset.workSeconds == totalSec) null else "Custom ${clampedMin}m Focus"
                )
            }
        }

        /**
         * Launches a Focus session immediately for a specific duration and optional Schedule block title.
         */
        fun startScheduleFocusSession(
            context: Context,
            durationMinutes: Int,
            sessionTitle: String,
            eyeRestEnabled: Boolean
        ) {
            val clampedMin = durationMinutes.coerceIn(5, 180)
            val totalSec = clampedMin * 60
            val matchedPreset = when {
                clampedMin >= 35 -> TimerPreset.DEEP_FOCUS
                else -> TimerPreset.BLIND_RECALL
            }
            FocusTimerPersistence.clearRunning(context)
            FocusTimerController.updateState {
                it.copy(
                    preset = matchedPreset,
                    phase = TimerPhase.WORK,
                    secondsLeft = totalSec,
                    totalPhaseSeconds = totalSec,
                    running = false,
                    eyeRestEnabled = eyeRestEnabled,
                    endElapsedRealtimeMs = 0L,
                    customSessionLabel = sessionTitle.take(36)
                )
            }
            startOrResume(context, eyeRestEnabled)
        }
    }
}
