package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.shield.CbseClass10ChallengeBank
import com.example.shield.ShieldConfig
import com.example.ui.theme.LocalAspectColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmartShieldUpgradesCard(
    config: ShieldConfig,
    strictLockEngaged: Boolean,
    onSetStrictStudyLock: (Boolean) -> Unit,
    onSetStudyChallenge: (Boolean) -> Unit,
    onSetStudyChallengeSubject: (String) -> Unit,
    onSetBedtimeLock: (Boolean) -> Unit,
    onSetBedtimeWindow: (startHHmm: String, endHHmm: String) -> Unit,
    onSetDopamineDetour: (Boolean) -> Unit
) {
    val extras = LocalAspectColors.current

    GlassCard(
        activeGlow = strictLockEngaged,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("smart_shield_upgrades_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                        imageVector = Icons.Default.GppGood,
                        contentDescription = null,
                        tint = if (strictLockEngaged) extras.roseAccent else extras.emeraldAccent,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Smart Focus & Anti-Bypass",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "CBSE Class 10 (2026–27) unlock quiz, strict lock & bedtime guard",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText
                        )
                    }
                }
                if (strictLockEngaged) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = extras.roseAccent.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, extras.roseAccent.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "LOCKED",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.roseAccent,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // 1. Strict / Hardcore Study Lock
            SmartUpgradeSwitchRow(
                icon = Icons.Default.GppGood,
                iconTint = extras.roseAccent,
                title = "Strict Study Lock (Anti-Bypass)",
                subtitle = "Prevents turning off Shield, unblocking apps, or ending a Focus Session while a Study block or Focus Timer is active",
                checked = config.strictStudyLockEnabled,
                onCheckedChange = onSetStrictStudyLock,
                testTag = "strict_study_lock_switch"
            )

            HorizontalDivider(color = extras.glassBorder)

            // 2. CBSE Class 10 (2026-2027) Study Challenge to Unlock
            SmartUpgradeSwitchRow(
                icon = Icons.Default.School,
                iconTint = extras.amberAccent,
                title = "CBSE Class 10 (2026–27) Study Challenge",
                subtitle = "Require 1 rationalized CBSE 10th syllabus MCQ before continuing into a blocked app",
                checked = config.studyChallengeEnabled,
                onCheckedChange = onSetStudyChallenge,
                testTag = "study_challenge_switch"
            )

            if (config.studyChallengeEnabled) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CbseClass10ChallengeBank.SUBJECT_FILTERS.forEach { (key, label) ->
                        val active = config.studyChallengeSubject == key
                        Surface(
                            onClick = { onSetStudyChallengeSubject(key) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) extras.amberAccent.copy(alpha = 0.2f) else extras.inputSurface,
                            border = BorderStroke(
                                1.dp,
                                if (active) extras.amberAccent else extras.glassBorder
                            ),
                            modifier = Modifier.testTag("cbse_subject_${key.lowercase()}")
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) extras.amberAccent else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = extras.glassBorder)

            // 3. Bedtime Wind-Down Lock (<11 PM)
            SmartUpgradeSwitchRow(
                icon = Icons.Default.Bedtime,
                iconTint = extras.cyanAccent,
                title = "Bedtime Wind-Down Lock (<11 PM)",
                subtitle = "Auto-blocks distracting apps overnight (${config.bedtimeStartHHmm} – ${config.bedtimeEndHHmm})",
                checked = config.bedtimeLockEnabled,
                onCheckedChange = onSetBedtimeLock,
                testTag = "bedtime_lock_switch"
            )

            if (config.bedtimeLockEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "22:00" to "10:00 PM",
                        "22:30" to "10:30 PM",
                        "23:00" to "11:00 PM"
                    ).forEach { (start24, label) ->
                        val selected = config.bedtimeStartHHmm == start24
                        Surface(
                            onClick = { onSetBedtimeWindow(start24, "06:00") },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) extras.cyanAccent.copy(alpha = 0.2f) else extras.inputSurface,
                            border = BorderStroke(
                                1.dp,
                                if (selected) extras.cyanAccent else extras.glassBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bedtime_start_${start24.replace(":", "")}")
                        ) {
                            Text(
                                text = "$label\u20136AM",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) extras.cyanAccent else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = extras.glassBorder)

            // 4. Dopamine Detour Screen
            SmartUpgradeSwitchRow(
                icon = Icons.Default.AltRoute,
                iconTint = extras.emeraldAccent,
                title = "Dopamine Detour Screen",
                subtitle = "When tapping \"Close App\", offer 1-tap launch to Focus Timer, Recall Scratchpad, or Study Bookmarks",
                checked = config.dopamineDetourEnabled,
                onCheckedChange = onSetDopamineDetour,
                testTag = "dopamine_detour_switch"
            )

            // Tip strip for Home Widget + Quick Settings Tile
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = extras.cyanAccent.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Widgets,
                        contentDescription = null,
                        tint = extras.cyanAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Tip: Add the Aspect Tracker Home Screen Widget for live NOW blocks, and add the \"Focus Shield\" Quick Settings tile from your swipe-down shade for 1-tap 40m focus.",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.cyanAccent
                    )
                }
            }
        }
    }
}

@Composable
private fun SmartUpgradeSwitchRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val extras = LocalAspectColors.current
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
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(text = title, style = MaterialTheme.typography.labelLarge)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
