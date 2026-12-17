package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.ai.StudentLiveContext
import com.example.ai.StudyCoachViewModel
import com.example.alarm.AlarmViewModel
import com.example.alarm.RiseAlarm
import com.example.data.AppTab
import com.example.data.AspectTrackerRepository
import com.example.data.DevicePreferencesRepository
import com.example.data.SavedFlashcard
import com.example.data.TimerPreset
import com.example.data.isLowDopamineWindowNow
import com.example.data.isPreSleepMemoryLockWindow
import com.example.data.parseMinutes
import com.example.firebase.authStateFlow
import com.example.firebase.signOutUser
import com.example.reminders.DailyReminderScheduler
import com.example.shield.CustomBlockingSchedule
import com.example.shield.PauseOverlayController
import com.example.shield.ShieldRuntimeBridge
import com.example.shield.ShieldSubTab
import com.example.timer.FocusTimerController
import com.example.timer.FocusTimerService
import com.example.timer.PhoneDownSensorMonitor
import com.example.timer.SoundAlertPlayer
import com.example.timer.TimerPhase
import java.util.UUID
import com.example.ui.theme.AspectTrackerTheme
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.PureBlack
import com.example.viewmodel.AspectTrackerViewModel
import com.example.viewmodel.CloudTrackerBundle
import com.example.viewmodel.CloudUiState
import com.example.viewmodel.NowBannerSnapshot
import com.example.viewmodel.ShieldViewModel
import com.example.viewmodel.UiToast
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay

@Composable
fun AspectTrackerRoot(
    auth: FirebaseAuth = Firebase.auth,
    pendingNavTarget: String? = null,
    onNavTargetConsumed: () -> Unit = {}
) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AspectTrackerTheme(darkTheme = true) {
            AuthScreen(onAuthSuccess = {})
        }
    } else {
        key(user.uid) {
            AuthenticatedAspectTracker(
                currentUserId = user.uid,
                userDisplayName = user.displayName ?: user.email ?: "Account",
                userEmail = user.email ?: "",
                pendingNavTarget = pendingNavTarget,
                onNavTargetConsumed = onNavTargetConsumed
            )
        }
    }
}

@Composable
private fun AuthenticatedAspectTracker(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String = "",
    pendingNavTarget: String? = null,
    onNavTargetConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: AspectTrackerViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                AspectTrackerViewModel(
                    repository = AspectTrackerRepository(db),
                    devicePrefs = DevicePreferencesRepository(app),
                    currentUserId = currentUserId,
                    appContext = app
                )
            }
        }
    )

    val coachViewModel: StudyCoachViewModel = viewModel(key = "coach_$currentUserId")
    val coachChatMessages by coachViewModel.chatMessages.collectAsStateWithLifecycle()
    val coachChatSending by coachViewModel.chatSending.collectAsStateWithLifecycle()
    val coachChatError by coachViewModel.chatError.collectAsStateWithLifecycle()
    val coachDeepReasoning by coachViewModel.deepReasoningEnabled.collectAsStateWithLifecycle()
    val flashcardState by coachViewModel.flashcardState.collectAsStateWithLifecycle()
    val rescheduleState by coachViewModel.rescheduleState.collectAsStateWithLifecycle()
    val habitRebalanceState by coachViewModel.habitRebalanceState.collectAsStateWithLifecycle()
    val mistakeScanState by coachViewModel.mistakeScanState.collectAsStateWithLifecycle()
    val vivaState by coachViewModel.vivaState.collectAsStateWithLifecycle()
    val topperAuditState by coachViewModel.topperAuditState.collectAsStateWithLifecycle()
    val feynmanState by coachViewModel.feynmanState.collectAsStateWithLifecycle()
    val feynmanTurns by coachViewModel.feynmanTurns.collectAsStateWithLifecycle()
    val feynmanClarityScore by coachViewModel.feynmanClarityScore.collectAsStateWithLifecycle()
    val feynmanMastered by coachViewModel.feynmanMastered.collectAsStateWithLifecycle()
    val handwritingState by coachViewModel.handwritingState.collectAsStateWithLifecycle()
    val guardianAuditState by coachViewModel.guardianAuditState.collectAsStateWithLifecycle()
    val morningBriefingState by coachViewModel.morningBriefingState.collectAsStateWithLifecycle()

    val alarmViewModel: AlarmViewModel = viewModel(
        key = "alarm_local",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                AlarmViewModel(appContext = app)
            }
        }
    )
    val alarms by alarmViewModel.alarms.collectAsStateWithLifecycle()
    val sleepGoal by alarmViewModel.sleepGoal.collectAsStateWithLifecycle()
    val wakeStats by alarmViewModel.wakeStats.collectAsStateWithLifecycle()
    val sleepAudioState by alarmViewModel.sleepAudioState.collectAsStateWithLifecycle()
    val exactAlarmAllowed by alarmViewModel.exactAlarmAllowed.collectAsStateWithLifecycle()

    val shieldViewModel: ShieldViewModel = viewModel(
        key = "shield_local",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                ShieldViewModel(appContext = app)
            }
        }
    )
    val shieldConfig by shieldViewModel.config.collectAsStateWithLifecycle()
    val shieldPermissions by shieldViewModel.permissions.collectAsStateWithLifecycle()
    val shieldSyncState by shieldViewModel.syncState.collectAsStateWithLifecycle()
    val lectureGuardState by shieldViewModel.lectureGuardState.collectAsStateWithLifecycle()
    val installedApps by shieldViewModel.installedApps.collectAsStateWithLifecycle()
    val usageSummaries by shieldViewModel.usageSummaries.collectAsStateWithLifecycle()
    val disciplineConfig by shieldViewModel.disciplineConfig.collectAsStateWithLifecycle()
    val disciplineProgress by shieldViewModel.disciplineProgress.collectAsStateWithLifecycle()
    val timeWasteState by shieldViewModel.timeWasteState.collectAsStateWithLifecycle()
    val dnsVpnRunning by shieldViewModel.dnsVpnRunning.collectAsStateWithLifecycle()
    val screenTimeBreakdown by shieldViewModel.screenTimeBreakdown.collectAsStateWithLifecycle()
    val recentBehaviorInsight by shieldViewModel.recentBehaviorInsight.collectAsStateWithLifecycle()
    val pendingDisciplinePrompt by com.example.discipline.DisciplineRuntimeBus.pendingPrompt.collectAsStateWithLifecycle()

    val cloudState by viewModel.cloudState.collectAsStateWithLifecycle()
    val devicePrefs by viewModel.preferences.collectAsStateWithLifecycle()
    val studyStamps by viewModel.studyStamps.collectAsStateWithLifecycle()
    val pinnedStampStickerIds by viewModel.pinnedStampStickerIds.collectAsStateWithLifecycle()
    val dailyReflections by viewModel.dailyReflections.collectAsStateWithLifecycle()
    val syllabusChapters by viewModel.syllabusChapters.collectAsStateWithLifecycle()
    val mistakeCards by viewModel.mistakeCards.collectAsStateWithLifecycle()
    val uniqueUpgrades by viewModel.uniqueUpgrades.collectAsStateWithLifecycle()
    val phoneDownState by PhoneDownSensorMonitor.state.collectAsStateWithLifecycle()
    val clockTick by viewModel.clockTick.collectAsStateWithLifecycle()
    val timerState by FocusTimerController.state.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableStateOf(AppTab.SCHEDULE) }
    var requestedShieldSubTab by remember { mutableStateOf<ShieldSubTab?>(null) }
    var showAppearanceSheet by remember { mutableStateOf(false) }
    var showCountdownDialog by remember { mutableStateOf(false) }
    var showCoachSheet by remember { mutableStateOf(false) }
    var showAiRescheduler by remember { mutableStateOf(false) }
    var showHabitRebalancer by remember { mutableStateOf(false) }
    var showMasterOffDialog by remember { mutableStateOf(false) }
    var showStampBook by remember { mutableStateOf(false) }
    var showSnapStampDialog by remember { mutableStateOf(false) }
    var showEveningReflectionDialog by remember { mutableStateOf(false) }
    var showSyllabusSheet by remember { mutableStateOf(false) }
    var showMistakeNotebookSheet by remember { mutableStateOf(false) }
    var showVoiceVivaSheet by remember { mutableStateOf(false) }
    var showBoardExamSimulator by remember { mutableStateOf(false) }
    var showWeeklyWrapStory by remember { mutableStateOf(false) }
    var showTopperGrader by remember { mutableStateOf(false) }
    var showFeynmanSheet by remember { mutableStateOf(false) }
    var showDiagramLabeller by remember { mutableStateOf(false) }
    var showMemoryLockDialog by remember { mutableStateOf(false) }
    var showSubjectPassports by remember { mutableStateOf(false) }
    var showDisciplineDashboard by remember { mutableStateOf(false) }
    var disciplineDashboardInitialTab by remember { mutableStateOf(DisciplineHubSubTab.OVERVIEW) }
    var showCheckInDialog by remember { mutableStateOf(false) }
    var showUrgeResetSheet by remember { mutableStateOf(false) }
    var showAlarmEditor by remember { mutableStateOf(false) }
    var editingAlarm by remember { mutableStateOf<RiseAlarm?>(null) }
    var pendingStampMinutes by remember { mutableStateOf<Int?>(null) }
    var pendingStampSessionLabel by remember { mutableStateOf<String?>(null) }
    var pendingStampSubject by remember { mutableStateOf<String?>(null) }
    var pendingStampChapter by remember { mutableStateOf<String?>(null) }
    var pendingStampGoldenSeal by remember { mutableStateOf(false) }
    var showSettingsScreen by remember { mutableStateOf(false) }
    var settingsScrollToPermissions by remember { mutableStateOf(false) }
    var activeToast by remember { mutableStateOf<UiToast?>(null) }
    var focusCompletionBurstCount by remember { mutableIntStateOf(0) }
    var liveTimerPillCollapsed by remember { mutableStateOf(false) }
    val deskTiltProvider = rememberLifecycleDeskTiltProvider()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                alarmViewModel.refreshExactAlarmPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    fun openSettings(scrollToPermissions: Boolean = false) {
        shieldViewModel.refreshSystemState()
        settingsScrollToPermissions = scrollToPermissions
        showSettingsScreen = true
    }

    fun handleDetourTarget(target: String) {
        when (target) {
            "SCHEDULE" -> selectedTab = AppTab.SCHEDULE
            "ALARM" -> selectedTab = AppTab.ALARM
            "STREAK" -> selectedTab = AppTab.STREAK
            "DASHBOARD", com.example.discipline.DisciplineRuntimeBus.PROMPT_DASHBOARD -> {
                disciplineDashboardInitialTab = DisciplineHubSubTab.OVERVIEW
                showDisciplineDashboard = true
            }
            com.example.discipline.DisciplineRuntimeBus.PROMPT_CHECK_IN -> {
                showCheckInDialog = true
            }
            com.example.discipline.DisciplineRuntimeBus.PROMPT_URGE_RESET -> {
                showUrgeResetSheet = true
            }
            com.example.widget.AspectScheduleWidgetProvider.NAV_START_FOCUS_NOW -> {
                selectedTab = AppTab.TIMER
                if (!FocusTimerController.state.value.running) {
                    FocusTimerService.startOrResume(context, eyeRestEnabled = true)
                }
            }
            com.example.widget.AspectScheduleWidgetProvider.NAV_OPEN_STAMP_BOOK -> {
                showStampBook = true
            }
            PauseOverlayController.DETOUR_TIMER -> selectedTab = AppTab.TIMER
            PauseOverlayController.DETOUR_SCRATCH -> selectedTab = AppTab.SCRATCH
            PauseOverlayController.DETOUR_BOOKMARKS -> {
                selectedTab = AppTab.SHIELD
                requestedShieldSubTab = ShieldSubTab.SHORTCUTS
            }
        }
    }

    LaunchedEffect(pendingNavTarget) {
        val target = pendingNavTarget
        if (!target.isNullOrBlank()) {
            handleDetourTarget(target)
            onNavTargetConsumed()
        }
    }

    LaunchedEffect(pendingDisciplinePrompt) {
        val prompt = pendingDisciplinePrompt
        if (!prompt.isNullOrBlank()) {
            handleDetourTarget(prompt)
            com.example.discipline.DisciplineRuntimeBus.consumePrompt()
        }
    }

    val vpnConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        if (VpnService.prepare(context) == null) {
            shieldViewModel.startDnsSafeSearchVpn()
        } else {
            viewModel.emitToast("VPN permission cancelled — SafeSearch DNS not started.", accentAmber = true)
        }
    }

    fun requestAndStartDnsVpn() {
        val prepareIntent = VpnService.prepare(context)
        if (prepareIntent != null) {
            vpnConsentLauncher.launch(prepareIntent)
        } else {
            shieldViewModel.startDnsSafeSearchVpn()
        }
    }

    // Request POST_NOTIFICATIONS runtime permission gracefully on Android 13+
    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            viewModel.emitToast(
                "Enable Notifications in system settings for lock-screen timer & 6 PM/8 PM alerts.",
                accentAmber = true
            )
        }
    }

    fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val status = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            if (status != PackageManager.PERMISSION_GRANTED) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Back gesture returns to Schedule tab from secondary tabs
    BackHandler(enabled = selectedTab != AppTab.SCHEDULE) {
        selectedTab = AppTab.SCHEDULE
    }

    // Collect toasts from both ViewModel and FocusTimerService
    LaunchedEffect(Unit) {
        viewModel.toasts.collect { toast ->
            activeToast = toast
            delay(3800L)
            if (activeToast == toast) activeToast = null
        }
    }

    LaunchedEffect(Unit) {
        FocusTimerController.events.collect { event ->
            val toast = UiToast(event.message, event.accentAmber)
            activeToast = toast
            delay(4200L)
            if (activeToast == toast) activeToast = null
        }
    }

    LaunchedEffect(Unit) {
        shieldViewModel.toasts.collect { toast ->
            activeToast = toast
            delay(3600L)
            if (activeToast == toast) activeToast = null
        }
    }

    LaunchedEffect(Unit) {
        alarmViewModel.toasts.collect { toast ->
            activeToast = toast
            delay(3600L)
            if (activeToast == toast) activeToast = null
        }
    }

    LaunchedEffect(Unit) {
        FocusTimerController.completedWorkSessions.collect { session ->
            focusCompletionBurstCount++
            pendingStampMinutes = session.durationMinutes
            pendingStampSessionLabel = session.presetLabel
            pendingStampGoldenSeal = PhoneDownSensorMonitor.consumeGoldenSealEarned()
            showSnapStampDialog = true
        }
    }

    DisposableEffect(timerState.running, timerState.phase, uniqueUpgrades.phoneDownDeskModeEnabled) {
        if (timerState.running && timerState.phase == TimerPhase.WORK && uniqueUpgrades.phoneDownDeskModeEnabled) {
            PhoneDownSensorMonitor.startMonitoring(context) {
                SoundAlertPlayer.playSound(context, devicePrefs.activeSound(), vibrate = true)
                viewModel.emitToast(
                    "Phone lifted! Golden 2x Seal paused — flip face-down to resume.",
                    accentAmber = true
                )
            }
        } else {
            PhoneDownSensorMonitor.stopMonitoring()
        }
        onDispose {
            PhoneDownSensorMonitor.stopMonitoring()
        }
    }

    LaunchedEffect(timerState.running) {
        if (timerState.running) {
            liveTimerPillCollapsed = false
        }
    }

    LaunchedEffect(timerState.running, timerState.phase, timerState.preset, timerState.customSessionLabel) {
        ShieldRuntimeBridge.updateFocusTimerStatus(
            isWorkRunning = timerState.running && timerState.phase == TimerPhase.WORK,
            label = timerState.activeTitle
        )
    }

    val isDarkTheme = when (val state = cloudState) {
        is CloudUiState.Success -> state.data.tracker.themeMode != "light"
        else -> true
    }

    val isBedtimeDimmerNow = uniqueUpgrades.lowDopamineDimmerEnabled && isLowDopamineWindowNow(clockTick)
    val backdropMode = when {
        isBedtimeDimmerNow -> DeskBackdropMode.BEDTIME_DIMMER
        timerState.running && timerState.phase == TimerPhase.WORK &&
            (timerState.totalPhaseSeconds >= 45 * 60 || timerState.preset == TimerPreset.DEEP_FOCUS) ->
            DeskBackdropMode.DEEP_STUDY
        timerState.running -> DeskBackdropMode.FOCUS
        else -> DeskBackdropMode.IDLE
    }

    CompositionLocalProvider(LocalDeskTiltProvider provides deskTiltProvider) {
    AspectTrackerTheme(
        darkTheme = isDarkTheme,
        themePreset = devicePrefs.activeTheme(),
        circadianAutoTheme = devicePrefs.circadianAutoThemeEnabled,
        clockMillis = clockTick
    ) {
        val extras = LocalAspectColors.current

        Box(modifier = Modifier.fillMaxSize()) {
            AspectWallpaperBackdrop(
                wallpaperId = devicePrefs.selectedWallpaperId,
                customWallpaper = devicePrefs.activeCustomWallpaper(),
                scrimAlpha = devicePrefs.wallpaperScrimAlpha,
                isDark = isDarkTheme
            )

            LivingDeskBackdrop(
                mode = backdropMode,
                isDarkTheme = isDarkTheme,
                enabled = devicePrefs.livingBackdropEnabled && !shieldConfig.masterAppDisabled,
                primaryAccent = extras.cyanAccent,
                amberAccent = extras.amberAccent
            )

            when (val state = cloudState) {
                is CloudUiState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        GlassCard(contentPadding = PaddingValues(24.dp)) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = extras.cyanAccent)
                                Text(
                                    text = "Syncing Aspect Tracker...",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }
                    }
                }

                is CloudUiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        GlassCard(contentPadding = PaddingValues(24.dp)) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Cloud Sync Issue",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = extras.roseAccent
                                )
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = extras.mutedText
                                )
                                Button(
                                    onClick = {
                                        signOutUser(credentialManager, scope)
                                    }
                                ) {
                                    Text("Sign Out & Retry")
                                }
                            }
                        }
                    }
                }

                is CloudUiState.Success -> {
                    val bundle: CloudTrackerBundle = state.data
                    val tracker = bundle.tracker
                    val nowBanner = remember(bundle, clockTick) {
                        viewModel.computeNowBanner(bundle, clockTick)
                    }

                    // Keep Focus Shield synced with active Study or No-Screen schedule blocks
                    LaunchedEffect(nowBanner.activeBlockId, bundle.activeBlocks) {
                        val activeBlock = bundle.activeBlocks.firstOrNull { it.id == nowBanner.activeBlockId }
                        val shouldAutoBlock = activeBlock != null &&
                            (activeBlock.blockType == "study" || activeBlock.blockType == "noscreen")
                        ShieldRuntimeBridge.updateActiveScheduleBlock(
                            isStudyOrNoScreen = shouldAutoBlock,
                            blockTitle = activeBlock?.title ?: ""
                        )
                    }

                    val effectiveDisplayName = devicePrefs.profileDisplayName.ifBlank { userDisplayName }
                    val todayIsoKey = remember(clockTick) { com.example.data.todayIsoDate() }
                    val habitsDoneToday = devicePrefs.completedHabitsCount(todayIsoKey)
                    val habitsTotalToday = devicePrefs.totalHabitsCount()
                    val activeCustomPreset = devicePrefs.activeCustomDayPreset()
                    val dueMistakesCount = remember(mistakeCards, clockTick) {
                        mistakeCards.count { it.isDueForReview() }
                    }
                    val liveContext = remember(
                        effectiveDisplayName,
                        devicePrefs.profileExamTarget,
                        devicePrefs.customHabits,
                        activeCustomPreset,
                        tracker,
                        bundle.daysToTarget,
                        bundle.activeBlocks,
                        nowBanner,
                        syllabusChapters,
                        dueMistakesCount,
                        todayIsoKey
                    ) {
                        StudentLiveContext(
                            studentName = effectiveDisplayName,
                            examTarget = devicePrefs.profileExamTarget.ifBlank { tracker.countdownTitle },
                            daysToTarget = bundle.daysToTarget,
                            dayMode = tracker.dayMode,
                            customPresetLabel = if (tracker.dayMode == "custom") activeCustomPreset.label else "",
                            activeBlockSummary = "${nowBanner.activeTitle} (${nowBanner.timeRangeText}, ${nowBanner.remainingLabel} left)",
                            todayScheduleSummary = bundle.activeBlocks.take(10).joinToString(" | ") {
                                "${it.startTime}-${it.endTime} ${it.title}"
                            },
                            streakCount = tracker.streakCount,
                            habitsDone = habitsDoneToday,
                            habitsTotal = habitsTotalToday,
                            habitLabels = devicePrefs.customHabits.map { h ->
                                "${if (h.isDoneToday(todayIsoKey)) "[x]" else "[ ]"} ${h.label}"
                            },
                            topTargets = listOf(tracker.top1, tracker.top2, tracker.top3).filter { it.isNotBlank() },
                            weakChapters = syllabusChapters
                                .filter { it.mastery.level == 0 }
                                .take(5)
                                .map { "${it.subject}: ${it.title}" },
                            dueMistakesCount = dueMistakesCount
                        )
                    }

                    if (showSettingsScreen) {
                        SettingsScreen(
                            devicePrefs = devicePrefs,
                            shieldConfig = shieldConfig,
                            lowDopamineDimmerEnabled = uniqueUpgrades.lowDopamineDimmerEnabled,
                            permissions = shieldPermissions,
                            accountDisplayName = userDisplayName,
                            accountEmail = userEmail,
                            scrollToPermissions = settingsScrollToPermissions,
                            onScrollToPermissionsConsumed = { settingsScrollToPermissions = false },
                            onBack = { showSettingsScreen = false },
                            onRefreshPermissions = { shieldViewModel.refreshSystemState() },
                            onSaveProfile = { name, bio, target ->
                                viewModel.saveUserProfile(name, bio, target)
                            },
                            onPickProfileAvatar = { uri -> viewModel.saveProfileAvatar(uri) },
                            onRemoveProfileAvatar = { viewModel.removeProfileAvatar() },
                            onOpenAppearanceStudio = { showAppearanceSheet = true },
                            onToggleLivingBackdrop = { enabled ->
                                viewModel.toggleLivingBackdrop(enabled)
                            },
                            onToggleKeepAlive = { enabled ->
                                if (enabled) requestNotificationPermissionIfNeeded()
                                viewModel.toggleKeepAlive(enabled)
                            },
                            onToggleAutoStartOnBoot = { enabled ->
                                viewModel.toggleAutoStartOnBoot(enabled)
                            },
                            onToggleScheduleTransitionAlerts = { enabled ->
                                if (enabled) requestNotificationPermissionIfNeeded()
                                viewModel.toggleScheduleTransitionAlerts(enabled)
                            },
                            onTestScheduleTransitionAlert = {
                                requestNotificationPermissionIfNeeded()
                                viewModel.testScheduleTransitionAlert()
                            },
                            onSetAutoBlockWithStudyAndTimer = { shieldViewModel.setAutoBlockWithStudyAndTimer(it) },
                            onSetStrictStudyLock = { shieldViewModel.setStrictStudyLockEnabled(it) },
                            onSetShortsAllBlocked = { enabled ->
                                shieldViewModel.setShortsBlocking(enabled, enabled, enabled, enabled)
                            },
                            onSetBedtimeLock = { shieldViewModel.setBedtimeLockEnabled(it) },
                            onToggleLowDopamineDimmer = { viewModel.setLowDopamineDimmerEnabled(it) },
                            onSetSettingsTamperGuard = { shieldViewModel.setSettingsTamperGuardEnabled(it) },
                            onSetSplitScreenGuard = { shieldViewModel.setSplitScreenGuardEnabled(it) },
                            onSetSilenceNotifications = { shieldViewModel.setSilenceNotificationsDuringFocus(it) },
                            onEnablePermanentAdultBlock = { shieldViewModel.enablePermanentAdultBlock() },
                            onRequestTurnOffAll = { showMasterOffDialog = true },
                            onTurnBackOnAll = { shieldViewModel.enableAllFeatures() },
                            onOpenKhuseeHub = {
                                showSettingsScreen = false
                                selectedTab = AppTab.SHIELD
                            },
                            onSignOut = {
                                showSettingsScreen = false
                                FocusTimerService.pause(context)
                                SoundAlertPlayer.stop()
                                signOutUser(credentialManager, scope)
                            }
                        )
                    } else {
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        topBar = {
                            AspectTopHeader(
                                clockText = nowBanner.clockText,
                                daysToTarget = bundle.daysToTarget,
                                countdownTitle = tracker.countdownTitle,
                                dayMode = tracker.dayMode,
                                profileDisplayName = effectiveDisplayName,
                                avatarVersionMs = devicePrefs.profileAvatarUpdatedAtMs,
                                streakCount = tracker.streakCount,
                                completedHabitsToday = habitsDoneToday,
                                totalHabitsToday = habitsTotalToday,
                                clockTickMs = clockTick,
                                focusBurstTrigger = focusCompletionBurstCount,
                                onOpenStreakTab = { selectedTab = AppTab.STREAK },
                                onCountdownClick = { showCountdownDialog = true },
                                onToggleDayMode = { viewModel.toggleDayMode() },
                                onOpenCoach = { showCoachSheet = true },
                                onOpenSettings = { openSettings(scrollToPermissions = false) }
                            )
                        }
                    ) { innerPadding ->
                        val scrollState = rememberScrollState()
                        val bottomDockClearanceDp = if (timerState.running && !liveTimerPillCollapsed) 168.dp else 108.dp
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 680.dp)
                                    .verticalScroll(scrollState)
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                if (shieldConfig.masterAppDisabled) {
                                    MasterAppPausedBanner(
                                        reason = shieldConfig.masterOffReason,
                                        onTurnBackOn = { shieldViewModel.enableAllFeatures() }
                                    )
                                }

                                LiveNowBanner(
                                    banner = nowBanner,
                                    onPanicLock = {
                                        requestNotificationPermissionIfNeeded()
                                        shieldViewModel.triggerPanicLock30m()
                                        selectedTab = AppTab.TIMER
                                    }
                                )

                                DisciplinePulseStripCard(
                                    progress = disciplineProgress,
                                    timeWasteState = timeWasteState,
                                    dnsVpnRunning = dnsVpnRunning || shieldPermissions.dnsSafeSearchVpnRunning,
                                    protectionAlert = disciplineProgress.protectionServiceStoppedAlert || !shieldPermissions.accessibilityEnabled,
                                    onOpenDashboard = { subTab ->
                                        disciplineDashboardInitialTab = subTab
                                        showDisciplineDashboard = true
                                    },
                                    onOpenCheckIn = {
                                        requestNotificationPermissionIfNeeded()
                                        shieldViewModel.triggerSampleCheckInNotification()
                                    },
                                    onOpenUrgeReset = { showUrgeResetSheet = true }
                                )

                                val hasTodayReflection = dailyReflections.containsKey(todayIsoKey)
                                val showPreBedtimePrompt = remember(clockTick, hasTodayReflection) {
                                    if (hasTodayReflection) {
                                        false
                                    } else {
                                        val cal = java.util.Calendar.getInstance().apply { timeInMillis = clockTick }
                                        val h = cal.get(java.util.Calendar.HOUR_OF_DAY)
                                        val m = cal.get(java.util.Calendar.MINUTE)
                                        h == 21 || h == 22 || (h == 23 && m <= 30)
                                    }
                                }
                                if (showPreBedtimePrompt) {
                                    EveningReflectionBannerCard(
                                        onOpenReflection = { showEveningReflectionDialog = true }
                                    )
                                }

                                val showPreSleepMemoryBanner = remember(clockTick) {
                                    isPreSleepMemoryLockWindow(clockTick)
                                }
                                if (showPreSleepMemoryBanner) {
                                    Surface(
                                        onClick = { showMemoryLockDialog = true },
                                        shape = RoundedCornerShape(16.dp),
                                        color = extras.amberAccent.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.55f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("pre_sleep_memory_lock_banner")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.NightsStay,
                                                contentDescription = null,
                                                tint = extras.amberAccent,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "10:45 PM • 2-Min Memory Lock Ready",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = extras.amberAccent,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "Ultra-dim 5-card review of today's formulas & mistakes before sleep",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = extras.mutedText
                                                )
                                            }
                                        }
                                    }
                                }

                                when (selectedTab) {
                                    AppTab.SCHEDULE -> {
                                        MorningEnergyMatcherCard(
                                            selectedEnergy = uniqueUpgrades.todayEnergyLevel(todayIsoKey),
                                            onSelectEnergy = { viewModel.setTodayEnergyLevel(it) }
                                        )
                                        ScheduleTab(
                                            blocks = bundle.activeBlocks,
                                            activeBlockId = nowBanner.activeBlockId,
                                            activeBlockProgress = nowBanner.activeBlockProgress,
                                            activeBlockRemainingMinutes = nowBanner.activeBlockRemainingMinutes,
                                            dayMode = tracker.dayMode,
                                            activeCustomPreset = activeCustomPreset,
                                            isTimerRunning = timerState.running,
                                            onSelectDayMode = { viewModel.selectDayMode(it) },
                                            onSelectCustomDayPreset = { viewModel.applyCustomDayPreset(it) },
                                            onLaunchTimer = { preset ->
                                                FocusTimerService.reset(context, preset)
                                                selectedTab = AppTab.TIMER
                                            },
                                            onSwipeStartFocus = { block ->
                                                requestNotificationPermissionIfNeeded()
                                                val diffMin = parseMinutes(block.endTime) - parseMinutes(block.startTime)
                                                val mins = if (diffMin <= 0) 50 else diffMin.coerceIn(5, 180)
                                                FocusTimerService.startScheduleFocusSession(
                                                    context = context,
                                                    durationMinutes = mins,
                                                    sessionTitle = block.title,
                                                    eyeRestEnabled = tracker.eyeRestEnabled
                                                )
                                                liveTimerPillCollapsed = false
                                                selectedTab = AppTab.TIMER
                                            },
                                            onSaveBlock = { id, start, end, title, type ->
                                                viewModel.saveBlock(id, start, end, title, type)
                                            },
                                            onDeleteBlock = { viewModel.deleteBlock(it) },
                                            onResetDefault = { viewModel.resetCurrentSchedule() },
                                            onOpenAiRescheduler = {
                                                coachViewModel.clearReschedule()
                                                showAiRescheduler = true
                                            }
                                        )
                                    }

                                    AppTab.TIMER -> {
                                        TimerTab(
                                            timerState = timerState,
                                            eyeRestEnabled = tracker.eyeRestEnabled,
                                            devicePrefs = devicePrefs,
                                            onSelectPreset = { preset ->
                                                FocusTimerService.reset(context, preset)
                                            },
                                            onSetCustomDurationMinutes = { mins ->
                                                FocusTimerService.setCustomDurationMinutes(mins)
                                            },
                                            onStartOrPause = {
                                                requestNotificationPermissionIfNeeded()
                                                if (timerState.running) {
                                                    FocusTimerService.pause(context)
                                                } else {
                                                    FocusTimerService.startOrResume(
                                                        context,
                                                        eyeRestEnabled = tracker.eyeRestEnabled
                                                    )
                                                }
                                            },
                                            onReset = {
                                                PhoneDownSensorMonitor.resetSessionBonus()
                                                FocusTimerService.reset(context, timerState.preset)
                                            },
                                            onToggleEyeRest = {
                                                viewModel.toggleEyeRest()
                                            },
                                            onSelectSound = { viewModel.selectSound(it) },
                                            onAddCustomSound = { id, title, uri ->
                                                viewModel.addCustomSound(id, title, uri)
                                            },
                                            onRemoveCustomSound = { viewModel.removeCustomSound(it) },
                                            onToggle6PmReminder = { enabled ->
                                                if (enabled) requestNotificationPermissionIfNeeded()
                                                viewModel.toggleReminder6Pm(enabled)
                                            },
                                            onToggle8PmReminder = { enabled ->
                                                if (enabled) requestNotificationPermissionIfNeeded()
                                                viewModel.toggleReminder8Pm(enabled)
                                            },
                                            onAddCustomDailyReminder = { title, message, h, m ->
                                                requestNotificationPermissionIfNeeded()
                                                viewModel.addCustomDailyReminder(title, message, h, m)
                                            },
                                            onToggleCustomDailyReminder = { id, enabled ->
                                                if (enabled) requestNotificationPermissionIfNeeded()
                                                viewModel.toggleCustomDailyReminder(id, enabled)
                                            },
                                            onDeleteCustomDailyReminder = { id ->
                                                viewModel.deleteCustomDailyReminder(id)
                                            },
                                            onTestCustomDailyReminder = { reminder ->
                                                requestNotificationPermissionIfNeeded()
                                                viewModel.testCustomDailyReminder(reminder)
                                            },
                                            onToggleKeepAlive = { enabled ->
                                                if (enabled) requestNotificationPermissionIfNeeded()
                                                viewModel.toggleKeepAlive(enabled)
                                            },
                                            onToggleAutoStartOnBoot = { enabled ->
                                                viewModel.toggleAutoStartOnBoot(enabled)
                                            },
                                            onToggleScheduleTransitionAlerts = { enabled ->
                                                if (enabled) requestNotificationPermissionIfNeeded()
                                                viewModel.toggleScheduleTransitionAlerts(enabled)
                                            },
                                            onTestScheduleTransitionAlert = {
                                                requestNotificationPermissionIfNeeded()
                                                viewModel.testScheduleTransitionAlert()
                                            },
                                            onSelectAmbientSoundscape = { scapeId ->
                                                viewModel.selectAmbientSoundscape(scapeId)
                                            },
                                            onChangeAmbientVolume = { vol ->
                                                viewModel.setAmbientVolume(vol)
                                            },
                                            onTestSoundAlert = {
                                                requestNotificationPermissionIfNeeded()
                                                SoundAlertPlayer.playSound(context, devicePrefs.activeSound())
                                                DailyReminderScheduler.postReminderNotification(
                                                    context,
                                                    DailyReminderScheduler.TYPE_WORKOUT_8PM
                                                )
                                                viewModel.emitToast("Playing \"${devicePrefs.activeSound().title}\" + vibration!")
                                            },
                                            studyStamps = studyStamps,
                                            habitStreakDays = tracker.streakCount,
                                            hasTodayReflection = hasTodayReflection,
                                            onSnapStudyStamp = {
                                                pendingStampMinutes = null
                                                pendingStampSessionLabel = null
                                                pendingStampSubject = null
                                                pendingStampChapter = null
                                                pendingStampGoldenSeal = false
                                                showSnapStampDialog = true
                                            },
                                            onOpenStampBook = { showStampBook = true },
                                            onOpenReflection = { showEveningReflectionDialog = true },
                                            onTriggerPanicLock = {
                                                requestNotificationPermissionIfNeeded()
                                                shieldViewModel.triggerPanicLock30m()
                                            },
                                            onOpenBoardSimulator = { showBoardExamSimulator = true },
                                            phoneDownDeskModeEnabled = uniqueUpgrades.phoneDownDeskModeEnabled,
                                            phoneDownState = phoneDownState,
                                            onTogglePhoneDownDeskMode = { enabled ->
                                                viewModel.setPhoneDownDeskModeEnabled(enabled)
                                            }
                                        )
                                    }

                                    AppTab.ALARM -> {
                                        AlarmTab(
                                            alarms = alarms,
                                            sleepGoal = sleepGoal,
                                            wakeStats = wakeStats,
                                            sleepAudioState = sleepAudioState,
                                            exactAlarmAllowed = exactAlarmAllowed,
                                            clockTickMs = clockTick,
                                            morningBriefingState = morningBriefingState,
                                            onCreateAlarm = {
                                                requestNotificationPermissionIfNeeded()
                                                editingAlarm = null
                                                showAlarmEditor = true
                                            },
                                            onEditAlarm = { alarm ->
                                                editingAlarm = alarm
                                                showAlarmEditor = true
                                            },
                                            onToggleAlarm = { id, enabled ->
                                                if (enabled) requestNotificationPermissionIfNeeded()
                                                alarmViewModel.toggleAlarm(id, enabled)
                                            },
                                            onDeleteAlarm = { id ->
                                                alarmViewModel.deleteAlarm(id)
                                            },
                                            onTestMission = { alarm ->
                                                requestNotificationPermissionIfNeeded()
                                                alarmViewModel.testAlarmMission(alarm)
                                            },
                                            onQuickPowerNap = {
                                                requestNotificationPermissionIfNeeded()
                                                alarmViewModel.scheduleQuickPowerNap(20)
                                            },
                                            onUpdateSleepGoal = { goal, showToast, msg ->
                                                if (goal.bedtimeReminderEnabled) requestNotificationPermissionIfNeeded()
                                                alarmViewModel.updateSleepGoal(goal, showToast, msg)
                                            },
                                            onStartSleepSound = { trackId, mins ->
                                                alarmViewModel.startSleepSound(trackId, mins)
                                            },
                                            onStopSleepSound = {
                                                alarmViewModel.stopSleepSound()
                                            },
                                            onGenerateMorningBriefing = {
                                                coachViewModel.generateMorningBriefing(liveContext, wakeStats)
                                            }
                                        )
                                    }

                                    AppTab.SHIELD -> {
                                        ShieldTab(
                                            config = shieldConfig,
                                            permissions = shieldPermissions,
                                            syncState = shieldSyncState,
                                            installedApps = installedApps,
                                            usageSummaries = usageSummaries,
                                            onRefreshSystemState = { shieldViewModel.refreshSystemState() },
                                            onOpenSettingsPermissions = { openSettings(scrollToPermissions = true) },
                                            goalBadgeText = "${tracker.countdownTitle} in ${bundle.daysToTarget}d • Streak ${tracker.streakCount}d ($habitsDoneToday/$habitsTotalToday)",
                                            savedFlashcards = devicePrefs.savedFlashcards,
                                            onSetPauseEnabled = { shieldViewModel.setPauseEnabled(it) },
                                            onSetPauseDuration = { shieldViewModel.setPauseDuration(it) },
                                            onSetPauseType = { shieldViewModel.setPauseType(it) },
                                            onSelectBlockPalette = { shieldViewModel.setBlockPalette(it) },
                                            onSelectBlockIcon = { shieldViewModel.setBlockIcon(it) },
                                            onSetBlockHeadline = { shieldViewModel.setBlockHeadline(it) },
                                            onSetShowGoalBadge = { shieldViewModel.setShowGoalCountdownBadge(it) },
                                            onSetEscalatingFriction = { shieldViewModel.setEscalatingFrictionEnabled(it) },
                                            onSetHoldToContinue = { shieldViewModel.setHoldToContinueEnabled(it) },
                                            onSetAutoContextStyling = { shieldViewModel.setAutoContextStylingEnabled(it) },
                                            onSetFloatingRealityPill = { shieldViewModel.setFloatingRealityPillEnabled(it) },
                                            onSavePerAppStyle = { shieldViewModel.savePerAppStyle(it) },
                                            onRemovePerAppStyle = { shieldViewModel.removePerAppStyle(it) },
                                            onActivateFocusProfile = { shieldViewModel.setActiveFocusProfile(it) },
                                            onSaveFocusProfile = { shieldViewModel.saveFocusProfile(it) },
                                            onDeleteFocusProfile = { shieldViewModel.deleteFocusProfile(it) },
                                            onSetAllowedSessionMinutes = { shieldViewModel.setAllowedSessionMinutes(it) },
                                            onSetRandomizedPauseMode = { shieldViewModel.setRandomizedPauseMode(it) },
                                            onSetIntentionsEnabled = { shieldViewModel.setIntentionsEnabled(it) },
                                            onSetPeriodicReminderEnabled = { shieldViewModel.setPeriodicReminderEnabled(it) },
                                            onSetAutoBlockWithStudyAndTimer = { shieldViewModel.setAutoBlockWithStudyAndTimer(it) },
                                            onPauseAutoBlock = { shieldViewModel.pauseAutoBlockTemporarily(it) },
                                            onResumeAutoBlock = { shieldViewModel.resumeAutoBlockNow() },
                                            onToggleGuardedApp = { shieldViewModel.toggleGuardedApp(it) },
                                            onSaveCustomOverlayImage = { shieldViewModel.saveCustomOverlayImage(it) },
                                            onSelectWallpaperOverlayBg = { shieldViewModel.selectWallpaperOverlayBackground(it) },
                                            onResetOverlayBackground = { shieldViewModel.resetOverlayBackground() },
                                            onAddCustomIntention = { shieldViewModel.addCustomIntention(it) },
                                            onRemoveCustomIntention = { shieldViewModel.removeCustomIntention(it) },
                                            onSetShortsBlocking = { yt, ig, fb, snap ->
                                                shieldViewModel.setShortsBlocking(yt, ig, fb, snap)
                                            },
                                            onSetAppDailyLimit = { pkg, mins ->
                                                shieldViewModel.setAppDailyLimit(pkg, mins)
                                            },
                                            onAddBlockedWebsite = { shieldViewModel.addBlockedWebsite(it) },
                                            onRemoveBlockedWebsite = { shieldViewModel.removeBlockedWebsite(it) },
                                            onAddBlockedKeyword = { shieldViewModel.addBlockedKeyword(it) },
                                            onRemoveBlockedKeyword = { shieldViewModel.removeBlockedKeyword(it) },
                                            onEnablePermanentAdultBlock = { shieldViewModel.enablePermanentAdultBlock() },
                                            onAddPermanentWebBlock = { shieldViewModel.addPermanentWebBlock(it) },
                                            onSaveCustomSchedule = { shieldViewModel.saveCustomSchedule(it) },
                                            onDeleteCustomSchedule = { shieldViewModel.deleteCustomSchedule(it) },
                                            onSetScheduleAlertsEnabled = { shieldViewModel.setScheduleEndingAlertsEnabled(it) },
                                            onStartManualFocus = { mins, label, pkgs ->
                                                requestNotificationPermissionIfNeeded()
                                                shieldViewModel.startManualFocusSession(mins, label, pkgs)
                                            },
                                            onStopManualFocus = { shieldViewModel.stopManualFocusSession() },
                                            onAddShortcut = { title, pkg, url ->
                                                shieldViewModel.addShortcut(title, pkg, url)
                                            },
                                            onRemoveShortcut = { shieldViewModel.removeShortcut(it) },
                                            onAddBookmark = { title, url, cat ->
                                                shieldViewModel.addBookmark(title, url, cat)
                                            },
                                            onRemoveBookmark = { shieldViewModel.removeBookmark(it) },
                                            onClearLocalHistory = { shieldViewModel.clearLocalHistory() },
                                            strictLockEngaged = shieldConfig.strictStudyLockEnabled &&
                                                (shieldConfig.isManualFocusActive() || shieldSyncState.isAutoBlockEngaged()),
                                            requestedSubTab = requestedShieldSubTab,
                                            onSubTabRequestConsumed = { requestedShieldSubTab = null },
                                            onSetStrictStudyLock = { shieldViewModel.setStrictStudyLockEnabled(it) },
                                            onSetStudyChallenge = { shieldViewModel.setStudyChallengeEnabled(it) },
                                            onSetStudyChallengeSubject = { shieldViewModel.setStudyChallengeSubject(it) },
                                            onSetBedtimeLock = { shieldViewModel.setBedtimeLockEnabled(it) },
                                            onSetBedtimeWindow = { s, e -> shieldViewModel.setBedtimeWindow(s, e) },
                                            onSetDopamineDetour = { shieldViewModel.setDopamineDetourEnabled(it) },
                                            onDetourNavigate = { dest -> handleDetourTarget(dest) },
                                            lectureGuardState = lectureGuardState,
                                            onStartYouTubeLectureGuard = { topic ->
                                                shieldViewModel.startYouTubeLectureGuard(topic, checkInMinutes = 10)
                                            },
                                            onStopYouTubeLectureGuard = { shieldViewModel.stopYouTubeLectureGuard() },
                                            uniqueUpgrades = uniqueUpgrades,
                                            onAutoArmDangerZone = { dz ->
                                                val schedule = CustomBlockingSchedule(
                                                    id = "dz_${dz.hourOfDay}",
                                                    name = "Danger Zone Guard (${dz.formattedHourWindow()})",
                                                    startTime = dz.startHHmm(),
                                                    endTime = dz.endHHmm(),
                                                    daysOfWeek = setOf(1, 2, 3, 4, 5, 6, 7),
                                                    packages = if (dz.topPackageName.isNotBlank()) setOf(dz.topPackageName) else emptySet(),
                                                    enabled = true
                                                )
                                                shieldViewModel.saveCustomSchedule(schedule)
                                                viewModel.emitToast("Strict Guard armed for ${dz.formattedHourWindow()}!")
                                            },
                                            onToggleLowDopamineDimmer = { enabled ->
                                                viewModel.setLowDopamineDimmerEnabled(enabled)
                                            },
                                            onSetWhitelistOnly = { shieldViewModel.setWhitelistOnlyEnabled(it) },
                                            onSetWhitelistAutoWithFocus = { shieldViewModel.setWhitelistAutoWithFocus(it) },
                                            onToggleWhitelistedPackage = { shieldViewModel.toggleWhitelistedPackage(it) },
                                            onSetSettingsTamperGuard = { shieldViewModel.setSettingsTamperGuardEnabled(it) },
                                            onSetSplitScreenGuard = { shieldViewModel.setSplitScreenGuardEnabled(it) },
                                            onSetSilenceNotifications = { shieldViewModel.setSilenceNotificationsDuringFocus(it) },
                                            onClearSilencedDigest = { shieldViewModel.clearSilencedDigest() },
                                            onRequestTurnOffAll = { showMasterOffDialog = true },
                                            onTurnBackOnAll = { shieldViewModel.enableAllFeatures() },
                                            dnsVpnRunning = dnsVpnRunning || shieldPermissions.dnsSafeSearchVpnRunning,
                                            blockedAdultAttemptsToday = disciplineProgress.blockedAdultAttemptsToday,
                                            disciplineConfig = disciplineConfig,
                                            onRequestDnsVpnStart = {
                                                requestNotificationPermissionIfNeeded()
                                                requestAndStartDnsVpn()
                                            },
                                            onStopDnsVpn = { shieldViewModel.stopDnsSafeSearchVpn() },
                                            onSaveAccountabilityCall = { enabled, name, phone, autoDial ->
                                                requestNotificationPermissionIfNeeded()
                                                shieldViewModel.saveAccountabilityCall(enabled, name, phone, autoDial)
                                            },
                                            onTestAccountabilityCall = { phone ->
                                                shieldViewModel.testAccountabilityCall(phone)
                                            }
                                        )
                                    }

                                    AppTab.SCRATCH -> {
                                        ScratchTab(
                                            strokes = bundle.strokes,
                                            cloudNotes = tracker.scratchNotes,
                                            onStrokeCompleted = { colorHex, width, eraser, pts ->
                                                viewModel.addScratchStroke(colorHex, width, eraser, pts)
                                            },
                                            onUndoStroke = { viewModel.undoLastScratchStroke() },
                                            onClearCanvas = { viewModel.clearScratchCanvas() },
                                            onNotesChanged = { viewModel.updateScratchNotesDebounced(it) },
                                            onClearNotes = { viewModel.clearScratchNotes() },
                                            onAskAiRecallCheck = { notes ->
                                                val prompt = if (notes.isBlank()) {
                                                    "Give me 3 sharp blind-recall board exam practice questions covering Maths, Science, and key formulas with answers hidden at the bottom."
                                                } else {
                                                    "Review my quick recall notes for errors or missing details, and give me 3 short blind-recall questions to test me:\n\n$notes"
                                                }
                                                coachViewModel.sendCoachMessage(context, prompt, null, liveContext)
                                                showCoachSheet = true
                                            },
                                            handwritingState = handwritingState,
                                            onCheckHandwriting = { bitmap ->
                                                coachViewModel.checkScratchpadHandwriting(bitmap)
                                            },
                                            onClearHandwritingCheck = {
                                                coachViewModel.clearHandwritingCheck()
                                            }
                                        )
                                    }

                                    AppTab.STREAK -> {
                                        StreakTab(
                                            tracker = tracker,
                                            daysToTarget = bundle.daysToTarget,
                                            shieldConfig = shieldConfig,
                                            freezeTokens = devicePrefs.streakFreezeTokens,
                                            autoUseStreakFreeze = devicePrefs.autoUseStreakFreeze,
                                            lastFreezeUsedDate = devicePrefs.lastFreezeUsedDate,
                                            onToggleAutoUseStreakFreeze = { viewModel.toggleAutoUseStreakFreeze(it) },
                                            onAskGeminiWeeklyPlan = {
                                                val minsSaved = shieldConfig.estimatedWeeklyMinutesSaved()
                                                val prompt = "Here is my Aspect Tracker weekly discipline report (Class 10 CBSE 2026–27 student): " +
                                                    "Streak: ${tracker.streakCount} days, Days left to ${tracker.countdownTitle}: ${bundle.daysToTarget}, " +
                                                    "Distracting apps blocked: ${shieldConfig.weeklyDistractionsBlocked}, " +
                                                    "Reels/Shorts stopped: ${shieldConfig.weeklyReelsBlocked}, " +
                                                    "CBSE Class 10 Study Challenges solved: ${shieldConfig.weeklyChallengesSolved}, " +
                                                    "Estimated focus time reclaimed: ${minsSaved} minutes. " +
                                                    "Give me a motivating, ultra-specific 3-point study & focus improvement plan for next week."
                                                coachViewModel.sendCoachMessage(context, prompt, null, liveContext)
                                                showCoachSheet = true
                                            },
                                            onEditCountdownClick = { showCountdownDialog = true },
                                            onCompleteDay = { viewModel.completeDayNow() },
                                            onUpdateTopTarget = { idx, value ->
                                                viewModel.updateTopTarget(idx, value)
                                            },
                                            onAdjustWater = { viewModel.adjustWater(it) },
                                            customHabits = devicePrefs.customHabits,
                                            onToggleCustomHabit = { id, done ->
                                                viewModel.toggleCustomHabit(id, done)
                                            },
                                            onAddCustomHabit = { label, category ->
                                                viewModel.addCustomHabit(label, category)
                                            },
                                            onUpdateCustomHabit = { id, label, category ->
                                                viewModel.updateCustomHabit(id, label, category)
                                            },
                                            onDeleteCustomHabit = { id ->
                                                viewModel.deleteCustomHabit(id)
                                            },
                                            onResetCustomHabits = {
                                                viewModel.resetCustomHabitsToDefault()
                                            },
                                            onOpenAiHabitRebalance = {
                                                coachViewModel.clearHabitRebalance()
                                                showHabitRebalancer = true
                                            },
                                            studyStamps = studyStamps,
                                            hasTodayReflection = hasTodayReflection,
                                            onSnapStudyStamp = {
                                                pendingStampMinutes = null
                                                pendingStampSessionLabel = null
                                                pendingStampSubject = null
                                                pendingStampChapter = null
                                                showSnapStampDialog = true
                                            },
                                            onOpenStampBook = { showStampBook = true },
                                            onOpenReflection = { showEveningReflectionDialog = true },
                                            syllabusReadinessPct = run {
                                                val total = (syllabusChapters.size * 2).coerceAtLeast(1)
                                                ((syllabusChapters.sumOf { it.mastery.level } * 100) / total).coerceIn(0, 100)
                                            },
                                            dueMistakesCount = mistakeCards.count { it.isDueForReview() },
                                            onOpenSyllabusTracker = { showSyllabusSheet = true },
                                            onOpenMistakeNotebook = { showMistakeNotebookSheet = true },
                                            onOpenVoiceViva = { showVoiceVivaSheet = true },
                                            onOpenWeeklyWrap = { showWeeklyWrapStory = true },
                                            phoenixQuest = uniqueUpgrades.phoenixQuest,
                                            todayStampCount = studyStamps.count { it.dateIso == todayIsoKey },
                                            onClaimPhoenixComeback = { viewModel.claimPhoenixComeback() },
                                            onDismissPhoenixComeback = { viewModel.dismissPhoenixComeback() },
                                            onOpenTopperGrader = { showTopperGrader = true },
                                            onOpenFeynmanMode = { showFeynmanSheet = true },
                                            onOpenDiagramLabeller = { showDiagramLabeller = true },
                                            onOpenMemoryLock = { showMemoryLockDialog = true },
                                            onOpenSubjectPassports = { showSubjectPassports = true },
                                            urgeResetsCompleted = disciplineProgress.urgeResetsCompleted,
                                            onOpenUrgeToolkit = { showUrgeResetSheet = true }
                                        )
                                    }
                                }

                                Spacer(
                                    modifier = Modifier
                                        .navigationBarsPadding()
                                        .height(bottomDockClearanceDp)
                                )
                            }

                            // Floating Collapsible Live Timer Pill + Translucent Focus Capsule Pill Dock
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .widthIn(max = 680.dp)
                            ) {
                                CollapsibleLiveTimerPill(
                                    timerState = timerState,
                                    collapsed = liveTimerPillCollapsed,
                                    onToggleCollapsed = { liveTimerPillCollapsed = it },
                                    onNavigateToTimer = { selectedTab = AppTab.TIMER }
                                )

                                AspectBottomBar(
                                    selectedTab = selectedTab,
                                    onSelectTab = { selectedTab = it }
                                )
                            }
                        }
                    }
                    }

                    if (showAppearanceSheet) {
                        AppearancePickerSheet(
                            isDark = isDarkTheme,
                            selectedWallpaperId = devicePrefs.selectedWallpaperId,
                            scrimAlpha = devicePrefs.wallpaperScrimAlpha,
                            customWallpapers = devicePrefs.customWallpapers,
                            selectedThemeId = devicePrefs.selectedThemeId,
                            allThemes = devicePrefs.allThemes(),
                            circadianAutoThemeEnabled = devicePrefs.circadianAutoThemeEnabled,
                            onToggleCircadianAutoTheme = { viewModel.setCircadianAutoThemeEnabled(it) },
                            onToggleThemeMode = { viewModel.toggleThemeMode() },
                            onSelectWallpaper = { viewModel.selectWallpaper(it) },
                            onUploadWallpaper = { uri -> viewModel.uploadCustomWallpaper(uri) },
                            onDeleteCustomWallpaper = { id -> viewModel.deleteCustomWallpaper(id) },
                            onMatchThemeToWallpaper = { item -> viewModel.matchThemeToWallpaper(item) },
                            onScrimChange = { viewModel.updateScrimAlpha(it) },
                            onSelectTheme = { id -> viewModel.selectTheme(id) },
                            onSaveCustomTheme = { theme -> viewModel.saveCustomTheme(theme) },
                            onDeleteCustomTheme = { id -> viewModel.deleteCustomTheme(id) },
                            onImportThemeJson = { uri -> viewModel.importCustomThemeJson(uri) },
                            onExportThemeJson = { theme, uri -> viewModel.exportThemeJson(theme, uri) },
                            onDismiss = { showAppearanceSheet = false }
                        )
                    }

                    if (showCountdownDialog) {
                        EditCountdownDialog(
                            initialTitle = tracker.countdownTitle,
                            initialDateIso = tracker.countdownDateIso,
                            onDismiss = { showCountdownDialog = false },
                            onSave = { title, iso ->
                                viewModel.updateCountdownTarget(title, iso)
                            }
                        )
                    }

                    if (showAiRescheduler) {
                        val nowCal = java.util.Calendar.getInstance().apply { timeInMillis = clockTick }
                        val currentHHmm = String.format(
                            java.util.Locale.US,
                            "%02d:%02d",
                            nowCal.get(java.util.Calendar.HOUR_OF_DAY),
                            nowCal.get(java.util.Calendar.MINUTE)
                        )
                        ScheduleReschedulerDialog(
                            dayMode = tracker.dayMode,
                            customPresetLabel = if (tracker.dayMode == "custom") activeCustomPreset.label else "",
                            state = rescheduleState,
                            onGenerate = { reason ->
                                coachViewModel.generateRebalancedSchedule(
                                    dayMode = tracker.dayMode,
                                    currentBlocks = bundle.activeBlocks,
                                    currentTimeHHmm = currentHHmm,
                                    reason = reason,
                                    customPresetLabel = if (tracker.dayMode == "custom") activeCustomPreset.label else "",
                                    liveContext = liveContext
                                )
                            },
                            onRemoveProposalAt = { index ->
                                coachViewModel.removeRescheduleProposalAt(index)
                            },
                            onApply = { proposals ->
                                viewModel.applyRebalancedSchedule(proposals)
                                coachViewModel.clearReschedule()
                                showAiRescheduler = false
                            },
                            onDismiss = {
                                coachViewModel.clearReschedule()
                                showAiRescheduler = false
                            }
                        )
                    }

                    if (showHabitRebalancer) {
                        HabitRebalancerDialog(
                            state = habitRebalanceState,
                            onGenerate = { goalMode, customNote ->
                                coachViewModel.generateRebalancedHabits(
                                    currentHabits = devicePrefs.customHabits,
                                    goalMode = goalMode,
                                    customNote = customNote,
                                    liveContext = liveContext
                                )
                            },
                            onApply = { newHabits ->
                                viewModel.applyRebalancedHabits(newHabits)
                                coachViewModel.clearHabitRebalance()
                                showHabitRebalancer = false
                            },
                            onDismiss = {
                                coachViewModel.clearHabitRebalance()
                                showHabitRebalancer = false
                            }
                        )
                    }

                    if (showStampBook) {
                        StampBookSheet(
                            stamps = studyStamps,
                            habitStreakDays = tracker.streakCount,
                            pinnedStickerIds = pinnedStampStickerIds,
                            reflectionsByDate = dailyReflections,
                            onTogglePinSticker = { badgeId -> viewModel.togglePinnedStampSticker(badgeId) },
                            onSaveReflection = { dateIso, moodId, winText ->
                                viewModel.saveDailyReflection(dateIso, moodId, winText)
                            },
                            onDeleteReflection = { dateIso ->
                                viewModel.deleteDailyReflection(dateIso)
                            },
                            onPosterToast = { msg, amber ->
                                viewModel.emitToast(msg, accentAmber = amber)
                            },
                            onSnapNewStamp = {
                                showStampBook = false
                                pendingStampMinutes = null
                                pendingStampSessionLabel = null
                                pendingStampSubject = null
                                pendingStampChapter = null
                                showSnapStampDialog = true
                            },
                            onDeleteStamp = { stampId -> viewModel.deleteStudyStamp(stampId) },
                            onOpenWeeklyWrap = { showWeeklyWrapStory = true },
                            goldenStampIds = uniqueUpgrades.goldenStampIds,
                            onOpenSubjectPassports = { showSubjectPassports = true },
                            onDismiss = { showStampBook = false }
                        )
                    }

                    if (showEveningReflectionDialog) {
                        val todayKey = com.example.data.todayIsoDate()
                        EveningReflectionDialog(
                            dateIso = todayKey,
                            existing = dailyReflections[todayKey],
                            onSave = { moodId, winText ->
                                viewModel.saveDailyReflection(todayKey, moodId, winText)
                            },
                            onDelete = {
                                viewModel.deleteDailyReflection(todayKey)
                            },
                            onDismiss = { showEveningReflectionDialog = false }
                        )
                    }

                    if (showSnapStampDialog) {
                        SnapStudyStampDialog(
                            initialDurationMinutes = pendingStampMinutes,
                            completedSessionLabel = pendingStampSessionLabel,
                            initialSubject = pendingStampSubject,
                            initialChapterTag = pendingStampChapter,
                            isGoldenSealEarned = pendingStampGoldenSeal,
                            onSaveStamp = { photoUri, durationMinutes, subject, chapterTag, note, filterId, inkColorId ->
                                viewModel.saveStudyStamp(
                                    sourceUri = photoUri,
                                    durationMinutes = durationMinutes,
                                    subject = subject,
                                    chapterTag = chapterTag,
                                    note = note,
                                    photoFilterId = filterId,
                                    inkColorId = inkColorId,
                                    isGoldenSeal = pendingStampGoldenSeal
                                )
                            },
                            onDismiss = {
                                showSnapStampDialog = false
                                pendingStampMinutes = null
                                pendingStampSessionLabel = null
                                pendingStampSubject = null
                                pendingStampChapter = null
                                pendingStampGoldenSeal = false
                            }
                        )
                    }

                    if (showSyllabusSheet) {
                        SyllabusTrackerSheet(
                            chapters = syllabusChapters,
                            onCycleMastery = { chapterId, nextMastery ->
                                viewModel.setChapterMastery(chapterId, nextMastery)
                            },
                            onDismiss = { showSyllabusSheet = false }
                        )
                    }

                    if (showMistakeNotebookSheet) {
                        MistakeNotebookSheet(
                            cards = mistakeCards,
                            scanState = mistakeScanState,
                            onAnalyzePhoto = { uri, subjectHint, note ->
                                coachViewModel.analyzeWrongAnswerPhoto(context, uri, subjectHint, note)
                            },
                            onClearScan = { coachViewModel.clearMistakeScan() },
                            onSaveMistake = { analysis -> viewModel.saveMistakeCard(analysis) },
                            onReviewCard = { id, ok -> viewModel.reviewMistakeCard(id, ok) },
                            onDeleteCard = { id -> viewModel.deleteMistakeCard(id) },
                            onDismiss = { showMistakeNotebookSheet = false }
                        )
                    }

                    if (showVoiceVivaSheet) {
                        VoiceVivaSheet(
                            vivaState = vivaState,
                            onEvaluateViva = { subject, question, spoken ->
                                coachViewModel.evaluateVoiceViva(subject, question, spoken)
                            },
                            onClearViva = { coachViewModel.clearViva() },
                            onDismiss = { showVoiceVivaSheet = false }
                        )
                    }

                    if (showBoardExamSimulator) {
                        BoardExamSimulatorDialog(
                            devicePrefs = devicePrefs,
                            onStartStrictExamLock = { subject, mins ->
                                requestNotificationPermissionIfNeeded()
                                shieldViewModel.startBoardExamStrictLock(subject, mins)
                            },
                            onStopStrictExamLock = { shieldViewModel.stopBoardExamStrictLock() },
                            onCompleteAndPromptMockStamp = { subject, mins ->
                                showBoardExamSimulator = false
                                pendingStampMinutes = mins.coerceIn(30, 240)
                                pendingStampSessionLabel = "CBSE $subject Board Paper Complete!"
                                pendingStampSubject = "Mock Test"
                                pendingStampChapter = "$subject 3-Hr Board Paper"
                                showSnapStampDialog = true
                            },
                            onDismiss = { showBoardExamSimulator = false }
                        )
                    }

                    if (showWeeklyWrapStory) {
                        WeeklyWrapStoryDialog(
                            stamps = studyStamps,
                            reflections = dailyReflections,
                            shieldConfig = shieldConfig,
                            tracker = tracker,
                            onAskAiNextWeekGoal = { prompt ->
                                coachViewModel.sendCoachMessage(context, prompt, null, liveContext)
                                showCoachSheet = true
                            },
                            onDismiss = { showWeeklyWrapStory = false }
                        )
                    }

                    if (showCoachSheet) {
                        StudyCoachSheet(
                            chatMessages = coachChatMessages,
                            chatSending = coachChatSending,
                            chatError = coachChatError,
                            deepReasoningEnabled = coachDeepReasoning,
                            liveContext = liveContext,
                            flashcardState = flashcardState,
                            savedFlashcards = devicePrefs.savedFlashcards,
                            tracker = tracker,
                            daysToTarget = bundle.daysToTarget,
                            onToggleDeepReasoning = { coachViewModel.setDeepReasoningEnabled(it) },
                            onSendMessage = { prompt, imageUri ->
                                coachViewModel.sendCoachMessage(context, prompt, imageUri, liveContext)
                            },
                            onClearChat = { coachViewModel.clearChatHistory() },
                            onScanPhoto = { uri ->
                                coachViewModel.generateFlashcardsFromPhoto(context, uri)
                            },
                            onSaveFlashcards = { generated ->
                                val savedList = generated.map { item ->
                                    SavedFlashcard(
                                        id = "fc_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                                        subject = item.subject,
                                        question = item.question,
                                        answer = item.answer
                                    )
                                }
                                viewModel.saveScannedFlashcards(savedList)
                            },
                            onDeleteSavedFlashcard = { id ->
                                viewModel.deleteSavedFlashcard(id)
                            },
                            onDismiss = { showCoachSheet = false }
                        )
                    }

                    if (showTopperGrader) {
                        TopperPresentationGraderSheet(
                            state = topperAuditState,
                            onGradePhoto = { uri, subject, marksType ->
                                coachViewModel.gradeHandwrittenAnswerSheet(context, uri, subject, marksType)
                            },
                            onClearResult = { coachViewModel.clearTopperAudit() },
                            onDismiss = { showTopperGrader = false }
                        )
                    }

                    if (showFeynmanSheet) {
                        FeynmanTeachBackSheet(
                            turns = feynmanTurns,
                            clarityScore = feynmanClarityScore,
                            mastered = feynmanMastered,
                            state = feynmanState,
                            onStartTopic = { topic -> coachViewModel.startFeynmanSession(topic) },
                            onSendExplanation = { topic, explanation ->
                                coachViewModel.sendFeynmanExplanation(topic, explanation)
                            },
                            onReset = { coachViewModel.resetFeynman() },
                            onDismiss = { showFeynmanSheet = false }
                        )
                    }

                    if (showDiagramLabeller) {
                        NcertDiagramLabellerSheet(
                            onDismiss = { showDiagramLabeller = false }
                        )
                    }

                    if (showMemoryLockDialog) {
                        PreSleepMemoryLockDialog(
                            stamps = studyStamps,
                            mistakeCards = mistakeCards,
                            savedFlashcards = devicePrefs.savedFlashcards,
                            onDismiss = { showMemoryLockDialog = false }
                        )
                    }

                    if (showSubjectPassports) {
                        SubjectPassportSheet(
                            chapters = syllabusChapters,
                            stamps = studyStamps,
                            goldenStampIds = uniqueUpgrades.goldenStampIds,
                            onDismiss = { showSubjectPassports = false }
                        )
                    }

                    if (showDisciplineDashboard) {
                        DisciplineDashboardSheet(
                            initialSubTab = disciplineDashboardInitialTab,
                            streakDays = tracker.streakCount,
                            shieldConfig = shieldConfig,
                            permissions = shieldPermissions.copy(
                                dnsSafeSearchVpnRunning = dnsVpnRunning || shieldPermissions.dnsSafeSearchVpnRunning
                            ),
                            disciplineConfig = disciplineConfig,
                            progress = disciplineProgress,
                            breakdown = screenTimeBreakdown,
                            behaviorInsight = recentBehaviorInsight,
                            installedApps = installedApps,
                            guardianAuditState = guardianAuditState,
                            onRequestDnsVpnStart = {
                                requestNotificationPermissionIfNeeded()
                                requestAndStartDnsVpn()
                            },
                            onStopDnsVpn = { shieldViewModel.stopDnsSafeSearchVpn() },
                            onEnablePermanentAdultBlock = { shieldViewModel.enablePermanentAdultBlock() },
                            onOpenSettingsPermissions = {
                                showDisciplineDashboard = false
                                openSettings(scrollToPermissions = true)
                            },
                            onToggleRandomCheckIn = {
                                if (it) requestNotificationPermissionIfNeeded()
                                shieldViewModel.setRandomCheckInEnabled(it)
                            },
                            onTestCheckIn = {
                                requestNotificationPermissionIfNeeded()
                                shieldViewModel.triggerSampleCheckInNotification()
                            },
                            onToggleTimeWasteDetector = { shieldViewModel.setTimeWasteDetectorEnabled(it) },
                            onToggleProductiveWhitelist = { shieldViewModel.toggleProductiveWhitelistPkg(it) },
                            onClaimMission = { shieldViewModel.claimDailyMission(it) },
                            onOpenUrgeToolkit = {
                                showDisciplineDashboard = false
                                showUrgeResetSheet = true
                            },
                            onRunGuardianAudit = {
                                coachViewModel.analyzeDisciplinePatterns(
                                    liveContext = liveContext,
                                    progress = disciplineProgress,
                                    breakdown = screenTimeBreakdown,
                                    behaviorInsight = recentBehaviorInsight
                                )
                            },
                            onClearPrivateLogs = { shieldViewModel.clearPrivateDisciplineLogs() },
                            onDismiss = { showDisciplineDashboard = false }
                        )
                    }

                    if (showCheckInDialog) {
                        DisciplineCheckInDialog(
                            behaviorInsight = recentBehaviorInsight,
                            onSelectResponse = { response ->
                                shieldViewModel.submitDisciplineCheckIn(response)
                                showCheckInDialog = false
                            },
                            onOpenUrgeReset = { showUrgeResetSheet = true },
                            onDismiss = { showCheckInDialog = false }
                        )
                    }

                    if (showUrgeResetSheet) {
                        UrgeResetSheet(
                            urgeResetsCompleted = disciplineProgress.urgeResetsCompleted,
                            sleepReminderEnabled = disciplineConfig.urgeReminderSleepEnabled,
                            onToggleSleepReminder = { shieldViewModel.setUrgeSleepReminderEnabled(it) },
                            onCompleteReset = { shieldViewModel.completeUrgeReset() },
                            onSwitchToStudyTimer = {
                                showUrgeResetSheet = false
                                selectedTab = AppTab.TIMER
                            },
                            onDismiss = { showUrgeResetSheet = false }
                        )
                    }

                    if (showAlarmEditor) {
                        AlarmEditorSheet(
                            initialAlarm = editingAlarm,
                            availableSounds = devicePrefs.allSounds(),
                            onPreviewMission = { previewAlarm ->
                                requestNotificationPermissionIfNeeded()
                                showAlarmEditor = false
                                editingAlarm = null
                                alarmViewModel.testAlarmMission(previewAlarm)
                            },
                            onSave = { savedAlarm ->
                                requestNotificationPermissionIfNeeded()
                                alarmViewModel.saveAlarm(savedAlarm)
                                showAlarmEditor = false
                                editingAlarm = null
                            },
                            onDismiss = {
                                showAlarmEditor = false
                                editingAlarm = null
                            }
                        )
                    }
                }
            }

            // Master App Off 1-Minute Reflection Confirmation Dialog (works from Settings & Khusee)
            if (showMasterOffDialog) {
                MasterAppOffConfirmationDialog(
                    onConfirmTurnOff = { reason ->
                        showMasterOffDialog = false
                        shieldViewModel.disableAllFeaturesWithReason(reason)
                    },
                    onDismiss = { showMasterOffDialog = false }
                )
            }

            // Low-Dopamine Bedtime Dimmer visual layer (non-interactive pass-through tint)
            if (!shieldConfig.masterAppDisabled && uniqueUpgrades.lowDopamineDimmerEnabled && isLowDopamineWindowNow(clockTick)) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x38281604))
                )
            }

            // Floating Toast Overlay
            // Non-blocking Wax-Seal Completion Burst overlay when a Focus work block finishes
            WaxSealCompletionBurst(
                burstTrigger = focusCompletionBurstCount,
                accentColor = extras.cyanAccent,
                secondaryColor = extras.amberAccent,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(220.dp)
            )

            AnimatedVisibility(
                visible = activeToast != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 68.dp, start = 16.dp, end = 16.dp)
            ) {
                activeToast?.let { toast ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        border = BorderStroke(
                            1.5.dp,
                            if (toast.accentAmber) extras.amberAccent else extras.cyanAccent
                        ),
                        shadowElevation = 10.dp
                    ) {
                        Text(
                            text = toast.message,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (toast.accentAmber) extras.amberAccent else extras.cyanAccent,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun AspectTopHeader(
    clockText: String,
    daysToTarget: Int,
    countdownTitle: String,
    dayMode: String,
    profileDisplayName: String,
    avatarVersionMs: Long,
    streakCount: Long,
    completedHabitsToday: Int,
    totalHabitsToday: Int,
    clockTickMs: Long,
    focusBurstTrigger: Int,
    onOpenStreakTab: () -> Unit,
    onCountdownClick: () -> Unit,
    onToggleDayMode: () -> Unit,
    onOpenCoach: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val extras = LocalAspectColors.current

    Surface(
        color = extras.barSurface,
        border = BorderStroke(0.5.dp, extras.barBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                ProfileAvatarCircle(
                    avatarVersionMs = avatarVersionMs,
                    displayName = profileDisplayName,
                    size = 36.dp,
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("top_bar_profile_avatar_button")
                )

                Spacer(Modifier.width(8.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.header_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = clockText,
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.mutedText,
                            maxLines = 1
                        )
                        Surface(
                            onClick = onCountdownClick,
                            shape = RoundedCornerShape(999.dp),
                            color = extras.amberAccent.copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.45f)),
                            modifier = Modifier.testTag("countdown_badge_button")
                        ) {
                            Text(
                                text = "${daysToTarget}d $countdownTitle",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.amberAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                // Fixed 44dp x 44dp Living Streak Flame & Desk Companion (unclipped outer glow)
                LivingStreakFlameCompanion(
                    streakCount = streakCount,
                    completedHabitsToday = completedHabitsToday,
                    totalHabitsToday = totalHabitsToday,
                    clockTickMs = clockTickMs,
                    focusBurstTrigger = focusBurstTrigger,
                    onOpenStreakTab = onOpenStreakTab
                )

                Surface(
                    onClick = onToggleDayMode,
                    shape = RoundedCornerShape(10.dp),
                    color = extras.cyanAccent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.4f)),
                    modifier = Modifier.testTag("day_mode_toggle_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = null,
                            tint = extras.cyanAccent,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = when (dayMode) {
                                "sunday" -> "Sun"
                                "custom" -> "Custom"
                                else -> "Day"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.cyanAccent
                        )
                    }
                }

                IconButton(
                    onClick = onOpenCoach,
                    modifier = Modifier.testTag("open_ai_coach_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "Gemini Study Coach",
                        tint = extras.amberAccent
                    )
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("open_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings and Profile",
                        tint = extras.cyanAccent
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveNowBanner(
    banner: NowBannerSnapshot,
    onPanicLock: () -> Unit = {}
) {
    val extras = LocalAspectColors.current

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_now_banner"),
        activeGlow = true,
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = extras.cyanAccent.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.45f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(extras.cyanAccent)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "NOW",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.cyanAccent
                            )
                        }
                    }
                    Text(
                        text = banner.timeRangeText,
                        style = MaterialTheme.typography.labelMedium,
                        color = extras.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = banner.activeTitle,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = banner.nextBlockText,
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = banner.remainingLabel,
                    style = MaterialTheme.typography.headlineMedium,
                    color = extras.cyanAccent
                )
                Text(
                    text = "left in block",
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.mutedText
                )
                Surface(
                    onClick = onPanicLock,
                    shape = RoundedCornerShape(999.dp),
                    color = extras.roseAccent.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, extras.roseAccent.copy(alpha = 0.6f)),
                    modifier = Modifier.testTag("banner_panic_lock_pill")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Panic Lock 30m",
                            tint = extras.roseAccent,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "Panic 30m",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.roseAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AspectBottomBar(
    selectedTab: AppTab,
    onSelectTab: (AppTab) -> Unit
) {
    val tabs = listOf(
        AppTab.SCHEDULE to FocusCapsuleItem(
            id = "schedule",
            label = stringResource(R.string.nav_schedule),
            icon = Icons.Default.Schedule,
            testTag = "nav_tab_${AppTab.SCHEDULE.name.lowercase()}"
        ),
        AppTab.TIMER to FocusCapsuleItem(
            id = "timer",
            label = stringResource(R.string.nav_timer),
            icon = Icons.Default.Timer,
            testTag = "nav_tab_${AppTab.TIMER.name.lowercase()}"
        ),
        AppTab.ALARM to FocusCapsuleItem(
            id = "alarm",
            label = stringResource(R.string.nav_alarm),
            icon = Icons.Default.Alarm,
            testTag = "nav_tab_${AppTab.ALARM.name.lowercase()}"
        ),
        AppTab.SHIELD to FocusCapsuleItem(
            id = "shield",
            label = stringResource(R.string.nav_shield),
            icon = Icons.Default.Shield,
            testTag = "nav_tab_${AppTab.SHIELD.name.lowercase()}"
        ),
        AppTab.SCRATCH to FocusCapsuleItem(
            id = "scratch",
            label = stringResource(R.string.nav_scratch),
            icon = Icons.Default.Brush,
            testTag = "nav_tab_${AppTab.SCRATCH.name.lowercase()}"
        ),
        AppTab.STREAK to FocusCapsuleItem(
            id = "streak",
            label = stringResource(R.string.nav_streak),
            icon = Icons.Default.LocalFireDepartment,
            testTag = "nav_tab_${AppTab.STREAK.name.lowercase()}"
        )
    )
    val selectedIdx = tabs.indexOfFirst { it.first == selectedTab }.coerceAtLeast(0)

    FloatingFocusCapsuleDock(
        items = tabs.map { it.second },
        selectedIndex = selectedIdx,
        onSelectIndex = { idx ->
            tabs.getOrNull(idx)?.first?.let(onSelectTab)
        }
    )
}
