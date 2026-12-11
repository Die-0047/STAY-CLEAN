package com.example.timer

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private const val SOUNDSCAPE_TAG = "AmbientSoundscape"

enum class AmbientSoundscape(
    val id: String,
    val label: String,
    val subtitle: String
) {
    OFF("off", "Off", "Silent focus"),
    RAIN("rain", "Soft Rain", "Gentle rain shower"),
    BROWN_NOISE("brown", "Brown Noise", "Deep warm focus mask"),
    ALPHA_HUM("hum", "Study Hum", "Calm ambient drone");

    companion object {
        fun fromId(id: String): AmbientSoundscape =
            entries.firstOrNull { it.id == id } ?: OFF
    }
}

/**
 * Pure-Kotlin real-time PCM ambient soundscape synthesizer.
 * Loops seamlessly during Focus Timer work blocks with gentle fade-in/out
 * and stops immediately when the completion alert plays.
 */
object AmbientSoundscapePlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var playJob: Job? = null

    @Volatile
    private var activeSoundscape: AmbientSoundscape = AmbientSoundscape.OFF

    fun start(soundscape: AmbientSoundscape) {
        if (soundscape == AmbientSoundscape.OFF) {
            stop()
            return
        }
        if (activeSoundscape == soundscape && playJob?.isActive == true) return
        stop()
        activeSoundscape = soundscape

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
                return@launch
            }

            try {
                track.play()
                val samples = ShortArray(2048)
                val rng = Random(System.nanoTime())
                var brownLast = 0.0
                var rainLP1 = 0.0
                var rainLP2 = 0.0
                var phase1 = 0.0
                var phase2 = 0.0
                var phaseLfo = 0.0
                var gain = 0.0
                val targetGain = 0.24

                while (isActive && activeSoundscape == soundscape) {
                    for (i in samples.indices) {
                        // Gentle 1.5s fade-in
                        if (gain < targetGain) {
                            gain = (gain + 0.000015).coerceAtMost(targetGain)
                        }
                        val sampleDouble = when (soundscape) {
                            AmbientSoundscape.BROWN_NOISE -> {
                                val white = rng.nextDouble(-1.0, 1.0)
                                brownLast = (brownLast + 0.028 * white) / 1.028
                                (brownLast * 3.4).coerceIn(-0.95, 0.95)
                            }

                            AmbientSoundscape.RAIN -> {
                                val white = rng.nextDouble(-1.0, 1.0)
                                rainLP1 = rainLP1 + 0.14 * (white - rainLP1)
                                rainLP2 = rainLP2 + 0.05 * (rainLP1 - rainLP2)
                                phaseLfo += 2.0 * PI * 0.18 / sampleRate
                                val swell = 0.78 + 0.22 * sin(phaseLfo)
                                ((rainLP1 * 0.45 + rainLP2 * 0.85) * 2.1 * swell).coerceIn(-0.95, 0.95)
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
                        samples[i] = (sampleDouble * gain * Short.MAX_VALUE).toInt()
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
    }
}
