package com.stopokhod.app.di

import com.stopokhod.app.data.StepRepository
import com.stopokhod.app.data.settings.SettingsRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Hilt accessor for components that cannot use constructor injection: the application object,
 * the activity, the service and broadcast receivers.
 *
 * Using explicit entry points keeps `lateinit` fields out of framework subclasses (docs/AUDIT.md
 * L1) and makes the dependencies of each component visible in one place.
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface AppEntryPoint {
    fun initializer(): AppInitializer

    fun stepRepository(): StepRepository

    fun settingsRepository(): SettingsRepository
}
