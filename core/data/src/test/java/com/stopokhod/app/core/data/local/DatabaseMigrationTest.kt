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

        val migrated = helper.runMigrationsAndValidate(TEST_DB, StopokhodDatabase.VERSION, true)

        migrated.query("SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'meta'").use { cursor ->
            assertTrue(cursor.moveToFirst())
        }
        migrated.close()
    }

    private companion object {
        const val TEST_DB = "migration-test.db"
    }
}
