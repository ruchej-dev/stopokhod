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

    /** Adds accelerometer motion energy to chart samples (0 for existing rows). */
    val MIGRATION_6_7 =
        object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `workout_sample` ADD COLUMN `motion_mps2` REAL NOT NULL DEFAULT 0")
            }
        }

    /** Adds motion validation, transport classification, stop markers and peak motion aggregates. */
    val MIGRATION_7_8 =
        object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `workout_sample` ADD COLUMN `peak_motion_mps2` REAL NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `workout_sample` ADD COLUMN `motion_peak_count` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `workout_sample` ADD COLUMN `lateral_peak_mps2` REAL NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `workout_sample` ADD COLUMN `motion_sample_count` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `workout_track_point` ADD COLUMN `motion_confirmed` INTEGER")
                db.execSQL("ALTER TABLE `workout_track_point` ADD COLUMN `motion_confidence` REAL")
                db.execSQL("ALTER TABLE `workout_session` ADD COLUMN `route_transport` TEXT")
                db.execSQL(
                    "ALTER TABLE `workout_session` ADD COLUMN `route_transport_confidence` REAL NOT NULL DEFAULT 0",
                )
                db.execSQL("ALTER TABLE `workout_session` ADD COLUMN `motion_validated` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "ALTER TABLE `workout_session` ADD COLUMN `motion_confirmed_distance_m` REAL NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "ALTER TABLE `workout_session` ADD COLUMN `motion_unconfirmed_distance_m` REAL NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "ALTER TABLE `workout_session` ADD COLUMN `motion_gap_confirmed_ms` INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "ALTER TABLE `workout_session` ADD COLUMN `motion_gap_unconfirmed_ms` INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `workout_stop` (
                        `session_id` INTEGER NOT NULL,
                        `stop_index` INTEGER NOT NULL,
                        `start_elapsed_ms` INTEGER NOT NULL,
                        `end_elapsed_ms` INTEGER NOT NULL,
                        `duration_ms` INTEGER NOT NULL,
                        `steps` INTEGER NOT NULL,
                        `distance_m` REAL NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `radius_m` REAL NOT NULL,
                        PRIMARY KEY(`session_id`, `stop_index`)
                    )
                    """.trimIndent(),
                )
            }
        }

    val ALL: Array<Migration> =
        arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
        )
}
