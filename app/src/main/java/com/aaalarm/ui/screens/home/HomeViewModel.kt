package com.aaalarm.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aaalarm.data.AlarmRepository
import com.aaalarm.data.SleepRepository
import com.aaalarm.domain.SleepCoachUseCase
import com.aaalarm.model.AlarmSchedule
import com.aaalarm.model.DawnDurationOption
import com.aaalarm.model.SoundProfile
import com.aaalarm.model.Weekday
import com.aaalarm.ui.components.resolveCircadianPhase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val alarmRepository: AlarmRepository,
    private val sleepRepository: SleepRepository,
    private val sleepCoachUseCase: SleepCoachUseCase,
) : ViewModel() {

    private val selectedCycleTarget = MutableStateFlow(5)

    private val dateLabel: String = formatTurkishDateHeader(LocalDate.now())
    private val circadianPhase = resolveCircadianPhase(LocalTime.now().hour)

    private val initialFallbackSchedule = AlarmSchedule(
        bedtimeMinutes = 23 * 60 + 30,
        wakeMinutes = 7 * 60,
        isEnabled = true,
        repeatDays = setOf(
            Weekday.MONDAY,
            Weekday.TUESDAY,
            Weekday.WEDNESDAY,
            Weekday.THURSDAY,
            Weekday.FRIDAY,
        ),
        dawnDuration = DawnDurationOption.FIFTEEN,
        soundProfile = SoundProfile.MORNING_PIANO,
        progressiveVibration = true,
    )

    private val initialCoach = sleepCoachUseCase.evaluate(
        recentSessions = emptyList(),
        targetWakeMinutes = initialFallbackSchedule.wakeMinutes,
        targetBedtimeMinutes = initialFallbackSchedule.bedtimeMinutes,
        preferredCycles = 5,
    ).recommendation

    val uiState: StateFlow<HomeUiState> = combine(
        alarmRepository.observePrimaryAlarm(),
        sleepRepository.observeRecentSessions(7),
        selectedCycleTarget,
    ) { schedule, recentSessions, cycleTarget ->
        val coachOutput = sleepRepository.evaluateFromRecords(
            records = recentSessions,
            targetWakeMinutes = schedule.wakeMinutes,
            targetBedtimeMinutes = schedule.bedtimeMinutes,
            preferredCycles = cycleTarget,
        )
        val latestSession = recentSessions.lastOrNull()
        HomeUiState(
            dateHeaderLabel = dateLabel,
            circadianPhase = circadianPhase,
            schedule = schedule,
            coachRecommendation = coachOutput.recommendation,
            selectedCycleTarget = cycleTarget,
            latestSessionForRating = latestSession,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(
            dateHeaderLabel = dateLabel,
            circadianPhase = circadianPhase,
            schedule = initialFallbackSchedule,
            coachRecommendation = initialCoach,
            selectedCycleTarget = 5,
            latestSessionForRating = null,
        ),
    )

    fun onToggleAlarm(enabled: Boolean) {
        viewModelScope.launch {
            alarmRepository.toggleAlarm(enabled = enabled)
        }
    }

    fun onSelectCycleTarget(cycles: Int) {
        selectedCycleTarget.value = cycles
        viewModelScope.launch {
            val schedule = uiState.value.schedule
            sleepRepository.evaluateCoach(
                targetWakeMinutes = schedule.wakeMinutes,
                targetBedtimeMinutes = schedule.bedtimeMinutes,
                preferredCycles = cycles,
            )
        }
    }

    fun onRateMorning(dateKey: String, rating: Int) {
        viewModelScope.launch {
            sleepRepository.rateMorning(dateKey = dateKey, rating = rating)
        }
    }

    private fun formatTurkishDateHeader(date: LocalDate): String {
        val dayName = when (date.dayOfWeek) {
            DayOfWeek.MONDAY -> "PAZARTESİ"
            DayOfWeek.TUESDAY -> "SALI"
            DayOfWeek.WEDNESDAY -> "ÇARŞAMBA"
            DayOfWeek.THURSDAY -> "PERŞEMBE"
            DayOfWeek.FRIDAY -> "CUMA"
            DayOfWeek.SATURDAY -> "CUMARTESİ"
            DayOfWeek.SUNDAY -> "PAZAR"
        }
        val monthName = when (date.month) {
            Month.JANUARY -> "OCAK"
            Month.FEBRUARY -> "ŞUBAT"
            Month.MARCH -> "MART"
            Month.APRIL -> "NİSAN"
            Month.MAY -> "MAYIS"
            Month.JUNE -> "HAZİRAN"
            Month.JULY -> "TEMMUZ"
            Month.AUGUST -> "AĞUSTOS"
            Month.SEPTEMBER -> "EYLÜL"
            Month.OCTOBER -> "EKİM"
            Month.NOVEMBER -> "KASIM"
            Month.DECEMBER -> "ARALIK"
        }
        return "$dayName, ${date.dayOfMonth} $monthName"
    }
}
