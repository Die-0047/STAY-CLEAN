package com.example.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DevicePreferencesRepository
import com.example.data.TimerPreset
import com.example.shield.AppUsageSummary
import com.example.shield.CustomBlockingSchedule
import com.example.shield.InstalledAppInfo
import com.example.shield.OverlayBackgroundStore
import com.example.shield.ShieldConfig
import com.example.shield.ShieldPermissionStatus
import com.example.shield.ShieldPreferencesRepository
import com.example.shield.ShieldRuntimeBridge
import com.example.shield.UsageStatsHelper
import com.example.timer.AmbientSoundscape
import com.example.timer.AmbientSoundscapePlayer
import com.example.timer.FocusTimerController
import com.example.timer.FocusTimerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ShieldViewModel(
    private val appContext: Context,
    private val repo: ShieldPreferencesRepository = ShieldPreferencesRepository(appContext)
) : ViewModel() {

    val config: StateFlow<ShieldConfig> = repo.configFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), ShieldConfig())

    val syncState = ShieldRuntimeBridge.syncState
    val lectureGuardState = ShieldRuntimeBridge.lectureGuardState

    private val _permissions = MutableStateFlow(UsageStatsHelper.checkPermissions(appContext))
    val permissions: StateFlow<ShieldPermissionStatus> = _permissions.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _usageSummaries = MutableStateFlow<List<AppUsageSummary>>(emptyList())
    val usageSummaries: StateFlow<List<AppUsageSummary>> = _usageSummaries.asStateFlow()

    private val _toasts = MutableSharedFlow<UiToast>(extraBufferCapacity = 8)
    val toasts: SharedFlow<UiToast> = _toasts.asSharedFlow()

    private val disciplineRepo = com.example.discipline.DisciplineRepository(appContext)

    val disciplineConfig: StateFlow<com.example.discipline.DisciplineConfig> = disciplineRepo.configFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), com.example.discipline.DisciplineConfig())

    val disciplineProgress: StateFlow<com.example.discipline.DisciplineProgressState> = disciplineRepo.progressFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), com.example.discipline.DisciplineProgressState())

    val timeWasteState = com.example.discipline.DisciplineRuntimeBus.timeWasteState
    val dnsVpnRunning = com.example.shield.AspectAdultDnsVpnService.isRunning

    private val _screenTimeBreakdown = MutableStateFlow(com.example.discipline.ScreenTimeBreakdown())
    val screenTimeBreakdown: StateFlow<com.example.discipline.ScreenTimeBreakdown> = _screenTimeBreakdown.asStateFlow()

    private val _recentBehaviorInsight = MutableStateFlow(com.example.discipline.RecentBehaviorInsight())
    val recentBehaviorInsight: StateFlow<com.example.discipline.RecentBehaviorInsight> = _recentBehaviorInsight.asStateFlow()

    init {
        refreshSystemState()
    }

    fun refreshSystemState() {
        viewModelScope.launch {
            val perms = withContext(Dispatchers.Default) {
                UsageStatsHelper.checkPermissions(appContext)
            }
            _permissions.value = perms

            val apps = withContext(Dispatchers.IO) {
                UsageStatsHelper.listLaunchableApps(appContext)
            }
            _installedApps.value = apps

            val shieldSnap = repo.getSnapshot()
            val discSnap = disciplineRepo.getConfigSnapshot()
            val summaries = withContext(Dispatchers.IO) {
                UsageStatsHelper.buildUsageSummaries(appContext, shieldSnap.appDailyLimits)
            }
            _usageSummaries.value = summaries

            val breakdown = withContext(Dispatchers.IO) {
                UsageStatsHelper.computeScreenTimeBreakdown(
                    context = appContext,
                    productivePackages = discSnap.productiveWhitelistPackages + shieldSnap.whitelistedAppPackages,
                    guardedPackages = shieldSnap.guardedAppPackages
                )
            }
            _screenTimeBreakdown.value = breakdown

            val insight = withContext(Dispatchers.IO) {
                UsageStatsHelper.analyzeRecentBehavior(appContext, shieldSnap.guardedAppPackages)
            }
            _recentBehaviorInsight.value = insight

            disciplineRepo.updateScreenTimeBuckets(
                productiveMin = breakdown.productiveMinutes,
                recreationalMin = breakdown.recreationalMinutes
            )
            com.example.discipline.DisciplineCheckScheduler.scheduleNextRandomCheck(appContext)
        }
    }

    fun isStrictLockEngaged(): Boolean {
        val cfg = config.value
        if (!cfg.strictStudyLockEnabled) return false
        return cfg.isManualFocusActive() || syncState.value.isAutoBlockEngaged()
    }

    fun setPauseEnabled(enabled: Boolean) {
        if (!enabled && isStrictLockEngaged()) {
            emitToast("Strict Study Lock is active until your study block ends!", accentAmber = true)
            return
        }
        viewModelScope.launch { repo.setPauseEnabled(enabled) }
    }

    fun setPauseDuration(seconds: Int) {
        viewModelScope.launch { repo.setPauseDurationSeconds(seconds) }
    }

    fun setPauseType(pauseTypeId: String) {
        viewModelScope.launch {
            repo.setPauseType(pauseTypeId)
            val label = com.example.shield.PauseType.fromId(pauseTypeId).label
            emitToast("Pause type: $label")
        }
    }

    fun setBlockPalette(paletteId: String) {
        viewModelScope.launch { repo.setBlockPalette(paletteId) }
    }

    fun setBlockIcon(iconKey: String) {
        viewModelScope.launch { repo.setBlockIcon(iconKey) }
    }

    fun setBlockHeadline(headline: String) {
        viewModelScope.launch {
            repo.setBlockHeadline(headline)
            emitToast("Block screen text updated.")
        }
    }

    fun setShowGoalCountdownBadge(enabled: Boolean) {
        viewModelScope.launch { repo.setShowGoalCountdownBadge(enabled) }
    }

    fun setEscalatingFrictionEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repo.setEscalatingFrictionEnabled(enabled)
            emitToast(
                if (enabled) "Escalating Friction armed (stricter on 3rd & 5th opens)." else "Escalating Friction paused."
            )
        }
    }

    fun setHoldToContinueEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repo.setHoldToContinueEnabled(enabled)
            emitToast(
                if (enabled) "Hold-to-Continue (3s) friction enabled." else "Instant tap Continue restored."
            )
        }
    }

    fun setAutoContextStylingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repo.setAutoContextStylingEnabled(enabled)
            emitToast(
                if (enabled) "Auto Night & Study block styling enabled." else "Auto context styling paused."
            )
        }
    }

    fun setFloatingRealityPillEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repo.setFloatingRealityPillEnabled(enabled)
            emitToast(
                if (enabled) "Mid-Session Reality-Check Pill enabled." else "Reality-Check Pill hidden."
            )
        }
    }

    fun savePerAppStyle(style: com.example.shield.PerAppBlockStyle) {
        viewModelScope.launch {
            repo.savePerAppStyle(style)
            val label = UsageStatsHelper.resolveAppLabel(appContext, style.packageName)
            emitToast("Saved custom block screen for $label.")
        }
    }

    fun removePerAppStyle(packageName: String) {
        viewModelScope.launch {
            repo.removePerAppStyle(packageName)
            emitToast("Reset app to default block screen.")
        }
    }

    fun setActiveFocusProfile(profileId: String?) {
        if (profileId == null && isStrictLockEngaged()) {
            emitToast("Strict Study Lock prevents disabling active profile mid-session!", accentAmber = true)
            return
        }
        viewModelScope.launch {
            repo.setActiveFocusProfile(profileId)
            val name = config.value.focusProfiles.firstOrNull { it.id == profileId }?.name
            emitToast(
                if (name != null) "$name activated!" else "Focus Profile deactivated."
            )
        }
    }

    fun saveFocusProfile(profile: com.example.shield.FocusModeProfile) {
        viewModelScope.launch {
            repo.saveFocusProfile(profile)
            emitToast("Saved Focus Profile \"${profile.name}\".")
        }
    }

    fun deleteFocusProfile(profileId: String) {
        viewModelScope.launch {
            repo.deleteFocusProfile(profileId)
            emitToast("Focus Profile deleted.")
        }
    }

    fun addBlockedKeyword(keyword: String) {
        val clean = keyword.trim()
        if (clean.length < 2) return
        viewModelScope.launch {
            repo.addBlockedKeyword(clean)
            emitToast("Blocking browser keyword \"$clean\".")
        }
    }

    fun removeBlockedKeyword(keyword: String) {
        viewModelScope.launch {
            val removed = repo.removeBlockedKeyword(keyword)
            if (removed) {
                emitToast("Removed keyword \"$keyword\".")
            } else {
                emitToast("\"$keyword\" is permanently locked and cannot be removed.", accentAmber = true)
            }
        }
    }

    fun setAllowedSessionMinutes(minutes: Int) {
        viewModelScope.launch { repo.setAllowedSessionMinutes(minutes) }
    }

    fun setRandomizedPauseMode(enabled: Boolean) {
        viewModelScope.launch {
            repo.setRandomizedPauseMode(enabled)
            emitToast(
                if (enabled) "Random Appearance enabled (anti-habituation)." else "Fixed Block Screen appearance enabled."
            )
        }
    }

    fun setIntentionsEnabled(enabled: Boolean) {
        viewModelScope.launch { repo.setIntentionsEnabled(enabled) }
    }

    fun setPeriodicReminderEnabled(enabled: Boolean) {
        viewModelScope.launch { repo.setPeriodicReminderEnabled(enabled) }
    }

    fun setAutoBlockWithStudyAndTimer(enabled: Boolean) {
        if (!enabled && isStrictLockEngaged()) {
            emitToast("Strict Study Lock prevents disabling Auto-Block during study!", accentAmber = true)
            return
        }
        viewModelScope.launch {
            repo.setAutoBlockWithStudyAndTimer(enabled)
            emitToast(
                if (enabled) "Auto-block synced with Focus Timer & Study blocks." else "Auto-block sync paused."
            )
        }
    }

    fun setStrictStudyLockEnabled(enabled: Boolean) {
        if (!enabled && isStrictLockEngaged()) {
            emitToast("Strict Study Lock stays locked until your current study/focus session finishes.", accentAmber = true)
            return
        }
        viewModelScope.launch {
            repo.setStrictStudyLockEnabled(enabled)
            emitToast(
                if (enabled) "Strict Study Lock armed — Shield settings lock during study blocks." else "Strict Study Lock turned off."
            )
        }
    }

    fun setStudyChallengeEnabled(enabled: Boolean) {
        if (!enabled && isStrictLockEngaged()) {
            emitToast("Strict Study Lock is active until your study block ends!", accentAmber = true)
            return
        }
        viewModelScope.launch {
            repo.setStudyChallengeEnabled(enabled)
            emitToast(
                if (enabled) "CBSE Class 10 (2026–27) Study Challenge enabled." else "Study Challenge paused."
            )
        }
    }

    fun setStudyChallengeSubject(subject: String) {
        viewModelScope.launch {
            repo.setStudyChallengeSubject(subject)
            emitToast("CBSE 10th Challenge filter: $subject")
        }
    }

    fun setBedtimeLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repo.setBedtimeLockEnabled(enabled)
            emitToast(
                if (enabled) "Bedtime Wind-Down Lock (<11 PM) enabled." else "Bedtime Lock paused.",
                accentAmber = !enabled
            )
        }
    }

    fun setBedtimeWindow(startHHmm: String, endHHmm: String) {
        viewModelScope.launch {
            repo.setBedtimeWindow(startHHmm, endHHmm)
            emitToast("Bedtime Lock window updated ($startHHmm – $endHHmm).")
        }
    }

    fun setDopamineDetourEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repo.setDopamineDetourEnabled(enabled)
            emitToast(
                if (enabled) "Dopamine Detour enabled when closing distracting apps." else "Dopamine Detour turned off."
            )
        }
    }

    fun pauseAutoBlockTemporarily(minutes: Int) {
        if (isStrictLockEngaged()) {
            emitToast("Strict Study Lock active — finish this study block first!", accentAmber = true)
            return
        }
        ShieldRuntimeBridge.pauseAutoBlockForMinutes(minutes)
        emitToast("Auto-block paused for ${minutes}m.", accentAmber = true)
    }

    fun resumeAutoBlockNow() {
        ShieldRuntimeBridge.resumeAutoBlockNow()
        emitToast("Auto-block protection resumed.")
    }

    fun toggleGuardedApp(packageName: String) {
        if (isStrictLockEngaged() && packageName in config.value.guardedAppPackages) {
            emitToast("Strict Study Lock prevents unblocking apps mid-session!", accentAmber = true)
            return
        }
        viewModelScope.launch { repo.toggleGuardedPackage(packageName) }
    }

    fun saveCustomOverlayImage(uri: Uri) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                OverlayBackgroundStore.saveFromUri(appContext, uri)
            }
            if (saved) {
                repo.setOverlayBackgroundMode(
                    mode = OverlayBackgroundStore.MODE_CUSTOM_PHOTO,
                    bumpVersion = true
                )
                emitToast("Custom overlay background saved locally.")
            } else {
                emitToast("Could not read selected image.", accentAmber = true)
            }
        }
    }

    fun selectWallpaperOverlayBackground(wallpaperId: String) {
        viewModelScope.launch {
            repo.setOverlayBackgroundMode(
                mode = OverlayBackgroundStore.wallpaperModeFor(wallpaperId),
                bumpVersion = false
            )
            emitToast("Overlay background updated.")
        }
    }

    fun resetOverlayBackground() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                OverlayBackgroundStore.deleteCustomImage(appContext)
            }
            repo.setOverlayBackgroundMode(
                mode = OverlayBackgroundStore.MODE_DEFAULT_MINT,
                bumpVersion = true
            )
            emitToast("Overlay background reset to default mint.")
        }
    }

    fun addCustomIntention(text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            repo.addCustomIntention(clean)
            emitToast("Saved intention: \"$clean\"")
        }
    }

    fun removeCustomIntention(text: String) {
        viewModelScope.launch {
            repo.removeCustomIntention(text)
            emitToast("Removed intention.")
        }
    }

    fun setShortsBlocking(
        youtubeShorts: Boolean? = null,
        instagramReels: Boolean? = null,
        facebookReels: Boolean? = null,
        snapchatSpotlight: Boolean? = null
    ) {
        viewModelScope.launch {
            repo.setShortsBlocking(youtubeShorts, instagramReels, facebookReels, snapchatSpotlight)
        }
    }

    fun setAppDailyLimit(packageName: String, limitMinutes: Int?) {
        viewModelScope.launch {
            repo.setAppDailyLimit(packageName, limitMinutes)
            val updatedLimits = repo.getSnapshot().appDailyLimits
            _usageSummaries.value = withContext(Dispatchers.IO) {
                UsageStatsHelper.buildUsageSummaries(appContext, updatedLimits)
            }
            val label = UsageStatsHelper.resolveAppLabel(appContext, packageName)
            emitToast(
                if (limitMinutes == null) "Removed daily limit for $label." else "Daily limit for $label set to ${limitMinutes}m."
            )
        }
    }

    fun addBlockedWebsite(rawDomain: String) {
        viewModelScope.launch {
            repo.addBlockedWebsite(rawDomain)
            emitToast("Added website block rule.")
        }
    }

    fun removeBlockedWebsite(domain: String) {
        viewModelScope.launch {
            val removed = repo.removeBlockedWebsite(domain)
            if (removed) {
                emitToast("Removed $domain from blocked websites.")
            } else {
                emitToast("$domain is permanently locked and cannot be removed.", accentAmber = true)
            }
        }
    }

    fun enablePermanentAdultBlock() {
        viewModelScope.launch {
            repo.enablePermanentAdultBlock()
            emitToast("Adult Content Shield locked permanently!")
        }
    }

    fun addPermanentWebBlock(rawInput: String) {
        viewModelScope.launch {
            val added = repo.addPermanentWebBlock(rawInput)
            if (added != null) {
                emitToast("Permanently blocked \"$added\" across all browsers!")
            } else {
                emitToast("Enter at least 2 characters to lock permanently.", accentAmber = true)
            }
        }
    }

    fun disableAllFeaturesWithReason(reason: String) {
        val clean = reason.trim()
        if (clean.length < 6) return
        viewModelScope.launch {
            repo.setMasterAppDisabled(disabled = true, reason = clean)
            com.example.timer.FocusTimerService.pause(appContext)
            com.example.timer.SoundAlertPlayer.stop()
            com.example.reminders.AspectKeepAliveService.stop(appContext)
            emitToast("All app features turned OFF.", accentAmber = true)
        }
    }

    fun enableAllFeatures() {
        viewModelScope.launch {
            repo.setMasterAppDisabled(disabled = false, reason = "")
            val prefs = com.example.data.DevicePreferencesRepository(appContext).getSnapshot()
            if (prefs.keepAliveEnabled) {
                com.example.reminders.AspectKeepAliveService.start(appContext)
            }
            emitToast("All app features are back ON!")
        }
    }

    fun saveCustomSchedule(schedule: CustomBlockingSchedule) {
        viewModelScope.launch {
            repo.saveCustomSchedule(schedule)
            emitToast("Saved schedule \"${schedule.name}\".")
        }
    }

    fun deleteCustomSchedule(scheduleId: String) {
        viewModelScope.launch {
            repo.deleteCustomSchedule(scheduleId)
            emitToast("Blocking schedule deleted.")
        }
    }

    fun setScheduleEndingAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch { repo.setScheduleEndingAlertsEnabled(enabled) }
    }

    fun startManualFocusSession(durationMinutes: Int, label: String, packages: Set<String>) {
        viewModelScope.launch {
            repo.startManualFocusSession(durationMinutes, label, packages)
            emitToast("Focus Session started for ${durationMinutes}m!")
        }
    }

    fun stopManualFocusSession() {
        if (isStrictLockEngaged()) {
            emitToast("Strict Study Lock prevents ending Focus Session early!", accentAmber = true)
            return
        }
        viewModelScope.launch {
            repo.stopManualFocusSession()
            emitToast("Focus Session ended.")
        }
    }

    /**
     * 1-Tap "Panic Lock" Rescue from Doomscroll:
     * Immediately starts a 30-min Deep Focus timer, turns on Brown Noise, and strictly locks all distracting apps.
     */
    fun triggerPanicLock30m() {
        viewModelScope.launch {
            val cfg = repo.getSnapshot()
            DevicePreferencesRepository(appContext).setAmbientSoundscape(AmbientSoundscape.BROWN_NOISE.id)
            AmbientSoundscapePlayer.start(AmbientSoundscape.BROWN_NOISE)
            FocusTimerService.reset(appContext, TimerPreset.PANIC_LOCK)
            FocusTimerService.startOrResume(appContext, eyeRestEnabled = true)
            repo.startManualFocusSession(
                durationMinutes = 30,
                label = "30m Panic Lock Rescue",
                packages = cfg.guardedAppPackages
            )
            emitToast("PANIC LOCK ON: 30m Deep Focus + Brown Noise + All Distractions Locked!", accentAmber = true)
        }
    }

    fun startYouTubeLectureGuard(chapterTopic: String, checkInMinutes: Int = 10) {
        val clean = chapterTopic.trim().ifBlank { "CBSE Class 10 Lecture" }
        ShieldRuntimeBridge.startYouTubeLectureGuard(appContext, clean, checkInMinutes)
        emitToast("YouTube Lecture Guard ON for \"$clean\" (${checkInMinutes}m check-ins, Shorts still blocked!)")
    }

    fun stopYouTubeLectureGuard() {
        ShieldRuntimeBridge.stopYouTubeLectureGuard(appContext)
        emitToast("YouTube Lecture Guard turned off.", accentAmber = true)
    }

    fun startBoardExamStrictLock(subject: String, totalMinutes: Int = 195) {
        viewModelScope.launch {
            val cfg = repo.getSnapshot()
            repo.startManualFocusSession(
                durationMinutes = totalMinutes,
                label = "CBSE $subject Board Paper",
                packages = cfg.guardedAppPackages
            )
            emitToast("CBSE $subject Board Exam Lock armed (${totalMinutes}m).")
        }
    }

    fun stopBoardExamStrictLock() {
        viewModelScope.launch {
            repo.stopManualFocusSession()
        }
    }

    fun addShortcut(title: String, packageName: String?, url: String?) {
        viewModelScope.launch {
            repo.addShortcut(title, packageName, url)
            emitToast("Shortcut \"$title\" added.")
        }
    }

    fun removeShortcut(id: String) {
        viewModelScope.launch { repo.removeShortcut(id) }
    }

    fun addBookmark(title: String, url: String, category: String) {
        viewModelScope.launch {
            repo.addBookmark(title, url, category)
            emitToast("Bookmark \"$title\" saved.")
        }
    }

    fun removeBookmark(id: String) {
        viewModelScope.launch { repo.removeBookmark(id) }
    }

    fun setWhitelistOnlyEnabled(enabled: Boolean) {
        if (!enabled && isStrictLockEngaged()) {
            emitToast("Strict Study Lock keeps Whitelist-Only Sanctuary locked until your block ends!", accentAmber = true)
            return
        }
        viewModelScope.launch {
            repo.setWhitelistOnlyEnabled(enabled)
            emitToast(
                if (enabled) "Whitelist-Only Sanctuary ARMED — only Study Apps can open!" else "Whitelist-Only Mode turned off.",
                accentAmber = !enabled
            )
        }
    }

    fun setWhitelistAutoWithFocus(enabled: Boolean) {
        viewModelScope.launch {
            repo.setWhitelistAutoWithFocus(enabled)
            emitToast(
                if (enabled) "Auto-Whitelist armed for every Focus & Study session." else "Auto-Whitelist during Focus disabled."
            )
        }
    }

    fun toggleWhitelistedPackage(packageName: String) {
        viewModelScope.launch {
            repo.toggleWhitelistedPackage(packageName)
        }
    }

    fun setSettingsTamperGuardEnabled(enabled: Boolean) {
        if (!enabled && isStrictLockEngaged()) {
            emitToast("Settings Tamper Guard cannot be turned off during active Strict Lock!", accentAmber = true)
            return
        }
        viewModelScope.launch {
            repo.setSettingsTamperGuardEnabled(enabled)
            emitToast(
                if (enabled) "Settings Tamper Guard ON — blocks Force-Stop & Accessibility disable during Focus." else "Settings Tamper Guard paused.",
                accentAmber = !enabled
            )
        }
    }

    fun setSplitScreenGuardEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repo.setSplitScreenGuardEnabled(enabled)
            emitToast(
                if (enabled) "Split-Screen & Quick-Switch Window Guard enabled." else "Multi-window scanning paused."
            )
        }
    }

    fun setSilenceNotificationsDuringFocus(enabled: Boolean) {
        viewModelScope.launch {
            repo.setSilenceNotificationsDuringFocus(enabled)
            emitToast(
                if (enabled) "Distracting notifications will be silenced during Focus & Bedtime." else "Focus Notification Silencer paused."
            )
        }
    }

    fun clearSilencedDigest() {
        viewModelScope.launch {
            repo.clearSilencedDigest()
            emitToast("Cleared today's silenced notifications digest.")
        }
    }

    fun clearLocalHistory() {
        viewModelScope.launch {
            repo.clearLocalHistory()
            emitToast("Local Shield counters and intentions cleared.")
        }
    }

    fun startDnsSafeSearchVpn() {
        viewModelScope.launch {
            val ok = com.example.shield.AspectAdultDnsVpnService.start(appContext)
            if (ok) {
                disciplineRepo.setDnsSafeSearchVpnEnabled(true)
                emitToast("SafeSearch DNS Guard ARMED across Wi-Fi & Mobile Data!")
            } else {
                emitToast("Grant Android VPN permission to arm SafeSearch DNS.", accentAmber = true)
            }
            refreshSystemState()
        }
    }

    fun stopDnsSafeSearchVpn() {
        viewModelScope.launch {
            com.example.shield.AspectAdultDnsVpnService.stop(appContext)
            disciplineRepo.setDnsSafeSearchVpnEnabled(false)
            emitToast("SafeSearch DNS Guard paused.", accentAmber = true)
            refreshSystemState()
        }
    }

    fun setRandomCheckInEnabled(enabled: Boolean) {
        viewModelScope.launch {
            disciplineRepo.setRandomCheckInEnabled(enabled)
            com.example.discipline.DisciplineCheckScheduler.scheduleNextRandomCheck(appContext, forceReschedule = true)
            emitToast(
                if (enabled) "Random AI Productivity Check-Ins enabled." else "Random AI Check-Ins paused."
            )
        }
    }

    fun setCheckInWakingWindow(startHHmm: String, endHHmm: String) {
        viewModelScope.launch {
            disciplineRepo.setWakingWindow(startHHmm, endHHmm)
            com.example.discipline.DisciplineCheckScheduler.scheduleNextRandomCheck(appContext, forceReschedule = true)
            emitToast("Check-in waking hours saved ($startHHmm – $endHHmm).")
        }
    }

    fun triggerSampleCheckInNotification() {
        viewModelScope.launch {
            val insight = withContext(Dispatchers.IO) {
                UsageStatsHelper.analyzeRecentBehavior(appContext, config.value.guardedAppPackages)
            }
            _recentBehaviorInsight.value = insight
            com.example.discipline.DisciplineCheckScheduler.postDisciplineCheckNotification(appContext, insight)
            com.example.discipline.DisciplineRuntimeBus.requestPrompt(
                com.example.discipline.DisciplineRuntimeBus.PROMPT_CHECK_IN
            )
        }
    }

    fun submitDisciplineCheckIn(response: com.example.discipline.CheckInResponse) {
        viewModelScope.launch {
            val insight = withContext(Dispatchers.IO) {
                UsageStatsHelper.analyzeRecentBehavior(appContext, config.value.guardedAppPackages)
            }
            disciplineRepo.recordDisciplineCheckResponse(
                response = response,
                foregroundLabel = insight.topRecentLabel,
                switchesLast5Min = insight.switchesLast5Min
            )
            com.example.discipline.DisciplineCheckScheduler.dismissCheckNotification(appContext)
            com.example.discipline.DisciplineCheckScheduler.scheduleNextRandomCheck(appContext, forceReschedule = true)
            emitToast(
                if (response.productive) {
                    "+${response.xpBonus} XP — Logged \"${response.label}\". Keep up the steady flow!"
                } else {
                    "+${response.xpBonus} XP — Honest check-in logged. Take a reset if you'd like!"
                },
                accentAmber = !response.productive
            )
        }
    }

    fun setTimeWasteDetectorEnabled(enabled: Boolean) {
        viewModelScope.launch {
            disciplineRepo.setTimeWasteDetectorEnabled(enabled)
            if (!enabled) com.example.discipline.TimeWasteDetector.resetTracking()
            emitToast(
                if (enabled) "10-Min Time-Waste Detector active." else "Time-Waste Detector paused."
            )
        }
    }

    fun toggleProductiveWhitelistPkg(pkg: String) {
        viewModelScope.launch {
            disciplineRepo.toggleProductiveWhitelist(pkg)
        }
    }

    fun startPlannedBreak5m() {
        com.example.discipline.TimeWasteDetector.startPlannedBreak(5)
        emitToast("5-minute planned break started. Time-Waste detector paused briefly.")
    }

    fun completeUrgeReset() {
        viewModelScope.launch {
            disciplineRepo.recordUrgeResetCompleted()
            emitToast("+25 XP — Reset complete. You chose clarity over impulse!")
        }
    }

    fun setUrgeSleepReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            disciplineRepo.setUrgeSleepReminderEnabled(enabled)
        }
    }

    fun claimDailyMission(mission: com.example.discipline.DailyMission) {
        viewModelScope.launch {
            disciplineRepo.claimMissionReward(mission)
            emitToast("Mission Complete! +${mission.xpReward} XP awarded.")
        }
    }

    fun saveAccountabilityCall(
        enabled: Boolean,
        contactName: String,
        phoneNumber: String,
        autoLaunchDialer: Boolean
    ) {
        viewModelScope.launch {
            val clean = com.example.discipline.AccountabilityCallHelper.sanitizePhoneNumber(phoneNumber)
            if (enabled && !com.example.discipline.AccountabilityCallHelper.isValidPhoneNumber(clean)) {
                emitToast("Enter a valid phone number (at least 6 digits) first.", accentAmber = true)
                return@launch
            }
            disciplineRepo.setAccountabilityCallConfig(
                enabled = enabled,
                contactName = contactName,
                phoneNumber = clean.ifBlank { phoneNumber.trim() },
                autoLaunchDialer = autoLaunchDialer
            )
            emitToast(
                if (enabled) {
                    "Accountability Call ARMED -> ${contactName.trim().ifBlank { clean }}"
                } else {
                    "Accountability Call paused."
                },
                accentAmber = !enabled
            )
        }
    }

    fun testAccountabilityCall(phoneNumber: String) {
        val clean = com.example.discipline.AccountabilityCallHelper.sanitizePhoneNumber(phoneNumber)
        if (!com.example.discipline.AccountabilityCallHelper.isValidPhoneNumber(clean)) {
            emitToast("Enter a valid phone number (at least 6 digits) to test dialer.", accentAmber = true)
            return
        }
        val launched = com.example.discipline.AccountabilityCallHelper.launchDialer(appContext, clean)
        if (!launched) {
            emitToast("No phone dialer app found on this device.", accentAmber = true)
        }
    }

    fun clearPrivateDisciplineLogs() {
        viewModelScope.launch {
            disciplineRepo.clearPrivateLogs()
            emitToast("Private blocked-attempt & check-in logs cleared.")
        }
    }

    private fun emitToast(message: String, accentAmber: Boolean = false) {
        _toasts.tryEmit(UiToast(message, accentAmber))
    }
}
