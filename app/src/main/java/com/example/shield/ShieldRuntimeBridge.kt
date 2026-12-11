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

/**
 * Process-resilient bridge synchronizing FocusTimerService, Schedule NOW status,
 * persisted temporary unlock expiries (surviving Doze and OEM AccessibilityService restarts),
 * AlarmManager pre-relock warnings / re-lock wakeups, and AspectShieldAccessibilityService.
 */
object ShieldRuntimeBridge {
    private const val PREFS_NAME = "aspect_shield_unlock_prefs"
    private const val KEY_PREFIX_EXPIRY = "unlock_expiry_"
    private const val KEY_OPEN_COUNT_DATE = "open_count_date"
    private const val KEY_PREFIX_OPENS = "open_count_"

    private val _syncState = MutableStateFlow(ShieldSyncSnapshot())
    val syncState: StateFlow<ShieldSyncSnapshot> = _syncState.asStateFlow()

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
