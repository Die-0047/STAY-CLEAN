package com.example.missions

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.alarm.MissionDifficulty
import com.example.ui.performConfirmHaptic
import com.example.ui.performLightTickHaptic
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import kotlinx.coroutines.delay
import kotlin.math.sqrt

@Composable
fun ShakeStepsMissionView(
    difficulty: MissionDifficulty,
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val extras = LocalAspectColors.current

    val targetShakes = when (difficulty) {
        MissionDifficulty.EASY -> 12
        MissionDifficulty.MEDIUM -> 22
        MissionDifficulty.HARD -> 35
    }

    var count by remember { mutableIntStateOf(0) }
    var lastShakeMs by remember { mutableLongStateOf(0L) }
    var hasSensor by remember { mutableStateOf(true) }
    var showTapFallback by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(3500L)
        showTapFallback = true
    }

    DisposableEffect(context) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sm == null || accel == null) {
            hasSensor = false
            onDispose { }
        } else {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val x = event.values[0]
                    val y = event.values[1]
                    val z = event.values[2]
                    val gForce = sqrt((x * x + y * y + z * z).toDouble()).toFloat() / SensorManager.GRAVITY_EARTH
                    val now = System.currentTimeMillis()
                    if (gForce > 1.68f && now - lastShakeMs > 230L) {
                        lastShakeMs = now
                        val next = (count + 1).coerceAtMost(targetShakes)
                        count = next
                        if (next >= targetShakes) {
                            performConfirmHaptic(view)
                            onCompleted()
                        } else if (next % 4 == 0) {
                            performLightTickHaptic(view)
                        }
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
            onDispose {
                sm.unregisterListener(listener)
            }
        }
    }

    val animatedProgress by animateFloatAsState(
        targetValue = (count.toFloat() / targetShakes.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f),
        label = "shake_progress"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "SHAKE MISSION • GET BLOOD FLOWING",
            style = MaterialTheme.typography.labelMedium,
            color = extras.amberAccent,
            fontWeight = FontWeight.Bold
        )

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = extras.inputSurface,
            border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(20.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { animatedProgress },
                        strokeWidth = 10.dp,
                        color = extras.amberAccent,
                        trackColor = extras.glassBorder,
                        modifier = Modifier.size(136.dp)
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.DirectionsRun,
                            contentDescription = null,
                            tint = extras.amberAccent,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "$count / $targetShakes",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = if (hasSensor) {
                        "Shake your phone steadily until the ring reaches 100%."
                    } else {
                        "Accelerometer unavailable — tap vigorously below to complete wake-up reps."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText,
                    textAlign = TextAlign.Center
                )
            }
        }

        if (!hasSensor || showTapFallback) {
            OutlinedButton(
                onClick = {
                    performLightTickHaptic(view)
                    val next = (count + 1).coerceAtMost(targetShakes)
                    count = next
                    if (next >= targetShakes) {
                        performConfirmHaptic(view)
                        onCompleted()
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("shake_manual_tap_btn")
            ) {
                Text("Count Wake Rep (+1)")
            }
        }

        if (count >= targetShakes) {
            Button(
                onClick = onCompleted,
                colors = ButtonDefaults.buttonColors(containerColor = extras.emeraldAccent, contentColor = Slate950),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Dismiss Alarm", fontWeight = FontWeight.Bold)
            }
        }
    }
}
