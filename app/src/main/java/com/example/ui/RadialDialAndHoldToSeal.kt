package com.example.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.formatTimerMMSS
import com.example.timer.FocusTimerState
import com.example.timer.TimerPhase
import com.example.ui.theme.LocalAspectColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private const val DIAL_MIN_MINUTES = 5
private const val DIAL_MAX_MINUTES = 180
private const val DIAL_STEP_MINUTES = 5

/**
 * Interactive Rotary Brass / Neon Focus Dial (5..180 min in 5-min steps):
 * - Incremental atan2 angular deltas normalized to [-PI, PI] (zero 0°/360° wrap glitches)
 * - Cleanly consumes drag gestures inside the dial ring so parent scrolling never fights
 * - Fires CLOCK_TICK haptic strictly when crossing a 5-minute step boundary
 * - Locks dial dragging while running and switches to a smooth live countdown arc
 * - Includes -5m / +5m accessibility fine buttons
 */
@Composable
fun RadialFocusDial(
    timerState: FocusTimerState,
    onDurationMinutesChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    val view = LocalView.current

    val currentMinutes = ((timerState.secondsLeft + 59) / 60).coerceIn(DIAL_MIN_MINUTES, DIAL_MAX_MINUTES)
    val snappedMinutes = ((currentMinutes + 2) / DIAL_STEP_MINUTES * DIAL_STEP_MINUTES)
        .coerceIn(DIAL_MIN_MINUTES, DIAL_MAX_MINUTES)

    val latestRunning by rememberUpdatedState(timerState.running)
    val latestMinutes by rememberUpdatedState(snappedMinutes)
    val latestOnChange by rememberUpdatedState(onDurationMinutesChanged)

    var isDialDragging by remember { mutableStateOf(false) }

    val targetFraction = if (timerState.running) {
        timerState.progress.coerceIn(0f, 1f)
    } else {
        ((snappedMinutes - DIAL_MIN_MINUTES).toFloat() / (DIAL_MAX_MINUTES - DIAL_MIN_MINUTES).toFloat())
            .coerceIn(0f, 1f)
    }

    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "radial_dial_fraction"
    )

    val ringPrimary = if (timerState.phase == TimerPhase.WORK) extras.cyanAccent else extras.amberAccent
    val brassHighlight = extras.amberAccent
    val trackColor = extras.glassBorder

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(248.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (latestRunning) return@awaitEachGesture

                        val center = Offset(size.width * 0.5f, size.height * 0.5f)
                        val touchDist = hypot(down.position.x - center.x, down.position.y - center.y)
                        val outerR = size.width * 0.5f
                        val innerR = size.width * 0.23f
                        // Engage rotary drag only when touching on or near the dial ring
                        if (touchDist < innerR || touchDist > outerR * 1.08f) {
                            return@awaitEachGesture
                        }

                        down.consume()
                        isDialDragging = true

                        var prevAngle = atan2(
                            (down.position.y - center.y).toDouble(),
                            (down.position.x - center.x).toDouble()
                        )
                        // Continuous accumulator in minutes so 1 full turn = 180 minutes
                        var accumulatedMinutes = latestMinutes.toFloat()
                        var lastHapticStep = latestMinutes / DIAL_STEP_MINUTES

                        try {
                            while (true) {
                                val event = awaitPointerEvent(pass = PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                change.consume()
                                if (latestRunning) break

                                val curAngle = atan2(
                                    (change.position.y - center.y).toDouble(),
                                    (change.position.x - center.x).toDouble()
                                )
                                // Normalize incremental delta strictly to [-PI, PI]
                                var delta = curAngle - prevAngle
                                while (delta > PI) delta -= 2.0 * PI
                                while (delta < -PI) delta += 2.0 * PI
                                prevAngle = curAngle

                                // Full 360° turn spans 175 minutes (5..180)
                                val deltaMinutes = ((delta / (2.0 * PI)) * (DIAL_MAX_MINUTES - DIAL_MIN_MINUTES)).toFloat()
                                accumulatedMinutes = (accumulatedMinutes + deltaMinutes)
                                    .coerceIn(DIAL_MIN_MINUTES.toFloat(), DIAL_MAX_MINUTES.toFloat())

                                val newStep = (accumulatedMinutes / DIAL_STEP_MINUTES.toFloat()).roundToInt()
                                val snapped = (newStep * DIAL_STEP_MINUTES)
                                    .coerceIn(DIAL_MIN_MINUTES, DIAL_MAX_MINUTES)
                                val clampedStep = snapped / DIAL_STEP_MINUTES

                                if (clampedStep != lastHapticStep) {
                                    lastHapticStep = clampedStep
                                    performClockTickHaptic(view)
                                    latestOnChange(snapped)
                                }
                            }
                        } finally {
                            isDialDragging = false
                        }
                    }
                }
                .semantics {
                    contentDescription = if (timerState.running) {
                        "Active focus countdown ${formatTimerMMSS(timerState.secondsLeft)}"
                    } else {
                        "Rotary focus duration dial set to $snappedMinutes minutes. Drag ring or use plus and minus buttons."
                    }
                }
                .testTag("radial_focus_dial")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 12.dp.toPx()
                val ringInset = 22.dp.toPx()
                val arcSize = Size(size.width - ringInset * 2f, size.height - ringInset * 2f)
                val topLeft = Offset(ringInset, ringInset)
                val center = Offset(size.width * 0.5f, size.height * 0.5f)
                val radius = arcSize.width * 0.5f

                // Outer brass bezel hairline
                drawCircle(
                    color = brassHighlight.copy(alpha = if (isDialDragging) 0.55f else 0.24f),
                    radius = radius + 12.dp.toPx(),
                    center = center,
                    style = Stroke(width = 1.2.dp.toPx())
                )

                // 36 precision tick marks (every 5 minutes around the dial)
                for (i in 0 until 36) {
                    val angleRad = (-90.0 + i * 10.0) * (PI / 180.0)
                    val isMajor = i % 3 == 0 // every 15 min
                    val tickInner = radius + if (isMajor) 5.dp.toPx() else 7.dp.toPx()
                    val tickOuter = radius + if (isMajor) 14.dp.toPx() else 11.dp.toPx()
                    val tickAlpha = if (isMajor) 0.52f else 0.25f
                    drawLine(
                        color = (if (isMajor) brassHighlight else trackColor).copy(alpha = tickAlpha),
                        start = Offset(
                            center.x + cos(angleRad).toFloat() * tickInner,
                            center.y + sin(angleRad).toFloat() * tickInner
                        ),
                        end = Offset(
                            center.x + cos(angleRad).toFloat() * tickOuter,
                            center.y + sin(angleRad).toFloat() * tickOuter
                        ),
                        strokeWidth = if (isMajor) 1.8.dp.toPx() else 1.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Base recessed track
                drawArc(
                    color = trackColor.copy(alpha = 0.55f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )

                // Active brass-to-neon sweep arc (rotated -90° so sweepGradient starts cleanly at 12 o'clock)
                val sweepDeg = (360f * animatedFraction).coerceIn(3f, 360f)
                val arcBrush = Brush.sweepGradient(
                    0.0f to brassHighlight,
                    0.5f to ringPrimary,
                    1.0f to brassHighlight,
                    center = center
                )
                rotate(degrees = -90f, pivot = center) {
                    drawArc(
                        brush = arcBrush,
                        startAngle = 0f,
                        sweepAngle = sweepDeg,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                }

                // Tactile brass/neon rotary thumb knob (pulses when dragged, sleek glow dot when running)
                val thumbAngleRad = (-90.0 + sweepDeg.toDouble()) * (PI / 180.0)
                val thumbPos = Offset(
                    center.x + cos(thumbAngleRad).toFloat() * radius,
                    center.y + sin(thumbAngleRad).toFloat() * radius
                )
                val knobRadius = if (timerState.running) 7.dp.toPx() else if (isDialDragging) 12.dp.toPx() else 10.dp.toPx()
                drawCircle(
                    color = ringPrimary.copy(alpha = if (isDialDragging || timerState.running) 0.34f else 0.22f),
                    radius = knobRadius * 1.7f,
                    center = thumbPos
                )
                drawCircle(
                    color = if (timerState.running) ringPrimary else brassHighlight,
                    radius = knobRadius,
                    center = thumbPos
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.9f),
                    radius = knobRadius * 0.42f,
                    center = thumbPos
                )
            }

            // Center Tabular Countdown Readout
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 28.dp)
            ) {
                Text(
                    text = if (timerState.phase == TimerPhase.WORK) {
                        timerState.activeTitle.uppercase()
                    } else {
                        "BREAK / BLIND RECALL"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = brassHighlight,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = formatTimerMMSS(timerState.secondsLeft),
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("timer_display_text")
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (timerState.running) {
                        "DIAL LOCKED • LIVE ARC"
                    } else if (isDialDragging) {
                        "${snappedMinutes}m • RELEASE TO SET"
                    } else {
                        "ROTATE RING • 5–180M"
                    },
                    fontSize = 9.sp,
                    letterSpacing = 0.8.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isDialDragging) brassHighlight else extras.mutedText
                )
            }
        }

        // Accessibility & Precision +/- 5m Fine Controls (disabled while actively running)
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    val next = (snappedMinutes - DIAL_STEP_MINUTES).coerceAtLeast(DIAL_MIN_MINUTES)
                    if (next != snappedMinutes) {
                        performClockTickHaptic(view)
                        onDurationMinutesChanged(next)
                    }
                },
                enabled = !timerState.running && snappedMinutes > DIAL_MIN_MINUTES,
                shape = CircleShape,
                border = BorderStroke(1.dp, extras.glassBorder),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("dial_minus_5_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Remove,
                    contentDescription = "Decrease focus duration by 5 minutes",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(3.dp))
                Text("5m", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = extras.inputSurface,
                border = BorderStroke(1.dp, if (timerState.running) ringPrimary.copy(alpha = 0.45f) else extras.glassBorder)
            ) {
                Text(
                    text = if (timerState.running) {
                        "${(timerState.progress * 100).roundToInt()}% elapsed"
                    } else {
                        "$snappedMinutes min target"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (timerState.running) ringPrimary else extras.mutedText,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            OutlinedButton(
                onClick = {
                    val next = (snappedMinutes + DIAL_STEP_MINUTES).coerceAtMost(DIAL_MAX_MINUTES)
                    if (next != snappedMinutes) {
                        performClockTickHaptic(view)
                        onDurationMinutesChanged(next)
                    }
                },
                enabled = !timerState.running && snappedMinutes < DIAL_MAX_MINUTES,
                shape = CircleShape,
                border = BorderStroke(1.dp, extras.glassBorder),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("dial_plus_5_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Increase focus duration by 5 minutes",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(3.dp))
                Text("5m", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 3B. Hold-to-Seal Gesture Button (1000ms Radial Fill + Progressive Haptics)
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Reusable Hold-to-Seal tactile button for high-commitment actions (Focus Shield Panic Lock,
 * sealing tough daily habits / Complete Day).
 * - 1000ms press-and-hold radial fill with progressive haptics at 33%, 66%, and CONFIRM at 100%
 * - Smooth spring-back to 0% if released early or dragged outside touch slop
 * - Clear visual prompt ("Hold to Seal") + TalkBack accessibility click fallback
 */
@Composable
fun HoldToSealButton(
    label: String,
    holdingPrompt: String = "Hold to Seal...",
    accentColor: Color,
    contentColor: Color,
    icon: ImageVector = Icons.Default.Lock,
    enabled: Boolean = true,
    holdDurationMs: Long = 1000L,
    testTagName: String = "hold_to_seal_button",
    onSealed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var isHolding by remember { mutableStateOf(false) }
    var burstCount by remember { mutableIntStateOf(0) }

    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnSealed by rememberUpdatedState(onSealed)

    val scale by animateFloatAsState(
        targetValue = if (isHolding) 0.965f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 500f),
        label = "hold_seal_scale"
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "$label. Press and hold for 1 second, or double-tap with TalkBack to seal."
                stateDescription = if (isHolding) "Sealing ${(progress.value * 100).roundToInt()} percent" else "Ready"
                onClick(label = label) {
                    if (latestEnabled) {
                        // WaxSealCompletionBurst fires the single CONFIRM haptic when burstCount increments
                        burstCount++
                        latestOnSealed()
                        true
                    } else {
                        false
                    }
                }
            }
            .pointerInput(holdDurationMs) {
                var resetJob: Job? = null
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!latestEnabled) return@awaitEachGesture

                    resetJob?.cancel()
                    isHolding = true
                    var sealed = false
                    val slopPx = viewConfiguration.touchSlop

                    val holdJob: Job = scope.launch {
                        val stepMs = 16L
                        val totalSteps = (holdDurationMs / stepMs).coerceAtLeast(1L)
                        var fired33 = false
                        var fired66 = false
                        progress.snapTo(0f)

                        for (step in 1..totalSteps) {
                            delay(stepMs)
                            val frac = (step.toFloat() / totalSteps.toFloat()).coerceIn(0f, 1f)
                            progress.snapTo(frac)
                            if (!fired33 && frac >= 0.33f) {
                                fired33 = true
                                performLightTickHaptic(view)
                            }
                            if (!fired66 && frac >= 0.66f) {
                                fired66 = true
                                performClockTickHaptic(view)
                            }
                        }

                        sealed = true
                        isHolding = false
                        burstCount++
                        latestOnSealed()
                        delay(160L)
                        progress.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f)
                        )
                    }

                    // Track pointer explicitly: cancel if lifted, consumed by parent scroll, dragged past touch slop, or moved out of bounds
                    var cancelledOrLifted = false
                    while (!cancelledOrLifted) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            if (sealed) change?.consume()
                            cancelledOrLifted = true
                        } else if (change.isConsumed) {
                            cancelledOrLifted = true
                        } else {
                            val dist = hypot(
                                change.position.x - down.position.x,
                                change.position.y - down.position.y
                            )
                            val outOfBounds = change.position.x < -slopPx ||
                                change.position.x > size.width + slopPx ||
                                change.position.y < -slopPx ||
                                change.position.y > size.height + slopPx
                            if (dist > slopPx * 1.5f || outOfBounds) {
                                cancelledOrLifted = true
                            }
                        }
                    }

                    if (!sealed) {
                        holdJob.cancel()
                        isHolding = false
                        resetJob = scope.launch {
                            progress.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(dampingRatio = 0.68f, stiffness = 450f)
                            )
                        }
                    }
                }
            }
            .testTag(testTagName)
    ) {
        val fillFrac = progress.value.coerceIn(0f, 1f)

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = accentColor.copy(alpha = if (enabled) 0.16f else 0.08f),
            border = BorderStroke(
                width = if (isHolding) 1.6.dp else 1.1.dp,
                color = accentColor.copy(alpha = if (enabled) (0.55f + fillFrac * 0.45f) else 0.25f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                contentAlignment = Alignment.Center
            ) {
                // Smooth horizontal progress wash behind label
                Canvas(modifier = Modifier.matchParentSize()) {
                    if (fillFrac > 0.005f) {
                        drawRect(
                            color = accentColor.copy(alpha = 0.26f + fillFrac * 0.62f),
                            size = Size(size.width * fillFrac, size.height)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    // Radial Seal Ring around icon
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawCircle(
                                color = accentColor.copy(alpha = 0.25f),
                                style = Stroke(width = 2.2.dp.toPx())
                            )
                            if (fillFrac > 0f) {
                                drawArc(
                                    color = if (fillFrac > 0.6f) contentColor else accentColor,
                                    startAngle = -90f,
                                    sweepAngle = 360f * fillFrac,
                                    useCenter = false,
                                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                        }
                        Icon(
                            imageVector = if (fillFrac >= 0.99f) Icons.Default.Check else icon,
                            contentDescription = null,
                            tint = if (fillFrac > 0.55f) contentColor else accentColor,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    Spacer(Modifier.width(8.dp))

                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = if (isHolding) "$holdingPrompt ${(fillFrac * 100).roundToInt()}%" else label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (fillFrac > 0.55f) contentColor else accentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!isHolding) {
                            Text(
                                text = "Hold to Seal",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = accentColor.copy(alpha = 0.78f),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Tactile Wax-Seal Completion Burst overlay when 100% sealed
        WaxSealCompletionBurst(
            burstTrigger = burstCount,
            accentColor = accentColor,
            modifier = Modifier
                .matchParentSize()
        )
    }
}
