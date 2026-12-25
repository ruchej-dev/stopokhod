package com.stopokhod.app.core.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Room schema guard: the exported schema must match the database class, and the v1 schema can be
 * created and migrated to the current version without data loss (docs/REFACTOR_PLAN.md R2.1, R4.1).
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
)
class DatabaseMigrationTest {
    @get:Rule
    val helper =
        MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            StopokhodDatabase::class.java,
        )

    @Test
    fun `the current schema version is validated against the exported json`() {
        val database = helper.createDatabase(TEST_DB, StopokhodDatabase.VERSION)

        database.execSQL("INSERT INTO steps_day (date, steps, updatedAtEpochMs) VALUES ('2024-05-15', 42, 0)")
        database.query("SELECT steps FROM steps_day WHERE date = '2024-05-15'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(42, cursor.getInt(0))
        }
        database.close()
    }

    @Test
    fun `a fresh database migrates to the latest version with no pending migrations`() {
        helper.createDatabase(TEST_DB, 1).close()

        val migrated =
            helper.runMigrationsAndValidate(TEST_DB, StopokhodDatabase.VERSION, true, *DatabaseMigrations.ALL)

        migrated.query("SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'meta'").use { cursor ->
            assertTrue(cursor.moveToFirst())
        }
        migrated.close()
    }

    @Test
    fun `migration from version 1 keeps steps and adds the workout tables`() {
        val v1 = helper.createDatabase(TEST_DB, 1)
        v1.execSQL("INSERT INTO steps_day (date, steps, updatedAtEpochMs) VALUES ('2024-05-15', 1234, 0)")
        v1.close()

        val migrated =
            helper.runMigrationsAndValidate(TEST_DB, StopokhodDatabase.VERSION, true, *DatabaseMigrations.ALL)

        migrated.query("SELECT steps FROM steps_day WHERE date = '2024-05-15'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1234, cursor.getInt(0))
        }
        listOf("workout_session", "workout_lap", "workout_sample").forEach { table ->
            migrated.query("SELECT name FROM sqlite_master WHERE type = 'table' AND name = '$table'").use { cursor ->
                assertTrue("missing table $table", cursor.moveToFirst())
            }
        }
        migrated.close()
    }

    @Test
    fun `migration from version 2 keeps sessions and defaults them to free workouts`() {
        val v2 = helper.createDatabase(TEST_DB, 2)
        v2.execSQL(
            "INSERT INTO workout_session " +
                "(started_at_ms, ended_at_ms, active_duration_ms, steps, distance_m, " +
                "average_speed_kmh, max_speed_kmh, step_length_cm, sensor_source) " +
                "VALUES (1000, 2000, 1000, 10, 7.5, 27.0, 30.0, 75.0, 'STEP_COUNTER')",
        )
        v2.close()

        val migrated =
            helper.runMigrationsAndValidate(TEST_DB, StopokhodDatabase.VERSION, true, *DatabaseMigrations.ALL)

        migrated
            .query("SELECT steps, kind, lap_length_m, goal_laps, uses_gps_distance FROM workout_session")
            .use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(10, cursor.getInt(0))
                assertTrue(cursor.isNull(1))
                assertTrue(cursor.isNull(2))
                assertTrue(cursor.isNull(3))
                assertTrue(cursor.isNull(4))
            }
        migrated
            .query("SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'workout_track_point'")
            .use { cursor ->
                assertTrue(cursor.moveToFirst())
            }
        migrated.close()
    }

    @Test
    fun `migration from version 4 keeps sessions and adds a null trash timestamp`() {
        val v4 = helper.createDatabase(TEST_DB, 4)
        v4.execSQL(
            "INSERT INTO workout_session " +
                "(started_at_ms, ended_at_ms, active_duration_ms, steps, distance_m, " +
                "average_speed_kmh, max_speed_kmh, step_length_cm, sensor_source, uses_gps_distance) " +
                "VALUES (1000, 2000, 1000, 10, 7.5, 27.0, 30.0, 75.0, 'STEP_COUNTER', 1)",
        )
        v4.close()

        val migrated =
            helper.runMigrationsAndValidate(TEST_DB, StopokhodDatabase.VERSION, true, *DatabaseMigrations.ALL)

        migrated.query("SELECT steps, deleted_at_ms FROM workout_session").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(10, cursor.getInt(0))
            assertTrue(cursor.isNull(1))
        }
        migrated.close()
    }

    @Test
    fun `migration from version 5 keeps sessions and adds null names`() {
        val v5 = helper.createDatabase(TEST_DB, 5)
        v5.execSQL(
            "INSERT INTO workout_session " +
                "(started_at_ms, ended_at_ms, active_duration_ms, steps, distance_m, " +
                "average_speed_kmh, max_speed_kmh, step_length_cm, sensor_source, deleted_at_ms) " +
                "VALUES (1000, 2000, 1000, 10, 7.5, 27.0, 30.0, 75.0, 'STEP_COUNTER', NULL)",
        )
        v5.close()

        val migrated =
            helper.runMigrationsAndValidate(TEST_DB, StopokhodDatabase.VERSION, true, *DatabaseMigrations.ALL)

        migrated.query("SELECT steps, name FROM workout_session").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(10, cursor.getInt(0))
            assertTrue(cursor.isNull(1))
        }
        migrated.close()
    }

    @Test
    fun `migration from version 6 adds default zero motion to workout samples`() {
        val v6 = helper.createDatabase(TEST_DB, 6)
        v6.execSQL(
            "INSERT INTO workout_sample (session_id, elapsed_ms, distance_m, speed_kmh, steps) " +
                "VALUES (1, 5000, 7.5, 5.4, 10)",
        )
        v6.close()

        val migrated =
            helper.runMigrationsAndValidate(TEST_DB, StopokhodDatabase.VERSION, true, *DatabaseMigrations.ALL)

        migrated.query("SELECT distance_m, motion_mps2 FROM workout_sample").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(7.5f, cursor.getFloat(0), 0.01f)
            assertEquals(0f, cursor.getFloat(1), 0.001f)
        }
        migrated.close()
    }

    @Test
    fun `migration from version 7 adds stop table and motion fields`() {
        val v7 = helper.createDatabase(TEST_DB, 7)
        v7.execSQL(
            "INSERT INTO workout_session " +
                "(started_at_ms, ended_at_ms, active_duration_ms, steps, distance_m, " +
                "average_speed_kmh, max_speed_kmh, step_length_cm, sensor_source) " +
                "VALUES (1000, 2000, 1000, 10, 7.5, 27.0, 30.0, 75.0, 'STEP_COUNTER')",
        )
        v7.execSQL(
            "INSERT INTO workout_sample (session_id, elapsed_ms, distance_m, speed_kmh, steps, motion_mps2) " +
                "VALUES (1, 5000, 7.5, 5.4, 10, 1.25)",
        )
        v7.close()

        val migrated =
            helper.runMigrationsAndValidate(TEST_DB, StopokhodDatabase.VERSION, true, *DatabaseMigrations.ALL)

        migrated
            .query(
                "SELECT route_transport, motion_validated, motion_confirmed_distance_m " +
                    "FROM workout_session",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertTrue(cursor.isNull(0))
                assertEquals(0, cursor.getInt(1))
                assertEquals(0f, cursor.getFloat(2), 0.001f)
            }
        migrated
            .query("SELECT motion_mps2, peak_motion_mps2, motion_peak_count, motion_sample_count FROM workout_sample")
            .use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1.25f, cursor.getFloat(0), 0.01f)
                assertEquals(0f, cursor.getFloat(1), 0.001f)
                assertEquals(0, cursor.getInt(2))
                assertEquals(0, cursor.getInt(3))
            }
        migrated
            .query("SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'workout_stop'")
            .use { cursor ->
                assertTrue(cursor.moveToFirst())
            }
        migrated.close()
    }

    private companion object {
        const val TEST_DB = "migration-test.db"
    }
}
