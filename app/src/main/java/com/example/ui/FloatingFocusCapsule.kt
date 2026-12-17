package com.example.ui

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.formatTimerMMSS
import com.example.timer.FocusTimerState
import com.example.timer.TimerPhase
import com.example.ui.theme.LocalAspectColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

data class FocusCapsuleItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

// ─────────────────────────────────────────────────────────────────────────────
// 6A. Translucent Floating "Focus Capsule" Pill Dock
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Translucent floating pill navigation dock with:
 * - navigationBarsPadding() + 12.dp bottom margin
 * - Frosted translucent surface + 1.dp hairline border + soft elevation on API 26–30
 * - Subtle RenderEffect backdrop polish on API 31+ applied ONLY to the background glass layer
 *   (never blurring dock icons or labels)
 * - Smooth spring-morphed active tab indicator inside equal-width BoxWithConstraints slots
 */
@Composable
fun FloatingFocusCapsuleDock(
    items: List<FocusCapsuleItem>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    val view = LocalView.current
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val pillShape = RoundedCornerShape(999.dp)

    val dockSurfaceTint = if (isDark) {
        extras.barSurface.copy(alpha = 0.86f)
    } else {
        extras.barSurface.copy(alpha = 0.92f)
    }
    val borderColor = if (isDark) {
        Color.White.copy(alpha = 0.16f)
    } else {
        extras.glassBorder.copy(alpha = 0.85f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .shadow(
                    elevation = if (isDark) 14.dp else 10.dp,
                    shape = pillShape,
                    clip = false,
                    ambientColor = extras.cyanAccent.copy(alpha = 0.25f),
                    spotColor = Color.Black.copy(alpha = 0.45f)
                )
                .clip(pillShape)
        ) {
            // Crisp translucent frosted base (unblurred silhouette on all API levels)
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                dockSurfaceTint,
                                dockSurfaceTint.copy(alpha = (dockSurfaceTint.alpha + 0.08f).coerceAtMost(0.98f))
                            )
                        )
                    )
            )
            // Subtle luminous ambient inner sheen (API 31+ RenderEffect blur applied strictly inside the clipped pill)
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            renderEffect = AndroidRenderEffect
                                .createBlurEffect(22f, 22f, Shader.TileMode.DECAL)
                                .asComposeRenderEffect()
                        }
                    }
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                extras.cyanAccent.copy(alpha = if (isDark) 0.14f else 0.08f),
                                Color.Transparent,
                                extras.amberAccent.copy(alpha = if (isDark) 0.12f else 0.07f)
                            )
                        )
                    )
            )

            // Crisp hairline border + unblurred foreground icons/labels & morphing active pill
            Surface(
                shape = pillShape,
                color = Color.Transparent,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier.fillMaxSize()
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                ) {
                    val slotCount = items.size.coerceAtLeast(1)
                    val slotWidth = maxWidth / slotCount
                    val safeIndex = selectedIndex.coerceIn(0, slotCount - 1)

                    val indicatorOffset by animateDpAsState(
                        targetValue = slotWidth * safeIndex,
                        animationSpec = spring(
                            dampingRatio = 0.72f,
                            stiffness = 440f
                        ),
                        label = "focus_capsule_indicator"
                    )

                    // Morphing active tab indicator capsule
                    Box(
                        modifier = Modifier
                            .offset(x = indicatorOffset)
                            .width(slotWidth)
                            .fillMaxHeight()
                            .clip(pillShape)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        extras.cyanAccent.copy(alpha = if (isDark) 0.24f else 0.18f),
                                        extras.amberAccent.copy(alpha = if (isDark) 0.14f else 0.12f)
                                    )
                                )
                            )
                    )

                    // Equal-width interactive tab slots (52.dp tall >= 48.dp touch target)
                    Row(modifier = Modifier.fillMaxSize()) {
                        items.forEachIndexed { index, item ->
                            val isSelected = index == safeIndex
                            val tabInteraction = remember(item.id) { MutableInteractionSource() }
                            val contentTint = if (isSelected) extras.cyanAccent else extras.mutedText

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .width(slotWidth)
                                    .fillMaxHeight()
                                    .clip(pillShape)
                                    .deskSpringPress(tabInteraction, pressedScale = 0.93f)
                                    .clickable(
                                        interactionSource = tabInteraction,
                                        indication = null,
                                        onClick = {
                                            if (!isSelected) {
                                                performLightTickHaptic(view)
                                                onSelectIndex(index)
                                            }
                                        }
                                    )
                                    .semantics {
                                        role = Role.Tab
                                        selected = isSelected
                                        contentDescription = "${item.label} tab"
                                    }
                                    .testTag(item.testTag)
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = null,
                                    tint = contentTint,
                                    modifier = Modifier.size(if (isSelected) 21.dp else 19.dp)
                                )
                                Text(
                                    text = item.label,
                                    fontSize = 9.5.sp,
                                    lineHeight = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = contentTint,
                                    maxLines = 1,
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

// ─────────────────────────────────────────────────────────────────────────────
// 6B. Collapsible Live Timer Pill (Synced with FocusTimerController + Realtime)
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Compact floating live timer pill docked directly above the Focus Capsule whenever a
 * Focus session is active. Stays 100% synced with [FocusTimerState.endElapsedRealtimeMs].
 * Tapping navigates straight to the Timer tab; tapping the chevron or swiping collapses
 * it into a minimal corner chip.
 */
@Composable
fun CollapsibleLiveTimerPill(
    timerState: FocusTimerState,
    collapsed: Boolean,
    onToggleCollapsed: (Boolean) -> Unit,
    onNavigateToTimer: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!timerState.running) return

    val extras = LocalAspectColors.current
    val view = LocalView.current

    // Verify realtime countdown directly against endElapsedRealtimeMs so it never drifts across tabs
    var liveSecondsLeft by remember { mutableIntStateOf(timerState.secondsLeft) }
    LaunchedEffect(timerState.running, timerState.endElapsedRealtimeMs, timerState.secondsLeft) {
        if (!timerState.running || timerState.endElapsedRealtimeMs <= 0L) {
            liveSecondsLeft = timerState.secondsLeft
            return@LaunchedEffect
        }
        while (true) {
            val remainingMs = timerState.endElapsedRealtimeMs - SystemClock.elapsedRealtime()
            liveSecondsLeft = ((remainingMs + 999L) / 1000L).toInt().coerceAtLeast(0)
            delay(500L)
        }
    }

    val accent = if (timerState.phase == TimerPhase.WORK) extras.cyanAccent else extras.amberAccent
    var swipeAccum by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        contentAlignment = if (collapsed) Alignment.CenterEnd else Alignment.Center
    ) {
        AnimatedContent(
            targetState = collapsed,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "live_timer_pill_mode"
        ) { isCollapsed ->
            if (isCollapsed) {
                // Minimal corner chip
                Surface(
                    onClick = {
                        performLightTickHaptic(view)
                        onToggleCollapsed(false)
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = extras.barSurface.copy(alpha = 0.94f),
                    border = BorderStroke(1.2.dp, accent.copy(alpha = 0.7f)),
                    shadowElevation = 8.dp,
                    modifier = Modifier.testTag("live_timer_pill_collapsed")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                        Text(
                            text = formatTimerMMSS(liveSecondsLeft),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = accent
                        )
                        Icon(
                            imageVector = Icons.Default.ExpandLess,
                            contentDescription = "Expand live timer pill",
                            tint = extras.mutedText,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            } else {
                // Expanded compact live Focus pill (swipe horizontally or tap chevron to collapse)
                Surface(
                    onClick = {
                        performLightTickHaptic(view)
                        onNavigateToTimer()
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = extras.barSurface.copy(alpha = 0.94f),
                    border = BorderStroke(1.2.dp, accent.copy(alpha = 0.72f)),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .draggable(
                            orientation = Orientation.Horizontal,
                            state = rememberDraggableState { delta -> swipeAccum += delta },
                            onDragStopped = {
                                if (kotlin.math.abs(swipeAccum) > 72f) {
                                    performLightTickHaptic(view)
                                    onToggleCollapsed(true)
                                }
                                swipeAccum = 0f
                            }
                        )
                        .testTag("live_timer_pill_expanded")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.18f))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Timer,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (timerState.phase == TimerPhase.WORK) {
                                        timerState.activeTitle
                                    } else {
                                        "Break / Blind Recall"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Live Focus • Tap to open timer",
                                    fontSize = 10.sp,
                                    color = extras.mutedText,
                                    maxLines = 1
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = formatTimerMMSS(liveSecondsLeft),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Black,
                                color = accent,
                                modifier = Modifier.padding(end = 2.dp)
                            )
                            IconButton(
                                onClick = {
                                    performLightTickHaptic(view)
                                    onToggleCollapsed(true)
                                },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("live_timer_pill_collapse_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = "Collapse live timer pill",
                                    tint = extras.mutedText,
                                    modifier = Modifier.size(20.dp)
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
// 6C. Swipe-Right Schedule Launch Wrapper (>= 40% Width Threshold, Snap-Back)
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Wraps a Schedule block card with a smooth horizontal swipe-right gesture (`Orientation.Horizontal`)
 * so vertical scrolling never fights. Swiping past 40% of the card width triggers [onSwipeLaunchFocus]
 * and springs the card cleanly back to rest without removing the block!
 */
@Composable
fun SwipeToFocusScheduleWrapper(
    onSwipeLaunchFocus: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val extras = LocalAspectColors.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val offsetX = remember { Animatable(0f) }
    var liveDragX by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var cardWidthPx by remember { mutableFloatStateOf(1f) }
    var crossedThreshold by remember { mutableStateOf(false) }
    val latestOnSwipeLaunch by rememberUpdatedState(onSwipeLaunchFocus)

    val displayedOffsetX = if (isDragging) liveDragX else offsetX.value
    val progress = (displayedOffsetX / (cardWidthPx * 0.40f).coerceAtLeast(1f)).coerceIn(0f, 1.2f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { cardWidthPx = it.width.toFloat().coerceAtLeast(1f) }
    ) {
        // Revealed glowing "Start Focus →" track behind the card during swipe-right
        if (displayedOffsetX > 2f) {
            val activeGlow = progress >= 1f
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = (if (activeGlow) extras.emeraldAccent else extras.cyanAccent).copy(
                    alpha = (0.14f + progress.coerceAtMost(1f) * 0.24f)
                ),
                border = BorderStroke(
                    1.2.dp,
                    (if (activeGlow) extras.emeraldAccent else extras.cyanAccent).copy(alpha = 0.7f)
                ),
                modifier = Modifier.matchParentSize()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = if (activeGlow) extras.emeraldAccent else extras.cyanAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (activeGlow) "Release to Start Focus" else "Start Focus",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (activeGlow) extras.emeraldAccent else extras.cyanAccent
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = if (activeGlow) extras.emeraldAccent else extras.cyanAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Foreground Schedule card sliding right & snapping back cleanly
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(displayedOffsetX.roundToInt(), 0) }
                .draggable(
                    orientation = Orientation.Horizontal,
                    onDragStarted = {
                        isDragging = true
                        liveDragX = offsetX.value
                    },
                    state = rememberDraggableState { delta ->
                        val maxPull = cardWidthPx * 0.56f
                        val next = (liveDragX + delta).coerceIn(0f, maxPull)
                        liveDragX = next
                        val nowCrossed = next >= cardWidthPx * 0.40f
                        if (nowCrossed && !crossedThreshold) {
                            crossedThreshold = true
                            performClockTickHaptic(view)
                        } else if (!nowCrossed && crossedThreshold) {
                            crossedThreshold = false
                        }
                    },
                    onDragStopped = {
                        val finalX = liveDragX
                        val shouldLaunch = finalX >= cardWidthPx * 0.40f
                        crossedThreshold = false
                        isDragging = false
                        liveDragX = 0f
                        scope.launch {
                            offsetX.snapTo(finalX)
                            offsetX.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = 0.72f,
                                    stiffness = Spring.StiffnessMedium
                                )
                            )
                        }
                        if (shouldLaunch) {
                            performConfirmHaptic(view)
                            latestOnSwipeLaunch()
                        }
                    }
                )
        ) {
            content()
        }
    }
}
