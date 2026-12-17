package com.example.ui

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.data.requiredHabitsForStreak
import com.example.ui.theme.LocalAspectColors
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private class FlameSpark(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var life: Float = 0f,
    var maxLife: Float = 0.65f,
    var radiusDp: Float = 2f,
    var isGold: Boolean = true
)

/**
 * Living Streak Flame & Desk Companion placed inside a fixed 44.dp x 44.dp slot
 * (`graphicsLayer { clip = false }` for outer glow so intensity never shifts header layout).
 *
 * - Scales flame height & glow radius proportionally with today's completed habits (0..6)
 * - Soft amber "at-risk" flicker ONLY when currentStreak > 0, completedHabits < 4, AND
 *   local time >= 7:00 PM (re-checked on ON_RESUME and clock ticks)
 * - Bursts up to 20 recycled spark particles on Focus completion or tap (250ms debounce)
 * - Opens a compact streak status popover on tap
 */
@Composable
fun LivingStreakFlameCompanion(
    streakCount: Long,
    completedHabitsToday: Int,
    totalHabitsToday: Int = 6,
    clockTickMs: Long,
    focusBurstTrigger: Int,
    onOpenStreakTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var showPopover by remember { mutableStateOf(false) }
    var lastTapRealtimeMs by remember { mutableLongStateOf(0L) }
    var resumeTick by remember { mutableIntStateOf(0) }

    // Re-check local hour & animator scale on ON_RESUME
    var animEnabled by remember { mutableStateOf(isSystemAnimatorEnabled(context)) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTick++
                animEnabled = isSystemAnimatorEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val localHour = remember(clockTickMs, resumeTick) {
        Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    }

    val safeTotalHabits = totalHabitsToday.coerceAtLeast(1)
    val requiredForStreak = requiredHabitsForStreak(safeTotalHabits)
    val clampedHabits = completedHabitsToday.coerceIn(0, safeTotalHabits)
    val habitRatio = (clampedHabits.toFloat() / safeTotalHabits.toFloat()).coerceIn(0f, 1f)
    val isAtRisk = streakCount > 0L && clampedHabits < requiredForStreak && localHour >= 19

    // Pre-allocated pool of 20 recycled spark particles + reusable Path objects
    val sparks = remember { Array(20) { FlameSpark() } }
    val outerFlamePath = remember { Path() }
    val innerFlamePath = remember { Path() }

    var phaseSec by remember { mutableFloatStateOf(0f) }
    var drawTick by remember { mutableIntStateOf(0) }

    fun triggerSparkBurst() {
        for (i in sparks.indices) {
            val s = sparks[i]
            val angle = (-PI.toFloat() * 0.88f) + (i.toFloat() / sparks.size.toFloat()) * (PI.toFloat() * 0.76f) +
                (((i * 31) % 7) - 3) * 0.04f
            val speed = 42f + ((i * 19) % 34)
            s.active = true
            s.x = 0f
            s.y = -4f
            s.vx = cos(angle) * speed
            s.vy = sin(angle) * speed - 18f
            s.life = 0f
            s.maxLife = 0.48f + (i % 5) * 0.08f
            s.radiusDp = 1.6f + (i % 3) * 0.7f
            s.isGold = i % 2 == 0
        }
    }

    // Burst sparks automatically whenever a Focus work session finishes
    LaunchedEffect(focusBurstTrigger) {
        if (focusBurstTrigger > 0) {
            triggerSparkBurst()
        }
    }

    // Lifecycle-gated frame loop (0% CPU when app is backgrounded)
    LaunchedEffect(lifecycleOwner, animEnabled) {
        if (!animEnabled) return@LaunchedEffect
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
                    phaseSec += dt

                    for (i in sparks.indices) {
                        val s = sparks[i]
                        if (s.active) {
                            s.life += dt
                            if (s.life >= s.maxLife) {
                                s.active = false
                            } else {
                                s.x += s.vx * dt
                                s.y += s.vy * dt
                                s.vy += 45f * dt // gentle gravity
                            }
                        }
                    }
                    drawTick++
                }
            }
        }
    }

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(44.dp)
            .graphicsLayer { clip = false }
            .deskSpringPress(interactionSource, pressedScale = 0.90f)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastTapRealtimeMs >= 250L) {
                        lastTapRealtimeMs = now
                        performLightTickHaptic(view)
                        triggerSparkBurst()
                        showPopover = true
                    }
                }
            )
            .semantics {
                role = Role.Button
                contentDescription = if (isAtRisk) {
                    "Streak flame at risk. $streakCount day streak, $clampedHabits of $safeTotalHabits habits completed today. Tap for streak status."
                } else {
                    "Streak flame. $streakCount day streak, $clampedHabits of $safeTotalHabits habits completed today. Tap for streak status."
                }
            }
            .testTag("living_streak_flame")
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { clip = false }
        ) {
            @Suppress("UNUSED_VARIABLE")
            val frame = drawTick

            val cx = size.width * 0.5f
            val baseY = size.height * 0.80f
            val d = density

            val flicker = if (animEnabled) {
                if (isAtRisk) {
                    // Noticeable nervous amber flicker when at-risk past 7 PM
                    0.78f + 0.22f * sin(phaseSec * 9.5f) * cos(phaseSec * 4.3f)
                } else {
                    0.92f + 0.08f * sin(phaseSec * 4.2f)
                }
            } else {
                1f
            }

            val swayX = if (animEnabled) {
                sin(phaseSec * (if (isAtRisk) 7.5f else 3.2f)) * (1.8f * d)
            } else {
                0f
            }

            // Height & glow scale smoothly with today's completed habits (0..6)
            val intensityScale = (0.64f + habitRatio * 0.44f) * flicker
            val flameH = (19.dp.toPx() * intensityScale).coerceIn(11.dp.toPx(), 25.dp.toPx())
            val flameW = (11.5.dp.toPx() * (0.76f + habitRatio * 0.30f)).coerceIn(8.dp.toPx(), 15.dp.toPx())
            val glowRadius = (16.dp.toPx() + habitRatio * 10.dp.toPx()) * flicker

            val outerGlowColor = when {
                isAtRisk -> Color(0xFFF59E0B)
                clampedHabits >= requiredForStreak -> extras.amberAccent
                streakCount > 0L -> Color(0xFFFB923C)
                else -> extras.cyanAccent.copy(alpha = 0.7f)
            }
            val coreColor = if (isAtRisk) Color(0xFFFEF08A) else Color(0xFFFFFBEB)
            val midColor = if (isAtRisk) Color(0xFFD97706) else Color(0xFFF97316)

            // Unclipped soft outer halo (3 layered concentric circles — zero Brush/List allocation per frame)
            val haloCenter = Offset(cx, baseY - flameH * 0.45f)
            val haloPeakAlpha = if (isAtRisk) 0.36f * flicker else 0.28f + habitRatio * 0.14f
            drawCircle(
                color = outerGlowColor.copy(alpha = haloPeakAlpha * 0.28f),
                radius = glowRadius,
                center = haloCenter
            )
            drawCircle(
                color = outerGlowColor.copy(alpha = haloPeakAlpha * 0.48f),
                radius = glowRadius * 0.68f,
                center = haloCenter
            )
            drawCircle(
                color = outerGlowColor.copy(alpha = haloPeakAlpha * 0.72f),
                radius = glowRadius * 0.38f,
                center = haloCenter
            )

            // Subtle brass wick / lamp pedestal base
            drawLine(
                color = outerGlowColor.copy(alpha = 0.65f),
                start = Offset(cx - 6.dp.toPx(), baseY + 2.dp.toPx()),
                end = Offset(cx + 6.dp.toPx(), baseY + 2.dp.toPx()),
                strokeWidth = 2.dp.toPx()
            )

            // Outer teardrop flame silhouette (reusing pre-allocated Path — zero per-frame allocations)
            outerFlamePath.reset()
            outerFlamePath.moveTo(cx, baseY)
            outerFlamePath.cubicTo(
                cx - flameW, baseY - flameH * 0.16f,
                cx - flameW * 0.72f, baseY - flameH * 0.68f,
                cx + swayX, baseY - flameH
            )
            outerFlamePath.cubicTo(
                cx + flameW * 0.72f, baseY - flameH * 0.68f,
                cx + flameW, baseY - flameH * 0.16f,
                cx, baseY
            )
            outerFlamePath.close()

            drawPath(
                path = outerFlamePath,
                color = midColor
            )

            // Warm upper-flame highlight layer reusing innerFlamePath before inner core
            val midH = flameH * 0.82f
            val midW = flameW * 0.76f
            innerFlamePath.reset()
            innerFlamePath.moveTo(cx, baseY - 0.8.dp.toPx())
            innerFlamePath.cubicTo(
                cx - midW, baseY - midH * 0.20f,
                cx - midW * 0.65f, baseY - midH * 0.70f,
                cx + swayX * 0.78f, baseY - midH
            )
            innerFlamePath.cubicTo(
                cx + midW * 0.65f, baseY - midH * 0.70f,
                cx + midW, baseY - midH * 0.20f,
                cx, baseY - 0.8.dp.toPx()
            )
            innerFlamePath.close()
            drawPath(
                path = innerFlamePath,
                color = outerGlowColor.copy(alpha = 0.90f)
            )

            // Bright inner flame core
            val innerH = flameH * 0.56f
            val innerW = flameW * 0.48f
            innerFlamePath.reset()
            innerFlamePath.moveTo(cx, baseY - 1.5.dp.toPx())
            innerFlamePath.cubicTo(
                cx - innerW, baseY - innerH * 0.25f,
                cx - innerW * 0.5f, baseY - innerH * 0.72f,
                cx + swayX * 0.45f, baseY - innerH
            )
            innerFlamePath.cubicTo(
                cx + innerW * 0.5f, baseY - innerH * 0.72f,
                cx + innerW, baseY - innerH * 0.25f,
                cx, baseY - 1.5.dp.toPx()
            )
            innerFlamePath.close()

            drawPath(
                path = innerFlamePath,
                color = coreColor.copy(alpha = 0.92f)
            )

            // Recycled spark particles (up to 20)
            for (i in sparks.indices) {
                val s = sparks[i]
                if (!s.active) continue
                val fade = (1f - (s.life / s.maxLife)).coerceIn(0f, 1f)
                drawCircle(
                    color = (if (s.isGold) Color(0xFFFDE68A) else outerGlowColor).copy(alpha = fade),
                    radius = (s.radiusDp * (0.4f + 0.6f * fade)) * d,
                    center = Offset(cx + s.x * d, (baseY - flameH * 0.5f) + s.y * d)
                )
            }
        }

        // Compact numeric streak badge overlaid cleanly at bottom-right inside the 44dp slot
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (isAtRisk) Color(0xFFD97706) else extras.amberAccent,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 1.dp, end = 1.dp)
        ) {
            Text(
                text = "${streakCount}d",
                fontSize = 9.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Black,
                color = Color(0xFF0F172A),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }

        // Quick Streak Companion Status Popover
        DropdownMenu(
            expanded = showPopover,
            onDismissRequest = { showPopover = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .width(236.dp)
                .testTag("streak_flame_popover")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isAtRisk) "Flame Flickering!" else "Desk Companion",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isAtRisk) extras.amberAccent else MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = extras.amberAccent.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "${streakCount}d Streak",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = extras.amberAccent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }

                val remainingNeeded = (requiredForStreak - clampedHabits).coerceAtLeast(0)
                Text(
                    text = when {
                        isAtRisk -> "Past 7:00 PM with $clampedHabits/$safeTotalHabits habits done. Finish $remainingNeeded more to protect your ${streakCount}d streak!"
                        clampedHabits >= requiredForStreak -> "Today's flame is blazing ($clampedHabits/$safeTotalHabits habits sealed)! Streak secured."
                        else -> "Today's progress: $clampedHabits/$safeTotalHabits habits. Complete $remainingNeeded more to ignite full flame."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText
                )

                HorizontalDivider(color = extras.glassBorder)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            showPopover = false
                            onOpenStreakTab()
                        }
                    ) {
                        Text(
                            text = "Open Streak & Habits",
                            color = extras.cyanAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
