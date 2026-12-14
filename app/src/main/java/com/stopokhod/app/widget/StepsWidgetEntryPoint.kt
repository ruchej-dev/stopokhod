package com.stopokhod.app.widget

import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Hilt accessor for the Glance widget (widget entry points live in the app module). */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface StepsWidgetEntryPoint {
    fun stepRepository(): StepRepository

    fun settingsRepository(): SettingsRepository
}
