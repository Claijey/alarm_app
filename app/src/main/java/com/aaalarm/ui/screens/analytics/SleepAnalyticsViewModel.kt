package com.aaalarm.ui.screens.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aaalarm.data.AlarmRepository
import com.aaalarm.data.SleepRepository
import com.aaalarm.domain.SleepCoachUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SleepAnalyticsViewModel @Inject constructor(
    private val alarmRepository: AlarmRepository,
    private val sleepRepository: SleepRepository,
    private val sleepCoachUseCase: SleepCoachUseCase,
) : ViewModel() {

    private val selectedDayIndex = MutableStateFlow(-1)

    private val emptySummary = sleepCoachUseCase.evaluate(
        recentSessions = emptyList(),
        targetWakeMinutes = 7 * 60,
        targetBedtimeMinutes = 23 * 60 + 30,
    ).summary

    val uiState: StateFlow<SleepAnalyticsUiState> = combine(
        alarmRepository.observePrimaryAlarm(),
        sleepRepository.observeRecentSessions(7),
        selectedDayIndex,
    ) { schedule, recentSessions, requestedIdx ->
        val coachOutput = sleepRepository.evaluateFromRecords(
            records = recentSessions,
            targetWakeMinutes = schedule.wakeMinutes,
            targetBedtimeMinutes = schedule.bedtimeMinutes,
        )
        val safeIndex = if (recentSessions.isEmpty()) {
            0
        } else if (requestedIdx !in recentSessions.indices) {
            recentSessions.lastIndex
        } else {
            requestedIdx
        }
        SleepAnalyticsUiState(
            summary = coachOutput.summary,
            selectedDayIndex = safeIndex,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SleepAnalyticsUiState(
            summary = emptySummary,
            selectedDayIndex = 0,
        ),
    )

    fun onSelectDay(index: Int) {
        selectedDayIndex.value = index
    }

    fun onRateSession(dateKey: String, rating: Int) {
        viewModelScope.launch {
            sleepRepository.rateMorning(dateKey = dateKey, rating = rating)
        }
    }
}
