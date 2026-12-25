# Stopokhod privacy notes

Stopokhod is a local-first step tracker. It has no account, no server of its own and no
third-party SDKs. Network access happens only on explicit user action: the **optional update
check** in **Info → About** and map tile downloads when a recorded route is opened from the
provider selected in Settings → Map; everything else stays on the device.

## What is stored on the device

| Data | Where | Why |
|---|---|---|
| Daily step counts (last 365 days) | Room database (`steps_day`) | Today screen, weekly and monthly report |
| Workout sessions (start/end, steps, distance, speed, laps, chart samples, optional user-given name, trash timestamp while deleted, inferred transport type, motion validation statistics) | Room database (`workout_session`, `workout_lap`, `workout_sample`) | Workout tab history, trash and export; stays on the device |
| Accelerometer aggregates per 5-second chart sample (RMS, peak, peak count, lateral peak), only while the user records accelerometer motion during a workout | Room database (`workout_sample`) | GPS validation, transport detection and workout details; the raw accelerometer stream is never stored; stays on the device |
| Workout route points (latitude, longitude, elapsed time, accuracy, optional accelerometer motion confirmation flag and confidence), only when the user enables route recording | Room database (`workout_track_point`) | Show the route on the map; stays on the device |
| Automatic stops (time range, duration, steps/distance inside, center coordinate, radius) and stop markers | Room database (`workout_stop`) | Workout details, map, GPX/KML export; stays on the device |
| Cached map tiles (images only) | App-private cache directory `files/map-tiles` | Offline route map; cleared by "Delete all data" |
| Profile (goal, weight, step length, sensitivity) and Settings (icon, language, tracking pause) | Proto DataStore (`settings.pb`) | Behaviour of the app |
| Launcher icon choice | Proto DataStore + `PackageManager` aliases | Restore the chosen icon after an update |
| Last crash report (optional, see below) | App-private file `files/crash_reports/last_crash.txt` | Show what went wrong in the app or in the step service |

The step and workout database (`stopokhod.db`, including recorded route points when present)
and the settings file are included in Android cloud backup and device-to-device transfer
(see "Backup" below); crash reports are not.

Legacy `step_store.xml` and `settings.xml` are only read once during an upgrade from older
versions. `settings.xml` is deleted after the import; `step_store.xml` is removed by "Delete all
data" or stays untouched until then (read-only import fallback).

## Crash reports — on by default, opt-out

A crash report is saved only on this device when an uncaught exception terminates the process.
It contains:

- timestamp and app version;
- component label (`app` or `service`);
- crashing thread name;
- exception class name and stack frames (class, method, file and line).

It **never** contains exception messages, step counts, history, settings, account or contact
data, device identifiers, location or network data. Reports are capped in size and only the last
report is kept.

The user can turn collection off in **Settings → Diagnostics → Save crash reports** (the switch
is on by default). Turning it off deletes the saved report and prevents new ones from being
written. The report is visible and selectable in the same section.

## Analytics — off by default, opt-in

There is no analytics backend. If the user explicitly enables **Settings → Diagnostics →
Anonymous usage analytics**, the app records four coarse local event names (`APP_OPENED`,
`REPORT_OPENED`, `TRACKING_STARTED`, `TRACKING_STOPPED`) in logcat for diagnostics. No step
values, dates, identifiers or other payloads are attached. Leaving the switch off (the default)
records nothing.

## Update check (only on explicit tap)

**Info → About → Check for updates** sends one HTTPS `GET` request to the public GitHub
Releases API (`https://api.github.com/repos/ruchej-dev/stopokhod/releases/latest`) with the
headers GitHub requires (`Accept` and `User-Agent: Stopokhod/<version>`). There is no background
polling, no telemetry upload and no automatic check; the other network activity is the map tile
load described under Permissions. No step counts, settings, identifiers or personal data are
sent; like any web request, GitHub can see the device IP address. The response (latest release
tag and page URL) is only compared with the installed version and shown on screen; it is not
stored.

## Health Connect — off by default, opt-in

Stopokhod can optionally sync steps with **Health Connect** (docs/REFACTOR_PLAN.md R6.6). The
sync is off until the user opens **Settings → Health Connect**, reads the explanation and grants
the Health Connect permissions for steps (`android.permission.health.READ_STEPS` and
`android.permission.health.WRITE_STEPS`).

- **Import** reads daily step totals from Health Connect for the last 30 days and copies them
  into the local history only for past days where the app has no steps of its own (it never
  overwrites days Stopokhod counted itself).
- **Export** writes the app's own daily step counts (history and today) as step records to
  Health Connect.
- Turning the sync off stores the opt-in flag as false and stops all reads and writes; the
  Health Connect permissions can be revoked at any time in the Health Connect app settings.
- The app does not read any other Health Connect data type (no heart rate, sleep, weight,
  location or exercise records). Nothing is sent anywhere else; Health Connect stays on the
  device under Android's own Health Connect privacy rules.
- Health Connect asks the app for a privacy rationale; the app handles both the legacy
  `androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE` intent and the Android 14+
  `android.intent.action.VIEW_PERMISSION_USAGE` + `android.intent.category.HEALTH_PERMISSIONS`
  intent, and opens this document.
- The Health Connect screen has an **Open Health Connect settings** button for managing grants
  and revocations in the system Health Connect UI; permissions are never granted silently.

## Permissions

- `INTERNET` — the user-triggered GitHub update check in Info → About and map tile downloads
  for the optional route map (visible tiles only, cached);
- `ACTIVITY_RECOGNITION` — step sensors and the health foreground service;
- `POST_NOTIFICATIONS` — the ongoing tracking notification (Android 13+);
- `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_HEALTH` — counting steps while the app is in the
  background;
- `RECEIVE_BOOT_COMPLETED` — restore tracking after a reboot if the user has not paused it.

- `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` — optional workout route recording (and GPS
  distance/speed in a free workout), requested only when the user enables the route switch; the
  app works without it;
- no additional sensor permission is needed for `TYPE_ACCELEROMETER`; accelerometer motion is
  used only during an active workout when **Record accelerometer** is enabled (10 Hz by default,
  50 Hz only when the user explicitly enables **High-frequency accelerometer**) and stays on the
  device;
- `FOREGROUND_SERVICE_LOCATION` — foreground service type `location` while a workout records the
  route.
- `android.permission.health.READ_STEPS` / `android.permission.health.WRITE_STEPS` — optional
  Health Connect import/export, requested only from Settings → Health Connect and only when the
  user chooses to allow it; the permission dialog is provided by the system Health Connect
  controller and permissions can be reviewed or revoked in the system Health Connect settings
  opened from that screen.

The app does not request contacts, camera or storage permissions. Route coordinates never leave
the device. When the route map is opened, the app downloads map tiles from the selected tile
provider (OpenStreetMap, OpenTopoMap or CARTO — chosen in Settings → Map); optional user API keys (CARTO/Google) are stored only on the device and sent only to that provider; shared map links/GPX files leave the app only when the user explicitly shares or saves them. Tile requests contain
only the tile coordinates of the visible map area plus the usual IP address and User-Agent, and
no route coordinates, account or identifiers. Without internet the route is drawn without a
basemap.

## Backup

Android cloud backup and device-to-device transfer are limited to the step and workout history
database (`stopokhod.db`, including recorded route points when present) and the settings file
(`datastore/settings.pb`). Crash reports and legacy
`SharedPreferences` files are excluded by `dataExtractionRules` and `fullBackupContent`.

## Export and deletion

**Settings → Data** has one **Export data** form where the user chooses all time or a date
range and ticks settings, step history, workouts and routes; it writes a single versioned JSON
file (settings, steps, workout sessions with laps, chart samples, accelerometer aggregates,
automatic stops, transport type, raw and corrected routes, motion confirmation flags and
correction stats — see `docs/PROTOCOL.md`). **Import data (JSON)** validates a previously
exported JSON backup and shows a preview before anything is changed. A single recorded route
can be saved as GPX or KML from the map screen, including automatic stops as waypoints. Raw
accelerometer samples are never stored or exported. The app writes only to the document the user
selects; it has no storage permissions.

Workout deletion is a soft delete: **Settings → Delete data** keeps deleted sessions in the
trash for 1–7 days (default 7) so they can be restored, then purges them automatically. The
same screen offers an explicit cleanup by year, month or “older than N years” for steps and
workouts, with a preview of what will be deleted. Nothing is deleted silently except expired
trash entries and the documented 365-day step-history cap.

**Settings → Delete data → Delete all data** (with a confirmation dialog) removes:

- the step history database (`steps_day` and `meta` tables);
- the workout history (sessions, laps, chart samples, recorded route points, automatic stops
  and the trash), the cached map tiles, settings (including the remembered workout plan and
  accelerometer settings), the launcher icon choice, diagnostics and legacy files.

No step history or settings are shared with anyone and there is no server that receives them;
the only outbound request is the GitHub update check described above. Uninstalling the app also
removes all local data.
