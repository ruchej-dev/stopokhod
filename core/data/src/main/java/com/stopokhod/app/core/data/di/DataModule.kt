package com.stopokhod.app.core.data.di

import android.content.Context
import com.stopokhod.app.core.data.DataManagement
import com.stopokhod.app.core.data.LegacySteps
import com.stopokhod.app.core.data.MapTileRepository
import com.stopokhod.app.core.data.RoomDataManagement
import com.stopokhod.app.core.data.RoomStepRepository
import com.stopokhod.app.core.data.SharedPreferencesLegacySteps
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.WorkoutRepository
import com.stopokhod.app.core.data.debug.FileStepDebugRepository
import com.stopokhod.app.core.data.debug.StepDebugRepository
import com.stopokhod.app.core.data.diagnostics.CrashReporting
import com.stopokhod.app.core.data.health.AndroidHealthConnectGateway
import com.stopokhod.app.core.data.health.DefaultHealthConnectSync
import com.stopokhod.app.core.data.health.HealthConnectGateway
import com.stopokhod.app.core.data.health.HealthConnectSync
import com.stopokhod.app.core.data.local.MetaDao
import com.stopokhod.app.core.data.local.StepDayDao
import com.stopokhod.app.core.data.local.StopokhodDatabase
import com.stopokhod.app.core.data.local.StopokhodDatabaseFactory
import com.stopokhod.app.core.data.settings.LegacySettings
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.SystemClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

/** Hilt bindings for the clock, the step history storage and the repositories. */
@Module
@InstallIn(SingletonComponent::class)
internal object DataModule {
    @Provides
    @Singleton
    internal fun clock(): Clock = SystemClock()

    @Provides
    @Singleton
    @ApplicationScope
    internal fun applicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Provides
    @Singleton
    internal fun database(
        @ApplicationContext context: Context,
    ): StopokhodDatabase = StopokhodDatabaseFactory.create(context)

    @Provides
    internal fun stepDayDao(database: StopokhodDatabase): StepDayDao = database.stepDayDao()

    @Provides
    internal fun metaDao(database: StopokhodDatabase): MetaDao = database.metaDao()

    @Provides
    @Singleton
    internal fun legacySteps(
        @ApplicationContext context: Context,
    ): LegacySteps = SharedPreferencesLegacySteps(context)

    @Provides
    @Singleton
    internal fun dataManagement(
        dao: StepDayDao,
        stepRepository: StepRepository,
        workoutRepository: WorkoutRepository,
        mapTiles: MapTileRepository,
        settingsRepository: SettingsRepository,
        legacySteps: LegacySteps,
        legacySettings: LegacySettings,
        crashReporting: CrashReporting,
        debug: StepDebugRepository,
        clock: Clock,
        @ApplicationContext context: Context,
    ): DataManagement =
        RoomDataManagement(
            dao = dao,
            steps = stepRepository,
            workouts = workoutRepository,
            mapTiles = mapTiles,
            settings = settingsRepository,
            legacySteps = legacySteps,
            legacySettings = legacySettings,
            crashReporting = crashReporting,
            debug = debug,
            clock = clock,
            context = context,
        )

    @Provides
    @Singleton
    internal fun healthConnectGateway(
        @ApplicationContext context: Context,
        clock: Clock,
    ): HealthConnectGateway = AndroidHealthConnectGateway(context, clock)

    @Provides
    @Singleton
    internal fun healthConnectSync(
        gateway: HealthConnectGateway,
        steps: StepRepository,
        settings: SettingsRepository,
        clock: Clock,
    ): HealthConnectSync =
        DefaultHealthConnectSync(
            gateway = gateway,
            steps = steps,
            settings = settings,
            clock = clock,
        )

    @Provides
    @Singleton
    internal fun stepDebugRepository(
        @ApplicationContext context: Context,
        clock: Clock,
        @ApplicationScope scope: CoroutineScope,
    ): StepDebugRepository =
        FileStepDebugRepository(
            context = context,
            clock = clock,
            scope = scope,
        )

    @Provides
    @Singleton
    internal fun stepRepository(
        dao: StepDayDao,
        metaDao: MetaDao,
        clock: Clock,
        @ApplicationScope scope: CoroutineScope,
        legacy: LegacySteps,
    ): StepRepository =
        RoomStepRepository(
            dao = dao,
            metaDao = metaDao,
            clock = clock,
            scope = scope,
            legacy = legacy,
        )
}
