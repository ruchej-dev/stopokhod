package com.stopokhod.app.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Настройки пользователя: цель, вес, длина шага, чувствительность. */
class SettingsRepository(
    context: Context,
) {
    private val appContext = context.applicationContext

    private val prefs: SharedPreferences =
        context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _goal = MutableStateFlow(prefs.getInt(KEY_GOAL, DEFAULT_GOAL))
    val goal: StateFlow<Int> = _goal.asStateFlow()

    private val _weightKg = MutableStateFlow(prefs.getFloat(KEY_WEIGHT, DEFAULT_WEIGHT))
    val weightKg: StateFlow<Float> = _weightKg.asStateFlow()

    private val _stepLengthCm = MutableStateFlow(prefs.getFloat(KEY_STEP, DEFAULT_STEP))
    val stepLengthCm: StateFlow<Float> = _stepLengthCm.asStateFlow()

    private val _sensitivity =
        MutableStateFlow(
            prefs.getInt(KEY_SENSITIVITY, Sensitivity.DEFAULT),
        )
    val sensitivity: StateFlow<Int> = _sensitivity.asStateFlow()

    private val _appIcon = MutableStateFlow(AppIcon.byName(prefs.getString(KEY_ICON, null)))
    val appIcon: StateFlow<AppIcon> = _appIcon.asStateFlow()

    fun setGoal(value: Int) {
        _goal.value = value.coerceIn(1_000, 50_000)
        prefs.edit().putInt(KEY_GOAL, _goal.value).apply()
    }

    fun setWeightKg(value: Float) {
        _weightKg.value = value.coerceIn(30f, 200f)
        prefs.edit().putFloat(KEY_WEIGHT, _weightKg.value).apply()
    }

    fun setStepLengthCm(value: Float) {
        _stepLengthCm.value = value.coerceIn(40f, 120f)
        prefs.edit().putFloat(KEY_STEP, _stepLengthCm.value).apply()
    }

    fun setSensitivity(value: Int) {
        _sensitivity.value = value.coerceIn(Sensitivity.MIN, Sensitivity.MAX)
        prefs.edit().putInt(KEY_SENSITIVITY, _sensitivity.value).apply()
    }

    /**
     * Switches the launcher icon and remembers the choice.
     *
     * Returns false when the launcher icon could not be changed; the stored choice is left
     * untouched in that case so the UI can report the failure.
     */
    fun setAppIcon(icon: AppIcon): Boolean {
        val result = AppIconManager.apply(appContext, icon)
        if (result.isFailure) {
            Log.w(TAG, "Cannot switch the launcher icon to ${icon.name}", result.exceptionOrNull())
            return false
        }
        _appIcon.value = icon
        prefs.edit().putString(KEY_ICON, icon.name).apply()
        return true
    }

    /** Restores the stored launcher icon after an update or reinstall. */
    fun applyStoredIcon() {
        if (AppIconManager.current(appContext) == _appIcon.value) return
        AppIconManager.apply(appContext, _appIcon.value).onFailure {
            Log.w(TAG, "Cannot restore the launcher icon ${_appIcon.value.name}", it)
        }
    }

    private companion object {
        const val TAG = "SettingsRepository"
        const val KEY_GOAL = "goal"
        const val KEY_WEIGHT = "weight"
        const val KEY_STEP = "step_length"
        const val KEY_SENSITIVITY = "sensitivity"
        const val KEY_ICON = "app_icon"

        const val DEFAULT_GOAL = 10_000
        const val DEFAULT_WEIGHT = 70f
        const val DEFAULT_STEP = 75f
    }
}
