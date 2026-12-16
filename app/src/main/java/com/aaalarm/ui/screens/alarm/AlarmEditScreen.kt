package com.aaalarm.ui.screens.alarm

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aaalarm.model.AlarmSchedule
import com.aaalarm.model.DawnDurationOption
import com.aaalarm.model.MissionType
import com.aaalarm.model.PreWakeDurationOption
import com.aaalarm.model.PreWakeNatureSound
import com.aaalarm.model.SoundProfile
import com.aaalarm.model.Weekday
import com.aaalarm.model.formatClockTime
import com.aaalarm.model.formatRepeatDays
import com.aaalarm.ui.components.AppIcons
import com.aaalarm.ui.components.BedsideCard
import com.aaalarm.ui.components.BedsideSwitch
import com.aaalarm.ui.components.CircularSleepArc
import com.aaalarm.ui.components.HairlineDivider
import com.aaalarm.ui.missions.BarcodeScannerView
import com.aaalarm.ui.theme.AAALarmTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditScreen(
    onSavedNavigateHome: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AlarmEditViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = AAALarmTheme.colors
    val spacing = AAALarmTheme.spacing
    val type = AAALarmTheme.type
    val haptic = LocalHapticFeedback.current

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val title = resolveFileName(context, uri) ?: "Yerel Ses"
            viewModel.onSelectCustomSound(uri.toString(), title)
        }
    }

    val activityRecognitionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* If denied, StepMissionTracker automatically falls back to accelerometer */ }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = spacing.screenHorizontal)
            .padding(top = 24.dp, bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "UYKU YAYI & ALARM",
                style = type.techLabel,
                color = colors.textSecondary,
            )

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(100.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.surfaceBorder, RoundedCornerShape(100.dp))
                    .clickable { viewModel.onOpenSettingsSheet() }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = AppIcons.Sliders,
                    contentDescription = "Görev ve ikincil ayarlar",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "GÖREV & AYARLAR",
                    style = type.techLabel,
                    color = colors.textPrimary,
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Open Bedtime & Wake Tabular Time Readouts (+ subtle 1-min wake nudge)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            TimeEndpointReadout(
                icon = AppIcons.Moon,
                label = "YATIŞ",
                timeText = formatClockTime(state.draft.bedtimeMinutes),
                accentColor = colors.nightBlue,
                alignment = Alignment.Start,
            )

            Box(
                modifier = Modifier
                    .padding(top = 14.dp)
                    .width(1.dp)
                    .height(44.dp)
                    .background(colors.surfaceBorder),
            )

            Column(horizontalAlignment = Alignment.End) {
                TimeEndpointReadout(
                    icon = AppIcons.Sun,
                    label = "UYANIŞ",
                    timeText = formatClockTime(state.draft.wakeMinutes),
                    accentColor = colors.amberAccent,
                    alignment = Alignment.End,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MinuteNudgeChip(
                        icon = AppIcons.Minus,
                        contentDescription = "1 dakika geri",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.onNudgeWakeMinutes(-1)
                        },
                    )
                    Text(
                        text = "1 DK",
                        style = type.techLabelNumeric,
                        color = colors.textTertiary,
                    )
                    MinuteNudgeChip(
                        icon = AppIcons.Plus,
                        contentDescription = "1 dakika ileri",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.onNudgeWakeMinutes(+1)
                        },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Flagship Apple Sleep-Style 24h Circular Sleep Arc
        CircularSleepArc(
            bedtimeMinutes = state.draft.bedtimeMinutes,
            wakeMinutes = state.draft.wakeMinutes,
            onTimesChanged = viewModel::onTimesChanged,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 328.dp),
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Ay veya güneş noktasını sürükleyin · 90 dk döngü çentikleri",
            style = type.numericCaption,
            color = colors.textTertiary,
        )

        Spacer(modifier = Modifier.height(spacing.sectionGap))

        // Flat Settings & Dawn Mode Toggle Card (Zero nested cards)
        BedsideCard(contentPadding = 18.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = AppIcons.Sun,
                        contentDescription = null,
                        tint = if (state.draft.dawnEnabled) colors.amberAccent else colors.textTertiary,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Şafak Modu",
                            style = type.body.copy(fontWeight = FontWeight.Medium),
                            color = colors.textPrimary,
                        )
                        Text(
                            text = if (state.draft.dawnEnabled) {
                                "Alarmdan ${state.draft.dawnDuration.label} önce kilitli ekranı uyandırır"
                            } else {
                                "Kapalı · Yalnızca ana alarm çalar"
                            },
                            style = type.numericCaption,
                            color = colors.textSecondary,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                BedsideSwitch(
                    checked = state.draft.dawnEnabled,
                    onCheckedChange = viewModel::onToggleDawnEnabled,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            HairlineDivider()
            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.onOpenSettingsSheet() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "GÖREV · SÜRE · SES · TEKRAR",
                        style = type.techLabel,
                        color = colors.textTertiary,
                    )
                    val dawnLabel = if (state.draft.dawnEnabled) "Şafak ${state.draft.dawnDuration.label}" else "Şafak Kapalı"
                    Text(
                        text = "${state.draft.missionSummaryLabel}  ·  $dawnLabel  ·  ${formatRepeatDays(state.draft.repeatDays)}",
                        style = type.numericCaption,
                        color = colors.textPrimary,
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Icon(
                    imageVector = AppIcons.ChevronRight,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Flat Warm Amber Save Button (Zero elevation)
        val buttonBg by animateColorAsState(
            targetValue = if (state.hasUnsavedChanges) colors.amberAccent else colors.surface,
            animationSpec = tween(220),
            label = "saveButtonBg",
        )
        val buttonContent by animateColorAsState(
            targetValue = if (state.hasUnsavedChanges) colors.background else colors.textPrimary,
            animationSpec = tween(220),
            label = "saveButtonContent",
        )

        Button(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                viewModel.onSaveSchedule(onCompleted = onSavedNavigateHome)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = buttonBg,
                contentColor = buttonContent,
            ),
            border = if (state.hasUnsavedChanges) null else BorderStroke(1.dp, colors.surfaceBorder),
            elevation = ButtonDefaults.buttonElevation(
                defaultElevation = 0.dp,
                pressedElevation = 0.dp,
                focusedElevation = 0.dp,
                hoveredElevation = 0.dp,
            ),
        ) {
            if (state.showSavedBanner) {
                Icon(
                    imageVector = AppIcons.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = if (state.hasUnsavedChanges) "Alarmı Kaydet & Kur" else "Alarm Kuruldu",
                style = type.body.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                ),
            )
        }
    }

    // Secondary Settings & Anti-Snooze Mission Modal Bottom Sheet
    if (state.isSettingsSheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = viewModel::onDismissSettingsSheet,
            sheetState = sheetState,
            containerColor = colors.surface,
            contentColor = colors.textPrimary,
            tonalElevation = 0.dp,
            scrimColor = Color.Black.copy(alpha = 0.65f),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            SecondaryAlarmSettingsSheet(
                schedule = state.draft,
                onSelectMissionType = { mission ->
                    viewModel.onSelectMissionType(mission)
                    if (mission == MissionType.STEP_COUNT && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        activityRecognitionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                    }
                },
                onSelectTargetSteps = viewModel::onSelectTargetSteps,
                onSelectTargetShakes = viewModel::onSelectTargetShakes,
                onOpenBarcodeRegistration = viewModel::onOpenBarcodeRegistration,
                onToggleAllowSnooze = viewModel::onToggleAllowSnooze,
                onToggleWakeUpCheck = viewModel::onToggleWakeUpCheck,
                onToggleDay = viewModel::onToggleRepeatDay,
                onToggleDawnEnabled = viewModel::onToggleDawnEnabled,
                onSelectDawnDuration = viewModel::onSelectDawnDuration,
                onTogglePreWakeNature = viewModel::onTogglePreWakeNature,
                onSelectPreWakeDuration = viewModel::onSelectPreWakeDuration,
                onSelectPreWakeNatureSound = viewModel::onSelectPreWakeNatureSound,
                onSelectSound = { profile ->
                    if (profile == SoundProfile.CUSTOM_LOCAL) {
                        audioPickerLauncher.launch(arrayOf("audio/*"))
                    } else {
                        viewModel.onSelectSoundProfile(profile)
                    }
                },
                onToggleVibration = viewModel::onToggleProgressiveVibration,
            )
        }
    }

    // Full-Screen Reference QR / Barcode Registration Scanner Dialog
    if (state.isBarcodeRegistrationOpen) {
        BarcodeRegistrationDialog(
            onBarcodeCaptured = { rawValue, format ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.onBarcodeRegistered(rawValue, format)
            },
            onDismiss = viewModel::onDismissBarcodeRegistration,
        )
    }
}

@Composable
private fun BarcodeRegistrationDialog(
    onBarcodeCaptured: (rawValue: String, formatLabel: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AAALarmTheme.colors
    val type = AAALarmTheme.type
    var capturedOnce by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background),
        ) {
            BarcodeScannerView(
                onBarcodeDetected = { value, format ->
                    if (!capturedOnce) {
                        capturedOnce = true
                        onBarcodeCaptured(value, format)
                    }
                },
                frameHint = "Referans olarak kaydedilecek banyo barkodunu veya QR kodunu okutun",
                modifier = Modifier.fillMaxSize(),
            )

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .background(colors.background.copy(alpha = 0.80f))
                        .border(1.dp, colors.surfaceBorder, RoundedCornerShape(100.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = "REFERANS KOD KAYDET",
                        style = type.techLabel,
                        color = colors.amberAccent,
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.background.copy(alpha = 0.80f))
                        .border(1.dp, colors.surfaceBorder, CircleShape)
                        .clickable(onClick = onDismiss)
                        .padding(10.dp),
                ) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = "Kapat",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MinuteNudgeChip(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val colors = AAALarmTheme.colors
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(colors.surface)
            .border(1.dp, colors.surfaceBorder, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = colors.textSecondary,
            modifier = Modifier.size(13.dp),
        )
    }
}

@Composable
private fun TimeEndpointReadout(
    icon: ImageVector,
    label: String,
    timeText: String,
    accentColor: Color,
    alignment: Alignment.Horizontal,
) {
    val colors = AAALarmTheme.colors
    val type = AAALarmTheme.type

    Column(horizontalAlignment = alignment) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = label,
                style = type.techLabel,
                color = accentColor,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = timeText,
            style = type.clockMedium.copy(fontSize = 44.sp, lineHeight = 50.sp),
            color = colors.textPrimary,
        )
    }
}

@Composable
private fun SecondaryAlarmSettingsSheet(
    schedule: AlarmSchedule,
    onSelectMissionType: (MissionType) -> Unit,
    onSelectTargetSteps: (Int) -> Unit,
    onSelectTargetShakes: (Int) -> Unit,
    onOpenBarcodeRegistration: () -> Unit,
    onToggleAllowSnooze: (Boolean) -> Unit,
    onToggleWakeUpCheck: (Boolean) -> Unit,
    onToggleDay: (Weekday) -> Unit,
    onToggleDawnEnabled: (Boolean) -> Unit,
    onSelectDawnDuration: (DawnDurationOption) -> Unit,
    onTogglePreWakeNature: (Boolean) -> Unit,
    onSelectPreWakeDuration: (PreWakeDurationOption) -> Unit,
    onSelectPreWakeNatureSound: (PreWakeNatureSound) -> Unit,
    onSelectSound: (SoundProfile) -> Unit,
    onToggleVibration: (Boolean) -> Unit,
) {
    val colors = AAALarmTheme.colors
    val type = AAALarmTheme.type
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(bottom = 28.dp),
    ) {
        Text(
            text = "GÖREV & ALARM AYARLARI",
            style = type.techLabel,
            color = colors.textSecondary,
        )

        Spacer(modifier = Modifier.height(22.dp))

        // 1. Anti-Snooze Mission Selector (clean 2x2 grid for 4 options)
        Text(
            text = "ANTİ-SNOOZE GÖREVİ",
            style = type.techLabel,
            color = colors.textTertiary,
        )
        Spacer(modifier = Modifier.height(12.dp))
        val missionRows = listOf(
            listOf(MissionType.QR_BARCODE, MissionType.STEP_COUNT),
            listOf(MissionType.SHAKE, MissionType.NONE),
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            missionRows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowItems.forEach { mission ->
                        val selected = schedule.missionType == mission
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) colors.amberAccent.copy(alpha = 0.16f) else colors.background,
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) colors.amberAccent else colors.surfaceBorder,
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectMissionType(mission)
                                }
                                .padding(vertical = 11.dp, horizontal = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = mission.label,
                                style = type.numericCaption.copy(fontWeight = FontWeight.Medium),
                                color = if (selected) colors.amberAccent else colors.textSecondary,
                            )
                        }
                    }
                }
            }
        }

        // Contextual Mission Sub-Controls (flat inline rows, never nested cards)
        when (schedule.missionType) {
            MissionType.QR_BARCODE -> {
                Spacer(modifier = Modifier.height(14.dp))
                val hasCode = !schedule.registeredBarcodeValue.isNullOrBlank()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.background)
                        .border(
                            1.dp,
                            if (hasCode) colors.amberAccent.copy(alpha = 0.45f) else colors.surfaceBorder,
                            RoundedCornerShape(14.dp),
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenBarcodeRegistration()
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.QrScan,
                            contentDescription = null,
                            tint = if (hasCode) colors.amberAccent else colors.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Column {
                            Text(
                                text = if (hasCode) "Kayıtlı Referans Kod" else "Referans Barkod / QR Kaydet",
                                style = type.body.copy(fontWeight = FontWeight.Medium),
                                color = colors.textPrimary,
                            )
                            Text(
                                text = if (hasCode) {
                                    val preview = schedule.registeredBarcodeValue.orEmpty().take(18)
                                    "${schedule.registeredBarcodeFormat ?: "KOD"} · $preview"
                                } else {
                                    "Örn: banyodaki şampuan veya diş macunu barkodu"
                                },
                                style = type.numericCaption,
                                color = colors.textSecondary,
                            )
                        }
                    }

                    Text(
                        text = if (hasCode) "DEĞİŞTİR" else "TARA",
                        style = type.techLabel,
                        color = colors.amberAccent,
                    )
                }
            }

            MissionType.STEP_COUNT -> {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(10, 15, 20, 30).forEach { steps ->
                        val selected = schedule.targetStepCount == steps
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) colors.nightBlue.copy(alpha = 0.22f) else colors.background,
                                )
                                .border(
                                    1.dp,
                                    if (selected) colors.nightBlue else colors.surfaceBorder,
                                    RoundedCornerShape(10.dp),
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectTargetSteps(steps)
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "$steps adım",
                                style = type.numericCaption.copy(fontWeight = FontWeight.Medium),
                                color = if (selected) colors.textPrimary else colors.textSecondary,
                            )
                        }
                    }
                }
            }

            MissionType.SHAKE -> {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(15, 20, 30, 45).forEach { shakes ->
                        val selected = schedule.targetShakeCount == shakes
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) colors.nightBlue.copy(alpha = 0.22f) else colors.background,
                                )
                                .border(
                                    1.dp,
                                    if (selected) colors.nightBlue else colors.surfaceBorder,
                                    RoundedCornerShape(10.dp),
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectTargetShakes(shakes)
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "$shakes kez",
                                style = type.numericCaption.copy(fontWeight = FontWeight.Medium),
                                color = if (selected) colors.textPrimary else colors.textSecondary,
                            )
                        }
                    }
                }
            }

            MissionType.NONE -> Unit
        }

        Spacer(modifier = Modifier.height(18.dp))

        // 5-Minute Wake-Up Check Toggle (default ON)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "5 Dk Uyanıklık Kontrolü",
                    style = type.body.copy(fontWeight = FontWeight.Medium),
                    color = colors.textPrimary,
                )
                Text(
                    text = "30 sn içinde onay verilmezse alarm tekrar çalar",
                    style = type.numericCaption,
                    color = colors.textSecondary,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            BedsideSwitch(
                checked = schedule.wakeUpCheckEnabled,
                onCheckedChange = onToggleWakeUpCheck,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Classic Snooze Toggle (default OFF per PRD)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Klasik Erteleme (Snooze)",
                    style = type.body.copy(fontWeight = FontWeight.Medium),
                    color = colors.textPrimary,
                )
                Text(
                    text = "Varsayılan olarak kapalıdır (5 dk erteleme)",
                    style = type.numericCaption,
                    color = colors.textSecondary,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            BedsideSwitch(
                checked = schedule.allowSnooze,
                onCheckedChange = onToggleAllowSnooze,
            )
        }

        Spacer(modifier = Modifier.height(22.dp))
        HairlineDivider()
        Spacer(modifier = Modifier.height(20.dp))

        // 2. Repeat Days
        Text(
            text = "TEKRAR GÜNLERİ (BOŞ BIRAKILIRSA TEK SEFER)",
            style = type.techLabel,
            color = colors.textTertiary,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Weekday.entries.forEach { day ->
                val selected = day in schedule.repeatDays
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) colors.amberAccent.copy(alpha = 0.16f) else colors.background,
                        )
                        .border(
                            width = 1.dp,
                            color = if (selected) colors.amberAccent else colors.surfaceBorder,
                            shape = CircleShape,
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleDay(day)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = day.singleLetter,
                        style = type.numericCaption.copy(fontWeight = FontWeight.Medium),
                        color = if (selected) colors.amberAccent else colors.textSecondary,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))
        HairlineDivider()
        Spacer(modifier = Modifier.height(20.dp))

        // 3. Dawn Simulation Switch & Duration (1 / 5 / 10 / 15 / 20 / 30 min)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Şafak Modu",
                    style = type.body.copy(fontWeight = FontWeight.Medium),
                    color = colors.textPrimary,
                )
                Text(
                    text = "Kilitli ekranı otomatik uyandırır ve %1 -> %100 parlatır",
                    style = type.numericCaption,
                    color = colors.textSecondary,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            BedsideSwitch(
                checked = schedule.dawnEnabled,
                onCheckedChange = onToggleDawnEnabled,
            )
        }

        if (schedule.dawnEnabled) {
            Spacer(modifier = Modifier.height(14.dp))
            val dawnRows = listOf(
                listOf(DawnDurationOption.ONE_TEST, DawnDurationOption.FIVE, DawnDurationOption.TEN),
                listOf(DawnDurationOption.FIFTEEN, DawnDurationOption.TWENTY, DawnDurationOption.THIRTY),
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                dawnRows.forEach { rowOptions ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowOptions.forEach { option ->
                            val selected = schedule.dawnDuration == option
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (selected) colors.amberAccent.copy(alpha = 0.16f) else colors.background,
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) colors.amberAccent else colors.surfaceBorder,
                                        shape = RoundedCornerShape(12.dp),
                                    )
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectDawnDuration(option)
                                    }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (option == DawnDurationOption.ONE_TEST) "1 dk (Test)" else option.label,
                                    style = type.numericCaption.copy(fontWeight = FontWeight.Medium),
                                    color = if (selected) colors.amberAccent else colors.textSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))
        HairlineDivider()
        Spacer(modifier = Modifier.height(20.dp))

        // 4. Pre-Wake Subconscious Nature Sound (15 / 20 min before main alarm, 0.02f -> 0.28f)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Ön-Uyandırma Doğa Sesi",
                    style = type.body.copy(fontWeight = FontWeight.Medium),
                    color = colors.textPrimary,
                )
                Text(
                    text = "Alarmdan önce çok hafif sesle bilinçaltı uyanış",
                    style = type.numericCaption,
                    color = colors.textSecondary,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            BedsideSwitch(
                checked = schedule.preWakeNatureEnabled,
                onCheckedChange = onTogglePreWakeNature,
                activeTrackColor = colors.nightBlue,
            )
        }

        if (schedule.preWakeNatureEnabled) {
            Spacer(modifier = Modifier.height(14.dp))

            // 15 dk / 20 dk pre-wake lead duration
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PreWakeDurationOption.entries.forEach { option ->
                    val selected = schedule.preWakeDuration == option
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) colors.nightBlue.copy(alpha = 0.20f) else colors.background,
                            )
                            .border(
                                width = 1.dp,
                                color = if (selected) colors.nightBlue else colors.surfaceBorder,
                                shape = RoundedCornerShape(12.dp),
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectPreWakeDuration(option)
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${option.label} önce",
                            style = type.numericCaption.copy(fontWeight = FontWeight.Medium),
                            color = if (selected) colors.textPrimary else colors.textSecondary,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Nature track selection (Forest Birds / Gentle Stream)
            PreWakeNatureSound.entries.forEach { nature ->
                val selected = schedule.preWakeNatureSound == nature
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectPreWakeNatureSound(nature)
                        }
                        .padding(vertical = 9.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = AppIcons.SoundWave,
                            contentDescription = null,
                            tint = if (selected) colors.nightBlue else colors.textTertiary,
                            modifier = Modifier.size(18.dp),
                        )
                        Column {
                            Text(
                                text = nature.label,
                                style = type.body.copy(fontWeight = FontWeight.Medium),
                                color = if (selected) colors.textPrimary else colors.textSecondary,
                            )
                            Text(
                                text = nature.subtitle,
                                style = type.numericCaption,
                                color = colors.textTertiary,
                            )
                        }
                    }
                    if (selected) {
                        Icon(
                            imageVector = AppIcons.Check,
                            contentDescription = null,
                            tint = colors.nightBlue,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))
        HairlineDivider()
        Spacer(modifier = Modifier.height(20.dp))

        // 5. Real Acoustic Melodic Main Alarm Sounds + Local Audio Picker
        Text(
            text = "KADEMELİ AKUSTİK ALARM SESİ (75 SN ARTIŞ)",
            style = type.techLabel,
            color = colors.textTertiary,
        )
        Spacer(modifier = Modifier.height(10.dp))
        SoundProfile.entries.forEach { profile ->
            val selected = schedule.soundProfile == profile
            val subtitleText = if (profile == SoundProfile.CUSTOM_LOCAL && !schedule.customSoundTitle.isNullOrBlank()) {
                schedule.customSoundTitle
            } else {
                profile.subtitle
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectSound(profile)
                    }
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = AppIcons.SoundWave,
                        contentDescription = null,
                        tint = if (selected) colors.amberAccent else colors.textTertiary,
                        modifier = Modifier.size(18.dp),
                    )
                    Column {
                        Text(
                            text = profile.label,
                            style = type.body.copy(fontWeight = FontWeight.Medium),
                            color = if (selected) colors.textPrimary else colors.textSecondary,
                        )
                        Text(
                            text = subtitleText,
                            style = type.numericCaption,
                            color = colors.textTertiary,
                        )
                    }
                }
                if (selected) {
                    Icon(
                        imageVector = AppIcons.Check,
                        contentDescription = null,
                        tint = colors.amberAccent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        HairlineDivider()
        Spacer(modifier = Modifier.height(16.dp))

        // 5. Progressive Vibration Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "Kademeli Titreşim",
                    style = type.body.copy(fontWeight = FontWeight.Medium),
                    color = colors.textPrimary,
                )
                Text(
                    text = "Ses artışıyla uyumlu hafif dokunsal titreşim",
                    style = type.numericCaption,
                    color = colors.textSecondary,
                )
            }
            BedsideSwitch(
                checked = schedule.progressiveVibration,
                onCheckedChange = onToggleVibration,
            )
        }
    }
}

private fun resolveFileName(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
    }.getOrNull()
}
