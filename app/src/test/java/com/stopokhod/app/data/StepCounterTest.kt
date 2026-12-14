package com.stopokhod.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StepCounterTest {

    private val counter = StepCounter()

    @Test
    fun `первое событие не добавляет шагов`() {
        val update = counter.onRaw(StepCounter.State(), raw = 12_345f, day = "2024-05-01")

        assertEquals(0, update.state.steps)
        assertEquals(12_345f, update.state.lastRaw, 0.001f)
        assertNull(update.closedDay)
    }

    @Test
    fun `шаги растут на приращение счётчика`() {
        var state = counter.onRaw(StepCounter.State(), 1_000f, "2024-05-01").state
        state = counter.onRaw(state, 1_100f, "2024-05-01").state
        state = counter.onRaw(state, 1_280f, "2024-05-01").state

        assertEquals(280, state.steps)
    }

    @Test
    fun `повторное значение не добавляет шагов`() {
        var state = counter.onRaw(StepCounter.State(), 1_000f, "2024-05-01").state
        state = counter.onRaw(state, 1_000f, "2024-05-01").state

        assertEquals(0, state.steps)
    }

    @Test
    fun `перезагрузка сбрасывает счётчик и не считается шагами`() {
        var state = counter.onRaw(StepCounter.State(), 5_000f, "2024-05-01").state
        state = counter.onRaw(state, 5_200f, "2024-05-01").state
        assertEquals(200, state.steps)

        // Телефон перезагрузили: счётчик начался с 20.
        val afterReboot = counter.onRaw(state, 20f, "2024-05-01")

        assertEquals(220, afterReboot.state.steps)
        assertEquals(20f, afterReboot.state.lastRaw, 0.001f)
    }

    @Test
    fun `смена суток закрывает предыдущий день и обнуляет счётчик`() {
        var state = counter.onRaw(StepCounter.State(), 1_000f, "2024-05-01").state
        state = counter.onRaw(state, 1_500f, "2024-05-01").state
        assertEquals(500, state.steps)

        val nextDay = counter.onRaw(state, 1_600f, "2024-05-02")

        assertEquals("2024-05-01", nextDay.closedDay)
        assertEquals(500, nextDay.closedSteps)
        assertEquals(0, nextDay.state.steps)
        assertEquals("2024-05-02", nextDay.state.day)
    }

    @Test
    fun `мусорный скачок сенсора игнорируется`() {
        var state = counter.onRaw(StepCounter.State(), 1_000f, "2024-05-01").state
        state = counter.onRaw(state, 500_000f, "2024-05-01").state

        assertEquals(0, state.steps)
        // сырое значение всё равно запоминаем, чтобы не тянуть ошибку дальше
        assertEquals(500_000f, state.lastRaw, 0.001f)
    }

    @Test
    fun `шаги продолжают считаться после мусорного скачка`() {
        var state = counter.onRaw(StepCounter.State(), 1_000f, "2024-05-01").state
        state = counter.onRaw(state, 500_000f, "2024-05-01").state
        state = counter.onRaw(state, 500_100f, "2024-05-01").state

        assertEquals(100, state.steps)
    }

    @Test
    fun `источник готовых шагов добавляет приращение`() {
        val update = counter.onDelta(StepCounter.State(), delta = 42, day = "2024-05-01")

        assertEquals(42, update.state.steps)
        assertEquals("2024-05-01", update.state.day)
    }

    @Test
    fun `готовые шаги уважают смену суток`() {
        var state = counter.onDelta(StepCounter.State(), 100, "2024-05-01").state
        val nextDay = counter.onDelta(state, 7, "2024-05-02")

        assertEquals("2024-05-01", nextDay.closedDay)
        assertEquals(100, nextDay.closedSteps)
        assertEquals(7, nextDay.state.steps)
        state = nextDay.state
        assertEquals(7, state.steps)
    }

    @Test
    fun `готовые шаги отсекаются по максимуму чувствительности`() {
        val update = counter.onDelta(StepCounter.State(), delta = 10_000, day = "2024-05-01", maxDelta = 500)

        assertEquals(500, update.state.steps)
    }

    @Test
    fun `отрицательное приращение игнорируется`() {
        val update = counter.onDelta(StepCounter.State(), delta = -30, day = "2024-05-01")

        assertEquals(0, update.state.steps)
    }
}
