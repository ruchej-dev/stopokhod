# Permissions and declarations

## Manifest permissions

| Permission | Why | Runtime prompt |
|---|---|---|
| `INTERNET` | User-triggered GitHub Releases update check in Info → About, and map tiles for the optional workout route map (visible tiles only, cached) | Not a runtime permission |
| `ACTIVITY_RECOGNITION` | Read `TYPE_STEP_COUNTER`, `TYPE_STEP_DETECTOR` and the accelerometer to count steps; required by the `health` foreground service type on Android 14+ | Requested once on first launch; rationale card and "Open app settings" after denial |
| `POST_NOTIFICATIONS` | Ongoing tracking notification with today's steps and Start/Stop action | Requested together with activity recognition on Android 13+ |
| `FOREGROUND_SERVICE` | Keep step counting alive while the app is in the background | Not a runtime permission |
| `FOREGROUND_SERVICE_HEALTH` | Foreground service type `health` for step counting | Not a runtime permission |
| `RECEIVE_BOOT_COMPLETED` | Restore tracking after reboot unless the user paused it | Not a runtime permission |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | Optional route recording during a workout and GPS distance/speed in a free workout; requested only when the user enables the route switch | Requested on demand from the Workout screen; the app works without it |
| `FOREGROUND_SERVICE_LOCATION` | Foreground service type `location` while a workout records the route | Not a runtime permission |
| `android.permission.health.READ_STEPS` / `health.WRITE_STEPS` | Optional Health Connect import/export of step totals; off by default | Requested only from Settings → Health Connect via the system Health Connect permission dialog |

No camera, contacts, storage or `QUERY_ALL_PACKAGES` permissions. Location is optional and used
only for the workout route map and the optional GPS distance/speed switch; route points stay on the
device. `INTERNET` is used for the explicit GitHub update check and for downloading map tiles of
the visible area from the provider selected in Settings → Map (OpenStreetMap, OpenTopoMap or
CARTO, Google Maps). CSV export uses the Storage Access Framework document picker, so no storage permission is
needed.

## Location declaration (Play Console → App content → Location)

Location access is optional and requested only when the user turns on "Record route (GPS)" before
a workout. It is used to record the workout route, draw it on the map on the device and (if the
user enables the switch) to compute distance and speed of a free workout. Coordinates are stored
only in the local Room database, are never uploaded, and are deleted by "Delete all data".

## Health Connect declaration

Health Connect permissions are optional and requested only from **Settings → Health Connect**
after the user taps the sync switch; nothing is read or written while the opt-in is off. The app
declares the Android 14+ privacy-rationale activity (`VIEW_PERMISSION_USAGE` with
`HEALTH_PERMISSIONS`, plus the legacy `ACTION_SHOW_PERMISSIONS_RATIONALE` intent) and offers an
**Open Health Connect settings** button for reviewing or revoking granted permissions.

## `ACTIVITY_RECOGNITION` declaration (Play Console → App content → Health)

Suggested text:

> Stopokhod is a local step tracker. The physical activity permission is used only to read the
> phone's built-in step counter, step detector or accelerometer and count steps for the Today
> screen, the 7/30-day report and the ongoing notification. Step data stays on the device, is
> never transmitted, and can be exported as CSV or deleted by the user at any time. Counting can
> be stopped from the Today screen or the notification.

## Foreground service declaration

- Types: `health` (step counting is a fitness/activity tracking use case covered by
  `ACTIVITY_RECOGNITION`) and `location` only while a workout records the route with location
  permission granted.
- Started from the app UI, from `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` only when
  `ACTIVITY_RECOGNITION` is granted, and from the notification Start action.
- Can be stopped by the user from the Today screen and the notification; the pause choice survives
  reboots.
