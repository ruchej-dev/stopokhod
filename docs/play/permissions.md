# Permissions and declarations

## Manifest permissions

| Permission | Why | Runtime prompt |
|---|---|---|
| `INTERNET` | Only the user-triggered GitHub Releases update check in Settings → About; no background network use | Not a runtime permission |
| `ACTIVITY_RECOGNITION` | Read `TYPE_STEP_COUNTER`, `TYPE_STEP_DETECTOR` and the accelerometer to count steps; required by the `health` foreground service type on Android 14+ | Requested once on first launch; rationale card and "Open app settings" after denial |
| `POST_NOTIFICATIONS` | Ongoing tracking notification with today's steps and Start/Stop action | Requested together with activity recognition on Android 13+ |
| `FOREGROUND_SERVICE` | Keep step counting alive while the app is in the background | Not a runtime permission |
| `FOREGROUND_SERVICE_HEALTH` | Foreground service type `health` for step counting | Not a runtime permission |
| `RECEIVE_BOOT_COMPLETED` | Restore tracking after reboot unless the user paused it | Not a runtime permission |

No location, camera, contacts, storage or `QUERY_ALL_PACKAGES` permissions. `INTERNET` is used
only for the explicit GitHub update check. CSV export uses the Storage Access Framework document
picker, so no storage permission is needed.

## `ACTIVITY_RECOGNITION` declaration (Play Console → App content → Health)

Suggested text:

> Stopokhod is a local step tracker. The physical activity permission is used only to read the
> phone's built-in step counter, step detector or accelerometer and count steps for the Today
> screen, the 7/30-day report and the ongoing notification. Step data stays on the device, is
> never transmitted, and can be exported as CSV or deleted by the user at any time. Counting can
> be stopped from the Today screen or the notification.

## Foreground service declaration

- Type: `health` (step counting is a fitness/activity tracking use case covered by
  `ACTIVITY_RECOGNITION`).
- Started from the app UI, from `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` only when
  `ACTIVITY_RECOGNITION` is granted, and from the notification Start action.
- Can be stopped by the user from the Today screen and the notification; the pause choice survives
  reboots.
