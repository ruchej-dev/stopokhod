package com.stopokhod.app.core.model

/**
 * One calibration round: the distance the user walked and the number of steps the app counted.
 */
data class CalibrationRound(
    val distanceMeters: Float,
    val steps: Int,
) {
    init {
        require(distanceMeters > 0f) { "Distance must be positive, was $distanceMeters" }
        require(steps >= 0) { "Steps must not be negative: $steps" }
    }
}

/** Result of evaluating a single round. */
sealed interface CalibrationOutcome {
    data class Valid(
        val stepLengthCm: Float,
    ) : CalibrationOutcome

    data object NoSteps : CalibrationOutcome

    data class OutOfRange(
        val stepLengthCm: Float,
    ) : CalibrationOutcome
}

/**
 * Aggregated calibration over several rounds.
 *
 * The median is used instead of the mean so a single mis-measured round does not pull the result;
 * [spreadPercent] tells the user how consistent the rounds were.
 */
data class CalibrationSummary(
    val stepLengthCm: Float,
    val minStepLengthCm: Float,
    val maxStepLengthCm: Float,
    val spreadPercent: Float,
    val rounds: Int,
)

/**
 * Step length calibration from a known distance.
 *
 * The user enters a distance they walked (for example 100 m or one 400 m stadium lap); the app
 * counts steps and derives the average step length. Pure Kotlin, covered by unit tests.
 */
class CalibrateStepLength {
    fun evaluate(round: CalibrationRound): CalibrationOutcome {
        if (round.steps <= 0) return CalibrationOutcome.NoSteps
        val centimeters = round.distanceMeters * CENTIMETERS_PER_METER / round.steps
        return if (centimeters in StepLength.Range) {
            CalibrationOutcome.Valid(centimeters)
        } else {
            CalibrationOutcome.OutOfRange(centimeters)
        }
    }

    /** Returns null until at least [MIN_ROUNDS] valid rounds have been collected. */
    fun summarise(rounds: List<CalibrationRound>): CalibrationSummary? {
        val valid =
            rounds.mapNotNull { round ->
                (evaluate(round) as? CalibrationOutcome.Valid)?.stepLengthCm
            }
        if (valid.size < MIN_ROUNDS) return null
        val sorted = valid.sorted()
        val middle = sorted.size / 2
        val median =
            if (sorted.size % 2 == 1) {
                sorted[middle]
            } else {
                (sorted[middle - 1] + sorted[middle]) / 2f
            }
        val spread = (sorted.last() - sorted.first()) / median * PERCENT
        return CalibrationSummary(
            stepLengthCm = median,
            minStepLengthCm = sorted.first(),
            maxStepLengthCm = sorted.last(),
            spreadPercent = spread,
            rounds = sorted.size,
        )
    }

    companion object {
        /** Two rounds minimum so one accidental mis-entry can be noticed. */
        const val MIN_ROUNDS = 2

        /** Input bounds for the distance field; shared by the UI validation and tests. */
        val DistanceRange = 10f..5_000f

        private const val CENTIMETERS_PER_METER = 100f
        private const val PERCENT = 100f
    }
}
