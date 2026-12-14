# Play Data Safety answers

App: Stopokhod (`com.stopokhod.app`). No third-party SDKs, no server of its own and no user
accounts. The `INTERNET` permission is used only for the user-triggered GitHub Releases update
check in Settings → About (public release metadata, no user data sent).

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
| App activity | Other app actions (tracking start/stop, report opened, app opened) | Analytics (optional, local) | Off by default, opt-in in Settings → Diagnostics; only local logcat event names, never transmitted |

Personal info (weight, step length) stays on the device, is not transmitted and is reset by
"Delete all data"; it is not used for advertising or shared.

## Independent security review

Not applicable (no data transmission, no account).

## Families policy

The app is not designed for children and is not in the Families program.

## Privacy policy URL

Publish `docs/PRIVACY.md` (rendered) at a public HTTPS URL and paste it into the Play Console.
