package com.stopokhod.app.core.tracking.di

import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.debug.StepDebugRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.data.tracking.TrackingController
import com.stopokhod.app.core.data.tracking.TrackingStateStore
import com.stopokhod.app.core.sensor.SensorGateway
import com.stopokhod.app.core.sensor.StepSourceFactory
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Hilt accessor for the foreground service and broadcast receivers, which cannot use constructor
 * injection. Keeps `lateinit` fields out of framework subclasses (docs/AUDIT.md L1).
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface TrackingEntryPoint {
    fun stepRepository(): StepRepository

    fun settingsRepository(): SettingsRepository

    fun stepSourceFactory(): StepSourceFactory

    fun sensorGateway(): SensorGateway

    fun stepDebugRepository(): StepDebugRepository

    fun trackingStateStore(): TrackingStateStore

    fun trackingController(): TrackingController
}
