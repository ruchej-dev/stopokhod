package com.stopokhod.app.core.workout

import com.stopokhod.app.core.model.WorkoutPlan

/**
 * User-facing control over the workout foreground service.
 *
 * Methods return immediately: the service reports state and failures through [WorkoutStateStore],
 * so screens never block on sensor or platform calls (docs/AGENTS.md §4 rule 14).
 */
interface WorkoutController {
    /** Starts a workout with the selected plan. */
    fun startWorkout(plan: WorkoutPlan)

    fun pause()

    fun resume()

    /** Closes the current lap manually. */
    fun lap()

    /** Finishes the active workout and saves it to history. */
    fun finish()

    fun startCalibration()

    /** Stops counting and hands the final step count to the calibration screen. */
    fun stopCalibration()

    /** Marks the finished calibration run as consumed. */
    fun acknowledgeCalibration()

    /** Stops counting and discards the run without producing a round. */
    fun cancelCalibration()

    /** Clears a previous start failure so the screen returns to its normal state. */
    fun dismissFailure()
}
