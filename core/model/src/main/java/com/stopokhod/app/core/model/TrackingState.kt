package com.stopokhod.app.core.model

/**
 * What step counting is doing right now.
 *
 * Replaces the ambiguous `StepSourceType.NONE`, which meant both "not known yet" and "no sensor"
 * (docs/AUDIT.md A8). The localized copy is resolved by the UI layer, so the domain stays free
 * of Android resource ids.
 */
sealed interface TrackingState {
    /** Tracking has not been started yet (process just started). */
    data object Idle : TrackingState

    /** Tracking is paused by the user; the service is not running. */
    data object Stopped : TrackingState

    /** The foreground service is running with [source]. */
    data class Running(
        val source: StepSourceType,
    ) : TrackingState

    /** ACTIVITY_RECOGNITION is not granted; sensors deliver no events without it. */
    data object PermissionRequired : TrackingState

    /** The device has no step counter, step detector or accelerometer. */
    data object NoSensor : TrackingState

    /** The system refused to start tracking. */
    data class Failed(
        val reason: TrackingFailure,
    ) : TrackingState
}

/** Machine-readable reason of a tracking start failure; the UI maps it to a string resource. */
enum class TrackingFailure {
    START_REJECTED,
    MISSING_PERMISSION,
    NO_SENSOR,
}
