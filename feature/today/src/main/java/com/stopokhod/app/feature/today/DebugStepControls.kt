package com.stopokhod.app.feature.today

/**
 * Hook for the debug-only demo controls that feed synthetic steps through the real counting path.
 *
 * Debug builds bind an implementation that adds steps to the repository; release builds bind a
 * no-op, and the panel itself lives only in the debug source set (docs/AUDIT.md L10).
 */
fun interface DebugStepControls {
    fun addSteps(delta: Int)
}
