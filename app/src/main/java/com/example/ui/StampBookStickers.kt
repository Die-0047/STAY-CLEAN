package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.StampAchievementBadge
import com.example.data.StampBookProgressSummary
import com.example.data.StickerIconKind
import com.example.data.StickerVisualStyle
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val StickerWhiteBorder = Color(0xFFFFFBF2)

/**
 * 16-lobe scalloped wax/foil achievement seal shape.
 */
class ScallopedWaxSealShape(private val lobes: Int = 16) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val outerR = minOf(cx, cy)
        val innerR = outerR * 0.87f
        val steps = lobes * 8
        val path = Path()
        for (i in 0..steps) {
            val theta = (2.0 * PI * i) / steps
            val wave = (cos(theta * lobes) + 1.0) / 2.0
            val r = innerR + (outerR - innerR) * wave.toFloat()
            val x = cx + r * cos(theta).toFloat()
            val y = cy + r * sin(theta).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

/**
 * 12-point die-cut starburst vinyl sticker shape.
 */
class StarburstStickerShape(private val points: Int = 12) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val outerR = minOf(cx, cy)
        val innerR = outerR * 0.80f
        val totalVertices = points * 2
        val path = Path()
        for (i in 0 until totalVertices) {
            val theta = (2.0 * PI * i) / totalVertices - PI / 2.0
            val r = if (i % 2 == 0) outerR else innerR
            val x = cx + r * cos(theta).toFloat()
            val y = cy + r * sin(theta).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

/**
 * Academic shield crest die-cut sticker shape.
 */
class ShieldCrestStickerShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.50f, h * 0.04f)
            lineTo(w * 0.92f, h * 0.18f)
            lineTo(w * 0.88f, h * 0.56f)
            quadraticTo(w * 0.84f, h * 0.82f, w * 0.50f, h * 0.96f)
            quadraticTo(w * 0.16f, h * 0.82f, w * 0.12f, h * 0.56f)
            lineTo(w * 0.08f, h * 0.18f)
            close()
        }
        return Outline.Generic(path)
    }
}

private fun stickerIconVector(kind: StickerIconKind): ImageVector = when (kind) {
    StickerIconKind.SPARK -> Icons.Default.AutoAwesome
    StickerIconKind.FLAME -> Icons.Default.LocalFireDepartment
    StickerIconKind.LAUREL -> Icons.Default.MilitaryTech
    StickerIconKind.SHIELD -> Icons.Default.Shield
    StickerIconKind.CROWN -> Icons.Default.EmojiEvents
    StickerIconKind.STACK -> Icons.Default.Layers
    StickerIconKind.HOURGLASS -> Icons.Default.HourglassTop
    StickerIconKind.COMPASS -> Icons.Default.Explore
}

/**
 * Renders an individual tactile badge sticker or vintage rubber achievement stamp.
 */
@Composable
fun AchievementStickerArtwork(
    badge: StampAchievementBadge,
    sizeDp: Dp = 74.dp,
    modifier: Modifier = Modifier,
    applyTilt: Boolean = true,
    showPinnedIndicator: Boolean = false
) {
    val primary = remember(badge.primaryColorHex) { Color(badge.primaryColorHex) }
    val accent = remember(badge.accentColorHex) { Color(badge.accentColorHex) }
    val icon = remember(badge.iconKind) { stickerIconVector(badge.iconKind) }
    val rotation = if (applyTilt && badge.unlocked) badge.tiltDegrees else 0f

    Box(
        modifier = modifier
            .size(sizeDp)
            .rotate(rotation),
        contentAlignment = Alignment.Center
    ) {
        if (!badge.unlocked) {
            LockedStickerSilhouette(
                badge = badge,
                icon = icon,
                sizeDp = sizeDp
            )
        } else {
            when (badge.visualStyle) {
                StickerVisualStyle.WAX_SEAL -> WaxSealSticker(
                    primary = primary,
                    accent = accent,
                    icon = icon,
                    code = badge.stampCode,
                    sizeDp = sizeDp
                )
                StickerVisualStyle.STARBURST_STICKER -> StarburstVinylSticker(
                    primary = primary,
                    accent = accent,
                    icon = icon,
                    code = badge.stampCode,
                    sizeDp = sizeDp
                )
                StickerVisualStyle.SHIELD_CREST -> ShieldCrestSticker(
                    primary = primary,
                    accent = accent,
                    icon = icon,
                    code = badge.stampCode,
                    sizeDp = sizeDp
                )
                StickerVisualStyle.RUBBER_STAMP -> RubberInkAchievementStamp(
                    inkColor = primary,
                    accent = accent,
                    icon = icon,
                    code = badge.stampCode,
                    sizeDp = sizeDp
                )
            }
        }

        if (showPinnedIndicator && badge.unlocked) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(18.dp)
                    .shadow(2.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color(0xFFFBBF24))
                    .border(1.2.dp, Slate950, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = "Pinned to page",
                    tint = Slate950,
                    modifier = Modifier.size(11.dp)
                )
            }
        }
    }
}

@Composable
private fun LockedStickerSilhouette(
    badge: StampAchievementBadge,
    icon: ImageVector,
    sizeDp: Dp
) {
    val extras = LocalAspectColors.current
    val dashColor = extras.mutedText.copy(alpha = 0.45f)
    Box(
        modifier = Modifier
            .size(sizeDp)
            .alpha(0.72f),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
            drawCircle(
                color = dashColor,
                style = Stroke(
                    width = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                )
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = extras.mutedText.copy(alpha = 0.55f),
                modifier = Modifier.size(sizeDp * 0.28f)
            )
            Text(
                text = "${badge.currentValue}/${badge.targetValue}",
                fontSize = (sizeDp.value * 0.125f).coerceIn(8f, 12f).sp,
                fontWeight = FontWeight.Bold,
                color = extras.mutedText,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun WaxSealSticker(
    primary: Color,
    accent: Color,
    icon: ImageVector,
    code: String,
    sizeDp: Dp
) {
    val shape = remember { ScallopedWaxSealShape(16) }
    Box(
        modifier = Modifier
            .size(sizeDp)
            .shadow(4.dp, shape, clip = false)
            .clip(shape)
            .background(StickerWhiteBorder)
            .padding(2.5.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(primary.copy(alpha = 0.92f), primary, primary.copy(alpha = 0.78f))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension * 0.38f
            drawCircle(
                color = accent.copy(alpha = 0.75f),
                radius = r,
                style = Stroke(width = 1.4.dp.toPx())
            )
            drawCircle(
                color = accent.copy(alpha = 0.45f),
                radius = r * 0.85f,
                style = Stroke(
                    width = 0.9.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f)
                )
            )
            // Soft foil sheen arc
            drawLine(
                color = Color.White.copy(alpha = 0.22f),
                start = Offset(size.width * 0.15f, size.height * 0.35f),
                end = Offset(size.width * 0.65f, size.height * 0.08f),
                strokeWidth = 6.dp.toPx()
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(sizeDp * 0.30f)
            )
            Text(
                text = code,
                fontSize = (sizeDp.value * 0.105f).coerceIn(7f, 11f).sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.4.sp,
                color = StickerWhiteBorder,
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
        }
    }
}

@Composable
private fun StarburstVinylSticker(
    primary: Color,
    accent: Color,
    icon: ImageVector,
    code: String,
    sizeDp: Dp
) {
    val shape = remember { StarburstStickerShape(12) }
    Box(
        modifier = Modifier
            .size(sizeDp)
            .shadow(4.dp, shape, clip = false)
            .clip(shape)
            .background(StickerWhiteBorder)
            .padding(3.dp)
            .clip(shape)
            .background(
                Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = 0.86f), primary)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawLine(
                color = Color.White.copy(alpha = 0.25f),
                start = Offset(size.width * 0.2f, size.height * 0.28f),
                end = Offset(size.width * 0.72f, size.height * 0.12f),
                strokeWidth = 5.dp.toPx()
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(sizeDp * 0.30f)
            )
            Text(
                text = code,
                fontSize = (sizeDp.value * 0.105f).coerceIn(7f, 11f).sp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
        }
    }
}

@Composable
private fun ShieldCrestSticker(
    primary: Color,
    accent: Color,
    icon: ImageVector,
    code: String,
    sizeDp: Dp
) {
    val shape = remember { ShieldCrestStickerShape() }
    Box(
        modifier = Modifier
            .size(sizeDp)
            .shadow(4.dp, shape, clip = false)
            .clip(shape)
            .background(StickerWhiteBorder)
            .padding(2.8.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(primary, primary.copy(alpha = 0.80f))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawLine(
                color = accent.copy(alpha = 0.35f),
                start = Offset(size.width * 0.12f, size.height * 0.54f),
                end = Offset(size.width * 0.88f, size.height * 0.54f),
                strokeWidth = 2.dp.toPx()
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(bottom = 4.dp, start = 6.dp, end = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(sizeDp * 0.29f)
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = code,
                fontSize = (sizeDp.value * 0.10f).coerceIn(7f, 10.5f).sp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
        }
    }
}

@Composable
private fun RubberInkAchievementStamp(
    inkColor: Color,
    accent: Color,
    icon: ImageVector,
    code: String,
    sizeDp: Dp
) {
    val stampShape = remember { RoundedCornerShape(10.dp) }
    Box(
        modifier = Modifier
            .width(sizeDp)
            .height(sizeDp * 0.78f)
            .shadow(3.dp, stampShape, clip = false)
            .clip(stampShape)
            .background(StickerWhiteBorder)
            .padding(3.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            drawRoundRect(
                color = inkColor.copy(alpha = 0.12f),
                cornerRadius = radius
            )
            drawRoundRect(
                color = inkColor,
                cornerRadius = radius,
                style = Stroke(width = 2.dp.toPx())
            )
            drawRoundRect(
                color = inkColor.copy(alpha = 0.65f),
                topLeft = Offset(3.5.dp.toPx(), 3.5.dp.toPx()),
                size = Size(size.width - 7.dp.toPx(), size.height - 7.dp.toPx()),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                style = Stroke(
                    width = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 3f), 0f)
                )
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = inkColor,
                modifier = Modifier.size(sizeDp * 0.26f)
            )
            Text(
                text = code,
                fontSize = (sizeDp.value * 0.105f).coerceIn(7f, 10.5f).sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.6.sp,
                color = inkColor,
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
        }
    }
}

/**
 * Angled vintage rubber-ink status stamp pressed directly onto a Stamp Book month page.
 */
@Composable
fun MonthPageStatusStamp(
    studiedDaysInMonth: Int,
    modifier: Modifier = Modifier
) {
    val (label, inkColor) = remember(studiedDaysInMonth) {
        when {
            studiedDaysInMonth >= 15 -> "MASTER PAGE" to Color(0xFFB45309)
            studiedDaysInMonth >= 7 -> "ON A ROLL" to Color(0xFF047857)
            studiedDaysInMonth >= 1 -> "ACTIVE PAGE" to Color(0xFF0369A1)
            else -> "OPEN PAGE" to Color(0xFF64748B)
        }
    }

    Box(
        modifier = modifier
            .rotate(-8f)
            .clip(RoundedCornerShape(6.dp))
            .background(inkColor.copy(alpha = 0.12f))
            .border(1.5.dp, inkColor.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (studiedDaysInMonth >= 7) Icons.Default.WorkspacePremium else Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = inkColor,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp,
                color = inkColor
            )
        }
    }
}

/**
 * Decorative Sticker Strip placed directly on the Stamp Book monthly page
 * showing up to 3 pinned (or latest unlocked) milestone stickers.
 */
@Composable
fun StampBookPageStickersBanner(
    decoratedStickers: List<StampAchievementBadge>,
    studiedDaysInMonth: Int,
    onStickerClick: (StampAchievementBadge) -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = extras.inputSurface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, extras.glassBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("stamp_page_stickers_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (decoratedStickers.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    decoratedStickers.take(3).forEach { badge ->
                        AchievementStickerArtwork(
                            badge = badge,
                            sizeDp = 46.dp,
                            applyTilt = true,
                            showPinnedIndicator = false,
                            modifier = Modifier
                                .clickable { onStickerClick(badge) }
                                .testTag("page_sticker_${badge.id}")
                        )
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = extras.amberAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Snap your first stamp to stick badges onto this page!",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText,
                        maxLines = 2
                    )
                }
            }

            Spacer(Modifier.width(8.dp))
            MonthPageStatusStamp(studiedDaysInMonth = studiedDaysInMonth)
        }
    }
}

/**
 * Collectible Milestone Stickers & Achievement Stamps Vault inside StampBookSheet.
 */
@Composable
fun StampBookStickerVaultCard(
    summary: StampBookProgressSummary,
    pinnedStickerIds: List<String>,
    onSelectBadge: (StampAchievementBadge) -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    val unlockedCount = summary.unlockedBadges.size

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = extras.inputSurface,
        border = BorderStroke(1.dp, extras.glassBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("stamp_book_sticker_vault")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Milestone Stickers & Stamps",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Tap any earned badge to inspect or pin up to 3 onto your Stamp Book page",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = extras.amberAccent.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = "$unlockedCount / ${summary.badges.size}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = extras.amberAccent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // 4-column sticker sheet grid (2 rows of 4 badges)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                summary.badges.chunked(4).forEach { rowBadges ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowBadges.forEach { badge ->
                            val isPinned = badge.id in pinnedStickerIds
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelectBadge(badge) }
                                    .padding(vertical = 4.dp, horizontal = 2.dp)
                                    .testTag("vault_badge_${badge.id}")
                            ) {
                                AchievementStickerArtwork(
                                    badge = badge,
                                    sizeDp = 64.dp,
                                    applyTilt = true,
                                    showPinnedIndicator = isPinned
                                )
                                Text(
                                    text = badge.title,
                                    fontSize = 10.sp,
                                    fontWeight = if (badge.unlocked) FontWeight.Bold else FontWeight.Medium,
                                    color = if (badge.unlocked) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        extras.mutedText
                                    },
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    lineHeight = 12.sp,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Enlarged Achievement Sticker Inspector Dialog with live progress & Pin-to-Page toggle.
 */
@Composable
fun StampBadgeDetailDialog(
    badge: StampAchievementBadge,
    isPinned: Boolean,
    onTogglePin: () -> Unit,
    onDismiss: () -> Unit
) {
    val extras = LocalAspectColors.current
    val badgeColor = remember(badge.primaryColorHex) { Color(badge.primaryColorHex) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                AchievementStickerArtwork(
                    badge = badge,
                    sizeDp = 112.dp,
                    applyTilt = badge.unlocked,
                    showPinnedIndicator = isPinned
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = badge.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
            }
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (badge.unlocked) {
                        extras.emeraldAccent.copy(alpha = 0.16f)
                    } else {
                        extras.inputSurface
                    },
                    border = BorderStroke(
                        1.dp,
                        if (badge.unlocked) extras.emeraldAccent.copy(alpha = 0.5f) else extras.glassBorder
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = if (badge.unlocked) Icons.Default.WorkspacePremium else Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (badge.unlocked) extras.emeraldAccent else extras.mutedText,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (badge.unlocked) "ACHIEVEMENT UNLOCKED" else "LOCKED MILESTONE",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (badge.unlocked) extras.emeraldAccent else extras.mutedText
                        )
                    }
                }

                Text(
                    text = badge.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = badge.requirementText,
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.mutedText
                        )
                        Text(
                            text = "${badge.currentValue} / ${badge.targetValue}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (badge.unlocked) extras.emeraldAccent else extras.cyanAccent
                        )
                    }
                    LinearProgressIndicator(
                        progress = { badge.progressFraction },
                        color = if (badge.unlocked) badgeColor else extras.cyanAccent,
                        trackColor = extras.inputSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                }
            }
        },
        confirmButton = {
            if (badge.unlocked) {
                Button(
                    onClick = onTogglePin,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isPinned) extras.inputSurface else extras.amberAccent,
                        contentColor = if (isPinned) MaterialTheme.colorScheme.onSurface else Slate950
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("toggle_pin_sticker_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isPinned) "Unpin from Page" else "Pin to Page",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("Keep Going!")
                }
            }
        },
        dismissButton = {
            if (badge.unlocked) {
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        }
    )
}
