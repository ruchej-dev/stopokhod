package com.stopokhod.app.core.designsystem

import androidx.annotation.StringRes
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.TrackingState

/** Localized title of a step source. */
@StringRes
fun StepSourceType.titleRes(): Int =
    when (this) {
        StepSourceType.STEP_COUNTER -> R.string.source_step_counter_title
        StepSourceType.STEP_DETECTOR -> R.string.source_step_detector_title
        StepSourceType.ACCELEROMETER -> R.string.source_accelerometer_title
    }

/** Localized explanation of a step source. */
@StringRes
fun StepSourceType.descriptionRes(): Int =
    when (this) {
        StepSourceType.STEP_COUNTER -> R.string.source_step_counter_description
        StepSourceType.STEP_DETECTOR -> R.string.source_step_detector_description
        StepSourceType.ACCELEROMETER -> R.string.source_accelerometer_description
    }

/**
 * Localized status of the tracking state. [TrackingState.Running] needs the source title as an
 * argument, so the UI passes it to `stringResource` (docs/AUDIT.md A8).
 */
@StringRes
fun TrackingState.statusRes(): Int =
    when (this) {
        TrackingState.Idle -> R.string.tracking_idle
        TrackingState.Stopped -> R.string.tracking_stopped
        is TrackingState.Running -> R.string.tracking_running
        TrackingState.PermissionRequired -> R.string.tracking_permission_required
        TrackingState.NoSensor -> R.string.tracking_no_sensor
        is TrackingState.Failed -> R.string.tracking_failed
    }
