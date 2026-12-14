package com.stopokhod.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitivityTest {
    @Test
    fun `the junk filter widens with sensitivity`() {
        assertEquals(248, Sensitivity.of(1).maxDelta())
        assertEquals(5_000, Sensitivity.of(100).maxDelta())
        assertTrue(Sensitivity.of(80).maxDelta() > Sensitivity.of(20).maxDelta())
    }

    @Test
    fun `the accelerometer threshold drops with sensitivity`() {
        assertTrue(Sensitivity.of(100).accelThreshold() < Sensitivity.of(1).accelThreshold())
        assertEquals(2.4f - 0.016f * 1, Sensitivity.of(1).accelThreshold(), 0.0001f)
        assertEquals(0.8f, Sensitivity.of(100).accelThreshold(), 0.0001f)
    }

    @Test
    fun `the minimum step interval shrinks with sensitivity`() {
        assertTrue(Sensitivity.of(50).minStepIntervalMs() > Sensitivity.of(90).minStepIntervalMs())
        assertEquals(517L, Sensitivity.of(1).minStepIntervalMs())
        assertEquals(220L, Sensitivity.of(100).minStepIntervalMs())
        assertTrue(Sensitivity.of(100).minStepIntervalMs() >= 180L)
    }

    @Test
    fun `values outside the range are clamped`() {
        assertEquals(Sensitivity.Range.first, Sensitivity.of(-50).value)
        assertEquals(Sensitivity.Range.last, Sensitivity.of(10_000).value)
    }

    @Test
    fun `the band is split into thirds of the range`() {
        assertEquals(SensitivityBand.LOW, Sensitivity.of(Sensitivity.Range.first).band())
        assertEquals(SensitivityBand.LOW, Sensitivity.of(34).band())
        assertEquals(SensitivityBand.MEDIUM, Sensitivity.of(35).band())
        assertEquals(SensitivityBand.MEDIUM, Sensitivity.of(66).band())
        assertEquals(SensitivityBand.HIGH, Sensitivity.of(67).band())
        assertEquals(SensitivityBand.HIGH, Sensitivity.of(Sensitivity.Range.last).band())
    }

    @Test
    fun `the default is inside the range`() {
        assertTrue(Sensitivity.Default.value in Sensitivity.Range)
    }
}
