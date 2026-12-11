package com.example.shield

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

data class ShieldSyncSnapshot(
    val focusTimerWorkRunning: Boolean = false,
    val focusTimerLabel: String = "",
    val activeStudyOrNoScreenBlock: Boolean = false,
    val activeStudyBlockTitle: String = "",
    val autoBlockTemporarilyPausedUntilMs: Long = 0L
) {
    fun isAutoBlockEngaged(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (autoBlockTemporarilyPausedUntilMs > nowMs) return false
        return focusTimerWorkRunning || activeStudyOrNoScreenBlock
    }

    fun activeReasonLabel(): String = when {
        focusTimerWorkRunning -> focusTimerLabel.ifBlank { "Focus Timer Running" }
        activeStudyOrNoScreenBlock -> activeStudyBlockTitle.ifBlank { "Active Study Block" }
        else -> "Focus Shield Active"
    }
}

data class LectureGuardState(
    val active: Boolean = false,
    val chapterTopic: String = "",
    val startedAtMs: Long = 0L,
    val nextCheckInAtMs: Long = 0L,
    val checkInIntervalMinutes: Int = 10
) {
    fun minutesUntilCheckIn(nowMs: Long = System.currentTimeMillis()): Int {
        if (!active) return 0
        val diff = nextCheckInAtMs - nowMs
        if (diff <= 0L) return 0
        return ((diff + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
    }

    fun isCheckInDue(nowMs: Long = System.currentTimeMillis()): Boolean =
        active && nowMs >= nextCheckInAtMs
}

/**
 * Process-resilient bridge synchronizing FocusTimerService, Schedule NOW status,
 * persisted temporary unlock expiries (surviving Doze and OEM AccessibilityService restarts),
 * AlarmManager pre-relock warnings / re-lock wakeups, YouTube Lecture Guard 10-min check-ins,
 * and AspectShieldAccessibilityService.
 */
object ShieldRuntimeBridge {
    private const val PREFS_NAME = "aspect_shield_unlock_prefs"
    private const val KEY_PREFIX_EXPIRY = "unlock_expiry_"
    private const val KEY_OPEN_COUNT_DATE = "open_count_date"
    private const val KEY_PREFIX_OPENS = "open_count_"
    private const val KEY_LECTURE_ACTIVE = "yt_lecture_active"
    private const val KEY_LECTURE_TOPIC = "yt_lecture_topic"
    private const val KEY_LECTURE_STARTED = "yt_lecture_started_ms"
    private const val KEY_LECTURE_NEXT_CHECKIN = "yt_lecture_next_checkin_ms"
    private const val KEY_LECTURE_INTERVAL = "yt_lecture_interval_min"

    private val _syncState = MutableStateFlow(ShieldSyncSnapshot())
    val syncState: StateFlow<ShieldSyncSnapshot> = _syncState.asStateFlow()

    private val _lectureGuardState = MutableStateFlow(LectureGuardState())
    val lectureGuardState: StateFlow<LectureGuardState> = _lectureGuardState.asStateFlow()

    // In-memory mirror backed by SharedPreferences (packageName -> wall-clock expiry ms)
    private val allowedSessionExpiries = ConcurrentHashMap<String, Long>()
    private val lastInterventionTimestamps = ConcurrentHashMap<String, Long>()
    private val notifiedTodayKeys = ConcurrentHashMap<String, String>()

    @Volatile
    private var appPrefs: SharedPreferences? = null

    @Volatile
    private var homeExitCooldownUntilMs: Long = 0L

    @Volatile
    private var relockTriggerListener: ((String) -> Unit)? = null

    fun ensureInitialized(context: Context) {
        if (appPrefs != null) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        appPrefs = prefs
        val now = System.currentTimeMillis()
        prefs.all.forEach { (k, v) ->
            if (k.startsWith(KEY_PREFIX_EXPIRY) && v is Long) {
                val pkg = k.removePrefix(KEY_PREFIX_EXPIRY)
                if (v > now - 30 * 60_000L) {
                    allowedSessionExpiries[pkg] = v
                } else {
                    prefs.edit().remove(k).apply()
                }
            }
        }
        val lectureActive = prefs.getBoolean(KEY_LECTURE_ACTIVE, false)
        if (lectureActive) {
            _lectureGuardState.value = LectureGuardState(
                active = true,
                chapterTopic = prefs.getString(KEY_LECTURE_TOPIC, "CBSE Lecture").orEmpty().ifBlank { "CBSE Lecture" },
                startedAtMs = prefs.getLong(KEY_LECTURE_STARTED, now),
                nextCheckInAtMs = prefs.getLong(KEY_LECTURE_NEXT_CHECKIN, now + 10 * 60_000L),
                checkInIntervalMinutes = prefs.getInt(KEY_LECTURE_INTERVAL, 10).coerceIn(5, 30)
            )
        }
    }

    fun startYouTubeLectureGuard(
        context: Context,
        chapterTopic: String,
        checkInMinutes: Int = 10
    ) {
        ensureInitialized(context)
        val cleanTopic = chapterTopic.trim().ifBlank { "CBSE Chapter Lecture" }.take(80)
        val interval = checkInMinutes.coerceIn(5, 30)
        val now = System.currentTimeMillis()
        val nextCheck = now + interval * 60_000L
        val state = LectureGuardState(
            active = true,
            chapterTopic = cleanTopic,
            startedAtMs = now,
            nextCheckInAtMs = nextCheck,
            checkInIntervalMinutes = interval
        )
        _lectureGuardState.value = state
        appPrefs?.edit()
            ?.putBoolean(KEY_LECTURE_ACTIVE, true)
            ?.putString(KEY_LECTURE_TOPIC, cleanTopic)
            ?.putLong(KEY_LECTURE_STARTED, now)
            ?.putLong(KEY_LECTURE_NEXT_CHECKIN, nextCheck)
            ?.putInt(KEY_LECTURE_INTERVAL, interval)
            ?.apply()
    }

    fun extendYouTubeLectureGuard(context: Context, extraMinutes: Int = 10) {
        ensureInitialized(context)
        val current = getActiveLectureGuard(context) ?: return
        val interval = extraMinutes.coerceIn(5, 30)
        val nextCheck = System.currentTimeMillis() + interval * 60_000L
        val updated = current.copy(nextCheckInAtMs = nextCheck, checkInIntervalMinutes = interval)
        _lectureGuardState.value = updated
        appPrefs?.edit()
            ?.putLong(KEY_LECTURE_NEXT_CHECKIN, nextCheck)
            ?.putInt(KEY_LECTURE_INTERVAL, interval)
            ?.apply()
    }

    fun stopYouTubeLectureGuard(context: Context) {
        ensureInitialized(context)
        _lectureGuardState.value = LectureGuardState(active = false)
        appPrefs?.edit()
            ?.putBoolean(KEY_LECTURE_ACTIVE, false)
            ?.remove(KEY_LECTURE_NEXT_CHECKIN)
            ?.apply()
    }

    fun getActiveLectureGuard(context: Context): LectureGuardState? {
        ensureInitialized(context)
        val cur = _lectureGuardState.value
        return if (cur.active) cur else null
    }

    fun registerRelockListener(listener: ((String) -> Unit)?) {
        relockTriggerListener = listener
    }

    fun notifyRelockAlarmFired(packageName: String) {
        relockTriggerListener?.invoke(packageName)
    }

    fun updateFocusTimerStatus(isWorkRunning: Boolean, label: String) {
        _syncState.value = _syncState.value.copy(
            focusTimerWorkRunning = isWorkRunning,
            focusTimerLabel = label
        )
    }

    fun updateActiveScheduleBlock(isStudyOrNoScreen: Boolean, blockTitle: String) {
        _syncState.value = _syncState.value.copy(
            activeStudyOrNoScreenBlock = isStudyOrNoScreen,
            activeStudyBlockTitle = blockTitle
        )
    }

    fun pauseAutoBlockForMinutes(minutes: Int) {
        val until = System.currentTimeMillis() + minutes.coerceAtLeast(1) * 60_000L
        _syncState.value = _syncState.value.copy(autoBlockTemporarilyPausedUntilMs = until)
    }

    fun resumeAutoBlockNow() {
        _syncState.value = _syncState.value.copy(autoBlockTemporarilyPausedUntilMs = 0L)
    }

    fun markHomeExitCooldown(durationMs: Long = 1_200L) {
        homeExitCooldownUntilMs = SystemClock.elapsedRealtime() + durationMs
    }

    fun isInHomeExitCooldown(): Boolean =
        SystemClock.elapsedRealtime() < homeExitCooldownUntilMs

    fun grantTemporaryAccess(
        packageName: String,
        minutes: Int,
        context: Context? = null,
        appLabel: String? = null
    ) {
        context?.let { ensureInitialized(it) }
        val durationMs = minutes.coerceAtLeast(1) * 60_000L
        val expiryWallMs = System.currentTimeMillis() + durationMs
        allowedSessionExpiries[packageName] = expiryWallMs
        appPrefs?.edit()?.putLong("$KEY_PREFIX_EXPIRY$packageName", expiryWallMs)?.apply()

        if (context != null) {
            val label = appLabel ?: UsageStatsHelper.resolveAppLabel(context, packageName)
            scheduleDozeSafeAlarms(context, packageName, label, expiryWallMs, durationMs)
        }
    }

    fun revokeTemporaryAccess(packageName: String, context: Context? = null) {
        context?.let { ensureInitialized(it) }
        allowedSessionExpiries.remove(packageName)
        appPrefs?.edit()?.remove("$KEY_PREFIX_EXPIRY$packageName")?.apply()
        if (context != null) {
            cancelDozeSafeAlarms(context, packageName)
        }
    }

    fun hasActiveTemporaryAccess(packageName: String, context: Context? = null): Boolean {
        context?.let { ensureInitialized(it) }
        val expiry = allowedSessionExpiries[packageName]
            ?: appPrefs?.getLong("$KEY_PREFIX_EXPIRY$packageName", 0L)?.takeIf { it > 0L }
            ?: return false
        return System.currentTimeMillis() < expiry
    }

    fun isTemporaryAccessExpired(packageName: String, context: Context? = null): Boolean {
        context?.let { ensureInitialized(it) }
        val expiry = allowedSessionExpiries[packageName]
            ?: appPrefs?.getLong("$KEY_PREFIX_EXPIRY$packageName", 0L)?.takeIf { it > 0L }
            ?: return false
        return System.currentTimeMillis() >= expiry
    }

    fun getTemporaryAccessRemainingMinutes(packageName: String, context: Context? = null): Int? {
        context?.let { ensureInitialized(it) }
        val expiry = allowedSessionExpiries[packageName]
            ?: appPrefs?.getLong("$KEY_PREFIX_EXPIRY$packageName", 0L)?.takeIf { it > 0L }
            ?: return null
        val diff = expiry - System.currentTimeMillis()
        if (diff <= 0L) return null
        return ((diff + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
    }

    fun incrementAndGetDailyOpenCount(packageName: String, todayIso: String, context: Context): Int {
        ensureInitialized(context)
        val prefs = appPrefs ?: return 1
        val storedDate = prefs.getString(KEY_OPEN_COUNT_DATE, null)
        val editor = prefs.edit()
        if (storedDate != todayIso) {
            prefs.all.keys.filter { it.startsWith(KEY_PREFIX_OPENS) }.forEach { editor.remove(it) }
            editor.putString(KEY_OPEN_COUNT_DATE, todayIso)
            editor.putInt("$KEY_PREFIX_OPENS$packageName", 1)
            editor.apply()
            return 1
        }
        val nextCount = prefs.getInt("$KEY_PREFIX_OPENS$packageName", 0) + 1
        editor.putInt("$KEY_PREFIX_OPENS$packageName", nextCount).apply()
        return nextCount
    }

    fun markInterventionLaunched(packageName: String) {
        lastInterventionTimestamps[packageName] = SystemClock.elapsedRealtime()
    }

    fun isInInterventionCooldown(packageName: String, cooldownMs: Long = 2_500L): Boolean {
        val last = lastInterventionTimestamps[packageName] ?: return false
        return (SystemClock.elapsedRealtime() - last) < cooldownMs
    }

    fun shouldSendDailyAlert(alertKey: String, todayIso: String): Boolean {
        val prev = notifiedTodayKeys.put(alertKey, todayIso)
        return prev != todayIso
    }

    private fun scheduleDozeSafeAlarms(
        context: Context,
        packageName: String,
        appLabel: String,
        expiryWallMs: Long,
        durationMs: Long
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val warnLeadMs = 20_000L
        if (durationMs > warnLeadMs + 5_000L) {
            val warnPi = buildRelockPendingIntent(
                context = context,
                packageName = packageName,
                appLabel = appLabel,
                action = ShieldRelockReceiver.ACTION_PRE_RELOCK_WARNING,
                requestCode = reqCode(packageName, offset = 9100)
            )
            setAlarmCompat(alarmManager, expiryWallMs - warnLeadMs, warnPi)
        }

        val relockPi = buildRelockPendingIntent(
            context = context,
            packageName = packageName,
            appLabel = appLabel,
            action = ShieldRelockReceiver.ACTION_RELOCK_EXPIRED,
            requestCode = reqCode(packageName, offset = 9500)
        )
        setAlarmCompat(alarmManager, expiryWallMs, relockPi)
    }

    private fun cancelDozeSafeAlarms(context: Context, packageName: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(
            buildRelockPendingIntent(
                context, packageName, "", ShieldRelockReceiver.ACTION_PRE_RELOCK_WARNING,
                reqCode(packageName, 9100)
            )
        )
        alarmManager.cancel(
            buildRelockPendingIntent(
                context, packageName, "", ShieldRelockReceiver.ACTION_RELOCK_EXPIRED,
                reqCode(packageName, 9500)
            )
        )
    }

    private fun setAlarmCompat(alarmManager: AlarmManager, triggerAtMs: Long, pi: PendingIntent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        } else {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        }
    }

    private fun buildRelockPendingIntent(
        context: Context,
        packageName: String,
        appLabel: String,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, ShieldRelockReceiver::class.java).apply {
            this.action = action
            putExtra(ShieldRelockReceiver.EXTRA_PACKAGE_NAME, packageName)
            putExtra(ShieldRelockReceiver.EXTRA_APP_LABEL, appLabel)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun reqCode(packageName: String, offset: Int): Int =
        offset + (packageName.hashCode() and 0x3FF)
}
