package com.aaalarm

import android.app.Application
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.aaalarm.alarm.AlarmNotificationHelper
import com.aaalarm.data.AlarmRepository
import com.aaalarm.data.SleepRepository
import com.aaalarm.sleep.PassiveSleepReceiver
import com.aaalarm.sleep.SleepApiManager
import com.aaalarm.sleep.WindDownWorker
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class AAALarmApplication : Application() {

    @Inject
    lateinit var sleepApiManager: SleepApiManager

    @Inject
    lateinit var alarmRepository: AlarmRepository

    @Inject
    lateinit var sleepRepository: SleepRepository

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        AlarmNotificationHelper.ensureChannels(this)
        WindDownWorker.ensureChannel(this)

        // Register dynamic OS screen-off / user-present receiver for lightweight passive fallback
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_POWER_CONNECTED)
        }
        ContextCompat.registerReceiver(
            this,
            PassiveSleepReceiver(),
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        // Register Google Play Services Sleep API if ACTIVITY_RECOGNITION is already granted
        sleepApiManager.registerIfPermitted()

        // Ensure wind-down WorkManager reminder is scheduled for tonight
        appScope.launch {
            runCatching {
                val primary = alarmRepository.getAlarmById()
                sleepRepository.evaluateCoach(
                    targetWakeMinutes = primary.wakeMinutes,
                    targetBedtimeMinutes = primary.bedtimeMinutes,
                )
            }
        }
    }
}
