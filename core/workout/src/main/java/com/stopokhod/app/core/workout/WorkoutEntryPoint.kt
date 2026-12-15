package com.stopokhod.app.core.workout

import com.stopokhod.app.core.data.WorkoutRepository
import com.stopokhod.app.core.data.di.ApplicationScope
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.sensor.StepSourceFactory
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope

/**
 * Hilt accessor for [WorkoutService], which is instantiated by the platform and cannot use
 * constructor injection (docs/AUDIT.md L1).
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WorkoutEntryPoint {
    fun settingsRepository(): SettingsRepository

    fun workoutRepository(): WorkoutRepository

    fun workoutStateStore(): WorkoutStateStore

    fun stepSourceFactory(): StepSourceFactory

    @ApplicationScope
    fun applicationScope(): CoroutineScope
}
