package com.stopokhod.app.feature.settings

import androidx.annotation.StringRes
import com.stopokhod.app.core.model.SensitivityBand

/** Localized explanation of a sensitivity band. */
@StringRes
internal fun SensitivityBand.descriptionRes(): Int =
    when (this) {
        SensitivityBand.LOW -> R.string.settings_sensitivity_low
        SensitivityBand.MEDIUM -> R.string.settings_sensitivity_medium
        SensitivityBand.HIGH -> R.string.settings_sensitivity_high
    }
