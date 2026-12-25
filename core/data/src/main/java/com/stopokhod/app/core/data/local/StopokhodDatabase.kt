package com.stopokhod.app.core.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        StepDayEntity::class,
        MetaEntity::class,
        WorkoutSessionEntity::class,
        WorkoutLapEntity::class,
        WorkoutSampleEntity::class,
        WorkoutTrackPointEntity::class,
        WorkoutStopEntity::class,
    ],
    version = StopokhodDatabase.VERSION,
    exportSchema = true,
)
internal abstract class StopokhodDatabase : RoomDatabase() {
    abstract fun stepDayDao(): StepDayDao

    abstract fun metaDao(): MetaDao

    abstract fun workoutDao(): WorkoutDao

    companion object {
        const val VERSION = 8
        const val NAME = "stopokhod.db"
    }
}
