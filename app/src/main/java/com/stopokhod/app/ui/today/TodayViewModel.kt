package com.stopokhod.app.ui.today

import android.app.Application
import android.content.Context
import android.hardware.SensorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.StopokhodApplication
import com.stopokhod.app.data.DeviceCapabilities
import com.stopokhod.app.domain.CalculateMetrics
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Today screen state: the live step count, the derived metrics and the active step source.
 *
 * One `StateFlow` of one immutable state, built with `combine` (docs/AUDIT.md A4, A5).
 * Dependencies are still reached through [StopokhodApplication]; constructor injection arrives
 * with Hilt in R3.2.
 */
class TodayViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val app = application as StopokhodApplication
    private val steps = app.stepRepository
    private val settings = app.settingsRepository
    private val metrics = CalculateMetrics()

    /** Sensor availability, determined once: it cannot change while the process lives. */
    private val capabilities: DeviceCapabilities =
        DeviceCapabilities.from(app.getSystemService(Context.SENSOR_SERVICE) as SensorManager)

    val uiState: StateFlow<TodayUiState> =
        combine(steps.today, settings.settings, steps.activeSource) { today, userSettings, source ->
            TodayUiState.from(
                today = today,
                settings = userSettings,
                source = source,
                hasAnySource = capabilities.hasAnySource,
                metrics = metrics,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), state())

    /** Debug builds only: the screens hide the controls in release builds. */
    fun debugAddSteps(delta: Int) = steps.addSteps(delta, settings.sensitivity.value)

    private fun state(): TodayUiState =
        TodayUiState.from(
            today = steps.today.value,
            settings = settings.settings.value,
            source = steps.activeSource.value,
            hasAnySource = capabilities.hasAnySource,
            metrics = metrics,
        )

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
