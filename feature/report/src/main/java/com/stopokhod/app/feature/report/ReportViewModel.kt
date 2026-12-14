package com.stopokhod.app.feature.report

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.diagnostics.AnalyticsEvent
import com.stopokhod.app.core.data.diagnostics.AnalyticsTracker
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.BuildReport
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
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

        val uiState: StateFlow<ReportUiState> =
            combine(
                steps.history,
                steps.today,
                settings.goal,
                settings.weight,
                settings.stepLength,
            ) { history, today, goal, weight, stepLength ->
                buildReport.of(history, today).toUiState(goal, weight, stepLength)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), state())

        private fun state(): ReportUiState =
            buildReport
                .of(history = emptyList(), today = steps.today.value)
                .toUiState(settings.goal.value, settings.weight.value, settings.stepLength.value)

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
