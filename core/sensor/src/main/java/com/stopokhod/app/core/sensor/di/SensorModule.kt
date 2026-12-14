package com.stopokhod.app.core.sensor.di

import android.content.Context
import com.stopokhod.app.core.sensor.AndroidSensorGateway
import com.stopokhod.app.core.sensor.DeviceCapabilities
import com.stopokhod.app.core.sensor.SensorGateway
import com.stopokhod.app.core.sensor.StepSourceFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Hilt bindings for the sensor gateway, capabilities and step-source factory. */
@Module
@InstallIn(SingletonComponent::class)
internal object SensorModule {
    @Provides
    @Singleton
    internal fun sensorGateway(
        @ApplicationContext context: Context,
    ): SensorGateway = AndroidSensorGateway(context)

    @Provides
    @Singleton
    internal fun deviceCapabilities(gateway: SensorGateway): DeviceCapabilities = DeviceCapabilities.from(gateway)

    @Provides
    @Singleton
    internal fun stepSourceFactory(
        capabilities: DeviceCapabilities,
        gateway: SensorGateway,
    ): StepSourceFactory = StepSourceFactory(capabilities, gateway)
}
