package com.aaalarm.ui.dawn

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aaalarm.alarm.ActiveAlarmPhase
import com.aaalarm.alarm.AlarmConstants
import com.aaalarm.alarm.AlarmForegroundService
import com.aaalarm.alarm.AlarmSessionState
import com.aaalarm.model.PRIMARY_ALARM_ID
import com.aaalarm.ui.components.AppIcons
import com.aaalarm.ui.theme.AAALarmTheme
import kotlinx.coroutines.delay
import kotlin.math.ceil

/**
 * 5-Minute Post-Dismiss Wake-Up Check screen.
 * Gives the user 30 seconds to confirm "Ayaktayım". If unconfirmed,
 * AlarmForegroundService automatically restarts the full alarm.
 */
class WakeUpCheckActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(0xFF0D0E11.toInt()),
        )

        val fallbackAlarmId = intent.getLongExtra(AlarmConstants.EXTRA_ALARM_ID, PRIMARY_ALARM_ID)

        setContent {
            AAALarmTheme {
                val session by AlarmSessionState.session.collectAsStateWithLifecycle()

                LaunchedEffect(session) {
                    if (session == null || session?.phase != ActiveAlarmPhase.WAKE_UP_CHECK) {
                        delay(250L)
                        val live = AlarmSessionState.session.value
                        if (live == null || live.phase != ActiveAlarmPhase.WAKE_UP_CHECK) {
                            finish()
                        }
                    }
                }

                val deadline = session?.wakeUpCheckDeadlineMillis
                    ?: (System.currentTimeMillis() + AlarmConstants.WAKE_UP_CHECK_WINDOW_MS)

                WakeUpCheckContent(
                    deadlineMillis = deadline,
                    onConfirmAwake = {
                        val confirmIntent = Intent(this, AlarmForegroundService::class.java).apply {
                            action = AlarmConstants.ACTION_CONFIRM_AWAKE
                            putExtra(AlarmConstants.EXTRA_ALARM_ID, session?.alarmId ?: fallbackAlarmId)
                        }
                        startService(confirmIntent)
                        finish()
                    },
                )
            }
        }
    }
}

@Composable
private fun WakeUpCheckContent(
    deadlineMillis: Long,
    onConfirmAwake: () -> Unit,
) {
    val colors = AAALarmTheme.colors
    val type = AAALarmTheme.type
    val haptic = LocalHapticFeedback.current

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(100L)
        }
    }

    val remainingMs = (deadlineMillis - nowMillis).coerceAtLeast(0L)
    val remainingSec = ceil(remainingMs / 1_000.0).toInt().coerceIn(0, 30)
    val progress = (remainingMs.toFloat() / AlarmConstants.WAKE_UP_CHECK_WINDOW_MS.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 28.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = AppIcons.Sun,
                contentDescription = null,
                tint = colors.amberAccent,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "5 DK UYANIKLIK KONTROLÜ",
                style = type.techLabel,
                color = colors.amberAccent,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Hâlâ uyanık mısınız?",
                style = type.title.copy(fontSize = 24.sp),
                color = colors.textPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "30 saniye içinde onay vermezseniz alarm tekrar başlayacak.",
                style = type.body,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
        }

        // Minimalist 30-second countdown ring
        Box(
            modifier = Modifier.size(200.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 5.dp.toPx()
                val inset = strokeW / 2f
                val arcSize = Size(size.width - strokeW, size.height - strokeW)
                val center = Offset(size.width / 2f, size.height / 2f)

                drawArc(
                    color = colors.surfaceBorder,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeW),
                )

                rotate(degrees = -90f, pivot = center) {
                    drawArc(
                        color = if (remainingSec <= 10) colors.amberDeep else colors.amberAccent,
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
                    text = "%02d".format(remainingSec),
                    style = type.clockHero,
                    color = colors.textPrimary,
                )
                Text(
                    text = "SANİYE",
                    style = type.techLabel,
                    color = colors.textTertiary,
                )
            }
        }

        Button(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onConfirmAwake()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.amberAccent,
                contentColor = colors.background,
            ),
            elevation = ButtonDefaults.buttonElevation(
                defaultElevation = 0.dp,
                pressedElevation = 0.dp,
            ),
        ) {
            Icon(
                imageVector = AppIcons.Check,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(
                text = "Ayaktayım",
                style = type.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
            )
        }
    }
}
