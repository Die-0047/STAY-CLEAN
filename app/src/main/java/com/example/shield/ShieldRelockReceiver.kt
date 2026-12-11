package com.example.shield

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast

/**
 * Receives Doze-safe AlarmManager wakeups for:
 *  1) 20-second pre-relock warning heads-up notification & toast
 *  2) Exact unlock-expiry re-lock check routed back into AspectShieldAccessibilityService
 */
class ShieldRelockReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pkg = intent.getStringExtra(EXTRA_PACKAGE_NAME) ?: return
        val label = intent.getStringExtra(EXTRA_APP_LABEL)?.takeIf { it.isNotBlank() }
            ?: UsageStatsHelper.resolveAppLabel(context, pkg)

        when (intent.action) {
            ACTION_PRE_RELOCK_WARNING -> {
                if (!ShieldRuntimeBridge.hasActiveTemporaryAccess(pkg, context)) return
                UsageStatsHelper.postShieldNotification(
                    context = context,
                    notifId = 7600 + (pkg.hashCode() and 0xFF),
                    title = "Focus Shield — 20s Remaining",
                    body = "Wrap up in $label — your mindful pause overlay will return in 20 seconds."
                )
                Handler(Looper.getMainLooper()).post {
                    runCatching {
                        Toast.makeText(
                            context.applicationContext,
                            "Focus Shield: 20s left in $label before re-lock",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }

            ACTION_RELOCK_EXPIRED -> {
                ShieldRuntimeBridge.notifyRelockAlarmFired(pkg)
            }
        }
    }

    companion object {
        const val ACTION_PRE_RELOCK_WARNING = "com.example.shield.ACTION_PRE_RELOCK_WARNING"
        const val ACTION_RELOCK_EXPIRED = "com.example.shield.ACTION_RELOCK_EXPIRED"
        const val EXTRA_PACKAGE_NAME = "extra_package_name"
        const val EXTRA_APP_LABEL = "extra_app_label"
    }
}
