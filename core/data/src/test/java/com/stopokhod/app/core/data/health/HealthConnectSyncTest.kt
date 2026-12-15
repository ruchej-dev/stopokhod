package com.stopokhod.app.core.data.health

import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.AppLanguage
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.MapProvider
import com.stopokhod.app.core.model.RouteDetail
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Opt-in Health Connect import/export rules (docs/REFACTOR_PLAN.md R6.6). */
class HealthConnectSyncTest {
    private val today = LocalDate.of(2024, 5, 15)
    private val gateway = FakeGateway()
    private val steps = FakeSteps(today)
    private val settings = FakeSettings()
    private val clock =
        object : Clock {
            override fun today(): LocalDate = today

            override fun now(): Instant = today.atStartOfDay().toInstant(ZoneOffset.UTC)
        }

    private fun sync() =
        DefaultHealthConnectSync(
            gateway = gateway,
            steps = steps,
            settings = settings,
            clock = clock,
        )

    @Test
    fun `import and export are refused while the opt-in is off`() =
        runTest {
            val result = sync().importMissingDays()
            val export = sync().exportAll()

            assertTrue(result.isFailure)
            assertTrue(export.isFailure)
            assertEquals(0, gateway.reads)
            assertTrue(gateway.written.isEmpty())
        }

    @Test
    fun `import fills only missing past days with positive Health Connect steps`() =
        runTest {
            enable()
            steps.historyFlow.value = listOf(StepDay(today.minusDays(2), 3_000))
            steps.todayFlow.value = StepDay(today, 5_000)
            gateway.days =
                listOf(
                    StepDay(today, 5_000),
                    StepDay(today.minusDays(1), 2_000),
                    StepDay(today.minusDays(2), 1_000),
                    StepDay(today.minusDays(3), 0),
                    StepDay(today.minusDays(4), 1_500),
                )

            val outcome = sync().importMissingDays().getOrThrow()

            assertEquals(2, outcome.importedDays)
            assertEquals(3_500, outcome.importedSteps)
            assertEquals(
                listOf(
                    StepDay(today.minusDays(4), 1_500),
                    StepDay(today.minusDays(1), 2_000),
                ),
                steps.imported.single().sortedBy { it.date },
            )
        }

    @Test
    fun `import with nothing missing writes nothing`() =
        runTest {
            enable()
            gateway.days = listOf(StepDay(today.minusDays(1), 0))

            val outcome = sync().importMissingDays().getOrThrow()

            assertEquals(0, outcome.importedDays)
            assertEquals(0, outcome.importedSteps)
            assertTrue(steps.imported.isEmpty())
        }

    @Test
    fun `a gateway read failure is returned as a failure`() =
        runTest {
            enable()
            gateway.failRead = true

            assertTrue(sync().importMissingDays().isFailure)
            assertTrue(steps.imported.isEmpty())
        }

    @Test
    fun `a repository write failure is returned as a failure`() =
        runTest {
            enable()
            gateway.days = listOf(StepDay(today.minusDays(1), 2_000))
            steps.failImport = true

            assertTrue(sync().importMissingDays().isFailure)
        }

    @Test
    fun `a non-positive import window is rejected`() =
        runTest {
            enable()

            val result = runCatching { sync().importMissingDays(days = 0) }

            assertTrue(result.isFailure)
        }

    @Test
    fun `export sends positive days with today's live row and skips zeros`() =
        runTest {
            enable()
            steps.historyFlow.value =
                listOf(
                    StepDay(today.minusDays(2), 0),
                    StepDay(today.minusDays(1), 2_000),
                    StepDay(today, 100),
                )
            steps.todayFlow.value = StepDay(today, 4_200)

            val written = sync().exportAll().getOrThrow()

            assertEquals(2, written)
            assertEquals(
                listOf(StepDay(today.minusDays(1), 2_000), StepDay(today, 4_200)),
                gateway.written.single(),
            )
        }

    @Test
    fun `an export write failure is returned as a failure`() =
        runTest {
            enable()
            steps.todayFlow.value = StepDay(today, 1_000)
            gateway.failWrite = true

            assertTrue(sync().exportAll().isFailure)
        }

    private suspend fun enable() {
        assertTrue(settings.setHealthConnectEnabled(true).isSuccess)
    }

    private class FakeGateway : HealthConnectGateway {
        var days: List<StepDay> = emptyList()
        var reads = 0
        var failRead = false
        var failWrite = false
        val written = mutableListOf<List<StepDay>>()

        override suspend fun status(): HealthConnectStatus = HealthConnectStatus.AVAILABLE

        override suspend fun hasPermissions(): Boolean = true

        override suspend fun readDailySteps(days: Int): Result<List<StepDay>> {
            reads++
            return if (failRead) Result.failure(IllegalStateException("provider error")) else Result.success(this.days)
        }

        override suspend fun writeDailySteps(days: List<StepDay>): Result<Int> {
            if (failWrite) return Result.failure(IllegalStateException("write error"))
            written += days
            return Result.success(days.size)
        }
    }

    private class FakeSteps(
        private val date: LocalDate,
    ) : StepRepository {
        val todayFlow = MutableStateFlow(StepDay(date, 0))
        val historyFlow = MutableStateFlow<List<StepDay>>(emptyList())
        override val today: StateFlow<StepDay> = todayFlow
        override val history: StateFlow<List<StepDay>> = historyFlow
        val imported = mutableListOf<List<StepDay>>()
        var failImport = false

        override fun initialize() = Unit

        override fun syncDay() = Unit

        override fun onRawCounter(
            raw: Float,
            sensitivity: Sensitivity,
        ): Int = 0

        override fun addSteps(
            delta: Int,
            sensitivity: Sensitivity,
        ): Int = 0

        override fun setTodaySteps(steps: Int) = Unit

        override suspend fun setDaySteps(
            date: LocalDate,
            steps: Int,
        ): Result<Unit> = Result.success(Unit)

        override suspend fun importDays(days: List<StepDay>): Result<Int> {
            if (failImport) return Result.failure(IllegalStateException("disk full"))
            imported += days
            return Result.success(days.size)
        }

        override suspend fun deleteAll(): Result<Unit> = Result.success(Unit)
    }

    private class FakeSettings : SettingsRepository {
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
        override val mapProvider: StateFlow<MapProvider> = MutableStateFlow(MapProvider.OPEN_STREET_MAP)
        override val routeDetail: StateFlow<RouteDetail> = MutableStateFlow(RouteDetail.NORMAL)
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

        override suspend fun setMapProvider(provider: MapProvider) = Result.success(Unit)

        override suspend fun setRouteDetail(detail: RouteDetail) = Result.success(Unit)

        override suspend fun setCartoApiKey(key: String) = Result.success(Unit)

        override suspend fun setGoogleApiKey(key: String) = Result.success(Unit)

        override suspend fun setAppIcon(icon: AppIcon) = Result.success(Unit)

        override suspend fun setAppLanguage(language: AppLanguage) = Result.success(Unit)

        override suspend fun setOnboardingCompleted(completed: Boolean) = Result.success(Unit)

        override suspend fun setShowEmptyDays(show: Boolean) = Result.success(Unit)

        override suspend fun setHealthConnectEnabled(enabled: Boolean): Result<Unit> {
            flow.value = flow.value.copy(healthConnectEnabled = enabled)
            return Result.success(Unit)
        }

        override suspend fun resetToDefaults() = Result.success(Unit)
    }
}
