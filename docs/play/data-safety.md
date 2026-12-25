# Play Data Safety answers

App: Stopokhod (`com.stopokhod.app`). No third-party SDKs, no server of its own and no user
accounts. The `INTERNET` permission is used for the user-triggered GitHub Releases update
check in Info → About (public release metadata, no user data sent) and for map tiles of the
optional workout route map (visible tiles only, fetched from the provider selected in Settings →
Map and cached on the device).

## Data collection and sharing

| Question | Answer |
|---|---|
| Does the app collect or share any of the required user data types? | **No** |
| Is all user data encrypted in transit? | Not applicable — no data leaves the device |
| Does the app provide a way to request data deletion? | **Yes** — in-app "Delete all data" (immediate) |
| Is data processed ephemerally? | No — history and settings are stored locally |
| Is data shared with third parties? | **No** |

Play's definition of "collection" means transmitting data off the device. Everything Stopokhod
stores is local: Room (step history), Proto DataStore (settings), one local crash report. The
update check fetches public release metadata from GitHub only when the user taps the button; it
does not transmit step history, settings, identifiers or analytics.

## Data types to declare as "collected" (none) and "accessed"

Declare the following under **Data accessed** (not collected, not shared):

| Category | Data type | Purpose | Notes |
|---|---|---|---|
| Health and fitness | Activity / fitness (step counts) | App functionality | Stored locally in Room for 365 days; exportable as CSV by the user; deleted by "Delete all data" |
| Location | Precise / approximate location (optional workout route) | App functionality | Only when the user enables "Record route (GPS)" before a workout; points stay in the local Room database, are never uploaded, and are deleted by "Delete all data"; used on-device to draw the route map and, if enabled, to compute GPS distance/speed |
| Activity | Other fitness data (accelerometer motion aggregates, automatic stops, transport type) | App functionality | Recorded only during an active workout when the accelerometer switch is on; 5-second aggregates only (no raw sensor stream), kept locally in Room, deleted by "Delete all data", and optionally exported as JSON/GPX/KML by the user |
| App activity | Other app actions (tracking start/stop, report opened, app opened) | Analytics (optional, local) | Off by default, opt-in in Settings → Diagnostics; only local logcat event names, never transmitted |
| Health and fitness | Steps shared with Health Connect | App functionality | Only after an explicit opt-in in Settings → Health Connect and the Health Connect permission dialog; import fills missing past days, export writes the app's own steps to Health Connect on the device; nothing is transmitted to the developer |

Personal info (weight, step length) stays on the device, is not transmitted and is reset by
"Delete all data"; it is not used for advertising or shared.

## Health Connect declaration

Stopokhod's use of Health Connect is optional and user-initiated. The Play Console Health Connect
form declares reading and writing **Steps** only; import and export run only after the user grants
the Health Connect permissions from the dedicated screen in Settings. On Android 14+ the app
declares the required `VIEW_PERMISSION_USAGE` / `HEALTH_PERMISSIONS` rationale activity and also
provides a button to open system Health Connect settings for granting or revoking access. The
privacy policy (`docs/PRIVACY.md`) describes the import/export rules and how to revoke access.

## Independent security review

Not applicable (no data transmission, no account).

## Families policy

The app is not designed for children and is not in the Families program.

## Privacy policy URL

Publish `docs/PRIVACY.md` (rendered) at a public HTTPS URL and paste it into the Play Console.
