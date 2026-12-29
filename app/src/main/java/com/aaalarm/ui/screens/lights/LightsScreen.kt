package com.aaalarm.ui.screens.lights

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aaalarm.light.LightSchedule
import com.aaalarm.light.LightTaskAction
import com.aaalarm.light.YeelightBulb
import com.aaalarm.light.YeelightDiscoveryRecord
import com.aaalarm.light.YeelightProtocol
import com.aaalarm.model.Weekday
import com.aaalarm.model.formatClockTime
import com.aaalarm.model.formatRepeatDays
import com.aaalarm.model.normalizeMinutes
import com.aaalarm.ui.components.AmbientGlowBackdrop
import com.aaalarm.ui.components.AppIcons
import com.aaalarm.ui.components.BedsideCard
import com.aaalarm.ui.components.BedsideSwitch
import com.aaalarm.ui.components.HairlineDivider
import com.aaalarm.ui.theme.AAALarmTheme
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private data class QuickScenePreset(
    val label: String,
    val brightness: Int,
    val colorTemp: Int,
)

private data class CalmColorPreset(
    val label: String,
    val rgbInt: Int,
    val swatch: Color,
)

private val QuickScenes = listOf(
    QuickScenePreset("Gece", 15, 2000),
    QuickScenePreset("Sıcak", 65, 2700),
    QuickScenePreset("Gün", 100, 4500),
    QuickScenePreset("Odak", 100, 6000),
)

private val CalmColorPresets = listOf(
    CalmColorPreset("Kehribar", 0xFF8C2B, Color(0xFFE89A48)),
    CalmColorPreset("Şafak", 0xFFB86C, Color(0xFFF5C17D)),
    CalmColorPreset("Sıcak", 0xFFE3B3, Color(0xFFF2DEC0)),
    CalmColorPreset("Mercan", 0xFF6B4A, Color(0xFFD9735B)),
    CalmColorPreset("Gece", 0x4E6E9E, Color(0xFF6B7FA3)),
)

private val TransitionChoices = listOf(0, 1, 5, 10, 15, 20, 30)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LightsScreen(
    modifier: Modifier = Modifier,
    viewModel: LightsViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = AAALarmTheme.colors
    val spacing = AAALarmTheme.spacing
    val type = AAALarmTheme.type
    val haptic = LocalHapticFeedback.current

    val ambientPhase = remember {
        com.aaalarm.ui.components.resolveCircadianPhase(LocalTime.now().hour)
    }

    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        viewModel.refreshAllBulbs(autoRediscover = false)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        AmbientGlowBackdrop(
            phase = ambientPhase,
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
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "IŞIKLAR",
                        style = type.techLabel,
                        color = colors.textTertiary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Yeelight LAN",
                        style = type.clockCompact.copy(fontWeight = FontWeight.Normal),
                        color = colors.textPrimary,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    RoundIconAction(
                        icon = AppIcons.Refresh,
                        contentDescription = "Durumları yenile",
                        isBusy = state.isRefreshing,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.refreshAllBulbs(autoRediscover = true)
                        },
                    )
                    RoundIconAction(
                        icon = AppIcons.Plus,
                        contentDescription = "Ampul eşleştir",
                        accent = true,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.openPairingSheet()
                        },
                    )
                }
            }

            state.statusBanner?.takeIf { it.isNotBlank() }?.let { banner ->
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.surfaceBorder, RoundedCornerShape(12.dp))
                        .clickable { viewModel.clearBanner() }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = banner,
                        style = type.numericCaption,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = "Kapat",
                        tint = colors.textTertiary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(spacing.sectionGap))

            // Master Control Card
            BedsideCard(contentPadding = 20.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ODA KONTROLÜ",
                            style = type.techLabel,
                            color = colors.textTertiary,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${state.activeBulbCount} / ${state.bulbs.size} Açık",
                            style = type.clockCompact,
                            color = colors.textPrimary,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${state.onlineBulbCount} çevrimiçi · TCP 55443",
                            style = type.numericCaption,
                            color = colors.textSecondary,
                        )
                    }
                    BedsideSwitch(
                        checked = state.activeBulbCount > 0,
                        onCheckedChange = { on -> viewModel.setAllPower(on) },
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))
                HairlineDivider()
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QuickScenes.forEach { preset ->
                        SceneChip(
                            label = preset.label,
                            sublabel = "${preset.brightness}% · ${preset.colorTemp}K",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.applyQuickScene(preset.label, preset.brightness, preset.colorTemp)
                            },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(spacing.sectionGap))

            // Paired Bulbs Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "EŞLİ AMPULLER (${state.bulbs.size})",
                    style = type.techLabelNumeric,
                    color = colors.textTertiary,
                )
                Text(
                    text = "Eşleştir",
                    style = type.numericCaption.copy(fontWeight = FontWeight.Medium),
                    color = colors.amberAccent,
                    modifier = Modifier.clickable { viewModel.openPairingSheet() },
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (state.bulbs.isEmpty()) {
                BedsideCard(onClick = { viewModel.openPairingSheet() }, contentPadding = 20.dp) {
                    Text(
                        text = "Henüz eşli ampul yok",
                        style = type.title,
                        color = colors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Ağdaki Yeelight ampullerini SSDP veya manuel IP ile eşleştirmek için dokunun.",
                        style = type.body,
                        color = colors.textSecondary,
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    state.bulbs.forEach { bulb ->
                        val live = state.statuses[bulb.id] ?: BulbLiveStatus()
                        BulbCard(
                            bulb = bulb,
                            status = live,
                            onToggle = { on -> viewModel.setBulbPower(bulb, on) },
                            onClick = { viewModel.openBulbControl(bulb) },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(spacing.sectionGap))

            // Scheduled Bulb Tasks Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "ZAMANLANMIŞ GÖREVLER (${state.schedules.size})",
                    style = type.techLabelNumeric,
                    color = colors.textTertiary,
                )
                Text(
                    text = "+ Görev Ekle",
                    style = type.numericCaption.copy(fontWeight = FontWeight.Medium),
                    color = colors.amberAccent,
                    modifier = Modifier.clickable { viewModel.openNewScheduleSheet() },
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (state.schedules.isEmpty()) {
                BedsideCard(onClick = { viewModel.openNewScheduleSheet() }, contentPadding = 20.dp) {
                    Text(
                        text = "Planlı ışık görevi yok",
                        style = type.body.copy(fontWeight = FontWeight.Medium),
                        color = colors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Sabah şafak rampası, gece kısma veya otomatik aç/kapa görevi ekleyin.",
                        style = type.numericCaption,
                        color = colors.textSecondary,
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    state.schedules.forEach { schedule ->
                        ScheduleCard(
                            schedule = schedule,
                            allBulbs = state.bulbs,
                            isRunningNow = state.runningScheduleId == schedule.id,
                            onToggle = { enabled -> viewModel.toggleScheduleEnabled(schedule, enabled) },
                            onClick = { viewModel.openEditScheduleSheet(schedule) },
                        )
                    }
                }
            }
        }
    }

    // Pairing Modal Bottom Sheet
    if (state.showPairingSheet) {
        ModalBottomSheet(
            onDismissRequest = { viewModel.closePairingSheet() },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surface,
            contentColor = colors.textPrimary,
        ) {
            PairingSheetContent(
                state = state,
                onScanSsdp = { viewModel.scanSsdp() },
                onScanSubnet = { viewModel.scanSubnetFallback() },
                onPairDiscovered = { rec -> viewModel.pairDiscoveredBulb(rec) },
                onPairManual = { ip, port, name -> viewModel.pairManualIp(ip, port, name) },
                onRestoreDefaults = { viewModel.restoreDefaultBulbs() },
                onClose = { viewModel.closePairingSheet() },
            )
        }
    }

    // Per-Bulb Control Modal Bottom Sheet
    val controlBulb = state.activeControlBulb
    if (controlBulb != null) {
        ModalBottomSheet(
            onDismissRequest = { viewModel.closeBulbControl() },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surface,
            contentColor = colors.textPrimary,
        ) {
            BulbControlSheetContent(
                bulb = controlBulb,
                status = state.statuses[controlBulb.id] ?: BulbLiveStatus(),
                onTogglePower = { on -> viewModel.setBulbPower(controlBulb, on) },
                onSetBrightness = { b -> viewModel.setBulbBrightness(controlBulb, b) },
                onSetColorTemp = { ct -> viewModel.setBulbColorTemp(controlBulb, ct) },
                onSetRgb = { rgb, label -> viewModel.setBulbRgb(controlBulb, rgb, label) },
                onRename = { name -> viewModel.renameBulb(controlBulb.id, name) },
                onPing = { viewModel.refreshSingleBulb(controlBulb) },
                onRemove = { viewModel.removeBulb(controlBulb.id) },
            )
        }
    }

    // Scheduled Task Add/Edit Modal Bottom Sheet
    val editingSchedule = state.editingSchedule
    if (state.showScheduleSheet && editingSchedule != null) {
        ModalBottomSheet(
            onDismissRequest = { viewModel.closeScheduleSheet() },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surface,
            contentColor = colors.textPrimary,
        ) {
            ScheduleEditorSheetContent(
                initial = editingSchedule,
                allBulbs = state.bulbs,
                onSave = { updated -> viewModel.saveSchedule(updated) },
                onRunNow = { updated -> viewModel.runScheduleNow(updated) },
                onDelete = { id -> viewModel.deleteSchedule(id) },
            )
        }
    }
}

@Composable
private fun BulbCard(
    bulb: YeelightBulb,
    status: BulbLiveStatus,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val colors = AAALarmTheme.colors
    val type = AAALarmTheme.type
    val isOn = status.state?.powerOn == true
    val iconTint by animateColorAsState(
        targetValue = when {
            isOn -> colors.amberAccent
            status.online -> colors.textSecondary
            else -> colors.textTertiary
        },
        animationSpec = tween(220),
        label = "bulbTint",
    )

    BedsideCard(onClick = onClick, contentPadding = 18.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (isOn) colors.amberAccent.copy(alpha = 0.14f) else colors.background,
                        )
                        .border(
                            width = 1.dp,
                            color = if (isOn) colors.amberAccent.copy(alpha = 0.5f) else colors.surfaceBorder,
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (status.checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 1.5.dp,
                            color = colors.amberAccent,
                        )
                    } else {
                        Icon(
                            imageVector = AppIcons.LightBulb,
                            contentDescription = bulb.ad,
                            tint = iconTint,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = bulb.ad,
                        style = type.body.copy(fontWeight = FontWeight.Medium),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val detailLine = when {
                        status.checking && status.state == null -> "${bulb.ip} · bağlanıyor"
                        status.online && status.state != null -> {
                            val latency = status.latencyMs?.let { " · ${it} ms" }.orEmpty()
                            "${status.state.brightness}% · ${status.state.colorTemp}K$latency"
                        }
                        status.online -> "${bulb.ip} · çevrimiçi"
                        else -> "${bulb.ip} · çevrimdışı"
                    }
                    Text(
                        text = detailLine,
                        style = type.numericCaption,
                        color = if (status.online) colors.textSecondary else colors.textTertiary,
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            BedsideSwitch(
                checked = isOn,
                onCheckedChange = onToggle,
            )
        }
    }
}

@Composable
private fun ScheduleCard(
    schedule: LightSchedule,
    allBulbs: List<YeelightBulb>,
    isRunningNow: Boolean,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val colors = AAALarmTheme.colors
    val type = AAALarmTheme.type
    val lastRunLabel = remember(schedule.lastRunAtMillis, schedule.lastRunStatus) {
        if (schedule.lastRunAtMillis > 0L && schedule.lastRunStatus.isNotBlank()) {
            val formatted = Instant.ofEpochMilli(schedule.lastRunAtMillis)
                .atZone(ZoneId.systemDefault())
                .toLocalTime()
                .format(DateTimeFormatter.ofPattern("HH:mm"))
            " · Son: $formatted (${schedule.lastRunStatus})"
        } else {
            ""
        }
    }

    BedsideCard(onClick = onClick, contentPadding = 18.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = formatClockTime(schedule.timeMinutes),
                        style = type.clockCompact,
                        color = if (schedule.isEnabled) colors.textPrimary else colors.textSecondary,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = schedule.action.label.uppercase(),
                        style = type.techLabel,
                        color = if (schedule.isEnabled) colors.amberAccent else colors.textTertiary,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = schedule.label,
                    style = type.body.copy(fontWeight = FontWeight.Medium),
                    color = colors.textPrimary,
                )
                Spacer(modifier = Modifier.height(2.dp))
                val repeatText = if (schedule.repeatDays.isEmpty()) "Tek sefer" else formatRepeatDays(schedule.repeatDays)
                Text(
                    text = "${schedule.formatTargetSummary(allBulbs)} · $repeatText$lastRunLabel",
                    style = type.numericCaption,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (isRunningNow) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Çalıştırılıyor...",
                        style = type.numericCaption,
                        color = colors.amberAccent,
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            BedsideSwitch(
                checked = schedule.isEnabled,
                onCheckedChange = onToggle,
            )
        }
    }
}

@Composable
private fun PairingSheetContent(
    state: LightsUiState,
    onScanSsdp: () -> Unit,
    onScanSubnet: () -> Unit,
    onPairDiscovered: (YeelightDiscoveryRecord) -> Unit,
    onPairManual: (String, String, String) -> Unit,
    onRestoreDefaults: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = AAALarmTheme.colors
    val type = AAALarmTheme.type
    var manualIp by remember { mutableStateOf("") }
    var manualPort by remember { mutableStateOf(YeelightProtocol.DEFAULT_PORT.toString()) }
    var manualName by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(bottom = 28.dp),
    ) {
        Text(text = "AĞDA KEŞİF VE EŞLEŞTİRME", style = type.techLabel, color = colors.textTertiary)
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = "Ampul Eşleştir", style = type.title, color = colors.textPrimary)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Aynı Wi-Fi ağında LAN Kontrolü açık Yeelight ampulleri SSDP veya TCP 55443 taramasıyla bulabilirsiniz.",
            style = type.numericCaption,
            color = colors.textSecondary,
        )

        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SheetActionButton(
                label = if (state.isScanning) "Taranıyor..." else "SSDP Tara",
                accent = true,
                enabled = !state.isScanning && !state.isSubnetScanning,
                modifier = Modifier.weight(1f),
                onClick = onScanSsdp,
            )
            SheetActionButton(
                label = if (state.isSubnetScanning) "Taranıyor..." else "/24 TCP Tara",
                accent = false,
                enabled = !state.isScanning && !state.isSubnetScanning,
                modifier = Modifier.weight(1f),
                onClick = onScanSubnet,
            )
        }

        if (state.discoveredItems.isNotEmpty()) {
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "BULUNAN CİHAZLAR (${state.discoveredItems.size})",
                style = type.techLabelNumeric,
                color = colors.textTertiary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            state.discoveredItems.forEach { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.pairedName ?: "${item.record.ip}:${item.record.port}",
                            style = type.body.copy(fontWeight = FontWeight.Medium),
                            color = colors.textPrimary,
                        )
                        Text(
                            text = "${item.record.ip} · ${item.record.model.ifEmpty { "yeelight" }} · ${item.record.id.takeLast(8)}",
                            style = type.numericCaption,
                            color = colors.textSecondary,
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    if (item.alreadyPaired) {
                        Text(
                            text = "EŞLİ",
                            style = type.techLabel,
                            color = colors.nightBlue,
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.amberAccent.copy(alpha = 0.16f))
                                .border(1.dp, colors.amberAccent, RoundedCornerShape(10.dp))
                                .clickable { onPairDiscovered(item.record) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = "Eşleştir",
                                style = type.numericCaption.copy(fontWeight = FontWeight.Medium),
                                color = colors.amberAccent,
                            )
                        }
                    }
                }
                HairlineDivider()
            }
        }

        Spacer(modifier = Modifier.height(22.dp))
        Text(text = "MANUEL IP İLE EKLE", style = type.techLabel, color = colors.textTertiary)
        Spacer(modifier = Modifier.height(10.dp))
        BedsideTextField(
            value = manualName,
            onValueChange = { manualName = it },
            label = "Ampul adı (ör. Salon)",
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BedsideTextField(
                value = manualIp,
                onValueChange = { manualIp = it },
                label = "IP adresi (192.168.0.x)",
                modifier = Modifier.weight(2f),
            )
            BedsideTextField(
                value = manualPort,
                onValueChange = { manualPort = it },
                label = "Port",
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        SheetActionButton(
            label = if (state.isManualPairing) "Bağlanıyor..." else "Bağlan ve Eşleştir",
            accent = true,
            enabled = !state.isManualPairing,
            modifier = Modifier.fillMaxWidth(),
            onClick = { onPairManual(manualIp, manualPort, manualName) },
        )

        Spacer(modifier = Modifier.height(18.dp))
        HairlineDivider()
        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Varsayılan 3 ampulü yükle",
                style = type.numericCaption.copy(fontWeight = FontWeight.Medium),
                color = colors.nightBlue,
                modifier = Modifier.clickable { onRestoreDefaults() },
            )
            Text(
                text = "Kapat",
                style = type.numericCaption.copy(fontWeight = FontWeight.Medium),
                color = colors.textSecondary,
                modifier = Modifier.clickable { onClose() },
            )
        }
    }
}

@Composable
private fun BulbControlSheetContent(
    bulb: YeelightBulb,
    status: BulbLiveStatus,
    onTogglePower: (Boolean) -> Unit,
    onSetBrightness: (Int) -> Unit,
    onSetColorTemp: (Int) -> Unit,
    onSetRgb: (Int, String) -> Unit,
    onRename: (String) -> Unit,
    onPing: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = AAALarmTheme.colors
    val type = AAALarmTheme.type
    val haptic = LocalHapticFeedback.current

    var nameDraft by remember(bulb.id, bulb.ad) { mutableStateOf(bulb.ad) }
    var brightnessDraft by remember(bulb.id, status.state?.brightness) {
        mutableFloatStateOf((status.state?.brightness ?: 100).toFloat())
    }
    var ctDraft by remember(bulb.id, status.state?.colorTemp) {
        mutableFloatStateOf((status.state?.colorTemp ?: 4000).toFloat())
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(bottom = 28.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "AMPUL KONTROLÜ", style = type.techLabel, color = colors.textTertiary)
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = bulb.ad, style = type.title, color = colors.textPrimary)
            }
            BedsideSwitch(
                checked = status.state?.powerOn == true,
                onCheckedChange = onTogglePower,
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Brightness slider
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = "PARLAKLIK", style = type.techLabel, color = colors.textTertiary)
            Text(
                text = "${brightnessDraft.roundToInt()}%",
                style = type.numericBody,
                color = colors.amberAccent,
            )
        }
        Slider(
            value = brightnessDraft,
            onValueChange = { brightnessDraft = it },
            onValueChangeFinished = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSetBrightness(brightnessDraft.roundToInt())
            },
            valueRange = 1f..100f,
            colors = SliderDefaults.colors(
                thumbColor = colors.amberAccent,
                activeTrackColor = colors.amberAccent,
                inactiveTrackColor = colors.surfaceBorder,
            ),
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Color temperature slider
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = "RENK SICAKLIĞI", style = type.techLabel, color = colors.textTertiary)
            Text(
                text = "${ctDraft.roundToInt()}K",
                style = type.numericBody,
                color = colors.textPrimary,
            )
        }
        Slider(
            value = ctDraft,
            onValueChange = { ctDraft = it },
            onValueChangeFinished = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSetColorTemp(ctDraft.roundToInt())
            },
            valueRange = 1700f..6500f,
            colors = SliderDefaults.colors(
                thumbColor = colors.textPrimary,
                activeTrackColor = colors.amberDeep,
                inactiveTrackColor = colors.surfaceBorder,
            ),
        )

        Spacer(modifier = Modifier.height(14.dp))
        Text(text = "TON ÖN AYARLARI", style = type.techLabel, color = colors.textTertiary)
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CalmColorPresets.forEach { preset ->
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.background)
                        .border(1.dp, colors.surfaceBorder, RoundedCornerShape(12.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSetRgb(preset.rgbInt, preset.label)
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(preset.swatch),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = preset.label,
                        style = type.numericCaption,
                        color = colors.textPrimary,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))
        HairlineDivider()
        Spacer(modifier = Modifier.height(16.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BedsideTextField(
                value = nameDraft,
                onValueChange = { nameDraft = it },
                label = "Ampul adı",
                modifier = Modifier.weight(1f),
            )
            SheetActionButton(
                label = "Kaydet",
                accent = false,
                onClick = { onRename(nameDraft) },
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "IP ${bulb.ip}:${bulb.port} · ${bulb.mac.ifEmpty { "MAC yok" }} · ${bulb.id.takeLast(8)}",
            style = type.numericCaption,
            color = colors.textTertiary,
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SheetActionButton(
                label = if (status.checking) "Kontrol..." else "Durumu Yenile",
                accent = false,
                modifier = Modifier.weight(1f),
                onClick = onPing,
            )
            SheetActionButton(
                label = "Kaldır",
                accent = false,
                destructive = true,
                modifier = Modifier.weight(1f),
                onClick = onRemove,
            )
        }
    }
}

@Composable
private fun ScheduleEditorSheetContent(
    initial: LightSchedule,
    allBulbs: List<YeelightBulb>,
    onSave: (LightSchedule) -> Unit,
    onRunNow: (LightSchedule) -> Unit,
    onDelete: (Long) -> Unit,
) {
    val colors = AAALarmTheme.colors
    val type = AAALarmTheme.type
    val haptic = LocalHapticFeedback.current

    var label by remember(initial.id) { mutableStateOf(initial.label) }
    var timeMinutes by remember(initial.id) { mutableIntStateOf(initial.timeMinutes) }
    var repeatDays by remember(initial.id) { mutableStateOf(initial.repeatDays) }
    var targetBulbIds by remember(initial.id) { mutableStateOf(initial.targetBulbIds) }
    var action by remember(initial.id) { mutableStateOf(initial.action) }
    var brightness by remember(initial.id) { mutableFloatStateOf(initial.targetBrightness.toFloat()) }
    var colorTemp by remember(initial.id) { mutableFloatStateOf(initial.targetColorTemp.toFloat()) }
    var transitionMinutes by remember(initial.id) { mutableIntStateOf(initial.transitionMinutes) }

    val draftSchedule = initial.copy(
        label = label.trim().ifEmpty { action.label },
        timeMinutes = timeMinutes,
        repeatDays = repeatDays,
        targetBulbIds = targetBulbIds,
        action = action,
        targetBrightness = brightness.roundToInt(),
        targetColorTemp = colorTemp.roundToInt(),
        transitionMinutes = transitionMinutes,
        isEnabled = true,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(bottom = 28.dp),
    ) {
        Text(
            text = if (initial.id == 0L) "YENİ ZAMANLANMIŞ GÖREV" else "GÖREVİ DÜZENLE",
            style = type.techLabel,
            color = colors.textTertiary,
        )
        Spacer(modifier = Modifier.height(10.dp))

        // Large tnum time display + tactile steppers
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = formatClockTime(timeMinutes),
                style = type.clockDisplay,
                color = colors.textPrimary,
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            listOf(-60 to "-1 sa", -15 to "-15 dk", -1 to "-1 dk", 1 to "+1 dk", 15 to "+15 dk", 60 to "+1 sa").forEach { (delta, lbl) ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.background)
                        .border(1.dp, colors.surfaceBorder, RoundedCornerShape(10.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            timeMinutes = normalizeMinutes(timeMinutes + delta)
                        }
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                ) {
                    Text(text = lbl, style = type.numericCaption, color = colors.textSecondary)
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        BedsideTextField(
            value = label,
            onValueChange = { label = it },
            label = "Görev adı (ör. Sabah Şafak)",
        )

        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = "TEKRAR GÜNLERİ (BOŞ = TEK SEFER)",
            style = type.techLabel,
            color = colors.textTertiary,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Weekday.entries.forEach { day ->
                val selected = day in repeatDays
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (selected) colors.amberAccent.copy(alpha = 0.16f) else colors.background)
                        .border(1.dp, if (selected) colors.amberAccent else colors.surfaceBorder, CircleShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            repeatDays = if (selected) repeatDays - day else repeatDays + day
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

        Spacer(modifier = Modifier.height(18.dp))
        Text(text = "İŞLEM", style = type.techLabel, color = colors.textTertiary)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LightTaskAction.entries.forEach { option ->
                val selected = option == action
                SelectablePill(
                    text = option.label,
                    selected = selected,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        action = option
                        if (option == LightTaskAction.SUNSET_DIM && brightness > 20f) {
                            brightness = 1f
                        }
                        if (option == LightTaskAction.DAWN_RAMP && transitionMinutes == 0) {
                            transitionMinutes = 15
                        }
                    },
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = action.subtitle, style = type.numericCaption, color = colors.textSecondary)

        Spacer(modifier = Modifier.height(18.dp))
        Text(text = "HEDEF AMPULLER", style = type.techLabel, color = colors.textTertiary)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SelectablePill(
                text = "Tümü",
                selected = targetBulbIds.isEmpty(),
                onClick = { targetBulbIds = emptySet() },
            )
            allBulbs.forEach { bulb ->
                val normId = YeelightProtocol.normalizeHexId(bulb.id)
                val selected = normId in targetBulbIds
                SelectablePill(
                    text = bulb.ad,
                    selected = selected,
                    onClick = {
                        targetBulbIds = if (selected) targetBulbIds - normId else targetBulbIds + normId
                    },
                )
            }
        }

        if (action.usesColorAndBright) {
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(text = "HEDEF PARLAKLIK", style = type.techLabel, color = colors.textTertiary)
                Text(text = "${brightness.roundToInt()}%", style = type.numericBody, color = colors.amberAccent)
            }
            Slider(
                value = brightness,
                onValueChange = { brightness = it },
                valueRange = 1f..100f,
                colors = SliderDefaults.colors(
                    thumbColor = colors.amberAccent,
                    activeTrackColor = colors.amberAccent,
                    inactiveTrackColor = colors.surfaceBorder,
                ),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(text = "RENK SICAKLIĞI", style = type.techLabel, color = colors.textTertiary)
                Text(text = "${colorTemp.roundToInt()}K", style = type.numericBody, color = colors.textPrimary)
            }
            Slider(
                value = colorTemp,
                onValueChange = { colorTemp = it },
                valueRange = 1700f..6500f,
                colors = SliderDefaults.colors(
                    thumbColor = colors.textPrimary,
                    activeTrackColor = colors.amberDeep,
                    inactiveTrackColor = colors.surfaceBorder,
                ),
            )
        }

        if (action.usesTransition) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = "GEÇİŞ SÜRESİ", style = type.techLabel, color = colors.textTertiary)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TransitionChoices.forEach { mins ->
                    SelectablePill(
                        text = if (mins == 0) "Anlık" else "$mins dk",
                        selected = transitionMinutes == mins,
                        onClick = { transitionMinutes = mins },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))
        SheetActionButton(
            label = "Görevi Kaydet",
            accent = true,
            modifier = Modifier.fillMaxWidth(),
            onClick = { onSave(draftSchedule) },
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SheetActionButton(
                label = "Şimdi Çalıştır",
                accent = false,
                modifier = Modifier.weight(1f),
                onClick = { onRunNow(draftSchedule) },
            )
            if (initial.id > 0L) {
                SheetActionButton(
                    label = "Sil",
                    accent = false,
                    destructive = true,
                    modifier = Modifier.weight(1f),
                    onClick = { onDelete(initial.id) },
                )
            }
        }
    }
}

@Composable
private fun RoundIconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    accent: Boolean = false,
    isBusy: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = AAALarmTheme.colors
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(if (accent) colors.amberAccent.copy(alpha = 0.14f) else colors.surface)
            .border(
                width = 1.dp,
                color = if (accent) colors.amberAccent else colors.surfaceBorder,
                shape = CircleShape,
            )
            .clickable(enabled = !isBusy, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (isBusy) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 1.5.dp,
                color = colors.amberAccent,
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (accent) colors.amberAccent else colors.textPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SceneChip(
    label: String,
    sublabel: String,
    onClick: () -> Unit,
) {
    val colors = AAALarmTheme.colors
    val type = AAALarmTheme.type
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.background)
            .border(1.dp, colors.surfaceBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(text = label, style = type.body.copy(fontWeight = FontWeight.Medium), color = colors.textPrimary)
        Text(text = sublabel, style = type.numericCaption, color = colors.textSecondary)
    }
}

@Composable
private fun SelectablePill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = AAALarmTheme.colors
    val type = AAALarmTheme.type
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.amberAccent.copy(alpha = 0.16f) else colors.background)
            .border(1.dp, if (selected) colors.amberAccent else colors.surfaceBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            text = text,
            style = type.numericCaption.copy(fontWeight = FontWeight.Medium),
            color = if (selected) colors.amberAccent else colors.textSecondary,
        )
    }
}

@Composable
private fun SheetActionButton(
    label: String,
    accent: Boolean,
    enabled: Boolean = true,
    destructive: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = AAALarmTheme.colors
    val type = AAALarmTheme.type
    val bg = when {
        destructive -> colors.background
        accent -> colors.amberAccent
        else -> colors.background
    }
    val border = when {
        destructive -> Color(0xFF9C4B44)
        accent -> colors.amberAccent
        else -> colors.surfaceBorder
    }
    val fg = when {
        destructive -> Color(0xFFE07D75)
        accent -> colors.background
        else -> colors.textPrimary
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (enabled) bg else bg.copy(alpha = 0.45f))
            .border(1.dp, if (enabled) border else border.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = type.body.copy(fontWeight = FontWeight.Medium),
            color = if (enabled) fg else fg.copy(alpha = 0.6f),
            maxLines = 1,
        )
    }
}

@Composable
private fun BedsideTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    val colors = AAALarmTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.amberAccent,
            unfocusedBorderColor = colors.surfaceBorder,
            focusedTextColor = colors.textPrimary,
            unfocusedTextColor = colors.textPrimary,
            focusedLabelColor = colors.amberAccent,
            unfocusedLabelColor = colors.textSecondary,
            cursorColor = colors.amberAccent,
        ),
    )
}
