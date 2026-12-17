package com.example.missions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import kotlin.random.Random

private data class MathPrompt(val expression: String, val answer: Int)

private fun generateMathPrompt(difficulty: MissionDifficulty): MathPrompt {
    return when (difficulty) {
        MissionDifficulty.EASY -> {
            val a = Random.nextInt(12, 48)
            val b = Random.nextInt(11, 45)
            MathPrompt("$a + $b", a + b)
        }
        MissionDifficulty.MEDIUM -> {
            val a = Random.nextInt(6, 15)
            val b = Random.nextInt(5, 13)
            val c = Random.nextInt(10, 42)
            MathPrompt("$a × $b + $c", a * b + c)
        }
        MissionDifficulty.HARD -> {
            val a = Random.nextInt(12, 24)
            val b = Random.nextInt(6, 14)
            val c = Random.nextInt(15, 65)
            val opAdd = Random.nextBoolean()
            if (opAdd) MathPrompt("$a × $b + $c", a * b + c)
            else MathPrompt("$a × $b − $c", a * b - c)
        }
    }
}

@Composable
fun MathMissionView(
    difficulty: MissionDifficulty,
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalAspectColors.current
    val view = LocalView.current
    val totalRounds = when (difficulty) {
        MissionDifficulty.EASY -> 2
        MissionDifficulty.MEDIUM -> 3
        MissionDifficulty.HARD -> 4
    }

    var solvedCount by remember { mutableIntStateOf(0) }
    var currentPrompt by remember(difficulty) { mutableStateOf(generateMathPrompt(difficulty)) }
    var typedDigits by remember { mutableStateOf("") }
    var wrongFlash by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "MATH MISSION • ${solvedCount + 1} OF $totalRounds",
            style = MaterialTheme.typography.labelMedium,
            color = extras.cyanAccent,
            fontWeight = FontWeight.Bold
        )

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = extras.inputSurface,
            border = BorderStroke(1.2.dp, if (wrongFlash) extras.roseAccent else extras.cyanAccent.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(vertical = 18.dp, horizontal = 14.dp)
            ) {
                Text(
                    text = "${currentPrompt.expression} = ?",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = typedDigits.ifBlank { "_ _ _" },
                    style = MaterialTheme.typography.headlineSmall,
                    color = if (wrongFlash) extras.roseAccent else extras.amberAccent,
                    fontWeight = FontWeight.Black
                )
                if (wrongFlash) {
                    Text(
                        text = "Not quite — try again",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.roseAccent
                    )
                }
            }
        }

        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("-", "0", "⌫")
        )
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { key ->
                    OutlinedButton(
                        onClick = {
                            performLightTickHaptic(view)
                            wrongFlash = false
                            when (key) {
                                "⌫" -> if (typedDigits.isNotEmpty()) typedDigits = typedDigits.dropLast(1)
                                "-" -> if (typedDigits.isEmpty()) typedDigits = "-"
                                else -> if (typedDigits.length < 5) typedDigits += key
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("math_key_$key")
                    ) {
                        Text(key, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Button(
            onClick = {
                val parsed = typedDigits.toIntOrNull()
                if (parsed != null && parsed == currentPrompt.answer) {
                    performConfirmHaptic(view)
                    val nextSolved = solvedCount + 1
                    if (nextSolved >= totalRounds) {
                        onCompleted()
                    } else {
                        solvedCount = nextSolved
                        typedDigits = ""
                        currentPrompt = generateMathPrompt(difficulty)
                    }
                } else {
                    wrongFlash = true
                    typedDigits = ""
                }
            },
            enabled = typedDigits.isNotBlank() && typedDigits != "-",
            colors = ButtonDefaults.buttonColors(
                containerColor = extras.emeraldAccent,
                contentColor = Slate950
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("math_submit_btn")
        ) {
            Text(
                text = if (solvedCount + 1 >= totalRounds) "Check & Dismiss Alarm" else "Submit Answer",
                fontWeight = FontWeight.Bold
            )
        }
    }
}
