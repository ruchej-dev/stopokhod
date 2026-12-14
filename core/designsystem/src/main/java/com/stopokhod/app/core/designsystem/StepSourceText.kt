package com.stopokhod.app.core.designsystem

import androidx.annotation.StringRes
import com.stopokhod.app.core.model.StepSourceType

/** Localized title of a step source. */
@StringRes
fun StepSourceType.titleRes(): Int =
    when (this) {
        StepSourceType.STEP_COUNTER -> R.string.source_step_counter_title
        StepSourceType.STEP_DETECTOR -> R.string.source_step_detector_title
        StepSourceType.ACCELEROMETER -> R.string.source_accelerometer_title
        StepSourceType.NONE -> R.string.source_none_title
    }

/** Localized explanation of a step source. */
@StringRes
fun StepSourceType.descriptionRes(): Int =
    when (this) {
        StepSourceType.STEP_COUNTER -> R.string.source_step_counter_description
        StepSourceType.STEP_DETECTOR -> R.string.source_step_detector_description
        StepSourceType.ACCELEROMETER -> R.string.source_accelerometer_description
        StepSourceType.NONE -> R.string.source_none_description
    }
