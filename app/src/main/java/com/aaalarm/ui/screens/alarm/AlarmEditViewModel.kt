package com.aaalarm.ui.screens.alarm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aaalarm.data.AlarmRepository
import com.aaalarm.model.AlarmSchedule
import com.aaalarm.model.DEFAULT_STEP_MISSION_TARGET
import com.aaalarm.model.DawnDurationOption
import com.aaalarm.model.MissionType
import com.aaalarm.model.PreWakeDurationOption
import com.aaalarm.model.PreWakeNatureSound
import com.aaalarm.model.SoundProfile
import com.aaalarm.model.Weekday
import com.aaalarm.model.normalizeMinutes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AlarmEditViewModel @Inject constructor(
    private val alarmRepository: AlarmRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AlarmEditUiState(
            draft = AlarmSchedule(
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
                preWakeNatureEnabled = true,
                preWakeDuration = PreWakeDurationOption.FIFTEEN,
                preWakeNatureSound = PreWakeNatureSound.FOREST_BIRDS,
                soundProfile = SoundProfile.MORNING_PIANO,
                progressiveVibration = true,
                missionType = MissionType.STEP_COUNT,
                targetStepCount = DEFAULT_STEP_MISSION_TARGET,
                allowSnooze = false,
                wakeUpCheckEnabled = true,
            ),
        ),
    )
    val uiState: StateFlow<AlarmEditUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            alarmRepository.observePrimaryAlarm().collect { persisted ->
                _uiState.update { state ->
                    if (state.hasUnsavedChanges) {
                        state
                    } else {
                        state.copy(draft = persisted)
                    }
                }
            }
        }
    }

    fun onTimesChanged(bedtimeMinutes: Int, wakeMinutes: Int) {
        _uiState.update { state ->
            state.copy(
                draft = state.draft.copy(
                    bedtimeMinutes = bedtimeMinutes,
                    wakeMinutes = wakeMinutes,
                    isEnabled = true,
                ),
                hasUnsavedChanges = true,
                showSavedBanner = false,
            )
        }
    }

    fun onNudgeWakeMinutes(deltaMinutes: Int) {
        _uiState.update { state ->
            val updatedWake = normalizeMinutes(state.draft.wakeMinutes + deltaMinutes)
            state.copy(
                draft = state.draft.copy(
                    wakeMinutes = updatedWake,
                    isEnabled = true,
                ),
                hasUnsavedChanges = true,
                showSavedBanner = false,
            )
        }
    }

    fun onOpenSettingsSheet() {
        _uiState.update { it.copy(isSettingsSheetOpen = true) }
    }

    fun onDismissSettingsSheet() {
        _uiState.update { it.copy(isSettingsSheetOpen = false) }
    }

    fun onSelectMissionType(type: MissionType) {
        _uiState.update { state ->
            state.copy(
                draft = state.draft.copy(missionType = type),
                hasUnsavedChanges = true,
                showSavedBanner = false,
            )
        }
    }

    fun onSelectTargetSteps(steps: Int) {
        _uiState.update { state ->
            state.copy(
                draft = state.draft.copy(
                    missionType = MissionType.STEP_COUNT,
                    targetStepCount = steps,
                ),
                hasUnsavedChanges = true,
                showSavedBanner = false,
            )
        }
    }

    fun onSelectTargetShakes(shakes: Int) {
        _uiState.update { state ->
            state.copy(
                draft = state.draft.copy(
                    missionType = MissionType.SHAKE,
                    targetShakeCount = shakes,
                ),
                hasUnsavedChanges = true,
                showSavedBanner = false,
            )
        }
    }

    fun onOpenBarcodeRegistration() {
        _uiState.update { it.copy(isBarcodeRegistrationOpen = true) }
    }

    fun onDismissBarcodeRegistration() {
        _uiState.update { it.copy(isBarcodeRegistrationOpen = false) }
    }

    fun onBarcodeRegistered(rawValue: String, formatLabel: String) {
        _uiState.update { state ->
            state.copy(
                draft = state.draft.copy(
                    missionType = MissionType.QR_BARCODE,
                    registeredBarcodeValue = rawValue,
                    registeredBarcodeFormat = formatLabel,
                ),
                isBarcodeRegistrationOpen = false,
                hasUnsavedChanges = true,
                showSavedBanner = false,
            )
        }
    }

    fun onToggleAllowSnooze(allowed: Boolean) {
        _uiState.update { state ->
            state.copy(
                draft = state.draft.copy(allowSnooze = allowed),
                hasUnsavedChanges = true,
                showSavedBanner = false,
            )
        }
    }

    fun onToggleWakeUpCheck(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                draft = state.draft.copy(wakeUpCheckEnabled = enabled),
                hasUnsavedChanges = true,
                showSavedBanner = false,
            )
        }
    }

    fun onToggleRepeatDay(day: Weekday) {
        _uiState.update { state ->
            val current = state.draft.repeatDays
            val updated = if (day in current) current - day else current + day
            state.copy(
                draft = state.draft.copy(repeatDays = updated),
                hasUnsavedChanges = true,
                showSavedBanner = false,
            )
        }
    }

    fun onToggleDawnEnabled(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                draft = state.draft.copy(dawnEnabled = enabled),
                hasUnsavedChanges = true,
                showSavedBanner = false,
            )
        }
    }

    fun onSelectDawnDuration(option: DawnDurationOption) {
        _uiState.update { state ->
            state.copy(
                draft = state.draft.copy(
                    dawnEnabled = true,
                    dawnDuration = option,
                ),
                hasUnsavedChanges = true,
                showSavedBanner = false,
            )
        }
    }

    fun onTogglePreWakeNature(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                draft = state.draft.copy(preWakeNatureEnabled = enabled),
                hasUnsavedChanges = true,
                showSavedBanner = false,
            )
        }
    }

    fun onSelectPreWakeDuration(option: PreWakeDurationOption) {
        _uiState.update { state ->
            state.copy(
                draft = state.draft.copy(preWakeDuration = option),
                hasUnsavedChanges = true,
                showSavedBanner = false,
            )
        }
    }

    fun onSelectPreWakeNatureSound(sound: PreWakeNatureSound) {
        _uiState.update { state ->
            state.copy(
                draft = state.draft.copy(
                    preWakeNatureEnabled = true,
                    preWakeNatureSound = sound,
                ),
                hasUnsavedChanges = true,
                showSavedBanner = false,
            )
        }
    }

    fun onSelectSoundProfile(profile: SoundProfile) {
        _uiState.update { state ->
            state.copy(
                draft = state.draft.copy(soundProfile = profile),
                hasUnsavedChanges = true,
                showSavedBanner = false,
            )
        }
    }

    fun onSelectCustomSound(uri: String, displayName: String) {
        _uiState.update { state ->
            state.copy(
                draft = state.draft.copy(
                    soundProfile = SoundProfile.CUSTOM_LOCAL,
                    customSoundUri = uri,
                    customSoundTitle = displayName,
                ),
                hasUnsavedChanges = true,
                showSavedBanner = false,
            )
        }
    }

    fun onToggleProgressiveVibration(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                draft = state.draft.copy(progressiveVibration = enabled),
                hasUnsavedChanges = true,
                showSavedBanner = false,
            )
        }
    }

    fun onSaveSchedule(onCompleted: () -> Unit) {
        val currentDraft = _uiState.value.draft.copy(isEnabled = true)
        viewModelScope.launch {
            alarmRepository.saveSchedule(currentDraft)
            _uiState.update {
                it.copy(
                    draft = currentDraft,
                    hasUnsavedChanges = false,
                    showSavedBanner = true,
                )
            }
            onCompleted()
        }
    }
}
