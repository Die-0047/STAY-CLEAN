package com.example.missions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.alarm.MissionDifficulty
import com.example.ui.performConfirmHaptic
import com.example.ui.performLightTickHaptic
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import kotlinx.coroutines.delay

@Composable
fun MemoryGridMissionView(
    difficulty: MissionDifficulty,
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    val view = LocalView.current
    val gridSize = if (difficulty == MissionDifficulty.HARD) 4 else 3
    val targetCount = when (difficulty) {
        MissionDifficulty.EASY -> 4
        MissionDifficulty.MEDIUM -> 5
        MissionDifficulty.HARD -> 6
    }
    val totalRounds = if (difficulty == MissionDifficulty.EASY) 1 else 2

    var round by remember { mutableIntStateOf(1) }
    var targetPattern by remember {
        mutableStateOf((0 until gridSize * gridSize).shuffled().take(targetCount).toSet())
    }
    var selectedTiles by remember { mutableStateOf(emptySet<Int>()) }
    var showingPattern by remember { mutableStateOf(true) }
    var errorNote by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(round, targetPattern) {
        showingPattern = true
        selectedTiles = emptySet()
        delay(2300L)
        showingPattern = false
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (showingPattern) {
                "MEMORIZE PATTERN • ROUND $round OF $totalRounds"
            } else {
                "TAP THE $targetCount HIGHLIGHTED TILES (${selectedTiles.size}/$targetCount)"
            },
            style = MaterialTheme.typography.labelMedium,
            color = if (showingPattern) extras.amberAccent else extras.cyanAccent,
            fontWeight = FontWeight.Bold
        )

        if (errorNote != null) {
            Text(
                text = errorNote!!,
                style = MaterialTheme.typography.labelSmall,
                color = extras.roseAccent
            )
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(0.84f)
        ) {
            for (r in 0 until gridSize) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (c in 0 until gridSize) {
                        val idx = r * gridSize + c
                        val isHighlighted = showingPattern && idx in targetPattern
                        val isPicked = !showingPattern && idx in selectedTiles
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                isHighlighted -> extras.cyanAccent.copy(alpha = 0.72f)
                                isPicked -> extras.emeraldAccent.copy(alpha = 0.65f)
                                else -> extras.inputSurface
                            },
                            border = BorderStroke(
                                1.5.dp,
                                when {
                                    isHighlighted -> extras.cyanAccent
                                    isPicked -> extras.emeraldAccent
                                    else -> extras.glassBorder
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clickable(enabled = !showingPattern) {
                                    performLightTickHaptic(view)
                                    errorNote = null
                                    if (idx !in targetPattern) {
                                        errorNote = "Wrong tile! Watch pattern again."
                                        targetPattern = (0 until gridSize * gridSize).shuffled().take(targetCount).toSet()
                                    } else {
                                        val nextPicked = selectedTiles + idx
                                        selectedTiles = nextPicked
                                        if (nextPicked.size >= targetPattern.size) {
                                            performConfirmHaptic(view)
                                            if (round >= totalRounds) {
                                                onCompleted()
                                            } else {
                                                round += 1
                                                targetPattern = (0 until gridSize * gridSize).shuffled().take(targetCount).toSet()
                                            }
                                        }
                                    }
                                }
                                .testTag("memory_tile_$idx")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isPicked) {
                                    Text("✓", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = Slate950)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!showingPattern) {
            OutlinedButton(
                onClick = {
                    showingPattern = true
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Flash Pattern Again")
            }
        }
    }
}

private val PLEDGE_SENTENCES = listOf(
    "I protect my focus and start today strong.",
    "Small disciplined mornings build extraordinary results.",
    "My goals matter more than a five minute snooze.",
    "Deep work now, guilt free rest later."
)

@Composable
fun TypingMissionView(
    difficulty: MissionDifficulty,
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    val view = LocalView.current
    val targetPhrase = remember(difficulty) {
        when (difficulty) {
            MissionDifficulty.EASY -> "I choose focus today."
            MissionDifficulty.MEDIUM -> PLEDGE_SENTENCES.random()
            MissionDifficulty.HARD -> "I own my morning focus and keep every study promise today."
        }
    }
    var typed by remember { mutableStateOf("") }
    val exactMatch = typed.trim().equals(targetPhrase, ignoreCase = false)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "TYPING MISSION • TYPE EXACT PLEDGE",
            style = MaterialTheme.typography.labelMedium,
            color = extras.cyanAccent,
            fontWeight = FontWeight.Bold
        )

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = extras.inputSurface,
            border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = targetPhrase,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(16.dp)
            )
        }

        OutlinedTextField(
            value = typed,
            onValueChange = { next ->
                // Block bulk paste (>5 chars pasted at once) so user genuinely types
                if (next.length - typed.length <= 5) {
                    typed = next
                    if (next.trim() == targetPhrase) {
                        performConfirmHaptic(view)
                        onCompleted()
                    }
                }
            },
            label = { Text("Type pledge accurately (case-sensitive)") },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("typing_mission_input")
        )

        Text(
            text = "${typed.trim().length} / ${targetPhrase.length} characters",
            style = MaterialTheme.typography.labelSmall,
            color = if (exactMatch) extras.emeraldAccent else extras.mutedText
        )

        Button(
            onClick = {
                performConfirmHaptic(view)
                onCompleted()
            },
            enabled = exactMatch,
            colors = ButtonDefaults.buttonColors(containerColor = extras.emeraldAccent, contentColor = Slate950),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("typing_mission_submit")
        ) {
            Text("Complete Pledge & Dismiss", fontWeight = FontWeight.Bold)
        }
    }
}
