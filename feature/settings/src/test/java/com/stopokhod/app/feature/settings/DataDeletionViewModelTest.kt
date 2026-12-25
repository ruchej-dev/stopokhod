package com.stopokhod.app.feature.settings

import app.cash.turbine.test
import com.stopokhod.app.core.data.DataExportSummary
import com.stopokhod.app.core.data.DataManagement
import com.stopokhod.app.core.data.DataSelection
import com.stopokhod.app.core.data.WorkoutRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.AppLanguage
import com.stopokhod.app.core.model.CleanupPreview
import com.stopokhod.app.core.model.CleanupResult
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.DateRange
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.MapProvider
import com.stopokhod.app.core.model.RouteDetail
import com.stopokhod.app.core.model.RoutePoint
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.StorageSummary
import com.stopokhod.app.core.model.TrashSpec
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import com.stopokhod.app.core.model.WorkoutSession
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
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class DataDeletionViewModelTest {
    private val clock = FixedClock()
    private val workouts = FakeTrashWorkouts(clock)
    private val settings = FakeDeletionSettings()
    private val data = FakeDeletionDataManagement()
    private val viewModel by lazy { DataDeletionViewModel(workouts, settings, data, clock) }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `the state combines active workouts trash expiry and retention`() =
        runTest {
            workouts.setSessions(listOf(session(1), session(2)))
            workouts.trashFlow.value = listOf(session(3, deletedAt = BASE_NOW - 2 * DAY_MS))
            settings.update { it.copy(trashRetentionDays = 7) }

            viewModel.uiState.test {
                val state = awaitItem()
                assertEquals(2, state.activeWorkouts)
                assertEquals(7, state.retentionDays)
                val trashed = state.trash.single()
                assertEquals(3L, trashed.id)
                assertEquals(5, trashed.remainingDays)
                assertTrue(trashed.hasRoute)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `changing retention saves it clamps the range and purges immediately`() =
        runTest {
            val vm = viewModel
            vm.uiState.test { awaitItem() }
            workouts.purgedWith.clear()

            vm.setRetentionDays(3)
            assertEquals(3, settings.settings.value.trashRetentionDays)
            assertEquals(listOf(3), workouts.purgedWith)

            vm.setRetentionDays(99)
            assertEquals(TrashSpec.MAX_RETENTION_DAYS, settings.settings.value.trashRetentionDays)
            assertEquals(listOf(3, 7), workouts.purgedWith)
        }

    @Test
    fun `moving all workouts to trash updates both lists`() =
        runTest {
            workouts.setSessions(listOf(session(1), session(2)))
            val vm = viewModel

            vm.uiState.test {
                assertEquals(2, awaitItem().activeWorkouts)
                vm.moveAllToTrash()
                val state = awaitItem()
                assertEquals(0, state.activeWorkouts)
                assertEquals(listOf(1L, 2L), state.trash.map { it.id })
                assertTrue(state.action.movedToTrash)
                assertFalse(state.action.failed)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `restoring and emptying the trash reach the repository`() =
        runTest {
            workouts.trashFlow.value = listOf(session(5, deletedAt = BASE_NOW - DAY_MS))
            val vm = viewModel

            vm.uiState.test {
                val initial = awaitItem()
                assertEquals(1, initial.trash.size)

                vm.restore(5)
                val restored = awaitItem()
                assertEquals(0, restored.trash.size)
                assertEquals(listOf(5L), restored.activeWorkouts.let { workouts.sessions.value.map { s -> s.id } })
                assertTrue(restored.action.restored)
                cancelAndIgnoreRemainingEvents()
            }

            vm.emptyTrash()
            assertEquals(1, workouts.emptyTrashCalls)
        }

    @Test
    fun `deleting all data reports success and failure`() =
        runTest {
            val vm = viewModel
            vm.uiState.test {
                awaitItem()
                vm.deleteAllData()
                val state = awaitItem()
                assertTrue(state.action.allDataDeleted)
                assertFalse(state.action.failed)
                assertEquals(1, data.deletes)
                cancelAndIgnoreRemainingEvents()
            }

            data.failDelete = true
            vm.deleteAllData()
            // A new collector reads the latest local action from the view model.
            vm.uiState.test {
                assertTrue(awaitItem().action.failed)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `initial load shows storage summary and cleanup preview`() =
        runTest {
            data.summary =
                StorageSummary(
                    databaseBytes = 25L * 1024 * 1024,
                    workoutCount = 12,
                    stepDayCount = 400,
                    oldestWorkout = LocalDate.of(2020, 1, 1),
                    oldestStep = LocalDate.of(2020, 1, 1),
                    shouldSuggestArchive = true,
                )
            data.preview = CleanupPreview(workoutCount = 5, stepDayCount = 30)
            val vm = viewModel

            vm.uiState.test {
                var state = awaitItem()
                while (state.storage.workoutCount == 0 || state.cleanupPreview == null) {
                    state = awaitItem()
                }
                assertEquals(12, state.storage.workoutCount)
                assertTrue(state.storage.shouldSuggestArchive)
                assertEquals(5, state.cleanupPreview?.workoutCount)
                assertEquals(listOf(3), data.previewOlderThanYears)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `cleanup mode and period navigation request a new preview`() =
        runTest {
            data.preview = CleanupPreview(workoutCount = 2, stepDayCount = 3)
            val vm = viewModel
            vm.uiState.test {
                awaitItem()
                vm.setCleanupMode(CleanupMode.MONTH)
                vm.shiftCleanupPeriod(-1)
                var state = awaitItem()
                while (state.cleanupMode != CleanupMode.MONTH || state.cleanupMonth != 10) {
                    state = awaitItem()
                }
                assertEquals(CleanupMode.MONTH, state.cleanupMode)
                assertEquals(10, state.cleanupMonth)
                assertEquals(2023, state.cleanupYear)
                vm.setCleanupOlderThanYears(5)
                while (vm.uiState.value.cleanupOlderThanYears != 5) awaitItem()
                cancelAndIgnoreRemainingEvents()
            }
            assertTrue(data.previewRanges.any { it.from == LocalDate.of(2023, 10, 1) })
            assertTrue(data.previewRanges.any { it.from == LocalDate.of(2000, 1, 1) })
        }

    @Test
    fun `deleting a cleanup period calls the range deletion and reports counts`() =
        runTest {
            val vm = viewModel
            vm.uiState.test {
                awaitItem()
                vm.setCleanupMode(CleanupMode.YEAR)
                vm.shiftCleanupPeriod(-1)
                vm.deleteCleanupPeriod()
                var state = awaitItem()
                while (state.action.cleanup == null) state = awaitItem()
                assertEquals(CleanupResult(3, 10), state.action.cleanup)
                assertFalse(state.action.failed)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(DateRange(LocalDate.of(2022, 1, 1), LocalDate.of(2022, 12, 31)), data.deletedRanges.single())
        }

    @Test
    fun `export archive reports success and failure`() =
        runTest {
            val vm = viewModel
            vm.uiState.test {
                awaitItem()
                vm.exportDataJson("content://test/export.json")
                val state = awaitItem()
                assertEquals(12, state.action.exportedWorkouts)
                assertFalse(state.action.exportFailed)
                cancelAndIgnoreRemainingEvents()
            }
            data.failDelete = true
            vm.exportDataJson("content://test/export.json")
            vm.uiState.test {
                assertTrue(awaitItem().action.exportFailed)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `repository failures are surfaced in the action state`() =
        runTest {
            workouts.failMutation = true
            val vm = viewModel
            vm.uiState.test {
                awaitItem()
                vm.moveAllToTrash()
                assertTrue(awaitItem().action.failed)
                cancelAndIgnoreRemainingEvents()
            }
        }

    private fun session(
        id: Long,
        deletedAt: Long? = null,
    ) = WorkoutSession(
        id = id,
        startedAtEpochMs = BASE_NOW - 10 * DAY_MS + id,
        endedAtEpochMs = BASE_NOW - 10 * DAY_MS + id + 60_000L,
        activeDurationMs = 60_000L,
        steps = 100,
        distanceMeters = 1_500f,
        averageSpeedKmh = 5f,
        maxSpeedKmh = 6f,
        stepLengthCm = 75f,
        source = null,
        route = listOf(RoutePoint(55.75, 37.60, 0L, 5f), RoutePoint(55.751, 37.601, 30_000L, 5f)),
        deletedAtEpochMs = deletedAt,
    )

    private class FixedClock : Clock {
        override fun today(): LocalDate = Instant.ofEpochMilli(BASE_NOW).atZone(ZoneOffset.UTC).toLocalDate()

        override fun now(): Instant = Instant.ofEpochMilli(BASE_NOW)
    }

    private class FakeTrashWorkouts(
        private val clock: FixedClock,
    ) : WorkoutRepository {
        val sessionsFlow = MutableStateFlow<List<WorkoutSession>>(emptyList())
        val trashFlow = MutableStateFlow<List<WorkoutSession>>(emptyList())
        override val sessions: StateFlow<List<WorkoutSession>> = sessionsFlow
        override val trash: StateFlow<List<WorkoutSession>> = trashFlow
        val activeCountFlow = MutableStateFlow(0)
        override val activeCount: StateFlow<Int> = activeCountFlow
        var failMutation = false
        var emptyTrashCalls = 0
        val purgedWith = mutableListOf<Int>()

        fun setSessions(sessions: List<WorkoutSession>) {
            sessionsFlow.value = sessions
            activeCountFlow.value = sessions.size
        }

        override suspend fun save(session: WorkoutSession): Result<Long> = Result.success(1L)

        override suspend fun moveToTrash(id: Long): Result<Unit> = Result.success(Unit)

        override suspend fun moveAllToTrash(): Result<Unit> {
            if (failMutation) return Result.failure(IOException("locked"))
            trashFlow.value =
                sessionsFlow.value.map { it.copy(deletedAtEpochMs = clock.now().toEpochMilli()) } + trashFlow.value
            sessionsFlow.value = emptyList()
            activeCountFlow.value = 0
            return Result.success(Unit)
        }

        override suspend fun restore(id: Long): Result<Unit> {
            if (failMutation) return Result.failure(IOException("locked"))
            val target = trashFlow.value.firstOrNull { it.id == id } ?: return Result.success(Unit)
            trashFlow.value = trashFlow.value.filterNot { it.id == id }
            sessionsFlow.value = listOf(target.copy(deletedAtEpochMs = null)) + sessionsFlow.value
            activeCountFlow.value = sessionsFlow.value.size
            return Result.success(Unit)
        }

        override suspend fun emptyTrash(): Result<Unit> {
            if (failMutation) return Result.failure(IOException("locked"))
            emptyTrashCalls++
            trashFlow.value = emptyList()
            return Result.success(Unit)
        }

        override suspend fun purgeExpired(retentionDays: Int): Result<Int> {
            purgedWith += retentionDays
            return Result.success(0)
        }

        override suspend fun deleteAll(): Result<Unit> = Result.success(Unit)
    }

    private class FakeDeletionDataManagement : DataManagement {
        var failDelete = false
        var deletes = 0
        var summary = StorageSummary()
        var preview = CleanupPreview()
        val previewOlderThanYears = mutableListOf<Int>()
        val previewRanges = mutableListOf<DateRange>()
        val deletedRanges = mutableListOf<DateRange>()

        override fun suggestedExportFileName(): String = "history.csv"

        override suspend fun exportHistoryCsv(documentUri: String): Result<Int> = Result.success(0)

        override suspend fun readHistoryCsv(documentUri: String): Result<List<StepDay>> = Result.success(emptyList())

        override suspend fun exportRouteGpx(
            documentUri: String,
            name: String,
            route: List<RoutePoint>,
            startedAtEpochMs: Long,
            stops: List<com.stopokhod.app.core.model.RouteStop>,
        ): Result<Unit> = Result.success(Unit)

        override suspend fun deleteAllData(): Result<Unit> {
            deletes++
            return if (failDelete) Result.failure(IOException("locked")) else Result.success(Unit)
        }

        override suspend fun storageSummary(): Result<StorageSummary> = Result.success(summary)

        override suspend fun cleanupPreview(range: DateRange): Result<CleanupPreview> {
            previewRanges += range
            if (range.from.year == 2000) previewOlderThanYears += 3
            return Result.success(preview)
        }

        override suspend fun deleteRange(range: DateRange): Result<CleanupResult> {
            deletedRanges += range
            return if (failDelete) {
                Result.failure(IOException("locked"))
            } else {
                Result.success(CleanupResult(deletedWorkouts = 3, deletedStepDays = 10))
            }
        }

        override suspend fun exportDataJson(
            documentUri: String,
            selection: DataSelection,
        ): Result<DataExportSummary> =
            if (failDelete) {
                Result.failure(IOException("locked"))
            } else {
                Result.success(DataExportSummary(days = 10, workouts = 12, routes = 2))
            }
    }

    private class FakeDeletionSettings : SettingsRepository {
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

        fun update(transform: (UserSettings) -> UserSettings) {
            flow.value = transform(flow.value)
        }

        override suspend fun initialize() = Unit

        override suspend fun current(): UserSettings = flow.value

        override suspend fun setGoal(steps: Int) = Result.success(Unit)

        override suspend fun setWeight(kilograms: Float) = Result.success(Unit)

        override suspend fun setStepLength(centimeters: Float) = Result.success(Unit)

        override suspend fun setSensitivity(points: Int) = Result.success(Unit)

        override suspend fun setTrackingPaused(paused: Boolean) = Result.success(Unit)

        override suspend fun setCrashReportsOptOut(optOut: Boolean) = Result.success(Unit)

        override suspend fun setAnalyticsOptIn(optIn: Boolean) = Result.success(Unit)

        override suspend fun setMapProvider(provider: MapProvider): Result<Unit> = Result.success(Unit)

        override suspend fun setRouteDetail(detail: RouteDetail): Result<Unit> = Result.success(Unit)

        override suspend fun setAppIcon(icon: AppIcon) = Result.success(Unit)

        override suspend fun setAppLanguage(language: AppLanguage): Result<Unit> = Result.success(Unit)

        override suspend fun setCartoApiKey(key: String): Result<Unit> = Result.success(Unit)

        override suspend fun setGoogleApiKey(key: String): Result<Unit> = Result.success(Unit)

        override suspend fun setHealthConnectEnabled(enabled: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun setShowEmptyDays(show: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun setOnboardingCompleted(completed: Boolean): Result<Unit> = Result.success(Unit)

        override suspend fun setTrashRetentionDays(days: Int): Result<Unit> {
            flow.value = flow.value.copy(trashRetentionDays = TrashSpec.clampRetentionDays(days))
            return Result.success(Unit)
        }

        override suspend fun resetToDefaults(): Result<Unit> = Result.success(Unit)
    }

    private companion object {
        const val BASE_NOW = 1_700_000_000_000L
        const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}
