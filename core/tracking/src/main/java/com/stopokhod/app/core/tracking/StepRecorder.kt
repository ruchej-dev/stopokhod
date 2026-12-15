package com.stopokhod.app.core.tracking

import android.os.Looper
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.debug.StepDebugSink
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.sensor.StepOutput

/**
 * Routes sensor output into the repository and the batching buffer.
 *
 * Debug builds assert that callbacks arrive on the sensor thread rather than the main thread
 * (docs/AUDIT.md O1).
 */
internal class StepRecorder(
    private val steps: StepRepository,
    private val sensitivity: () -> Sensitivity,
    private val buffer: StepBuffer,
    private val debug: StepDebugSink? = null,
) : StepOutput {
    override fun onRawCounter(raw: Float) {
        checkSensorThread()
        val today = steps.onRawCounter(raw, sensitivity())
        debug?.recordRawCounter(raw, today)
        buffer.notifyCounter(today)
    }

    override fun onSteps(delta: Int) {
        checkSensorThread()
        debug?.recordStepDelta(delta, steps.today.value.steps)
        buffer.addSteps(delta)
    }

    private fun checkSensorThread() {
        if (BuildConfig.DEBUG) {
            check(Looper.myLooper() != Looper.getMainLooper()) {
                "Sensor callbacks must not run on the main thread"
            }
        }
    }
}
