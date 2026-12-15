# Changelog

All notable changes to Stopokhod are documented in this file.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/).

## [Unreleased]

### Fixed

- **Route map shows Africa / wrong tiles after opening**: the camera now waits for the workout
  route loaded from the database and fits it instead of falling back to the world center; tiles
  are fetched on the nearest integer zoom level so labels stay aligned with the route.
- **Map tiles load reliably**: bounded parallel tile requests, OSM/OpenTopoMap subdomains,
  automatic one-time retry and a Retry button in the offline notice; cached placeholder tiles
  are isolated per API key.

### Added

- **Map providers with user API keys**: CARTO Light/Dark and Google Maps (official Map Tiles
  API) require your own key, entered in Settings → Map; the screen links to the key page,
  explains the free tier/billing and stores the key only on the device. Route screen offers
  Share, Copy link, open in Google Maps / Yandex Maps, and Save route as a named GPX file.
  Shared map links simplify the track with Douglas-Peucker so external maps get a few key
  waypoints instead of every GPS sample.
- **Collapsible long texts** in Info and Settings (`Show more` / `Show less`), keeping the
  screens compact at 100% and 200% font scale.
- **Debug build only**: a "Map test routes" panel on the Workout tab adds two sample GPS routes
  to history for testing the map, saving and sharing.

- **Workout route map**: optional "Record route (GPS)" switch before a workout (needs location
  permission, off by default), a "Show route" button in session details that opens the recorded
  polyline on a map with pan/zoom/fit, start/finish markers and provider attribution. Map
  providers without API keys (OpenStreetMap, OpenTopoMap, CARTO Light/Dark) are selected in
  Settings → Map; tiles are downloaded over HTTPS and cached, and without internet the route is
  drawn without a basemap. Route point frequency (economical / normal / detailed) is selectable
  in Settings with an explanation of the battery/detail trade-off.
- **GPS distance and speed switch** for free workouts: when enabled together with route
  recording, distance and speed come from GPS instead of step-length estimates; steps and cadence
  are still counted. Laps mode always keeps exact lap distance and speed.
- Room schema v4 (route points table `workout_track_point`, GPS distance flag) with an explicit
  3→4 migration; "Delete all data" also clears recorded routes and the tile cache.
- **Info** screen section explaining workout kinds, calibration, route recording, GPS
  distance/speed and map providers.
- **Workout tab**: two session kinds — **Free** (distance estimated from steps) and
  **Laps** (distance from completed laps of a manually entered lap length, default 400 m,
  with an optional lap goal; automatic lap counting is on by default and the manual Lap
  button stays available). Lap distance and lap average speed are exact by definition.
  A bounded session shows elapsed time, steps, distance, speed (km/h and m/min), cadence
  (steps/min), a distance/speed chart and saved session history with laps. Lap length and goal
  inputs share one row and accept up to three digits (50–999 m, 1–999 laps). Distance and speed are derived
  from steps and the step length (no GPS); the foreground service releases the sensors as
  soon as the workout is paused or finished.
- **Step length calibration** in Profile settings: walk a known distance (entered in meters),
  repeat at least two rounds, save the median into the step length setting with a spread
  estimate, or reset the step length back to the default 75 cm.
- Room schema v3 (workout sessions with kind, lap length and goal; laps and chart samples)
  with explicit 1→2 and 2→3 migrations; "Delete all data" now wipes the workout history
  too.
- **Secret step debug mode**: long-press the Info icon on Today, Report, Workout or Profile to
  open a hidden debug screen. It can turn on runtime step diagnostics without a separate build,
  accumulates raw step sensor events plus periodic accelerometer motion into an on-device report
  (including "steps while the phone lay still"), shows the summary and recent events, exports CSV
  and clears the report.

### Changed

- **Workout**: the bottom-navigation tab and the workout notification now use a monochrome
  running-turtle silhouette legible at 24dp instead of the play triangle.
- **Settings**: the reset-today button is replaced by a **Today's steps** section that shows the
  current count and opens an inline editor to set it manually; previous days, history and
  settings stay untouched.

## [1.3.0] - 2026-12-15

### Changed

- **Profile** now holds the editable personal parameters (daily goal, step length, weight,
  sensitivity) with sliders; device capabilities and the "How it works" notes moved out.
- New **Info** screen (ⓘ button next to the gear in the header on Today, Report and Profile):
  how steps are counted, phone capabilities and the **About** section (version + GitHub update
  check), moved from Profile and Settings.
- **Settings** now contains only app-level options: language (explanatory text about the first
  launch removed), launcher icon, data export/deletion, diagnostics and reset-today.
- **Report**: the weekly chart has calendar-style vertical dividers between day columns, a
  30-day calendar heatmap colored by daily-goal progress, and a top-3 days rating with gold,
  silver and bronze turtle-head medal icons and the day's calories.
- **Home-screen widget** (Glance, 2×2): today's steps, progress ring with percent and daily goal;
  a tap opens the app, colors follow the light/dark theme and steps refresh live while the app or
  foreground service is running.
- The foreground notification in the status bar uses the turtle-head silhouette instead of the
  step icon.

## [1.2.0] - 2026-12-14

### Added

- **About section** in Settings: installed version (`versionName (versionCode)`) and a
  user-triggered **Check for updates** button backed by GitHub Releases
  (`api.github.com/repos/ruchej-dev/stopokhod/releases/latest`); shows the latest version,
  an error message on failure and opens the release page in the browser when an update exists.
- Release automation: `tools/make_release.sh` (version bump, quality gates, signed APK/AAB,
  dist artifacts), `tools/changelog_section.py`, the tag-driven **Release** GitHub Actions
  workflow and [`docs/RELEASING.md`](docs/RELEASING.md).
- `INTERNET` permission — used only by the explicit update check.

### Changed

- Privacy policy, Play Data Safety/permissions/content-rating drafts, store listings and
  READMEs now describe the optional GitHub update request; removed the "no network access"
  wording.
- README project structure, screenshots and stale limitations updated to the current modules
  and UI; unused prototype screenshots and the unused `03-dynamic` icon variant removed.

## [1.1.0] - 2026-12-15

First product-ready release after the R0–R5 refactor.

### Added

- **Language switch** in Settings: English / Русский with immediate apply. On first launch the
  app detects the language from the system (Russian for `ru`, English for `en` and every other
  system language) and stores that choice; later changes win over the system language.
- **Export CSV** in Settings → Data: writes the full step history (`date,steps`, ISO dates, UTF-8)
  through the system document picker, with no storage permissions.
- **Delete all data** in Settings → Data with a confirmation dialog: clears the Room history,
  resets settings and the launcher icon, removes the crash report and legacy preferences files.
- Explicit Android backup rules (`dataExtractionRules` / `fullBackupContent`): only the step
  database and settings are backed up; crash reports and legacy prefs stay on the device.
- In-UI note that steps taken before tracking starts on a new day cannot be recovered, and a hint
  about OEM battery savers / Doze.
- Empty state on the Report screen, clearer permission rationale, Play listing materials
  (`docs/play/`), privacy policy updates and this changelog.

### Changed

- Debug-only demo controls (`+500` / `+2 000`) moved to the `debug` source set; release builds no
  longer contain the panel, its strings or the step hook implementation.
- Privacy notes, README (English/Russian) and Play Data Safety drafts updated for export, deletion
  and backup behaviour.

### Removed

- `BuildConfig.DEBUG` gating from the Today UI and the ViewModel debug method.

## [1.0.0] - 2026-12-14

Initial internal milestone: Room history, Proto DataStore settings, modular architecture with
Hilt, type-safe navigation, bilingual UI (English/Russian), day rollover, CI, tests, screenshot
goldens, baseline profiles, local crash reports and opt-in analytics.
