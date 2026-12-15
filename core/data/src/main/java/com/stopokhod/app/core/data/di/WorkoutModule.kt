package com.stopokhod.app.core.data.di

import android.content.Context
import com.stopokhod.app.core.data.HttpMapTileRepository
import com.stopokhod.app.core.data.MapTileRepository
import com.stopokhod.app.core.data.RoomWorkoutRepository
import com.stopokhod.app.core.data.WorkoutRepository
import com.stopokhod.app.core.data.local.StopokhodDatabase
import com.stopokhod.app.core.data.local.WorkoutDao
import com.stopokhod.app.core.model.Clock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import javax.inject.Singleton

/** Hilt bindings for workouts and route map tiles. */
@Module
@InstallIn(SingletonComponent::class)
internal object WorkoutModule {
    @Provides
    internal fun workoutDao(database: StopokhodDatabase): WorkoutDao = database.workoutDao()

    @Provides
    @Singleton
    internal fun mapTileRepository(
        @ApplicationContext context: Context,
    ): MapTileRepository = HttpMapTileRepository(context)

    @Provides
    @Singleton
    internal fun workoutRepository(
        dao: WorkoutDao,
        database: StopokhodDatabase,
        clock: Clock,
        @ApplicationScope scope: CoroutineScope,
    ): WorkoutRepository =
        RoomWorkoutRepository(
            dao = dao,
            database = database,
            clock = clock,
            scope = scope,
        )
}
