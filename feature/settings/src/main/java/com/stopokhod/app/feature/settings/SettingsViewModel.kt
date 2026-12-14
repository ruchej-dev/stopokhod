package com.stopokhod.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.core.data.DataManagement
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.diagnostics.CrashReporting
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.AppLanguage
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
        private val dataManagement: DataManagement,
    ) : ViewModel() {
        private val saveFailed = MutableStateFlow(false)
        private val switchFailures = MutableStateFlow(SwitchFailures())
        private val dataAction = MutableStateFlow(DataActionState())

        val uiState: StateFlow<SettingsUiState> =
            combine(
                settings.settings,
                saveFailed.asStateFlow(),
                switchFailures.asStateFlow(),
                crashReporting.lastReport,
                dataAction.asStateFlow(),
            ) { userSettings, saveFailed, failures, lastCrash, dataAction ->
                SettingsUiState.from(
                    settings = userSettings,
                    saveFailed = saveFailed,
                    iconChangeFailed = failures.icon,
                    lastCrash = lastCrash,
                    dataAction = dataAction,
                    languageChangeFailed = failures.language,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), state())

        fun setGoal(value: Int) = save { settings.setGoal(value) }

        fun setWeight(kilograms: Float) = save { settings.setWeight(kilograms) }

        fun setStepLength(centimeters: Float) = save { settings.setStepLength(centimeters) }

        fun setSensitivity(points: Int) = save { settings.setSensitivity(points) }

        fun setAppIcon(icon: AppIcon) {
            viewModelScope.launch {
                val failed = settings.setAppIcon(icon).isFailure
                switchFailures.value = switchFailures.value.copy(icon = failed)
            }
        }

        /** Applies and stores the UI language; the platform recreates the activity on success. */
        fun setAppLanguage(language: AppLanguage) {
            viewModelScope.launch {
                val failed = settings.setAppLanguage(language).isFailure
                switchFailures.value = switchFailures.value.copy(language = failed)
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

        /** Suggested file name for the system document picker. */
        fun suggestedExportFileName(): String = dataManagement.suggestedExportFileName()

        /** Writes the CSV export into the document the user picked via the system picker. */
        fun exportCsv(documentUri: String) {
            viewModelScope.launch {
                val result = dataManagement.exportHistoryCsv(documentUri)
                dataAction.value =
                    DataActionState(
                        exportFailed = result.isFailure,
                        exportedDays = result.getOrNull(),
                    )
            }
        }

        /** Deletes all user data; the screen asks for confirmation before calling this. */
        fun deleteAllData() {
            viewModelScope.launch {
                val result = dataManagement.deleteAllData()
                dataAction.value = DataActionState(dataDeleted = result.isSuccess, deleteFailed = result.isFailure)
            }
        }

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
                iconChangeFailed = switchFailures.value.icon,
                lastCrash = crashReporting.lastReport.value,
                dataAction = dataAction.value,
                languageChangeFailed = switchFailures.value.language,
            )

        private data class SwitchFailures(
            val icon: Boolean = false,
            val language: Boolean = false,
        )

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
