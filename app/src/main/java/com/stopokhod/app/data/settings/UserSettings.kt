package com.stopokhod.app.data.settings

import com.stopokhod.app.data.AppIcon
import com.stopokhod.app.data.Sensitivity

/**
 * User settings as the rest of the app sees them: typed values with product defaults applied.
 *
 * The persisted form is the generated [Settings] proto; this class is the boundary that keeps
 * proto types inside the data layer. Ranges and defaults live here so that storage, UI and the
 * sensor path cannot drift apart (docs/REFACTOR_PLAN.md R2.3 turns this into a `SettingsSpec`).
 */
data class UserSettings(
    val goal: Int = DEFAULT_GOAL,
    val weightKg: Float = DEFAULT_WEIGHT_KG,
    val stepLengthCm: Float = DEFAULT_STEP_LENGTH_CM,
    val sensitivity: Int = Sensitivity.DEFAULT,
    val appIcon: AppIcon = AppIcon.DEFAULT,
) {
    companion object {
        const val DEFAULT_GOAL = 10_000
        const val DEFAULT_WEIGHT_KG = 70f
        const val DEFAULT_STEP_LENGTH_CM = 75f

        val GOAL_RANGE = 1_000..50_000
        val WEIGHT_KG_RANGE = 30f..200f
        val STEP_LENGTH_CM_RANGE = 40f..120f
        val SENSITIVITY_RANGE = Sensitivity.MIN..Sensitivity.MAX
    }
}
