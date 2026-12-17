package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.MistakeAnalysisResult
import com.example.ai.RescheduledBlockProposal
import com.example.data.AspectTrackerRepository
import com.example.data.CbseStudyPrepRepository
import com.example.data.ChapterMastery
import com.example.data.CustomDailyReminder
import com.example.data.CustomDayPreset
import com.example.data.CustomHabitItem
import com.example.data.CustomThemePreset
import com.example.data.CustomWallpaperItem
import com.example.data.CustomWallpaperStore
import com.example.data.DailyReflection
import com.example.data.DefaultBlockTemplate
import com.example.data.DefaultSchedules
import com.example.data.DevicePreferences
import com.example.data.DevicePreferencesRepository
import com.example.data.LocalScheduleWindow
import com.example.data.MistakeCard
import com.example.data.MorningEnergyLevel
import com.example.data.ProfileAvatarStore
import com.example.data.SavedFlashcard
import com.example.data.ScheduleBlockDoc
import com.example.data.ScratchStrokeDoc
import com.example.data.StampInkColor
import com.example.data.StampPhotoFilter
import com.example.data.StudyStamp
import com.example.data.StudyStampPhotoStore
import com.example.data.StudyStampRepository
import com.example.data.SyllabusChapter
import com.example.data.TrackerStateDoc
import com.example.data.UniqueUpgradesRepository
import com.example.data.UniqueUpgradesSnapshot
import com.example.data.daysUntilIsoDate
import com.example.data.format12h
import com.example.data.formatLiveClock
import com.example.data.parseMinutes
import com.example.data.requiredHabitsForStreak
import com.example.data.todayIsoDate
import java.util.UUID
import com.example.reminders.AspectKeepAliveService
import com.example.reminders.BackgroundStreakTracker
import com.example.reminders.DailyReminderScheduler
import com.example.reminders.ScheduleTransitionMonitor
import com.example.timer.AmbientSoundscape
import com.example.timer.AmbientSoundscapePlayer
import com.example.timer.FocusTimerController
import com.example.timer.FocusTimerService
import com.example.timer.SoundAlertPlayer
import com.example.timer.TimerPhase
import com.example.widget.AspectScheduleWidgetProvider
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Date

private const val TAG = "AspectTrackerVM"
private const val STOP_TIMEOUT_MS = 5000L

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

data class NowBannerSnapshot(
    val clockText: String = formatLiveClock(),
    val activeBlockId: String? = null,
    val activeTitle: String = "Loading schedule...",
    val timeRangeText: String = "",
    val remainingLabel: String = "--",
    val nextBlockText: String = "",
    val activeBlockProgress: Float = 0f,
    val activeBlockRemainingMinutes: Int = 0
)

data class CloudTrackerBundle(
    val tracker: TrackerStateDoc,
    val allBlocks: List<ScheduleBlockDoc>,
    val strokes: List<ScratchStrokeDoc>
) {
    val activeBlocks: List<ScheduleBlockDoc>
        get() = allBlocks
            .filter { it.dayMode == tracker.dayMode }
            .sortedWith(compareBy({ parseMinutes(it.startTime) }, { it.sortOrder }))

    val daysToTarget: Int
        get() = daysUntilIsoDate(tracker.countdownDateIso)
}

data class UiToast(
    val message: String,
    val accentAmber: Boolean = false
)

class AspectTrackerViewModel(
    private val repository: AspectTrackerRepository,
    private val devicePrefs: DevicePreferencesRepository,
    private val currentUserId: String,
    private val appContext: Context
) : ViewModel() {

    private val _clockTick = MutableStateFlow(System.currentTimeMillis())
    val clockTick: StateFlow<Long> = _clockTick.asStateFlow()

    private val _toasts = MutableSharedFlow<UiToast>(extraBufferCapacity = 6)
    val toasts: SharedFlow<UiToast> = _toasts.asSharedFlow()

    private val _localNotesDraft = MutableStateFlow<String?>(null)
    private var notesSaveJob: Job? = null
    private var rolloverHandledForDate: String? = null
    private val firedInAppAlerts = mutableSetOf<String>()

    private val studyStampRepo = StudyStampRepository(appContext)
    private val cbsePrepRepo = CbseStudyPrepRepository(appContext)
    private val uniqueUpgradesRepo = UniqueUpgradesRepository(appContext)

    val preferences: StateFlow<DevicePreferences> = devicePrefs.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = DevicePreferences()
        )

    val studyStamps: StateFlow<List<StudyStamp>> = studyStampRepo.stampsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    val pinnedStampStickerIds: StateFlow<List<String>> = studyStampRepo.pinnedStickerIdsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    val dailyReflections: StateFlow<Map<String, DailyReflection>> = studyStampRepo.reflectionsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyMap()
        )

    val syllabusChapters: StateFlow<List<SyllabusChapter>> = cbsePrepRepo.chaptersFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    val mistakeCards: StateFlow<List<MistakeCard>> = cbsePrepRepo.mistakeCardsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    val uniqueUpgrades: StateFlow<UniqueUpgradesSnapshot> = uniqueUpgradesRepo.snapshotFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UniqueUpgradesSnapshot()
        )

    val cloudState: StateFlow<CloudUiState<CloudTrackerBundle>> = combine(
        repository.observeTrackerState(currentUserId),
        repository.observeScheduleBlocks(currentUserId),
        repository.observeScratchStrokes(currentUserId)
    ) { tracker, blocks, strokes ->
        if (tracker == null) {
            CloudUiState.Loading
        } else {
            CloudUiState.Success(CloudTrackerBundle(tracker, blocks, strokes))
        }
    }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing Aspect Tracker data", rootError)
            emit(CloudUiState.Error(rootError.message ?: "Unable to sync Aspect Tracker data"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = CloudUiState.Loading
        )

    init {
        viewModelScope.launch {
            val initResult = repository.ensureInitialized(currentUserId)
            initResult.onFailure { err ->
                emitToast(err.localizedMessage ?: "Cloud initialization failed", accentAmber = true)
            }
        }

        // Sync native Android daily reminders (6 PM, 8 PM, and custom), midnight streak rollover,
        // schedule-change alarms, and the Persistent Foreground Monitor service
        viewModelScope.launch {
            FocusTimerService.restoreIfRunning(appContext)
            BackgroundStreakTracker.scheduleMidnightRolloverAlarm(appContext)
            devicePrefs.preferencesFlow.collect { prefs ->
                DailyReminderScheduler.syncReminders(
                    appContext,
                    enable6Pm = prefs.reminder6PmEnabled,
                    enable8Pm = prefs.reminder8PmEnabled,
                    customReminders = prefs.customDailyReminders
                )
                if (prefs.scheduleTransitionAlertsEnabled) {
                    ScheduleTransitionMonitor.scheduleNextBoundaryAlarm(
                        appContext,
                        prefs.cachedAllScheduleWindows
                    )
                } else {
                    ScheduleTransitionMonitor.cancelNextBoundaryAlarm(appContext)
                }
                if (prefs.keepAliveEnabled) {
                    if (!AspectKeepAliveService.isRunning.value) {
                        AspectKeepAliveService.start(appContext)
                    }
                } else if (AspectKeepAliveService.isRunning.value) {
                    AspectKeepAliveService.stop(appContext)
                }
            }
        }

        // Mirror active schedule windows, countdown, streak, and today's habit count locally so
        // AspectKeepAliveService, schedule-change alarms, and Home Widget stay accurate 24/7
        viewModelScope.launch {
            cloudState.collect { state ->
                if (state is CloudUiState.Success) {
                    val tracker = state.data.tracker
                    val todayKey = todayIsoDate()
                    devicePrefs.seedCustomHabitsFromCloudFlagsIfUnset(
                        flags = listOf(
                            tracker.check1Done,
                            tracker.check2Done,
                            tracker.check3Done,
                            tracker.check4Done,
                            tracker.check5Done,
                            tracker.check6Done
                        ),
                        todayIso = todayKey
                    )
                    val prefsSnap = devicePrefs.getSnapshot()
                    val doneCount = prefsSnap.completedHabitsCount(todayKey)
                    val totalCount = prefsSnap.totalHabitsCount()
                    val allWindows = state.data.activeBlocks.map { block ->
                        LocalScheduleWindow(
                            startTime = block.startTime,
                            endTime = block.endTime,
                            title = block.title,
                            blockType = block.blockType
                        )
                    }
                    val studyWindows = allWindows.filter {
                        it.blockType == "study" || it.blockType == "noscreen"
                    }
                    devicePrefs.updateCachedStudyWindows(studyWindows)
                    devicePrefs.updateWidgetMirror(
                        allWindows = allWindows,
                        countdownTitle = tracker.countdownTitle,
                        countdownDateIso = tracker.countdownDateIso,
                        streakCount = tracker.streakCount,
                        completedHabitsToday = doneCount,
                        totalHabitsToday = totalCount
                    )
                    if (preferences.value.scheduleTransitionAlertsEnabled) {
                        ScheduleTransitionMonitor.scheduleNextBoundaryAlarm(appContext, allWindows)
                    }
                    AspectScheduleWidgetProvider.requestUpdateAll(appContext)
                }
            }
        }

        // Live 15-second ticker for NOW banner, midnight rollover, and in-app 6 PM / 8 PM pings
        viewModelScope.launch {
            while (isActive) {
                _clockTick.value = System.currentTimeMillis()
                checkMidnightRolloverAndDailyPings()
                delay(15_000L)
            }
        }
    }

    fun emitToast(message: String, accentAmber: Boolean = false) {
        _toasts.tryEmit(UiToast(message, accentAmber))
    }

    fun computeNowBanner(bundle: CloudTrackerBundle, nowMillis: Long): NowBannerSnapshot {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val nowMins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val clockText = formatLiveClock(Date(nowMillis))
        val list = bundle.activeBlocks

        val activeIdx = list.indexOfFirst { block ->
            val s = parseMinutes(block.startTime)
            val e = parseMinutes(block.endTime)
            nowMins in s until e
        }

        return if (activeIdx != -1) {
            val active = list[activeIdx]
            val startMin = parseMinutes(active.startTime)
            val endMin = parseMinutes(active.endTime)
            val totalSpan = (endMin - startMin).coerceAtLeast(1)
            val elapsed = (nowMins - startMin).coerceIn(0, totalSpan)
            val progress = (elapsed.toFloat() / totalSpan.toFloat()).coerceIn(0f, 1f)
            val rem = (endMin - nowMins).coerceAtLeast(1)
            val next = list.getOrNull(activeIdx + 1)
            NowBannerSnapshot(
                clockText = clockText,
                activeBlockId = active.id,
                activeTitle = active.title,
                timeRangeText = "${format12h(active.startTime)} \u2013 ${format12h(active.endTime)}",
                remainingLabel = "${rem}m",
                nextBlockText = next?.let { "Next: ${format12h(it.startTime)} \u2014 ${it.title}" }
                    ?: "Final block of the day",
                activeBlockProgress = progress,
                activeBlockRemainingMinutes = rem
            )
        } else {
            val upcoming = list.firstOrNull { parseMinutes(it.startTime) > nowMins }
            if (upcoming != null) {
                val until = (parseMinutes(upcoming.startTime) - nowMins).coerceAtLeast(1)
                NowBannerSnapshot(
                    clockText = clockText,
                    activeBlockId = null,
                    activeTitle = "Transition / Free Time",
                    timeRangeText = "Between blocks",
                    remainingLabel = "${until}m",
                    nextBlockText = "Up next at ${format12h(upcoming.startTime)}: ${upcoming.title}"
                )
            } else {
                NowBannerSnapshot(
                    clockText = clockText,
                    activeBlockId = null,
                    activeTitle = "Rest & Sleep (<11 PM)",
                    timeRangeText = "After schedule",
                    remainingLabel = "Zzz",
                    nextBlockText = "Checkboxes auto-reset at midnight"
                )
            }
        }
    }

    private fun checkMidnightRolloverAndDailyPings() {
        val success = cloudState.value as? CloudUiState.Success ?: return
        val tracker = success.data.tracker
        val cal = Calendar.getInstance()
        val todayKey = todayIsoDate(cal)

        // Midnight rollover with automatic Streak Freeze protection
        if (tracker.lastActiveDate.isNotBlank() &&
            tracker.lastActiveDate != todayKey &&
            rolloverHandledForDate != todayKey
        ) {
            rolloverHandledForDate = todayKey
            val prefsNow = preferences.value
            val yesterdayKey = tracker.lastActiveDate
            val totalHabits = prefsNow.totalHabitsCount()
            val requiredCount = requiredHabitsForStreak(totalHabits)
            val doneCount = maxOf(
                prefsNow.completedHabitsCount(yesterdayKey),
                tracker.completedHabitCount()
            ).coerceAtMost(totalHabits)
            viewModelScope.launch {
                val freezeProtected = doneCount < requiredCount &&
                    tracker.streakCount > 0L &&
                    prefsNow.autoUseStreakFreeze &&
                    prefsNow.streakFreezeTokens > 0 &&
                    devicePrefs.consumeStreakFreezeToken(todayKey)

                val nextStreak = when {
                    doneCount >= requiredCount -> tracker.streakCount + 1L
                    freezeProtected -> tracker.streakCount
                    else -> 0L
                }

                devicePrefs.clearAllCustomHabitChecks()
                repository.updateHabitsState(
                    currentUserId,
                    mapOf(
                        "streakCount" to nextStreak,
                        "lastActiveDate" to todayKey,
                        "waterMl" to 0L,
                        "check1Done" to false,
                        "check2Done" to false,
                        "check3Done" to false,
                        "check4Done" to false,
                        "check5Done" to false,
                        "check6Done" to false
                    )
                ).onSuccess {
                    if (doneCount >= requiredCount) {
                        val earnedFreeze = devicePrefs.awardStreakFreezeIfEligible(nextStreak)
                        val bonus = if (earnedFreeze) " +1 Streak Freeze Token earned!" else ""
                        emitToast(
                            "New day! Yesterday logged ($doneCount/$totalHabits). Streak: $nextStreak.$bonus",
                            accentAmber = true
                        )
                    } else if (freezeProtected) {
                        emitToast(
                            "Streak Freeze auto-applied! Your $nextStreak-day streak is safe.",
                            accentAmber = true
                        )
                    } else {
                        if (tracker.streakCount >= 2L) {
                            uniqueUpgradesRepo.armPhoenixComebackQuest(tracker.streakCount, todayKey)
                            emitToast(
                                "Phoenix Comeback Quest armed! Complete $requiredCount/$totalHabits habits + 2 stamps today to recover half your streak.",
                                accentAmber = true
                            )
                        } else {
                            emitToast(
                                "New day! Yesterday logged ($doneCount/$totalHabits). Streak reset to 0.",
                                accentAmber = true
                            )
                        }
                    }
                }
            }
        }

        // In-app 6 PM & 8 PM alert checks while app is foregrounded
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val key18 = "${todayKey}_18"
        val key20 = "${todayKey}_20"
        val prefs = preferences.value

        if (hour == 18 && minute == 0 && prefs.reminder6PmEnabled && firedInAppAlerts.add(key18)) {
            SoundAlertPlayer.playSound(appContext, prefs.activeSound())
            emitToast("6:00 PM \u2014 No-Screen Hour! Rest your eyes & step offline.", accentAmber = true)
        }
        if (hour == 20 && minute == 0 && prefs.reminder8PmEnabled && firedInAppAlerts.add(key20)) {
            SoundAlertPlayer.playSound(appContext, prefs.activeSound())
            emitToast("8:00 PM \u2014 Workout & Boxing Time! Start with 7m knee warm-up.", accentAmber = true)
        }
        prefs.customDailyReminders.forEach { reminder ->
            if (reminder.enabled && reminder.hour24 == hour && reminder.minute == minute) {
                val customKey = "${todayKey}_custom_${reminder.id}_${hour}_${minute}"
                if (firedInAppAlerts.add(customKey)) {
                    SoundAlertPlayer.playSound(appContext, prefs.activeSound())
                    emitToast("${format12h(reminder.time24h())} \u2014 ${reminder.title}", accentAmber = true)
                }
            }
        }
    }

    fun selectDayMode(targetMode: String) {
        if (targetMode !in listOf("weekday", "sunday", "custom")) return
        val bundle = (cloudState.value as? CloudUiState.Success)?.data ?: return
        if (bundle.tracker.dayMode == targetMode) return
        viewModelScope.launch {
            if (targetMode == "custom" && bundle.allBlocks.none { it.dayMode == "custom" }) {
                val activePreset = preferences.value.activeCustomDayPreset()
                val seedBlocks = if (activePreset == CustomDayPreset.REST_DAY) {
                    DefaultSchedules.customRestDay
                } else {
                    DefaultSchedules.customExtraStudy
                }
                repository.replaceScheduleForDayMode(currentUserId, "custom", seedBlocks)
            }
            repository.updatePreferences(currentUserId, dayMode = targetMode)
                .onFailure { emitToast("Could not switch schedule mode", accentAmber = true) }
        }
    }

    fun toggleDayMode() {
        val current = (cloudState.value as? CloudUiState.Success)?.data?.tracker ?: return
        val next = when (current.dayMode) {
            "weekday" -> "sunday"
            "sunday" -> "custom"
            else -> "weekday"
        }
        selectDayMode(next)
    }

    fun applyCustomDayPreset(preset: CustomDayPreset) {
        val bundle = (cloudState.value as? CloudUiState.Success)?.data ?: return
        viewModelScope.launch {
            devicePrefs.setActiveCustomDayPreset(preset.id)
            if (bundle.tracker.dayMode != "custom") {
                repository.updatePreferences(currentUserId, dayMode = "custom")
            }
            when (preset) {
                CustomDayPreset.EXTRA_STUDY -> {
                    repository.replaceScheduleForDayMode(currentUserId, "custom", DefaultSchedules.customExtraStudy)
                        .onSuccess { emitToast("Extra Study Marathon schedule loaded!") }
                        .onFailure { emitToast("Could not load Extra Study preset", accentAmber = true) }
                }
                CustomDayPreset.REST_DAY -> {
                    repository.replaceScheduleForDayMode(currentUserId, "custom", DefaultSchedules.customRestDay)
                        .onSuccess { emitToast("Rest & Recharge Day schedule loaded!") }
                        .onFailure { emitToast("Could not load Rest Day preset", accentAmber = true) }
                }
                CustomDayPreset.DIY_CUSTOM -> {
                    if (bundle.allBlocks.none { it.dayMode == "custom" }) {
                        repository.replaceScheduleForDayMode(currentUserId, "custom", DefaultSchedules.customExtraStudy)
                    }
                    emitToast("DIY Custom Day ready — edit, add, or AI-rebalance freely!")
                }
            }
        }
    }

    fun toggleThemeMode() {
        val current = (cloudState.value as? CloudUiState.Success)?.data?.tracker ?: return
        val next = if (current.themeMode == "dark") "light" else "dark"
        viewModelScope.launch {
            repository.updatePreferences(currentUserId, themeMode = next)
                .onFailure { emitToast("Could not switch theme", accentAmber = true) }
        }
    }

    fun updateCountdownTarget(title: String, dateIso: String) {
        viewModelScope.launch {
            repository.updatePreferences(
                currentUserId,
                countdownTitle = title,
                countdownDateIso = dateIso
            ).onSuccess {
                emitToast("Countdown updated to $title")
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "Invalid countdown date", accentAmber = true)
            }
        }
    }

    fun toggleEyeRest() {
        val current = (cloudState.value as? CloudUiState.Success)?.data?.tracker ?: return
        val next = !current.eyeRestEnabled
        viewModelScope.launch {
            repository.updatePreferences(currentUserId, eyeRestEnabled = next)
                .onFailure { emitToast("Failed to update eye-rest setting", accentAmber = true) }
        }
    }

    fun saveBlock(
        existingId: String?,
        startTime: String,
        endTime: String,
        title: String,
        blockType: String
    ) {
        val bundle = (cloudState.value as? CloudUiState.Success)?.data ?: return
        val nextOrder = (bundle.activeBlocks.maxOfOrNull { it.sortOrder } ?: 0L) + 1L
        val existingOrder = bundle.allBlocks.firstOrNull { it.id == existingId }?.sortOrder ?: nextOrder

        viewModelScope.launch {
            repository.saveScheduleBlock(
                userId = currentUserId,
                existingBlockId = existingId,
                dayMode = bundle.tracker.dayMode,
                startTime = startTime,
                endTime = endTime,
                title = title,
                blockType = blockType,
                sortOrder = existingOrder
            ).onSuccess {
                emitToast(if (existingId == null) "Schedule block added!" else "Schedule block updated!")
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "Could not save block", accentAmber = true)
            }
        }
    }

    fun deleteBlock(blockId: String) {
        viewModelScope.launch {
            repository.deleteScheduleBlock(currentUserId, blockId)
                .onSuccess { emitToast("Schedule block removed") }
                .onFailure { emitToast("Could not delete block", accentAmber = true) }
        }
    }

    fun resetCurrentSchedule() {
        val dayMode = (cloudState.value as? CloudUiState.Success)?.data?.tracker?.dayMode ?: return
        val activePreset = preferences.value.activeCustomDayPreset()
        viewModelScope.launch {
            repository.resetScheduleForDayMode(currentUserId, dayMode, activePreset)
                .onSuccess { emitToast("Schedule reset to default.") }
                .onFailure { emitToast("Could not reset schedule", accentAmber = true) }
        }
    }

    fun applyRebalancedSchedule(proposals: List<RescheduledBlockProposal>) {
        val dayMode = (cloudState.value as? CloudUiState.Success)?.data?.tracker?.dayMode ?: return
        if (proposals.isEmpty()) return
        val templates = proposals.mapIndexed { idx, p ->
            DefaultBlockTemplate(
                id = "${dayMode}_ai_${idx + 1}_${UUID.randomUUID().toString().replace("-", "").take(5)}",
                dayMode = dayMode,
                startTime = p.startTime,
                endTime = p.endTime,
                title = p.title.take(100),
                blockType = p.blockType,
                sortOrder = (idx + 1).toLong()
            )
        }
        viewModelScope.launch {
            repository.replaceScheduleForDayMode(currentUserId, dayMode, templates)
                .onSuccess {
                    emitToast("AI Schedule applied (${templates.size} blocks synced)!")
                }
                .onFailure { err ->
                    emitToast(err.localizedMessage ?: "Could not apply rebalanced schedule", accentAmber = true)
                }
        }
    }

    fun adjustWater(deltaMl: Long) {
        val current = (cloudState.value as? CloudUiState.Success)?.data?.tracker ?: return
        val nextWater = (current.waterMl + deltaMl).coerceIn(0L, 5000L)
        val fields = mutableMapOf<String, Any>("waterMl" to nextWater)
        if (nextWater >= 3000L && !current.check2Done) {
            fields["check2Done"] = true
        }
        viewModelScope.launch {
            if (nextWater >= 3000L) {
                val updated = devicePrefs.markWaterHabitDoneIfPresent()
                mirrorHabitsToCloud(updated)
            }
            repository.updateHabitsState(currentUserId, fields)
                .onFailure { emitToast("Could not update water intake", accentAmber = true) }
        }
    }

    fun toggleHabit(habitIndex: Int, done: Boolean) {
        val key = "check${habitIndex}Done"
        viewModelScope.launch {
            repository.updateHabitsState(currentUserId, mapOf(key to done))
                .onFailure { emitToast("Could not update habit", accentAmber = true) }
        }
    }

    private suspend fun mirrorHabitsToCloud(habits: List<CustomHabitItem>) {
        val todayKey = todayIsoDate()
        val fields = mutableMapOf<String, Any>()
        for (i in 0 until 6) {
            fields["check${i + 1}Done"] = habits.getOrNull(i)?.isDoneToday(todayKey) == true
        }
        repository.updateHabitsState(currentUserId, fields)
        val bundle = (cloudState.value as? CloudUiState.Success)?.data
        if (bundle != null) {
            val allWindows = bundle.activeBlocks.map {
                LocalScheduleWindow(it.startTime, it.endTime, it.title, it.blockType)
            }
            devicePrefs.updateWidgetMirror(
                allWindows = allWindows,
                countdownTitle = bundle.tracker.countdownTitle,
                countdownDateIso = bundle.tracker.countdownDateIso,
                streakCount = bundle.tracker.streakCount,
                completedHabitsToday = habits.count { it.isDoneToday(todayKey) },
                totalHabitsToday = habits.size.coerceAtLeast(1)
            )
            AspectScheduleWidgetProvider.requestUpdateAll(appContext)
        }
    }

    fun toggleCustomHabit(habitId: String, done: Boolean) {
        viewModelScope.launch {
            val updated = devicePrefs.toggleCustomHabit(habitId, done)
            mirrorHabitsToCloud(updated)
            if (done) {
                com.example.discipline.DisciplineRepository(appContext).recordHabitCompletedXp(10)
            }
        }
    }

    fun addCustomHabit(label: String, category: String = "Study") {
        viewModelScope.launch {
            val created = devicePrefs.addCustomHabit(label, category)
            if (created != null) {
                mirrorHabitsToCloud(devicePrefs.getSnapshot().customHabits)
                emitToast("Added daily habit: ${created.label}")
            } else {
                emitToast("Habit title cannot be empty", accentAmber = true)
            }
        }
    }

    fun updateCustomHabit(habitId: String, label: String, category: String) {
        viewModelScope.launch {
            devicePrefs.updateCustomHabit(habitId, label, category)
            emitToast("Daily habit updated!")
        }
    }

    fun deleteCustomHabit(habitId: String) {
        viewModelScope.launch {
            val removed = devicePrefs.deleteCustomHabit(habitId)
            if (removed) {
                mirrorHabitsToCloud(devicePrefs.getSnapshot().customHabits)
                emitToast("Habit removed", accentAmber = true)
            } else {
                emitToast("Keep at least 1 daily habit active.", accentAmber = true)
            }
        }
    }

    fun resetCustomHabitsToDefault() {
        viewModelScope.launch {
            devicePrefs.resetCustomHabitsToDefault()
            mirrorHabitsToCloud(devicePrefs.getSnapshot().customHabits)
            emitToast("Daily habits reset to 6 defaults")
        }
    }

    fun applyRebalancedHabits(newHabits: List<CustomHabitItem>) {
        if (newHabits.isEmpty()) return
        viewModelScope.launch {
            devicePrefs.replaceAllCustomHabits(newHabits)
            mirrorHabitsToCloud(devicePrefs.getSnapshot().customHabits)
            emitToast("AI Rebalanced ${newHabits.size} daily habits!")
        }
    }

    fun updateTopTarget(index: Int, value: String) {
        val key = when (index) {
            1 -> "top1"
            2 -> "top2"
            else -> "top3"
        }
        viewModelScope.launch {
            repository.updateHabitsState(currentUserId, mapOf(key to value.take(200)))
        }
    }

    fun completeDayNow() {
        val current = (cloudState.value as? CloudUiState.Success)?.data?.tracker ?: return
        val prefsNow = preferences.value
        val todayKey = todayIsoDate()
        val totalHabits = prefsNow.totalHabitsCount()
        val requiredCount = requiredHabitsForStreak(totalHabits)
        val doneCount = prefsNow.completedHabitsCount(todayKey)

        viewModelScope.launch {
            val freezeProtected = doneCount < requiredCount &&
                current.streakCount > 0L &&
                prefsNow.autoUseStreakFreeze &&
                prefsNow.streakFreezeTokens > 0 &&
                devicePrefs.consumeStreakFreezeToken(todayKey)

            val nextStreak = when {
                doneCount >= requiredCount -> current.streakCount + 1L
                freezeProtected -> current.streakCount
                else -> 0L
            }

            devicePrefs.clearAllCustomHabitChecks()
            repository.updateHabitsState(
                currentUserId,
                mapOf(
                    "streakCount" to nextStreak,
                    "lastActiveDate" to todayKey,
                    "waterMl" to 0L,
                    "check1Done" to false,
                    "check2Done" to false,
                    "check3Done" to false,
                    "check4Done" to false,
                    "check5Done" to false,
                    "check6Done" to false
                )
            ).onSuccess {
                if (doneCount >= requiredCount) {
                    val earnedFreeze = devicePrefs.awardStreakFreezeIfEligible(nextStreak)
                    SoundAlertPlayer.playSound(appContext, preferences.value.activeSound())
                    val bonus = if (earnedFreeze) " Earned +1 Streak Freeze Token!" else ""
                    emitToast("Day logged ($doneCount/$totalHabits)! Streak is now $nextStreak days.$bonus")
                } else if (freezeProtected) {
                    emitToast(
                        "Streak Freeze used! Your $nextStreak-day streak is protected.",
                        accentAmber = true
                    )
                } else {
                    if (current.streakCount >= 2L) {
                        uniqueUpgradesRepo.armPhoenixComebackQuest(current.streakCount, todayKey)
                        emitToast(
                            "Phoenix Comeback Quest unlocked! Hit $requiredCount/$totalHabits habits + 2 stamps to restore half your streak.",
                            accentAmber = true
                        )
                    } else {
                        emitToast(
                            "Logged $doneCount/$totalHabits (need $requiredCount+ to keep streak). Fresh start tomorrow!",
                            accentAmber = true
                        )
                    }
                }
            }.onFailure {
                emitToast("Could not complete day", accentAmber = true)
            }
        }
    }

    fun updateScratchNotesDebounced(newNotes: String) {
        _localNotesDraft.value = newNotes
        notesSaveJob?.cancel()
        notesSaveJob = viewModelScope.launch {
            delay(500L)
            repository.updateScratchNotes(currentUserId, newNotes)
        }
    }

    fun clearScratchNotes() {
        notesSaveJob?.cancel()
        _localNotesDraft.value = ""
        viewModelScope.launch {
            repository.updateScratchNotes(currentUserId, "")
                .onSuccess { emitToast("Recall notes cleared") }
        }
    }

    fun addScratchStroke(
        colorHex: String,
        strokeWidth: Float,
        eraser: Boolean,
        points: List<Pair<Float, Float>>
    ) {
        val bundle = (cloudState.value as? CloudUiState.Success)?.data ?: return
        val nextIndex = (bundle.strokes.maxOfOrNull { it.orderIndex } ?: -1L) + 1L
        viewModelScope.launch {
            repository.addScratchStroke(
                userId = currentUserId,
                colorHex = colorHex,
                strokeWidth = strokeWidth,
                eraser = eraser,
                orderIndex = nextIndex,
                points = points
            )
        }
    }

    fun undoLastScratchStroke() {
        val bundle = (cloudState.value as? CloudUiState.Success)?.data ?: return
        val lastStroke = bundle.strokes.maxByOrNull { it.orderIndex } ?: return
        viewModelScope.launch {
            repository.deleteScratchStroke(currentUserId, lastStroke.id)
        }
    }

    fun clearScratchCanvas() {
        viewModelScope.launch {
            repository.clearAllScratchStrokes(currentUserId)
                .onSuccess { emitToast("Scratch canvas cleared") }
        }
    }

    // Device preferences actions
    fun selectWallpaper(wallpaperId: String) {
        viewModelScope.launch { devicePrefs.setWallpaper(wallpaperId) }
    }

    fun updateScrimAlpha(alpha: Float) {
        viewModelScope.launch { devicePrefs.setScrimAlpha(alpha) }
    }

    fun uploadCustomWallpaper(uri: Uri) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                CustomWallpaperStore.saveFromUri(appContext, uri)
            }
            if (saved != null) {
                devicePrefs.addCustomWallpaper(saved)
                emitToast("Uploaded & applied \"${saved.title}\" wallpaper!")
            } else {
                emitToast("Could not read selected image.", accentAmber = true)
            }
        }
    }

    fun deleteCustomWallpaper(id: String) {
        viewModelScope.launch {
            val removed = devicePrefs.removeCustomWallpaper(id)
            if (removed != null) {
                withContext(Dispatchers.IO) {
                    CustomWallpaperStore.deleteFile(appContext, removed.fileName)
                }
                emitToast("Removed \"${removed.title}\" wallpaper", accentAmber = true)
            }
        }
    }

    fun matchThemeToWallpaper(item: CustomWallpaperItem) {
        viewModelScope.launch {
            val extracted = withContext(Dispatchers.IO) {
                CustomWallpaperStore.extractMatchingTheme(appContext, item)
            }
            if (extracted != null) {
                devicePrefs.saveCustomTheme(extracted)
                emitToast("Applied \"${extracted.name}\" matched from your wallpaper!")
            } else {
                emitToast("Could not sample colors from that wallpaper.", accentAmber = true)
            }
        }
    }

    fun selectTheme(themeId: String) {
        viewModelScope.launch {
            devicePrefs.setSelectedTheme(themeId)
        }
    }

    fun toggleLivingBackdrop(enabled: Boolean) {
        viewModelScope.launch {
            devicePrefs.setLivingBackdropEnabled(enabled)
            emitToast(
                if (enabled) "Living Desk Backdrop enabled" else "Desk Backdrop set to Static mode"
            )
        }
    }

    fun saveCustomTheme(theme: CustomThemePreset) {
        viewModelScope.launch {
            devicePrefs.saveCustomTheme(theme)
            emitToast("Saved & applied \"${theme.name}\" theme!")
        }
    }

    fun deleteCustomTheme(id: String) {
        viewModelScope.launch {
            devicePrefs.deleteCustomTheme(id)
            emitToast("Removed custom theme", accentAmber = true)
        }
    }

    fun importCustomThemeJson(uri: Uri) {
        viewModelScope.launch {
            val imported = withContext(Dispatchers.IO) {
                CustomWallpaperStore.importThemeFromJsonUri(appContext, uri)
            }
            if (imported != null) {
                devicePrefs.saveCustomTheme(imported)
                emitToast("Uploaded & applied \"${imported.name}\" theme!")
            } else {
                emitToast(
                    "Invalid theme JSON file. Expects name, primaryHex, and secondaryHex.",
                    accentAmber = true
                )
            }
        }
    }

    fun exportThemeJson(theme: CustomThemePreset, destinationUri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val json = CustomWallpaperStore.exportThemeToJson(theme)
                    appContext.contentResolver.openOutputStream(destinationUri)?.bufferedWriter()?.use {
                        it.write(json)
                    }
                    true
                }.getOrDefault(false)
            }
            if (ok) {
                emitToast("Exported \"${theme.name}\" theme file!")
            } else {
                emitToast("Could not export theme file.", accentAmber = true)
            }
        }
    }

    fun selectSound(soundId: String) {
        viewModelScope.launch { devicePrefs.setSelectedSound(soundId) }
    }

    fun addCustomSound(id: String, title: String, uriString: String) {
        viewModelScope.launch {
            devicePrefs.addCustomSound(id, title, uriString)
            emitToast("Added & selected \"$title\"")
        }
    }

    fun removeCustomSound(id: String) {
        viewModelScope.launch {
            devicePrefs.removeCustomSound(id)
            emitToast("Removed custom sound")
        }
    }

    fun toggleReminder6Pm(enabled: Boolean) {
        viewModelScope.launch {
            devicePrefs.setReminder6Pm(enabled)
            emitToast(
                if (enabled) "6:00 PM No-Screen reminder enabled" else "6:00 PM reminder paused",
                accentAmber = !enabled
            )
        }
    }

    fun toggleReminder8Pm(enabled: Boolean) {
        viewModelScope.launch {
            devicePrefs.setReminder8Pm(enabled)
            emitToast(
                if (enabled) "8:00 PM Workout reminder enabled" else "8:00 PM reminder paused",
                accentAmber = !enabled
            )
        }
    }

    fun toggleKeepAlive(enabled: Boolean) {
        viewModelScope.launch {
            devicePrefs.setKeepAliveEnabled(enabled)
            if (enabled) {
                AspectKeepAliveService.start(appContext)
                emitToast("Background protection active \u2014 survives swipe-away")
            } else {
                AspectKeepAliveService.stop(appContext)
                emitToast("Background keep-alive paused", accentAmber = true)
            }
        }
    }

    fun toggleAutoStartOnBoot(enabled: Boolean) {
        viewModelScope.launch {
            devicePrefs.setAutoStartOnBootEnabled(enabled)
            emitToast(
                if (enabled) "Auto-start after phone restart enabled" else "Boot auto-start disabled",
                accentAmber = !enabled
            )
        }
    }

    fun toggleScheduleTransitionAlerts(enabled: Boolean) {
        viewModelScope.launch {
            devicePrefs.setScheduleTransitionAlertsEnabled(enabled)
            if (enabled) {
                val snapshot = devicePrefs.getSnapshot()
                ScheduleTransitionMonitor.scheduleNextBoundaryAlarm(
                    appContext,
                    snapshot.cachedAllScheduleWindows
                )
                emitToast("Schedule time-change notifications enabled")
            } else {
                ScheduleTransitionMonitor.cancelNextBoundaryAlarm(appContext)
                emitToast("Schedule time-change notifications paused", accentAmber = true)
            }
        }
    }

    fun testScheduleTransitionAlert() {
        viewModelScope.launch {
            val snapshot = devicePrefs.getSnapshot()
            val slot = ScheduleTransitionMonitor.resolveCurrentSlot(snapshot.cachedAllScheduleWindows)
            ScheduleTransitionMonitor.postScheduleTransitionNotification(
                context = appContext,
                slot = slot,
                prefs = snapshot,
                isTestPreview = true
            )
            emitToast("Previewing schedule work-time change alert")
        }
    }

    fun addCustomDailyReminder(title: String, message: String, hour24: Int, minute: Int) {
        viewModelScope.launch {
            val created = devicePrefs.addCustomDailyReminder(title, message, hour24, minute)
            emitToast("Daily notification set for ${format12h(created.time24h())}")
        }
    }

    fun toggleCustomDailyReminder(id: String, enabled: Boolean) {
        viewModelScope.launch {
            devicePrefs.toggleCustomDailyReminder(id, enabled)
            if (!enabled) {
                DailyReminderScheduler.cancelCustomReminder(appContext, id)
            }
            emitToast(
                if (enabled) "Daily notification enabled" else "Daily notification paused",
                accentAmber = !enabled
            )
        }
    }

    fun deleteCustomDailyReminder(id: String) {
        viewModelScope.launch {
            DailyReminderScheduler.cancelCustomReminder(appContext, id)
            devicePrefs.deleteCustomDailyReminder(id)
            emitToast("Custom daily notification removed", accentAmber = true)
        }
    }

    fun testCustomDailyReminder(reminder: CustomDailyReminder) {
        SoundAlertPlayer.playSound(appContext, preferences.value.activeSound())
        DailyReminderScheduler.postCustomReminderNotification(appContext, reminder)
        emitToast("Previewing \"${reminder.title}\" notification")
    }

    fun selectAmbientSoundscape(soundscapeId: String) {
        val scape = AmbientSoundscape.fromId(soundscapeId)
        val vol = preferences.value.ambientVolume
        viewModelScope.launch {
            devicePrefs.setAmbientSoundscape(scape.id)
            val timer = FocusTimerController.state.value
            val wasPlaying = AmbientSoundscapePlayer.state.value.isPlaying
            if (scape == AmbientSoundscape.OFF) {
                AmbientSoundscapePlayer.stop()
            } else if ((timer.running && timer.phase == TimerPhase.WORK) || wasPlaying) {
                AmbientSoundscapePlayer.start(scape, volume = vol)
            }
            emitToast(
                if (scape == AmbientSoundscape.OFF) {
                    "Ambient Study Sound Generator off"
                } else {
                    "Study Sound set to ${scape.label}"
                }
            )
        }
    }

    fun setAmbientVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        AmbientSoundscapePlayer.setVolume(clamped)
        viewModelScope.launch {
            devicePrefs.setAmbientVolume(clamped)
        }
    }

    fun toggleAutoUseStreakFreeze(enabled: Boolean) {
        viewModelScope.launch {
            devicePrefs.setAutoUseStreakFreeze(enabled)
            emitToast(
                if (enabled) "Auto Streak Freeze enabled for missed days" else "Auto Streak Freeze paused",
                accentAmber = !enabled
            )
        }
    }

    fun saveScannedFlashcards(cards: List<SavedFlashcard>) {
        if (cards.isEmpty()) return
        viewModelScope.launch {
            devicePrefs.saveFlashcards(cards)
            emitToast("Saved ${cards.size} CBSE 10th flashcards to Weak-Topic Deck")
        }
    }

    fun deleteSavedFlashcard(id: String) {
        viewModelScope.launch {
            devicePrefs.deleteFlashcard(id)
        }
    }

    fun setCircadianAutoThemeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            devicePrefs.setCircadianAutoThemeEnabled(enabled)
            emitToast(
                if (enabled) "Circadian Auto-Theme active — adapts across your daily rhythm"
                else "Circadian Auto-Theme paused",
                accentAmber = !enabled
            )
        }
    }

    fun saveStudyStamp(
        sourceUri: Uri,
        durationMinutes: Int,
        subject: String,
        chapterTag: String = "",
        note: String = "",
        photoFilterId: String = StampPhotoFilter.ORIGINAL.id,
        inkColorId: String = StampInkColor.CRIMSON.id,
        isGoldenSeal: Boolean = false
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val stampId = "st_${UUID.randomUUID().toString().replace("-", "").take(10)}"
                    val savedFileName = StudyStampPhotoStore.saveStampPhotoFromUri(appContext, sourceUri, stampId)
                        ?: return@runCatching null
                    val stamp = StudyStamp(
                        id = stampId,
                        dateIso = todayIsoDate(),
                        createdAtMs = System.currentTimeMillis(),
                        durationMinutes = durationMinutes.coerceIn(1, 600),
                        subject = subject.ifBlank { "Revision" },
                        chapterTag = chapterTag.trim().take(48),
                        note = note.take(80),
                        photoFileName = savedFileName,
                        photoFilterId = photoFilterId,
                        inkColorId = if (isGoldenSeal) StampInkColor.GOLD_FOIL.id else inkColorId
                    )
                    studyStampRepo.addStamp(stamp)
                    if (isGoldenSeal) {
                        uniqueUpgradesRepo.markGoldenStamp(stampId)
                    }
                    val syncedChapter = cbsePrepRepo.recordStampForChapter(stamp.subject, stamp.chapterTag)
                    AspectScheduleWidgetProvider.requestUpdateAll(appContext)
                    stamp to syncedChapter
                }.getOrNull()
            }
            if (result != null) {
                val (stamp, syncedChapter) = result
                val syncNote = if (syncedChapter != null) " \u2022 Syllabus synced: $syncedChapter!" else ""
                val goldPrefix = if (isGoldenSeal) "★ 2x Golden Seal Stamp pressed!" else "Study Stamp pressed!"
                emitToast("$goldPrefix ${stamp.durationMinutes}m ${stamp.subject} saved privately.$syncNote")
            } else {
                emitToast("Could not read that desk photo. Please try again.", accentAmber = true)
            }
        }
    }

    fun deleteStudyStamp(stampId: String) {
        viewModelScope.launch {
            studyStampRepo.deleteStamp(stampId)
            AspectScheduleWidgetProvider.requestUpdateAll(appContext)
            emitToast("Study Stamp removed from your Stamp Book", accentAmber = true)
        }
    }

    fun setChapterMastery(chapterId: String, mastery: ChapterMastery) {
        viewModelScope.launch {
            cbsePrepRepo.setChapterMastery(chapterId, mastery)
        }
    }

    fun saveMistakeCard(analysis: MistakeAnalysisResult) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val card = MistakeCard(
                subject = analysis.subject,
                topic = analysis.topic,
                questionSummary = analysis.questionSummary,
                mistakeMade = analysis.mistakeMade,
                conceptFix = analysis.conceptFix,
                recallQuestion = analysis.recallQuestion,
                recallAnswer = analysis.recallAnswer,
                createdAtMs = now,
                nextReviewAtMs = now + MistakeCard.THREE_DAYS_MS,
                reviewStage = 0
            )
            cbsePrepRepo.addMistakeCard(card)
            emitToast("Saved to AI Mistake Notebook! Scheduled for 3d & 7d Shield Quick Recall.")
        }
    }

    fun reviewMistakeCard(cardId: String, recalledCorrectly: Boolean) {
        viewModelScope.launch {
            cbsePrepRepo.advanceMistakeReview(cardId, recalledCorrectly)
            emitToast(
                if (recalledCorrectly) "Mistake recall passed! Next review updated."
                else "Marked for practice again tomorrow.",
                accentAmber = !recalledCorrectly
            )
        }
    }

    fun deleteMistakeCard(cardId: String) {
        viewModelScope.launch {
            cbsePrepRepo.deleteMistakeCard(cardId)
            emitToast("Mistake card removed", accentAmber = true)
        }
    }

    fun togglePinnedStampSticker(badgeId: String) {
        viewModelScope.launch {
            val nowPinned = studyStampRepo.togglePinnedSticker(badgeId)
            emitToast(
                if (nowPinned) "Sticker pinned onto your Stamp Book page!"
                else "Sticker unpinned from page",
                accentAmber = !nowPinned
            )
        }
    }

    fun saveDailyReflection(dateIso: String, moodId: String, winText: String) {
        viewModelScope.launch {
            studyStampRepo.saveReflection(
                DailyReflection(
                    dateIso = dateIso,
                    moodId = moodId,
                    winText = winText.trim().take(140),
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            emitToast("Evening reflection tucked into your Stamp Book!")
        }
    }

    fun deleteDailyReflection(dateIso: String) {
        viewModelScope.launch {
            studyStampRepo.deleteReflection(dateIso)
            emitToast("Reflection removed", accentAmber = true)
        }
    }

    fun setTodayEnergyLevel(level: MorningEnergyLevel) {
        viewModelScope.launch {
            uniqueUpgradesRepo.setTodayEnergyLevel(level)
            emitToast("${level.emoji} ${level.label} Energy matched — study picks updated!")
        }
    }

    fun setLowDopamineDimmerEnabled(enabled: Boolean) {
        viewModelScope.launch {
            uniqueUpgradesRepo.setLowDopamineDimmerEnabled(enabled)
            emitToast(
                if (enabled) "Low-Dopamine Amber Dimmer armed (6 PM & 10:30 PM+)"
                else "Low-Dopamine Bedtime Dimmer paused",
                accentAmber = !enabled
            )
        }
    }

    fun setPhoneDownDeskModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            uniqueUpgradesRepo.setPhoneDownDeskModeEnabled(enabled)
            emitToast(
                if (enabled) "Phone-Down Desk Mode ready — flip face-down for Golden 2x Stamps!"
                else "Phone-Down Desk Mode turned off",
                accentAmber = !enabled
            )
        }
    }

    fun claimPhoenixComeback() {
        val current = (cloudState.value as? CloudUiState.Success)?.data?.tracker ?: return
        val quest = uniqueUpgrades.value.phoenixQuest
        if (!quest.isAvailableToday()) return

        val todayIso = todayIsoDate()
        val prefsNow = preferences.value
        val totalHabits = prefsNow.totalHabitsCount()
        val neededHabits = requiredHabitsForStreak(totalHabits).coerceAtLeast(1)
        val habitsDone = prefsNow.completedHabitsCount(todayIso)
        val stampsToday = studyStamps.value.count { it.dateIso == todayIso }
        if (habitsDone < neededHabits || stampsToday < 2) {
            emitToast(
                "Complete $neededHabits/$totalHabits habits and 2 Study Stamps today to claim your Phoenix Comeback!",
                accentAmber = true
            )
            return
        }

        val restoredStreak = maxOf(current.streakCount, quest.targetRestoreValue)
        viewModelScope.launch {
            repository.updateHabitsState(
                currentUserId,
                mapOf("streakCount" to restoredStreak)
            ).onSuccess {
                uniqueUpgradesRepo.completePhoenixQuest()
                SoundAlertPlayer.playSound(appContext, preferences.value.activeSound())
                emitToast("Phoenix Comeback complete! Restored to a $restoredStreak-day streak!")
            }.onFailure {
                emitToast("Could not restore streak right now.", accentAmber = true)
            }
        }
    }

    fun dismissPhoenixComeback() {
        viewModelScope.launch {
            uniqueUpgradesRepo.dismissPhoenixQuest()
        }
    }

    fun saveUserProfile(displayName: String, bio: String, examTarget: String) {
        viewModelScope.launch {
            devicePrefs.saveUserProfile(
                displayName = displayName,
                bio = bio,
                examTarget = examTarget
            )
            emitToast("Profile saved locally!")
        }
    }

    fun saveProfileAvatar(sourceUri: Uri) {
        viewModelScope.launch {
            val version = withContext(Dispatchers.IO) {
                ProfileAvatarStore.saveAvatarFromUri(appContext, sourceUri)
            }
            if (version != null) {
                devicePrefs.setProfileAvatarUpdatedAtMs(version)
                emitToast("Profile photo updated!")
            } else {
                emitToast("Could not load that image. Please try another photo.", accentAmber = true)
            }
        }
    }

    fun removeProfileAvatar() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                ProfileAvatarStore.clearAvatar(appContext)
            }
            devicePrefs.setProfileAvatarUpdatedAtMs(0L)
            emitToast("Reset to default avatar", accentAmber = true)
        }
    }
}
