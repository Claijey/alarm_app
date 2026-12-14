package com.aaalarm.sleep

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.aaalarm.model.SleepCoachRecommendation
import com.aaalarm.model.formatClockTime
import com.aaalarm.model.normalizeMinutes
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Schedules the calm WorkManager wind-down reminder 45 minutes before the coached bedtime.
 */
@Singleton
class WindDownScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun schedule(recommendation: SleepCoachRecommendation) {
        val now = ZonedDateTime.now()
        val norm = normalizeMinutes(recommendation.windDownNotificationMinutes)
        var target = now
            .withHour(norm / 60)
            .withMinute(norm % 60)
            .withSecond(0)
            .withNano(0)

        if (!target.isAfter(now.plusMinutes(1))) {
            target = target.plusDays(1)
        }

        val delayMillis = Duration.between(now, target).toMillis().coerceAtLeast(60_000L)

        val request = OneTimeWorkRequestBuilder<WindDownWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(
                workDataOf(
                    WindDownWorker.KEY_BEDTIME_LABEL to formatClockTime(recommendation.coachedBedtimeMinutes),
                    WindDownWorker.KEY_IS_GRADUAL_SHIFT to recommendation.isGradualShiftActive,
                ),
            )
            .build()

        runCatching {
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }

    fun cancel() {
        runCatching {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "aaalarm_wind_down_notification"
    }
}
