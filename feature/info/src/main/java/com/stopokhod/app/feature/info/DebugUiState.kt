package com.stopokhod.app.feature.info

import androidx.compose.runtime.Immutable
import com.stopokhod.app.core.model.StepDebugEvent
import com.stopokhod.app.core.model.TrackingState

/** Outcome of the last debug-screen action, shown as a small status line. */
@Immutable
data class DebugActionState(
    val busy: Boolean = false,
    val exportedEvents: Int? = null,
    val exportFailed: Boolean = false,
    val clearFailed: Boolean = false,
    val saveFailed: Boolean = false,
)

/** Everything the secret step-debug screen renders. */
@Immutable
data class DebugUiState(
    val loaded: Boolean = false,
    val enabled: Boolean = false,
    val startedAtMs: Long? = null,
    val eventsCount: Int = 0,
    val stepsAdded: Int = 0,
    val stationarySteps: Int = 0,
    val motionEvents: Int = 0,
    val rawStart: Float? = null,
    val rawLast: Float? = null,
    val todaySteps: Int = 0,
    val lastEventAtMs: Long? = null,
    val tracking: TrackingState = TrackingState.Idle,
    val events: List<StepDebugEvent> = emptyList(),
    val action: DebugActionState = DebugActionState(),
)
