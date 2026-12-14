package com.stopokhod.app.core.model

/**
 * What actually produces steps on this device.
 *
 * Pure domain enum without a "none" value: availability and failures are modelled by
 * [TrackingState] instead (docs/AUDIT.md A8). The localized title and description are resolved by
 * the UI layer.
 */
enum class StepSourceType {
    STEP_COUNTER,
    STEP_DETECTOR,
    ACCELEROMETER,
}
