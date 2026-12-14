package com.stopokhod.app.feature.info

import androidx.compose.runtime.Immutable
import com.stopokhod.app.core.model.TrackingState
import com.stopokhod.app.core.sensor.DeviceCapabilities

/** State of the user-triggered update check in the About section. */
enum class UpdateStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    FAILED,
}

/** "About" section: installed version and the result of the latest GitHub update check. */
@Immutable
data class AboutUiState(
    val version: String = "",
    val updateStatus: UpdateStatus = UpdateStatus.IDLE,
    val latestVersion: String? = null,
    val releaseUrl: String? = null,
)

/** Everything the Info screen renders: how tracking works, device capabilities and app info. */
@Immutable
data class InfoUiState(
    val tracking: TrackingState = TrackingState.Idle,
    val capabilities: DeviceCapabilities,
    val about: AboutUiState = AboutUiState(),
)
