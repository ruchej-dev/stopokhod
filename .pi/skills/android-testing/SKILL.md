---
name: android-testing
description: Testing strategy for this Android app — JVM unit tests, fakes and test doubles, coroutine/Flow testing with Turbine, Robolectric for storage, Compose UI tests, Roborazzi screenshots, macrobenchmark, and coverage gates. Use when adding tests, fixing a bug (regression test required), or setting up CI test stages.
---

# Testing (Stopokhod)

Today: 20 JVM tests covering only pure logic (`StepCounter`, `Sensitivity`,
`AccelerometerStepDetector`). No tests for repositories, ViewModels, report math, service,
navigation, permissions. Findings: P0-10, B20.

## 1. Pyramid for this app

| Level | Tool | What | Speed |
|---|---|---|---|
| Unit (majority) | JUnit5 or JUnit4 + `kotlin.test` | domain math, use cases, mappers, `UiState` mapping | ms |
| Flow/state | + `kotlinx-coroutines-test`, Turbine | ViewModel state emission, repository flows | ms |
| Storage | Robolectric + Room in-memory | DAO queries, migrations (`MigrationTestHelper`) | 100 ms |
| Compose UI | `createComposeRule` | screen states, navigation, a11y labels | s |
| Screenshot | Roborazzi (or Paparazzi) | light/dark/ru/en/font-scale rendering | s |
| Device/instrumented | `androidTest` + Espresso/Compose | permissions, service start, notification | min |
| Performance | macrobenchmark + baseline profile | cold start, jank | min |

Target: `core:model`, `core:data`, `core:sensor` ≥ 70 % line coverage; UI covered by state and
screenshot tests, not by assertions on pixels.

## 2. Pure logic tests (pattern to keep)

```kotlin
class StepCounterTest {
    private val counter = StepCounter()

    @Test
    fun `first event does not add steps`() {
        val update = counter.onRaw(StepCounter.State(), raw = 12_345f, day = "2024-05-01")
        assertEquals(0, update.state.steps)
    }
}
```

- Table-driven where possible: `@ParameterizedTest`/`listOf(...).forEach { }` with meaningful
  failure messages (`assertTrue("sensitivity=$s steps=$steps", steps in 17..21)`).
- Test names are English sentences in backticks (see `kotlin-idioms` §6).
- Cover boundaries: 0, 1, max, max+1, negative, day change, reboot, clock change, DST.
- Never assert on private internals; assert on returned domain state.

## 3. Fakes over mocks

```kotlin
class FakeSensorGateway : SensorGateway {
    private var listener: SensorEventListener? = null
    var registerResult = true
    override fun register(listener: SensorEventListener, type: Int): Boolean {
        if (!registerResult) return false
        this.listener = listener; return true
    }
    fun emit(type: Int, vararg values: Float, timestampMs: Long = 0) =
        listener?.onSensorChanged(SensorEvent(timestampMs * 1_000_000L, values, 0, Sensor(type)))
}

class FakeClock(var today: LocalDate = LocalDate.of(2024, 5, 1)) : Clock { ... }
```

- Hand-written fakes, no mocking framework for domain types. Mockito/MockK only for framework
  boundaries that are hard to fake.
- No `Thread.sleep`; control time with `TestDispatcher` + `advanceTimeBy`.
- `androidx.test:core` + Robolectric for `Context`-bound code (SharedPreferences/DataStore/Room).

## 4. Coroutines and Flow

```kotlin
@Test
fun `ui state exposes running source`() = runTest {
    val vm = TodayViewModel(FakeTodayUseCase(steps = 1_500, source = ACCELEROMETER))
    vm.uiState.test {
        assertEquals(TodayUiState(), awaitItem())          // initial
        val loaded = awaitItem()
        assertEquals(1_500, loaded.steps)
        assertEquals(TrackingState.Running(ACCELEROMETER), loaded.tracking)
        cancelAndIgnoreRemainingEvents()
    }
}
```

- Inject `TestDispatcher` (`UnconfinedTestDispatcher` for simple state, `StandardTestDispatcher`
  for ordering-sensitive logic).
- Turbine for every `Flow`/`StateFlow`; never `runBlocking { flow.first() }` on a hot flow.
- Test the `WhileSubscribed(5_000)` reset behavior explicitly if it matters.

## 5. Storage tests

- Room: in-memory DB for queries, `MigrationTestHelper` with schema JSON exported to
  `app/schemas` for every migration (v1→v2 etc.). A migration without a test is a bug.
- DataStore: `runTest` + a temp file; verify defaults, coercion, concurrent `updateData`.
- SharedPreferences legacy: Robolectric test that the one-time migration imports old keys exactly
  once (idempotent, survives partial failure).

## 6. Compose UI tests

```kotlin
@get:Rule val rule = createComposeRule()

@Test
fun `no sensor state shows warning`() {
    rule.setContent {
        StopokhodTheme { TodayScreen(state = noSensorState, onOpenSettings = {}, onAction = {}) }
    }
    rule.onNodeWithTag("today_no_sensor").assertIsDisplayed()
    rule.onNodeWithText("No step sensor on this device").assertIsDisplayed()
}
```

- Assert on `testTag`s and on **resource-loaded** text via `rule.activity.getString(...)`
  (works for both languages; parameterize with a locale).
- Cover: default, loading, empty, permission denied, no sensor, error, max values.
- Verify `contentDescription` of icon-only buttons and chart summaries (a11y regression).
- Navigation test with `TestNavHostController`; permission test with
  `GrantPermissionRule`/`rememberLauncherForActivityResult` fake.

## 7. Screenshots (Roborazzi)

- Render each screen in `en/ru` × `light/dark` × `fontScale 1.0/2.0`; store references in
  `app/src/test/screenshots/` (or a dedicated module) and review diffs in PRs.
- Add `@Preview` variants first (cheap), screenshots second (CI).

## 8. Performance tests

- Macrobenchmark module with `StartupTimingMetric` and `FrameTimingMetric` on a
  release-like build; keep a baseline profile (`androidx.baselineprofile`).
- Assert cold start < 1.5 s on the reference device and jank < 5 % in the step-scroll flow.

## 9. Test hygiene rules

- Tests are deterministic: no real network, no real clock, no real sensors, no `Random` without a seed.
- One behaviour per test; arrange/act/assert separated by blank lines.
- A regression test for every fixed bug, referencing the finding id in a comment
  (`// AUDIT P0-3: day rollover must not depend on sensor events`).
- No `@Ignore` without a linked task id.
- Coverage: Kover/JaCoCo report in CI, threshold per module, fail under it for `core:*`.

## 10. Review checklist

- [ ] New logic has unit tests; new bug has a regression test.
- [ ] Flow/state tested with Turbine, not `runBlocking`.
- [ ] Fake gateways/clock injected; no Android framework in unit tests.
- [ ] Migration tests for any schema change.
- [ ] Compose state tests for new screens; previews exist.
- [ ] Tests pass offline and on CI (JDK 17).
