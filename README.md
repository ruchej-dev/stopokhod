# Stopokhod — step tracker for Android (Jetpack Compose)

**Language:** English · [Русский](README.ru.md)

Step tracker app: today's steps, distance, calories, goal, multi-day report,
profile with editable body parameters, app settings and an Info screen. It detects
what the phone can do and picks the step source by itself: hardware counter → step
detector → accelerometer. The launcher icon can be changed right from the settings,
and the foreground notification uses the turtle-head silhouette in the status bar.

- **Name:** Stopokhod / Стопоход
- **applicationId:** `com.stopokhod.app`
- **minSdk 26, targetSdk 36**
- **Install:** [GitHub Releases](https://github.com/ruchej-dev/stopokhod/releases) · [F-Droid repository](https://ruchej-dev.github.io/stopokhod-fdroid/) — add `https://ruchej-dev.github.io/stopokhod-fdroid/fdroid/repo` with SHA-256 fingerprint `CBA0D532D307D3354AAD2907AF3883EA16490626FFE453F4EFDF9E3B14C4DA64`
- **Support the project:** [pay.cloudtips.ru/p/3f1bbf53](https://pay.cloudtips.ru/p/3f1bbf53) (free, no ads; the only network request is the optional GitHub update check)

| Today | Report | Profile |
|---|---|---|
| ![](docs/screenshot-today.png) | ![](docs/screenshot-report.png) | ![](docs/screenshot-profile.png) |
| **Workout** | **Settings** | **Data deletion & trash** |
| ![](docs/screenshot-workout.png) | ![](docs/screenshot-settings.png) | ![](docs/screenshot-data.png) |

> **Status:** prototype → product. Planning documents are written in Russian:
> [`docs/AUDIT.md`](docs/AUDIT.md) — current-state audit,
> [`docs/REFACTOR_PLAN.md`](docs/REFACTOR_PLAN.md) — step-by-step refactor plan.
> They describe the planned bilingual UI (English + Russian), Room/DataStore
> instead of SharedPreferences, modular architecture, CI and tests.
>
> Full Russian version of this document: [`README.ru.md`](README.ru.md).

## Screens

- **Today** — progress ring towards the goal, steps, distance, calories, the
  real tracking state with Start/Stop control, and the active step source with
  its explanation.
- **Report** — 7-day totals (sum, average, best day), a bar chart for the week
  with calendar-style vertical dividers, a 30-day calendar heatmap colored by goal
  progress, a top-3 days rating with gold / silver / bronze turtle-head medals and
  the day's calories, and the last 30 days as a list with bars.
- **Workout** — a separate session in one of two modes: **Free** (distance estimated from
  steps) or **Laps** (distance from completed laps of a manually entered lap length,
  default 400 m, with an optional lap goal; the app counts laps automatically and a manual
  Lap button is always available). Shows time, steps, distance, speed (km/h and m/min),
  cadence (steps/min), a distance/speed chart and a saved history with per-session details.
  In Laps mode **Measure lap length (GPS)** measures the real circle with pause/resume and
  applies the measured value as the corrected lap length. Sensors run only while a session is
  active and are released on finish. Before starting you can turn on **Record route (GPS)** (optional,
  needs location permission) and, for a free workout, **Use GPS for distance and speed**;
  the saved session gets a **Show route** button that opens the recorded polyline on a map.
  The map provider (OpenStreetMap, OpenTopoMap, CARTO Light/Dark, Google Maps; CARTO and
  Google use your own API key entered in Settings → Map) and the route point frequency
  (economical/normal/detailed) are selected in Settings. The route screen can share links,
  copy them, open the route in Google Maps or Yandex Maps, and save it as a named GPX file.
  The Workout tab shows the last 20 sessions and **Whole history** opens a month calendar with
  only the days that have workouts. Sessions can be renamed (⋮ → Rename), distances switch
  between km and m, deleting moves a session to the **trash** (restorable for 1–7 days in
  Settings → Delete data), and swiping in session details moves between sessions while the
  header stays fixed. The selected plan (kind, lap length, auto laps, goal, route and GPS
  switches) is remembered between launches.
- **Profile** — editable personal parameters: daily step goal, step length, weight
  and sensitivity, set with sliders and saved immediately. Next to the step length slider there
  is a button that opens **step length calibration** (walk a known distance, repeat 2+ rounds,
  save the median or reset to the default).
- **Info** (ⓘ icon in the header next to the gear) — how steps are counted, phone
  capabilities (which sensors exist), the app version and a GitHub update check.
- **Settings** (gear icon in the header) — UI language (English / Русский), app icon
  choice, distance units (km/m), map and route providers, Health Connect, local diagnostics
  and **Data**: CSV / JSON / GPX export, CSV import, and **Delete data** (storage summary,
  cleanup by period, trash, retention 1–7 days and full reset).
- **Home-screen widgets** — a square 2×2 tile with a full-size progress ring and today's
  steps, goal and percent on a translucent inner disc, plus a compact 2×1 tile with a large
  step count and a small percent on a slightly translucent plate; the area outside stays
  transparent, a tap opens the app and colors follow the light/dark theme.

## Icon and how it is selected

A turtle wearing a sports headband, 4 variants (SVG + PNG, foreground/background
layers are separate):

| `warm` (default) | `badge` | `chibi` | `head` |
|---|---|---|---|
| ![](docs/icons/01-warm_96.png) | ![](docs/icons/02-badge_96.png) | ![](docs/icons/04-chibi_96.png) | ![](docs/icons/05-head_96.png) |

Switching happens in **Settings → App icon**. How it works:

1. the manifest declares 4 `activity-alias` entries with different icons
   (`LauncherWarm`, `LauncherBadge`, `LauncherChibi`, `LauncherHead`), each with
   the same `MAIN/LAUNCHER` filter, exactly one of them enabled at a time;
2. `AppIconManager` enables the selected alias and disables the others via
   `PackageManager.setComponentEnabledSetting(..., DONT_KILL_APP)`;
3. the choice is stored in a Proto DataStore file, and on start the app reconciles the
   aliases with the stored value (the state is reset after an update/reinstall).

The launcher picks up the new icon with a delay; sometimes the shortcut has to be
dragged onto the home screen again — that is an Android limitation, not an app
bug.

Icon sources: `docs/icons/*.svg`, generator — `tools/make_icons.py`,
resource layout — `tools/install_icons.py`.

The generator scales the foreground by its **silhouette**, not by its bounding box, so
every drawn pixel stays inside the adaptive-icon safe circle (66 dp of 108 dp) and the
launcher mask cannot cut the turtle. The `-circle` / `-squircle` previews and the icon
previews in Settings show exactly what the launcher shows (the central 72 dp).

## Workout and calibration

The **Workout** tab records a bounded session separately from the all-day counter:
steps, speed (km/h and m/min) and cadence (steps/min) are derived from step timestamps
over a sliding window, and the session kind decides where distance comes from:

- **Free** — no lap length: distance is `steps × step length`, laps (if any) are manual
  splits only.
- **Laps** — the user enters the lap length in meters (default 400 m) and an optional lap
  goal. The app closes a lap automatically once the estimated distance reaches the lap
  length (so the phone counts laps by itself) and snaps the lap distance to the exact lap
  length; a manual Lap button corrects a lap at any time. A lap's average speed is
  `lap length / lap time`, independent of step-length calibration; total distance is
  `completed laps × lap length` plus the estimated partial lap.
- **Lap measurement (GPS)** — if the real circle is shorter or longer than the entered
  length, **Measure lap length (GPS)** walks one lap and shows the live distance and active
  time. **Pause** suspends the measurement without finishing it (movement during a pause is
  excluded from both distance and time); **Resume** continues the same measurement. The
  result can be applied as the corrected lap length, which is rounded to meters, stored in
  settings and pre-filled into future Laps workouts. Pausing a workout also closes the route
  segment so movement during the pause is never counted or corrected as a jump.

Optional route recording (off by default) stores GPS points only while the route switch is on
and the workout is running; points stay in Room (`workout_track_point`). The route map is
opened from the session details, uses free tile providers chosen in **Settings → Map** (tiles
are cached; without internet the route is drawn without a basemap) and shows the provider
attribution. The **Settings → Route recording** option controls how often points are written
(coarser saves battery, finer gives a smoother line). In a Free workout the GPS distance/speed
switch replaces step-based estimates with GPS; Laps mode always keeps exact lap distance and
speed. Help on all of this is in the Info screen.

Recorded GPS routes are filtered for inaccurate or impossible points and smoothed with a
Kalman/RTS corrector (enabled by default, switchable in Settings → Map); the smoothed line is
used for display, GPS distance/speed and charts, while the raw points are preserved and both
are included in JSON export.

Finished sessions are stored in Room with kind, lap length, goal, laps, chart samples, an
optional name and, when recorded, route points, and are shown in history. The foreground
service unregisters the sensors as soon as the session is paused or finished. Free-workout
distance and instantaneous speed are step-based estimates unless the GPS switch is on; lap
measurement uses GPS only and is not saved to history.

**Step length calibration** asks the user to enter a known distance in meters, walks and
counts steps, and derives `step length = distance / steps`. At least two rounds are
required; the median is saved into the existing step length setting and the spread
between rounds is shown. **Reset to default** returns the step length to 75 cm, the value
used before calibration existed.

## How the step source is chosen

`DeviceCapabilities` queries `SensorManager` and shows the sensor list in **Info**.
Then `StepCounterService` takes the best available one:

| Priority | Sensor | How it counts |
|---|---|---|
| 1 | `TYPE_STEP_COUNTER` | cumulative value → increments are computed |
| 2 | `TYPE_STEP_DETECTOR` | one event per step |
| 3 | `TYPE_ACCELEROMETER` | `AccelerometerStepDetector`: gravity filter + peak with hysteresis |
| — | nothing available | a warning is shown |

Significant-motion, gyroscope and heart-rate sensors are detected and displayed,
but are not used yet (stated honestly in Info).

Counting can be stopped from the Today screen or from the notification action
and started again later; the pause choice is stored in settings and respected
after a reboot or app restart.

## Sensitivity

A single setting (1..100) that takes effect immediately, without a restart:

| Value | Max counter increment | Accelerometer threshold | Min step interval |
|---|---|---|---|
| 1 | 248 steps | 2.38 m/s² | 517 ms |
| 50 (default) | 2 600 steps | 1.60 m/s² | 370 ms |
| 100 | 5 000 steps | 0.80 m/s² | 220 ms |

The formulas live in `data/Sensitivity.kt` and are covered by tests.

## How a day is counted

`Sensor.TYPE_STEP_COUNTER` is cumulative since boot, therefore:

1. `delta = raw - lastRaw`, `today += delta`;
2. the very first step event is never counted as steps (only `lastRaw` is stored);
3. `raw < lastRaw` → the device rebooted, counting starts from zero;
4. the date changed → yesterday's total is written to history (Room, 365 days),
   `today = 0`;
5. an increment larger than the sensitivity limit is ignored (sensor garbage).

The arithmetic is extracted into pure `data/StepCounter.kt` (no Android) and
covered by tests.

## Project structure

```
app/                               # composition root: Hilt, navigation, permissions, launcher icons,
                                   #   Glance home-screen widget (widget/)
├── MainActivity.kt, MainScreen.kt # splash, type-safe NavHost, bottom navigation
└── res/                           # app-level strings, backup rules, icon aliases

core/
├── model/                         # pure Kotlin domain: StepDay, StepCounter, value classes,
│                                  #   CalculateMetrics, BuildReport, AppLanguage, Clock
├── data/                          # Room history, Proto DataStore settings, repositories,
│                                  #   DataManagement (CSV export / delete all), diagnostics,
│                                  #   AppLanguageGateway and the GitHub update checker
├── sensor/                        # SensorGateway, DeviceCapabilities, step source strategies
├── tracking/                      # foreground service, notification, day-change/boot receivers
├── workout/                       # workout/calibration foreground service, state store, controller
└── designsystem/                  # Material 3 theme, shared components and formatters

feature/
├── today/                         # Today screen, ViewModel, UiState
├── report/                        # Report screen, ViewModel, UiState, weekly chart
├── workout/                       # Workout tab, live session, chart, history, route map
├── profile/                       # Profile screen: editable parameters, step length calibration
├── settings/                      # Settings screen: language, icon, data, diagnostics
└── info/                          # Info screen: how it works, capabilities, about/update check

baselineprofile/                   # Baseline Profile generator
benchmark/                         # Macrobenchmark startup/report + budgets.json

tools/
├── make_release.sh                # local release pipeline (version, gates, APK/AAB, dist/)
├── changelog_section.py           # extracts a CHANGELOG section for release notes
├── android-env.sh                 # shared SDK lookup for the run scripts
├── make_icons.py                  # draws icon variants (SVG → PNG)
├── install_icons.py               # lays icons out into app res/ (5 densities)
├── make_social_preview.py         # docs/social-preview.png for GitHub
├── check_benchmark_budget.py      # CI budget gate
├── ci-emulator-smoke.sh           # CI emulator smoke test
└── feed_walk.py                   # synthetic "walking" into the emulator
```

See [`docs/RELEASING.md`](docs/RELEASING.md) for the release process, the tag-driven
GitHub Actions **Release** workflow and the self-hosted F-Droid repository.

## Build and tests

```bash
echo "sdk.dir=/path/to/Android/Sdk" > local.properties
./gradlew assembleDebug        # debug build
./gradlew assembleRelease      # signed release
./gradlew testDebugUnitTest :core:model:test    # JVM/Robolectric/Compose tests
tools/make_release.sh 1.2.0    # version bump + gates + signed APK/AAB + dist artifacts
```

JDK 17 is required. The project pins the toolchain for compilation and tests
(`jvmToolchain(17)`), but the Gradle daemon itself must also run on a supported
JDK: Gradle 8.7 does not start on JDK 27. Point it at JDK 17 once in
`~/.gradle/gradle.properties`:

```
org.gradle.java.home=/path/to/jdk-17
```

or run `JAVA_HOME=/path/to/jdk-17 ./gradlew ...`. The path is machine-specific
and is not committed.

## For developers and agents

- [`AGENTS.md`](AGENTS.md) — repository working contract (in English): code
  language (English), dialogue language with the developer (Russian), mandatory
  rules, Definition of Done, pitfalls.
- `.pi/skills/` — agent skills: `android-architecture`, `kotlin-idioms`,
  `android-compose-ui`, `android-sensors-and-background`,
  `android-persistence-and-time`, `android-localization`, `android-testing`,
  `android-release-quality`. Loaded with `/skill:<name>`.
- [`docs/AUDIT.md`](docs/AUDIT.md) — findings with IDs (P0-*, A*, L*, O*, B*), Russian.
- [`docs/REFACTOR_PLAN.md`](docs/REFACTOR_PLAN.md) — phases R0–R5, tasks,
  acceptance criteria, finding traceability, Russian.
- [`docs/RELEASING.md`](docs/RELEASING.md) — release pipeline, signing secrets, update check.
- [`docs/play/`](docs/play/README.md) — Play Store submission package (English/Russian).

Ready-made builds (project folder: `stopokhod/`):

| File | Size | Signing |
|---|---|---|
| `dist/stopokhod-1.2.0-release.aab` | 4.9 MB | release keystore (for Play) |
| `dist/stopokhod-1.2.0-release.apk` | 2.4 MB | release keystore (sideload) |

Signing is configured through `keystore.properties` (not committed, ignored by
`.gitignore`):

```
storeFile=release.keystore
storePassword=…
keyAlias=stopokhod
keyPassword=…
```

`release.keystore` and `keystore.properties` **must be kept**: with a different
key, updating an already installed app (and publishing to Play) is impossible.

Requirements: JDK 17 (toolchain for compilation/tests; the Gradle daemon may run
on JDK 17–27), Android SDK Platform 37.2 and Build-Tools 37.0.0. Kotlin 2.5,
AGP 9.5, Gradle 9.9.4 (wrapper included, checksum pinned), Compose BOM 2026.12,
Navigation Compose 2.10. `compileSdk 37` (minor 2), `targetSdk 36`, `minSdk 26`.

## Trying it on a PC

```bash
./run-pc.sh          # headless emulator + scrcpy window, installs and opens the app
./run-emulator.sh    # regular emulator window
```

Both scripts take the SDK path from `sdk.dir` in `local.properties` (falling back to
`$ANDROID_HOME` and `~/Android/Sdk`), so no environment variable is needed. `run-pc.sh` also
shrinks the virtual screen for the scrcpy window; `run-emulator.sh` resets it back.

Why: the emulator's Qt window falls apart under tiling Wayland compositors
(verified on **niri**) — the side panel drifts into a separate column. So the
emulator runs headless and scrcpy shows the picture. On niri it is handy to make
the scrcpy window floating:

```kdl
window-rule {
    match app-id=r#"^scrcpy$"#
    open-floating true
    default-floating-position x=40 y=40 relative-to="top-right"
}
```

### If the emulator shows 0 steps

Emulator images do not publish `TYPE_STEP_COUNTER`, but they do have an
accelerometer — the app switches to acceleration-based counting automatically.
Real steps can be fed synthetically through the emulator console:

```bash
python3 tools/feed_walk.py          # 12 s of "walking" ≈ 24 steps
```

The debug build has a "Demo mode" card on the Today screen with `+500` /
`+2 000` buttons — those steps go through the same path as real ones. It is
absent in release.

## Verified

- `./gradlew assembleDebug` — passes;
- `./gradlew testDebugUnitTest` — 311/311 unit, Robolectric and Compose UI tests
  (counting, storage, tracking, ViewModels, screens, screenshots);
- run on an Android 14 emulator (x86_64): navigation across the three tabs,
  settings behind the gear icon, sensor detection (`Accelerometer — yes`, no
  step counter);
- end-to-end source check: 12 s of synthetic walking (2 steps/s) → 24 steps;
- sensitivity: at 50 and amplitude 1.5 m/s² — 0 steps (threshold 1.6), at 100 —
  steps are counted (threshold 0.8);
- icon switching: selected "Portrait" → `resolve-activity` returned
  `com.stopokhod.app/.ui.LauncherHead`, the new icon appeared on the home screen;
  switched back to "Warm" → `LauncherWarm`, the icon changed back;
- 1.2.0 on the Android 14 emulator: Info → About shows the installed version; the
  user-triggered GitHub update check performs the HTTPS request and shows a clear error when no
  public release is available yet, with no crash;
- 1.1.0 on the Android 14 emulator: upgrade from 1.0.0 kept the 2000-step history and
  settings; CSV export wrote `date,steps` with the real row through the system document
  picker; "Delete all data" emptied Room/meta, reset settings and removed the crash report;
  the minified release build starts, keeps the foreground service and notification running
  and contains no debug strings; the only network permission is used for the explicit
  GitHub update check.

## Limitations

- Steps taken **before the app starts counting on a new day** are not recovered
  (the UI says so; full data would require Health Connect).
- Acceleration-based counting is approximate: riding in transport may produce
  false steps; the sensitivity setting mitigates it.
- Aggressive battery savers / Doze on some phones may pause background counting;
  Info shows a hint about allowing the app to run in the background.
- History lives in Room (`steps_day`), 365 days; the old `step_store.xml` is read
  once on upgrade and is removed by "Delete all data". Settings live in a Proto
  DataStore file; `settings.xml` is imported and deleted on the first start after
  the update.
- Android cloud backup and device-to-device transfer cover only the step database
  and the settings file; crash reports and legacy preferences are excluded.
- The update check relies on public GitHub Releases in `ruchej-dev/stopokhod`; it only
  runs when you tap **Check for updates** in **Info → About**.
- Free-workout distance and speed are estimated from steps and the (calibrated) step length
  unless the GPS switch is enabled; Laps mode distance/speed are exact from laps and time.
  Route recording is optional and uses GPS; the route map needs internet for map tiles
  (otherwise the line is drawn without a basemap).

## Privacy

Stopokhod is local-first: there is no account, no server of its own and no
telemetry. Step history stays in Room, settings in Proto DataStore, and the only
diagnostic artifact is an optional local crash report. The app declares
`INTERNET` solely for the optional update check in **Info → About**: one
HTTPS request to the public GitHub Releases API when you tap the button. No
steps, settings or identifiers are sent; like any web request, GitHub sees the
device IP.

- **Crash reports** are stored on the device only (class names, stack frames,
  app version, time, `app`/`service` label). Exception messages, step counts,
  settings and personal data are never included. Reporting is on by default and
  can be turned off in **Settings → Diagnostics**, which also deletes the saved
  report.
- **Analytics** is off by default and opt-in only; there is no analytics backend.
  When enabled it records four coarse local event names without payloads.
- **Export and deletion** live in **Settings → Data**: export the step history as CSV, the
  complete bundle (settings, steps, workouts with laps, samples and raw/corrected routes) as
  versioned JSON ([`docs/PROTOCOL.md`](docs/PROTOCOL.md)), or all routes as GPX through the
  system document picker. Workout deletion is a soft delete into the trash (1–7 days), and
  **Delete data** offers a storage summary, cleanup by year/month/“older than N years” and a
  full reset (history, workouts, trash, settings, launcher icon, diagnostics and legacy files)
  after confirmation; nothing is deleted silently.
- **Update check** lives in **Info → About** and runs only when you tap it; see
  [`docs/RELEASING.md`](docs/RELEASING.md).

Full notes: [`docs/PRIVACY.md`](docs/PRIVACY.md), Play submission package:
[`docs/play/`](docs/play/README.md), changes: [`CHANGELOG.md`](CHANGELOG.md).

## Support the project

Stopokhod is a free app with no ads, no telemetry and no third-party
analytics. Nothing is sold and
nothing is locked: every feature is available to everyone. If the project is
useful and you want to help it grow, you can send any amount:

**Support link:** [pay.cloudtips.ru/p/3f1bbf53](https://pay.cloudtips.ru/p/3f1bbf53)

The money goes towards current devices and Android versions for testing, paid
services (builds, distribution hosting) and the time needed to keep the app
working. Support does not unlock anything special and is not required: bugs and
feature requests are welcome via Issues regardless of donations.

## License

Stopokhod is proprietary, source-available software distributed under the
[`Stopokhod Non-Commercial License 1.1`](LICENSE). Personal, non-commercial use
is permitted. Unmodified copies may be redistributed free of charge as long as
all copyright, license and attribution notices, the author's name, source and
support links, application name, package name, application ID and icon remain
unchanged and visible. Commercial use, modification, renaming, rebranding,
adding advertising or paid features, and distribution of modified versions are
prohibited without the prior written permission of the copyright holder.
Attribution notices are in [`NOTICE`](NOTICE).

Copyright 2026 Alexander Grigoryevich Vinogradov. All rights reserved.
