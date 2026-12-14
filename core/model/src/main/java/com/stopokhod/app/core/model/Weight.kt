package com.stopokhod.app.core.model

/**
 * Body weight in kilograms, 30..200 kg.
 *
 * Used by the calorie estimate, so it is typed instead of a bare `Float` that any layer could set
 * to zero or a negative number (docs/AUDIT.md L3).
 */
@JvmInline
value class Weight private constructor(
    val kilograms: Float,
) {
    init {
        require(kilograms in Range) { "Weight must be in $Range kg, was $kilograms" }
    }

    companion object {
        val Range = 30f..200f

        val Default = Weight(70f)

        /**
         * Clamps raw user input into [Range]. A non-finite value (broken slider state, corrupt
         * preference) falls back to [Default] instead of producing `NaN` calories.
         */
        fun of(raw: Float): Weight = if (raw.isFinite()) Weight(raw.coerceIn(Range)) else Default
    }
}
