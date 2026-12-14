package com.aaalarm.ui.screens.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aaalarm.model.AlarmSchedule
import com.aaalarm.model.DailySleepRecord
import com.aaalarm.model.DawnDurationOption
import com.aaalarm.model.FALL_ASLEEP_BUFFER_MINUTES
import com.aaalarm.model.SleepCoachRecommendation
import com.aaalarm.model.formatClockTime
import com.aaalarm.model.formatCompactDuration
import com.aaalarm.model.formatDuration
import com.aaalarm.model.formatRemainingUntil
import com.aaalarm.model.formatRepeatDays
import com.aaalarm.ui.components.AmbientGlowBackdrop
import com.aaalarm.ui.components.AppIcons
import com.aaalarm.ui.components.BedsideCard
import com.aaalarm.ui.components.BedsideSwitch
import com.aaalarm.ui.components.HairlineDivider
import com.aaalarm.ui.permissions.PermissionHelper
import com.aaalarm.ui.theme.AAALarmTheme

@Composable
fun HomeScreen(
    onOpenAlarmEditor: () -> Unit,
    onOpenPermissionWizard: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = AAALarmTheme.colors
    val spacing = AAALarmTheme.spacing
    val type = AAALarmTheme.type

    var permissionAudit by remember { mutableStateOf(PermissionHelper.audit(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        permissionAudit = PermissionHelper.audit(context)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        // Subtle circadian top ambient glow
        AmbientGlowBackdrop(
            phase = state.circadianPhase,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(horizontal = spacing.screenHorizontal)
                .padding(top = 24.dp, bottom = 32.dp),
        ) {
            // Atmospheric Header + Permission Status Trigger
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                if (state.schedule.isEnabled) colors.amberAccent else colors.nightBlue,
                            ),
                    )
                    Text(
                        text = "${state.dateHeaderLabel} · ${state.circadianPhase.label}",
                        style = type.techLabel,
                        color = colors.textSecondary,
                    )
                }

                val needsPermissions = !permissionAudit.allCoreGranted
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .background(colors.surface)
                        .border(
                            1.dp,
                            if (needsPermissions) colors.amberAccent.copy(alpha = 0.5f) else colors.surfaceBorder,
                            RoundedCornerShape(100.dp),
                        )
                        .clickable(onClick = onOpenPermissionWizard)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = AppIcons.Shield,
                        contentDescription = "İzinler ve pil",
                        tint = if (needsPermissions) colors.amberAccent else colors.textSecondary,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = if (needsPermissions) {
                            "${permissionAudit.grantedCount}/${permissionAudit.totalCount}"
                        } else {
                            "HAZIR"
                        },
                        style = type.techLabelNumeric,
                        color = if (needsPermissions) colors.amberAccent else colors.textSecondary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val remainingText = if (state.schedule.isEnabled) {
                formatRemainingUntil(state.schedule.nextTriggerAtMillis)
            } else {
                null
            }
            val headlineText = when {
                !state.schedule.isEnabled -> "Aktif alarm bulunmuyor"
                remainingText != null -> "Sıradaki uyanış $remainingText"
                else -> "Uyku hedefi ${formatDuration(state.schedule.durationMinutes)}"
            }
            Text(
                text = headlineText,
                style = type.title.copy(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Light,
                    fontFeatureSettings = "tnum",
                ),
                color = colors.textPrimary,
            )

            Spacer(modifier = Modifier.height(spacing.largeGap))

            // 1. Active Alarm Card (Room-backed)
            ActiveAlarmCard(
                schedule = state.schedule,
                onToggleEnabled = viewModel::onToggleAlarm,
                onEditClick = onOpenAlarmEditor,
            )

            Spacer(modifier = Modifier.height(spacing.sectionGap))

            // 2. Tonight's Coached Bedtime Card (SleepCoachUseCase + WorkManager reminder)
            CoachedBedtimeCard(
                wakeMinutes = state.schedule.wakeMinutes,
                recommendation = state.coachRecommendation,
                selectedCycleTarget = state.selectedCycleTarget,
                onSelectCycles = viewModel::onSelectCycleTarget,
            )

            // 3. Morning "Nasıl uyandın?" (1–5) Quick Rating Card when a passive session exists
            state.latestSessionForRating?.let { latestSession ->
                Spacer(modifier = Modifier.height(spacing.sectionGap))
                MorningRatingCard(
                    session = latestSession,
                    onRate = { score -> viewModel.onRateMorning(latestSession.dateKey, score) },
                )
            }
        }
    }
}

@Composable
private fun ActiveAlarmCard(
    schedule: AlarmSchedule,
    onToggleEnabled: (Boolean) -> Unit,
    onEditClick: () -> Unit,
) {
    val colors = AAALarmTheme.colors
    val type = AAALarmTheme.type

    val wakeTimeColor by animateColorAsState(
        targetValue = if (schedule.isEnabled) colors.textPrimary else colors.textTertiary,
        animationSpec = tween(240),
        label = "wakeClockColor",
    )
    val accentColor by animateColorAsState(
        targetValue = if (schedule.isEnabled) colors.amberAccent else colors.textTertiary,
        animationSpec = tween(240),
        label = "alarmAccentColor",
    )

    BedsideCard(onClick = onEditClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = AppIcons.Sun,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                val dawnTag = if (schedule.dawnDuration != DawnDurationOption.OFF) {
                    " · ŞAFAK ${schedule.dawnDuration.label.uppercase()}"
                } else {
                    ""
                }
                Text(
                    text = if (schedule.isEnabled) "AKTİF ALARM$dawnTag" else "ALARM KAPALI",
                    style = type.techLabelNumeric,
                    color = accentColor,
                )
            }

            BedsideSwitch(
                checked = schedule.isEnabled,
                onCheckedChange = onToggleEnabled,
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = formatClockTime(schedule.wakeMinutes),
            style = type.clockHero,
            color = wakeTimeColor,
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "${formatClockTime(schedule.bedtimeMinutes)} – ${formatClockTime(schedule.wakeMinutes)}  ·  ${schedule.nearestWholeCycles} döngü (${formatCompactDuration(schedule.durationMinutes)})",
            style = type.numericCaption,
            color = colors.textSecondary,
        )

        Spacer(modifier = Modifier.height(20.dp))
        HairlineDivider()
        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${formatRepeatDays(schedule.repeatDays)}  ·  ${schedule.missionSummaryLabel}",
                style = type.numericCaption,
                color = colors.textSecondary,
                modifier = Modifier.weight(1f),
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "YAYI DÜZENLE",
                    style = type.techLabel,
                    color = colors.textPrimary,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = AppIcons.ChevronRight,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun CoachedBedtimeCard(
    wakeMinutes: Int,
    recommendation: SleepCoachRecommendation,
    selectedCycleTarget: Int,
    onSelectCycles: (Int) -> Unit,
) {
    val colors = AAALarmTheme.colors
    val type = AAALarmTheme.type
    val haptic = LocalHapticFeedback.current

    BedsideCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = AppIcons.Moon,
                    contentDescription = null,
                    tint = colors.nightBlue,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (recommendation.isGradualShiftActive) {
                        "KADEMELİ YATIŞ HEDEFİ"
                    } else {
                        "BU GECE ÖNERİLEN YATIŞ"
                    },
                    style = type.techLabel,
                    color = colors.nightBlue,
                )
            }

            Text(
                text = if (recommendation.isGradualShiftActive) {
                    "-${recommendation.shiftStepMinutes} DK / 3 GÜN"
                } else {
                    "+$FALL_ASLEEP_BUFFER_MINUTES DK DALIŞ"
                },
                style = type.techLabelNumeric,
                color = if (recommendation.isGradualShiftActive) colors.amberAccent else colors.textTertiary,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatClockTime(recommendation.coachedBedtimeMinutes),
                style = type.clockDisplay,
                color = colors.textPrimary,
            )

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${recommendation.targetCycles} TAM DÖNGÜ",
                    style = type.techLabelNumeric,
                    color = colors.nightBlue,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Hatırlatma ${formatClockTime(recommendation.windDownNotificationMinutes)}",
                    style = type.numericCaption,
                    color = colors.textSecondary,
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val coachGuidance = if (recommendation.isGradualShiftActive) {
            "Ortalama yatışınız ideal ${formatClockTime(recommendation.idealBedtimeMinutes)} saatinden ${recommendation.latenessFromIdealMinutes} dk geç. Vücut saatinizi zorlamadan kademeli erkene çekiyoruz."
        } else {
            "${formatClockTime(wakeMinutes)} uyanışı için 90 dakikalık döngü sonunda uyanmanızı hedefler; 45 dk önce sakin hazırlık bildirimi gönderilir."
        }
        Text(
            text = coachGuidance,
            style = type.body,
            color = colors.textSecondary,
        )

        Spacer(modifier = Modifier.height(20.dp))
        HairlineDivider()
        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            recommendation.cycleOptions.forEach { option ->
                val isSelected = option.cycles == selectedCycleTarget
                val pillBorder = if (isSelected) colors.nightBlue else colors.surfaceBorder
                val pillBg = if (isSelected) colors.nightBlue.copy(alpha = 0.14f) else Color.Transparent

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(pillBg)
                        .border(1.dp, pillBorder, RoundedCornerShape(14.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectCycles(option.cycles)
                        }
                        .padding(vertical = 10.dp, horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "${option.cycles} DÖNGÜ",
                        style = type.techLabelNumeric,
                        color = if (isSelected) colors.nightBlue else colors.textTertiary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formatClockTime(option.bedtimeMinutes),
                        style = type.numericBody,
                        color = if (isSelected) colors.textPrimary else colors.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun MorningRatingCard(
    session: DailySleepRecord,
    onRate: (Int) -> Unit,
) {
    val colors = AAALarmTheme.colors
    val type = AAALarmTheme.type
    val haptic = LocalHapticFeedback.current

    BedsideCard(contentPadding = 20.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "NASIL UYANDIN?",
                style = type.techLabel,
                color = colors.amberAccent,
            )
            Text(
                text = "${session.dayFull.uppercase()} · ${formatCompactDuration(session.durationMinutes)}",
                style = type.techLabelNumeric,
                color = colors.textTertiary,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            (1..5).forEach { score ->
                val isSelected = session.morningRating == score
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) colors.amberAccent else colors.background,
                        )
                        .border(
                            1.dp,
                            if (isSelected) colors.amberAccent else colors.surfaceBorder,
                            CircleShape,
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRate(score)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = score.toString(),
                        style = type.numericBody.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isSelected) colors.background else colors.textPrimary,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Yorgun",
                style = type.numericCaption,
                color = colors.textTertiary,
            )
            Text(
                text = if (session.morningRating != null) "Kaydedildi · ${session.morningRating}/5" else "Dinç",
                style = type.numericCaption,
                color = if (session.morningRating != null) colors.amberAccent else colors.textTertiary,
            )
        }
    }
}
