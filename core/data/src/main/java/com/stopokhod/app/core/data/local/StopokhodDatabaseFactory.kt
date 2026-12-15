package com.stopokhod.app.core.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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
            .addMigrations(*DatabaseMigrations.ALL)
            .build()
}

/** Explicit schema migrations; every new version adds one and a test in `DatabaseMigrationTest`. */
internal object DatabaseMigrations {
    /** Adds the workout history tables (sessions, laps, chart samples); existing steps are untouched. */
    val MIGRATION_1_2 =
        object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `workout_session` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `started_at_ms` INTEGER NOT NULL,
                        `ended_at_ms` INTEGER NOT NULL,
                        `active_duration_ms` INTEGER NOT NULL,
                        `steps` INTEGER NOT NULL,
                        `distance_m` REAL NOT NULL,
                        `average_speed_kmh` REAL NOT NULL,
                        `max_speed_kmh` REAL NOT NULL,
                        `step_length_cm` REAL NOT NULL,
                        `sensor_source` TEXT
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `workout_lap` (
                        `session_id` INTEGER NOT NULL,
                        `lap_index` INTEGER NOT NULL,
                        `duration_ms` INTEGER NOT NULL,
                        `steps` INTEGER NOT NULL,
                        `distance_m` REAL NOT NULL,
                        `average_speed_kmh` REAL NOT NULL,
                        PRIMARY KEY(`session_id`, `lap_index`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `workout_sample` (
                        `session_id` INTEGER NOT NULL,
                        `elapsed_ms` INTEGER NOT NULL,
                        `distance_m` REAL NOT NULL,
                        `speed_kmh` REAL NOT NULL,
                        `steps` INTEGER NOT NULL,
                        PRIMARY KEY(`session_id`, `elapsed_ms`)
                    )
                    """.trimIndent(),
                )
            }
        }

    /** Adds the workout kind, lap length and lap goal; existing sessions become FREE workouts. */
    val MIGRATION_2_3 =
        object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `workout_session` ADD COLUMN `kind` TEXT")
                db.execSQL("ALTER TABLE `workout_session` ADD COLUMN `lap_length_m` REAL")
                db.execSQL("ALTER TABLE `workout_session` ADD COLUMN `goal_laps` INTEGER")
            }
        }

    /** Adds route points and the GPS distance flag of a workout session. */
    val MIGRATION_3_4 =
        object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `workout_session` ADD COLUMN `uses_gps_distance` INTEGER")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `workout_track_point` (
                        `session_id` INTEGER NOT NULL,
                        `point_index` INTEGER NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `elapsed_ms` INTEGER NOT NULL,
                        `accuracy_m` REAL NOT NULL,
                        PRIMARY KEY(`session_id`, `point_index`)
                    )
                    """.trimIndent(),
                )
            }
        }

    /** Adds soft-delete timestamps so deleted workouts can wait in the trash before purging. */
    val MIGRATION_4_5 =
        object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `workout_session` ADD COLUMN `deleted_at_ms` INTEGER")
            }
        }

    /** Adds the optional user-given workout name. */
    val MIGRATION_5_6 =
        object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `workout_session` ADD COLUMN `name` TEXT")
            }
        }

    val ALL: Array<Migration> =
        arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
}
