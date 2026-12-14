package com.stopokhod.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [StepDayEntity::class, MetaEntity::class],
    version = StopokhodDatabase.VERSION,
    exportSchema = true,
)
abstract class StopokhodDatabase : RoomDatabase() {
    abstract fun stepDayDao(): StepDayDao

    abstract fun metaDao(): MetaDao

    companion object {
        const val VERSION = 1
        const val NAME = "stopokhod.db"
    }
}
