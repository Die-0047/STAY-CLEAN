package com.example.shield

import android.Manifest
import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.text.TextUtils
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.reminders.ReminderChannels
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object UsageStatsHelper {

    private val iconCache = ConcurrentHashMap<String, Bitmap>()

    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun isVpnConsentGranted(context: Context): Boolean =
        android.net.VpnService.prepare(context) == null

    fun checkPermissions(context: Context): ShieldPermissionStatus {
        return ShieldPermissionStatus(
            overlayEnabled = canDrawOverlays(context),
            accessibilityEnabled = isAccessibilityServiceEnabled(context),
            usageAccessGranted = hasUsageStatsPermission(context),
            notificationsGranted = hasNotificationPermission(context),
            notificationListenerEnabled = isNotificationListenerEnabled(context),
            cameraGranted = hasCameraPermission(context),
            batteryOptimizationIgnored = isIgnoringBatteryOptimizations(context),
            vpnConsentGranted = isVpnConsentGranted(context),
            dnsSafeSearchVpnRunning = AspectAdultDnsVpnService.isRunning.value
        )
    }

    fun hasCameraPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(false)
    }

    fun isNotificationListenerEnabled(context: Context): Boolean {
        val expectedComponent = ComponentName(context, AspectNotificationSilencerService::class.java)
        val enabledListeners = runCatching {
            Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        }.getOrNull() ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledListeners)
        while (splitter.hasNext()) {
            val comp = ComponentName.unflattenFromString(splitter.next())
            if (comp != null && comp == expectedComponent) {
                return true
            }
        }
        return false
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val expectedComponent = ComponentName(context, AspectShieldAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val componentStr = splitter.next()
            val enabledComponent = ComponentName.unflattenFromString(componentStr)
            if (enabledComponent != null && enabledComponent == expectedComponent) {
                return true
            }
        }
        return false
    }

    @Suppress("DEPRECATION")
    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun listLaunchableApps(context: Context): List<InstalledAppInfo> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }

        val seen = HashSet<String>()
        val result = mutableListOf<InstalledAppInfo>()
        for (ri in resolved) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg == context.packageName || !seen.add(pkg)) continue
            val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
            result.add(InstalledAppInfo(packageName = pkg, label = label))
        }
        return result.sortedBy { it.label.lowercase(Locale.getDefault()) }
    }

    fun resolveAppLabel(context: Context, packageName: String): String {
        val pm = context.packageManager
        return runCatching {
            val ai = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(ai).toString()
        }.getOrElse {
            packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }

    fun queryTodayUsageMinutesByPackage(context: Context): Map<String, Int> {
        if (!hasUsageStatsPermission(context)) return emptyMap()
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return emptyMap()

        val startOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val now = System.currentTimeMillis()

        val stats = runCatching {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startOfDay, now)
        }.getOrNull() ?: return emptyMap()

        val totalsMs = mutableMapOf<String, Long>()
        for (item in stats) {
            if (item.lastTimeUsed < startOfDay) continue
            val fg = item.totalTimeInForeground
            if (fg <= 0L) continue
            totalsMs[item.packageName] = (totalsMs[item.packageName] ?: 0L) + fg
        }

        return totalsMs.mapValues { (_, ms) -> (ms / 60_000L).toInt() }
            .filterValues { it > 0 }
    }

    /**
     * Accurately calculates today's foreground minutes for a specific package using
     * UsageStatsManager.queryEvents. Starts querying 6 hours before local midnight so
     * sessions crossing 00:00 are clamped accurately to midnight, and closes open sessions
     * on PAUSED, STOPPED, SCREEN_NON_INTERACTIVE, KEYGUARD_SHOWN, or another app resuming
     * so crashes and screen-off sleep never inflate today's screen time.
     */
    @Suppress("DEPRECATION")
    fun queryTodayPackageForegroundMinutes(context: Context, targetPackage: String): Int {
        if (!hasUsageStatsPermission(context) || targetPackage.isBlank()) return 0
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return 0

        val startOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val queryStart = startOfDay - (6L * 60L * 60L * 1000L)
        val now = System.currentTimeMillis()

        val events = runCatching { usm.queryEvents(queryStart, now) }.getOrNull() ?: return 0
        val event = UsageEvents.Event()
        var totalForegroundMs = 0L
        var activeStartMs: Long? = null

        val resumeTypes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            setOf(UsageEvents.Event.ACTIVITY_RESUMED, UsageEvents.Event.MOVE_TO_FOREGROUND)
        } else {
            setOf(UsageEvents.Event.MOVE_TO_FOREGROUND)
        }
        val pauseTypes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            setOf(
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED,
                UsageEvents.Event.MOVE_TO_BACKGROUND
            )
        } else {
            setOf(UsageEvents.Event.MOVE_TO_BACKGROUND)
        }
        // SCREEN_NON_INTERACTIVE = 16, KEYGUARD_SHOWN = 17
        val screenOffOrLockTypes = setOf(16, 17)

        fun closeOpenSession(endTs: Long) {
            val start = activeStartMs ?: return
            val clampedStart = maxOf(start, startOfDay)
            val clampedEnd = minOf(endTs, now)
            if (clampedEnd > clampedStart) {
                totalForegroundMs += (clampedEnd - clampedStart)
            }
            activeStartMs = null
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val ts = event.timeStamp
            when {
                event.eventType in screenOffOrLockTypes -> {
                    closeOpenSession(ts)
                }
                event.eventType in resumeTypes -> {
                    if (event.packageName == targetPackage) {
                        if (activeStartMs == null) {
                            activeStartMs = ts
                        }
                    } else if (activeStartMs != null) {
                        // Cap orphaned session at the next foreground app event
                        closeOpenSession(ts)
                    }
                }
                event.eventType in pauseTypes && event.packageName == targetPackage -> {
                    if (activeStartMs != null) {
                        closeOpenSession(ts)
                    } else if (ts > startOfDay) {
                        // Unmatched opening pause after midnight -> clamp start to 00:00
                        totalForegroundMs += (ts - startOfDay)
                    }
                }
            }
        }

        // Include any currently open foreground session up to now
        closeOpenSession(now)

        return (totalForegroundMs / 60_000L).toInt().coerceAtLeast(0)
    }

    /**
     * Fallback foreground package resolver using recent UsageEvents when rootInActiveWindow is null.
     */
    @Suppress("DEPRECATION")
    fun queryMostRecentForegroundPackage(context: Context): String? {
        if (!hasUsageStatsPermission(context)) return null
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return null
        val now = System.currentTimeMillis()
        val events = runCatching { usm.queryEvents(now - 60_000L, now) }.getOrNull() ?: return null
        val event = UsageEvents.Event()
        val resumeTypes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            setOf(UsageEvents.Event.ACTIVITY_RESUMED, UsageEvents.Event.MOVE_TO_FOREGROUND)
        } else {
            setOf(UsageEvents.Event.MOVE_TO_FOREGROUND)
        }
        var latestPkg: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType in resumeTypes && !event.packageName.isNullOrBlank()) {
                latestPkg = event.packageName
            }
        }
        return latestPkg
    }

    fun loadAppIconBitmap(context: Context, packageName: String, sizePx: Int = 96): Bitmap? {
        iconCache[packageName]?.let { return it }
        val drawable = runCatching {
            context.packageManager.getApplicationIcon(packageName)
        }.getOrNull() ?: return null

        val bmp = runCatching {
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bitmap
        }.getOrNull() ?: return null

        iconCache[packageName] = bmp
        return bmp
    }

    fun buildUsageSummaries(
        context: Context,
        limits: Map<String, Int>
    ): List<AppUsageSummary> {
        val usageMap = queryTodayUsageMinutesByPackage(context)
        val combinedPackages = (usageMap.keys + limits.keys)
            .filterNot { it == context.packageName || it.startsWith("com.android.systemui") }

        return combinedPackages.map { pkg ->
            AppUsageSummary(
                packageName = pkg,
                appName = resolveAppLabel(context, pkg),
                usedMinutesToday = usageMap[pkg] ?: 0,
                limitMinutes = limits[pkg]
            )
        }.sortedWith(
            compareByDescending<AppUsageSummary> { it.usedMinutesToday }
                .thenBy { it.appName.lowercase(Locale.getDefault()) }
        )
    }

    fun postShieldNotification(
        context: Context,
        notifId: Int,
        title: String,
        body: String
    ) {
        if (!hasNotificationPermission(context)) return
        ReminderChannels.ensureCreated(context)
        val openIntent = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, ReminderChannels.CHANNEL_SHIELD_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_aspect)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(notifId, notification)
    }

    /**
     * Analyses recent 5-minute foreground app-switch frequency, recreational bursts,
     * and late-night activity for the Random AI Check-In & Guardian Engine.
     */
    @Suppress("DEPRECATION")
    fun analyzeRecentBehavior(
        context: Context,
        recreationalPackages: Set<String>
    ): com.example.discipline.RecentBehaviorInsight {
        val lateNight = com.example.discipline.isLateNightHours()
        if (!hasUsageStatsPermission(context)) {
            return com.example.discipline.RecentBehaviorInsight(
                lateNightActive = lateNight,
                summaryNote = if (lateNight) "Late-night activity window" else "Check-in ready"
            )
        }
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return com.example.discipline.RecentBehaviorInsight(lateNightActive = lateNight)

        val now = System.currentTimeMillis()
        val events = runCatching { usm.queryEvents(now - 5L * 60_000L, now) }.getOrNull()
            ?: return com.example.discipline.RecentBehaviorInsight(lateNightActive = lateNight)

        val resumeTypes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            setOf(UsageEvents.Event.ACTIVITY_RESUMED, UsageEvents.Event.MOVE_TO_FOREGROUND)
        } else {
            setOf(UsageEvents.Event.MOVE_TO_FOREGROUND)
        }
        val event = UsageEvents.Event()
        var lastPkg = ""
        var switches = 0
        var latestPkg = ""
        var recSwitches = 0
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType in resumeTypes && !event.packageName.isNullOrBlank()) {
                val p = event.packageName
                if (p != context.packageName && p != "com.android.systemui") {
                    if (p != lastPkg) {
                        switches++
                        lastPkg = p
                        if (p in recreationalPackages || p in com.example.discipline.KNOWN_RECREATIONAL_PACKAGES) {
                            recSwitches++
                        }
                    }
                    latestPkg = p
                }
            }
        }
        val topLabel = if (latestPkg.isNotBlank()) resolveAppLabel(context, latestPkg) else ""
        val burst = switches >= 4 || recSwitches >= 2
        val note = when {
            switches >= 5 -> "Rapid switching ($switches apps in 5m)"
            recSwitches >= 2 -> "Frequent social/gaming switches"
            lateNight -> "Late-night phone usage"
            topLabel.isNotBlank() -> "Active in $topLabel"
            else -> "Steady screen check"
        }
        return com.example.discipline.RecentBehaviorInsight(
            switchesLast5Min = switches,
            topRecentPackage = latestPkg,
            topRecentLabel = topLabel,
            recreationalBurstDetected = burst,
            lateNightActive = lateNight,
            summaryNote = note
        )
    }

    /**
     * Classifies today's UsageStats foreground minutes into Productive, Recreational, and Neutral buckets.
     */
    fun computeScreenTimeBreakdown(
        context: Context,
        productivePackages: Set<String>,
        guardedPackages: Set<String>
    ): com.example.discipline.ScreenTimeBreakdown {
        val usageMap = queryTodayUsageMinutesByPackage(context)
        var total = 0
        var prod = 0
        var rec = 0
        var neutral = 0
        for ((pkg, min) in usageMap) {
            if (pkg == context.packageName || pkg.startsWith("com.android.systemui")) continue
            total += min
            when {
                pkg in productivePackages || pkg in com.example.discipline.DEFAULT_PRODUCTIVE_APP_PACKAGES -> prod += min
                pkg in guardedPackages || pkg in com.example.discipline.KNOWN_RECREATIONAL_PACKAGES -> rec += min
                else -> neutral += min
            }
        }
        return com.example.discipline.ScreenTimeBreakdown(
            totalMinutes = total,
            productiveMinutes = prod,
            recreationalMinutes = rec,
            neutralMinutes = neutral,
            lateNightMinutes = if (com.example.discipline.isLateNightHours()) rec else 0
        )
    }
}
