package com.stopokhod.app.feature.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stopokhod.app.core.data.WorkoutRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.DistanceUnit
import com.stopokhod.app.core.model.LapMeasureState
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutPlan
import com.stopokhod.app.core.model.WorkoutPlanSpec
import com.stopokhod.app.core.model.WorkoutSession
import com.stopokhod.app.core.model.WorkoutState
import com.stopokhod.app.core.workout.WorkoutController
import com.stopokhod.app.core.workout.WorkoutStateStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import kotlin.math.roundToInt

/**
 * Workout tab state: live session, start plan, history and the session detail.
 *
 * One immutable [WorkoutUiState] built with `combine`; all numbers and chart points come from
 * [WorkoutUiState] mappers, so screens only format and draw (docs/AGENTS.md §4 rules 3–4).
 */
@Suppress("TooManyFunctions")
@HiltViewModel
class WorkoutViewModel
    @Inject
    constructor(
        private val store: WorkoutStateStore,
        private val controller: WorkoutController,
        private val workouts: WorkoutRepository,
        private val settings: SettingsRepository,
        private val debugRoutes: DebugRouteControls,
        private val clock: Clock,
    ) : ViewModel() {
        private val activeLapCache = ActiveLapUiCache()

        private val local = MutableStateFlow(initialLocalState(settings.settings.value))

        private val routeCorrection = settings.settings.map { it.routeCorrectionEnabled }.distinctUntilChanged()

        private val liveSession =
            combine(store.workout, store.lapMeasure) { workoutState, measureState ->
                workoutState to measureState
            }

        private val historyList: StateFlow<HistoryListState> =
            combine(workouts.recentSessions, workouts.workoutDays, routeCorrection) { sessions, days, correction ->
                HistoryListState(
                    items = sessions.map { it.toHistoryUi(correction) }.toImmutableList(),
                    total = days.values.sum(),
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HistoryListState())

        private val selectedSessionId: Flow<Long?> =
            combine(
                local.map { it.selectedSessionId },
                store.finishedSessionId,
            ) { selected, finished -> selected ?: finished }.distinctUntilChanged()

        private val detailUi: StateFlow<WorkoutDetailUi?> =
            combine(
                selectedSessionId.flatMapLatest { id ->
                    if (id == null) flowOf(null) else workouts.observeSession(id)
                },
                routeCorrection,
            ) { session, correction -> session?.toDetailUi(correction) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

        private val historyScreenUi: StateFlow<WorkoutHistoryUi?> =
            combine(local, workouts.workoutDays, routeCorrection) { localState, days, correction ->
                val month = localState.historyMonth
                if (!localState.historyOpen || month == null) {
                    null
                } else {
                    WorkoutHistoryUi(
                        month = month,
                        days = days.filterKeys { YearMonth.from(it) == month }.toImmutableMap(),
                        selectedDate = localState.historySelectedDate,
                        selectedSessions =
                            localState.historyDaySessions.map { it.toHistoryUi(correction) }.toImmutableList(),
                        canGoNextMonth = month.isBefore(YearMonth.from(clock.today())),
                        totalCount = days.values.sum(),
                        today = clock.today(),
                    )
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

        private val baseState: Flow<BaseState> =
            combine(liveSession, settings.settings, local) { (workoutState, measureState), userSettings, localState ->
                BaseState(workoutState, measureState, userSettings, localState)
            }

        val uiState: StateFlow<WorkoutUiState> =
            combine(baseState, historyList, detailUi, historyScreenUi) { base, history, detail, historyScreen ->
                buildUiState(base, history, detail, historyScreen)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), snapshot())

        init {
            // A just-saved session opens its details once, then the event is cleared.
            viewModelScope.launch {
                store.finishedSessionId.collect { id ->
                    if (id != null) {
                        local.update { it.copy(selectedSessionId = id, detailOrder = emptyList()) }
                        store.setFinishedSessionId(null)
                    }
                }
            }
            viewModelScope.launch {
                // DataStore emits asynchronously; keep the start plan in sync with the saved values
                // until the user edits the field (W14: the plan survives process restarts).
                settings.settings.collect { userSettings ->
                    local.update { state ->
                        val syncedPlan =
                            if (state.planEdited) {
                                state
                            } else {
                                state.copy(
                                    kind = userSettings.workoutKind,
                                    autoLap = userSettings.workoutAutoLap,
                                    goalLapsInput = goalLapsToInput(userSettings.workoutGoalLaps),
                                    goalLapsInvalid = false,
                                    recordRoute = userSettings.workoutRecordRoute,
                                    useGpsDistance =
                                        userSettings.workoutUseGpsDistance &&
                                            userSettings.workoutRecordRoute &&
                                            userSettings.workoutKind == WorkoutKind.FREE,
                                )
                            }
                        if (state.lapLengthEdited) {
                            syncedPlan
                        } else {
                            syncedPlan.copy(
                                lapLengthInput = lapLengthToInput(userSettings.lapLengthMeters),
                                lapLengthInvalid = false,
                            )
                        }
                    }
                }
            }
        }

        fun selectKind(kind: WorkoutKind) {
            if (uiState.value.active != null) return
            local.update { state ->
                val updated =
                    state.copy(
                        kind = kind,
                        planEdited = true,
                        planSaveFailed = false,
                    )
                updated.copy(
                    lapLengthInvalid = kind == WorkoutKind.LAPS && lapLengthInvalid(state.lapLengthInput),
                    goalLapsInvalid = kind == WorkoutKind.LAPS && goalLapsInvalid(state.goalLapsInput),
                    useGpsDistance = state.useGpsDistance && kind == WorkoutKind.FREE,
                )
            }
            persistPlan()
        }

        fun onLapLengthChange(raw: String) {
            if (uiState.value.active != null) return
            val sanitized = raw.filter { it.isDigit() }.take(MAX_LAP_LENGTH_LENGTH)
            local.update {
                it.copy(
                    lapLengthInput = sanitized,
                    lapLengthInvalid = lapLengthInvalid(sanitized),
                    lapLengthEdited = true,
                    lapLengthSaveFailed = false,
                )
            }
            if (!lapLengthInvalid(sanitized)) {
                val meters = sanitized.toFloatOrNull() ?: return
                viewModelScope.launch {
                    val failed = settings.setLapLengthMeters(meters).isFailure
                    if (failed) local.update { it.copy(lapLengthSaveFailed = true) }
                }
            }
        }

        fun onAutoLapChange(enabled: Boolean) {
            if (uiState.value.active != null) return
            local.update { it.copy(autoLap = enabled, planEdited = true, planSaveFailed = false) }
            persistPlan()
        }

        fun onRecordRouteChange(enabled: Boolean) {
            if (uiState.value.active != null) return
            local.update {
                it.copy(
                    recordRoute = enabled,
                    useGpsDistance = if (enabled) it.useGpsDistance else false,
                    planEdited = true,
                    planSaveFailed = false,
                )
            }
            persistPlan()
        }

        fun onUseGpsDistanceChange(enabled: Boolean) {
            if (uiState.value.active != null) return
            local.update { state ->
                state.copy(
                    useGpsDistance =
                        enabled && state.recordRoute && state.kind == WorkoutKind.FREE,
                    planEdited = true,
                    planSaveFailed = false,
                )
            }
            persistPlan()
        }

        fun onGoalLapsChange(raw: String) {
            if (uiState.value.active != null) return
            val sanitized = raw.filter { it.isDigit() }.take(MAX_GOAL_LAPS_LENGTH)
            local.update {
                it.copy(
                    goalLapsInput = sanitized,
                    goalLapsInvalid = goalLapsInvalid(sanitized),
                    planEdited = true,
                    planSaveFailed = false,
                )
            }
            if (sanitized.isEmpty() || !goalLapsInvalid(sanitized)) persistPlan()
        }

        fun startWorkout() {
            val state = local.value
            if (!canStart(state)) {
                local.update {
                    it.copy(
                        lapLengthInvalid = it.kind == WorkoutKind.LAPS && lapLengthInvalid(it.lapLengthInput),
                        goalLapsInvalid = it.kind == WorkoutKind.LAPS && goalLapsInvalid(it.goalLapsInput),
                    )
                }
                return
            }
            val plan =
                if (state.kind == WorkoutKind.LAPS) {
                    WorkoutPlan(
                        kind = WorkoutKind.LAPS,
                        lapLengthMeters = state.lapLengthInput.toFloatOrNull(),
                        autoLap = state.autoLap,
                        goalLaps = state.goalLapsInput.toIntOrNull(),
                        recordRoute = state.recordRoute,
                    )
                } else {
                    WorkoutPlan(
                        kind = WorkoutKind.FREE,
                        recordRoute = state.recordRoute,
                        useGpsDistance = state.recordRoute && state.useGpsDistance,
                    )
                }
            controller.dismissFailure()
            controller.startWorkout(plan)
        }

        fun pause() = controller.pause()

        fun resume() = controller.resume()

        fun lap() = controller.lap()

        fun finishWorkout() = controller.finish()

        fun startLapMeasurement() = controller.startLapMeasurement()

        fun pauseLapMeasurement() = controller.pauseLapMeasurement()

        fun resumeLapMeasurement() = controller.resumeLapMeasurement()

        fun finishLapMeasurement() = controller.finishLapMeasurement()

        fun cancelLapMeasurement() = controller.cancelLapMeasurement()

        /**
         * Applies the measured circle length as the corrected lap length: rounds to whole meters,
         * stores it in settings (pre-filled for future workouts) and closes the result.
         */
        fun applyMeasuredLapLength() {
            val finished = store.lapMeasure.value as? LapMeasureState.Finished ?: return
            val meters = finished.distanceMeters.roundToInt().toFloat()
            if (meters !in WorkoutPlanSpec.LapLengthRange) return
            val clamped = WorkoutPlanSpec.clampLapLength(meters)
            local.update {
                it.copy(
                    kind = WorkoutKind.LAPS,
                    lapLengthInput = lapLengthToInput(clamped),
                    lapLengthInvalid = false,
                    lapLengthEdited = true,
                    planEdited = true,
                    lapLengthSaveFailed = false,
                    planSaveFailed = false,
                )
            }
            persistPlan()
            controller.acknowledgeLapMeasurement()
            viewModelScope.launch {
                val result = settings.setLapLengthMeters(clamped)
                if (result.isFailure) {
                    local.update { it.copy(lapLengthSaveFailed = true) }
                }
            }
        }

        fun discardLapMeasurement() = controller.acknowledgeLapMeasurement()

        /** Debug-only: adds two sample routes to history for testing the map UI. */
        fun addTestRoutes() = debugRoutes.addTestRoutes()

        fun openSession(id: Long) {
            val order = detailOrderForOpening()
            local.update {
                it.copy(
                    selectedSessionId = id,
                    detailOrder = if (id in order) order else listOf(id),
                    trashFailed = false,
                    renameFailed = false,
                    distanceUnitSaveFailed = false,
                )
            }
        }

        /** Swipes to the next session in the list the details were opened from (older). */
        fun showNextSession() = stepDetail(1)

        /** Swipes to the previous session in the list the details were opened from (newer). */
        fun showPreviousSession() = stepDetail(-1)

        private fun stepDetail(delta: Int) {
            val id = local.value.selectedSessionId ?: return
            val order = orderForNavigation(id)
            val index = order.indexOf(id)
            if (index < 0) return
            val target = order.getOrNull(index + delta) ?: return
            local.update {
                it.copy(
                    selectedSessionId = target,
                    trashFailed = false,
                    renameFailed = false,
                    distanceUnitSaveFailed = false,
                )
            }
        }

        private fun detailOrderForOpening(): List<Long> {
            val state = local.value
            if (state.historyOpen && state.historySelectedDate != null) {
                val dayOrder = state.historyDaySessions.map { it.id }
                if (dayOrder.isNotEmpty()) return dayOrder
            }
            return workouts.recentSessions.value.map { it.id }
        }

        private fun orderForNavigation(id: Long): List<Long> {
            val stored = local.value.detailOrder
            if (id in stored) return stored
            val recent = workouts.recentSessions.value.map { it.id }
            if (id in recent) return recent
            return if (stored.isEmpty()) listOf(id) else stored
        }

        fun closeSession() {
            local.update {
                it.copy(
                    selectedSessionId = null,
                    detailOrder = emptyList(),
                    trashFailed = false,
                    renameFailed = false,
                    distanceUnitSaveFailed = false,
                )
            }
            store.setFinishedSessionId(null)
        }

        /** Renames a saved session; a blank name clears it. */
        fun renameSession(
            id: Long,
            rawName: String,
        ) {
            viewModelScope.launch {
                val result = workouts.rename(id, rawName)
                local.update { it.copy(renameFailed = result.isFailure) }
            }
        }

        /** Persists the preferred distance unit for all workout screens. */
        fun setDistanceUnit(unit: DistanceUnit) {
            viewModelScope.launch {
                val failed = settings.setDistanceUnit(unit).isFailure
                local.update { it.copy(distanceUnitSaveFailed = failed) }
            }
        }

        /** Opens the history screen on the latest month with workouts and selects its latest day. */
        fun openHistory() {
            val days = workouts.workoutDays.value
            val latest = days.keys.maxOrNull()
            val month = latest?.let(YearMonth::from) ?: YearMonth.from(clock.today())
            val selected = days.keys.filter { YearMonth.from(it) == month }.maxOrNull()
            local.update {
                it.copy(
                    historyOpen = true,
                    historyMonth = month,
                    historySelectedDate = selected,
                    historyDaySessions = emptyList(),
                )
            }
            selected?.let(::loadHistorySessions)
        }

        fun closeHistory() {
            local.update { it.copy(historyOpen = false, historyDaySessions = emptyList()) }
        }

        fun showPreviousHistoryMonth() = shiftHistoryMonth(-1)

        fun showNextHistoryMonth() = shiftHistoryMonth(1)

        fun selectHistoryDate(date: LocalDate) {
            if (!workouts.workoutDays.value.containsKey(date)) return
            local.update { it.copy(historySelectedDate = date, historyDaySessions = emptyList()) }
            loadHistorySessions(date)
        }

        private fun shiftHistoryMonth(months: Long) {
            val current = local.value.historyMonth ?: return
            val target = current.plusMonths(months)
            if (target.isAfter(YearMonth.from(clock.today()))) return
            val days = workouts.workoutDays.value
            val selected = days.keys.filter { YearMonth.from(it) == target }.maxOrNull()
            local.update {
                it.copy(
                    historyMonth = target,
                    historySelectedDate = selected,
                    historyDaySessions = emptyList(),
                )
            }
            selected?.let(::loadHistorySessions)
        }

        private fun loadHistorySessions(date: LocalDate) {
            viewModelScope.launch {
                val sessions = workouts.sessionsOn(date).getOrDefault(emptyList())
                local.update { state ->
                    if (state.historySelectedDate == date) {
                        state.copy(historyDaySessions = sessions)
                    } else {
                        state
                    }
                }
            }
        }

        /** Moves one saved session to the trash; closes its detail on success and reports failures. */
        fun deleteSession(id: Long) {
            viewModelScope.launch {
                local.update { it.copy(trashFailed = false) }
                val result = workouts.moveToTrash(id)
                local.update { state ->
                    val closed = result.isSuccess && state.selectedSessionId == id
                    state.copy(
                        trashFailed = result.isFailure,
                        selectedSessionId = if (closed) null else state.selectedSessionId,
                        detailOrder = if (closed) emptyList() else state.detailOrder,
                    )
                }
                if (result.isSuccess && store.finishedSessionId.value == id) {
                    store.setFinishedSessionId(null)
                }
            }
        }

        private fun initialLocalState(userSettings: UserSettings): LocalState =
            LocalState(
                kind = userSettings.workoutKind,
                lapLengthInput = lapLengthToInput(userSettings.lapLengthMeters),
                autoLap = userSettings.workoutAutoLap,
                goalLapsInput = goalLapsToInput(userSettings.workoutGoalLaps),
                recordRoute = userSettings.workoutRecordRoute,
                useGpsDistance =
                    userSettings.workoutUseGpsDistance &&
                        userSettings.workoutRecordRoute &&
                        userSettings.workoutKind == WorkoutKind.FREE,
            )

        private fun persistPlan() {
            val state = local.value
            val goalLaps =
                if (state.goalLapsInput.isEmpty()) {
                    null
                } else {
                    state.goalLapsInput.toIntOrNull()
                }
            viewModelScope.launch {
                val failed =
                    settings
                        .setWorkoutPlan(
                            kind = state.kind,
                            autoLap = state.autoLap,
                            goalLaps = goalLaps,
                            recordRoute = state.recordRoute,
                            useGpsDistance = state.useGpsDistance,
                        ).isFailure
                local.update { it.copy(planSaveFailed = failed) }
            }
        }

        fun dismissFailure() = controller.dismissFailure()

        private fun lapLengthInvalid(raw: String): Boolean {
            val value = raw.toFloatOrNull()
            return value == null || value !in WorkoutPlanSpec.LapLengthRange
        }

        private fun goalLapsInvalid(raw: String): Boolean {
            if (raw.isEmpty()) return false
            val value = raw.toIntOrNull()
            return value == null || value !in WorkoutPlanSpec.GoalLapsRange
        }

        private fun canStart(state: LocalState): Boolean =
            state.kind == WorkoutKind.FREE ||
                (!lapLengthInvalid(state.lapLengthInput) && !goalLapsInvalid(state.goalLapsInput))

        private fun buildUiState(
            base: BaseState,
            history: HistoryListState,
            detail: WorkoutDetailUi?,
            historyScreen: WorkoutHistoryUi?,
        ): WorkoutUiState {
            val localState = base.localState
            val userSettings = base.userSettings
            return WorkoutUiState(
                active =
                    (base.workoutState as? WorkoutState.Active)?.let { state ->
                        state.toUi(activeLapCache.map(state.laps))
                    },
                failure = (base.workoutState as? WorkoutState.Failed)?.reason,
                stepLengthCm = userSettings.stepLength.centimeters,
                kind = localState.kind,
                lapLengthInput = localState.lapLengthInput,
                lapLengthInvalid = localState.lapLengthInvalid,
                autoLap = localState.autoLap,
                goalLapsInput = localState.goalLapsInput,
                goalLapsInvalid = localState.goalLapsInvalid,
                canStart = canStart(localState),
                recordRoute = localState.recordRoute,
                useGpsDistance = localState.useGpsDistance,
                measure = base.measureState.toUi(),
                lapLengthSaveFailed = localState.lapLengthSaveFailed,
                history = history.items,
                historyTotal = history.total,
                historyScreen = historyScreen,
                detail = detail?.withNavigation(localState.detailOrder.ifEmpty { history.items.map { it.id } }),
                trashFailed = localState.trashFailed,
                renameFailed = localState.renameFailed,
                distanceUnit = userSettings.distanceUnit,
                distanceUnitSaveFailed = localState.distanceUnitSaveFailed,
                planSaveFailed = localState.planSaveFailed,
                savedLapLengthMeters = userSettings.lapLengthMeters,
            )
        }

        private fun snapshot(): WorkoutUiState =
            buildUiState(
                base =
                    BaseState(
                        workoutState = store.workout.value,
                        measureState = store.lapMeasure.value,
                        userSettings = settings.settings.value,
                        localState = local.value,
                    ),
                history = historyList.value,
                detail = detailUi.value,
                historyScreen = historyScreenUi.value,
            )

        private data class HistoryListState(
            val items: ImmutableList<HistoryWorkoutUi> = persistentListOf(),
            val total: Int = 0,
        )

        private data class BaseState(
            val workoutState: WorkoutState,
            val measureState: LapMeasureState,
            val userSettings: com.stopokhod.app.core.model.UserSettings,
            val localState: LocalState,
        )

        private data class LocalState(
            val kind: WorkoutKind = WorkoutKind.FREE,
            val lapLengthInput: String = WorkoutPlanSpec.DEFAULT_LAP_LENGTH_METERS.toInt().toString(),
            val lapLengthInvalid: Boolean = false,
            val autoLap: Boolean = true,
            val goalLapsInput: String = WorkoutPlanSpec.DEFAULT_GOAL_LAPS.toString(),
            val goalLapsInvalid: Boolean = false,
            val recordRoute: Boolean = false,
            val useGpsDistance: Boolean = false,
            val selectedSessionId: Long? = null,
            val detailOrder: List<Long> = emptyList(),
            val trashFailed: Boolean = false,
            val renameFailed: Boolean = false,
            val distanceUnitSaveFailed: Boolean = false,
            val lapLengthSaveFailed: Boolean = false,
            val lapLengthEdited: Boolean = false,
            val planEdited: Boolean = false,
            val planSaveFailed: Boolean = false,
            val historyOpen: Boolean = false,
            val historyMonth: YearMonth? = null,
            val historySelectedDate: LocalDate? = null,
            val historyDaySessions: List<WorkoutSession> = emptyList(),
        )

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
            const val MAX_LAP_LENGTH_LENGTH = 3
            const val MAX_GOAL_LAPS_LENGTH = 3
        }
    }

private fun lapLengthToInput(meters: Float): String = WorkoutPlanSpec.clampLapLength(meters).roundToInt().toString()

private fun goalLapsToInput(goalLaps: Int?): String =
    goalLaps?.coerceIn(WorkoutPlanSpec.GoalLapsRange)?.toString().orEmpty()

private fun WorkoutDetailUi.withNavigation(order: List<Long>): WorkoutDetailUi {
    val index = order.indexOf(id)
    return copy(
        hasPrevious = index > 0,
        hasNext = index >= 0 && index < order.lastIndex,
    )
}
