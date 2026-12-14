package com.stopokhod.app.feature.info

import app.cash.turbine.test
import com.stopokhod.app.core.data.tracking.TrackingStateStore
import com.stopokhod.app.core.data.update.AppVersion
import com.stopokhod.app.core.data.update.UpdateCheckResult
import com.stopokhod.app.core.data.update.UpdateChecker
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.TrackingState
import com.stopokhod.app.core.sensor.DeviceCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class InfoViewModelTest {
    private val trackingState = TrackingStateStore()
    private val updates = FakeInfoUpdateChecker()
    private val capabilities =
        DeviceCapabilities(
            hasStepCounter = true,
            hasStepDetector = false,
            hasAccelerometer = true,
            hasSignificantMotion = false,
            hasGyroscope = true,
            hasHeartRate = false,
            stepSensorName = "Fake counter",
            stepSensorVendor = "Fake vendor",
        )
    private val viewModel by lazy { InfoViewModel(trackingState, capabilities, updates) }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `the initial state shows the installed version and device capabilities`() =
        runTest {
            viewModel.uiState.test {
                val state = awaitItem()
                assertEquals("1.2.0 (3)", state.about.version)
                assertEquals(capabilities, state.capabilities)
                assertEquals(TrackingState.Idle, state.tracking)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `tracking state changes are reflected immediately`() =
        runTest {
            viewModel.uiState.test {
                awaitItem()

                trackingState.set(TrackingState.Running(StepSourceType.STEP_COUNTER))
                assertEquals(
                    TrackingState.Running(StepSourceType.STEP_COUNTER),
                    awaitItem().tracking,
                )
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
                val about = awaitItem().about
                assertEquals(UpdateStatus.UPDATE_AVAILABLE, about.updateStatus)
                assertEquals("1.3.0", about.latestVersion)
                assertEquals("https://github.com/ruchej-dev/stopokhod/releases/tag/v1.3.0", about.releaseUrl)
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
                val about = awaitItem().about
                assertEquals(UpdateStatus.UP_TO_DATE, about.updateStatus)
                assertEquals("1.2.0", about.latestVersion)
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

    private class FakeInfoUpdateChecker : UpdateChecker {
        var version = AppVersion("1.2.0", 3)
        var result: Result<UpdateCheckResult> = Result.failure(IOException("not configured"))
        var calls = 0

        override suspend fun appVersion(): AppVersion = version

        override suspend fun checkForUpdates(): Result<UpdateCheckResult> {
            calls++
            return result
        }
    }
}
