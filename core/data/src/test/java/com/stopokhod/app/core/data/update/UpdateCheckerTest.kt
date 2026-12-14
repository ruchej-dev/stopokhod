package com.stopokhod.app.core.data.update

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/** GitHub update check: version comparison, JSON parsing and failure handling (docs/RELEASING.md). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
)
class UpdateCheckerTest {
    private fun checker(
        current: AppVersion = AppVersion("1.2.0", 3),
        json: () -> String = { RELEASE_JSON },
    ) = GitHubUpdateChecker(
        currentVersion = { current },
        fetchReleaseJson = { json() },
        ioDispatcher = UnconfinedTestDispatcher(),
    )

    @Test
    fun `a newer release is detected and the tag is normalised`() =
        runTest {
            val result = checker().checkForUpdates().getOrThrow()

            assertEquals("1.2.0", result.currentVersion)
            assertEquals("1.3.0", result.latestVersion)
            assertEquals(RELEASE_URL, result.releaseUrl)
            assertTrue(result.updateAvailable)
        }

    @Test
    fun `the same version is up to date`() =
        runTest {
            val result =
                checker(current = AppVersion("1.3.0", 4))
                    .checkForUpdates()
                    .getOrThrow()

            assertFalse(result.updateAvailable)
        }

    @Test
    fun `an older release is not offered as an update`() =
        runTest {
            val result =
                checker(current = AppVersion("1.4.0", 5))
                    .checkForUpdates()
                    .getOrThrow()

            assertFalse(result.updateAvailable)
        }

    @Test
    fun `version comparison handles different segment counts`() {
        assertTrue(isNewerVersion("1.2.1", "1.2"))
        assertTrue(isNewerVersion("2.0.0", "1.9.9"))
        assertTrue(isNewerVersion("v1.10.0", "1.9.0"))
        assertFalse(isNewerVersion("1.2.0", "1.2.0"))
        assertFalse(isNewerVersion("1.2.0", "1.2.1"))
        assertFalse(isNewerVersion("not-a-version", "1.2.0"))
    }

    @Test
    fun `a malformed release payload is a visible failure`() =
        runTest {
            val malformed = checker(json = { "{not json" }).checkForUpdates()
            val missingFields = checker(json = { "{}" }).checkForUpdates()

            assertTrue(malformed.isFailure)
            assertTrue(missingFields.isFailure)
        }

    @Test
    fun `a network failure is returned instead of thrown`() =
        runTest {
            val result = checker(json = { throw IOException("offline") }).checkForUpdates()

            assertTrue(result.isFailure)
        }

    @Test
    fun `the installed version is read from package manager`() =
        runTest {
            val context: Context = ApplicationProvider.getApplicationContext()
            val version = readInstalledVersion(context)

            assertTrue(version.name.isNotBlank())
            assertEquals("${version.name} (${version.code})", version.display)
        }

    @Test
    fun `the app version comes from the injected provider`() =
        runTest {
            assertEquals("1.2.0 (3)", checker().appVersion().display)
        }

    private companion object {
        const val RELEASE_URL = "https://github.com/ruchej-dev/stopokhod/releases/tag/v1.3.0"
        const val RELEASE_JSON =
            """{"tag_name":"v1.3.0","html_url":"https://github.com/ruchej-dev/stopokhod/releases/tag/v1.3.0"}"""
    }
}
