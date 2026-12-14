package com.stopokhod.app.core.sensor.di

import android.content.Context
import android.hardware.SensorManager
import com.stopokhod.app.core.sensor.DeviceCapabilities
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Hilt bindings for sensor capabilities. */
@Module
@InstallIn(SingletonComponent::class)
object SensorModule {
    @Provides
    @Singleton
    fun deviceCapabilities(
        @ApplicationContext context: Context,
    ): DeviceCapabilities = DeviceCapabilities.from(context.getSystemService(Context.SENSOR_SERVICE) as SensorManager)
}
