package com.stopokhod.app.feature.settings

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.stopokhod.app.core.data.health.HealthConnectGateway
import com.stopokhod.app.core.data.health.HealthConnectStatus
import com.stopokhod.app.core.data.health.HealthConnectSync
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.AppLanguage
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.MapProvider
import com.stopokhod.app.core.model.RouteDetail
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Health Connect opt-in, permission result and import/export actions (R6.6). */
@OptIn(ExperimentalCoroutinesApi::class)
class HealthConnectViewModelTest {
    private val settings = FakeHealthSettings()
    private val sync = FakeHealthSync()
    private val gateway = FakeHealthGateway()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    /** Keeps the WhileSubscribed state hot so `.value` reflects the current state in tests. */
    private fun TestScope.observe(viewModel: HealthConnectViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `opening the screen reads provider status and permissions`() =
        runTest {
            val viewModel = HealthConnectViewModel(settings, sync, gateway)
            observe(viewModel)

            val state = viewModel.uiState.value
            assertTrue(state.loaded)
            assertEquals(HealthConnectStatus.AVAILABLE, state.status)
            assertTrue(state.permissionsGranted)
            assertFalse(state.enabled)
        }

    @Test
    fun `a granted permission dialog stores the opt-in`() =
        runTest {
            val viewModel = HealthConnectViewModel(settings, sync, gateway)
            observe(viewModel)

            viewModel.onPermissionsResult(granted = true)

            assertTrue(settings.enabledFlow.value)
            assertTrue(viewModel.uiState.value.enabled)
            assertNull(viewModel.uiState.value.message)
        }

    @Test
    fun `a denied permission dialog keeps the sync off and explains it`() =
        runTest {
            val viewModel = HealthConnectViewModel(settings, sync, gateway)
            observe(viewModel)

            viewModel.onPermissionsResult(granted = false)

            assertFalse(settings.enabledFlow.value)
            assertEquals(HealthConnectMessage.PermissionDenied, viewModel.uiState.value.message)
        }

    @Test
    fun `a missing platform permission keeps the opt-in off`() =
        runTest {
            gateway.permissions = false
            val viewModel = HealthConnectViewModel(settings, sync, gateway)
            observe(viewModel)

            viewModel.onPermissionsResult(granted = true)

            assertFalse(settings.enabledFlow.value)
            assertEquals(HealthConnectMessage.Failed, viewModel.uiState.value.message)
        }

    @Test
    fun `disabling the sync stores the flag and explains it`() =
        runTest {
            settings.enabledFlow.value = true
            val viewModel = HealthConnectViewModel(settings, sync, gateway)
            observe(viewModel)

            viewModel.disable()

            assertFalse(settings.enabledFlow.value)
            assertEquals(HealthConnectMessage.Disabled, viewModel.uiState.value.message)
        }

    @Test
    fun `import reports imported days and steps`() =
        runTest {
            settings.enabledFlow.value = true
            sync.importOutcome = HealthConnectSync.ImportOutcome(importedDays = 3, importedSteps = 7_500)
            val viewModel = HealthConnectViewModel(settings, sync, gateway)
            observe(viewModel)
            viewModel.uiState.test {
                awaitItem()
                viewModel.importSteps()
                val state = awaitItem()
                val message = state.message as HealthConnectMessage.Imported
                assertEquals(3, message.days)
                assertEquals(7_500, message.steps)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a failed import is reported`() =
        runTest {
            settings.enabledFlow.value = true
            sync.failImport = true
            val viewModel = HealthConnectViewModel(settings, sync, gateway)
            observe(viewModel)

            viewModel.importSteps()

            assertEquals(HealthConnectMessage.Failed, viewModel.uiState.value.message)
        }

    @Test
    fun `export reports the number of exported days`() =
        runTest {
            settings.enabledFlow.value = true
            sync.exportedDays = 12
            val viewModel = HealthConnectViewModel(settings, sync, gateway)
            observe(viewModel)
            viewModel.uiState.test {
                awaitItem()
                viewModel.exportSteps()
                assertEquals(HealthConnectMessage.Exported(12), awaitItem().message)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a failed export is reported`() =
        runTest {
            settings.enabledFlow.value = true
            sync.failExport = true
            val viewModel = HealthConnectViewModel(settings, sync, gateway)
            observe(viewModel)

            viewModel.exportSteps()

            assertEquals(HealthConnectMessage.Failed, viewModel.uiState.value.message)
        }

    private class FakeHealthGateway : HealthConnectGateway {
        var permissions = true

        override suspend fun status(): HealthConnectStatus = HealthConnectStatus.AVAILABLE

        override suspend fun hasPermissions(): Boolean = permissions

        override suspend fun readDailySteps(days: Int): Result<List<StepDay>> = Result.success(emptyList())

        override suspend fun writeDailySteps(days: List<StepDay>): Result<Int> = Result.success(days.size)
    }

    private class FakeHealthSync : HealthConnectSync {
        var importOutcome = HealthConnectSync.ImportOutcome(0, 0)
        var exportedDays = 0
        var failImport = false
        var failExport = false

        override suspend fun importMissingDays(days: Int): Result<HealthConnectSync.ImportOutcome> =
            if (failImport) {
                Result.failure(IllegalStateException("provider"))
            } else {
                Result.success(importOutcome)
            }

        override suspend fun exportAll(): Result<Int> =
            if (failExport) {
                Result.failure(IllegalStateException("provider"))
            } else {
                Result.success(exportedDays)
            }
    }

    private class FakeHealthSettings : SettingsRepository {
        val enabledFlow = MutableStateFlow(false)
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
        override val healthConnectEnabled: StateFlow<Boolean> = enabledFlow
        override val mapProvider: StateFlow<MapProvider> = MutableStateFlow(MapProvider.OPEN_STREET_MAP)
        override val routeDetail: StateFlow<RouteDetail> = MutableStateFlow(RouteDetail.NORMAL)
        override val cartoApiKey: StateFlow<String> = MutableStateFlow("")
        override val googleApiKey: StateFlow<String> = MutableStateFlow("")

        override suspend fun initialize() = Unit

        override suspend fun current(): UserSettings = flow.value.copy(healthConnectEnabled = enabledFlow.value)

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
            enabledFlow.value = enabled
            return Result.success(Unit)
        }

        override suspend fun resetToDefaults() = Result.success(Unit)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HealthConnectScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var enabled = 0
    private var disabled = 0
    private var imports = 0
    private var exports = 0
    private var openedSettings = 0

    private fun setState(state: HealthConnectUiState) {
        rule.setContent {
            StopokhodTheme {
                HealthConnectScreen(
                    state = state,
                    onBack = {},
                    onEnable = { enabled++ },
                    onDisable = { disabled++ },
                    onImport = { imports++ },
                    onExport = { exports++ },
                    onOpenSettings = { openedSettings++ },
                )
            }
        }
    }

    @Test
    fun `opt-in screen offers the permission request`() {
        setState(
            HealthConnectUiState(
                loaded = true,
                status = HealthConnectStatus.AVAILABLE,
                enabled = false,
                permissionsGranted = false,
            ),
        )

        rule.onNodeWithTag("health_connect_screen").assertIsDisplayed()
        rule.onNodeWithTag("hc_sync").performClick()
        assertEquals(1, enabled)
        rule.onNodeWithTag("hc_import").assertDoesNotExist()
    }

    @Test
    fun `enabled sync shows import export and disable`() {
        setState(
            HealthConnectUiState(
                loaded = true,
                status = HealthConnectStatus.AVAILABLE,
                enabled = true,
                permissionsGranted = true,
            ),
        )

        rule.onNodeWithTag("hc_import").performClick()
        rule.onNodeWithTag("hc_export").performClick()
        rule.onNodeWithTag("hc_sync").performClick()

        assertEquals(1, imports)
        assertEquals(1, exports)
        assertEquals(1, disabled)
    }

    @Test
    fun `the screen offers opening system Health Connect settings`() {
        setState(
            HealthConnectUiState(
                loaded = true,
                status = HealthConnectStatus.AVAILABLE,
            ),
        )

        rule.onNodeWithTag("hc_open_settings").performClick()

        assertEquals(1, openedSettings)
    }

    @Test
    fun `a missing provider disables the permission button and explains why`() {
        setState(
            HealthConnectUiState(
                loaded = true,
                status = HealthConnectStatus.NOT_SUPPORTED,
            ),
        )

        rule.onNodeWithTag("hc_status").assertIsDisplayed()
        rule
            .onNodeWithText(context.getString(R.string.hc_status_unavailable))
            .assertIsDisplayed()
        rule.onNodeWithTag("hc_sync").assertIsNotEnabled()
    }

    @Test
    fun `import and export outcomes are visible`() {
        setState(
            HealthConnectUiState(
                loaded = true,
                status = HealthConnectStatus.AVAILABLE,
                enabled = true,
                permissionsGranted = true,
                message = HealthConnectMessage.Imported(days = 3, steps = 12_500),
            ),
        )

        rule.onNodeWithTag("hc_message").assertIsDisplayed()
        rule
            .onNodeWithText(context.getString(R.string.hc_imported, 3, "12,500"))
            .assertIsDisplayed()
    }

    @Test
    fun `a denied permission is explained`() {
        setState(
            HealthConnectUiState(
                loaded = true,
                status = HealthConnectStatus.AVAILABLE,
                message = HealthConnectMessage.PermissionDenied,
            ),
        )

        rule.onNodeWithText(context.getString(R.string.hc_permission_denied)).assertIsDisplayed()
    }
}
