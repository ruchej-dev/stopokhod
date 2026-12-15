package com.stopokhod.app.core.workout

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.stopokhod.app.core.model.CalibrationRunState
import com.stopokhod.app.core.model.TrackingFailure
import com.stopokhod.app.core.model.WorkoutPlan
import com.stopokhod.app.core.model.WorkoutState
import com.stopokhod.app.core.sensor.DeviceCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * [WorkoutController] backed by [WorkoutService].
 *
 * Permission and sensor checks happen before the foreground service is requested, so a missing
 * permission surfaces as [WorkoutState.Failed] instead of a refused service start.
 */
internal class ServiceWorkoutController
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val store: WorkoutStateStore,
        private val capabilities: DeviceCapabilities,
    ) : WorkoutController {
        override fun startWorkout(plan: WorkoutPlan) {
            if (!canStart()) return
            val intent =
                Intent(context, WorkoutService::class.java)
                    .setAction(WorkoutIntents.ACTION_START)
                    .putExtra(WorkoutIntents.EXTRA_KIND, plan.kind.name)
                    .putExtra(
                        WorkoutIntents.EXTRA_LAP_LENGTH_METERS,
                        plan.lapLengthMeters ?: WorkoutIntents.NO_AUTO_LAP,
                    ).putExtra(WorkoutIntents.EXTRA_AUTO_LAP, plan.autoLap)
                    .putExtra(WorkoutIntents.EXTRA_GOAL_LAPS, plan.goalLaps ?: WorkoutIntents.NO_GOAL_LAPS)
                    .putExtra(WorkoutIntents.EXTRA_RECORD_ROUTE, plan.recordRoute)
                    .putExtra(WorkoutIntents.EXTRA_USE_GPS_DISTANCE, plan.useGpsDistance)
            startForegroundService(intent)
        }

        override fun pause() = sendCommand(WorkoutIntents.ACTION_PAUSE)

        override fun resume() = sendCommand(WorkoutIntents.ACTION_RESUME)

        override fun lap() = sendCommand(WorkoutIntents.ACTION_LAP)

        override fun finish() = sendCommand(WorkoutIntents.ACTION_FINISH)

        override fun startCalibration() {
            if (!canStart()) return
            val intent = Intent(context, WorkoutService::class.java).setAction(WorkoutIntents.ACTION_START_CALIBRATION)
            startForegroundService(intent)
        }

        override fun stopCalibration() = sendCommand(WorkoutIntents.ACTION_STOP_CALIBRATION)

        override fun acknowledgeCalibration() {
            val current = store.calibration.value
            if (current is CalibrationRunState.Finished || current is CalibrationRunState.Failed) {
                store.setCalibration(CalibrationRunState.Idle)
            }
        }

        override fun cancelCalibration() {
            sendCommand(WorkoutIntents.ACTION_CANCEL_CALIBRATION)
            store.setCalibration(CalibrationRunState.Idle)
        }

        override fun dismissFailure() {
            if (store.workout.value is WorkoutState.Failed) store.setWorkout(WorkoutState.Idle)
        }

        private fun canStart(): Boolean {
            if (!WorkoutPermissions.hasActivityRecognition(context)) {
                store.setWorkout(WorkoutState.Failed(TrackingFailure.MISSING_PERMISSION))
                return false
            }
            if (!capabilities.hasAnySource) {
                store.setWorkout(WorkoutState.Failed(TrackingFailure.NO_SENSOR))
                return false
            }
            return true
        }

        private fun startForegroundService(intent: Intent) {
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Cannot start the workout service", e)
                store.setWorkout(WorkoutState.Failed(TrackingFailure.START_REJECTED))
            } catch (e: SecurityException) {
                Log.w(TAG, "Missing permission to start the workout service", e)
                store.setWorkout(WorkoutState.Failed(TrackingFailure.MISSING_PERMISSION))
            }
        }

        private fun sendCommand(action: String) {
            try {
                context.startService(Intent(context, WorkoutService::class.java).setAction(action))
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Cannot send $action to the workout service", e)
            } catch (e: SecurityException) {
                Log.w(TAG, "Missing permission to send $action to the workout service", e)
            }
        }

        private companion object {
            const val TAG = "WorkoutController"
        }
    }
