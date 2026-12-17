package com.example.sleep

import com.example.timer.AmbientSoundscape
import com.example.timer.AmbientSoundscapePlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class SleepAudioTrack(
    val id: String,
    val title: String,
    val subtitle: String,
    val soundscape: AmbientSoundscape
)

val SLEEP_AUDIO_TRACKS = listOf(
    SleepAudioTrack(
        id = "warm_rain",
        title = "Midnight Soft Rain",
        subtitle = "Warm filtered rain shower",
        soundscape = AmbientSoundscape.RAIN
    ),
    SleepAudioTrack(
        id = "deep_brown",
        title = "Deep Brown Rest",
        subtitle = "Low-frequency noise masking",
        soundscape = AmbientSoundscape.BROWN_NOISE
    ),
    SleepAudioTrack(
        id = "calm_drone",
        title = "Slow Delta Hum",
        subtitle = "Soft sleep drift resonance",
        soundscape = AmbientSoundscape.ALPHA_HUM
    )
)

data class SleepAudioState(
    val playingTrackId: String? = null,
    val remainingSeconds: Int = 0,
    val durationMinutes: Int = 30
) {
    val isPlaying: Boolean get() = playingTrackId != null
}

object SleepSoundscapePlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var timerJob: Job? = null

    private val _state = MutableStateFlow(SleepAudioState())
    val state: StateFlow<SleepAudioState> = _state.asStateFlow()

    fun start(trackId: String, timerMinutes: Int) {
        val track = SLEEP_AUDIO_TRACKS.firstOrNull { it.id == trackId } ?: SLEEP_AUDIO_TRACKS.first()
        val safeMinutes = timerMinutes.coerceIn(5, 120)
        timerJob?.cancel()
        AmbientSoundscapePlayer.start(track.soundscape)
        _state.value = SleepAudioState(
            playingTrackId = track.id,
            remainingSeconds = safeMinutes * 60,
            durationMinutes = safeMinutes
        )
        timerJob = scope.launch {
            while (isActive && _state.value.remainingSeconds > 0) {
                delay(1000L)
                val next = (_state.value.remainingSeconds - 1).coerceAtLeast(0)
                _state.value = _state.value.copy(remainingSeconds = next)
            }
            if (isActive) {
                stop()
            }
        }
    }

    fun stop() {
        timerJob?.cancel()
        timerJob = null
        AmbientSoundscapePlayer.stop()
        _state.value = SleepAudioState(
            playingTrackId = null,
            remainingSeconds = 0,
            durationMinutes = _state.value.durationMinutes
        )
    }
}
