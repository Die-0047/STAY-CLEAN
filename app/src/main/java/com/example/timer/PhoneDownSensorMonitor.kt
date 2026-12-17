package com.example.timer

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PhoneDownDeskState(
    val monitoring: Boolean = false,
    val sensorAvailable: Boolean = true,
    val isFaceDown: Boolean = false,
    val faceDownSeconds: Int = 0,
    val pickupInterruptions: Int = 0,
    val goldenBonusPaused: Boolean = false,
    val goldenSealEarned: Boolean = false
)

/**
 * Real hardware Android Accelerometer monitor for Phone-Down Desk Mode (Golden 2x Stamp).
 * Detects when the phone is laid face-down on the desk (z < -7.5 m/s²) during a focus session,
 * tracks steady face-down seconds, and triggers a gentle pickup chime if lifted mid-block.
 */
object PhoneDownSensorMonitor : SensorEventListener {
    private const val FACE_DOWN_Z_THRESHOLD = -7.4f
    private const val FACE_UP_Z_THRESHOLD = -4.2f
    private const val GOLDEN_QUALIFY_SECONDS = 30

    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var onPickupChimeCallback: (() -> Unit)? = null
    private var lastFaceDownSampleMs: Long = 0L
    private var accumulatedFaceDownMs: Long = 0L

    private val _state = MutableStateFlow(PhoneDownDeskState())
    val state: StateFlow<PhoneDownDeskState> = _state.asStateFlow()

    fun startMonitoring(context: Context, onPickupChime: () -> Unit) {
        onPickupChimeCallback = onPickupChime
        if (_state.value.monitoring) return

        val mgr = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = mgr?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (mgr == null || accel == null) {
            _state.value = _state.value.copy(monitoring = false, sensorAvailable = false)
            return
        }

        sensorManager = mgr
        accelerometer = accel
        lastFaceDownSampleMs = 0L
        mgr.registerListener(this, accel, SensorManager.SENSOR_DELAY_NORMAL)
        _state.value = _state.value.copy(
            monitoring = true,
            sensorAvailable = true
        )
    }

    fun stopMonitoring() {
        sensorManager?.unregisterListener(this)
        sensorManager = null
        accelerometer = null
        lastFaceDownSampleMs = 0L
        _state.value = _state.value.copy(
            monitoring = false,
            isFaceDown = false
        )
    }

    fun resetSessionBonus() {
        accumulatedFaceDownMs = 0L
        lastFaceDownSampleMs = 0L
        _state.value = _state.value.copy(
            faceDownSeconds = 0,
            pickupInterruptions = 0,
            goldenBonusPaused = false,
            goldenSealEarned = false
        )
    }

    fun consumeGoldenSealEarned(): Boolean {
        val earned = _state.value.goldenSealEarned
        if (earned) {
            resetSessionBonus()
        }
        return earned
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val z = event.values.getOrNull(2) ?: return
        val nowMs = SystemClock.elapsedRealtime()
        val prev = _state.value

        if (z <= FACE_DOWN_Z_THRESHOLD) {
            if (prev.isFaceDown && lastFaceDownSampleMs > 0L) {
                val delta = (nowMs - lastFaceDownSampleMs).coerceIn(0L, 2_000L)
                accumulatedFaceDownMs += delta
            }
            lastFaceDownSampleMs = nowMs
            val faceDownSec = (accumulatedFaceDownMs / 1_000L).toInt()
            val earned = prev.goldenSealEarned || faceDownSec >= GOLDEN_QUALIFY_SECONDS
            _state.value = prev.copy(
                isFaceDown = true,
                faceDownSeconds = faceDownSec,
                goldenBonusPaused = false,
                goldenSealEarned = earned
            )
        } else if (z >= FACE_UP_Z_THRESHOLD) {
            lastFaceDownSampleMs = 0L
            if (prev.isFaceDown) {
                onPickupChimeCallback?.invoke()
                _state.value = prev.copy(
                    isFaceDown = false,
                    pickupInterruptions = prev.pickupInterruptions + 1,
                    goldenBonusPaused = true
                )
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
