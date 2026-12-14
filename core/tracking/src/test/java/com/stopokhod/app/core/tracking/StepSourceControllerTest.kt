package com.stopokhod.app.core.tracking

import android.os.Handler
import android.os.Looper
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.sensor.StepOutput
import com.stopokhod.app.core.sensor.StepSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Source selection, re-arming and failure reporting of the service (docs/REFACTOR_PLAN.md R3.3). */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
)
class StepSourceControllerTest {
    private val output =
        object : StepOutput {
            override fun onRawCounter(raw: Float) = Unit

            override fun onSteps(delta: Int) = Unit
        }
    private val handler = Handler(Looper.getMainLooper())
    private val reported = mutableListOf<StepSourceType?>()
    private val created = mutableListOf<FakeSource>()

    private fun controller(create: (Sensitivity, Handler, StepOutput) -> StepSource?) =
        StepSourceController(
            createSource = create,
            sensitivity = { Sensitivity.Default },
            handler = handler,
            output = output,
            onActiveSource = { reported += it },
        )

    @Test
    fun `arm starts the source and reports its type`() {
        val source = FakeSource(StepSourceType.STEP_COUNTER)
        val controller = controller { _, _, _ -> source }

        assertTrue(controller.arm())
        assertTrue(source.started)
        assertEquals(StepSourceType.STEP_COUNTER, controller.activeType)
        assertEquals(listOf<StepSourceType?>(StepSourceType.STEP_COUNTER), reported)
    }

    @Test
    fun `no usable source reports no sensor`() {
        val controller = controller { _, _, _ -> null }

        assertFalse(controller.arm())
        assertNull(controller.activeType)
        assertEquals(listOf<StepSourceType?>(null), reported)
    }

    @Test
    fun `a source that fails to start is reported and not kept`() {
        val source = FakeSource(StepSourceType.ACCELEROMETER).apply { startResult = false }
        val controller = controller { _, _, _ -> source }

        assertFalse(controller.arm())
        assertNull(controller.activeType)
        assertEquals(listOf<StepSourceType?>(null), reported)
    }

    @Test
    fun `rearm rebuilds only the accelerometer source`() {
        var type = StepSourceType.ACCELEROMETER
        val controller =
            controller { _, _, _ ->
                FakeSource(type).also { created += it }
            }

        controller.arm()
        controller.rearmIfAccelerometer()
        assertEquals(2, created.size)
        assertTrue(created.first().stopped)

        type = StepSourceType.STEP_COUNTER
        controller.arm()
        controller.rearmIfAccelerometer()
        assertEquals(3, created.size)
    }

    @Test
    fun `stop stops the active source and clears the type`() {
        val source = FakeSource(StepSourceType.STEP_COUNTER)
        val controller = controller { _, _, _ -> source }
        controller.arm()

        controller.stop()

        assertTrue(source.stopped)
        assertNull(controller.activeType)
    }

    private class FakeSource(
        override val type: StepSourceType,
    ) : StepSource {
        var startResult = true
        var started = false
        var stopped = false

        override fun start(): Boolean {
            started = true
            return startResult
        }

        override fun stop() {
            stopped = true
        }

        override fun onSensorEvent(
            timestampNanos: Long,
            values: FloatArray,
        ) = Unit
    }
}
