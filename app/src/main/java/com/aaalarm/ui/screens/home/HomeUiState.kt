package com.aaalarm.ui.screens.home

import androidx.compose.runtime.Immutable
import com.aaalarm.model.AlarmSchedule
import com.aaalarm.model.DailySleepRecord
import com.aaalarm.model.SleepCoachRecommendation
import com.aaalarm.ui.components.CircadianPhase

@Immutable
data class HomeUiState(
    val dateHeaderLabel: String,
    val circadianPhase: CircadianPhase,
    val schedule: AlarmSchedule,
    val coachRecommendation: SleepCoachRecommendation,
    val selectedCycleTarget: Int = 5,
    val latestSessionForRating: DailySleepRecord? = null,
)
