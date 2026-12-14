package com.stopokhod.app.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.data.tracking.TrackingController
import com.stopokhod.app.core.data.tracking.TrackingStateStore
import com.stopokhod.app.core.model.CalculateMetrics
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Today screen state: the live step count, derived metrics and the real tracking state.
 *
 * One `StateFlow` of one immutable state, built with `combine` (docs/AUDIT.md A4, A5). Start and
 * stop actions are user events routed to [TrackingController].
 */
@HiltViewModel
class TodayViewModel
    @Inject
    constructor(
        private val steps: StepRepository,
        private val settings: SettingsRepository,
        private val trackingState: TrackingStateStore,
        private val tracking: TrackingController,
        private val debugControls: DebugStepControls,
    ) : ViewModel() {
        private val metrics = CalculateMetrics()

        val uiState: StateFlow<TodayUiState> =
            combine(steps.today, settings.settings, trackingState.state) { today, userSettings, state ->
                TodayUiState.from(
                    today = today,
                    settings = userSettings,
                    tracking = state,
                    metrics = metrics,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), state())

        fun startTracking() {
            viewModelScope.launch { tracking.start() }
        }

        fun stopTracking() {
            viewModelScope.launch { tracking.stop() }
        }

        /** Feeds synthetic steps from the debug-only demo panel; a no-op in release builds. */
        fun addSteps(delta: Int) = debugControls.addSteps(delta)

        private fun state(): TodayUiState =
            TodayUiState.from(
                today = steps.today.value,
                settings = settings.settings.value,
                tracking = trackingState.state.value,
                metrics = metrics,
            )

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
