package com.stopokhod.app.feature.info

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.core.data.debug.StepDebugRepository
import com.stopokhod.app.core.data.tracking.TrackingStateStore
import com.stopokhod.app.core.model.StepDebugEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * State and actions of the secret step-debug screen (opened by a long press on the Info icon).
 *
 * Debug mode is a runtime switch: no separate diagnostic build is needed, and the accumulated
 * report stays on the device until cleared or exported.
 */
@HiltViewModel
class DebugViewModel
    @Inject
    constructor(
        private val debug: StepDebugRepository,
        private val trackingState: TrackingStateStore,
    ) : ViewModel() {
        private val recentEvents = MutableStateFlow<List<StepDebugEvent>>(emptyList())
        private val action = MutableStateFlow(DebugActionState())

        val uiState: StateFlow<DebugUiState> =
            combine(debug.state, trackingState.state, recentEvents, action) { state, tracking, events, actionState ->
                DebugUiState(
                    loaded = state.loaded,
                    enabled = state.enabled,
                    startedAtMs = state.startedAtMs,
                    eventsCount = state.eventsCount,
                    stepsAdded = state.stepsAdded,
                    stationarySteps = state.stationarySteps,
                    motionEvents = state.motionEvents,
                    rawStart = state.rawStart,
                    rawLast = state.rawLast,
                    todaySteps = state.todaySteps,
                    lastEventAtMs = state.lastEventAtMs,
                    tracking = tracking,
                    events = events,
                    action = actionState,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), state())

        init {
            viewModelScope.launch {
                debug.state
                    .map { it.eventsCount }
                    .distinctUntilChanged()
                    .collect { recentEvents.value = debug.recentEvents(RECENT_EVENTS_LIMIT) }
            }
        }

        /** Turns recording on (fresh report) or off (keeps the report for viewing/export). */
        fun setEnabled(enabled: Boolean) {
            viewModelScope.launch {
                action.value = DebugActionState(busy = true)
                val result = debug.setEnabled(enabled)
                action.value = DebugActionState(saveFailed = result.isFailure)
            }
        }

        fun clearReport() {
            viewModelScope.launch {
                action.value = DebugActionState(busy = true)
                val result = debug.clear()
                if (result.isSuccess) recentEvents.value = emptyList()
                action.value = DebugActionState(clearFailed = result.isFailure)
            }
        }

        fun suggestedExportFileName(): String = debug.suggestedExportFileName()

        fun exportCsv(documentUri: String) {
            viewModelScope.launch {
                action.value = DebugActionState(busy = true)
                val result = debug.exportCsv(documentUri)
                action.value =
                    result.fold(
                        onSuccess = { count -> DebugActionState(exportedEvents = count) },
                        onFailure = { DebugActionState(exportFailed = true) },
                    )
            }
        }

        private fun state(): DebugUiState {
            val state = debug.state.value
            return DebugUiState(
                loaded = state.loaded,
                enabled = state.enabled,
                startedAtMs = state.startedAtMs,
                eventsCount = state.eventsCount,
                stepsAdded = state.stepsAdded,
                stationarySteps = state.stationarySteps,
                motionEvents = state.motionEvents,
                rawStart = state.rawStart,
                rawLast = state.rawLast,
                todaySteps = state.todaySteps,
                lastEventAtMs = state.lastEventAtMs,
                tracking = trackingState.state.value,
                events = recentEvents.value,
                action = action.value,
            )
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
            const val RECENT_EVENTS_LIMIT = 50
        }
    }
