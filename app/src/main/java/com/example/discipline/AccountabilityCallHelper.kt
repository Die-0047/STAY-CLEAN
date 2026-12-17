package com.example.discipline

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.R
import com.example.reminders.ReminderChannels
import com.example.shield.InterventionMode
import com.example.shield.ShieldInterventionActivity

private const val TAG = "AccountabilityCall"
private const val NOTIF_ACCOUNTABILITY_ID = 4602

/**
 * Handles Accountability Calling when Adult Content Shield catches restricted content.
 * Uses Android's zero-permission ACTION_DIAL (`tel:<number>`) so it requires zero sensitive
 * CALL_PHONE runtime permissions, works on every Android version, and pre-fills the dialer
 * with the user's chosen trusted accountability contact.
 */
object AccountabilityCallHelper {

    fun sanitizePhoneNumber(raw: String): String {
        val trimmed = raw.trim()
        val sb = StringBuilder()
        trimmed.forEachIndexed { idx, ch ->
            when {
                ch.isDigit() -> sb.append(ch)
                ch == '+' && idx == 0 -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun isValidPhoneNumber(raw: String): Boolean =
        sanitizePhoneNumber(raw).count { it.isDigit() } >= 6

    fun buildDialIntent(phoneNumber: String): Intent? {
        val clean = sanitizePhoneNumber(phoneNumber)
        if (clean.count { it.isDigit() } < 6) return null
        return Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
    }

    fun launchDialer(context: Context, phoneNumber: String): Boolean {
        val dialIntent = buildDialIntent(phoneNumber) ?: return false
        return runCatching {
            context.applicationContext.startActivity(dialIntent)
            true
        }.onFailure { err ->
            Log.w(TAG, "Unable to launch system dialer", err)
        }.getOrDefault(false)
    }

    /**
     * Triggered when Adult Content Shield intercepts restricted adult content (browser or DNS).
     * Applies a 30-second cooldown so burst subdomain requests don't stack notifications/dialers.
     */
    suspend fun onAdultContentDetected(
        context: Context,
        source: String
    ): Boolean {
        val appCtx = context.applicationContext
        val repo = DisciplineRepository(appCtx)
        val cfg = repo.getConfigSnapshot()
        if (!cfg.accountabilityCallEnabled || !cfg.hasValidAccountabilityNumber) return false
        if (!DisciplineRuntimeBus.shouldTriggerAccountabilityCall()) return false

        repo.recordAccountabilityCallTriggered()
        val contactLabel = cfg.displayContactLabel()
        val phone = sanitizePhoneNumber(cfg.accountabilityPhoneNumber)

        postAccountabilityCallNotification(
            context = appCtx,
            contactLabel = contactLabel,
            phoneNumber = phone,
            source = source
        )

        if (cfg.accountabilityAutoLaunchDialer) {
            return launchDialer(appCtx, phone)
        } else {
            launchAccountabilityIntervention(
                context = appCtx,
                contactLabel = contactLabel,
                phoneNumber = phone
            )
            return true
        }
    }

    fun launchAccountabilityIntervention(
        context: Context,
        contactLabel: String,
        phoneNumber: String
    ) {
        val intent = Intent(context.applicationContext, ShieldInterventionActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(ShieldInterventionActivity.EXTRA_MODE, InterventionMode.ADULT_ACCOUNTABILITY_CALL.name)
            putExtra(ShieldInterventionActivity.EXTRA_PACKAGE_NAME, phoneNumber)
            putExtra(ShieldInterventionActivity.EXTRA_APP_NAME, contactLabel)
            putExtra(
                ShieldInterventionActivity.EXTRA_REASON,
                "Adult Content Shield triggered — call $contactLabel ($phoneNumber) for support or take a calm reset."
            )
        }
        runCatching { context.applicationContext.startActivity(intent) }
    }

    fun postAccountabilityCallNotification(
        context: Context,
        contactLabel: String,
        phoneNumber: String,
        source: String
    ) {
        ReminderChannels.ensureCreated(context)
        val dialIntent = buildDialIntent(phoneNumber) ?: return
        val dialPendingIntent = PendingIntent.getActivity(
            context,
            NOTIF_ACCOUNTABILITY_ID,
            dialIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val screenIntent = Intent(context, ShieldInterventionActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(ShieldInterventionActivity.EXTRA_MODE, InterventionMode.ADULT_ACCOUNTABILITY_CALL.name)
            putExtra(ShieldInterventionActivity.EXTRA_PACKAGE_NAME, phoneNumber)
            putExtra(ShieldInterventionActivity.EXTRA_APP_NAME, contactLabel)
            putExtra(
                ShieldInterventionActivity.EXTRA_REASON,
                "Adult Content Shield triggered ($source) — Accountability Call ready for $contactLabel."
            )
        }
        val screenPendingIntent = PendingIntent.getActivity(
            context,
            NOTIF_ACCOUNTABILITY_ID + 1,
            screenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, ReminderChannels.CHANNEL_TIME_WASTE)
            .setSmallIcon(R.drawable.ic_stat_aspect)
            .setContentTitle("Accountability Call Ready: $contactLabel")
            .setContentText("Adult content blocked. Tap to call $contactLabel ($phoneNumber) or reset calmly.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Adult content was blocked on-device. Call $contactLabel ($phoneNumber) right away or open a 60-second Urge Reset."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .setContentIntent(screenPendingIntent)
            .addAction(0, "Call $contactLabel", dialPendingIntent)
            .build()

        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || nm.areNotificationsEnabled()) {
            runCatching { nm.notify(NOTIF_ACCOUNTABILITY_ID, notification) }
        }
    }
}
