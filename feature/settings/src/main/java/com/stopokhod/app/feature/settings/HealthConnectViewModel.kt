package com.stopokhod.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.core.data.health.HealthConnectGateway
import com.stopokhod.app.core.data.health.HealthConnectStatus
import com.stopokhod.app.core.data.health.HealthConnectSync
import com.stopokhod.app.core.data.settings.SettingsRepository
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
 * Health Connect status, explicit opt-in and the import/export actions (docs/REFACTOR_PLAN.md
 * R6.6).
 *
 * The opt-in flag is only set after the platform reported the step permissions as granted;
 * import and export are disabled while the flag is off or the permissions are missing.
 */
@HiltViewModel
class HealthConnectViewModel
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val sync: HealthConnectSync,
        private val gateway: HealthConnectGateway,
    ) : ViewModel() {
        private val local = MutableStateFlow(LocalState())

        val uiState: StateFlow<HealthConnectUiState> =
            combine(settings.healthConnectEnabled, local) { enabled, state ->
                state.toUiState(enabled)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), state())

        init {
            refresh()
        }

        /** Re-reads the provider status and the granted permissions (on open and after a dialog). */
        fun refresh() {
            viewModelScope.launch {
                val status = gateway.status()
                val granted = status == HealthConnectStatus.AVAILABLE && gateway.hasPermissions()
                local.update { it.copy(status = status, permissionsGranted = granted, loaded = true) }
            }
        }

        /** Handles the Health Connect permission dialog result. */
        fun onPermissionsResult(granted: Boolean) {
            viewModelScope.launch {
                if (!granted) {
                    local.update {
                        it.copy(permissionsGranted = false, message = HealthConnectMessage.PermissionDenied)
                    }
                    return@launch
                }
                if (!gateway.hasPermissions()) {
                    local.update {
                        it.copy(permissionsGranted = false, message = HealthConnectMessage.Failed)
                    }
                    return@launch
                }
                val saved = settings.setHealthConnectEnabled(true)
                local.update {
                    it.copy(
                        permissionsGranted = true,
                        message = if (saved.isSuccess) null else HealthConnectMessage.Failed,
                    )
                }
            }
        }

        /** Turns the opt-in off locally; the permissions themselves are revoked in Health Connect. */
        fun disable() {
            viewModelScope.launch {
                settings.setHealthConnectEnabled(false)
                local.update { it.copy(message = HealthConnectMessage.Disabled) }
            }
        }

        /** Imports past days the app did not count. */
        fun importSteps() {
            runSync {
                sync.importMissingDays().map { outcome ->
                    HealthConnectMessage.Imported(days = outcome.importedDays, steps = outcome.importedSteps)
                }
            }
        }

        /** Writes the local history and today's live row to Health Connect. */
        fun exportSteps() {
            runSync { sync.exportAll().map { days -> HealthConnectMessage.Exported(days) } }
        }

        private fun runSync(action: suspend () -> Result<HealthConnectMessage>) {
            if (local.value.busy) return
            viewModelScope.launch {
                local.update { it.copy(busy = true, message = null) }
                val message = action().getOrElse { HealthConnectMessage.Failed }
                local.update { it.copy(busy = false, message = message) }
            }
        }

        private fun state(): HealthConnectUiState = local.value.toUiState(settings.healthConnectEnabled.value)

        private data class LocalState(
            val loaded: Boolean = false,
            val status: HealthConnectStatus = HealthConnectStatus.NOT_SUPPORTED,
            val permissionsGranted: Boolean = false,
            val busy: Boolean = false,
            val message: HealthConnectMessage? = null,
        ) {
            fun toUiState(enabled: Boolean): HealthConnectUiState =
                HealthConnectUiState(
                    loaded = loaded,
                    status = status,
                    enabled = enabled,
                    permissionsGranted = permissionsGranted,
                    busy = busy,
                    message = message,
                )
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
