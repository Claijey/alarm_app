package com.aaalarm.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.aaalarm.MainActivity
import com.aaalarm.R
import com.aaalarm.model.formatClockTime
import com.aaalarm.ui.dawn.DawnAlarmActivity
import com.aaalarm.ui.dawn.WakeUpCheckActivity

object AlarmNotificationHelper {

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            AlarmConstants.CHANNEL_ALARM_ID,
            "Aktif Alarm ve Şafak",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Kilit ekranında tam ekran şafak simülasyonu, ön-uyandırma ve görev bildirimleri"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun buildFullScreenIntent(
        context: Context,
        session: ActiveAlarmSession,
    ): Intent {
        val targetClass = when (session.phase) {
            ActiveAlarmPhase.WAKE_UP_CHECK -> WakeUpCheckActivity::class.java
            ActiveAlarmPhase.PRE_WAKE_AUDIO_ONLY -> MainActivity::class.java
            ActiveAlarmPhase.DAWN, ActiveAlarmPhase.RINGING -> DawnAlarmActivity::class.java
        }
        return Intent(context, targetClass).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_NO_USER_ACTION
            putExtra(AlarmConstants.EXTRA_ALARM_ID, session.alarmId)
            putExtra(AlarmConstants.EXTRA_WAKE_MINUTES, session.wakeMinutes)
            putExtra(AlarmConstants.EXTRA_DAWN_START_MILLIS, session.dawnStartMillis)
            putExtra(AlarmConstants.EXTRA_ALARM_TRIGGER_MILLIS, session.alarmTriggerMillis)
        }
    }

    fun buildActiveAlarmNotification(
        context: Context,
        session: ActiveAlarmSession,
    ): Notification {
        ensureChannels(context)

        val fullScreenIntent = buildFullScreenIntent(context, session)
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            if (session.phase == ActiveAlarmPhase.WAKE_UP_CHECK) 9005 else 9001,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = when (session.phase) {
            ActiveAlarmPhase.DAWN -> "Şafak Simülasyonu · ${formatClockTime(session.wakeMinutes)}"
            ActiveAlarmPhase.PRE_WAKE_AUDIO_ONLY -> "Ön-Uyandırma · ${formatClockTime(session.wakeMinutes)}"
            ActiveAlarmPhase.RINGING -> "Uyanma Zamanı · ${formatClockTime(session.wakeMinutes)}"
            ActiveAlarmPhase.WAKE_UP_CHECK -> "Uyanıklık Kontrolü"
        }

        val subtitle = when (session.phase) {
            ActiveAlarmPhase.DAWN -> if (session.preWakeNatureActive) {
                "Işık ve ${session.preWakeNatureSound.label} yavaşça yükseliyor"
            } else {
                "Ekran yavaşça aydınlanıyor"
            }
            ActiveAlarmPhase.PRE_WAKE_AUDIO_ONLY -> "${session.preWakeNatureSound.label} hafifçe yükseliyor"
            ActiveAlarmPhase.RINGING -> if (session.requiresMissionToDismiss) {
                "Kapatmak için ${session.missionType.label} görevini tamamlayın"
            } else {
                "${session.soundProfile.label} · Kademeli ses artıyor"
            }
            ActiveAlarmPhase.WAKE_UP_CHECK -> "30 sn içinde Ayaktayım onayı verin"
        }

        val builder = NotificationCompat.Builder(context, AlarmConstants.CHANNEL_ALARM_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setWhen(System.currentTimeMillis())
            .setOngoing(true)
            .setAutoCancel(false)
            .setDefaults(0)
            .setContentIntent(fullScreenPendingIntent)

        // Wake the locked display via high-priority FullScreenIntent for Dawn, Ringing, and WakeUpCheck
        if (session.phase != ActiveAlarmPhase.PRE_WAKE_AUDIO_ONLY) {
            builder.setFullScreenIntent(fullScreenPendingIntent, true)
        }

        when (session.phase) {
            ActiveAlarmPhase.WAKE_UP_CHECK -> {
                val confirmPending = PendingIntent.getService(
                    context,
                    9006,
                    Intent(context, AlarmForegroundService::class.java).apply {
                        action = AlarmConstants.ACTION_CONFIRM_AWAKE
                        putExtra(AlarmConstants.EXTRA_ALARM_ID, session.alarmId)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                builder.addAction(0, "Ayaktayım", confirmPending)
            }

            ActiveAlarmPhase.DAWN, ActiveAlarmPhase.PRE_WAKE_AUDIO_ONLY -> {
                val dismissPending = PendingIntent.getService(
                    context,
                    9002,
                    Intent(context, AlarmForegroundService::class.java).apply {
                        action = AlarmConstants.ACTION_DISMISS
                        putExtra(AlarmConstants.EXTRA_ALARM_ID, session.alarmId)
                        putExtra(AlarmConstants.EXTRA_SKIP_WAKE_UP_CHECK, true)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                builder.addAction(
                    0,
                    if (session.phase == ActiveAlarmPhase.DAWN) "Şafağı Kapat" else "Ön-Uyandırmayı Kapat",
                    dismissPending,
                )
            }

            ActiveAlarmPhase.RINGING -> {
                if (session.allowSnooze) {
                    val snoozePending = PendingIntent.getService(
                        context,
                        9003,
                        Intent(context, AlarmForegroundService::class.java).apply {
                            action = AlarmConstants.ACTION_SNOOZE
                            putExtra(AlarmConstants.EXTRA_ALARM_ID, session.alarmId)
                            putExtra(AlarmConstants.EXTRA_WAKE_MINUTES, session.wakeMinutes)
                            putExtra(AlarmConstants.EXTRA_SOUND_PROFILE, session.soundProfile.name)
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    builder.addAction(0, "Ertele (5 dk)", snoozePending)
                }
                if (!session.requiresMissionToDismiss) {
                    val dismissPending = PendingIntent.getService(
                        context,
                        9002,
                        Intent(context, AlarmForegroundService::class.java).apply {
                            action = AlarmConstants.ACTION_DISMISS
                            putExtra(AlarmConstants.EXTRA_ALARM_ID, session.alarmId)
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    builder.addAction(0, "Kapat", dismissPending)
                }
            }
        }

        return builder.build()
    }
}
