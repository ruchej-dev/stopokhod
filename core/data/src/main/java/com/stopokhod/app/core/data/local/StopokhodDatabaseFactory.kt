package com.stopokhod.app.core.data.local

import android.content.Context
import androidx.room.Room

/**
 * Builds the single Room database instance.
 *
 * There is deliberately no `fallbackToDestructiveMigration()`: a silent wipe of the user's step
 * history is worse than a visible failure (docs/AUDIT.md B14). Every schema change ships an
 * explicit migration and a migration test.
 */
internal object StopokhodDatabaseFactory {
    fun create(context: Context): StopokhodDatabase =
        Room
            .databaseBuilder(context.applicationContext, StopokhodDatabase::class.java, StopokhodDatabase.NAME)
            .build()
}
