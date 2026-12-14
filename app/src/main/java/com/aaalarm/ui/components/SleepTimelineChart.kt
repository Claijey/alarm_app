package com.aaalarm.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aaalarm.model.DailySleepRecord
import com.aaalarm.model.MINUTES_PER_DAY
import com.aaalarm.ui.theme.AAALarmTheme
import com.aaalarm.ui.theme.PlusJakartaSans

// Vertical overnight axis window: 22:00 (-120 min from midnight) to 09:00 (+540 min)
private const val AXIS_START_OFFSET = -120f // 22:00
private const val AXIS_END_OFFSET = 540f    // 09:00
private const val AXIS_SPAN = AXIS_END_OFFSET - AXIS_START_OFFSET

/**
 * 7-day floating bedtime-to-wake-time timeline bar chart built with Compose Canvas.
 * Supports tapping any day column to inspect exact sleep timings.
 */
@Composable
fun SleepTimelineChart(
    records: List<DailySleepRecord>,
    selectedIndex: Int,
    targetBedtimeMinutes: Int,
    targetWakeMinutes: Int,
    onSelectDay: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AAALarmTheme.colors
    val haptic = LocalHapticFeedback.current
    val textMeasurer = rememberTextMeasurer()

    val currentRecords by rememberUpdatedState(records)
    val currentOnSelect by rememberUpdatedState(onSelectDay)

    val axisStyle = remember(colors.textTertiary) {
        TextStyle(
            fontFamily = PlusJakartaSans,
            fontWeight = FontWeight.Normal,
            fontSize = 11.sp,
            color = colors.textTertiary,
            fontFeatureSettings = "tnum",
        )
    }

    val dayStyleNormal = remember(colors.textSecondary) {
        TextStyle(
            fontFamily = PlusJakartaSans,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            color = colors.textSecondary,
        )
    }

    val dayStyleSelected = remember(colors.amberAccent) {
        TextStyle(
            fontFamily = PlusJakartaSans,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            color = colors.amberAccent,
        )
    }

    val gridHours = remember {
        listOf(
            -120f to "22:00",
            0f to "00:00",
            120f to "02:00",
            240f to "04:00",
            360f to "06:00",
            480f to "08:00",
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(236.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val leftPad = 46.dp.toPx()
                    val rightPad = 8.dp.toPx()
                    val chartWidth = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                    if (offset.x >= leftPad && currentRecords.isNotEmpty()) {
                        val relX = (offset.x - leftPad).coerceIn(0f, chartWidth - 1f)
                        val colWidth = chartWidth / currentRecords.size
                        val idx = (relX / colWidth).toInt().coerceIn(0, currentRecords.lastIndex)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnSelect(idx)
                    }
                }
            },
    ) {
        val leftAxisWidth = 46.dp.toPx()
        val topPad = 10.dp.toPx()
        val bottomLabelHeight = 28.dp.toPx()
        val rightPad = 8.dp.toPx()

        val chartLeft = leftAxisWidth
        val chartTop = topPad
        val chartWidth = size.width - chartLeft - rightPad
        val chartHeight = size.height - chartTop - bottomLabelHeight

        fun offsetToY(overnightOffset: Float): Float {
            val fraction = ((overnightOffset - AXIS_START_OFFSET) / AXIS_SPAN).coerceIn(0f, 1f)
            return chartTop + fraction * chartHeight
        }

        // 1. Horizontal time gridlines and tabular axis labels
        gridHours.forEach { (offsetMin, label) ->
            val y = offsetToY(offsetMin)
            drawLine(
                color = colors.surfaceBorder,
                start = Offset(chartLeft, y),
                end = Offset(size.width - rightPad, y),
                strokeWidth = 1.dp.toPx(),
            )
            val measured = textMeasurer.measure(label, style = axisStyle)
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(
                    x = 0f,
                    y = y - measured.size.height / 2f,
                ),
            )
        }

        // 2. Dashed target bedtime & wake goal lines
        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()), 0f)
        val goalBedY = offsetToY(toOvernightOffset(targetBedtimeMinutes))
        val goalWakeY = offsetToY(toOvernightOffset(targetWakeMinutes))

        drawLine(
            color = colors.nightBlue.copy(alpha = 0.45f),
            start = Offset(chartLeft, goalBedY),
            end = Offset(size.width - rightPad, goalBedY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = dashEffect,
        )
        drawLine(
            color = colors.amberAccent.copy(alpha = 0.45f),
            start = Offset(chartLeft, goalWakeY),
            end = Offset(size.width - rightPad, goalWakeY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = dashEffect,
        )

        // 3. 7 floating vertical sleep bars + day labels
        if (records.isEmpty()) return@Canvas
        val colWidth = chartWidth / records.size
        val barWidth = (colWidth * 0.44f).coerceIn(12.dp.toPx(), 20.dp.toPx())
        val cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)

        records.forEachIndexed { index, record ->
            val isSelected = index == selectedIndex
            val centerX = chartLeft + colWidth * (index + 0.5f)
            val barLeft = centerX - barWidth / 2f

            val topY = offsetToY(toOvernightOffset(record.bedtimeMinutes))
            val bottomY = offsetToY(toOvernightOffset(record.wakeMinutes))
            val barHeight = (bottomY - topY).coerceAtLeast(16.dp.toPx())

            val alpha = if (isSelected) 1.0f else 0.52f
            val barBrush = Brush.verticalGradient(
                colors = listOf(
                    colors.nightBlue.copy(alpha = alpha),
                    colors.amberAccent.copy(alpha = alpha),
                ),
                startY = topY,
                endY = topY + barHeight,
            )

            drawRoundRect(
                brush = barBrush,
                topLeft = Offset(barLeft, topY),
                size = Size(barWidth, barHeight),
                cornerRadius = cornerRadius,
            )

            if (isSelected) {
                drawRoundRect(
                    color = colors.textPrimary.copy(alpha = 0.55f),
                    topLeft = Offset(barLeft, topY),
                    size = Size(barWidth, barHeight),
                    cornerRadius = cornerRadius,
                    style = Stroke(width = 1.25.dp.toPx()),
                )
            }

            val dayMeasured = textMeasurer.measure(
                text = record.dayShort,
                style = if (isSelected) dayStyleSelected else dayStyleNormal,
            )
            drawText(
                textLayoutResult = dayMeasured,
                topLeft = Offset(
                    x = centerX - dayMeasured.size.width / 2f,
                    y = chartTop + chartHeight + 10.dp.toPx(),
                ),
            )
        }
    }
}

/**
 * Converts a 24h clock minute (0..1439) into minutes relative to midnight
 * for overnight plotting: 18:00..23:59 -> -360..-1, 00:00..17:59 -> 0..1079.
 */
private fun toOvernightOffset(minutes: Int): Float {
    val norm = ((minutes % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY
    return if (norm >= 18 * 60) {
        (norm - MINUTES_PER_DAY).toFloat()
    } else {
        norm.toFloat()
    }
}
