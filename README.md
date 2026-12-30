# Stopokhod — step tracker, workouts and GPS routes for Android

**Language:** English · [Русский](README.ru.md)

Stopokhod is a free, local-first step tracker for Android 8.0+: today's steps, distance,
calories, 7- and 30-day reports, home-screen widgets and full GPS workouts. No ads,
subscriptions, accounts or telemetry: every feature is available right away and your data stays
on your device.

## What makes it different

- **Workouts, not just a counter**: Free and Laps modes, exact lap distance and speed, a manual
  Lap button and automatic lap counting, optional lap goals.
- **GPS lap measurement**: walk one real lap and apply the measured length — it is remembered
  for future Laps workouts.
- **Route recording and map**: optional raw track recording, live route during an active
  workout, OpenStreetMap, OpenTopoMap, CARTO and Google Maps providers, Kalman/RTS filtering
  and smoothing with an Original toggle, lap colors/legend on the map, GPX and KML export,
  links for Google and Yandex Maps.
- **Manual step correction** on Today and in the details of any Report day, step-length
  calibration on a known distance and a sensitivity setting in Settings → Step counting.
- **Motivation**: a streak of goal days, a top-3 days rating with medals, a 30-day heatmap
  calendar and 2×2 / 2×1 widgets.
- **Optional Health Connect**: import 30 days of steps and export your own steps; off by
  default.
- **Control over your data**: one Export data form (period + checkboxes, JSON), JSON backup
  import with preview, route GPX/KML export, workout trash with 1–7 day recovery, cleanup by
  period and a full reset.
- **Privacy and no paid tiers**: no accounts, cloud, ads, paid features or third-party SDKs;
  the network is used only when you ask for it.
- **Four launcher icons**, English and Russian, light and dark themes, large font support.

- **Name:** Stopokhod / Стопоход
- **applicationId:** `com.stopokhod.app`
- **minSdk 26 (Android 8.0), targetSdk 36**
- **Install:** [RuStore](https://www.rustore.ru/catalog/app/com.stopokhod.app) ·
  [GitHub Releases](https://github.com/ruchej-dev/stopokhod/releases) ·
  [F-Droid repository](https://ruchej-dev.github.io/stopokhod-fdroid/) — add
  `https://ruchej-dev.github.io/stopokhod-fdroid/fdroid/repo` with SHA-256 fingerprint
  `CBA0D532D307D3354AAD2907AF3883EA16490626FFE453F4EFDF9E3B14C4DA64`
- **Support the project:** [pay.cloudtips.ru/p/3f1bbf53](https://pay.cloudtips.ru/p/3f1bbf53)
  (free, no ads or paid features)

| Today | Report | Profile |
|---|---|---|
| ![](docs/screenshot-today.png) | ![](docs/screenshot-report.png) | ![](docs/screenshot-profile.png) |
| **Workout** | **Settings** | **Data deletion & trash** |
| ![](docs/screenshot-workout.png) | ![](docs/screenshot-settings.png) | ![](docs/screenshot-data.png) |

## Screens and features

- **Today** — progress ring towards the daily goal (tap opens Profile to change it), steps,
  distance, calories, a "Goal reached!" state and the goal-day streak. Today's steps can be
  edited manually if the phone undercounted. Shows the real tracking state with Start/Stop, the
  active step source card and clear states for a missing permission or sensor. If the hidden
  step debug recording is enabled, a warning explains that steps are not being counted.
- **Report** — 7-day totals (sum, average, best day), a weekly bar chart with the daily goal
  line, a 30-day calendar heatmap colored by goal progress, a top-3 days rating with gold /
  silver / bronze turtle-head medals and calories, the last 30 days as a list with bars and a
  "show days with 0 steps" toggle. Any day opens its details, where steps can be edited
  manually.
- **Workout** — a separate session in one of two modes: **Free** (distance estimated from
  steps) or **Laps** (distance from completed laps of a manually entered lap length, default
  400 m, with an optional lap goal; the app counts laps automatically and a manual Lap button
  is always available). Shows time, steps, distance, speed (km/h and m/min), cadence
  (steps/min) and distance/speed charts (tap or drag horizontally for a point readout, −/+
  zoom the time axis down to a five-minute window). In Laps mode **Measure lap length (GPS)**
  measures the real circle with pause/resume and applies the result as the corrected lap length.
  In Free mode manual splits are **Route segments** (button **New route segment**); automatic pauses with dwell time are **Stops**.
  With **Record accelerometer** on (Settings → Workout → Motion and reminders, enabled by
  default) every chart sample stores motion aggregates used to confirm GPS movement, mark GPS
  ghosts, classify the route transport (walking/running, bike, car) and detect automatic stops;
  high-frequency mode samples at 50 Hz instead of 10 Hz. Saved sessions show stops, transport
  type and motion confirmation; reminders suggest a pause after a long rest and warn when motion
  continues without steps. Sensors run only while a session is active and are released on pause
  or finish. Before starting you can
  turn on **Record route (GPS)** (optional, needs precise location permission; approximate
  location is not enough for GPS routes) and, for a free workout,
  **Use GPS for distance and speed**. A saved session has **Show route** with the polyline on a
  map, an original/corrected toggle, share and copy-link actions, opening in Google Maps or
  Yandex Maps, and saving the route as **GPX or KML**. The map provider (OpenStreetMap,
  OpenTopoMap, CARTO Light/Dark, Google Maps; CARTO and Google use your own API key in
  Settings → Map and route) and route point frequency (economical/normal/detailed) are selected
  in Settings. Sessions can be renamed, distances switch between km and m, deleting moves a
  session to the **trash** (restorable for 1–7 days), and swiping in details moves between
  sessions. The tab shows the last 20 sessions and **Whole history** opens a month calendar with
  only the days that have workouts. The selected plan (kind, lap length, auto laps, goal, route
  and GPS switches) is remembered between launches. While a workout is active, **Live route**
  opens the current track without stopping tracking.
- **Profile** — editable personal parameters: daily step goal, step length and weight, set with
  sliders and saved immediately. Next to step length is **step length calibration** (walk a
  known distance, repeat 2+ rounds, save the median or reset to the default). The sensitivity
  slider lives in Settings → Step counting.
- **Info** (ⓘ icon in the header next to the gear) — how steps are counted, phone capabilities
  (which sensors exist), the app version, a GitHub update check and **Support the project**.
- **Settings** (gear icon in the header) — UI language (English / Русский), app icon choice,
  distance units (km/m), step-counting sensitivity, workout motion recording and reminders
  (Settings → Workout), map and route, Health Connect, local diagnostics and **Data**: one
  **Export data** form (all time/date range + checkboxes, JSON),
  **Import data (JSON)** with a preview, and **Delete data** (storage summary, cleanup by
  period, trash with 1–7 day retention and full reset).
- **Block help** — complex blocks (New workout, Profile parameters, Workout motion, Data/Health
  Connect, Map and route correction, Diagnostics) have a quiet tonal help button in the
  top-right corner that opens a full-screen explanation for that block in English or Russian.
- **Health Connect** — a dedicated Settings screen with a button to open system Health Connect
  settings. Sync is off by default and requests only step permissions: import reads daily
  totals for the last 30 days and fills only past days where the app has no steps of its own,
  and export writes the local step history to Health Connect.
- **Home-screen widgets** — a 2×2 tile with a full-size progress ring, steps, goal and percent
  on a translucent inner disc, plus a compact 2×1 tile with a large step count and a small
  percent; the area outside stays transparent, a tap opens the app and colors follow the
  light/dark theme.

## Privacy and network

Stopokhod is local-first: there is no account, server of its own, advertising, subscriptions,
paid features, telemetry or third-party SDKs.

- **Stored on the device**: step history (Room, 365 days), workouts with laps, chart samples,
  names and recorded routes (Room), settings and profile (Proto DataStore), icon choice, cached
  map tiles and an optional last crash report.
- **Network only when you ask for it**: the GitHub update check in **Info → About** (one HTTPS
  request to the GitHub Releases API; GitHub sees the device IP) and map tile downloads when a
  route is opened from the selected tile provider (the provider sees visible tile coordinates
  and your IP, never your route coordinates). Without internet the route is drawn without a
  basemap. There is no background update polling and no data upload.
- **Permissions are requested only when needed**: `ACTIVITY_RECOGNITION` for step sensors,
  `POST_NOTIFICATIONS` for the ongoing notification, location only when route recording or GPS
  distance is enabled, Health Connect only from its dedicated screen. No camera, contacts,
  storage or `QUERY_ALL_PACKAGES` permissions.
- **Crash reports** stay on the device (class names, stack frames, version, time, `app`/
  `service` label; no exception messages, steps or personal data). Reporting is on by default
  and can be turned off in **Settings → Diagnostics**, which also deletes the saved report.
- **Analytics** is off by default and opt-in only; there is no analytics backend. When enabled
  it records four coarse local event names without payloads.
- **Export and deletion** live in **Settings → Data**: one **Export data** form chooses all-time
  or a date range and checkboxes for settings, steps, workouts and routes, then writes the
  versioned JSON bundle ([`docs/PROTOCOL.md`](docs/PROTOCOL.md)); **Import data (JSON)** validates
  such a backup, shows a preview and applies settings, step days and new workouts after
  confirmation. A single route can still be saved as GPX/KML from the map screen. Workout
  deletion is a soft delete into the trash
  (1–7 days); **Delete data** offers a storage summary, cleanup by
  year/month/"older than N years" and a full reset (history, workouts, trash, settings, launcher
  icon, diagnostics, map cache and legacy files) after confirmation. Nothing is deleted
  silently except expired trash entries and the documented 365-day step-history cap.
- **Android cloud backup** and device-to-device transfer cover `stopokhod.db` (steps, workouts
  and recorded routes) and the settings file; crash reports and legacy `SharedPreferences`
  files are excluded.
- **Update check** runs only when you tap **Check for updates** in **Info → About**; see
  [`docs/RELEASING.md`](docs/RELEASING.md).

Full notes: [`docs/PRIVACY.md`](docs/PRIVACY.md), store submission package:
[`docs/play/`](docs/play/README.md), changes: [`CHANGELOG.md`](CHANGELOG.md).

## Limitations

- Steps taken **before the app starts counting on a new day** are not recovered: Android does
  not report them retroactively. You can edit them manually or import past days from Health
  Connect (last 30 days, only days without the app's own data).
- Accelerometer-based counting is approximate: riding in transport may produce false steps; the
  sensitivity setting mitigates it.
- Aggressive battery savers / Doze on some phones may pause background counting; Info shows a
  hint about allowing the app to run in the background.
- Step history is capped at 365 days; workout history is never deleted silently, but can be
  cleaned up explicitly or through trash expiry for deleted entries.
- Free-workout distance and speed are estimated from steps and the (calibrated) step length
  unless the GPS switch is on; Laps mode distance/speed are exact. The route map needs internet
  for tiles (otherwise the line is drawn without a basemap).
- A launcher icon change applies with launcher delay; sometimes the shortcut has to be added to
  the home screen again — an Android limitation.
- The app is not a medical device.

## How it works

### Icon and how it is selected

A turtle wearing a sports headband, 4 variants (SVG + PNG, foreground/background layers are
separate):

| `warm` (default) | `badge` | `chibi` | `head` |
|---|---|---|---|
| ![](docs/icons/01-warm_96.png) | ![](docs/icons/02-badge_96.png) | ![](docs/icons/04-chibi_96.png) | ![](docs/icons/05-head_96.png) |

Switching happens in **Settings → App icon**. The manifest declares 4 `activity-alias` entries
with different icons (`LauncherWarm`, `LauncherBadge`, `LauncherChibi`, `LauncherHead`), exactly
one of them is enabled; `AppIconManager` switches them via
`PackageManager.setComponentEnabledSetting(..., DONT_KILL_APP)`, and the choice is stored in
Proto DataStore and reconciled on start.

Icon sources: `docs/icons/*.svg`, generator — `tools/make_icons.py`, resource layout —
`tools/install_icons.py`. The generator scales the foreground by its **silhouette**, not by its
bounding box, so every drawn pixel stays inside the adaptive-icon safe circle (66 dp of 108 dp),
and previews show exactly what the launcher shows (the central 72 dp).

### Workout and calibration

The **Workout** tab records a bounded session separately from the all-day counter: steps, speed
(km/h and m/min) and cadence (steps/min) are derived from step timestamps over a sliding window,
and the session kind decides where distance comes from:

- **Free** — distance is `steps × step length`, laps (if any) are manual splits only.
- **Laps** — the user enters the lap length in meters (default 400 m) and an optional lap goal.
  The app closes a lap automatically once the estimated distance reaches the lap length and
  snaps the lap distance to the exact lap length; a manual Lap button corrects a lap at any
  time. A lap's average speed is `lap length / lap time`, independent of step-length
  calibration; total distance is `completed laps × lap length` plus the estimated partial lap.
- **Lap measurement (GPS)** — **Measure lap length (GPS)** records one circle and shows distance
  and active time. **Pause** suspends the measurement without finishing it (movement during a
  pause is excluded from both distance and time); **Resume** continues the same measurement. The
  result is rounded to meters, saved in settings and pre-filled into future Laps workouts.
  Pausing a workout also closes the route segment so movement during the pause is never counted
  or corrected as a jump.

Optional route recording (off by default) stores raw GPS points only while the route switch is
on and the workout is running; points stay in Room (`workout_track_point`). While a workout is
active, **Live route** opens the current track on the map without stopping tracking; tiles are
cached and load asynchronously, so a poor connection does not affect recording. Route cards on
the map are colored per lap with a legend that hides/shows individual laps. The route screen lets
you share and copy links, open the route in Google Maps or Yandex Maps and save it as a named
GPX or KML file. The map uses tile providers from **Settings → Map and route** (tiles are
cached; without internet the route is drawn without a basemap) and shows provider attribution.
The **Route recording** setting controls how often points are written (coarser saves battery,
finer gives a smoother line). In a Free workout the GPS distance/speed switch replaces step-based
estimates with GPS; Laps mode always keeps exact lap distance and speed. Help on all of this is
in the Info screen.

Recorded GPS routes are filtered for inaccurate or impossible points and smoothed with a
Kalman/RTS corrector (enabled by default, switchable in Settings → Map and route); the smoothed
line is used for display, GPS distance/speed and charts, while the raw points are preserved and
both are included in JSON export.

Finished sessions are stored in Room with kind, lap length, goal, laps, chart samples, an
optional name and, when recorded, route points, and are shown in history. The foreground service
unregisters the sensors as soon as the session is paused or finished. Free-workout distance and
instantaneous speed are step-based estimates unless the GPS switch is on; lap measurement uses
GPS only and is not saved to history.

**Step length calibration** asks the user to enter a known distance in meters, walks and counts
steps, and derives `step length = distance / steps`. At least two rounds are required; the
median is saved into the existing step length setting and the spread between rounds is shown.
**Reset to default** returns the step length to 75 cm.

### How the step source is chosen

`DeviceCapabilities` queries `SensorManager` and shows the sensor list in **Info**. Then
`StepCounterService` takes the best available one:

| Priority | Sensor | How it counts |
|---|---|---|
| 1 | `TYPE_STEP_COUNTER` | cumulative value → increments are computed |
| 2 | `TYPE_STEP_DETECTOR` | one event per step |
| 3 | `TYPE_ACCELEROMETER` | `AccelerometerStepDetector`: gravity filter + peak with hysteresis |
| — | nothing available | a warning is shown |

Significant-motion, gyroscope and heart-rate sensors are detected and displayed, but are not used
yet (stated honestly in Info).

Counting can be stopped from the Today screen or from the notification action and started again
later; the pause choice is stored in settings and respected after a reboot or app restart.

### Sensitivity

A single setting (1..100) that takes effect immediately, without a restart:

| Value | Max counter increment | Accelerometer threshold | Min step interval |
|---|---|---|---|
| 1 | 248 steps | 2.38 m/s² | 517 ms |
| 50 (default) | 2 600 steps | 1.60 m/s² | 370 ms |
| 100 | 5 000 steps | 0.80 m/s² | 220 ms |

The formulas live in `data/Sensitivity.kt` and are covered by tests.

### How a day is counted

`Sensor.TYPE_STEP_COUNTER` is cumulative since boot, therefore:

1. `delta = raw - lastRaw`, `today += delta`;
2. the very first step event is never counted as steps (only `lastRaw` is stored);
3. `raw < lastRaw` → the device rebooted, counting starts from zero;
4. the date changed → yesterday's total is written to history (Room, 365 days), `today = 0`;
5. an increment larger than the sensitivity limit is ignored (sensor garbage).

The arithmetic is extracted into pure `data/StepCounter.kt` (no Android) and covered by tests.

## Project structure

```
app/                               # composition root: Hilt, navigation, permissions, launcher icons,
                                   #   Glance home-screen widgets (widget/)
├── MainActivity.kt, MainScreen.kt # splash, type-safe NavHost, bottom navigation
└── res/                           # app-level strings, backup rules, icon aliases

core/
├── model/                         # pure Kotlin domain: StepDay, StepCounter, value classes,
│                                  #   CalculateMetrics, BuildReport, BuildGoalStreak,
│                                  #   CSV/JSON/GPX/KML export, AppLanguage, Clock
├── data/                          # Room history and workouts, Proto DataStore settings,
│                                  #   repositories, DataManagement (export/import/cleanup),
│                                  #   Health Connect, diagnostics, GitHub update checker
├── sensor/                        # SensorGateway, DeviceCapabilities, step source strategies
├── tracking/                      # foreground service, notification, boot/day-change receivers
├── workout/                       # workout/calibration foreground service, state, controller
└── designsystem/                  # Material 3 theme, shared components and formatters

feature/
├── today/                         # Today screen, manual step editing, goal-day streak
├── report/                        # Report screen, day details and step editing
├── workout/                       # Workout tab, live session, chart, history, route map
├── profile/                       # Profile screen: editable parameters, step length calibration
├── settings/                      # Settings, Health Connect, data, diagnostics
└── info/                          # Info screen: how it works, capabilities, about/update check

baselineprofile/                   # Baseline Profile generator
benchmark/                         # Macrobenchmark startup/report + budgets.json

tools/
├── make_release.sh                # local release pipeline (version, gates, APK/AAB, dist/)
├── android-env.sh                 # shared SDK lookup for the run scripts
├── changelog_section.py           # extracts a CHANGELOG section for release notes
├── rustore_publish.py             # publishes a release to RuStore via API
├── test_rustore_publish.py        # tests for RuStore publishing
├── telegram/                      # Telegram post renderer and tests
├── stopokhod_pc.py                # pulls device data for review
├── route_analysis/                # route analysis map builder
├── make_icons.py                  # draws icon variants (SVG → PNG)
├── install_icons.py               # lays icons out into app res/ (5 densities)
├── make_social_preview.py         # docs/social-preview.png for GitHub
├── check_benchmark_budget.py      # CI budget gate
├── ci-emulator-run.sh             # emulator smoke runner
├── ci-emulator-smoke.sh           # CI emulator smoke test
└── feed_walk.py                   # synthetic "walking" into the emulator
```

See [`docs/RELEASING.md`](docs/RELEASING.md) for the release process, the tag-driven GitHub
Actions **Release** workflow, automatic RuStore publishing and the self-hosted F-Droid
repository.

## Build and tests

```bash
echo "sdk.dir=/path/to/Android/Sdk" > local.properties
./gradlew :app:assembleDebug                    # debug build
./gradlew testDebugUnitTest :core:model:test    # all Android modules + pure JVM domain
./gradlew lintDebug detekt spotlessCheck        # static checks
./gradlew :app:assembleRelease                  # signed release APK
./gradlew :app:bundleRelease                    # release AAB
tools/make_release.sh <versionName>             # version bump + gates + APK/AAB + dist/
```

JDK 17 is required for compilation and tests: every module pins `jvmToolchain(17)`. Gradle 9.9.4
may run on a newer JDK as long as JDK 17 is available to the toolchain through
`org.gradle.java.installations.paths` in `~/.gradle/gradle.properties` (a machine-specific
setting that is not committed).

Requirements: Android SDK Platform 37.2 and Build-Tools 37.0.0, JDK 17, Kotlin 2.5, AGP 9.5.3,
Gradle 9.9.4 (wrapper included, checksum pinned), Compose BOM 2026.12, Navigation Compose 2.10.
`compileSdk 37` (minor 2), `targetSdk 36`, `minSdk 26`. The current version is in
`version.properties` (1.6.4).

What CI (`.github/workflows/ci.yml`) runs on every push/PR:

- unit, Robolectric and Compose tests (`testDebugUnitTest :core:model:test`), `lintDebug`,
  `detekt`, `spotlessCheck`, Kover coverage gates, Roborazzi screenshot verification and
  `:app:assembleDebug`;
- release tooling tests: `tools/telegram/test_render.py`, `tools/test_rustore_publish.py`;
- an emulator smoke test and macrobenchmark budgets on API 26 and API 36.

The release workflow builds signed APK/AAB artifacts and publishes the release to RuStore and
the F-Droid repository.

## Trying it on a PC

```bash
./run-pc.sh          # headless emulator + scrcpy window, installs and opens the app
./run-emulator.sh    # regular emulator window
```

Both scripts take the SDK path from `sdk.dir` in `local.properties` (falling back to
`$ANDROID_HOME` and `~/Android/Sdk`), so no environment variable is needed. `run-pc.sh` also
shrinks the virtual screen for the scrcpy window; `run-emulator.sh` resets it back.

Why: the emulator's Qt window falls apart under tiling Wayland compositors (verified on
**niri**) — the side panel drifts into a separate column. So the emulator runs headless and
scrcpy shows the picture. On niri it is handy to make the scrcpy window floating:

```kdl
window-rule {
    match app-id=r#"^scrcpy$"#
    open-floating true
    default-floating-position x=40 y=40 relative-to="top-right"
}
```

### If the emulator shows 0 steps

Emulator images do not publish `TYPE_STEP_COUNTER`, but they do have an accelerometer — the app
switches to acceleration-based counting automatically. Real steps can be fed synthetically
through the emulator console:

```bash
python3 tools/feed_walk.py          # 12 s of "walking" ≈ 24 steps
```

The debug build has a "Demo mode" card on the Today screen with `+500` / `+2 000` buttons —
those steps go through the same path as real ones. It is absent in release.

## For developers and agents

- [`AGENTS.md`](AGENTS.md) — repository working contract (in English): code language,
  dialogue language with the developer (Russian), mandatory rules, Definition of Done,
  pitfalls.
- `.pi/skills/` — agent skills: `android-architecture`, `kotlin-idioms`,
  `android-compose-ui`, `android-sensors-and-background`,
  `android-persistence-and-time`, `android-localization`, `android-testing`,
  `android-release-quality`. Loaded with `/skill:<name>`.
- [`docs/AUDIT.md`](docs/AUDIT.md) — findings with IDs (P0-*, A*, L*, O*, B*), Russian.
- [`docs/REFACTOR_PLAN.md`](docs/REFACTOR_PLAN.md) — phases, tasks, acceptance criteria,
  finding traceability, Russian.
- [`docs/PRIVACY.md`](docs/PRIVACY.md) — privacy policy and data model.
- [`docs/PROTOCOL.md`](docs/PROTOCOL.md) — JSON export format.
- [`docs/RELEASING.md`](docs/RELEASING.md) — release pipeline, signing secrets, RuStore,
  update check.
- [`docs/play/`](docs/play/README.md) — store submission package (English/Russian).
- [`CHANGELOG.md`](CHANGELOG.md) — change history.

## Support the project

Stopokhod is a free app with no ads, no telemetry and no third-party analytics. Nothing is sold
and nothing is locked: every feature is available to everyone. If the project is useful and you
want to help it grow, you can send any amount:

**Support link:** [pay.cloudtips.ru/p/3f1bbf53](https://pay.cloudtips.ru/p/3f1bbf53)

The money goes towards current devices and Android versions for testing, paid services (builds,
distribution hosting) and the time needed to keep the app working. Support does not unlock
anything special and is not required: bugs and feature requests are welcome via Issues
regardless of donations.

## License

Stopokhod is proprietary, source-available software distributed under the
[`Stopokhod Non-Commercial License 1.1`](LICENSE). Personal, non-commercial use is permitted.
Unmodified copies may be redistributed free of charge as long as all copyright, license and
attribution notices, the author's name, source and support links, application name, package
name, application ID and icon remain unchanged and visible. Commercial use, modification,
renaming, rebranding, adding advertising or paid features, and distribution of modified versions
are prohibited without the prior written permission of the copyright holder. Attribution
notices are in [`NOTICE`](NOTICE).

Copyright 2026 Alexander Grigoryevich Vinogradov. All rights reserved.
