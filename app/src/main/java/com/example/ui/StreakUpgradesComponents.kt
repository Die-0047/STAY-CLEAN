package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.TrackerStateDoc
import com.example.shield.ShieldConfig
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950

@Composable
fun StreakFreezeCard(
    streakCount: Long,
    freezeTokens: Int,
    autoUseFreeze: Boolean,
    lastFreezeUsedDate: String,
    onToggleAutoUse: (Boolean) -> Unit
) {
    val extras = LocalAspectColors.current
    val daysToNextToken = (7 - (streakCount % 7)).coerceIn(1, 7)

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("streak_freeze_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.AcUnit,
                        contentDescription = null,
                        tint = extras.cyanAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Streak Freeze Safeguard",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Auto-protects your streak if you miss your daily habit threshold",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = extras.cyanAccent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "$freezeTokens / 3 Tokens",
                        style = MaterialTheme.typography.labelMedium,
                        color = extras.cyanAccent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-Apply Freeze on Missed Day",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        text = if (freezeTokens >= 3) {
                            "Freeze bank full (max 3 tokens ready)"
                        } else {
                            "Earn +1 token in $daysToNextToken more streak day${if (daysToNextToken == 1L) "" else "s"}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText
                    )
                }
                Switch(
                    checked = autoUseFreeze,
                    onCheckedChange = onToggleAutoUse,
                    colors = SwitchDefaults.colors(checkedTrackColor = extras.cyanAccent),
                    modifier = Modifier.testTag("streak_freeze_auto_switch")
                )
            }

            if (lastFreezeUsedDate.isNotBlank()) {
                Text(
                    text = "Last freeze saved your streak on $lastFreezeUsedDate",
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.emeraldAccent
                )
            }
        }
    }
}

@Composable
fun WeeklyDisciplineReportCard(
    shieldConfig: ShieldConfig,
    tracker: TrackerStateDoc,
    onAskGeminiWeeklyPlan: () -> Unit
) {
    val extras = LocalAspectColors.current
    val minsSaved = shieldConfig.estimatedWeeklyMinutesSaved()

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("weekly_discipline_report_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Insights,
                    contentDescription = null,
                    tint = extras.amberAccent,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Weekly Discipline Report",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "On-device Shield wins & CBSE Class 10 focus stats this week",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WeeklyMetricChip(
                    value = "${shieldConfig.weeklyDistractionsBlocked}",
                    label = "Apps Blocked",
                    accent = extras.cyanAccent,
                    modifier = Modifier.weight(1f)
                )
                WeeklyMetricChip(
                    value = "${shieldConfig.weeklyReelsBlocked}",
                    label = "Reels Stopped",
                    accent = extras.roseAccent,
                    modifier = Modifier.weight(1f)
                )
                WeeklyMetricChip(
                    value = "${shieldConfig.weeklyChallengesSolved}",
                    label = "CBSE Qs Solved",
                    accent = extras.emeraldAccent,
                    modifier = Modifier.weight(1f)
                )
                WeeklyMetricChip(
                    value = "${minsSaved}m",
                    label = "Time Saved",
                    accent = extras.amberAccent,
                    modifier = Modifier.weight(1f)
                )
            }

            Button(
                onClick = onAskGeminiWeeklyPlan,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = extras.amberAccent,
                    contentColor = Slate950
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ask_gemini_weekly_plan_button")
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Ask Gemini for Next Week's 3-Point Plan",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun WeeklyMetricChip(
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = extras.inputSurface,
        border = BorderStroke(1.dp, extras.glassBorder),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = extras.mutedText,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
