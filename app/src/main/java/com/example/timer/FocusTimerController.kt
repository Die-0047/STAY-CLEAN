package com.example.timer

import com.example.data.TimerPreset
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

enum class TimerPhase { WORK, REST }

data class FocusTimerState(
    val preset: TimerPreset = TimerPreset.DEEP_FOCUS,
    val phase: TimerPhase = TimerPhase.WORK,
    val secondsLeft: Int = TimerPreset.DEEP_FOCUS.workSeconds,
    val totalPhaseSeconds: Int = TimerPreset.DEEP_FOCUS.workSeconds,
    val running: Boolean = false,
    val eyeRestEnabled: Boolean = true,
    val endElapsedRealtimeMs: Long = 0L,
    val customSessionLabel: String? = null
) {
    val progress: Float
        get() = if (totalPhaseSeconds <= 0) 0f
        else 1f - (secondsLeft.toFloat() / totalPhaseSeconds.toFloat()).coerceIn(0f, 1f)

    val activeTitle: String
        get() = customSessionLabel?.takeIf { it.isNotBlank() } ?: preset.phaseLabel
}

data class TimerToastEvent(
    val message: String,
    val accentAmber: Boolean = true
)

data class CompletedFocusSession(
    val durationMinutes: Int,
    val presetLabel: String,
    val completedAtMs: Long = System.currentTimeMillis()
)

object FocusTimerController {
    private val _state = MutableStateFlow(FocusTimerState())
    val state: StateFlow<FocusTimerState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<TimerToastEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<TimerToastEvent> = _events.asSharedFlow()

    private val _completedWorkSessions = MutableSharedFlow<CompletedFocusSession>(extraBufferCapacity = 4)
    val completedWorkSessions: SharedFlow<CompletedFocusSession> = _completedWorkSessions.asSharedFlow()

    fun updateState(transform: (FocusTimerState) -> FocusTimerState) {
        _state.value = transform(_state.value)
    }

    fun emitEvent(message: String, accentAmber: Boolean = true) {
        _events.tryEmit(TimerToastEvent(message, accentAmber))
    }

    fun emitWorkSessionCompleted(durationMinutes: Int, presetLabel: String) {
        _completedWorkSessions.tryEmit(
            CompletedFocusSession(
                durationMinutes = durationMinutes.coerceAtLeast(1),
                presetLabel = presetLabel
            )
        )
    }
}
