package com.stopokhod.app.feature.settings

import androidx.compose.runtime.Immutable
import com.stopokhod.app.core.data.health.HealthConnectStatus

/** Outcome of the last Health Connect action, shown under the buttons. */
@Immutable
sealed interface HealthConnectMessage {
    data object PermissionDenied : HealthConnectMessage

    data object Disabled : HealthConnectMessage

    data class Imported(
        val days: Int,
        val steps: Int,
    ) : HealthConnectMessage

    data class Exported(
        val days: Int,
    ) : HealthConnectMessage

    data object Failed : HealthConnectMessage
}

/** Everything the Health Connect screen renders (docs/REFACTOR_PLAN.md R6.6). */
@Immutable
data class HealthConnectUiState(
    /** False until the provider status and granted permissions were read. */
    val loaded: Boolean = false,
    val status: HealthConnectStatus = HealthConnectStatus.NOT_SUPPORTED,
    /** Stored opt-in flag; nothing is read or written while it is false. */
    val enabled: Boolean = false,
    val permissionsGranted: Boolean = false,
    val busy: Boolean = false,
    val message: HealthConnectMessage? = null,
)
