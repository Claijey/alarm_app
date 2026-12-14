package com.aaalarm.ui.screens.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aaalarm.model.WeeklySleepSummary
import com.aaalarm.model.formatClockTime
import com.aaalarm.model.formatDuration
import com.aaalarm.ui.components.BedsideCard
import com.aaalarm.ui.components.HairlineDivider
import com.aaalarm.ui.components.SleepTimelineChart
import com.aaalarm.ui.theme.AAALarmTheme

@Composable
fun SleepAnalyticsScreen(
    modifier: Modifier = Modifier,
    viewModel: SleepAnalyticsViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val summary = state.summary
    val colors = AAALarmTheme.colors
    val spacing = AAALarmTheme.spacing
    val type = AAALarmTheme.type
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = spacing.screenHorizontal)
            .padding(top = 24.dp, bottom = 32.dp),
    ) {
        // Screen Header
        Text(
            text = "UYKU ANALİZİ  ·  ${summary.dateRangeLabel}",
            style = type.techLabel,
            color = colors.textSecondary,
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = summary.averageDurationMinutes?.let { formatDuration(it) } ?: "—",
                style = type.clockMedium,
                color = colors.textPrimary,
            )
            Text(
                text = if (summary.records.isNotEmpty()) {
                    "ortalama (${summary.records.size} gece)"
                } else {
                    "pasif takip aktif"
                },
                style = type.numericCaption,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }

        Spacer(modifier = Modifier.height(spacing.sectionGap))

        // 1. Real Circadian Consistency Score Card
        ConsistencyScoreCard(summary = summary)

        Spacer(modifier = Modifier.height(spacing.sectionGap))

        // 2. 7-Day Real Sleep Timeline Card
        BedsideCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "7 GÜNLÜK YATIŞ – KALKIŞ",
                    style = type.techLabel,
                    color = colors.textSecondary,
                )
                Text(
                    text = "HEDEF ${formatClockTime(summary.targetBedtimeMinutes)}–${formatClockTime(summary.targetWakeMinutes)}",
                    style = type.techLabelNumeric,
                    color = colors.textTertiary,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (summary.records.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "İlk pasif uyku kaydı bekleniyor",
                        style = type.body.copy(fontWeight = FontWeight.Medium),
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "Gece 21:00–04:00 arası telefonunuz kilitlenip sabah alarmı kapattığınızda veya Google Sleep API verisi ulaştığında 7 günlük zaman çizelgeniz burada otomatik oluşur.",
                        style = type.body,
                        color = colors.textSecondary,
                    )
                }
            } else {
                state.selectedRecord?.let { record ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${record.dayFull}  ·  ${formatClockTime(record.bedtimeMinutes)} – ${formatClockTime(record.wakeMinutes)}",
                                style = type.numericBody,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = record.source.label,
                                style = type.numericCaption,
                                color = colors.textTertiary,
                            )
                        }
                        Text(
                            text = "${formatDuration(record.durationMinutes)} · ${record.completedCycles}d",
                            style = type.numericCaption.copy(fontWeight = FontWeight.Medium),
                            color = colors.amberAccent,
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    SleepTimelineChart(
                        records = summary.records,
                        selectedIndex = state.selectedDayIndex,
                        targetBedtimeMinutes = summary.targetBedtimeMinutes,
                        targetWakeMinutes = summary.targetWakeMinutes,
                        onSelectDay = viewModel::onSelectDay,
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    HairlineDivider()
                    Spacer(modifier = Modifier.height(14.dp))

                    // Inline Morning 1–5 Rating Selector for Selected Night
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "SABAH HİSSİ",
                            style = type.techLabel,
                            color = colors.textTertiary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            (1..5).forEach { score ->
                                val selected = record.morningRating == score
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (selected) colors.amberAccent else colors.background,
                                        )
                                        .border(
                                            1.dp,
                                            if (selected) colors.amberAccent else colors.surfaceBorder,
                                            CircleShape,
                                        )
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            viewModel.onRateSession(record.dateKey, score)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = score.toString(),
                                        style = type.numericCaption.copy(fontWeight = FontWeight.Medium),
                                        color = if (selected) colors.background else colors.textSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsistencyScoreCard(summary: WeeklySleepSummary) {
    val colors = AAALarmTheme.colors
    val type = AAALarmTheme.type

    BedsideCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "TUTARLILIK SKORU",
                    style = type.techLabel,
                    color = colors.textSecondary,
                )

                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = if (summary.records.isEmpty()) "—" else summary.consistencyScore.toString(),
                        style = type.clockDisplay,
                        color = colors.textPrimary,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "/ 100",
                        style = type.numericBody,
                        color = colors.textTertiary,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                }

                Text(
                    text = summary.consistencyStatus,
                    style = type.body.copy(fontWeight = FontWeight.Medium),
                    color = if (summary.records.isEmpty()) colors.textSecondary else colors.amberAccent,
                )
            }

            ConsistencyRingGauge(
                score = summary.consistencyScore,
                hasData = summary.records.isNotEmpty(),
                modifier = Modifier.size(82.dp),
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
        HairlineDivider()
        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MetricColumn(
                label = "ORT. YATIŞ",
                value = summary.averageBedtimeMinutes?.let { formatClockTime(it) } ?: "—",
                accent = colors.nightBlue,
            )
            MetricColumn(
                label = "ORT. UYANIŞ",
                value = summary.averageWakeMinutes?.let { formatClockTime(it) } ?: "—",
                accent = colors.amberAccent,
            )
            MetricColumn(
                label = "SAPMA",
                value = if (summary.records.size >= 2) "±${summary.deviationMinutes} dk" else "—",
                accent = colors.textPrimary,
            )
        }
    }
}

@Composable
private fun MetricColumn(
    label: String,
    value: String,
    accent: Color,
) {
    val colors = AAALarmTheme.colors
    val type = AAALarmTheme.type

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = type.techLabel,
            color = colors.textTertiary,
        )
        Text(
            text = value,
            style = type.numericBody.copy(fontSize = 16.sp),
            color = accent,
        )
    }
}

@Composable
private fun ConsistencyRingGauge(
    score: Int,
    hasData: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = AAALarmTheme.colors
    val type = AAALarmTheme.type
    val fraction = if (hasData) (score / 100f).coerceIn(0f, 1f) else 0f

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 4.5.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val center = Offset(size.width / 2f, size.height / 2f)

            drawArc(
                color = colors.surfaceBorder,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx),
            )

            if (fraction > 0f) {
                val sweepDeg = 360f * fraction
                val sweepFrac = (sweepDeg / 360f).coerceIn(0.05f, 0.96f)
                val brush = Brush.sweepGradient(
                    colorStops = arrayOf(
                        0.0f to colors.nightBlue,
                        (sweepFrac * 0.6f) to colors.amberAccent,
                        sweepFrac to colors.amberDeep,
                        1.0f to colors.nightBlue,
                    ),
                    center = center,
                )

                rotate(degrees = -90f, pivot = center) {
                    drawArc(
                        brush = brush,
                        startAngle = 0f,
                        sweepAngle = sweepDeg,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
            }
        }

        Text(
            text = if (hasData) "%$score" else "—",
            style = type.techLabelNumeric,
            color = colors.textSecondary,
        )
    }
}
