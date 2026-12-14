package com.stopokhod.app.core.data.tracking

/**
 * User-facing control over step tracking.
 *
 * The interface lives in `core:data` so feature modules can trigger start and stop without
 * depending on the service module; the implementation in `core:tracking` owns the service and
 * persists the user's pause choice (docs/REFACTOR_PLAN.md R3.4).
 */
interface TrackingController {
    /**
     * Resumes tracking for app start, resume or reboot: no-op when the user paused tracking or
     * the permission is missing, so automatic callers never override an explicit user choice.
     */
    suspend fun startIfAllowed()

    /** Explicit user action: resume counting. */
    suspend fun start()

    /** Explicit user action: pause counting and stop the service. */
    suspend fun stop()
}
