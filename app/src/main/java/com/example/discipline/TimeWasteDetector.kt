package com.example.discipline

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.reminders.ReminderChannels
import com.example.shield.InterventionMode
import com.example.shield.ShieldConfig
import com.example.shield.ShieldInterventionActivity
import com.example.shield.UsageStatsHelper
import com.example.timer.FocusTimerController
import com.example.timer.TimerPhase
import java.util.Locale

/**
 * Evaluates continuous non-productive foreground usage every 15 seconds:
 * - 0..9m: silent monitoring (resets on screen-off, calls, planned breaks, or productive apps)
 * - 10m: calm distraction warning notification
 * - 15m: stronger intervention screen with 5 healthy choices
 * - 20m: offers optional 15m temporary app restriction
 */
object TimeWasteDetector {

    private const val NOTIF_TIME_WASTE_ID = 7610
    private const val NOTIF_SERVICE_STOPPED_ID = 7611
    private var tickBucketCounter = 0

    suspend fun evaluateTick(
        context: Context,
        shieldConfig: ShieldConfig,
        disciplineRepo: DisciplineRepository
    ) {
        val appCtx = context.applicationContext
        val discConfig = disciplineRepo.getConfigSnapshot()

        // Periodically refresh screen-time breakdown buckets (~every 60s)
        tickBucketCounter++
        if (tickBucketCounter % 4 == 1 && UsageStatsHelper.hasUsageStatsPermission(appCtx)) {
            val breakdown = UsageStatsHelper.computeScreenTimeBreakdown(
                context = appCtx,
                productivePackages = discConfig.productiveWhitelistPackages + shieldConfig.whitelistedAppPackages,
                guardedPackages = shieldConfig.guardedAppPackages
            )
            disciplineRepo.updateScreenTimeBuckets(
                productiveMin = breakdown.productiveMinutes,
                recreationalMin = breakdown.recreationalMinutes
            )
        }

        // Detect unexpectedly stopped protection services
        if (!shieldConfig.masterAppDisabled && discConfig.dnsSafeSearchVpnEnabled) {
            if (!com.example.shield.AspectAdultDnsVpnService.isRunning.value) {
                disciplineRepo.setProtectionServiceStoppedAlert(true)
            } else {
                disciplineRepo.setProtectionServiceStoppedAlert(false)
            }
        }

        if (shieldConfig.masterAppDisabled || !discConfig.timeWasteDetectorEnabled) {
            resetTracking()
            return
        }

        val now = System.currentTimeMillis()
        val runtime = DisciplineRuntimeBus.timeWasteState.value

        // Honor active planned breaks or confirmed legitimate tasks
        if (runtime.plannedBreakUntilMs > now || runtime.confirmedLegitimateUntilMs > now) {
            return
        }

        // Do not count while screen is off (e.g., background audio playback) or during phone calls
        val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm != null && !pm.isInteractive) {
            resetTracking()
            return
        }
        if (isCallActive(appCtx)) {
            return
        }

        // Do not interrupt active Focus Work sessions inside Aspect Tracker
        val timerState = FocusTimerController.state.value
        if (timerState.running && timerState.phase == TimerPhase.WORK) {
            resetTracking()
            return
        }

        val fgPkg = UsageStatsHelper.queryMostRecentForegroundPackage(appCtx).orEmpty()
        if (fgPkg.isBlank() || isExcludedPackage(appCtx, fgPkg, discConfig, shieldConfig)) {
            resetTracking()
            return
        }

        val fgLabel = UsageStatsHelper.resolveAppLabel(appCtx, fgPkg)
        val nextSeconds = runtime.continuousSeconds + 15
        val nextStage = when {
            nextSeconds >= 20 * 60 -> TimeWasteStage.RESTRICT_20M
            nextSeconds >= 15 * 60 -> TimeWasteStage.STRONG_15M
            nextSeconds >= 10 * 60 -> TimeWasteStage.WARN_10M
            else -> TimeWasteStage.MONITOR
        }

        DisciplineRuntimeBus.updateTimeWasteState {
            it.copy(
                activePackage = fgPkg,
                activeLabel = fgLabel,
                continuousSeconds = nextSeconds,
                stage = nextStage
            )
        }

        when (nextStage) {
            TimeWasteStage.WARN_10M -> {
                if (runtime.warning10mNotifiedForPkg != fgPkg) {
                    DisciplineRuntimeBus.updateTimeWasteState { it.copy(warning10mNotifiedForPkg = fgPkg) }
                    post10MinWarningNotification(appCtx, fgPkg, fgLabel)
                }
            }
            TimeWasteStage.STRONG_15M -> {
                if (runtime.strong15mShownForPkg != fgPkg) {
                    DisciplineRuntimeBus.updateTimeWasteState { it.copy(strong15mShownForPkg = fgPkg) }
                    disciplineRepo.recordTimeWasteIntervention(won = false)
                    launchTimeWasteIntervention(appCtx, InterventionMode.TIME_WASTE_15M, fgPkg, fgLabel, nextSeconds / 60)
                }
            }
            TimeWasteStage.RESTRICT_20M -> {
                if (runtime.restrict20mShownForPkg != fgPkg) {
                    DisciplineRuntimeBus.updateTimeWasteState { it.copy(restrict20mShownForPkg = fgPkg) }
                    disciplineRepo.recordTimeWasteIntervention(won = false)
                    launchTimeWasteIntervention(appCtx, InterventionMode.TIME_WASTE_20M, fgPkg, fgLabel, nextSeconds / 60)
                }
            }
            TimeWasteStage.MONITOR -> Unit
        }
    }

    fun startPlannedBreak(minutes: Int = 5) {
        val until = System.currentTimeMillis() + minutes * 60_000L
        DisciplineRuntimeBus.updateTimeWasteState {
            TimeWasteRuntimeState(plannedBreakUntilMs = until)
        }
    }

    fun confirmLegitimateActivity(purpose: String, minutes: Int = 15) {
        val until = System.currentTimeMillis() + minutes * 60_000L
        DisciplineRuntimeBus.updateTimeWasteState {
            TimeWasteRuntimeState(
                confirmedLegitimateUntilMs = until,
                confirmedPurpose = purpose.take(80)
            )
        }
    }

    fun resetTracking() {
        val current = DisciplineRuntimeBus.timeWasteState.value
        if (current.continuousSeconds != 0 || current.stage != TimeWasteStage.MONITOR) {
            DisciplineRuntimeBus.updateTimeWasteState {
                TimeWasteRuntimeState(
                    plannedBreakUntilMs = it.plannedBreakUntilMs,
                    confirmedLegitimateUntilMs = it.confirmedLegitimateUntilMs,
                    confirmedPurpose = it.confirmedPurpose
                )
            }
        }
    }

    fun isCallActive(context: Context): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return am.mode == AudioManager.MODE_IN_CALL ||
            am.mode == AudioManager.MODE_IN_COMMUNICATION ||
            am.mode == AudioManager.MODE_RINGTONE
    }

    private fun isExcludedPackage(
        context: Context,
        pkg: String,
        discConfig: DisciplineConfig,
        shieldConfig: ShieldConfig
    ): Boolean {
        if (pkg == context.packageName) return true
        if (pkg in ESSENTIAL_SYSTEM_PACKAGES) return true
        if (pkg in discConfig.productiveWhitelistPackages) return true
        if (pkg in shieldConfig.whitelistedAppPackages) return true
        val lower = pkg.lowercase(Locale.US)
        if (lower.contains("launcher") || lower.contains("dialer") ||
            lower.contains("incallui") || lower.contains("telecom") ||
            lower.contains("keyboard") || lower.contains("inputmethod") ||
            lower.contains("clock") || lower.contains("calculator") ||
            lower.contains("maps") || lower.contains("camera") ||
            lower.contains("permissioncontroller")
        ) {
            return true
        }
        val homePkg = resolveHomePackage(context)
        if (homePkg != null && pkg == homePkg) return true
        return false
    }

    private fun resolveHomePackage(context: Context): String? {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.resolveActivity(homeIntent, PackageManager.ResolveInfoFlags.of(0L))
                    ?.activityInfo?.packageName
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.resolveActivity(homeIntent, 0)?.activityInfo?.packageName
            }
        }.getOrNull()
    }

    private fun post10MinWarningNotification(context: Context, pkg: String, label: String) {
        if (!UsageStatsHelper.hasNotificationPermission(context)) return
        ReminderChannels.ensureCreated(context)

        val actionIntent = Intent(context, ShieldInterventionActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(ShieldInterventionActivity.EXTRA_MODE, InterventionMode.TIME_WASTE_15M.name)
            putExtra(ShieldInterventionActivity.EXTRA_PACKAGE_NAME, pkg)
            putExtra(ShieldInterventionActivity.EXTRA_APP_NAME, label)
            putExtra(
                ShieldInterventionActivity.EXTRA_REASON,
                "You have spent 10 minutes on non-productive activities. Take control of your time."
            )
        }
        val pi = PendingIntent.getActivity(
            context,
            NOTIF_TIME_WASTE_ID,
            actionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, ReminderChannels.CHANNEL_TIME_WASTE)
            .setSmallIcon(R.drawable.ic_stat_aspect)
            .setContentTitle("10-Minute Focus Notice")
            .setContentText("You have spent 10 minutes on non-productive activities. Take control of your time.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "You have spent 10 minutes on non-productive activities ($label). Tap to start studying, take a 5m break, or confirm your purpose."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .addAction(0, "Take Control", pi)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_TIME_WASTE_ID, notification)
    }

    private fun launchTimeWasteIntervention(
        context: Context,
        mode: InterventionMode,
        pkg: String,
        label: String,
        minutesUsed: Int
    ) {
        val intent = Intent(context, ShieldInterventionActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(ShieldInterventionActivity.EXTRA_MODE, mode.name)
            putExtra(ShieldInterventionActivity.EXTRA_PACKAGE_NAME, pkg)
            putExtra(ShieldInterventionActivity.EXTRA_APP_NAME, label)
            putExtra(
                ShieldInterventionActivity.EXTRA_REASON,
                "You have spent $minutesUsed consecutive minutes on $label. Take control of your time."
            )
        }
        runCatching { context.startActivity(intent) }
    }
}
