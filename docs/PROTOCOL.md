# Stopokhod data protocol and PC/debug integration

## 1. Goals

- Export **all or selected** app data in one machine-readable file instead of copying routes one
  by one.
- Keep a stable, versioned contract for a future PC companion, sync tool or "share with another
  app" flow.
- Give developers a fast way to inspect a release-installed phone without root.

## 2. JSON envelope (`stopokhod.data`, v1)

The app writes this document from **Settings → Data → Export data** (UTF-8, pretty printed):
choose all time or a date range and tick settings, step history, workouts and routes. The same
model lives in `core:model` (`DataProtocol.kt`, `DataProtocolCodec`).

```json
{
  "protocol": "stopokhod.data",
  "protocolVersion": 1,
  "exportedAtEpochMs": 1797350000000,
  "appVersion": "1.4.0 (5)",
  "settings": {
    "goal": 10000,
    "weightKg": 70.0,
    "stepLengthCm": 71.0,
    "sensitivity": 50,
    "appIcon": "WARM",
    "trackingPaused": false,
    "crashReportsOptOut": false,
    "analyticsOptIn": false,
    "appLanguage": "RUSSIAN",
    "mapProvider": "OPEN_STREET_MAP",
    "routeDetail": "NORMAL",
    "routeCorrectionEnabled": true,
    "onboardingCompleted": true,
    "showEmptyDays": false,
    "healthConnectEnabled": false,
    "lapLengthMeters": 384.0,
    "distanceUnit": "KM"
  },
  "steps": [{ "date": "2026-12-15", "steps": 8587 }],
  "workouts": [
    {
      "id": 6,
      "name": "Morning loop",
      "startedAtEpochMs": 1797349109000,
      "endedAtEpochMs": 1797349862000,
      "activeDurationMs": 754000,
      "steps": 1628,
      "distanceMeters": 2892.0,
      "averageSpeedKmh": 13.64,
      "maxSpeedKmh": 1141.52,
      "stepLengthCm": 71.0,
      "source": "STEP_COUNTER",
      "kind": "FREE",
      "usesGpsDistance": true,
      "laps": [],
      "samples": [],
      "route": [
        { "latitude": 50.6617, "longitude": 36.1831, "elapsedMs": 1665, "accuracyMeters": 4.5 }
      ],
      "correctedRoute": [
        { "latitude": 50.6617, "longitude": 36.1831, "elapsedMs": 1665, "accuracyMeters": 4.5 }
      ],
      "routeCorrection": {
        "inputPoints": 206,
        "acceptedPoints": 188,
        "rejectedAccuracy": 16,
        "rejectedSpeed": 2,
        "rejectedInnovation": 0
      }
    }
  ]
}
```

Notes:
- `name` on a workout and `distanceUnit`, `workoutKind`, `workoutAutoLap`, `workoutGoalLaps`,
  `workoutRecordRoute`, `workoutUseGpsDistance` in settings are optional additive fields in
  protocol v1: older readers ignore them, and missing values mean "no name", `"KM"`, `"FREE"`,
  automatic laps on, goal 10, route off and GPS distance off.
- `route` is the raw recorded track; `correctedRoute` and `routeCorrection` are always computed
  for routes with 2+ points, regardless of the current toggle, so analysis tools can compare.
- Optional sections appear only when selected (`DataSelection` in `core:data`): all data by
  default, or a subset of sections, routes, date range and workout ids for "selected data"
  exports (also usable from PC tooling). `dateRange` is an inclusive calendar-day window for
  steps and workouts; `includeRoutes = false` omits route points and correction stats.
- API keys for map providers are **never** exported.
- Unknown fields must be ignored by readers; breaking changes bump `protocolVersion`.
- Timestamps are epoch milliseconds; `elapsedMs` is active workout time (pauses excluded).
  `accuracyMeters` is the provider-reported horizontal accuracy.
- `lapLengthMeters` is the corrected lap length pre-filled into the Laps plan (default 400 m);
  the field is additive and optional for readers of older bundles.

### Importing a v1 JSON backup

**Settings → Data → Import data (JSON)** reads a file created by the export form, validates
`protocol`/`protocolVersion` and rejects future step days. Before writing anything the app shows
a preview (step days, workouts, routes, whether settings are present). After confirmation:

- settings from the file are applied (device-local map API keys are kept);
- included step days overwrite matching dates, like CSV import;
- workouts are appended with new local ids; a workout whose start and end timestamps already
  exist in history is skipped as a duplicate;
- raw routes are imported as recorded; corrected routes are recomputed from them.

## 3. Other export formats

- **Single route GPX / KML** — workout → Show route → Save (corrected when the setting is on).
- **Route edits protocol** (`stopokhod.route-edits`, v1) — optional manual corrections from the
  route review map (`tools/route_analysis/`), used to validate and tune the correction algorithm.
- Internal CSV history/GPX helpers remain in `core:data` for compatibility and tests; the app UI
  exposes JSON import/export in Settings → Data and GPX/KML per route on the map.

## 4. Debug/PC access without root

A release build is `debuggable=false`: `run-as` is denied and Android 16's `adb backup` returns
an empty archive. Root is not needed — the release keystore is in the repository working copy, so
the app can be **temporarily replaced by a debuggable APK signed with the same release key**:

```bash
python3 tools/stopokhod_pc.py pull --serial RFCT70PVPMR
```

The script:
1. builds `:app:assembleDebug` and re-signs it with `release.keystore` (`apksigner`);
2. `adb install -r -d` over the installed release build (same signature, data preserved);
3. force-stops the app and copies `databases/stopokhod.db*` and
   `files/datastore/settings.pb` via `run-as`;
4. installs the release APK from `dist/` back and starts the app.

Extracted database/dumps are local-only and git-ignored. The route review map and correction
prototype live in `tools/route_analysis/` (`python3 tools/stopokhod_pc.py map`).

## 5. Debug builds

Debug builds are already debuggable, so `adb shell run-as com.stopokhod.app` (or
`adb exec-out run-as com.stopokhod.app cat databases/stopokhod.db`) works directly. This is the
fast loop for development: install debug, read the DB/DataStore, run the route map server.
