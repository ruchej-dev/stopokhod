package com.stopokhod.app.core.data.tracking

import com.stopokhod.app.core.model.TrackingState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * In-memory source of truth for the tracking state, fed by the service and the tracking
 * controller and observed by the screens (docs/REFACTOR_PLAN.md R3.4).
 */
@Singleton
class TrackingStateStore
    @Inject
    constructor() {
        private val _state = MutableStateFlow<TrackingState>(TrackingState.Idle)
        val state: StateFlow<TrackingState> = _state.asStateFlow()

        fun set(state: TrackingState) {
            _state.value = state
        }
    }
