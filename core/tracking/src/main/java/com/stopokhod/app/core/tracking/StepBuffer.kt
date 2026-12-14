package com.stopokhod.app.core.tracking

/**
 * Batches single steps and throttles notification updates.
 *
 * All methods must be called from the sensor thread. [now] is injectable for tests; production
 * uses the monotonic `elapsedRealtime` clock (docs/AUDIT.md O2).
 */
internal class StepBuffer(
    private val now: () -> Long = android.os.SystemClock::elapsedRealtime,
    private val flush: (Int) -> Unit,
    private val notify: () -> Unit,
) {
    private var pendingSteps = 0
    private var stepsSinceNotify = 0
    private var lastFlushAt = 0L
    private var lastNotifiedAt = 0L
    private var lastNotifiedSteps = -1

    fun addSteps(delta: Int) {
        pendingSteps += delta
        stepsSinceNotify += delta
        val current = now()
        val notifyDue =
            current - lastNotifiedAt >= NOTIFY_INTERVAL_MS || stepsSinceNotify >= NOTIFY_STEP_DELTA
        if (notifyDue || current - lastFlushAt >= FLUSH_INTERVAL_MS) {
            flushPending(force = notifyDue)
            if (notifyDue) {
                lastNotifiedAt = current
                stepsSinceNotify = 0
                notify()
            }
        }
    }

    /** Called after a cumulative counter event with the current total for today. */
    fun notifyCounter(currentSteps: Int) {
        val current = now()
        val due =
            current - lastNotifiedAt >= NOTIFY_INTERVAL_MS ||
                lastNotifiedSteps < 0 ||
                currentSteps - lastNotifiedSteps >= NOTIFY_STEP_DELTA
        if (!due) return
        lastNotifiedAt = current
        lastNotifiedSteps = currentSteps
        notify()
    }

    fun flushNow() {
        flushPending(force = true)
    }

    private fun flushPending(force: Boolean) {
        if (pendingSteps == 0) return
        val current = now()
        if (!force && current - lastFlushAt < FLUSH_INTERVAL_MS) return
        val batch = pendingSteps
        pendingSteps = 0
        lastFlushAt = current
        flush(batch)
    }

    private companion object {
        const val NOTIFY_INTERVAL_MS = 30_000L
        const val NOTIFY_STEP_DELTA = 100
        const val FLUSH_INTERVAL_MS = 3_000L
    }
}
