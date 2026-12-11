package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BUILT_IN_WALLPAPERS
import com.example.data.CustomThemePreset
import com.example.data.CustomWallpaperItem
import com.example.data.CustomWallpaperStore
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.PureWhite
import com.example.ui.theme.Slate950
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

private val THEME_SWATCH_COLORS = listOf(
    0xFF22D3EEL, // Cyan
    0xFF38BDF8L, // Sky
    0xFF10B981L, // Emerald
    0xFF34D399L, // Mint
    0xFFFBBF24L, // Amber
    0xFFF97316L, // Orange
    0xFFFB7185L, // Rose
    0xFFEC4899L, // Pink
    0xFFA78BFAL, // Violet
    0xFF818CF8L, // Indigo
    0xFF2DD4BFL, // Teal
    0xFFA3E635L  // Lime
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearancePickerSheet(
    isDark: Boolean,
    selectedWallpaperId: String,
    scrimAlpha: Float,
    customWallpapers: List<CustomWallpaperItem>,
    selectedThemeId: String,
    allThemes: List<CustomThemePreset>,
    circadianAutoThemeEnabled: Boolean = false,
    onToggleCircadianAutoTheme: (Boolean) -> Unit = {},
    onToggleThemeMode: () -> Unit,
    onSelectWallpaper: (String) -> Unit,
    onUploadWallpaper: (Uri) -> Unit,
    onDeleteCustomWallpaper: (String) -> Unit,
    onMatchThemeToWallpaper: (CustomWallpaperItem) -> Unit,
    onScrimChange: (Float) -> Unit,
    onSelectTheme: (String) -> Unit,
    onSaveCustomTheme: (CustomThemePreset) -> Unit,
    onDeleteCustomTheme: (String) -> Unit,
    onImportThemeJson: (Uri) -> Unit,
    onExportThemeJson: (CustomThemePreset, Uri) -> Unit,
    onDismiss: () -> Unit
) {
    val extras = LocalAspectColors.current
    val scrollState = rememberScrollState()
    var showCreateThemeDialog by remember { mutableStateOf(false) }
    var themePendingExport by remember { mutableStateOf<CustomThemePreset?>(null) }

    // Zero-permission Android Photo Picker for uploading custom wallpapers
    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onUploadWallpaper(uri)
        }
    }

    // Zero-permission SAF Document Picker for uploading custom .json theme files
    val themeImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportThemeJson(uri)
        }
    }

    // Zero-permission SAF Document Creator for exporting a custom theme to share/back up
    val themeExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        val pending = themePendingExport
        themePendingExport = null
        if (uri != null && pending != null) {
            onExportThemeJson(pending, uri)
        }
    }

    val activeCustomWallpaper = customWallpapers.firstOrNull { it.id == selectedWallpaperId }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header + Dark/Light Mode Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Wallpaper,
                        contentDescription = null,
                        tint = extras.cyanAccent
                    )
                    Text(
                        text = "Wallpapers & Theme",
                        style = MaterialTheme.typography.titleLarge
                    )
                }

                OutlinedButton(
                    onClick = onToggleThemeMode,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("sheet_theme_toggle_button")
                ) {
                    Icon(
                        imageVector = if (isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isDark) "Light Mode" else "Dark Mode")
                }
            }

            // Section 1: Upload & Select Wallpaper
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            wallpaperPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.cyanAccent,
                            contentColor = Slate950
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("upload_custom_wallpaper_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddPhotoAlternate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Upload Wallpaper", style = MaterialTheme.typography.labelLarge)
                    }

                    if (activeCustomWallpaper != null) {
                        OutlinedButton(
                            onClick = { onMatchThemeToWallpaper(activeCustomWallpaper) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.6f)),
                            modifier = Modifier.testTag("match_theme_to_wallpaper_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = extras.amberAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Match Theme",
                                color = extras.amberAccent,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // User's uploaded custom wallpapers first
                    items(customWallpapers, key = { it.id }) { customWp ->
                        CustomWallpaperCard(
                            item = customWp,
                            isSelected = customWp.id == selectedWallpaperId,
                            onSelect = { onSelectWallpaper(customWp.id) },
                            onDelete = { onDeleteCustomWallpaper(customWp.id) }
                        )
                    }

                    // Built-in motivational wallpapers + Clean Theme
                    items(BUILT_IN_WALLPAPERS, key = { it.id }) { wp ->
                        val isSelected = wp.id == selectedWallpaperId
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(102.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelectWallpaper(wp.id) }
                                .testTag("wallpaper_option_${wp.id}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.68f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) extras.cyanAccent else extras.glassBorder,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .background(if (isDark) Slate950 else Color(0xFFE2E8F0)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (wp.drawableRes != null) {
                                    Image(
                                        painter = painterResource(wp.drawableRes),
                                        contentDescription = wp.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Text(
                                        text = if (isDark) "DARK" else "LIGHT",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = extras.cyanAccent
                                    )
                                }
                                if (isSelected) {
                                    SelectedCheckBadge(
                                        tint = extras.cyanAccent,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = wp.title,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (isSelected) extras.cyanAccent else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                if (selectedWallpaperId != "none") {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Background Dim Overlay (Clarity)",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = "${(scrimAlpha * 100).toInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = extras.cyanAccent
                            )
                        }
                        Slider(
                            value = scrimAlpha,
                            onValueChange = onScrimChange,
                            valueRange = 0.35f..0.88f,
                            colors = SliderDefaults.colors(
                                thumbColor = extras.cyanAccent,
                                activeTrackColor = extras.cyanAccent
                            ),
                            modifier = Modifier.testTag("wallpaper_scrim_slider")
                        )
                    }
                }
            }

            HorizontalDivider(color = extras.glassBorder)

            // Circadian Auto-Theme Card
            val currentPhase = remember { com.example.ui.theme.resolveCircadianPhase() }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (circadianAutoThemeEnabled) extras.amberAccent.copy(alpha = 0.14f) else extras.inputSurface,
                border = BorderStroke(
                    1.dp,
                    if (circadianAutoThemeEnabled) extras.amberAccent.copy(alpha = 0.55f) else extras.glassBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("circadian_auto_theme_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Circadian Auto-Theme",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (circadianAutoThemeEnabled) extras.amberAccent else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (circadianAutoThemeEnabled) {
                                "Active now: ${currentPhase.label} (${currentPhase.description})"
                            } else {
                                "Auto-shifts from Morning Sky \u2192 Afternoon Focus \u2192 6 PM Warm Amber \u2192 10 PM OLED Night"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }
                    Switch(
                        checked = circadianAutoThemeEnabled,
                        onCheckedChange = onToggleCircadianAutoTheme,
                        modifier = Modifier.testTag("circadian_auto_theme_switch")
                    )
                }
            }

            // Section 2: Theme Studio (Built-in + Create Custom + Upload .json Theme)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Palette,
                        contentDescription = null,
                        tint = extras.amberAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Color Theme Studio",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Choose a signature palette, build your own, or upload a .json theme file",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { showCreateThemeDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.amberAccent,
                            contentColor = Slate950
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("create_custom_theme_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ColorLens,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Create Theme", style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = {
                            themeImportLauncher.launch(arrayOf("application/json", "text/plain"))
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("upload_theme_json_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.UploadFile,
                            contentDescription = null,
                            tint = extras.cyanAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Upload Theme",
                            color = extras.cyanAccent,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(allThemes, key = { it.id }) { theme ->
                        val selected = theme.id == selectedThemeId
                        ThemeSwatchCard(
                            theme = theme,
                            selected = selected,
                            onSelect = { onSelectTheme(theme.id) },
                            onExport = {
                                themePendingExport = theme
                                val safeName = theme.name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
                                themeExportLauncher.launch("${safeName.ifBlank { "aspect_theme" }}.json")
                            },
                            onDelete = if (theme.custom) {
                                { onDeleteCustomTheme(theme.id) }
                            } else null
                        )
                    }
                }
            }
        }
    }

    if (showCreateThemeDialog) {
        CustomThemeBuilderDialog(
            onDismiss = { showCreateThemeDialog = false },
            onSave = { newTheme ->
                onSaveCustomTheme(newTheme)
                showCreateThemeDialog = false
            }
        )
    }
}

@Composable
private fun CustomWallpaperCard(
    item: CustomWallpaperItem,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val extras = LocalAspectColors.current
    var thumb by remember(item.fileName) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(item.fileName) {
        val decoded = withContext(Dispatchers.IO) {
            CustomWallpaperStore.loadThumbnail(context, item.fileName)
        }
        thumb = decoded?.asImageBitmap()
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(102.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onSelect() }
            .testTag("custom_wallpaper_${item.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f)
                .clip(RoundedCornerShape(14.dp))
                .border(
                    width = if (isSelected) 2.5.dp else 1.dp,
                    color = if (isSelected) extras.cyanAccent else extras.glassBorder,
                    shape = RoundedCornerShape(14.dp)
                )
                .background(Slate950),
            contentAlignment = Alignment.Center
        ) {
            val bmp = thumb
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = "PHOTO",
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.cyanAccent
                )
            }

            // Delete uploaded wallpaper badge
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(0xBB020617))
                    .clickable { onDelete() }
                    .testTag("delete_custom_wallpaper_${item.id}"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Delete ${item.title}",
                    tint = PureWhite,
                    modifier = Modifier.size(13.dp)
                )
            }

            if (isSelected) {
                SelectedCheckBadge(
                    tint = extras.cyanAccent,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (isSelected) extras.cyanAccent else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ThemeSwatchCard(
    theme: CustomThemePreset,
    selected: Boolean,
    onSelect: () -> Unit,
    onExport: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val extras = LocalAspectColors.current
    val primaryColor = Color(theme.primaryHex)
    val secondaryColor = Color(theme.secondaryHex)

    Surface(
        onClick = onSelect,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) primaryColor.copy(alpha = 0.16f) else extras.inputSurface,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) primaryColor else extras.glassBorder
        ),
        modifier = Modifier
            .width(136.dp)
            .testTag("theme_preset_${theme.id}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(primaryColor)
                            .border(1.dp, PureWhite.copy(alpha = 0.5f), CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(secondaryColor)
                            .border(1.dp, PureWhite.copy(alpha = 0.5f), CircleShape)
                    )
                }

                if (selected) {
                    SelectedCheckBadge(tint = primaryColor)
                }
            }

            Text(
                text = theme.name,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (selected) primaryColor else MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (theme.custom) "Custom" else "Built-in",
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.mutedText
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = onExport,
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Export ${theme.name}",
                            tint = extras.mutedText,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    if (onDelete != null) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .size(26.dp)
                                .testTag("delete_theme_${theme.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Delete ${theme.name}",
                                tint = extras.roseAccent,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectedCheckBadge(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(tint),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.Check,
            contentDescription = "Selected",
            tint = Slate950,
            modifier = Modifier.size(13.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomThemeBuilderDialog(
    onDismiss: () -> Unit,
    onSave: (CustomThemePreset) -> Unit
) {
    var name by remember { mutableStateOf("My Focus Theme") }
    var primaryHex by remember { mutableLongStateOf(0xFF22D3EEL) }
    var secondaryHex by remember { mutableLongStateOf(0xFFFBBF24L) }
    var primaryHexInput by remember { mutableStateOf("#22D3EE") }
    var secondaryHexInput by remember { mutableStateOf("#FBBF24") }
    var cardAlpha by remember { mutableFloatStateOf(0.78f) }

    val primaryColor = Color(primaryHex)
    val secondaryColor = Color(secondaryHex)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Create Custom Theme",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Live Preview Pill
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Slate950.copy(alpha = cardAlpha),
                    border = BorderStroke(1.5.dp, primaryColor.copy(alpha = 0.8f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = name.ifBlank { "My Focus Theme" },
                                style = MaterialTheme.typography.titleSmall,
                                color = PureWhite,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Live accent & glass preview",
                                style = MaterialTheme.typography.labelSmall,
                                color = primaryColor
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = secondaryColor
                        ) {
                            Text(
                                text = "FOCUS",
                                style = MaterialTheme.typography.labelSmall,
                                color = Slate950,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(28) },
                    label = { Text("Theme Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_theme_name_input")
                )

                Text(
                    text = "Primary Accent Color",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    THEME_SWATCH_COLORS.forEach { swatch ->
                        val isSelected = primaryHex == swatch
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(swatch))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) PureWhite else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable {
                                    primaryHex = swatch
                                    primaryHexInput = CustomWallpaperStore.formatColorHex(swatch)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Slate950,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = primaryHexInput,
                    onValueChange = { raw ->
                        primaryHexInput = raw.take(9)
                        CustomWallpaperStore.parseHexColorToLong(raw)?.let { primaryHex = it }
                    },
                    label = { Text("Primary Hex (e.g. #22D3EE)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Secondary Accent Color",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    THEME_SWATCH_COLORS.forEach { swatch ->
                        val isSelected = secondaryHex == swatch
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(swatch))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) PureWhite else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable {
                                    secondaryHex = swatch
                                    secondaryHexInput = CustomWallpaperStore.formatColorHex(swatch)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Slate950,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = secondaryHexInput,
                    onValueChange = { raw ->
                        secondaryHexInput = raw.take(9)
                        CustomWallpaperStore.parseHexColorToLong(raw)?.let { secondaryHex = it }
                    },
                    label = { Text("Secondary Hex (e.g. #FBBF24)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Card Glass Opacity",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            text = "${(cardAlpha * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = primaryColor
                        )
                    }
                    Slider(
                        value = cardAlpha,
                        onValueChange = { cardAlpha = it },
                        valueRange = 0.55f..0.94f,
                        colors = SliderDefaults.colors(
                            thumbColor = primaryColor,
                            activeTrackColor = primaryColor
                        )
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val created = CustomThemePreset(
                        id = "cth_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                        name = name.trim().ifBlank { "My Custom Theme" },
                        primaryHex = primaryHex,
                        secondaryHex = secondaryHex,
                        tertiaryHex = 0xFF34D399L,
                        cardAlpha = cardAlpha,
                        custom = true
                    )
                    onSave(created)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = primaryColor,
                    contentColor = Slate950
                ),
                modifier = Modifier.testTag("save_custom_theme_button")
            ) {
                Text("Save & Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
