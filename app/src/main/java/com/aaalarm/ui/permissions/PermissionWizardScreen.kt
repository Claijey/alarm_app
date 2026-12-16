package com.aaalarm.ui.permissions

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.aaalarm.ui.components.AppIcons
import com.aaalarm.ui.components.BedsideCard
import com.aaalarm.ui.components.HairlineDivider
import com.aaalarm.ui.theme.AAALarmTheme

/**
 * Calm, obsidian-styled Permission & Battery Onboarding Wizard.
 * Verifies exact alarm, notification, full-screen lockscreen intent, and battery optimization
 * (including Xiaomi/HyperOS autostart & lockscreen visibility).
 */
@Composable
fun PermissionWizardScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = AAALarmTheme.colors
    val spacing = AAALarmTheme.spacing
    val type = AAALarmTheme.type

    var audit by remember { mutableStateOf(PermissionHelper.audit(context)) }

    // Re-check all permissions immediately when returning from Android Settings
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        audit = PermissionHelper.audit(context)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        audit = PermissionHelper.audit(context)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.screenHorizontal)
            .padding(top = 24.dp, bottom = 28.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = AppIcons.Shield,
                    contentDescription = null,
                    tint = colors.amberAccent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "İZİN & PİL SİHİRBAZI",
                    style = type.techLabel,
                    color = colors.amberAccent,
                )
            }

            Text(
                text = "${audit.grantedCount} / ${audit.totalCount} HAZIR",
                style = type.techLabelNumeric,
                color = if (audit.allCoreGranted) colors.amberAccent else colors.textSecondary,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Kesintisiz şafak ve alarm için sistem izinleri",
            style = type.title.copy(fontSize = 22.sp, lineHeight = 29.sp),
            color = colors.textPrimary,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Android'in Doze Modu ve pil kısıtlamalarının ekran kilitliyken alarmınızı susturmaması için aşağıdaki adımları onaylayın.",
            style = type.body,
            color = colors.textSecondary,
        )

        Spacer(modifier = Modifier.height(spacing.sectionGap))

        // Single clean flat card housing the 4 permission steps separated by hairlines (NO nested cards)
        BedsideCard(contentPadding = 20.dp) {
            PermissionStepRow(
                icon = AppIcons.BedsideClock,
                title = "Kesin Alarm İzni",
                description = "Doze modunda bile saniyesi saniyesine tetiklenir.",
                isGranted = audit.exactAlarmGranted,
                actionLabel = "Ayarla",
                onAction = { PermissionHelper.openExactAlarmSettings(context) },
            )

            Spacer(modifier = Modifier.height(16.dp))
            HairlineDivider()
            Spacer(modifier = Modifier.height(16.dp))

            PermissionStepRow(
                icon = AppIcons.Bell,
                title = "Bildirim İzni",
                description = "Aktif alarm ve şafak servisinin kesintisiz çalışması için.",
                isGranted = audit.notificationsGranted,
                actionLabel = "İzin Ver",
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        PermissionHelper.openNotificationSettings(context)
                    }
                },
            )

            Spacer(modifier = Modifier.height(16.dp))
            HairlineDivider()
            Spacer(modifier = Modifier.height(16.dp))

            PermissionStepRow(
                icon = AppIcons.Sun,
                title = "Kilit Ekranında Tam Ekran",
                description = "Şafak simülasyonunun ekran kilitliyken açılmasını sağlar.",
                isGranted = audit.fullScreenIntentGranted,
                actionLabel = "Ayarla",
                onAction = { PermissionHelper.openFullScreenIntentSettings(context) },
            )

            Spacer(modifier = Modifier.height(16.dp))
            HairlineDivider()
            Spacer(modifier = Modifier.height(16.dp))

            PermissionStepRow(
                icon = AppIcons.Battery,
                title = "Pil Optimizasyonunu Kapat",
                description = "Sistemin gece arka planda uygulamayı kapatmasını önler.",
                isGranted = audit.batteryOptimizationIgnored,
                actionLabel = "Kapat",
                onAction = { PermissionHelper.openBatteryOptimizationSettings(context) },
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Xiaomi / MIUI / HyperOS Lockscreen & Background Pop-Up Reminder Card
        BedsideCard(
            onClick = { PermissionHelper.openXiaomiLockscreenAndAutostart(context) },
            contentPadding = 18.dp,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (audit.isXiaomiDevice) {
                            "XIAOMI / HYPEROS ZORUNLU KİLİT EKRANI İZİNLERİ"
                        } else {
                            "XIAOMI / MIUI / ÜRETİCİ KİLİT EKRANI İZİNLERİ"
                        },
                        style = type.techLabel,
                        color = colors.amberAccent,
                    )
                    Text(
                        text = "Xiaomi cihazlarda bu iki izin kapalıyken tam ekran şafak (FullScreenIntent) engellenir:",
                        style = type.numericCaption,
                        color = colors.textSecondary,
                    )
                    Text(
                        text = "• Kilit ekranında göster\n• Arka planda çalışırken açılır pencereleri göster\n• Otomatik Başlatma (Autostart)",
                        style = type.numericCaption.copy(fontWeight = FontWeight.Medium),
                        color = colors.textPrimary,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Icon(
                    imageVector = AppIcons.ChevronRight,
                    contentDescription = "Xiaomi izin ayarlarını aç",
                    tint = colors.amberAccent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(spacing.sectionGap))

        Button(
            onClick = onFinished,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (audit.allCoreGranted) colors.amberAccent else colors.surface,
                contentColor = if (audit.allCoreGranted) colors.background else colors.textPrimary,
            ),
            border = if (audit.allCoreGranted) null else BorderStroke(1.dp, colors.surfaceBorder),
            elevation = ButtonDefaults.buttonElevation(
                defaultElevation = 0.dp,
                pressedElevation = 0.dp,
                focusedElevation = 0.dp,
                hoveredElevation = 0.dp,
            ),
        ) {
            Text(
                text = if (audit.allCoreGranted) "Kurulumu Tamamla" else "Şimdilik Devam Et",
                style = type.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
            )
        }
    }
}

@Composable
private fun PermissionStepRow(
    icon: ImageVector,
    title: String,
    description: String,
    isGranted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
) {
    val colors = AAALarmTheme.colors
    val type = AAALarmTheme.type

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isGranted) colors.amberAccent else colors.textSecondary,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    style = type.body.copy(fontWeight = FontWeight.Medium),
                    color = colors.textPrimary,
                )
                Text(
                    text = description,
                    style = type.numericCaption,
                    color = colors.textSecondary,
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        if (isGranted) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(100.dp))
                    .background(colors.amberAccent.copy(alpha = 0.14f))
                    .border(1.dp, colors.amberAccent.copy(alpha = 0.5f), RoundedCornerShape(100.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = AppIcons.Check,
                    contentDescription = "Onaylandı",
                    tint = colors.amberAccent,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = "AÇIK",
                    style = type.techLabel,
                    color = colors.amberAccent,
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(100.dp))
                    .background(colors.background)
                    .border(1.dp, colors.surfaceBorder, RoundedCornerShape(100.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                Text(
                    text = actionLabel.uppercase(),
                    style = type.techLabel,
                    color = colors.textPrimary,
                )
            }
        }
    }
}
