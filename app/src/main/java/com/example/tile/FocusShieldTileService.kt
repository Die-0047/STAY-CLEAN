package com.example.tile

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.data.DevicePreferencesRepository
import com.example.data.TimerPreset
import com.example.shield.ShieldPreferencesRepository
import com.example.shield.ShieldRuntimeBridge
import com.example.timer.AmbientSoundscape
import com.example.timer.AmbientSoundscapePlayer
import com.example.timer.FocusTimerController
import com.example.timer.FocusTimerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Android Quick Settings Tile ("Panic Lock"):
 * Swipe down from the status bar and tap to immediately launch a 30-minute
 * Deep Focus Panic Lock with Brown Noise + strict app blocking.
 */
class FocusShieldTileService : TileService() {

    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartListening() {
        super.onStartListening()
        refreshTileState()
    }

    override fun onClick() {
        super.onClick()
        tileScope.launch {
            val repo = ShieldPreferencesRepository(applicationContext)
            val devicePrefs = DevicePreferencesRepository(applicationContext)
            val cfg = repo.getSnapshot()
            val isManualActive = cfg.isManualFocusActive()
            val isStrictLocked = cfg.strictStudyLockEnabled &&
                (isManualActive || ShieldRuntimeBridge.syncState.value.isAutoBlockEngaged())

            if (isManualActive) {
                if (!isStrictLocked) {
                    repo.stopManualFocusSession()
                    FocusTimerService.pause(applicationContext)
                    AmbientSoundscapePlayer.stop()
                }
            } else {
                // 1-Tap 30-Min Panic Lock Rescue: Brown Noise + 30m Timer + Strict Lock
                devicePrefs.setAmbientSoundscape(AmbientSoundscape.BROWN_NOISE.id)
                AmbientSoundscapePlayer.start(AmbientSoundscape.BROWN_NOISE)
                FocusTimerService.reset(applicationContext, TimerPreset.PANIC_LOCK)
                repo.startManualFocusSession(
                    durationMinutes = 30,
                    label = "30m Panic Lock Rescue",
                    packages = cfg.guardedAppPackages
                )
                FocusTimerService.startOrResume(applicationContext, eyeRestEnabled = true)
            }
            refreshTileState()
        }
    }

    private fun refreshTileState() {
        tileScope.launch {
            val repo = ShieldPreferencesRepository(applicationContext)
            val cfg = repo.getSnapshot()
            val active = cfg.isManualFocusActive() || ShieldRuntimeBridge.syncState.value.isAutoBlockEngaged()
            val tile = qsTile ?: return@launch
            tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            tile.label = if (active) "Panic Lock ON" else "Panic Lock 30m"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = if (active) {
                    if (cfg.strictStudyLockEnabled) "Brown Noise + Locked" else "30m Rescue Active"
                } else {
                    "30m Focus + Brown Noise"
                }
            }
            tile.updateTile()
        }
    }

    override fun onDestroy() {
        tileScope.cancel()
        super.onDestroy()
    }
}
