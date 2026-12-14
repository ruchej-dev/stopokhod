package com.stopokhod.app.ui

import android.app.Application
import android.content.Context
import android.hardware.SensorManager
import androidx.lifecycle.AndroidViewModel
import com.stopokhod.app.StopokhodApplication
import com.stopokhod.app.data.AppIcon
import com.stopokhod.app.data.DeviceCapabilities
import com.stopokhod.app.data.StepSourceType
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate

data class DayStat(
    val date: LocalDate,
    val label: String,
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
    val history: StateFlow<Map<String, Int>> = stepsRepo.history
    val activeSource: StateFlow<StepSourceType> = stepsRepo.activeSource

    val goal: StateFlow<Int> = settingsRepo.goal
    val weightKg: StateFlow<Float> = settingsRepo.weightKg
    val stepLengthCm: StateFlow<Float> = settingsRepo.stepLengthCm
    val sensitivity: StateFlow<Int> = settingsRepo.sensitivity
    val appIcon: StateFlow<AppIcon> = settingsRepo.appIcon

    /** Возможности телефона определяются один раз. */
    val capabilities: DeviceCapabilities =
        DeviceCapabilities.from(
            app.getSystemService(Context.SENSOR_SERVICE) as SensorManager,
        )

    fun setGoal(value: Int) = settingsRepo.setGoal(value)

    fun setWeightKg(value: Float) = settingsRepo.setWeightKg(value)

    fun setStepLengthCm(value: Float) = settingsRepo.setStepLengthCm(value)

    fun setSensitivity(value: Int) = settingsRepo.setSensitivity(value)

    fun setAppIcon(icon: AppIcon) = settingsRepo.setAppIcon(icon)

    fun resetToday() = stepsRepo.resetToday()

    fun debugAddSteps(delta: Int) = stepsRepo.addSteps(delta, sensitivity.value)

    /** Собирает отчёт: последние 30 дней, из них неделя — отдельно. */
    fun report(
        history: Map<String, Int>,
        todaySteps: Int,
    ): Report {
        val today = LocalDate.now()

        fun stat(daysAgo: Long): DayStat {
            val date = today.minusDays(daysAgo)
            return DayStat(
                date = date,
                label = formatWeekdayShort(date),
                steps = if (daysAgo == 0L) todaySteps else history[date.toString()] ?: 0,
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
