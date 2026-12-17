package com.example.shield

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * 100% on-device Focus Notification Silencer.
 * When Focus Timer, Manual Focus, Whitelist-Only Sanctuary, Strict Profile, or Bedtime Lock
 * is active, silently dismisses non-ongoing notifications from distracting/non-whitelisted apps
 * while always preserving phone calls, alarms, system alerts, and Aspect Tracker itself.
 *
 * Only app name, count, and timestamp are saved locally in DataStore (no message body is stored).
 */
class AspectNotificationSilencerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var shieldRepo: ShieldPreferencesRepository

    @Volatile
    private var currentConfig: ShieldConfig = ShieldConfig()

    override fun onListenerConnected() {
        super.onListenerConnected()
        ShieldRuntimeBridge.ensureInitialized(applicationContext)
        shieldRepo = ShieldPreferencesRepository(applicationContext)
        serviceScope.launch {
            shieldRepo.configFlow.collect { cfg ->
                currentConfig = cfg
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return

        // Never silence Aspect Tracker, Android OS, SystemUI, Calls, or Alarms
        if (isAlwaysAllowedNotification(pkg, sbn)) return

        val config = currentConfig
        if (config.masterAppDisabled) return
        val sync = ShieldRuntimeBridge.syncState.value
        if (!config.isNotificationSilencingActiveNow(sync)) return

        val shouldSilence = when {
            config.isWhitelistActiveNow(sync) -> {
                pkg !in config.whitelistedAppPackages
            }
            config.isManualFocusActive() -> {
                val targets = config.manualFocusSessionPackages.ifEmpty { effectiveGuardedPackages(config) }
                pkg in targets
            }
            else -> {
                pkg in effectiveGuardedPackages(config)
            }
        }

        if (!shouldSilence) return

        val canceled = runCatching {
            cancelNotification(sbn.key)
            true
        }.getOrDefault(false)

        if (canceled && ::shieldRepo.isInitialized) {
            val appLabel = UsageStatsHelper.resolveAppLabel(applicationContext, pkg)
            serviceScope.launch {
                shieldRepo.recordSilencedNotification(pkg, appLabel)
            }
        }
    }

    private fun effectiveGuardedPackages(config: ShieldConfig): Set<String> {
        val activeProfile = config.resolveActiveFocusProfile()
        return if (activeProfile != null) {
            (config.guardedAppPackages + activeProfile.blockedPackages) - activeProfile.allowedStudyPackages
        } else {
            config.guardedAppPackages
        }
    }

    private fun isAlwaysAllowedNotification(pkg: String, sbn: StatusBarNotification): Boolean {
        if (pkg == applicationContext.packageName) return true
        if (pkg == "android" || pkg == "com.android.systemui") return true
        val lower = pkg.lowercase(Locale.US)
        if (lower.contains("dialer") || lower.contains("telecom") || lower.contains("incallui")) return true
        if (lower.contains("deskclock") || lower.contains("clockpackage") || lower.contains("alarm")) return true

        val notif = sbn.notification ?: return false
        if (sbn.isOngoing) return true
        val cat = notif.category
        if (cat == Notification.CATEGORY_CALL ||
            cat == Notification.CATEGORY_ALARM ||
            cat == Notification.CATEGORY_NAVIGATION ||
            cat == Notification.CATEGORY_STOPWATCH ||
            cat == Notification.CATEGORY_TRANSPORT
        ) {
            return true
        }
        return false
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
