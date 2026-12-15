package com.stopokhod.app.core.workout

import com.stopokhod.app.core.model.CalibrationRunState
import com.stopokhod.app.core.model.LapMeasureState
import com.stopokhod.app.core.model.WorkoutState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * In-memory source of truth for the live workout and calibration run, fed by [WorkoutService] and
 * observed by the Workout screen (docs/REFACTOR_PLAN.md R3.4 pattern).
 */
@Singleton
class WorkoutStateStore
    @Inject
    constructor() {
        private val _workout = MutableStateFlow<WorkoutState>(WorkoutState.Idle)
        val workout: StateFlow<WorkoutState> = _workout.asStateFlow()

        private val _calibration = MutableStateFlow<CalibrationRunState>(CalibrationRunState.Idle)
        val calibration: StateFlow<CalibrationRunState> = _calibration.asStateFlow()

        private val _lapMeasure = MutableStateFlow<LapMeasureState>(LapMeasureState.Idle)
        val lapMeasure: StateFlow<LapMeasureState> = _lapMeasure.asStateFlow()

        private val _finishedSessionId = MutableStateFlow<Long?>(null)

        /** Id of the session just persisted; the Workout screen opens its details once and clears it. */
        val finishedSessionId: StateFlow<Long?> = _finishedSessionId.asStateFlow()

        fun setWorkout(state: WorkoutState) {
            _workout.value = state
        }

        fun setCalibration(state: CalibrationRunState) {
            _calibration.value = state
        }

        fun setLapMeasure(state: LapMeasureState) {
            _lapMeasure.value = state
        }

        fun setFinishedSessionId(id: Long?) {
            _finishedSessionId.value = id
        }
    }
