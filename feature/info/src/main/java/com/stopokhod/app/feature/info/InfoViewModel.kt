package com.stopokhod.app.feature.info

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.core.data.tracking.TrackingStateStore
import com.stopokhod.app.core.data.update.UpdateChecker
import com.stopokhod.app.core.sensor.DeviceCapabilities
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Info screen state: tracking source, device capabilities and the GitHub update check. */
@HiltViewModel
class InfoViewModel
    @Inject
    constructor(
        private val trackingState: TrackingStateStore,
        private val capabilities: DeviceCapabilities,
        private val updateChecker: UpdateChecker,
    ) : ViewModel() {
        private val about = MutableStateFlow(AboutUiState())

        val uiState: StateFlow<InfoUiState> =
            combine(trackingState.state, about) { tracking, aboutState ->
                InfoUiState(
                    tracking = tracking,
                    capabilities = capabilities,
                    about = aboutState,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), state())

        init {
            viewModelScope.launch {
                val version = updateChecker.appVersion().display
                about.update { it.copy(version = version) }
            }
        }

        /** User-triggered GitHub update check; only one request is in flight at a time. */
        fun checkForUpdates() {
            if (about.value.updateStatus == UpdateStatus.CHECKING) return
            viewModelScope.launch {
                about.update {
                    it.copy(
                        updateStatus = UpdateStatus.CHECKING,
                        latestVersion = null,
                        releaseUrl = null,
                    )
                }
                val result = updateChecker.checkForUpdates()
                about.update { current ->
                    result.fold(
                        onSuccess = { update ->
                            current.copy(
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
                            current.copy(
                                updateStatus = UpdateStatus.FAILED,
                                latestVersion = null,
                                releaseUrl = null,
                            )
                        },
                    )
                }
            }
        }

        private fun state(): InfoUiState =
            InfoUiState(
                tracking = trackingState.state.value,
                capabilities = capabilities,
                about = about.value,
            )

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
