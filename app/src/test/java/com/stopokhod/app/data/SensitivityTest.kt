package com.stopokhod.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitivityTest {

    @Test
    fun `фильтр мусора растёт с чувствительностью`() {
        assertEquals(248f, Sensitivity.maxDelta(1), 0.01f)
        assertEquals(5_000f, Sensitivity.maxDelta(100), 0.01f)
        assertTrue(Sensitivity.maxDelta(80) > Sensitivity.maxDelta(20))
    }

    @Test
    fun `порог акселерометра падает с чувствительностью`() {
        assertTrue(Sensitivity.accelThreshold(100) < Sensitivity.accelThreshold(1))
        assertEquals(2.4f - 0.016f * 1, Sensitivity.accelThreshold(1), 0.0001f)
        assertEquals(0.8f, Sensitivity.accelThreshold(100), 0.0001f)
    }

    @Test
    fun `интервал между шагами уменьшается с чувствительностью`() {
        assertTrue(Sensitivity.minStepIntervalMs(50) > Sensitivity.minStepIntervalMs(90))
        assertEquals(517L, Sensitivity.minStepIntervalMs(1))
        assertEquals(220L, Sensitivity.minStepIntervalMs(100))
        assertTrue(Sensitivity.minStepIntervalMs(10_000) >= 180L)
    }

    @Test
    fun `значения вне диапазона зажимаются`() {
        assertEquals(Sensitivity.maxDelta(Sensitivity.MIN), Sensitivity.maxDelta(-50), 0.01f)
        assertEquals(Sensitivity.maxDelta(Sensitivity.MAX), Sensitivity.maxDelta(1000), 0.01f)
    }
}
