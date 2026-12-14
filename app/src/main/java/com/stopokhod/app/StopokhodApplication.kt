package com.stopokhod.app

import android.app.Application
import com.stopokhod.app.data.SettingsRepository
import com.stopokhod.app.data.StepRepository
import com.stopokhod.app.data.SystemClock

class StopokhodApplication : Application() {
    lateinit var stepRepository: StepRepository
        private set

    lateinit var settingsRepository: SettingsRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val clock = SystemClock()
        stepRepository = StepRepository(this, clock)
        settingsRepository = SettingsRepository(this)
        // Close the previous day even if the device slept through midnight without sensor events.
        stepRepository.syncDay()
        // Activity aliases may be reset to the manifest state after an app update.
        settingsRepository.applyStoredIcon()
    }
}
