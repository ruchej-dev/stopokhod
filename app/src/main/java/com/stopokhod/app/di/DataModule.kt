package com.stopokhod.app.di

import android.content.Context
import android.hardware.SensorManager
import com.stopokhod.app.data.Clock
import com.stopokhod.app.data.DeviceCapabilities
import com.stopokhod.app.data.LegacySteps
import com.stopokhod.app.data.SharedPreferencesLegacySteps
import com.stopokhod.app.data.StepRepository
import com.stopokhod.app.data.SystemClock
import com.stopokhod.app.data.local.MetaDao
import com.stopokhod.app.data.local.StepDayDao
import com.stopokhod.app.data.local.StopokhodDatabase
import com.stopokhod.app.data.local.StopokhodDatabaseFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

/**
 * Composition root bindings for storage, the clock and device capabilities.
 *
 * Nothing here is reachable through the [android.app.Application] instance: screens and the
 * tracking service receive their dependencies through Hilt (docs/AUDIT.md A1).
 */
@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun clock(): Clock = SystemClock()

    @Provides
    @Singleton
    @ApplicationScope
    fun applicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Provides
    @Singleton
    fun database(
        @ApplicationContext context: Context,
    ): StopokhodDatabase = StopokhodDatabaseFactory.create(context)

    @Provides
    fun stepDayDao(database: StopokhodDatabase): StepDayDao = database.stepDayDao()

    @Provides
    fun metaDao(database: StopokhodDatabase): MetaDao = database.metaDao()

    @Provides
    @Singleton
    fun legacySteps(
        @ApplicationContext context: Context,
    ): LegacySteps = SharedPreferencesLegacySteps(context)

    @Provides
    @Singleton
    fun stepRepository(
        dao: StepDayDao,
        metaDao: MetaDao,
        clock: Clock,
        @ApplicationScope scope: CoroutineScope,
        legacy: LegacySteps,
    ): StepRepository =
        StepRepository(
            dao = dao,
            metaDao = metaDao,
            clock = clock,
            scope = scope,
            legacy = legacy,
        )

    @Provides
    @Singleton
    fun deviceCapabilities(
        @ApplicationContext context: Context,
    ): DeviceCapabilities = DeviceCapabilities.from(context.getSystemService(Context.SENSOR_SERVICE) as SensorManager)
}
