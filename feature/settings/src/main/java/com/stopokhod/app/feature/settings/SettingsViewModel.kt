package com.stopokhod.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.diagnostics.CrashReporting
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.AppIcon
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Settings screen state and the write actions it emits (docs/AUDIT.md A4).
 *
 * Writes are suspending repository calls; a failure is surfaced in the state instead of being
 * swallowed, and the screen keeps showing the value that is actually stored.
 */
@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val steps: StepRepository,
        private val crashReporting: CrashReporting,
    ) : ViewModel() {
        private val saveFailed = MutableStateFlow(false)
        private val iconChangeFailed = MutableStateFlow(false)

        val uiState: StateFlow<SettingsUiState> =
            combine(
                settings.settings,
                saveFailed.asStateFlow(),
                iconChangeFailed.asStateFlow(),
                crashReporting.lastReport,
            ) { userSettings, saveFailed, iconChangeFailed, lastCrash ->
                SettingsUiState.from(userSettings, saveFailed, iconChangeFailed, lastCrash)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), state())

        fun setGoal(value: Int) = save { settings.setGoal(value) }

        fun setWeight(kilograms: Float) = save { settings.setWeight(kilograms) }

        fun setStepLength(centimeters: Float) = save { settings.setStepLength(centimeters) }

        fun setSensitivity(points: Int) = save { settings.setSensitivity(points) }

        fun setAppIcon(icon: AppIcon) {
            viewModelScope.launch {
                iconChangeFailed.value = settings.setAppIcon(icon).isFailure
            }
        }

        fun resetToday() = steps.resetToday()

        fun setCrashReportsOptOut(optOut: Boolean) {
            viewModelScope.launch {
                val result = settings.setCrashReportsOptOut(optOut)
                saveFailed.value = result.isFailure
                if (result.isSuccess && optOut) crashReporting.clear()
            }
        }

        fun setAnalyticsOptIn(optIn: Boolean) = save { settings.setAnalyticsOptIn(optIn) }

        fun clearCrashReport() = crashReporting.clear()

        /** Writes a setting off the main thread and reports failures through [SettingsUiState.saveFailed]. */
        private fun save(action: suspend () -> Result<Unit>) {
            viewModelScope.launch {
                saveFailed.value = action().isFailure
            }
        }

        private fun state(): SettingsUiState =
            SettingsUiState.from(
                settings = settings.settings.value,
                saveFailed = saveFailed.value,
                iconChangeFailed = iconChangeFailed.value,
                lastCrash = crashReporting.lastReport.value,
            )

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
