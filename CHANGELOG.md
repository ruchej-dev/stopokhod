# Changelog

All notable changes to Stopokhod are documented in this file.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/).

## [1.7.3] - 2027-01-01

### Fixed

- Coarse GPS tracks (for example network-only location during a car trip) keep a multi-point
  corrected route instead of collapsing to one point and showing zero distance/speed: the strict
  20 m accuracy gate stays for clean tracks, while tracks with fewer than three reliable fixes
  use an adaptive gate derived from their median accuracy (capped at 150 m).
- Legacy `WALK` transport verdicts are revalidated against the cleaned route, so a car trip with
  sustained road speed shows the vehicle type in details and on the route map; slow GPS fixes no
  longer hide sustained vehicle vibration.
- Live workout GPS distance accepts coarse fixes up to 150 m instead of staying at zero when GPS
  accuracy is poor.

## [1.7.2] - 2026-12-30

### Changed

- Free-workout manual splits are renamed from "Stages" / «Этапы» to **Route segments** /
  **«Участки маршрута»**: the full-width button is **New route segment** /
  **«Новый участок маршрута»**, the current card is **Segment N** / «Участок N», and lists,
  details, map legend, help and plurals use «Участки маршрута». Laps mode keeps «Круг/Круги».
- README, store listings, reference and RuStore screenshots and the VK Stories clip were
  updated for the new terminology.

## [1.7.1] - 2026-12-30

### Fixed

- Automatic stops are detected during long indoor stays without GPS fixes when accelerometer
  samples show rest; inaccurate fixes no longer affect stop detection, while GPS jamming during
  real movement still does not create a false stop.
- Route transport is classified from the corrected route instead of raw inaccurate GPS fixes;
  a vehicle verdict by speed now requires sustained speed (at least 10 s and 100 m), legacy
  stored vehicle verdicts are revalidated, and the separate max-speed vehicle icon fallback is
  gone.
- Workout motion details show formatted values with units instead of the raw `%1$s` placeholder.

## [1.7.0] - 2026-12-26

### Added

- **Accelerometer motion recording during workouts**: optional 10 Hz recording (high-frequency
  50 Hz mode in Settings) stores per-sample RMS, peak, peak count and lateral acceleration
  aggregates in Room v7–v8 and JSON export. Motion validates GPS movement, flags ghost segments,
  classifies the route transport (walking/running, bike, car) and feeds workout details.
- **Automatic stops** with dwell time in workout details, on the route map and in GPX/KML
  waypoints; stages and stops are stored in Room and JSON export.
- **Route transport classification** shown in history and details, including when GPS is jammed.
- **Workout reminders**: a pause suggestion after a long rest and a warning when motion
  continues while steps do not arrive (suppressed in transport).
- **Workout chart cursor and zoom**: tap or drag horizontally for a point readout (time,
  distance, speed), −/+ buttons zoom the shared time axis down to a five-minute window; chart
  drags pan/scrub without turning the workout page.
- **Workout settings group** in Settings → Workout → Motion and reminders: record accelerometer,
  high-frequency mode (disabled while recording is off) and workout reminders.
- **Block help button** restyled from a bare "?" into a quiet tonal help icon button (32 dp
  visual, 48 dp touch target); block help texts updated.

### Changed

- Free-workout manual splits are called **Stages**; automatic dwell periods are **Stops**; Laps
  mode keeps **Laps** and lap wording.
- Workout details show stops, transport type and accelerometer motion summary/validation.
- README, privacy/protocol docs, Data Safety, store listings and screenshots updated.

### Fixed

- Horizontal swipes on the workout chart no longer switch to the previous/next session.
- RuStore publishing failed on CI with `CERTIFICATE_VERIFY_FAILED` because
  `public-api-m.rustore.ru` chains to the Russian Trusted Root CA, which is missing from the
  certifi bundle; `tools/rustore_publish.py` now verifies TLS against certifi plus the bundled
  official Russian Trusted Root CA (verification stays enabled).

## [1.6.4] - 2026-12-19

### Added

- **Debug-recording warning on Today**: while the hidden step debug recording is on, the main
  screen shows a prominent warning that steps are not being counted. On some devices (observed
  on Samsung SM-A336B) the debug accelerometer subscription blocks the hardware step counter;
  turning debug mode off hides the warning and resumes normal counting.

### Changed

- Opening the hidden step debug screen now requires a 2-second long press on the Info (i) icon
  instead of the system ~400 ms timeout, with haptic feedback on trigger, so the screen cannot
  be opened by accident while scrolling or tapping.

## [1.6.3] - 2026-12-19

### Changed

- **Documentation refresh**: README/README.ru, privacy notes, protocol, Play/RuStore materials
  and release notes now describe the 1.6.x feature set: unified JSON export form and JSON
  backup import, live route map and lap colors, block-level help, sensitivity moved to
  Settings, Health Connect rationale/settings flow, and the hardened raw step counter
  (rate limiting plus reboot-versus-reset detection).

## [1.6.2] - 2026-12-19

### Fixed

- **Health Connect permission request** was cancelled immediately on Android 14+ (including
  Android 16): the app declared only the legacy rationale intent, while the platform Health
  Connect controller requires `android.intent.action.VIEW_PERMISSION_USAGE` with the
  `android.intent.category.HEALTH_PERMISSIONS` category. Added the intent filter, handled the
  rationale intent in `MainActivity`, and added a button on the Health Connect screen to open
  the system Health Connect settings where the permissions live.

## [1.6.1] - 2026-12-19

### Fixed

- **Step counter hardening**: raw hardware step-counter increments are now rate-limited by
  monotonic elapsed time (max plausible walking cadence plus a small batch allowance) instead of
  accepting any jump up to sensitivity `maxDelta`. Reboots are distinguished from in-boot counter
  resets using persisted `elapsedRealtime`: a reset within the same boot only rebases the counter
  and never adds steps; a reboot counts only plausible steps since boot. The monotonic baseline
  time is persisted in Room `meta` with its raw counter value.

## [1.6.0] - 2026-12-18

### Added

- **Block help**: the `?` button moved from screen headers into the top-right corner of complex
  blocks: New workout (all modes, laps, GPS switches, permissions and active controls), Profile
  (goal, step length, weight, calibration), Settings → Data and Health Connect (what Health
  Connect is, why and how it works, with and without it), Map and route (including route
  correction for jammed/spoofed GPS), and Diagnostics (where the local crash report is, how to
  copy it and report on GitHub Issues). The sensitivity slider moved from Profile to Settings →
  Step counting with its explanation in the block help.
- **Support the project** button in Info → About.
- **Live route map**: an active workout has a map button that opens the current route while the
  tracking service keeps running; map tiles use the shared disk/memory cache and load
  asynchronously, so poor connectivity never blocks route recording.
- **Lap colors on the map**: recorded and live routes with laps show a color legend and allow
  hiding or showing individual laps.
- **Unified export form**: Settings → Data has one "Export data" form with all-time or a date
  range and checkboxes for settings, step history, workouts and routes; it writes a single JSON
  file. Separate CSV/all-routes export rows and CSV import were removed from the UI.
- **JSON backup import**: Settings → Data reads a Stopokhod JSON export back, validates the
  protocol and shows a preview; after confirmation it applies settings, overwrites included
  step days and appends workouts whose start/end time is not already in history (duplicates are
  skipped). Malformed files and future days are rejected with a visible error.
- **Chart markers**: lap boundaries are drawn on both distance and speed charts, and the card
  explains that cumulative distance bends only when pace or stops change.

### Fixed

- **Original route**: workouts now persist the raw recorded GPS points; outlier filtering and
  smoothing are applied only for display, calculated distance/speed and export, so "Original"
  on the route map really shows the unfiltered track.
- **Workout lap and lap-measure cards** now use the selected distance unit and speed unit instead
  of hard-coded meters and km/h.
- The start workout card no longer shows the step-length reference block; step length remains in
  Profile and calibration.

## [1.5.1] - 2026-12-18

### Fixed

- **Empty GPS routes with approximate location**: route recording and lap measurement now require
  precise (`ACCESS_FINE_LOCATION`) permission instead of treating approximate location as enough.
  With only approximate access Android never started the GPS provider, so workouts claimed GPS
  distance, saved empty routes and showed 0.00 km without any warning. The Workout screen now
  explains that precise access is needed, and a free workout falls back to step-based distance if
  the location source cannot start.

## [1.5.0] - 2026-12-16

### Added

- **Workout history screen**: the Workout tab shows the last 20 sessions with a button to open the
  full history, where a month calendar highlights only days that have workouts; selecting a day
  lists its sessions, and Room queries are split into recent sessions, calendar dates and one
  session by id.
- **Workout names**: optional names up to 60 characters can be set from session details
  (`⋮ → Rename`), shown as the history card title and included in JSON export; Room schema v6
  adds the `name` column with an explicit 5→6 migration.
- **Distance units**: a `km | m` preference in Settings and session details; one formatter is
  shared by the active session, history, details, charts, routes and trash (stored as
  `distance_unit = 21` in settings proto).
- **Workout trash** (ADR 0003): moving a session to trash is a soft delete; the trash screen in
  Settings → Delete data shows deleted sessions with their remaining lifetime, allows restoring
  them or emptying the trash, and automatically purges entries after 1–7 days (default 7).
  Destructive controls live only in the overflow menu and the data screen.
- **GPS route correction** (ADR 0002): filtering of inaccurate/impossible points and a
  Kalman/RTS smoother clean recorded routes, GPS distance and speed; enabled by default and
  switchable in Settings → Map; raw and corrected routes plus rejection counters are included in
  JSON export.
- **GPS lap measurement** (ADR 0004): a dedicated measurement mode records one circle without
  saving a workout, supports pause/resume and suggests the measured length as the corrected lap
  length for future Laps workouts.
- **Storage summary and period cleanup** (ADR 0005): the data screen shows database size, counts
  and the oldest workout, recommends archiving after 3 years/500 workouts/100 MB, and deletes
  steps and workouts (including trash) by year, month or “older than N years” with a confirmation
  preview; no health history is deleted silently.
- **JSON data protocol v1** (`docs/PROTOCOL.md`): Settings → Data can export all or selected data
  as a versioned JSON bundle (settings, steps, workouts with laps, samples, raw/corrected routes
  and correction stats), plus PC tooling (`tools/stopokhod_pc.py`) for pulling device data for
  review and building the route analysis map.
- **Smooth swipe between workout details**: the fixed header stays in place while the content
  follows the finger with a next/previous hint, threshold/velocity commit and slide-in/out
  animation; navigation follows the list the detail was opened from (day history or recent
  sessions) and TalkBack custom actions are provided.
- **Remembered workout plan** (W14): kind, lap length, automatic laps, goal laps, route recording
  and GPS distance switches are persisted in Proto DataStore and survive process restarts.

### Changed

- **Data deletion screen** replaces the inline destructive actions in Settings: storage summary,
  archive export, cleanup by period, trash management, retention selector, “move all workouts to
  trash” and full app-data reset, all with confirmation and result feedback.
- **Workout details**: units are grouped in one block, laps are rendered lazily with `contentType`,
  the chart has time labels and an accessibility summary, Russian cadence strings are fixed, and
  the delete error is shown as a snackbar instead of an inline row.
- **Workout start form**: options come before the start button and location permission is
  explained once; the plan survives restarts.
- **Active workout UI**: lap rows are cached between sensor ticks on long interval series.
- Room schema migrations 4→5 (`deleted_at_ms`) and 5→6 (`name`) with explicit migration paths.

### Fixed

- Workout history no longer recomputes on every sensor tick and no longer loads all routes,
  laps and samples at once; recent sessions, workout days and one session by id are separate
  queries.
- Step history older than 365 days is pruned as documented, while workout history is never
  silently deleted; expired trash entries are purged on startup and when the trash opens.

## [1.4.0] - 2026-12-15

### Fixed

- **Light-theme contrast and palette**: the brand orange used for text and primary buttons was
  2.6:1 on white; the light theme now uses a darker primary (5.18:1) and a complete Material 3
  color scheme (warm containers, surfaces, outlines, error roles) instead of default purple tones.
  Dark-theme screenshot goldens render on the real background and hardcoded map-footer colors are gone.
- **Permission card after onboarding**: skipping the first-run explanation no longer sends the
  user to system settings; the card asks for the permission until it is permanently denied.
- **Save errors** in Settings and Profile are shown as snackbars instead of an off-screen line at
  the top of the scroll.
- **Calendar accessibility**: cells have 48 dp touch targets and GOAL days add a dot, not only
  color; the first day of the week follows the locale.
- **Compact 2×1 widget** no longer overlaps steps and percent on five-digit counts.
- **Route map shows Africa / wrong tiles after opening**: the camera now waits for the workout
  route loaded from the database and fits it instead of falling back to the world center; tiles
  are fetched on the nearest integer zoom level so labels stay aligned with the route.
- **Map tiles load reliably**: bounded parallel tile requests, OSM/OpenTopoMap subdomains,
  automatic one-time retry and a Retry button in the offline notice; cached placeholder tiles
  are isolated per API key.

### Added

- `ThemeContrastTest` (WCAG AA regression), `PermissionUiStateTest` and updated Compose/screenshot
  tests; all Roborazzi goldens, README screenshots and Play screenshots refreshed.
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

- **Design system**: full Material 3 type scale, spacing tokens, flat tonal cards and tiles, a
  bar-chart Report tab icon, adaptive content width on large screens, and `SwitchRow` rows that
  toggle on the whole touch target; sliders expose formatted values to TalkBack.
- **Today**: the progress ring opens Profile to change the goal; today's steps can be edited on
  the screen; the permission banner is compact; tracking has a status dot; the history note only
  appears on a zero-step day; the manual-steps section moved out of Settings.
- **Report**: exclusive empty state with an "Open Today" CTA, one combined "Best day · date"
  tile, the always-empty average speed tile removed, the zero-step-days toggle next to the day
  list, a goal line on the week chart, and locale-aware calendar columns.
- **Workout**: pause/finish are pinned to the bottom during an active session, live metrics show
  four key values, distance and speed are separate sparklines with units, details drop duplicate
  lap length and the unit toggle moved into the chart card, history dates are shorter.
- **Route map**: labelled Share and Save buttons plus an overflow menu (copy link, Google Maps,
  Yandex Maps), legend dots, a duration label and a theme-aware attribution plate.
- **Settings and Health Connect**: grouped sections (Appearance, Data and privacy, collapsible
  Map and route, Diagnostics), data actions as labelled rows with a separate danger row, and a
  sync switch with tonal result messages.
- **Profile and Info**: Profile is a hub with Settings/Help rows, collapsed Sensitivity and
  calibration at the end of the parameter card; Info drops unused sensor rows and shortens help
  texts; onboarding cards got icons and a footer.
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
