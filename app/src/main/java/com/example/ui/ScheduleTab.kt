package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BLOCK_TYPES
import com.example.data.CustomDayPreset
import com.example.data.ScheduleBlockDoc
import com.example.data.TimerPreset
import com.example.data.format12h
import com.example.data.isValidHHmm
import com.example.data.parseMinutes
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import kotlin.math.roundToInt

@Composable
fun ScheduleTab(
    blocks: List<ScheduleBlockDoc>,
    activeBlockId: String?,
    activeBlockProgress: Float = 0f,
    activeBlockRemainingMinutes: Int = 0,
    dayMode: String,
    activeCustomPreset: CustomDayPreset = CustomDayPreset.EXTRA_STUDY,
    isTimerRunning: Boolean = false,
    onSelectDayMode: (String) -> Unit = {},
    onSelectCustomDayPreset: (CustomDayPreset) -> Unit = {},
    onLaunchTimer: (TimerPreset) -> Unit,
    onSwipeStartFocus: (ScheduleBlockDoc) -> Unit = {},
    onOpenAiRescheduler: () -> Unit,
    onSaveBlock: (existingId: String?, start: String, end: String, title: String, type: String) -> Unit,
    onDeleteBlock: (String) -> Unit,
    onResetDefault: () -> Unit
) {
    val extras = LocalAspectColors.current
    var isEditMode by remember { mutableStateOf(false) }
    var editingBlock by remember { mutableStateOf<ScheduleBlockDoc?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var pendingSwipeReplaceBlock by remember { mutableStateOf<ScheduleBlockDoc?>(null) }
    var pendingPresetConfirm by remember { mutableStateOf<CustomDayPreset?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 3-Way Animated Day Mode Switcher Pill (Weekday | Sunday | Custom)
        ThreeWayDayModeSwitcher(
            selectedMode = dayMode,
            onSelectMode = onSelectDayMode
        )

        // Custom Day Preset Selector Strip (Extra Study | Rest Day | DIY Custom)
        AnimatedVisibility(visible = dayMode == "custom") {
            CustomDayPresetStrip(
                activePreset = activeCustomPreset,
                onPickPreset = { chosen ->
                    if (chosen == CustomDayPreset.DIY_CUSTOM || blocks.isEmpty()) {
                        onSelectCustomDayPreset(chosen)
                    } else if (chosen != activeCustomPreset) {
                        pendingPresetConfirm = chosen
                    } else {
                        pendingPresetConfirm = chosen
                    }
                }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = when (dayMode) {
                    "sunday" -> "SUNDAY MOCK SCHEDULE"
                    "custom" -> "CUSTOM • ${activeCustomPreset.label.uppercase()}"
                    else -> "WEEKDAY SCHEDULE"
                },
                style = MaterialTheme.typography.titleSmall,
                color = extras.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isEditMode) {
                    OutlinedButton(
                        onClick = onResetDefault,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        border = BorderStroke(1.dp, extras.roseAccent.copy(alpha = 0.55f)),
                        modifier = Modifier.testTag("reset_schedule_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Restore,
                            contentDescription = null,
                            tint = extras.roseAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Reset",
                            style = MaterialTheme.typography.labelMedium,
                            color = extras.roseAccent
                        )
                    }
                    Button(
                        onClick = { showAddDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.cyanAccent,
                            contentColor = Slate950
                        ),
                        modifier = Modifier.testTag("add_block_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Add", style = MaterialTheme.typography.labelMedium)
                    }
                }

                if (!isEditMode) {
                    OutlinedButton(
                        onClick = onOpenAiRescheduler,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.65f)),
                        modifier = Modifier.testTag("ai_rescheduler_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = extras.amberAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "AI Rebalance",
                            style = MaterialTheme.typography.labelMedium,
                            color = extras.amberAccent
                        )
                    }
                }

                OutlinedButton(
                    onClick = { isEditMode = !isEditMode },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    border = BorderStroke(1.dp, if (isEditMode) extras.cyanAccent else extras.glassBorder),
                    modifier = Modifier.testTag("edit_schedule_toggle_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        tint = if (isEditMode) extras.cyanAccent else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (isEditMode) "Done" else "Edit",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isEditMode) extras.cyanAccent else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        if (blocks.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "No schedule blocks yet",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Tap Edit to add blocks, pick a Custom preset, or restore the default routine.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedText
                    )
                    OutlinedButton(onClick = onResetDefault) {
                        Text("Restore Default Schedule")
                    }
                }
            }
        } else {
            if (!isEditMode) {
                Text(
                    text = "Tip: Swipe right on any block to launch Focus immediately \u2192",
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.mutedText
                )
            }
            blocks.forEach { block ->
                val isActive = block.id == activeBlockId
                val animatedProgress by animateFloatAsState(
                    targetValue = if (isActive) activeBlockProgress.coerceIn(0f, 1f) else 0f,
                    label = "active_block_progress_${block.id}"
                )

                val cardContent: @Composable () -> Unit = {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("schedule_block_${block.id}"),
                        activeGlow = isActive,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "${format12h(block.startTime)} \u2013 ${format12h(block.endTime)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isActive) extras.cyanAccent else extras.cyanAccent.copy(alpha = 0.85f)
                                        )
                                        if (isActive) {
                                            Box(
                                                modifier = Modifier
                                                    .background(
                                                        extras.cyanAccent.copy(alpha = 0.2f),
                                                        RoundedCornerShape(6.dp)
                                                    )
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = "LIVE",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = extras.cyanAccent
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = block.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (isEditMode) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedButton(
                                            onClick = { editingBlock = block },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("edit_block_${block.id}")
                                        ) {
                                            Text("Edit", style = MaterialTheme.typography.labelMedium)
                                        }
                                        IconButton(
                                            onClick = { onDeleteBlock(block.id) },
                                            modifier = Modifier.testTag("delete_block_${block.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "Delete block",
                                                tint = extras.roseAccent
                                            )
                                        }
                                    }
                                } else if (block.blockType == "study" || block.blockType == "workout") {
                                    Surface(
                                        onClick = {
                                            if (block.blockType == "workout") {
                                                onLaunchTimer(TimerPreset.WORKOUT)
                                            } else {
                                                onLaunchTimer(TimerPreset.DEEP_FOCUS)
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = extras.cyanAccent.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, extras.cyanAccent.copy(alpha = 0.35f)),
                                        modifier = Modifier.testTag("focus_launch_${block.id}")
                                    ) {
                                        Text(
                                            text = if (block.blockType == "workout") "8 PM Timer" else "Focus",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = extras.cyanAccent,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }

                            // Live Time-Progress Bar inside Active Schedule Block
                            if (isActive) {
                                val pct = (animatedProgress * 100f).roundToInt().coerceIn(0, 100)
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("active_block_live_progress")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "$pct% elapsed",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = extras.cyanAccent,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${activeBlockRemainingMinutes.coerceAtLeast(1)}m remaining",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = extras.emeraldAccent,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(extras.inputSurface)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(animatedProgress.coerceAtLeast(0.03f))
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(
                                                    Brush.horizontalGradient(
                                                        listOf(extras.cyanAccent, extras.emeraldAccent)
                                                    )
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (isEditMode) {
                    cardContent()
                } else {
                    SwipeToFocusScheduleWrapper(
                        onSwipeLaunchFocus = {
                            if (isTimerRunning) {
                                pendingSwipeReplaceBlock = block
                            } else {
                                onSwipeStartFocus(block)
                            }
                        }
                    ) {
                        cardContent()
                    }
                }
            }
        }
    }

    pendingPresetConfirm?.let { preset ->
        AlertDialog(
            onDismissRequest = { pendingPresetConfirm = null },
            title = { Text("Load ${preset.label} Preset?") },
            text = {
                Text(
                    "Replace your Custom Day blocks with the ${preset.label} template (${preset.tagline})? Your Weekday and Sunday schedules stay untouched."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingPresetConfirm = null
                        onSelectCustomDayPreset(preset)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extras.cyanAccent,
                        contentColor = Slate950
                    ),
                    modifier = Modifier.testTag("confirm_custom_preset_btn")
                ) {
                    Text("Load Preset", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPresetConfirm = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    pendingSwipeReplaceBlock?.let { targetBlock ->
        AlertDialog(
            onDismissRequest = { pendingSwipeReplaceBlock = null },
            title = { Text("Replace Active Focus Session?") },
            text = {
                Text(
                    "A Focus session is currently running. Start \"${targetBlock.title}\" instead?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingSwipeReplaceBlock = null
                        onSwipeStartFocus(targetBlock)
                    },
                    modifier = Modifier.testTag("confirm_replace_focus_button")
                ) {
                    Text("Start New Focus", color = extras.cyanAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingSwipeReplaceBlock = null }) {
                    Text("Keep Current")
                }
            }
        )
    }

    if (editingBlock != null) {
        val target = editingBlock!!
        ScheduleBlockEditorDialog(
            dialogTitle = "Edit Schedule Block",
            initialStart = target.startTime,
            initialEnd = target.endTime,
            initialTitle = target.title,
            initialType = target.blockType,
            onDismiss = { editingBlock = null },
            onConfirm = { s, e, t, type ->
                onSaveBlock(target.id, s, e, t, type)
                editingBlock = null
            }
        )
    }

    if (showAddDialog) {
        ScheduleBlockEditorDialog(
            dialogTitle = "Add Schedule Block",
            initialStart = "16:00",
            initialEnd = "17:00",
            initialTitle = "",
            initialType = "study",
            onDismiss = { showAddDialog = false },
            onConfirm = { s, e, t, type ->
                onSaveBlock(null, s, e, t, type)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun ThreeWayDayModeSwitcher(
    selectedMode: String,
    onSelectMode: (String) -> Unit
) {
    val extras = LocalAspectColors.current
    val modes = listOf(
        "weekday" to "Weekday",
        "sunday" to "Sunday",
        "custom" to "Custom Day"
    )
    val selectedIndex = modes.indexOfFirst { it.first == selectedMode }.coerceAtLeast(0)

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = extras.inputSurface,
        border = BorderStroke(1.dp, extras.glassBorder),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("three_way_day_mode_switcher")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
        ) {
            val slotWidth = maxWidth / modes.size
            val indicatorOffset by animateDpAsState(
                targetValue = slotWidth * selectedIndex,
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "day_mode_pill_offset"
            )

            // Sliding Glowing Active Pill
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(slotWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        when (selectedMode) {
                            "custom" -> extras.amberAccent.copy(alpha = 0.24f)
                            "sunday" -> extras.emeraldAccent.copy(alpha = 0.22f)
                            else -> extras.cyanAccent.copy(alpha = 0.22f)
                        }
                    )
            )

            Row(modifier = Modifier.fillMaxWidth()) {
                modes.forEach { (modeKey, label) ->
                    val isSelected = modeKey == selectedMode
                    val activeTint = when (modeKey) {
                        "custom" -> extras.amberAccent
                        "sunday" -> extras.emeraldAccent
                        else -> extras.cyanAccent
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onSelectMode(modeKey) }
                            .testTag("day_mode_pill_$modeKey")
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (isSelected) activeTint else extras.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomDayPresetStrip(
    activePreset: CustomDayPreset,
    onPickPreset: (CustomDayPreset) -> Unit
) {
    val extras = LocalAspectColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("custom_day_preset_strip"),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CustomDayPreset.entries.forEach { preset ->
            val selected = preset == activePreset
            val accent = when (preset) {
                CustomDayPreset.EXTRA_STUDY -> extras.amberAccent
                CustomDayPreset.REST_DAY -> extras.emeraldAccent
                CustomDayPreset.DIY_CUSTOM -> extras.cyanAccent
            }
            val icon = when (preset) {
                CustomDayPreset.EXTRA_STUDY -> Icons.Default.Bolt
                CustomDayPreset.REST_DAY -> Icons.Default.SelfImprovement
                CustomDayPreset.DIY_CUSTOM -> Icons.Default.Tune
            }
            Surface(
                onClick = { onPickPreset(preset) },
                shape = RoundedCornerShape(14.dp),
                color = if (selected) accent.copy(alpha = 0.16f) else extras.inputSurface,
                border = BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) accent else extras.glassBorder
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("custom_preset_${preset.id}")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = preset.label,
                        tint = if (selected) accent else extras.mutedText,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when (preset) {
                            CustomDayPreset.EXTRA_STUDY -> "8h+ Sprint"
                            CustomDayPreset.REST_DAY -> "Recharge"
                            CustomDayPreset.DIY_CUSTOM -> "Free Edit"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.mutedText,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleBlockEditorDialog(
    dialogTitle: String,
    initialStart: String,
    initialEnd: String,
    initialTitle: String,
    initialType: String,
    onDismiss: () -> Unit,
    onConfirm: (start: String, end: String, title: String, type: String) -> Unit
) {
    var startTime by remember { mutableStateOf(initialStart) }
    var endTime by remember { mutableStateOf(initialEnd) }
    var title by remember { mutableStateOf(initialTitle) }
    var blockType by remember { mutableStateOf(initialType) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = startTime,
                        onValueChange = { startTime = it.take(5); errorMsg = null },
                        label = { Text("Start (24h)") },
                        placeholder = { Text("08:00") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("block_start_input")
                    )
                    OutlinedTextField(
                        value = endTime,
                        onValueChange = { endTime = it.take(5); errorMsg = null },
                        label = { Text("End (24h)") },
                        placeholder = { Text("09:30") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("block_end_input")
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(100); errorMsg = null },
                    label = { Text("Activity Title") },
                    placeholder = { Text("e.g. Physics Derivations") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("block_title_input")
                )

                Text(
                    text = "Category",
                    style = MaterialTheme.typography.labelMedium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    BLOCK_TYPES.forEach { (typeKey, label) ->
                        FilterChip(
                            selected = blockType == typeKey,
                            onClick = { blockType = typeKey },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }

                if (errorMsg != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val s = startTime.trim()
                    val e = endTime.trim()
                    val t = title.trim()
                    when {
                        !isValidHHmm(s) || !isValidHHmm(e) ->
                            errorMsg = "Enter valid 24-hour times like 08:00 and 09:30."
                        parseMinutes(e) <= parseMinutes(s) ->
                            errorMsg = "End time must be after start time."
                        t.isEmpty() ->
                            errorMsg = "Please enter an activity title."
                        else -> onConfirm(s, e, t, blockType)
                    }
                },
                modifier = Modifier.testTag("save_block_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
