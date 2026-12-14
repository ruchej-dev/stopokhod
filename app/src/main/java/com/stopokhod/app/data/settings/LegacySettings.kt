package com.stopokhod.app.data.settings

import android.content.Context
import android.content.SharedPreferences
import com.stopokhod.app.data.AppIcon
import com.stopokhod.app.data.Sensitivity

/**
 * Read side of the pre-DataStore settings storage.
 *
 * The old implementation stored settings in a `SharedPreferences` file named `settings`. R2.2
 * imports those values into DataStore once and then deletes the file; it is never written again.
 */
interface LegacySettings {
    /** Values found in the legacy file, or null when nothing was stored there. */
    fun read(): UserSettings?

    /** Deletes the legacy file after its values are safely in DataStore. Idempotent. */
    fun clear()
}

class SharedPreferencesLegacySettings(
    context: Context,
) : LegacySettings {
    private val appContext = context.applicationContext

    private val prefs: SharedPreferences
        get() = appContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    override fun read(): UserSettings? {
        val stored = prefs
        if (stored.all.isEmpty()) return null

        return UserSettings(
            goal = stored.getInt(KEY_GOAL, UserSettings.DEFAULT_GOAL),
            weightKg = stored.getFloat(KEY_WEIGHT, UserSettings.DEFAULT_WEIGHT_KG),
            stepLengthCm = stored.getFloat(KEY_STEP_LENGTH, UserSettings.DEFAULT_STEP_LENGTH_CM),
            sensitivity = stored.getInt(KEY_SENSITIVITY, Sensitivity.DEFAULT),
            appIcon = AppIcon.byName(stored.getString(KEY_ICON, null)),
        )
    }

    override fun clear() {
        appContext.deleteSharedPreferences(FILE_NAME)
    }

    private companion object {
        const val FILE_NAME = "settings"
        const val KEY_GOAL = "goal"
        const val KEY_WEIGHT = "weight"
        const val KEY_STEP_LENGTH = "step_length"
        const val KEY_SENSITIVITY = "sensitivity"
        const val KEY_ICON = "app_icon"
    }
}
