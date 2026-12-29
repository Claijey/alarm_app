package com.aaalarm.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aaalarm.data.AlarmRepository
import com.aaalarm.data.OnboardingPreferences
import com.aaalarm.ui.components.AppIcons
import com.aaalarm.ui.components.HairlineDivider
import com.aaalarm.ui.permissions.PermissionWizardScreen
import com.aaalarm.ui.screens.alarm.AlarmEditScreen
import com.aaalarm.ui.screens.analytics.SleepAnalyticsScreen
import com.aaalarm.ui.screens.home.HomeScreen
import com.aaalarm.ui.screens.lights.LightsScreen
import com.aaalarm.ui.theme.AAALarmTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AppDestination(
    val label: String,
    val icon: ImageVector,
) {
    HOME("BUGÜN", AppIcons.BedsideClock),
    ALARM("UYKU YAYI", AppIcons.SleepArc),
    LIGHTS("IŞIKLAR", AppIcons.LightBulb),
    ANALYTICS("ANALİZ", AppIcons.TimelineBars),
}

@HiltViewModel
class AppRootViewModel @Inject constructor(
    private val onboardingPreferences: OnboardingPreferences,
    private val alarmRepository: AlarmRepository,
    private val lightScheduleRepository: com.aaalarm.light.LightScheduleRepository,
    private val sleepApiManager: com.aaalarm.sleep.SleepApiManager,
) : ViewModel() {
    val isWizardCompleted = onboardingPreferences.isWizardCompleted

    fun onCompletePermissionWizard() {
        onboardingPreferences.markWizardCompleted()
        sleepApiManager.registerIfPermitted()
        // Reschedule active alarms and light tasks in case exact-alarm permission was just granted
        viewModelScope.launch {
            alarmRepository.rescheduleAllEnabled()
            lightScheduleRepository.rescheduleAllEnabled()
        }
    }
}

@Composable
fun AAALarmApp(
    rootViewModel: AppRootViewModel = viewModel(),
) {
    val colors = AAALarmTheme.colors
    val wizardCompleted by rootViewModel.isWizardCompleted.collectAsStateWithLifecycle()
    var showPermissionWizard by rememberSaveable { mutableStateOf(false) }
    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.HOME) }

    if (!wizardCompleted || showPermissionWizard) {
        PermissionWizardScreen(
            onFinished = {
                rootViewModel.onCompletePermissionWizard()
                showPermissionWizard = false
            },
        )
        return
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            BedsideBottomBar(
                current = currentDestination,
                onSelect = { currentDestination = it },
            )
        },
    ) { innerPadding ->
        Crossfade(
            targetState = currentDestination,
            animationSpec = tween(durationMillis = 220),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            label = "screenCrossfade",
        ) { destination ->
            when (destination) {
                AppDestination.HOME -> HomeScreen(
                    onOpenAlarmEditor = { currentDestination = AppDestination.ALARM },
                    onOpenPermissionWizard = { showPermissionWizard = true },
                )

                AppDestination.ALARM -> AlarmEditScreen(
                    onSavedNavigateHome = { currentDestination = AppDestination.HOME },
                )

                AppDestination.LIGHTS -> LightsScreen()

                AppDestination.ANALYTICS -> SleepAnalyticsScreen()
            }
        }
    }
}

@Composable
private fun BedsideBottomBar(
    current: AppDestination,
    onSelect: (AppDestination) -> Unit,
) {
    val colors = AAALarmTheme.colors
    val type = AAALarmTheme.type
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background)
            .navigationBarsPadding(),
    ) {
        HairlineDivider()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            AppDestination.entries.forEach { destination ->
                val isSelected = destination == current
                val tint = if (isSelected) colors.amberAccent else colors.textTertiary
                val interactionSource = remember { MutableInteractionSource() }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                        ) {
                            if (!isSelected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(destination)
                            }
                        }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = destination.icon,
                        contentDescription = destination.label,
                        tint = tint,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = destination.label,
                        style = type.techLabel,
                        color = tint,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
