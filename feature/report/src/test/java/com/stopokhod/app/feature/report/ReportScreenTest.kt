package com.stopokhod.app.feature.report

import android.content.Context
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.BuildReport
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.ReportDay
import com.stopokhod.app.core.model.StepDay
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.Weight
import kotlinx.collections.immutable.persistentListOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** State coverage of the report screen: chart a11y, rows and the empty summary. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReportScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.of(2024, 5, 15)

    private val selectedDays = mutableListOf<LocalDate>()
    private var dismissed = 0
    private var editedSteps: Int? = null
    private var showEmptyDays: Boolean? = null
    private var openToday = 0

    private fun setState(state: ReportUiState) {
        rule.setContent {
            StopokhodTheme {
                ReportScreen(
                    state = state,
                    onOpenToday = { openToday++ },
                    onSelectDay = { selectedDays += it },
                    onDismissDay = { dismissed++ },
                    onSetDaySteps = { editedSteps = it },
                    onShowEmptyDaysChange = { showEmptyDays = it },
                )
            }
        }
    }

    private fun populatedState(): ReportUiState =
        BuildReport()
            .of(
                history = listOf(StepDay(today.minusDays(1), 4_000)),
                today = StepDay(today, 12_000),
            ).toUiState(Goal.of(10_000), Weight.Default, StepLength.Default)

    @Test
    fun `a report with data shows summary bars and accessible rows`() {
        val bar = ReportBar(date = today, steps = 2_500, isToday = true, fraction = 0.5f)
        setState(
            ReportUiState(
                week = persistentListOf(bar),
                month = persistentListOf(bar),
                visibleMonth = persistentListOf(bar),
                weekTotal = 2_500,
                weekAverage = 357,
                bestDay = ReportDay(today, 2_500, isToday = true),
            ),
        )

        rule.onNodeWithTag("report_list").assertIsDisplayed()
        rule
            .onNodeWithTag("report_week_chart")
            .assertContentDescriptionEquals(context.getString(R.string.report_week_chart_a11y))
        rule
            .onNodeWithTag("report_list")
            .performScrollToNode(hasTestTag("report_day_$today"))
        rule.onNodeWithTag("report_day_$today").assertIsDisplayed()
    }

    @Test
    fun `the summary shows one combined best day tile and no average speed tile`() {
        setState(
            ReportUiState(
                weekTotal = 2_500,
                weekAverage = 357,
                bestDay = ReportDay(today, 2_500, isToday = true),
            ),
        )

        rule.onNodeWithTag("report_best_day").assertIsDisplayed()
        rule
            .onNodeWithText(context.getString(R.string.report_best_day_detail, "15 May"))
            .assertIsDisplayed()
        rule.onNodeWithTag("report_average_speed").assertDoesNotExist()
    }

    @Test
    fun `the month calendar shows a heatmap cell for today`() {
        val state =
            BuildReport()
                .of(
                    history = listOf(StepDay(today.minusDays(1), 4_000)),
                    today = StepDay(today, 12_000),
                ).toUiState(Goal.of(10_000), Weight.Default, StepLength.Default)
        setState(state)

        rule.onNodeWithTag("report_list").performScrollToNode(hasTestTag("report_month_calendar"))
        rule.onNodeWithTag("report_month_calendar").assertIsDisplayed()
        rule.onNodeWithTag("report_list").performScrollToNode(hasTestTag("report_calendar_day_$today"))
        rule.onNodeWithTag("report_calendar_day_$today").assertIsDisplayed()
    }

    @Test
    fun `a calendar cell exposes a 48 dp touch target`() {
        setState(populatedState())

        rule.onNodeWithTag("report_list").performScrollToNode(hasTestTag("report_calendar_day_$today"))
        rule.onNodeWithTag("report_calendar_day_$today").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `the top three days are rendered with medals and places`() {
        val topDays =
            persistentListOf(
                TopDay(place = 1, date = today, steps = 12_000, caloriesKcal = 315),
                TopDay(place = 2, date = today.minusDays(2), steps = 9_000, caloriesKcal = 236),
                TopDay(place = 3, date = today.minusDays(4), steps = 5_000, caloriesKcal = 131),
            )
        setState(
            ReportUiState(
                month = persistentListOf(ReportBar(today, 12_000, true, 1f)),
                visibleMonth = persistentListOf(ReportBar(today, 12_000, true, 1f)),
                topDays = topDays,
                weekTotal = 12_000,
                weekAverage = 1_714,
            ),
        )

        rule.onNodeWithTag("report_list").performScrollToNode(hasTestTag("report_top_days"))
        rule.onNodeWithTag("report_top_days").assertIsDisplayed()
        rule.onNodeWithTag("report_top_day_1").assertIsDisplayed()
        rule.onNodeWithTag("report_top_day_2").assertIsDisplayed()
        rule.onNodeWithTag("report_top_day_3").assertIsDisplayed()
        rule.onNodeWithText("315").assertIsDisplayed()
        rule
            .onAllNodesWithText(context.getString(R.string.report_kcal_unit))
            .assertCountEquals(3)
    }

    @Test
    fun `tapping a week bar, a calendar cell and a row selects the day`() {
        setState(populatedState())

        rule.onNodeWithTag("report_week_day_${today.minusDays(6)}").performClick()
        rule.onNodeWithTag("report_list").performScrollToNode(hasTestTag("report_calendar_day_$today"))
        rule.onNodeWithTag("report_calendar_day_$today").performClick()
        rule.onNodeWithTag("report_list").performScrollToNode(hasTestTag("report_day_$today"))
        rule.onNodeWithTag("report_day_$today").performClick()

        org.junit.Assert.assertEquals(3, selectedDays.size)
        org.junit.Assert.assertTrue(selectedDays.contains(today))
    }

    @Test
    fun `the selected day sheet shows steps distance calories and goal percent`() {
        val detail =
            DayDetail(
                date = today,
                steps = 12_000,
                distanceKm = 9f,
                caloriesKcal = 315,
                percent = 120,
                goalSteps = 10_000,
            )
        setState(populatedState().copy(selectedDay = detail))

        rule.onNodeWithTag("report_day_sheet").assertIsDisplayed()
        rule.onNodeWithTag("report_day_sheet_steps").assertIsDisplayed()
        rule
            .onNodeWithText(context.getString(R.string.report_day_goal_value, 120, "10,000"))
            .assertIsDisplayed()
        rule.onNodeWithTag("report_day_close").performClick()
        org.junit.Assert.assertEquals(1, dismissed)
    }

    @Test
    fun `the day sheet edits the step count with validation`() {
        val detail =
            DayDetail(
                date = today,
                steps = 12_000,
                distanceKm = 9f,
                caloriesKcal = 315,
                percent = 120,
                goalSteps = 10_000,
            )
        setState(populatedState().copy(selectedDay = detail))

        rule.onNodeWithTag("report_day_edit").performClick()
        rule.onNodeWithTag("report_day_edit_input").performTextReplacement("4200")
        rule.onNodeWithTag("report_day_edit_save").performClick()

        org.junit.Assert.assertEquals(4_200, editedSteps)
    }

    @Test
    fun `an out of range day edit cannot be saved`() {
        val detail =
            DayDetail(
                date = today,
                steps = 12_000,
                distanceKm = 9f,
                caloriesKcal = 315,
                percent = 120,
                goalSteps = 10_000,
            )
        setState(populatedState().copy(selectedDay = detail))

        rule.onNodeWithTag("report_day_edit").performClick()
        rule.onNodeWithTag("report_day_edit_input").performTextReplacement("99999999")

        rule.onNodeWithTag("report_day_edit_save").assertIsNotEnabled()
        rule.onNodeWithTag("report_day_edit_error", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `a failed day save is visible in the sheet`() {
        val detail =
            DayDetail(
                date = today,
                steps = 12_000,
                distanceKm = 9f,
                caloriesKcal = 315,
                percent = 120,
                goalSteps = 10_000,
            )
        setState(populatedState().copy(selectedDay = detail, selectedDaySaveFailed = true))

        rule.onNodeWithTag("report_day_save_error").assertIsDisplayed()
    }

    @Test
    fun `zero-step days are hidden by default and the toggle reveals them`() {
        val hidden = populatedState()
        rule.setContent {
            StopokhodTheme {
                ReportScreen(
                    state = hidden,
                    onOpenToday = { openToday++ },
                    onShowEmptyDaysChange = { showEmptyDays = it },
                )
            }
        }

        rule.onNodeWithTag("report_list").performScrollToNode(hasTestTag("report_show_empty_days"))
        rule.onNodeWithTag("report_show_empty_days").assertIsDisplayed()
        rule.onNodeWithTag("report_day_${today.minusDays(4)}").assertDoesNotExist()
        rule.onNodeWithTag("report_show_empty_days").performClick()
        org.junit.Assert.assertEquals(true, showEmptyDays)
    }

    @Test
    fun `enabling empty days renders the zero-step rows`() {
        val shown = populatedState().copy(showEmptyDays = true, visibleMonth = populatedState().month)
        rule.setContent {
            StopokhodTheme {
                ReportScreen(state = shown, onOpenToday = { openToday++ })
            }
        }

        rule.onNodeWithTag("report_list").performScrollToNode(hasTestTag("report_day_${today.minusDays(4)}"))
        rule.onNodeWithTag("report_day_${today.minusDays(4)}").assertIsDisplayed()
    }

    @Test
    fun `an empty report shows only the empty state and opens Today`() {
        setState(ReportUiState(isEmpty = true))

        rule.onNodeWithTag("report_list").assertIsDisplayed()
        rule.onNodeWithTag("report_empty").assertIsDisplayed()
        rule.onNodeWithTag("report_week_chart").assertDoesNotExist()
        rule.onNodeWithTag("report_best_day").assertDoesNotExist()
        rule.onNodeWithTag("report_open_today").assertIsDisplayed().performClick()
        org.junit.Assert.assertEquals(1, openToday)
    }
}
