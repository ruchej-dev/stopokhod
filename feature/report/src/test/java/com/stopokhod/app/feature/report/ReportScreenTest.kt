package com.stopokhod.app.feature.report

import android.content.Context
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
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

    private fun setState(state: ReportUiState) {
        rule.setContent {
            StopokhodTheme { ReportScreen(state = state, onOpenSettings = {}) }
        }
    }

    @Test
    fun `a report with data shows summary bars and accessible rows`() {
        val bar = ReportBar(date = today, steps = 2_500, isToday = true, fraction = 0.5f)
        setState(
            ReportUiState(
                week = persistentListOf(bar),
                month = persistentListOf(bar),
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
    fun `an empty report shows placeholders instead of crashing`() {
        setState(ReportUiState(isEmpty = true))

        rule.onNodeWithTag("report_list").assertIsDisplayed()
        rule.onNodeWithTag("report_empty").assertIsDisplayed()
        rule
            .onAllNodesWithText(context.getString(com.stopokhod.app.core.designsystem.R.string.value_none))
            .assertCountEquals(2)
    }
}
