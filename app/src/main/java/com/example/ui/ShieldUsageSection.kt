package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.shield.AppUsageSummary
import com.example.shield.ShieldConfig
import com.example.shield.ShieldPermissionStatus
import com.example.shield.formatMinutesReadable
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950

@Composable
fun ShieldUsageSection(
    config: ShieldConfig,
    permissions: ShieldPermissionStatus,
    usageSummaries: List<AppUsageSummary>,
    onOpenUsageSettings: () -> Unit,
    onOpenAccessibilityDisclosure: () -> Unit,
    onSetAppDailyLimit: (String, Int?) -> Unit,
    onClearLocalHistory: () -> Unit
) {
    val extras = LocalAspectColors.current
    val totalMinutesToday = usageSummaries.sumOf { it.usedMinutesToday }
    val topUsed = usageSummaries.filter { it.usedMinutesToday > 0 }.take(8)
    val maxUsage = topUsed.maxOfOrNull { it.usedMinutesToday }?.coerceAtLeast(1) ?: 1

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Today's Local Discipline Summary
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("shield_usage_summary_card")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Insights, contentDescription = null, tint = extras.cyanAccent)
                    Text(
                        text = "Today's Shield Activity",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricTile(
                        value = formatMinutesReadable(totalMinutesToday),
                        label = "Screen Time",
                        accent = extras.cyanAccent,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        value = "${config.pausesTriggeredToday}",
                        label = "Pauses",
                        accent = extras.amberAccent,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        value = "${config.distractionsBlockedToday + config.reelsBlockedToday}",
                        label = "Blocked",
                        accent = extras.emeraldAccent,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (!permissions.usageAccessGranted) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = extras.amberAccent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Grant Usage Access to track daily app minutes and enforce Daily App Limits.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Button(
                                onClick = onOpenUsageSettings,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = extras.amberAccent,
                                    contentColor = Slate950
                                ),
                                modifier = Modifier.testTag("grant_usage_access_inline_button")
                            ) {
                                Text("Enable Usage Access")
                            }
                        }
                    }
                } else if (topUsed.isEmpty()) {
                    Text(
                        text = "No foreground app usage recorded yet today.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        topUsed.forEach { app ->
                            val frac = (app.usedMinutesToday.toFloat() / maxUsage.toFloat()).coerceIn(0.05f, 1f)
                            val overLimit = app.limitMinutes != null && app.usedMinutesToday >= app.limitMinutes
                            val barColor = if (overLimit) extras.roseAccent else extras.cyanAccent

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = buildString {
                                            append(formatMinutesReadable(app.usedMinutesToday))
                                            if (app.limitMinutes != null) {
                                                append(" / ${app.limitMinutes}m")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = barColor
                                    )
                                    if (app.limitMinutes == null) {
                                        TextButton(
                                            onClick = { onSetAppDailyLimit(app.packageName, 30) }
                                        ) {
                                            Text("Cap 30m", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { frac },
                                    color = barColor,
                                    trackColor = extras.glassBorder,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Local Privacy Guarantee Card
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("shield_privacy_card")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = extras.emeraldAccent)
                    Text(
                        text = "100% On-Device Privacy",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = extras.emeraldAccent
                    )
                }

                Text(
                    text = "Aspect Tracker relies on Android's Accessibility Service API and Usage Access strictly on your phone to detect and block selected apps, Reels/Shorts feeds, and websites. No personal browsing or app-usage data is collected, uploaded to the cloud, or shared with any third parties.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenAccessibilityDisclosure,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PrivacyTip, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Disclosure")
                    }
                    OutlinedButton(
                        onClick = onClearLocalHistory,
                        border = BorderStroke(1.dp, extras.roseAccent.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("clear_local_shield_history_button")
                    ) {
                        Icon(
                            Icons.Default.DeleteSweep,
                            contentDescription = null,
                            tint = extras.roseAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Clear History", color = extras.roseAccent)
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    value: String,
    label: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = accent,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = extras.mutedText
            )
        }
    }
}
