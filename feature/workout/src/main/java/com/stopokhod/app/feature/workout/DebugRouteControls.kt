package com.stopokhod.app.feature.workout

/**
 * Hook for the debug-only generator of sample workout routes with GPS tracks.
 *
 * Debug builds bind an implementation that stores two sessions in history; release builds bind
 * a no-op and the panel itself lives only in the debug source set (docs/AUDIT.md L10).
 */
fun interface DebugRouteControls {
    fun addTestRoutes()
}
