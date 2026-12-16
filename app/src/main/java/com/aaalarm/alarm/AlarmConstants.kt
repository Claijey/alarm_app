package com.aaalarm.alarm

import androidx.compose.runtime.Immutable
import com.aaalarm.model.DEFAULT_SHAKE_MISSION_TARGET
import com.aaalarm.model.DEFAULT_STEP_MISSION_TARGET
import com.aaalarm.model.MissionType
import com.aaalarm.model.PreWakeNatureSound
import com.aaalarm.model.SoundProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AlarmConstants {
    const val ACTION_START_DAWN = "com.aaalarm.action.START_DAWN"
    const val ACTION_START_PRE_WAKE_NATURE = "com.aaalarm.action.START_PRE_WAKE_NATURE"
    const val ACTION_TRIGGER_ALARM = "com.aaalarm.action.TRIGGER_ALARM"
    const val ACTION_SNOOZE = "com.aaalarm.action.SNOOZE"
    const val ACTION_DISMISS = "com.aaalarm.action.DISMISS"
    const val ACTION_DUCK_AUDIO = "com.aaalarm.action.DUCK_AUDIO"
    const val ACTION_WAKE_UP_CHECK = "com.aaalarm.action.WAKE_UP_CHECK"
    const val ACTION_CONFIRM_AWAKE = "com.aaalarm.action.CONFIRM_AWAKE"

    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_WAKE_MINUTES = "extra_wake_minutes"
    const val EXTRA_ALARM_TRIGGER_MILLIS = "extra_alarm_trigger_millis"
    const val EXTRA_DAWN_START_MILLIS = "extra_dawn_start_millis"
    const val EXTRA_PRE_WAKE_START_MILLIS = "extra_pre_wake_start_millis"
    const val EXTRA_START_NATURE_WITH_DAWN = "extra_start_nature_with_dawn"
    const val EXTRA_PRE_WAKE_NATURE_SOUND = "extra_pre_wake_nature_sound"
    const val EXTRA_SOUND_PROFILE = "extra_sound_profile"
    const val EXTRA_CUSTOM_SOUND_URI = "extra_custom_sound_uri"
    const val EXTRA_PROGRESSIVE_VIBRATION = "extra_progressive_vibration"
    const val EXTRA_IS_SNOOZE = "extra_is_snooze"
    const val EXTRA_SKIP_WAKE_UP_CHECK = "extra_skip_wake_up_check"

    const val CHANNEL_ALARM_ID = "aaalarm_active_alarm_v2"
    const val NOTIFICATION_ID_ALARM = 4201
    const val SNOOZE_DURATION_MINUTES = 5
    const val AUDIO_RAMP_DURATION_MS = 75_000L          // 75 seconds (60-90s spec)
    const val PRE_WAKE_FADE_OUT_MS = 4_500L             // Smooth 4.5s crossfade out when main alarm begins
    const val PRE_WAKE_START_VOLUME = 0.02f             // Imperceptible start
    const val PRE_WAKE_TARGET_VOLUME = 0.28f            // Gentle, non-startling max (0.25f-0.30f)
    const val SCAN_DUCK_DURATION_MS = 20_000L           // 20 seconds audio duck while scanning
    const val EMERGENCY_HOLD_DURATION_MS = 30_000L      // 30 seconds continuous hold to emergency exit
    const val WAKE_UP_CHECK_DELAY_MS = 5 * 60_000L      // 5 minutes after alarm dismissal
    const val WAKE_UP_CHECK_WINDOW_MS = 30_000L         // 30 seconds to confirm "Ayaktayım"
}

enum class ActiveAlarmPhase {
    DAWN,
    PRE_WAKE_AUDIO_ONLY,
    RINGING,
    WAKE_UP_CHECK,
}

@Immutable
data class ActiveAlarmSession(
    val alarmId: Long,
    val phase: ActiveAlarmPhase,
    val wakeMinutes: Int,
    val dawnStartMillis: Long,
    val alarmTriggerMillis: Long,
    val soundProfile: SoundProfile,
    val preWakeNatureActive: Boolean = false,
    val preWakeNatureSound: PreWakeNatureSound = PreWakeNatureSound.FOREST_BIRDS,
    val missionType: MissionType = MissionType.STEP_COUNT,
    val targetStepCount: Int = DEFAULT_STEP_MISSION_TARGET,
    val targetShakeCount: Int = DEFAULT_SHAKE_MISSION_TARGET,
    val registeredBarcodeValue: String? = null,
    val registeredBarcodeFormat: String? = null,
    val allowSnooze: Boolean = false,
    val wakeUpCheckEnabled: Boolean = true,
    val volumeProgress: Float = 0f,
    val audioDuckUntilMillis: Long = 0L,
    val wakeUpCheckDeadlineMillis: Long = 0L,
) {
    val hasActiveBarcodeMission: Boolean
        get() = missionType == MissionType.QR_BARCODE && !registeredBarcodeValue.isNullOrBlank()

    val hasActiveStepMission: Boolean
        get() = missionType == MissionType.STEP_COUNT && targetStepCount > 0

    val hasActiveShakeMission: Boolean
        get() = missionType == MissionType.SHAKE && targetShakeCount > 0

    val requiresMissionToDismiss: Boolean
        get() = hasActiveBarcodeMission || hasActiveStepMission || hasActiveShakeMission
}

/**
 * Shared in-process state bridge between AlarmForegroundService, DawnAlarmActivity, and WakeUpCheckActivity.
 */
object AlarmSessionState {
    private val _session = MutableStateFlow<ActiveAlarmSession?>(null)
    val session: StateFlow<ActiveAlarmSession?> = _session.asStateFlow()

    fun update(session: ActiveAlarmSession?) {
        _session.value = session
    }

    fun updateVolumeProgress(progress: Float) {
        val current = _session.value ?: return
        _session.value = current.copy(volumeProgress = progress.coerceIn(0f, 1f))
    }

    fun updateAudioDuckUntil(untilMillis: Long) {
        val current = _session.value ?: return
        _session.value = current.copy(audioDuckUntilMillis = untilMillis)
    }

    fun updatePreWakeNatureActive(active: Boolean, sound: PreWakeNatureSound) {
        val current = _session.value ?: return
        _session.value = current.copy(
            preWakeNatureActive = active,
            preWakeNatureSound = sound,
        )
    }
}
