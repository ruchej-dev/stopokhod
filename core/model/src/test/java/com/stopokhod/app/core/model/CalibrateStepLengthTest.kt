package com.stopokhod.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step length calibration math: single rounds, range checks and multi-round aggregation. */
class CalibrateStepLengthTest {
    private val calibration = CalibrateStepLength()

    @Test
    fun `a round divides the distance by the counted steps`() {
        val outcome = calibration.evaluate(CalibrationRound(distanceMeters = 100f, steps = 132))

        assertTrue(outcome is CalibrationOutcome.Valid)
        assertEquals(75.76f, (outcome as CalibrationOutcome.Valid).stepLengthCm, 0.01f)
    }

    @Test
    fun `zero steps is reported as no steps`() {
        assertEquals(CalibrationOutcome.NoSteps, calibration.evaluate(CalibrationRound(100f, 0)))
    }

    @Test
    fun `an implausible result is reported as out of range`() {
        val outcome = calibration.evaluate(CalibrationRound(distanceMeters = 10f, steps = 1_000))

        assertTrue(outcome is CalibrationOutcome.OutOfRange)
        assertEquals(1f, (outcome as CalibrationOutcome.OutOfRange).stepLengthCm, 0.001f)
    }

    @Test
    fun `a summary needs at least two valid rounds`() {
        assertNull(calibration.summarise(emptyList()))
        assertNull(calibration.summarise(listOf(CalibrationRound(100f, 133))))
        assertNull(calibration.summarise(listOf(CalibrationRound(100f, 133), CalibrationRound(100f, 0))))
    }

    @Test
    fun `the summary uses the median and reports the spread`() {
        val rounds =
            listOf(
                CalibrationRound(100f, 133), // 75.19 cm
                CalibrationRound(100f, 125), // 80.00 cm
                CalibrationRound(100f, 132), // 75.76 cm
            )

        val summary = calibration.summarise(rounds)!!

        assertEquals(3, summary.rounds)
        assertEquals(75.76f, summary.stepLengthCm, 0.01f)
        assertEquals(75.19f, summary.minStepLengthCm, 0.01f)
        assertEquals(80.0f, summary.maxStepLengthCm, 0.01f)
        assertEquals(6.35f, summary.spreadPercent, 0.1f)
    }

    @Test
    fun `even number of rounds averages the two middle values`() {
        val rounds = listOf(CalibrationRound(100f, 125), CalibrationRound(100f, 133))

        val summary = calibration.summarise(rounds)!!

        assertEquals((80f + 75.18797f) / 2f, summary.stepLengthCm, 0.01f)
    }
}
