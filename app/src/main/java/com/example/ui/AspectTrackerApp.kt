package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Wallpaper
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.ai.StudyCoachViewModel
import com.example.data.AppTab
import com.example.data.AspectTrackerRepository
import com.example.data.DevicePreferencesRepository
import com.example.data.SavedFlashcard
import com.example.data.TimerPreset
import com.example.firebase.authStateFlow
import com.example.firebase.signOutUser
import com.example.reminders.DailyReminderScheduler
import com.example.shield.PauseOverlayController
import com.example.shield.ShieldRuntimeBridge
import com.example.shield.ShieldSubTab
import com.example.timer.FocusTimerController
import com.example.timer.FocusTimerService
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
    val coachState by coachViewModel.uiState.collectAsStateWithLifecycle()
    val flashcardState by coachViewModel.flashcardState.collectAsStateWithLifecycle()
    val rescheduleState by coachViewModel.rescheduleState.collectAsStateWithLifecycle()
    val mistakeScanState by coachViewModel.mistakeScanState.collectAsStateWithLifecycle()
    val vivaState by coachViewModel.vivaState.collectAsStateWithLifecycle()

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

    val cloudState by viewModel.cloudState.collectAsStateWithLifecycle()
    val devicePrefs by viewModel.preferences.collectAsStateWithLifecycle()
    val studyStamps by viewModel.studyStamps.collectAsStateWithLifecycle()
    val pinnedStampStickerIds by viewModel.pinnedStampStickerIds.collectAsStateWithLifecycle()
    val dailyReflections by viewModel.dailyReflections.collectAsStateWithLifecycle()
    val syllabusChapters by viewModel.syllabusChapters.collectAsStateWithLifecycle()
    val mistakeCards by viewModel.mistakeCards.collectAsStateWithLifecycle()
    val clockTick by viewModel.clockTick.collectAsStateWithLifecycle()
    val timerState by FocusTimerController.state.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableStateOf(AppTab.SCHEDULE) }
    var requestedShieldSubTab by remember { mutableStateOf<ShieldSubTab?>(null) }
    var showAppearanceSheet by remember { mutableStateOf(false) }
    var showCountdownDialog by remember { mutableStateOf(false) }
    var showCoachSheet by remember { mutableStateOf(false) }
    var showAiRescheduler by remember { mutableStateOf(false) }
    var showStampBook by remember { mutableStateOf(false) }
    var showSnapStampDialog by remember { mutableStateOf(false) }
    var showEveningReflectionDialog by remember { mutableStateOf(false) }
    var showSyllabusSheet by remember { mutableStateOf(false) }
    var showMistakeNotebookSheet by remember { mutableStateOf(false) }
    var showVoiceVivaSheet by remember { mutableStateOf(false) }
    var showBoardExamSimulator by remember { mutableStateOf(false) }
    var showWeeklyWrapStory by remember { mutableStateOf(false) }
    var pendingStampMinutes by remember { mutableStateOf<Int?>(null) }
    var pendingStampSessionLabel by remember { mutableStateOf<String?>(null) }
    var pendingStampSubject by remember { mutableStateOf<String?>(null) }
    var pendingStampChapter by remember { mutableStateOf<String?>(null) }
    var showAccountMenu by remember { mutableStateOf(false) }
    var activeToast by remember { mutableStateOf<UiToast?>(null) }

    fun handleDetourTarget(target: String) {
        when (target) {
            "SCHEDULE" -> selectedTab = AppTab.SCHEDULE
            "STREAK" -> selectedTab = AppTab.STREAK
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
        FocusTimerController.completedWorkSessions.collect { session ->
            pendingStampMinutes = session.durationMinutes
            pendingStampSessionLabel = session.presetLabel
            showSnapStampDialog = true
        }
    }

    LaunchedEffect(timerState.running, timerState.phase, timerState.preset) {
        ShieldRuntimeBridge.updateFocusTimerStatus(
            isWorkRunning = timerState.running && timerState.phase == TimerPhase.WORK,
            label = timerState.preset.phaseLabel
        )
    }

    val isDarkTheme = when (val state = cloudState) {
        is CloudUiState.Success -> state.data.tracker.themeMode != "light"
        else -> true
    }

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

                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        topBar = {
                            AspectTopHeader(
                                clockText = nowBanner.clockText,
                                daysToTarget = bundle.daysToTarget,
                                countdownTitle = tracker.countdownTitle,
                                dayMode = tracker.dayMode,
                                userDisplayName = userDisplayName,
                                showAccountMenu = showAccountMenu,
                                onToggleAccountMenu = { showAccountMenu = it },
                                onCountdownClick = { showCountdownDialog = true },
                                onToggleDayMode = { viewModel.toggleDayMode() },
                                onOpenCoach = { showCoachSheet = true },
                                onOpenAppearance = { showAppearanceSheet = true },
                                onSignOut = {
                                    showAccountMenu = false
                                    FocusTimerService.pause(context)
                                    SoundAlertPlayer.stop()
                                    signOutUser(credentialManager, scope)
                                }
                            )
                        },
                        bottomBar = {
                            AspectBottomBar(
                                selectedTab = selectedTab,
                                onSelectTab = { selectedTab = it }
                            )
                        }
                    ) { innerPadding ->
                        val scrollState = rememberScrollState()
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
                                LiveNowBanner(
                                    banner = nowBanner,
                                    onPanicLock = {
                                        requestNotificationPermissionIfNeeded()
                                        shieldViewModel.triggerPanicLock30m()
                                        selectedTab = AppTab.TIMER
                                    }
                                )

                                val todayIsoKey = remember(clockTick) { com.example.data.todayIsoDate() }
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

                                when (selectedTab) {
                                    AppTab.SCHEDULE -> {
                                        ScheduleTab(
                                            blocks = bundle.activeBlocks,
                                            activeBlockId = nowBanner.activeBlockId,
                                            dayMode = tracker.dayMode,
                                            onLaunchTimer = { preset ->
                                                FocusTimerService.reset(context, preset)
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
                                                showSnapStampDialog = true
                                            },
                                            onOpenStampBook = { showStampBook = true },
                                            onOpenReflection = { showEveningReflectionDialog = true },
                                            onTriggerPanicLock = {
                                                requestNotificationPermissionIfNeeded()
                                                shieldViewModel.triggerPanicLock30m()
                                            },
                                            onOpenBoardSimulator = { showBoardExamSimulator = true }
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
                                            onRequestNotifications = {
                                                requestNotificationPermissionIfNeeded()
                                                shieldViewModel.refreshSystemState()
                                            },
                                            goalBadgeText = "${tracker.countdownTitle} in ${bundle.daysToTarget}d • Streak ${tracker.streakCount}d (${tracker.completedHabitCount()}/6)",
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
                                            keepAliveEnabled = devicePrefs.keepAliveEnabled,
                                            autoStartOnBootEnabled = devicePrefs.autoStartOnBootEnabled,
                                            scheduleTransitionAlertsEnabled = devicePrefs.scheduleTransitionAlertsEnabled,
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
                                            onStopYouTubeLectureGuard = { shieldViewModel.stopYouTubeLectureGuard() }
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
                                                coachViewModel.askCoach(prompt)
                                                showCoachSheet = true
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
                                                coachViewModel.askCoach(prompt)
                                                showCoachSheet = true
                                            },
                                            onEditCountdownClick = { showCountdownDialog = true },
                                            onCompleteDay = { viewModel.completeDayNow() },
                                            onUpdateTopTarget = { idx, value ->
                                                viewModel.updateTopTarget(idx, value)
                                            },
                                            onAdjustWater = { viewModel.adjustWater(it) },
                                            onToggleHabit = { idx, done ->
                                                viewModel.toggleHabit(idx, done)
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
                                            onOpenWeeklyWrap = { showWeeklyWrapStory = true }
                                        )
                                    }
                                }

                                Spacer(Modifier.height(12.dp))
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
                            state = rescheduleState,
                            onGenerate = { reason ->
                                coachViewModel.generateRebalancedSchedule(
                                    dayMode = tracker.dayMode,
                                    currentBlocks = bundle.activeBlocks,
                                    currentTimeHHmm = currentHHmm,
                                    reason = reason
                                )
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
                            onSaveStamp = { photoUri, durationMinutes, subject, chapterTag, note, filterId, inkColorId ->
                                viewModel.saveStudyStamp(
                                    sourceUri = photoUri,
                                    durationMinutes = durationMinutes,
                                    subject = subject,
                                    chapterTag = chapterTag,
                                    note = note,
                                    photoFilterId = filterId,
                                    inkColorId = inkColorId
                                )
                            },
                            onDismiss = {
                                showSnapStampDialog = false
                                pendingStampMinutes = null
                                pendingStampSessionLabel = null
                                pendingStampSubject = null
                                pendingStampChapter = null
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
                                coachViewModel.askCoach(prompt)
                                showCoachSheet = true
                            },
                            onDismiss = { showWeeklyWrapStory = false }
                        )
                    }

                    if (showCoachSheet) {
                        StudyCoachSheet(
                            coachState = coachState,
                            flashcardState = flashcardState,
                            savedFlashcards = devicePrefs.savedFlashcards,
                            tracker = tracker,
                            daysToTarget = bundle.daysToTarget,
                            onAskPrompt = { coachViewModel.askCoach(it) },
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
                }
            }

            // Floating Toast Overlay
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

@Composable
private fun AspectTopHeader(
    clockText: String,
    daysToTarget: Int,
    countdownTitle: String,
    dayMode: String,
    userDisplayName: String,
    showAccountMenu: Boolean,
    onToggleAccountMenu: (Boolean) -> Unit,
    onCountdownClick: () -> Unit,
    onToggleDayMode: () -> Unit,
    onOpenCoach: () -> Unit,
    onOpenAppearance: () -> Unit,
    onSignOut: () -> Unit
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
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(PureBlack)
                            .border(1.5.dp, extras.cyanAccent.copy(alpha = 0.65f), CircleShape)
                            .clickable { onToggleAccountMenu(true) }
                            .testTag("account_menu_button")
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.aspect_tracker_logo_1796882008720),
                            contentDescription = "Aspect Tracker Account",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    DropdownMenu(
                        expanded = showAccountMenu,
                        onDismissRequest = { onToggleAccountMenu(false) }
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = userDisplayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = extras.mutedText
                                )
                            },
                            onClick = {}
                        )
                        DropdownMenuItem(
                            text = { Text("Sign Out") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = null
                                )
                            },
                            onClick = onSignOut,
                            modifier = Modifier.testTag("sign_out_menu_item")
                        )
                    }
                }

                Spacer(Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.header_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            onClick = onCountdownClick,
                            shape = RoundedCornerShape(999.dp),
                            color = extras.amberAccent.copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.45f)),
                            modifier = Modifier.testTag("countdown_badge_button")
                        ) {
                            Text(
                                text = "${daysToTarget}d to $countdownTitle",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.amberAccent,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Text(
                        text = clockText,
                        style = MaterialTheme.typography.labelMedium,
                        color = extras.mutedText,
                        maxLines = 1
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Surface(
                    onClick = onToggleDayMode,
                    shape = RoundedCornerShape(10.dp),
                    color = extras.cyanAccent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.4f)),
                    modifier = Modifier.testTag("day_mode_toggle_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = null,
                            tint = extras.cyanAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (dayMode == "sunday") "Sun Mock" else "Weekday",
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
                    onClick = onOpenAppearance,
                    modifier = Modifier.testTag("open_wallpaper_picker_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Wallpaper,
                        contentDescription = "Wallpapers and Theme",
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
    val extras = LocalAspectColors.current

    Surface(
        color = extras.barSurface,
        border = BorderStroke(0.5.dp, extras.barBorder)
    ) {
        NavigationBar(
            containerColor = Color.Transparent,
            modifier = Modifier.navigationBarsPadding()
        ) {
            val items = listOf(
                Triple(AppTab.SCHEDULE, Icons.Default.Schedule, R.string.nav_schedule),
                Triple(AppTab.TIMER, Icons.Default.Timer, R.string.nav_timer),
                Triple(AppTab.SHIELD, Icons.Default.Shield, R.string.nav_shield),
                Triple(AppTab.SCRATCH, Icons.Default.Brush, R.string.nav_scratch),
                Triple(AppTab.STREAK, Icons.Default.LocalFireDepartment, R.string.nav_streak)
            )
            items.forEach { (tab, icon, labelRes) ->
                val selected = selectedTab == tab
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelectTab(tab) },
                    icon = {
                        Icon(
                            imageVector = icon,
                            contentDescription = stringResource(labelRes)
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = extras.cyanAccent,
                        selectedTextColor = extras.cyanAccent,
                        indicatorColor = extras.cyanAccent.copy(alpha = 0.18f),
                        unselectedIconColor = extras.mutedText,
                        unselectedTextColor = extras.mutedText
                    ),
                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                )
            }
        }
    }
}
