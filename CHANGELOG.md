# Changelog

All notable changes to Stopokhod are documented in this file.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/).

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
