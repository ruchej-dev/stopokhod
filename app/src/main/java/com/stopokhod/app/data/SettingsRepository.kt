package com.stopokhod.app.data

import android.content.Context
import android.content.SharedPreferences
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

    /** Меняет иконку в лаунчере и запоминает выбор. */
    fun setAppIcon(icon: AppIcon) {
        AppIconManager.apply(appContext, icon)
        _appIcon.value = icon
        prefs.edit().putString(KEY_ICON, icon.name).apply()
    }

    /** Приводит иконку в лаунчере к сохранённому выбору (после обновления/переустановки). */
    fun applyStoredIcon() {
        if (AppIconManager.current(appContext) != _appIcon.value) {
            AppIconManager.apply(appContext, _appIcon.value)
        }
    }

    private companion object {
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
