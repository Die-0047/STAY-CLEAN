package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.BUILT_IN_WALLPAPERS
import com.example.data.CustomWallpaperItem
import com.example.data.CustomWallpaperStore
import com.example.data.isValidIsoDateString
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AspectWallpaperBackdrop(
    wallpaperId: String,
    customWallpaper: CustomWallpaperItem? = null,
    scrimAlpha: Float,
    isDark: Boolean
) {
    val context = LocalContext.current
    val extras = LocalAspectColors.current
    val builtIn = BUILT_IN_WALLPAPERS.firstOrNull { it.id == wallpaperId }

    var customBitmap by remember(customWallpaper?.fileName) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(customWallpaper?.fileName) {
        val fileName = customWallpaper?.fileName
        customBitmap = if (fileName != null) {
            withContext(Dispatchers.IO) {
                CustomWallpaperStore.loadBitmap(context, fileName)?.asImageBitmap()
            }
        } else {
            null
        }
    }

    val baseColor = if (isDark) Slate950 else Color(0xFFF1F5F9)

    Box(modifier = Modifier.fillMaxSize()) {
        val uploadedBmp = customBitmap
        if (customWallpaper != null && uploadedBmp != null) {
            Image(
                bitmap = uploadedBmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                baseColor.copy(alpha = (scrimAlpha + 0.12f).coerceAtMost(0.92f)),
                                baseColor.copy(alpha = scrimAlpha),
                                baseColor.copy(alpha = (scrimAlpha + 0.15f).coerceAtMost(0.94f))
                            )
                        )
                    )
            )
        } else if (builtIn?.drawableRes != null) {
            Image(
                painter = painterResource(id = builtIn.drawableRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                baseColor.copy(alpha = (scrimAlpha + 0.12f).coerceAtMost(0.92f)),
                                baseColor.copy(alpha = scrimAlpha),
                                baseColor.copy(alpha = (scrimAlpha + 0.15f).coerceAtMost(0.94f))
                            )
                        )
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            )
            if (isDark) {
                // Ambient cinematic glows dynamically tinted by the active custom theme
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(extras.amberAccent.copy(alpha = 0.12f), Color.Transparent),
                                radius = 700f
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(extras.cyanAccent.copy(alpha = 0.12f), Color.Transparent),
                                radius = 900f
                            )
                        )
                )
            }
        }
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    activeGlow: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val extras = LocalAspectColors.current
    val shape = RoundedCornerShape(18.dp)
    val bgColor = if (activeGlow) extras.activeGlowFill else extras.glassSurface
    val borderColor = if (activeGlow) extras.activeGlowBorder else extras.glassBorder
    val borderWidth = if (activeGlow) 1.5.dp else 1.dp

    Surface(
        modifier = modifier,
        shape = shape,
        color = bgColor,
        border = BorderStroke(borderWidth, borderColor),
        shadowElevation = if (extras.isDark) 8.dp else 3.dp
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun EditCountdownDialog(
    initialTitle: String,
    initialDateIso: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var dateIso by remember { mutableStateOf(initialDateIso) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Edit Countdown Target",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(40); errorText = null },
                    label = { Text("Target Label (e.g. 17 Feb)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("countdown_title_input")
                )
                OutlinedTextField(
                    value = dateIso,
                    onValueChange = { dateIso = it.take(10); errorText = null },
                    label = { Text("Target Date (YYYY-MM-DD)") },
                    placeholder = { Text("2027-02-17") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("countdown_date_input")
                )
                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    val cleanDate = dateIso.trim()
                    if (cleanTitle.isEmpty()) {
                        errorText = "Please enter a short label."
                    } else if (!isValidIsoDateString(cleanDate)) {
                        errorText = "Use YYYY-MM-DD format (e.g. 2027-02-17)."
                    } else {
                        onSave(cleanTitle, cleanDate)
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.testTag("save_countdown_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
