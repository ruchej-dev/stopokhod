package com.stopokhod.app.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.sensor.DeviceCapabilities
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Profile screen state: the stored settings plus the device capabilities (docs/AUDIT.md A4). */
@HiltViewModel
class ProfileViewModel
    @Inject
    constructor(
        private val steps: StepRepository,
        private val settings: SettingsRepository,
        private val capabilities: DeviceCapabilities,
    ) : ViewModel() {
        val uiState: StateFlow<ProfileUiState> =
            combine(settings.settings, steps.activeSource) { userSettings, source ->
                ProfileUiState.from(userSettings, source, capabilities)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), state())

        private fun state(): ProfileUiState =
            ProfileUiState.from(
                settings = settings.settings.value,
                source = steps.activeSource.value,
                capabilities = capabilities,
            )

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
