package com.stopokhod.app.core.data.di

import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.debug.StepDebugRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Process-start initialization that used to live in `StopokhodApplication.onCreate`.
 *
 * Kept as an injectable class so the application object holds no dependencies and no state
 * (docs/AUDIT.md A1, A11). Storage work runs off the main thread on the injected scope.
 */
@Singleton
class DataInitializer
    @Inject
    internal constructor(
        private val stepRepository: StepRepository,
        private val settingsRepository: SettingsRepository,
        private val stepDebugRepository: StepDebugRepository,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        fun initialize() {
            // Imports the legacy history, restores today's steps and closes a day that ended while
            // the process was not running.
            stepRepository.initialize()
            // Imports SharedPreferences settings into DataStore and restores the launcher icon.
            scope.launch { settingsRepository.initialize() }
            // Restores the secret step debug switch and the accumulated report.
            stepDebugRepository.initialize()
        }
    }
