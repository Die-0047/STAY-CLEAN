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

            val currentLimits = repo.getSnapshot().appDailyLimits
            val summaries = withContext(Dispatchers.IO) {
                UsageStatsHelper.buildUsageSummaries(appContext, currentLimits)
            }
            _usageSummaries.value = summaries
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
            repo.removeBlockedKeyword(keyword)
            emitToast("Removed keyword \"$keyword\".")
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
            repo.removeBlockedWebsite(domain)
            emitToast("Removed $domain from blocked websites.")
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

    fun clearLocalHistory() {
        viewModelScope.launch {
            repo.clearLocalHistory()
            emitToast("Local Shield counters and intentions cleared.")
        }
    }

    private fun emitToast(message: String, accentAmber: Boolean = false) {
        _toasts.tryEmit(UiToast(message, accentAmber))
    }
}
