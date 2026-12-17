package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.PI
import kotlin.math.sin

enum class DeskBackdropMode {
    FOCUS,
    DEEP_STUDY,
    BEDTIME_DIMMER,
    IDLE
}

private class AmbientParticle(
    var xNorm: Float,
    var yNorm: Float,
    var vx: Float,
    var vy: Float,
    var sizePxBase: Float,
    var phase: Float,
    var alphaScale: Float
)

private class RainRippleSlot(
    var xNorm: Float,
    var progress: Float,
    var speed: Float
)

/**
 * Procedural living ambient desk backdrop behind main screens:
 * - FOCUS: drifting warm dust motes + overhead desk lamp radial glow
 * - DEEP_STUDY: crisp angled rain streaks + subtle lo-fi bottom water ripples
 * - BEDTIME_DIMMER: deep amber starry night sky with slow sinusoidal star twinkle
 * - IDLE: calm, low-contrast breathing ambient gradient
 *
 * Battery & Jank Safeguards:
 * - Animation loop gated strictly on Lifecycle.State.STARTED (0% CPU backgrounded / screen-off)
 * - Fixed-size pre-allocated mutable particle pool (max 24 particles), mutated in place
 * - Cached Brush instances in drawWithCache (zero per-frame Brush/Paint/List allocations)
 * - Auto-pauses to a calm static gradient under Power Saver mode, ANIMATOR_DURATION_SCALE == 0f,
 *   or when the user toggles Living Backdrop -> Static in Settings.
 */
@Composable
fun LivingDeskBackdrop(
    mode: DeskBackdropMode,
    isDarkTheme: Boolean,
    enabled: Boolean,
    primaryAccent: Color,
    amberAccent: Color,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val localDensity = LocalDensity.current
    val rippleStroke = remember(localDensity) { Stroke(width = with(localDensity) { 1.dp.toPx() }) }

    var systemAllowsMotion by remember {
        mutableStateOf(!isPowerSaveModeActive(context) && isSystemAnimatorEnabled(context))
    }

    // Re-check power-save & system animator scale whenever returning to foreground
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                systemAllowsMotion = !isPowerSaveModeActive(context) && isSystemAnimatorEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val animateActive = enabled && systemAllowsMotion

    // Pre-allocated fixed particle pool (24 slots — never reallocated per frame)
    val particles = remember {
        Array(24) { i ->
            val h1 = ((i * 73 + 19) % 100) / 100f
            val h2 = ((i * 41 + 53) % 100) / 100f
            val h3 = ((i * 29 + 11) % 100) / 100f
            AmbientParticle(
                xNorm = h1,
                yNorm = h2,
                vx = 0.008f + h3 * 0.014f,
                vy = 0.010f + (1f - h3) * 0.018f,
                sizePxBase = 1.6f + (i % 4) * 0.9f,
                phase = h3 * (2f * PI.toFloat()),
                alphaScale = 0.35f + h2 * 0.55f
            )
        }
    }

    // Pre-allocated bottom lo-fi ripple slots (5 slots)
    val ripples = remember {
        Array(5) { i ->
            RainRippleSlot(
                xNorm = 0.12f + i * 0.19f,
                progress = i * 0.21f,
                speed = 0.28f + (i % 3) * 0.06f
            )
        }
    }

    var frameClockSec by remember { mutableFloatStateOf(0f) }
    var frameCounter by remember { mutableIntStateOf(0) }

    LaunchedEffect(lifecycleOwner, animateActive, mode) {
        if (!animateActive) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastNanos = 0L
            while (true) {
                withFrameNanos { nowNanos ->
                    if (lastNanos == 0L) {
                        lastNanos = nowNanos
                        return@withFrameNanos
                    }
                    val dt = ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    lastNanos = nowNanos
                    frameClockSec += dt

                    when (mode) {
                        DeskBackdropMode.FOCUS -> {
                            for (i in particles.indices) {
                                val p = particles[i]
                                p.xNorm += (p.vx * 0.55f + sin(frameClockSec * 0.7f + p.phase) * 0.006f) * dt
                                p.yNorm -= p.vy * 0.55f * dt
                                if (p.yNorm < -0.04f) {
                                    p.yNorm = 1.04f
                                    p.xNorm = ((p.xNorm + 0.37f) % 1f + 1f) % 1f
                                }
                                if (p.xNorm > 1.04f) p.xNorm -= 1.08f
                                if (p.xNorm < -0.04f) p.xNorm += 1.08f
                            }
                        }
                        DeskBackdropMode.DEEP_STUDY -> {
                            for (i in particles.indices) {
                                val p = particles[i]
                                p.xNorm -= 0.11f * dt
                                p.yNorm += (0.52f + p.vy * 8f) * dt
                                if (p.yNorm > 1.08f || p.xNorm < -0.08f) {
                                    p.yNorm = -0.06f
                                    p.xNorm = ((p.xNorm + 0.43f) % 1.15f + 1.15f) % 1.15f
                                }
                            }
                            for (i in ripples.indices) {
                                val r = ripples[i]
                                r.progress += r.speed * dt
                                if (r.progress >= 1f) {
                                    r.progress = 0f
                                    r.xNorm = ((r.xNorm + 0.29f) % 0.84f) + 0.08f
                                }
                            }
                        }
                        DeskBackdropMode.BEDTIME_DIMMER -> {
                            // Stars twinkle purely via frameClockSec + phase (minimal mutation)
                        }
                        DeskBackdropMode.IDLE -> {
                            // Gentle breathing glow via frameClockSec
                        }
                    }
                    frameCounter++
                }
            }
        }
    }

    // Pre-computed theme-tuned colors (allocated only when mode/theme changes)
    val glowTopColor = remember(mode, isDarkTheme, primaryAccent, amberAccent) {
        when (mode) {
            DeskBackdropMode.FOCUS -> if (isDarkTheme) amberAccent.copy(alpha = 0.24f) else amberAccent.copy(alpha = 0.18f)
            DeskBackdropMode.DEEP_STUDY -> if (isDarkTheme) primaryAccent.copy(alpha = 0.22f) else primaryAccent.copy(alpha = 0.14f)
            DeskBackdropMode.BEDTIME_DIMMER -> if (isDarkTheme) Color(0xFFD97706).copy(alpha = 0.20f) else Color(0xFFD97706).copy(alpha = 0.14f)
            DeskBackdropMode.IDLE -> if (isDarkTheme) primaryAccent.copy(alpha = 0.14f) else primaryAccent.copy(alpha = 0.09f)
        }
    }
    val glowBottomColor = remember(mode, isDarkTheme, primaryAccent, amberAccent) {
        when (mode) {
            DeskBackdropMode.FOCUS -> if (isDarkTheme) primaryAccent.copy(alpha = 0.10f) else primaryAccent.copy(alpha = 0.07f)
            DeskBackdropMode.DEEP_STUDY -> if (isDarkTheme) Color(0xFF38BDF8).copy(alpha = 0.14f) else Color(0xFF0284C7).copy(alpha = 0.09f)
            DeskBackdropMode.BEDTIME_DIMMER -> if (isDarkTheme) Color(0xFF1E1B4B).copy(alpha = 0.42f) else Color(0xFF78350F).copy(alpha = 0.10f)
            DeskBackdropMode.IDLE -> if (isDarkTheme) amberAccent.copy(alpha = 0.09f) else amberAccent.copy(alpha = 0.06f)
        }
    }
    val particleTint = remember(mode, isDarkTheme, primaryAccent, amberAccent) {
        when (mode) {
            DeskBackdropMode.FOCUS -> if (isDarkTheme) Color(0xFFFDE68A) else Color(0xFFB45309)
            DeskBackdropMode.DEEP_STUDY -> if (isDarkTheme) Color(0xFFBAE6FD) else Color(0xFF0369A1)
            DeskBackdropMode.BEDTIME_DIMMER -> if (isDarkTheme) Color(0xFFFCD34D) else Color(0xFFB45309)
            DeskBackdropMode.IDLE -> if (isDarkTheme) primaryAccent else primaryAccent
        }
    }
    val scrimTint = remember(mode, isDarkTheme) {
        when {
            mode == DeskBackdropMode.BEDTIME_DIMMER && isDarkTheme -> Color(0xFF0D0906).copy(alpha = 0.28f)
            mode == DeskBackdropMode.BEDTIME_DIMMER && !isDarkTheme -> Color(0xFFFFFBEB).copy(alpha = 0.18f)
            isDarkTheme -> Color(0xFF020617).copy(alpha = 0.14f)
            else -> Color(0xFFF8FAFC).copy(alpha = 0.16f)
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)
                val topLampBrush = Brush.radialGradient(
                    colors = listOf(glowTopColor, Color.Transparent),
                    center = Offset(w * 0.5f, h * 0.08f),
                    radius = w * 0.92f
                )
                val bottomWashBrush = Brush.radialGradient(
                    colors = listOf(glowBottomColor, Color.Transparent),
                    center = Offset(w * 0.82f, h * 0.88f),
                    radius = w * 0.85f
                )
                onDrawBehind {
                    // Subtle ambient scrim ensuring crisp legibility over wallpapers
                    drawRect(color = scrimTint)

                    val breathAlpha = if (animateActive) {
                        0.82f + 0.18f * sin(frameClockSec * 0.85f)
                    } else {
                        0.85f
                    }
                    drawRect(brush = topLampBrush, alpha = breathAlpha)
                    drawRect(brush = bottomWashBrush, alpha = 1f)
                }
            }
    ) {
        // Read frameCounter so Canvas redraws smoothly while keeping cached brushes above intact
        @Suppress("UNUSED_VARIABLE")
        val tick = frameCounter
        if (!animateActive) return@Canvas

        val w = size.width
        val h = size.height
        val densityScale = density

        when (mode) {
            DeskBackdropMode.FOCUS -> {
                // Soft drifting warm desk dust motes
                for (i in particles.indices) {
                    val p = particles[i]
                    val shimmer = 0.55f + 0.45f * sin(frameClockSec * 1.4f + p.phase)
                    val alpha = (p.alphaScale * shimmer * if (isDarkTheme) 0.46f else 0.30f).coerceIn(0.04f, 0.6f)
                    val radius = p.sizePxBase * densityScale
                    val cx = p.xNorm * w
                    val cy = p.yNorm * h
                    drawCircle(
                        color = particleTint.copy(alpha = alpha * 0.35f),
                        radius = radius * 2.2f,
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = particleTint.copy(alpha = alpha),
                        radius = radius,
                        center = Offset(cx, cy)
                    )
                }
            }
            DeskBackdropMode.DEEP_STUDY -> {
                // Crisp angled rain streaks
                val streakLen = 22f * densityScale
                val dx = -5.5f * densityScale
                val strokeW = 1.15f * densityScale
                val rainBaseAlpha = if (isDarkTheme) 0.28f else 0.20f
                for (i in particles.indices) {
                    val p = particles[i]
                    val x = p.xNorm * w
                    val y = p.yNorm * h
                    drawLine(
                        color = particleTint.copy(alpha = (p.alphaScale * rainBaseAlpha).coerceIn(0.06f, 0.36f)),
                        start = Offset(x, y),
                        end = Offset(x + dx, y + streakLen),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                }
                // Subtle lo-fi water ripples along bottom edge
                val rippleY = h * 0.94f
                for (i in ripples.indices) {
                    val r = ripples[i]
                    val fade = (1f - r.progress).coerceIn(0f, 1f)
                    val radius = (8f + r.progress * 38f) * densityScale
                    drawCircle(
                        color = particleTint.copy(alpha = fade * if (isDarkTheme) 0.24f else 0.16f),
                        radius = radius,
                        center = Offset(r.xNorm * w, rippleY),
                        style = rippleStroke
                    )
                }
            }
            DeskBackdropMode.BEDTIME_DIMMER -> {
                // Slow sinusoidal starry sky in upper 70% of viewport
                val starBaseAlpha = if (isDarkTheme) 0.65f else 0.32f
                for (i in particles.indices) {
                    val p = particles[i]
                    val twinkle = 0.25f + 0.75f * (0.5f + 0.5f * sin(frameClockSec * (0.6f + (i % 4) * 0.2f) + p.phase))
                    val alpha = (p.alphaScale * twinkle * starBaseAlpha).coerceIn(0.05f, 0.72f)
                    val cx = p.xNorm * w
                    val cy = p.yNorm * h * 0.72f
                    val r = (p.sizePxBase * 0.72f) * densityScale
                    drawCircle(
                        color = particleTint.copy(alpha = alpha * 0.3f),
                        radius = r * 2.4f,
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = particleTint.copy(alpha = alpha),
                        radius = r,
                        center = Offset(cx, cy)
                    )
                }
            }
            DeskBackdropMode.IDLE -> {
                // Minimal subtle ambient motes (first 10 particles only)
                val idleAlpha = if (isDarkTheme) 0.20f else 0.14f
                for (i in 0 until 10) {
                    val p = particles[i]
                    val pulse = 0.5f + 0.5f * sin(frameClockSec * 0.75f + p.phase)
                    drawCircle(
                        color = particleTint.copy(alpha = p.alphaScale * pulse * idleAlpha),
                        radius = p.sizePxBase * 0.85f * densityScale,
                        center = Offset(p.xNorm * w, p.yNorm * h)
                    )
                }
            }
        }
    }
}
