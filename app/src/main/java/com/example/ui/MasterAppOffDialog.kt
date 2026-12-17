package com.example.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import kotlinx.coroutines.delay
import java.util.Locale

private val MASTER_OFF_QUICK_REASONS = listOf(
    "Finished all my studies today",
    "Parent or teacher needs my phone",
    "Taking a planned rest day",
    "Emergency or travel"
)

/**
 * Single master switch to turn OFF all app features (blocking, overlays, timers, dimmer,
 * reminders) in one click after a mandatory 60-second reflection timer and reason prompt.
 * Turning back ON is instant.
 */
@Composable
fun MasterAppPowerSwitchCard(
    masterAppDisabled: Boolean,
    lastOffReason: String,
    onRequestTurnOff: () -> Unit,
    onTurnBackOn: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    val allFeaturesOn = !masterAppDisabled
    val accent = if (allFeaturesOn) extras.emeraldAccent else extras.roseAccent

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("master_app_power_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PowerSettingsNew,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (allFeaturesOn) "All App Features: ON" else "All App Features: OFF",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = accent
                        )
                        Text(
                            text = if (allFeaturesOn) {
                                "One switch to pause Held Back blocking, overlays, dimmer, timers & alerts (1m timer + reason required)."
                            } else {
                                "Everything is paused. Flip back ON anytime in 1 tap."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.mutedText
                        )
                    }
                }

                Switch(
                    checked = allFeaturesOn,
                    onCheckedChange = { wantOn ->
                        if (wantOn) {
                            onTurnBackOn()
                        } else {
                            onRequestTurnOff()
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = extras.emeraldAccent,
                        uncheckedTrackColor = extras.roseAccent.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.testTag("master_app_power_switch")
                )
            }

            if (masterAppDisabled && lastOffReason.isNotBlank()) {
                Text(
                    text = "Paused reason: \"$lastOffReason\"",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun MasterAppPausedBanner(
    reason: String,
    onTurnBackOn: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = extras.roseAccent.copy(alpha = 0.16f),
        border = BorderStroke(1.2.dp, extras.roseAccent.copy(alpha = 0.6f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("master_app_paused_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PowerSettingsNew,
                    contentDescription = null,
                    tint = extras.roseAccent,
                    modifier = Modifier.size(20.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "All App Features Turned OFF",
                        style = MaterialTheme.typography.labelLarge,
                        color = extras.roseAccent,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = if (reason.isNotBlank()) {
                            "Reason: \"$reason\""
                        } else {
                            "Held Back blocking, timers, dimmer & alerts are paused"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.mutedText
                    )
                }
            }
            Button(
                onClick = onTurnBackOn,
                colors = ButtonDefaults.buttonColors(
                    containerColor = extras.emeraldAccent,
                    contentColor = Slate950
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("master_app_turn_back_on_button")
            ) {
                Text("Turn ON", fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Mandatory 60-second cooldown & "Why are you turning off the app?" reflection dialog.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MasterAppOffConfirmationDialog(
    onConfirmTurnOff: (reason: String) -> Unit,
    onDismiss: () -> Unit
) {
    val extras = LocalAspectColors.current
    val totalSeconds = 60
    var secondsLeft by remember { mutableIntStateOf(totalSeconds) }
    var reason by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        while (secondsLeft > 0) {
            delay(1_000L)
            secondsLeft--
        }
    }

    val elapsedFraction = ((totalSeconds - secondsLeft).toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
    val smoothProgress by animateFloatAsState(targetValue = elapsedFraction, label = "masterOffTimer")
    val hasValidReason = reason.trim().length >= 6
    val canConfirm = secondsLeft == 0 && hasValidReason
    val formattedCountdown = String.format(Locale.US, "00:%02d", secondsLeft)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.PowerSettingsNew,
                contentDescription = null,
                tint = extras.roseAccent,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = "Why are you turning off the app?",
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Pause for 1 minute and write why you need to turn off all features (Held Back blocking, timers, dimmer & alerts). You can cancel anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText
                )

                // 1-Minute Cooldown Countdown Card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (secondsLeft == 0) extras.emeraldAccent.copy(alpha = 0.14f) else extras.amberAccent.copy(alpha = 0.14f),
                    border = BorderStroke(
                        1.dp,
                        if (secondsLeft == 0) extras.emeraldAccent.copy(alpha = 0.45f) else extras.amberAccent.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Timer,
                                    contentDescription = null,
                                    tint = if (secondsLeft == 0) extras.emeraldAccent else extras.amberAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (secondsLeft == 0) "1-Minute Cooldown Complete" else "1-Minute Reflection Timer",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (secondsLeft == 0) extras.emeraldAccent else extras.amberAccent
                                )
                            }
                            Text(
                                text = formattedCountdown,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Black,
                                color = if (secondsLeft == 0) extras.emeraldAccent else extras.amberAccent,
                                modifier = Modifier.testTag("master_off_countdown_text")
                            )
                        }

                        LinearProgressIndicator(
                            progress = { smoothProgress },
                            color = if (secondsLeft == 0) extras.emeraldAccent else extras.amberAccent,
                            trackColor = extras.glassBorder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                    }
                }

                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it.take(180) },
                    label = { Text("Why are you turning off the app?") },
                    placeholder = { Text("Write an honest reason (min 6 characters)...") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("master_off_reason_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MASTER_OFF_QUICK_REASONS.forEach { preset ->
                        Surface(
                            onClick = { reason = preset },
                            shape = RoundedCornerShape(999.dp),
                            color = extras.inputSurface,
                            border = BorderStroke(1.dp, extras.glassBorder)
                        ) {
                            Text(
                                text = preset,
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.mutedText,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmTurnOff(reason.trim()) },
                enabled = canConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = extras.roseAccent,
                    contentColor = Slate950
                ),
                modifier = Modifier.testTag("master_off_confirm_button")
            ) {
                Text(
                    text = when {
                        secondsLeft > 0 -> "Wait ${secondsLeft}s"
                        !hasValidReason -> "Write Reason"
                        else -> "Turn Off App"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                border = BorderStroke(1.dp, extras.emeraldAccent.copy(alpha = 0.55f)),
                modifier = Modifier.testTag("master_off_cancel_button")
            ) {
                Text(
                    text = "Keep App ON",
                    color = extras.emeraldAccent,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    )
}
