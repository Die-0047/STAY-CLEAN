package com.example.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DailyReflection
import com.example.data.StudyStamp
import com.example.data.subjectAccentHex
import com.example.ui.theme.LocalAspectColors
import java.util.Locale
import kotlin.math.absoluteValue

// ─────────────────────────────────────────────────────────────────────────────
// 4A. Cached 128×128 Procedural Tileable Archival Paper Grain
// ─────────────────────────────────────────────────────────────────────────────

private object ArchivalPaperTextureCache {
    @Volatile
    private var darkTile: ImageBitmap? = null

    @Volatile
    private var lightTile: ImageBitmap? = null

    fun getTile(isDarkTheme: Boolean): ImageBitmap {
        val existing = if (isDarkTheme) darkTile else lightTile
        if (existing != null) return existing
        return synchronized(this) {
            val recheck = if (isDarkTheme) darkTile else lightTile
            if (recheck != null) return@synchronized recheck
            val created = generateTile(isDarkTheme)
            if (isDarkTheme) darkTile = created else lightTile = created
            created
        }
    }

    private fun generateTile(isDarkTheme: Boolean): ImageBitmap {
        val size = 128
        val pixels = IntArray(size * size)
        // Base archival obsidian/parchment for Dark Command vs warm cream archival paper for Whiteboard Light
        val baseR = if (isDarkTheme) 24 else 246
        val baseG = if (isDarkTheme) 22 else 238
        val baseB = if (isDarkTheme) 20 else 220

        for (y in 0 until size) {
            for (x in 0 until size) {
                // Deterministic lightweight hash grain + subtle horizontal linen fiber
                val h = ((x * 374761393 + y * 668265263) xor ((x + y) * 1442695041))
                val noise = ((h ushr 24) and 0xFF) - 128 // -128..127
                val fiber = if ((y + (x / 16)) % 7 == 0) 4 else 0
                val delta = (noise / 18) + fiber
                val r = (baseR + delta).coerceIn(0, 255)
                val g = (baseG + delta - if (isDarkTheme) 1 else 0).coerceIn(0, 255)
                val b = (baseB + delta - if (isDarkTheme) 2 else 3).coerceIn(0, 255)
                pixels[y * size + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        val bmp = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
        return bmp.asImageBitmap()
    }
}

/**
 * Layers a lightweight cached 128×128 tileable archival paper grain + warm vignette
 * behind the Stamp Book surface tuned for Dark Command and Whiteboard Light.
 */
fun Modifier.archivalPaperBackdrop(isDarkTheme: Boolean): Modifier = this.drawWithCache {
    val tile = ArchivalPaperTextureCache.getTile(isDarkTheme)
    val shaderBrush = ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
    val vignetteEdge = if (isDarkTheme) {
        Color(0xFF0A0806).copy(alpha = 0.56f)
    } else {
        Color(0xFF92734D).copy(alpha = 0.22f)
    }
    val warmCenter = if (isDarkTheme) {
        Color(0xFF3A2D1F).copy(alpha = 0.16f)
    } else {
        Color(0xFFFFFDF7).copy(alpha = 0.24f)
    }
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val vignetteBrush = Brush.radialGradient(
        colors = listOf(warmCenter, Color.Transparent, vignetteEdge),
        center = Offset(w * 0.5f, h * 0.44f),
        radius = maxOf(w, h) * 0.78f
    )
    onDrawBehind {
        drawRect(brush = shaderBrush)
        drawRect(brush = vignetteBrush)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 4B. Deterministic Organic Hand-Placed Tilt (-3.5°..+3.5°)
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Computes a deterministic organic hand-placed tilt angle in [-3.5f, +3.5f] degrees
 * purely from [stampId.hashCode()], so stamps never jitter or re-randomize on scroll.
 */
fun deterministicStampTiltDegrees(stampId: String): Float {
    val hash = stampId.hashCode()
    // Map to [-1000..1000] deterministically
    val normalized = ((hash % 2001) + 2001) % 2001 - 1000
    return (normalized / 1000f) * 3.5f
}

// ─────────────────────────────────────────────────────────────────────────────
// 4C. 3D Flip-to-Back Scrapbook Stamp Card
// ─────────────────────────────────────────────────────────────────────────────

private val ScrapbookPaperLight = Color(0xFFFDF7EA)
private val ScrapbookPaperGold = Color(0xFFFEF3C7)
private val ScrapbookBackPaper = Color(0xFFF5EBCD)
private val ScrapbookInkDark = Color(0xFF1F2430)
private val ScrapbookInkMuted = Color(0xFF5A5243)
private val ScrapbookBorder = Color(0xFFD6C7A9)

/**
 * Physical Scrapbook Stamp Card:
 * - Organic hand-placed tilt derived deterministically from [stamp.id]
 * - Tapping smoothly flips `rotationY` from `0f` to `180f` (`cameraDistance = 12f * density`)
 * - Swaps front stamp art to the back reflection & chapter stats card strictly at `90f`
 * - Counter-rotates the back face by `180f` so text is never mirrored
 * - Applies gyro-driven [metallicFoilSheen] on Golden 2x Seals (zero recomposition)
 */
@Composable
fun FlippableScrapbookStampCard(
    stamp: StudyStamp,
    isGoldenSeal: Boolean,
    isScrolling: Boolean,
    dayReflection: DailyReflection?,
    onInspectFull: () -> Unit,
    onDeleteRequest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var isFlipped by remember(stamp.id) { mutableStateOf(false) }
    val interactionSource = remember(stamp.id) { MutableInteractionSource() }

    val rotationYAnim by animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = tween(durationMillis = 440, easing = FastOutSlowInEasing),
        label = "stamp_3d_flip_${stamp.id}"
    )

    val tiltDeg = remember(stamp.id) { deterministicStampTiltDegrees(stamp.id) }
    val showBack = rotationYAnim > 90f

    val thumbBitmap = rememberStampImageBitmap(
        fileName = stamp.photoFileName,
        maxDim = 280,
        deferDecode = isScrolling
    )
    val subjectColor = remember(stamp.subject) { Color(subjectAccentHex(stamp.subject)) }
    val photoFilter = remember(stamp.photoFilterId) { stampPhotoColorFilter(stamp.photoFilter()) }
    val inkColor = remember(stamp.inkColorId, isGoldenSeal) {
        if (isGoldenSeal) Color(0xFFB45309) else Color(stamp.inkColor().colorHex)
    }
    val (dayMonth, year) = remember(stamp.dateIso) { formatPostmarkDate(stamp.dateIso) }
    val dashedBorderColor = if (isGoldenSeal) Color(0xFFD97706) else ScrapbookBorder

    Box(
        modifier = modifier
            .fillMaxWidth()
            .deskSpringPress(interactionSource, pressedScale = 0.965f)
            .graphicsLayer {
                rotationZ = tiltDeg
                rotationY = rotationYAnim
                cameraDistance = 12f * density
            }
            .testTag("scrapbook_flip_stamp_${stamp.id}")
    ) {
        if (!showBack) {
            // FRONT FACE: Vintage Postage Stamp Art + Gyro Foil Sheen on Golden 2x
            Surface(
                onClick = {
                    performLightTickHaptic(view)
                    isFlipped = true
                },
                interactionSource = interactionSource,
                shape = RoundedCornerShape(12.dp),
                color = if (isGoldenSeal) ScrapbookPaperGold else ScrapbookPaperLight,
                tonalElevation = 3.dp,
                shadowElevation = 4.dp,
                border = BorderStroke(
                    width = if (isGoldenSeal) 1.6.dp else 1.dp,
                    color = dashedBorderColor
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 196.dp)
                    .metallicFoilSheen(
                        enabled = isGoldenSeal,
                        cornerRadius = 12.dp,
                        intensity = 0.48f
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(7.dp)
                        .drawBehind {
                            drawRoundRect(
                                color = dashedBorderColor.copy(alpha = 0.72f),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                                style = Stroke(
                                    width = 1.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                                )
                            )
                        }
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = subjectColor
                        ) {
                            Text(
                                text = stamp.subject.uppercase(Locale.ENGLISH),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        if (isGoldenSeal) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = "Golden 2x seal",
                                    tint = Color(0xFFB45309),
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "2X",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFFB45309)
                                )
                            }
                        } else {
                            Text(
                                text = dayMonth,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = inkColor,
                                maxLines = 1
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFFE7DEC8))
                            .border(0.8.dp, ScrapbookBorder, RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (thumbBitmap != null) {
                            Image(
                                bitmap = thumbBitmap,
                                contentDescription = "${stamp.subject} desk stamp on $dayMonth",
                                contentScale = ContentScale.Crop,
                                colorFilter = photoFilter,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.PhotoCamera,
                                contentDescription = null,
                                tint = ScrapbookInkMuted.copy(alpha = 0.35f),
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(5.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color(0xCC111827))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "${stamp.durationMinutes}m",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                lineHeight = 11.sp
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stamp.chapterTag.ifBlank {
                                stamp.note.ifBlank { formatStampTime(stamp.createdAtMs) }
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ScrapbookInkDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Default.Flip,
                            contentDescription = "Tap to flip stamp",
                            tint = ScrapbookInkMuted.copy(alpha = 0.7f),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        } else {
            // BACK FACE: Counter-rotated 180° so text is crisp & never mirrored
            Surface(
                onClick = {
                    performLightTickHaptic(view)
                    isFlipped = false
                },
                interactionSource = interactionSource,
                shape = RoundedCornerShape(12.dp),
                color = ScrapbookBackPaper,
                tonalElevation = 3.dp,
                shadowElevation = 4.dp,
                border = BorderStroke(
                    width = 1.2.dp,
                    color = subjectColor.copy(alpha = 0.55f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 196.dp)
                    .graphicsLayer { rotationY = 180f }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 196.dp)
                        .padding(11.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "POSTCARD BACK",
                            fontSize = 8.sp,
                            letterSpacing = 1.1.sp,
                            fontWeight = FontWeight.Black,
                            color = ScrapbookInkMuted
                        )
                        Text(
                            text = "$dayMonth $year",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = inkColor
                        )
                    }

                    HorizontalDivider(color = ScrapbookBorder)

                    // Chapter & Focus Stats
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stamp.subject,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = ScrapbookInkDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stamp.chapterTag.ifBlank { "Focused Study Session" },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = subjectColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = subjectColor.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "${stamp.durationMinutes} min",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = ScrapbookInkDark,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }

                    // Reflection Note / Session Memo
                    val backMemo = when {
                        stamp.note.isNotBlank() -> "\"${stamp.note}\""
                        dayReflection != null && dayReflection.winText.isNotBlank() -> "\"${dayReflection.winText}\""
                        else -> "Stamped at ${formatStampTime(stamp.createdAtMs)} • Private on-device desk record."
                    }
                    Text(
                        text = backMemo,
                        fontSize = 11.sp,
                        fontStyle = FontStyle.Italic,
                        color = ScrapbookInkMuted,
                        lineHeight = 14.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tap card to flip",
                            fontSize = 9.sp,
                            color = ScrapbookInkMuted.copy(alpha = 0.78f),
                            fontWeight = FontWeight.Medium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            IconButton(
                                onClick = onInspectFull,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(ScrapbookInkDark.copy(alpha = 0.08f))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Visibility,
                                    contentDescription = "Inspect full stamp",
                                    tint = ScrapbookInkDark,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = onDeleteRequest,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFB91C1C).copy(alpha = 0.10f))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Delete stamp",
                                    tint = Color(0xFFB91C1C),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 4D. 3D Page-Curl / Polaroid Stack Scrapbook HorizontalPager
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Curated Scrapbook Pages rendered in a [HorizontalPager] with 3D page-turn graphicsLayer
 * transforms (`rotationY`, subtle `translationX`, and dynamic spine/fold shadow).
 * Designed to play smoothly inside a vertically scrollable Stamp Book sheet.
 */
@Composable
fun StampBookScrapbookPager(
    stamps: List<StudyStamp>,
    goldenStampIds: Set<String>,
    reflectionsByDate: Map<String, DailyReflection>,
    isDarkTheme: Boolean,
    onInspectStamp: (StudyStamp) -> Unit,
    onDeleteStampRequest: (StudyStamp) -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    val pages = remember(stamps) {
        if (stamps.isEmpty()) emptyList() else stamps.chunked(4)
    }

    if (pages.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = extras.inputSurface,
            border = BorderStroke(1.dp, extras.glassBorder),
            modifier = modifier.fillMaxWidth()
        ) {
            Text(
                text = "Snap a desk stamp to open your first physical Scrapbook page!",
                style = MaterialTheme.typography.bodySmall,
                color = extras.mutedText,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(22.dp)
            )
        }
        return
    }

    val pagerState = rememberPagerState(pageCount = { pages.size })
    LaunchedEffect(pages.size) {
        if (pagerState.currentPage >= pages.size) {
            pagerState.scrollToPage(0)
        }
    }
    val safeCurrentPage = pagerState.currentPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0))

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Page ${safeCurrentPage + 1} of ${pages.size} • Swipe to turn • Tap stamp to flip",
                style = MaterialTheme.typography.labelSmall,
                color = extras.mutedText,
                fontWeight = FontWeight.SemiBold
            )
            // Page dots
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val maxDots = pages.size.coerceAtMost(7)
                for (idx in 0 until maxDots) {
                    val selected = idx == safeCurrentPage.coerceAtMost(maxDots - 1)
                    Box(
                        modifier = Modifier
                            .size(if (selected) 7.dp else 5.dp)
                            .clip(CircleShape)
                            .background(if (selected) extras.amberAccent else extras.glassBorder)
                    )
                }
            }
        }

        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 4.dp),
            pageSpacing = 12.dp,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("stamp_book_scrapbook_pager")
        ) { pageIndex ->
            val pageStamps = pages[pageIndex]
            val pageOffset = ((pagerState.currentPage - pageIndex) + pagerState.currentPageOffsetFraction)
            val absOffset = pageOffset.absoluteValue.coerceIn(0f, 1f)

            // Archival Scrapbook Page with 3D Page-Curl transform & dynamic spine fold shadow
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.Transparent,
                border = BorderStroke(
                    1.2.dp,
                    if (isDarkTheme) Color(0xFF44392C) else Color(0xFFD6C4A4)
                ),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        cameraDistance = 12f * density
                        rotationY = (-pageOffset * 22f).coerceIn(-28f, 28f)
                        translationX = pageOffset * size.width * 0.06f
                        val scale = 1f - absOffset * 0.045f
                        scaleX = scale
                        scaleY = scale
                        alpha = (1f - absOffset * 0.22f).coerceIn(0.65f, 1f)
                    }
                    .clip(RoundedCornerShape(18.dp))
                    .archivalPaperBackdrop(isDarkTheme = isDarkTheme)
                    .drawWithCache {
                        val spineW = 18.dp.toPx()
                        val spineBrush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = if (isDarkTheme) 0.42f else 0.16f),
                                Color.Transparent
                            ),
                            startX = 0f,
                            endX = spineW
                        )
                        onDrawWithContent {
                            drawContent()
                            // Cached left book-spine binding shadow + dynamic page-curl fold shadow
                            drawRect(
                                brush = spineBrush,
                                size = Size(spineW, size.height)
                            )
                            if (absOffset > 0.02f) {
                                drawRect(
                                    color = Color.Black.copy(alpha = absOffset * if (isDarkTheme) 0.28f else 0.14f)
                                )
                            }
                        }
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val firstDate = pageStamps.firstOrNull()?.dateIso.orEmpty()
                    val lastDate = pageStamps.lastOrNull()?.dateIso.orEmpty()
                    val headerRange = remember(firstDate, lastDate) {
                        val (d1, y1) = formatPostmarkDate(firstDate)
                        val (d2, _) = formatPostmarkDate(lastDate)
                        if (d1 == d2) "$d1 $y1" else "$d2 — $d1 $y1"
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ARCHIVE FOLIO #${pageIndex + 1}",
                            fontSize = 10.sp,
                            letterSpacing = 1.4.sp,
                            fontWeight = FontWeight.Black,
                            color = if (isDarkTheme) Color(0xFFD6C29F) else Color(0xFF6B5A42)
                        )
                        Text(
                            text = headerRange,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isDarkTheme) Color(0xFFFBBF24) else Color(0xFF92400E)
                        )
                    }

                    // 2x2 Polaroid/Postage Grid per archival scrapbook page
                    pageStamps.chunked(2).forEach { rowItems ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            rowItems.forEach { stamp ->
                                FlippableScrapbookStampCard(
                                    stamp = stamp,
                                    isGoldenSeal = stamp.id in goldenStampIds,
                                    isScrolling = pagerState.isScrollInProgress,
                                    dayReflection = reflectionsByDate[stamp.dateIso],
                                    onInspectFull = { onInspectStamp(stamp) },
                                    onDeleteRequest = { onDeleteStampRequest(stamp) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowItems.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}
