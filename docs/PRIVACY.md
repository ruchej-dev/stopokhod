# Stopokhod privacy notes

Stopokhod is a local-first step tracker. The app has **no `INTERNET` permission**, contains no
third-party SDKs and does not send any data off the device.

## What is stored on the device

| Data | Where | Why |
|---|---|---|
| Daily step counts (last 365 days) | Room database (`steps_day`) | Today screen, weekly and monthly report |
| Settings (goal, weight, step length, sensitivity, icon, tracking pause) | Proto DataStore (`settings.pb`) | Behaviour of the app |
| Launcher icon choice | Proto DataStore + `PackageManager` aliases | Restore the chosen icon after an update |
| Last crash report (optional, see below) | App-private file `files/crash_reports/last_crash.txt` | Show what went wrong in the app or in the step service |

Legacy `step_store.xml` and `settings.xml` are only read once during an upgrade from older
versions and then deleted (history file is kept for one release as a fallback).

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

## Permissions

- `ACTIVITY_RECOGNITION` — step sensors and the health foreground service;
- `POST_NOTIFICATIONS` — the ongoing tracking notification (Android 13+);
- `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_HEALTH` — counting steps while the app is in the
  background;
- `RECEIVE_BOOT_COMPLETED` — restore tracking after a reboot if the user has not paused it.

The app does not request internet access, location, contacts, camera or storage permissions.

## Sharing and deletion

Nothing is shared with anyone; there is no server. The crash report can be deleted in Settings →
Diagnostics. Uninstalling the app removes all local data. Export and "delete all data" are
planned for R5.1 of [`REFACTOR_PLAN.md`](REFACTOR_PLAN.md).
