package com.stopokhod.app.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.CalculateMetrics
import com.stopokhod.app.core.sensor.DeviceCapabilities
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Today screen state: the live step count, the derived metrics and the active step source.
 *
 * One `StateFlow` of one immutable state, built with `combine` (docs/AUDIT.md A4, A5).
 * Dependencies come from Hilt; sensor availability is determined once per process.
 */
@HiltViewModel
class TodayViewModel
    @Inject
    constructor(
        private val steps: StepRepository,
        private val settings: SettingsRepository,
        private val capabilities: DeviceCapabilities,
    ) : ViewModel() {
        private val metrics = CalculateMetrics()

        val uiState: StateFlow<TodayUiState> =
            combine(steps.today, settings.settings, steps.activeSource) { today, userSettings, source ->
                TodayUiState.from(
                    today = today,
                    settings = userSettings,
                    source = source,
                    hasAnySource = capabilities.hasAnySource,
                    metrics = metrics,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), state())

        /** Debug builds only: the screens hide the controls in release builds. */
        fun debugAddSteps(delta: Int) = steps.addSteps(delta, settings.sensitivity.value)

        private fun state(): TodayUiState =
            TodayUiState.from(
                today = steps.today.value,
                settings = settings.settings.value,
                source = steps.activeSource.value,
                hasAnySource = capabilities.hasAnySource,
                metrics = metrics,
            )

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
