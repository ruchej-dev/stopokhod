package com.stopokhod.app

import android.app.Application
import com.stopokhod.app.data.SettingsRepository
import com.stopokhod.app.data.StepRepository

class StopokhodApplication : Application() {

    lateinit var stepRepository: StepRepository
        private set

    lateinit var settingsRepository: SettingsRepository
        private set

    override fun onCreate() {
        super.onCreate()
        stepRepository = StepRepository(this)
        settingsRepository = SettingsRepository(this)
        // после обновления приложения alias'ы могут сброситься в состояние из манифеста
        settingsRepository.applyStoredIcon()
    }
}
