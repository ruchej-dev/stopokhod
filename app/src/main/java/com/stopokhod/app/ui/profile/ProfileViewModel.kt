package com.stopokhod.app.ui.profile

import android.app.Application
import android.content.Context
import android.hardware.SensorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.StopokhodApplication
import com.stopokhod.app.data.DeviceCapabilities
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Profile screen state: the stored settings plus the device capabilities (docs/AUDIT.md A4). */
class ProfileViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val app = application as StopokhodApplication
    private val steps = app.stepRepository
    private val settings = app.settingsRepository

    /** Sensor availability, determined once: it cannot change while the process lives. */
    private val capabilities: DeviceCapabilities =
        DeviceCapabilities.from(app.getSystemService(Context.SENSOR_SERVICE) as SensorManager)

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
