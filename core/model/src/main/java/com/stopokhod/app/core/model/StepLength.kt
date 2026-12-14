package com.stopokhod.app.core.model

/**
 * Average step length in centimetres, 40..120 cm.
 *
 * Used to turn steps into distance, so it is typed instead of a bare `Float` (docs/AUDIT.md L3).
 */
@JvmInline
value class StepLength private constructor(
    val centimeters: Float,
) {
    init {
        require(centimeters in Range) { "Step length must be in $Range cm, was $centimeters" }
    }

    companion object {
        val Range = 40f..120f

        val Default = StepLength(75f)

        /**
         * Clamps raw user input into [Range]. A non-finite value (broken slider state, corrupt
         * preference) falls back to [Default].
         */
        fun of(raw: Float): StepLength = if (raw.isFinite()) StepLength(raw.coerceIn(Range)) else Default
    }
}
