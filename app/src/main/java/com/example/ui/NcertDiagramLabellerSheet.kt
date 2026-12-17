package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalAspectColors
import kotlin.math.roundToInt

private enum class DiagramBoardId { HEART, NEPHRON, REFLEX_ARC, CONCAVE_MIRROR, INDIA_MAP }

private data class DiagramPin(
    val number: Int,
    val xFrac: Float,
    val yFrac: Float,
    val correctLabel: String,
    val options: List<String>,
    val hint: String
)

private data class DiagramBoard(
    val id: DiagramBoardId,
    val title: String,
    val subjectTag: String,
    val pins: List<DiagramPin>
)

private val NCERT_DIAGRAM_BOARDS = listOf(
    DiagramBoard(
        id = DiagramBoardId.HEART,
        title = "Human Heart",
        subjectTag = "Bio Ch.5",
        pins = listOf(
            DiagramPin(1, 0.30f, 0.34f, "Right Atrium", listOf("Right Atrium", "Left Atrium", "Aorta", "Septum"), "Receives deoxygenated blood from Vena Cava"),
            DiagramPin(2, 0.70f, 0.34f, "Left Atrium", listOf("Right Ventricle", "Left Atrium", "Pulmonary Vein", "Vena Cava"), "Receives oxygenated blood from lungs"),
            DiagramPin(3, 0.32f, 0.68f, "Right Ventricle", listOf("Left Ventricle", "Right Ventricle", "Aorta", "Pulmonary Artery"), "Pumps deoxygenated blood to lungs"),
            DiagramPin(4, 0.68f, 0.68f, "Left Ventricle", listOf("Left Ventricle", "Right Atrium", "Septum", "Vena Cava"), "Thickest muscular wall; pumps blood to body"),
            DiagramPin(5, 0.54f, 0.14f, "Aorta", listOf("Vena Cava", "Aorta", "Septum", "Right Atrium"), "Largest artery carrying oxygenated blood out"),
            DiagramPin(6, 0.50f, 0.60f, "Septum", listOf("Pulmonary Valve", "Aorta", "Septum", "Left Atrium"), "Dividing wall preventing mixing of blood")
        )
    ),
    DiagramBoard(
        id = DiagramBoardId.NEPHRON,
        title = "Human Nephron",
        subjectTag = "Bio Ch.5",
        pins = listOf(
            DiagramPin(1, 0.22f, 0.34f, "Bowman's Capsule", listOf("Bowman's Capsule", "Collecting Duct", "Loop of Henle", "Ureter"), "Cup-shaped structure surrounding capillary tuft"),
            DiagramPin(2, 0.24f, 0.24f, "Glomerulus", listOf("Collecting Duct", "Glomerulus", "Renal Vein", "Tubule"), "Cluster of capillaries where ultrafiltration happens"),
            DiagramPin(3, 0.52f, 0.68f, "Tubular Part (Loop)", listOf("Aorta", "Bowman's Capsule", "Tubular Part (Loop)", "Glomerulus"), "Selective reabsorption of glucose, amino acids & water"),
            DiagramPin(4, 0.84f, 0.44f, "Collecting Duct", listOf("Collecting Duct", "Glomerulus", "Renal Artery", "Bowman's Capsule"), "Collects urine from multiple nephrons toward ureter")
        )
    ),
    DiagramBoard(
        id = DiagramBoardId.REFLEX_ARC,
        title = "Reflex Arc",
        subjectTag = "Bio Ch.6",
        pins = listOf(
            DiagramPin(1, 0.15f, 0.72f, "Receptor (Skin)", listOf("Receptor (Skin)", "Effector (Muscle)", "Motor Neuron", "Relay Neuron"), "Detects heat/pain stimulus first"),
            DiagramPin(2, 0.38f, 0.34f, "Sensory Neuron", listOf("Motor Neuron", "Sensory Neuron", "Effector", "Synapse"), "Carries impulse from receptor to spinal cord"),
            DiagramPin(3, 0.66f, 0.28f, "Spinal Cord (CNS)", listOf("Cerebellum", "Spinal Cord (CNS)", "Receptor", "Effector"), "Processes instant reflex via relay neuron"),
            DiagramPin(4, 0.50f, 0.68f, "Motor Neuron", listOf("Sensory Neuron", "Motor Neuron", "Receptor", "Skull"), "Carries command from spinal cord to muscle"),
            DiagramPin(5, 0.22f, 0.86f, "Effector (Arm Muscle)", listOf("Receptor", "Effector (Arm Muscle)", "Relay Neuron", "Sensory Nerve"), "Contracts to pull hand away instantly")
        )
    ),
    DiagramBoard(
        id = DiagramBoardId.CONCAVE_MIRROR,
        title = "Concave Mirror",
        subjectTag = "Physics Ch.9",
        pins = listOf(
            DiagramPin(1, 0.84f, 0.50f, "Pole (P)", listOf("Pole (P)", "Focus (F)", "Centre (C)", "Object"), "Geometric midpoint of the mirror surface"),
            DiagramPin(2, 0.60f, 0.50f, "Principal Focus (F)", listOf("Centre of Curvature (C)", "Principal Focus (F)", "Pole (P)", "Virtual Image"), "Parallel rays converge here after reflection"),
            DiagramPin(3, 0.36f, 0.50f, "Centre of Curvature (C)", listOf("Pole (P)", "Focus (F)", "Centre of Curvature (C)", "Aperture"), "Center of sphere; R = 2f"),
            DiagramPin(4, 0.20f, 0.28f, "Object (Beyond C)", listOf("Object (Beyond C)", "Real Image", "Focus (F)", "Pole (P)"), "Placed upright beyond C"),
            DiagramPin(5, 0.48f, 0.68f, "Real & Inverted Image", listOf("Virtual Image", "Real & Inverted Image", "Pole (P)", "Object"), "Formed between F and C, diminished & inverted")
        )
    ),
    DiagramBoard(
        id = DiagramBoardId.INDIA_MAP,
        title = "India Board Map",
        subjectTag = "SST Map Work",
        pins = listOf(
            DiagramPin(1, 0.34f, 0.22f, "Amritsar (Jallianwala Bagh)", listOf("Amritsar (Jallianwala Bagh)", "Dandi (Salt March)", "Champaran", "Kalpakkam"), "Punjab — 1919 Jallianwala Bagh massacre site"),
            DiagramPin(2, 0.60f, 0.36f, "Champaran (Indigo)", listOf("Hirakud Dam", "Champaran (Indigo)", "Amritsar", "Dandi"), "Bihar — 1917 Indigo planters Satyagraha"),
            DiagramPin(3, 0.25f, 0.50f, "Dandi (Salt March)", listOf("Dandi (Salt March)", "Nagpur", "Amritsar", "Hirakud Dam"), "Gujarat coast — 1930 Civil Disobedience Movement"),
            DiagramPin(4, 0.62f, 0.54f, "Hirakud Dam (Mahanadi)", listOf("Bhakra Nangal", "Hirakud Dam (Mahanadi)", "Kalpakkam", "Champaran"), "Odisha — built across the Mahanadi river"),
            DiagramPin(5, 0.48f, 0.80f, "Kalpakkam (Nuclear Plant)", listOf("Narora", "Tarapur", "Kalpakkam (Nuclear Plant)", "Dandi"), "Tamil Nadu coast — major CBSE Geography map pin")
        )
    )
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NcertDiagramLabellerSheet(
    onDismiss: () -> Unit
) {
    val extras = LocalAspectColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedBoardIdx by remember { mutableIntStateOf(0) }
    val board = NCERT_DIAGRAM_BOARDS[selectedBoardIdx]

    val solvedPins = remember(selectedBoardIdx) { mutableStateMapOf<Int, Boolean>() }
    var activePinNumber by remember(selectedBoardIdx) { mutableIntStateOf(board.pins.first().number) }
    var showHint by remember(selectedBoardIdx, activePinNumber) { mutableStateOf(false) }
    var feedbackText by remember(selectedBoardIdx, activePinNumber) { mutableStateOf<String?>(null) }
    var feedbackPositive by remember(selectedBoardIdx, activePinNumber) { mutableStateOf(true) }

    val activePin = board.pins.firstOrNull { it.number == activePinNumber } ?: board.pins.first()
    val solvedCount = solvedPins.count { it.value }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Map, contentDescription = null, tint = extras.emeraldAccent)
                    Column {
                        Text(
                            text = "NCERT Diagram & Map Labeller",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Tap any numbered pin to recall high-weightage CBSE labels",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.mutedText
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_diagram_labeller_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }

            // Board selector chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                NCERT_DIAGRAM_BOARDS.forEachIndexed { idx, item ->
                    FilterChip(
                        selected = idx == selectedBoardIdx,
                        onClick = { selectedBoardIdx = idx },
                        label = {
                            Text(
                                text = "${item.title} (${item.subjectTag})",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    )
                }
            }

            // Progress Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Board Mastery: $solvedCount / ${board.pins.size} pins labelled",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (solvedCount == board.pins.size) extras.emeraldAccent else extras.cyanAccent,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(
                    onClick = {
                        solvedPins.clear()
                        activePinNumber = board.pins.first().number
                        feedbackText = null
                    },
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reset", style = MaterialTheme.typography.labelSmall)
                }
            }

            // Interactive Schematic Canvas + Tappable Numbered Pins
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(236.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0A1220))
                    .border(1.dp, extras.cyanAccent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .testTag("ncert_diagram_canvas")
            ) {
                val boxWidthPx = constraints.maxWidth.toFloat()
                val boxHeightPx = constraints.maxHeight.toFloat()

                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawNcertSchematic(board.id)
                }

                board.pins.forEach { pin ->
                    val isSolved = solvedPins[pin.number] == true
                    val isSelected = pin.number == activePinNumber
                    val pinColor = when {
                        isSolved -> Color(0xFF10B981)
                        isSelected -> Color(0xFFF59E0B)
                        else -> Color(0xFF22D3EE)
                    }
                    val pinSizeDp = 34.dp
                    val xPx = (pin.xFrac * boxWidthPx).roundToInt()
                    val yPx = (pin.yFrac * boxHeightPx).roundToInt()

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .offset { IntOffset(xPx - 44, yPx - 44) }
                            .size(pinSizeDp)
                            .clip(CircleShape)
                            .background(pinColor)
                            .border(
                                width = if (isSelected) 3.dp else 1.5.dp,
                                color = Color.White,
                                shape = CircleShape
                            )
                            .clickable {
                                activePinNumber = pin.number
                                feedbackText = null
                            }
                            .testTag("diagram_pin_${pin.number}")
                    ) {
                        if (isSolved) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Pin ${pin.number} solved",
                                tint = Color(0xFF052E16),
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Text(
                                text = pin.number.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0F172A)
                            )
                        }
                    }
                }
            }

            // Active Pin Quiz Panel
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = extras.inputSurface,
                border = BorderStroke(1.dp, extras.glassBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Identify Pin #${activePin.number}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = extras.amberAccent
                        )
                        OutlinedButton(
                            onClick = { showHint = !showHint },
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Icon(Icons.Default.Lightbulb, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (showHint) "Hide Hint" else "NCERT Hint", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    if (showHint) {
                        Text(
                            text = "Hint: ${activePin.hint}",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.cyanAccent
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        activePin.options.forEach { option ->
                            val isCorrectSolved = solvedPins[activePin.number] == true && option == activePin.correctLabel
                            Surface(
                                onClick = {
                                    if (option == activePin.correctLabel) {
                                        solvedPins[activePin.number] = true
                                        feedbackPositive = true
                                        feedbackText = "✓ Correct! Pin #${activePin.number} is ${activePin.correctLabel}."
                                        val nextUnsolved = board.pins.firstOrNull { solvedPins[it.number] != true }
                                        if (nextUnsolved != null) {
                                            activePinNumber = nextUnsolved.number
                                        }
                                    } else {
                                        feedbackPositive = false
                                        feedbackText = "Not quite — tap NCERT Hint or try another label!"
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isCorrectSolved) extras.emeraldAccent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isCorrectSolved) extras.emeraldAccent else extras.glassBorder
                                )
                            ) {
                                Text(
                                    text = option,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isCorrectSolved) extras.emeraldAccent else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }

                    if (!feedbackText.isNullOrBlank()) {
                        Text(
                            text = feedbackText!!,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (feedbackPositive) extras.emeraldAccent else extras.roseAccent
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
        }
    }
}

private fun DrawScope.drawNcertSchematic(boardId: DiagramBoardId) {
    val w = size.width
    val h = size.height

    when (boardId) {
        DiagramBoardId.HEART -> {
            // Outer stylized 4-chamber heart outline
            drawRoundRect(
                color = Color(0xFFFB7185).copy(alpha = 0.16f),
                topLeft = Offset(w * 0.20f, h * 0.22f),
                size = Size(w * 0.60f, h * 0.64f),
                cornerRadius = CornerRadius(72f, 72f)
            )
            drawRoundRect(
                color = Color(0xFFFB7185),
                topLeft = Offset(w * 0.20f, h * 0.22f),
                size = Size(w * 0.60f, h * 0.64f),
                cornerRadius = CornerRadius(72f, 72f),
                style = Stroke(width = 5f)
            )
            // Septum vertical divider
            drawLine(
                color = Color(0xFFFDE68A),
                start = Offset(w * 0.50f, h * 0.24f),
                end = Offset(w * 0.50f, h * 0.84f),
                strokeWidth = 7f,
                cap = StrokeCap.Round
            )
            // Atria/Ventricles horizontal valve line
            drawLine(
                color = Color(0xFF94A3B8),
                start = Offset(w * 0.22f, h * 0.50f),
                end = Offset(w * 0.78f, h * 0.50f),
                strokeWidth = 4f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
            )
            // Aorta arch at top
            drawArc(
                color = Color(0xFFEF4444),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(w * 0.42f, h * 0.06f),
                size = Size(w * 0.24f, h * 0.26f),
                style = Stroke(width = 8f, cap = StrokeCap.Round)
            )
            // Deoxygenated right side tint
            drawRect(
                color = Color(0xFF38BDF8).copy(alpha = 0.12f),
                topLeft = Offset(w * 0.21f, h * 0.24f),
                size = Size(w * 0.28f, h * 0.60f)
            )
        }

        DiagramBoardId.NEPHRON -> {
            // Bowman's capsule C-cup
            drawArc(
                color = Color(0xFFF59E0B),
                startAngle = 35f,
                sweepAngle = 290f,
                useCenter = false,
                topLeft = Offset(w * 0.12f, h * 0.16f),
                size = Size(w * 0.22f, h * 0.34f),
                style = Stroke(width = 6f, cap = StrokeCap.Round)
            )
            // Glomerulus capillary tuft
            drawCircle(
                color = Color(0xFFFB7185).copy(alpha = 0.7f),
                radius = h * 0.09f,
                center = Offset(w * 0.23f, h * 0.31f),
                style = Stroke(width = 5f)
            )
            // Tubule + Loop of Henle path
            val tubule = Path().apply {
                moveTo(w * 0.32f, h * 0.34f)
                lineTo(w * 0.45f, h * 0.34f)
                lineTo(w * 0.45f, h * 0.80f)
                lineTo(w * 0.60f, h * 0.80f)
                lineTo(w * 0.60f, h * 0.30f)
                lineTo(w * 0.82f, h * 0.30f)
            }
            drawPath(
                path = tubule,
                color = Color(0xFF38BDF8),
                style = Stroke(width = 7f, cap = StrokeCap.Round)
            )
            // Collecting Duct vertical pipe
            drawLine(
                color = Color(0xFF10B981),
                start = Offset(w * 0.84f, h * 0.16f),
                end = Offset(w * 0.84f, h * 0.88f),
                strokeWidth = 10f,
                cap = StrokeCap.Round
            )
        }

        DiagramBoardId.REFLEX_ARC -> {
            // Spinal cord oval on right
            drawOval(
                color = Color(0xFFA78BFA).copy(alpha = 0.25f),
                topLeft = Offset(w * 0.56f, h * 0.14f),
                size = Size(w * 0.28f, h * 0.42f)
            )
            drawOval(
                color = Color(0xFFA78BFA),
                topLeft = Offset(w * 0.56f, h * 0.14f),
                size = Size(w * 0.28f, h * 0.42f),
                style = Stroke(width = 5f)
            )
            // Sensory path (receptor -> spinal cord)
            val sensory = Path().apply {
                moveTo(w * 0.15f, h * 0.72f)
                quadraticTo(w * 0.26f, h * 0.22f, w * 0.62f, h * 0.28f)
            }
            drawPath(sensory, color = Color(0xFF22D3EE), style = Stroke(width = 6f, cap = StrokeCap.Round))
            // Motor path (spinal cord -> effector)
            val motor = Path().apply {
                moveTo(w * 0.66f, h * 0.42f)
                quadraticTo(w * 0.52f, h * 0.80f, w * 0.22f, h * 0.86f)
            }
            drawPath(motor, color = Color(0xFFF59E0B), style = Stroke(width = 6f, cap = StrokeCap.Round))
            // Receptor & Effector boxes
            drawCircle(color = Color(0xFFFB7185), radius = 18f, center = Offset(w * 0.15f, h * 0.72f))
            drawRoundRect(
                color = Color(0xFF10B981).copy(alpha = 0.5f),
                topLeft = Offset(w * 0.14f, h * 0.80f),
                size = Size(w * 0.18f, h * 0.12f),
                cornerRadius = CornerRadius(12f, 12f)
            )
        }

        DiagramBoardId.CONCAVE_MIRROR -> {
            // Principal Axis
            drawLine(
                color = Color(0xFF94A3B8),
                start = Offset(w * 0.06f, h * 0.50f),
                end = Offset(w * 0.92f, h * 0.50f),
                strokeWidth = 3f
            )
            // Concave mirror arc on right
            drawArc(
                color = Color(0xFF38BDF8),
                startAngle = -65f,
                sweepAngle = 130f,
                useCenter = false,
                topLeft = Offset(w * 0.68f, h * 0.10f),
                size = Size(w * 0.20f, h * 0.80f),
                style = Stroke(width = 8f, cap = StrokeCap.Round)
            )
            // Object arrow beyond C
            drawLine(Color(0xFF10B981), Offset(w * 0.20f, h * 0.50f), Offset(w * 0.20f, h * 0.24f), strokeWidth = 6f)
            // Ray 1 parallel then through F
            drawLine(Color(0xFFF59E0B), Offset(w * 0.20f, h * 0.24f), Offset(w * 0.82f, h * 0.24f), strokeWidth = 4f)
            drawLine(Color(0xFFF59E0B), Offset(w * 0.82f, h * 0.24f), Offset(w * 0.42f, h * 0.78f), strokeWidth = 4f)
            // Ray 2 through C
            drawLine(Color(0xFFFB7185), Offset(w * 0.20f, h * 0.24f), Offset(w * 0.62f, h * 0.78f), strokeWidth = 3.5f)
            // Real inverted image between F and C
            drawLine(Color(0xFFA78BFA), Offset(w * 0.48f, h * 0.50f), Offset(w * 0.48f, h * 0.70f), strokeWidth = 6f)
        }

        DiagramBoardId.INDIA_MAP -> {
            // Stylized India Map Silhouette
            val india = Path().apply {
                moveTo(w * 0.42f, h * 0.08f)
                lineTo(w * 0.52f, h * 0.16f)
                lineTo(w * 0.58f, h * 0.28f)
                lineTo(w * 0.74f, h * 0.34f)
                lineTo(w * 0.82f, h * 0.42f)
                lineTo(w * 0.70f, h * 0.52f)
                lineTo(w * 0.58f, h * 0.68f)
                lineTo(w * 0.46f, h * 0.90f)
                lineTo(w * 0.36f, h * 0.70f)
                lineTo(w * 0.28f, h * 0.54f)
                lineTo(w * 0.20f, h * 0.46f)
                lineTo(w * 0.28f, h * 0.32f)
                lineTo(w * 0.34f, h * 0.16f)
                close()
            }
            drawPath(india, color = Color(0xFF10B981).copy(alpha = 0.18f))
            drawPath(india, color = Color(0xFF10B981), style = Stroke(width = 5f))
            // Grid lines for latitude/longitude feel
            drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, h * 0.50f), Offset(w, h * 0.50f), 2f)
            drawLine(Color.White.copy(alpha = 0.08f), Offset(w * 0.50f, 0f), Offset(w * 0.50f, h), 2f)
        }
    }
}
