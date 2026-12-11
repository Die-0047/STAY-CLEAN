package com.example.shield

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.data.CbseStudyPrepRepository
import com.example.data.DevicePreferences
import com.example.data.DevicePreferencesRepository
import com.example.data.daysUntilIsoDate
import com.example.data.format12h
import com.example.data.todayIsoDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class AspectShieldAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var shieldRepo: ShieldPreferencesRepository
    private lateinit var devicePrefsRepo: DevicePreferencesRepository
    private lateinit var cbsePrepRepo: CbseStudyPrepRepository
    private lateinit var pauseOverlayController: PauseOverlayController
    private lateinit var realityPillController: FloatingRealityPillController

    @Volatile
    private var currentConfig: ShieldConfig = ShieldConfig()

    @Volatile
    private var currentDevicePrefs: DevicePreferences = DevicePreferences()

    @Volatile
    private var preloadedOverlayBitmap: Bitmap? = null

    @Volatile
    private var activeForegroundPackage: String = ""

    @Volatile
    private var defaultLauncherPackage: String? = null

    @Volatile
    private var imePackages: Set<String> = emptySet()

    private var monitorJob: Job? = null
    private var screenReceiverRegistered: Boolean = false
    private var lastShortBackPressMs: Long = 0L
    private var lastWebsiteCheckMs: Long = 0L
    private var lastUsageCheckMs: Long = 0L
    private var cachedTodayUsage: Map<String, Int> = emptyMap()

    private val screenLifecycleReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    mainHandler.post {
                        if (::pauseOverlayController.isInitialized) {
                            pauseOverlayController.dismiss()
                        }
                        if (::realityPillController.isInitialized) {
                            realityPillController.dismiss()
                        }
                    }
                }
                Intent.ACTION_SCREEN_ON -> {
                    serviceScope.launch {
                        delay(350L)
                        verifyForegroundAndEnforceRelock(expectedPackage = null)
                    }
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        ShieldRuntimeBridge.ensureInitialized(applicationContext)
        shieldRepo = ShieldPreferencesRepository(applicationContext)
        devicePrefsRepo = DevicePreferencesRepository(applicationContext)
        cbsePrepRepo = CbseStudyPrepRepository(applicationContext)
        pauseOverlayController = PauseOverlayController(
            hostContext = this,
            useAccessibilityOverlay = true
        )
        realityPillController = FloatingRealityPillController(
            hostContext = this,
            useAccessibilityOverlay = true
        )

        refreshSystemIgnoredPackages()
        registerScreenReceiver()

        ShieldRuntimeBridge.registerRelockListener { expiredPkg ->
            serviceScope.launch {
                verifyForegroundAndEnforceRelock(expectedPackage = expiredPkg)
            }
        }

        serviceScope.launch {
            devicePrefsRepo.preferencesFlow.collect { prefs ->
                currentDevicePrefs = prefs
            }
        }

        serviceScope.launch {
            shieldRepo.configFlow.collect { cfg ->
                val bgChanged = cfg.overlayBackgroundMode != currentConfig.overlayBackgroundMode ||
                    cfg.customOverlayImageVersion != currentConfig.customOverlayImageVersion ||
                    preloadedOverlayBitmap == null
                currentConfig = cfg
                if (!cfg.floatingRealityPillEnabled && ::realityPillController.isInitialized) {
                    realityPillController.dismiss()
                }
                if (bgChanged) {
                    preloadedOverlayBitmap = withContext(Dispatchers.IO) {
                        OverlayBackgroundStore.loadOrGetCachedBackground(
                            context = applicationContext,
                            mode = cfg.overlayBackgroundMode
                        )
                    }
                }
            }
        }

        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            while (true) {
                delay(15_000L)
                runPeriodicChecks()
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return

        if (isCallOrHomeCollision(pkg)) {
            if (::pauseOverlayController.isInitialized && pauseOverlayController.isShowing) {
                mainHandler.post { pauseOverlayController.dismiss() }
            }
            if (::realityPillController.isInitialized && realityPillController.isShowing) {
                realityPillController.dismiss()
            }
            activeForegroundPackage = pkg
            return
        }

        if (shouldIgnorePackage(pkg)) {
            if (pkg == applicationContext.packageName && ::realityPillController.isInitialized && realityPillController.isShowing) {
                realityPillController.dismiss()
            }
            return
        }

        val config = currentConfig
        val eventType = event.eventType

        if (::pauseOverlayController.isInitialized && pauseOverlayController.isShowing) {
            return
        }

        if (ShieldRuntimeBridge.isInHomeExitCooldown()) {
            return
        }

        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val verifiedPkg = resolveVerifiedForegroundPackage(fallbackPkg = pkg)
            if (shouldIgnorePackage(verifiedPkg)) {
                if (::realityPillController.isInitialized && realityPillController.isShowing) {
                    realityPillController.dismiss()
                }
                return
            }

            val previousPkg = activeForegroundPackage
            activeForegroundPackage = verifiedPkg

            if (verifiedPkg != previousPkg ||
                ShieldRuntimeBridge.isTemporaryAccessExpired(verifiedPkg, applicationContext)
            ) {
                evaluateAppEntry(verifiedPkg, config)
            } else {
                updateRealityPillForForeground(verifiedPkg, config)
            }
        }

        if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
            eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        ) {
            val effectiveGuarded = effectiveGuardedPackages(config)
            if (config.pauseEnabled &&
                config.periodicReminderEnabled &&
                pkg in effectiveGuarded &&
                ShieldRuntimeBridge.isTemporaryAccessExpired(pkg, applicationContext)
            ) {
                val verified = resolveVerifiedForegroundPackage(fallbackPkg = pkg)
                if (verified == pkg) {
                    ShieldRuntimeBridge.revokeTemporaryAccess(pkg, applicationContext)
                    val appLabel = UsageStatsHelper.resolveAppLabel(applicationContext, pkg)
                    triggerMindfulPause(pkg, appLabel, config, isRelock = true)
                    return
                }
            }

            // 1. Non-destructive Reels & Shorts blocking
            if (isShortFormFeedSupportedPackage(pkg, config)) {
                val root = runCatching { rootInActiveWindow }.getOrNull()
                if (root != null) {
                    val detectedLabel = detectShortFormFeed(root, pkg, config)
                    if (detectedLabel != null) {
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastShortBackPressMs > 1_800L) {
                            lastShortBackPressMs = now
                            performGlobalAction(GLOBAL_ACTION_BACK)
                            serviceScope.launch {
                                shieldRepo.recordReelOrShortBlocked()
                            }
                            UsageStatsHelper.postShieldNotification(
                                context = applicationContext,
                                notifId = 7301,
                                title = "$detectedLabel Blocked",
                                body = "Short-form feed closed. You can keep using the rest of the app normally."
                            )
                        }
                    }
                }
            }

            // 2. Mobile Browser Website & Keyword Blocker
            if (pkg in SUPPORTED_BROWSERS &&
                (config.blockedWebsites.isNotEmpty() || config.blockedBrowserKeywords.isNotEmpty())
            ) {
                val now = SystemClock.elapsedRealtime()
                if (now - lastWebsiteCheckMs > 900L) {
                    lastWebsiteCheckMs = now
                    val root = runCatching { rootInActiveWindow }.getOrNull()
                    if (root != null) {
                        val observedBarText = extractBrowserAddressOrQuery(root, pkg)
                        if (!observedBarText.isNullOrBlank()) {
                            val matchedSite = config.blockedWebsites.firstOrNull { rule ->
                                matchesWebsiteRule(observedBarText, rule)
                            }
                            val matchedKeyword = if (matchedSite == null) {
                                config.blockedBrowserKeywords.firstOrNull { kw ->
                                    matchesBrowserKeyword(observedBarText, kw)
                                }
                            } else {
                                null
                            }

                            val matchLabel = matchedSite ?: matchedKeyword?.let { "Keyword: \"$it\"" }
                            if (matchLabel != null && !ShieldRuntimeBridge.isInInterventionCooldown(pkg, 3_000L)) {
                                ShieldRuntimeBridge.markInterventionLaunched(pkg)
                                performGlobalAction(GLOBAL_ACTION_BACK)
                                serviceScope.launch { shieldRepo.recordDistractionBlocked() }
                                launchActivityIntervention(
                                    mode = InterventionMode.WEBSITE_BLOCK,
                                    targetPackage = pkg,
                                    targetName = matchLabel,
                                    reason = if (matchedSite != null) {
                                        "Blocked website rule: $matchedSite"
                                    } else {
                                        "Blocked browser keyword: \"$matchedKeyword\""
                                    }
                                )
                            }
                        }
                    }
                }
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

    private fun updateRealityPillForForeground(pkg: String, config: ShieldConfig) {
        if (!::realityPillController.isInitialized) return
        if (!config.floatingRealityPillEnabled || pauseOverlayController.isShowing) {
            realityPillController.dismiss()
            return
        }
        val remMin = ShieldRuntimeBridge.getTemporaryAccessRemainingMinutes(pkg, applicationContext) ?: 0
        if (remMin > 0 && pkg in effectiveGuardedPackages(config)) {
            val appLabel = UsageStatsHelper.resolveAppLabel(applicationContext, pkg)
            realityPillController.showOrUpdate(
                appName = appLabel,
                remainingMinutes = remMin,
                onSnapBack = {
                    ShieldRuntimeBridge.markHomeExitCooldown(1_200L)
                    ShieldRuntimeBridge.revokeTemporaryAccess(pkg, applicationContext)
                    serviceScope.launch { shieldRepo.recordDistractionBlocked() }
                    val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(MainActivity.EXTRA_OPEN_TAB, PauseOverlayController.DETOUR_TIMER)
                    }
                    runCatching { startActivity(launchIntent) }
                }
            )
        } else {
            realityPillController.dismiss()
        }
    }

    private fun verifyForegroundAndEnforceRelock(expectedPackage: String?) {
        val config = currentConfig
        if (!config.pauseEnabled || !config.periodicReminderEnabled) return
        if (::pauseOverlayController.isInitialized && pauseOverlayController.isShowing) return
        if (ShieldRuntimeBridge.isInHomeExitCooldown()) return

        val verifiedPkg = resolveVerifiedForegroundPackage(fallbackPkg = activeForegroundPackage)
        if (verifiedPkg.isBlank() || shouldIgnorePackage(verifiedPkg)) return
        if (expectedPackage != null && verifiedPkg != expectedPackage) return
        if (verifiedPkg !in effectiveGuardedPackages(config)) return

        if (!ShieldRuntimeBridge.hasActiveTemporaryAccess(verifiedPkg, applicationContext)) {
            ShieldRuntimeBridge.revokeTemporaryAccess(verifiedPkg, applicationContext)
            val appLabel = UsageStatsHelper.resolveAppLabel(applicationContext, verifiedPkg)
            triggerMindfulPause(verifiedPkg, appLabel, config, isRelock = true)
        }
    }

    private fun resolveVerifiedForegroundPackage(fallbackPkg: String): String {
        val activeRootPkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
        if (!activeRootPkg.isNullOrBlank() && !shouldIgnorePackage(activeRootPkg)) {
            return activeRootPkg
        }
        val usageRecent = UsageStatsHelper.queryMostRecentForegroundPackage(applicationContext)
        if (!usageRecent.isNullOrBlank() && !shouldIgnorePackage(usageRecent)) {
            return usageRecent
        }
        return fallbackPkg
    }

    private fun evaluateAppEntry(pkg: String, config: ShieldConfig) {
        if (ShieldRuntimeBridge.isInInterventionCooldown(pkg)) return
        val appLabel = UsageStatsHelper.resolveAppLabel(applicationContext, pkg)
        val activeProfile = config.resolveActiveFocusProfile()
        val effectiveGuarded = effectiveGuardedPackages(config)

        // YouTube "Lecture Guard" Mode: allow studying a specific chapter on YouTube with 10-min check-ins
        if (pkg == PKG_YOUTUBE) {
            val lectureGuard = ShieldRuntimeBridge.getActiveLectureGuard(applicationContext)
            if (lectureGuard != null) {
                if (lectureGuard.isCheckInDue()) {
                    triggerYouTubeLectureCheckIn(lectureGuard.chapterTopic, config)
                } else if (::realityPillController.isInitialized) {
                    realityPillController.dismiss()
                }
                return
            }
        }

        // Allow whitelisted study apps inside the active Focus Profile
        if (activeProfile != null && pkg in activeProfile.allowedStudyPackages) {
            if (::realityPillController.isInitialized) realityPillController.dismiss()
            return
        }

        // Priority 1: Manual Focus Session strict block
        if (config.isManualFocusActive()) {
            val targets = config.manualFocusSessionPackages.ifEmpty { effectiveGuarded }
            if (pkg in targets) {
                val minsLeft = (((config.manualFocusSessionEndMs - System.currentTimeMillis()) / 60_000L) + 1)
                    .coerceAtLeast(1)
                ShieldRuntimeBridge.markInterventionLaunched(pkg)
                serviceScope.launch { shieldRepo.recordDistractionBlocked() }
                launchActivityIntervention(
                    mode = InterventionMode.FOCUS_BLOCK,
                    targetPackage = pkg,
                    targetName = appLabel,
                    reason = "${config.manualFocusSessionLabel} active (${minsLeft}m left)"
                )
                return
            }
        }

        // Priority 1.5: Active Focus Mode Profile with STRICT_LOCK
        if (activeProfile != null &&
            activeProfile.strictness() == ProfileStrictness.STRICT_LOCK &&
            pkg in effectiveGuarded
        ) {
            ShieldRuntimeBridge.markInterventionLaunched(pkg)
            serviceScope.launch { shieldRepo.recordDistractionBlocked() }
            launchActivityIntervention(
                mode = InterventionMode.FOCUS_BLOCK,
                targetPackage = pkg,
                targetName = appLabel,
                reason = "${activeProfile.name} (Strict Zero-Bypass Profile active)"
            )
            return
        }

        // Priority 2: Auto-Block synced with Focus Timer & Study / No-Screen blocks
        val sync = ShieldRuntimeBridge.syncState.value
        if (config.autoBlockWithStudyAndTimer && sync.isAutoBlockEngaged() && pkg in effectiveGuarded) {
            ShieldRuntimeBridge.markInterventionLaunched(pkg)
            serviceScope.launch { shieldRepo.recordDistractionBlocked() }
            launchActivityIntervention(
                mode = InterventionMode.FOCUS_BLOCK,
                targetPackage = pkg,
                targetName = appLabel,
                reason = "Auto-blocked during ${sync.activeReasonLabel()}"
            )
            return
        }

        // Priority 2.5: Bedtime Wind-Down Lock (<11 PM sleep habit protection)
        if (isBedtimeLockActiveNow(config) && pkg in effectiveGuarded) {
            ShieldRuntimeBridge.markInterventionLaunched(pkg)
            serviceScope.launch { shieldRepo.recordDistractionBlocked() }
            launchActivityIntervention(
                mode = InterventionMode.SCHEDULE_BLOCK,
                targetPackage = pkg,
                targetName = appLabel,
                reason = "Bedtime Wind-Down (${format12h(config.bedtimeStartHHmm)} \u2013 ${format12h(config.bedtimeEndHHmm)}) \u2014 Protect your Sleep <11 PM streak"
            )
            return
        }

        // Priority 3: Custom Blocking Schedules
        val activeSchedule = config.customSchedules.firstOrNull { schedule ->
            isScheduleActiveNow(schedule) && (schedule.packages.isEmpty() || pkg in schedule.packages)
        }
        if (activeSchedule != null && (pkg in activeSchedule.packages || pkg in effectiveGuarded)) {
            val minsLeft = minutesUntilScheduleEnds(activeSchedule) ?: 0
            ShieldRuntimeBridge.markInterventionLaunched(pkg)
            serviceScope.launch { shieldRepo.recordDistractionBlocked() }
            launchActivityIntervention(
                mode = InterventionMode.SCHEDULE_BLOCK,
                targetPackage = pkg,
                targetName = appLabel,
                reason = "${activeSchedule.name} (${formatMinutesReadable(minsLeft)} left)"
            )
            return
        }

        // Priority 4: Daily App Limits
        val limitMinutes = config.appDailyLimits[pkg]
        if (limitMinutes != null && limitMinutes > 0) {
            val used = UsageStatsHelper.queryTodayPackageForegroundMinutes(applicationContext, pkg)
                .takeIf { it > 0 } ?: getCachedUsageMinutes(pkg)
            if (used >= limitMinutes) {
                ShieldRuntimeBridge.markInterventionLaunched(pkg)
                serviceScope.launch { shieldRepo.recordDistractionBlocked() }
                maybeNotifyLimit(pkg, appLabel, used, limitMinutes, exceeded = true)
                launchActivityIntervention(
                    mode = InterventionMode.LIMIT_REACHED,
                    targetPackage = pkg,
                    targetName = appLabel,
                    reason = "Daily limit reached ($used / $limitMinutes min used today)"
                )
                return
            } else if (used >= (limitMinutes * 0.8f).toInt().coerceAtLeast(1)) {
                maybeNotifyLimit(pkg, appLabel, used, limitMinutes, exceeded = false)
            }
        }

        // Priority 5: 4-Step Mindful Pause Overlay + Mid-Session Reality Pill
        if (config.pauseEnabled && pkg in effectiveGuarded) {
            if (!ShieldRuntimeBridge.hasActiveTemporaryAccess(pkg, applicationContext)) {
                ShieldRuntimeBridge.revokeTemporaryAccess(pkg, applicationContext)
                triggerMindfulPause(pkg, appLabel, config, isRelock = false)
            } else {
                updateRealityPillForForeground(pkg, config)
            }
        } else {
            if (::realityPillController.isInitialized) realityPillController.dismiss()
        }
    }

    private fun buildLiveGoalBadgeText(): String {
        val prefs = currentDevicePrefs
        val daysLeft = daysUntilIsoDate(prefs.cachedCountdownDateIso)
        val countdownPart = if (daysLeft >= 0) {
            "${prefs.cachedCountdownTitle} in ${daysLeft}d"
        } else {
            prefs.cachedCountdownTitle
        }
        return "$countdownPart \u2022 Streak ${prefs.cachedStreakCount}d (${prefs.cachedTodayCompletedHabits}/6)"
    }

    private fun triggerMindfulPause(
        pkg: String,
        appLabel: String,
        config: ShieldConfig,
        isRelock: Boolean
    ) {
        if (::pauseOverlayController.isInitialized && pauseOverlayController.isShowing) return
        if (::realityPillController.isInitialized) realityPillController.dismiss()

        ShieldRuntimeBridge.markInterventionLaunched(pkg)
        val openCount = ShieldRuntimeBridge.incrementAndGetDailyOpenCount(
            packageName = pkg,
            todayIso = todayIsoDate(),
            context = applicationContext
        )
        val sync = ShieldRuntimeBridge.syncState.value
        val activeProfile = config.resolveActiveFocusProfile()
        val isBedtime = isBedtimeLockActiveNow(config)
        val isStudy = sync.isAutoBlockEngaged() || activeProfile?.id == "prof_study"

        serviceScope.launch {
            shieldRepo.recordPauseTriggered()

            val todayUsedMin = withContext(Dispatchers.IO) {
                UsageStatsHelper.queryTodayPackageForegroundMinutes(applicationContext, pkg)
            }
            val dueMistakeCards = withContext(Dispatchers.IO) {
                if (::cbsePrepRepo.isInitialized) {
                    cbsePrepRepo.getDueMistakeFlashcardsSnapshot()
                } else {
                    emptyList()
                }
            }
            val combinedFlashcards = dueMistakeCards + currentDevicePrefs.savedFlashcards
            val bgBitmap = OverlayBackgroundStore.getCachedBitmapIfFresh(
                applicationContext,
                config.overlayBackgroundMode
            ) ?: withContext(Dispatchers.IO) {
                OverlayBackgroundStore.loadOrGetCachedBackground(
                    applicationContext,
                    config.overlayBackgroundMode
                )
            }
            preloadedOverlayBitmap = bgBitmap

            mainHandler.post {
                if (pauseOverlayController.isShowing) return@post
                val shown = pauseOverlayController.show(
                    targetPackage = pkg,
                    targetAppName = appLabel,
                    todayUsedMinutes = todayUsedMin,
                    config = config,
                    preloadedBackground = bgBitmap,
                    isPreview = false,
                    goalBadgeText = buildLiveGoalBadgeText(),
                    dailyOpenCount = openCount,
                    savedFlashcards = combinedFlashcards,
                    activeProfile = activeProfile,
                    isStudyContext = isStudy,
                    isBedtimeContext = isBedtime,
                    onCloseApp = {
                        ShieldRuntimeBridge.markHomeExitCooldown(1_200L)
                        ShieldRuntimeBridge.revokeTemporaryAccess(pkg, applicationContext)
                        serviceScope.launch { shieldRepo.recordDistractionBlocked() }
                        performGlobalAction(GLOBAL_ACTION_HOME)
                    },
                    onGrantAccess = { intention, durationMinutes ->
                        ShieldRuntimeBridge.grantTemporaryAccess(
                            packageName = pkg,
                            minutes = durationMinutes,
                            context = applicationContext,
                            appLabel = appLabel
                        )
                        updateRealityPillForForeground(pkg, config)
                        serviceScope.launch {
                            shieldRepo.recordIntention(
                                appName = appLabel,
                                packageName = pkg,
                                purpose = intention,
                                allowedMinutes = durationMinutes
                            )
                        }
                    },
                    onChallengeSolved = {
                        serviceScope.launch { shieldRepo.recordChallengeSolved() }
                    },
                    onDetourSelected = { destination ->
                        ShieldRuntimeBridge.markHomeExitCooldown(1_200L)
                        ShieldRuntimeBridge.revokeTemporaryAccess(pkg, applicationContext)
                        serviceScope.launch { shieldRepo.recordDistractionBlocked() }
                        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra(MainActivity.EXTRA_OPEN_TAB, destination)
                        }
                        runCatching { startActivity(launchIntent) }
                    }
                )
                if (!shown) {
                    launchActivityIntervention(
                        mode = if (isRelock) InterventionMode.REMINDER_NUDGE else InterventionMode.PAUSE_EXERCISE,
                        targetPackage = pkg,
                        targetName = appLabel,
                        reason = if (isRelock) "Your timed session in $appLabel ended." else "Pause before opening $appLabel"
                    )
                }
            }
        }
    }

    private fun triggerYouTubeLectureCheckIn(topic: String, config: ShieldConfig) {
        if (::pauseOverlayController.isInitialized && pauseOverlayController.isShowing) return
        if (::realityPillController.isInitialized) realityPillController.dismiss()
        ShieldRuntimeBridge.markInterventionLaunched(PKG_YOUTUBE)
        mainHandler.post {
            if (pauseOverlayController.isShowing) return@post
            pauseOverlayController.show(
                targetPackage = PKG_YOUTUBE,
                targetAppName = "YouTube",
                todayUsedMinutes = 0,
                config = config,
                preloadedBackground = preloadedOverlayBitmap,
                isPreview = false,
                goalBadgeText = buildLiveGoalBadgeText(),
                lectureGuardTopic = topic,
                onLectureContinue10m = {
                    ShieldRuntimeBridge.extendYouTubeLectureGuard(applicationContext, extraMinutes = 10)
                },
                onCloseApp = {
                    ShieldRuntimeBridge.markHomeExitCooldown(1_200L)
                    ShieldRuntimeBridge.stopYouTubeLectureGuard(applicationContext)
                    serviceScope.launch { shieldRepo.recordDistractionBlocked() }
                    performGlobalAction(GLOBAL_ACTION_HOME)
                },
                onGrantAccess = { _, _ -> }
            )
        }
    }

    private fun runPeriodicChecks() {
        val config = currentConfig
        val fgPkg = resolveVerifiedForegroundPackage(fallbackPkg = activeForegroundPackage)
        val today = todayIsoDate()
        val effectiveGuarded = effectiveGuardedPackages(config)

        // Update or dismiss floating reality-check pill
        if (fgPkg.isNotBlank() && !shouldIgnorePackage(fgPkg)) {
            updateRealityPillForForeground(fgPkg, config)
        } else if (::realityPillController.isInitialized) {
            realityPillController.dismiss()
        }

        // 0. YouTube Lecture Guard 10-minute check-in poll while watching YouTube
        if (fgPkg == PKG_YOUTUBE && !pauseOverlayController.isShowing) {
            val lectureGuard = ShieldRuntimeBridge.getActiveLectureGuard(applicationContext)
            if (lectureGuard != null && lectureGuard.isCheckInDue() &&
                !ShieldRuntimeBridge.isInInterventionCooldown(PKG_YOUTUBE, 5_000L)
            ) {
                triggerYouTubeLectureCheckIn(lectureGuard.chapterTopic, config)
                return
            }
        }

        // 1. Synced periodic fallback check for expired temporary unlock windows
        if (config.pauseEnabled &&
            config.periodicReminderEnabled &&
            fgPkg.isNotBlank() &&
            !shouldIgnorePackage(fgPkg) &&
            fgPkg in effectiveGuarded &&
            ShieldRuntimeBridge.isTemporaryAccessExpired(fgPkg, applicationContext) &&
            !ShieldRuntimeBridge.isInInterventionCooldown(fgPkg, 5_000L) &&
            !pauseOverlayController.isShowing
        ) {
            ShieldRuntimeBridge.revokeTemporaryAccess(fgPkg, applicationContext)
            val appLabel = UsageStatsHelper.resolveAppLabel(applicationContext, fgPkg)
            triggerMindfulPause(fgPkg, appLabel, config, isRelock = true)
        }

        // 2. Refresh UsageStats & check 80% / 100% daily limits for foreground app
        if (config.appDailyLimits.isNotEmpty() && UsageStatsHelper.hasUsageStatsPermission(applicationContext)) {
            cachedTodayUsage = UsageStatsHelper.queryTodayUsageMinutesByPackage(applicationContext)
            lastUsageCheckMs = SystemClock.elapsedRealtime()

            val limit = config.appDailyLimits[fgPkg]
            if (limit != null && limit > 0) {
                val used = UsageStatsHelper.queryTodayPackageForegroundMinutes(applicationContext, fgPkg)
                    .takeIf { it > 0 } ?: (cachedTodayUsage[fgPkg] ?: 0)
                val appLabel = UsageStatsHelper.resolveAppLabel(applicationContext, fgPkg)
                if (used >= limit && !ShieldRuntimeBridge.isInInterventionCooldown(fgPkg, 5_000L)) {
                    ShieldRuntimeBridge.markInterventionLaunched(fgPkg)
                    maybeNotifyLimit(fgPkg, appLabel, used, limit, exceeded = true)
                    serviceScope.launch { shieldRepo.recordDistractionBlocked() }
                    launchActivityIntervention(
                        mode = InterventionMode.LIMIT_REACHED,
                        targetPackage = fgPkg,
                        targetName = appLabel,
                        reason = "Daily limit reached ($used / $limit min used today)"
                    )
                } else if (used >= (limit * 0.8f).toInt().coerceAtLeast(1)) {
                    maybeNotifyLimit(fgPkg, appLabel, used, limit, exceeded = false)
                }
            }
        }

        // 3. Schedule ending-soon notifications (within 5 minutes)
        if (config.scheduleEndingAlertsEnabled) {
            config.customSchedules.forEach { schedule ->
                val minsLeft = minutesUntilScheduleEnds(schedule)
                if (minsLeft != null && minsLeft in 1..5) {
                    if (ShieldRuntimeBridge.shouldSendDailyAlert("sched_end_${schedule.id}", today)) {
                        UsageStatsHelper.postShieldNotification(
                            context = applicationContext,
                            notifId = 7400 + (schedule.id.hashCode() and 0xFF),
                            title = "Blocking Schedule Ending Soon",
                            body = "${schedule.name} wraps up in $minsLeft minute${if (minsLeft == 1) "" else "s"}."
                        )
                    }
                }
            }
        }

        // 4. Bedtime Wind-Down alert when Bedtime Lock begins
        if (config.bedtimeLockEnabled && isBedtimeLockActiveNow(config)) {
            if (ShieldRuntimeBridge.shouldSendDailyAlert("bedtime_winddown_start", today)) {
                UsageStatsHelper.postShieldNotification(
                    context = applicationContext,
                    notifId = 7490,
                    title = "Bedtime Wind-Down Active (<11 PM)",
                    body = "Distracting apps are now locked until ${format12h(config.bedtimeEndHHmm)} so you hit your Sleep Before 11 PM streak."
                )
            }
        }
    }

    private fun registerScreenReceiver() {
        if (screenReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        runCatching {
            ContextCompat.registerReceiver(
                this,
                screenLifecycleReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            screenReceiverRegistered = true
        }
    }

    private fun refreshSystemIgnoredPackages() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME) }
        defaultLauncherPackage = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.resolveActivity(homeIntent, PackageManager.ResolveInfoFlags.of(0L))
                    ?.activityInfo?.packageName
            } else {
                @Suppress("DEPRECATION")
                packageManager.resolveActivity(homeIntent, 0)?.activityInfo?.packageName
            }
        }.getOrNull()

        val imes = mutableSetOf<String>()
        runCatching {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.enabledInputMethodList?.forEach { info ->
                if (!info.packageName.isNullOrBlank()) imes.add(info.packageName)
            }
            val defaultIme = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            defaultIme?.substringBefore('/')?.takeIf { it.isNotBlank() }?.let { imes.add(it) }
        }
        imePackages = imes
    }

    private fun isCallOrHomeCollision(pkg: String): Boolean {
        val lower = pkg.lowercase(Locale.US)
        if (pkg == defaultLauncherPackage) return true
        if (lower.contains("incallui") || lower.contains("telecom") || lower.contains("dialer")) return true
        return false
    }

    private fun shouldIgnorePackage(pkg: String): Boolean {
        if (pkg.isBlank()) return true
        if (pkg == applicationContext.packageName) return true
        if (pkg == "com.android.systemui" || pkg == "android") return true
        if (pkg == defaultLauncherPackage) return true
        if (pkg in imePackages) return true

        val lower = pkg.lowercase(Locale.US)
        if (lower.contains("launcher")) return true
        if (lower.contains("inputmethod") || lower.contains("keyboard")) return true
        if (lower.contains("permissioncontroller") || lower.contains("packageinstaller")) return true
        if (lower.contains("incallui") || lower.contains("telecom") || lower.contains("dialer")) return true
        return false
    }

    private fun getCachedUsageMinutes(pkg: String): Int {
        val now = SystemClock.elapsedRealtime()
        if (now - lastUsageCheckMs > 20_000L) {
            cachedTodayUsage = UsageStatsHelper.queryTodayUsageMinutesByPackage(applicationContext)
            lastUsageCheckMs = now
        }
        return cachedTodayUsage[pkg] ?: 0
    }

    private fun maybeNotifyLimit(
        pkg: String,
        appLabel: String,
        usedMin: Int,
        limitMin: Int,
        exceeded: Boolean
    ) {
        val today = todayIsoDate()
        val key = if (exceeded) "limit_100_$pkg" else "limit_80_$pkg"
        if (!ShieldRuntimeBridge.shouldSendDailyAlert(key, today)) return

        val (title, body) = if (exceeded) {
            "$appLabel Daily Limit Reached" to "You've reached your ${limitMin}m cap for today. Focus Shield is now active."
        } else {
            "Approaching $appLabel Limit" to "You've used ${usedMin}m of your ${limitMin}m daily cap."
        }
        UsageStatsHelper.postShieldNotification(
            context = applicationContext,
            notifId = 7500 + (pkg.hashCode() and 0xFF),
            title = title,
            body = body
        )
    }

    private fun isShortFormFeedSupportedPackage(pkg: String, config: ShieldConfig): Boolean = when (pkg) {
        PKG_YOUTUBE -> config.blockYoutubeShorts
        PKG_INSTAGRAM -> config.blockInstagramReels
        PKG_FACEBOOK -> config.blockFacebookReels
        PKG_SNAPCHAT -> config.blockSnapchatSpotlight
        else -> false
    }

    private fun detectShortFormFeed(
        root: AccessibilityNodeInfo,
        pkg: String,
        config: ShieldConfig
    ): String? {
        return when (pkg) {
            PKG_YOUTUBE -> if (config.blockYoutubeShorts && hasAnyViewId(root, YT_SHORTS_VIEW_IDS)) {
                "YouTube Shorts"
            } else {
                null
            }
            PKG_INSTAGRAM -> if (config.blockInstagramReels && hasAnyViewId(root, IG_REELS_VIEW_IDS)) {
                "Instagram Reels"
            } else {
                null
            }
            PKG_FACEBOOK -> if (config.blockFacebookReels && hasAnyViewId(root, FB_REELS_VIEW_IDS)) {
                "Facebook Reels"
            } else {
                null
            }
            PKG_SNAPCHAT -> if (config.blockSnapchatSpotlight && hasAnyViewId(root, SNAP_SPOTLIGHT_VIEW_IDS)) {
                "Snapchat Spotlight"
            } else {
                null
            }
            else -> null
        }
    }

    private fun hasAnyViewId(root: AccessibilityNodeInfo, ids: List<String>): Boolean {
        for (id in ids) {
            val found = runCatching { root.findAccessibilityNodeInfosByViewId(id) }.getOrNull()
            if (!found.isNullOrEmpty()) return true
        }
        return false
    }

    private fun extractBrowserAddressOrQuery(root: AccessibilityNodeInfo, browserPkg: String): String? {
        val candidateIds = BROWSER_URL_BAR_IDS[browserPkg] ?: DEFAULT_URL_BAR_IDS
        for (id in candidateIds) {
            val nodes = runCatching { root.findAccessibilityNodeInfosByViewId(id) }.getOrNull()
            val text = nodes?.firstOrNull()?.text?.toString()?.trim()
            if (!text.isNullOrBlank() && text.length >= 2) {
                return text.lowercase(Locale.US)
            }
        }
        return null
    }

    private fun launchActivityIntervention(
        mode: InterventionMode,
        targetPackage: String,
        targetName: String,
        reason: String
    ) {
        if (::realityPillController.isInitialized) realityPillController.dismiss()
        val intent = Intent(applicationContext, ShieldInterventionActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            putExtra(ShieldInterventionActivity.EXTRA_MODE, mode.name)
            putExtra(ShieldInterventionActivity.EXTRA_PACKAGE_NAME, targetPackage)
            putExtra(ShieldInterventionActivity.EXTRA_APP_NAME, targetName)
            putExtra(ShieldInterventionActivity.EXTRA_REASON, reason)
            putExtra(ShieldInterventionActivity.EXTRA_IS_PREVIEW, false)
        }
        runCatching { startActivity(intent) }
    }

    override fun onInterrupt() {
        mainHandler.post {
            if (::pauseOverlayController.isInitialized) {
                pauseOverlayController.dismiss()
            }
            if (::realityPillController.isInitialized) {
                realityPillController.dismiss()
            }
        }
    }

    override fun onDestroy() {
        ShieldRuntimeBridge.registerRelockListener(null)
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenLifecycleReceiver) }
            screenReceiverRegistered = false
        }
        mainHandler.post {
            if (::pauseOverlayController.isInitialized) {
                pauseOverlayController.dismiss()
            }
            if (::realityPillController.isInitialized) {
                realityPillController.dismiss()
            }
        }
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val PKG_YOUTUBE = "com.google.android.youtube"
        private const val PKG_INSTAGRAM = "com.instagram.android"
        private const val PKG_FACEBOOK = "com.facebook.katana"
        private const val PKG_SNAPCHAT = "com.snapchat.android"

        private val YT_SHORTS_VIEW_IDS = listOf(
            "com.google.android.youtube:id/reel_recycler",
            "com.google.android.youtube:id/reel_player_page_container",
            "com.google.android.youtube:id/reel_watch_fragment_root",
            "com.google.android.youtube:id/shorts_player_view"
        )

        private val IG_REELS_VIEW_IDS = listOf(
            "com.instagram.android:id/clips_viewer_view_pager",
            "com.instagram.android:id/clips_swipe_refresh_container",
            "com.instagram.android:id/clips_video_container"
        )

        private val FB_REELS_VIEW_IDS = listOf(
            "com.facebook.katana:id/reels_viewer_container",
            "com.facebook.katana:id/fb_shorts_viewer_container"
        )

        private val SNAP_SPOTLIGHT_VIEW_IDS = listOf(
            "com.snapchat.android:id/spotlight_feed_container",
            "com.snapchat.android:id/spotlight_player_view"
        )

        private val SUPPORTED_BROWSERS = setOf(
            "com.android.chrome",
            "com.brave.browser",
            "com.microsoft.emmx",
            "org.mozilla.firefox",
            "com.sec.android.app.sbrowser",
            "com.opera.browser"
        )

        private val BROWSER_URL_BAR_IDS = mapOf(
            "com.android.chrome" to listOf("com.android.chrome:id/url_bar"),
            "com.brave.browser" to listOf("com.brave.browser:id/url_bar"),
            "com.microsoft.emmx" to listOf("com.microsoft.emmx:id/url_bar"),
            "org.mozilla.firefox" to listOf(
                "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
                "org.mozilla.firefox:id/url_bar_title"
            ),
            "com.sec.android.app.sbrowser" to listOf("com.sec.android.app.sbrowser:id/location_bar_edit_text"),
            "com.opera.browser" to listOf("com.opera.browser:id/url_field")
        )

        private val DEFAULT_URL_BAR_IDS = listOf(
            "com.android.chrome:id/url_bar"
        )
    }
}
