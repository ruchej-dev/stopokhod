package com.stopokhod.app

import android.app.Application
import com.stopokhod.app.data.SharedPreferencesLegacySteps
import com.stopokhod.app.data.StepRepository
import com.stopokhod.app.data.SystemClock
import com.stopokhod.app.data.local.StopokhodDatabase
import com.stopokhod.app.data.local.StopokhodDatabaseFactory
import com.stopokhod.app.data.settings.SettingsDataStoreFactory
import com.stopokhod.app.data.settings.SettingsRepository
import com.stopokhod.app.data.settings.SharedPreferencesLegacySettings
import com.stopokhod.app.data.settings.SystemAppIconGateway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class StopokhodApplication : Application() {
    lateinit var stepRepository: StepRepository
        private set

    lateinit var settingsRepository: SettingsRepository
        private set

    /** Application-wide scope for storage work; replaced by injected scopes in R3.2. */
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        val clock = SystemClock()
        val database: StopokhodDatabase = StopokhodDatabaseFactory.create(this)

        stepRepository =
            StepRepository(
                dao = database.stepDayDao(),
                metaDao = database.metaDao(),
                clock = clock,
                scope = applicationScope,
                legacy = SharedPreferencesLegacySteps(this),
            )
        // Imports the legacy history, restores today's steps and closes a day that ended while
        // the process was not running.
        stepRepository.initialize()

        settingsRepository =
            SettingsRepository(
                store = SettingsDataStoreFactory.create(this),
                legacy = SharedPreferencesLegacySettings(this),
                appIcons = SystemAppIconGateway(this),
                scope = applicationScope,
            )
        // Imports SharedPreferences settings into DataStore and restores the launcher icon.
        // Neither touches the main thread, which is where the old code called the PackageManager.
        applicationScope.launch { settingsRepository.initialize() }
    }
}
