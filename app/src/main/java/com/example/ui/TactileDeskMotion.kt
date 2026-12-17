package com.example.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ─────────────────────────────────────────────────────────────────────────────
// API-Safe Haptics & System Power/Motion Queries (Min SDK 26 Safe)
// ─────────────────────────────────────────────────────────────────────────────

fun performConfirmHaptic(view: View) {
    val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HapticFeedbackConstants.CONFIRM
    } else {
        HapticFeedbackConstants.CONTEXT_CLICK
    }
    val handled = runCatching { view.performHapticFeedback(constant) }.getOrDefault(false)
    if (!handled) {
        runCatching { view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
    }
}

fun performClockTickHaptic(view: View) {
    runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
}

fun performLightTickHaptic(view: View) {
    val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        HapticFeedbackConstants.TEXT_HANDLE_MOVE
    } else {
        HapticFeedbackConstants.CLOCK_TICK
    }
    runCatching { view.performHapticFeedback(constant) }
}

fun isSystemAnimatorEnabled(context: Context): Boolean {
    return runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) > 0f
    }.getOrDefault(true)
}

fun isPowerSaveModeActive(context: Context): Boolean {
    return runCatching {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isPowerSaveMode == true
    }.getOrDefault(false)
}

// ─────────────────────────────────────────────────────────────────────────────
// 1A. Tactile Card Spring Press (Scroll-Safe — Zero pointerInput Hijack)
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Adds a tactile spring depression on press using [InteractionSource] without
 * interfering with LazyColumn/vertical scrolling gestures.
 */
fun Modifier.deskSpringPress(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.968f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.65f,
            stiffness = 500f
        ),
        label = "desk_spring_press"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 1B. Shared Lifecycle-Aware Gyro Metallic Foil Sheen Provider
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Single shared tilt sensor provider registered strictly on ON_RESUME and unregistered on ON_PAUSE.
 * Prefers TYPE_GRAVITY -> TYPE_ROTATION_VECTOR -> TYPE_ACCELEROMETER -> static subtle fallback.
 * Exposes a low-pass-filtered StateFlow<Offset> in [-1f, 1f] plus a Draw-phase-only snapshot read
 * so metallic foil sheen sweeps with zero recompositions.
 */
@Stable
class DeskTiltSensorProvider(context: Context) : SensorEventListener {
    private val appContext = context.applicationContext
    private val sensorManager: SensorManager? =
        appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    private val activeSensor: Sensor? = sensorManager?.let { sm ->
        sm.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }

    private val _tiltFlow = MutableStateFlow(Offset(0.22f, -0.18f))
    val tiltFlow: StateFlow<Offset> = _tiltFlow.asStateFlow()

    // Read ONLY inside Draw phase (drawWithContent / drawBehind) to invalidate draw without recomposition
    private val _drawTiltState = mutableStateOf(Offset(0.22f, -0.18f))
    val drawTiltOffset: Offset
        get() = _drawTiltState.value

    val hasHardwareSensor: Boolean
        get() = activeSensor != null

    private var registered = false
    private var filteredX = 0.22f
    private var filteredY = -0.18f
    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)

    fun start() {
        if (registered) return
        val sm = sensorManager ?: return
        val sensor = activeSensor ?: return
        if (!isSystemAnimatorEnabled(appContext)) {
            setStaticFallback()
            return
        }
        registered = runCatching {
            sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
        }.getOrDefault(false)
    }

    fun stop() {
        if (!registered) return
        registered = false
        runCatching { sensorManager?.unregisterListener(this) }
    }

    private fun setStaticFallback() {
        val fallback = Offset(0.24f, -0.16f)
        _tiltFlow.value = fallback
        _drawTiltState.value = fallback
    }

    override fun onSensorChanged(event: SensorEvent) {
        val rawX: Float
        val rawY: Float
        when (event.sensor.type) {
            Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER -> {
                if (event.values.size < 2) return
                // Normalize typical handheld tilt (+/- 6.5 m/s^2) into [-1f, 1f]
                rawX = (-event.values[0] / 6.5f).coerceIn(-1f, 1f)
                rawY = ((event.values[1] - 4.5f) / 6.5f).coerceIn(-1f, 1f)
            }
            Sensor.TYPE_ROTATION_VECTOR -> {
                if (event.values.size < 3) return
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientationAngles)
                // Roll & pitch normalized into [-1f, 1f]
                rawX = (orientationAngles[2] / 0.85f).coerceIn(-1f, 1f)
                rawY = (orientationAngles[1] / 0.85f).coerceIn(-1f, 1f)
            }
            else -> return
        }

        // Smooth low-pass filter to eliminate micro-jitter
        val alpha = 0.14f
        filteredX += alpha * (rawX - filteredX)
        filteredY += alpha * (rawY - filteredY)

        val next = Offset(filteredX, filteredY)
        _tiltFlow.value = next
        _drawTiltState.value = next
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

val LocalDeskTiltProvider = compositionLocalOf<DeskTiltSensorProvider?> { null }

@Composable
fun rememberLifecycleDeskTiltProvider(): DeskTiltSensorProvider {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val provider = remember(context) { DeskTiltSensorProvider(context) }

    DisposableEffect(lifecycleOwner, provider) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> provider.start()
                Lifecycle.Event.ON_PAUSE -> provider.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            provider.start()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            provider.stop()
        }
    }
    return provider
}

/**
 * Sweeps a diagonal metallic foil sheen over Golden 2x Stamps and Subject Passport Seals.
 * Reads tilt strictly inside the Draw phase ([drawWithContent]) for zero recomposition overhead.
 */
fun Modifier.metallicFoilSheen(
    enabled: Boolean = true,
    cornerRadius: Dp = 12.dp,
    sheenTint: Color = Color(0xFFFFF8D6),
    intensity: Float = 0.42f
): Modifier = composed {
    if (!enabled) return@composed this
    val provider = LocalDeskTiltProvider.current
    val cornerRadiusPxVal = cornerRadius
    val sheenStops = remember(sheenTint, intensity) {
        arrayOf(
            0.0f to Color.Transparent,
            0.34f to sheenTint.copy(alpha = intensity * 0.14f),
            0.50f to sheenTint.copy(alpha = intensity),
            0.66f to Color(0xFFFDE68A).copy(alpha = intensity * 0.22f),
            1.0f to Color.Transparent
        )
    }
    this.drawWithContent {
        drawContent()
        val tilt = provider?.drawTiltOffset ?: Offset(0.24f, -0.16f)
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@drawWithContent

        val sweepCenterX = w * (0.5f + tilt.x * 0.58f)
        val sweepCenterY = h * (0.5f + tilt.y * 0.42f)
        val bandHalf = (w + h) * 0.24f

        val brush = Brush.linearGradient(
            colorStops = sheenStops,
            start = Offset(sweepCenterX - bandHalf, sweepCenterY - bandHalf),
            end = Offset(sweepCenterX + bandHalf, sweepCenterY + bandHalf)
        )
        val rPx = cornerRadiusPxVal.toPx()
        drawRoundRect(
            brush = brush,
            cornerRadius = CornerRadius(rPx, rPx)
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 1C. Ink-Splatter / Wax-Seal Completion Burst (450ms, Pre-Allocated Pool)
// ─────────────────────────────────────────────────────────────────────────────

private data class InkDropletSpec(
    val angleRad: Float,
    val distanceFactor: Float,
    val baseRadiusDp: Float,
    val isAccent: Boolean
)

/**
 * Lightweight 450ms Canvas ink-splatter & expanding wax-seal ring played whenever
 * [burstTrigger] increments above 0. Uses 16 pre-allocated droplets + API-safe CONFIRM haptic.
 */
@Composable
fun WaxSealCompletionBurst(
    burstTrigger: Int,
    accentColor: Color,
    secondaryColor: Color = Color(0xFFFBBF24),
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val context = LocalContext.current
    val progress = remember { Animatable(1f) }

    val droplets = remember {
        Array(16) { idx ->
            val goldenStep = (idx.toFloat() / 16f) * (2f * PI.toFloat())
            val jitter = ((idx * 37) % 11 - 5) * 0.045f
            InkDropletSpec(
                angleRad = goldenStep + jitter,
                distanceFactor = 0.58f + ((idx * 29) % 10) * 0.045f,
                baseRadiusDp = 2.4f + (idx % 4) * 1.15f,
                isAccent = idx % 3 != 0
            )
        }
    }

    LaunchedEffect(burstTrigger) {
        if (burstTrigger <= 0) return@LaunchedEffect
        performConfirmHaptic(view)
        if (!isSystemAnimatorEnabled(context)) {
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing)
        )
    }

    if (progress.value < 0.995f) {
        Canvas(modifier = modifier) {
            val t = progress.value.coerceIn(0f, 1f)
            val fade = (1f - t).coerceIn(0f, 1f)
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val maxRadius = (size.minDimension * 0.48f).coerceAtLeast(36.dp.toPx())

            // Expanding outer wax-seal ring
            drawCircle(
                color = accentColor.copy(alpha = fade * 0.72f),
                radius = maxRadius * (0.24f + t * 0.78f),
                center = Offset(cx, cy),
                style = Stroke(width = (3.5f * fade + 0.8f).dp.toPx())
            )
            // Secondary crisp inner postmark ring
            drawCircle(
                color = secondaryColor.copy(alpha = fade * 0.55f),
                radius = maxRadius * (0.14f + t * 0.56f),
                center = Offset(cx, cy),
                style = Stroke(width = (1.6f * fade + 0.5f).dp.toPx())
            )

            // 16 pre-allocated ink droplets radiating outward
            for (i in droplets.indices) {
                val d = droplets[i]
                val dist = maxRadius * d.distanceFactor * (0.18f + t * 0.95f)
                val px = cx + cos(d.angleRad) * dist
                val py = cy + sin(d.angleRad) * dist
                val r = (d.baseRadiusDp * (0.45f + 0.65f * fade)).dp.toPx()
                drawCircle(
                    color = (if (d.isAccent) accentColor else secondaryColor).copy(alpha = fade * 0.92f),
                    radius = r,
                    center = Offset(px, py)
                )
            }
        }
    }
}
