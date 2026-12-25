package com.stopokhod.app.core.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.AppLanguage
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.MapProvider
import com.stopokhod.app.core.model.RouteDetail
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.TrashSpec
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import com.stopokhod.app.core.model.WorkoutKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Settings storage on a real DataStore file: defaults, validation, the one-time migration, torn
 * files and the launcher-icon flow (docs/REFACTOR_PLAN.md R2.2).
 *
 * The legacy store is faked here; [SharedPreferencesLegacySettingsTest] covers the reader itself.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
)
class SettingsRepositoryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val appIcons = FakeAppIconGateway()
    private val languageGateway = FakeLanguageGateway()
    private val legacy = FakeLegacySettings()
    private lateinit var settingsFile: File
    private lateinit var dataStore: DataStore<Settings>
    private lateinit var repository: SettingsRepository

    @Before
    fun setUp() {
        // One file per test: DataStore keeps a process-wide registry of active files.
        settingsFile = File(tempFolder.root, SETTINGS_FILE)
        dataStore = SettingsDataStoreFactory.create(file = settingsFile, scope = storeScope)
        repository =
            DataStoreSettingsRepository(
                store = dataStore,
                legacy = legacy,
                appIcons = appIcons,
                languageGateway = languageGateway,
                scope = scope,
            )
    }

    @After
    fun tearDown() {
        scope.cancel()
        storeScope.cancel()
    }

    @Test
    fun `a fresh install uses the product defaults`() =
        runTest {
            repository.initialize()

            assertEquals(UserSettings(), repository.current())
            assertEquals(SettingsRepository.SCHEMA_VERSION, storedFile().schemaVersion)
        }

    @Test
    fun `changed settings are written to disk`() =
        runTest {
            repository.initialize()

            assertTrue(repository.setGoal(12_000).isSuccess)
            assertTrue(repository.setWeight(82f).isSuccess)
            assertTrue(repository.setStepLength(70f).isSuccess)
            assertTrue(repository.setSensitivity(73).isSuccess)

            // Read the file itself: that is what a restarted process would see.
            val stored = storedFile()
            assertEquals(12_000, stored.goal)
            assertEquals(82f, stored.weightKg)
            assertEquals(70f, stored.stepLengthCm)
            assertEquals(73, stored.sensitivity)
            assertEquals(SettingsRepository.SCHEMA_VERSION, stored.schemaVersion)
        }

    @Test
    fun `the corrected lap length is stored read back and clamped`() =
        runTest {
            repository.initialize()
            assertEquals(400f, repository.current().lapLengthMeters, 0.001f)

            assertTrue(repository.setLapLengthMeters(384.4f).isSuccess)

            assertEquals(384.4f, storedFile().lapLengthM, 0.001f)
            assertEquals(384.4f, repository.current().lapLengthMeters, 0.001f)

            assertTrue(repository.setLapLengthMeters(10f).isSuccess)
            assertEquals(50f, repository.current().lapLengthMeters, 0.001f)
        }

    @Test
    fun `privacy flags are stored and read back`() =
        runTest {
            repository.initialize()

            assertTrue(repository.setCrashReportsOptOut(true).isSuccess)
            assertTrue(repository.setAnalyticsOptIn(true).isSuccess)

            val stored = storedFile()
            assertTrue(stored.crashReportsOptOut)
            assertTrue(stored.analyticsOptIn)
            val current = repository.current()
            assertTrue(current.crashReportsOptOut)
            assertTrue(current.analyticsOptIn)
        }

    @Test
    fun `the onboarding flag survives a restart and defaults to not completed`() =
        runTest {
            repository.initialize()
            assertFalse(repository.current().onboardingCompleted)

            assertTrue(repository.setOnboardingCompleted(true).isSuccess)

            assertTrue(storedFile().onboardingCompleted)
            assertTrue(repository.current().onboardingCompleted)
        }

    @Test
    fun `the show-empty-days flag defaults to hidden and is stored`() =
        runTest {
            repository.initialize()
            assertFalse(repository.current().showEmptyDays)
            assertFalse(repository.showEmptyDays.value)

            assertTrue(repository.setShowEmptyDays(true).isSuccess)

            assertTrue(storedFile().showEmptyDays)
            assertTrue(repository.current().showEmptyDays)
        }

    @Test
    fun `health connect opt-in is off by default and is stored`() =
        runTest {
            repository.initialize()
            assertFalse(repository.current().healthConnectEnabled)

            assertTrue(repository.setHealthConnectEnabled(true).isSuccess)

            assertTrue(storedFile().healthConnectEnabled)
            assertTrue(repository.current().healthConnectEnabled)
        }

    @Test
    fun `out of range values are clamped before they are stored`() =
        runTest {
            repository.initialize()

            repository.setGoal(999_999)
            repository.setWeight(1f)
            repository.setStepLength(500f)
            repository.setSensitivity(0)

            val stored = storedFile()
            assertEquals(Goal.Range.endInclusive, stored.goal)
            assertEquals(Weight.Range.start, stored.weightKg)
            assertEquals(StepLength.Range.endInclusive, stored.stepLengthCm)
            assertEquals(Sensitivity.Range.first, stored.sensitivity)
        }

    @Test
    fun `trash retention defaults to seven days and clamps the stored range`() =
        runTest {
            repository.initialize()
            assertEquals(TrashSpec.DEFAULT_RETENTION_DAYS, repository.current().trashRetentionDays)

            assertTrue(repository.setTrashRetentionDays(3).isSuccess)
            assertEquals(3, storedFile().trashRetentionDays)
            assertEquals(3, repository.trashRetentionDays.first { it == 3 })

            assertTrue(repository.setTrashRetentionDays(99).isSuccess)
            assertEquals(TrashSpec.MAX_RETENTION_DAYS, repository.current().trashRetentionDays)

            assertTrue(repository.setTrashRetentionDays(0).isSuccess)
            assertEquals(TrashSpec.MIN_RETENTION_DAYS, repository.current().trashRetentionDays)
        }

    @Test
    fun `workout plan choices are stored and read back`() =
        runTest {
            repository.initialize()
            val defaults = repository.current()
            assertEquals(WorkoutKind.FREE, defaults.workoutKind)
            assertTrue(defaults.workoutAutoLap)
            assertEquals(10, defaults.workoutGoalLaps)
            assertFalse(defaults.workoutRecordRoute)
            assertFalse(defaults.workoutUseGpsDistance)

            assertTrue(
                repository
                    .setWorkoutPlan(
                        kind = WorkoutKind.LAPS,
                        autoLap = false,
                        goalLaps = 7,
                        recordRoute = true,
                        useGpsDistance = false,
                    ).isSuccess,
            )

            val stored = storedFile()
            assertEquals(WorkoutKindVariant.WORKOUT_KIND_VARIANT_LAPS, stored.workoutKind)
            assertTrue(stored.workoutAutoLapDisabled)
            assertEquals(7, stored.workoutGoalLaps)
            assertTrue(stored.workoutRecordRoute)
            val current = repository.current()
            assertEquals(WorkoutKind.LAPS, current.workoutKind)
            assertFalse(current.workoutAutoLap)
            assertEquals(7, current.workoutGoalLaps)
            assertTrue(current.workoutRecordRoute)
        }

    @Test
    fun `a cleared goal laps is stored as minus one and read back as null`() =
        runTest {
            repository.initialize()

            assertTrue(
                repository
                    .setWorkoutPlan(
                        kind = WorkoutKind.FREE,
                        autoLap = true,
                        goalLaps = null,
                        recordRoute = true,
                        useGpsDistance = true,
                    ).isSuccess,
            )

            assertEquals(-1, storedFile().workoutGoalLaps)
            assertNull(repository.current().workoutGoalLaps)
            assertTrue(repository.current().workoutUseGpsDistance)
        }

    @Test
    fun `out of range goal laps is clamped before it is stored`() =
        runTest {
            repository.initialize()

            assertTrue(
                repository
                    .setWorkoutPlan(
                        kind = WorkoutKind.LAPS,
                        autoLap = true,
                        goalLaps = 9999,
                        recordRoute = false,
                        useGpsDistance = false,
                    ).isSuccess,
            )

            assertEquals(999, repository.current().workoutGoalLaps)
        }

    @Test
    fun `legacy preferences are imported and then deleted`() =
        runTest {
            val legacyValues =
                UserSettings(
                    goal = Goal.of(12_000),
                    weight = Weight.of(82f),
                    stepLength = StepLength.of(70f),
                    sensitivity = Sensitivity.of(70),
                    appIcon = AppIcon.BADGE,
                )
            legacy.values = legacyValues

            repository.initialize()

            assertEquals(legacyValues, repository.current())
            assertTrue("The legacy store must be cleared after the import", legacy.cleared)
        }

    @Test
    fun `an empty legacy store keeps the defaults`() =
        runTest {
            legacy.values = null

            repository.initialize()

            assertEquals(UserSettings(), repository.current())
        }

    @Test
    fun `the legacy import never overwrites newer settings`() =
        runTest {
            repository.initialize()
            repository.setGoal(15_000)

            // A leftover legacy store (restored backup, interrupted cleanup) appears again.
            legacy.values = UserSettings(goal = Goal.of(9_000))
            repository.initialize()

            assertEquals(15_000, repository.current().goal.steps)
        }

    @Test
    fun `the migration runs only once`() =
        runTest {
            legacy.values = UserSettings(goal = Goal.of(12_000))
            repository.initialize()
            legacy.clearCalls = 0

            repository.initialize()

            assertEquals(12_000, repository.current().goal.steps)
            assertEquals("The legacy store is only touched again to clean it up", 1, legacy.clearCalls)
        }

    @Test
    fun `a torn file is replaced by defaults and stays writable`() =
        runTest {
            settingsFile.writeBytes(byteArrayOf(0x7f, 0x00, 0x13, 0x37))

            repository.initialize()

            assertEquals(UserSettings(), repository.current())
            assertTrue(repository.setGoal(12_000).isSuccess)
            assertEquals(12_000, repository.current().goal.steps)
        }

    @Test
    fun `the icon choice is stored only when the launcher accepted it`() =
        runTest {
            repository.initialize()
            appIcons.failure = IllegalStateException("PackageManager refused")

            val result = repository.setAppIcon(AppIcon.CHIBI)

            assertTrue(result.isFailure)
            assertEquals(AppIcon.DEFAULT, repository.current().appIcon)
        }

    @Test
    fun `the stored icon is restored on start and applied only once`() =
        runTest {
            repository.initialize()
            assertTrue(repository.setAppIcon(AppIcon.HEAD).isSuccess)
            appIcons.applied.clear()

            // Activity aliases can be reset to the manifest state after an update.
            appIcons.enabledIcons = listOf(AppIcon.DEFAULT)
            repository.initialize()

            assertEquals(listOf(AppIcon.HEAD), appIcons.applied)
            assertEquals(listOf(AppIcon.HEAD), appIcons.enabledIcons)

            repository.initialize()

            assertEquals("The icon is not touched when the launcher already shows it", 1, appIcons.applied.size)
        }

    @Test
    fun `the icon is restored when an update left two aliases enabled`() =
        runTest {
            repository.initialize()
            assertTrue(repository.setAppIcon(AppIcon.HEAD).isSuccess)
            appIcons.applied.clear()

            // After an update the manifest default is enabled again next to the switched alias.
            appIcons.enabledIcons = listOf(AppIcon.DEFAULT, AppIcon.HEAD)
            repository.initialize()

            assertEquals(listOf(AppIcon.HEAD), appIcons.applied)
            assertEquals(listOf(AppIcon.HEAD), appIcons.enabledIcons)
        }

    @Test
    fun `the tracking pause flag survives a restart`() =
        runTest {
            repository.initialize()
            assertFalse(repository.current().trackingPaused)

            assertTrue(repository.setTrackingPaused(true).isSuccess)

            assertTrue(repository.current().trackingPaused)
            assertTrue(storedFile().trackingPaused)
        }

    @Test
    fun `resetToDefaults restores settings and the default launcher icon`() =
        runTest {
            repository.initialize()
            assertTrue(repository.setGoal(15_000).isSuccess)
            assertTrue(repository.setWeight(90f).isSuccess)
            assertTrue(repository.setTrackingPaused(true).isSuccess)
            assertTrue(repository.setCrashReportsOptOut(true).isSuccess)
            assertTrue(repository.setAppIcon(AppIcon.HEAD).isSuccess)
            appIcons.applied.clear()

            val result = repository.resetToDefaults()

            assertTrue(result.isSuccess)
            assertEquals(UserSettings(), repository.current())
            assertEquals(listOf(AppIcon.DEFAULT), appIcons.enabledIcons)
            assertEquals(listOf(AppIcon.DEFAULT), appIcons.applied)
            val stored = storedFile()
            assertEquals(Goal.Default.steps, stored.goal)
            assertFalse(stored.trackingPaused)
            assertFalse(stored.crashReportsOptOut)
            assertEquals(SettingsRepository.SCHEMA_VERSION, stored.schemaVersion)
        }

    @Test
    fun `a failed icon switch keeps the stored settings during reset`() =
        runTest {
            repository.initialize()
            assertTrue(repository.setAppIcon(AppIcon.HEAD).isSuccess)
            appIcons.failure = IllegalStateException("PackageManager refused")

            val result = repository.resetToDefaults()

            assertTrue(result.isFailure)
            assertEquals(AppIcon.HEAD, repository.current().appIcon)
        }

    @Test
    fun `first launch detects Russian from a Russian system locale`() =
        runTest {
            languageGateway.systemLanguageCode = "ru"

            repository.initialize()

            assertEquals(AppLanguage.RUSSIAN, repository.current().appLanguage)
            assertEquals(
                AppLanguageVariant.APP_LANGUAGE_VARIANT_RUSSIAN,
                storedFile().appLanguage,
            )
            assertEquals(listOf(AppLanguage.RUSSIAN), languageGateway.applied)
        }

    @Test
    fun `first launch falls back to English for an unsupported system language`() =
        runTest {
            languageGateway.systemLanguageCode = "fr"

            repository.initialize()

            assertEquals(AppLanguage.ENGLISH, repository.current().appLanguage)
            assertEquals(
                AppLanguageVariant.APP_LANGUAGE_VARIANT_ENGLISH,
                storedFile().appLanguage,
            )
            assertEquals(listOf(AppLanguage.ENGLISH), languageGateway.applied)
        }

    @Test
    fun `an explicit language choice is stored and applied`() =
        runTest {
            repository.initialize()
            languageGateway.applied.clear()

            val result = repository.setAppLanguage(AppLanguage.RUSSIAN)

            assertTrue(result.isSuccess)
            assertEquals(listOf(AppLanguage.RUSSIAN), languageGateway.applied)
            assertEquals(AppLanguage.RUSSIAN, repository.current().appLanguage)
            assertEquals(AppLanguageVariant.APP_LANGUAGE_VARIANT_RUSSIAN, storedFile().appLanguage)
        }

    @Test
    fun `a language already chosen is not re-detected on the next start`() =
        runTest {
            repository.initialize()
            assertTrue(repository.setAppLanguage(AppLanguage.RUSSIAN).isSuccess)

            // The system language changes later; the explicit app choice wins.
            languageGateway.systemLanguageCode = "en"
            repository.initialize()

            assertEquals(AppLanguage.RUSSIAN, repository.current().appLanguage)
        }

    @Test
    fun `a failed language switch keeps the previous setting`() =
        runTest {
            repository.initialize()
            languageGateway.failure = IllegalStateException("platform refused")

            val result = repository.setAppLanguage(AppLanguage.RUSSIAN)

            assertTrue(result.isFailure)
            assertEquals(AppLanguage.ENGLISH, repository.current().appLanguage)
        }

    @Test
    fun `a stored file without a language detects it on upgrade`() =
        runTest {
            // A file written by 1.1.0: schema version is already 1, no app_language field yet.
            settingsFile.outputStream().use { stream ->
                Settings
                    .newBuilder()
                    .setSchemaVersion(SettingsRepository.SCHEMA_VERSION)
                    .setGoal(12_000)
                    .build()
                    .writeTo(stream)
            }
            languageGateway.systemLanguageCode = "ru"

            repository.initialize()

            assertEquals(12_000, repository.current().goal.steps)
            assertEquals(AppLanguage.RUSSIAN, repository.current().appLanguage)
            assertEquals(
                AppLanguageVariant.APP_LANGUAGE_VARIANT_RUSSIAN,
                storedFile().appLanguage,
            )
        }

    @Test
    fun `accelerometer recording is enabled by default and persists`() =
        runTest {
            repository.initialize()

            assertTrue(repository.current().recordAccelerometer)

            assertTrue(repository.setRecordAccelerometer(false).isSuccess)
            assertFalse(repository.current().recordAccelerometer)
            assertTrue(storedFile().accelerometerRecordingDisabled)

            assertTrue(repository.setRecordAccelerometer(true).isSuccess)
            assertTrue(repository.current().recordAccelerometer)
            assertFalse(storedFile().accelerometerRecordingDisabled)
        }

    @Test
    fun `map provider and route detail default and persist`() =
        runTest {
            repository.initialize()

            assertEquals(MapProvider.OPEN_STREET_MAP, repository.current().mapProvider)
            assertEquals(RouteDetail.NORMAL, repository.current().routeDetail)

            assertTrue(repository.setMapProvider(MapProvider.CARTO_DARK).isSuccess)
            assertTrue(repository.setRouteDetail(RouteDetail.DETAILED).isSuccess)

            assertEquals(MapProvider.CARTO_DARK, repository.current().mapProvider)
            assertEquals(RouteDetail.DETAILED, repository.current().routeDetail)
            assertEquals(MapProviderVariant.MAP_PROVIDER_VARIANT_CARTO_DARK, storedFile().mapProvider)
            assertEquals(RouteDetailVariant.ROUTE_DETAIL_VARIANT_DETAILED, storedFile().routeDetail)
        }

    private fun storedFile(): Settings = settingsFile.inputStream().use { Settings.parseFrom(it) }

    private class FakeLanguageGateway : AppLanguageGateway {
        var systemLanguageCode: String = "en"
        var failure: Throwable? = null
        val applied = mutableListOf<AppLanguage>()

        override fun systemLanguage(): String = systemLanguageCode

        override fun apply(language: AppLanguage): Result<Unit> {
            failure?.let { return Result.failure(it) }
            applied += language
            return Result.success(Unit)
        }
    }

    private class FakeLegacySettings : LegacySettings {
        var values: UserSettings? = null
        var clearCalls = 0

        val cleared: Boolean get() = clearCalls > 0

        override fun read(): UserSettings? = values

        override fun clear() {
            clearCalls++
            values = null
        }
    }

    private class FakeAppIconGateway : AppIconGateway {
        /** Aliases the fake launcher sees; a healthy state is a single element. */
        var enabledIcons: List<AppIcon> = listOf(AppIcon.DEFAULT)
        var failure: Throwable? = null
        val applied = mutableListOf<AppIcon>()

        override fun apply(icon: AppIcon): Result<Unit> {
            failure?.let { return Result.failure(it) }
            applied += icon
            enabledIcons = listOf(icon)
            return Result.success(Unit)
        }

        override fun enabled(): List<AppIcon> = enabledIcons
    }

    private companion object {
        const val SETTINGS_FILE = "settings.pb"
    }

    @Test
    fun `workout reminders default on and high frequency motion defaults off`() =
        runTest {
            repository.initialize()
            assertTrue(repository.current().workoutRemindersEnabled)
            assertFalse(repository.current().highFrequencyMotionEnabled)

            assertTrue(repository.setWorkoutRemindersEnabled(false).isSuccess)
            assertTrue(repository.setHighFrequencyMotionEnabled(true).isSuccess)

            val stored = storedFile()
            assertTrue(stored.workoutRemindersDisabled)
            assertTrue(stored.accelerometerHighFrequencyEnabled)
            assertFalse(repository.current().workoutRemindersEnabled)
            assertTrue(repository.current().highFrequencyMotionEnabled)
        }
}
