package com.aaalarm.light

import com.aaalarm.data.local.LightScheduleDao
import com.aaalarm.data.local.LightScheduleEntity
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class LightTaskExecutionReport(
    val succeeded: Int,
    val total: Int,
    val statusText: String,
    val executedAtMillis: Long,
)

@Singleton
class LightScheduleRepository @Inject constructor(
    private val dao: LightScheduleDao,
    private val scheduler: LightScheduleScheduler,
    private val seedRepository: YeelightSeedRepository,
    private val lanClient: YeelightLanClient,
) {

    fun observeAll(): Flow<List<LightSchedule>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    suspend fun getAll(): List<LightSchedule> =
        dao.getAll().map { it.toDomain() }

    suspend fun getById(id: Long): LightSchedule? =
        dao.getById(id)?.toDomain()

    suspend fun save(schedule: LightSchedule): LightSchedule {
        val insertedId = dao.upsert(LightScheduleEntity.fromDomain(schedule))
        val effective = schedule.copy(id = if (schedule.id > 0L) schedule.id else insertedId)
        val nextTrigger = if (effective.isEnabled) scheduler.schedule(effective) ?: 0L else {
            scheduler.cancel(effective.id)
            0L
        }
        val finalized = effective.copy(nextTriggerAtMillis = nextTrigger)
        dao.upsert(LightScheduleEntity.fromDomain(finalized))
        return finalized
    }

    suspend fun setEnabled(scheduleId: Long, enabled: Boolean): LightSchedule? {
        val existing = getById(scheduleId) ?: return null
        return save(existing.copy(isEnabled = enabled))
    }

    suspend fun delete(scheduleId: Long) {
        scheduler.cancel(scheduleId)
        dao.deleteById(scheduleId)
    }

    suspend fun rescheduleAllEnabled() {
        getAll().forEach { schedule ->
            if (schedule.isEnabled) {
                val nextTrigger = scheduler.schedule(schedule) ?: 0L
                if (nextTrigger != schedule.nextTriggerAtMillis) {
                    dao.upsert(
                        LightScheduleEntity.fromDomain(
                            schedule.copy(nextTriggerAtMillis = nextTrigger),
                        ),
                    )
                }
            } else {
                scheduler.cancel(schedule.id)
            }
        }
    }

    /**
     * Executes a scheduled light task immediately against its target bulbs in parallel,
     * refreshes cached IPs via SSDP if any bulb fails on its cached IP, and records outcome.
     */
    suspend fun executeSchedule(
        schedule: LightSchedule,
        triggeredByAlarm: Boolean = false,
    ): LightTaskExecutionReport {
        val now = System.currentTimeMillis()
        var targets = schedule.resolveTargets(seedRepository.loadBulbs())
        if (targets.isEmpty()) {
            val report = LightTaskExecutionReport(
                succeeded = 0,
                total = 0,
                statusText = "Hedef ampul bulunamadı",
                executedAtMillis = now,
            )
            persistOutcome(schedule, report, triggeredByAlarm)
            return report
        }

        val results = executeAcross(schedule, targets).toMutableMap()
        val failedIds = results.filterValues { !it.ok }.keys
        if (failedIds.isNotEmpty()) {
            // Try one SSDP rediscovery pass for DHCP IP changes
            val refreshed = lanClient.refreshBulbIps(timeoutMs = 1_800L)
            targets = schedule.resolveTargets(refreshed)
            val retryBulbs = targets.filter { YeelightProtocol.normalizeHexId(it.id) in failedIds }
            if (retryBulbs.isNotEmpty()) {
                results.putAll(executeAcross(schedule, retryBulbs))
            }
        }

        val okCount = results.values.count { it.ok }
        val total = targets.size
        val statusText = when {
            okCount == total -> "$okCount/$total başarılı"
            okCount > 0 -> "Kısmi: $okCount/$total"
            else -> "Ulaşılamadı (0/$total)"
        }
        val report = LightTaskExecutionReport(
            succeeded = okCount,
            total = total,
            statusText = statusText,
            executedAtMillis = now,
        )
        persistOutcome(schedule, report, triggeredByAlarm)
        return report
    }

    private suspend fun executeAcross(
        schedule: LightSchedule,
        bulbs: List<YeelightBulb>,
    ): Map<String, YeelightCommandResult> = coroutineScope {
        bulbs.map { bulb ->
            async {
                val id = YeelightProtocol.normalizeHexId(bulb.id)
                id to lanClient.executeScheduleAction(
                    bulb = bulb,
                    action = schedule.action,
                    targetBrightness = schedule.targetBrightness,
                    targetColorTemp = schedule.targetColorTemp,
                    transitionMinutes = schedule.transitionMinutes,
                )
            }
        }.awaitAll().toMap()
    }

    private suspend fun persistOutcome(
        schedule: LightSchedule,
        report: LightTaskExecutionReport,
        triggeredByAlarm: Boolean,
    ) {
        val updated = if (triggeredByAlarm && schedule.repeatDays.isEmpty()) {
            scheduler.cancel(schedule.id)
            schedule.copy(
                isEnabled = false,
                nextTriggerAtMillis = 0L,
                lastRunAtMillis = report.executedAtMillis,
                lastRunStatus = report.statusText,
            )
        } else {
            val nextTrigger = if (schedule.isEnabled) {
                scheduler.schedule(schedule) ?: 0L
            } else {
                0L
            }
            schedule.copy(
                nextTriggerAtMillis = nextTrigger,
                lastRunAtMillis = report.executedAtMillis,
                lastRunStatus = report.statusText,
            )
        }
        if (updated.id > 0L) {
            dao.upsert(LightScheduleEntity.fromDomain(updated))
        }
    }
}
