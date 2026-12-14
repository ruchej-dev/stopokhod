package com.stopokhod.app.core.data.settings

import android.content.Context
import android.content.SharedPreferences
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight

/**
 * Read side of the pre-DataStore settings storage.
 *
 * The old implementation stored settings in a `SharedPreferences` file named `settings`. R2.2
 * imports those values into DataStore once and then deletes the file; it is never written again.
 */
internal interface LegacySettings {
    /** Values found in the legacy file, or null when nothing was stored there. */
    fun read(): UserSettings?

    /** Deletes the legacy file after its values are safely in DataStore. Idempotent. */
    fun clear()
}

/**
 * @param fileName name of the legacy preferences file; overridable so tests can give every case
 *   its own file (Robolectric caches `SharedPreferences` instances for the whole process).
 */
internal class SharedPreferencesLegacySettings(
    context: Context,
    private val fileName: String = LEGACY_FILE_NAME,
) : LegacySettings {
    private val appContext = context.applicationContext

    private val prefs: SharedPreferences
        get() = appContext.getSharedPreferences(fileName, Context.MODE_PRIVATE)

    override fun read(): UserSettings? {
        val stored = prefs
        if (stored.all.isEmpty()) return null

        // Values are clamped by the value classes: the old version could store anything.
        return UserSettings(
            goal = Goal.of(stored.getInt(KEY_GOAL, Goal.Default.steps)),
            weight = Weight.of(stored.getFloat(KEY_WEIGHT, Weight.Default.kilograms)),
            stepLength = StepLength.of(stored.getFloat(KEY_STEP_LENGTH, StepLength.Default.centimeters)),
            sensitivity = Sensitivity.of(stored.getInt(KEY_SENSITIVITY, Sensitivity.Default.value)),
            appIcon = AppIcon.byName(stored.getString(KEY_ICON, null)),
        )
    }

    override fun clear() {
        appContext.deleteSharedPreferences(fileName)
    }

    private companion object {
        const val LEGACY_FILE_NAME = "settings"
        const val KEY_GOAL = "goal"
        const val KEY_WEIGHT = "weight"
        const val KEY_STEP_LENGTH = "step_length"
        const val KEY_SENSITIVITY = "sensitivity"
        const val KEY_ICON = "app_icon"
    }
}
