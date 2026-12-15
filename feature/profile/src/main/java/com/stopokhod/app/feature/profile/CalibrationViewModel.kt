package com.stopokhod.app.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.CalibrateStepLength
import com.stopokhod.app.core.model.CalibrationOutcome
import com.stopokhod.app.core.model.CalibrationRound
import com.stopokhod.app.core.model.CalibrationRunState
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.workout.WorkoutController
import com.stopokhod.app.core.workout.WorkoutStateStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs

/**
 * Step length calibration screen: known distance + counted steps per round, aggregated over
 * several rounds and saved into the existing step length setting.
 *
 * The "reset calibration" action writes [StepLength.Default] back, which is exactly the setting
 * the app used before calibration existed.
 */
@Suppress("TooManyFunctions")
@HiltViewModel
class CalibrationViewModel
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val store: WorkoutStateStore,
        private val controller: WorkoutController,
    ) : ViewModel() {
        private val calibration = CalibrateStepLength()
        private val local = MutableStateFlow(LocalState())

        val uiState: StateFlow<CalibrationUiState> =
            combine(settings.settings, store.calibration, local) { userSettings, runState, localState ->
                toUiState(userSettings.stepLength.centimeters, runState, localState)
            }.stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                snapshot(),
            )

        init {
            viewModelScope.launch {
                store.calibration.collect { runState ->
                    when (runState) {
                        is CalibrationRunState.Finished -> {
                            onRunFinished(runState.steps)
                            controller.acknowledgeCalibration()
                        }

                        is CalibrationRunState.Failed -> {
                            local.update { it.copy(error = CalibrationError.Failed(runState.reason)) }
                            controller.acknowledgeCalibration()
                        }

                        else -> {
                            Unit
                        }
                    }
                }
            }
        }

        fun onDistanceChange(raw: String) {
            if (store.calibration.value is CalibrationRunState.Running) return
            val sanitized = raw.replace(',', '.').filter { it.isDigit() || it == '.' }.take(MAX_INPUT_LENGTH)
            val value = sanitized.toFloatOrNull()
            val invalid = value == null || value !in CalibrateStepLength.DistanceRange
            local.update { it.copy(distanceInput = sanitized, distanceInvalid = invalid, error = null) }
        }

        fun startRound() {
            if (store.calibration.value is CalibrationRunState.Running) return
            if (!isDistanceValid()) {
                local.update { it.copy(distanceInvalid = true) }
                return
            }
            local.update { it.copy(error = null, saved = false, resetDone = false, distanceInvalid = false) }
            controller.startCalibration()
        }

        fun finishRound() {
            if (store.calibration.value is CalibrationRunState.Running) controller.stopCalibration()
        }

        fun saveCalibration() {
            val summary = calibration.summarise(local.value.rounds) ?: return
            viewModelScope.launch {
                val result = settings.setStepLength(summary.stepLengthCm)
                local.update {
                    it.copy(
                        saved = result.isSuccess,
                        resetDone = false,
                        error = if (result.isFailure) CalibrationError.SaveFailed else null,
                    )
                }
            }
        }

        fun resetCalibration() {
            viewModelScope.launch {
                val result = settings.setStepLength(StepLength.Default.centimeters)
                local.update {
                    it.copy(
                        rounds = emptyList(),
                        saved = false,
                        resetDone = result.isSuccess,
                        error = if (result.isFailure) CalibrationError.SaveFailed else null,
                    )
                }
            }
        }

        override fun onCleared() {
            if (store.calibration.value is CalibrationRunState.Running) controller.cancelCalibration()
            super.onCleared()
        }

        private fun onRunFinished(steps: Int) {
            val distance = local.value.distanceInput.toFloatOrNull()
            if (distance == null || distance !in CalibrateStepLength.DistanceRange) {
                local.update { it.copy(distanceInvalid = true) }
                return
            }
            val round = CalibrationRound(distanceMeters = distance, steps = steps)
            when (val outcome = calibration.evaluate(round)) {
                CalibrationOutcome.NoSteps -> {
                    local.update { it.copy(error = CalibrationError.NoSteps) }
                }

                is CalibrationOutcome.OutOfRange -> {
                    local.update { it.copy(error = CalibrationError.OutOfRange(outcome.stepLengthCm)) }
                }

                is CalibrationOutcome.Valid -> {
                    local.update {
                        it.copy(rounds = it.rounds + round, error = null, saved = false, resetDone = false)
                    }
                }
            }
        }

        private fun isDistanceValid(): Boolean {
            val value = local.value.distanceInput.toFloatOrNull()
            return value != null && value in CalibrateStepLength.DistanceRange
        }

        private fun toUiState(
            currentStepLengthCm: Float,
            runState: CalibrationRunState,
            localState: LocalState,
        ): CalibrationUiState {
            val running = runState as? CalibrationRunState.Running
            val roundsUi =
                localState.rounds.mapIndexedNotNull { index, round ->
                    val outcome = calibration.evaluate(round)
                    (outcome as? CalibrationOutcome.Valid)?.let { valid ->
                        CalibrationRoundUi(
                            index = index + 1,
                            distanceMeters = round.distanceMeters,
                            steps = round.steps,
                            stepLengthCm = valid.stepLengthCm,
                        )
                    }
                }
            val summary = calibration.summarise(localState.rounds)
            return CalibrationUiState(
                currentStepLengthCm = currentStepLengthCm,
                defaultStepLengthCm = StepLength.Default.centimeters,
                isDefault = abs(currentStepLengthCm - StepLength.Default.centimeters) < DEFAULT_TOLERANCE,
                distanceInput = localState.distanceInput,
                distanceInvalid = localState.distanceInvalid,
                running = running != null,
                runSteps = running?.steps ?: 0,
                runElapsedMs = running?.elapsedMs ?: 0L,
                rounds = roundsUi.toImmutableList(),
                summary =
                    summary?.let {
                        CalibrationSummaryUi(
                            stepLengthCm = it.stepLengthCm,
                            spreadPercent = it.spreadPercent,
                            rounds = it.rounds,
                        )
                    },
                error = localState.error,
                saved = localState.saved,
                resetDone = localState.resetDone,
            )
        }

        private fun snapshot(): CalibrationUiState =
            toUiState(
                currentStepLengthCm = settings.settings.value.stepLength.centimeters,
                runState = store.calibration.value,
                localState = local.value,
            )

        private data class LocalState(
            val distanceInput: String = DEFAULT_CALIBRATION_DISTANCE_METERS.toInt().toString(),
            val distanceInvalid: Boolean = false,
            val rounds: List<CalibrationRound> = emptyList(),
            val error: CalibrationError? = null,
            val saved: Boolean = false,
            val resetDone: Boolean = false,
        )

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
            const val MAX_INPUT_LENGTH = 7
            const val DEFAULT_TOLERANCE = 0.05f
        }
    }
