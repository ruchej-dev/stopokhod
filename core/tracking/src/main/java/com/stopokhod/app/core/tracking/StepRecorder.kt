package com.stopokhod.app.core.tracking

import android.os.Looper
import com.stopokhod.app.core.data.StepRepository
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
) : StepOutput {
    override fun onRawCounter(raw: Float) {
        checkSensorThread()
        buffer.notifyCounter(steps.onRawCounter(raw, sensitivity()))
    }

    override fun onSteps(delta: Int) {
        checkSensorThread()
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
