package com.example.shield

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.data.CbseStudyPrepRepository
import com.example.data.DevicePreferences
import com.example.data.DevicePreferencesRepository
import com.example.data.UniqueUpgradesRepository
import com.example.data.daysUntilIsoDate
import com.example.data.format12h
import com.example.data.isLowDopamineWindowNow
import com.example.data.todayIsoDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.ArrayDeque
import java.util.Locale

class AspectShieldAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var shieldRepo: ShieldPreferencesRepository
    private lateinit var devicePrefsRepo: DevicePreferencesRepository
    private lateinit var cbsePrepRepo: CbseStudyPrepRepository
    private lateinit var uniqueUpgradesRepo: UniqueUpgradesRepository
    private lateinit var pauseOverlayController: PauseOverlayController
    private lateinit var hardLockOverlayController: HardLockOverlayController
    private lateinit var realityPillController: FloatingRealityPillController

    @Volatile
    private var currentConfig: ShieldConfig = ShieldConfig()

    @Volatile
    private var currentDevicePrefs: DevicePreferences = DevicePreferences()

    @Volatile
    private var lowDopamineDimmerEnabled: Boolean = true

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
    private var lastTamperCheckMs: Long = 0L
    private var lastWindowScanMs: Long = 0L
    private var cachedTodayUsage: Map<String, Int> = emptyMap()

    private val screenLifecycleReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    activeForegroundPackage = ""
                    mainHandler.post {
                        if (::pauseOverlayController.isInitialized) {
                            pauseOverlayController.dismiss()
                        }
                        if (::hardLockOverlayController.isInitialized) {
                            hardLockOverlayController.dismiss()
                        }
                        if (::realityPillController.isInitialized) {
                            realityPillController.dismiss()
                        }
                    }
                }
                Intent.ACTION_SCREEN_ON -> {
                    activeForegroundPackage = ""
                    serviceScope.launch {
                        delay(300L)
                        verifyForegroundAndEnforceRelock(expectedPackage = null)
                        evaluateAllVisibleWindows(fallbackPkg = "", config = currentConfig, forceStrictCheck = true)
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
        uniqueUpgradesRepo = UniqueUpgradesRepository(applicationContext)
        pauseOverlayController = PauseOverlayController(
            hostContext = this,
            useAccessibilityOverlay = true
        )
        hardLockOverlayController = HardLockOverlayController(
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
            uniqueUpgradesRepo.snapshotFlow.collect { snap ->
                lowDopamineDimmerEnabled = snap.lowDopamineDimmerEnabled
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

        // Adaptive fast watchdog: 3s while Focus/Whitelist/Bedtime/Schedule is armed, 10s otherwise
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            while (true) {
                val cfg = currentConfig
                val sync = ShieldRuntimeBridge.syncState.value
                val strictWindowActive = cfg.isManualFocusActive() ||
                    cfg.isWhitelistActiveNow(sync) ||
                    (cfg.autoBlockWithStudyAndTimer && sync.isAutoBlockEngaged()) ||
                    isBedtimeLockActiveNow(cfg) ||
                    cfg.customSchedules.any { isScheduleActiveNow(it) }
                delay(if (strictWindowActive) 3_000L else 10_000L)
                runPeriodicChecks()
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()
        val eventType = event.eventType

        // Always keep Phone Calls & Home Launcher completely unobstructed, and reset sticky foreground cache!
        if (pkg.isNotBlank() && isCallOrHomeCollision(pkg)) {
            activeForegroundPackage = ""
            if (::pauseOverlayController.isInitialized && pauseOverlayController.isShowing) {
                mainHandler.post { pauseOverlayController.dismiss() }
            }
            if (::realityPillController.isInitialized && realityPillController.isShowing) {
                realityPillController.dismiss()
            }
            return
        }

        val config = currentConfig
        if (config.masterAppDisabled) {
            if (::pauseOverlayController.isInitialized && pauseOverlayController.isShowing) {
                mainHandler.post { pauseOverlayController.dismiss() }
            }
            if (::hardLockOverlayController.isInitialized && hardLockOverlayController.isShowing) {
                mainHandler.post { hardLockOverlayController.dismiss() }
            }
            if (::realityPillController.isInitialized && realityPillController.isShowing) {
                realityPillController.dismiss()
            }
            return
        }

        // Settings Tamper Guard (runs BEFORE generic ignore checks for settings/OEM security packages)
        if (pkg.isNotBlank() && pkg in SETTINGS_AND_OEM_SECURITY_PACKAGES) {
            if (evaluateSettingsTamperGuard(pkg, config)) {
                return
            }
        }

        // Reset sticky foreground cache whenever SystemUI, Recents, IME, or Aspect Tracker comes to foreground
        if (pkg.isNotBlank() && shouldIgnorePackage(pkg)) {
            if (pkg == "com.android.systemui" || pkg == applicationContext.packageName) {
                activeForegroundPackage = ""
            }
            if (pkg == applicationContext.packageName && ::realityPillController.isInitialized && realityPillController.isShowing) {
                realityPillController.dismiss()
            }
            // Still scan multi-window panes on TYPE_WINDOWS_CHANGED so Recents/Split-Screen cannot hide a blocked app
            if (eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED && config.splitScreenGuardEnabled) {
                val now = SystemClock.elapsedRealtime()
                if (now - lastWindowScanMs > 450L) {
                    lastWindowScanMs = now
                    evaluateAllVisibleWindows(fallbackPkg = "", config = config, forceStrictCheck = false)
                }
            }
            return
        }

        if ((::pauseOverlayController.isInitialized && pauseOverlayController.isShowing) ||
            (::hardLockOverlayController.isInitialized && hardLockOverlayController.isShowing)
        ) {
            return
        }

        if (ShieldRuntimeBridge.isInHomeExitCooldown()) {
            return
        }

        // Multi-window / Split-Screen / Window State Change evaluation
        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) {
            val visibleApps = collectVisibleApplicationPackages(
                fallbackPkg = pkg,
                scanAllWindows = config.splitScreenGuardEnabled
            )
            val primaryPkg = visibleApps.firstOrNull().orEmpty()
            if (primaryPkg.isBlank() || shouldIgnorePackage(primaryPkg)) {
                if (::realityPillController.isInitialized && realityPillController.isShowing) {
                    realityPillController.dismiss()
                }
                return
            }

            // Check secondary split-screen / pop-up panes first for immediate strict blocking
            if (config.splitScreenGuardEnabled && visibleApps.size > 1) {
                for (panePkg in visibleApps) {
                    if (panePkg in SETTINGS_AND_OEM_SECURITY_PACKAGES && evaluateSettingsTamperGuard(panePkg, config)) {
                        return
                    }
                    if (evaluateAppEntry(panePkg, config, isSplitScreenPane = true)) {
                        return
                    }
                }
            }

            val previousPkg = activeForegroundPackage
            activeForegroundPackage = primaryPkg

            if (primaryPkg != previousPkg ||
                ShieldRuntimeBridge.isTemporaryAccessExpired(primaryPkg, applicationContext) ||
                isHardBlockExpectedForPackage(primaryPkg, config)
            ) {
                if (evaluateAppEntry(primaryPkg, config, isSplitScreenPane = false)) {
                    return
                }
            } else {
                updateRealityPillForForeground(primaryPkg, config)
            }
        }

        if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
            eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        ) {
            val targetPkg = pkg.ifBlank { activeForegroundPackage }
            if (targetPkg.isBlank() || shouldIgnorePackage(targetPkg)) return

            val effectiveGuarded = effectiveGuardedPackages(config)
            if (config.pauseEnabled &&
                config.periodicReminderEnabled &&
                targetPkg in effectiveGuarded &&
                ShieldRuntimeBridge.isTemporaryAccessExpired(targetPkg, applicationContext)
            ) {
                val verified = resolveVerifiedForegroundPackage(fallbackPkg = targetPkg)
                if (verified == targetPkg) {
                    ShieldRuntimeBridge.revokeTemporaryAccess(targetPkg, applicationContext)
                    val appLabel = UsageStatsHelper.resolveAppLabel(applicationContext, targetPkg)
                    triggerMindfulPause(targetPkg, appLabel, config, isRelock = true)
                    return
                }
            }

            // 1. Upgraded Multi-Signal Non-Destructive Reels & Shorts Blocking
            if (isShortFormFeedSupportedPackage(targetPkg, config)) {
                val root = runCatching { rootInActiveWindow }.getOrNull()
                if (root != null) {
                    val detectedLabel = detectShortFormFeed(root, targetPkg, config)
                    if (detectedLabel != null) {
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastShortBackPressMs > 1_400L) {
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

            // 2. Upgraded Multi-Browser + In-App WebView Website, Topic & Permanent Adult Blocker
            val isBrowserOrInApp = targetPkg in SUPPORTED_BROWSERS || targetPkg in IN_APP_BROWSER_HOSTS
            val hasAnyWebRule = config.permanentAdultBlockEnabled ||
                config.blockedWebsites.isNotEmpty() ||
                config.blockedBrowserKeywords.isNotEmpty() ||
                config.permanentBlockedWebsites.isNotEmpty() ||
                config.permanentBlockedKeywords.isNotEmpty()
            if (isBrowserOrInApp && hasAnyWebRule) {
                val now = SystemClock.elapsedRealtime()
                if (now - lastWebsiteCheckMs > 700L) {
                    lastWebsiteCheckMs = now
                    val root = runCatching { rootInActiveWindow }.getOrNull()
                    if (root != null) {
                        val observedBarText = extractBrowserAddressOrQuery(root, targetPkg).orEmpty()
                        val pageHeaderText = if (config.permanentAdultBlockEnabled || config.permanentBlockedKeywords.isNotEmpty()) {
                            collectBoundedNodeText(root, maxNodes = 32)
                        } else {
                            ""
                        }
                        val combinedText = "$observedBarText $pageHeaderText".trim()

                        if (combinedText.isNotBlank()) {
                            val adultMatch = if (config.permanentAdultBlockEnabled) {
                                matchesAdultContent(observedBarText) ?: matchesAdultContent(pageHeaderText)
                            } else {
                                null
                            }

                            val allSites = (config.permanentBlockedWebsites + config.blockedWebsites).distinct()
                            val allKeywords = (config.permanentBlockedKeywords + config.blockedBrowserKeywords).distinct()

                            val matchedSite = if (adultMatch == null && observedBarText.isNotBlank()) {
                                allSites.firstOrNull { rule -> matchesWebsiteRule(observedBarText, rule) }
                            } else {
                                null
                            }
                            val matchedKeyword = if (adultMatch == null && matchedSite == null) {
                                allKeywords.firstOrNull { kw ->
                                    matchesBrowserKeyword(observedBarText, kw) ||
                                        (kw in config.permanentBlockedKeywords && matchesBrowserKeyword(pageHeaderText, kw))
                                }
                            } else {
                                null
                            }

                            val matchLabel = adultMatch ?: matchedSite ?: matchedKeyword?.let { "Blocked: \"$it\"" }
                            val isPermanentHit = adultMatch != null ||
                                (matchedSite != null && matchedSite in config.permanentBlockedWebsites) ||
                                (matchedKeyword != null && matchedKeyword in config.permanentBlockedKeywords)

                            if (matchLabel != null && !ShieldRuntimeBridge.isInInterventionCooldown(targetPkg, 2_500L)) {
                                ShieldRuntimeBridge.markInterventionLaunched(targetPkg)
                                performGlobalAction(GLOBAL_ACTION_BACK)
                                val blockReason = when {
                                    adultMatch != null -> "Held Back Permanent Adult Shield active"
                                    isPermanentHit && matchedSite != null -> "Held Back Permanently Blocked Website: $matchedSite"
                                    isPermanentHit && matchedKeyword != null -> "Held Back Permanently Blocked Topic: \"$matchedKeyword\""
                                    matchedSite != null -> "Blocked website rule: $matchedSite"
                                    else -> "Blocked browser keyword: \"$matchedKeyword\""
                                }
                                serviceScope.launch {
                                    shieldRepo.recordDistractionBlocked()
                                    com.example.discipline.DisciplineRepository(applicationContext)
                                        .recordPrivateBlockEvent(
                                            category = if (adultMatch != null) "Adult Content Shield" else "Website Rule Guard",
                                            source = "browser_guard",
                                            isAdultCategory = adultMatch != null
                                        )
                                    val callTriggered = if (adultMatch != null) {
                                        kotlinx.coroutines.delay(180L)
                                        com.example.discipline.AccountabilityCallHelper.onAdultContentDetected(
                                            context = applicationContext,
                                            source = "browser_guard"
                                        )
                                    } else {
                                        false
                                    }
                                    if (!callTriggered) {
                                        triggerInstantHardLock(
                                            mode = InterventionMode.WEBSITE_BLOCK,
                                            targetPackage = targetPkg,
                                            targetName = matchLabel,
                                            reason = blockReason
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun evaluateAllVisibleWindows(
        fallbackPkg: String,
        config: ShieldConfig,
        forceStrictCheck: Boolean
    ) {
        if (config.masterAppDisabled) return
        if ((::pauseOverlayController.isInitialized && pauseOverlayController.isShowing) ||
            (::hardLockOverlayController.isInitialized && hardLockOverlayController.isShowing) ||
            ShieldRuntimeBridge.isInHomeExitCooldown()
        ) {
            return
        }
        val visibleApps = collectVisibleApplicationPackages(
            fallbackPkg = fallbackPkg,
            scanAllWindows = config.splitScreenGuardEnabled
        )
        for ((idx, appPkg) in visibleApps.withIndex()) {
            if (appPkg in SETTINGS_AND_OEM_SECURITY_PACKAGES) {
                if (evaluateSettingsTamperGuard(appPkg, config)) return
                continue
            }
            if (shouldIgnorePackage(appPkg)) continue
            if (forceStrictCheck || visibleApps.size > 1 || isHardBlockExpectedForPackage(appPkg, config)) {
                if (evaluateAppEntry(appPkg, config, isSplitScreenPane = idx > 0 || visibleApps.size > 1)) {
                    return
                }
            }
        }
    }

    private fun collectVisibleApplicationPackages(
        fallbackPkg: String,
        scanAllWindows: Boolean
    ): List<String> {
        val result = LinkedHashSet<String>()
        if (scanAllWindows) {
            val allWindows = runCatching { windows }.getOrNull().orEmpty()
            for (win in allWindows) {
                if (win.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
                val winPkg = runCatching { win.root?.packageName?.toString() }.getOrNull()
                if (!winPkg.isNullOrBlank() && !shouldIgnorePackage(winPkg)) {
                    result.add(winPkg)
                }
            }
        }
        val primary = resolveVerifiedForegroundPackage(fallbackPkg)
        if (primary.isNotBlank() && !shouldIgnorePackage(primary)) {
            result.add(primary)
        }
        return result.toList()
    }

    /**
     * Settings Tamper Guard:
     * Protects Aspect Tracker from Force-Stop, Uninstall, Accessibility-Off, or Clock tampering
     * ONLY while Strict Lock / Manual Focus / Panic Lock / Whitelist-Only / Bedtime Lock is armed.
     * Harmless Settings pages (Wi-Fi, Bluetooth, Brightness, Sound) remain completely usable!
     */
    private fun evaluateSettingsTamperGuard(pkg: String, config: ShieldConfig): Boolean {
        val sync = ShieldRuntimeBridge.syncState.value
        if (!config.isTamperProtectionArmed(sync)) return false

        val now = SystemClock.elapsedRealtime()
        if (now - lastTamperCheckMs < 400L) return false
        lastTamperCheckMs = now

        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return false
        val collectedText = collectBoundedNodeText(root, maxNodes = 85)
        if (collectedText.isBlank()) return false

        val mentionsAspect = collectedText.contains("aspect tracker") ||
            collectedText.contains(applicationContext.packageName.lowercase(Locale.US))

        val isAspectAppInfoTamper = mentionsAspect && TAMPER_APP_INFO_KEYWORDS.any { it in collectedText }
        val isShieldSettingsTamper = TAMPER_SENSITIVE_SCREEN_KEYWORDS.any { it in collectedText }

        if (!isAspectAppInfoTamper && !isShieldSettingsTamper) {
            return false
        }

        if (ShieldRuntimeBridge.isInInterventionCooldown(pkg, 2_000L)) return true
        ShieldRuntimeBridge.markInterventionLaunched(pkg)
        performGlobalAction(GLOBAL_ACTION_BACK)
        serviceScope.launch { shieldRepo.recordDistractionBlocked() }
        triggerInstantHardLock(
            mode = InterventionMode.TAMPER_GUARD,
            targetPackage = pkg,
            targetName = "Settings Protection",
            reason = if (isAspectAppInfoTamper) {
                "Force-Stop & App Info for Aspect Tracker are guarded while Strict Focus Lock is active."
            } else {
                "Accessibility & Shield permission changes are locked until your active Focus session ends."
            }
        )
        return true
    }

    private fun collectBoundedNodeText(root: AccessibilityNodeInfo, maxNodes: Int): String {
        val sb = StringBuilder(512)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < maxNodes) {
            val node = queue.removeFirst()
            visited++
            val t = node.text?.toString()?.trim()
            if (!t.isNullOrBlank()) {
                sb.append(t.lowercase(Locale.US)).append(' ')
            }
            val desc = node.contentDescription?.toString()?.trim()
            if (!desc.isNullOrBlank()) {
                sb.append(desc.lowercase(Locale.US)).append(' ')
            }
            val count = node.childCount.coerceAtMost(16)
            for (i in 0 until count) {
                val child = runCatching { node.getChild(i) }.getOrNull()
                if (child != null) queue.add(child)
            }
        }
        return sb.toString()
    }

    private fun isHardBlockExpectedForPackage(pkg: String, config: ShieldConfig): Boolean {
        val sync = ShieldRuntimeBridge.syncState.value
        val activeProfile = config.resolveActiveFocusProfile()
        val effectiveGuarded = effectiveGuardedPackages(config)
        if (pkg == PKG_YOUTUBE && ShieldRuntimeBridge.getActiveLectureGuard(applicationContext) != null) {
            return false
        }
        if (activeProfile != null && pkg in activeProfile.allowedStudyPackages) return false
        if (config.isWhitelistActiveNow(sync) && pkg !in config.whitelistedAppPackages && pkg !in SETTINGS_AND_OEM_SECURITY_PACKAGES) {
            return true
        }
        if (config.isManualFocusActive()) {
            val targets = config.manualFocusSessionPackages.ifEmpty { effectiveGuarded }
            if (pkg in targets) return true
        }
        if (activeProfile != null && activeProfile.strictness() == ProfileStrictness.STRICT_LOCK && pkg in effectiveGuarded) {
            return true
        }
        if (config.autoBlockWithStudyAndTimer && sync.isAutoBlockEngaged() && pkg in effectiveGuarded) {
            return true
        }
        if (isBedtimeLockActiveNow(config) && pkg in effectiveGuarded) {
            return true
        }
        val activeSchedule = config.customSchedules.firstOrNull { schedule ->
            isScheduleActiveNow(schedule) && (schedule.packages.isEmpty() || pkg in schedule.packages)
        }
        if (activeSchedule != null && (pkg in activeSchedule.packages || pkg in effectiveGuarded)) {
            return true
        }
        return false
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
        if (!config.floatingRealityPillEnabled || pauseOverlayController.isShowing || hardLockOverlayController.isShowing) {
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
                    launchAspectStudyTimer()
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
        if (::hardLockOverlayController.isInitialized && hardLockOverlayController.isShowing) return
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

    /**
     * Evaluates all blocking layers for a visible package in strict priority order.
     * Returns true if an intervention was triggered.
     */
    private fun evaluateAppEntry(
        pkg: String,
        config: ShieldConfig,
        isSplitScreenPane: Boolean = false
    ): Boolean {
        if (ShieldRuntimeBridge.isInInterventionCooldown(pkg, if (isSplitScreenPane) 1_400L else 1_800L)) {
            return false
        }
        val appLabel = UsageStatsHelper.resolveAppLabel(applicationContext, pkg)
        val activeProfile = config.resolveActiveFocusProfile()
        val effectiveGuarded = effectiveGuardedPackages(config)
        val sync = ShieldRuntimeBridge.syncState.value

        // YouTube "Lecture Guard" Mode: allow studying a specific chapter on YouTube with 10-min check-ins
        if (pkg == PKG_YOUTUBE) {
            val lectureGuard = ShieldRuntimeBridge.getActiveLectureGuard(applicationContext)
            if (lectureGuard != null) {
                if (lectureGuard.isCheckInDue()) {
                    triggerYouTubeLectureCheckIn(lectureGuard.chapterTopic, config)
                    return true
                } else if (::realityPillController.isInitialized) {
                    realityPillController.dismiss()
                }
                return false
            }
        }

        // Priority 0: Whitelist-Only Sanctuary Mode (blocks EVERY app except chosen Study Apps)
        if (config.isWhitelistActiveNow(sync) && pkg !in SETTINGS_AND_OEM_SECURITY_PACKAGES) {
            val allowedByProfile = activeProfile != null && pkg in activeProfile.allowedStudyPackages
            if (pkg !in config.whitelistedAppPackages && !allowedByProfile) {
                ShieldRuntimeBridge.markInterventionLaunched(pkg)
                serviceScope.launch { shieldRepo.recordDistractionBlocked() }
                val reasonSuffix = if (isSplitScreenPane) " (Split-Screen blocked)" else ""
                triggerInstantHardLock(
                    mode = InterventionMode.WHITELIST_BLOCK,
                    targetPackage = pkg,
                    targetName = appLabel,
                    reason = "Whitelist-Only Sanctuary is armed — only your selected Study Apps can open.$reasonSuffix"
                )
                return true
            }
            if (::realityPillController.isInitialized) realityPillController.dismiss()
            return false
        }

        // Allow whitelisted study apps inside the active Focus Profile
        if (activeProfile != null && pkg in activeProfile.allowedStudyPackages) {
            if (::realityPillController.isInitialized) realityPillController.dismiss()
            return false
        }

        // Priority 1: Manual Focus Session strict hard-lock
        if (config.isManualFocusActive()) {
            val targets = config.manualFocusSessionPackages.ifEmpty { effectiveGuarded }
            if (pkg in targets) {
                val minsLeft = (((config.manualFocusSessionEndMs - System.currentTimeMillis()) / 60_000L) + 1)
                    .coerceAtLeast(1)
                ShieldRuntimeBridge.markInterventionLaunched(pkg)
                serviceScope.launch { shieldRepo.recordDistractionBlocked() }
                triggerInstantHardLock(
                    mode = InterventionMode.FOCUS_BLOCK,
                    targetPackage = pkg,
                    targetName = appLabel,
                    reason = "${config.manualFocusSessionLabel} active (${minsLeft}m left)"
                )
                return true
            }
        }

        // Priority 1.5: Active Focus Mode Profile with STRICT_LOCK
        if (activeProfile != null &&
            activeProfile.strictness() == ProfileStrictness.STRICT_LOCK &&
            pkg in effectiveGuarded
        ) {
            ShieldRuntimeBridge.markInterventionLaunched(pkg)
            serviceScope.launch { shieldRepo.recordDistractionBlocked() }
            triggerInstantHardLock(
                mode = InterventionMode.FOCUS_BLOCK,
                targetPackage = pkg,
                targetName = appLabel,
                reason = "${activeProfile.name} (Strict Zero-Bypass Profile active)"
            )
            return true
        }

        // Priority 2: Auto-Block synced with Focus Timer & Study / No-Screen blocks
        if (config.autoBlockWithStudyAndTimer && sync.isAutoBlockEngaged() && pkg in effectiveGuarded) {
            ShieldRuntimeBridge.markInterventionLaunched(pkg)
            serviceScope.launch { shieldRepo.recordDistractionBlocked() }
            triggerInstantHardLock(
                mode = InterventionMode.FOCUS_BLOCK,
                targetPackage = pkg,
                targetName = appLabel,
                reason = "Auto-locked during ${sync.activeReasonLabel()}"
            )
            return true
        }

        // Priority 2.5: Bedtime Wind-Down Lock (<11 PM sleep habit protection)
        if (isBedtimeLockActiveNow(config) && pkg in effectiveGuarded) {
            ShieldRuntimeBridge.markInterventionLaunched(pkg)
            serviceScope.launch { shieldRepo.recordDistractionBlocked() }
            triggerInstantHardLock(
                mode = InterventionMode.SCHEDULE_BLOCK,
                targetPackage = pkg,
                targetName = appLabel,
                reason = "Bedtime Wind-Down (${format12h(config.bedtimeStartHHmm)} \u2013 ${format12h(config.bedtimeEndHHmm)}) \u2014 Protect your Sleep <11 PM streak"
            )
            return true
        }

        // Priority 3: Custom Blocking Schedules
        val activeSchedule = config.customSchedules.firstOrNull { schedule ->
            isScheduleActiveNow(schedule) && (schedule.packages.isEmpty() || pkg in schedule.packages)
        }
        if (activeSchedule != null && (pkg in activeSchedule.packages || pkg in effectiveGuarded)) {
            val minsLeft = minutesUntilScheduleEnds(activeSchedule) ?: 0
            ShieldRuntimeBridge.markInterventionLaunched(pkg)
            serviceScope.launch { shieldRepo.recordDistractionBlocked() }
            triggerInstantHardLock(
                mode = InterventionMode.SCHEDULE_BLOCK,
                targetPackage = pkg,
                targetName = appLabel,
                reason = "${activeSchedule.name} (${formatMinutesReadable(minsLeft)} left)"
            )
            return true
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
                triggerInstantHardLock(
                    mode = InterventionMode.LIMIT_REACHED,
                    targetPackage = pkg,
                    targetName = appLabel,
                    reason = "Daily limit reached ($used / $limitMinutes min used today)"
                )
                return true
            } else if (used >= (limitMinutes * 0.8f).toInt().coerceAtLeast(1)) {
                maybeNotifyLimit(pkg, appLabel, used, limitMinutes, exceeded = false)
            }
        }

        // Priority 5: 4-Step Mindful Pause Overlay + Mid-Session Reality Pill
        if (config.pauseEnabled && pkg in effectiveGuarded) {
            if (!ShieldRuntimeBridge.hasActiveTemporaryAccess(pkg, applicationContext)) {
                ShieldRuntimeBridge.revokeTemporaryAccess(pkg, applicationContext)
                triggerMindfulPause(pkg, appLabel, config, isRelock = false)
                return true
            } else {
                updateRealityPillForForeground(pkg, config)
            }
        } else {
            if (::realityPillController.isInitialized) realityPillController.dismiss()
        }
        return false
    }

    private fun buildLiveGoalBadgeText(): String {
        val prefs = currentDevicePrefs
        val daysLeft = daysUntilIsoDate(prefs.cachedCountdownDateIso)
        val countdownPart = if (daysLeft >= 0) {
            "${prefs.cachedCountdownTitle} in ${daysLeft}d"
        } else {
            prefs.cachedCountdownTitle
        }
        val totalHabits = prefs.cachedTodayTotalHabits.coerceAtLeast(1)
        return "$countdownPart \u2022 Streak ${prefs.cachedStreakCount}d (${prefs.cachedTodayCompletedHabits}/$totalHabits)"
    }

    /**
     * Instant Unskippable Hard-Lock + Auto-Home:
     * Draws synchronously via TYPE_ACCESSIBILITY_OVERLAY and fires GLOBAL_ACTION_HOME underneath
     * so Android 10–15 background activity launch limits can NEVER delay or drop the block screen.
     */
    private fun triggerInstantHardLock(
        mode: InterventionMode,
        targetPackage: String,
        targetName: String,
        reason: String
    ) {
        activeForegroundPackage = ""
        if (::realityPillController.isInitialized) realityPillController.dismiss()
        if (::uniqueUpgradesRepo.isInitialized) {
            serviceScope.launch {
                uniqueUpgradesRepo.recordCravingIntercept(targetPackage, targetName)
            }
        }

        val isLowDopamine = lowDopamineDimmerEnabled && isLowDopamineWindowNow()
        val goalBadge = buildLiveGoalBadgeText()

        mainHandler.post {
            if (::pauseOverlayController.isInitialized && pauseOverlayController.isShowing) {
                pauseOverlayController.dismiss()
            }
            val shown = if (::hardLockOverlayController.isInitialized) {
                hardLockOverlayController.showHardLock(
                    mode = mode,
                    targetName = targetName,
                    reason = reason,
                    goalBadgeText = goalBadge,
                    isLowDopamineMode = isLowDopamine,
                    onReturnToStudy = {
                        ShieldRuntimeBridge.markHomeExitCooldown(1_000L)
                        launchAspectStudyTimer()
                    },
                    onGoHome = {
                        ShieldRuntimeBridge.markHomeExitCooldown(1_000L)
                        performGlobalAction(GLOBAL_ACTION_HOME)
                    }
                )
            } else {
                false
            }

            // Immediately evict the blocked app to Home screen underneath the overlay
            ShieldRuntimeBridge.markHomeExitCooldown(900L)
            performGlobalAction(GLOBAL_ACTION_HOME)

            if (!shown) {
                launchActivityIntervention(
                    mode = mode,
                    targetPackage = targetPackage,
                    targetName = targetName,
                    reason = reason
                )
            }
        }
    }

    private fun launchAspectStudyTimer() {
        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_TAB, PauseOverlayController.DETOUR_TIMER)
        }
        runCatching { startActivity(launchIntent) }
    }

    private fun triggerMindfulPause(
        pkg: String,
        appLabel: String,
        config: ShieldConfig,
        isRelock: Boolean
    ) {
        if (::pauseOverlayController.isInitialized && pauseOverlayController.isShowing) return
        if (::hardLockOverlayController.isInitialized && hardLockOverlayController.isShowing) return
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
            if (::uniqueUpgradesRepo.isInitialized) {
                uniqueUpgradesRepo.recordCravingIntercept(pkg, appLabel)
            }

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
            val isLowDopamine = lowDopamineDimmerEnabled && isLowDopamineWindowNow()

            mainHandler.post {
                if (pauseOverlayController.isShowing || hardLockOverlayController.isShowing) return@post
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
                    isLowDopamineMode = isLowDopamine,
                    onCloseApp = {
                        activeForegroundPackage = ""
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
                        activeForegroundPackage = ""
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
        if (::hardLockOverlayController.isInitialized && hardLockOverlayController.isShowing) return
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
                isLowDopamineMode = lowDopamineDimmerEnabled && isLowDopamineWindowNow(),
                lectureGuardTopic = topic,
                onLectureContinue10m = {
                    ShieldRuntimeBridge.extendYouTubeLectureGuard(applicationContext, extraMinutes = 10)
                },
                onCloseApp = {
                    activeForegroundPackage = ""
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

        // 0a. Active Multi-Window & Hard-Lock Watchdog (catches any bypass via Recents, PiP, or Split-Screen)
        evaluateAllVisibleWindows(fallbackPkg = fgPkg, config = config, forceStrictCheck = false)

        // Update or dismiss floating reality-check pill
        if (fgPkg.isNotBlank() && !shouldIgnorePackage(fgPkg)) {
            updateRealityPillForForeground(fgPkg, config)
        } else if (::realityPillController.isInitialized) {
            realityPillController.dismiss()
        }

        // 0b. YouTube Lecture Guard 10-minute check-in poll while watching YouTube
        if (fgPkg == PKG_YOUTUBE && !pauseOverlayController.isShowing && !hardLockOverlayController.isShowing) {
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
            !pauseOverlayController.isShowing &&
            !hardLockOverlayController.isShowing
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
                if (used >= limit && !ShieldRuntimeBridge.isInInterventionCooldown(fgPkg, 4_000L)) {
                    ShieldRuntimeBridge.markInterventionLaunched(fgPkg)
                    maybeNotifyLimit(fgPkg, appLabel, used, limit, exceeded = true)
                    serviceScope.launch { shieldRepo.recordDistractionBlocked() }
                    triggerInstantHardLock(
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

    private fun isLandscapeOrientation(): Boolean =
        resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    private fun isShortFormFeedSupportedPackage(pkg: String, config: ShieldConfig): Boolean = when (pkg) {
        PKG_YOUTUBE -> config.blockYoutubeShorts
        PKG_INSTAGRAM -> config.blockInstagramReels
        PKG_FACEBOOK -> config.blockFacebookReels
        PKG_SNAPCHAT -> config.blockSnapchatSpotlight
        else -> false
    }

    /**
     * Multi-signal Shorts / Reels / Spotlight detector:
     * Combines resource View-ID checks with portrait-only semantic & selected-tab heuristics
     * so app updates renaming view IDs never defeat blocking, while horizontal lectures stay safe.
     */
    private fun detectShortFormFeed(
        root: AccessibilityNodeInfo,
        pkg: String,
        config: ShieldConfig
    ): String? {
        // Never false-trigger on full-screen landscape lectures
        if (isLandscapeOrientation()) return null

        return when (pkg) {
            PKG_YOUTUBE -> if (config.blockYoutubeShorts) {
                val idHit = hasAnyViewId(root, YT_SHORTS_VIEW_IDS)
                val semanticHit = if (idHit) {
                    true
                } else {
                    hasSelectedTab(root, "shorts") ||
                        hasShortsActionCluster(root, requiredPrimary = listOf("remix", "shorts"), secondary = listOf("dislike", "comments", "subscribe"))
                }
                if (semanticHit) "YouTube Shorts" else null
            } else {
                null
            }
            PKG_INSTAGRAM -> if (config.blockInstagramReels) {
                val idHit = hasAnyViewId(root, IG_REELS_VIEW_IDS)
                val semanticHit = if (idHit) {
                    true
                } else {
                    hasSelectedTab(root, "reels") ||
                        hasShortsActionCluster(root, requiredPrimary = listOf("reels"), secondary = listOf("original audio", "audio", "remix", "like"))
                }
                if (semanticHit) "Instagram Reels" else null
            } else {
                null
            }
            PKG_FACEBOOK -> if (config.blockFacebookReels) {
                val idHit = hasAnyViewId(root, FB_REELS_VIEW_IDS)
                val semanticHit = idHit || hasSelectedTab(root, "reels")
                if (semanticHit) "Facebook Reels" else null
            } else {
                null
            }
            PKG_SNAPCHAT -> if (config.blockSnapchatSpotlight) {
                val idHit = hasAnyViewId(root, SNAP_SPOTLIGHT_VIEW_IDS)
                val semanticHit = idHit || hasSelectedTab(root, "spotlight")
                if (semanticHit) "Snapchat Spotlight" else null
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

    private fun hasSelectedTab(root: AccessibilityNodeInfo, labelLower: String): Boolean {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 65) {
            val node = queue.removeFirst()
            visited++
            if (node.isSelected) {
                val desc = node.contentDescription?.toString()?.trim()?.lowercase(Locale.US).orEmpty()
                val text = node.text?.toString()?.trim()?.lowercase(Locale.US).orEmpty()
                if (desc == labelLower || text == labelLower ||
                    desc.startsWith("$labelLower ") || text.startsWith("$labelLower ")
                ) {
                    return true
                }
            }
            val count = node.childCount.coerceAtMost(12)
            for (i in 0 until count) {
                val child = runCatching { node.getChild(i) }.getOrNull()
                if (child != null) queue.add(child)
            }
        }
        return false
    }

    private fun hasShortsActionCluster(
        root: AccessibilityNodeInfo,
        requiredPrimary: List<String>,
        secondary: List<String>
    ): Boolean {
        val textBlob = collectBoundedNodeText(root, maxNodes = 70)
        if (textBlob.isBlank()) return false
        val primaryFound = requiredPrimary.any { it in textBlob }
        if (!primaryFound) return false
        val secondaryMatches = secondary.count { it in textBlob }
        return secondaryMatches >= 2
    }

    /**
     * Upgraded URL/Query extractor supporting 14+ Android browsers + generic omnibox EditText
     * fallback + embedded in-app WebView domain headers.
     */
    private fun extractBrowserAddressOrQuery(root: AccessibilityNodeInfo, browserPkg: String): String? {
        val candidateIds = BROWSER_URL_BAR_IDS[browserPkg] ?: DEFAULT_URL_BAR_IDS
        for (id in candidateIds) {
            val nodes = runCatching { root.findAccessibilityNodeInfosByViewId(id) }.getOrNull()
            val text = nodes?.firstOrNull()?.text?.toString()?.trim()
            if (!text.isNullOrBlank() && text.length >= 2) {
                return text.lowercase(Locale.US)
            }
        }

        // Generic fallback: inspect top-level omnibox / URL EditText or TextView containing a domain
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 55) {
            val node = queue.removeFirst()
            visited++
            val resId = node.viewIdResourceName?.lowercase(Locale.US).orEmpty()
            val cls = node.className?.toString()?.lowercase(Locale.US).orEmpty()
            val text = node.text?.toString()?.trim().orEmpty()
            if (text.length >= 3) {
                val looksLikeUrlBar = resId.contains("url") ||
                    resId.contains("address") ||
                    resId.contains("omnibox") ||
                    resId.contains("location_bar") ||
                    resId.contains("toolbar_title") ||
                    (cls.contains("edittext") && (text.contains(".") || text.contains("/")))
                if (looksLikeUrlBar) {
                    return text.lowercase(Locale.US)
                }
            }
            val count = node.childCount.coerceAtMost(10)
            for (i in 0 until count) {
                val child = runCatching { node.getChild(i) }.getOrNull()
                if (child != null) queue.add(child)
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
        if (::uniqueUpgradesRepo.isInitialized) {
            serviceScope.launch {
                uniqueUpgradesRepo.recordCravingIntercept(targetPackage, targetName)
            }
        }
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
            if (::hardLockOverlayController.isInitialized) {
                hardLockOverlayController.dismiss()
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
            if (::hardLockOverlayController.isInitialized) {
                hardLockOverlayController.dismiss()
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

        private val SETTINGS_AND_OEM_SECURITY_PACKAGES = setOf(
            "com.android.settings",
            "com.miui.securitycenter",
            "com.coloros.safecenter",
            "com.oplus.safecenter",
            "com.samsung.android.lool",
            "com.iqoo.secure",
            "com.vivo.permissionmanager",
            "com.huawei.systemmanager"
        )

        private val TAMPER_APP_INFO_KEYWORDS = listOf(
            "force stop",
            "uninstall",
            "disable",
            "clear storage",
            "clear data",
            "app info"
        )

        private val TAMPER_SENSITIVE_SCREEN_KEYWORDS = listOf(
            "accessibility",
            "installed apps",
            "downloaded apps",
            "downloaded services",
            "display over other apps",
            "appear on top",
            "usage access",
            "apps with usage access",
            "notification access",
            "device admin",
            "set time automatically"
        )

        private val YT_SHORTS_VIEW_IDS = listOf(
            "com.google.android.youtube:id/reel_recycler",
            "com.google.android.youtube:id/reel_player_page_container",
            "com.google.android.youtube:id/reel_watch_fragment_root",
            "com.google.android.youtube:id/shorts_player_view",
            "com.google.android.youtube:id/reel_progress_bar",
            "com.google.android.youtube:id/reel_vod_player_container"
        )

        private val IG_REELS_VIEW_IDS = listOf(
            "com.instagram.android:id/clips_viewer_view_pager",
            "com.instagram.android:id/clips_swipe_refresh_container",
            "com.instagram.android:id/clips_video_container",
            "com.instagram.android:id/clips_tab"
        )

        private val FB_REELS_VIEW_IDS = listOf(
            "com.facebook.katana:id/reels_viewer_container",
            "com.facebook.katana:id/fb_shorts_viewer_container",
            "com.facebook.katana:id/reels_player_view"
        )

        private val SNAP_SPOTLIGHT_VIEW_IDS = listOf(
            "com.snapchat.android:id/spotlight_feed_container",
            "com.snapchat.android:id/spotlight_player_view",
            "com.snapchat.android:id/spotlight_opera_view"
        )

        private val SUPPORTED_BROWSERS = setOf(
            "com.android.chrome",
            "com.chrome.beta",
            "com.brave.browser",
            "com.microsoft.emmx",
            "org.mozilla.firefox",
            "org.mozilla.firefox_beta",
            "org.mozilla.fenix",
            "com.sec.android.app.sbrowser",
            "com.opera.browser",
            "com.opera.mini.native",
            "com.opera.gx",
            "com.duckduckgo.mobile.android",
            "com.kiwibrowser.browser",
            "com.vivaldi.browser",
            "com.mi.globalbrowser",
            "mark.via.gp",
            "com.UCMobile.intl"
        )

        private val IN_APP_BROWSER_HOSTS = setOf(
            "com.instagram.android",
            "com.facebook.katana",
            "com.reddit.frontpage",
            "com.twitter.android",
            "com.x.android"
        )

        private val BROWSER_URL_BAR_IDS = mapOf(
            "com.android.chrome" to listOf("com.android.chrome:id/url_bar"),
            "com.chrome.beta" to listOf("com.chrome.beta:id/url_bar"),
            "com.brave.browser" to listOf("com.brave.browser:id/url_bar"),
            "com.microsoft.emmx" to listOf("com.microsoft.emmx:id/url_bar"),
            "org.mozilla.firefox" to listOf(
                "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
                "org.mozilla.firefox:id/url_bar_title"
            ),
            "org.mozilla.firefox_beta" to listOf(
                "org.mozilla.firefox_beta:id/mozac_browser_toolbar_url_view"
            ),
            "com.sec.android.app.sbrowser" to listOf("com.sec.android.app.sbrowser:id/location_bar_edit_text"),
            "com.opera.browser" to listOf("com.opera.browser:id/url_field"),
            "com.opera.mini.native" to listOf("com.opera.mini.native:id/url_field"),
            "com.opera.gx" to listOf("com.opera.gx:id/url_field"),
            "com.duckduckgo.mobile.android" to listOf("com.duckduckgo.mobile.android:id/omnibarTextInput"),
            "com.kiwibrowser.browser" to listOf("com.kiwibrowser.browser:id/url_bar"),
            "com.vivaldi.browser" to listOf("com.vivaldi.browser:id/url_bar"),
            "com.mi.globalbrowser" to listOf("com.mi.globalbrowser:id/url")
        )

        private val DEFAULT_URL_BAR_IDS = listOf(
            "com.android.chrome:id/url_bar"
        )
    }
}
