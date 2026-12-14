package com.stopokhod.app

import android.app.Application
import com.stopokhod.app.data.SettingsRepository
import com.stopokhod.app.data.SharedPreferencesLegacySteps
import com.stopokhod.app.data.StepRepository
import com.stopokhod.app.data.SystemClock
import com.stopokhod.app.data.local.StopokhodDatabase
import com.stopokhod.app.data.local.StopokhodDatabaseFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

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

        settingsRepository = SettingsRepository(this)
        // Activity aliases may be reset to the manifest state after an app update.
        settingsRepository.applyStoredIcon()
    }
}
