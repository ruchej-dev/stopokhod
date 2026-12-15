package com.stopokhod.app.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.core.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Whether the first-run explanation has to be shown before the main screen. */
enum class OnboardingState {
    /** Settings are still being read from disk; nothing may flash or auto-request yet. */
    Loading,

    Visible,
    Hidden,
}

/**
 * Decides whether the first-run explanation is shown (docs/REFACTOR_PLAN.md R6.4).
 *
 * Reads the persisted flag through [SettingsRepository.current] instead of the settings flow:
 * the flow starts with product defaults, which would flash the onboarding for one frame on every
 * cold start of an existing user.
 */
@HiltViewModel
class OnboardingViewModel
    @Inject
    constructor(
        private val settings: SettingsRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(OnboardingState.Loading)
        val state: StateFlow<OnboardingState> = _state.asStateFlow()

        init {
            viewModelScope.launch {
                _state.value =
                    if (settings.current().onboardingCompleted) OnboardingState.Hidden else OnboardingState.Visible
            }
        }

        /** Hides the onboarding and remembers the choice; safe to call more than once. */
        fun finish() {
            if (_state.value != OnboardingState.Visible) return
            _state.value = OnboardingState.Hidden
            viewModelScope.launch { settings.setOnboardingCompleted(true) }
        }
    }
