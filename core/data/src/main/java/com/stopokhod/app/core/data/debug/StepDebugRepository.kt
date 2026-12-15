package com.stopokhod.app.core.data.debug

import com.stopokhod.app.core.model.StepDebugEvent
import com.stopokhod.app.core.model.StepDebugState
import kotlinx.coroutines.flow.StateFlow

/**
 * Non-blocking hook called from the sensor thread while debug mode is on.
 *
 * Implementations must never touch the disk or block the sensor thread; they accumulate the
 * event and persist it asynchronously only when recording is enabled.
 */
interface StepDebugSink {
    fun recordRawCounter(
        raw: Float,
        todaySteps: Int,
    )

    fun recordStepDelta(
        delta: Int,
        todaySteps: Int,
    )

    fun recordMotion(deviationMps2: Float)
}

/**
 * On-device step debug recorder: a runtime switch (no separate diagnostic build) that stores step
 * sensor events and accelerometer motion into a CSV report for investigating steps counted while
 * the phone lies still.
 */
interface StepDebugRepository : StepDebugSink {
    val state: StateFlow<StepDebugState>

    /** Starts loading the persisted switch and report; call once when the process starts. */
    fun initialize()

    /** Turns recording on/off. Turning on starts a fresh report; turning off keeps the data. */
    suspend fun setEnabled(enabled: Boolean): Result<Unit>

    /** Deletes the collected report and resets the summary. */
    suspend fun clear(): Result<Unit>

    /** Latest [limit] recorded events in chronological order. */
    suspend fun recentEvents(limit: Int = 100): List<StepDebugEvent>

    /** File name suggested to the system "save as" dialog. */
    fun suggestedExportFileName(): String

    /** Writes the full recorded report as CSV into the document URI the user picked. */
    suspend fun exportCsv(documentUri: String): Result<Int>
}
