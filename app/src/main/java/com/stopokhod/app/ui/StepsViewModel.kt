package com.stopokhod.app.ui

import android.app.Application
import android.content.Context
import android.hardware.SensorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.StopokhodApplication
import com.stopokhod.app.data.AppIcon
import com.stopokhod.app.data.DeviceCapabilities
import com.stopokhod.app.data.Goal
import com.stopokhod.app.data.Sensitivity
import com.stopokhod.app.data.StepLength
import com.stopokhod.app.data.StepSourceType
import com.stopokhod.app.data.Weight
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

data class DayStat(
    val date: LocalDate,
    val steps: Int,
    val isToday: Boolean,
)

data class Report(
    val week: List<DayStat>,
    val month: List<DayStat>,
    val weekTotal: Int,
    val weekAverage: Int,
    val bestDay: DayStat?,
)

class StepsViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val app = application as StopokhodApplication

    private val stepsRepo = app.stepRepository
    private val settingsRepo = app.settingsRepository

    val todaySteps: StateFlow<Int> = stepsRepo.todaySteps
    val history: StateFlow<Map<LocalDate, Int>> = stepsRepo.history
    val activeSource: StateFlow<StepSourceType> = stepsRepo.activeSource

    val goal: StateFlow<Goal> = settingsRepo.goal
    val weight: StateFlow<Weight> = settingsRepo.weight
    val stepLength: StateFlow<StepLength> = settingsRepo.stepLength
    val sensitivity: StateFlow<Sensitivity> = settingsRepo.sensitivity
    val appIcon: StateFlow<AppIcon> = settingsRepo.appIcon

    /** True when the last settings write failed; the screen has to say so instead of lying. */
    private val _settingsSaveFailed = MutableStateFlow(false)
    val settingsSaveFailed: StateFlow<Boolean> = _settingsSaveFailed.asStateFlow()

    private val _iconChangeFailed = MutableStateFlow(false)
    val iconChangeFailed: StateFlow<Boolean> = _iconChangeFailed.asStateFlow()

    /** Возможности телефона определяются один раз. */
    val capabilities: DeviceCapabilities =
        DeviceCapabilities.from(
            app.getSystemService(Context.SENSOR_SERVICE) as SensorManager,
        )

    fun setGoal(value: Int) = save { settingsRepo.setGoal(value) }

    fun setWeight(kilograms: Float) = save { settingsRepo.setWeight(kilograms) }

    fun setStepLength(centimeters: Float) = save { settingsRepo.setStepLength(centimeters) }

    fun setSensitivity(points: Int) = save { settingsRepo.setSensitivity(points) }

    fun setAppIcon(icon: AppIcon) {
        viewModelScope.launch {
            _iconChangeFailed.value = settingsRepo.setAppIcon(icon).isFailure
        }
    }

    /** Writes a setting off the main thread and reports failures through [settingsSaveFailed]. */
    private fun save(action: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            _settingsSaveFailed.value = action().isFailure
        }
    }

    fun resetToday() = stepsRepo.resetToday()

    fun debugAddSteps(delta: Int) = stepsRepo.addSteps(delta, sensitivity.value)

    /** Builds the report: the last 30 days, with the last week summarized separately. */
    fun report(
        history: Map<LocalDate, Int>,
        todaySteps: Int,
    ): Report {
        val today = LocalDate.now()

        fun stat(daysAgo: Long): DayStat {
            val date = today.minusDays(daysAgo)
            return DayStat(
                date = date,
                steps = if (daysAgo == 0L) todaySteps else history[date] ?: 0,
                isToday = daysAgo == 0L,
            )
        }

        val month = (29L downTo 0L).map(::stat)
        val week = month.takeLast(7)
        val total = week.sumOf { it.steps }
        val best = week.maxByOrNull { it.steps }?.takeIf { it.steps > 0 }

        return Report(
            week = week,
            month = month,
            weekTotal = total,
            weekAverage = total / 7,
            bestDay = best,
        )
    }
}
