package com.example.alarm

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.R
import com.example.data.DevicePreferencesRepository
import com.example.data.SoundOption
import com.example.reminders.ReminderChannels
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

private const val TAG = "AlarmRingingService"
private const val NOTIF_ALARM_RING_ID = 79_100

class AlarmRingingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var rampJob: Job? = null
    private var vibrator: Vibrator? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ReminderChannels.ensureCreated(this)

        when (intent?.action) {
            ACTION_STOP -> {
                stopAlarmAndFinish()
                return START_NOT_STICKY
            }
            ACTION_SNOOZE -> {
                val alarmId = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID) ?: ""
                val snoozeCount = intent.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_COUNT, 0)
                val snoozeMins = intent.getIntExtra(EXTRA_SNOOZE_MINUTES, 5)
                if (alarmId.isNotBlank()) {
                    AlarmScheduler.scheduleSnooze(this, alarmId, snoozeMins, snoozeCount + 1)
                }
                stopAlarmAndFinish()
                return START_NOT_STICKY
            }
        }

        val alarmId = intent?.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID) ?: ""
        val snoozeCount = intent?.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_COUNT, 0) ?: 0
        val testMode = intent?.getBooleanExtra(AlarmScheduler.EXTRA_TEST_MODE, false) ?: false

        _activeRingingAlarmId.value = alarmId

        serviceScope.launch(Dispatchers.IO) {
            val store = DeviceAlarmStore(applicationContext)
            val prefs = DevicePreferencesRepository(applicationContext).getSnapshot()
            val alarm = store.getAlarmsSnapshot().firstOrNull { it.id == alarmId }
                ?: RiseAlarm(
                    id = alarmId.ifBlank { "test_alarm" },
                    label = if (testMode) "Alarm Mission Preview" else "Aspect Wake Alarm"
                )
            val sound = prefs.allSounds().firstOrNull { it.id == alarm.soundId } ?: prefs.activeSound()

            launch(Dispatchers.Main.immediate) {
                promoteWithFullScreenNotification(alarm, snoozeCount, testMode)
                startAudioPlayback(sound, alarm.gentleRampSeconds, alarm.vibrate)
                launchRingingUi(alarm.id, snoozeCount, testMode)
            }
        }

        return START_NOT_STICKY
    }

    private fun promoteWithFullScreenNotification(
        alarm: RiseAlarm,
        snoozeCount: Int,
        testMode: Boolean
    ) {
        val fullScreenIntent = Intent(this, AlarmRingingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarm.id)
            putExtra(AlarmScheduler.EXTRA_SNOOZE_COUNT, snoozeCount)
            putExtra(AlarmScheduler.EXTRA_TEST_MODE, testMode)
        }
        val fullScreenPi = PendingIntent.getActivity(
            this,
            NOTIF_ALARM_RING_ID,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val timeText = formatAlarmTime12h(alarm.hour24, alarm.minute)
        val missionText = if (alarm.missionType == WakeMissionType.NONE) {
            "Tap to dismiss alarm"
        } else {
            "Mission required: ${alarm.missionType.title}"
        }

        val notification = NotificationCompat.Builder(this, ReminderChannels.CHANNEL_ALARM_RING)
            .setSmallIcon(R.drawable.ic_stat_aspect)
            .setContentTitle("${alarm.label} ($timeText)")
            .setContentText(missionText)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(fullScreenPi, true)
            .setContentIntent(fullScreenPi)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIF_ALARM_RING_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIF_ALARM_RING_ID, notification)
        }
    }

    private fun launchRingingUi(alarmId: String, snoozeCount: Int, testMode: Boolean) {
        val intent = Intent(this, AlarmRingingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmScheduler.EXTRA_SNOOZE_COUNT, snoozeCount)
            putExtra(AlarmScheduler.EXTRA_TEST_MODE, testMode)
        }
        runCatching { startActivity(intent) }
    }

    private fun startAudioPlayback(sound: SoundOption, gentleRampSeconds: Int, vibrate: Boolean) {
        stopAudioAndVibe()
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val startVol = if (gentleRampSeconds > 0) 0.14f else 1.0f

        val player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(attributes)
                isLooping = true
                when {
                    !sound.uriString.isNullOrBlank() -> setDataSource(applicationContext, Uri.parse(sound.uriString))
                    sound.rawRes != null -> {
                        val afd = resources.openRawResourceFd(sound.rawRes)
                        setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                        afd.close()
                    }
                    else -> {
                        val afd = resources.openRawResourceFd(R.raw.sound_mr_jane)
                        setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                        afd.close()
                    }
                }
                setVolume(startVol, startVol)
                prepare()
                start()
            }
        }.getOrElse { err ->
            Log.w(TAG, "Primary alarm sound failed, using bundled chime", err)
            runCatching {
                val afd = resources.openRawResourceFd(R.raw.sound_focus_chime)
                MediaPlayer().apply {
                    setAudioAttributes(attributes)
                    isLooping = true
                    setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    afd.close()
                    setVolume(startVol, startVol)
                    prepare()
                    start()
                }
            }.getOrNull()
        }

        mediaPlayer = player
        if (player != null && gentleRampSeconds > 0) {
            rampJob = serviceScope.launch {
                val steps = 20
                val delayMs = (gentleRampSeconds * 1000L / steps).coerceAtLeast(250L)
                for (step in 1..steps) {
                    if (!isActive) break
                    delay(delayMs)
                    val v = (0.14f + 0.86f * (step.toFloat() / steps.toFloat())).coerceIn(0.14f, 1.0f)
                    runCatching { mediaPlayer?.setVolume(v, v) }
                }
            }
        }

        if (vibrate) {
            startRepeatingVibration()
        }
    }

    @Suppress("DEPRECATION")
    private fun startRepeatingVibration() {
        runCatching {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (!vib.hasVibrator()) return
            vibrator = vib
            val pattern = longArrayOf(0, 450, 350, 450, 750)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                vib.vibrate(pattern, 0)
            }
        }
    }

    private fun stopAudioAndVibe() {
        rampJob?.cancel()
        rampJob = null
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    private fun stopAlarmAndFinish() {
        _activeRingingAlarmId.value = null
        stopAudioAndVibe()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        val nm = getSystemService(NotificationManager::class.java)
        runCatching { nm?.cancel(NOTIF_ALARM_RING_ID) }
        stopSelf()
    }

    override fun onDestroy() {
        _activeRingingAlarmId.value = null
        stopAudioAndVibe()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.alarm.ACTION_START_RINGING"
        const val ACTION_STOP = "com.example.alarm.ACTION_STOP_RINGING"
        const val ACTION_SNOOZE = "com.example.alarm.ACTION_SNOOZE_RINGING"
        const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"

        private val _activeRingingAlarmId = MutableStateFlow<String?>(null)
        val activeRingingAlarmId: StateFlow<String?> = _activeRingingAlarmId.asStateFlow()

        fun startRinging(
            context: Context,
            alarmId: String,
            snoozeCount: Int = 0,
            testMode: Boolean = false
        ) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, AlarmRingingService::class.java).apply {
                action = ACTION_START
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                putExtra(AlarmScheduler.EXTRA_SNOOZE_COUNT, snoozeCount)
                putExtra(AlarmScheduler.EXTRA_TEST_MODE, testMode)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appCtx.startForegroundService(intent)
            } else {
                appCtx.startService(intent)
            }
        }

        fun stopRinging(context: Context) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, AlarmRingingService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { appCtx.startService(intent) }
        }

        fun snoozeRinging(
            context: Context,
            alarmId: String,
            snoozeMinutes: Int,
            currentSnoozeCount: Int
        ) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, AlarmRingingService::class.java).apply {
                action = ACTION_SNOOZE
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                putExtra(EXTRA_SNOOZE_MINUTES, snoozeMinutes)
                putExtra(AlarmScheduler.EXTRA_SNOOZE_COUNT, currentSnoozeCount)
            }
            runCatching { appCtx.startService(intent) }
        }
    }
}
