package com.aaalarm.ui.screens.alarm

import androidx.compose.runtime.Immutable
import com.aaalarm.model.AlarmSchedule

@Immutable
data class AlarmEditUiState(
    val draft: AlarmSchedule,
    val isSettingsSheetOpen: Boolean = false,
    val isBarcodeRegistrationOpen: Boolean = false,
    val hasUnsavedChanges: Boolean = false,
    val showSavedBanner: Boolean = false,
)
