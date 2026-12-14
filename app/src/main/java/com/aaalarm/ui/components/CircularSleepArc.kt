package com.aaalarm.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aaalarm.model.MINUTES_PER_DAY
import com.aaalarm.model.SLEEP_CYCLE_MINUTES
import com.aaalarm.model.computeDurationMinutes
import com.aaalarm.model.formatDuration
import com.aaalarm.model.normalizeMinutes
import com.aaalarm.ui.theme.AAALarmTheme
import com.aaalarm.ui.theme.PlusJakartaSans
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private const val STEP_MINUTES = 5
private const val MIN_SLEEP_MINUTES = 90        // 1h 30m (1 cycle)
private const val MAX_SLEEP_MINUTES = 16 * 60   // 16h 00m

private enum class DragTarget {
    NONE,
    BEDTIME,
    WAKE,
    ARC_BODY,
}

/**
 * Apple Sleep-inspired 24-hour interactive circular sleep arc.
 *
 * - 00:00 sits at 12 o'clock; 06:00 at 3 o'clock; 12:00 at 6 o'clock; 18:00 at 9 o'clock.
 * - Drag the Moon handle (start), Sun handle (end), or the arc body (shift entire window).
 * - Displays 90-minute sleep cycle notches radially across the active arc.
 * - Emits HapticFeedbackType.TextHandleMove on every 5-minute snap tick.
 */
@Composable
fun CircularSleepArc(
    bedtimeMinutes: Int,
    wakeMinutes: Int,
    onTimesChanged: (newBedtimeMinutes: Int, newWakeMinutes: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AAALarmTheme.colors
    val type = AAALarmTheme.type
    val haptic = LocalHapticFeedback.current
    val textMeasurer = rememberTextMeasurer()

    val currentBedtime by rememberUpdatedState(bedtimeMinutes)
    val currentWake by rememberUpdatedState(wakeMinutes)
    val currentOnChanged by rememberUpdatedState(onTimesChanged)

    var activeDragTarget by remember { mutableStateOf(DragTarget.NONE) }

    val moonScale by animateFloatAsState(
        targetValue = if (activeDragTarget == DragTarget.BEDTIME) 1.14f else 1f,
        animationSpec = spring(stiffness = 500f),
        label = "moonKnobScale",
    )
    val sunScale by animateFloatAsState(
        targetValue = if (activeDragTarget == DragTarget.WAKE) 1.14f else 1f,
        animationSpec = spring(stiffness = 500f),
        label = "sunKnobScale",
    )

    val durationMinutes = computeDurationMinutes(bedtimeMinutes, wakeMinutes)
    val remainder = durationMinutes % SLEEP_CYCLE_MINUTES
    val cycleDistance = minOf(remainder, SLEEP_CYCLE_MINUTES - remainder)
    val isCycleAligned = cycleDistance <= 10
    val cycleCount = durationMinutes / SLEEP_CYCLE_MINUTES.toFloat()
    val nearestCycles = ((durationMinutes + SLEEP_CYCLE_MINUTES / 2) / SLEEP_CYCLE_MINUTES)
        .coerceAtLeast(1)

    val dialNumberStyle = remember(colors.textTertiary) {
        TextStyle(
            fontFamily = PlusJakartaSans,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            color = colors.textTertiary,
            fontFeatureSettings = "tnum",
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val trackWidthPx = 38.dp.toPx()
                        val ringRadius = (minOf(size.width, size.height) / 2f) - (trackWidthPx / 2f) - 10.dp.toPx()

                        val initialBedtime = currentBedtime
                        val initialWake = currentWake
                        val initialDuration = computeDurationMinutes(initialBedtime, initialWake)

                        val startCanvasAngle = minutesToCanvasAngle(initialBedtime)
                        val sweepDeg = (initialDuration / MINUTES_PER_DAY.toFloat()) * 360f
                        val endCanvasAngle = startCanvasAngle + sweepDeg

                        val moonPos = pointOnCircle(center, ringRadius, startCanvasAngle)
                        val sunPos = pointOnCircle(center, ringRadius, endCanvasAngle)

                        val downPos = down.position
                        val distToMoon = hypot(downPos.x - moonPos.x, downPos.y - moonPos.y)
                        val distToSun = hypot(downPos.x - sunPos.x, downPos.y - sunPos.y)
                        val handleHitRadius = 38.dp.toPx()

                        val target = when {
                            distToSun <= handleHitRadius && distToSun <= distToMoon -> DragTarget.WAKE
                            distToMoon <= handleHitRadius -> DragTarget.BEDTIME
                            else -> {
                                val distFromCenter = hypot(downPos.x - center.x, downPos.y - center.y)
                                val onRingBand = abs(distFromCenter - ringRadius) <= trackWidthPx * 0.85f
                                if (onRingBand && isPointInsideArc(downPos, center, initialBedtime, initialDuration)) {
                                    DragTarget.ARC_BODY
                                } else {
                                    DragTarget.NONE
                                }
                            }
                        }

                        if (target == DragTarget.NONE) {
                            return@awaitEachGesture
                        }

                        down.consume()
                        activeDragTarget = target
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                        var previousClockDeg = pointToClockDegrees(downPos, center)
                        var accumulatedDeltaMinutes = 0f
                        var lastEmittedBedtime = initialBedtime
                        var lastEmittedWake = initialWake

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                break
                            }
                            if (change.positionChange() != Offset.Zero) {
                                change.consume()
                                val currentClockDeg = pointToClockDegrees(change.position, center)
                                var deltaDeg = currentClockDeg - previousClockDeg
                                if (deltaDeg > 180f) deltaDeg -= 360f
                                if (deltaDeg < -180f) deltaDeg += 360f
                                previousClockDeg = currentClockDeg

                                accumulatedDeltaMinutes += deltaDeg * (MINUTES_PER_DAY / 360f)

                                val (newBedtime, newWake) = when (target) {
                                    DragTarget.BEDTIME -> {
                                        val rawDuration = initialDuration - accumulatedDeltaMinutes
                                        val clampedDuration = snapToStep(
                                            rawDuration.coerceIn(
                                                MIN_SLEEP_MINUTES.toFloat(),
                                                MAX_SLEEP_MINUTES.toFloat(),
                                            ),
                                        )
                                        normalizeMinutes(initialWake - clampedDuration) to initialWake
                                    }

                                    DragTarget.WAKE -> {
                                        val rawDuration = initialDuration + accumulatedDeltaMinutes
                                        val clampedDuration = snapToStep(
                                            rawDuration.coerceIn(
                                                MIN_SLEEP_MINUTES.toFloat(),
                                                MAX_SLEEP_MINUTES.toFloat(),
                                            ),
                                        )
                                        initialBedtime to normalizeMinutes(initialBedtime + clampedDuration)
                                    }

                                    DragTarget.ARC_BODY -> {
                                        val steppedShift = snapToStep(accumulatedDeltaMinutes)
                                        normalizeMinutes(initialBedtime + steppedShift) to
                                            normalizeMinutes(initialWake + steppedShift)
                                    }

                                    DragTarget.NONE -> lastEmittedBedtime to lastEmittedWake
                                }

                                if (newBedtime != lastEmittedBedtime || newWake != lastEmittedWake) {
                                    lastEmittedBedtime = newBedtime
                                    lastEmittedWake = newWake
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    currentOnChanged(newBedtime, newWake)
                                }
                            }
                        }

                        activeDragTarget = DragTarget.NONE
                    }
                },
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val trackWidth = 38.dp.toPx()
            val ringRadius = (minOf(size.width, size.height) / 2f) - (trackWidth / 2f) - 10.dp.toPx()
            val outerEdgeRadius = ringRadius + trackWidth / 2f
            val innerEdgeRadius = ringRadius - trackWidth / 2f

            // 1. Recessed circular track & crisp 1dp Braun-precision borders
            drawCircle(
                color = colors.surface,
                radius = ringRadius,
                center = center,
                style = Stroke(width = trackWidth),
            )
            drawCircle(
                color = colors.surfaceBorder,
                radius = outerEdgeRadius,
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
            drawCircle(
                color = colors.surfaceBorder,
                radius = innerEdgeRadius,
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )

            // 2. Inner 24-hour clock scale ticks & cardinal numerals (00, 06, 12, 18)
            val tickOuterR = innerEdgeRadius - 8.dp.toPx()
            for (hour in 0 until 24) {
                val angleDeg = (hour / 24f) * 360f - 90f
                val isCardinal = hour % 6 == 0
                val isTriHour = hour % 3 == 0
                val tickLength = when {
                    isCardinal -> 9.dp.toPx()
                    isTriHour -> 6.dp.toPx()
                    else -> 3.5.dp.toPx()
                }
                val tickColor = when {
                    isCardinal -> colors.textSecondary.copy(alpha = 0.85f)
                    isTriHour -> colors.textTertiary.copy(alpha = 0.85f)
                    else -> colors.surfaceBorder
                }
                val tickStroke = if (isCardinal) 1.5.dp.toPx() else 1.dp.toPx()

                val p1 = pointOnCircle(center, tickOuterR, angleDeg)
                val p2 = pointOnCircle(center, tickOuterR - tickLength, angleDeg)
                drawLine(
                    color = tickColor,
                    start = p1,
                    end = p2,
                    strokeWidth = tickStroke,
                    cap = StrokeCap.Round,
                )
            }

            // Cardinal labels: 00, 06, 12, 18
            val labelRadius = tickOuterR - 20.dp.toPx()
            val cardinals = listOf(0 to "00", 6 to "06", 12 to "12", 18 to "18")
            cardinals.forEach { (hour, text) ->
                val angleDeg = (hour / 24f) * 360f - 90f
                val pos = pointOnCircle(center, labelRadius, angleDeg)
                val measured = textMeasurer.measure(text = text, style = dialNumberStyle)
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        x = pos.x - measured.size.width / 2f,
                        y = pos.y - measured.size.height / 2f,
                    ),
                )
            }

            // 3. Active Sleep Arc with seamless rotated sweep gradient (NightBlue -> Dawn Amber)
            val startCanvasAngle = minutesToCanvasAngle(bedtimeMinutes)
            val sweepDeg = (durationMinutes / MINUTES_PER_DAY.toFloat()) * 360f
            val sweepFraction = (sweepDeg / 360f).coerceIn(0.05f, 0.90f)
            val arcStrokeWidth = trackWidth - 6.dp.toPx()
            val arcTopLeft = Offset(center.x - ringRadius, center.y - ringRadius)
            val arcSize = Size(ringRadius * 2f, ringRadius * 2f)

            val twilightBridge = Color(0xFF9E8F84) // Calm warm slate midpoint (never purple)
            val arcBrush = Brush.sweepGradient(
                colorStops = arrayOf(
                    0.00f to colors.nightBlue,
                    (sweepFraction * 0.42f) to twilightBridge,
                    (sweepFraction * 0.78f) to colors.amberAccent,
                    sweepFraction to colors.amberDeep,
                    (sweepFraction + 0.04f).coerceAtMost(0.96f) to colors.amberDeep,
                    0.975f to colors.nightBlue,
                    1.00f to colors.nightBlue,
                ),
                center = center,
            )

            rotate(degrees = startCanvasAngle, pivot = center) {
                drawArc(
                    brush = arcBrush,
                    startAngle = 0f,
                    sweepAngle = sweepDeg,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(
                        width = arcStrokeWidth,
                        cap = StrokeCap.Round,
                    ),
                )
            }

            // 4. 90-minute Sleep Cycle Notches along the active arc
            val cycleNotchInner = ringRadius - (arcStrokeWidth * 0.28f)
            val cycleNotchOuter = ringRadius + (arcStrokeWidth * 0.28f)
            var cycleMinutes = SLEEP_CYCLE_MINUTES
            while (cycleMinutes < durationMinutes - 15) {
                val notchAngle = startCanvasAngle + (cycleMinutes / MINUTES_PER_DAY.toFloat()) * 360f
                val nStart = pointOnCircle(center, cycleNotchInner, notchAngle)
                val nEnd = pointOnCircle(center, cycleNotchOuter, notchAngle)
                drawLine(
                    color = colors.background.copy(alpha = 0.60f),
                    start = nStart,
                    end = nEnd,
                    strokeWidth = 1.75.dp.toPx(),
                    cap = StrokeCap.Round,
                )

                // Tiny inner perimeter cycle marker dot
                val dotPos = pointOnCircle(center, innerEdgeRadius - 3.dp.toPx(), notchAngle)
                drawCircle(
                    color = if (isCycleAligned) {
                        colors.amberAccent.copy(alpha = 0.75f)
                    } else {
                        colors.textPrimary.copy(alpha = 0.35f)
                    },
                    radius = 1.6.dp.toPx(),
                    center = dotPos,
                )
                cycleMinutes += SLEEP_CYCLE_MINUTES
            }

            // 5. Tactile Moon (start) and Sun (end) Drag Handles
            val knobBaseRadius = arcStrokeWidth * 0.48f
            val moonCenter = pointOnCircle(center, ringRadius, startCanvasAngle)
            val sunCenter = pointOnCircle(center, ringRadius, startCanvasAngle + sweepDeg)

            drawHandleKnob(
                knobCenter = moonCenter,
                radius = knobBaseRadius * moonScale,
                fillColor = colors.background,
                ringColor = colors.nightBlue,
                isActive = activeDragTarget == DragTarget.BEDTIME,
            )
            drawCrescentMoonIcon(
                iconCenter = moonCenter,
                iconRadius = knobBaseRadius * 0.44f * moonScale,
                color = colors.textPrimary,
            )

            drawHandleKnob(
                knobCenter = sunCenter,
                radius = knobBaseRadius * sunScale,
                fillColor = colors.background,
                ringColor = colors.amberAccent,
                isActive = activeDragTarget == DragTarget.WAKE,
            )
            drawSunIcon(
                iconCenter = sunCenter,
                iconRadius = knobBaseRadius * 0.48f * sunScale,
                color = colors.amberAccent,
            )
        }

        // Center Dial Readout (duration + 90-min cycle alignment)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "UYKU SÜRESİ",
                style = type.techLabel,
                color = colors.textTertiary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = formatDuration(durationMinutes),
                style = type.clockCompact.copy(fontSize = 26.sp),
                color = colors.textPrimary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            val cycleLabel = if (isCycleAligned) {
                "$nearestCycles DÖNGÜ · İDEAL"
            } else {
                String.format("%.1f DÖNGÜ", cycleCount)
            }
            Text(
                text = cycleLabel,
                style = type.techLabelNumeric,
                color = if (isCycleAligned) colors.amberAccent else colors.textSecondary,
            )
        }
    }
}

private fun DrawScope.drawHandleKnob(
    knobCenter: Offset,
    radius: Float,
    fillColor: Color,
    ringColor: Color,
    isActive: Boolean,
) {
    if (isActive) {
        drawCircle(
            color = ringColor.copy(alpha = 0.22f),
            radius = radius + 5.dp.toPx(),
            center = knobCenter,
        )
    }
    drawCircle(
        color = fillColor,
        radius = radius,
        center = knobCenter,
    )
    drawCircle(
        color = ringColor,
        radius = radius,
        center = knobCenter,
        style = Stroke(width = 1.75.dp.toPx()),
    )
}

private fun DrawScope.drawCrescentMoonIcon(
    iconCenter: Offset,
    iconRadius: Float,
    color: Color,
) {
    val path = Path().apply {
        val r = iconRadius
        // Clean geometric crescent moon
        moveTo(iconCenter.x + r * 0.72f, iconCenter.y + r * 0.28f)
        cubicTo(
            iconCenter.x + r * 0.10f,
            iconCenter.y + r * 0.95f,
            iconCenter.x - r * 0.95f,
            iconCenter.y + r * 0.55f,
            iconCenter.x - r * 0.80f,
            iconCenter.y - r * 0.35f,
        )
        cubicTo(
            iconCenter.x - r * 0.68f,
            iconCenter.y - r * 0.92f,
            iconCenter.x - r * 0.15f,
            iconCenter.y - r * 1.05f,
            iconCenter.x + r * 0.15f,
            iconCenter.y - r * 0.82f,
        )
        cubicTo(
            iconCenter.x - r * 0.38f,
            iconCenter.y - r * 0.40f,
            iconCenter.x - r * 0.20f,
            iconCenter.y + r * 0.45f,
            iconCenter.x + r * 0.72f,
            iconCenter.y + r * 0.28f,
        )
        close()
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = 1.4.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        ),
    )
}

private fun DrawScope.drawSunIcon(
    iconCenter: Offset,
    iconRadius: Float,
    color: Color,
) {
    val coreRadius = iconRadius * 0.48f
    val strokeW = 1.35.dp.toPx()

    drawCircle(
        color = color,
        radius = coreRadius,
        center = iconCenter,
        style = Stroke(width = strokeW),
    )

    val rayInner = iconRadius * 0.76f
    val rayOuter = iconRadius * 1.06f
    for (i in 0 until 8) {
        val rad = (i * 45.0) * (PI / 180.0)
        val dx = cos(rad).toFloat()
        val dy = sin(rad).toFloat()
        drawLine(
            color = color,
            start = Offset(iconCenter.x + dx * rayInner, iconCenter.y + dy * rayInner),
            end = Offset(iconCenter.x + dx * rayOuter, iconCenter.y + dy * rayOuter),
            strokeWidth = strokeW,
            cap = StrokeCap.Round,
        )
    }
}

private fun minutesToCanvasAngle(minutes: Int): Float =
    (normalizeMinutes(minutes) / MINUTES_PER_DAY.toFloat()) * 360f - 90f

private fun pointOnCircle(center: Offset, radius: Float, canvasAngleDeg: Float): Offset {
    val rad = canvasAngleDeg * (PI / 180.0)
    return Offset(
        x = center.x + (radius * cos(rad)).toFloat(),
        y = center.y + (radius * sin(rad)).toFloat(),
    )
}

private fun pointToClockDegrees(point: Offset, center: Offset): Float {
    val rawDeg = Math.toDegrees(atan2((point.y - center.y).toDouble(), (point.x - center.x).toDouble())).toFloat()
    return ((rawDeg + 90f) % 360f + 360f) % 360f
}

private fun isPointInsideArc(
    point: Offset,
    center: Offset,
    bedtimeMinutes: Int,
    durationMinutes: Int,
): Boolean {
    val touchClockDeg = pointToClockDegrees(point, center)
    val startClockDeg = (normalizeMinutes(bedtimeMinutes) / MINUTES_PER_DAY.toFloat()) * 360f
    val sweepDeg = (durationMinutes / MINUTES_PER_DAY.toFloat()) * 360f
    val relativeDeg = ((touchClockDeg - startClockDeg) % 360f + 360f) % 360f
    return relativeDeg in 0f..sweepDeg
}

private fun snapToStep(minutes: Float): Int =
    (minutes / STEP_MINUTES).roundToInt() * STEP_MINUTES
