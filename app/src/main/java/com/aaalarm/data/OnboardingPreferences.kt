package com.aaalarm.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OnboardingPreferences @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("aaalarm_onboarding", Context.MODE_PRIVATE)

    private val _isWizardCompleted = MutableStateFlow(prefs.getBoolean(KEY_WIZARD_COMPLETED, false))
    val isWizardCompleted: StateFlow<Boolean> = _isWizardCompleted.asStateFlow()

    fun markWizardCompleted() {
        prefs.edit().putBoolean(KEY_WIZARD_COMPLETED, true).apply()
        _isWizardCompleted.value = true
    }

    companion object {
        private const val KEY_WIZARD_COMPLETED = "wizard_completed"
    }
}
