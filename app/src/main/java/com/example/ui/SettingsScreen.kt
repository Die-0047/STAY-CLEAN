package com.example.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.data.BUILT_IN_WALLPAPERS
import com.example.data.DevicePreferences
import com.example.shield.ShieldConfig
import com.example.shield.ShieldPermissionStatus
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950

@Composable
fun SettingsScreen(
    devicePrefs: DevicePreferences,
    shieldConfig: ShieldConfig = ShieldConfig(),
    lowDopamineDimmerEnabled: Boolean = false,
    permissions: ShieldPermissionStatus,
    accountDisplayName: String,
    accountEmail: String,
    scrollToPermissions: Boolean,
    onScrollToPermissionsConsumed: () -> Unit,
    onBack: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onSaveProfile: (displayName: String, bio: String, examTarget: String) -> Unit,
    onPickProfileAvatar: (Uri) -> Unit,
    onRemoveProfileAvatar: () -> Unit,
    onOpenAppearanceStudio: () -> Unit,
    onToggleLivingBackdrop: (Boolean) -> Unit = {},
    onToggleKeepAlive: (Boolean) -> Unit,
    onToggleAutoStartOnBoot: (Boolean) -> Unit,
    onToggleScheduleTransitionAlerts: (Boolean) -> Unit,
    onTestScheduleTransitionAlert: () -> Unit,
    onSetAutoBlockWithStudyAndTimer: (Boolean) -> Unit = {},
    onSetStrictStudyLock: (Boolean) -> Unit = {},
    onSetShortsAllBlocked: (Boolean) -> Unit = {},
    onSetBedtimeLock: (Boolean) -> Unit = {},
    onToggleLowDopamineDimmer: (Boolean) -> Unit = {},
    onSetSettingsTamperGuard: (Boolean) -> Unit = {},
    onSetSplitScreenGuard: (Boolean) -> Unit = {},
    onSetSilenceNotifications: (Boolean) -> Unit = {},
    onEnablePermanentAdultBlock: () -> Unit = {},
    onRequestTurnOffAll: () -> Unit = {},
    onTurnBackOnAll: () -> Unit = {},
    onOpenKhuseeHub: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val extras = LocalAspectColors.current
    val listState = rememberLazyListState()
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    // Always re-check system permissions when user returns from Android Settings
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onRefreshPermissions()
    }

    LaunchedEffect(scrollToPermissions) {
        if (scrollToPermissions) {
            listState.animateScrollToItem(index = 2)
            onScrollToPermissionsConsumed()
        }
    }

    // Zero-permission Android Photo Picker for Profile Avatar (Google Play policy compliant)
    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickProfileAvatar(uri)
        }
    }

    // Runtime permission launchers for Notifications (Android 13+) & Camera
    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onRefreshPermissions()
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onRefreshPermissions()
    }

    val openAppDetailsSettings = {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            )
        }
        Unit
    }

    val openOverlaySettings = {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            )
        }
        Unit
    }

    val openUsageSettings = {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
        Unit
    }

    val openAccessibilitySettings = {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
        Unit
    }

    val openNotificationListenerSettings = {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
        Unit
    }

    val openAppNotificationSettings = {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}")
            )
        }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        runCatching { context.startActivity(intent) }
        Unit
    }

    val openBatterySettings = {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        } else {
            Intent(Settings.ACTION_SETTINGS)
        }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        runCatching { context.startActivity(intent) }
        Unit
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            Surface(
                color = extras.barSurface,
                border = BorderStroke(0.5.dp, extras.barBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to workspace",
                            tint = extras.cyanAccent
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Column {
                        Text(
                            text = "Settings",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Profile, Held Back Blocker, Permissions & Preferences",
                            style = MaterialTheme.typography.labelMedium,
                            color = extras.mutedText
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            ) {
                // SECTION 1: PROFILE
                item(key = "settings_profile") {
                    SettingsProfileSection(
                        devicePrefs = devicePrefs,
                        fallbackAccountName = accountDisplayName,
                        onPickAvatar = {
                            avatarPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onRemoveAvatar = onRemoveProfileAvatar,
                        onSaveProfile = onSaveProfile
                    )
                }

                // SECTION 2: KHUSEE (ANTI-TIME-WASTE & BLOCKING HUB)
                item(key = "settings_khusee") {
                    SettingsKhuseeSection(
                        shieldConfig = shieldConfig,
                        lowDopamineDimmerEnabled = lowDopamineDimmerEnabled,
                        onSetAutoBlockWithStudyAndTimer = onSetAutoBlockWithStudyAndTimer,
                        onSetStrictStudyLock = onSetStrictStudyLock,
                        onSetShortsAllBlocked = onSetShortsAllBlocked,
                        onSetBedtimeLock = onSetBedtimeLock,
                        onToggleLowDopamineDimmer = onToggleLowDopamineDimmer,
                        onSetSettingsTamperGuard = onSetSettingsTamperGuard,
                        onSetSplitScreenGuard = onSetSplitScreenGuard,
                        onSetSilenceNotifications = onSetSilenceNotifications,
                        onEnablePermanentAdultBlock = onEnablePermanentAdultBlock,
                        onRequestTurnOffAll = onRequestTurnOffAll,
                        onTurnBackOnAll = onTurnBackOnAll,
                        onOpenKhuseeHub = onOpenKhuseeHub
                    )
                }

                // SECTION 3: KHUSEE & APP PERMISSIONS
                item(key = "settings_permissions") {
                    SettingsPermissionsSection(
                        permissions = permissions,
                        onRequestAccessibility = { showAccessibilityDisclosure = true },
                        onRequestOverlay = openOverlaySettings,
                        onRequestUsageAccess = openUsageSettings,
                        onRequestNotifications = {
                            if (!permissions.notificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                openAppNotificationSettings()
                            }
                        },
                        onRequestNotificationSilencer = openNotificationListenerSettings,
                        onRequestCamera = {
                            if (!permissions.cameraGranted) {
                                cameraPermLauncher.launch(Manifest.permission.CAMERA)
                            } else {
                                openAppDetailsSettings()
                            }
                        },
                        onRequestBattery = openBatterySettings
                    )
                }

                // SECTION 3: APPEARANCE & THEMES
                item(key = "settings_appearance") {
                    SettingsAppearanceSection(
                        devicePrefs = devicePrefs,
                        onOpenAppearanceStudio = onOpenAppearanceStudio,
                        onToggleLivingBackdrop = onToggleLivingBackdrop
                    )
                }

                // SECTION 4: BACKGROUND & RELIABILITY
                item(key = "settings_background") {
                    BackgroundProtectionCard(
                        keepAliveEnabled = devicePrefs.keepAliveEnabled,
                        autoStartOnBootEnabled = devicePrefs.autoStartOnBootEnabled,
                        scheduleTransitionAlertsEnabled = devicePrefs.scheduleTransitionAlertsEnabled,
                        onToggleKeepAlive = onToggleKeepAlive,
                        onToggleAutoStartOnBoot = onToggleAutoStartOnBoot,
                        onToggleScheduleTransitionAlerts = onToggleScheduleTransitionAlerts,
                        onTestScheduleTransitionAlert = onTestScheduleTransitionAlert,
                        showBatteryRow = false
                    )
                }

                // SECTION 5: ACCOUNT & SIGN OUT
                item(key = "settings_account") {
                    SettingsAccountSection(
                        accountDisplayName = accountDisplayName,
                        accountEmail = accountEmail,
                        onSignOut = onSignOut
                    )
                }
            }
        }
    }

    if (showAccessibilityDisclosure) {
        AccessibilityPrivacyDisclosureDialog(
            isAlreadyEnabled = permissions.accessibilityEnabled,
            onDismiss = { showAccessibilityDisclosure = false },
            onOpenSettings = {
                showAccessibilityDisclosure = false
                openAccessibilitySettings()
            }
        )
    }
}

@Composable
private fun SettingsProfileSection(
    devicePrefs: DevicePreferences,
    fallbackAccountName: String,
    onPickAvatar: () -> Unit,
    onRemoveAvatar: () -> Unit,
    onSaveProfile: (displayName: String, bio: String, examTarget: String) -> Unit
) {
    val extras = LocalAspectColors.current
    val initialName = devicePrefs.profileDisplayName.ifBlank { fallbackAccountName }

    var nameInput by remember(devicePrefs.profileDisplayName, fallbackAccountName) {
        mutableStateOf(initialName)
    }
    var bioInput by remember(devicePrefs.profileBio) {
        mutableStateOf(devicePrefs.profileBio)
    }
    var targetInput by remember(devicePrefs.profileExamTarget) {
        mutableStateOf(devicePrefs.profileExamTarget)
    }

    val isDirty = nameInput.trim() != initialName.trim() ||
        bioInput.trim() != devicePrefs.profileBio.trim() ||
        targetInput.trim() != devicePrefs.profileExamTarget.trim()

    GlassCard(
        activeGlow = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_profile_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = extras.cyanAccent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Profile",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            // Avatar + quick actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ProfileAvatarCircle(
                    avatarVersionMs = devicePrefs.profileAvatarUpdatedAtMs,
                    displayName = nameInput.ifBlank { fallbackAccountName },
                    size = 82.dp,
                    showEditBadge = true,
                    onClick = onPickAvatar,
                    modifier = Modifier.testTag("settings_avatar_button")
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = nameInput.ifBlank { "Student" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (bioInput.isNotBlank()) {
                        Text(
                            text = bioInput,
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onPickAvatar,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.55f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("settings_change_avatar_button")
                        ) {
                            Text(
                                text = if (devicePrefs.profileAvatarUpdatedAtMs > 0L) "Change Photo" else "Upload Photo",
                                style = MaterialTheme.typography.labelMedium,
                                color = extras.cyanAccent
                            )
                        }
                        if (devicePrefs.profileAvatarUpdatedAtMs > 0L) {
                            TextButton(
                                onClick = onRemoveAvatar,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("settings_avatar_reset_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Reset avatar",
                                    tint = extras.mutedText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Reset",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = extras.mutedText
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it.take(40) },
                label = { Text("Display Name") },
                placeholder = { Text("Your name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_display_name_input")
            )

            OutlinedTextField(
                value = bioInput,
                onValueChange = { bioInput = it.take(100) },
                label = { Text("Bio / Subtitle (Optional)") },
                placeholder = { Text("e.g. Staying consistent one study block at a time") },
                maxLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_bio_input")
            )

            OutlinedTextField(
                value = targetInput,
                onValueChange = { targetInput = it.take(60) },
                label = { Text("Exam / Study Target") },
                placeholder = { Text("e.g. CBSE Class 10 Boards • 98% Target") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_exam_target_input")
            )

            Button(
                onClick = { onSaveProfile(nameInput, bioInput, targetInput) },
                enabled = isDirty,
                colors = ButtonDefaults.buttonColors(
                    containerColor = extras.cyanAccent,
                    contentColor = Slate950
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_save_profile_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isDirty) "Save Profile" else "Profile Saved Locally",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun SettingsPermissionsSection(
    permissions: ShieldPermissionStatus,
    onRequestAccessibility: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestUsageAccess: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestNotificationSilencer: () -> Unit,
    onRequestCamera: () -> Unit,
    onRequestBattery: () -> Unit
) {
    val extras = LocalAspectColors.current

    val grantedCount = listOf(
        permissions.accessibilityEnabled,
        permissions.overlayEnabled,
        permissions.usageAccessGranted,
        permissions.notificationsGranted,
        permissions.notificationListenerEnabled,
        permissions.cameraGranted,
        permissions.batteryOptimizationIgnored
    ).count { it }

    val allReady = grantedCount == 7

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_permissions_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = if (allReady) extras.emeraldAccent else extras.amberAccent,
                        modifier = Modifier.size(21.dp)
                    )
                    Column {
                        Text(
                            text = "Held Back & App Permissions",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "System permissions powering Held Back blocking & reminders",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (allReady) extras.emeraldAccent.copy(alpha = 0.16f) else extras.amberAccent.copy(alpha = 0.16f),
                    border = BorderStroke(
                        1.dp,
                        if (allReady) extras.emeraldAccent.copy(alpha = 0.45f) else extras.amberAccent.copy(alpha = 0.45f)
                    )
                ) {
                    Text(
                        text = "$grantedCount / 7 Granted",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (allReady) extras.emeraldAccent else extras.amberAccent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            PermissionControlRow(
                icon = Icons.Default.AccessibilityNew,
                name = "Accessibility Service",
                description = "Detects distracting apps, Shorts/Reels, browser URLs, split-screen windows, and Settings tampering.",
                granted = permissions.accessibilityEnabled,
                onAction = onRequestAccessibility,
                testTag = "perm_accessibility_button"
            )
            HorizontalDivider(color = extras.glassBorder)

            PermissionControlRow(
                icon = Icons.Default.Layers,
                name = "Display Over Other Apps",
                description = "Renders instant unskippable Focus Shield Hard-Lock and mindful breathing overlays.",
                granted = permissions.overlayEnabled,
                onAction = onRequestOverlay,
                testTag = "perm_overlay_button"
            )
            HorizontalDivider(color = extras.glassBorder)

            PermissionControlRow(
                icon = Icons.Default.QueryStats,
                name = "Usage Access",
                description = "Measures today's foreground screen time and enforces Daily App Limits.",
                granted = permissions.usageAccessGranted,
                onAction = onRequestUsageAccess,
                testTag = "perm_usage_button"
            )
            HorizontalDivider(color = extras.glassBorder)

            PermissionControlRow(
                icon = Icons.Default.Notifications,
                name = "Notifications",
                description = "Delivers Focus Timer alerts, schedule transitions, and daily habit reminders.",
                granted = permissions.notificationsGranted,
                onAction = onRequestNotifications,
                testTag = "perm_notifications_button"
            )
            HorizontalDivider(color = extras.glassBorder)

            PermissionControlRow(
                icon = Icons.Default.NotificationsOff,
                name = "Notification Access (Focus Silencer)",
                description = "Mutes distracting notifications locally during Focus, Whitelist Sanctuary, and Bedtime.",
                granted = permissions.notificationListenerEnabled,
                onAction = onRequestNotificationSilencer,
                testTag = "perm_notif_listener_button"
            )
            HorizontalDivider(color = extras.glassBorder)

            PermissionControlRow(
                icon = Icons.Default.CameraAlt,
                name = "Camera",
                description = "Captures private Study Stamp desk photos, AI Mistake Notebook snaps, and Answer-Sheet grading.",
                granted = permissions.cameraGranted,
                onAction = onRequestCamera,
                testTag = "perm_camera_button"
            )
            HorizontalDivider(color = extras.glassBorder)

            PermissionControlRow(
                icon = Icons.Default.BatteryChargingFull,
                name = "Unrestricted Battery",
                description = "Prevents Android from pausing background timers, streaks, and Focus Shield during deep sleep.",
                granted = permissions.batteryOptimizationIgnored,
                onAction = onRequestBattery,
                testTag = "perm_battery_button"
            )
            HorizontalDivider(color = extras.glassBorder)

            // Zero-permission Photo & File Picker status row (Play Policy compliant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = null,
                        tint = extras.emeraldAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Photos & Audio Files",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Uses Android's zero-permission System Photo & File Picker for avatars, wallpapers, stamps, and sounds.",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.mutedText
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = extras.emeraldAccent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = "Ready",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.emeraldAccent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = extras.emeraldAccent.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.30f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = extras.emeraldAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "100% On-Device Privacy: Shield monitoring, usage stats, and notification silencing never leave your device.",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.emeraldAccent
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionControlRow(
    icon: ImageVector,
    name: String,
    description: String,
    granted: Boolean,
    onAction: () -> Unit,
    testTag: String
) {
    val extras = LocalAspectColors.current
    val statusColor = if (granted) extras.emeraldAccent else extras.amberAccent

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = statusColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = if (granted) "Granted" else "Not Granted",
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = description,
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.mutedText
                )
            }
        }

        if (granted) {
            OutlinedButton(
                onClick = onAction,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.45f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.testTag(testTag)
            ) {
                Text(
                    text = "Manage",
                    style = MaterialTheme.typography.labelMedium,
                    color = extras.emeraldAccent
                )
            }
        } else {
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(
                    containerColor = extras.amberAccent,
                    contentColor = Slate950
                ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier.testTag(testTag)
            ) {
                Text(
                    text = "Grant",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun SettingsAppearanceSection(
    devicePrefs: DevicePreferences,
    onOpenAppearanceStudio: () -> Unit,
    onToggleLivingBackdrop: (Boolean) -> Unit
) {
    val extras = LocalAspectColors.current
    val activeTheme = devicePrefs.activeTheme()
    val activeWallpaperTitle = devicePrefs.activeCustomWallpaper()?.title
        ?: BUILT_IN_WALLPAPERS.firstOrNull { it.id == devicePrefs.selectedWallpaperId }?.title
        ?: "Custom Wallpaper"

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_appearance_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Palette,
                    contentDescription = null,
                    tint = extras.cyanAccent,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Appearance & Themes",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Theme: ${activeTheme.name} \u2022 Wallpaper: $activeWallpaperTitle",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(color = extras.glassBorder)

            // Living Ambient Desk Backdrop (On / Static) toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp)
                ) {
                    Text(
                        text = "Living Desk Backdrop (${if (devicePrefs.livingBackdropEnabled) "On" else "Static"})",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Drifting desk dust motes, deep-study rain, and bedtime starlight. Auto-pauses in Power Saver.",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.mutedText
                    )
                }
                androidx.compose.material3.Switch(
                    checked = devicePrefs.livingBackdropEnabled,
                    onCheckedChange = onToggleLivingBackdrop,
                    colors = androidx.compose.material3.SwitchDefaults.colors(
                        checkedTrackColor = extras.cyanAccent
                    ),
                    modifier = Modifier.testTag("settings_living_backdrop_switch")
                )
            }

            OutlinedButton(
                onClick = onOpenAppearanceStudio,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_open_appearance_button")
            ) {
                Text(
                    text = "Open Theme & Wallpaper Studio",
                    color = extras.cyanAccent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun SettingsAccountSection(
    accountDisplayName: String,
    accountEmail: String,
    onSignOut: () -> Unit
) {
    val extras = LocalAspectColors.current

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_account_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountCircle,
                        contentDescription = null,
                        tint = extras.cyanAccent,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Account & Cloud Sync",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = accountEmail.ifBlank { accountDisplayName },
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = extras.emeraldAccent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = "Synced",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.emeraldAccent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, extras.roseAccent.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_sign_out_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = null,
                    tint = extras.roseAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Sign Out",
                    color = extras.roseAccent,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun SettingsKhuseeSection(
    shieldConfig: ShieldConfig,
    lowDopamineDimmerEnabled: Boolean,
    onSetAutoBlockWithStudyAndTimer: (Boolean) -> Unit,
    onSetStrictStudyLock: (Boolean) -> Unit,
    onSetShortsAllBlocked: (Boolean) -> Unit,
    onSetBedtimeLock: (Boolean) -> Unit,
    onToggleLowDopamineDimmer: (Boolean) -> Unit,
    onSetSettingsTamperGuard: (Boolean) -> Unit,
    onSetSplitScreenGuard: (Boolean) -> Unit,
    onSetSilenceNotifications: (Boolean) -> Unit,
    onEnablePermanentAdultBlock: () -> Unit,
    onRequestTurnOffAll: () -> Unit,
    onTurnBackOnAll: () -> Unit,
    onOpenKhuseeHub: () -> Unit
) {
    val extras = LocalAspectColors.current
    var showConfirmAdultLock by remember { mutableStateOf(false) }
    val allShortsBlocked = shieldConfig.blockYoutubeShorts ||
        shieldConfig.blockInstagramReels ||
        shieldConfig.blockFacebookReels ||
        shieldConfig.blockSnapchatSpotlight

    val activeGuardsCount = listOf(
        shieldConfig.autoBlockWithStudyAndTimer,
        shieldConfig.strictStudyLockEnabled,
        allShortsBlocked,
        shieldConfig.bedtimeLockEnabled,
        lowDopamineDimmerEnabled,
        shieldConfig.settingsTamperGuardEnabled,
        shieldConfig.splitScreenGuardEnabled,
        shieldConfig.silenceNotificationsDuringFocus,
        shieldConfig.permanentAdultBlockEnabled
    ).count { it }

    GlassCard(
        activeGlow = !shieldConfig.masterAppDisabled && activeGuardsCount >= 4,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_khusee_section")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = if (shieldConfig.masterAppDisabled) extras.roseAccent else extras.emeraldAccent,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Held Back",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "All distraction blocking & anti-time-waste protections",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (shieldConfig.masterAppDisabled) extras.roseAccent.copy(alpha = 0.16f) else extras.emeraldAccent.copy(alpha = 0.16f),
                    border = BorderStroke(
                        1.dp,
                        if (shieldConfig.masterAppDisabled) extras.roseAccent.copy(alpha = 0.45f) else extras.emeraldAccent.copy(alpha = 0.45f)
                    )
                ) {
                    Text(
                        text = if (shieldConfig.masterAppDisabled) "ALL OFF" else "$activeGuardsCount / 9 ON",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (shieldConfig.masterAppDisabled) extras.roseAccent else extras.emeraldAccent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            MasterAppPowerSwitchCard(
                masterAppDisabled = shieldConfig.masterAppDisabled,
                lastOffReason = shieldConfig.masterOffReason,
                onRequestTurnOff = onRequestTurnOffAll,
                onTurnBackOn = onTurnBackOnAll
            )

            HorizontalDivider(color = extras.glassBorder)

            KhuseeToggleRow(
                title = "Auto-Block During Study & Timer",
                subtitle = "Automatically lock distracting apps during scheduled Study/No-Screen blocks and Focus sessions.",
                checked = shieldConfig.autoBlockWithStudyAndTimer,
                onCheckedChange = onSetAutoBlockWithStudyAndTimer,
                testTag = "khusee_autoblock_switch"
            )
            HorizontalDivider(color = extras.glassBorder)

            KhuseeToggleRow(
                title = "Strict Study Lock (No Bypass)",
                subtitle = "Prevents skipping or pausing blocks while an active study session is running.",
                checked = shieldConfig.strictStudyLockEnabled,
                onCheckedChange = onSetStrictStudyLock,
                testTag = "khusee_strict_lock_switch"
            )
            HorizontalDivider(color = extras.glassBorder)

            KhuseeToggleRow(
                title = "Shorts & Reels Guard",
                subtitle = "Blocks infinite short-form doomscrolling across YouTube Shorts, Instagram Reels, Facebook, and Snapchat.",
                checked = allShortsBlocked,
                onCheckedChange = onSetShortsAllBlocked,
                testTag = "khusee_shorts_guard_switch"
            )
            HorizontalDivider(color = extras.glassBorder)

            KhuseeToggleRow(
                title = "Bedtime Lock (${shieldConfig.bedtimeStartHHmm}–${shieldConfig.bedtimeEndHHmm})",
                subtitle = "Locks entertainment apps automatically overnight to protect sleep and early wakeups.",
                checked = shieldConfig.bedtimeLockEnabled,
                onCheckedChange = onSetBedtimeLock,
                testTag = "khusee_bedtime_lock_switch"
            )
            HorizontalDivider(color = extras.glassBorder)

            KhuseeToggleRow(
                title = "Low-Dopamine Bedtime Dimmer",
                subtitle = "Applies a calm warm amber screen tint at night so the phone feels less stimulating.",
                checked = lowDopamineDimmerEnabled,
                onCheckedChange = onToggleLowDopamineDimmer,
                testTag = "khusee_bedtime_dimmer_switch"
            )
            HorizontalDivider(color = extras.glassBorder)

            KhuseeToggleRow(
                title = "Settings Tamper Guard",
                subtitle = "Blocks force-stop or disabling Held Back Accessibility while a study lock is active.",
                checked = shieldConfig.settingsTamperGuardEnabled,
                onCheckedChange = onSetSettingsTamperGuard,
                testTag = "khusee_tamper_guard_switch"
            )
            HorizontalDivider(color = extras.glassBorder)

            KhuseeToggleRow(
                title = "Split-Screen Bypass Guard",
                subtitle = "Prevents opening blocked apps in floating or split-screen windows.",
                checked = shieldConfig.splitScreenGuardEnabled,
                onCheckedChange = onSetSplitScreenGuard,
                testTag = "khusee_split_screen_guard_switch"
            )
            HorizontalDivider(color = extras.glassBorder)

            KhuseeToggleRow(
                title = "Silence Distracting Notifications",
                subtitle = "Holds non-study notifications locally during Focus sessions and saves a digest for later.",
                checked = shieldConfig.silenceNotificationsDuringFocus,
                onCheckedChange = onSetSilenceNotifications,
                testTag = "khusee_silence_notifs_switch"
            )
            HorizontalDivider(color = extras.glassBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp)
                ) {
                    Text(
                        text = "Permanent Adult Web Shield (18+)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (shieldConfig.permanentAdultBlockEnabled) {
                            "Locked permanently across all browsers. Open Held Back Studio to permanently lock any topic or website."
                        } else {
                            "Permanently blocks adult websites & searches across all browsers (cannot be disabled once locked)."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.mutedText
                    )
                }
                if (shieldConfig.permanentAdultBlockEnabled) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = extras.emeraldAccent.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "LOCKED",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.emeraldAccent,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    Button(
                        onClick = { showConfirmAdultLock = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.roseAccent,
                            contentColor = Slate950
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("settings_khusee_lock_adult_button")
                    ) {
                        Text("Lock", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Button(
                onClick = onOpenKhuseeHub,
                colors = ButtonDefaults.buttonColors(
                    containerColor = extras.emeraldAccent,
                    contentColor = Slate950
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_open_khusee_hub_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Open Held Back Blocking Studio",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    if (showConfirmAdultLock) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showConfirmAdultLock = false },
            title = { Text("Lock Adult Content Permanently?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Held Back will permanently block adult websites and 18+ searches across all supported browsers. Once locked, this protection cannot be turned off."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmAdultLock = false
                        onEnablePermanentAdultBlock()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extras.roseAccent,
                        contentColor = Slate950
                    )
                ) {
                    Text("Lock Permanently", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmAdultLock = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun KhuseeToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val extras = LocalAspectColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = extras.mutedText
            )
        }
        androidx.compose.material3.Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedTrackColor = extras.emeraldAccent
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
