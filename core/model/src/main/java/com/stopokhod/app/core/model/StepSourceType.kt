package com.stopokhod.app.core.model

/**
 * What actually produces steps on this device.
 *
 * Pure domain enum: the localized title and description are resolved by the UI layer, so the
 * model stays free of user-visible text and resource ids.
 */
enum class StepSourceType {
    STEP_COUNTER,
    STEP_DETECTOR,
    ACCELEROMETER,
    NONE,
}
