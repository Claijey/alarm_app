package com.aaalarm.ui.permissions

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

@Immutable
data class PermissionAudit(
    val exactAlarmGranted: Boolean,
    val notificationsGranted: Boolean,
    val fullScreenIntentGranted: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val isXiaomiDevice: Boolean,
) {
    val grantedCount: Int
        get() = listOf(
            exactAlarmGranted,
            notificationsGranted,
            fullScreenIntentGranted,
            batteryOptimizationIgnored,
        ).count { it }

    val totalCount: Int = 4

    val allCoreGranted: Boolean
        get() = grantedCount == totalCount
}

object PermissionHelper {

    fun audit(context: Context): PermissionAudit {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager

        val exactAlarm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        val notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED &&
                NotificationManagerCompat.from(context).areNotificationsEnabled()
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }

        val fullScreen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            notificationManager.canUseFullScreenIntent()
        } else {
            true
        }

        val batteryIgnored = powerManager.isIgnoringBatteryOptimizations(context.packageName)

        val manufacturer = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        val isXiaomi = manufacturer.contains("xiaomi") ||
            manufacturer.contains("redmi") ||
            manufacturer.contains("poco")

        return PermissionAudit(
            exactAlarmGranted = exactAlarm,
            notificationsGranted = notifications,
            fullScreenIntentGranted = fullScreen,
            batteryOptimizationIgnored = batteryIgnored,
            isXiaomiDevice = isXiaomi,
        )
    }

    fun openExactAlarmSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            appDetailsIntent(context)
        }
        launchSafely(context, intent)
    }

    fun openNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        launchSafely(context, intent)
    }

    fun openFullScreenIntentSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            openNotificationSettingsIntent(context)
        }
        launchSafely(context, intent)
    }

    @SuppressLint("BatteryLife")
    fun openBatteryOptimizationSettings(context: Context) {
        val directRequest = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        val launched = runCatching {
            directRequest.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(directRequest)
            true
        }.getOrDefault(false)

        if (!launched) {
            launchSafely(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    /**
     * Opens MIUI / HyperOS permission editor (Show on Lock Screen & Background Autostart)
     * with automatic fallback to standard App Details settings.
     */
    fun openXiaomiLockscreenAndAutostart(context: Context) {
        val miuiPermEditor = Intent("miui.intent.action.APP_PERM_EDITOR").apply {
            setClassName(
                "com.miui.securitycenter",
                "com.miui.permcenter.permissions.PermissionsEditorActivity",
            )
            putExtra("extra_pkgname", context.packageName)
        }
        val miuiAutostart = Intent().apply {
            component = ComponentName(
                "com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity",
            )
        }

        val openedEditor = runCatching {
            miuiPermEditor.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(miuiPermEditor)
            true
        }.getOrDefault(false)

        if (!openedEditor) {
            val openedAutostart = runCatching {
                miuiAutostart.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(miuiAutostart)
                true
            }.getOrDefault(false)

            if (!openedAutostart) {
                launchSafely(context, appDetailsIntent(context))
            }
        }
    }

    private fun openNotificationSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }

    private fun appDetailsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }

    private fun launchSafely(context: Context, intent: Intent) {
        runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }.onFailure {
            runCatching {
                val fallback = appDetailsIntent(context).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
            }
        }
    }
}
