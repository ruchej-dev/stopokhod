# AGENTS.md — Stopokhod (Android step tracker)

Instructions for AI coding agents working in this repository. Read this file fully before
touching code. It is the contract for how work is done here; the product audit and the
refactor backlog live in `docs/AUDIT.md` and `docs/REFACTOR_PLAN.md`.

---

## 1. Project at a glance

| Item | Value |
|---|---|
| Product | **Stopokhod / Стопоход** — step tracker (today, weekly report, profile, settings, switchable launcher icon) |
| Package | `com.stopokhod.app` |
| Stack | Kotlin 2.x, Jetpack Compose (Material 3), Navigation Compose, Coroutines/Flow, Room + Proto DataStore, Hilt, Foreground Service + `SensorManager` |
| Build | Gradle 9.9.4 (wrapper + checksum), AGP 9.5.3 (built-in Kotlin), Kotlin 2.5.0, version catalog `gradle/libs.versions.toml`, JDK 17 toolchain |
| SDK | `compileSdk 37` (minor 2), `targetSdk 36`, `minSdk 26` |
| Min SDK | 26 (`java.time` available, no desugaring needed; `targetSdk 36` is the current Play requirement) |
| Modules | `:app` (composition root), `:core:{model,data,sensor,tracking,workout,designsystem}`, `:feature:{today,report,workout,profile,settings,info}` (R3.1, R6.9) |
| Tests | JUnit4 unit tests in each module (`src/test`); pure model tests run with `:core:model:test` |

Sources of truth, in order: this file → `docs/REFACTOR_PLAN.md` → `docs/AUDIT.md` → `README.md`.

---

## 2. Language policy (non-negotiable)

| Artifact | Language |
|---|---|
| Kotlin/Java identifiers, class names, package names | **English** |
| Code comments and KDoc | **English** |
| Commit messages, PR titles/bodies, branch names | **English** |
| File names, resource *keys* (`step_goal_title`, `error_no_sensor`) | **English** (snake_case) |
| Technical docs: ADRs in `docs/adr/`, architecture specs, `CHANGELOG.md` | **English** |
| Planning/dialogue docs: `docs/AUDIT.md`, `docs/REFACTOR_PLAN.md`, `README.ru.md` | **Russian** (they are addressed to the developer) |
| Public entry document `README.md` | **English** (default), with a link to [`README.ru.md`](README.ru.md); keep both in sync in the same commit |
| User-visible UI strings | **English + Russian**, both mandatory, via `strings.xml` (`values/` = en default, `values-ru/`) |
| Chat with the developer (this session), review summaries, plans | **Russian** |

Rules that follow from this:

- Never write Russian in `.kt`, `.xml` values other than `res/values-ru/`, or in commit messages.
- Never hardcode user-visible text in Kotlin. Every displayed string goes through
  `stringResource` / `pluralStringResource`. A string added to `values/strings.xml` without a
  `values-ru/strings.xml` counterpart is a defect (see skill `android-localization`).
- Data-layer enums that carry UI copy must expose `@StringRes` ids, not text.
- Log messages are English (`Log.w(TAG, "No usable step source: ${source.type}")`).
- When you refactor, translate Russian comments to English in the files you touch. Do not
  mass-rewrite unrelated files in the same commit; keep diffs reviewable.
- If a Russian comment contains a real reason for a decision, move it to a KDoc in English and,
  when it explains a trade-off, add an ADR in `docs/adr/`.

---

## 3. Build, test, run

```bash
# one-time
echo "sdk.dir=$HOME/Android/Sdk" > local.properties     # never commit

./gradlew :app:assembleDebug
./gradlew testDebugUnitTest :core:model:test   # all Android modules + pure JVM model module
./gradlew lintDebug                           # every Android module
./gradlew detekt
./gradlew spotlessCheck
./gradlew :app:assembleRelease         # needs keystore.properties, see below
./gradlew :app:bundleRelease
tools/make_release.sh <versionName>    # version bump + gates + signed APK/AAB + dist/, see docs/RELEASING.md
```

Environment facts for this machine:

- JDK 17 is required for compilation and tests. The project pins the toolchain to 17
  (`kotlin { jvmToolchain(17) }`) in every module; the Gradle 9.9.4 daemon runs on JDK 27, and
  `~/.gradle/gradle.properties` points `org.gradle.java.installations.paths` at the local JDK 17
  (machine-specific, never committed). Task **R0.1** is done; do not reintroduce per-command
  workarounds in scripts.
- `local.properties` and `keystore.properties` are local-only. `release.keystore` exists in the
  working copy but is git-ignored; never commit keystores or passwords and never print them.
- Emulator: published AVD images have no `TYPE_STEP_COUNTER`, so the app falls back to the
  accelerometer. Feed synthetic walking with `python3 tools/feed_walk.py`; debug builds also
  expose `+500` / `+2 000` buttons on the Today screen.
- `run-pc.sh` runs a headless emulator + scrcpy (Wayland/Qt workaround for niri);
  `run-emulator.sh` opens the regular emulator window. Both resolve the SDK from `sdk.dir` in
  `local.properties`, then `ANDROID_HOME`, then `~/Android/Sdk` (`tools/android-env.sh`) — do not
  add `ANDROID_HOME=...` workarounds to commands or scripts.

Never claim a build or test passed without running it. If it cannot run (missing SDK, JDK,
network), say so explicitly and state what you verified instead.

---

## 4. Non-negotiable engineering rules

These exist because they are current defects in this codebase. Each maps to a finding in
`docs/AUDIT.md`.

### Architecture
1. Respect layering `ui → domain/use case → repository → data source`. A composable never
   touches `Context`, `SensorManager`, `SharedPreferences` or `PackageManager` (A2).
2. No service locator. Do not add fields to `StopokhodApplication` for new dependencies; new
   dependencies are injected (Hilt) or passed via constructor (A1, A11).
3. No business math in composables or in ViewModels. Distance, calories, progress, report
   aggregation live in use cases/domain classes and are unit-tested (A4, A5).
4. One `UiState` per screen, built with `combine`; screens render state and emit events. No
   screen reads five unrelated `StateFlow`s (A4).
5. Domain models use real types: `LocalDate`, value classes (`Sensitivity`, `Goal`), not
   `String` dates and not `Int` + `coerceIn` scattered across layers (A9, L3).
6. `Clock` is injected; never call `LocalDate.now()` / `System.currentTimeMillis()` inside
   domain or repository code (A9).
7. Navigation is type-safe (kotlinx.serialization routes), not string constants (A7).

### Kotlin
8. No `lateinit` in `Application`/`Service`/`Activity`; use constructor injection, `lazy`, or
   nullable with explicit handling (L1).
9. No silent `runCatching { }` — either return `Result` and handle it, or catch, log in English
   with context, and surface the failure (L2).
10. No `!!`. No `GlobalScope`. No `Thread.sleep` in coroutines.
11. Coroutines are structured: `viewModelScope` / injected scope; `Flow` for streams,
    `StateFlow` for state, `flowOn` for I/O, `stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)`.
12. No magic numbers: thresholds, ranges and defaults are named constants or a single
    `SettingsSpec`-like source of truth shared by UI and repository (L3, L4).
13. Debug-only code (fake steps, demo panels) lives in `src/debug/`, never in `src/main/` (L10).

### Threading and I/O
14. Nothing blocking on the main thread: no `SharedPreferences` writes per sensor sample, no
    disk IO, no `PackageManager` calls in `Application.onCreate` (O1–O3).
15. Sensor callbacks are handled on a dedicated `HandlerThread`, not on the main looper (O1).
16. Shared mutable formatters/parsers are not used across threads (`NumberFormat` is not
    thread-safe) (O5).

### Resources and UX
17. Every user-visible string, quantity, date and number is formatted through resources and
    locale-aware formatters (P0-8, B7).
18. Every user-facing state has a visible representation: permission denied, tracking off,
    no sensor, error. Silence is a defect (P0-7, A8).
19. New UI is accessible (`contentDescription`/`semantics`, ≥48dp targets, TalkBack order,
    font-scale safe) and works in light/dark and RTL.
20. No new screen ships without at least one `@Preview` and a state test.

### Build and quality
21. New dependencies go into `gradle/libs.versions.toml`; no hardcoded versions in
    `build.gradle.kts`. Run the dependency check before adding a library (license, size,
    maintained, KMP/AndroidX preferred).
22. Release build must have R8 + resource shrinking enabled and must build as AAB (O12, P0-2).
23. Any new logic ships with unit tests; any bug fix ships with a regression test.
24. Both languages must build: `lint` treats `HardcodedText` and `MissingTranslation` as errors.
25. Do not commit build outputs, APKs, keystores, screenshots dumps or `dist/` artifacts.
26. Dependency downloads must survive repository rate limits: keep the Gradle HTTP
    retry/backoff settings in `gradle.properties` (`systemProp.org.gradle.internal.repository.max.tentatives`
    and `.initial.backoff`) and the Maven Central mirror fallback in `settings.gradle.kts`. Maven
    Central rate-limits shared GitHub Actions runners with HTTP 429; never hide it with
    `continue-on-error`, a workflow-level retry loop, or a blind "re-run failed jobs" — fix the
    resolution path and prove the gates pass.
27. Payloads sent to third-party APIs with hard limits (Telegram photo caption ≤ 1024 characters,
    release notes, store metadata) are rendered, validated and trimmed by the generator script
    (`tools/telegram/render.py` for Telegram), never by hand or by the workflow. The generator must
    own the limit, fail loudly when content cannot fit, ship with tests
    (`tools/telegram/test_render.py`), and CI must validate the output before publishing a release.

---

## 5. Definition of Done (per change)

- [ ] Code, comments, commits in English; UI strings present in `values/` and `values-ru/`.
- [ ] No new findings from §4 violated; if a rule had to be bent, say so explicitly in the summary.
- [ ] `./gradlew testDebugUnitTest :core:model:test lintDebug detekt spotlessCheck` green (or the reason it could not run is stated).
- [ ] Behaviour verified on the emulator for anything touching sensors, service, permissions,
      notifications or icon switching.
- [ ] `docs/` updated when architecture, data format or user-visible behaviour changed.
- [ ] For release-notes, Telegram or CI-workflow changes: `python3 tools/telegram/test_render.py` green.
- [ ] Summary to the developer in Russian: what changed, why, how verified, risks.

---

## 6. Skills available in this repo

Project skills live in `.pi/skills/`. Load the relevant one with `/skill:<name>` when a task
matches. Do not re-derive these rules from scratch.

| Skill | Use when |
|---|---|
| `android-architecture` | Adding features, moving files between layers, introducing DI/Hilt, modules, ViewModel/UiState, navigation |
| `kotlin-idioms` | Writing/reviewing Kotlin: value classes, sealed states, `Result`, coroutines/Flow, naming, nullability |
| `android-compose-ui` | Any Composable work: state hoisting, stability, LazyColumn, theming, insets, accessibility, previews |
| `android-sensors-and-background` | `SensorManager`, foreground service, boot receiver, notifications, permissions, battery/Doze |
| `android-persistence-and-time` | Room/DataStore, migrations, day rollover, `Clock`, time zones, export/reset, backups |
| `android-localization` | Any user-visible text, plurals, dates/numbers, ru/en parity, locale config |
| `android-testing` | Unit/Robolectric/Compose UI tests, fakes, Turbine, screenshot and macrobenchmark setup |
| `android-release-quality` | Gradle config, R8/AAB, signing, CI, lint/detekt/ktlint, Play requirements, crash reporting |

---

## 7. Working protocol

1. **Read first.** Before changing a subsystem, read the files you will touch, the matching
   section of `docs/AUDIT.md`, and the relevant skill. Do not guess APIs.
2. **Plan, then code.** For anything larger than a single file, state a short plan in Russian
   and get confirmation. Keep one task = one reviewable change.
3. **Small diffs.** Refactor and behaviour change in separate commits. Do not mix formatting
   sweeps with logic changes.
4. **Verify.** Run the commands, report real output. If a test fails, fix the cause, not the test.
5. **Report in Russian**, referencing file paths and line numbers. Be concise, no filler,
   no "I hope this helps".

### Things that will bite you in this repo

- **Day rollover is event-driven today** (`StepRepository.applyUpdate`). Any change touching
  "today" must handle the case "no sensor events after midnight" (P0-3).
- **Sensor availability ≠ permission.** `getDefaultSensor` returns a sensor even when
  `ACTIVITY_RECOGNITION` is not granted; events then silently never arrive (B2).
- **Health FGS** on API 34+ requires `FOREGROUND_SERVICE_HEALTH` + a granted health permission.
  Starting it from `BOOT_COMPLETED` must check permission and log failures (P0-6, B3).
- **Icon switching** uses `activity-alias` + `PackageManager.setComponentEnabledSetting`; exactly
  one alias must stay enabled, and the operation must not run on every cold start (A11).
- **History storage** is a packed string in `SharedPreferences` with a 90-day cap; parse
  failures are currently swallowed. Do not extend that format — migrate to Room.
- **Emulator has no step counter**; a "0 steps" report on the emulator is expected, not a bug.
- **Gradle daemon must run on JDK 17**; a JDK 17 must be configured once in
  `~/.gradle/gradle.properties` (`org.gradle.java.home`) or via `JAVA_HOME`.
- **Maven Central answers HTTP 429 on GitHub Actions.** Retry/backoff lives in
  `gradle.properties` and Google's Maven Central mirror is a fallback repository in
  `settings.gradle.kts`; keep both. A 429 in a red CI log is not "just rerun the job".
- **Telegram photo captions are capped at 1024 characters.** `tools/telegram/render.py` trims
  `docs/play/release-notes-ru.md` on bullet boundaries and appends the full CHANGELOG link; run
  `python3 tools/telegram/test_render.py` after editing release notes, the Telegram template or
  the renderer.

---

## 8. Reference

- `docs/AUDIT.md` — findings (P0/A/L/O/B ids used above).
- `docs/REFACTOR_PLAN.md` — phased backlog, tasks `R0.1` … , traceability matrix, acceptance criteria.
- `docs/RELEASING.md` — release pipeline, GitHub Actions signing secrets and the in-app update check.
- `README.md` — product description (English, default); `README.ru.md` — the same in Russian, with links to the Russian planning docs.
- `tools/` — icon generation (`make_icons.py`, `install_icons.py`) and synthetic walking (`feed_walk.py`).
