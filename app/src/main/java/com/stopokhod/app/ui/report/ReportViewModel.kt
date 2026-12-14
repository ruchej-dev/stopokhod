package com.stopokhod.app.ui.report

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.StopokhodApplication
import com.stopokhod.app.domain.BuildReport
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Report screen state: the aggregated week and month, built by [BuildReport] from the persisted
 * history and today's live row (docs/AUDIT.md A4, A5).
 *
 * The reference day is today's row from the repository, never `LocalDate.now()`, so the report
 * rolls over together with the counter (docs/AUDIT.md A9).
 */
class ReportViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val app = application as StopokhodApplication
    private val steps = app.stepRepository
    private val settings = app.settingsRepository
    private val buildReport = BuildReport()

    val uiState: StateFlow<ReportUiState> =
        combine(steps.history, steps.today, settings.goal) { history, today, goal ->
            buildReport.of(history, today).toUiState(goal)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), state())

    private fun state(): ReportUiState =
        buildReport
            .of(history = emptyList(), today = steps.today.value)
            .toUiState(settings.goal.value)

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
