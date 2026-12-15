package com.stopokhod.app.feature.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.core.data.WorkoutRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutPlan
import com.stopokhod.app.core.model.WorkoutPlanSpec
import com.stopokhod.app.core.model.WorkoutSession
import com.stopokhod.app.core.model.WorkoutState
import com.stopokhod.app.core.workout.WorkoutController
import com.stopokhod.app.core.workout.WorkoutStateStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Workout tab state: live session, start plan, history and the session detail.
 *
 * One immutable [WorkoutUiState] built with `combine`; all numbers and chart points come from
 * [WorkoutUiState] mappers, so screens only format and draw (docs/AGENTS.md §4 rules 3–4).
 */
@Suppress("TooManyFunctions")
@HiltViewModel
class WorkoutViewModel
    @Inject
    constructor(
        private val store: WorkoutStateStore,
        private val controller: WorkoutController,
        private val workouts: WorkoutRepository,
        private val settings: SettingsRepository,
        private val debugRoutes: DebugRouteControls,
    ) : ViewModel() {
        private val local = MutableStateFlow(LocalState())

        val uiState: StateFlow<WorkoutUiState> =
            combine(
                store.workout,
                store.finishedSessionId,
                settings.settings,
                workouts.sessions,
                local,
            ) { workoutState, finishedId, userSettings, sessions, localState ->
                toUiState(workoutState, finishedId, userSettings.stepLength.centimeters, sessions, localState)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), snapshot())

        init {
            // A just-saved session opens its details once, then the event is cleared.
            viewModelScope.launch {
                store.finishedSessionId.collect { id ->
                    if (id != null) {
                        local.update { it.copy(selectedSessionId = id) }
                        store.setFinishedSessionId(null)
                    }
                }
            }
        }

        fun selectKind(kind: WorkoutKind) {
            if (uiState.value.active != null) return
            local.update { state ->
                val updated = state.copy(kind = kind)
                updated.copy(
                    lapLengthInvalid = kind == WorkoutKind.LAPS && lapLengthInvalid(state.lapLengthInput),
                    goalLapsInvalid = kind == WorkoutKind.LAPS && goalLapsInvalid(state.goalLapsInput),
                    useGpsDistance = state.useGpsDistance && kind == WorkoutKind.FREE,
                )
            }
        }

        fun onLapLengthChange(raw: String) {
            if (uiState.value.active != null) return
            val sanitized = raw.filter { it.isDigit() }.take(MAX_LAP_LENGTH_LENGTH)
            local.update {
                it.copy(
                    lapLengthInput = sanitized,
                    lapLengthInvalid = lapLengthInvalid(sanitized),
                )
            }
        }

        fun onAutoLapChange(enabled: Boolean) {
            if (uiState.value.active != null) return
            local.update { it.copy(autoLap = enabled) }
        }

        fun onRecordRouteChange(enabled: Boolean) {
            if (uiState.value.active != null) return
            local.update {
                it.copy(
                    recordRoute = enabled,
                    useGpsDistance = if (enabled) it.useGpsDistance else false,
                )
            }
        }

        fun onUseGpsDistanceChange(enabled: Boolean) {
            if (uiState.value.active != null) return
            local.update { state ->
                state.copy(
                    useGpsDistance =
                        enabled && state.recordRoute && state.kind == WorkoutKind.FREE,
                )
            }
        }

        fun onGoalLapsChange(raw: String) {
            if (uiState.value.active != null) return
            val sanitized = raw.filter { it.isDigit() }.take(MAX_GOAL_LAPS_LENGTH)
            local.update {
                it.copy(
                    goalLapsInput = sanitized,
                    goalLapsInvalid = goalLapsInvalid(sanitized),
                )
            }
        }

        fun startWorkout() {
            val state = local.value
            if (!canStart(state)) {
                local.update {
                    it.copy(
                        lapLengthInvalid = it.kind == WorkoutKind.LAPS && lapLengthInvalid(it.lapLengthInput),
                        goalLapsInvalid = it.kind == WorkoutKind.LAPS && goalLapsInvalid(it.goalLapsInput),
                    )
                }
                return
            }
            val plan =
                if (state.kind == WorkoutKind.LAPS) {
                    WorkoutPlan(
                        kind = WorkoutKind.LAPS,
                        lapLengthMeters = state.lapLengthInput.toFloatOrNull(),
                        autoLap = state.autoLap,
                        goalLaps = state.goalLapsInput.toIntOrNull(),
                        recordRoute = state.recordRoute,
                    )
                } else {
                    WorkoutPlan(
                        kind = WorkoutKind.FREE,
                        recordRoute = state.recordRoute,
                        useGpsDistance = state.recordRoute && state.useGpsDistance,
                    )
                }
            controller.dismissFailure()
            controller.startWorkout(plan)
        }

        fun pause() = controller.pause()

        fun resume() = controller.resume()

        fun lap() = controller.lap()

        fun finishWorkout() = controller.finish()

        /** Debug-only: adds two sample routes to history for testing the map UI. */
        fun addTestRoutes() = debugRoutes.addTestRoutes()

        fun openSession(id: Long) {
            local.update { it.copy(selectedSessionId = id, deleteFailed = false) }
        }

        fun closeSession() {
            local.update { it.copy(selectedSessionId = null, deleteFailed = false) }
            store.setFinishedSessionId(null)
        }

        /** Deletes one saved session; closes its detail on success and reports failures in state. */
        fun deleteSession(id: Long) {
            viewModelScope.launch {
                local.update { it.copy(deleteFailed = false) }
                val result = workouts.delete(id)
                local.update { state ->
                    state.copy(
                        deleteFailed = result.isFailure,
                        selectedSessionId =
                            if (result.isSuccess && state.selectedSessionId == id) {
                                null
                            } else {
                                state.selectedSessionId
                            },
                    )
                }
                if (result.isSuccess && store.finishedSessionId.value == id) {
                    store.setFinishedSessionId(null)
                }
            }
        }

        /** Deletes the whole workout history; reports failures in state. */
        fun deleteAllSessions() {
            viewModelScope.launch {
                local.update { it.copy(deleteFailed = false) }
                val result = workouts.deleteAll()
                local.update { state ->
                    state.copy(
                        deleteFailed = result.isFailure,
                        selectedSessionId = if (result.isSuccess) null else state.selectedSessionId,
                    )
                }
            }
        }

        fun dismissFailure() = controller.dismissFailure()

        private fun lapLengthInvalid(raw: String): Boolean {
            val value = raw.toFloatOrNull()
            return value == null || value !in WorkoutPlanSpec.LapLengthRange
        }

        private fun goalLapsInvalid(raw: String): Boolean {
            if (raw.isEmpty()) return false
            val value = raw.toIntOrNull()
            return value == null || value !in WorkoutPlanSpec.GoalLapsRange
        }

        private fun canStart(state: LocalState): Boolean =
            state.kind == WorkoutKind.FREE ||
                (!lapLengthInvalid(state.lapLengthInput) && !goalLapsInvalid(state.goalLapsInput))

        private fun toUiState(
            workoutState: WorkoutState,
            finishedId: Long?,
            stepLengthCm: Float,
            sessions: List<WorkoutSession>,
            localState: LocalState,
        ): WorkoutUiState {
            val selectedId = localState.selectedSessionId ?: finishedId
            return WorkoutUiState(
                active = (workoutState as? WorkoutState.Active)?.toUi(),
                failure = (workoutState as? WorkoutState.Failed)?.reason,
                stepLengthCm = stepLengthCm,
                kind = localState.kind,
                lapLengthInput = localState.lapLengthInput,
                lapLengthInvalid = localState.lapLengthInvalid,
                autoLap = localState.autoLap,
                goalLapsInput = localState.goalLapsInput,
                goalLapsInvalid = localState.goalLapsInvalid,
                canStart = canStart(localState),
                recordRoute = localState.recordRoute,
                useGpsDistance = localState.useGpsDistance,
                history = sessions.map { it.toHistoryUi() }.toImmutableList(),
                detail = sessions.firstOrNull { it.id == selectedId }?.toDetailUi(),
                deleteFailed = localState.deleteFailed,
            )
        }

        private fun snapshot(): WorkoutUiState =
            toUiState(
                workoutState = store.workout.value,
                finishedId = store.finishedSessionId.value,
                stepLengthCm = settings.settings.value.stepLength.centimeters,
                sessions = workouts.sessions.value,
                localState = local.value,
            )

        private data class LocalState(
            val kind: WorkoutKind = WorkoutKind.FREE,
            val lapLengthInput: String = WorkoutPlanSpec.DEFAULT_LAP_LENGTH_METERS.toInt().toString(),
            val lapLengthInvalid: Boolean = false,
            val autoLap: Boolean = true,
            val goalLapsInput: String = WorkoutPlanSpec.DEFAULT_GOAL_LAPS.toString(),
            val goalLapsInvalid: Boolean = false,
            val recordRoute: Boolean = false,
            val useGpsDistance: Boolean = false,
            val selectedSessionId: Long? = null,
            val deleteFailed: Boolean = false,
        )

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
            const val MAX_LAP_LENGTH_LENGTH = 3
            const val MAX_GOAL_LAPS_LENGTH = 3
        }
    }
