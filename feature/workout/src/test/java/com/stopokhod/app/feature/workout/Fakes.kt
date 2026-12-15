package com.stopokhod.app.feature.workout

import com.stopokhod.app.core.data.WorkoutRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.AppLanguage
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import com.stopokhod.app.core.model.WorkoutPlan
import com.stopokhod.app.core.model.WorkoutSession
import com.stopokhod.app.core.workout.WorkoutController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal class FakeWorkoutController : WorkoutController {
    val startedPlans = mutableListOf<WorkoutPlan>()
    var pauses = 0
    var resumes = 0
    var laps = 0
    var finishes = 0
    var calibrationStarts = 0
    var calibrationStops = 0
    var calibrationAcknowledges = 0
    var calibrationCancels = 0
    var failuresDismissed = 0

    override fun startWorkout(plan: WorkoutPlan) {
        startedPlans += plan
    }

    override fun pause() {
        pauses++
    }

    override fun resume() {
        resumes++
    }

    override fun lap() {
        laps++
    }

    override fun finish() {
        finishes++
    }

    override fun startCalibration() {
        calibrationStarts++
    }

    override fun stopCalibration() {
        calibrationStops++
    }

    override fun acknowledgeCalibration() {
        calibrationAcknowledges++
    }

    override fun cancelCalibration() {
        calibrationCancels++
    }

    override fun dismissFailure() {
        failuresDismissed++
    }
}

internal class FakeWorkoutRepository : WorkoutRepository {
    val sessionsFlow = MutableStateFlow<List<WorkoutSession>>(emptyList())
    override val sessions: StateFlow<List<WorkoutSession>> = sessionsFlow
    val saved = mutableListOf<WorkoutSession>()
    var failSave = false
    var failDelete = false
    var deletes = 0
    val deletedIds = mutableListOf<Long>()

    override suspend fun save(session: WorkoutSession): Result<Long> {
        if (failSave) return Result.failure(IllegalStateException("disk full"))
        saved += session
        val id = (sessionsFlow.value.maxOfOrNull { it.id } ?: 0L) + 1L
        val stored = session.copy(id = id)
        sessionsFlow.value = listOf(stored) + sessionsFlow.value
        return Result.success(id)
    }

    override suspend fun delete(id: Long): Result<Unit> {
        if (failDelete) return Result.failure(IllegalStateException("disk locked"))
        deletedIds += id
        sessionsFlow.value = sessionsFlow.value.filterNot { it.id == id }
        return Result.success(Unit)
    }

    override suspend fun deleteAll(): Result<Unit> {
        if (failDelete) return Result.failure(IllegalStateException("disk locked"))
        deletes++
        sessionsFlow.value = emptyList()
        return Result.success(Unit)
    }
}

internal class FakeWorkoutSettings(
    initial: UserSettings = UserSettings(),
) : SettingsRepository {
    private val flow = MutableStateFlow(initial)
    override val settings: StateFlow<UserSettings> = flow
    override val goal: StateFlow<Goal> = MutableStateFlow(initial.goal)
    override val weight: StateFlow<Weight> = MutableStateFlow(initial.weight)
    override val stepLength: StateFlow<StepLength> = MutableStateFlow(initial.stepLength)
    override val sensitivity: StateFlow<Sensitivity> = MutableStateFlow(initial.sensitivity)
    override val appIcon: StateFlow<AppIcon> = MutableStateFlow(AppIcon.DEFAULT)
    override val trackingPaused: StateFlow<Boolean> = MutableStateFlow(false)
    override val crashReportsOptOut: StateFlow<Boolean> = MutableStateFlow(false)
    override val analyticsOptIn: StateFlow<Boolean> = MutableStateFlow(false)
    override val showEmptyDays: StateFlow<Boolean> = MutableStateFlow(false)
    override val healthConnectEnabled: StateFlow<Boolean> = MutableStateFlow(false)
    override val mapProvider: StateFlow<com.stopokhod.app.core.model.MapProvider> =
        MutableStateFlow(com.stopokhod.app.core.model.MapProvider.OPEN_STREET_MAP)
    override val routeDetail: StateFlow<com.stopokhod.app.core.model.RouteDetail> =
        MutableStateFlow(com.stopokhod.app.core.model.RouteDetail.NORMAL)
    val stepLengthChanges = mutableListOf<Float>()
    var failStepLength = false

    override val cartoApiKey: StateFlow<String> = MutableStateFlow("")
    override val googleApiKey: StateFlow<String> = MutableStateFlow("")

    override suspend fun initialize() = Unit

    override suspend fun current(): UserSettings = flow.value

    override suspend fun setGoal(steps: Int) = Result.success(Unit)

    override suspend fun setWeight(kilograms: Float) = Result.success(Unit)

    override suspend fun setStepLength(centimeters: Float): Result<Unit> {
        if (failStepLength) return Result.failure(IllegalStateException("disk full"))
        stepLengthChanges += centimeters
        flow.value = flow.value.copy(stepLength = StepLength.of(centimeters))
        return Result.success(Unit)
    }

    override suspend fun setSensitivity(points: Int) = Result.success(Unit)

    override suspend fun setTrackingPaused(paused: Boolean) = Result.success(Unit)

    override suspend fun setCrashReportsOptOut(optOut: Boolean) = Result.success(Unit)

    override suspend fun setAnalyticsOptIn(optIn: Boolean) = Result.success(Unit)

    override suspend fun setMapProvider(provider: com.stopokhod.app.core.model.MapProvider): Result<Unit> =
        Result.success(Unit)

    override suspend fun setRouteDetail(detail: com.stopokhod.app.core.model.RouteDetail): Result<Unit> =
        Result.success(Unit)

    override suspend fun setAppIcon(icon: AppIcon) = Result.success(Unit)

    override suspend fun setAppLanguage(language: AppLanguage): Result<Unit> = Result.success(Unit)

    override suspend fun setCartoApiKey(key: String): Result<Unit> = Result.success(Unit)

    override suspend fun setGoogleApiKey(key: String): Result<Unit> = Result.success(Unit)

    override suspend fun setHealthConnectEnabled(enabled: Boolean): Result<Unit> = Result.success(Unit)

    override suspend fun setShowEmptyDays(show: Boolean): Result<Unit> = Result.success(Unit)

    override suspend fun setOnboardingCompleted(completed: Boolean): Result<Unit> = Result.success(Unit)

    override suspend fun resetToDefaults(): Result<Unit> = Result.success(Unit)
}
