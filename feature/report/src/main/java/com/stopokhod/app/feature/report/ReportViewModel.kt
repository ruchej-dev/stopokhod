package com.stopokhod.app.feature.report

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.WorkoutRepository
import com.stopokhod.app.core.data.diagnostics.AnalyticsEvent
import com.stopokhod.app.core.data.diagnostics.AnalyticsTracker
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.BuildReport
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.StepReport
import com.stopokhod.app.core.model.Weight
import com.stopokhod.app.core.model.WorkoutSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/**
 * Report screen state: the aggregated week and month, built by [BuildReport] from the persisted
 * history and today's live row (docs/AUDIT.md A4, A5).
 *
 * The reference day is today's row from the repository, never `LocalDate.now()`, so the report
 * rolls over together with the counter (docs/AUDIT.md A9).
 */
@HiltViewModel
class ReportViewModel
    @Inject
    constructor(
        private val steps: StepRepository,
        private val settings: SettingsRepository,
        private val workouts: WorkoutRepository,
        private val analytics: AnalyticsTracker,
    ) : ViewModel() {
        private val buildReport = BuildReport()

        init {
            analytics.track(AnalyticsEvent.REPORT_OPENED)
        }

        /** Selected day of the detail sheet; null when the sheet is closed. */
        private val selectedDate = MutableStateFlow<LocalDate?>(null)

        /** Failure of the last manual correction, shown in the sheet. */
        private val saveFailed = MutableStateFlow(false)

        private val baseData: StateFlow<ReportData> =
            combine(
                steps.history,
                steps.today,
                settings.goal,
                settings.weight,
                settings.stepLength,
            ) { history, today, goal, weight, stepLength ->
                ReportData(
                    report = buildReport.of(history, today),
                    history = history,
                    today = today,
                    goal = goal,
                    weight = weight,
                    stepLength = stepLength,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), initialData())

        private val data: StateFlow<ReportData> =
            combine(baseData, workouts.sessions, settings.showEmptyDays) { current, sessions, showEmptyDays ->
                current.copy(sessions = sessions, showEmptyDays = showEmptyDays)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), initialData())

        val uiState: StateFlow<ReportUiState> =
            combine(data, selectedDate, saveFailed) { current, date, failed ->
                current.toUiState(selectedDate = date, saveFailed = failed)
            }.stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialData().toUiState(selectedDate = null),
            )

        /** Opens the detail sheet for [date]; tapping the same day again keeps it open. */
        fun selectDay(date: LocalDate) {
            selectedDate.value = date
        }

        /** Closes the detail sheet. */
        fun clearSelection() {
            selectedDate.value = null
            saveFailed.value = false
        }

        /** Shows or hides zero-step days in the 30-day list. */
        fun setShowEmptyDays(show: Boolean) {
            viewModelScope.launch { settings.setShowEmptyDays(show) }
        }

        /** Manually corrects the selected day's step count (docs/REFACTOR_PLAN.md R6.7). */
        fun setSelectedDaySteps(newSteps: Int) {
            val date = selectedDate.value ?: return
            viewModelScope.launch {
                saveFailed.value = steps.setDaySteps(date, newSteps).isFailure
            }
        }

        private fun initialData(): ReportData {
            val history = steps.history.value
            val today = steps.today.value
            return ReportData(
                report = buildReport.of(history, today),
                history = history,
                today = today,
                goal = settings.goal.value,
                weight = settings.weight.value,
                stepLength = settings.stepLength.value,
                sessions = workouts.sessions.value,
                showEmptyDays = settings.showEmptyDays.value,
            )
        }

        /** Everything the report needs to rebuild the state and the selected-day details. */
        private data class ReportData(
            val report: StepReport,
            val history: List<StepDay>,
            val today: StepDay,
            val goal: Goal,
            val weight: Weight,
            val stepLength: StepLength,
            val sessions: List<WorkoutSession> = emptyList(),
            val showEmptyDays: Boolean = false,
        ) {
            fun toUiState(
                selectedDate: LocalDate?,
                saveFailed: Boolean = false,
            ): ReportUiState {
                val base =
                    report.toUiState(goal, weight, stepLength, showEmptyDays = showEmptyDays).copy(
                        averageCadenceSpm = averageCadenceSpm(sessions),
                    )
                if (selectedDate == null) return base
                return base.copy(
                    selectedDay =
                        dayDetailOf(
                            date = selectedDate,
                            history = history,
                            today = today,
                            goal = goal,
                            weight = weight,
                            stepLength = stepLength,
                        ),
                    selectedDaySaveFailed = saveFailed,
                )
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
