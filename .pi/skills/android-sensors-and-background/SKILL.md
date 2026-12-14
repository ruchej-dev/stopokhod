---
name: android-sensors-and-background
description: Sensor handling, foreground services, boot receivers, notifications and runtime permissions on modern Android (API 26-36). Use when touching SensorManager, StepCounterService, BootReceiver, notification content, ACTIVITY_RECOGNITION/POST_NOTIFICATIONS flows, battery/Doze behavior, or step-source selection.
---

# Sensors, foreground service, permissions

Current defects: `docs/AUDIT.md` P0-4, P0-6, P0-7, B1–B6, O1, O9; architecture asks for
`StepSource` strategies (`android-architecture` §4).

## 1. Sensor pipeline rules

```kotlin
// Never: callbacks land on the main looper, 50 Hz of work in UI thread
sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_NORMAL)

// Correct: dedicated thread, no main-thread work
private val sensorThread = HandlerThread("step-sensors").apply { start() }
private val sensorHandler = Handler(sensorThread.looper)

sensorManager.registerListener(listener, sensor, samplingPeriodUs, sensorHandler)
// unregister + quitSafely() in onDestroy
```

- **Threading:** all sensor math, persistence and notification triggers run on the sensor
  `HandlerThread`. Emit results as `StateFlow` (thread-safe) — never touch Compose/UI from there.
- **Rate:** step counter/detector need only `SENSOR_DELAY_NORMAL`; accelerometer needs
  ~20 ms (`20_000` µs) but batch work: accumulate in memory, flush to storage every 5–10 s or
  on `onDestroy` (`commit()` on destroy, buffered writes elsewhere).
- **Timestamps:** use `event.timestamp / 1_000_000L` (monotonic, ms) for step intervals and
  `SystemClock.elapsedRealtime()` for notification throttling. Never `System.currentTimeMillis()`
  for intervals (wall clock jumps).
- **Availability:** `getDefaultSensor(...) != null` does not mean the sensor will deliver events.
  On many devices step sensors require `ACTIVITY_RECOGNITION`; check the permission and verify
  the first event arrives within a timeout, otherwise fall back to the next source and log.
- **Hot path:** no allocations, no `data class` construction, no lambda capture per sample in
  `AccelerometerStepDetector` (currently clean — keep it that way).
- **Reset:** on source re-arm (sensitivity change, permission change) rebuild the detector and
  reset `lastStepMs`/gravity; do not reuse stale filter state across sources.

## 2. Foreground service correctness

```kotlin
override fun onCreate() {
    super.onCreate()
    val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0
    ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(initialSteps), type)
}
```

- Start FGS only when the required permission is granted at that moment; on API 34+ a `health`
  FGS requires `FOREGROUND_SERVICE_HEALTH` **and** a granted health permission
  (`ACTIVITY_RECOGNITION` here) — otherwise `SecurityException`.
- Call `startForeground` within 5 s of `startForegroundService` (in `onCreate` is fine).
- Handle start rejection: catch `ForegroundServiceStartNotAllowedException` (API 31+) and
  `SecurityException`, log in English, surface `TrackingState.Failed` to the UI. Never `runCatching {}` silently.
- Stop cleanly: `ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)` before
  `stopSelf()`; cancel the coroutine scope; unregister listeners; `quitSafely()` the sensor thread.
- `onStartCommand` must be idempotent (guard with `isStarted`), return `START_STICKY` only if a
  restart without intent is meaningful, and handle `intent == null`.
- Do not rebuild the whole `Notification` on every tick: update text, `setOnlyAlertOnce(true)`,
  build `PendingIntent` once with `FLAG_IMMUTABLE or FLAG_UPDATE_CURRENT`.
- Notification content comes from resources and reflects **current** state on first build
  (currently shows `0 steps`, O9).
- `NotificationChannel` is created once (idempotent) with `IMPORTANCE_LOW`, `setShowBadge(false)`;
  channel names/descriptions from resources.
- Add a user-visible **Stop tracking** action (B4) and a `stopWithTask` decision documented.

## 3. Boot and background starts

- `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` receivers: check permission, catch start failures,
  log the reason, and never block for more than a few ms. `goAsync()` if you do real work.
- FGS start restrictions differ by version: verify on API 35/36 whether the required type may be
  launched from `BOOT_COMPLETED`; if not, schedule `WorkManager` + user-visible fallback.
- Do the icon-alias reconciliation (`applyStoredIcon`) on `MY_PACKAGE_REPLACED`, not on every
  cold start (`Application.onCreate` currently does 4 PackageManager IPC on the main thread, A11).
- Do not request ignore-battery-optimizations (Play policy restricted). Explain Doze behavior in
  the UI and use `WorkManager` for guarantees instead.
- Day rollover must not depend on a sensor event: schedule a `WorkManager` job (or check on app
  start and on first event) to close yesterday and write history (P0-3).

## 4. Permissions

```kotlin
private val requiredPermissions: List<String> = buildList {
    if (Build.VERSION.SDK_INT >= 29) add(Manifest.permission.ACTIVITY_RECOGNITION)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
}
```

Required UX (B1):
1. Explain **why** before requesting (rationale screen or dialog, strings in ru/en).
2. Request only missing permissions, via `rememberLauncherForActivityResult`.
3. On denial: show a persistent state ("tracking is off"), a "Grant permission" button.
4. On permanent denial (`shouldShowRequestPermissionRationale == false` after a request):
   show "Open app settings" using `Settings.ACTION_APPLICATION_DETAILS_SETTINGS`.
5. Never re-request automatically on every `onResume`/`onCreate` — that is the current behavior
   and it is indistinguishable from a broken app.
6. The service checks permissions itself before arming sensors; permission state is part of
   `TrackingState`, not an Activity-local boolean.

Permission matrix:

| Permission | API | Needed for |
|---|---|---|
| `ACTIVITY_RECOGNITION` | 29+ | step counter / detector sensors, health FGS type |
| `POST_NOTIFICATIONS` | 33+ | visible FGS notification; denial must not crash or silently kill tracking |
| `FOREGROUND_SERVICE` | 28+ | manifest only |
| `FOREGROUND_SERVICE_HEALTH` | 34+ | manifest, `foregroundServiceType="health"` |
| `RECEIVE_BOOT_COMPLETED` | any | restore tracking after reboot |

## 5. Doze, batching, battery

- Sensors are not delivered in deep Doze; do not pretend otherwise — show "steps may pause while
  the device is idle" only if telemetry shows it matters.
- Prefer `TYPE_STEP_COUNTER` (hardware, near-zero power) over polling the accelerometer.
- `TYPE_SIGNIFICANT_MOTION` (one-shot, currently unused) is the right trigger to re-arm a
  low-power pipeline after motion stops.
- Never hold a `WakeLock` for step counting; the FGS + sensor hardware is enough.
- Measure: `dumpsys batterystats`, Battery Historian, macrobenchmark for startup impact.

## 6. Step source selection (target design)

```
ActivityRecognition granted?
  no  → TrackingState.PermissionRequired (do not render "hardware counter" anywhere)
  yes → StepSourceFactory:
        STEP_COUNTER   → StepCounterSource     (delta of raw counter, reboot/day checks)
        STEP_DETECTOR  → StepDetectorSource    (+1 per event)
        ACCELEROMETER  → AccelerometerSource   (detector + min interval)
        none           → TrackingState.NoSensor (+ log sensors inventory)
```

Each source implements `start(): Boolean`, `stop()`, `onSensorEvent(event): Int`. The service
knows nothing about sensor types (see `android-architecture` §4).

## 7. Testing sensor code

- Domain math stays pure and unit-tested (`AccelerometerStepDetector`, `StepCounter`).
- Abstract hardware behind `SensorGateway` with `fun register(listener, type, handler): Boolean`
  and fake it in tests: no events, one event, sensor disappears mid-session, permission revoked.
- Synthetic walking for the emulator: `python3 tools/feed_walk.py` (accelerometer has no step
  counter in AVD images).
- Verify on device: screen off for 10 min, airplane mode, reboot, permission revoke in Settings,
  Doze (`adb shell dumpsys deviceidle force-idle`).

## 8. Review checklist

- [ ] Sensor callbacks off the main thread; no IO in the callback.
- [ ] Permission checked before arming sensors and before starting FGS.
- [ ] Start/stop failures logged in English and surfaced as `TrackingState`.
- [ ] FGS type + manifest permissions match the SDK level; `stopForeground` on stop.
- [ ] Notification strings from resources, first value correct, `FLAG_IMMUTABLE`.
- [ ] Day rollover does not depend on sensor events.
- [ ] Boot path tested with permission granted and revoked.
- [ ] No new `lateinit` in the service; listeners unregistered in `onDestroy`.
