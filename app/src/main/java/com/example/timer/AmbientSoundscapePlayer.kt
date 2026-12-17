package com.example.timer

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

private const val SOUNDSCAPE_TAG = "AmbientSoundscape"

enum class AmbientSoundscape(
    val id: String,
    val label: String,
    val subtitle: String,
    val badge: String
) {
    OFF("off", "Off", "Silent focus", ""),
    LOFI_BEATS("lofi", "Lo-Fi Beats", "75 BPM warm electric piano & vinyl groove", "75 BPM"),
    WHITE_NOISE("white", "White Noise", "Crisp balanced full-spectrum study mask", "Studio"),
    RAIN("rain", "Soft Rain", "Gentle warm rain shower", "Nature"),
    BROWN_NOISE("brown", "Brown Noise", "Deep warm low-frequency focus mask", "Deep"),
    ALPHA_HUM("hum", "Study Hum", "Calm 174 Hz + 261 Hz ambient drone", "Drone");

    companion object {
        fun fromId(id: String): AmbientSoundscape =
            entries.firstOrNull { it.id == id } ?: OFF
    }
}

data class AmbientPlayerState(
    val isPlaying: Boolean = false,
    val activeSoundscape: AmbientSoundscape = AmbientSoundscape.OFF,
    val volume: Float = 0.65f
)

/**
 * Pure-Kotlin real-time PCM ambient study sound generator.
 * Synthesizes Lo-Fi Beats, Studio White Noise, Soft Rain, Brown Noise, and Study Hum
 * with zero network calls, zero audio-file dependencies, and live volume control.
 */
object AmbientSoundscapePlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var playJob: Job? = null

    @Volatile
    private var activeSoundscape: AmbientSoundscape = AmbientSoundscape.OFF

    @Volatile
    private var volumeLevel: Float = 0.65f

    private val _state = MutableStateFlow(AmbientPlayerState())
    val state: StateFlow<AmbientPlayerState> = _state.asStateFlow()

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        volumeLevel = clamped
        _state.value = _state.value.copy(volume = clamped)
    }

    fun start(soundscape: AmbientSoundscape, volume: Float? = null) {
        if (volume != null) {
            volumeLevel = volume.coerceIn(0f, 1f)
        }
        if (soundscape == AmbientSoundscape.OFF) {
            stop()
            return
        }
        if (activeSoundscape == soundscape && playJob?.isActive == true) {
            _state.value = AmbientPlayerState(
                isPlaying = true,
                activeSoundscape = soundscape,
                volume = volumeLevel
            )
            return
        }
        stop()
        activeSoundscape = soundscape
        _state.value = AmbientPlayerState(
            isPlaying = true,
            activeSoundscape = soundscape,
            volume = volumeLevel
        )

        playJob = scope.launch {
            val sampleRate = 22050
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrElse { err ->
                Log.w(SOUNDSCAPE_TAG, "Unable to initialize AudioTrack", err)
                activeSoundscape = AmbientSoundscape.OFF
                _state.value = AmbientPlayerState(
                    isPlaying = false,
                    activeSoundscape = AmbientSoundscape.OFF,
                    volume = volumeLevel
                )
                return@launch
            }

            try {
                track.play()
                val samples = ShortArray(2048)
                val rng = Random(System.nanoTime())

                // Noise & drone state
                var brownLast = 0.0
                var whiteLP = 0.0
                var rainLP1 = 0.0
                var rainLP2 = 0.0
                var phase1 = 0.0
                var phase2 = 0.0
                var phaseLfo = 0.0

                // Lo-Fi 75 BPM synth state (preallocated to avoid GC in audio loop)
                // 4 bars: Dm9 -> G13 -> Cmaj9 -> Am9
                val lofiChords = arrayOf(
                    doubleArrayOf(146.83, 174.61, 220.00, 261.63, 329.63),
                    doubleArrayOf(98.00, 174.61, 246.94, 329.63, 440.00),
                    doubleArrayOf(130.81, 164.81, 196.00, 246.94, 293.66),
                    doubleArrayOf(110.00, 130.81, 164.81, 196.00, 246.94)
                )
                val chordPhases = DoubleArray(5)
                var melodyPhase = 0.0
                var wowPhase = 0.0
                var kickPhase = 0.0
                var snareBodyPhase = 0.0
                var snareLP = 0.0
                var hatLP = 0.0
                var vinylLP = 0.0
                var crackleAmp = 0.0

                val samplesPerSixteenth = (sampleRate * (60.0 / 75.0) / 4.0).toInt()
                var sampleCounter = 0L
                var lastStepIdx = -1L
                var barAgeSamples = 0L
                var kickAgeSamples = sampleRate
                var snareAgeSamples = sampleRate
                var hatAgeSamples = sampleRate
                var accentAgeSamples = sampleRate
                var accentFreq = 587.33 // D5

                var fadeGain = 0.0
                val maxBaseGain = 0.42

                while (isActive && activeSoundscape == soundscape) {
                    val userVol = volumeLevel.toDouble()
                    val targetGain = maxBaseGain * userVol

                    for (i in samples.indices) {
                        // Smooth fade-in and real-time volume tracking
                        fadeGain += (targetGain - fadeGain) * 0.0025

                        val sampleDouble = when (soundscape) {
                            AmbientSoundscape.LOFI_BEATS -> {
                                val stepIdx = sampleCounter / samplesPerSixteenth
                                val barIdx = ((stepIdx / 16L) % 4L).toInt()
                                val stepInBar = (stepIdx % 16L).toInt()

                                if (stepIdx != lastStepIdx) {
                                    lastStepIdx = stepIdx
                                    if (stepInBar == 0) {
                                        barAgeSamples = 0L
                                    }
                                    // Mellow boom-bap drum pattern
                                    if (stepInBar == 0 || stepInBar == 7 || stepInBar == 10) {
                                        kickAgeSamples = 0
                                        kickPhase = 0.0
                                    }
                                    if (stepInBar == 4 || stepInBar == 12) {
                                        snareAgeSamples = 0
                                        snareBodyPhase = 0.0
                                    }
                                    if (stepInBar % 2 == 0) {
                                        hatAgeSamples = 0
                                    }
                                    if (stepInBar == 10 && (barIdx == 1 || barIdx == 3)) {
                                        accentAgeSamples = 0
                                        melodyPhase = 0.0
                                        accentFreq = if (barIdx == 1) 659.25 else 587.33
                                    }
                                }

                                // Tape wow/flutter LFO (~0.45 Hz)
                                wowPhase += 2.0 * PI * 0.45 / sampleRate
                                val pitchDrift = 1.0 + 0.0024 * sin(wowPhase)

                                // Warm Rhodes electric piano chord
                                val barSec = barAgeSamples.toDouble() / sampleRate
                                val chordAttack = (barSec / 0.035).coerceIn(0.0, 1.0)
                                val chordEnv = chordAttack * exp(-barSec * 0.62)
                                val activeChord = lofiChords[barIdx]
                                var keysSum = 0.0
                                for (v in activeChord.indices) {
                                    chordPhases[v] += 2.0 * PI * activeChord[v] * pitchDrift / sampleRate
                                    val fund = sin(chordPhases[v])
                                    val bell = 0.14 * sin(chordPhases[v] * 2.0) * exp(-barSec * 2.2)
                                    keysSum += fund + bell
                                }
                                keysSum = (keysSum / activeChord.size) * chordEnv * 0.62

                                // Delicate top bell note on turnaround bars
                                val accSec = accentAgeSamples.toDouble() / sampleRate
                                val accEnv = (accSec / 0.015).coerceIn(0.0, 1.0) * exp(-accSec * 2.4)
                                melodyPhase += 2.0 * PI * accentFreq * pitchDrift / sampleRate
                                val accentBell = sin(melodyPhase) * accEnv * 0.14

                                // Soft sub kick
                                val kickSec = kickAgeSamples.toDouble() / sampleRate
                                val kickEnv = exp(-kickSec * 12.5)
                                val kickHz = 48.0 + 72.0 * exp(-kickSec * 36.0)
                                kickPhase += 2.0 * PI * kickHz / sampleRate
                                val kickSample = sin(kickPhase) * kickEnv * 0.42

                                // Muffled lo-fi snare brush
                                val snareSec = snareAgeSamples.toDouble() / sampleRate
                                val snareEnv = exp(-snareSec * 18.0)
                                val rawWhite = rng.nextDouble(-1.0, 1.0)
                                snareLP += 0.24 * (rawWhite - snareLP)
                                snareBodyPhase += 2.0 * PI * 185.0 / sampleRate
                                val snareSample = (snareLP * 0.72 + sin(snareBodyPhase) * 0.28) * snareEnv * 0.28

                                // Brushed hi-hat
                                val hatSec = hatAgeSamples.toDouble() / sampleRate
                                val hatEnv = exp(-hatSec * 48.0)
                                hatLP += 0.55 * (rawWhite - hatLP)
                                val hatSample = (rawWhite - hatLP) * hatEnv * 0.11

                                // Subtle warm vinyl bed & dust crackle
                                vinylLP += 0.08 * (rawWhite - vinylLP)
                                if (rng.nextDouble() < 0.00055) {
                                    crackleAmp = rng.nextDouble(0.05, 0.12)
                                }
                                crackleAmp *= 0.94
                                val vinylSample = vinylLP * 0.065 + (if (crackleAmp > 0.001) crackleAmp * rawWhite else 0.0)

                                sampleCounter++
                                barAgeSamples++
                                kickAgeSamples++
                                snareAgeSamples++
                                hatAgeSamples++
                                accentAgeSamples++

                                (keysSum + accentBell + kickSample + snareSample + hatSample + vinylSample)
                                    .coerceIn(-0.95, 0.95)
                            }

                            AmbientSoundscape.WHITE_NOISE -> {
                                val white = rng.nextDouble(-1.0, 1.0)
                                whiteLP += 0.62 * (white - whiteLP)
                                (whiteLP * 0.52).coerceIn(-0.95, 0.95)
                            }

                            AmbientSoundscape.BROWN_NOISE -> {
                                val white = rng.nextDouble(-1.0, 1.0)
                                brownLast = (brownLast + 0.028 * white) / 1.028
                                (brownLast * 3.1).coerceIn(-0.95, 0.95)
                            }

                            AmbientSoundscape.RAIN -> {
                                val white = rng.nextDouble(-1.0, 1.0)
                                rainLP1 = rainLP1 + 0.14 * (white - rainLP1)
                                rainLP2 = rainLP2 + 0.05 * (rainLP1 - rainLP2)
                                phaseLfo += 2.0 * PI * 0.18 / sampleRate
                                val swell = 0.78 + 0.22 * sin(phaseLfo)
                                ((rainLP1 * 0.45 + rainLP2 * 0.85) * 1.9 * swell).coerceIn(-0.95, 0.95)
                            }

                            AmbientSoundscape.ALPHA_HUM -> {
                                phase1 += 2.0 * PI * 174.0 / sampleRate
                                phase2 += 2.0 * PI * 261.63 / sampleRate
                                phaseLfo += 2.0 * PI * 0.12 / sampleRate
                                val breath = 0.72 + 0.28 * sin(phaseLfo)
                                (0.55 * sin(phase1) + 0.30 * sin(phase2)) * breath
                            }

                            AmbientSoundscape.OFF -> 0.0
                        }

                        samples[i] = (sampleDouble * fadeGain * Short.MAX_VALUE).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            .toShort()
                    }
                    track.write(samples, 0, samples.size)
                }
            } catch (e: Exception) {
                Log.w(SOUNDSCAPE_TAG, "Ambient loop ended", e)
            } finally {
                runCatching {
                    track.pause()
                    track.flush()
                    track.stop()
                    track.release()
                }
            }
        }
    }

    fun stop() {
        activeSoundscape = AmbientSoundscape.OFF
        playJob?.cancel()
        playJob = null
        _state.value = AmbientPlayerState(
            isPlaying = false,
            activeSoundscape = AmbientSoundscape.OFF,
            volume = volumeLevel
        )
    }
}
