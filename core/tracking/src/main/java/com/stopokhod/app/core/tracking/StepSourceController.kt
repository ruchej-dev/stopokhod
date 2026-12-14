package com.stopokhod.app.core.tracking

import android.os.Handler
import android.util.Log
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.sensor.StepOutput
import com.stopokhod.app.core.sensor.StepSource
import com.stopokhod.app.core.sensor.StepSourceFactory

/**
 * Owns the active [StepSource]: picks one through the factory, (re)registers it and stops it.
 *
 * The service never inspects sensor types; [onActiveSource] reports the source for the UI state.
 */
internal class StepSourceController(
    private val sources: StepSourceFactory,
    private val sensitivity: () -> Sensitivity,
    private val handler: Handler,
    private val output: StepOutput,
    private val onActiveSource: (StepSourceType?) -> Unit,
) {
    private var source: StepSource? = null

    val activeType: StepSourceType? get() = source?.type

    fun arm(): Boolean {
        stop()
        val created =
            sources.create(sensitivity = sensitivity(), handler = handler, output = output)
        if (created == null || !created.start()) {
            Log.w(TAG, "No usable step source")
            onActiveSource(null)
            return false
        }
        source = created
        onActiveSource(created.type)
        Log.i(TAG, "Step source: ${created.type.name}")
        return true
    }

    fun rearmIfAccelerometer() {
        if (activeType == StepSourceType.ACCELEROMETER) arm()
    }

    fun stop() {
        source?.stop()
        source = null
    }

    private companion object {
        const val TAG = "StepCounterService"
    }
}
