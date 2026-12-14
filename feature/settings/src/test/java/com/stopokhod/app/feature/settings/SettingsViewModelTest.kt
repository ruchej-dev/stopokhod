package com.stopokhod.app.feature.settings

import app.cash.turbine.test
import com.stopokhod.app.core.data.DataManagement
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.diagnostics.CrashComponent
import com.stopokhod.app.core.data.diagnostics.CrashReport
import com.stopokhod.app.core.data.diagnostics.CrashReporting
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.data.update.AppVersion
import com.stopokhod.app.core.data.update.UpdateCheckResult
import com.stopokhod.app.core.data.update.UpdateChecker
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.AppLanguage
import com.stopokhod.app.core.model.Goal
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
    private val updates = FakeUpdateChecker()
    private val viewModel by lazy { SettingsViewModel(settings, steps, crashReporting, data, updates) }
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
    fun `the initial state mirrors the stored settings`() =
        runTest {
            settings.update { it.copy(goal = Goal.of(12_000), sensitivity = Sensitivity.of(80)) }

            viewModel.uiState.test {
                val state = awaitItem()
                assertEquals(12_000, state.goal.steps)
                assertEquals(80, state.sensitivity.value)
                assertFalse(state.saveFailed)
                assertFalse(state.iconChangeFailed)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `each slider event is saved through the repository`() =
        runTest {
            viewModel.setGoal(15_000)
            viewModel.setWeight(82f)
            viewModel.setStepLength(70f)
            viewModel.setSensitivity(60)

            val stored = settings.current()
            assertEquals(15_000, stored.goal.steps)
            assertEquals(82f, stored.weight.kilograms)
            assertEquals(70f, stored.stepLength.centimeters)
            assertEquals(60, stored.sensitivity.value)
        }

    @Test
    fun `a failed save is visible in the state and clears after a success`() =
        runTest {
            settings.failNext = true

            viewModel.uiState.test {
                assertFalse(awaitItem().saveFailed)

                viewModel.setGoal(11_000)
                assertTrue(awaitItem().saveFailed)

                viewModel.setGoal(12_000)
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
    fun `resetting today goes to the step repository`() {
        viewModel.resetToday()

        assertEquals(1, steps.resets)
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
    fun `deleting all data reports success and clears previous export messages`() =
        runTest {
            data.exportDays = 3

            viewModel.uiState.test {
                awaitItem()
                viewModel.exportCsv("content://test/history.csv")
                assertEquals(3, awaitItem().dataAction.exportedDays)

                viewModel.deleteAllData()
                val state = awaitItem()
                assertTrue(state.dataAction.dataDeleted)
                assertFalse(state.dataAction.deleteFailed)
                assertEquals(null, state.dataAction.exportedDays)
                assertEquals(1, data.deletes)

                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a failed delete is visible`() =
        runTest {
            data.failDelete = true

            viewModel.uiState.test {
                awaitItem()

                viewModel.deleteAllData()
                assertTrue(awaitItem().dataAction.deleteFailed)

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

    @Test
    fun `the about section shows the installed version`() =
        runTest {
            viewModel.uiState.test {
                assertEquals("1.2.0 (3)", awaitItem().about.version)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `checking for updates shows an available update`() =
        runTest {
            updates.result =
                Result.success(
                    UpdateCheckResult(
                        currentVersion = "1.2.0",
                        latestVersion = "1.3.0",
                        releaseUrl = "https://github.com/ruchej-dev/stopokhod/releases/tag/v1.3.0",
                        updateAvailable = true,
                    ),
                )

            viewModel.uiState.test {
                awaitItem()

                viewModel.checkForUpdates()
                val state = awaitItem().about
                assertEquals(UpdateStatus.UPDATE_AVAILABLE, state.updateStatus)
                assertEquals("1.3.0", state.latestVersion)
                assertEquals("https://github.com/ruchej-dev/stopokhod/releases/tag/v1.3.0", state.releaseUrl)
                assertEquals(1, updates.calls)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `checking for updates reports the latest version`() =
        runTest {
            updates.result =
                Result.success(
                    UpdateCheckResult(
                        currentVersion = "1.2.0",
                        latestVersion = "1.2.0",
                        releaseUrl = "https://github.com/ruchej-dev/stopokhod/releases/tag/v1.2.0",
                        updateAvailable = false,
                    ),
                )

            viewModel.uiState.test {
                awaitItem()

                viewModel.checkForUpdates()
                val state = awaitItem().about
                assertEquals(UpdateStatus.UP_TO_DATE, state.updateStatus)
                assertEquals("1.2.0", state.latestVersion)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a failed update check is visible`() =
        runTest {
            updates.result = Result.failure(IOException("offline"))

            viewModel.uiState.test {
                awaitItem()

                viewModel.checkForUpdates()
                assertEquals(UpdateStatus.FAILED, awaitItem().about.updateStatus)
                cancelAndIgnoreRemainingEvents()
            }
        }

    private class FakeUpdateChecker : UpdateChecker {
        var version = AppVersion("1.2.0", 3)
        var result: Result<UpdateCheckResult> = Result.failure(IOException("not configured"))
        var calls = 0

        override suspend fun appVersion(): AppVersion = version

        override suspend fun checkForUpdates(): Result<UpdateCheckResult> {
            calls++
            return result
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

        override suspend fun setAppIcon(icon: AppIcon): Result<Unit> {
            if (failIcon) return Result.failure(IllegalStateException("alias switch failed"))
            return write { it.copy(appIcon = icon) }
        }

        override suspend fun setAppLanguage(language: AppLanguage): Result<Unit> {
            if (failLanguage) return Result.failure(IllegalStateException("locale switch failed"))
            return write { it.copy(appLanguage = language) }
        }

        override suspend fun resetToDefaults(): Result<Unit> = write { UserSettings() }
    }

    private class FakeSettingsSteps : StepRepository {
        override val today: StateFlow<StepDay> = MutableStateFlow(StepDay(LocalDate.of(2024, 5, 15), 0))
        override val history: StateFlow<List<StepDay>> = MutableStateFlow(emptyList())
        var resets = 0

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

        override fun resetToday() {
            resets++
        }

        override suspend fun deleteAll(): Result<Unit> = Result.success(Unit)
    }
}
