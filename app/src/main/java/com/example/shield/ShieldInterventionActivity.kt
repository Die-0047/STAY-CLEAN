package com.example.shield

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainActivity
import com.example.ui.theme.AspectTrackerTheme
import com.example.ui.theme.PureWhite
import com.example.ui.theme.Slate300
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

class ShieldInterventionActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val modeName = intent.getStringExtra(EXTRA_MODE) ?: InterventionMode.PAUSE_EXERCISE.name
        val mode = runCatching { InterventionMode.valueOf(modeName) }
            .getOrDefault(InterventionMode.PAUSE_EXERCISE)
        val targetPackage = intent.getStringExtra(EXTRA_PACKAGE_NAME) ?: ""
        val targetName = intent.getStringExtra(EXTRA_APP_NAME) ?: "App"
        val reason = intent.getStringExtra(EXTRA_REASON) ?: "Mindful Focus Check"
        val isPreview = intent.getBooleanExtra(EXTRA_IS_PREVIEW, false)

        val shieldRepo = ShieldPreferencesRepository(applicationContext)

        setContent {
            val config by shieldRepo.configFlow.collectAsStateWithLifecycle(initialValue = ShieldConfig())
            val scope = rememberCoroutineScope()

            AspectTrackerTheme(darkTheme = true) {
                ShieldInterventionScreen(
                    mode = mode,
                    targetName = targetName,
                    reason = reason,
                    isPreview = isPreview,
                    config = config,
                    onCloseAndFocus = {
                        if (!isPreview) {
                            scope.launch { shieldRepo.recordDistractionBlocked() }
                            navigateBackToSafety()
                        } else {
                            finish()
                        }
                    },
                    onContinue = { purpose, allowedMinutes ->
                        if (!isPreview && targetPackage.isNotBlank()) {
                            ShieldRuntimeBridge.grantTemporaryAccess(
                                packageName = targetPackage,
                                minutes = allowedMinutes,
                                context = applicationContext,
                                appLabel = targetName
                            )
                            if (config.intentionsEnabled) {
                                scope.launch {
                                    shieldRepo.recordIntention(
                                        appName = targetName,
                                        packageName = targetPackage,
                                        purpose = purpose,
                                        allowedMinutes = allowedMinutes
                                    )
                                }
                            }
                        }
                        finish()
                    },
                    onOpenShortcut = { item ->
                        openShortcutFromShield(item)
                    },
                    onOpenBookmark = { item ->
                        openUrlFromShield(item.url)
                    }
                )
            }
        }
    }

    private fun navigateBackToSafety() {
        val homeIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        startActivity(homeIntent)
        finish()
    }

    private fun openShortcutFromShield(item: ShortcutItem) {
        if (!item.packageName.isNullOrBlank()) {
            val launch = packageManager.getLaunchIntentForPackage(item.packageName)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(launch)
                finish()
                return
            }
        }
        if (!item.url.isNullOrBlank()) {
            openUrlFromShield(item.url)
        }
    }

    private fun openUrlFromShield(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(ensureHttpsUrl(url))).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        }
        finish()
    }

    companion object {
        const val EXTRA_MODE = "extra_mode"
        const val EXTRA_PACKAGE_NAME = "extra_package_name"
        const val EXTRA_APP_NAME = "extra_app_name"
        const val EXTRA_REASON = "extra_reason"
        const val EXTRA_IS_PREVIEW = "extra_is_preview"

        fun launchPreview(context: Context) {
            val intent = Intent(context, ShieldInterventionActivity::class.java).apply {
                putExtra(EXTRA_MODE, InterventionMode.PAUSE_EXERCISE.name)
                putExtra(EXTRA_PACKAGE_NAME, "com.instagram.android")
                putExtra(EXTRA_APP_NAME, "Instagram (Preview)")
                putExtra(EXTRA_REASON, "Previewing Mindful Pause & Intentions")
                putExtra(EXTRA_IS_PREVIEW, true)
            }
            context.startActivity(intent)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShieldInterventionScreen(
    mode: InterventionMode,
    targetName: String,
    reason: String,
    isPreview: Boolean,
    config: ShieldConfig,
    onCloseAndFocus: () -> Unit,
    onContinue: (purpose: String, allowedMinutes: Int) -> Unit,
    onOpenShortcut: (ShortcutItem) -> Unit,
    onOpenBookmark: (BookmarkItem) -> Unit
) {
    val isStrictBlock = mode == InterventionMode.FOCUS_BLOCK ||
        mode == InterventionMode.LIMIT_REACHED ||
        mode == InterventionMode.WEBSITE_BLOCK ||
        mode == InterventionMode.SCHEDULE_BLOCK

    val palette = remember(config.randomizedPauseMode, mode) {
        if (config.randomizedPauseMode) {
            RANDOMIZED_PAUSE_PALETTES[Random.nextInt(RANDOMIZED_PAUSE_PALETTES.size)]
        } else {
            RANDOMIZED_PAUSE_PALETTES.first()
        }
    }
    val accentPrimary = Color(palette.primaryHex)
    val accentSecondary = Color(palette.secondaryHex)

    var secondsRemaining by remember(config.pauseDurationSeconds, isStrictBlock) {
        mutableIntStateOf(if (isStrictBlock) 0 else config.pauseDurationSeconds.coerceIn(5, 30))
    }
    var intentionText by remember { mutableStateOf("") }
    var selectedAllowedMin by remember(config.allowedSessionMinutes) {
        mutableIntStateOf(config.allowedSessionMinutes.coerceIn(1, 30))
    }

    BackHandler {
        onCloseAndFocus()
    }

    LaunchedEffect(isStrictBlock, config.pauseDurationSeconds) {
        if (!isStrictBlock) {
            while (secondsRemaining > 0) {
                delay(1_000L)
                secondsRemaining = (secondsRemaining - 1).coerceAtLeast(0)
            }
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "breath")
    val breathScale by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathScale"
    )

    val breathCue = if (breathScale > 1.0f) "Exhale slowly..." else "Inhale deeply..."

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Slate950,
                        accentSecondary.copy(alpha = 0.22f),
                        Slate950
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Mode Badge
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = accentPrimary.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, accentPrimary.copy(alpha = 0.45f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = if (isStrictBlock) Icons.Default.Lock else paletteIcon(palette.iconKey),
                        contentDescription = null,
                        tint = accentPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = when (mode) {
                            InterventionMode.PAUSE_EXERCISE -> "MINDFUL PAUSE"
                            InterventionMode.REMINDER_NUDGE -> "PERIODIC CHECK-IN"
                            InterventionMode.FOCUS_BLOCK -> "FOCUS SHIELD ACTIVE"
                            InterventionMode.LIMIT_REACHED -> "DAILY LIMIT REACHED"
                            InterventionMode.WEBSITE_BLOCK -> "WEBSITE BLOCKED"
                            InterventionMode.SCHEDULE_BLOCK -> "BLOCKING SCHEDULE"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = accentPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Breathing Halo / Lock Emblem
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(148.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(140.dp)
                        .scale(if (isStrictBlock) 1f else breathScale)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    accentPrimary.copy(alpha = 0.34f),
                                    accentSecondary.copy(alpha = 0.06f),
                                    Color.Transparent
                                )
                            )
                        )
                )
                Surface(
                    shape = CircleShape,
                    color = Slate900.copy(alpha = 0.9f),
                    border = BorderStroke(2.dp, accentPrimary.copy(alpha = 0.7f)),
                    modifier = Modifier.size(96.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (!isStrictBlock && secondsRemaining > 0) {
                            Text(
                                text = "${secondsRemaining}s",
                                style = MaterialTheme.typography.headlineLarge,
                                color = accentPrimary,
                                fontWeight = FontWeight.ExtraBold
                            )
                        } else {
                            Icon(
                                imageVector = if (isStrictBlock) Icons.Default.Shield else paletteIcon(palette.iconKey),
                                contentDescription = null,
                                tint = accentPrimary,
                                modifier = Modifier.size(42.dp)
                            )
                        }
                    }
                }
            }

            // Title & Quote
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (isStrictBlock) "$targetName is Paused" else "Before opening $targetName...",
                    style = MaterialTheme.typography.headlineSmall,
                    color = PureWhite,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (!isStrictBlock && secondsRemaining > 0) breathCue else reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = accentPrimary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "\"${palette.quote}\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Slate300,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (!isStrictBlock) {
                // Intention Prompt Card
                if (config.intentionsEnabled) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Slate900.copy(alpha = 0.82f),
                        border = BorderStroke(1.dp, accentPrimary.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "State your intention",
                                style = MaterialTheme.typography.titleSmall,
                                color = PureWhite,
                                fontWeight = FontWeight.Bold
                            )
                            val intentionChoices = config.customIntentions.ifEmpty { DEFAULT_CUSTOM_INTENTIONS }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                intentionChoices.forEach { chip ->
                                    val selected = intentionText == chip
                                    Surface(
                                        onClick = { intentionText = chip },
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (selected) accentPrimary.copy(alpha = 0.22f) else Slate950.copy(alpha = 0.7f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) accentPrimary else Slate400.copy(alpha = 0.35f)
                                        )
                                    ) {
                                        Text(
                                            text = chip,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) accentPrimary else Slate300,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = intentionText,
                                onValueChange = { intentionText = it.take(80) },
                                placeholder = { Text("Why are you opening $targetName?") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = accentPrimary,
                                    unfocusedBorderColor = Slate400.copy(alpha = 0.4f),
                                    focusedTextColor = PureWhite,
                                    unfocusedTextColor = PureWhite
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("intervention_intention_input")
                            )
                        }
                    }
                }

                // Allowed Session Window Selector
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Slate900.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, Slate400.copy(alpha = 0.22f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Re-trigger Pause Reminder after:",
                            style = MaterialTheme.typography.labelMedium,
                            color = Slate300
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(1, 5, 10, 15, 30).forEach { mins ->
                                val active = selectedAllowedMin == mins
                                Surface(
                                    onClick = { selectedAllowedMin = mins },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) accentPrimary.copy(alpha = 0.24f) else Slate950,
                                    border = BorderStroke(
                                        1.dp,
                                        if (active) accentPrimary else Slate400.copy(alpha = 0.3f)
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "${mins}m",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (active) accentPrimary else Slate300,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Primary Disciplined Action
            Button(
                onClick = onCloseAndFocus,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentPrimary,
                    contentColor = Slate950
                ),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 15.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("intervention_close_focus_button")
            ) {
                Icon(
                    imageVector = Icons.Default.SelfImprovement,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isPreview) {
                        "Close Preview & Stay Focused"
                    } else if (isStrictBlock) {
                        "Return to Aspect Tracker"
                    } else {
                        "Close $targetName & Stay Focused"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            // Secondary Continue Button (only for Pause Exercise / Periodic Reminder)
            if (!isStrictBlock) {
                val canContinue = secondsRemaining == 0 &&
                    (!config.intentionsEnabled || intentionText.isNotBlank())
                OutlinedButton(
                    onClick = { onContinue(intentionText, selectedAllowedMin) },
                    enabled = canContinue,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (canContinue) Slate400.copy(alpha = 0.6f) else Slate400.copy(alpha = 0.2f)
                    ),
                    contentPadding = PaddingValues(vertical = 13.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("intervention_continue_button")
                ) {
                    Text(
                        text = when {
                            secondsRemaining > 0 -> "Wait ${secondsRemaining}s to unlock..."
                            config.intentionsEnabled && intentionText.isBlank() -> "Select or type an intention to continue"
                            else -> "Continue to $targetName for ${selectedAllowedMin}m"
                        },
                        color = if (canContinue) Slate300 else Slate400
                    )
                }
            }

            // Intentional Alternatives Drawer right on the Shield Screen
            if (config.shortcuts.isNotEmpty() || config.bookmarks.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Slate900.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, Slate400.copy(alpha = 0.2f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Jump to an Intentional Alternative instead",
                            style = MaterialTheme.typography.labelMedium,
                            color = Slate300
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            config.shortcuts.take(3).forEach { sc ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Slate950,
                                    border = BorderStroke(1.dp, accentPrimary.copy(alpha = 0.35f)),
                                    modifier = Modifier.clickable { onOpenShortcut(sc) }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = sc.title,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = PureWhite
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                            contentDescription = null,
                                            tint = accentPrimary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                            config.bookmarks.take(2).forEach { bm ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Slate950,
                                    border = BorderStroke(1.dp, Slate400.copy(alpha = 0.3f)),
                                    modifier = Modifier.clickable { onOpenBookmark(bm) }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = bm.title,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Slate300
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (config.randomizedPauseMode && !isStrictBlock) {
                Text(
                    text = "Randomized Pause Theme: ${palette.name} \u2022 100% On-Device",
                    style = MaterialTheme.typography.labelSmall,
                    color = Slate400,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

private fun paletteIcon(iconKey: String): ImageVector = when (iconKey) {
    "bolt" -> Icons.Default.Bolt
    "eco" -> Icons.Default.Eco
    "shield" -> Icons.Default.Shield
    "auto_awesome" -> Icons.Default.AutoAwesome
    else -> Icons.Default.Spa
}
