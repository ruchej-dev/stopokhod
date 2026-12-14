---
name: kotlin-idioms
description: Kotlin language rules and coroutine/Flow conventions for this repo — value classes, sealed states, Result-based errors, nullability, naming, flow operators, structured concurrency. Use when writing or reviewing any Kotlin file, defining domain types, or fixing lateinit/runCatching/thread-safety issues.
---

# Kotlin idioms (Stopokhod)

Applies to all Kotlin code. Language artifacts are English only (see `AGENTS.md` §2).
Current violations: `docs/AUDIT.md` §4 (L1–L10).

## 1. Types over primitives

```kotlin
// bad: limits duplicated in repository and in the slider
fun setGoal(value: Int) { _goal.value = value.coerceIn(1_000, 50_000) }

// good
@JvmInline
value class Sensitivity private constructor(val value: Int) {
    init { require(value in MIN..MAX) }
    companion object {
        const val MIN = 1
        const val MAX = 100
        val Default = Sensitivity(50)
        fun of(raw: Int): Sensitivity = Sensitivity(raw.coerceIn(MIN, MAX))
    }
}

@JvmInline value class Goal private constructor(val steps: Int) {
    companion object { val Range = 1_000..50_000; fun of(raw: Int) = Goal(raw.coerceIn(Range)) }
}
```

- One source of truth for a numeric range: a `value class` companion or a `SettingsSpec`.
- UI sliders read the range from the same place the repository validates it (currently they
  disagree: weight `30..200` vs `30..150`, L3).
- No `Float` where the domain is integral (step counts, deltas, goals). Use `Float` only for
  sensor values and computed physical quantities.

## 2. State modeling

```kotlin
sealed interface TrackingState {
    data object Idle : TrackingState
    data class Running(val source: StepSourceType) : TrackingState
    data object PermissionRequired : TrackingState
    data object NoSensor : TrackingState
    data class Failed(val cause: Throwable) : TrackingState
}
```

- `sealed interface` for states/events/results with data; `enum class` only for a closed set of
  singletons without per-case data.
- Never use one enum value to mean two things (`StepSourceType.NONE` = "unknown" and "no sensor",
  A8).
- `when` over sealed types must be exhaustive and return a value — no `else` branch that hides
  new cases.
- Prefer `data object` over `object` for stateless sealed members.

## 3. Nullability and initialization

```kotlin
// bad
class StepCounterService : Service() {
    private lateinit var sensorManager: SensorManager
    override fun onDestroy() { if (::sensorManager.isInitialized) ... }
}

// good — injected, non-null by construction
class StepCounterService : Service() {
    @Inject lateinit var sensorManager: SensorManager   // Hilt guarantees before onCreate
    // or: private val sensorManager by lazy { getSystemService(SensorManager::class.java) }
}
```

- No `lateinit` in `Application`, `Service`, `Activity`, `Fragment`, `BroadcastReceiver`.
  `lateinit` is acceptable only for Hilt-injected fields, where the framework owns init.
- No `!!`, no `as` casts that can throw unhandled — use `as?` + explicit error state.
- Model "absent" with `null` in types, not sentinel values (`lastRaw = -1f` → `Float?`).
- `require`/`check` for programmer errors; `Result`/sealed error for runtime failures.

## 4. Error handling

```kotlin
// bad: failure disappears
runCatching { StepCounterService.start(context) }

// good
when (val result = runCatching { StepCounterService.start(context) }) {
    is Result.Success -> Unit
    is Result.Failure -> Log.w(TAG, "Cannot start tracking service", result.exceptionOrNull())
}
```

- `runCatching` is allowed only when the result is inspected or logged **in English**.
- Do not catch `Throwable` in domain code; catch the narrowest type and translate it into a
  domain error (`TrackingError.PermissionMissing`, `TrackingError.StartRejected`).
- User-visible error text is a `@StringRes` id in the state, never an exception message.

## 5. Coroutines and Flow

```kotlin
// ViewModel
val uiState = combine(today, settings, tracking) { day, s, t -> TodayUiState(...) }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUiState())

// Repository
fun observeToday() = dao.observeDay(date()).map { it.toDomain() }
suspend fun addSteps(delta: Int) = withContext(Dispatchers.IO) { ... }

// Service: collect settings without leaking
sensitivityFlow.drop(1).distinctUntilChanged().collectLatest { rearmSensors(it) }
```

- `StateFlow` for state, `SharedFlow`/`Channel` for events, `Flow` for queries.
- `flowOn(Dispatchers.IO)` for upstream IO; never `launch(Dispatchers.IO) { emit(...) }`.
- `SharingStarted.WhileSubscribed(5_000)` for sensor/DB-backed flows.
- `collectLatest` when a new value supersedes in-flight work; `collect` otherwise.
- No `GlobalScope`, no `runBlocking` in production code, no `Thread.sleep` (use `delay`).
- Cancellation must be honored: no `catch (e: Exception)` that swallows `CancellationException`
  (rethrow it, or use `coroutineContext.ensureActive()`).
- Use `SupervisorJob` where one failure must not kill siblings, and cancel scopes in `onDestroy`.
- Prefer `Mutex`/`limitedParallelism(1)` over `@Synchronized` (current `StepRepository` uses
  JVM locks around IO, which blocks the caller thread).

## 6. Naming

| Element | Convention | Example |
|---|---|---|
| Packages | lowercase, singular | `com.stopokhod.app.data` |
| Classes | noun, `PascalCase` | `StepSourceFactory`, `DayStat` |
| Functions | verb phrase | `addSteps`, `observeToday`, `resetToday` |
| Flows | `observeX` / noun | `observeToday`, `todaySteps` |
| Boolean | `is/has/can/should` | `hasStepCounter`, `isTracking` |
| Suspend | verb (no `Async` suffix) | `setGoal`, `refresh` |
| Constants | `SCREAMING_SNAKE` only for `const val` | `NOTIFY_INTERVAL_MS` |
| Test methods | backticked sentence in English | ``fun `first event does not add steps`()`` |

Avoid name stutters (`StepCounterService.StepCounterSource`), abbreviations (`dt`, `cnt`),
and hungarian-ish prefixes (`strGoal`). A class name must not repeat its package
(`data/appicon/AppIcon`).

## 7. Expressions and readability

- `when` instead of nested `if/else` when matching on a type or a closed set.
- Early returns over deep nesting (max 3 levels).
- Functions ≤ 40 lines, classes ≤ 300 lines as a review smell.
- Named arguments for calls with ≥3 parameters, especially `Boolean`/`Int` literals.
- Destructuring only for `data class` pairs/triples; no 5-element destructuring.
- Extension functions for domain conversions (`StepDayEntity.toDomain()`), not for behaviour
  that belongs in a class.
- Comments explain **why**, never **what**. KDoc for public API: one sentence + `@param` when
  non-obvious. All comments in English.

## 8. Testing-friendly design

- Pure functions and classes without Android imports for all arithmetic (`StepCounter`,
  `AccelerometerStepDetector`, `Sensitivity` — already good).
- Inject `Clock`, `Random`, and gateways so time and hardware are deterministic in tests.
- No static mutable state (`object` with `var`), no singletons with hidden state.
- Constructor injection everywhere; no `companion object { fun create(context) }` that hides a
  `Context` dependency in the middle of a class.

## 9. Review checklist

- [ ] Domain numbers are value classes or validated at the boundary, single source of truth.
- [ ] No `lateinit`/`!!`/silent `runCatching`.
- [ ] `when` over sealed types is exhaustive without `else`.
- [ ] Every `Flow` has a scope and a sharing strategy; no `GlobalScope`.
- [ ] `CancellationException` not swallowed.
- [ ] Names, comments, log messages in English; UI text via `@StringRes`.
- [ ] No blocking IO on the calling thread; `suspend` + `withContext(IO)`.
