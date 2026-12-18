package com.stopokhod.app.core.workout

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.model.CalibrationRunState
import com.stopokhod.app.core.model.LapMeasureState
import com.stopokhod.app.core.model.TrackingFailure
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutPlan
import com.stopokhod.app.core.model.WorkoutState
import com.stopokhod.app.core.sensor.DeviceCapabilities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Permission/sensor preconditions and intents of the workout controller. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
)
class ServiceWorkoutControllerTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val store = WorkoutStateStore()

    @Before
    fun setUp() {
        shadowOf(application).denyPermissions(Manifest.permission.ACTIVITY_RECOGNITION)
    }

    private fun controller(sensor: Boolean = true) =
        ServiceWorkoutController(
            context = application,
            store = store,
            capabilities = capabilities(sensor),
        )

    @Test
    fun `a missing permission is reported instead of starting the service`() {
        controller().startWorkout(WorkoutPlan())

        assertEquals(WorkoutState.Failed(TrackingFailure.MISSING_PERMISSION), store.workout.value)
        assertNull(shadowOf(application).nextStartedService)
    }

    @Test
    fun `a device without step sensors is reported instead of starting the service`() {
        shadowOf(application).grantPermissions(Manifest.permission.ACTIVITY_RECOGNITION)

        controller(sensor = false).startWorkout(WorkoutPlan())

        assertEquals(WorkoutState.Failed(TrackingFailure.NO_SENSOR), store.workout.value)
        assertNull(shadowOf(application).nextStartedService)
    }

    @Test
    fun `startWorkout starts the foreground service with a free workout plan`() {
        shadowOf(application).grantPermissions(Manifest.permission.ACTIVITY_RECOGNITION)

        controller().startWorkout(WorkoutPlan())

        val intent = shadowOf(application).nextStartedService
        assertNotNull(intent)
        assertEquals(WorkoutService::class.java.name, intent.component?.className)
        assertEquals(WorkoutIntents.ACTION_START, intent.action)
        assertEquals(WorkoutKind.FREE.name, intent.getStringExtra(WorkoutIntents.EXTRA_KIND))
        assertEquals(
            WorkoutIntents.NO_AUTO_LAP,
            intent.getFloatExtra(WorkoutIntents.EXTRA_LAP_LENGTH_METERS, 0f),
            0.001f,
        )
        assertEquals(WorkoutIntents.NO_GOAL_LAPS, intent.getIntExtra(WorkoutIntents.EXTRA_GOAL_LAPS, 0))
        assertEquals(false, intent.getBooleanExtra(WorkoutIntents.EXTRA_RECORD_ROUTE, false))
        assertEquals(false, intent.getBooleanExtra(WorkoutIntents.EXTRA_USE_GPS_DISTANCE, false))
        assertNull(store.workout.value.let { it as? WorkoutState.Failed })
    }

    @Test
    fun `a lap workout plan carries lap length auto lap and goal`() {
        shadowOf(application).grantPermissions(Manifest.permission.ACTIVITY_RECOGNITION)

        controller().startWorkout(
            WorkoutPlan(
                kind = WorkoutKind.LAPS,
                lapLengthMeters = 400f,
                autoLap = true,
                goalLaps = 10,
                recordRoute = true,
                useGpsDistance = false,
            ),
        )

        val intent = shadowOf(application).nextStartedService
        assertEquals(WorkoutKind.LAPS.name, intent.getStringExtra(WorkoutIntents.EXTRA_KIND))
        assertEquals(400f, intent.getFloatExtra(WorkoutIntents.EXTRA_LAP_LENGTH_METERS, 0f), 0.001f)
        assertEquals(true, intent.getBooleanExtra(WorkoutIntents.EXTRA_AUTO_LAP, false))
        assertEquals(10, intent.getIntExtra(WorkoutIntents.EXTRA_GOAL_LAPS, 0))
        assertEquals(true, intent.getBooleanExtra(WorkoutIntents.EXTRA_RECORD_ROUTE, false))
        assertEquals(false, intent.getBooleanExtra(WorkoutIntents.EXTRA_USE_GPS_DISTANCE, false))
    }

    @Test
    fun `a free workout can record the route and use gps distance`() {
        shadowOf(application).grantPermissions(Manifest.permission.ACTIVITY_RECOGNITION)

        controller().startWorkout(
            WorkoutPlan(
                kind = WorkoutKind.FREE,
                recordRoute = true,
                useGpsDistance = true,
            ),
        )

        val intent = shadowOf(application).nextStartedService
        assertEquals(true, intent.getBooleanExtra(WorkoutIntents.EXTRA_RECORD_ROUTE, false))
        assertEquals(true, intent.getBooleanExtra(WorkoutIntents.EXTRA_USE_GPS_DISTANCE, false))
    }

    @Test
    fun `startCalibration starts the foreground service in calibration mode`() {
        shadowOf(application).grantPermissions(Manifest.permission.ACTIVITY_RECOGNITION)

        controller().startCalibration()

        val intent = shadowOf(application).nextStartedService
        assertNotNull(intent)
        assertEquals(WorkoutIntents.ACTION_START_CALIBRATION, intent.action)
    }

    @Test
    fun `session commands are sent to the service`() {
        val controller = controller()

        controller.pause()
        controller.resume()
        controller.lap()
        controller.finish()
        controller.stopCalibration()

        val actions =
            generateSequence { shadowOf(application).nextStartedService?.action }.toList()
        assertEquals(
            listOf(
                WorkoutIntents.ACTION_PAUSE,
                WorkoutIntents.ACTION_RESUME,
                WorkoutIntents.ACTION_LAP,
                WorkoutIntents.ACTION_FINISH,
                WorkoutIntents.ACTION_STOP_CALIBRATION,
            ),
            actions,
        )
    }

    @Test
    fun `acknowledgeCalibration clears only a finished or failed run`() {
        val controller = controller()

        store.setCalibration(CalibrationRunState.Running(5, 1_000L))
        controller.acknowledgeCalibration()
        assertEquals(CalibrationRunState.Running(5, 1_000L), store.calibration.value)

        store.setCalibration(CalibrationRunState.Finished(5, 2_000L))
        controller.acknowledgeCalibration()
        assertEquals(CalibrationRunState.Idle, store.calibration.value)
    }

    @Test
    fun `cancelCalibration stops the run and clears the state`() {
        store.setCalibration(CalibrationRunState.Running(5, 1_000L))

        controller().cancelCalibration()

        assertEquals(CalibrationRunState.Idle, store.calibration.value)
        assertEquals(WorkoutIntents.ACTION_CANCEL_CALIBRATION, shadowOf(application).nextStartedService?.action)
    }

    @Test
    fun `dismissFailure returns the workout state to idle`() {
        store.setWorkout(WorkoutState.Failed(TrackingFailure.START_REJECTED))

        controller().dismissFailure()

        assertEquals(WorkoutState.Idle, store.workout.value)
    }

    @Test
    fun `a lap measurement without location permission fails without starting the service`() {
        shadowOf(application).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(application).denyPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)

        controller().startLapMeasurement()

        assertEquals(
            LapMeasureState.Failed(TrackingFailure.MISSING_PERMISSION),
            store.lapMeasure.value,
        )
        assertNull(shadowOf(application).nextStartedService)
    }

    @Test
    fun `a lap measurement with location permission starts the service action`() {
        shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

        controller().startLapMeasurement()

        val intent = shadowOf(application).nextStartedService
        assertNotNull(intent)
        assertEquals(WorkoutService::class.java.name, intent.component?.className)
        assertEquals(WorkoutIntents.ACTION_START_LAP_MEASURE, intent.action)
    }

    @Test
    fun `a lap measurement with approximate location only fails without starting the service`() {
        shadowOf(application).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        shadowOf(application).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

        controller().startLapMeasurement()

        assertEquals(
            LapMeasureState.Failed(TrackingFailure.MISSING_PERMISSION),
            store.lapMeasure.value,
        )
        assertNull(shadowOf(application).nextStartedService)
    }

    @Test
    fun `lap measurement commands are sent to the service`() {
        val controller = controller()

        controller.pauseLapMeasurement()
        controller.resumeLapMeasurement()
        controller.finishLapMeasurement()
        controller.cancelLapMeasurement()

        val actions =
            generateSequence { shadowOf(application).nextStartedService?.action }.toList()
        assertEquals(
            listOf(
                WorkoutIntents.ACTION_PAUSE_LAP_MEASURE,
                WorkoutIntents.ACTION_RESUME_LAP_MEASURE,
                WorkoutIntents.ACTION_FINISH_LAP_MEASURE,
                WorkoutIntents.ACTION_CANCEL_LAP_MEASURE,
            ),
            actions,
        )
        assertEquals(LapMeasureState.Idle, store.lapMeasure.value)
    }

    @Test
    fun `acknowledgeLapMeasurement clears only a finished or failed result`() {
        val controller = controller()

        store.setLapMeasure(LapMeasureState.Active(1_000L, 50f, 4f, false, 5))
        controller.acknowledgeLapMeasurement()
        assertEquals(
            LapMeasureState.Active(1_000L, 50f, 4f, false, 5),
            store.lapMeasure.value,
        )

        store.setLapMeasure(LapMeasureState.Finished(384f, 180_000L))
        controller.acknowledgeLapMeasurement()
        assertEquals(LapMeasureState.Idle, store.lapMeasure.value)
    }

    private fun capabilities(sensor: Boolean) =
        DeviceCapabilities(
            hasStepCounter = sensor,
            hasStepDetector = false,
            hasAccelerometer = false,
            hasSignificantMotion = false,
            hasGyroscope = false,
            hasHeartRate = false,
            stepSensorName = null,
            stepSensorVendor = null,
        )
}
