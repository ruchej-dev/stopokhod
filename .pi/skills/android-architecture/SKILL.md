---
name: android-architecture
description: Android app architecture for this repo — module graph, layering, MVVM with unidirectional data flow, Hilt DI, repository/use-case/state boundaries, type-safe navigation. Use when adding or moving features, introducing a dependency, designing ViewModel/UiState, splitting the god Service, or reviewing layer violations.
---

# Android architecture (Stopokhod)

Target state for this app. Current violations are listed in `docs/AUDIT.md` §3 (A1–A12).

## 1. Module graph

```
:app                 MainActivity, Hilt setup, NavHost, permission flow, splash
:core:model          LocalDate-based models, value classes (Sensitivity, Goal, StepCount), Clock abstraction
:core:data           Room (days), DataStore Proto (settings), repositories, mappers
:core:sensor         SensorGateway interface + Android impl, StepSource strategies, AccelerometerStepDetector
:core:tracking       Foreground service, notification, day-rollover scheduling
:core:designsystem   Theme, Typography, Shapes, shared components, previews
:feature:today       TodayScreen, TodayViewModel, TodayUiState
:feature:report      ReportScreen, ReportViewModel, ReportUiState
:feature:profile     ProfileScreen + ViewModel
:feature:settings    SettingsScreen + ViewModel
```

Dependency direction, enforced by module deps:

```
feature:* → core:{model, data, sensor, designsystem}
core:data → core:model
core:sensor → core:model
core:tracking → core:{data, sensor}
:app → everything (composition root only)
```

Rules:
- No `feature` may depend on another `feature`.
- No `core` module may depend on `feature` or `:app`.
- No Android UI types (`Context`, `Composable`, `R`) in `core:model` / `core:data` domain layer.
- Cross-module API starts `internal` and is widened only when needed.
- Until the split lands, keep the same package boundaries inside `:app` and never import
  `ui.*` from `data.*` (and vice versa).

## 2. Layers and responsibilities

| Layer | Allowed | Forbidden |
|---|---|---|
| UI (Compose) | render `UiState`, emit events, `stringResource`, previews | math, IO, `Context` calls, formatting of domain data |
| ViewModel | `combine` flows → `UiState`, `stateIn`, event handling, one-shot effects | Android framework calls, direct `SharedPreferences`, formatting |
| Use case | pure domain rules (metrics, report, day rollover) | coroutine scopes, Android types |
| Repository | single source of truth, mapping, caching, transactional writes | UI strings, formatting, sensor wiring |
| Data source | Room DAO, DataStore, `SensorGateway`, `PackageManager` wrapper | business rules |

## 3. ViewModel + UiState (UDF)

```kotlin
@Immutable
data class TodayUiState(
    val steps: Int = 0,
    val goal: Int = 10_000,
    val progress: Float = 0f,
    val distanceKm: Float = 0f,
    val calories: Int = 0,
    val source: StepSource? = null,
    val tracking: TrackingState = TrackingState.Idle,
) {
    sealed interface TrackingState {
        data object Idle : TrackingState
        data class Running(val type: StepSourceType) : TrackingState
        data object PermissionRequired : TrackingState
        data object NoSensor : TrackingState
        data class Failed(val reason: String) : TrackingState
    }
}

@HiltViewModel
class TodayViewModel @Inject constructor(
    getToday: GetTodayUseCase,
) : ViewModel() {
    val uiState: StateFlow<TodayUiState> = getToday()
        .map { it.toUiState() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUiState())
}
```

- One `UiState` per screen, immutable, with `@Immutable` (Jetpack Compose runtime annotation).
- Screen has exactly one `val state by viewModel.uiState.collectAsStateWithLifecycle()`.
- One-shot events (navigate, snackbar) go through `Channel`/`SharedFlow`, not boolean flags in state.
- `SharingStarted.WhileSubscribed(5_000)` for anything backed by a sensor or the database.
- Add `SavedStateHandle` when state must survive process death (selected tab, filters).
- Never call a ViewModel function from composition: the report used to be built by
  `StepsViewModel.report(history, steps)` inside `ReportScreen` (A5); since R2.5 it lives in
  `BuildReport` behind `ReportViewModel.uiState`. Keep it that way.

## 4. Strategy for step sources

`StepCounterService` currently contains `when (sourceType)` in two places (A3). Replace with:

```kotlin
interface StepSource {
    val type: StepSourceType
    fun start(): Boolean          // false → not usable
    fun stop()
    fun onSensorEvent(event: SensorEvent): Int   // steps produced by this event, 0 if none
}

class StepCounterSource(private val gateway: SensorGateway, private val repo: StepRepository) : StepSource
class StepDetectorSource(...) : StepSource
class AccelerometerSource(private val detector: AccelerometerStepDetector, ...) : StepSource

class StepSourceFactory @Inject constructor(
    private val capabilities: DeviceCapabilities,
    private val gateway: SensorGateway,
) {
    fun create(sensitivity: Sensitivity): StepSource = when {
        capabilities.hasStepCounter -> StepCounterSource(...)
        capabilities.hasStepDetector -> StepDetectorSource(...)
        capabilities.hasAccelerometer -> AccelerometerSource(...)
        else -> error("no source")   // or return NoOpSource with logged reason
    }
}
```

`when` survives only in the factory. The service then has no knowledge of sensor types.

## 5. Dependency injection (Hilt)

```kotlin
@HiltAndroidApp class StopokhodApplication : Application()

@Module @InstallIn(SingletonComponent::class)
object DataModule {
    @Provides @Singleton fun settings(@ApplicationContext c: Context): SettingsRepository
    @Provides @Singleton fun clock(): Clock = Clock.systemDefaultZone()
}

@Module @InstallIn(SingletonComponent::class)
interface BindsModule {
    @Binds fun sensorGateway(impl: AndroidSensorGateway): SensorGateway
}
```

- No fields on `StopokhodApplication` (A1). No `application as StopokhodApplication` casts.
- `@ApplicationContext` only; an `Activity` context must never be injected into a singleton.
- Interfaces only at boundaries that need fakes (`SensorGateway`, `Clock`, `AppIconGateway`,
  `StepRepository`); don't wrap everything.
- Manual DI is acceptable for `core:model` (pure code) and for tests.

## 6. Navigation

Use type-safe routes (`androidx.navigation:navigation-compose` 2.8+):

```kotlin
@Serializable data object TodayRoute
@Serializable data object SettingsRoute

NavHost(navController, startDestination = TodayRoute) {
    composable<TodayRoute> { TodayScreen(onOpenSettings = { navController.navigate(SettingsRoute) }) }
}
```

- Strings routes (`object Routes { const val TODAY = "today" }`) are legacy; migrate when touching navigation.
- Notification tap must deep-link to Today: `navController.navigate(TodayRoute)` via a
  `PendingIntent` with `NavDeepLinkBuilder` or an explicit route extra consumed in `MainActivity`.
- Deep links are declared in the manifest, not assembled by string concatenation.

## 7. Repository contract

```kotlin
interface StepRepository {
    val today: Flow<StepDay>
    val history: Flow<List<StepDay>>
    suspend fun addSteps(delta: Int, at: Instant): StepDay
    suspend fun resetToday(at: Instant)
}
```

- Repositories are `suspend` or expose `Flow`; no blocking reads from callers.
- Writes are idempotent and serialized (mutex/`Dispatchers.IO`), never from a sensor callback.
- The repository never returns `Map<String, Int>`; return domain objects (`List<StepDay>`).
- Map entity ↔ domain in `:core:data`, never expose Room/DataStore types upward.

## 8. State ownership rules

| State | Owner |
|---|---|
| Steps, history | `StepRepository` (single source of truth) |
| Settings | `SettingsRepository` |
| Active source / tracking state | `TrackingStateStore` (in-memory `StateFlow`, fed by the service) |
| Screen input, dialogs | ViewModel / Compose `remember` |
| Derived values (progress, calories) | use case / `UiState` mapping |

Never store the same fact in two places (current bug: `MutableStateFlow` mirrored into
`SharedPreferences` with a hand-rolled state class, `StepRepository.currentState`).

## 9. Review checklist

- [ ] New class lands in the right layer and module.
- [ ] No `Context`, `R`, or Composable types in `model`/`data`/`sensor` logic.
- [ ] ViewModel exposes exactly one `UiState`; no math in the composable.
- [ ] Dependencies injected; nothing added to `StopokhodApplication`.
- [ ] `when` over source types/errors is exhaustive and lives in one factory/mapper.
- [ ] No `String`-typed dates, no `Int` + `coerceIn` where a value class belongs.
- [ ] `Clock` injected for anything time-related.
- [ ] `internal` visibility for new module internals.
