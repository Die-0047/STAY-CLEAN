package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.firebase.configureAppCheck
import com.example.reminders.ReminderChannels
import com.example.ui.AspectTrackerRoot
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val pendingNavTarget = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)

        // STEP 2: Enable full edge-to-edge layout and ensure notification channels exist
        enableEdgeToEdge()
        ReminderChannels.ensureCreated(this)

        handleNavigationIntent(intent)

        // STEP 3: Render auth-gated Aspect Tracker UI
        setContent {
            val navTarget = pendingNavTarget.collectAsStateWithLifecycle().value
            AspectTrackerRoot(
                pendingNavTarget = navTarget,
                onNavTargetConsumed = { pendingNavTarget.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNavigationIntent(intent)
    }

    private fun handleNavigationIntent(intent: Intent?) {
        val target = intent?.getStringExtra(EXTRA_OPEN_TAB)?.takeIf { it.isNotBlank() }
        if (target != null) {
            pendingNavTarget.value = target
            intent.removeExtra(EXTRA_OPEN_TAB)
        }
    }

    companion object {
        const val EXTRA_OPEN_TAB = "extra_open_tab"
    }
}
