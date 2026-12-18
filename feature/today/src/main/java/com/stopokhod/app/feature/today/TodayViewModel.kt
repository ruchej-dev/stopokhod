package com.stopokhod.app.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.debug.StepDebugRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.data.tracking.TrackingController
import com.stopokhod.app.core.data.tracking.TrackingStateStore
import com.stopokhod.app.core.model.BuildGoalStreak
import com.stopokhod.app.core.model.CalculateMetrics
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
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
        private val debug: StepDebugRepository,
        private val debugControls: DebugStepControls,
    ) : ViewModel() {
        private val metrics = CalculateMetrics()
        private val streak = BuildGoalStreak()
        private val saveFailed = MutableStateFlow(false)
        private val _events = MutableSharedFlow<TodayEvent>(extraBufferCapacity = 1)

        /** One-shot events: the goal-reached celebration is triggered by a transition, not by state. */
        val events: SharedFlow<TodayEvent> = _events.asSharedFlow()

        val uiState: StateFlow<TodayUiState> =
            combine(
                steps.history,
                steps.today,
                settings.settings,
                combine(trackingState.state, debug.state) { state, debugState -> state to debugState.enabled },
                saveFailed,
            ) { history, today, userSettings, trackingAndDebug, failed ->
                val (state, debugRecording) = trackingAndDebug
                TodayUiState.from(
                    today = today,
                    settings = userSettings,
                    tracking = state,
                    metrics = metrics,
                    streakDays = streak.of(history, today, userSettings.goal),
                    saveFailed = failed,
                    debugRecording = debugRecording,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), state())

        init {
            // Only the transition into the reached state celebrates: opening the screen with the
            // goal already reached must stay quiet.
            viewModelScope.launch {
                var wasReached = uiState.value.goalReached
                uiState.collect { current ->
                    if (current.goalReached && !wasReached) _events.tryEmit(TodayEvent.GoalReached)
                    wasReached = current.goalReached
                }
            }
        }

        fun startTracking() {
            viewModelScope.launch { tracking.start() }
        }

        fun stopTracking() {
            viewModelScope.launch { tracking.stop() }
        }

        /** Replaces today's step count with a manually entered value. */
        fun setTodaySteps(value: Int) {
            viewModelScope.launch {
                saveFailed.value = steps.setDaySteps(steps.today.value.date, value).isFailure
            }
        }

        /** Feeds synthetic steps from the debug-only demo panel; a no-op in release builds. */
        fun addSteps(delta: Int) = debugControls.addSteps(delta)

        private fun state(): TodayUiState {
            val today = steps.today.value
            val userSettings = settings.settings.value
            return TodayUiState.from(
                today = today,
                settings = userSettings,
                tracking = trackingState.state.value,
                metrics = metrics,
                streakDays = streak.of(steps.history.value, today, userSettings.goal),
                saveFailed = saveFailed.value,
                debugRecording = debug.state.value.enabled,
            )
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
