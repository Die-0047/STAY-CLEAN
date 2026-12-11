package com.example.tile

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.shield.ShieldPreferencesRepository
import com.example.shield.ShieldRuntimeBridge
import com.example.timer.FocusTimerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Android Quick Settings Tile:
 * Swipe down from the status bar and tap "Focus Shield" to start or end a
 * 40-minute Deep Focus session + strict app lock in one tap.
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
            val cfg = repo.getSnapshot()
            val isManualActive = cfg.isManualFocusActive()
            val isStrictLocked = cfg.strictStudyLockEnabled &&
                (isManualActive || ShieldRuntimeBridge.syncState.value.isAutoBlockEngaged())

            if (isManualActive) {
                if (!isStrictLocked) {
                    repo.stopManualFocusSession()
                    FocusTimerService.pause(applicationContext)
                }
            } else {
                repo.startManualFocusSession(
                    durationMinutes = 40,
                    label = "40m Quick Focus",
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
            tile.label = if (active) "Focus Active" else "Focus Shield"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = if (active) {
                    if (cfg.strictStudyLockEnabled) "Strict Lock ON" else "40m Deep Focus"
                } else {
                    "Tap for 40m Focus"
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
