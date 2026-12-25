package com.stopokhod.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.core.data.DataImportPlan
import com.stopokhod.app.core.data.DataManagement
import com.stopokhod.app.core.data.DataSelection
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.diagnostics.CrashReporting
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.AppLanguage
import com.stopokhod.app.core.model.DistanceUnit
import com.stopokhod.app.core.model.MapProvider
import com.stopokhod.app.core.model.RouteDetail
import com.stopokhod.app.core.model.StepDay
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
                    pendingImport =
                        localState.pendingImport?.let { days ->
                            ImportPreview(
                                days = days.size,
                                firstDate = days.first().date,
                                lastDate = days.last().date,
                            )
                        },
                    pendingJsonImport = localState.pendingDataImport?.toPreview(),
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), state())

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

        fun setCrashReportsOptOut(optOut: Boolean) {
            viewModelScope.launch {
                val result = settings.setCrashReportsOptOut(optOut)
                local.update { it.copy(saveFailed = result.isFailure) }
                if (result.isSuccess && optOut) crashReporting.clear()
            }
        }

        fun setAnalyticsOptIn(optIn: Boolean) = save { settings.setAnalyticsOptIn(optIn) }

        fun setDistanceUnit(unit: DistanceUnit) = save { settings.setDistanceUnit(unit) }

        fun setSensitivity(points: Int) = save { settings.setSensitivity(points) }

        fun setMapProvider(provider: MapProvider) = save { settings.setMapProvider(provider) }

        fun setRouteDetail(detail: RouteDetail) = save { settings.setRouteDetail(detail) }

        fun setRouteCorrectionEnabled(enabled: Boolean) = save { settings.setRouteCorrectionEnabled(enabled) }

        fun setRecordAccelerometer(enabled: Boolean) = save { settings.setRecordAccelerometer(enabled) }

        fun setWorkoutRemindersEnabled(enabled: Boolean) = save { settings.setWorkoutRemindersEnabled(enabled) }

        fun setHighFrequencyMotionEnabled(enabled: Boolean) = save { settings.setHighFrequencyMotionEnabled(enabled) }

        fun setCartoApiKey(key: String) = save { settings.setCartoApiKey(key) }

        fun setGoogleApiKey(key: String) = save { settings.setGoogleApiKey(key) }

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

        fun suggestedDataExportFileName(): String = dataManagement.suggestedDataExportFileName()

        fun suggestedAllRoutesFileName(): String = dataManagement.suggestedAllRoutesFileName()

        /** Writes the complete protocol v1 JSON export (settings, steps, workouts, routes). */
        fun exportDataJson(
            documentUri: String,
            selection: DataSelection = DataSelection(),
        ) {
            viewModelScope.launch {
                val result = dataManagement.exportDataJson(documentUri, selection)
                local.update {
                    it.copy(
                        dataAction =
                            DataActionState(
                                exportSummary = result.getOrNull(),
                                dataExportFailed = result.isFailure,
                            ),
                    )
                }
            }
        }

        /** Writes all routes as tracks of one GPX file. */
        fun exportAllRoutesGpx(documentUri: String) {
            viewModelScope.launch {
                val result = dataManagement.exportAllRoutesGpx(documentUri)
                local.update {
                    it.copy(
                        dataAction =
                            DataActionState(
                                exportedRoutes = result.getOrNull(),
                                routesExportFailed = result.isFailure,
                            ),
                    )
                }
            }
        }

        /** Reads and validates a picked CSV; the screen confirms before anything is written. */
        fun importCsv(documentUri: String) {
            viewModelScope.launch {
                val result = dataManagement.readHistoryCsv(documentUri)
                local.update { state ->
                    result.fold(
                        onSuccess = { days ->
                            // Sorted by the parser, so the first and last dates bound the range.
                            state.copy(pendingImport = days, dataAction = DataActionState())
                        },
                        onFailure = {
                            state.copy(
                                pendingImport = null,
                                dataAction = DataActionState(importFailed = true),
                            )
                        },
                    )
                }
            }
        }

        /** Writes the confirmed import into the step history. */
        fun confirmImport() {
            val days = local.value.pendingImport ?: return
            viewModelScope.launch {
                val result = steps.importDays(days)
                local.update { state ->
                    state.copy(
                        pendingImport = null,
                        dataAction =
                            DataActionState(
                                importFailed = result.isFailure,
                                importedDays = result.getOrNull(),
                            ),
                    )
                }
            }
        }

        /** Closes the import confirmation without writing anything. */
        fun cancelImport() {
            local.update { it.copy(pendingImport = null) }
        }

        /** Reads and validates a JSON backup; nothing is written until [confirmJsonImport]. */
        fun importJson(documentUri: String) {
            viewModelScope.launch {
                val result = dataManagement.readDataJson(documentUri)
                local.update { state ->
                    result.fold(
                        onSuccess = { plan ->
                            state.copy(pendingDataImport = plan, dataAction = DataActionState())
                        },
                        onFailure = {
                            state.copy(
                                pendingDataImport = null,
                                dataAction = DataActionState(dataImportFailed = true),
                            )
                        },
                    )
                }
            }
        }

        /** Applies the confirmed JSON backup: settings, step days and new workouts. */
        fun confirmJsonImport() {
            val plan = local.value.pendingDataImport ?: return
            viewModelScope.launch {
                val result = dataManagement.importData(plan)
                local.update { state ->
                    state.copy(
                        pendingDataImport = null,
                        dataAction =
                            DataActionState(
                                dataImportSummary = result.getOrNull(),
                                dataImportFailed = result.isFailure,
                            ),
                    )
                }
            }
        }

        fun cancelJsonImport() {
            local.update { it.copy(pendingDataImport = null) }
        }

        private fun DataImportPlan.toPreview(): com.stopokhod.app.feature.settings.JsonImportPreview =
            com.stopokhod.app.feature.settings.JsonImportPreview(
                days = days.size,
                firstDate = days.firstOrNull()?.date,
                lastDate = days.lastOrNull()?.date,
                workouts = workouts.size,
                routes = workouts.count { it.route.size > 1 },
                hasSettings = settings != null,
            )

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
                pendingJsonImport = local.value.pendingDataImport?.toPreview(),
            )

        private data class LocalState(
            val saveFailed: Boolean = false,
            val iconChangeFailed: Boolean = false,
            val languageChangeFailed: Boolean = false,
            val dataAction: DataActionState = DataActionState(),
            val pendingImport: List<StepDay>? = null,
            val pendingDataImport: DataImportPlan? = null,
        )

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
