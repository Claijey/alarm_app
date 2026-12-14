package com.aaalarm.ui.missions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.aaalarm.alarm.AlarmConstants
import com.aaalarm.ui.theme.AAALarmTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.ceil

/**
 * Emergency Escape Hatch: requires an uninterrupted 30-second press-and-hold
 * in case the registered QR/Barcode was lost or destroyed.
 * Lifting the finger at any time immediately resets progress to zero.
 */
@Composable
fun EmergencyHoldButton(
    onEmergencyDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    holdDurationMs: Long = AlarmConstants.EMERGENCY_HOLD_DURATION_MS,
    containerColor: Color = AAALarmTheme.colors.surface,
    borderColor: Color = AAALarmTheme.colors.surfaceBorder,
    fillColor: Color = AAALarmTheme.colors.amberDeep.copy(alpha = 0.40f),
    textColor: Color = AAALarmTheme.colors.textSecondary,
) {
    val type = AAALarmTheme.type
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val latestOnDismiss by rememberUpdatedState(onEmergencyDismiss)

    var isHolding by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }

    val remainingSeconds = ceil(((1f - progress) * holdDurationMs) / 1_000.0).toInt()
        .coerceIn(0, (holdDurationMs / 1_000L).toInt())

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(containerColor)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .pointerInput(holdDurationMs) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    isHolding = true
                    progress = 0f
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                    val holdJob = scope.launch {
                        val startTime = System.currentTimeMillis()
                        var lastTenSecMark = 0
                        while (isActive) {
                            val elapsed = System.currentTimeMillis() - startTime
                            val p = (elapsed.toFloat() / holdDurationMs.toFloat()).coerceIn(0f, 1f)
                            progress = p

                            val tenSecMark = (elapsed / 10_000L).toInt()
                            if (tenSecMark > lastTenSecMark && p < 1f) {
                                lastTenSecMark = tenSecMark
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }

                            if (elapsed >= holdDurationMs) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                latestOnDismiss()
                                break
                            }
                            delay(50L)
                        }
                    }

                    // Wait until finger releases or cancels
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            break
                        }
                    }

                    holdJob.cancel()
                    isHolding = false
                    progress = 0f
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // Live progress fill bar
        if (progress > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth(progress)
                    .fillMaxHeight()
                    .background(fillColor),
            )
        }

        val label = if (isHolding) {
            "ACİL ÇIKIŞ  ·  $remainingSeconds SN BASILI TUTUN"
        } else {
            "ACİL ÇIKIŞ (30 SN BASILI TUT)"
        }

        Text(
            text = label,
            style = type.techLabelNumeric,
            color = textColor,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}
