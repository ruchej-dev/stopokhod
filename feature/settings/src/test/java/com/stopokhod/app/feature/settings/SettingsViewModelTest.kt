package com.stopokhod.app.feature.settings

import app.cash.turbine.test
import com.stopokhod.app.core.data.DataExportSummary
import com.stopokhod.app.core.data.DataImportPlan
import com.stopokhod.app.core.data.DataImportSummary
import com.stopokhod.app.core.data.DataManagement
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.diagnostics.CrashComponent
import com.stopokhod.app.core.data.diagnostics.CrashReport
import com.stopokhod.app.core.data.diagnostics.CrashReporting
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.AppLanguage
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.MapProvider
import com.stopokhod.app.core.model.RouteDetail
import com.stopokhod.app.core.model.RoutePoint
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val settings = FakeSettingsRepository()
    private val steps = FakeSettingsSteps()
    private val crashReporting = FakeCrashReporting()
    private val data = FakeDataManagement()
    private val viewModel by lazy { SettingsViewModel(settings, steps, crashReporting, data) }
    private val sampleCrash =
        CrashReport(
            occurredAt = Instant.parse("2024-05-15T10:15:30Z"),
            component = CrashComponent.SERVICE,
            threadName = "main",
            exceptionType = "java.lang.IllegalStateException",
            stackTrace = "java.lang.IllegalStateException\n\tat Example.run(Example.kt:1)",
            appVersion = "1.0.0 (1)",
        )

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `the initial state mirrors the stored app settings`() =
        runTest {
            settings.update { it.copy(appIcon = AppIcon.HEAD, appLanguage = AppLanguage.RUSSIAN) }

            viewModel.uiState.test {
                val state = awaitItem()
                assertEquals(AppIcon.HEAD, state.appIcon)
                assertEquals(AppLanguage.RUSSIAN, state.appLanguage)
                assertFalse(state.saveFailed)
                assertFalse(state.iconChangeFailed)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a failed save is visible in the state and clears after a success`() =
        runTest {
            settings.failNext = true

            viewModel.uiState.test {
                assertFalse(awaitItem().saveFailed)

                viewModel.setAnalyticsOptIn(true)
                assertTrue(awaitItem().saveFailed)

                viewModel.setAnalyticsOptIn(false)
                assertFalse(awaitItem().saveFailed)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a failed icon switch is visible and keeps the previous icon`() =
        runTest {
            settings.failIcon = true

            viewModel.uiState.test {
                assertEquals(AppIcon.DEFAULT, awaitItem().appIcon)

                viewModel.setAppIcon(AppIcon.CHIBI)
                val state = awaitItem()
                assertTrue(state.iconChangeFailed)
                assertEquals(AppIcon.DEFAULT, state.appIcon)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a successful icon switch is stored and shown`() =
        runTest {
            viewModel.uiState.test {
                awaitItem()

                viewModel.setAppIcon(AppIcon.HEAD)
                val state = awaitItem()
                assertFalse(state.iconChangeFailed)
                assertEquals(AppIcon.HEAD, state.appIcon)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `opting out of crash reports saves the flag and deletes the report`() =
        runTest {
            crashReporting.reportFlow.value = sampleCrash

            viewModel.uiState.test {
                assertEquals(sampleCrash, awaitItem().lastCrash)

                viewModel.setCrashReportsOptOut(true)
                val state = awaitItem()
                assertTrue(state.crashReportsOptOut)
                assertEquals(1, crashReporting.clearCalls)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `analytics opt-in is stored and shown`() =
        runTest {
            viewModel.uiState.test {
                assertFalse(awaitItem().analyticsOptIn)

                viewModel.setAnalyticsOptIn(true)
                assertTrue(awaitItem().analyticsOptIn)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `map provider and route detail changes are stored and shown`() =
        runTest {
            viewModel.uiState.test {
                awaitItem()
                viewModel.setMapProvider(MapProvider.OPEN_TOPO_MAP)
                assertEquals(MapProvider.OPEN_TOPO_MAP, awaitItem().mapProvider)
                viewModel.setRouteDetail(RouteDetail.ECONOMY)
                assertEquals(RouteDetail.ECONOMY, awaitItem().routeDetail)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `route correction toggle is on by default and is stored`() =
        runTest {
            viewModel.uiState.test {
                assertTrue(awaitItem().routeCorrectionEnabled)

                viewModel.setRouteCorrectionEnabled(false)
                assertFalse(awaitItem().routeCorrectionEnabled)

                viewModel.setRouteCorrectionEnabled(true)
                assertTrue(awaitItem().routeCorrectionEnabled)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `accelerometer recording is on by default and is stored`() =
        runTest {
            viewModel.uiState.test {
                assertTrue(awaitItem().recordAccelerometer)

                viewModel.setRecordAccelerometer(false)
                assertFalse(awaitItem().recordAccelerometer)

                viewModel.setRecordAccelerometer(true)
                assertTrue(awaitItem().recordAccelerometer)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `full data and routes exports update the action state`() =
        runTest {
            data.exportWorkouts = 4
            data.exportRoutes = 3

            viewModel.uiState.test {
                awaitItem()

                viewModel.exportDataJson("content://test/all.json")
                val jsonState = awaitItem()
                assertEquals(4, jsonState.dataAction.exportSummary?.workouts)
                assertFalse(jsonState.dataAction.dataExportFailed)

                viewModel.exportAllRoutesGpx("content://test/routes.gpx")
                val routesState = awaitItem()
                assertEquals(3, routesState.dataAction.exportedRoutes)
                assertFalse(routesState.dataAction.routesExportFailed)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `failed full exports are reported in the action state`() =
        runTest {
            data.failDataExport = true
            data.failRoutesExport = true

            viewModel.uiState.test {
                awaitItem()

                viewModel.exportDataJson("content://test/all.json")
                assertTrue(awaitItem().dataAction.dataExportFailed)

                viewModel.exportAllRoutesGpx("content://test/routes.gpx")
                assertTrue(awaitItem().dataAction.routesExportFailed)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `clearing the crash report removes it from the state`() =
        runTest {
            crashReporting.reportFlow.value = sampleCrash

            viewModel.uiState.test {
                assertEquals(sampleCrash, awaitItem().lastCrash)

                viewModel.clearCrashReport()
                assertEquals(null, awaitItem().lastCrash)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a valid csv shows a confirmation preview and imports only after confirmation`() =
        runTest {
            val days =
                listOf(
                    StepDay(LocalDate.of(2024, 5, 13), 1_000),
                    StepDay(LocalDate.of(2024, 5, 14), 2_000),
                )
            data.csvDays = days
            val viewModel = viewModel

            viewModel.uiState.test {
                assertNull(awaitItem().pendingImport)

                viewModel.importCsv("content://test/history.csv")
                val previewState = awaitItem()
                val preview = previewState.pendingImport
                assertEquals(2, preview?.days)
                assertEquals(LocalDate.of(2024, 5, 13), preview?.firstDate)
                assertEquals(LocalDate.of(2024, 5, 14), preview?.lastDate)
                assertEquals(0, steps.imported.size)

                viewModel.confirmImport()
                val imported = awaitItem()
                assertEquals(listOf(days), steps.imported)
                assertNull(imported.pendingImport)
                assertEquals(2, imported.dataAction.importedDays)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `cancelling the import writes nothing`() =
        runTest {
            data.csvDays = listOf(StepDay(LocalDate.of(2024, 5, 13), 1_000))
            val viewModel = viewModel

            viewModel.uiState.test {
                awaitItem()
                viewModel.importCsv("content://test/history.csv")
                awaitItem()

                viewModel.cancelImport()
                assertNull(awaitItem().pendingImport)
                assertEquals(0, steps.imported.size)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `an unreadable csv is reported without opening the confirmation`() =
        runTest {
            data.failRead = true
            val viewModel = viewModel

            viewModel.uiState.test {
                awaitItem()
                viewModel.importCsv("content://test/broken.csv")
                val state = awaitItem()
                assertNull(state.pendingImport)
                assertTrue(state.dataAction.importFailed)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a failed import write is reported`() =
        runTest {
            data.csvDays = listOf(StepDay(LocalDate.of(2024, 5, 13), 1_000))
            steps.failImport = true
            val viewModel = viewModel

            viewModel.uiState.test {
                awaitItem()
                viewModel.importCsv("content://test/history.csv")
                awaitItem()

                viewModel.confirmImport()
                val state = awaitItem()
                assertNull(state.pendingImport)
                assertTrue(state.dataAction.importFailed)
                assertNull(state.dataAction.importedDays)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a valid JSON backup shows a preview and imports only after confirmation`() =
        runTest {
            data.jsonPlan =
                DataImportPlan(
                    settings = null,
                    days = listOf(StepDay(LocalDate.of(2024, 5, 14), 10)),
                    workouts = emptyList(),
                )
            data.jsonSummary =
                DataImportSummary(importedDays = 1, importedWorkouts = 0, skippedWorkouts = 0, settingsApplied = false)

            viewModel.uiState.test {
                assertNull(awaitItem().pendingJsonImport)

                viewModel.importJson("content://test/backup.json")
                val preview = awaitItem().pendingJsonImport
                assertEquals(1, preview?.days)
                assertEquals(0, data.importCalls)

                viewModel.confirmJsonImport()
                val imported = awaitItem()
                assertNull(imported.pendingJsonImport)
                assertEquals(1, data.importCalls)
                assertEquals(1, imported.dataAction.dataImportSummary?.importedDays)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a failed JSON backup read is visible`() =
        runTest {
            data.failJsonRead = true

            viewModel.uiState.test {
                awaitItem()
                viewModel.importJson("content://test/broken.json")
                val state = awaitItem()
                assertNull(state.pendingJsonImport)
                assertTrue(state.dataAction.dataImportFailed)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a successful export reports the number of exported days`() =
        runTest {
            data.exportDays = 12

            viewModel.uiState.test {
                awaitItem()

                viewModel.exportCsv("content://test/history.csv")
                val state = awaitItem()
                assertEquals(12, state.dataAction.exportedDays)
                assertFalse(state.dataAction.exportFailed)

                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a failed export is visible`() =
        runTest {
            data.failExport = true

            viewModel.uiState.test {
                awaitItem()

                viewModel.exportCsv("content://test/history.csv")
                assertTrue(awaitItem().dataAction.exportFailed)

                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a successful language switch is stored and shown`() =
        runTest {
            viewModel.uiState.test {
                assertEquals(AppLanguage.ENGLISH, awaitItem().appLanguage)

                viewModel.setAppLanguage(AppLanguage.RUSSIAN)
                val state = awaitItem()
                assertEquals(AppLanguage.RUSSIAN, state.appLanguage)
                assertFalse(state.languageChangeFailed)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a failed language switch is visible and keeps the previous language`() =
        runTest {
            settings.failLanguage = true

            viewModel.uiState.test {
                assertEquals(AppLanguage.ENGLISH, awaitItem().appLanguage)

                viewModel.setAppLanguage(AppLanguage.RUSSIAN)
                val state = awaitItem()
                assertTrue(state.languageChangeFailed)
                assertEquals(AppLanguage.ENGLISH, state.appLanguage)
                cancelAndIgnoreRemainingEvents()
            }
        }

    private class FakeDataManagement : DataManagement {
        var exportDays = 0
        var failExport = false
        var failDelete = false
        var deletes = 0

        override fun suggestedExportFileName(): String = "stopokhod-history-2024-05-15.csv"

        override suspend fun exportHistoryCsv(documentUri: String): Result<Int> =
            if (failExport) {
                Result.failure(IOException("no space"))
            } else {
                Result.success(exportDays)
            }

        override suspend fun exportRouteGpx(
            documentUri: String,
            name: String,
            route: List<RoutePoint>,
            startedAtEpochMs: Long,
            stops: List<com.stopokhod.app.core.model.RouteStop>,
        ): Result<Unit> = Result.success(Unit)

        var jsonPlan: DataImportPlan? = null
        var jsonSummary: DataImportSummary = DataImportSummary(0, 0, 0, false)
        var failJsonRead = false
        var failJsonImport = false
        var importCalls = 0

        override suspend fun readDataJson(documentUri: String): Result<DataImportPlan> =
            if (failJsonRead) {
                Result.failure(IOException("bad json"))
            } else {
                Result.success(jsonPlan ?: DataImportPlan(null, emptyList(), emptyList()))
            }

        override suspend fun importData(plan: DataImportPlan): Result<DataImportSummary> {
            importCalls++
            return if (failJsonImport) Result.failure(IOException("disk full")) else Result.success(jsonSummary)
        }

        var exportWorkouts = 0
        var exportRoutes = 0
        var failDataExport = false
        var failRoutesExport = false

        override fun suggestedDataExportFileName(): String = "stopokhod-export-2024-05-15.json"

        override fun suggestedAllRoutesFileName(): String = "stopokhod-routes-2024-05-15.gpx"

        override suspend fun exportDataJson(
            documentUri: String,
            selection: com.stopokhod.app.core.data.DataSelection,
        ): Result<DataExportSummary> =
            if (failDataExport) {
                Result.failure(IOException("no space"))
            } else {
                Result.success(DataExportSummary(days = 0, workouts = exportWorkouts, routes = exportRoutes))
            }

        override suspend fun exportAllRoutesGpx(documentUri: String): Result<Int> =
            if (failRoutesExport) {
                Result.failure(IOException("no space"))
            } else {
                Result.success(exportRoutes)
            }

        var csvDays: List<StepDay>? = null
        var failRead = false

        override suspend fun readHistoryCsv(documentUri: String): Result<List<StepDay>> =
            if (failRead) {
                Result.failure(IllegalArgumentException("bad csv"))
            } else {
                Result.success(csvDays ?: emptyList())
            }

        override suspend fun deleteAllData(): Result<Unit> {
            deletes++
            return if (failDelete) Result.failure(IOException("locked")) else Result.success(Unit)
        }
    }

    private class FakeCrashReporting : CrashReporting {
        val reportFlow = MutableStateFlow<CrashReport?>(null)
        override val lastReport: StateFlow<CrashReport?> = reportFlow
        var clearCalls = 0

        override fun install() = Unit

        override fun clear() {
            clearCalls++
            reportFlow.value = null
        }
    }

    private class FakeSettingsRepository : SettingsRepository {
        private val settingsFlow = MutableStateFlow(UserSettings())
        override val settings: StateFlow<UserSettings> = settingsFlow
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
        var failNext = false
        var failIcon = false
        var failLanguage = false

        fun update(transform: (UserSettings) -> UserSettings) {
            settingsFlow.value = transform(settingsFlow.value)
        }

        private fun write(transform: (UserSettings) -> UserSettings): Result<Unit> {
            if (failNext) {
                failNext = false
                return Result.failure(IOException("disk full"))
            }
            update(transform)
            return Result.success(Unit)
        }

        override val cartoApiKey: StateFlow<String> = MutableStateFlow("")
        override val googleApiKey: StateFlow<String> = MutableStateFlow("")

        override suspend fun initialize() = Unit

        override suspend fun current(): UserSettings = settingsFlow.value

        override suspend fun setGoal(steps: Int) = write { it.copy(goal = Goal.of(steps)) }

        override suspend fun setWeight(kilograms: Float) = write { it.copy(weight = Weight.of(kilograms)) }

        override suspend fun setStepLength(centimeters: Float) =
            write { it.copy(stepLength = StepLength.of(centimeters)) }

        override suspend fun setSensitivity(points: Int) = write { it.copy(sensitivity = Sensitivity.of(points)) }

        override suspend fun setTrackingPaused(paused: Boolean) = write { it.copy(trackingPaused = paused) }

        override suspend fun setCrashReportsOptOut(optOut: Boolean) = write { it.copy(crashReportsOptOut = optOut) }

        override suspend fun setAnalyticsOptIn(optIn: Boolean) = write { it.copy(analyticsOptIn = optIn) }

        override suspend fun setMapProvider(provider: MapProvider) = write { it.copy(mapProvider = provider) }

        override suspend fun setRouteDetail(detail: RouteDetail) = write { it.copy(routeDetail = detail) }

        override suspend fun setRouteCorrectionEnabled(enabled: Boolean) =
            write { it.copy(routeCorrectionEnabled = enabled) }

        override suspend fun setRecordAccelerometer(enabled: Boolean) = write { it.copy(recordAccelerometer = enabled) }

        override suspend fun setAppIcon(icon: AppIcon): Result<Unit> {
            if (failIcon) return Result.failure(IllegalStateException("alias switch failed"))
            return write { it.copy(appIcon = icon) }
        }

        override suspend fun setAppLanguage(language: AppLanguage): Result<Unit> {
            if (failLanguage) return Result.failure(IllegalStateException("locale switch failed"))
            return write { it.copy(appLanguage = language) }
        }

        override suspend fun setCartoApiKey(key: String): Result<Unit> = Result.success(Unit)

        override suspend fun setGoogleApiKey(key: String): Result<Unit> = Result.success(Unit)

        override suspend fun setHealthConnectEnabled(enabled: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun setShowEmptyDays(show: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun setOnboardingCompleted(completed: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun resetToDefaults(): Result<Unit> = write { UserSettings() }
    }

    private class FakeSettingsSteps : StepRepository {
        val todayFlow = MutableStateFlow(StepDay(LocalDate.of(2024, 5, 15), 0))
        override val today: StateFlow<StepDay> = todayFlow
        override val history: StateFlow<List<StepDay>> = MutableStateFlow(emptyList())
        var lastSetSteps: Int? = null
        val imported = mutableListOf<List<StepDay>>()
        var failImport = false
        var lastDaySet: Pair<LocalDate, Int>? = null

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

        override fun setTodaySteps(steps: Int) {
            lastSetSteps = steps
        }

        override suspend fun setDaySteps(
            date: LocalDate,
            steps: Int,
        ): Result<Unit> {
            lastDaySet = date to steps
            return Result.success(Unit)
        }

        override suspend fun importDays(days: List<StepDay>): Result<Int> {
            if (failImport) return Result.failure(IOException("disk full"))
            imported += days
            return Result.success(days.size)
        }

        override suspend fun deleteAll(): Result<Unit> = Result.success(Unit)
    }
}
