package com.aaalarm.sleep

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.aaalarm.MainActivity
import com.aaalarm.R

/**
 * WorkManager worker delivering a calm "Ekranı bırak ve hazırlan" wind-down notification
 * 45 minutes before the coached bedtime.
 */
class WindDownWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val bedtimeLabel = inputData.getString(KEY_BEDTIME_LABEL) ?: "23:15"
        val isGradual = inputData.getBoolean(KEY_IS_GRADUAL_SHIFT, false)

        ensureChannel(applicationContext)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return Result.success()
        }

        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            applicationContext,
            9101,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val bodyText = if (isGradual) {
            "Kademeli yatış hedefiniz $bedtimeLabel. Işıkları kısın ve uykuya geçiş için 45 dk hazırlanın."
        } else {
            "Bu gece önerilen yatış saatiniz $bedtimeLabel. Işıkları kısın ve ekranı bırakın."
        }

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_WIND_DOWN_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Ekranı bırak ve hazırlan")
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext)
                .notify(NOTIFICATION_ID_WIND_DOWN, notification)
        }
        return Result.success()
    }

    companion object {
        const val CHANNEL_WIND_DOWN_ID = "aaalarm_wind_down_v1"
        const val NOTIFICATION_ID_WIND_DOWN = 4301
        const val KEY_BEDTIME_LABEL = "bedtime_label"
        const val KEY_IS_GRADUAL_SHIFT = "is_gradual_shift"

        fun ensureChannel(context: Context) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_WIND_DOWN_ID,
                "Yatış Hazırlığı Hatırlatıcısı",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Önerilen yatış saatinden 45 dk önce sakin uyku hazırlığı bildirimi"
            }
            manager.createNotificationChannel(channel)
        }
    }
}
