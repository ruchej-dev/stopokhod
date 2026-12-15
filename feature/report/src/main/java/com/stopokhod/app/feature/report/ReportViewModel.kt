package com.stopokhod.app.feature.report

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.diagnostics.AnalyticsEvent
import com.stopokhod.app.core.data.diagnostics.AnalyticsTracker
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.BuildReport
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.StepReport
import com.stopokhod.app.core.model.Weight
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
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
        private val analytics: AnalyticsTracker,
    ) : ViewModel() {
        private val buildReport = BuildReport()

        init {
            analytics.track(AnalyticsEvent.REPORT_OPENED)
        }

        /** Selected day of the detail sheet; null when the sheet is closed. */
        private val selectedDate = MutableStateFlow<LocalDate?>(null)

        private val data: StateFlow<ReportData> =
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

        val uiState: StateFlow<ReportUiState> =
            combine(data, selectedDate) { current, date ->
                current.toUiState(selectedDate = date)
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
        ) {
            fun toUiState(selectedDate: LocalDate?): ReportUiState {
                val base = report.toUiState(goal, weight, stepLength)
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
                )
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
