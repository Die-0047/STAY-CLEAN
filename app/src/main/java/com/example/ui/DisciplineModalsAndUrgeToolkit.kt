package com.example.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.discipline.CheckInResponse
import com.example.discipline.RecentBehaviorInsight
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import kotlinx.coroutines.delay

/**
 * In-app modal for the Random AI Productivity Check-In Engine:
 * "DISCIPLINE CHECK: What are you doing right now?"
 * Always supportive & non-shaming.
 */
@Composable
fun DisciplineCheckInDialog(
    behaviorInsight: RecentBehaviorInsight,
    onSelectResponse: (CheckInResponse) -> Unit,
    onOpenUrgeReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val extras = LocalAspectColors.current
    val view = LocalView.current
    var selectedResponse by remember { mutableStateOf<CheckInResponse?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = null,
                    tint = extras.cyanAccent
                )
                Text(
                    text = "DISCIPLINE CHECK",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "What are you doing right now?",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extras.cyanAccent.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Context: ${behaviorInsight.summaryNote}",
                        style = MaterialTheme.typography.labelMedium,
                        color = extras.cyanAccent,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }

                CheckInResponse.entries.forEach { option ->
                    val isSelected = selectedResponse == option
                    val toneColor = if (option.productive) extras.emeraldAccent else extras.amberAccent
                    Surface(
                        onClick = {
                            performLightTickHaptic(view)
                            selectedResponse = option
                            onSelectResponse(option)
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) toneColor.copy(alpha = 0.18f) else extras.inputSurface,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) toneColor else extras.glassBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("checkin_option_${option.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "+${option.xpBonus} XP",
                                style = MaterialTheme.typography.labelSmall,
                                color = toneColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenUrgeReset()
                    },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Need a 60s Breathing Reset?", color = extras.emeraldAccent)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Later")
            }
        }
    )
}

/**
 * Private, zero-shame entry card shown in Streak & Dashboard.
 */
@Composable
fun UrgeSupportQuickCard(
    urgeResetsCompleted: Int,
    onOpenUrgeToolkit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("urge_support_quick_card"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = extras.emeraldAccent.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.45f)),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Spa,
                        contentDescription = null,
                        tint = extras.emeraldAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "Urge & Reset Sanctuary",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Private 60s breathing guide + healthy redirects ($urgeResetsCompleted resets completed)",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText
                )
            }
            Button(
                onClick = onOpenUrgeToolkit,
                colors = ButtonDefaults.buttonColors(
                    containerColor = extras.emeraldAccent,
                    contentColor = Slate950
                ),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier.testTag("open_urge_reset_button")
            ) {
                Text("Reset", fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Full-screen private, non-judgmental Habit & Urge-Management Sanctuary:
 * - Animated 60s Box-Breathing timer
 * - Physical / Offline healthy redirection chips
 * - Sleep & Routine protection nudge toggle
 * - Awards +25 XP on completing reset without storing any sensitive details
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UrgeResetSheet(
    urgeResetsCompleted: Int,
    sleepReminderEnabled: Boolean,
    onToggleSleepReminder: (Boolean) -> Unit,
    onCompleteReset: () -> Unit,
    onSwitchToStudyTimer: () -> Unit,
    onDismiss: () -> Unit
) {
    val extras = LocalAspectColors.current
    val view = LocalView.current

    var breathingActive by remember { mutableStateOf(false) }
    var secondsLeft by remember { mutableIntStateOf(60) }
    var completedNow by remember { mutableStateOf(false) }
    var selectedRedirect by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(breathingActive) {
        if (!breathingActive) return@LaunchedEffect
        while (secondsLeft > 0) {
            delay(1_000L)
            secondsLeft = (secondsLeft - 1).coerceAtLeast(0)
            if (secondsLeft % 4 == 0 && secondsLeft > 0) {
                performLightTickHaptic(view)
            }
        }
        breathingActive = false
        completedNow = true
        performConfirmHaptic(view)
        onCompleteReset()
    }

    val infinite = rememberInfiniteTransition(label = "urge_box_breath")
    val breathScale by infinite.animateFloat(
        initialValue = 0.80f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "urge_breath_scale"
    )
    val phaseCue = remember(secondsLeft, breathingActive) {
        if (!breathingActive) {
            "Tap Start for a 60s calm reset"
        } else {
            val cycleSec = (60 - secondsLeft) % 16
            when {
                cycleSec < 4 -> "Inhale slowly (4s)..."
                cycleSec < 8 -> "Hold gently (4s)..."
                cycleSec < 12 -> "Exhale steady (4s)..."
                else -> "Rest & release tension (4s)..."
            }
        }
    }

    val redirects = listOf(
        "20 Push-ups or Jumping Jacks",
        "Splash cold water on face",
        "2-minute walk outside / balcony",
        "Leave phone in another room for 10m",
        "Open paper textbook & read 1 page",
        "Grab a full glass of water"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                Surface(
                    color = extras.barSurface,
                    border = BorderStroke(0.5.dp, extras.barBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Spa, contentDescription = null, tint = extras.emeraldAccent)
                            Column {
                                Text(
                                    text = "Urge & Reset Sanctuary",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "Private • Non-judgmental • Urges fade like waves",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.mutedText
                                )
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Zero-Shame Perspective Card
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "You are training focus, not chasing perfection",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = extras.cyanAccent
                        )
                        Text(
                            text = "Cravings peak and pass within ~90 seconds when you shift your body or breathing. Nothing embarrassing is ever logged or shared.",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }
                }

                // 60s Box Breathing Card
                GlassCard(
                    activeGlow = breathingActive,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(160.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(144.dp)
                                    .scale(if (breathingActive) breathScale else 1f)
                                    .clip(CircleShape)
                                    .background(extras.emeraldAccent.copy(alpha = 0.20f))
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(2.dp, extras.emeraldAccent),
                                modifier = Modifier.size(96.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = if (completedNow) "DONE" else "${secondsLeft}s",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Black,
                                        color = extras.emeraldAccent
                                    )
                                }
                            }
                        }

                        Text(
                            text = phaseCue,
                            style = MaterialTheme.typography.titleSmall,
                            color = extras.emeraldAccent,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )

                        LinearProgressIndicator(
                            progress = { (60 - secondsLeft) / 60f },
                            color = extras.emeraldAccent,
                            trackColor = extras.glassBorder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (completedNow) {
                                        secondsLeft = 60
                                        completedNow = false
                                    }
                                    breathingActive = !breathingActive
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = extras.emeraldAccent,
                                    contentColor = Slate950
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("urge_breathing_toggle_btn")
                            ) {
                                Text(
                                    text = when {
                                        breathingActive -> "Pause"
                                        secondsLeft < 60 && !completedNow -> "Resume"
                                        else -> "Start 60s Breath"
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    breathingActive = false
                                    completedNow = true
                                    performConfirmHaptic(view)
                                    onCompleteReset()
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Log Reset (+25 XP)")
                            }
                        }
                    }
                }

                // Healthy Offline Activity Suggestions
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.DirectionsRun, contentDescription = null, tint = extras.amberAccent)
                            Text(
                                text = "Healthy Offline Redirects",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            redirects.forEach { idea ->
                                val active = selectedRedirect == idea
                                Surface(
                                    onClick = {
                                        performLightTickHaptic(view)
                                        selectedRedirect = idea
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (active) extras.amberAccent.copy(alpha = 0.2f) else extras.inputSurface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (active) extras.amberAccent else extras.glassBorder
                                    )
                                ) {
                                    Text(
                                        text = idea,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (active) extras.amberAccent else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                        if (selectedRedirect != null) {
                            Text(
                                text = "Action locked: $selectedRedirect — leave the phone down and do this right now.",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.emeraldAccent
                            )
                        }
                    }
                }

                // Sleep & Routine Reminder + Jump to Study Timer
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.NightsStay, contentDescription = null, tint = extras.cyanAccent)
                                Column {
                                    Text(
                                        text = "Late-Night Routine Safeguard",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Encourage putting phone away before 10:30 PM",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = extras.mutedText
                                    )
                                }
                            }
                            Switch(
                                checked = sleepReminderEnabled,
                                onCheckedChange = onToggleSleepReminder
                            )
                        }

                        Text(
                            text = "Total clean resets completed: $urgeResetsCompleted",
                            style = MaterialTheme.typography.labelMedium,
                            color = extras.mutedText
                        )

                        Button(
                            onClick = {
                                onDismiss()
                                onSwitchToStudyTimer()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = extras.cyanAccent,
                                contentColor = Slate950
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.SelfImprovement, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Channel Energy into Study Timer", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
