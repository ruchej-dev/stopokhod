package com.stopokhod.app.core.model

/**
 * Daily step goal, 1 000..30 000 steps.
 *
 * A value class instead of `Int` + `coerceIn` in every caller: an out-of-range goal cannot be
 * constructed, and the range has exactly one definition (docs/AUDIT.md L3).
 */
@JvmInline
value class Goal private constructor(
    val steps: Int,
) {
    init {
        require(steps in Range) { "Goal must be in $Range steps, was $steps" }
    }

    companion object {
        /** Wide enough for every realistic daily goal, narrow enough for a usable slider. */
        val Range = 1_000..30_000

        val Default = Goal(10_000)

        /** Clamps raw user input into [Range] instead of failing at the boundary. */
        fun of(raw: Int): Goal = Goal(raw.coerceIn(Range))
    }
}
