package com.stopokhod.app.feature.profile

import androidx.compose.runtime.Immutable
import com.stopokhod.app.core.model.CalibrateStepLength
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.TrackingFailure
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** Default distance offered in the calibration input, in meters. */
const val DEFAULT_CALIBRATION_DISTANCE_METERS = 100f

@Immutable
data class CalibrationRoundUi(
    val index: Int,
    val distanceMeters: Float,
    val steps: Int,
    val stepLengthCm: Float,
)

@Immutable
data class CalibrationSummaryUi(
    val stepLengthCm: Float,
    val spreadPercent: Float,
    val rounds: Int,
)

/** Error shown on the calibration screen; localized copy is resolved on the screen. */
sealed interface CalibrationError {
    data object NoSteps : CalibrationError

    data class OutOfRange(
        val stepLengthCm: Float,
    ) : CalibrationError

    data class Failed(
        val reason: TrackingFailure,
    ) : CalibrationError

    data object SaveFailed : CalibrationError
}

/** Everything the calibration screen renders. */
@Immutable
data class CalibrationUiState(
    val currentStepLengthCm: Float = StepLength.Default.centimeters,
    val defaultStepLengthCm: Float = StepLength.Default.centimeters,
    val isDefault: Boolean = true,
    val distanceInput: String = "100",
    val distanceInvalid: Boolean = false,
    val running: Boolean = false,
    val runSteps: Int = 0,
    val runElapsedMs: Long = 0L,
    val rounds: ImmutableList<CalibrationRoundUi> = persistentListOf(),
    val summary: CalibrationSummaryUi? = null,
    val error: CalibrationError? = null,
    val saved: Boolean = false,
    val resetDone: Boolean = false,
) {
    val minRounds: Int get() = CalibrateStepLength.MIN_ROUNDS
}
