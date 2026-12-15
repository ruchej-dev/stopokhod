package com.stopokhod.app.widget

import android.content.Context
import android.content.res.Configuration
import com.stopokhod.app.R
import com.stopokhod.app.core.designsystem.formatInt
import dagger.hilt.EntryPoints

/** Formatted values and derived metrics shared by all home-screen widget layouts. */
internal data class StepsWidgetSnapshot(
    val data: StepsWidgetData,
    val stepsText: String,
    val goalText: String,
    val percentText: String,
    val description: String,
)

/** Reads the current repositories and formats everything the widget renders. */
internal fun loadStepsWidgetSnapshot(context: Context): StepsWidgetSnapshot {
    val entryPoint = EntryPoints.get(context.applicationContext, StepsWidgetEntryPoint::class.java)
    val settings = entryPoint.settingsRepository()
    val data =
        StepsWidgetData.from(
            steps =
                entryPoint
                    .stepRepository()
                    .today.value.steps,
            goal = settings.goal.value,
            weight = settings.weight.value,
            stepLength = settings.stepLength.value,
        )
    val locale = context.resources.configuration.locales[0]
    val steps = formatInt(data.steps, locale)
    val goal = formatInt(data.goalSteps, locale)
    return StepsWidgetSnapshot(
        data = data,
        stepsText = steps,
        goalText =
            context.resources.getQuantityString(
                com.stopokhod.app.core.designsystem.R.plurals.today_goal_of,
                data.goalSteps,
                goal,
            ),
        percentText =
            context.getString(com.stopokhod.app.core.designsystem.R.string.percent_value, data.percent),
        description = context.getString(R.string.widget_a11y, steps, data.percent, goal),
    )
}

internal fun Context.isNightMode(): Boolean =
    resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
        Configuration.UI_MODE_NIGHT_YES
