package com.aaalarm.ui.dawn

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aaalarm.alarm.ActiveAlarmPhase
import com.aaalarm.alarm.ActiveAlarmSession
import com.aaalarm.alarm.AlarmConstants
import com.aaalarm.alarm.AlarmForegroundService
import com.aaalarm.alarm.AlarmSessionState
import com.aaalarm.model.PRIMARY_ALARM_ID
import com.aaalarm.model.formatClockTime
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import com.aaalarm.ui.components.AppIcons
import com.aaalarm.ui.missions.BarcodeScannerView
import com.aaalarm.ui.missions.EmergencyHoldButton
import com.aaalarm.ui.missions.ShakeMissionTracker
import com.aaalarm.ui.missions.StepMissionTracker
import com.aaalarm.ui.theme.AAALarmTheme
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.ceil
import kotlin.math.roundToInt

private val DawnEmberColor = Color(0xFF1F0D00)
private val DawnSunriseColor = Color(0xFFFF8C2B)
private val DawnDaylightColor = Color(0xFFFFF7E6)

/**
 * Full-screen lock-screen Dawn Simulation & Active Anti-Snooze Mission Alarm screen.
 * - Opens above the lock screen with showWhenLocked + turnScreenOn + FLAG_KEEP_SCREEN_ON.
 * - Dawn mode transitions #1F0D00 -> #FF8C2B -> #FFF7E6 and brightness 0.05 -> 1.0.
 * - Ringing mode enforces QR/Barcode scan (with 20s audio ducking) or Step Mission
 *   (TYPE_STEP_COUNTER + accelerometer fallback), plus a 30-second hold Emergency Exit.
 * - Always restores system brightness on exit.
 */
class DawnAlarmActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        configureLockScreenWindow()

        // Prevent bypassing an active Anti-Snooze mission via system Back gesture
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    val live = AlarmSessionState.session.value
                    if (live == null || live.phase == ActiveAlarmPhase.DAWN) {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            },
        )

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )

        val fallbackAlarmId = intent.getLongExtra(AlarmConstants.EXTRA_ALARM_ID, PRIMARY_ALARM_ID)
        val fallbackWakeMinutes = intent.getIntExtra(AlarmConstants.EXTRA_WAKE_MINUTES, 7 * 60)
        val fallbackDawnStart = intent.getLongExtra(
            AlarmConstants.EXTRA_DAWN_START_MILLIS,
            System.currentTimeMillis(),
        )
        val fallbackTrigger = intent.getLongExtra(
            AlarmConstants.EXTRA_ALARM_TRIGGER_MILLIS,
            System.currentTimeMillis(),
        )

        setContent {
            AAALarmTheme {
                val liveSession by AlarmSessionState.session.collectAsStateWithLifecycle()

                LaunchedEffect(liveSession) {
                    if (liveSession == null) {
                        delay(350L)
                        if (AlarmSessionState.session.value == null) {
                            finishAndRestoreBrightness()
                        }
                    }
                }

                DawnAlarmScreen(
                    session = liveSession,
                    fallbackWakeMinutes = fallbackWakeMinutes,
                    fallbackDawnStartMillis = fallbackDawnStart,
                    fallbackAlarmTriggerMillis = fallbackTrigger,
                    onApplyBrightness = ::applyWindowBrightness,
                    onDuckAudio = {
                        sendServiceAction(AlarmConstants.ACTION_DUCK_AUDIO, liveSession?.alarmId ?: fallbackAlarmId)
                    },
                    onSnooze = {
                        sendServiceAction(AlarmConstants.ACTION_SNOOZE, liveSession?.alarmId ?: fallbackAlarmId)
                        finishAndRestoreBrightness()
                    },
                    onDismiss = { skipWakeCheck ->
                        sendServiceAction(
                            action = AlarmConstants.ACTION_DISMISS,
                            alarmId = liveSession?.alarmId ?: fallbackAlarmId,
                            skipWakeUpCheck = skipWakeCheck,
                        )
                        finishAndRestoreBrightness()
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            // Activity is now visible and FLAG_KEEP_SCREEN_ON holds the screen lit; release WakeLock
            com.aaalarm.alarm.AlarmWakeLock.releaseScreenWake()
        }
    }

    @Suppress("DEPRECATION")
    private fun configureLockScreenWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        // Apply window flags across all API levels for maximum OEM (Xiaomi/HyperOS/Samsung) compatibility
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
        )

        val powerManager = getSystemService(POWER_SERVICE) as android.os.PowerManager
        if (!powerManager.isInteractive) {
            com.aaalarm.alarm.AlarmWakeLock.acquireScreenWake(this, 10_000L)
        }

        // Start dawn at minimal 0.01f brightness
        applyWindowBrightness(0.01f)
    }

    private fun applyWindowBrightness(brightness: Float) {
        val clamped = brightness.coerceIn(0.01f, 1.0f)
        val attrs = window.attributes
        if (kotlin.math.abs(attrs.screenBrightness - clamped) >= 0.004f) {
            attrs.screenBrightness = clamped
            window.attributes = attrs
        }
    }

    private fun restoreSystemBrightness() {
        val attrs = window.attributes
        attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = attrs
    }

    private fun finishAndRestoreBrightness() {
        com.aaalarm.alarm.AlarmWakeLock.releaseScreenWake()
        restoreSystemBrightness()
        if (!isFinishing) {
            finish()
        }
    }

    private fun sendServiceAction(
        action: String,
        alarmId: Long,
        skipWakeUpCheck: Boolean = false,
    ) {
        val intent = Intent(this, AlarmForegroundService::class.java).apply {
            this.action = action
            putExtra(AlarmConstants.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmConstants.EXTRA_SKIP_WAKE_UP_CHECK, skipWakeUpCheck)
        }
        startService(intent)
    }

    override fun onDestroy() {
        com.aaalarm.alarm.AlarmWakeLock.releaseScreenWake()
        restoreSystemBrightness()
        super.onDestroy()
    }
}

@Composable
private fun DawnAlarmScreen(
    session: ActiveAlarmSession?,
    fallbackWakeMinutes: Int,
    fallbackDawnStartMillis: Long,
    fallbackAlarmTriggerMillis: Long,
    onApplyBrightness: (Float) -> Unit,
    onDuckAudio: () -> Unit,
    onSnooze: () -> Unit,
    onDismiss: (skipWakeUpCheck: Boolean) -> Unit,
) {
    val type = AAALarmTheme.type
    val colors = AAALarmTheme.colors
    val haptic = LocalHapticFeedback.current

    val phase = session?.phase ?: ActiveAlarmPhase.DAWN
    val dawnStartMillis = session?.dawnStartMillis ?: fallbackDawnStartMillis
    val alarmTriggerMillis = session?.alarmTriggerMillis ?: fallbackAlarmTriggerMillis
    val wakeMinutes = session?.wakeMinutes ?: fallbackWakeMinutes
    val volumeProgress = session?.volumeProgress ?: 0f
    val audioDuckUntilMillis = session?.audioDuckUntilMillis ?: 0L

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var isBarcodeScannerActive by remember { mutableStateOf(false) }
    var wrongBarcodeHint by remember { mutableStateOf<String?>(null) }
    var missionDismissed by remember { mutableStateOf(false) }
    val ringingStartMillis = remember(phase) { System.currentTimeMillis() }

    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(200L)
        }
    }

    // Dawn progress [0.0 -> 1.0]
    val dawnSpanMillis = (alarmTriggerMillis - dawnStartMillis).coerceAtLeast(1_000L)
    val dawnProgress = when (phase) {
        ActiveAlarmPhase.DAWN, ActiveAlarmPhase.PRE_WAKE_AUDIO_ONLY -> {
            ((nowMillis - dawnStartMillis).toFloat() / dawnSpanMillis.toFloat()).coerceIn(0f, 1f)
        }

        ActiveAlarmPhase.RINGING, ActiveAlarmPhase.WAKE_UP_CHECK -> {
            if (alarmTriggerMillis - dawnStartMillis > 5_000L) {
                1f
            } else {
                ((nowMillis - ringingStartMillis).toFloat() / 30_000f).coerceIn(0f, 1f)
            }
        }
    }

    // Apply smooth brightness ramp: 0.01f (dimmest) -> 1.0f (full daylight)
    val targetBrightness = (0.01f + 0.99f * dawnProgress).coerceIn(0.01f, 1.0f)
    LaunchedEffect(targetBrightness) {
        onApplyBrightness(targetBrightness)
    }

    // Full-screen CameraX QR / Barcode Mission Verification Mode
    if (phase == ActiveAlarmPhase.RINGING && session?.hasActiveBarcodeMission == true && isBarcodeScannerActive) {
        val duckRemainingMs = (audioDuckUntilMillis - nowMillis).coerceAtLeast(0L)
        val duckRemainingSec = ceil(duckRemainingMs / 1_000.0).toInt()
        val isDucked = duckRemainingMs > 0L

        Box(modifier = Modifier.fillMaxSize()) {
            BarcodeScannerView(
                onBarcodeDetected = { scannedValue, _ ->
                    if (!missionDismissed) {
                        if (scannedValue == session.registeredBarcodeValue) {
                            missionDismissed = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDismiss(false)
                        } else {
                            wrongBarcodeHint = "Yanlış kod okundu · Kayıtlı ${session.registeredBarcodeFormat ?: "barkodu"} okutun"
                        }
                    }
                },
                frameHint = "Alarmı kapatmak için kayıtlı ${session.registeredBarcodeFormat ?: "QR/Barkod"} kodunu okutun",
                statusMessage = wrongBarcodeHint,
                isErrorStatus = wrongBarcodeHint != null,
                modifier = Modifier.fillMaxSize(),
            )

            // Top Scan Controls: Back to Dawn + 20-second Audio Duck Button/Countdown
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.background.copy(alpha = 0.78f))
                        .border(1.dp, colors.surfaceBorder, CircleShape)
                        .clickable { isBarcodeScannerActive = false }
                        .padding(10.dp),
                ) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = "Geri",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }

                // 20-second scan audio duck pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .background(
                            if (isDucked) colors.amberAccent.copy(alpha = 0.22f)
                            else colors.background.copy(alpha = 0.80f),
                        )
                        .border(
                            1.dp,
                            if (isDucked) colors.amberAccent else colors.surfaceBorder,
                            RoundedCornerShape(100.dp),
                        )
                        .clickable(enabled = !isDucked) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDuckAudio()
                        }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = AppIcons.SoundWave,
                        contentDescription = null,
                        tint = if (isDucked) colors.amberAccent else colors.textPrimary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = if (isDucked) "SES KISIK · ${duckRemainingSec} SN" else "20 SN SESİ KIS",
                        style = type.techLabelNumeric,
                        color = if (isDucked) colors.amberAccent else colors.textPrimary,
                    )
                }
            }

            // Emergency 30-second hold escape hatch right below scanner if barcode is lost
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 12.dp),
            ) {
                // Keep slightly translucent above scanner bottom controls only if needed;
                // user can also access Emergency Exit on the main ringing screen.
            }
        }
        return
    }

    // Exact Dawn Color Progression: #1F0D00 -> #FF8C2B -> #FFF7E6
    val primaryDawnColor = remember(dawnProgress) { evaluateDawnColor(dawnProgress) }
    val horizonGlowColor = remember(dawnProgress) {
        evaluateDawnColor((dawnProgress + 0.16f).coerceAtMost(1f))
    }

    val isBrightStage = dawnProgress > 0.52f
    val fgPrimary = if (isBrightStage) Color(0xFF1A120B) else Color(0xFFF4F1EA)
    val fgSecondary = if (isBrightStage) Color(0xFF5A4330) else Color(0xFFD9C7B4)
    val controlSurface = if (isBrightStage) {
        Color(0xFF1A120B).copy(alpha = 0.10f)
    } else {
        Color(0xFF0D0E11).copy(alpha = 0.36f)
    }
    val controlBorder = if (isBrightStage) {
        Color(0xFF1A120B).copy(alpha = 0.22f)
    } else {
        Color(0xFFF4F1EA).copy(alpha = 0.24f)
    }

    val currentClockText = remember(nowMillis / 1_000L) {
        LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(primaryDawnColor),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * (0.85f - 0.35f * dawnProgress))
            val radius = maxOf(size.width, size.height) * (0.65f + 0.45f * dawnProgress)
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(horizonGlowColor, primaryDawnColor),
                    center = center,
                    radius = radius,
                ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top Phase Status
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = AppIcons.Sun,
                    contentDescription = null,
                    tint = fgPrimary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.height(10.dp))
                val statusLabel = when (phase) {
                    ActiveAlarmPhase.DAWN -> "ŞAFAK SİMÜLASYONU  ·  %${(dawnProgress * 100).roundToInt()}"
                    ActiveAlarmPhase.PRE_WAKE_AUDIO_ONLY -> "ÖN-UYANDIRMA DOĞA SESİ"
                    ActiveAlarmPhase.RINGING -> "UYANMA ZAMANI  ·  SES %${(volumeProgress * 100).roundToInt()}"
                    ActiveAlarmPhase.WAKE_UP_CHECK -> "UYANIKLIK KONTROLÜ"
                }
                Text(
                    text = statusLabel,
                    style = type.techLabelNumeric,
                    color = fgSecondary,
                )
            }

            // Center Clock + Live Step / Shake Mission Counter
            val hasCenterGauge = phase == ActiveAlarmPhase.RINGING &&
                (session?.hasActiveStepMission == true || session?.hasActiveShakeMission == true)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = currentClockText,
                    style = type.clockHero.copy(
                        fontSize = if (hasCenterGauge) 56.sp else 72.sp,
                        lineHeight = if (hasCenterGauge) 62.sp else 78.sp,
                    ),
                    color = fgPrimary,
                )

                Spacer(modifier = Modifier.height(8.dp))

                when {
                    phase == ActiveAlarmPhase.RINGING && session?.hasActiveStepMission == true -> {
                        Spacer(modifier = Modifier.height(12.dp))
                        ActiveStepMissionGauge(
                            targetSteps = session.targetStepCount,
                            fgPrimary = fgPrimary,
                            fgSecondary = fgSecondary,
                            ringTrack = controlBorder,
                            onCompleted = {
                                if (!missionDismissed) {
                                    missionDismissed = true
                                    onDismiss(false)
                                }
                            },
                        )
                    }

                    phase == ActiveAlarmPhase.RINGING && session?.hasActiveShakeMission == true -> {
                        Spacer(modifier = Modifier.height(12.dp))
                        ActiveShakeMissionGauge(
                            targetShakes = session.targetShakeCount,
                            fgPrimary = fgPrimary,
                            fgSecondary = fgSecondary,
                            ringTrack = controlBorder,
                            onCompleted = {
                                if (!missionDismissed) {
                                    missionDismissed = true
                                    onDismiss(false)
                                }
                            },
                        )
                    }

                    else -> {
                        val subtitle = when {
                            phase == ActiveAlarmPhase.DAWN -> if (session?.preWakeNatureActive == true) {
                                "Alarm ${formatClockTime(wakeMinutes)} · Işık ve ${session.preWakeNatureSound.label}"
                            } else {
                                "Alarm ${formatClockTime(wakeMinutes)} · Işık artıyor"
                            }
                            phase == ActiveAlarmPhase.PRE_WAKE_AUDIO_ONLY -> session?.preWakeNatureSound?.label ?: "Doğa Sesi"
                            session?.hasActiveBarcodeMission == true -> "Kapatmak için kayıtlı ${session.registeredBarcodeFormat ?: "QR/Barkod"} okutun"
                            else -> session?.soundProfile?.label ?: "Sabah Piyanosu"
                        }
                        Text(
                            text = subtitle,
                            style = type.numericBody,
                            color = fgSecondary,
                        )
                    }
                }
            }

            // Bottom Mission / Dismiss Controls
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when {
                    phase == ActiveAlarmPhase.DAWN -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(controlSurface)
                                .border(1.dp, controlBorder, RoundedCornerShape(16.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onDismiss(true)
                                }
                                .padding(vertical = 18.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Uyandım · Şafağı Kapat",
                                style = type.body.copy(fontWeight = FontWeight.Medium),
                                color = fgPrimary,
                            )
                        }
                    }

                    session?.hasActiveBarcodeMission == true -> {
                        // Optional Snooze ONLY if explicitly enabled (OFF by default)
                        if (session.allowSnooze) {
                            SnoozePill(
                                label = "${AlarmConstants.SNOOZE_DURATION_MINUTES} DK ERTELE",
                                surface = controlSurface,
                                border = controlBorder,
                                textColor = fgPrimary,
                                onClick = onSnooze,
                            )
                        }

                        // Primary QR / Barcode Scan Launch Button (automatically activates 20s audio ducking)
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                wrongBarcodeHint = null
                                onDuckAudio()
                                isBarcodeScannerActive = true
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(58.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = fgPrimary,
                                contentColor = primaryDawnColor,
                            ),
                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        ) {
                            Icon(
                                imageVector = AppIcons.QrScan,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Kodu Okut & Kapat",
                                style = type.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
                            )
                        }

                        // 30-second continuous hold emergency exit (if barcode is lost)
                        EmergencyHoldButton(
                            onEmergencyDismiss = { onDismiss(false) },
                            containerColor = controlSurface,
                            borderColor = controlBorder,
                            fillColor = fgPrimary.copy(alpha = 0.25f),
                            textColor = fgSecondary,
                        )
                    }

                    session?.hasActiveStepMission == true || session?.hasActiveShakeMission == true -> {
                        if (session.allowSnooze) {
                            SnoozePill(
                                label = "${AlarmConstants.SNOOZE_DURATION_MINUTES} DK ERTELE",
                                surface = controlSurface,
                                border = controlBorder,
                                textColor = fgPrimary,
                                onClick = onSnooze,
                            )
                        }

                        EmergencyHoldButton(
                            onEmergencyDismiss = { onDismiss(false) },
                            containerColor = controlSurface,
                            borderColor = controlBorder,
                            fillColor = fgPrimary.copy(alpha = 0.25f),
                            textColor = fgSecondary,
                        )
                    }

                    else -> {
                        if (session?.allowSnooze == true) {
                            SnoozePill(
                                label = "${AlarmConstants.SNOOZE_DURATION_MINUTES} DK ERTELE",
                                surface = controlSurface,
                                border = controlBorder,
                                textColor = fgPrimary,
                                onClick = onSnooze,
                            )
                        }

                        SlideToDismissBar(
                            label = "KAPATMAK İÇİN KAYDIR",
                            trackColor = controlSurface,
                            borderColor = controlBorder,
                            thumbColor = fgPrimary,
                            thumbIconTint = primaryDawnColor,
                            labelColor = fgPrimary,
                            onDismissed = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onDismiss(false)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveStepMissionGauge(
    targetSteps: Int,
    fgPrimary: Color,
    fgSecondary: Color,
    ringTrack: Color,
    onCompleted: () -> Unit,
) {
    val context = LocalContext.current
    val type = AAALarmTheme.type
    val haptic = LocalHapticFeedback.current

    var completedSteps by remember { mutableIntStateOf(0) }
    var sensorLabel by remember { mutableStateOf("ADIM SENSÖRÜ") }

    DisposableEffect(targetSteps) {
        val tracker = StepMissionTracker(context) { steps, source ->
            completedSteps = steps
            sensorLabel = source
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (steps >= targetSteps) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onCompleted()
            }
        }
        sensorLabel = tracker.start()
        onDispose { tracker.stop() }
    }

    val remainingSteps = (targetSteps - completedSteps).coerceAtLeast(0)
    val progress = (completedSteps.toFloat() / targetSteps.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier.size(172.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 5.dp.toPx()
                val inset = strokeW / 2f
                val arcSize = Size(size.width - strokeW, size.height - strokeW)
                val center = Offset(size.width / 2f, size.height / 2f)

                drawArc(
                    color = ringTrack,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeW),
                )

                rotate(degrees = -90f, pivot = center) {
                    drawArc(
                        color = fgPrimary,
                        startAngle = 0f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = remainingSteps.toString(),
                    style = type.clockDisplay,
                    color = fgPrimary,
                )
                Text(
                    text = "KALAN ADIM",
                    style = type.techLabel,
                    color = fgSecondary,
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = AppIcons.Footsteps,
                contentDescription = null,
                tint = fgSecondary,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = "$sensorLabel  ·  $completedSteps / $targetSteps",
                style = type.techLabelNumeric,
                color = fgSecondary,
            )
        }
    }
}

@Composable
private fun ActiveShakeMissionGauge(
    targetShakes: Int,
    fgPrimary: Color,
    fgSecondary: Color,
    ringTrack: Color,
    onCompleted: () -> Unit,
) {
    val context = LocalContext.current
    val type = AAALarmTheme.type
    val haptic = LocalHapticFeedback.current

    var completedShakes by remember { mutableIntStateOf(0) }
    var pulseActive by remember { mutableStateOf(false) }

    LaunchedEffect(completedShakes) {
        if (completedShakes > 0) {
            pulseActive = true
            delay(130L)
            pulseActive = false
        }
    }

    val ringScale by animateFloatAsState(
        targetValue = if (pulseActive) 1.06f else 1f,
        animationSpec = spring(stiffness = 650f),
        label = "shakePulseScale",
    )

    DisposableEffect(targetShakes) {
        val tracker = ShakeMissionTracker(context) { shakes, _ ->
            completedShakes = shakes
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (shakes >= targetShakes) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onCompleted()
            }
        }
        tracker.start()
        onDispose { tracker.stop() }
    }

    val remainingShakes = (targetShakes - completedShakes).coerceAtLeast(0)
    val progress = (completedShakes.toFloat() / targetShakes.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(172.dp)
                .graphicsLayer(scaleX = ringScale, scaleY = ringScale),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 5.dp.toPx()
                val inset = strokeW / 2f
                val arcSize = Size(size.width - strokeW, size.height - strokeW)
                val center = Offset(size.width / 2f, size.height / 2f)

                drawArc(
                    color = ringTrack,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeW),
                )

                rotate(degrees = -90f, pivot = center) {
                    drawArc(
                        color = fgPrimary,
                        startAngle = 0f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = remainingShakes.toString(),
                    style = type.clockDisplay,
                    color = fgPrimary,
                )
                Text(
                    text = "KALAN SALLAMA",
                    style = type.techLabel,
                    color = fgSecondary,
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = AppIcons.ShakePhone,
                contentDescription = null,
                tint = fgSecondary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "TELEFONU SALLA  ·  $completedShakes / $targetShakes",
                style = type.techLabelNumeric,
                color = fgSecondary,
            )
        }
    }
}

@Composable
private fun SnoozePill(
    label: String,
    surface: Color,
    border: Color,
    textColor: Color,
    onClick: () -> Unit,
) {
    val type = AAALarmTheme.type
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(100.dp))
            .background(surface)
            .border(1.dp, border, RoundedCornerShape(100.dp))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 24.dp, vertical = 12.dp),
    ) {
        Text(
            text = label,
            style = type.techLabelNumeric,
            color = textColor,
        )
    }
}

@Composable
private fun SlideToDismissBar(
    label: String,
    trackColor: Color,
    borderColor: Color,
    thumbColor: Color,
    thumbIconTint: Color,
    labelColor: Color,
    onDismissed: () -> Unit,
) {
    val type = AAALarmTheme.type
    val density = LocalDensity.current
    val thumbSizeDp = 52.dp
    val paddingDp = 5.dp

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
            .clip(CircleShape)
            .background(trackColor)
            .border(1.dp, borderColor, CircleShape)
            .padding(paddingDp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val maxDragPx = with(density) { (maxWidth - thumbSizeDp).toPx().coerceAtLeast(1f) }
        var offsetX by remember { mutableFloatStateOf(0f) }

        val labelAlpha = (1f - (offsetX / maxDragPx) * 1.4f).coerceIn(0f, 1f)
        Text(
            text = label,
            style = type.techLabel,
            color = labelColor.copy(alpha = labelAlpha),
            modifier = Modifier.align(Alignment.Center),
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX.roundToInt(), 0) }
                .size(thumbSizeDp)
                .clip(CircleShape)
                .background(thumbColor)
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        offsetX = (offsetX + delta).coerceIn(0f, maxDragPx)
                    },
                    onDragStopped = {
                        if (offsetX >= maxDragPx * 0.78f) {
                            onDismissed()
                        } else {
                            offsetX = 0f
                        }
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = AppIcons.ChevronRight,
                contentDescription = "Kapat",
                tint = thumbIconTint,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

private fun evaluateDawnColor(progress: Float): Color {
    val p = progress.coerceIn(0f, 1f)
    return if (p <= 0.55f) {
        lerp(DawnEmberColor, DawnSunriseColor, p / 0.55f)
    } else {
        lerp(DawnSunriseColor, DawnDaylightColor, (p - 0.55f) / 0.45f)
    }
}
