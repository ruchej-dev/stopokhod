package com.stopokhod.app.core.model

/**
 * Converts raw sensor readings into plausible step increments.
 *
 * Shared by the calibration counter and the workout engine: the first cumulative event is only a
 * baseline, a counter that went backwards means a reboot, and giant jumps are filtered out with
 * the sensitivity-derived [maxDelta].
 */
class StepAccumulator {
    private var lastRaw = StepCounter.NO_RAW

    /** Cumulative counter event: returns the increment since the previous event (0 for a baseline). */
    fun onRaw(
        raw: Float,
        maxDelta: Int,
    ): Int {
        val previous = lastRaw
        lastRaw = raw
        return when {
            previous == StepCounter.NO_RAW -> {
                0
            }

            raw < previous -> {
                0
            }

            else -> {
                val delta = (raw - previous).toInt()
                if (delta in 1..maxDelta) delta else 0
            }
        }
    }

    /** Source already reports steps (step detector, accelerometer): only clamp the range. */
    fun onDelta(
        delta: Int,
        maxDelta: Int,
    ): Int = delta.coerceIn(0, maxDelta)
}
