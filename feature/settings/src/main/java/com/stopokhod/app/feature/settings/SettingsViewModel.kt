package com.stopokhod.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.core.data.DataManagement
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.diagnostics.CrashReporting
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.data.update.UpdateChecker
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.AppLanguage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Settings screen state and the write actions it emits (docs/AUDIT.md A4).
 *
 * Writes are suspending repository calls; a failure is surfaced in the state instead of being
 * swallowed, and the screen keeps showing the value that is actually stored.
 */
@Suppress("TooManyFunctions")
@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val steps: StepRepository,
        private val crashReporting: CrashReporting,
        private val dataManagement: DataManagement,
        private val updateChecker: UpdateChecker,
    ) : ViewModel() {
        private val local = MutableStateFlow(LocalState())

        val uiState: StateFlow<SettingsUiState> =
            combine(
                settings.settings,
                crashReporting.lastReport,
                local,
            ) { userSettings, lastCrash, localState ->
                SettingsUiState.from(
                    settings = userSettings,
                    saveFailed = localState.saveFailed,
                    iconChangeFailed = localState.iconChangeFailed,
                    lastCrash = lastCrash,
                    dataAction = localState.dataAction,
                    languageChangeFailed = localState.languageChangeFailed,
                    about = localState.about,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), state())

        init {
            viewModelScope.launch {
                val version = updateChecker.appVersion().display
                local.update { it.copy(about = it.about.copy(version = version)) }
            }
        }

        fun setGoal(value: Int) = save { settings.setGoal(value) }

        fun setWeight(kilograms: Float) = save { settings.setWeight(kilograms) }

        fun setStepLength(centimeters: Float) = save { settings.setStepLength(centimeters) }

        fun setSensitivity(points: Int) = save { settings.setSensitivity(points) }

        fun setAppIcon(icon: AppIcon) {
            viewModelScope.launch {
                val failed = settings.setAppIcon(icon).isFailure
                local.update { it.copy(iconChangeFailed = failed) }
            }
        }

        /** Applies and stores the UI language; the platform recreates the activity on success. */
        fun setAppLanguage(language: AppLanguage) {
            viewModelScope.launch {
                val failed = settings.setAppLanguage(language).isFailure
                local.update { it.copy(languageChangeFailed = failed) }
            }
        }

        fun resetToday() = steps.resetToday()

        fun setCrashReportsOptOut(optOut: Boolean) {
            viewModelScope.launch {
                val result = settings.setCrashReportsOptOut(optOut)
                local.update { it.copy(saveFailed = result.isFailure) }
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
                local.update {
                    it.copy(
                        dataAction =
                            DataActionState(
                                exportFailed = result.isFailure,
                                exportedDays = result.getOrNull(),
                            ),
                    )
                }
            }
        }

        /** Deletes all user data; the screen asks for confirmation before calling this. */
        fun deleteAllData() {
            viewModelScope.launch {
                val result = dataManagement.deleteAllData()
                local.update {
                    it.copy(
                        dataAction =
                            DataActionState(
                                dataDeleted = result.isSuccess,
                                deleteFailed = result.isFailure,
                            ),
                    )
                }
            }
        }

        /** User-triggered GitHub update check; only one request is in flight at a time. */
        fun checkForUpdates() {
            if (local.value.about.updateStatus == UpdateStatus.CHECKING) return
            viewModelScope.launch {
                local.update {
                    it.copy(
                        about =
                            it.about.copy(
                                updateStatus = UpdateStatus.CHECKING,
                                latestVersion = null,
                                releaseUrl = null,
                            ),
                    )
                }
                val result = updateChecker.checkForUpdates()
                local.update { current ->
                    val about =
                        result.fold(
                            onSuccess = { update ->
                                current.about.copy(
                                    updateStatus =
                                        if (update.updateAvailable) {
                                            UpdateStatus.UPDATE_AVAILABLE
                                        } else {
                                            UpdateStatus.UP_TO_DATE
                                        },
                                    latestVersion = update.latestVersion,
                                    releaseUrl = update.releaseUrl,
                                )
                            },
                            onFailure = {
                                current.about.copy(
                                    updateStatus = UpdateStatus.FAILED,
                                    latestVersion = null,
                                    releaseUrl = null,
                                )
                            },
                        )
                    current.copy(about = about)
                }
            }
        }

        /** Writes a setting off the main thread and reports failures through [SettingsUiState.saveFailed]. */
        private fun save(action: suspend () -> Result<Unit>) {
            viewModelScope.launch {
                val failed = action().isFailure
                local.update { it.copy(saveFailed = failed) }
            }
        }

        private fun state(): SettingsUiState =
            SettingsUiState.from(
                settings = settings.settings.value,
                saveFailed = local.value.saveFailed,
                iconChangeFailed = local.value.iconChangeFailed,
                lastCrash = crashReporting.lastReport.value,
                dataAction = local.value.dataAction,
                languageChangeFailed = local.value.languageChangeFailed,
                about = local.value.about,
            )

        private data class LocalState(
            val saveFailed: Boolean = false,
            val iconChangeFailed: Boolean = false,
            val languageChangeFailed: Boolean = false,
            val dataAction: DataActionState = DataActionState(),
            val about: AboutUiState = AboutUiState(),
        )

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
