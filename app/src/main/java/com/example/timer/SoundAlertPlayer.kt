package com.example.timer

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.example.R
import com.example.data.SoundOption

private const val TAG = "SoundAlertPlayer"

object SoundAlertPlayer {
    @Volatile
    private var mediaPlayer: MediaPlayer? = null

    fun playSound(context: Context, sound: SoundOption, vibrate: Boolean = true, strongVibration: Boolean = true) {
        stop()
        val appContext = context.applicationContext
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(attributes)
                when {
                    !sound.uriString.isNullOrBlank() -> {
                        setDataSource(appContext, Uri.parse(sound.uriString))
                    }
                    sound.rawRes != null -> {
                        val afd = appContext.resources.openRawResourceFd(sound.rawRes)
                        setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                        afd.close()
                    }
                    else -> {
                        val afd = appContext.resources.openRawResourceFd(R.raw.sound_mr_jane)
                        setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                        afd.close()
                    }
                }
                setOnCompletionListener { mp ->
                    try {
                        mp.release()
                    } catch (_: Exception) {}
                    if (mediaPlayer === mp) {
                        mediaPlayer = null
                    }
                }
                setOnErrorListener { mp, _, _ ->
                    try {
                        mp.release()
                    } catch (_: Exception) {}
                    if (mediaPlayer === mp) {
                        mediaPlayer = null
                    }
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
        } catch (e: Exception) {
            Log.e(TAG, "Failed to play sound ${sound.title}, falling back to bundled chime", e)
            playFallbackChime(appContext, attributes)
        }

        if (vibrate) {
            triggerVibration(appContext, strongVibration)
        }
    }

    private fun playFallbackChime(context: Context, attributes: AudioAttributes) {
        try {
            val afd = context.resources.openRawResourceFd(R.raw.sound_focus_chime)
            val player = MediaPlayer().apply {
                setAudioAttributes(attributes)
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                setOnCompletionListener { mp ->
                    try { mp.release() } catch (_: Exception) {}
                    if (mediaPlayer === mp) mediaPlayer = null
                }
                prepare()
                start()
            }
            mediaPlayer = player
        } catch (e: Exception) {
            Log.e(TAG, "Fallback chime playback failed", e)
        }
    }

    fun playStartCue(context: Context) {
        val appContext = context.applicationContext
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        playFallbackChime(appContext, attributes)
        triggerVibration(appContext, strong = false)
    }

    fun stop() {
        val existing = mediaPlayer
        mediaPlayer = null
        if (existing != null) {
            try {
                if (existing.isPlaying) existing.stop()
            } catch (_: Exception) {}
            try {
                existing.release()
            } catch (_: Exception) {}
        }
    }

    @Suppress("DEPRECATION")
    fun triggerVibration(context: Context, strong: Boolean) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return

            if (!vibrator.hasVibrator()) return
            val pattern = if (strong) {
                longArrayOf(0, 220, 110, 220, 110, 260)
            } else {
                longArrayOf(0, 120, 70, 120)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                vibrator.vibrate(pattern, -1)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vibration unavailable: ${e.message}")
        }
    }
}
