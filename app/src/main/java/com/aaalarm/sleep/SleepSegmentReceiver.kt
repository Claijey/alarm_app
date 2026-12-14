package com.aaalarm.sleep

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.aaalarm.data.AlarmRepository
import com.aaalarm.data.SleepRepository
import com.google.android.gms.location.SleepSegmentEvent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Receives Google Play Services Sleep API SleepSegmentEvent broadcasts and stores
 * successful sleep segments into Room (upgrading any fallback heuristic for the same morning).
 */
@AndroidEntryPoint
class SleepSegmentReceiver : BroadcastReceiver() {

    @Inject
    lateinit var sleepRepository: SleepRepository

    @Inject
    lateinit var alarmRepository: AlarmRepository

    override fun onReceive(context: Context, intent: Intent) {
        if (!SleepSegmentEvent.hasEvents(intent)) return

        val events = SleepSegmentEvent.extractEvents(intent)
        val validSegments = events.filter { it.status == SleepSegmentEvent.STATUS_SUCCESSFUL }
        if (validSegments.isEmpty()) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                for (segment in validSegments) {
                    sleepRepository.recordSleepApiSegment(
                        startEpochMillis = segment.startTimeMillis,
                        endEpochMillis = segment.endTimeMillis,
                    )
                }
                val primary = alarmRepository.getAlarmById()
                sleepRepository.evaluateCoach(
                    targetWakeMinutes = primary.wakeMinutes,
                    targetBedtimeMinutes = primary.bedtimeMinutes,
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
