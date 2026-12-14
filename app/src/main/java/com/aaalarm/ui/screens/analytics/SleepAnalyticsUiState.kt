package com.aaalarm.ui.screens.analytics

import androidx.compose.runtime.Immutable
import com.aaalarm.model.DailySleepRecord
import com.aaalarm.model.WeeklySleepSummary

@Immutable
data class SleepAnalyticsUiState(
    val summary: WeeklySleepSummary,
    val selectedDayIndex: Int = 6,
) {
    val selectedRecord: DailySleepRecord?
        get() = summary.records.getOrNull(selectedDayIndex)
}
