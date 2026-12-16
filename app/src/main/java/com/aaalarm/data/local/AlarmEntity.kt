package com.aaalarm.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.aaalarm.model.AlarmSchedule
import com.aaalarm.model.DEFAULT_SHAKE_MISSION_TARGET
import com.aaalarm.model.DEFAULT_STEP_MISSION_TARGET
import com.aaalarm.model.DawnDurationOption
import com.aaalarm.model.MissionType
import com.aaalarm.model.PRIMARY_ALARM_ID
import com.aaalarm.model.PreWakeDurationOption
import com.aaalarm.model.PreWakeNatureSound
import com.aaalarm.model.SoundProfile
import com.aaalarm.model.maskToRepeatDays
import com.aaalarm.model.repeatDaysToMask

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey
    val id: Long = PRIMARY_ALARM_ID,
    val bedtimeMinutes: Int,
    val wakeMinutes: Int,
    val isEnabled: Boolean,
    val repeatDaysMask: Int,
    val dawnEnabled: Boolean = true,
    val dawnDurationMinutes: Int = DawnDurationOption.FIFTEEN.minutes,
    val preWakeNatureEnabled: Boolean = true,
    val preWakeDurationMinutes: Int = PreWakeDurationOption.FIFTEEN.minutes,
    val preWakeNatureSoundName: String = PreWakeNatureSound.FOREST_BIRDS.name,
    val soundProfileName: String = SoundProfile.MORNING_PIANO.name,
    val customSoundUri: String? = null,
    val customSoundTitle: String? = null,
    val progressiveVibration: Boolean = true,
    val missionTypeName: String = MissionType.STEP_COUNT.name,
    val targetStepCount: Int = DEFAULT_STEP_MISSION_TARGET,
    val targetShakeCount: Int = DEFAULT_SHAKE_MISSION_TARGET,
    val registeredBarcodeValue: String? = null,
    val registeredBarcodeFormat: String? = null,
    val allowSnooze: Boolean = false,
    val wakeUpCheckEnabled: Boolean = true,
    val nextTriggerAtMillis: Long = 0L,
) {
    fun toDomain(): AlarmSchedule = AlarmSchedule(
        id = id,
        bedtimeMinutes = bedtimeMinutes,
        wakeMinutes = wakeMinutes,
        isEnabled = isEnabled,
        repeatDays = maskToRepeatDays(repeatDaysMask),
        dawnEnabled = dawnEnabled,
        dawnDuration = DawnDurationOption.fromMinutes(dawnDurationMinutes),
        preWakeNatureEnabled = preWakeNatureEnabled,
        preWakeDuration = PreWakeDurationOption.fromMinutes(preWakeDurationMinutes),
        preWakeNatureSound = PreWakeNatureSound.fromName(preWakeNatureSoundName),
        soundProfile = SoundProfile.fromName(soundProfileName),
        customSoundUri = customSoundUri,
        customSoundTitle = customSoundTitle,
        progressiveVibration = progressiveVibration,
        missionType = MissionType.fromName(missionTypeName),
        targetStepCount = targetStepCount,
        targetShakeCount = targetShakeCount,
        registeredBarcodeValue = registeredBarcodeValue,
        registeredBarcodeFormat = registeredBarcodeFormat,
        allowSnooze = allowSnooze,
        wakeUpCheckEnabled = wakeUpCheckEnabled,
        nextTriggerAtMillis = nextTriggerAtMillis,
    )

    companion object {
        fun fromDomain(schedule: AlarmSchedule): AlarmEntity = AlarmEntity(
            id = schedule.id,
            bedtimeMinutes = schedule.bedtimeMinutes,
            wakeMinutes = schedule.wakeMinutes,
            isEnabled = schedule.isEnabled,
            repeatDaysMask = repeatDaysToMask(schedule.repeatDays),
            dawnEnabled = schedule.dawnEnabled,
            dawnDurationMinutes = schedule.dawnDuration.minutes,
            preWakeNatureEnabled = schedule.preWakeNatureEnabled,
            preWakeDurationMinutes = schedule.preWakeDuration.minutes,
            preWakeNatureSoundName = schedule.preWakeNatureSound.name,
            soundProfileName = schedule.soundProfile.name,
            customSoundUri = schedule.customSoundUri,
            customSoundTitle = schedule.customSoundTitle,
            progressiveVibration = schedule.progressiveVibration,
            missionTypeName = schedule.missionType.name,
            targetStepCount = schedule.targetStepCount,
            targetShakeCount = schedule.targetShakeCount,
            registeredBarcodeValue = schedule.registeredBarcodeValue,
            registeredBarcodeFormat = schedule.registeredBarcodeFormat,
            allowSnooze = schedule.allowSnooze,
            wakeUpCheckEnabled = schedule.wakeUpCheckEnabled,
            nextTriggerAtMillis = schedule.nextTriggerAtMillis,
        )
    }
}
