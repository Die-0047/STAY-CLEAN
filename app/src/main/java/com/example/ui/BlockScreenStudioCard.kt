package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BUILT_IN_WALLPAPERS
import com.example.shield.ANTI_AUTOPILOT_HEADLINES
import com.example.shield.BLOCK_SCREEN_ICONS
import com.example.shield.BLOCK_SCREEN_PALETTES
import com.example.shield.InstalledAppInfo
import com.example.shield.OverlayBackgroundStore
import com.example.shield.PauseType
import com.example.shield.PerAppBlockStyle
import com.example.shield.ShieldConfig
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.PureWhite
import com.example.ui.theme.Slate950
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Block Screen Studio:
 * Unified customizer featuring a Live Interactive Preview Card, Paired Dual-Tone Swatches,
 * Minimalist Icon Picker, Change Text, Pause Duration, Pause Type, Random Appearance,
 * Future-Self Photo / Wallpaper background, Per-App Custom Block Screens, and smart friction toggles.
 */
@Composable
fun BlockScreenStudioCard(
    config: ShieldConfig,
    goalBadgeText: String,
    installedApps: List<InstalledAppInfo>,
    onSelectPalette: (String) -> Unit,
    onSelectIcon: (String) -> Unit,
    onSetHeadline: (String) -> Unit,
    onSetPauseDuration: (Int) -> Unit,
    onSetPauseType: (String) -> Unit,
    onSetRandomAppearance: (Boolean) -> Unit,
    onSetShowGoalBadge: (Boolean) -> Unit,
    onSetEscalatingFriction: (Boolean) -> Unit,
    onSetHoldToContinue: (Boolean) -> Unit,
    onSetAutoContextStyling: (Boolean) -> Unit,
    onSetFloatingRealityPill: (Boolean) -> Unit,
    onSavePerAppStyle: (PerAppBlockStyle) -> Unit,
    onRemovePerAppStyle: (String) -> Unit,
    onSaveCustomOverlayImage: (Uri) -> Unit,
    onSelectWallpaperOverlayBg: (String) -> Unit,
    onResetOverlayBackground: () -> Unit,
    onTestLiveOverlay: () -> Unit
) {
    val context = LocalContext.current
    val extras = LocalAspectColors.current
    val activePalette = config.activeBlockPalette()
    val activeIcon = BLOCK_SCREEN_ICONS.firstOrNull { it.key == config.blockIconKey } ?: BLOCK_SCREEN_ICONS[2]
    val activePauseType = config.activePauseType()

    var showTextDialog by remember { mutableStateOf(false) }
    var showDurationDialog by remember { mutableStateOf(false) }
    var showPauseTypeDialog by remember { mutableStateOf(false) }
    var showPerAppDialog by remember { mutableStateOf(false) }
    var showFuturePhotoSection by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) onSaveCustomOverlayImage(uri)
    }

    var previewBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(config.overlayBackgroundMode, config.customOverlayImageVersion) {
        val decoded = withContext(Dispatchers.IO) {
            OverlayBackgroundStore.decodePreviewThumbnail(
                context = context,
                mode = config.overlayBackgroundMode,
                reqWidth = 480,
                reqHeight = 360
            )
        }
        previewBitmap = decoded?.asImageBitmap()
    }

    val usePhotoOnPreview = previewBitmap != null &&
        config.overlayBackgroundMode != OverlayBackgroundStore.MODE_DEFAULT_MINT

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("block_screen_studio_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Block Screen Studio",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Live preview of your intercept card, pause style & anti-autopilot friction",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText
                    )
                }
                TextButton(
                    onClick = onTestLiveOverlay,
                    modifier = Modifier.testTag("studio_test_overlay_btn")
                ) {
                    Text("Test Live", color = extras.cyanAccent, fontWeight = FontWeight.Bold)
                }
            }

            // 1. LIVE INTERACTIVE PREVIEW CARD
            val cardSurfaceColor = Color(activePalette.cardBgHex)
            val cardTitleColor = if (usePhotoOnPreview) PureWhite else Color(activePalette.titleHex)
            val cardAccentColor = if (usePhotoOnPreview) Color(0xFF22D3EE) else Color(activePalette.accentHex)
            val btnBgColor = if (usePhotoOnPreview) Color(0xFF09090B) else Color(activePalette.buttonBgHex)
            val btnTxtColor = if (usePhotoOnPreview) PureWhite else Color(activePalette.buttonTextHex)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(cardSurfaceColor)
                    .border(
                        1.5.dp,
                        if (usePhotoOnPreview) extras.cyanAccent.copy(alpha = 0.5f) else cardAccentColor.copy(alpha = 0.35f),
                        RoundedCornerShape(24.dp)
                    )
                    .testTag("block_screen_live_preview")
            ) {
                if (usePhotoOnPreview && previewBitmap != null) {
                    Image(
                        bitmap = previewBitmap!!,
                        contentDescription = "Future-self motivation photo preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(Color(0x9E020617))
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 22.dp)
                ) {
                    if (config.showGoalCountdownBadge) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = cardAccentColor.copy(alpha = if (usePhotoOnPreview) 0.24f else 0.16f),
                            border = BorderStroke(1.dp, cardAccentColor.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = goalBadgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = cardTitleColor,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Text(
                        text = activeIcon.symbol,
                        fontSize = 42.sp,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = config.blockHeadline.ifBlank { "Let's get things done!" },
                        style = MaterialTheme.typography.titleLarge,
                        color = cardTitleColor,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = "${config.pauseDurationSeconds}s ${activePauseType.label}" +
                            if (config.randomizedPauseMode) " \u2022 Shuffled" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = cardTitleColor.copy(alpha = 0.72f)
                    )

                    Spacer(Modifier.height(2.dp))

                    Surface(
                        onClick = onTestLiveOverlay,
                        shape = RoundedCornerShape(16.dp),
                        color = btnBgColor,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Close app",
                            style = MaterialTheme.typography.labelLarge,
                            color = btnTxtColor,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 13.dp)
                        )
                    }
                }
            }

            // 2. COLOR — Paired Dual-Tone Swatches
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Color",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(BLOCK_SCREEN_PALETTES, key = { it.id }) { palette ->
                        val selected = config.blockPaletteId == palette.id
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .then(
                                    if (selected) {
                                        Modifier.border(2.5.dp, PureWhite, CircleShape)
                                    } else {
                                        Modifier.border(1.dp, extras.glassBorder, CircleShape)
                                    }
                                )
                                .padding(4.dp)
                                .clip(CircleShape)
                                .background(Color(palette.cardBgHex))
                                .clickable { onSelectPalette(palette.id) }
                                .testTag("block_palette_${palette.id}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(Color(palette.accentHex))
                            )
                        }
                    }
                }
            }

            // 3. ICON — Minimalist Symbol Picker
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Icon",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(BLOCK_SCREEN_ICONS, key = { it.key }) { item ->
                        val selected = config.blockIconKey == item.key
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) extras.cyanAccent.copy(alpha = 0.2f)
                                    else MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
                                )
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) PureWhite else extras.glassBorder,
                                    shape = CircleShape
                                )
                                .clickable { onSelectIcon(item.key) }
                                .testTag("block_icon_${item.key}")
                        ) {
                            Text(text = item.symbol, fontSize = 20.sp)
                        }
                    }
                }
            }

            HorizontalDivider(color = extras.glassBorder)

            // 4. OTHER — Sleek Action & Toggle Rows
            Text(
                text = "Other",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            StudioActionRow(
                icon = Icons.Default.TextFields,
                title = "Change text",
                valueText = config.blockHeadline.take(26),
                onClick = { showTextDialog = true },
                testTag = "studio_change_text_row"
            )

            StudioActionRow(
                icon = Icons.Default.Timer,
                title = "Set Pause duration",
                valueText = "${config.pauseDurationSeconds}s",
                onClick = { showDurationDialog = true },
                testTag = "studio_pause_duration_row"
            )

            StudioActionRow(
                icon = Icons.Default.FormatListBulleted,
                title = "Set Pause type",
                valueText = activePauseType.label,
                onClick = { showPauseTypeDialog = true },
                testTag = "studio_pause_type_row"
            )

            StudioActionRow(
                icon = Icons.Default.Apps,
                title = "Per-App Custom Block Screens",
                valueText = if (config.perAppStyles.isEmpty()) "Default" else "${config.perAppStyles.size} custom",
                onClick = { showPerAppDialog = true },
                testTag = "studio_per_app_row"
            )

            StudioActionRow(
                icon = Icons.Default.Image,
                title = "Future-Self Photo / Wallpaper",
                valueText = if (usePhotoOnPreview) "Active" else "Solid Card",
                onClick = { showFuturePhotoSection = !showFuturePhotoSection },
                testTag = "studio_future_photo_row"
            )

            if (showFuturePhotoSection) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, extras.glassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Text(
                            text = "Attach a dream score photo, handwritten goal, or choose one of your 4 wallpapers:",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = { photoPickerLauncher.launch(arrayOf("image/*")) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = extras.cyanAccent,
                                    contentColor = Slate950
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("choose_overlay_bg_button")
                            ) {
                                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Goal Photo")
                            }
                            OutlinedButton(
                                onClick = onResetOverlayBackground,
                                modifier = Modifier.testTag("reset_overlay_bg_button")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Card Only")
                            }
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val photoWallpapers = BUILT_IN_WALLPAPERS.filter { it.drawableRes != null }
                            items(photoWallpapers, key = { it.id }) { wp ->
                                val wpMode = OverlayBackgroundStore.wallpaperModeFor(wp.id)
                                val selected = config.overlayBackgroundMode == wpMode
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .width(64.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onSelectWallpaperOverlayBg(wp.id) }
                                        .testTag("overlay_wp_${wp.id}")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 64.dp, height = 74.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .border(
                                                width = if (selected) 2.dp else 1.dp,
                                                color = if (selected) extras.cyanAccent else extras.glassBorder,
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                    ) {
                                        wp.drawableRes?.let { res ->
                                            Image(
                                                painter = painterResource(res),
                                                contentDescription = wp.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = wp.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) extras.cyanAccent else extras.mutedText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = extras.glassBorder)

            StudioToggleRow(
                icon = Icons.Default.Shuffle,
                iconTint = extras.amberAccent,
                title = "Random appearance",
                subtitle = "Shuffles color, icon & message every open to beat banner-blindness",
                checked = config.randomizedPauseMode,
                onCheckedChange = onSetRandomAppearance,
                testTag = "randomized_pause_switch"
            )

            StudioToggleRow(
                icon = Icons.Default.Verified,
                iconTint = extras.cyanAccent,
                title = "Live Goal & Exam Badge",
                subtitle = "Shows exam countdown & daily habit streak right on the block card",
                checked = config.showGoalCountdownBadge,
                onCheckedChange = onSetShowGoalBadge,
                testTag = "show_goal_badge_switch"
            )

            StudioToggleRow(
                icon = Icons.Default.TrendingUp,
                iconTint = extras.roseAccent,
                title = "Escalating Friction Mode",
                subtitle = "3rd open = 15s red alert; 5th open = 25s + mandatory CBSE question",
                checked = config.escalatingFrictionEnabled,
                onCheckedChange = onSetEscalatingFriction,
                testTag = "escalating_friction_switch"
            )

            StudioToggleRow(
                icon = Icons.Default.TouchApp,
                iconTint = extras.amberAccent,
                title = "Hold-to-Continue (3s Friction)",
                subtitle = "\"Close app\" stays 1-tap while \"Continue\" requires holding 3 seconds",
                checked = config.holdToContinueEnabled,
                onCheckedChange = onSetHoldToContinue,
                testTag = "hold_to_continue_switch"
            )

            StudioToggleRow(
                icon = Icons.Default.Bedtime,
                iconTint = extras.cyanAccent,
                title = "Auto Night & Study Styling",
                subtitle = "Switches to ultra-dark Bedtime Moon after 11 PM & Study tone during study",
                checked = config.autoContextStylingEnabled,
                onCheckedChange = onSetAutoContextStyling,
                testTag = "auto_context_styling_switch"
            )

            StudioToggleRow(
                icon = Icons.Default.NotificationsActive,
                iconTint = extras.emeraldAccent,
                title = "Mid-Session Reality-Check Pill",
                subtitle = "Floating timer chip while inside unlocked apps with 1-tap \"Snap Back\"",
                checked = config.floatingRealityPillEnabled,
                onCheckedChange = onSetFloatingRealityPill,
                testTag = "floating_reality_pill_switch"
            )
        }
    }

    if (showTextDialog) {
        ChangeBlockTextDialog(
            currentText = config.blockHeadline,
            onDismiss = { showTextDialog = false },
            onSave = {
                onSetHeadline(it)
                showTextDialog = false
            }
        )
    }

    if (showDurationDialog) {
        PauseDurationPickerDialog(
            currentDuration = config.pauseDurationSeconds,
            onDismiss = { showDurationDialog = false },
            onSelect = {
                onSetPauseDuration(it)
                showDurationDialog = false
            }
        )
    }

    if (showPauseTypeDialog) {
        PauseTypePickerDialog(
            currentType = activePauseType,
            onDismiss = { showPauseTypeDialog = false },
            onSelect = {
                onSetPauseType(it.id)
                showPauseTypeDialog = false
            }
        )
    }

    if (showPerAppDialog) {
        PerAppBlockStylesDialog(
            installedApps = installedApps,
            guardedPackages = config.guardedAppPackages,
            perAppStyles = config.perAppStyles,
            onSaveStyle = onSavePerAppStyle,
            onRemoveStyle = onRemovePerAppStyle,
            onDismiss = { showPerAppDialog = false }
        )
    }
}

@Composable
private fun StudioActionRow(
    icon: ImageVector,
    title: String,
    valueText: String,
    onClick: () -> Unit,
    testTag: String
) {
    val extras = LocalAspectColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, extras.glassBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(extras.inputSurface)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = extras.cyanAccent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall,
                color = extras.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = extras.mutedText,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun StudioToggleRow(
    icon: ImageVector,
    iconTint: Color,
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
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconTint.copy(alpha = 0.14f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column {
                Text(text = title, style = MaterialTheme.typography.labelLarge)
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = extras.mutedText)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun ChangeBlockTextDialog(
    currentText: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var draft by remember { mutableStateOf(currentText) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Block Screen Text", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(80) },
                    label = { Text("Headline") },
                    singleLine = false,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Quick presets:", style = MaterialTheme.typography.labelMedium)
                ANTI_AUTOPILOT_HEADLINES.take(4).forEach { preset ->
                    Surface(
                        onClick = { draft = preset },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = preset,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(draft.trim().ifBlank { "Let's get things done!" }) }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun PauseDurationPickerDialog(
    currentDuration: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    val options = listOf(
        5 to "5 seconds (Quick breath)",
        10 to "10 seconds (Balanced default)",
        15 to "15 seconds (Deep friction)",
        20 to "20 seconds (Strict calm)"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set Pause Duration", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                options.forEach { (sec, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(sec) }
                            .padding(vertical = 4.dp)
                    ) {
                        RadioButton(selected = currentDuration == sec, onClick = { onSelect(sec) })
                        Text(text = label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun PauseTypePickerDialog(
    currentType: PauseType,
    onDismiss: () -> Unit,
    onSelect: (PauseType) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set Pause Type", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PauseType.entries.forEach { type ->
                    val selected = currentType == type
                    Surface(
                        onClick = { onSelect(type) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) LocalAspectColors.current.cyanAccent.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(
                            1.dp,
                            if (selected) LocalAspectColors.current.cyanAccent else LocalAspectColors.current.glassBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = type.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = type.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalAspectColors.current.mutedText
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun PerAppBlockStylesDialog(
    installedApps: List<InstalledAppInfo>,
    guardedPackages: Set<String>,
    perAppStyles: Map<String, PerAppBlockStyle>,
    onSaveStyle: (PerAppBlockStyle) -> Unit,
    onRemoveStyle: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val guardedApps = remember(installedApps, guardedPackages) {
        val fromInstalled = installedApps.filter { it.packageName in guardedPackages }
        if (fromInstalled.isNotEmpty()) fromInstalled else installedApps.take(12)
    }
    var selectedPkg by remember { mutableStateOf(guardedApps.firstOrNull()?.packageName ?: "") }
    val existing = perAppStyles[selectedPkg]
    var headline by remember(selectedPkg, existing) { mutableStateOf(existing?.headline ?: "") }
    var paletteId by remember(selectedPkg, existing) { mutableStateOf(existing?.paletteId ?: "coral_crimson") }
    var iconKey by remember(selectedPkg, existing) { mutableStateOf(existing?.iconKey ?: "rocket") }
    var pauseTypeId by remember(selectedPkg, existing) { mutableStateOf(existing?.pauseTypeId ?: PauseType.BREATHING_CURTAIN.id) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Per-App Custom Block Screens", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Give different apps distinct moods (e.g. calm study cue on YouTube, bold red alert on Instagram).",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalAspectColors.current.mutedText
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(guardedApps, key = { it.packageName }) { app ->
                        val active = app.packageName == selectedPkg
                        val hasCustom = app.packageName in perAppStyles
                        Surface(
                            onClick = { selectedPkg = app.packageName },
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) LocalAspectColors.current.cyanAccent else MaterialTheme.colorScheme.surfaceVariant,
                            border = if (hasCustom) BorderStroke(1.dp, LocalAspectColors.current.amberAccent) else null
                        ) {
                            Text(
                                text = app.label + if (hasCustom) " \u2605" else "",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) Slate950 else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                if (selectedPkg.isNotBlank()) {
                    OutlinedTextField(
                        value = headline,
                        onValueChange = { headline = it.take(70) },
                        label = { Text("App Headline (e.g. Lecture or distraction?)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(BLOCK_SCREEN_PALETTES, key = { it.id }) { pal ->
                            val sel = paletteId == pal.id
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .border(if (sel) 2.dp else 1.dp, if (sel) PureWhite else Color.Gray, CircleShape)
                                    .padding(3.dp)
                                    .clip(CircleShape)
                                    .background(Color(pal.cardBgHex))
                                    .clickable { paletteId = pal.id }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color(pal.accentHex))
                                )
                            }
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(BLOCK_SCREEN_ICONS, key = { it.key }) { ic ->
                            val sel = iconKey == ic.key
                            Surface(
                                onClick = { iconKey = ic.key },
                                shape = CircleShape,
                                color = if (sel) LocalAspectColors.current.cyanAccent.copy(alpha = 0.24f) else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(ic.symbol, fontSize = 16.sp)
                                }
                            }
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(PauseType.entries, key = { it.id }) { pt ->
                            val sel = pauseTypeId == pt.id
                            Surface(
                                onClick = { pauseTypeId = pt.id },
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) LocalAspectColors.current.cyanAccent else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = pt.label.substringBefore(" "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (sel) Slate950 else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    if (existing != null) {
                        TextButton(
                            onClick = { onRemoveStyle(selectedPkg) },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reset this app to default")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (selectedPkg.isNotBlank()) {
                        onSaveStyle(
                            PerAppBlockStyle(
                                packageName = selectedPkg,
                                headline = headline.trim(),
                                paletteId = paletteId,
                                iconKey = iconKey,
                                pauseTypeId = pauseTypeId
                            )
                        )
                    }
                },
                enabled = selectedPkg.isNotBlank()
            ) {
                Text("Save App Style")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}
