package com.aaalarm.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.aaalarm.light.LightSchedule
import com.aaalarm.light.LightTaskAction
import com.aaalarm.model.maskToRepeatDays
import com.aaalarm.model.repeatDaysToMask

@Entity(tableName = "light_schedules")
data class LightScheduleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val label: String,
    val timeMinutes: Int,
    val repeatDaysMask: Int,
    val targetBulbIdsCsv: String,
    val actionTypeName: String,
    val targetBrightness: Int,
    val targetColorTemp: Int,
    val transitionMinutes: Int,
    val isEnabled: Boolean,
    val nextTriggerAtMillis: Long = 0L,
    val lastRunAtMillis: Long = 0L,
    val lastRunStatus: String = "",
) {
    fun toDomain(): LightSchedule = LightSchedule(
        id = id,
        label = label,
        timeMinutes = timeMinutes,
        repeatDays = maskToRepeatDays(repeatDaysMask),
        targetBulbIds = LightSchedule.parseBulbIdsCsv(targetBulbIdsCsv),
        action = LightTaskAction.fromName(actionTypeName),
        targetBrightness = targetBrightness,
        targetColorTemp = targetColorTemp,
        transitionMinutes = transitionMinutes,
        isEnabled = isEnabled,
        nextTriggerAtMillis = nextTriggerAtMillis,
        lastRunAtMillis = lastRunAtMillis,
        lastRunStatus = lastRunStatus,
    )

    companion object {
        fun fromDomain(schedule: LightSchedule): LightScheduleEntity = LightScheduleEntity(
            id = schedule.id,
            label = schedule.label.trim().ifEmpty { schedule.action.label },
            timeMinutes = schedule.timeMinutes,
            repeatDaysMask = repeatDaysToMask(schedule.repeatDays),
            targetBulbIdsCsv = LightSchedule.encodeBulbIdsCsv(schedule.targetBulbIds),
            actionTypeName = schedule.action.name,
            targetBrightness = schedule.targetBrightness.coerceIn(1, 100),
            targetColorTemp = schedule.targetColorTemp.coerceIn(1700, 6500),
            transitionMinutes = schedule.transitionMinutes.coerceIn(0, 60),
            isEnabled = schedule.isEnabled,
            nextTriggerAtMillis = schedule.nextTriggerAtMillis,
            lastRunAtMillis = schedule.lastRunAtMillis,
            lastRunStatus = schedule.lastRunStatus,
        )
    }
}
