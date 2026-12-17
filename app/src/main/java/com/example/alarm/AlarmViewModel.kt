package com.example.alarm

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.sleep.SleepAudioState
import com.example.sleep.SleepSoundscapePlayer
import com.example.viewmodel.UiToast
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

class AlarmViewModel(appContext: Context) : ViewModel() {

    private val ctx = appContext.applicationContext
    private val store = DeviceAlarmStore(ctx)

    val alarms: StateFlow<List<RiseAlarm>> = store.alarmsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyList()
    )

    val sleepGoal: StateFlow<SleepGoalConfig> = store.sleepGoalFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SleepGoalConfig()
    )

    val wakeStats: StateFlow<AlarmWakeStats> = store.wakeStatsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AlarmWakeStats()
    )

    val sleepAudioState: StateFlow<SleepAudioState> = SleepSoundscapePlayer.state

    private val _exactAlarmAllowed = MutableStateFlow(AlarmScheduler.canScheduleExact(ctx))
    val exactAlarmAllowed: StateFlow<Boolean> = _exactAlarmAllowed.asStateFlow()

    private val _toasts = MutableSharedFlow<UiToast>(extraBufferCapacity = 8)
    val toasts: SharedFlow<UiToast> = _toasts.asSharedFlow()

    init {
        viewModelScope.launch {
            val currentAlarms = store.alarmsFlow.first()
            val currentGoal = store.sleepGoalFlow.first()
            AlarmScheduler.syncAllAlarms(ctx, currentAlarms, currentGoal)
        }
    }

    fun refreshExactAlarmPermission() {
        _exactAlarmAllowed.value = AlarmScheduler.canScheduleExact(ctx)
    }

    fun saveAlarm(alarm: RiseAlarm) {
        viewModelScope.launch {
            val updated = store.upsertAlarm(alarm)
            val goal = store.getSleepGoalSnapshot()
            AlarmScheduler.syncAllAlarms(ctx, updated, goal)
            val statusMsg = if (alarm.enabled) {
                val nextMs = computeNextTriggerMillis(alarm)
                "Alarm set for ${formatAlarmTime12h(alarm.hour24, alarm.minute)} (in ${formatTimeUntilAlarm(nextMs)})"
            } else {
                "Alarm saved (paused)"
            }
            _toasts.tryEmit(UiToast(statusMsg))
        }
    }

    fun toggleAlarm(alarmId: String, enabled: Boolean) {
        viewModelScope.launch {
            val updated = store.toggleAlarm(alarmId, enabled)
            val goal = store.getSleepGoalSnapshot()
            AlarmScheduler.syncAllAlarms(ctx, updated, goal)
            val toggled = updated.firstOrNull { it.id == alarmId }
            if (toggled != null && enabled) {
                val nextMs = computeNextTriggerMillis(toggled)
                _toasts.tryEmit(
                    UiToast("Armed ${formatAlarmTime12h(toggled.hour24, toggled.minute)} • rings in ${formatTimeUntilAlarm(nextMs)}")
                )
            }
        }
    }

    fun deleteAlarm(alarmId: String) {
        viewModelScope.launch {
            AlarmScheduler.cancelAlarm(ctx, alarmId)
            val updated = store.deleteAlarm(alarmId)
            val goal = store.getSleepGoalSnapshot()
            AlarmScheduler.syncAllAlarms(ctx, updated, goal)
            _toasts.tryEmit(UiToast("Alarm removed"))
        }
    }

    fun scheduleQuickPowerNap(minutes: Int = 20) {
        viewModelScope.launch {
            val cal = Calendar.getInstance().apply {
                add(Calendar.MINUTE, minutes.coerceIn(5, 90))
            }
            val napAlarm = RiseAlarm(
                id = "alm_power_nap",
                hour24 = cal.get(Calendar.HOUR_OF_DAY),
                minute = cal.get(Calendar.MINUTE),
                label = "${minutes}m Power Nap",
                enabled = true,
                daysOfWeek = emptySet(),
                missionType = WakeMissionType.SHAKE_STEPS,
                difficulty = MissionDifficulty.EASY,
                gentleRampSeconds = 15,
                vibrate = true,
                snoozeLimit = 0,
                snoozeMinutes = 5,
                soundId = "focus_chime"
            )
            val updated = store.upsertAlarm(napAlarm)
            val goal = store.getSleepGoalSnapshot()
            AlarmScheduler.syncAllAlarms(ctx, updated, goal)
            _toasts.tryEmit(
                UiToast("Power Nap armed for ${formatAlarmTime12h(napAlarm.hour24, napAlarm.minute)}!")
            )
        }
    }

    fun testAlarmMission(alarm: RiseAlarm) {
        viewModelScope.launch {
            store.upsertAlarm(alarm)
            AlarmRingingService.startRinging(
                context = ctx,
                alarmId = alarm.id,
                snoozeCount = 0,
                testMode = true
            )
        }
    }

    fun updateSleepGoal(config: SleepGoalConfig, showToast: Boolean = false, toastMessage: String = "Sleep plan updated") {
        viewModelScope.launch {
            store.updateSleepGoal(config)
            val updatedAlarms = store.getAlarmsSnapshot()
            AlarmScheduler.syncAllAlarms(ctx, updatedAlarms, config)
            if (showToast) {
                _toasts.tryEmit(UiToast(toastMessage))
            }
        }
    }

    fun startSleepSound(trackId: String, timerMinutes: Int) {
        viewModelScope.launch {
            val current = store.getSleepGoalSnapshot()
            store.updateSleepGoal(
                current.copy(
                    selectedSoundscapeId = trackId,
                    sleepTimerMinutes = timerMinutes
                )
            )
            SleepSoundscapePlayer.start(trackId, timerMinutes)
        }
    }

    fun stopSleepSound() {
        SleepSoundscapePlayer.stop()
    }
}
