package com.stopokhod.app.data

import androidx.annotation.StringRes
import com.stopokhod.app.R
import kotlin.math.roundToInt

/**
 * Step detection sensitivity, 1..100. Higher means lighter steps are accepted:
 *  - the junk filter for implausible hardware-counter increments widens ([maxDelta]);
 *  - the accelerometer threshold drops ([accelThreshold]);
 *  - the minimum interval between steps shrinks ([minStepIntervalMs]).
 *
 * Pure: no Android APIs, fully unit-tested. The constructor is private and validates the range,
 * so a sensitivity outside 1..100 cannot exist (docs/AUDIT.md L3).
 */
@JvmInline
value class Sensitivity private constructor(
    val value: Int,
) {
    init {
        require(value in Range) { "Sensitivity must be in $Range, was $value" }
    }

    /**
     * Upper bound for a single plausible increment of the cumulative step counter, in steps.
     *
     * This is a junk filter, not a distance: 248 steps at the strictest setting and 5 000 at the
     * most sensitive one, roughly what a sprint can add between two counter events.
     */
    fun maxDelta(): Int = (MAX_DELTA_AT_STRICTEST + MAX_DELTA_PER_POINT * value).roundToInt()

    /** Vertical acceleration threshold of the accelerometer detector, in m/s² (2.4 → 0.8). */
    fun accelThreshold(): Float = ACCEL_THRESHOLD_AT_STRICTEST - ACCEL_THRESHOLD_PER_POINT * value

    /** Minimum interval between two steps in ms: 517 at the strictest setting, 220 at the most sensitive. */
    fun minStepIntervalMs(): Long =
        (MIN_INTERVAL_MS_AT_STRICTEST - MIN_INTERVAL_MS_PER_POINT * value).coerceAtLeast(MIN_INTERVAL_MS_FLOOR)

    /** Coarse bucket used to explain the setting in the UI. */
    fun band(): SensitivityBand {
        val third = Range.count() / BANDS
        return when {
            value <= Range.first + third -> SensitivityBand.LOW
            value >= Range.last - third -> SensitivityBand.HIGH
            else -> SensitivityBand.MEDIUM
        }
    }

    companion object {
        val Range = 1..100

        val Default = Sensitivity(50)

        /** Clamps raw user input into [Range] instead of failing at the boundary. */
        fun of(raw: Int): Sensitivity = Sensitivity(raw.coerceIn(Range))

        private const val MAX_DELTA_AT_STRICTEST = 200f
        private const val MAX_DELTA_PER_POINT = 48f
        private const val ACCEL_THRESHOLD_AT_STRICTEST = 2.4f
        private const val ACCEL_THRESHOLD_PER_POINT = 0.016f
        private const val MIN_INTERVAL_MS_AT_STRICTEST = 520L
        private const val MIN_INTERVAL_MS_PER_POINT = 3L
        private const val MIN_INTERVAL_MS_FLOOR = 180L
        private const val BANDS = 3
    }
}

/**
 * Explanation bucket for [Sensitivity].
 *
 * The thresholds are domain logic and tested; the copy is localized through [descriptionRes]
 * (docs/AGENTS.md §2: data enums carry resource ids, never text).
 */
enum class SensitivityBand(
    @StringRes val descriptionRes: Int,
) {
    LOW(R.string.settings_sensitivity_low),
    MEDIUM(R.string.settings_sensitivity_medium),
    HIGH(R.string.settings_sensitivity_high),
}
