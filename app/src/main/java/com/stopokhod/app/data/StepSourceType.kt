package com.stopokhod.app.data

import androidx.annotation.StringRes
import com.stopokhod.app.R

/**
 * What actually produces steps on this device.
 *
 * Holds string resource ids only: the UI layer resolves them, so the data layer stays free of
 * user-visible text.
 */
enum class StepSourceType(
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
) {
    STEP_COUNTER(
        titleRes = R.string.source_step_counter_title,
        descriptionRes = R.string.source_step_counter_description,
    ),
    STEP_DETECTOR(
        titleRes = R.string.source_step_detector_title,
        descriptionRes = R.string.source_step_detector_description,
    ),
    ACCELEROMETER(
        titleRes = R.string.source_accelerometer_title,
        descriptionRes = R.string.source_accelerometer_description,
    ),
    NONE(
        titleRes = R.string.source_none_title,
        descriptionRes = R.string.source_none_description,
    ),
}
