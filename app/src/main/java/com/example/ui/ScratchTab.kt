package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.unit.dp
import com.example.ai.HandwritingCheckUiState
import com.example.data.ScratchStrokeDoc
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate900

private data class PenColorSpec(val hex: String, val color: Color, val label: String)

private val PEN_COLORS = listOf(
    PenColorSpec("#22D3EE", Color(0xFF22D3EE), "Cyan"),
    PenColorSpec("#FB7185", Color(0xFFFB7185), "Rose"),
    PenColorSpec("#F8FAFC", Color(0xFFF8FAFC), "White"),
    PenColorSpec("#0F172A", Color(0xFF0F172A), "Black")
)

private val PEN_WIDTHS = listOf(
    "Thin" to 2.5f,
    "Med" to 4.5f,
    "Thick" to 8.5f
)

@Composable
fun ScratchTab(
    strokes: List<ScratchStrokeDoc>,
    cloudNotes: String,
    handwritingState: HandwritingCheckUiState = HandwritingCheckUiState.Idle,
    onStrokeCompleted: (colorHex: String, width: Float, eraser: Boolean, points: List<Pair<Float, Float>>) -> Unit,
    onUndoStroke: () -> Unit,
    onClearCanvas: () -> Unit,
    onCheckHandwriting: (Bitmap) -> Unit = {},
    onClearHandwritingCheck: () -> Unit = {},
    onNotesChanged: (String) -> Unit,
    onClearNotes: () -> Unit,
    onAskAiRecallCheck: (String) -> Unit
) {
    val extras = LocalAspectColors.current
    val canvasBg = if (extras.isDark) Slate900 else Color(0xFFF8FAFC)

    var selectedColorHex by remember { mutableStateOf(PEN_COLORS.first().hex) }
    var selectedWidth by remember { mutableFloatStateOf(4.5f) }
    var eraserActive by remember { mutableStateOf(false) }

    val activePoints = remember { mutableStateListOf<Pair<Float, Float>>() }
    var notesDraft by remember { mutableStateOf(cloudNotes) }

    LaunchedEffect(cloudNotes) {
        if (cloudNotes != notesDraft && (notesDraft.isEmpty() || cloudNotes.isEmpty())) {
            notesDraft = cloudNotes
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Finger Scratch Canvas Card
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                            imageVector = Icons.Default.Brush,
                            contentDescription = null,
                            tint = extras.cyanAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Finger Scratch Canvas",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = onUndoStroke,
                            enabled = strokes.isNotEmpty(),
                            modifier = Modifier.testTag("canvas_undo_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Undo,
                                contentDescription = "Undo last stroke",
                                tint = if (strokes.isNotEmpty()) extras.cyanAccent else extras.mutedText.copy(alpha = 0.4f)
                            )
                        }
                        TextButton(
                            onClick = onClearCanvas,
                            modifier = Modifier.testTag("canvas_clear_button")
                        ) {
                            Text(
                                text = "Clear",
                                color = extras.roseAccent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Pen colors, Eraser, and Thickness Toolbar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PEN_COLORS.forEach { spec ->
                            val isSelected = !eraserActive && selectedColorHex == spec.hex
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(spec.color)
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) extras.amberAccent else extras.glassBorder,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        eraserActive = false
                                        selectedColorHex = spec.hex
                                    }
                                    .testTag("pen_color_${spec.label.lowercase()}")
                            )
                        }

                        Surface(
                            onClick = { eraserActive = !eraserActive },
                            shape = RoundedCornerShape(10.dp),
                            color = if (eraserActive) extras.cyanAccent.copy(alpha = 0.22f) else extras.inputSurface,
                            border = BorderStroke(
                                1.dp,
                                if (eraserActive) extras.cyanAccent else extras.glassBorder
                            ),
                            modifier = Modifier.testTag("canvas_eraser_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CleaningServices,
                                    contentDescription = "Eraser",
                                    tint = if (eraserActive) extras.cyanAccent else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Eraser",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (eraserActive) extras.cyanAccent else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        PEN_WIDTHS.forEach { (label, widthVal) ->
                            val selected = selectedWidth == widthVal
                            Surface(
                                onClick = { selectedWidth = widthVal },
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) extras.cyanAccent.copy(alpha = 0.2f) else extras.inputSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) extras.cyanAccent else extras.glassBorder
                                ),
                                modifier = Modifier.testTag("pen_width_${label.lowercase()}")
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) extras.cyanAccent else extras.mutedText,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                // Drawing Surface
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(272.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(canvasBg)
                        .border(1.dp, extras.glassBorder, RoundedCornerShape(14.dp))
                        .testTag("scratch_canvas")
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(selectedColorHex, selectedWidth, eraserActive) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        activePoints.clear()
                                        if (size.width > 0 && size.height > 0) {
                                            activePoints.add(
                                                (offset.x / size.width).coerceIn(0f, 1f) to
                                                    (offset.y / size.height).coerceIn(0f, 1f)
                                            )
                                        }
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        if (size.width > 0 && size.height > 0) {
                                            activePoints.add(
                                                (change.position.x / size.width).coerceIn(0f, 1f) to
                                                    (change.position.y / size.height).coerceIn(0f, 1f)
                                            )
                                        }
                                    },
                                    onDragEnd = {
                                        if (activePoints.isNotEmpty()) {
                                            val snapshot = activePoints.toList()
                                            val widthToSave = if (eraserActive) 18f else selectedWidth
                                            onStrokeCompleted(
                                                selectedColorHex,
                                                widthToSave,
                                                eraserActive,
                                                snapshot
                                            )
                                            activePoints.clear()
                                        }
                                    },
                                    onDragCancel = {
                                        activePoints.clear()
                                    }
                                )
                            }
                    ) {
                        val w = size.width
                        val h = size.height

                        // Render saved Firestore strokes
                        strokes.forEach { stroke ->
                            val pts = stroke.points
                            if (pts.isEmpty()) return@forEach
                            val strokeColor = if (stroke.eraser) canvasBg else parseHexColor(stroke.colorHex)
                            val pxWidth = stroke.strokeWidth.toFloat().dp.toPx()
                            val path = Path().apply {
                                val firstX = ((pts[0]["x"] as? Number)?.toFloat() ?: 0f) * w
                                val firstY = ((pts[0]["y"] as? Number)?.toFloat() ?: 0f) * h
                                moveTo(firstX, firstY)
                                if (pts.size == 1) {
                                    lineTo(firstX + 0.5f, firstY + 0.5f)
                                } else {
                                    for (i in 1 until pts.size) {
                                        val px = ((pts[i]["x"] as? Number)?.toFloat() ?: 0f) * w
                                        val py = ((pts[i]["y"] as? Number)?.toFloat() ?: 0f) * h
                                        lineTo(px, py)
                                    }
                                }
                            }
                            drawPath(
                                path = path,
                                color = strokeColor,
                                style = Stroke(
                                    width = pxWidth,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }

                        // Render active live drag stroke
                        if (activePoints.isNotEmpty()) {
                            val liveColor = if (eraserActive) canvasBg else parseHexColor(selectedColorHex)
                            val liveWidth = (if (eraserActive) 18f else selectedWidth).dp.toPx()
                            val path = Path().apply {
                                moveTo(activePoints[0].first * w, activePoints[0].second * h)
                                if (activePoints.size == 1) {
                                    lineTo(activePoints[0].first * w + 0.5f, activePoints[0].second * h + 0.5f)
                                } else {
                                    for (i in 1 until activePoints.size) {
                                        lineTo(activePoints[i].first * w, activePoints[i].second * h)
                                    }
                                }
                            }
                            drawPath(
                                path = path,
                                color = liveColor,
                                style = Stroke(
                                    width = liveWidth,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }

                    if (strokes.isEmpty() && activePoints.isEmpty()) {
                        Text(
                            text = "Draw formulas, diagrams, or blind-recall derivations here...",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.mutedText.copy(alpha = 0.65f),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 24.dp)
                        )
                    }
                }

                // Scratchpad "Check My Handwriting" AI Solver Button + Feedback
                OutlinedButton(
                    onClick = {
                        if (strokes.isNotEmpty()) {
                            val bmp = renderStrokesToHighContrastBitmap(strokes)
                            onCheckHandwriting(bmp)
                        }
                    },
                    enabled = strokes.isNotEmpty() && handwritingState !is HandwritingCheckUiState.Loading,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (strokes.isNotEmpty()) extras.cyanAccent.copy(alpha = 0.65f) else extras.glassBorder
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = extras.cyanAccent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("scratch_check_handwriting_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Spellcheck,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (handwritingState is HandwritingCheckUiState.Loading) {
                            "Reading your canvas handwriting..."
                        } else {
                            "Check My Handwriting (Maths / Chem AI)"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                when (handwritingState) {
                    HandwritingCheckUiState.Idle -> Unit
                    HandwritingCheckUiState.Loading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                        ) {
                            CircularProgressIndicator(
                                color = extras.cyanAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Checking signs, steps & balanced atoms...",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.mutedText
                            )
                        }
                    }
                    is HandwritingCheckUiState.Streaming, is HandwritingCheckUiState.Success -> {
                        val contentText = when (handwritingState) {
                            is HandwritingCheckUiState.Streaming -> handwritingState.text
                            is HandwritingCheckUiState.Success -> handwritingState.text
                            else -> ""
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = extras.cyanAccent.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "GEMINI HANDWRITING CHECK",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extras.cyanAccent,
                                        fontWeight = FontWeight.Bold
                                    )
                                    IconButton(
                                        onClick = onClearHandwritingCheck,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Dismiss handwriting check",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = contentText,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                    is HandwritingCheckUiState.Error -> {
                        Text(
                            text = handwritingState.message,
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.roseAccent
                        )
                    }
                }
            }
        }

        // Quick Recall Notes Card + Gemini Recall Check
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                            imageVector = Icons.Default.Description,
                            contentDescription = null,
                            tint = extras.amberAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Quick Recall Notes",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    TextButton(
                        onClick = {
                            notesDraft = ""
                            onClearNotes()
                        },
                        modifier = Modifier.testTag("clear_notes_button")
                    ) {
                        Text(
                            text = "Clear Notes",
                            color = extras.mutedText,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                OutlinedTextField(
                    value = notesDraft,
                    onValueChange = { updated ->
                        notesDraft = updated.take(8000)
                        onNotesChanged(notesDraft)
                    },
                    placeholder = {
                        Text(
                            "Type formulas, valencies, or blind-recall points here (auto-saved)...",
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    minLines = 4,
                    maxLines = 8,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = extras.inputSurface,
                        unfocusedContainerColor = extras.inputSurface,
                        focusedBorderColor = extras.cyanAccent,
                        unfocusedBorderColor = extras.glassBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("scratch_notes_input")
                )

                OutlinedButton(
                    onClick = { onAskAiRecallCheck(notesDraft) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = extras.amberAccent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_check_recall_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (notesDraft.isBlank()) "Generate Blind-Recall Quiz with Gemini"
                        else "Quiz & Check My Recall Notes with Gemini",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

private fun parseHexColor(hex: String): Color {
    return try {
        val clean = hex.removePrefix("#")
        val colorLong = clean.toLong(16)
        if (clean.length == 6) {
            Color(0xFF000000L or colorLong)
        } else {
            Color(colorLong)
        }
    } catch (_: Exception) {
        Color(0xFF22D3EE)
    }
}

private fun renderStrokesToHighContrastBitmap(strokes: List<ScratchStrokeDoc>): Bitmap {
    val width = 960
    val height = 640
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    canvas.drawColor(AndroidColor.WHITE)

    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.STROKE
        strokeCap = AndroidPaint.Cap.ROUND
        strokeJoin = AndroidPaint.Join.ROUND
    }

    strokes.forEach { stroke ->
        val pts = stroke.points
        if (pts.isEmpty()) return@forEach
        paint.color = when {
            stroke.eraser -> AndroidColor.WHITE
            stroke.colorHex.equals("#F8FAFC", ignoreCase = true) -> AndroidColor.parseColor("#0F172A")
            stroke.colorHex.equals("#22D3EE", ignoreCase = true) -> AndroidColor.parseColor("#0369A1")
            stroke.colorHex.equals("#FB7185", ignoreCase = true) -> AndroidColor.parseColor("#BE123C")
            else -> AndroidColor.parseColor("#0F172A")
        }
        paint.strokeWidth = (stroke.strokeWidth.toFloat() * 2.2f).coerceIn(4f, 36f)
        val path = AndroidPath()
        val x0 = ((pts[0]["x"] as? Number)?.toFloat() ?: 0f) * width
        val y0 = ((pts[0]["y"] as? Number)?.toFloat() ?: 0f) * height
        path.moveTo(x0, y0)
        if (pts.size == 1) {
            path.lineTo(x0 + 1f, y0 + 1f)
        } else {
            for (i in 1 until pts.size) {
                val xi = ((pts[i]["x"] as? Number)?.toFloat() ?: 0f) * width
                val yi = ((pts[i]["y"] as? Number)?.toFloat() ?: 0f) * height
                path.lineTo(xi, yi)
            }
        }
        canvas.drawPath(path, paint)
    }
    return bitmap
}
