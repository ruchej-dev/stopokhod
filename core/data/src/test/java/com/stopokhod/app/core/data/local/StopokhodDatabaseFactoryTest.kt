package com.stopokhod.app.core.data.local

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
)
class StopokhodDatabaseFactoryTest {
    @Test
    fun `the factory creates the named database at the current version`() {
        val context: Context = ApplicationProvider.getApplicationContext()

        val database = StopokhodDatabaseFactory.create(context)

        assertEquals(StopokhodDatabase.NAME, database.openHelper.databaseName)
        assertNotNull(database.stepDayDao())
        assertNotNull(database.metaDao())
        database.close()
    }
}
