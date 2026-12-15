package com.stopokhod.app.feature.workout

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.workout.WorkoutStateStore
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** The detail screen menu follows the session currently shown after a swipe. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WorkoutDetailRouteTest {
    @get:Rule
    val rule = createComposeRule()

    private val store = WorkoutStateStore()
    private val controller = FakeWorkoutController(store)
    private val workouts = FakeWorkoutRepository()
    private val settings = FakeWorkoutSettings()
    private val clock = FixedRouteClock()

    @Test
    fun `trash after a swipe targets the session shown in details`() {
        ApplicationProvider.getApplicationContext<android.app.Application>()
        workouts.sessionsFlow.value =
            listOf(sampleSession(3), sampleSession(2), sampleSession(1))
        val viewModel =
            WorkoutViewModel(
                store = store,
                controller = controller,
                workouts = workouts,
                settings = settings,
                debugRoutes = DebugRouteControls { },
                clock = clock,
            )
        viewModel.openSession(2)
        rule.setContent {
            StopokhodTheme { WorkoutRoute(viewModel = viewModel) }
        }
        rule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.detail
                ?.id == 2L
        }

        rule.onNodeWithTag("workout_detail").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        rule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.detail
                ?.id == 1L
        }

        rule.onNodeWithTag("workout_detail_menu").performClick()
        rule.onNodeWithTag("workout_detail_trash").performClick()
        rule.onNodeWithTag("workout_detail_trash_confirm").performClick()
        rule.waitUntil(timeoutMillis = 5_000) { workouts.movedIds.isNotEmpty() }

        assertEquals(listOf(1L), workouts.movedIds)
    }

    @Test
    fun `a failed trash move is shown as a snackbar and keeps the detail open`() {
        ApplicationProvider.getApplicationContext<android.app.Application>()
        workouts.sessionsFlow.value = listOf(sampleSession(2), sampleSession(1))
        workouts.failDelete = true
        val viewModel =
            WorkoutViewModel(
                store = store,
                controller = controller,
                workouts = workouts,
                settings = settings,
                debugRoutes = DebugRouteControls { },
                clock = clock,
            )
        viewModel.openSession(2)
        rule.setContent {
            StopokhodTheme { WorkoutRoute(viewModel = viewModel) }
        }
        rule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.detail
                ?.id == 2L
        }

        rule.onNodeWithTag("workout_detail_menu").performClick()
        rule.onNodeWithTag("workout_detail_trash").performClick()
        rule.onNodeWithTag("workout_detail_trash_confirm").performClick()
        rule.waitUntil(timeoutMillis = 5_000) { viewModel.uiState.value.trashFailed }

        rule.onNodeWithTag("workout_delete_error").assertIsDisplayed()
        assertEquals(
            2L,
            viewModel.uiState.value.detail
                ?.id,
        )
    }

    private class FixedRouteClock : Clock {
        override fun today(): LocalDate = LocalDate.of(2024, 5, 15)

        override fun now(): Instant = Instant.parse("2024-05-15T12:00:00Z")

        override fun zone(): ZoneId = ZoneOffset.UTC
    }
}
