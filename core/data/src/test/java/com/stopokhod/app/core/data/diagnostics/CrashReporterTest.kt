package com.stopokhod.app.core.data.diagnostics

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.LocalDate

/** Local crash reporting with opt-out and privacy guarantees (docs/REFACTOR_PLAN.md R4.5). */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
)
class CrashReporterTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val settings = FakeCrashSettings()
    private val clock = FixedClock()
    private val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher())
    private val reportFile = File(context.filesDir, "crash_reports/last_crash.txt")

    @Before
    fun setUp() {
        reportFile.delete()
    }

    @After
    fun tearDown() {
        reportFile.delete()
    }

    private fun reporter() = CrashReporter(context, settings, clock, scope)

    @Test
    fun `a crash is saved locally when reporting is enabled`() =
        runTest {
            CrashContext.mark(CrashComponent.SERVICE)
            val reporter = reporter()

            reporter.record(Thread.currentThread(), IllegalStateException("secret"))

            val report = reporter.lastReport.value
            assertNotNull(report)
            assertEquals(CrashComponent.SERVICE, report?.component)
            assertEquals("java.lang.IllegalStateException", report?.exceptionType)
            assertEquals(clock.now(), report?.occurredAt)
            assertTrue(reportFile.exists())
            assertFalse(reportFile.readText().contains("secret"))
            advanceUntilIdle()
            CrashContext.mark(CrashComponent.APP)
        }

    @Test
    fun `nothing is written when the user opted out`() =
        runTest {
            settings.update { it.copy(crashReportsOptOut = true) }
            val reporter = reporter()

            reporter.record(Thread.currentThread(), IllegalStateException("boom"))

            assertNull(reporter.lastReport.value)
            assertFalse(reportFile.exists())
        }

    @Test
    fun `an existing report is loaded on start`() =
        runTest {
            reporter().record(Thread.currentThread(), IllegalStateException("boom"))
            val restarted = reporter()
            advanceUntilIdle()

            assertNotNull(restarted.lastReport.value)
        }

    @Test
    fun `clearing removes the file and the state`() =
        runTest {
            val reporter = reporter()
            reporter.record(Thread.currentThread(), IllegalStateException("boom"))
            assertTrue(reportFile.exists())

            reporter.clear()
            advanceUntilIdle()

            assertNull(reporter.lastReport.value)
            assertFalse(reportFile.exists())
        }

    private class FixedClock : Clock {
        private val instant = Instant.parse("2024-05-15T10:15:30Z")

        override fun today(): LocalDate = LocalDate.of(2024, 5, 15)

        override fun now(): Instant = instant
    }

    private class FakeCrashSettings : SettingsRepository {
        private val flow = MutableStateFlow(UserSettings())
        override val settings: StateFlow<UserSettings> = flow
        override val goal: StateFlow<Goal> = MutableStateFlow(UserSettings().goal)
        override val weight: StateFlow<Weight> = MutableStateFlow(UserSettings().weight)
        override val stepLength: StateFlow<StepLength> = MutableStateFlow(UserSettings().stepLength)
        override val sensitivity: StateFlow<Sensitivity> = MutableStateFlow(UserSettings().sensitivity)
        override val appIcon: StateFlow<AppIcon> = MutableStateFlow(AppIcon.DEFAULT)
        override val trackingPaused: StateFlow<Boolean> = MutableStateFlow(false)
        override val crashReportsOptOut: StateFlow<Boolean> = MutableStateFlow(false)
        override val analyticsOptIn: StateFlow<Boolean> = MutableStateFlow(false)
        override val showEmptyDays: StateFlow<Boolean> = MutableStateFlow(false)
        override val healthConnectEnabled: StateFlow<Boolean> = MutableStateFlow(false)
        override val mapProvider: StateFlow<com.stopokhod.app.core.model.MapProvider> =
            MutableStateFlow(com.stopokhod.app.core.model.MapProvider.OPEN_STREET_MAP)
        override val routeDetail: StateFlow<com.stopokhod.app.core.model.RouteDetail> =
            MutableStateFlow(com.stopokhod.app.core.model.RouteDetail.NORMAL)

        fun update(transform: (UserSettings) -> UserSettings) {
            flow.value = transform(flow.value)
        }

        override val cartoApiKey: StateFlow<String> = MutableStateFlow("")
        override val googleApiKey: StateFlow<String> = MutableStateFlow("")

        override suspend fun initialize() = Unit

        override suspend fun current(): UserSettings = flow.value

        override suspend fun setGoal(steps: Int) = Result.success(Unit)

        override suspend fun setWeight(kilograms: Float) = Result.success(Unit)

        override suspend fun setStepLength(centimeters: Float) = Result.success(Unit)

        override suspend fun setSensitivity(points: Int) = Result.success(Unit)

        override suspend fun setTrackingPaused(paused: Boolean) = Result.success(Unit)

        override suspend fun setCrashReportsOptOut(optOut: Boolean) = Result.success(Unit)

        override suspend fun setAnalyticsOptIn(optIn: Boolean) = Result.success(Unit)

        override suspend fun setMapProvider(provider: com.stopokhod.app.core.model.MapProvider): Result<Unit> =
            Result.success(Unit)

        override suspend fun setRouteDetail(detail: com.stopokhod.app.core.model.RouteDetail): Result<Unit> =
            Result.success(Unit)

        override suspend fun setAppIcon(icon: AppIcon) = Result.success(Unit)

        override suspend fun setAppLanguage(language: com.stopokhod.app.core.model.AppLanguage): Result<Unit> =
            Result.success(Unit)

        override suspend fun setCartoApiKey(key: String): Result<Unit> = Result.success(Unit)

        override suspend fun setGoogleApiKey(key: String): Result<Unit> = Result.success(Unit)

        override suspend fun setHealthConnectEnabled(enabled: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun setShowEmptyDays(show: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun setOnboardingCompleted(completed: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun resetToDefaults(): Result<Unit> = Result.success(Unit)
    }
}
