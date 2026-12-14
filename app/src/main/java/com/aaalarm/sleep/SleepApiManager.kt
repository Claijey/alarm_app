package com.aaalarm.sleep

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.SleepSegmentRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Primary passive sleep tracker backed by Google Play Services Sleep API (SleepSegmentEvent).
 * Battery-friendly: delegates sleep inference to OS/GMS hardware batching with zero app-side polling.
 */
@Singleton
class SleepApiManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    @SuppressLint("MissingPermission")
    fun registerIfPermitted() {
        val permitted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACTIVITY_RECOGNITION,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        if (!permitted) return

        val pendingIntent = buildSleepPendingIntent()
        runCatching {
            ActivityRecognition.getClient(context)
                .requestSleepSegmentUpdates(
                    pendingIntent,
                    SleepSegmentRequest.getDefaultSleepSegmentRequest(),
                )
        }
    }

    private fun buildSleepPendingIntent(): PendingIntent {
        val intent = Intent(context, SleepSegmentReceiver::class.java)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getBroadcast(context, 9201, intent, flags)
    }
}
