package com.stopokhod.app.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
 * Profile screen state: the user's personal parameters and their write actions (docs/AUDIT.md A4).
 *
 * Writes are suspending repository calls; a failure is surfaced in the state instead of being
 * swallowed, and the screen keeps showing the value that is actually stored.
 */
@HiltViewModel
class ProfileViewModel
    @Inject
    constructor(
        private val settings: SettingsRepository,
    ) : ViewModel() {
        private val local = MutableStateFlow(LocalState())

        val uiState: StateFlow<ProfileUiState> =
            combine(settings.settings, local) { userSettings, localState ->
                ProfileUiState.from(userSettings, localState.saveFailed)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), state())

        fun setGoal(value: Int) = save { settings.setGoal(value) }

        fun setWeight(kilograms: Float) = save { settings.setWeight(kilograms) }

        fun setStepLength(centimeters: Float) = save { settings.setStepLength(centimeters) }

        fun setSensitivity(points: Int) = save { settings.setSensitivity(points) }

        /** Writes a setting off the main thread and reports failures through [ProfileUiState.saveFailed]. */
        private fun save(action: suspend () -> Result<Unit>) {
            viewModelScope.launch {
                val failed = action().isFailure
                local.update { it.copy(saveFailed = failed) }
            }
        }

        private fun state(): ProfileUiState = ProfileUiState.from(settings.settings.value, local.value.saveFailed)

        private data class LocalState(
            val saveFailed: Boolean = false,
        )

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
