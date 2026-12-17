package com.example.alarm

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MainActivity
import com.example.discipline.DisciplineRepository
import com.example.missions.MathMissionView
import com.example.missions.MemoryGridMissionView
import com.example.missions.PhotoDeskMissionView
import com.example.missions.ShakeStepsMissionView
import com.example.missions.TypingMissionView
import com.example.ui.performConfirmHaptic
import com.example.ui.theme.AspectTrackerTheme
import com.example.ui.theme.LocalAspectColors
import com.example.ui.theme.Slate950
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AlarmRingingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()

        val alarmId = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID) ?: ""
        val snoozeCount = intent.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_COUNT, 0)
        val testMode = intent.getBooleanExtra(AlarmScheduler.EXTRA_TEST_MODE, false)

        val alarmStore = DeviceAlarmStore(applicationContext)
        val disciplineRepo = DisciplineRepository(applicationContext)

        setContent {
            var alarm by remember { mutableStateOf<RiseAlarm?>(null) }
            val scope = rememberCoroutineScope()

            LaunchedEffect(alarmId) {
                val found = alarmStore.getAlarmsSnapshot().firstOrNull { it.id == alarmId }
                alarm = found ?: RiseAlarm(
                    id = alarmId.ifBlank { "test" },
                    label = if (testMode) "Mission Test Preview" else "Aspect Wake Alarm",
                    missionType = WakeMissionType.MATH
                )
            }

            AspectTrackerTheme(darkTheme = true) {
                val activeAlarm = alarm
                if (activeAlarm != null) {
                    AlarmRingingScreen(
                        alarm = activeAlarm,
                        snoozeCount = snoozeCount,
                        testMode = testMode,
                        onSnooze = {
                            if (!testMode) {
                                AlarmRingingService.snoozeRinging(
                                    context = applicationContext,
                                    alarmId = activeAlarm.id,
                                    snoozeMinutes = activeAlarm.snoozeMinutes,
                                    currentSnoozeCount = snoozeCount
                                )
                            } else {
                                AlarmRingingService.stopRinging(applicationContext)
                            }
                            finish()
                        },
                        onMissionCompleted = {
                            scope.launch {
                                AlarmRingingService.stopRinging(applicationContext)
                                if (!testMode) {
                                    alarmStore.recordWakeMissionCleared(
                                        alarmLabel = activeAlarm.label,
                                        missionType = activeAlarm.missionType,
                                        snoozedCount = snoozeCount
                                    )
                                    disciplineRepo.recordHabitCompletedXp(activeAlarm.missionType.xpReward)
                                }
                                val openMain = Intent(this@AlarmRingingActivity, MainActivity::class.java).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                    putExtra(MainActivity.EXTRA_OPEN_TAB, "ALARM")
                                }
                                startActivity(openMain)
                                finish()
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AlarmRingingScreen(
    alarm: RiseAlarm,
    snoozeCount: Int,
    testMode: Boolean,
    onSnooze: () -> Unit,
    onMissionCompleted: () -> Unit
) {
    val extras = LocalAspectColors.current
    val view = LocalView.current
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            nowMs = System.currentTimeMillis()
        }
    }

    // Prevent hardware Back dismiss when a mission is active unless testMode
    BackHandler(enabled = !testMode && alarm.missionType != WakeMissionType.NONE) {
        // Intentionally blocked until mission passes
    }

    val clockStr = remember(nowMs) {
        SimpleDateFormat("h:mm a", Locale.US).format(Date(nowMs))
    }
    val canSnooze = snoozeCount < alarm.snoozeLimit

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Slate950, extras.cyanAccent.copy(alpha = 0.14f), Slate950)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = extras.amberAccent.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, extras.amberAccent.copy(alpha = 0.55f))
            ) {
                Text(
                    text = if (testMode) "WAKE MISSION PREVIEW" else "RISEQUEST • WAKE UP",
                    style = MaterialTheme.typography.labelMedium,
                    color = extras.amberAccent,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            Text(
                text = clockStr,
                fontSize = 48.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onBackground
            )

            Text(
                text = alarm.label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            when (alarm.missionType) {
                WakeMissionType.NONE -> {
                    Button(
                        onClick = {
                            performConfirmHaptic(view)
                            onMissionCompleted()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = extras.emeraldAccent, contentColor = Slate950),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(vertical = 16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("alarm_quick_dismiss_btn")
                    ) {
                        Text("I'm Awake — Dismiss (+10 XP)", fontWeight = FontWeight.ExtraBold)
                    }
                }
                WakeMissionType.MATH -> MathMissionView(
                    difficulty = alarm.difficulty,
                    onCompleted = onMissionCompleted
                )
                WakeMissionType.SHAKE_STEPS -> ShakeStepsMissionView(
                    difficulty = alarm.difficulty,
                    onCompleted = onMissionCompleted
                )
                WakeMissionType.MEMORY_GRID -> MemoryGridMissionView(
                    difficulty = alarm.difficulty,
                    onCompleted = onMissionCompleted
                )
                WakeMissionType.TYPING -> TypingMissionView(
                    difficulty = alarm.difficulty,
                    onCompleted = onMissionCompleted
                )
                WakeMissionType.PHOTO_DESK -> PhotoDeskMissionView(
                    onCompleted = onMissionCompleted
                )
            }

            if (canSnooze || testMode) {
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onSnooze,
                    border = BorderStroke(1.dp, extras.glassBorder),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("alarm_snooze_btn")
                ) {
                    Text(
                        text = if (testMode) {
                            "Exit Preview"
                        } else {
                            "Snooze ${alarm.snoozeMinutes}m (${alarm.snoozeLimit - snoozeCount} left)"
                        },
                        color = extras.mutedText
                    )
                }
            }
        }
    }
}
