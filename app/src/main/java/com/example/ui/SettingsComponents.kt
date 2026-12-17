package com.example.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.ProfileAvatarStore
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ProfileAvatarCircle(
    avatarVersionMs: Long,
    displayName: String,
    size: Dp,
    modifier: Modifier = Modifier,
    showEditBadge: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val extras = LocalAspectColors.current

    val avatarBitmap by produceState<Bitmap?>(initialValue = null, avatarVersionMs) {
        value = if (avatarVersionMs > 0L) {
            withContext(Dispatchers.IO) {
                ProfileAvatarStore.loadAvatarBitmap(context, avatarVersionMs)
            }
        } else {
            null
        }
    }

    val initials = displayName
        .trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .take(2)
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
        .joinToString("")

    Box(
        modifier = modifier
            .size(size)
            .let { base -> if (onClick != null) base.clickable(onClick = onClick) else base },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            extras.cyanAccent.copy(alpha = 0.28f),
                            Slate900,
                            extras.emeraldAccent.copy(alpha = 0.24f)
                        )
                    )
                )
                .border(2.dp, extras.cyanAccent.copy(alpha = 0.7f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            val bmp = avatarBitmap
            if (bmp != null && !bmp.isRecycled) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Profile avatar",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (initials.isNotBlank()) {
                Text(
                    text = initials,
                    style = if (size >= 64.dp) {
                        MaterialTheme.typography.headlineSmall
                    } else {
                        MaterialTheme.typography.labelLarge
                    },
                    color = extras.cyanAccent,
                    fontWeight = FontWeight.ExtraBold
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = "Default profile avatar",
                    tint = extras.cyanAccent,
                    modifier = Modifier.size(size * 0.52f)
                )
            }
        }

        if (showEditBadge) {
            Surface(
                shape = CircleShape,
                color = extras.cyanAccent,
                border = BorderStroke(2.dp, Slate950),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(28.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = "Change profile photo",
                        tint = Slate950,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun MissingPermissionBanner(
    title: String,
    subtitle: String,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    actionLabel: String = "Settings"
) {
    val extras = LocalAspectColors.current
    Surface(
        onClick = onOpenSettings,
        shape = RoundedCornerShape(14.dp),
        color = extras.amberAccent.copy(alpha = 0.13f),
        border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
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
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = extras.amberAccent,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        color = extras.amberAccent,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = extras.amberAccent,
                modifier = Modifier.padding(vertical = 2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = null,
                        tint = Slate950,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = Slate950,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun AccessibilityPrivacyDisclosureDialog(
    isAlreadyEnabled: Boolean,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val extras = LocalAspectColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.PrivacyTip,
                contentDescription = null,
                tint = extras.cyanAccent,
                modifier = Modifier.size(30.dp)
            )
        },
        title = {
            Text(
                text = "Local-Only Accessibility Disclosure",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Aspect Tracker uses Android's Accessibility Service API solely to power your on-device Focus Shield:",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "\u2022 Detects when you open distracting or non-whitelisted apps (including split-screen windows) to display instant Hard-Lock overlays, breathing pauses, Daily Limits, or Study Sanctuary blocks.\n" +
                        "\u2022 Detects Reels, Shorts & Spotlight feeds inside YouTube, Instagram, Facebook, and Snapchat so it can close only the short-form feed.\n" +
                        "\u2022 Checks the address bar in mobile browsers to enforce your Blocked Websites & Keywords list, and guards Aspect Tracker settings against Force-Stop or Uninstall during active Strict Lock.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = extras.emeraldAccent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "Privacy Promise: No personal information is collected, no browsing or usage data is uploaded to the cloud, and nothing is shared with third parties. Everything stays strictly on your device.",
                        style = MaterialTheme.typography.labelMedium,
                        color = extras.emeraldAccent,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = extras.amberAccent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "Android 13+ Sideload Tip: If the Accessibility toggle appears grayed out, open Android Settings \u2192 Apps \u2192 Aspect Tracker \u2192 tap the 3-dot menu (\u22EE) at top right \u2192 \"Allow restricted settings\", then return here.",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.amberAccent,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onOpenSettings,
                colors = ButtonDefaults.buttonColors(
                    containerColor = extras.cyanAccent,
                    contentColor = Slate950
                ),
                modifier = Modifier.testTag("confirm_open_accessibility_settings")
            ) {
                Text(if (isAlreadyEnabled) "Manage in Settings" else "Continue to Settings")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Not Now")
            }
        }
    )
}
